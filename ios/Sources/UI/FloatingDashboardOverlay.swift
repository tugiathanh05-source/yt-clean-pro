import SwiftUI

struct DashboardActionCallbacks {
    var onMinimizeToggle: () -> Void
    var onOpenShorts: () -> Void
    var onOpenFullPlayer: (Int) -> Void
    var onJumpAhead: () -> Void
    var onPiP: () -> Void
    var onABLoopDialog: () -> Void
    var onSleepTimerDialog: () -> Void
    var onEqDialog: () -> Void
    var onPocketLock: () -> Void
    var onPocketCoolMode: () -> Void
    var onSaveBookmark: () -> Void
    var onAddQueue: () -> Void
    var onPrev: () -> Void
    var onNext: () -> Void
    var onOpenAdvancedSettings: () -> Void
    var onDismiss: () -> Void
}

struct FloatingDashboardOverlay: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    @ObservedObject var sleepTimer: SleepTimerManager
    let callbacks: DashboardActionCallbacks

    @State private var selectedTab: Int = 0
    private let tabTitles = ["Điều khiển", "Hàng chờ", "Lời bài hát", "Cài đặt"]
    private let speeds: [Double] = [0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0]
    private let qualities: [(String, String)] = [
        ("auto", "Tự động"), ("hd1080", "1080p"), ("hd720", "720p"), ("large", "480p"), ("medium", "360p")
    ]

    var body: some View {
        ZStack {
            Color.black.opacity(0.55)
                .ignoresSafeArea()
                .onTapGesture { callbacks.onDismiss() }

            VStack(spacing: 0) {
                headerBar
                quickNavStrip
                tabBar
                Divider().background(YTTheme.divider)
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 10) {
                        if selectedTab == 0 { controlsPane }
                        else if selectedTab == 1 { queuePane }
                        else if selectedTab == 2 { lyricsPane }
                        else { settingsPane }
                    }
                    .padding(14)
                }
            }
            .frame(maxWidth: 440, maxHeight: 590)
            .background(
                ZStack(alignment: .top) {
                    Color(red: 17/255, green: 17/255, blue: 22/255)
                    RadialGradient(
                        colors: [YTTheme.accentRed.opacity(0.24), .clear],
                        center: .top,
                        startRadius: 10,
                        endRadius: 220
                    )
                }
            )
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .stroke(Color.white.opacity(0.14), lineWidth: 1)
            )
            .padding(.horizontal, 14)
        }
    }

    private var headerBar: some View {
        HStack(spacing: 8) {
            ZStack {
                RoundedRectangle(cornerRadius: 8).fill(YTTheme.accentRed)
                Image(systemName: "play.fill").font(.system(size: 11, weight: .bold)).foregroundColor(.white)
            }
            .frame(width: 26, height: 22)

            Text("YT Clean Premium")
                .font(.system(size: 15, weight: .heavy))
                .foregroundColor(.white)

            Spacer()

            if let rem = SleepTimerManager.formatRemaining(sleepTimer.remainingMs) {
                Text(rem)
                    .font(.system(size: 10.5, weight: .bold))
                    .foregroundColor(.yellow)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(Color.yellow.opacity(0.16))
                    .clipShape(Capsule())
            }

            Text("\(prefs.blockedCount) chặn")
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(.white)
                .padding(.horizontal, 9)
                .padding(.vertical, 4)
                .background(YTTheme.accentGreen)
                .clipShape(Capsule())

            Button(action: callbacks.onDismiss) {
                Image(systemName: "xmark")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(YTTheme.textSecondary)
                    .frame(width: 28, height: 28)
                    .background(YTTheme.surfaceMuted)
                    .clipShape(Circle())
            }
        }
        .padding(.horizontal, 14)
        .padding(.top, 12)
        .padding(.bottom, 8)
    }

    private var quickNavStrip: some View {
        HStack(spacing: 6) {
            navChip("← Lùi") { store.goBack() }
            navChip("→ Tiến") { store.goForward() }
            navChip("↻ Tải lại") { store.reload() }
            navChip("Thu nhỏ") { callbacks.onMinimizeToggle(); callbacks.onDismiss() }
            navChip("Shorts") { callbacks.onOpenShorts(); callbacks.onDismiss() }
        }
        .padding(.horizontal, 14)
        .padding(.bottom, 8)
    }

    private func navChip(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11, weight: .semibold))
                .foregroundColor(YTTheme.textPrimary)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 6)
                .background(YTTheme.surfaceCard)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))
        }
    }

    private var tabBar: some View {
        HStack(spacing: 4) {
            ForEach(0..<tabTitles.count, id: \.self) { idx in
                Button { selectedTab = idx } label: {
                    Text(tabTitles[idx])
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(selectedTab == idx ? .white : YTTheme.textSecondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(selectedTab == idx ? Color.white.opacity(0.14) : Color.clear)
                        .clipShape(RoundedRectangle(cornerRadius: 9))
                }
            }
        }
        .padding(4)
        .background(Color.white.opacity(0.05))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.horizontal, 14)
        .padding(.bottom, 8)
    }

    private var controlsPane: some View {
        VStack(alignment: .leading, spacing: 10) {
            // Now Playing Card
            VStack(spacing: 9) {
                HStack(spacing: 10) {
                    AsyncImage(url: URL(string: store.videoId.isEmpty ? "" : "https://i.ytimg.com/vi/\(store.videoId)/mqdefault.jpg")) { phase in
                        if let image = phase.image {
                            image.resizable().scaledToFill()
                        } else {
                            Color.black.overlay(Image(systemName: "music.note").foregroundColor(.gray))
                        }
                    }
                    .frame(width: 68, height: 42)
                    .clipShape(RoundedRectangle(cornerRadius: 8))

                    VStack(alignment: .leading, spacing: 2) {
                        Text(store.title)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                            .lineLimit(1)
                        Text("\(store.channel) • \(YTTheme.formatClock(store.positionMs)) / \(YTTheme.formatClock(store.durationMs))")
                            .font(.system(size: 11))
                            .foregroundColor(YTTheme.textSecondary)
                            .lineLimit(1)
                    }
                    Spacer()
                }

                GeometryReader { geo in
                    let pct = store.durationMs > 0 ? min(1.0, max(0.0, Double(store.positionMs) / Double(store.durationMs))) : 0.0
                    ZStack(alignment: .leading) {
                        RoundedRectangle(cornerRadius: 2).fill(Color.white.opacity(0.12))
                        RoundedRectangle(cornerRadius: 2).fill(YTTheme.accentRed).frame(width: geo.size.width * pct)
                    }
                }
                .frame(height: 4)

                HStack(spacing: 6) {
                    transportBtn("⟲ 10s") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy(-10)") }
                    transportBtn(store.isPlaying ? "⏸ Dừng" : "▶ Phát") {
                        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()")
                    }
                    transportBtn("10s ⟳") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy(10)") }
                    transportBtn("Tiếp ▶|") { callbacks.onNext() }
                }

                Button {
                    callbacks.onDismiss()
                    callbacks.onOpenFullPlayer(0)
                } label: {
                    Text("♪ Mở Trình phát Nhạc Toàn màn hình")
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(LinearGradient(colors: [YTTheme.accentRed, Color(red: 0.72, green: 0, blue: 0.16)], startPoint: .leading, endPoint: .trailing))
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }
            }
            .padding(12)
            .background(YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(YTTheme.border, lineWidth: 1))

            // 4-Column Feature Grid
            let columns = Array(repeating: GridItem(.flexible(), spacing: 6), count: 4)
            LazyVGrid(columns: columns, spacing: 6) {
                featureTile("⚡ Điểm hay", active: false) { callbacks.onJumpAhead() }
                featureTile("Popup PiP", active: false) { callbacks.onPiP(); callbacks.onDismiss() }
                featureTile("Chỉ Audio", active: prefs.audioOnlyMode) {
                    prefs.audioOnlyMode.toggle()
                    store.syncConfigToEngine()
                    store.showToast(prefs.audioOnlyMode ? "Đã bật Chỉ nghe Audio" : "Đã bật lại Video")
                }
                featureTile("Âm chuẩn", active: prefs.stableVolumeEnabled) {
                    prefs.stableVolumeEnabled.toggle()
                    store.syncConfigToEngine()
                    store.showToast(prefs.stableVolumeEnabled ? "Đã bật Cân bằng âm lượng" : "Đã tắt Âm chuẩn")
                }
                featureTile("Lặp A–B", active: false) { callbacks.onABLoopDialog() }
                featureTile("Hẹn giờ", active: sleepTimer.isActive) { callbacks.onSleepTimerDialog() }
                featureTile("Phụ đề CC", active: false) { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.toggleCaptions()") }
                featureTile("Chụp ảnh", active: false) { store.captureCleanSnapshot() }
                featureTile("Lưu mốc", active: false) { callbacks.onSaveBookmark() }
                featureTile("+ Hàng chờ", active: false) { callbacks.onAddQueue() }
                featureTile(EqPreset(rawValue: prefs.eqPreset)?.shortLabel ?? "EQ Hi-Fi", active: prefs.eqPreset != 0) { callbacks.onEqDialog() }
                featureTile("Mono 1 Tai", active: prefs.monoMixEnabled) {
                    prefs.monoMixEnabled.toggle()
                    store.syncConfigToEngine()
                    store.showToast(prefs.monoMixEnabled ? "Đã bật Nghe 1 Tai (Mono L+R)" : "Đã chuyển về Stereo")
                }
            }

            HStack(spacing: 8) {
                featureTile("Khóa Túi Đi Mưa", active: false) { callbacks.onDismiss(); callbacks.onPocketLock() }
                featureTile("Bỏ túi Mát máy (1 Chạm)", active: false) { callbacks.onDismiss(); callbacks.onPocketCoolMode() }
            }

            sectionHeader("TỐC ĐỘ PHÁT")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    ForEach(speeds, id: \.self) { rate in
                        let sel = abs(prefs.playbackRate - rate) < 0.01
                        Button {
                            prefs.playbackRate = rate
                            store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setPlaybackRate(\(rate));")
                        } label: {
                            Text(String(format: "%gx", rate))
                                .font(.system(size: 11.5, weight: .bold))
                                .foregroundColor(sel ? YTTheme.bgAmoled : YTTheme.textSecondary)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 6)
                                .background(sel ? Color.white : YTTheme.surfaceCard)
                                .clipShape(RoundedRectangle(cornerRadius: 9))
                                .overlay(RoundedRectangle(cornerRadius: 9).stroke(YTTheme.border, lineWidth: sel ? 0 : 1))
                        }
                    }
                }
            }

            sectionHeader("CHẤT LƯỢNG VIDEO / ÂM THANH")
            HStack(spacing: 6) {
                ForEach(qualities, id: \.0) { code, label in
                    let sel = prefs.preferredQuality == code
                    Button {
                        prefs.preferredQuality = code
                        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setQuality('\(code)');")
                    } label: {
                        Text(label)
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(sel ? YTTheme.bgAmoled : YTTheme.textSecondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(sel ? Color.white : YTTheme.surfaceCard)
                            .clipShape(RoundedRectangle(cornerRadius: 9))
                            .overlay(RoundedRectangle(cornerRadius: 9).stroke(YTTheme.border, lineWidth: sel ? 0 : 1))
                    }
                }
            }
        }
    }

    private var queuePane: some View {
        let queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        let bookmarks = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                sectionHeader("HÀNG CHỜ PHÁT (\(queue.count))")
                Spacer()
                if !queue.isEmpty {
                    Button("Xóa hết") { prefs.queueJson = "[]" }
                        .font(.system(size: 11.5, weight: .bold))
                        .foregroundColor(YTTheme.accentRedSoft)
                }
            }

            if queue.isEmpty {
                mutedBox("Chưa có bài trong Hàng chờ — bấm \"+ Hàng chờ\" để thêm.")
            } else {
                ForEach(Array(queue.enumerated()), id: \.offset) { idx, item in
                    HStack(spacing: 8) {
                        Button {
                            store.loadUrl(item.url)
                            callbacks.onDismiss()
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(idx + 1). \(item.title)").font(.system(size: 12.5, weight: .bold)).foregroundColor(.white).lineLimit(1)
                                Text(item.channel).font(.system(size: 11)).foregroundColor(YTTheme.textSecondary).lineLimit(1)
                            }
                            Spacer()
                        }
                        if idx > 0 {
                            miniSqBtn("↑") {
                                var copy = queue
                                copy.swapAt(idx, idx - 1)
                                prefs.queueJson = BookmarkAndQueueStore.serializeQueue(copy)
                            }
                        }
                        miniSqBtn("✕") {
                            var copy = queue
                            copy.remove(at: idx)
                            prefs.queueJson = BookmarkAndQueueStore.serializeQueue(copy)
                        }
                    }
                    .padding(10)
                    .background(YTTheme.surfaceCard)
                    .clipShape(RoundedRectangle(cornerRadius: 11))
                }
            }

            sectionHeader("MỐC VIDEO ĐÃ LƯU (\(bookmarks.count))")
            if bookmarks.isEmpty {
                mutedBox("Chưa có mốc video nào.")
            } else {
                ForEach(Array(bookmarks.prefix(8))) { b in
                    Button {
                        let sep = b.url.contains("?") ? "&" : "?"
                        store.loadUrl("\(b.url)\(sep)t=\(b.timestampSec)s")
                        callbacks.onDismiss()
                    } label: {
                        HStack {
                            Text("⏱ \(b.title) (@\(b.timestampSec)s)")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(YTTheme.textPrimary)
                                .lineLimit(1)
                            Spacer()
                        }
                        .padding(10)
                        .background(YTTheme.surfaceCard)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
            }
        }
    }

    private var lyricsPane: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Đang phát: \(store.title)")
                .font(.system(size: 13.5, weight: .bold))
                .foregroundColor(.white)
            Text("Mở tab Lời bài hát đồng bộ thời gian thực (lrclib.net) trong Trình phát Nhạc Toàn màn hình để hát theo và chạm vào từng câu để tua.")
                .font(.system(size: 12))
                .foregroundColor(YTTheme.textSecondary)

            Button {
                callbacks.onDismiss()
                callbacks.onOpenFullPlayer(1)
            } label: {
                Text("♪ Mở Lời bài hát Đồng bộ (LRC)")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 11)
                    .background(YTTheme.accentRed)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            Button {
                callbacks.onDismiss()
                store.searchYouTube("\(store.title) lyrics")
            } label: {
                Text("Tìm lời bài hát trên YouTube")
                    .font(.system(size: 12.5, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(YTTheme.surfaceCard)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(YTTheme.border, lineWidth: 1))
            }
        }
    }

    private var settingsPane: some View {
        VStack(spacing: 8) {
            dashSwitch("Chặn quảng cáo 3 lớp", isOn: Binding(get: { prefs.adBlockEnabled }, set: { prefs.adBlockEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("SponsorBlock (Tua đoạn QC trong video)", isOn: Binding(get: { prefs.sponsorBlockEnabled }, set: { prefs.sponsorBlockEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Return YouTube Dislike", isOn: Binding(get: { prefs.rydEnabled }, set: { prefs.rydEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Phát nền khi tắt màn hình", isOn: Binding(get: { prefs.backgroundPlayEnabled }, set: { prefs.backgroundPlayEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Tự qua bài khi hết video", isOn: Binding(get: { prefs.autoNextEnabled }, set: { prefs.autoNextEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Tự động xem tiếp (Continue Watching)", isOn: Binding(get: { prefs.continueWatchingEnabled }, set: { prefs.continueWatchingEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Hiệu ứng tỏa sáng Ambient Mode", isOn: Binding(get: { prefs.ambientModeEnabled }, set: { prefs.ambientModeEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Ẩn Shorts", isOn: Binding(get: { prefs.hideShortsEnabled }, set: { prefs.hideShortsEnabled = $0; store.syncConfigToEngine() }))
            dashSwitch("Ẩn Bình luận", isOn: Binding(get: { prefs.hideCommentsEnabled }, set: { prefs.hideCommentsEnabled = $0; store.syncConfigToEngine() }))

            Button {
                callbacks.onDismiss()
                callbacks.onOpenAdvancedSettings()
            } label: {
                Text("Mở trang Cài đặt nâng cao & Sao lưu JSON")
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(YTTheme.surfaceMuted)
                    .clipShape(RoundedRectangle(cornerRadius: 11))
            }
        }
    }

    private func transportBtn(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .background(YTTheme.surfaceMuted)
                .clipShape(RoundedRectangle(cornerRadius: 9))
        }
    }

    private func featureTile(_ label: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .padding(.horizontal, 4)
                .background(active ? YTTheme.accentRed.opacity(0.24) : YTTheme.surfaceMuted)
                .clipShape(RoundedRectangle(cornerRadius: 11))
                .overlay(RoundedRectangle(cornerRadius: 11).stroke(active ? YTTheme.accentRedSoft : YTTheme.border, lineWidth: 1))
        }
    }

    private func miniSqBtn(_ symbol: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(symbol)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(.white)
                .frame(width: 26, height: 26)
                .background(YTTheme.surfaceMuted)
                .clipShape(RoundedRectangle(cornerRadius: 8))
        }
    }

    private func sectionHeader(_ title: String) -> some View {
        Text(title)
            .font(.system(size: 10.5, weight: .bold))
            .foregroundColor(YTTheme.textSecondary)
    }

    private func mutedBox(_ msg: String) -> some View {
        Text(msg)
            .font(.system(size: 12))
            .foregroundColor(YTTheme.textSecondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(10)
            .background(YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 11))
    }

    private func dashSwitch(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(title, isOn: isOn)
            .font(.system(size: 12.5, weight: .medium))
            .foregroundColor(.white)
            .tint(YTTheme.accentRed)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 11))
    }
}
