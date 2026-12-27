import Combine
import Foundation

@MainActor
final class AppPrefs: ObservableObject {
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        registerDefaults()
    }

    private func registerDefaults() {
        defaults.register(defaults: [
            "ad_block_enabled": true,
            "sponsor_block_enabled": true,
            "ryd_enabled": true,
            "background_play_enabled": true,
            "auto_next_enabled": true,
            "amoled_black_enabled": true,
            "hide_shorts_enabled": false,
            "hide_comments_enabled": false,
            "hide_end_cards_enabled": false,
            "audio_only_mode": false,
            "stable_volume_enabled": false,
            "continue_watching_enabled": true,
            "ambient_mode_enabled": true,
            "mono_mix_enabled": false,
            "incognito_mode": false,
            "auto_pip_enabled": true,
            "eq_preset": EqPreset.off.rawValue,
            "playback_rate": 1.0,
            "preferred_quality": "hd720",
            "night_dimmer_level": 0.0,
            "speed_adaptive_volume": false,
            "shake_to_skip_enabled": false,
            "voice_time_interval_min": 0,
            "low_battery_voice_alert": true,
            "blocked_keywords": "",
            "blocked_count": 0,
            "bookmarks_json": "[]",
            "queue_json": "[]",
            "quick_ride_playlists_json": AppPrefs.defaultRidePlaylistsJson,
            "last_url": "https://m.youtube.com/",
            "bubble_edge_right": true,
            "bubble_y_fraction": 0.72
        ])
    }

    private static let defaultRidePlaylistsJson: String = {
        let items = [
            RidePlaylist(name: "Lofi Chill Đi Đêm", url: "https://m.youtube.com/results?search_query=lofi+chill+mix"),
            RidePlaylist(name: "Nhạc Remix Sôi Động", url: "https://m.youtube.com/results?search_query=nhac+remix+cuc+cang"),
            RidePlaylist(name: "YouTube Music", url: "https://music.youtube.com/")
        ]
        return BookmarkAndQueueStore.serializeRidePlaylists(items)
    }()

    var adBlockEnabled: Bool {
        get { defaults.bool(forKey: "ad_block_enabled") }
        set { defaults.set(newValue, forKey: "ad_block_enabled"); objectWillChange.send() }
    }
    var sponsorBlockEnabled: Bool {
        get { defaults.bool(forKey: "sponsor_block_enabled") }
        set { defaults.set(newValue, forKey: "sponsor_block_enabled"); objectWillChange.send() }
    }
    var rydEnabled: Bool {
        get { defaults.bool(forKey: "ryd_enabled") }
        set { defaults.set(newValue, forKey: "ryd_enabled"); objectWillChange.send() }
    }
    var backgroundPlayEnabled: Bool {
        get { defaults.bool(forKey: "background_play_enabled") }
        set { defaults.set(newValue, forKey: "background_play_enabled"); objectWillChange.send() }
    }
    var autoNextEnabled: Bool {
        get { defaults.bool(forKey: "auto_next_enabled") }
        set { defaults.set(newValue, forKey: "auto_next_enabled"); objectWillChange.send() }
    }
    var amoledBlackEnabled: Bool {
        get { defaults.bool(forKey: "amoled_black_enabled") }
        set { defaults.set(newValue, forKey: "amoled_black_enabled"); objectWillChange.send() }
    }
    var hideShortsEnabled: Bool {
        get { defaults.bool(forKey: "hide_shorts_enabled") }
        set { defaults.set(newValue, forKey: "hide_shorts_enabled"); objectWillChange.send() }
    }
    var hideCommentsEnabled: Bool {
        get { defaults.bool(forKey: "hide_comments_enabled") }
        set { defaults.set(newValue, forKey: "hide_comments_enabled"); objectWillChange.send() }
    }
    var hideEndCardsEnabled: Bool {
        get { defaults.bool(forKey: "hide_end_cards_enabled") }
        set { defaults.set(newValue, forKey: "hide_end_cards_enabled"); objectWillChange.send() }
    }
    var audioOnlyMode: Bool {
        get { defaults.bool(forKey: "audio_only_mode") }
        set { defaults.set(newValue, forKey: "audio_only_mode"); objectWillChange.send() }
    }
    var stableVolumeEnabled: Bool {
        get { defaults.bool(forKey: "stable_volume_enabled") }
        set { defaults.set(newValue, forKey: "stable_volume_enabled"); objectWillChange.send() }
    }
    var continueWatchingEnabled: Bool {
        get { defaults.bool(forKey: "continue_watching_enabled") }
        set { defaults.set(newValue, forKey: "continue_watching_enabled"); objectWillChange.send() }
    }
    var ambientModeEnabled: Bool {
        get { defaults.bool(forKey: "ambient_mode_enabled") }
        set { defaults.set(newValue, forKey: "ambient_mode_enabled"); objectWillChange.send() }
    }
    var monoMixEnabled: Bool {
        get { defaults.bool(forKey: "mono_mix_enabled") }
        set { defaults.set(newValue, forKey: "mono_mix_enabled"); objectWillChange.send() }
    }
    var incognitoMode: Bool {
        get { defaults.bool(forKey: "incognito_mode") }
        set { defaults.set(newValue, forKey: "incognito_mode"); objectWillChange.send() }
    }
    var autoPipEnabled: Bool {
        get { defaults.bool(forKey: "auto_pip_enabled") }
        set { defaults.set(newValue, forKey: "auto_pip_enabled"); objectWillChange.send() }
    }
    var eqPreset: Int {
        get { defaults.integer(forKey: "eq_preset") }
        set { defaults.set(newValue, forKey: "eq_preset"); objectWillChange.send() }
    }
    var playbackRate: Double {
        get { let v = defaults.double(forKey: "playback_rate"); return v > 0 ? v : 1.0 }
        set { defaults.set(min(3.0, max(0.25, newValue)), forKey: "playback_rate"); objectWillChange.send() }
    }
    var preferredQuality: String {
        get { defaults.string(forKey: "preferred_quality") ?? "hd720" }
        set { defaults.set(newValue, forKey: "preferred_quality"); objectWillChange.send() }
    }
    var nightDimmerLevel: Double {
        get { defaults.double(forKey: "night_dimmer_level") }
        set { defaults.set(min(0.85, max(0.0, newValue)), forKey: "night_dimmer_level"); objectWillChange.send() }
    }
    var speedAdaptiveVolume: Bool {
        get { defaults.bool(forKey: "speed_adaptive_volume") }
        set { defaults.set(newValue, forKey: "speed_adaptive_volume"); objectWillChange.send() }
    }
    var shakeToSkipEnabled: Bool {
        get { defaults.bool(forKey: "shake_to_skip_enabled") }
        set { defaults.set(newValue, forKey: "shake_to_skip_enabled"); objectWillChange.send() }
    }
    var voiceTimeIntervalMin: Int {
        get { defaults.integer(forKey: "voice_time_interval_min") }
        set { defaults.set(newValue, forKey: "voice_time_interval_min"); objectWillChange.send() }
    }
    var lowBatteryVoiceAlert: Bool {
        get { defaults.bool(forKey: "low_battery_voice_alert") }
        set { defaults.set(newValue, forKey: "low_battery_voice_alert"); objectWillChange.send() }
    }
    var blockedKeywords: String {
        get { defaults.string(forKey: "blocked_keywords") ?? "" }
        set { defaults.set(newValue, forKey: "blocked_keywords"); objectWillChange.send() }
    }
    var blockedCount: Int {
        get { defaults.integer(forKey: "blocked_count") }
        set { defaults.set(newValue, forKey: "blocked_count"); objectWillChange.send() }
    }
    var bookmarksJson: String {
        get { defaults.string(forKey: "bookmarks_json") ?? "[]" }
        set { defaults.set(newValue, forKey: "bookmarks_json"); objectWillChange.send() }
    }
    var queueJson: String {
        get { defaults.string(forKey: "queue_json") ?? "[]" }
        set { defaults.set(newValue, forKey: "queue_json"); objectWillChange.send() }
    }
    var quickRidePlaylistsJson: String {
        get { defaults.string(forKey: "quick_ride_playlists_json") ?? AppPrefs.defaultRidePlaylistsJson }
        set { defaults.set(newValue, forKey: "quick_ride_playlists_json"); objectWillChange.send() }
    }
    var lastUrl: String {
        get { defaults.string(forKey: "last_url") ?? "https://m.youtube.com/" }
        set { defaults.set(newValue, forKey: "last_url") }
    }
    var bubbleEdgeRight: Bool {
        get { defaults.bool(forKey: "bubble_edge_right") }
        set { defaults.set(newValue, forKey: "bubble_edge_right"); objectWillChange.send() }
    }
    var bubbleYFraction: Double {
        get {
            let v = defaults.double(forKey: "bubble_y_fraction")
            return v > 0 ? min(0.88, max(0.12, v)) : 0.72
        }
        set { defaults.set(min(0.88, max(0.12, newValue)), forKey: "bubble_y_fraction"); objectWillChange.send() }
    }

    func toJsConfigJson() -> String {
        let dict: [String: Any] = [
            "adBlock": adBlockEnabled,
            "sponsorBlock": sponsorBlockEnabled,
            "backgroundPlay": backgroundPlayEnabled,
            "autoNext": autoNextEnabled,
            "amoledBlack": amoledBlackEnabled,
            "hideShorts": hideShortsEnabled,
            "hideComments": hideCommentsEnabled,
            "hideEndCards": hideEndCardsEnabled,
            "audioOnly": audioOnlyMode,
            "stableVolume": stableVolumeEnabled,
            "continueWatching": continueWatchingEnabled && !incognitoMode,
            "ambientMode": ambientModeEnabled,
            "monoMix": monoMixEnabled,
            "eqPreset": eqPreset,
            "playbackRate": playbackRate,
            "preferredQuality": preferredQuality,
            "blockedKeywords": blockedKeywords
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: dict),
              let json = String(data: data, encoding: .utf8) else { return "{}" }
        return json
    }

    func exportAllToJson() -> String {
        let dict: [String: Any] = [
            "ad_block_enabled": adBlockEnabled,
            "sponsor_block_enabled": sponsorBlockEnabled,
            "ryd_enabled": rydEnabled,
            "background_play_enabled": backgroundPlayEnabled,
            "auto_next_enabled": autoNextEnabled,
            "amoled_black_enabled": amoledBlackEnabled,
            "hide_shorts_enabled": hideShortsEnabled,
            "hide_comments_enabled": hideCommentsEnabled,
            "hide_end_cards_enabled": hideEndCardsEnabled,
            "audio_only_mode": audioOnlyMode,
            "stable_volume_enabled": stableVolumeEnabled,
            "continue_watching_enabled": continueWatchingEnabled,
            "ambient_mode_enabled": ambientModeEnabled,
            "mono_mix_enabled": monoMixEnabled,
            "auto_pip_enabled": autoPipEnabled,
            "eq_preset": eqPreset,
            "playback_rate": playbackRate,
            "preferred_quality": preferredQuality,
            "blocked_keywords": blockedKeywords,
            "bookmarks_json": bookmarksJson,
            "queue_json": queueJson,
            "quick_ride_playlists_json": quickRidePlaylistsJson
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: dict, options: [.prettyPrinted]),
              let json = String(data: data, encoding: .utf8) else { return "{}" }
        return json
    }

    func importAllFromJson(_ json: String) -> Bool {
        guard let data = json.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return false
        }
        if let v = obj["ad_block_enabled"] as? Bool { adBlockEnabled = v }
        if let v = obj["sponsor_block_enabled"] as? Bool { sponsorBlockEnabled = v }
        if let v = obj["ryd_enabled"] as? Bool { rydEnabled = v }
        if let v = obj["background_play_enabled"] as? Bool { backgroundPlayEnabled = v }
        if let v = obj["auto_next_enabled"] as? Bool { autoNextEnabled = v }
        if let v = obj["amoled_black_enabled"] as? Bool { amoledBlackEnabled = v }
        if let v = obj["hide_shorts_enabled"] as? Bool { hideShortsEnabled = v }
        if let v = obj["hide_comments_enabled"] as? Bool { hideCommentsEnabled = v }
        if let v = obj["hide_end_cards_enabled"] as? Bool { hideEndCardsEnabled = v }
        if let v = obj["audio_only_mode"] as? Bool { audioOnlyMode = v }
        if let v = obj["stable_volume_enabled"] as? Bool { stableVolumeEnabled = v }
        if let v = obj["continue_watching_enabled"] as? Bool { continueWatchingEnabled = v }
        if let v = obj["ambient_mode_enabled"] as? Bool { ambientModeEnabled = v }
        if let v = obj["mono_mix_enabled"] as? Bool { monoMixEnabled = v }
        if let v = obj["auto_pip_enabled"] as? Bool { autoPipEnabled = v }
        if let v = obj["eq_preset"] as? Int { eqPreset = v }
        if let v = obj["playback_rate"] as? Double { playbackRate = v }
        if let v = obj["preferred_quality"] as? String { preferredQuality = v }
        if let v = obj["blocked_keywords"] as? String { blockedKeywords = v }
        if let v = obj["bookmarks_json"] as? String { bookmarksJson = v }
        if let v = obj["queue_json"] as? String { queueJson = v }
        if let v = obj["quick_ride_playlists_json"] as? String { quickRidePlaylistsJson = v }
        return true
    }
}
