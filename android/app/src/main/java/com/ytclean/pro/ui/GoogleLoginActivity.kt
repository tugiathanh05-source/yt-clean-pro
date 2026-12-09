package com.ytclean.pro.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Bundle
import android.os.Message
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.ytclean.pro.R
import com.ytclean.pro.adblock.AdBlockUrlFilter

/**
 * Dedicated 100% clean Google Sign-In Activity (v3.2.0 Hardened):
 * - ZERO JavascriptInterface (prevents Google BotGuard WebView detection)
 * - ZERO Adblock interception or JS injection
 * - Exact system Chromium User-Agent with only "; wv" and "Version/x.y" removed (matches Sec-CH-UA 100%)
 * - Strips X-Requested-With header via AndroidX WebSettingsCompat
 * - Supports Google 2FA / Passkey / OAuth popups via onCreateWindow with full IME focus
 * - Strict YouTube SAPISID / __Secure-3PAPISID cookie check (never closes prematurely on stale SID/LOGIN_INFO)
 * - Built-in "Thử lại" and "Xóa phiên cũ" recovery controls in top bar
 */
class GoogleLoginActivity : AppCompatActivity() {

    private lateinit var loginWebView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var statusLabel: TextView
    private var popupDialog: AlertDialog? = null
    private var sawAuthDomain = false
    private var finishedReturn = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Clean Native Top Bar with "Quay lại", "Thử lại", and "Xóa phiên cũ"
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 8), UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 8))
        }

        val backBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Back To App"
            background = UiKit.roundedBg(this@GoogleLoginActivity, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_ACCENT_GREEN, 1)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 8), UiKit.dp(this@GoogleLoginActivity, 12), UiKit.dp(this@GoogleLoginActivity, 8))
            setOnClickListener { completeAndReturn() }
        }
        backBtn.addView(UiKit.iconView(this, R.drawable.ic_close, 16, UiKit.COLOR_ACCENT_GREEN))
        backBtn.addView(TextView(this).apply {
            text = "Quay lại"
            textSize = 12f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 5), 0, 0, 0)
        })
        topBar.addView(backBtn)

        statusLabel = TextView(this).apply {
            text = "Đăng nhập Google"
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(statusLabel)

        val reloadBtn = TextView(this).apply {
            text = "Thử lại"
            textSize = 12f
            contentDescription = "Login Reload"
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(this@GoogleLoginActivity, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 7), UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 7))
            setOnClickListener {
                statusLabel.text = "Đang tải lại..."
                loginWebView.reload()
            }
        }
        topBar.addView(reloadBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            rightMargin = UiKit.dp(this@GoogleLoginActivity, 6)
        })

        val resetBtn = TextView(this).apply {
            text = "Phiên mới"
            textSize = 12f
            contentDescription = "Login Fresh Session"
            setTextColor(UiKit.COLOR_ACCENT_AMBER)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(this@GoogleLoginActivity, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_ACCENT_AMBER, 1)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 7), UiKit.dp(this@GoogleLoginActivity, 10), UiKit.dp(this@GoogleLoginActivity, 7))
            setOnClickListener {
                statusLabel.text = "Đang xóa cookie cũ..."
                sawAuthDomain = false
                CookieManager.getInstance().removeAllCookies {
                    CookieManager.getInstance().flush()
                    runOnUiThread {
                        loginWebView.clearCache(true)
                        loginWebView.loadUrl(GOOGLE_SIGNIN_URL)
                        Toast.makeText(this@GoogleLoginActivity, "Đã xóa phiên cũ — mời đăng nhập lại", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        topBar.addView(resetBtn)

        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 56)))

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            visibility = View.VISIBLE
        }
        root.addView(progressBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 3)))

        loginWebView = WebView(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }
        configureCleanLoginWebView(loginWebView, isPopup = false)
        root.addView(loginWebView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)

        val clearFirst = intent.getBooleanExtra(EXTRA_CLEAR_COOKIES_FIRST, false)
        if (clearFirst) {
            CookieManager.getInstance().removeAllCookies {
                CookieManager.getInstance().flush()
                runOnUiThread { loginWebView.loadUrl(GOOGLE_SIGNIN_URL) }
            }
        } else {
            loginWebView.loadUrl(GOOGLE_SIGNIN_URL)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureCleanLoginWebView(wv: WebView, isPopup: Boolean) {
        val ws = wv.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.setSupportMultipleWindows(true)
        ws.javaScriptCanOpenWindowsAutomatically = true
        ws.userAgentString = buildExactSystemChromeUa(this)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            try {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(ws, emptySet())
            } catch (_: Throwable) {}
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progressBar.visibility = View.VISIBLE
                CookieManager.getInstance().flush()
                if (url != null && AdBlockUrlFilter.isGoogleAuthUrl(url)) {
                    sawAuthDomain = true
                    statusLabel.text = "Đang xác thực Google..."
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE
                CookieManager.getInstance().flush()

                val u = url ?: return
                val lower = u.lowercase()
                val ytSignedIn = hasYouTubeSessionCookies()

                if (ytSignedIn) {
                    statusLabel.text = "Đăng nhập thành công!"
                } else if (AdBlockUrlFilter.isGoogleAuthUrl(u)) {
                    statusLabel.text = "Đăng nhập Google"
                }

                // Auto-return ONLY after user went through auth AND YouTube itself received SAPISID cookie
                if (sawAuthDomain && ytSignedIn) {
                    val returnedToYoutube = (lower.contains("m.youtube.com") || lower.contains("www.youtube.com") || lower.contains("music.youtube.com")) &&
                        !lower.contains("/signin") && !lower.contains("/servicelogin") && !lower.contains("checkcookie")
                    val stuckOnMyAccount = lower.contains("myaccount.google.")
                    if (returnedToYoutube || stuckOnMyAccount) {
                        if (isPopup) {
                            popupDialog?.dismiss()
                            popupDialog = null
                        }
                        completeAndReturn()
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val urlStr = uri.toString()
                val scheme = (uri.scheme ?: "").lowercase()

                // Intercept intent:// or vnd.youtube:// post-login redirect and return cleanly to app
                if (scheme == "intent" || scheme == "vnd.youtube" || scheme == "youtube") {
                    CookieManager.getInstance().flush()
                    if (hasYouTubeSessionCookies()) {
                        completeAndReturn()
                    } else {
                        view?.loadUrl(AdBlockUrlFilter.extractFallbackUrlFromIntentUri(urlStr))
                    }
                    return true
                }
                if (scheme != "http" && scheme != "https") {
                    return true
                }

                // Keep ALL http/https login hops inside this single clean WebView
                return false
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val failedUrl = request.url?.toString() ?: ""
                    CookieManager.getInstance().flush()
                    if (failedUrl.startsWith("intent://") || failedUrl.startsWith("vnd.youtube:")) {
                        if (hasYouTubeSessionCookies()) {
                            completeAndReturn()
                        } else {
                            view?.loadUrl(AdBlockUrlFilter.extractFallbackUrlFromIntentUri(failedUrl))
                        }
                    } else {
                        statusLabel.text = "Lỗi mạng — bấm Thử lại"
                    }
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val childWv = WebView(this@GoogleLoginActivity).apply {
                    isFocusable = true
                    isFocusableInTouchMode = true
                }
                configureCleanLoginWebView(childWv, isPopup = true)
                val dlg = AlertDialog.Builder(this@GoogleLoginActivity)
                    .setView(childWv)
                    .setNegativeButton("Đóng") { d, _ ->
                        childWv.destroy()
                        d.dismiss()
                    }
                    .create()
                popupDialog?.dismiss()
                popupDialog = dlg
                dlg.show()
                dlg.window?.clearFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                )
                @Suppress("DEPRECATION")
                dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = childWv
                resultMsg?.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                popupDialog?.dismiss()
                popupDialog = null
                CookieManager.getInstance().flush()
                if (sawAuthDomain && hasYouTubeSessionCookies()) {
                    completeAndReturn()
                }
            }
        }
    }

    private fun hasYouTubeSessionCookies(): Boolean {
        val mYt = CookieManager.getInstance().getCookie("https://m.youtube.com") ?: ""
        val wYt = CookieManager.getInstance().getCookie("https://www.youtube.com") ?: ""
        return mYt.contains("SAPISID=") || mYt.contains("__Secure-3PAPISID=") ||
            wYt.contains("SAPISID=") || wYt.contains("__Secure-3PAPISID=")
    }

    private fun completeAndReturn() {
        if (finishedReturn) return
        finishedReturn = true
        popupDialog?.dismiss()
        popupDialog = null
        CookieManager.getInstance().flush()
        setResult(if (hasYouTubeSessionCookies()) Activity.RESULT_OK else Activity.RESULT_CANCELED)
        finish()
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        popupDialog?.dismiss()
        popupDialog = null
        try {
            loginWebView.stopLoading()
            loginWebView.destroy()
        } catch (_: Throwable) {}
        super.onDestroy()
    }

    companion object {
        const val EXTRA_CLEAR_COOKIES_FIRST = "clear_cookies_first"
        private const val GOOGLE_SIGNIN_URL = "https://m.youtube.com/signin"

        /**
         * Derives User-Agent from the device's real Chromium WebView version,
         * removing only "; wv" and "Version/x.y" so User-Agent matches Sec-CH-UA 100%.
         */
        fun buildExactSystemChromeUa(context: android.content.Context): String {
            return try {
                val raw = WebSettings.getDefaultUserAgent(context)
                raw.replace("; wv", "")
                    .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
            } catch (_: Throwable) {
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            }
        }
    }
}
