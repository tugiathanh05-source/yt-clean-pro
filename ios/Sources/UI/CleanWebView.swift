import SwiftUI
import UIKit
@preconcurrency import WebKit

enum ContentBlockerLoader {
    static let ruleListId = "yt_clean_ios_blocklist_v1"

    static func loadRuleJsonString() -> String? {
        let bundles = [Bundle.main, Bundle(for: WebPlayerStore.self)]
        for b in bundles {
            if let url = b.url(forResource: "content_block_rules", withExtension: "json", subdirectory: "Resources")
                ?? b.url(forResource: "content_block_rules", withExtension: "json"),
               let str = try? String(contentsOf: url, encoding: .utf8) {
                return str
            }
        }
        return nil
    }

    static func loadEngineScriptString() -> String {
        let bundles = [Bundle.main, Bundle(for: WebPlayerStore.self)]
        for b in bundles {
            if let url = b.url(forResource: "yt_clean_ios", withExtension: "js", subdirectory: "Resources")
                ?? b.url(forResource: "yt_clean_ios", withExtension: "js"),
               let str = try? String(contentsOf: url, encoding: .utf8) {
                return str
            }
        }
        return ""
    }
}

@MainActor
final class WebPlayerStore: NSObject, ObservableObject, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {
    static let safariMobileUA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"
    static let googleSignInUrl = "https://m.youtube.com/signin"

    @Published var isPlaying: Bool = false
    @Published var title: String = "YT Clean Pro"
    @Published var channel: String = "YouTube"
    @Published var positionMs: Int64 = 0
    @Published var durationMs: Int64 = 0
    @Published var videoId: String = ""
    @Published var currentUrl: String = "https://m.youtube.com/"
    @Published var canGoBack: Bool = false
    @Published var canGoForward: Bool = false
    @Published var isSignedIn: Bool = false
    @Published var isAuthFlow: Bool = false
    @Published var toastMessage: String? = nil
    @Published var oauthWebView: WKWebView? = nil
    @Published var oauthPopupWebView: WKWebView? = nil
    @Published var oauthStatusText: String = "Đăng nhập Google"

    private(set) var webView: WKWebView?
    private weak var prefs: AppPrefs?
    private weak var audioSession: AudioSessionManager?
    private var compiledRuleList: WKContentRuleList?
    private var oauthSawAuthDomain: Bool = false
    private var oauthOpeningUrl: String = ""

    func attach(prefs: AppPrefs, audioSession: AudioSessionManager) {
        self.prefs = prefs
        self.audioSession = audioSession
        compileRuleList()
        refreshCookieLoginState()
    }

    private func compileRuleList() {
        guard let raw = ContentBlockerLoader.loadRuleJsonString() else { return }
        WKContentRuleListStore.default().compileContentRuleList(
            forIdentifier: ContentBlockerLoader.ruleListId,
            encodedContentRuleList: raw
        ) { [weak self] list, _ in
            Task { @MainActor in
                guard let self, let list else { return }
                self.compiledRuleList = list
                if let ucc = self.webView?.configuration.userContentController {
                    ucc.removeAllContentRuleLists()
                    if self.prefs?.adBlockEnabled ?? true {
                        ucc.add(list)
                    }
                }
            }
        }
    }

    func makeWebView(initialUrl: String) -> WKWebView {
        if let existing = webView { return existing }
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        config.allowsInlineMediaPlayback = true
        config.allowsPictureInPictureMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []

        let ucc = WKUserContentController()
        ucc.add(self, name: "ytClean")
        let engineJs = ContentBlockerLoader.loadEngineScriptString()
        if !engineJs.isEmpty {
            ucc.addUserScript(WKUserScript(source: engineJs, injectionTime: .atDocumentStart, forMainFrameOnly: false))
        }
        if let list = compiledRuleList, prefs?.adBlockEnabled ?? true {
            ucc.add(list)
        }
        config.userContentController = ucc

        let wv = WKWebView(frame: .zero, configuration: config)
        wv.customUserAgent = Self.safariMobileUA
        wv.backgroundColor = .black
        wv.isOpaque = false
        wv.scrollView.backgroundColor = .black
        wv.allowsBackForwardNavigationGestures = true
        wv.navigationDelegate = self
        wv.uiDelegate = self
        self.webView = wv

        if let url = URL(string: initialUrl) {
            wv.load(URLRequest(url: url))
        }
        return wv
    }

    func loadUrl(_ urlStr: String) {
        guard let url = URL(string: urlStr) else { return }
        webView?.load(URLRequest(url: url))
    }

    func searchYouTube(_ query: String) {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty, let enc = q.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) else { return }
        let base = currentUrl.contains("music.youtube.com")
            ? "https://music.youtube.com/search?q=\(enc)"
            : "https://m.youtube.com/results?search_query=\(enc)"
        loadUrl(base)
    }

    func goBack() {
        if webView?.canGoBack == true { webView?.goBack() }
    }

    func goForward() {
        if webView?.canGoForward == true { webView?.goForward() }
    }

    func reload() {
        webView?.reload()
    }

    func evalJs(_ script: String) {
        webView?.evaluateJavaScript(script, completionHandler: nil)
    }

    func syncConfigToEngine() {
        guard let prefs else { return }
        if let list = compiledRuleList, let ucc = webView?.configuration.userContentController {
            ucc.removeAllContentRuleLists()
            if prefs.adBlockEnabled {
                ucc.add(list)
            }
        }
        evalJs("window.__YTCleanPro && window.__YTCleanPro.setConfig(\(prefs.toJsConfigJson()));")
    }

    func showToast(_ msg: String) {
        toastMessage = msg
        Task {
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            if self.toastMessage == msg {
                self.toastMessage = nil
            }
        }
    }

    func setExternalInterrupt(_ active: Bool, resumeOnClear: Bool) {
        let wasPlaying = isPlaying
        evalJs("window.__YTCleanPro && window.__YTCleanPro.setExternalInterrupt(\(active ? "true" : "false"), \(resumeOnClear ? "true" : "false"));")
        if active && wasPlaying {
            audioSession?.updateNowPlaying(title: title, channel: channel, playing: false, positionMs: positionMs, durationMs: durationMs, videoId: videoId)
            showToast("Đã tạm dừng — cuộc gọi hoặc ứng dụng khác đang phát")
        }
    }

    func captureCleanSnapshot() {
        guard let webView else { return }
        webView.takeSnapshot(with: nil) { [weak self] img, _ in
            Task { @MainActor in
                if let img {
                    UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
                    self?.showToast("Đã lưu ảnh chụp khung hình sạch vào Ảnh")
                } else {
                    self?.showToast("Không chụp được khung hình lúc này")
                }
            }
        }
    }

    func refreshCookieLoginState(completion: ((Bool) -> Void)? = nil) {
        WKWebsiteDataStore.default().httpCookieStore.getAllCookies { [weak self] cookies in
            let loggedIn = cookies.contains { c in
                (c.domain.contains("youtube.com") || c.domain.contains("google.com")) &&
                (c.name == "SAPISID" || c.name == "__Secure-3PAPISID")
            }
            Task { @MainActor in
                self?.isSignedIn = loggedIn
                completion?(loggedIn)
            }
        }
    }

    func signOutGoogle() {
        let store = WKWebsiteDataStore.default()
        store.fetchDataRecords(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes()) { records in
            store.removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), for: records) {
                Task { @MainActor [weak self] in
                    self?.isSignedIn = false
                    self?.loadUrl("https://m.youtube.com/")
                    self?.showToast("Đã đăng xuất sạch tài khoản Google")
                }
            }
        }
    }

    func openGoogleSignInSheet(initialUrl: String? = nil) {
        let resolvedUrl = initialUrl ?? Self.googleSignInUrl
        if oauthWebView != nil, oauthOpeningUrl == resolvedUrl { return }
        oauthOpeningUrl = resolvedUrl
        oauthSawAuthDomain = AdBlockUrlHelper.isGoogleAuthUrl(resolvedUrl)
        oauthPopupWebView = nil
        oauthStatusText = "Đang mở trang đăng nhập Google..."

        // Pure, isolated WKWebView with zero JS bridges and zero content blockers (prevents Google WebView blocks)
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()
        config.allowsInlineMediaPlayback = true
        config.preferences.javaScriptCanOpenWindowsAutomatically = true
        config.userContentController = WKUserContentController()

        let popup = WKWebView(frame: .zero, configuration: config)
        popup.customUserAgent = Self.safariMobileUA
        popup.backgroundColor = .black
        popup.navigationDelegate = self
        popup.uiDelegate = self
        let target = URL(string: resolvedUrl) ?? URL(string: Self.googleSignInUrl)!
        popup.load(URLRequest(url: target))
        oauthWebView = popup
    }

    func reloadOAuthSheet() {
        oauthStatusText = "Đang tải lại..."
        (oauthPopupWebView ?? oauthWebView)?.reload()
    }

    func resetOAuthSessionCookies() {
        oauthStatusText = "Đang xóa phiên cũ..."
        oauthSawAuthDomain = false
        oauthPopupWebView = nil
        let store = WKWebsiteDataStore.default()
        store.fetchDataRecords(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes()) { records in
            store.removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), for: records) {
                Task { @MainActor [weak self] in
                    guard let self else { return }
                    self.isSignedIn = false
                    if let url = URL(string: Self.googleSignInUrl) {
                        self.oauthWebView?.load(URLRequest(url: url))
                    }
                    self.oauthStatusText = "Phiên mới — mời đăng nhập"
                }
            }
        }
    }

    func closeOAuthSheetAndSync(forceReloadMain: Bool = false) {
        oauthPopupWebView = nil
        oauthWebView = nil
        oauthOpeningUrl = ""
        refreshCookieLoginState { [weak self] signedIn in
            guard let self else { return }
            if signedIn || forceReloadMain {
                self.loadUrl("https://m.youtube.com/")
                if signedIn {
                    self.showToast("Đăng nhập Google thành công!")
                }
            }
        }
    }

    // MARK: - WKScriptMessageHandler
    nonisolated func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        MainActor.assumeIsolated {
            guard let body = message.body as? [String: Any], let ev = body["event"] as? String else { return }
            switch ev {
            case "adBlocked":
                let delta = (body["delta"] as? Int) ?? 0
                if delta > 0, let prefs = self.prefs {
                    prefs.blockedCount += delta
                }
            case "videoChanged":
                let vid = (body["videoId"] as? String) ?? ""
                let url = (body["url"] as? String) ?? ""
                self.videoId = vid
                if !url.isEmpty {
                    self.currentUrl = url
                    if let prefs = self.prefs, !prefs.incognitoMode { prefs.lastUrl = url }
                }
                self.fetchSidecarVideoIntel(videoId: vid)
            case "sponsorSkipped":
                let cat = (body["category"] as? String) ?? "sponsor"
                self.showToast("SponsorBlock: Đã tua qua \(cat)")
            case "playbackState":
                let playing = (body["playing"] as? Bool) ?? false
                let wasPlaying = self.isPlaying
                let t = (body["title"] as? String) ?? "YT Clean Pro"
                let c = (body["channel"] as? String) ?? "YouTube"
                let pos = (body["positionMs"] as? Int64) ?? Int64((body["positionMs"] as? Int) ?? 0)
                let dur = (body["durationMs"] as? Int64) ?? Int64((body["durationMs"] as? Int) ?? 0)
                let vid = (body["videoId"] as? String) ?? self.videoId
                self.isPlaying = playing
                self.title = t
                self.channel = c
                self.positionMs = pos
                self.durationMs = dur
                if !vid.isEmpty { self.videoId = vid }
                if playing && !wasPlaying { self.audioSession?.activateAudioSession() }
                self.audioSession?.updateNowPlaying(title: t, channel: c, playing: playing, positionMs: pos, durationMs: dur, videoId: self.videoId)
            default:
                break
            }
        }
    }

    private func fetchSidecarVideoIntel(videoId: String) {
        guard !videoId.isEmpty, let prefs else { return }
        if prefs.sponsorBlockEnabled {
            Task {
                let segs = await SponsorBlockClient.fetchSegments(videoId: videoId)
                if let data = try? JSONEncoder().encode(segs), let json = String(data: data, encoding: .utf8) {
                    self.evalJs("window.__YTCleanPro && window.__YTCleanPro.setSponsorSegments(\(json));")
                }
            }
        }
        if prefs.rydEnabled {
            Task {
                if let compact = await RydClient.fetchDislikeText(videoId: videoId) {
                    let safe = compact.replacingOccurrences(of: "'", with: "")
                    self.evalJs("window.__YTCleanPro && window.__YTCleanPro.setDislikeText('\(safe)');")
                }
            }
        }
    }

    // MARK: - WKNavigationDelegate & WKUIDelegate
    nonisolated func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
        MainActor.assumeIsolated {
            let urlStr = webView.url?.absoluteString ?? ""
            if webView === self.oauthWebView || webView === self.oauthPopupWebView {
                if AdBlockUrlHelper.isGoogleAuthUrl(urlStr) {
                    self.oauthSawAuthDomain = true
                    self.oauthStatusText = "Đang xác thực Google..."
                }
            }
        }
    }

    nonisolated func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        MainActor.assumeIsolated {
            let urlStr = webView.url?.absoluteString ?? ""
            if webView === self.oauthWebView || webView === self.oauthPopupWebView {
                if AdBlockUrlHelper.isGoogleAuthUrl(urlStr) {
                    self.oauthSawAuthDomain = true
                }
                self.refreshCookieLoginState { [weak self] signedIn in
                    guard let self else { return }
                    let hostLower = URL(string: urlStr)?.host?.lowercased() ?? ""
                    let returnedYt = AdBlockUrlHelper.isReturnedYouTubeSessionUrl(urlStr)
                    let landedAccount = hostLower.hasPrefix("myaccount.google.")
                    if signedIn {
                        self.oauthStatusText = "Đăng nhập thành công!"
                        if self.oauthSawAuthDomain && (returnedYt || landedAccount) {
                            self.closeOAuthSheetAndSync(forceReloadMain: true)
                        }
                    } else if AdBlockUrlHelper.isGoogleAuthUrl(urlStr) {
                        self.oauthStatusText = "Đăng nhập Google"
                    }
                }
                return
            }
            self.currentUrl = urlStr
            self.canGoBack = webView.canGoBack
            self.canGoForward = webView.canGoForward
            self.isAuthFlow = AdBlockUrlHelper.isGoogleAuthUrl(urlStr)
            self.refreshCookieLoginState()
            if !self.isAuthFlow {
                self.syncConfigToEngine()
            }
        }
    }

    nonisolated func webView(
        _ webView: WKWebView,
        decidePolicyFor navigationAction: WKNavigationAction,
        decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
    ) {
        MainActor.assumeIsolated {
            let urlStr = navigationAction.request.url?.absoluteString ?? ""
            let scheme = navigationAction.request.url?.scheme?.lowercased() ?? ""
            let isMainFrame = navigationAction.targetFrame?.isMainFrame ?? true

            if webView === self.oauthWebView || webView === self.oauthPopupWebView {
                if scheme == "http" || scheme == "https" {
                    decisionHandler(.allow)
                } else {
                    self.refreshCookieLoginState { [weak self] signedIn in
                        if signedIn {
                            self?.closeOAuthSheetAndSync(forceReloadMain: true)
                        }
                    }
                    decisionHandler(.cancel)
                }
                return
            }

            if scheme == "http" || scheme == "https" {
                if isMainFrame && AdBlockUrlHelper.isGoogleSignInEntryUrl(urlStr) {
                    decisionHandler(.cancel)
                    self.openGoogleSignInSheet(initialUrl: urlStr)
                    return
                }
                if let host = navigationAction.request.url?.host,
                   !AdBlockUrlHelper.isInternalGoogleOrYouTubeHost(host),
                   navigationAction.navigationType == .linkActivated {
                    if let url = URL(string: urlStr) {
                        UIApplication.shared.open(url, options: [:], completionHandler: nil)
                    }
                    decisionHandler(.cancel)
                    return
                }
                decisionHandler(.allow)
            } else {
                decisionHandler(.cancel)
            }
        }
    }

    nonisolated func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        return MainActor.assumeIsolated {
            if webView === self.oauthWebView || webView === self.oauthPopupWebView {
                let child = WKWebView(frame: .zero, configuration: configuration)
                child.customUserAgent = Self.safariMobileUA
                child.backgroundColor = .black
                child.navigationDelegate = self
                child.uiDelegate = self
                self.oauthPopupWebView = child
                return child
            }
            if navigationAction.targetFrame == nil {
                let req = navigationAction.request
                let urlStr = req.url?.absoluteString ?? ""
                if AdBlockUrlHelper.isGoogleSignInEntryUrl(urlStr) {
                    self.openGoogleSignInSheet(initialUrl: urlStr)
                } else {
                    webView.load(req)
                }
            }
            return nil
        }
    }

    nonisolated func webViewDidClose(_ webView: WKWebView) {
        MainActor.assumeIsolated {
            if webView === self.oauthPopupWebView {
                self.oauthPopupWebView = nil
                self.refreshCookieLoginState { [weak self] signedIn in
                    guard let self else { return }
                    if signedIn && self.oauthSawAuthDomain {
                        self.closeOAuthSheetAndSync(forceReloadMain: true)
                    }
                }
            }
        }
    }
}

struct CleanWebViewRepresentable: UIViewRepresentable {
    @ObservedObject var store: WebPlayerStore
    let initialUrl: String

    func makeUIView(context: Context) -> WKWebView {
        store.makeWebView(initialUrl: initialUrl)
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
