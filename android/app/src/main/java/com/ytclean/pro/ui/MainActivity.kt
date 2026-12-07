package com.ytclean.pro.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.util.Base64
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.ytclean.pro.adblock.AdBlockUrlFilter
import com.ytclean.pro.adblock.JsEngineInjector
import com.ytclean.pro.adblock.RydClient
import com.ytclean.pro.adblock.SponsorBlockClient
import com.ytclean.pro.audio.AudioEffectsManager
import com.ytclean.pro.audio.AudioFocusController
import com.ytclean.pro.audio.ShakeDetector
import com.ytclean.pro.data.AppPrefs
import com.ytclean.pro.data.BookmarkAndQueueStore
import com.ytclean.pro.data.GitHubUpdater
import com.ytclean.pro.data.QueueItem
import com.ytclean.pro.data.VideoBookmark
import com.ytclean.pro.player.CleanWebView
import com.ytclean.pro.player.JsBridge
import com.ytclean.pro.player.JsBridgeListener
import com.ytclean.pro.player.MediaControlCallback
import com.ytclean.pro.player.PipController
import com.ytclean.pro.player.PlaybackForegroundService
import com.ytclean.pro.player.SleepTimerManager
import com.ytclean.pro.rider.PocketRainLockOverlay
import com.ytclean.pro.rider.RiderHudOverlay
import com.ytclean.pro.rider.SpeedVolumeController
import com.ytclean.pro.rider.VoiceAnnouncerManager
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), JsBridgeListener, MediaControlCallback {

    private lateinit var prefs: AppPrefs
    private lateinit var rootLayout: FrameLayout
    private lateinit var webView: CleanWebView
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var nightDimmerView: View
    private lateinit var floatingBar: LinearLayout
    private lateinit var adBadgeView: TextView
    private lateinit var timerBadgeView: TextView
    private lateinit var riderHud: RiderHudOverlay
    private lateinit var pocketLock: PocketRainLockOverlay

    private lateinit var sleepTimer: SleepTimerManager
    private lateinit var audioEffects: AudioEffectsManager
    private lateinit var audioFocus: AudioFocusController
    private lateinit var shakeDetector: ShakeDetector
    private lateinit var speedVolume: SpeedVolumeController
    private lateinit var voiceAnnouncer: VoiceAnnouncerManager

    private val bgExecutor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var playbackService: PlaybackForegroundService? = null
    private var serviceBound = false
    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var isCurrentlyPlaying = false
    private var currentTitle = "YT Clean Pro"
    private var currentChannel = "YouTube"
    private var currentVideoId = ""
    private var currentSpeedKmh = 0
    private var isMusicMode = false

    // Volume long-press state for glove/pocket track switching
    private var volUpDownTime = 0L
    private var volDownDownTime = 0L
    private var volLongPressHandled = false
    private val volUpRunnable = Runnable {
        if (prefs.volumeLongPressTrackControl) {
            volLongPressHandled = true
            onMediaNext()
            toast("⏭ Qua bài (Nhấn giữ Vol+)")
        }
    }
    private val volDownRunnable = Runnable {
        if (prefs.volumeLongPressTrackControl) {
            volLongPressHandled = true
            onMediaPrev()
            toast("⏮ Lùi bài (Nhấn giữ Vol-)")
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? PlaybackForegroundService.LocalBinder ?: return
            playbackService = binder.getService().also {
                it.controlCallback = this@MainActivity
                it.updatePlaybackState(isCurrentlyPlaying, currentTitle, currentChannel, 0L, 0L)
            }
            serviceBound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceBound = false
            playbackService = null
        }
    }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PipController.ACTION_PIP_PREV -> onMediaPrev()
                PipController.ACTION_PIP_TOGGLE -> evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()")
                PipController.ACTION_PIP_NEXT -> onMediaNext()
            }
        }
    }

    private val voiceSearchLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val query = matches?.firstOrNull()?.trim()
            if (!query.isNullOrEmpty()) {
                val enc = URLEncoder.encode(query, "UTF-8")
                val targetUrl = if (isMusicMode) {
                    "https://music.youtube.com/search?q=$enc"
                } else {
                    "https://m.youtube.com/results?search_query=$enc"
                }
                webView.loadUrl(targetUrl)
                riderHud.visibility = View.GONE
                toast("🎤 Tìm: $query")
            }
        }

    private val exportBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(prefs.exportAllToJson().toByteArray(Charsets.UTF_8))
                    }
                    toast("Đã sao lưu cài đặt JSON thành công!")
                } catch (_: Throwable) {
                    toast("Lỗi khi lưu file JSON")
                }
            }
        }

    private val importBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                try {
                    val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    if (prefs.importAllFromJson(content)) {
                        syncAllPreferencesToEngine()
                        toast("Đã khôi phục cài đặt thành công!")
                    } else {
                        toast("File JSON không hợp lệ")
                    }
                } catch (_: Throwable) {
                    toast("Lỗi khi đọc file JSON")
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = AppPrefs(this)

        initManagers()
        buildUi()
        configureWebView()
        requestEssentialPermissions()
        bindPlaybackService()
        registerPipActions()

        val initialUrl = extractIncomingUrl(intent) ?: if (prefs.incognitoMode) {
            "https://m.youtube.com/"
        } else {
            prefs.lastUrl
        }
        isMusicMode = initialUrl.contains("music.youtube.com")
        webView.loadUrl(initialUrl)
    }

    private fun initManagers() {
        audioEffects = AudioEffectsManager()
        audioEffects.applyPreset(prefs.eqPreset, prefs.loudnessGainMb)

        audioFocus = AudioFocusController(
            context = this,
            onDuckVolume = { scale ->
                mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale($scale)") }
            },
            onPauseRequested = {
                mainHandler.post { onMediaPause() }
            },
            onResumeRequested = {
                mainHandler.post { onMediaPlay() }
            }
        )

        sleepTimer = SleepTimerManager(
            onTickRemainingMs = { rem ->
                mainHandler.post {
                    if (rem > 0L) {
                        timerBadgeView.visibility = View.VISIBLE
                        timerBadgeView.text = "⏱ ${SleepTimerManager.formatRemaining(rem)}"
                    } else {
                        timerBadgeView.visibility = View.GONE
                    }
                }
            },
            onVolumeScale = { scale ->
                mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale($scale)") }
            },
            onTimerFinished = {
                mainHandler.post {
                    onMediaPause()
                    toast("⏱ Đã hết hẹn giờ — tự động tạm dừng")
                }
            }
        )

        shakeDetector = ShakeDetector(this) {
            mainHandler.post {
                onMediaNext()
                toast("📳 Lắc máy — Qua bài")
            }
        }
        if (prefs.shakeToSkipEnabled) shakeDetector.start()

        speedVolume = SpeedVolumeController(this) { kmh ->
            currentSpeedKmh = kmh
            mainHandler.post { riderHud.updateNowPlaying(currentTitle, isCurrentlyPlaying, kmh) }
        }
        if (prefs.speedAdaptiveVolume) speedVolume.start()

        voiceAnnouncer = VoiceAnnouncerManager(this).apply {
            init()
            configure(prefs.voiceTimeIntervalMin, prefs.lowBatteryVoiceAlert)
        }
    }

    private fun buildUi() {
        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        webView = CleanWebView(this).apply {
            keepPlayingInBackground = prefs.backgroundPlayEnabled
            setBackgroundColor(Color.BLACK)
        }
        rootLayout.addView(webView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        fullscreenContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        rootLayout.addView(fullscreenContainer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Compact floating pill bar at bottom-right
        floatingBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 10, 16, 10)
            background = GradientDrawable().apply {
                setColor(Color.argb(225, 15, 23, 42))
                cornerRadius = 999f
                setStroke(2, Color.parseColor("#10B981"))
            }
        }

        val riderQuickBtn = TextView(this).apply {
            text = "🏍️"
            textSize = 16f
            setPadding(10, 4, 14, 4)
            setOnClickListener { openRiderHud() }
        }

        val musicSwitchBtn = TextView(this).apply {
            text = "🎵"
            textSize = 16f
            setPadding(8, 4, 14, 4)
            setOnClickListener { toggleYoutubeAndMusic() }
        }

        adBadgeView = TextView(this).apply {
            text = "🛡 ${prefs.blockedCount}"
            textSize = 12f
            setTextColor(Color.parseColor("#10B981"))
            setTypeface(null, Typeface.BOLD)
            setPadding(6, 4, 10, 4)
            setOnClickListener { showControlSheet() }
        }

        timerBadgeView = TextView(this).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#F59E0B"))
            setTypeface(null, Typeface.BOLD)
            setPadding(4, 4, 10, 4)
            visibility = View.GONE
            setOnClickListener { showSleepTimerDialog() }
        }

        val menuBtn = TextView(this).apply {
            text = "⚙ Pro"
            textSize = 12f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(8, 4, 6, 4)
            setOnClickListener { showControlSheet() }
        }

        floatingBar.addView(riderQuickBtn)
        floatingBar.addView(musicSwitchBtn)
        floatingBar.addView(adBadgeView)
        floatingBar.addView(timerBadgeView)
        floatingBar.addView(menuBtn)

        val pillLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            rightMargin = 24
            bottomMargin = 148
        }
        rootLayout.addView(floatingBar, pillLp)

        // Rider HUD Overlay
        riderHud = RiderHudOverlay(
            context = this,
            onPrev = { onMediaPrev() },
            onPlayPause = { evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()") },
            onNext = { onMediaNext() },
            onVoiceSearch = { launchVoiceSearch() },
            onPocketLock = { pocketLock.lock() },
            onToggleDimmer = { cycleNightDimmer() },
            onPlaylistSelected = { url ->
                webView.loadUrl(url)
                toast("▶ Đang mở playlist đi đường...")
            },
            onExitHud = { floatingBar.visibility = View.VISIBLE }
        )
        rootLayout.addView(riderHud, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Pocket & Rain Touch Lock Overlay
        pocketLock = PocketRainLockOverlay(this) {
            toast("🔓 Đã mở khóa cảm ứng")
        }
        rootLayout.addView(pocketLock, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Night Dimmer non-blocking tint overlay (must stay on top, non-clickable)
        nightDimmerView = View(this).apply {
            isClickable = false
            isFocusable = false
        }
        applyNightDimmer(prefs.nightDimmerLevel)
        rootLayout.addView(nightDimmerView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        setContentView(rootLayout)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val ws = webView.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.mediaPlaybackRequiresUserGesture = false
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.databaseEnabled = true
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.userAgentString = ws.userAgentString.replace("; wv", "")

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.addJavascriptInterface(JsBridge(this), "YTCleanBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString()
                if (AdBlockUrlFilter.shouldBlock(url, prefs.adBlockEnabled)) {
                    onAdBlocked(1)
                    return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                injectEngine()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectEngine()
                syncAllPreferencesToEngine()
                if (!url.isNullOrBlank() && !prefs.incognitoMode && url.contains("youtube.com")) {
                    prefs.lastUrl = url
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val host = (uri.host ?: "").lowercase()
                if (host.endsWith("youtube.com") || host == "youtu.be" || host.endsWith("google.com") || host.endsWith("googleapis.com")) {
                    return false
                }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: Throwable) {}
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customFullscreenView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customFullscreenView = view
                customViewCallback = callback
                fullscreenContainer.addView(view)
                fullscreenContainer.visibility = View.VISIBLE
                floatingBar.visibility = View.GONE
            }

            override fun onHideCustomView() {
                customFullscreenView?.let { fullscreenContainer.removeView(it) }
                customFullscreenView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                fullscreenContainer.visibility = View.GONE
                floatingBar.visibility = View.VISIBLE
            }
        }
    }

    private fun injectEngine() {
        try {
            val script = JsEngineInjector.loadEngineScript(this)
            webView.evaluateJavascript(script, null)
        } catch (_: Throwable) {}
    }

    private fun syncAllPreferencesToEngine() {
        webView.keepPlayingInBackground = prefs.backgroundPlayEnabled
        audioEffects.applyPreset(prefs.eqPreset, prefs.loudnessGainMb)
        voiceAnnouncer.configure(prefs.voiceTimeIntervalMin, prefs.lowBatteryVoiceAlert)
        applyNightDimmer(prefs.nightDimmerLevel)
        evalJs("window.__YTCleanPro && window.__YTCleanPro.setConfig(${prefs.toJsConfigJson()})")
    }

    private fun evalJs(js: String) {
        if (!isFinishing && !isDestroyed) {
            webView.evaluateJavascript(js, null)
        }
    }

    // --- JsBridgeListener callbacks ---
    override fun onAdBlocked(delta: Int) {
        if (delta <= 0) return
        val updated = prefs.blockedCount + delta
        prefs.blockedCount = updated
        mainHandler.post { adBadgeView.text = "🛡 $updated" }
    }

    override fun onVideoChanged(videoId: String, url: String) {
        currentVideoId = videoId
        if (!prefs.incognitoMode && url.isNotBlank()) prefs.lastUrl = url

        if (prefs.sponsorBlockEnabled) {
            bgExecutor.execute {
                val segs = SponsorBlockClient.fetchSegments(videoId)
                val json = SponsorBlockClient.toJsonArrayString(segs)
                mainHandler.post {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.setSponsorSegments($json)")
                }
            }
        }
        if (prefs.rydEnabled) {
            bgExecutor.execute {
                val info = RydClient.fetch(videoId)
                if (info != null) {
                    val formatted = RydClient.formatCompact(info.dislikes)
                    mainHandler.post {
                        evalJs("window.__YTCleanPro && window.__YTCleanPro.setDislikeText('$formatted')")
                    }
                }
            }
        }
    }

    override fun onSponsorSkipped(category: String) {
        mainHandler.post { toast("⏭ SponsorBlock: Đã tua qua $category") }
    }

    override fun onPlaybackState(
        playing: Boolean,
        title: String,
        channel: String,
        positionMs: Long,
        durationMs: Long,
        videoId: String
    ) {
        isCurrentlyPlaying = playing
        currentTitle = title
        currentChannel = channel
        if (videoId.isNotBlank()) currentVideoId = videoId

        mainHandler.post {
            if (playing) audioFocus.requestFocus()
            playbackService?.updatePlaybackState(playing, title, channel, positionMs, durationMs)
            riderHud.updateNowPlaying(title, playing, currentSpeedKmh)
            if (isInPictureInPictureMode) {
                try {
                    setPictureInPictureParams(PipController.buildParams(this, playing))
                } catch (_: Throwable) {}
            }
        }
    }

    // --- MediaControlCallback ---
    override fun onMediaPlay() {
        mainHandler.post {
            audioFocus.requestFocus()
            evalJs("window.__YTCleanPro && window.__YTCleanPro.play()")
        }
    }

    override fun onMediaPause() {
        mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.pause()") }
    }

    override fun onMediaNext() {
        mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.nextTrack()") }
    }

    override fun onMediaPrev() {
        mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.prevTrack()") }
    }

    override fun onMediaStop() {
        mainHandler.post {
            evalJs("window.__YTCleanPro && window.__YTCleanPro.pause()")
            audioFocus.abandonFocus()
        }
    }

    // --- Hardware Volume Key Long-Press (Motorbike Gloves / Pocket Control) ---
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (prefs.volumeLongPressTrackControl &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) {
                        volLongPressHandled = false
                        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                            volUpDownTime = System.currentTimeMillis()
                            mainHandler.postDelayed(volUpRunnable, 550L)
                        } else {
                            volDownDownTime = System.currentTimeMillis()
                            mainHandler.postDelayed(volDownRunnable, 550L)
                        }
                    }
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(volUpRunnable)
                    mainHandler.removeCallbacks(volDownRunnable)
                    if (volLongPressHandled) return true
                    // Short tap -> normal system volume adjust
                    val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                    val dir = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        android.media.AudioManager.ADJUST_RAISE
                    } else {
                        android.media.AudioManager.ADJUST_LOWER
                    }
                    am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, dir, android.media.AudioManager.FLAG_SHOW_UI)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // --- Rider & Pro Actions ---
    private fun openRiderHud() {
        val playlists = BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson)
        riderHud.bindPlaylists(playlists)
        riderHud.updateNowPlaying(currentTitle, isCurrentlyPlaying, currentSpeedKmh)
        riderHud.visibility = View.VISIBLE
        riderHud.bringToFront()
        pocketLock.bringToFront()
        nightDimmerView.bringToFront()
        floatingBar.visibility = View.GONE
    }

    private fun activatePocketCoolRiderMode() {
        prefs.audioOnlyMode = true
        prefs.amoledBlackEnabled = true
        prefs.monoMixEnabled = true
        prefs.backgroundPlayEnabled = true
        prefs.eqPreset = AudioEffectsManager.Preset.WIND_RIDER.id
        syncAllPreferencesToEngine()
        pocketLock.lock()
        toast("🏍️ Đã bật Chế độ Bỏ Túi Mát Máy (Audio-Only + Mono 1 tai + EQ Chống Gió + Khóa Túi)")
    }

    private fun toggleYoutubeAndMusic() {
        isMusicMode = !isMusicMode
        val target = if (isMusicMode) "https://music.youtube.com/" else "https://m.youtube.com/"
        webView.loadUrl(target)
        toast(if (isMusicMode) "🎵 Chuyển sang YouTube Music" else "▶ Chuyển sang YouTube")
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát, ca sĩ hoặc podcast...")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: Throwable) {
            toast("Thiết bị chưa cài Google Voice Search")
        }
    }

    private fun cycleNightDimmer() {
        val next = when {
            prefs.nightDimmerLevel < 0.2f -> 0.45f
            prefs.nightDimmerLevel < 0.6f -> 0.70f
            else -> 0.0f
        }
        prefs.nightDimmerLevel = next
        applyNightDimmer(next)
        toast(if (next == 0f) "☀ Đã tắt Giảm chói ban đêm" else "🌙 Giảm chói ban đêm: ${(next * 100).toInt()}%")
    }

    private fun applyNightDimmer(level: Float) {
        val alpha = (level.coerceIn(0f, 0.75f) * 255).toInt()
        nightDimmerView.setBackgroundColor(Color.argb(alpha, 0, 0, 0))
    }

    private fun captureCleanFrame() {
        webView.evaluateJavascript("window.__YTCleanPro && window.__YTCleanPro.captureFrameDataUrl()") { raw ->
            val cleaned = raw?.trim('"')?.replace("\\/", "/") ?: ""
            if (!cleaned.startsWith("data:image/png;base64,")) {
                toast("Hãy mở một video đang phát để chụp khung hình")
                return@evaluateJavascript
            }
            bgExecutor.execute {
                try {
                    val b64 = cleaned.substringAfter("base64,")
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "YTClean_${System.currentTimeMillis()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/YTCleanPro")
                        }
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null && bmp != null) {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                        mainHandler.post { toast("📸 Đã lưu ảnh khung hình sạch vào Thư viện!") }
                    }
                } catch (_: Throwable) {
                    mainHandler.post { toast("Không thể lưu ảnh trên thiết bị này") }
                }
            }
        }
    }

    private fun saveCurrentBookmark() {
        webView.evaluateJavascript("window.__YTCleanPro && window.__YTCleanPro.getCurrentState()") { raw ->
            try {
                val jsonStr = JSONObject("{\"v\":$raw}").getString("v")
                val stateObj = JSONObject(jsonStr)
                val url = stateObj.optString("url", webView.url ?: "")
                val title = stateObj.optString("title", currentTitle)
                val sec = stateObj.optInt("currentSec", 0)
                val list = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
                list.add(0, VideoBookmark(title, url, sec))
                prefs.bookmarksJson = BookmarkAndQueueStore.serializeBookmarks(list.take(50))
                toast("🔖 Đã lưu Bookmark tại ${sec / 60}:${String.format("%02d", sec % 60)}")
            } catch (_: Throwable) {
                toast("Không thể lưu Bookmark lúc này")
            }
        }
    }

    private fun addCurrentToQueue() {
        val url = webView.url ?: return
        val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        list.add(QueueItem(currentTitle, url))
        prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
        toast("➕ Đã thêm vào Hàng chờ cục bộ (${list.size} mục)")
    }

    // --- Control Sheet Dialog (All ~40 Features) ---
    private fun showControlSheet() {
        val dialog = BottomSheetDialog(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 32, 36, 48)
        }

        fun addHeader(text: String) {
            box.addView(TextView(this).apply {
                this.text = text
                textSize = 13f
                setTextColor(Color.parseColor("#10B981"))
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 24, 0, 10)
            })
        }

        fun addSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            val sw = Switch(this).apply {
                text = label
                isChecked = checked
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(0, 14, 0, 14)
                setOnCheckedChangeListener { _, isChecked ->
                    onChange(isChecked)
                    syncAllPreferencesToEngine()
                }
            }
            box.addView(sw)
        }

        fun addButton(label: String, bgHex: String = "#1E293B", onClick: () -> Unit) {
            val btn = Button(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(bgHex))
                textSize = 13f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(24, 22, 24, 22)
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
            box.addView(btn, lp)
        }

        box.addView(TextView(this).apply {
            text = "YT CLEAN PRO · TRUNG TÂM ĐIỀU KHIỂN"
            textSize = 16f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        })

        // SECTION 1: MOTORBIKE RIDER PRO PACK
        addHeader("🏍️ GÓI CHUYÊN DỤNG ĐI XE MÁY (RIDER PRO)")
        addButton("🏍️ Mở Giao Diện Rider HUD (4 Nút Cực To + Playlist)", "#047857") { openRiderHud() }
        addButton("❄ Bật Nhanh: Chế Độ Bỏ Túi Mát Máy (Audio + Mono + Khóa)", "#0369A1") { activatePocketCoolRiderMode() }
        addButton("🔒 Khóa Túi / Chống Loạn Nước Mưa (Giữ 2s để mở)", "#B45309") { pocketLock.lock() }
        addButton("🌙 Giảm Chói Ban Đêm (Hiện tại: ${(prefs.nightDimmerLevel * 100).toInt()}%)") { cycleNightDimmer() }
        addSwitch("Nghe 1 Tai An Toàn (Gộp Mono L+R)", prefs.monoMixEnabled) { prefs.monoMixEnabled = it }
        addSwitch("Phím Cứng Vol+/Vol- (Nhấn giữ qua/lùi bài)", prefs.volumeLongPressTrackControl) { prefs.volumeLongPressTrackControl = it }
        addSwitch("Tự phát/dừng theo Tai nghe Bluetooth Mũ", prefs.autoResumeOnHelmetBt) { prefs.autoResumeOnHelmetBt = it }
        addButton("🎧 Đặt tên Bluetooth Mũ (${prefs.helmetBluetoothName.ifBlank { "Tất cả Bluetooth" }})") { showHelmetBtDialog() }
        addSwitch("Tự tăng/giảm Âm lượng theo Tốc độ GPS", prefs.speedAdaptiveVolume) { enabled ->
            prefs.speedAdaptiveVolume = enabled
            if (enabled) {
                if (!speedVolume.start()) toast("Cần cấp quyền Vị trí để đo tốc độ GPS")
            } else {
                speedVolume.stop()
            }
        }
        addButton("🗣 Đọc Giờ & Pin Tiếng Việt (Định kỳ: ${if (prefs.voiceTimeIntervalMin == 0) "Tắt" else "${prefs.voiceTimeIntervalMin}p"})") { showVoiceAnnouncerDialog() }

        // SECTION 2: BACKGROUND, TIMER, PIP, AUDIO
        addHeader("🎧 PHÁT NỀN · HẸN GIỜ · ÂM THANH PRO")
        addSwitch("Phát nền khi tắt màn hình", prefs.backgroundPlayEnabled) { prefs.backgroundPlayEnabled = it }
        addButton("⏱ Hẹn giờ tắt (Fade-out 10s) · ${SleepTimerManager.formatRemaining(sleepTimer.remainingMs)}") { showSleepTimerDialog() }
        addButton("🪟 Mở Cửa Sổ Nổi (PiP)") { PipController.enterPip(this, isCurrentlyPlaying) }
        addSwitch("Tự động PiP khi bấm nút Home", prefs.autoPipEnabled) { prefs.autoPipEnabled = it }
        addButton("🎚 Bộ Lọc EQ & Chống Gió (${AudioEffectsManager.Preset.entries.find { it.id == prefs.eqPreset }?.label ?: "Mặc định"})") { showEqDialog() }
        addButton("⚡ Tốc độ phát (Hiện tại: ${prefs.playbackRate}x)") { showSpeedDialog() }
        addButton("🔁 Lặp đoạn A–B (Đặt A / Đặt B / Xóa)") { showABLoopDialog() }
        addSwitch("Chỉ nghe Audio (Tiết kiệm 70% 4G & Mát máy)", prefs.audioOnlyMode) { prefs.audioOnlyMode = it }

        // SECTION 3: ADBLOCK & CLEAN UI
        addHeader("🛡 CHẶN QUẢNG CÁO 3 LỚP & GIAO DIỆN SẠCH")
        addSwitch("Chặn quảng cáo 3 lớp (Đã chặn: ${prefs.blockedCount})", prefs.adBlockEnabled) { prefs.adBlockEnabled = it }
        addSwitch("SponsorBlock (Tự tua quảng cáo lồng ghép)", prefs.sponsorBlockEnabled) { prefs.sponsorBlockEnabled = it }
        addSwitch("Return YouTube Dislike (Hiện số Dislike)", prefs.rydEnabled) { prefs.rydEnabled = it }
        addSwitch("Giao diện Đen Tuyền AMOLED", prefs.amoledBlackEnabled) { prefs.amoledBlackEnabled = it }
        addSwitch("Ẩn YouTube Shorts", prefs.hideShorts) { prefs.hideShorts = it }
        addSwitch("Ẩn Bình luận", prefs.hideComments) { prefs.hideComments = it }
        addSwitch("Ẩn Thẻ đề xuất cuối video", prefs.hideEndCards) { prefs.hideEndCards = it }
        addButton("🚫 Lọc Kênh / Từ khóa bị chặn") { showKeywordFilterDialog() }

        // SECTION 4: PRODUCTIVITY & SYSTEM
        addHeader("⚡ TIỆN ÍCH PRO & SAO LƯU")
        addButton("🎵 Chuyển nhanh YouTube ↔ YouTube Music") { toggleYoutubeAndMusic() }
        addSwitch("Chế độ Ẩn danh (Không lưu lịch sử cục bộ)", prefs.incognitoMode) { prefs.incognitoMode = it }
        addSwitch("Lắc điện thoại để qua bài", prefs.shakeToSkipEnabled) { enabled ->
            prefs.shakeToSkipEnabled = enabled
            if (enabled) shakeDetector.start() else shakeDetector.stop()
        }
        addButton("📸 Chụp ảnh khung hình sạch (Lưu Thư viện)") { captureCleanFrame() }
        addButton("🔖 Lưu Bookmark mốc thời gian hiện tại") { saveCurrentBookmark() }
        addButton("📚 Xem danh sách Bookmark đã lưu") { showBookmarksDialog() }
        addButton("➕ Thêm video hiện tại vào Hàng chờ cục bộ") { addCurrentToQueue() }
        addButton("📋 Xem Hàng chờ cục bộ") { showQueueDialog() }
        addButton("💾 Sao lưu cài đặt ra file JSON") { exportBackupLauncher.launch("yt-clean-pro-backup.json") }
        addButton("📂 Khôi phục cài đặt từ file JSON") { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
        addButton("🔄 Kiểm tra bản cập nhật mới (GitHub Releases)") { checkGitHubUpdate() }

        scroll.addView(box)
        dialog.setContentView(scroll)
        dialog.show()
    }

    private fun showSleepTimerDialog() {
        val labels = arrayOf("Tắt hẹn giờ", "15 phút", "30 phút", "45 phút", "60 phút", "90 phút")
        val mins = intArrayOf(0, 15, 30, 45, 60, 90)
        AlertDialog.Builder(this)
            .setTitle("⏱ Hẹn giờ tắt (Fade-out 10 giây)")
            .setItems(labels) { _, idx ->
                val m = mins[idx]
                if (m == 0) {
                    sleepTimer.cancel()
                    toast("Đã tắt hẹn giờ")
                } else {
                    sleepTimer.startMinutes(m)
                    toast("⏱ Đã hẹn giờ tắt sau $m phút")
                }
            }
            .show()
    }

    private fun showEqDialog() {
        val presets = AudioEffectsManager.Preset.entries
        val labels = presets.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🎚 Bộ Lọc Âm Thanh (EQ Native)")
            .setSingleChoiceItems(labels, prefs.eqPreset) { d, idx ->
                prefs.eqPreset = presets[idx].id
                audioEffects.applyPreset(prefs.eqPreset, prefs.loudnessGainMb)
                toast("🎚 Đã chọn EQ: ${presets[idx].label}")
                d.dismiss()
            }
            .show()
    }

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("⚡ Tốc độ phát")
            .setItems(labels) { _, idx ->
                prefs.playbackRate = speeds[idx]
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setPlaybackRate(${speeds[idx]})")
                toast("⚡ Tốc độ: ${speeds[idx]}x")
            }
            .show()
    }

    private fun showABLoopDialog() {
        val items = arrayOf("Đặt điểm A (Bắt đầu lặp)", "Đặt điểm B (Kết thúc lặp)", "Xóa lặp A–B")
        AlertDialog.Builder(this)
            .setTitle("🔁 Lặp đoạn A–B")
            .setItems(items) { _, idx ->
                when (idx) {
                    0 -> {
                        evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointA()")
                        toast("🔁 Đã đặt điểm A")
                    }
                    1 -> {
                        evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointB()")
                        toast("🔁 Đã đặt điểm B — Bắt đầu lặp!")
                    }
                    2 -> {
                        evalJs("window.__YTCleanPro && window.__YTCleanPro.clearLoop()")
                        toast("Đã xóa lặp A–B")
                    }
                }
            }
            .show()
    }

    private fun showHelmetBtDialog() {
        val input = EditText(this).apply {
            hint = "VD: Cardo, Sena, AirPods (để trống = mọi Bluetooth)"
            setText(prefs.helmetBluetoothName)
        }
        AlertDialog.Builder(this)
            .setTitle("🎧 Tên Bluetooth Mũ Bảo Hiểm")
            .setView(input)
            .setPositiveButton("Lưu") { _, _ ->
                prefs.helmetBluetoothName = input.text.toString().trim()
                toast("Đã lưu tên Bluetooth mũ")
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showVoiceAnnouncerDialog() {
        val labels = arrayOf("Tắt nhắc giờ", "Nhắc giờ mỗi 30 phút", "Nhắc giờ mỗi 60 phút", "Đọc giờ hiện tại ngay")
        AlertDialog.Builder(this)
            .setTitle("🗣 Đọc Giờ & Pin (Giọng Tiếng Việt)")
            .setItems(labels) { _, idx ->
                when (idx) {
                    0 -> { prefs.voiceTimeIntervalMin = 0; voiceAnnouncer.configure(0, prefs.lowBatteryVoiceAlert); toast("Đã tắt nhắc giờ") }
                    1 -> { prefs.voiceTimeIntervalMin = 30; voiceAnnouncer.configure(30, prefs.lowBatteryVoiceAlert); toast("Nhắc giờ mỗi 30 phút") }
                    2 -> { prefs.voiceTimeIntervalMin = 60; voiceAnnouncer.configure(60, prefs.lowBatteryVoiceAlert); toast("Nhắc giờ mỗi 60 phút") }
                    3 -> voiceAnnouncer.announceCurrentTime()
                }
            }
            .show()
    }

    private fun showKeywordFilterDialog() {
        val input = EditText(this).apply {
            hint = "Nhập từ khóa/kênh cách nhau bằng dấu phẩy"
            setText(prefs.blockedKeywords)
        }
        AlertDialog.Builder(this)
            .setTitle("🚫 Lọc Kênh / Từ Khóa")
            .setView(input)
            .setPositiveButton("Áp dụng") { _, _ ->
                prefs.blockedKeywords = input.text.toString()
                syncAllPreferencesToEngine()
                toast("Đã cập nhật bộ lọc từ khóa")
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showBookmarksDialog() {
        val list = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
        if (list.isEmpty()) {
            toast("Chưa có Bookmark nào")
            return
        }
        val labels = list.map { "${it.title} (${it.timestampSec / 60}:${String.format("%02d", it.timestampSec % 60)})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("📚 Bookmark đã lưu")
            .setItems(labels) { _, idx ->
                val b = list[idx]
                val sep = if (b.url.contains("?")) "&" else "?"
                webView.loadUrl("${b.url}${sep}t=${b.timestampSec}s")
            }
            .setNeutralButton("Xóa hết") { _, _ ->
                prefs.bookmarksJson = "[]"
                toast("Đã xóa toàn bộ Bookmark")
            }
            .show()
    }

    private fun showQueueDialog() {
        val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        if (list.isEmpty()) {
            toast("Hàng chờ cục bộ đang trống")
            return
        }
        val labels = list.mapIndexed { idx, item -> "${idx + 1}. ${item.title}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("📋 Hàng chờ cục bộ")
            .setItems(labels) { _, idx ->
                webView.loadUrl(list[idx].url)
            }
            .setNeutralButton("Xóa hàng chờ") { _, _ ->
                prefs.queueJson = "[]"
                toast("Đã xóa hàng chờ")
            }
            .show()
    }

    private fun checkGitHubUpdate() {
        toast("Đang kiểm tra bản cập nhật trên GitHub...")
        bgExecutor.execute {
            val rel = GitHubUpdater.checkLatestRelease()
            mainHandler.post {
                if (rel == null) {
                    toast("Không thể kết nối GitHub lúc này")
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Phiên bản mới nhất: ${rel.tagName}")
                        .setMessage("Phiên bản hiện tại: v1.0.0-android\nBạn có muốn mở trang tải bản cập nhật?")
                        .setPositiveButton("Mở GitHub Release") { _, _ ->
                            val target = rel.apkDownloadUrl ?: rel.htmlUrl
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        }
                        .setNegativeButton("Đóng", null)
                        .show()
                }
            }
        }
    }

    // --- Lifecycle & System Helpers ---
    private fun extractIncomingUrl(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action == Intent.ACTION_VIEW) {
            return intent.dataString
        }
        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            val match = Regex("https?://[^\\s]+").find(shared)
            return match?.value
        }
        return null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = extractIncomingUrl(intent)
        if (!url.isNullOrBlank()) {
            isMusicMode = url.contains("music.youtube.com")
            webView.loadUrl(url)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (prefs.autoPipEnabled && isCurrentlyPlaying && !prefs.audioOnlyMode && riderHud.visibility != View.VISIBLE) {
            PipController.enterPip(this, isCurrentlyPlaying)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        floatingBar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pocketLock.visibility == View.VISIBLE) {
            toast("🔒 Đang bật Khóa Túi — Nhấn giữ 2 giây để mở")
            return
        }
        if (riderHud.visibility == View.VISIBLE) {
            riderHud.visibility = View.GONE
            floatingBar.visibility = View.VISIBLE
            return
        }
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    private fun bindPlaybackService() {
        val intent = Intent(this, PlaybackForegroundService::class.java)
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (_: Throwable) {
            startService(intent)
        }
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    private fun registerPipActions() {
        val filter = IntentFilter().apply {
            addAction(PipController.ACTION_PIP_PREV)
            addAction(PipController.ACTION_PIP_TOGGLE)
            addAction(PipController.ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun requestEssentialPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 2001)
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(pipReceiver) } catch (_: Throwable) {}
        if (serviceBound) {
            try { unbindService(serviceConnection) } catch (_: Throwable) {}
            serviceBound = false
        }
        sleepTimer.cancel()
        shakeDetector.stop()
        speedVolume.stop()
        voiceAnnouncer.release()
        audioEffects.release()
        audioFocus.abandonFocus()
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
