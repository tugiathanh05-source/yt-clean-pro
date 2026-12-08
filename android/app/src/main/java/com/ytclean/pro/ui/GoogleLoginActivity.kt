package com.ytclean.pro.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.ytclean.pro.R
import com.ytclean.pro.adblock.AdBlockUrlFilter

/**
 * Dedicated 100% clean Google Sign-In Activity:
 * - ZERO JavascriptInterface (prevents Google BotGuard WebView detection)
 * - ZERO Adblock interception or JS injection
 * - Exact system Chromium User-Agent with only "; wv" and "Version/x.y" removed (matches Sec-CH-UA 100%)
 * - Strips X-Requested-With header via AndroidX WebSettingsCompat
 * - Uses official https://m.youtube.com/signin entrypoint so YouTube generates a valid signed redirect
 * - Auto-flushes cookies and auto-returns to MainActivity immediately once login completes!
 */
class GoogleLoginActivity : AppCompatActivity() {

    private lateinit var loginWebView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var statusLabel: TextView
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

        // Clean Native Top Bar with explicit "Quay lại App" button
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 12), UiKit.dp(this@GoogleLoginActivity, 8), UiKit.dp(this@GoogleLoginActivity, 12), UiKit.dp(this@GoogleLoginActivity, 8))
        }

        val backBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Back To App"
            background = UiKit.roundedBg(this@GoogleLoginActivity, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_ACCENT_GREEN, 1)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 12), UiKit.dp(this@GoogleLoginActivity, 8), UiKit.dp(this@GoogleLoginActivity, 14), UiKit.dp(this@GoogleLoginActivity, 8))
            setOnClickListener { completeAndReturn() }
        }
        backBtn.addView(UiKit.iconView(this, R.drawable.ic_close, 16, UiKit.COLOR_ACCENT_GREEN))
        backBtn.addView(TextView(this).apply {
            text = "Quay lại YouTube"
            textSize = 13f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(this@GoogleLoginActivity, 6), 0, 0, 0)
        })
        topBar.addView(backBtn)

        statusLabel = TextView(this).apply {
            text = "Đăng nhập Google An Toàn"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        topBar.addView(statusLabel)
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
        configureCleanLoginWebView(loginWebView)
        root.addView(loginWebView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)

        // Official YouTube Mobile sign-in entrypoint -> generates valid signed Google OAuth continue URL
        loginWebView.loadUrl("https://m.youtube.com/signin")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureCleanLoginWebView(wv: WebView) {
        val ws = wv.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.setSupportMultipleWindows(false)
        ws.javaScriptCanOpenWindowsAutomatically = false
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
                if (url != null && AdBlockUrlFilter.isGoogleAuthUrl(url)) {
                    sawAuthDomain = true
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE
                CookieManager.getInstance().flush()
                wv.requestFocus(View.FOCUS_DOWN)

                val u = url ?: return
                val signedIn = hasGoogleSessionCookies()

                // Auto-return to MainActivity as soon as Google redirects back to YouTube (or lands on myaccount after signing in)
                if (sawAuthDomain && signedIn) {
                    val lower = u.lowercase()
                    val returnedToYoutube = (lower.contains("m.youtube.com") || lower.contains("www.youtube.com") || lower.contains("music.youtube.com")) &&
                        !lower.contains("/signin") && !lower.contains("/servicelogin")
                    val stuckOnMyAccount = lower.contains("myaccount.google.")
                    if (returnedToYoutube || stuckOnMyAccount) {
                        completeAndReturn()
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val urlStr = uri.toString()
                val scheme = (uri.scheme ?: "").lowercase()

                // Intercept intent:// or vnd.youtube:// post-login redirect and return cleanly to app!
                if (scheme == "intent" || scheme == "vnd.youtube" || scheme == "youtube") {
                    CookieManager.getInstance().flush()
                    if (hasGoogleSessionCookies()) {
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
                    CookieManager.getInstance().flush()
                    if (hasGoogleSessionCookies()) {
                        completeAndReturn()
                    }
                }
            }
        }

        wv.webChromeClient = WebChromeClient()
    }

    private fun hasGoogleSessionCookies(): Boolean {
        val yt = CookieManager.getInstance().getCookie("https://m.youtube.com") ?: ""
        val gg = CookieManager.getInstance().getCookie("https://accounts.google.com") ?: ""
        return yt.contains("SAPISID=") || yt.contains("LOGIN_INFO=") || gg.contains("SAPISID=") || gg.contains("SID=")
    }

    private fun completeAndReturn() {
        if (finishedReturn) return
        finishedReturn = true
        CookieManager.getInstance().flush()
        setResult(if (hasGoogleSessionCookies()) Activity.RESULT_OK else Activity.RESULT_CANCELED)
        finish()
    }

    override fun onDestroy() {
        try {
            loginWebView.stopLoading()
            loginWebView.destroy()
        } catch (_: Throwable) {}
        super.onDestroy()
    }

    companion object {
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
