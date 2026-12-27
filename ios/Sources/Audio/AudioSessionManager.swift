import AVFoundation
import CoreLocation
import CoreMotion
import Foundation
import MediaPlayer
import UIKit

enum AudioInterruptionAction: Equatable {
    case pauseAndHold
    case clearAllowResume(Bool)
    case ignore
}

enum AudioEnvironmentClassifier {
    static func handleInterruption(isBegan: Bool, shouldResumeOption: Bool) -> AudioInterruptionAction {
        if isBegan {
            return .pauseAndHold
        }
        return .clearAllowResume(shouldResumeOption)
    }

    static func shouldPauseForRouteChange(reasonRaw: UInt) -> Bool {
        reasonRaw == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue
    }
}

@MainActor
final class AudioSessionManager: NSObject {
    var onRemotePlay: (() -> Void)?
    var onRemotePause: (() -> Void)?
    var onRemoteToggle: (() -> Void)?
    var onRemoteNext: (() -> Void)?
    var onRemotePrev: (() -> Void)?
    var onRemoteSeekTo: ((TimeInterval) -> Void)?
    var onExternalInterruptChanged: ((Bool, Bool) -> Void)?

    private var remoteConfigured = false
    nonisolated(unsafe) private var observers: [NSObjectProtocol] = []
    private var lastArtworkVid = ""
    private var lastArtwork: MPMediaItemArtwork?

    func configureSessionAndRemoteCommands() {
        activateAudioSession()
        if !remoteConfigured {
            remoteConfigured = true
            setupRemoteCommandCenter()
            setupNotifications()
        }
    }

    func activateAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {}
    }

    private func setupRemoteCommandCenter() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.isEnabled = true
        center.pauseCommand.isEnabled = true
        center.togglePlayPauseCommand.isEnabled = true
        center.nextTrackCommand.isEnabled = true
        center.previousTrackCommand.isEnabled = true
        center.changePlaybackPositionCommand.isEnabled = true

        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.onRemotePlay?() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.onRemotePause?() }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.onRemoteToggle?() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.onRemoteNext?() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.onRemotePrev?() }
            return .success
        }
        center.changePlaybackPositionCommand.addTarget { [weak self] event in
            if let posEvent = event as? MPChangePlaybackPositionCommandEvent {
                Task { @MainActor in self?.onRemoteSeekTo?(posEvent.positionTime) }
                return .success
            }
            return .commandFailed
        }
    }

    private func setupNotifications() {
        let nc = NotificationCenter.default
        let intObs = nc.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            guard let info = note.userInfo,
                  let typeVal = info[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: typeVal) else { return }
            let optVal = (info[AVAudioSessionInterruptionOptionKey] as? UInt) ?? 0
            let opts = AVAudioSession.InterruptionOptions(rawValue: optVal)
            let action = AudioEnvironmentClassifier.handleInterruption(
                isBegan: type == .began,
                shouldResumeOption: opts.contains(.shouldResume)
            )
            Task { @MainActor in
                switch action {
                case .pauseAndHold:
                    self?.onExternalInterruptChanged?(true, false)
                case .clearAllowResume:
                    self?.onExternalInterruptChanged?(false, false)
                case .ignore:
                    break
                }
            }
        }
        let secObs = nc.addObserver(forName: AVAudioSession.silenceSecondaryAudioHintNotification, object: nil, queue: .main) { [weak self] note in
            guard let info = note.userInfo,
                  let typeVal = info[AVAudioSessionSilenceSecondaryAudioHintTypeKey] as? UInt,
                  let hint = AVAudioSession.SilenceSecondaryAudioHintType(rawValue: typeVal) else { return }
            Task { @MainActor in
                if hint == .begin {
                    self?.onExternalInterruptChanged?(true, false)
                }
            }
        }
        let routeObs = nc.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] note in
            guard let info = note.userInfo,
                  let reason = info[AVAudioSessionRouteChangeReasonKey] as? UInt else { return }
            if AudioEnvironmentClassifier.shouldPauseForRouteChange(reasonRaw: reason) {
                Task { @MainActor in self?.onRemotePause?() }
            }
        }
        observers = [intObs, secObs, routeObs]
    }

    func updateNowPlaying(title: String, channel: String, playing: Bool, positionMs: Int64, durationMs: Int64, videoId: String) {
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title.isEmpty ? "YT Clean Pro" : title,
            MPMediaItemPropertyArtist: channel.isEmpty ? "YouTube" : channel,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: Double(max(0, positionMs)) / 1000.0,
            MPMediaItemPropertyPlaybackDuration: Double(max(0, durationMs)) / 1000.0,
            MPNowPlayingInfoPropertyPlaybackRate: playing ? 1.0 : 0.0
        ]
        if let art = lastArtwork, !videoId.isEmpty, lastArtworkVid == videoId {
            info[MPMediaItemPropertyArtwork] = art
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info

        if !videoId.isEmpty && lastArtworkVid != videoId,
           let url = URL(string: "https://i.ytimg.com/vi/\(videoId)/mqdefault.jpg") {
            lastArtworkVid = videoId
            Task {
                if let (data, _) = try? await URLSession.shared.data(from: url),
                   let img = UIImage(data: data) {
                    let artwork = MPMediaItemArtwork(boundsSize: img.size) { _ in img }
                    self.lastArtwork = artwork
                    var updated = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? info
                    updated[MPMediaItemPropertyArtwork] = artwork
                    MPNowPlayingInfoCenter.default().nowPlayingInfo = updated
                }
            }
        }
    }

    deinit {
        for o in observers { NotificationCenter.default.removeObserver(o) }
    }
}

@MainActor
final class SleepTimerManager: ObservableObject {
    @Published private(set) var remainingMs: Int64 = 0
    @Published private(set) var isActive: Bool = false

    var onVolumeScale: ((Double) -> Void)?
    var onFinished: (() -> Void)?

    private var timer: Timer?
    private var endTimestampMs: Int64 = 0

    func start(minutes: Int) {
        cancel()
        guard minutes > 0 else { return }
        let totalMs = Int64(minutes) * 60_000
        endTimestampMs = Int64(Date().timeIntervalSince1970 * 1000) + totalMs
        remainingMs = totalMs
        isActive = true
        timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }
    }

    func cancel() {
        timer?.invalidate()
        timer = nil
        remainingMs = 0
        isActive = false
        onVolumeScale?(1.0)
    }

    private func tick() {
        let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
        let rem = max(0, endTimestampMs - nowMs)
        remainingMs = rem
        if rem <= 10_000 && rem > 0 {
            onVolumeScale?(Double(rem) / 10_000.0)
        }
        if rem == 0 {
            cancel()
            onFinished?()
        }
    }

    static func formatRemaining(_ ms: Int64) -> String? {
        guard ms > 0 else { return nil }
        let sec = ms / 1000
        return String(format: "%02d:%02d", sec / 60, sec % 60)
    }
}

@MainActor
final class VoiceAnnouncerManager {
    private let synth = AVSpeechSynthesizer()
    private var timer: Timer?
    private var lowBatteryWarned = false

    func configure(intervalMin: Int, lowBatteryAlert: Bool) {
        timer?.invalidate()
        timer = nil
        UIDevice.current.isBatteryMonitoringEnabled = lowBatteryAlert
        guard intervalMin > 0 || lowBatteryAlert else { return }
        let sec = TimeInterval(max(1, intervalMin > 0 ? intervalMin * 60 : 300))
        timer = Timer.scheduledTimer(withTimeInterval: sec, repeats: true) { [weak self] _ in
            Task { @MainActor in
                self?.announceIfNeeded(timeEnabled: intervalMin > 0, lowBatEnabled: lowBatteryAlert)
            }
        }
    }

    private func announceIfNeeded(timeEnabled: Bool, lowBatEnabled: Bool) {
        if lowBatEnabled {
            let level = UIDevice.current.batteryLevel
            if level >= 0 && level <= 0.15 && !lowBatteryWarned {
                lowBatteryWarned = true
                speak("Cảnh báo pin yếu còn \(Int(level * 100)) phần trăm")
                return
            } else if level > 0.20 {
                lowBatteryWarned = false
            }
        }
        if timeEnabled {
            let df = DateFormatter()
            df.dateFormat = "HH 'giờ' mm 'phút'"
            speak("Bây giờ là \(df.string(from: Date()))")
        }
    }

    func speak(_ text: String) {
        let u = AVSpeechUtterance(string: text)
        u.voice = AVSpeechSynthesisVoice(language: "vi-VN")
        u.rate = 0.50
        synth.speak(u)
    }
}

@MainActor
final class SpeedVolumeController: NSObject, CLLocationManagerDelegate, ObservableObject {
    @Published private(set) var speedKmh: Int = 0
    private let manager = CLLocationManager()

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
    }

    func setEnabled(_ enabled: Bool) {
        if enabled {
            manager.requestWhenInUseAuthorization()
            manager.startUpdatingLocation()
        } else {
            manager.stopUpdatingLocation()
            speedKmh = 0
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last, loc.speed >= 0 else { return }
        let kmh = Int(round(loc.speed * 3.6))
        Task { @MainActor in self.speedKmh = kmh }
    }
}

@MainActor
final class ShakeDetector {
    private let motion = CMMotionManager()
    private var lastShakeAt: Date = .distantPast
    var onShake: (() -> Void)?

    func setEnabled(_ enabled: Bool) {
        if !enabled {
            motion.stopAccelerometerUpdates()
            return
        }
        guard motion.isAccelerometerAvailable else { return }
        motion.accelerometerUpdateInterval = 0.1
        motion.startAccelerometerUpdates(to: .main) { [weak self] data, _ in
            guard let self, let a = data?.acceleration else { return }
            let mag = sqrt(a.x * a.x + a.y * a.y + a.z * a.z)
            if mag > 2.35 && Date().timeIntervalSince(self.lastShakeAt) > 1.8 {
                self.lastShakeAt = Date()
                self.onShake?()
            }
        }
    }
}
