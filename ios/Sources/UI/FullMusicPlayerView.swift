import SwiftUI

struct FullMusicPlayerView: View {
    @ObservedObject var prefs: AppPrefs
    @ObservedObject var store: WebPlayerStore
    @State var initialTab: Int = 0
    let onPrev: () -> Void
    let onNext: () -> Void
    let onJumpAhead: () -> Void
    let onEqDialog: () -> Void
    let onSleepTimerDialog: () -> Void
    let onPocketLock: () -> Void
    let onDismiss: () -> Void

    @State private var drawerTab: Int = 0
    @State private var loopOne: Bool = false
    @State private var isSeeking: Bool = false
    @State private var seekSliderSec: Double = 0
    @State private var lrcLines: [LrcLine] = []
    @State private var plainLyrics: String? = nil
    @State private var loadedLyricsVid: String = ""
    @State private var loadingLyrics: Bool = false

    private var artworkUrl: URL? {
        guard !store.videoId.isEmpty else { return nil }
        return URL(string: "https://i.ytimg.com/vi/\(store.videoId)/mqdefault.jpg")
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 0.19, green: 0.05, blue: 0.09), YTTheme.bgAmoled, Color.black],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 10) {
                topPlayerBar
                coverArtwork
                trackInfoRow
                progressSection
                transportRow
                jumpSeekRow
                drawerSection
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 10)
        }
        .onAppear {
            drawerTab = initialTab
            loadLyricsIfNeeded(force: false)
        }
        .onChange(of: store.videoId) { _ in
            loadLyricsIfNeeded(force: false)
        }
        .onChange(of: store.positionMs) { newPos in
            if !isSeeking {
                seekSliderSec = Double(newPos) / 1000.0
            }
        }
    }

    private var topPlayerBar: some View {
        HStack {
            Button(action: onDismiss) {
                Image(systemName: "chevron.down")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(.white)
                    .frame(width: 36, height: 36)
                    .background(Color.white.opacity(0.1))
                    .clipShape(Circle())
            }
            Spacer()
            Picker("", selection: Binding(
                get: { prefs.audioOnlyMode ? 0 : 1 },
                set: {
                    prefs.audioOnlyMode = ($0 == 0)
                    store.syncConfigToEngine()
                }
            )) {
                Text("Bài hát").tag(0)
                Text("Video").tag(1)
            }
            .pickerStyle(.segmented)
            .frame(width: 170)
            Spacer()
            Button {
                store.evalJs("window.__YTCleanPro && window.__YTCleanPro.requestPiP();")
            } label: {
                Image(systemName: "pip.enter")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(width: 36, height: 36)
                    .background(Color.white.opacity(0.1))
                    .clipShape(Circle())
            }
        }
    }

    private var coverArtwork: some View {
        AsyncImage(url: artworkUrl) { phase in
            if let img = phase.image {
                img.resizable().scaledToFill()
            } else {
                YTTheme.surfaceCard.overlay(
                    Image(systemName: "music.note.list").font(.system(size: 46)).foregroundColor(.gray)
                )
            }
        }
        .frame(maxWidth: 280, maxHeight: 230)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .shadow(color: YTTheme.accentRed.opacity(0.28), radius: 24, x: 0, y: 10)
        .gesture(
            DragGesture(minimumDistance: 35)
                .onEnded { value in
                    if value.translation.width < -50 { onNext() }
                    else if value.translation.width > 50 { onPrev() }
                    else if value.translation.height > 75 { onDismiss() }
                }
        )
    }

    private var trackInfoRow: some View {
        VStack(spacing: 3) {
            Text(store.title)
                .font(.system(size: 17, weight: .bold))
                .foregroundColor(.white)
                .lineLimit(1)
            Text(store.channel)
                .font(.system(size: 13))
                .foregroundColor(YTTheme.textSecondary)
                .lineLimit(1)
        }
        .padding(.top, 4)
    }

    private var progressSection: some View {
        let maxDur = max(1.0, Double(store.durationMs) / 1000.0)
        return VStack(spacing: 4) {
            Slider(value: $seekSliderSec, in: 0...maxDur, onEditingChanged: { editing in
                isSeeking = editing
                if !editing {
                    store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekTo(\(Int(seekSliderSec)));")
                }
            })
            .tint(YTTheme.accentRed)

            HStack {
                Text(YTTheme.formatClock(Int64(seekSliderSec * 1000)))
                Spacer()
                Text(YTTheme.formatClock(store.durationMs))
            }
            .font(.system(size: 11, design: .monospaced))
            .foregroundColor(YTTheme.textSecondary)
        }
    }

    private var transportRow: some View {
        HStack(spacing: 22) {
            Button {
                var q = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                if q.count > 1 {
                    q.shuffle()
                    prefs.queueJson = BookmarkAndQueueStore.serializeQueue(q)
                    store.showToast("Đã xáo trộn \(q.count) bài trong hàng chờ")
                } else {
                    store.showToast("Cần ít nhất 2 bài trong Hàng chờ để Shuffle")
                }
            } label: {
                Image(systemName: "shuffle").font(.system(size: 18)).foregroundColor(.white.opacity(0.8))
            }

            Button(action: onPrev) {
                Image(systemName: "backward.end.fill").font(.system(size: 24)).foregroundColor(.white)
            }

            Button {
                store.evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause();")
            } label: {
                Image(systemName: store.isPlaying ? "pause.fill" : "play.fill")
                    .font(.system(size: 26, weight: .bold))
                    .foregroundColor(.black)
                    .frame(width: 62, height: 62)
                    .background(Color.white)
                    .clipShape(Circle())
            }

            Button(action: onNext) {
                Image(systemName: "forward.end.fill").font(.system(size: 24)).foregroundColor(.white)
            }

            Button {
                loopOne.toggle()
                store.evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopOne(\(loopOne ? "true" : "false"));")
                store.showToast(loopOne ? "Đã bật Lặp lại 1 bài" : "Đã tắt Lặp lại 1 bài")
            } label: {
                Image(systemName: "repeat.1")
                    .font(.system(size: 18))
                    .foregroundColor(loopOne ? YTTheme.accentRedSoft : .white.opacity(0.8))
            }
        }
    }

    private var jumpSeekRow: some View {
        HStack(spacing: 10) {
            pillControl("-10s") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy(-10);") }
            pillControl("⚡ Điểm hay") { onJumpAhead() }
            pillControl("+10s") { store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy(10);") }
        }
    }

    private func pillControl(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 7)
                .background(Color.white.opacity(0.1))
                .clipShape(Capsule())
        }
    }

    private var drawerSection: some View {
        VStack(spacing: 8) {
            HStack(spacing: 6) {
                drawerTabBtn("TIẾP THEO", idx: 0)
                drawerTabBtn("LỜI BÀI HÁT", idx: 1)
                drawerTabBtn("ÂM THANH", idx: 2)
            }

            ScrollView(showsIndicators: false) {
                if drawerTab == 0 {
                    let q = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                    if q.isEmpty {
                        Text("Hàng chờ trống — nhấn \"+ Hàng chờ\" để thêm bài.")
                            .font(.system(size: 12)).foregroundColor(YTTheme.textSecondary).padding(.vertical, 16)
                    } else {
                        VStack(spacing: 6) {
                            ForEach(Array(q.enumerated()), id: \.offset) { idx, item in
                                Button {
                                    store.loadUrl(item.url)
                                } label: {
                                    HStack {
                                        Text("\(idx + 1). \(item.title)").font(.system(size: 12.5, weight: .semibold)).foregroundColor(.white).lineLimit(1)
                                        Spacer()
                                        Text(item.channel).font(.system(size: 11)).foregroundColor(YTTheme.textSecondary).lineLimit(1)
                                    }
                                    .padding(9)
                                    .background(Color.white.opacity(0.07))
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                            }
                        }
                    }
                } else if drawerTab == 1 {
                    if loadingLyrics {
                        ProgressView().tint(.white).padding(.vertical, 20)
                    } else if !lrcLines.isEmpty {
                        let active = LrcLyricsClient.activeLineIndex(in: lrcLines, positionMs: store.positionMs)
                        VStack(alignment: .leading, spacing: 6) {
                            ForEach(Array(lrcLines.enumerated()), id: \.offset) { idx, line in
                                Button {
                                    store.evalJs("window.__YTCleanPro && window.__YTCleanPro.seekTo(\(line.timeMs / 1000));")
                                } label: {
                                    Text(line.text)
                                        .font(.system(size: idx == active ? 15 : 13, weight: idx == active ? .heavy : .regular))
                                        .foregroundColor(idx == active ? .white : YTTheme.textSecondary)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(.vertical, 4)
                                }
                            }
                        }
                    } else if let plain = plainLyrics, !plain.isEmpty {
                        Text(plain).font(.system(size: 13)).foregroundColor(YTTheme.textPrimary).frame(maxWidth: .infinity, alignment: .leading)
                    } else {
                        VStack(spacing: 8) {
                            Text("Chưa có lời đồng bộ cho bài này.").font(.system(size: 12)).foregroundColor(YTTheme.textSecondary)
                            Button("Tìm lời trên YouTube") {
                                onDismiss()
                                store.searchYouTube("\(store.title) lyrics")
                            }
                            .font(.system(size: 12.5, weight: .bold))
                            .foregroundColor(YTTheme.accentRedSoft)
                        }
                        .padding(.vertical, 14)
                    }
                } else {
                    VStack(spacing: 8) {
                        HStack(spacing: 8) {
                            pillControl("EQ Hi-Fi", action: onEqDialog)
                            pillControl(prefs.monoMixEnabled ? "Mono 1 Tai (Đang bật)" : "Stereo -> Mono 1 Tai") {
                                prefs.monoMixEnabled.toggle()
                                store.syncConfigToEngine()
                            }
                        }
                        HStack(spacing: 8) {
                            pillControl("Hẹn giờ tắt", action: onSleepTimerDialog)
                            pillControl("Khóa Túi Đi Mưa") {
                                onDismiss()
                                onPocketLock()
                            }
                        }
                    }
                    .padding(.vertical, 8)
                }
            }
            .frame(maxHeight: .infinity)
        }
        .padding(12)
        .background(Color.black.opacity(0.32))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private func drawerTabBtn(_ label: String, idx: Int) -> some View {
        Button { drawerTab = idx } label: {
            Text(label)
                .font(.system(size: 11.5, weight: .bold))
                .foregroundColor(drawerTab == idx ? .white : YTTheme.textSecondary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 7)
                .background(drawerTab == idx ? Color.white.opacity(0.14) : Color.clear)
                .clipShape(RoundedRectangle(cornerRadius: 9))
        }
    }

    private func loadLyricsIfNeeded(force: Bool) {
        let vid = store.videoId
        guard !vid.isEmpty else { return }
        if !force && loadedLyricsVid == vid { return }
        loadedLyricsVid = vid
        loadingLyrics = true
        Task {
            let res = await LrcLyricsClient.fetchLyrics(title: store.title, artist: store.channel)
            self.lrcLines = res.lines
            self.plainLyrics = res.plain
            self.loadingLyrics = false
        }
    }
}
