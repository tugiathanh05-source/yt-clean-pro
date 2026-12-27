import SwiftUI
import UniformTypeIdentifiers
import WebKit

struct JsonBackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var text: String

    init(text: String = "{}") {
        self.text = text
    }

    init(configuration: ReadConfiguration) throws {
        if let data = configuration.file.regularFileContents,
           let str = String(data: data, encoding: .utf8) {
            text = str
        } else {
            text = "{}"
        }
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

@main
struct YTCleanProApp: App {
    @StateObject private var prefs = AppPrefs()
    @StateObject private var store = WebPlayerStore()
    @StateObject private var sleepTimer = SleepTimerManager()
    @StateObject private var speedController = SpeedVolumeController()
    @State private var audioSession = AudioSessionManager()
    @State private var voiceAnnouncer = VoiceAnnouncerManager()
    @State private var shakeDetector = ShakeDetector()

    var body: some Scene {
        WindowGroup {
            RootShellView(
                prefs: prefs,
                store: store,
                sleepTimer: sleepTimer,
                speedController: speedController,
                audioSession: audioSession,
                voiceAnnouncer: voiceAnnouncer,
                shakeDetector: shakeDetector
            )
            .preferredColorScheme(.dark)
            .onOpenURL { url in
                store.loadUrl(url.absoluteString)
            }
        }
    }
}

struct RootShellView: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    @ObservedObject var sleepTimer: SleepTimerManager
    @ObservedObject var speedController: SpeedVolumeController
    let audioSession: AudioSessionManager
    let voiceAnnouncer: VoiceAnnouncerManager
    let shakeDetector: ShakeDetector

    @State private var activeTab: AppTab = .home
    @State private var isBrowsingMinimized = false
    @State private var minimizedVideoUrl: String = ""
    @State private var showDashboard = false
    @State private var showFullPlayer = false
    @State private var fullPlayerInitialTab = 0
    @State private var showPocketLock = false

    @State private var showSleepDialog = false
    @State private var showEqDialog = false
    @State private var showABDialog = false
    @State private var showKeywordAlert = false
    @State private var keywordInput = ""
    @State private var showAddPlaylistAlert = false
    @State private var playlistNameInput = ""
    @State private var playlistUrlInput = ""
    @State private var showExporter = false
    @State private var showImporter = false
    @State private var exportDoc = JsonBackupDocument()

    var body: some View {
        GeometryReader { geo in
            ZStack {
                VStack(spacing: 0) {
                    TopBarView(
                        prefs: prefs,
                        store: store,
                        sleepTimer: sleepTimer,
                        onOpenHome: {
                            activeTab = .home
                            store.loadUrl("https://m.youtube.com/")
                        },
                        onOpenSleepTimer: { showSleepDialog = true },
                        onAccountTap: {
                            if store.isSignedIn { store.loadUrl("https://m.youtube.com/feed/library") }
                            else { store.openGoogleSignInSheet() }
                        }
                    )

                    ZStack {
                        CleanWebViewRepresentable(store: store, initialUrl: prefs.incognitoMode ? "https://m.youtube.com/" : prefs.lastUrl)
                            .opacity((activeTab == .home || activeTab == .music) ? 1 : 0)
                            .allowsHitTesting(activeTab == .home || activeTab == .music)

                        if activeTab == .rider {
                            RiderTabView(
                                prefs: prefs,
                                store: store,
                                speedController: speedController,
                                onPrev: { handleMediaPrev() },
                                onNext: { handleMediaNext() },
                                onPocketCoolMode: { activatePocketCoolMode() },
                                onPocketLock: { showPocketLock = true },
                                onCycleDimmer: { cycleNightDimmer() },
                                onOpenAddPlaylist: {
                                    playlistNameInput = store.title
                                    playlistUrlInput = store.currentUrl
                                    showAddPlaylistAlert = true
                                }
                            )
                        } else if activeTab == .library {
                            LibraryTabView(prefs: prefs) { url in
                                activeTab = url.contains("music.youtube.com") ? .music : .home
                                store.loadUrl(url)
                            }
                        } else if activeTab == .settings {
                            SettingsTabView(
                                prefs: prefs,
                                store: store,
                                onEqDialog: { showEqDialog = true },
                                onSleepTimerDialog: { showSleepDialog = true },
                                onKeywordsDialog: {
                                    keywordInput = prefs.blockedKeywords
                                    showKeywordAlert = true
                                },
                                onExportJson: {
                                    exportDoc = JsonBackupDocument(text: prefs.exportAllToJson())
                                    showExporter = true
                                },
                                onImportJson: { showImporter = true }
                            )
                        }
                    }

                    if activeTab == .library || activeTab == .settings || (activeTab == .rider && store.isPlaying) || isBrowsingMinimized {
                        NativeMiniPlayerView(
                            store: store,
                            onExpand: {
                                if isBrowsingMinimized {
                                    isBrowsingMinimized = false
                                    if !minimizedVideoUrl.isEmpty { store.loadUrl(minimizedVideoUrl) }
                                } else {
                                    fullPlayerInitialTab = 0
                                    showFullPlayer = true
                                }
                            },
                            onPrev: { handleMediaPrev() },
                            onNext: { handleMediaNext() }
                        )
                    }

                    BottomNavBarView(activeTab: $activeTab) { tab in
                        activeTab = tab
                        if tab == .home { store.loadUrl("https://m.youtube.com/") }
                        else if tab == .music { store.loadUrl("https://music.youtube.com/") }
                    }
                }
                .background(YTTheme.bgAmoled)

                if !store.isAuthFlow && !showFullPlayer {
                    FloatingBubbleView(
                        prefs: prefs,
                        adCount: prefs.blockedCount,
                        isOpen: showDashboard,
                        containerSize: geo.size,
                        onTap: { withAnimation(.easeInOut(duration: 0.18)) { showDashboard.toggle() } }
                    )
                }

                if showDashboard {
                    FloatingDashboardOverlay(
                        prefs: prefs,
                        store: store,
                        sleepTimer: sleepTimer,
                        callbacks: DashboardActionCallbacks(
                            onMinimizeToggle: {
                                if isBrowsingMinimized {
                                    isBrowsingMinimized = false
                                    if !minimizedVideoUrl.isEmpty { store.loadUrl(minimizedVideoUrl) }
                                } else {
                                    minimizedVideoUrl = store.currentUrl
                                    isBrowsingMinimized = true
                                    store.loadUrl("https://m.youtube.com/")
                                }
                            },
                            onOpenShorts: {
                                activeTab = .home
                                store.loadUrl("https://m.youtube.com/shorts")
                            },
                            onOpenFullPlayer: { tabIdx in
                                fullPlayerInitialTab = tabIdx
                                showFullPlayer = true
                            },
                            onJumpAhead: {
                                store.evalJs("window.__YTCleanPro && window.__YTCleanPro.jumpAhead();")
                                store.showToast("⚡ Điểm hay (Jump Ahead)")
                            },
                            onPiP: {
                                store.evalJs("window.__YTCleanPro && window.__YTCleanPro.requestPiP();")
                            },
                            onABLoopDialog: { showABDialog = true },
                            onSleepTimerDialog: { showSleepDialog = true },
                            onEqDialog: { showEqDialog = true },
                            onPocketLock: { showPocketLock = true },
                            onPocketCoolMode: { activatePocketCoolMode() },
                            onSaveBookmark: { saveCurrentBookmark() },
                            onAddQueue: { addCurrentToQueue() },
                            onPrev: { handleMediaPrev() },
                            onNext: { handleSwitchAnotherVideo() },
                            onOpenAdvancedSettings: { activeTab = .settings },
                            onDismiss: { showDashboard = false }
                        )
                    )
                }

                if showFullPlayer {
                    FullMusicPlayerView(
                        prefs: prefs,
                        store: store,
                        initialTab: fullPlayerInitialTab,
                        onPrev: { handleMediaPrev() },
                        onNext: { handleSwitchAnotherVideo() },
                        onJumpAhead: {
                            store.evalJs("window.__YTCleanPro && window.__YTCleanPro.jumpAhead();")
                            store.showToast("⚡ Điểm hay (Jump Ahead)")
                        },
                        onEqDialog: { showEqDialog = true },
                        onSleepTimerDialog: { showSleepDialog = true },
                        onPocketLock: { showPocketLock = true },
                        onDismiss: { showFullPlayer = false }
                    )
                    .transition(.move(edge: .bottom))
                }

                if showPocketLock {
                    PocketRainLockOverlay {
                        showPocketLock = false
                        store.showToast("Đã mở khóa cảm ứng")
                    }
                }

                if prefs.nightDimmerLevel > 0.01 {
                    Color.black.opacity(prefs.nightDimmerLevel).ignoresSafeArea().allowsHitTesting(false)
                }

                if let toast = store.toastMessage {
                    VStack {
                        Spacer()
                        Text(toast)
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundColor(.white)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(Color.black.opacity(0.86))
                            .clipShape(Capsule())
                            .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))
                            .padding(.bottom, 86)
                    }
                    .allowsHitTesting(false)
                }
            }
        }
        .onAppear { wireManagers() }
        .onChange(of: prefs.speedAdaptiveVolume) { enabled in speedController.setEnabled(enabled) }
        .onChange(of: prefs.shakeToSkipEnabled) { enabled in shakeDetector.setEnabled(enabled) }
        .confirmationDialog("Hẹn giờ tự động tắt nhạc", isPresented: $showSleepDialog) {
            Button("15 phút") { sleepTimer.start(minutes: 15); store.showToast("Hẹn giờ tắt sau 15 phút") }
            Button("30 phút") { sleepTimer.start(minutes: 30); store.showToast("Hẹn giờ tắt sau 30 phút") }
            Button("45 phút") { sleepTimer.start(minutes: 45); store.showToast("Hẹn giờ tắt sau 45 phút") }
            Button("60 phút") { sleepTimer.start(minutes: 60); store.showToast("Hẹn giờ tắt sau 60 phút") }
            Button("Tắt hẹn giờ", role: .destructive) { sleepTimer.cancel(); store.showToast("Đã tắt hẹn giờ") }
            Button("Đóng", role: .cancel) {}
        }
        .confirmationDialog("Bộ Lọc Âm Thanh (WebAudio EQ)", isPresented: $showEqDialog) {
            ForEach(EqPreset.allCases) { preset in
                Button(preset.label) {
                    prefs.eqPreset = preset.rawValue
                    store.syncConfigToEngine()
                    store.showToast("Đã chọn: \(preset.label)")
                }
            }
            Button("Đóng", role: .cancel) {}
        }
        .confirmationDialog("Lặp đoạn A–B", isPresented: $showABDialog) {
            Button("Đặt điểm A (Bắt đầu)") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointA();"); store.showToast("Đã đặt điểm A") }
            Button("Đặt điểm B (Kết thúc)") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointB();"); store.showToast("Đã đặt điểm B — bắt đầu lặp") }
            Button("Xóa lặp A–B", role: .destructive) { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.clearLoop();"); store.showToast("Đã xóa lặp A–B") }
            Button("Đóng", role: .cancel) {}
        }
        .alert("Từ khóa chặn video", isPresented: $showKeywordAlert) {
            TextField("VD: shorts, quảng cáo, drama", text: $keywordInput)
            Button("Lưu") {
                prefs.blockedKeywords = keywordInput
                store.syncConfigToEngine()
            }
            Button("Hủy", role: .cancel) {}
        }
        .alert("Thêm Playlist Đi Đường", isPresented: $showAddPlaylistAlert) {
            TextField("Tên playlist", text: $playlistNameInput)
            TextField("URL YouTube / YT Music", text: $playlistUrlInput)
            Button("Thêm") {
                guard !playlistUrlInput.trimmingCharacters(in: .whitespaces).isEmpty else { return }
                var list = BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson)
                list.append(RidePlaylist(name: playlistNameInput.isEmpty ? "Playlist mới" : playlistNameInput, url: playlistUrlInput))
                prefs.quickRidePlaylistsJson = BookmarkAndQueueStore.serializeRidePlaylists(list)
            }
            Button("Hủy", role: .cancel) {}
        }
        .sheet(isPresented: Binding(get: { store.oauthWebView != nil }, set: { if !$0 { store.closeOAuthSheetAndSync(forceReloadMain: store.isSignedIn) } })) {
            if let authWv = store.oauthWebView {
                OAuthWebSheetView(
                    webView: authWv,
                    popupWebView: store.oauthPopupWebView,
                    statusText: store.oauthStatusText,
                    onReload: { store.reloadOAuthSheet() },
                    onResetSession: { store.resetOAuthSessionCookies() },
                    onDismissPopup: { store.oauthPopupWebView = nil },
                    onClose: { store.closeOAuthSheetAndSync(forceReloadMain: true) }
                )
            }
        }
        .fileExporter(isPresented: $showExporter, document: exportDoc, contentType: .json, defaultFilename: "yt-clean-pro-backup") { res in
            if case .success = res { store.showToast("Đã xuất JSON cấu hình") }
        }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: [.json]) { res in
            if case .success(let url) = res,
               url.startAccessingSecurityScopedResource() {
                defer { url.stopAccessingSecurityScopedResource() }
                if let str = try? String(contentsOf: url, encoding: .utf8), prefs.importAllFromJson(str) {
                    store.syncConfigToEngine()
                    store.showToast("Đã khôi phục cấu hình thành công!")
                }
            }
        }
    }

    private func wireManagers() {
        store.attach(prefs: prefs, audioSession: audioSession)
        audioSession.configureSessionAndRemoteCommands()
        audioSession.onRemotePlay = { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.play();") }
        audioSession.onRemotePause = { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.pause();") }
        audioSession.onRemoteToggle = { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause();") }
        audioSession.onRemoteNext = { handleMediaNext() }
        audioSession.onRemotePrev = { handleMediaPrev() }
        audioSession.onRemoteSeekTo = { sec in store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekTo(\(Int(sec)));") }
        audioSession.onExternalInterruptChanged = { active, resume in
            store.setExternalInterrupt(active, resumeOnClear: resume)
        }

        sleepTimer.onVolumeScale = { scale in
            store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale(\(scale));")
        }
        sleepTimer.onFinished = {
            store.evalJs("window.__YTCleanPro && window.__YTCleanPro.pause();")
            store.showToast("Đã hết hẹn giờ — tự động tạm dừng")
        }

        shakeDetector.onShake = {
            handleMediaNext()
            store.showToast("Lắc máy — Qua bài")
        }
        shakeDetector.setEnabled(prefs.shakeToSkipEnabled)
        speedController.setEnabled(prefs.speedAdaptiveVolume)
        voiceAnnouncer.configure(intervalMin: prefs.voiceTimeIntervalMin, lowBatteryAlert: prefs.lowBatteryVoiceAlert)
    }

    private func handleMediaNext() {
        let queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        if queue.count > 1,
           let idx = queue.firstIndex(where: { $0.url == store.currentUrl || (!store.videoId.isEmpty && $0.url.contains(store.videoId)) }) {
            let nextItem = queue[(idx + 1) % queue.count]
            store.loadUrl(nextItem.url)
            store.showToast("Tiếp theo: \(nextItem.title)")
            return
        }
        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.nextTrack();")
    }

    private func handleSwitchAnotherVideo() {
        let queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        if queue.count > 1,
           let idx = queue.firstIndex(where: { $0.url == store.currentUrl || (!store.videoId.isEmpty && $0.url.contains(store.videoId)) }) {
            let nextItem = queue[(idx + 1) % queue.count]
            store.loadUrl(nextItem.url)
            store.showToast("Video khác: \(nextItem.title)")
            return
        }
        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.switchAnotherVideo();")
        store.showToast("Đang chuyển sang video khác")
    }

    private func handleMediaPrev() {
        let queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        if queue.count > 1,
           let idx = queue.firstIndex(where: { $0.url == store.currentUrl || (!store.videoId.isEmpty && $0.url.contains(store.videoId)) }) {
            let prevIdx = idx - 1 < 0 ? queue.count - 1 : idx - 1
            let prevItem = queue[prevIdx]
            store.loadUrl(prevItem.url)
            store.showToast("Quay lại bài: \(prevItem.title)")
            return
        }
        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.prevTrack();")
    }

    private func saveCurrentBookmark() {
        var list = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
        list.insert(
            VideoBookmark(
                title: store.title,
                url: store.currentUrl,
                timestampSec: Int(store.positionMs / 1000),
                createdAtMs: Int64(Date().timeIntervalSince1970 * 1000)
            ),
            at: 0
        )
        prefs.bookmarksJson = BookmarkAndQueueStore.serializeBookmarks(list)
        store.showToast("Đã lưu mốc video lúc \(store.positionMs / 1000)s")
    }

    private func addCurrentToQueue() {
        var list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        if !list.contains(where: { $0.url == store.currentUrl }) {
            list.append(QueueItem(title: store.title, url: store.currentUrl, channel: store.channel))
            prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
        }
        store.showToast("Đã thêm vào Hàng chờ (\(list.count))")
    }

    private func activatePocketCoolMode() {
        prefs.audioOnlyMode = true
        prefs.amoledBlackEnabled = true
        prefs.monoMixEnabled = true
        prefs.backgroundPlayEnabled = true
        prefs.eqPreset = EqPreset.windRider.rawValue
        store.syncConfigToEngine()
        showPocketLock = true
        store.showToast("Đã bật Bỏ Túi Mát Máy (Audio + Mono 1 Tai + EQ Chống gió)")
    }

    private func cycleNightDimmer() {
        if prefs.nightDimmerLevel < 0.2 { prefs.nightDimmerLevel = 0.45 }
        else if prefs.nightDimmerLevel < 0.6 { prefs.nightDimmerLevel = 0.70 }
        else { prefs.nightDimmerLevel = 0.0 }
        store.showToast(prefs.nightDimmerLevel == 0 ? "Đã tắt Giảm chói" : "Giảm chói: \(Int(prefs.nightDimmerLevel * 100))%")
    }
}

struct OAuthWebSheetView: View {
    let webView: WKWebView
    let popupWebView: WKWebView?
    let statusText: String
    let onReload: () -> Void
    let onResetSession: () -> Void
    let onDismissPopup: () -> Void
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Button(action: onClose) {
                    Text("✕ Quay lại")
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundColor(YTTheme.accentGreen)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(YTTheme.surfaceCard)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(YTTheme.accentGreen, lineWidth: 1))
                }

                Text(statusText)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity)

                Button(action: onReload) {
                    Text("Thử lại")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 6)
                        .background(YTTheme.surfaceCard)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))
                }

                Button(action: onResetSession) {
                    Text("Phiên mới")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(.yellow)
                        .padding(.horizontal, 9)
                        .padding(.vertical, 6)
                        .background(YTTheme.surfaceCard)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(Color.yellow.opacity(0.6), lineWidth: 1))
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 9)
            .background(YTTheme.bgSurface)
            .overlay(Rectangle().fill(YTTheme.divider).frame(height: 1), alignment: .bottom)

            ZStack {
                WebViewContainer(webView: webView)
                if let pop = popupWebView {
                    VStack(spacing: 0) {
                        HStack {
                            Text("Cửa sổ xác thực Google")
                                .font(.system(size: 12.5, weight: .bold))
                                .foregroundColor(.white)
                            Spacer()
                            Button("Đóng cửa sổ", action: onDismissPopup)
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(YTTheme.accentRedSoft)
                        }
                        .padding(10)
                        .background(YTTheme.bgSurface)
                        WebViewContainer(webView: pop)
                    }
                }
            }
        }
        .background(YTTheme.bgAmoled)
    }
}

private struct WebViewContainer: UIViewRepresentable {
    let webView: WKWebView
    func makeUIView(context: Context) -> WKWebView { webView }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
