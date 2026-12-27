import SwiftUI

struct TopBarView: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    @ObservedObject var sleepTimer: SleepTimerManager
    let onOpenHome: () -> Void
    let onOpenSleepTimer: () -> Void
    let onAccountTap: () -> Void

    @State private var query: String = ""

    var body: some View {
        HStack(spacing: 8) {
            Button(action: { store.goBack() }) {
                Image(systemName: "arrow.left")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(YTTheme.textPrimary)
                    .frame(width: 34, height: 34)
                    .background(YTTheme.surfaceCard)
                    .clipShape(Circle())
                    .overlay(Circle().stroke(YTTheme.border, lineWidth: 1))
            }

            Button(action: onOpenHome) {
                RoundedRectangle(cornerRadius: 8)
                    .fill(YTTheme.accentRed)
                    .frame(width: 32, height: 24)
                    .overlay(Image(systemName: "play.fill").font(.system(size: 10, weight: .bold)).foregroundColor(.white))
            }

            HStack(spacing: 6) {
                Image(systemName: "magnifyingglass").font(.system(size: 12)).foregroundColor(YTTheme.textSecondary)
                TextField("Tìm video, nhạc, podcast...", text: $query)
                    .font(.system(size: 13))
                    .foregroundColor(.white)
                    .submitLabel(.search)
                    .onSubmit {
                        store.searchYouTube(query)
                        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                    }
                if !query.isEmpty {
                    Button { query = "" } label: {
                        Image(systemName: "xmark.circle.fill").font(.system(size: 12)).foregroundColor(YTTheme.textSecondary)
                    }
                }
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 7)
            .background(YTTheme.surfaceCard)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))

            Button {
                prefs.adBlockEnabled.toggle()
                store.syncConfigToEngine()
                store.showToast(prefs.adBlockEnabled ? "Đã bật Chặn Quảng Cáo 3 lớp" : "Đã tạm tắt Chặn Quảng Cáo")
            } label: {
                Text("\(prefs.blockedCount)")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(prefs.adBlockEnabled ? YTTheme.accentGreen : YTTheme.textSecondary)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 6)
                    .background(YTTheme.surfaceCard)
                    .clipShape(Capsule())
                    .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))
            }

            Button(action: onOpenSleepTimer) {
                Group {
                    if let rem = SleepTimerManager.formatRemaining(sleepTimer.remainingMs) {
                        Text(rem).font(.system(size: 10.5, weight: .bold)).foregroundColor(.yellow)
                    } else {
                        Image(systemName: "timer").font(.system(size: 13)).foregroundColor(.yellow)
                    }
                }
                .padding(.horizontal, 8)
                .padding(.vertical, 6)
                .background(YTTheme.surfaceCard)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(YTTheme.border, lineWidth: 1))
            }

            Button(action: onAccountTap) {
                Image(systemName: "person.crop.circle.fill")
                    .font(.system(size: 18))
                    .foregroundColor(store.isSignedIn ? YTTheme.accentGreen : YTTheme.textSecondary)
                    .frame(width: 32, height: 32)
            }
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(YTTheme.bgSurface)
        .overlay(Rectangle().fill(YTTheme.divider).frame(height: 1), alignment: .bottom)
    }
}

struct BottomNavBarView: View {
    @Binding var activeTab: AppTab
    let onSelect: (AppTab) -> Void

    private func iconName(for tab: AppTab) -> String {
        switch tab {
        case .home: return "house.fill"
        case .music: return "music.note"
        case .rider: return "speedometer"
        case .library: return "rectangle.stack.fill"
        case .settings: return "gearshape.fill"
        }
    }

    var body: some View {
        HStack(spacing: 2) {
            ForEach(AppTab.allCases) { tab in
                let selected = activeTab == tab
                Button { onSelect(tab) } label: {
                    VStack(spacing: 3) {
                        Image(systemName: iconName(for: tab))
                            .font(.system(size: 15, weight: selected ? .bold : .regular))
                            .foregroundColor(selected ? .white : YTTheme.textSecondary)
                            .frame(width: 48, height: 24)
                            .background(selected ? YTTheme.surfaceMuted : Color.clear)
                            .clipShape(Capsule())
                        Text(tab.rawValue)
                            .font(.system(size: 10.5, weight: selected ? .bold : .medium))
                            .foregroundColor(selected ? .white : YTTheme.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                }
            }
        }
        .padding(.horizontal, 6)
        .background(YTTheme.bgSurface)
        .overlay(Rectangle().fill(YTTheme.divider).frame(height: 1), alignment: .top)
    }
}

struct NativeMiniPlayerView: View {
    @ObservedObject var store: WebPlayerStore
    let onExpand: () -> Void
    let onPrev: () -> Void
    let onNext: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            GeometryReader { geo in
                let pct = store.durationMs > 0 ? min(1, max(0, Double(store.positionMs) / Double(store.durationMs))) : 0
                ZStack(alignment: .leading) {
                    Color.white.opacity(0.12)
                    YTTheme.accentRed.frame(width: geo.size.width * pct)
                }
            }
            .frame(height: 2)

            HStack(spacing: 10) {
                Button(action: onExpand) {
                    HStack(spacing: 9) {
                        AsyncImage(url: URL(string: store.videoId.isEmpty ? "" : "https://i.ytimg.com/vi/\(store.videoId)/mqdefault.jpg")) { phase in
                            if let img = phase.image { img.resizable().scaledToFill() }
                            else { YTTheme.surfaceCard }
                        }
                        .frame(width: 46, height: 34)
                        .clipShape(RoundedRectangle(cornerRadius: 6))

                        VStack(alignment: .leading, spacing: 1) {
                            Text(store.title).font(.system(size: 12.5, weight: .bold)).foregroundColor(.white).lineLimit(1)
                            Text(store.channel).font(.system(size: 10.5)).foregroundColor(YTTheme.textSecondary).lineLimit(1)
                        }
                        Spacer()
                    }
                }

                Button(action: onPrev) {
                    Image(systemName: "backward.end.fill").foregroundColor(.white).frame(width: 30, height: 30)
                }
                Button {
                    store.evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause();")
                } label: {
                    Image(systemName: store.isPlaying ? "pause.fill" : "play.fill").foregroundColor(.white).frame(width: 32, height: 32)
                }
                Button(action: onNext) {
                    Image(systemName: "forward.end.fill").foregroundColor(.white).frame(width: 30, height: 30)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(YTTheme.bgSurface)
        }
    }
}

struct RiderTabView: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    @ObservedObject var speedController: SpeedVolumeController
    let onPrev: () -> Void
    let onNext: () -> Void
    let onPocketCoolMode: () -> Void
    let onPocketLock: () -> Void
    let onCycleDimmer: () -> Void
    let onOpenAddPlaylist: () -> Void

    var body: some View {
        let playlists = BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson)
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(store.title).font(.system(size: 16, weight: .bold)).foregroundColor(.white).lineLimit(2)
                        Text(store.isPlaying ? "Đang phát • An toàn đi đường" : "Đang tạm dừng").font(.system(size: 12)).foregroundColor(YTTheme.accentGreen)
                    }
                    Spacer()
                    Text("\(speedController.speedKmh) km/h")
                        .font(.system(size: 15, weight: .heavy, design: .monospaced))
                        .foregroundColor(.yellow)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(YTTheme.surfaceCard)
                        .clipShape(Capsule())
                }
                .padding(14)
                .background(YTTheme.surfaceCard)
                .clipShape(RoundedRectangle(cornerRadius: 16))

                HStack(spacing: 12) {
                    giantBtn("backward.end.fill", label: "Lùi", action: onPrev)
                    giantBtn(store.isPlaying ? "pause.fill" : "play.fill", label: store.isPlaying ? "Dừng" : "Phát", highlight: true) {
                        store.evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause();")
                    }
                    giantBtn("forward.end.fill", label: "Tiếp", action: onNext)
                }

                HStack(spacing: 10) {
                    riderActionPill("Bỏ túi Mát máy", action: onPocketCoolMode)
                    riderActionPill("Khóa Túi Đi Mưa", action: onPocketLock)
                    riderActionPill("Giảm chói \(Int(prefs.nightDimmerLevel * 100))%", action: onCycleDimmer)
                }

                HStack {
                    Text("PLAYLIST ĐI ĐƯỜNG (1 CHẠM)").font(.system(size: 11, weight: .bold)).foregroundColor(YTTheme.textSecondary)
                    Spacer()
                    Button("+ Thêm") { onOpenAddPlaylist() }.font(.system(size: 12, weight: .bold)).foregroundColor(YTTheme.accentRedSoft)
                }

                ForEach(Array(playlists.enumerated()), id: \.offset) { idx, item in
                    HStack {
                        Button {
                            store.loadUrl(item.url)
                        } label: {
                            Text("▶ \(item.name)").font(.system(size: 14, weight: .bold)).foregroundColor(.white).frame(maxWidth: .infinity, alignment: .leading)
                        }
                        Button {
                            var copy = playlists
                            copy.remove(at: idx)
                            prefs.quickRidePlaylistsJson = BookmarkAndQueueStore.serializeRidePlaylists(copy)
                        } label: {
                            Image(systemName: "trash").foregroundColor(YTTheme.textSecondary)
                        }
                    }
                    .padding(13)
                    .background(YTTheme.surfaceCard)
                    .clipShape(RoundedRectangle(cornerRadius: 13))
                }
            }
            .padding(16)
        }
        .background(YTTheme.bgAmoled)
    }

    private func giantBtn(_ icon: String, label: String, highlight: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 26, weight: .bold))
                Text(label).font(.system(size: 13, weight: .bold))
            }
            .foregroundColor(.white)
            .frame(maxWidth: .infinity)
            .frame(height: 86)
            .background(highlight ? YTTheme.accentRed : YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 18))
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(YTTheme.border, lineWidth: 1))
        }
    }

    private func riderActionPill(_ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(YTTheme.surfaceMuted)
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }
}

struct LibraryTabView: View {
    @ObservedObject var prefs: AppPrefs
    let onOpenUrl: (String) -> Void

    var body: some View {
        let queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        let bookmarks = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)

        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 8) {
                    quickFeedBtn("Đăng ký") { onOpenUrl("https://m.youtube.com/feed/subscriptions") }
                    quickFeedBtn("Lịch sử") { onOpenUrl("https://m.youtube.com/feed/history") }
                    quickFeedBtn("Thư viện") { onOpenUrl("https://m.youtube.com/feed/library") }
                }

                HStack {
                    Text("HÀNG CHỜ CỤC BỘ (\(queue.count))").font(.system(size: 11.5, weight: .bold)).foregroundColor(YTTheme.textSecondary)
                    Spacer()
                    if !queue.isEmpty {
                        Button("Xóa hết") { prefs.queueJson = "[]" }.font(.system(size: 12, weight: .bold)).foregroundColor(YTTheme.accentRedSoft)
                    }
                }

                if queue.isEmpty {
                    emptyCard("Chưa có video nào trong hàng chờ.")
                } else {
                    ForEach(Array(queue.enumerated()), id: \.offset) { idx, item in
                        HStack {
                            Button { onOpenUrl(item.url) } label: {
                                VStack(alignment: .leading) {
                                    Text("\(idx + 1). \(item.title)").font(.system(size: 13, weight: .bold)).foregroundColor(.white).lineLimit(1)
                                    Text(item.channel).font(.system(size: 11)).foregroundColor(YTTheme.textSecondary)
                                }
                                Spacer()
                            }
                            if idx > 0 {
                                Button("↑") {
                                    var copy = queue; copy.swapAt(idx, idx - 1)
                                    prefs.queueJson = BookmarkAndQueueStore.serializeQueue(copy)
                                }.foregroundColor(.white).padding(.horizontal, 6)
                            }
                            Button("✕") {
                                var copy = queue; copy.remove(at: idx)
                                prefs.queueJson = BookmarkAndQueueStore.serializeQueue(copy)
                            }.foregroundColor(YTTheme.accentRedSoft)
                        }
                        .padding(12).background(YTTheme.surfaceCard).clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }

                Text("MỐC THỜI GIAN ĐÃ LƯU (\(bookmarks.count))").font(.system(size: 11.5, weight: .bold)).foregroundColor(YTTheme.textSecondary)
                if bookmarks.isEmpty {
                    emptyCard("Chưa có mốc đánh dấu nào.")
                } else {
                    ForEach(Array(bookmarks.enumerated()), id: \.offset) { idx, b in
                        HStack {
                            Button {
                                let sep = b.url.contains("?") ? "&" : "?"
                                onOpenUrl("\(b.url)\(sep)t=\(b.timestampSec)s")
                            } label: {
                                Text("⏱ \(b.title) (@\(b.timestampSec)s)").font(.system(size: 13, weight: .medium)).foregroundColor(.white).lineLimit(1)
                                Spacer()
                            }
                            Button("✕") {
                                var copy = bookmarks; copy.remove(at: idx)
                                prefs.bookmarksJson = BookmarkAndQueueStore.serializeBookmarks(copy)
                            }.foregroundColor(YTTheme.accentRedSoft)
                        }
                        .padding(12).background(YTTheme.surfaceCard).clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
            }
            .padding(16)
        }
        .background(YTTheme.bgAmoled)
    }

    private func quickFeedBtn(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).font(.system(size: 12, weight: .bold)).foregroundColor(.white).frame(maxWidth: .infinity).padding(.vertical, 9)
                .background(YTTheme.surfaceCard).clipShape(RoundedRectangle(cornerRadius: 10))
                .overlay(RoundedRectangle(cornerRadius: 10).stroke(YTTheme.border, lineWidth: 1))
        }
    }

    private func emptyCard(_ msg: String) -> some View {
        Text(msg).font(.system(size: 12.5)).foregroundColor(YTTheme.textSecondary).frame(maxWidth: .infinity, alignment: .leading)
            .padding(12).background(YTTheme.surfaceCard).clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

struct SettingsTabView: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    let onEqDialog: () -> Void
    let onSleepTimerDialog: () -> Void
    let onKeywordsDialog: () -> Void
    let onExportJson: () -> Void
    let onImportJson: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                sectionTitle("TÀI KHOẢN GOOGLE")
                HStack {
                    Text(store.isSignedIn ? "Đã đăng nhập tài khoản Google" : "Chưa đăng nhập Google")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(store.isSignedIn ? YTTheme.accentGreen : .white)
                    Spacer()
                    Button(store.isSignedIn ? "Đăng xuất" : "Đăng nhập") {
                        if store.isSignedIn { store.signOutGoogle() } else { store.openGoogleSignInSheet() }
                    }
                    .font(.system(size: 12.5, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(store.isSignedIn ? YTTheme.surfaceMuted : YTTheme.accentRed)
                    .clipShape(Capsule())
                }
                .padding(12).background(YTTheme.surfaceCard).clipShape(RoundedRectangle(cornerRadius: 12))

                sectionTitle("CHẶN QUẢNG CÁO & GIAO DIỆN")
                settingToggle("Chặn quảng cáo 3 lớp", isOn: $prefs.adBlockEnabled)
                settingToggle("SponsorBlock", isOn: $prefs.sponsorBlockEnabled)
                settingToggle("Return YouTube Dislike", isOn: $prefs.rydEnabled)
                settingToggle("AMOLED Nền Đen Thuần", isOn: $prefs.amoledBlackEnabled)
                settingToggle("Continue Watching Auto-Resume", isOn: $prefs.continueWatchingEnabled)
                settingToggle("Ambient Mode tỏa sáng khung hình", isOn: $prefs.ambientModeEnabled)
                settingToggle("Ẩn Shorts", isOn: $prefs.hideShortsEnabled)
                settingToggle("Ẩn Bình luận", isOn: $prefs.hideCommentsEnabled)
                settingToggle("Ẩn Đề xuất cuối video", isOn: $prefs.hideEndCardsEnabled)
                settingButton("Bộ lọc từ khóa chặn (\(prefs.blockedKeywords.isEmpty ? "Chưa đặt" : prefs.blockedKeywords))", action: onKeywordsDialog)

                sectionTitle("ÂM THANH, PHÁT NỀN & XE MÁY")
                settingToggle("Phát nền khi khóa màn hình", isOn: $prefs.backgroundPlayEnabled)
                settingToggle("Tự qua bài khi hết video", isOn: $prefs.autoNextEnabled)
                settingToggle("Chỉ nghe Audio (Tiết kiệm 4G/Pin)", isOn: $prefs.audioOnlyMode)
                settingToggle("Âm chuẩn (Stable Volume)", isOn: $prefs.stableVolumeEnabled)
                settingToggle("Nghe 1 Tai An Toàn (Mono L+R)", isOn: $prefs.monoMixEnabled)
                settingToggle("Lắc máy để Qua bài", isOn: $prefs.shakeToSkipEnabled)
                settingToggle("Tăng/giảm âm theo tốc độ GPS", isOn: $prefs.speedAdaptiveVolume)
                settingToggle("Cảnh báo pin yếu giọng Việt (<15%)", isOn: $prefs.lowBatteryVoiceAlert)
                settingButton("Chọn Bộ Lọc Âm Thanh EQ (\(EqPreset(rawValue: prefs.eqPreset)?.label ?? "Mặc định"))", action: onEqDialog)
                settingButton("Hẹn giờ tắt (Sleep Timer)", action: onSleepTimerDialog)

                sectionTitle("SAO LƯU CẤU HÌNH")
                HStack(spacing: 10) {
                    settingButton("Xuất JSON Sao lưu", action: onExportJson)
                    settingButton("Nhập JSON Khôi phục", action: onImportJson)
                }
            }
            .padding(16)
        }
        .background(YTTheme.bgAmoled)
        .onChange(of: prefs.adBlockEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.amoledBlackEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.hideShortsEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.hideCommentsEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.hideEndCardsEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.audioOnlyMode) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.stableVolumeEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.monoMixEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.autoNextEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.backgroundPlayEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.continueWatchingEnabled) { _ in store.syncConfigToEngine() }
        .onChange(of: prefs.ambientModeEnabled) { _ in store.syncConfigToEngine() }
    }

    private func sectionTitle(_ t: String) -> some View {
        Text(t).font(.system(size: 11, weight: .bold)).foregroundColor(YTTheme.textSecondary).padding(.top, 4)
    }

    private func settingToggle(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(title, isOn: isOn)
            .font(.system(size: 13))
            .foregroundColor(.white)
            .tint(YTTheme.accentRed)
            .padding(12)
            .background(YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 12))
    }

    private func settingButton(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack {
                Text(title).font(.system(size: 13, weight: .semibold)).foregroundColor(.white).lineLimit(1)
                Spacer()
                Image(systemName: "chevron.right").font(.system(size: 12)).foregroundColor(YTTheme.textSecondary)
            }
            .padding(12)
            .background(YTTheme.surfaceCard)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }
}

struct PocketRainLockOverlay: View {
    let onUnlock: () -> Void
    @State private var pressing = false

    var body: some View {
        ZStack {
            Color.black.opacity(0.94).ignoresSafeArea()
            VStack(spacing: 14) {
                Image(systemName: "lock.fill").font(.system(size: 40)).foregroundColor(.white)
                Text("ĐÃ BẬT KHÓA TÚI ĐI MƯA").font(.system(size: 16, weight: .heavy)).foregroundColor(.white)
                Text("Chống chạm nhầm & giọt nước mưa khi chạy xe.\nNhấn giữ nút bên dưới 2 giây để mở khóa.")
                    .font(.system(size: 13)).foregroundColor(YTTheme.textSecondary).multilineTextAlignment(.center)
                Text(pressing ? "Đang mở khóa..." : "NHẤN GIỮ 2 GIÂY ĐỂ MỞ")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 22)
                    .padding(.vertical, 14)
                    .background(pressing ? YTTheme.accentGreen : YTTheme.surfaceMuted)
                    .clipShape(Capsule())
                    .onLongPressGesture(minimumDuration: 1.8, pressing: { p in
                        pressing = p
                    }, perform: {
                        onUnlock()
                    })
            }
            .padding(24)
        }
    }
}
