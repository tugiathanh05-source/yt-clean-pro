package com.ytclean.pro.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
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
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.util.Base64
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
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
import com.ytclean.pro.data.RidePlaylist
import com.ytclean.pro.data.VideoBookmark
import com.ytclean.pro.player.CleanWebView
import com.ytclean.pro.player.JsBridge
import com.ytclean.pro.player.JsBridgeListener
import com.ytclean.pro.player.MediaControlCallback
import com.ytclean.pro.player.PipController
import com.ytclean.pro.player.PlaybackForegroundService
import com.ytclean.pro.player.SleepTimerManager
import com.ytclean.pro.rider.PocketRainLockOverlay
import com.ytclean.pro.rider.SpeedVolumeController
import com.ytclean.pro.rider.VoiceAnnouncerManager
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), JsBridgeListener, MediaControlCallback, SettingsActions {

    private lateinit var prefs: AppPrefs
    private lateinit var rootFrame: FrameLayout
    private lateinit var shellColumn: LinearLayout
    private lateinit var topBar: TopBarView
    private lateinit var musicMoodBar: MusicMoodBar
    private lateinit var floatingBubble: FloatingBubbleView
    private lateinit var floatingDashboard: FloatingDashboardOverlay
    private var currentTimerLabel: String? = null
    private lateinit var contentStack: FrameLayout
    private lateinit var webView: CleanWebView
    private var browseWebView: CleanWebView? = null
    private var isBrowsingWithMiniPlayer = false
    private lateinit var riderTab: RiderTabView
    private lateinit var libraryTab: LibraryTabView
    private lateinit var settingsTab: SettingsTabView
    private lateinit var miniPlayer: NativeMiniPlayer
    private lateinit var bottomNav: BottomNavBar

    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var fullMusicPlayer: FullMusicPlayerOverlay
    private lateinit var pocketLock: PocketRainLockOverlay
    private lateinit var nightDimmerView: View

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
    private var oauthPopupDialog: AlertDialog? = null

    private var activeTab: AppTab = AppTab.HOME
    private var isCurrentlyPlaying = false
    private var currentTitle = "YT Clean Pro"
    private var currentChannel = "YouTube"
    private var currentVideoId = ""
    private var currentSpeedKmh = 0
    private var isMusicMode = false
    private var inGoogleLoginFlow = false

    // Hardware Volume Key long-press for gloves/pocket control
    private var volLongPressHandled = false
    private val volUpRunnable = Runnable {
        if (prefs.volumeLongPressTrackControl) {
            volLongPressHandled = true
            onMediaNext()
            toast("Qua bài (Nhấn giữ Vol+)")
        }
    }
    private val volDownRunnable = Runnable {
        if (prefs.volumeLongPressTrackControl) {
            volLongPressHandled = true
            onMediaPrev()
            toast("Lùi bài (Nhấn giữ Vol-)")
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

    private val googleLoginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            CookieManager.getInstance().flush()
            val signedIn = isGoogleSignedIn()
            topBar.updateAccountLoggedIn(signedIn)
            if (signedIn || result.resultCode == RESULT_OK) {
                switchTab(AppTab.HOME, reloadUrl = "https://m.youtube.com/")
                refreshSettingsTab()
                toast("Đăng nhập Google thành công!")
            } else {
                refreshSettingsTab()
            }
        }

    private val voiceSearchLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val query = matches?.firstOrNull()?.trim()
            if (!query.isNullOrEmpty()) {
                performSearch(query)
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
                        refreshAllTabs()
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
        volumeControlStream = AudioManager.STREAM_MUSIC
        prefs = AppPrefs(this)

        initManagers()
        buildNativeShellUi()
        configureWebView(webView, isPopup = false)
        setupBackNavigation()
        requestEssentialPermissions()
        bindPlaybackService()
        registerPipActions()

        val initialUrl = extractIncomingUrl(intent) ?: if (prefs.incognitoMode) {
            "https://m.youtube.com/"
        } else {
            prefs.lastUrl
        }
        isMusicMode = initialUrl.contains("music.youtube.com")
        activeTab = if (isMusicMode) AppTab.MUSIC else AppTab.HOME
        bottomNav.selectTab(activeTab)
        topBar.updateAdCount(prefs.blockedCount)
        topBar.updateAccountLoggedIn(isGoogleSignedIn())
        floatingBubble.updateAdCount(prefs.blockedCount)
        floatingBubble.restorePosition(prefs.bubbleEdgeRight, prefs.bubbleYFraction)
        floatingDashboard.updateAdAndTimer(prefs.blockedCount, null)
        syncUiDashboard()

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
                mainHandler.post {
                    audioFocus.setOurPlaybackActive(false)
                    onMediaPause()
                }
            },
            onResumeRequested = { mainHandler.post { onMediaPlay() } },
            onExternalInterrupt = { isCall ->
                mainHandler.post {
                    audioFocus.setOurPlaybackActive(false)
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.setExternalInterrupt(true, false)")
                    toast(if (isCall) "Đã tạm dừng — đang có cuộc gọi" else "Đã tạm dừng — ứng dụng khác đang phát")
                }
            },
            onCallEnded = {
                mainHandler.post {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.setExternalInterrupt(false, false)")
                }
            }
        )

        sleepTimer = SleepTimerManager(
            onTickRemainingMs = { rem ->
                mainHandler.post {
                    val formatted = SleepTimerManager.formatRemaining(rem)
                    currentTimerLabel = if (rem > 0L) formatted else null
                    topBar.updateTimer(currentTimerLabel)
                    floatingDashboard.updateAdAndTimer(prefs.blockedCount, currentTimerLabel)
                }
            },
            onVolumeScale = { scale ->
                mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale($scale)") }
            },
            onTimerFinished = {
                mainHandler.post {
                    onMediaPause()
                    currentTimerLabel = null
                    topBar.updateTimer(null)
                    floatingDashboard.updateAdAndTimer(prefs.blockedCount, null)
                    toast("Đã hết hẹn giờ — tự động tạm dừng")
                }
            }
        )

        shakeDetector = ShakeDetector(this) {
            mainHandler.post {
                onMediaNext()
                toast("Lắc máy — Qua bài")
            }
        }
        if (prefs.shakeToSkipEnabled) shakeDetector.start()

        speedVolume = SpeedVolumeController(this) { kmh ->
            currentSpeedKmh = kmh
            mainHandler.post { riderTab.updateNowPlaying(currentTitle, isCurrentlyPlaying, kmh) }
        }
        if (prefs.speedAdaptiveVolume) speedVolume.start()

        voiceAnnouncer = VoiceAnnouncerManager(this).apply {
            init()
            configure(prefs.voiceTimeIntervalMin, prefs.lowBatteryVoiceAlert)
        }
    }

    private fun buildNativeShellUi() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }

        shellColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }

        // 1. Dedicated 56dp Top Bar
        topBar = TopBarView(
            context = this,
            onBackClick = { onBackPressedDispatcher.onBackPressed() },
            onHomeClick = { switchTab(AppTab.HOME, reloadUrl = "https://m.youtube.com/") },
            onSearchSubmit = { q -> performSearch(q) },
            onVoiceClick = { launchVoiceSearch() },
            onShieldClick = {
                prefs.adBlockEnabled = !prefs.adBlockEnabled
                syncAllPreferencesToEngine()
                toast(if (prefs.adBlockEnabled) "Đã bật Chặn Quảng Cáo 3 lớp" else "Đã tạm tắt Chặn Quảng Cáo")
            },
            onTimerClick = { showSleepTimerDialog() },
            onAccountClick = { handleAccountButtonClick() }
        )
        shellColumn.addView(topBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 56)
        ))

        // 2. Official YouTube Music Mood & Studio Bar (visible on Tab YT Music; main quick tools moved into Floating Bubble Dashboard)
        musicMoodBar = MusicMoodBar(
            context = this,
            onOpenFullPlayer = { openFullMusicPlayer() },
            onMoodSelected = { label, targetUrl ->
                isMusicMode = true
                webView.loadUrl(targetUrl)
                toast("YT Music: $label")
            }
        ).apply { visibility = View.GONE }
        shellColumn.addView(musicMoodBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 44)
        ))

        // 3. Center Content Stack (WebView + RiderTab + LibraryTab + SettingsTab)
        contentStack = FrameLayout(this).apply {
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }

        webView = CleanWebView(this).apply {
            keepPlayingInBackground = prefs.backgroundPlayEnabled
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        }
        contentStack.addView(webView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        riderTab = RiderTabView(
            context = this,
            onPrev = { onMediaPrev() },
            onPlayPause = { evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()") },
            onNext = { onMediaNext() },
            onVoiceSearch = { launchVoiceSearch() },
            onPocketCoolMode = { activatePocketCoolRiderMode() },
            onPocketLock = { pocketLock.lock() },
            onToggleDimmer = { cycleNightDimmer() },
            onAddPlaylist = { showAddRidePlaylistDialog() },
            onDeletePlaylist = { idx ->
                val list = BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson)
                if (idx in list.indices) {
                    list.removeAt(idx)
                    prefs.quickRidePlaylistsJson = BookmarkAndQueueStore.serializeRidePlaylists(list)
                    riderTab.bindPlaylists(list)
                    toast("Đã xóa playlist đi đường")
                }
            },
            onPlaylistSelected = { url ->
                switchTab(if (url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = url)
                toast("Đang mở playlist đi đường...")
            }
        ).apply { visibility = View.GONE }
        contentStack.addView(riderTab, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        libraryTab = LibraryTabView(
            context = this,
            onOpenYouTubeFeed = { feedUrl ->
                switchTab(AppTab.HOME, reloadUrl = feedUrl)
            },
            onOpenBookmark = { b ->
                val sep = if (b.url.contains("?")) "&" else "?"
                val target = "${b.url}${sep}t=${b.timestampSec}s"
                switchTab(if (target.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = target)
            },
            onDeleteBookmark = { idx ->
                val list = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
                if (idx in list.indices) {
                    list.removeAt(idx)
                    prefs.bookmarksJson = BookmarkAndQueueStore.serializeBookmarks(list)
                    refreshLibraryTab()
                }
            },
            onOpenQueueItem = { q ->
                switchTab(if (q.url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = q.url)
            },
            onDeleteQueueItem = { idx ->
                val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                if (idx in list.indices) {
                    list.removeAt(idx)
                    prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
                    refreshLibraryTab()
                }
            },
            onMoveQueueItem = { idx, delta ->
                val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                val target = idx + delta
                if (idx in list.indices && target in list.indices) {
                    val tmp = list[idx]
                    list[idx] = list[target]
                    list[target] = tmp
                    prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
                    refreshLibraryTab()
                }
            },
            onClearQueue = {
                prefs.queueJson = "[]"
                refreshLibraryTab()
                toast("Đã xóa toàn bộ hàng chờ")
            }
        ).apply { visibility = View.GONE }
        contentStack.addView(libraryTab, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        settingsTab = SettingsTabView(this, prefs, this).apply { visibility = View.GONE }
        contentStack.addView(settingsTab, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        shellColumn.addView(contentStack, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // 4. Persistent Native Mini-Player (58dp) — restores minimized video or opens Full-Screen Native YT Music Player!
        miniPlayer = NativeMiniPlayer(
            context = this,
            onExpandVideo = {
                if (isBrowsingWithMiniPlayer) {
                    exitBrowseToActiveVideo()
                } else {
                    openFullMusicPlayer()
                }
            },
            onPrev = { onMediaPrev() },
            onPlayPause = { evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()") },
            onNext = { onMediaNext() }
        )
        shellColumn.addView(miniPlayer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 58)
        ))

        // 5. 64dp 5-Tab Bottom Navigation Bar
        bottomNav = BottomNavBar(this) { tab -> switchTab(tab) }
        shellColumn.addView(bottomNav, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 64)
        ))

        rootFrame.addView(shellColumn, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Android 15+ Edge-to-Edge safe insets so TopBar & BottomNav never overlap status/nav bars
        ViewCompat.setOnApplyWindowInsetsListener(shellColumn) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Draggable Floating Orb + Web-Style 4-Tab Glassmorphic Feature Dashboard Overlay
        floatingDashboard = FloatingDashboardOverlay(
            context = this,
            prefs = prefs,
            actions = object : DashboardActions {
                override fun onNavBack() {
                    if (isBrowsingWithMiniPlayer) {
                        val bwv = browseWebView
                        if (bwv != null && bwv.canGoBack()) bwv.goBack() else exitBrowseToActiveVideo()
                    } else if (webView.canGoBack()) {
                        webView.goBack()
                    }
                }
                override fun onNavForward() {
                    if (isBrowsingWithMiniPlayer) {
                        browseWebView?.let { if (it.canGoForward()) it.goForward() }
                    } else if (webView.canGoForward()) {
                        webView.goForward()
                    }
                }
                override fun onNavReload() {
                    if (isBrowsingWithMiniPlayer) browseWebView?.reload() else webView.reload()
                }
                override fun onMinimizeBrowse() {
                    if (isBrowsingWithMiniPlayer) exitBrowseToActiveVideo() else minimizeVideoToBrowseHome()
                }
                override fun onOpenShorts() {
                    exitBrowseToActiveVideo()
                    switchTab(AppTab.HOME, reloadUrl = "https://m.youtube.com/shorts")
                    toast("Đang mở Shorts / Reels — Vuốt lên/xuống để chuyển video")
                }
                override fun onSeekBySec(delta: Int) {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy($delta)")
                }
                override fun onTogglePlayPause() {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()")
                }
                override fun onNextTrack() = onMediaNext()
                override fun onOpenFullPlayer(initialDrawerTab: Int) {
                    floatingDashboard.close()
                    openFullMusicPlayer(initialDrawerTab)
                }
                override fun onJumpAhead() {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.jumpAhead()")
                    toast("⚡ Điểm hay (Jump Ahead)")
                }
                override fun onPip() = PipController.enterPip(this@MainActivity, isCurrentlyPlaying)
                override fun onToggleAudioOnly() {
                    prefs.audioOnlyMode = !prefs.audioOnlyMode
                    syncAllPreferencesToEngine()
                    syncUiDashboard()
                    toast(if (prefs.audioOnlyMode) "Đã bật Chỉ nghe Audio (Tiết kiệm 70% 4G)" else "Đã bật lại Video")
                }
                override fun onToggleStableVolume() {
                    prefs.stableVolumeEnabled = !prefs.stableVolumeEnabled
                    syncAllPreferencesToEngine()
                    syncUiDashboard()
                    toast(if (prefs.stableVolumeEnabled) "Đã bật Cân bằng âm lượng (Stable Volume)" else "Đã tắt Cân bằng âm lượng")
                }
                override fun onABLoop() = showABLoopDialog()
                override fun onSleepTimer() = showSleepTimerDialog()
                override fun onCaptions() {
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.toggleCaptions()")
                    toast("Đã bật/tắt Phụ đề (CC)")
                }
                override fun onSnapshot() = captureCleanFrame()
                override fun onBookmark() = saveCurrentBookmark()
                override fun onAddQueue() = addCurrentToQueue()
                override fun onPickEq() = showEqDialog()
                override fun onToggleMono() {
                    prefs.monoMixEnabled = !prefs.monoMixEnabled
                    syncAllPreferencesToEngine()
                    syncUiDashboard()
                    toast(if (prefs.monoMixEnabled) "Đã bật Nghe 1 Tai An Toàn (Mono L+R)" else "Đã chuyển về Stereo")
                }
                override fun onPocketLock() = pocketLock.lock()
                override fun onPocketCoolMode() = activatePocketCoolRiderMode()
                override fun onSelectSpeed(rate: Float) {
                    prefs.playbackRate = rate
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.setPlaybackRate($rate)")
                    syncUiDashboard()
                    toast("Tốc độ: ${rate}x")
                }
                override fun onSelectQuality(qCode: String) {
                    prefs.preferredQuality = qCode
                    evalJs("window.__YTCleanPro && window.__YTCleanPro.setQuality('$qCode')")
                    syncUiDashboard()
                    toast("Đã chọn chất lượng: $qCode")
                }
                override fun onOpenTrackUrl(url: String) {
                    switchTab(if (url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = url)
                }
                override fun onOpenQueueItem(item: QueueItem) {
                    switchTab(if (item.url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = item.url)
                }
                override fun onMoveQueueItem(index: Int, delta: Int) {
                    val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                    val target = index + delta
                    if (index in list.indices && target in list.indices) {
                        val tmp = list[index]
                        list[index] = list[target]
                        list[target] = tmp
                        prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
                        refreshLibraryTab()
                    }
                }
                override fun onDeleteQueueItem(index: Int) {
                    val list = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
                    if (index in list.indices) {
                        list.removeAt(index)
                        prefs.queueJson = BookmarkAndQueueStore.serializeQueue(list)
                        refreshLibraryTab()
                    }
                }
                override fun onClearQueue() {
                    prefs.queueJson = "[]"
                    refreshLibraryTab()
                    toast("Đã xóa toàn bộ hàng chờ")
                }
                override fun onOpenBookmark(b: VideoBookmark) {
                    val sep = if (b.url.contains("?")) "&" else "?"
                    val target = "${b.url}${sep}t=${b.timestampSec}s"
                    switchTab(if (target.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = target)
                }
                override fun onOpenLyricsSearch(query: String) {
                    performSearch(query)
                }
                override fun onOpenAdvancedSettings() {
                    switchTab(AppTab.SETTINGS)
                }
                override fun onSyncConfig() {
                    syncAllPreferencesToEngine()
                    syncUiDashboard()
                }
                override fun onDismissed() {
                    floatingBubble.setOpenState(false)
                }
            }
        )
        ViewCompat.setOnApplyWindowInsetsListener(floatingDashboard) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        rootFrame.addView(floatingDashboard, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        floatingBubble = FloatingBubbleView(
            context = this,
            onTapOpenDashboard = {
                if (floatingDashboard.isShowing()) {
                    floatingDashboard.close()
                    floatingBubble.setOpenState(false)
                } else {
                    floatingDashboard.open()
                    floatingBubble.setOpenState(true)
                }
            },
            onPositionCommitted = { edgeRight, yFraction ->
                prefs.bubbleEdgeRight = edgeRight
                prefs.bubbleYFraction = yFraction
            }
        )
        rootFrame.addView(floatingBubble, FrameLayout.LayoutParams(
            UiKit.dp(this, 62), UiKit.dp(this, 62)
        ))

        // Fullscreen Video Overlay
        fullscreenContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        rootFrame.addView(fullscreenContainer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Full-Screen Native YouTube Music Player Overlay (Song/Video, Album Art, SeekBar, Lyrics, Up Next, EQ)
        fullMusicPlayer = FullMusicPlayerOverlay(
            context = this,
            onCollapse = {
                miniPlayer.visibility = if (
                    activeTab == AppTab.LIBRARY ||
                    activeTab == AppTab.SETTINGS ||
                    (activeTab == AppTab.RIDER && isCurrentlyPlaying) ||
                    isBrowsingWithMiniPlayer
                ) View.VISIBLE else View.GONE
            },
            onSwitchSongVideoMode = { audioOnly ->
                prefs.audioOnlyMode = audioOnly
                syncAllPreferencesToEngine()
                syncUiDashboard()
                toast(if (audioOnly) "Chế độ Bài hát (Audio-Only tiết kiệm 70% 4G)" else "Chế độ Video")
            },
            onPipClick = { PipController.enterPip(this, isCurrentlyPlaying) },
            onSleepTimerClick = { showSleepTimerDialog() },
            onBookmarkClick = { saveCurrentBookmark() },
            onAddQueueClick = { addCurrentToQueue() },
            onSeekToSec = { sec -> evalJs("window.__YTCleanPro && window.__YTCleanPro.seekTo($sec)") },
            onPrev = { onMediaPrev() },
            onPlayPause = { evalJs("window.__YTCleanPro && window.__YTCleanPro.togglePlayPause()") },
            onNext = { onMediaNext() },
            onToggleLoopOne = { enabled ->
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopOne($enabled)")
                toast(if (enabled) "Đã bật Lặp lại 1 bài" else "Đã tắt Lặp lại 1 bài")
            },
            onOpenTrackUrl = { url ->
                fullMusicPlayer.visibility = View.GONE
                switchTab(if (url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = url)
            },
            onOpenLyricsSearch = { q ->
                fullMusicPlayer.visibility = View.GONE
                performSearch(q)
            },
            onEqClick = { showEqDialog() },
            onSpeedClick = { showSpeedDialog() },
            onMonoToggle = {
                prefs.monoMixEnabled = !prefs.monoMixEnabled
                syncAllPreferencesToEngine()
                syncUiDashboard()
                toast(if (prefs.monoMixEnabled) "Đã bật Nghe 1 Tai An Toàn (Mono L+R)" else "Đã chuyển về Stereo")
            },
            onPocketLockClick = { pocketLock.lock() },
            onSeekBySec = { delta -> evalJs("window.__YTCleanPro && window.__YTCleanPro.seekBy($delta)") },
            onJumpAheadClick = {
                evalJs("window.__YTCleanPro && window.__YTCleanPro.jumpAhead()")
                toast("⚡ Điểm hay (Jump Ahead)")
            },
            onQueueUpdated = { newQueue ->
                prefs.queueJson = BookmarkAndQueueStore.serializeQueue(newQueue)
                refreshLibraryTab()
            }
        )
        ViewCompat.setOnApplyWindowInsetsListener(fullMusicPlayer) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        rootFrame.addView(fullMusicPlayer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Pocket & Rain Touch Lock Overlay
        pocketLock = PocketRainLockOverlay(this) {
            toast("Đã mở khóa cảm ứng")
        }
        rootFrame.addView(pocketLock, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // Night Dimmer Overlay (non-blocking)
        nightDimmerView = View(this).apply {
            isClickable = false
            isFocusable = false
        }
        applyNightDimmer(prefs.nightDimmerLevel)
        rootFrame.addView(nightDimmerView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        setContentView(rootFrame)
    }

    private fun switchTab(tab: AppTab, reloadUrl: String? = null) {
        activeTab = tab
        bottomNav.selectTab(tab)

        val isWebTab = (tab == AppTab.HOME || tab == AppTab.MUSIC)
        // CRITICAL: Keep webView ALWAYS View.VISIBLE underneath opaque native tabs
        // so switching to Rider / Library / Settings NEVER pauses WebView audio/video!
        webView.visibility = View.VISIBLE
        if (tab != AppTab.HOME || reloadUrl != null) {
            isBrowsingWithMiniPlayer = false
            browseWebView?.visibility = View.GONE
        }
        val hideFloating = AdBlockUrlFilter.isGoogleAuthUrl(webView.url) || isInPictureInPictureMode
        floatingBubble.visibility = if (hideFloating) View.GONE else View.VISIBLE
        if (hideFloating) floatingDashboard.close()
        musicMoodBar.visibility = if (tab == AppTab.MUSIC && !AdBlockUrlFilter.isGoogleAuthUrl(webView.url)) View.VISIBLE else View.GONE
        riderTab.visibility = if (tab == AppTab.RIDER) View.VISIBLE else View.GONE
        libraryTab.visibility = if (tab == AppTab.LIBRARY) View.VISIBLE else View.GONE
        settingsTab.visibility = if (tab == AppTab.SETTINGS) View.VISIBLE else View.GONE
        miniPlayer.visibility = if (
            tab == AppTab.LIBRARY ||
            tab == AppTab.SETTINGS ||
            (tab == AppTab.RIDER && isCurrentlyPlaying) ||
            isBrowsingWithMiniPlayer
        ) View.VISIBLE else View.GONE

        if (tab == AppTab.RIDER) riderTab.bringToFront()
        if (tab == AppTab.LIBRARY) libraryTab.bringToFront()
        if (tab == AppTab.SETTINGS) settingsTab.bringToFront()

        when (tab) {
            AppTab.HOME -> {
                if (reloadUrl != null) {
                    isMusicMode = false
                    currentPositionMs = 0L
                    currentDurationMs = 0L
                    webView.loadUrl(reloadUrl)
                } else if (isMusicMode) {
                    isMusicMode = false
                    currentPositionMs = 0L
                    currentDurationMs = 0L
                    webView.loadUrl("https://m.youtube.com/")
                }
            }
            AppTab.MUSIC -> {
                if (reloadUrl != null) {
                    isMusicMode = true
                    currentPositionMs = 0L
                    currentDurationMs = 0L
                    webView.loadUrl(reloadUrl)
                } else if (!isMusicMode) {
                    isMusicMode = true
                    currentPositionMs = 0L
                    currentDurationMs = 0L
                    webView.loadUrl("https://music.youtube.com/")
                }
            }
            AppTab.RIDER -> {
                riderTab.bindPlaylists(BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson))
                riderTab.updateNowPlaying(currentTitle, isCurrentlyPlaying, currentSpeedKmh)
                riderTab.post { riderTab.scrollTo(0, 0) }
            }
            AppTab.LIBRARY -> refreshLibraryTab()
            AppTab.SETTINGS -> refreshSettingsTab()
        }
    }

    private fun refreshLibraryTab() {
        libraryTab.refresh(
            BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson),
            BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        )
    }

    private fun refreshSettingsTab() {
        val loggedIn = isGoogleSignedIn()
        topBar.updateAccountLoggedIn(loggedIn)
        settingsTab.rebuild(loggedIn, SleepTimerManager.formatRemaining(sleepTimer.remainingMs))
    }

    private fun refreshAllTabs() {
        syncUiDashboard()
        refreshLibraryTab()
        refreshSettingsTab()
    }

    private fun syncUiDashboard() {
        if (::floatingDashboard.isInitialized) {
            floatingDashboard.syncControlsState()
            floatingDashboard.updateAdAndTimer(prefs.blockedCount, currentTimerLabel)
        }
        if (::floatingBubble.isInitialized) {
            floatingBubble.updateAdCount(prefs.blockedCount)
        }
    }

    /**
     * 4-Layer Google Sign-In Fix + Adblock WebView Configuration:
     * 1. Clean Chrome Mobile User-Agent (no "; wv", no "Version/4.0")
     * 2. Strip X-Requested-With header via AndroidX WebSettingsCompat
     * 3. Multi-Window OAuth popup dialog support (onCreateWindow)
     * 4. Zero JS injection & zero adblock interception on Google Auth domains + CookieManager.flush()
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(target: WebView, isPopup: Boolean) {
        val ws = target.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.mediaPlaybackRequiresUserGesture = false
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.setSupportMultipleWindows(true)
        ws.javaScriptCanOpenWindowsAutomatically = true
        ws.userAgentString = GoogleLoginActivity.buildExactSystemChromeUa(this)

        // Strip X-Requested-With header so accounts.google.com does not reject as embedded WebView
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            try {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(ws, emptySet())
            } catch (_: Throwable) {}
        }

        // Inject JS Ad-Pruner & Audio Guard BEFORE byte 0 via DocumentStartScript (prevents pre-injection race!)
        if (!isPopup && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(
                    target,
                    JsEngineInjector.loadEngineScript(this),
                    setOf("https://*.youtube.com", "https://youtube.com", "https://*.youtu.be")
                )
            } catch (_: Throwable) {}
        }

        // Keep WebView renderer process priority high so audio/timers never get throttled/killed in background
        if (!isPopup && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                target.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            } catch (_: Throwable) {}
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(target, true)
        if (!isPopup && prefs.amoledBlackEnabled) {
            val existing = CookieManager.getInstance().getCookie("https://m.youtube.com") ?: ""
            if (!existing.contains("f6=400")) {
                CookieManager.getInstance().setCookie(
                    "https://.youtube.com",
                    "PREF=f6=400; Domain=.youtube.com; Path=/; Secure"
                )
                CookieManager.getInstance().flush()
            }
        }

        if (!isPopup) {
            target.addJavascriptInterface(JsBridge(this), "YTCleanBridge")
        }

        target.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url?.toString()
                if (AdBlockUrlFilter.isGoogleAuthUrl(url)) return null
                if (!isPopup && AdBlockUrlFilter.shouldBlock(url, prefs.adBlockEnabled)) {
                    onAdBlocked(1)
                    return emptyBlockedResponse(url)
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!isPopup && !AdBlockUrlFilter.isGoogleAuthUrl(url)) {
                    injectEngine()
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                val signedIn = isGoogleSignedIn()
                topBar.updateAccountLoggedIn(signedIn)

                val isAuth = AdBlockUrlFilter.isGoogleAuthUrl(url)
                if (!isPopup) {
                    if (isAuth) {
                        inGoogleLoginFlow = true
                        floatingBubble.visibility = View.GONE
                        floatingDashboard.close()
                        musicMoodBar.visibility = View.GONE
                        topBar.clearSearchFocus()
                        webView.requestFocus(View.FOCUS_DOWN)
                        // If Google landed on myaccount.google.* after successful login, auto-return to YouTube
                        if (signedIn && url != null && url.lowercase().contains("myaccount.google.")) {
                            inGoogleLoginFlow = false
                            webView.loadUrl("https://m.youtube.com/")
                            toast("Đăng nhập Google thành công! Đang quay lại YouTube...")
                        }
                    } else {
                        if (inGoogleLoginFlow && signedIn && url != null && url.contains("youtube.com")) {
                            inGoogleLoginFlow = false
                            toast("Đăng nhập Google thành công!")
                        }
                        if (!isInPictureInPictureMode) floatingBubble.visibility = View.VISIBLE
                        if (activeTab == AppTab.HOME) {
                            musicMoodBar.visibility = View.GONE
                        } else if (activeTab == AppTab.MUSIC) {
                            musicMoodBar.visibility = View.VISIBLE
                        }
                        injectEngine()
                        syncAllPreferencesToEngine()
                        if (!url.isNullOrBlank() && !prefs.incognitoMode && url.contains("youtube.com")) {
                            prefs.lastUrl = url
                        }
                    }
                } else if (signedIn && url != null && url.contains("youtube.com")) {
                    // Login finished inside OAuth popup -> close popup and refresh main WebView into YouTube
                    oauthPopupDialog?.dismiss()
                    oauthPopupDialog = null
                    inGoogleLoginFlow = false
                    webView.loadUrl("https://m.youtube.com/")
                    toast("Đăng nhập Google thành công!")
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (!isPopup && request?.isForMainFrame == true) {
                    val failedUrl = request.url?.toString() ?: ""
                    // Recover cleanly if a post-login redirect or custom scheme fails
                    if (inGoogleLoginFlow || failedUrl.startsWith("intent://") || failedUrl.startsWith("vnd.youtube:")) {
                        CookieManager.getInstance().flush()
                        inGoogleLoginFlow = false
                        view?.post {
                            view.loadUrl("https://m.youtube.com/")
                            if (isGoogleSignedIn()) toast("Đăng nhập thành công! Đã quay lại YouTube")
                        }
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val urlStr = uri.toString()
                val scheme = (uri.scheme ?: "").lowercase()

                // Never let intent:// or vnd.youtube:// escape to stock YouTube or cause ERR_UNKNOWN_URL_SCHEME
                if (scheme == "intent" || scheme == "vnd.youtube" || scheme == "youtube") {
                    val fallback = AdBlockUrlFilter.extractFallbackUrlFromIntentUri(urlStr)
                    CookieManager.getInstance().flush()
                    if (isPopup) {
                        oauthPopupDialog?.dismiss()
                        oauthPopupDialog = null
                    }
                    inGoogleLoginFlow = false
                    webView.loadUrl(fallback)
                    return true
                }

                if (scheme != "http" && scheme != "https") {
                    return true
                }

                val host = (uri.host ?: "").lowercase()
                // Route ANY YouTube/Google sign-in link (even tapped inside webpage) to clean GoogleLoginActivity
                if (!isPopup && (host.startsWith("accounts.google.") ||
                        (host.endsWith("youtube.com") && (uri.path ?: "").lowercase().startsWith("/signin")))
                ) {
                    googleLoginLauncher.launch(Intent(this@MainActivity, GoogleLoginActivity::class.java))
                    return true
                }

                // Keep ALL Google regional ccTLDs (accounts.google.com.vn, CheckCookie, SetSID) & YouTube inside WebView
                if (AdBlockUrlFilter.isGoogleAuthUrl(urlStr) ||
                    AdBlockUrlFilter.isInternalGoogleOrYouTubeHost(host)
                ) {
                    return false
                }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: Throwable) {}
                return true
            }
        }

        target.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val originHost = request.origin?.host?.lowercase() ?: ""
                val isTrustedYt = AdBlockUrlFilter.isInternalGoogleOrYouTubeHost(originHost)
                if (isTrustedYt && request.resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                    mainHandler.post {
                        try {
                            request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                        } catch (_: Throwable) {
                            request.deny()
                        }
                    }
                    return
                }
                super.onPermissionRequest(request)
            }
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val popupWebView = WebView(this@MainActivity).apply {
                    isFocusable = true
                    isFocusableInTouchMode = true
                }
                configureWebView(popupWebView, isPopup = true)
                val dlg = AlertDialog.Builder(this@MainActivity)
                    .setView(popupWebView)
                    .setNegativeButton("Đóng") { d, _ ->
                        popupWebView.destroy()
                        d.dismiss()
                    }
                    .create()
                oauthPopupDialog?.dismiss()
                oauthPopupDialog = dlg
                dlg.show()
                dlg.window?.clearFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                )
                dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = popupWebView
                resultMsg?.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                oauthPopupDialog?.dismiss()
                oauthPopupDialog = null
                CookieManager.getInstance().flush()
                val signedIn = isGoogleSignedIn()
                topBar.updateAccountLoggedIn(signedIn)
                if (signedIn) {
                    inGoogleLoginFlow = false
                    webView.loadUrl("https://m.youtube.com/")
                    toast("Đăng nhập Google thành công!")
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (isPopup || customFullscreenView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customFullscreenView = view
                customViewCallback = callback
                fullscreenContainer.addView(view)
                fullscreenContainer.visibility = View.VISIBLE
            }

            override fun onHideCustomView() {
                customFullscreenView?.let { fullscreenContainer.removeView(it) }
                customFullscreenView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                fullscreenContainer.visibility = View.GONE
            }
        }
    }

    private fun isGoogleSignedIn(): Boolean {
        val mYt = CookieManager.getInstance().getCookie("https://m.youtube.com") ?: ""
        val wYt = CookieManager.getInstance().getCookie("https://www.youtube.com") ?: ""
        return mYt.contains("SAPISID=") || mYt.contains("__Secure-3PAPISID=") ||
            wYt.contains("SAPISID=") || wYt.contains("__Secure-3PAPISID=")
    }

    private fun handleAccountButtonClick() {
        topBar.clearSearchFocus()
        if (!isGoogleSignedIn()) {
            onGoogleLogin()
            return
        }
        val items = arrayOf(
            "Trang cá nhân / Kênh YouTube",
            "Chuyển tài khoản / Đăng nhập lại",
            "Xóa phiên cũ & Đăng nhập mới (Sửa lỗi đăng nhập)",
            "Đăng xuất tài khoản Google"
        )
        AlertDialog.Builder(this)
            .setTitle("Tài khoản Google (Đã đăng nhập)")
            .setItems(items) { _, idx ->
                when (idx) {
                    0 -> switchTab(AppTab.HOME, reloadUrl = "https://m.youtube.com/feed/library")
                    1 -> onGoogleLogin()
                    2 -> {
                        val i = Intent(this, GoogleLoginActivity::class.java).apply {
                            putExtra(GoogleLoginActivity.EXTRA_CLEAR_COOKIES_FIRST, true)
                        }
                        googleLoginLauncher.launch(i)
                    }
                    3 -> onGoogleLogout()
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    // --- SettingsActions Implementation ---
    override fun onGoogleLogin() {
        topBar.clearSearchFocus()
        googleLoginLauncher.launch(Intent(this, GoogleLoginActivity::class.java))
    }

    override fun onGoogleLogout() {
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            mainHandler.post {
                topBar.updateAccountLoggedIn(false)
                refreshSettingsTab()
                webView.loadUrl("https://m.youtube.com/")
                toast("Đã đăng xuất sạch tài khoản Google")
            }
        }
    }

    override fun onSyncConfig() {
        syncAllPreferencesToEngine()
        syncUiDashboard()
    }

    override fun onPickEq() = showEqDialog()
    override fun onPickSleepTimer() = showSleepTimerDialog()
    override fun onPickKeywords() = showKeywordFilterDialog()
    override fun onPickHelmetBluetooth() = showHelmetBluetoothPicker()

    override fun onToggleSpeedVolume(enabled: Boolean) {
        if (enabled) {
            if (!speedVolume.start()) toast("Cần cấp quyền Vị trí (GPS) để tự chỉnh âm lượng theo tốc độ")
        } else {
            speedVolume.stop()
        }
    }

    override fun onToggleShakeSkip(enabled: Boolean) {
        if (enabled) shakeDetector.start() else shakeDetector.stop()
    }

    override fun onPickVoiceAnnouncer() = showVoiceAnnouncerDialog()
    override fun onExportJson() = exportBackupLauncher.launch("yt-clean-pro-v2-backup.json")
    override fun onImportJson() = importBackupLauncher.launch(arrayOf("application/json", "*/*"))
    override fun onCheckUpdate() = checkGitHubUpdate()

    // --- Engine Bridge & Helpers ---
    private fun injectEngine() {
        try {
            webView.evaluateJavascript(JsEngineInjector.loadEngineScript(this), null)
        } catch (_: Throwable) {}
    }

    private fun syncAllPreferencesToEngine() {
        webView.keepPlayingInBackground = prefs.backgroundPlayEnabled
        audioEffects.applyPreset(prefs.eqPreset, prefs.loudnessGainMb, prefs.stableVolumeEnabled)
        voiceAnnouncer.configure(prefs.voiceTimeIntervalMin, prefs.lowBatteryVoiceAlert)
        applyNightDimmer(prefs.nightDimmerLevel)
        if (!sleepTimer.isActive()) {
            evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale(1.0)")
        }
        evalJs("window.__YTCleanPro && window.__YTCleanPro.setConfig(${prefs.toJsConfigJson()})")
    }

    private fun emptyBlockedResponse(url: String?): WebResourceResponse {
        val isJsonEndpoint = url != null && (
            url.contains("/youtubei/", ignoreCase = true) ||
                url.contains("/get_midroll_info", ignoreCase = true) ||
                url.contains("/api/stats/", ignoreCase = true)
            )
        return if (isJsonEndpoint) {
            WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                mapOf("Cache-Control" to "no-store"),
                ByteArrayInputStream("{}".toByteArray(Charsets.UTF_8))
            )
        } else {
            WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
    }

    private fun evalJs(js: String) {
        if (!isFinishing && !isDestroyed) webView.evaluateJavascript(js, null)
    }

    override fun onAdBlocked(delta: Int) {
        if (delta <= 0) return
        val updated = prefs.blockedCount + delta
        prefs.blockedCount = updated
        mainHandler.post {
            topBar.updateAdCount(updated)
            floatingBubble.updateAdCount(updated)
            floatingDashboard.updateAdAndTimer(updated, currentTimerLabel)
        }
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
        mainHandler.post { toast("SponsorBlock: Đã tua qua $category") }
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
        currentPositionMs = positionMs
        currentDurationMs = durationMs
        if (videoId.isNotBlank()) currentVideoId = videoId
        android.util.Log.i("YTCleanPlay", "playing=$playing pos=${positionMs}ms dur=${durationMs}ms title=$title")

        mainHandler.post {
            audioFocus.setOurPlaybackActive(playing)
            if (playing) audioFocus.requestFocus()
            playbackService?.updatePlaybackState(playing, title, channel, positionMs, durationMs, currentVideoId)
            riderTab.updateNowPlaying(title, playing, currentSpeedKmh)
            miniPlayer.update(title, channel, playing, positionMs, durationMs, currentVideoId)
            fullMusicPlayer.updatePlayback(playing, title, channel, positionMs, durationMs, currentVideoId)
            floatingDashboard.updatePlayback(playing, title, channel, positionMs, durationMs, currentVideoId)
            if (isInPictureInPictureMode) {
                try {
                    setPictureInPictureParams(PipController.buildParams(this, playing))
                } catch (_: Throwable) {}
            }
        }
    }

    override fun shouldAllowAutoResume(): Boolean {
        return audioFocus.shouldAllowAutoResume()
    }

    override fun onUnexpectedSystemPause() {
        audioFocus.setOurPlaybackActive(false)
        if (!audioFocus.shouldAllowAutoResume()) {
            mainHandler.post {
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setExternalInterrupt(true, false)")
            }
        }
    }

    override fun onMediaPlay() {
        mainHandler.post {
            audioFocus.setOurPlaybackActive(true)
            audioFocus.requestFocus()
            if (!sleepTimer.isActive()) {
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setVolumeScale(1.0)")
            }
            evalJs("window.__YTCleanPro && window.__YTCleanPro.play()")
        }
    }

    override fun onMediaPause() {
        audioFocus.setOurPlaybackActive(false)
        mainHandler.post { evalJs("window.__YTCleanPro && window.__YTCleanPro.pause()") }
    }

    override fun onMediaNext() {
        mainHandler.post {
            val queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
            if (queue.size > 1) {
                val curUrl = webView.url ?: ""
                val idx = queue.indexOfFirst {
                    it.url == curUrl || (currentVideoId.isNotBlank() && it.url.contains(currentVideoId))
                }
                if (idx >= 0) {
                    val nextItem = queue[(idx + 1) % queue.size]
                    switchTab(if (nextItem.url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = nextItem.url)
                    toast("Tiếp theo: ${nextItem.title}")
                    return@post
                }
            }
            evalJs("window.__YTCleanPro && window.__YTCleanPro.nextTrack()")
        }
    }

    override fun onMediaPrev() {
        mainHandler.post {
            val queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
            if (queue.size > 1) {
                val curUrl = webView.url ?: ""
                val idx = queue.indexOfFirst {
                    it.url == curUrl || (currentVideoId.isNotBlank() && it.url.contains(currentVideoId))
                }
                if (idx >= 0) {
                    val prevIdx = if (idx - 1 < 0) queue.size - 1 else idx - 1
                    val prevItem = queue[prevIdx]
                    switchTab(if (prevItem.url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = prevItem.url)
                    toast("Quay lại bài: ${prevItem.title}")
                    return@post
                }
            }
            evalJs("window.__YTCleanPro && window.__YTCleanPro.prevTrack()")
        }
    }

    override fun onMediaStop() {
        mainHandler.post {
            evalJs("window.__YTCleanPro && window.__YTCleanPro.pause()")
            audioFocus.abandonFocus()
        }
    }

    override fun onMediaSeekTo(positionMs: Long) {
        val sec = (positionMs / 1000L).coerceAtLeast(0L)
        mainHandler.post {
            evalJs("window.__YTCleanPro && window.__YTCleanPro.seekTo($sec)")
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (prefs.volumeLongPressTrackControl &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (event.repeatCount == 0) {
                        volLongPressHandled = false
                        val r = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) volUpRunnable else volDownRunnable
                        mainHandler.postDelayed(r, 550L)
                    }
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(volUpRunnable)
                    mainHandler.removeCallbacks(volDownRunnable)
                    if (volLongPressHandled) return true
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

    private fun performSearch(query: String) {
        val enc = URLEncoder.encode(query, "UTF-8")
        val targetUrl = if (isMusicMode) {
            "https://music.youtube.com/search?q=$enc"
        } else {
            "https://m.youtube.com/results?search_query=$enc"
        }
        switchTab(if (isMusicMode) AppTab.MUSIC else AppTab.HOME, reloadUrl = targetUrl)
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

    private fun activatePocketCoolRiderMode() {
        prefs.audioOnlyMode = true
        prefs.amoledBlackEnabled = true
        prefs.monoMixEnabled = true
        prefs.backgroundPlayEnabled = true
        prefs.eqPreset = AudioEffectsManager.Preset.WIND_RIDER.id
        syncAllPreferencesToEngine()
        syncUiDashboard()
        pocketLock.lock()
        toast("Đã bật Bỏ Túi Mát Máy (Audio-Only + Mono 1 tai + EQ Chống Gió + Khóa Túi)")
    }

    private fun cycleNightDimmer() {
        val next = when {
            prefs.nightDimmerLevel < 0.2f -> 0.45f
            prefs.nightDimmerLevel < 0.6f -> 0.70f
            else -> 0.0f
        }
        prefs.nightDimmerLevel = next
        applyNightDimmer(next)
        toast(if (next == 0f) "Đã tắt Giảm chói ban đêm" else "Giảm chói ban đêm: ${(next * 100).toInt()}%")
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
                    val bytes = Base64.decode(cleaned.substringAfter("base64,"), Base64.DEFAULT)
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
                        mainHandler.post { toast("Đã lưu ảnh khung hình sạch vào Thư viện!") }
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
                toast("Đã lưu Bookmark tại ${sec / 60}:${String.format("%02d", sec % 60)}")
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
        toast("Đã thêm vào Hàng chờ cục bộ (${list.size} mục)")
    }

    // --- Dialogs ---
    private fun showAddRidePlaylistDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val nameInput = EditText(this).apply { hint = "Tên playlist (VD: Nhạc đi làm sáng)" }
        val urlInput = EditText(this).apply {
            hint = "URL YouTube / YT Music"
            setText(webView.url ?: "https://music.youtube.com/")
        }
        box.addView(nameInput)
        box.addView(urlInput)
        AlertDialog.Builder(this)
            .setTitle("Thêm Playlist Đi Đường")
            .setView(box)
            .setPositiveButton("Lưu") { _, _ ->
                val name = nameInput.text.toString().trim()
                val url = urlInput.text.toString().trim()
                if (name.isNotEmpty() && url.startsWith("http")) {
                    val list = BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson)
                    list.add(RidePlaylist(name, url))
                    prefs.quickRidePlaylistsJson = BookmarkAndQueueStore.serializeRidePlaylists(list)
                    riderTab.bindPlaylists(list)
                    toast("Đã thêm Playlist Đi Đường: $name")
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showHelmetBluetoothPicker() {
        val pairedNames = mutableListOf("Tất cả tai nghe Bluetooth")
        try {
            val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                bm?.adapter?.bondedDevices?.forEach { dev ->
                    dev.name?.takeIf { it.isNotBlank() }?.let { pairedNames.add(it) }
                }
            }
        } catch (_: Throwable) {}

        AlertDialog.Builder(this)
            .setTitle("Chọn Bluetooth / Intercom Mũ Bảo Hiểm")
            .setItems(pairedNames.toTypedArray()) { _, idx ->
                prefs.helmetBluetoothName = if (idx == 0) "" else pairedNames[idx]
                refreshSettingsTab()
                toast("Đã chọn: ${pairedNames[idx]}")
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showSleepTimerDialog() {
        val labels = arrayOf("Tắt hẹn giờ", "15 phút", "30 phút", "45 phút", "60 phút", "90 phút")
        val mins = intArrayOf(0, 15, 30, 45, 60, 90)
        AlertDialog.Builder(this)
            .setTitle("Hẹn giờ tắt (Fade-out 10 giây)")
            .setItems(labels) { _, idx ->
                val m = mins[idx]
                if (m == 0) {
                    sleepTimer.cancel()
                    toast("Đã tắt hẹn giờ")
                } else {
                    sleepTimer.startMinutes(m)
                    toast("Đã hẹn giờ tắt sau $m phút")
                }
                if (activeTab == AppTab.SETTINGS) refreshSettingsTab()
            }
            .show()
    }

    private fun showEqDialog() {
        val presets = AudioEffectsManager.Preset.entries
        val labels = presets.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Bộ Lọc Âm Thanh (EQ Native)")
            .setSingleChoiceItems(labels, prefs.eqPreset) { d, idx ->
                prefs.eqPreset = presets[idx].id
                audioEffects.applyPreset(prefs.eqPreset, prefs.loudnessGainMb)
                syncUiDashboard()
                if (activeTab == AppTab.SETTINGS) refreshSettingsTab()
                toast("Đã chọn EQ: ${presets[idx].label}")
                d.dismiss()
            }
            .show()
    }

    private fun showQualityDialog() {
        val labels = arrayOf(
            "1080p Full HD (Âm thanh Opus Hi-Fi cao nhất)",
            "720p HD (Âm thanh Opus Hi-Fi — Khuyên dùng)",
            "480p (Tiết kiệm 4G)",
            "360p (Mạng yếu)",
            "Tự động theo mạng"
        )
        val codes = arrayOf("hd1080", "hd720", "large", "medium", "auto")
        val curIdx = codes.indexOf(prefs.preferredQuality).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Chất lượng Video & Âm thanh Hi-Fi")
            .setSingleChoiceItems(labels, curIdx) { d, idx ->
                prefs.preferredQuality = codes[idx]
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setQuality('${codes[idx]}')")
                syncUiDashboard()
                toast("Đã chọn chất lượng: ${labels[idx].substringBefore(" (")}")
                d.dismiss()
            }
            .show()
    }

    private fun showSpeedDialog() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
        val labels = speeds.map { "${it}x" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tốc độ phát")
            .setItems(labels) { _, idx ->
                prefs.playbackRate = speeds[idx]
                evalJs("window.__YTCleanPro && window.__YTCleanPro.setPlaybackRate(${speeds[idx]})")
                syncUiDashboard()
                toast("Tốc độ: ${speeds[idx]}x")
            }
            .show()
    }

    private fun showABLoopDialog() {
        val items = arrayOf("Đặt điểm A (Bắt đầu lặp)", "Đặt điểm B (Kết thúc lặp)", "Xóa lặp A–B")
        AlertDialog.Builder(this)
            .setTitle("Lặp đoạn A–B")
            .setItems(items) { _, idx ->
                when (idx) {
                    0 -> { evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointA()"); toast("Đã đặt điểm A") }
                    1 -> { evalJs("window.__YTCleanPro && window.__YTCleanPro.setLoopPointB()"); toast("Đã đặt điểm B — Bắt đầu lặp!") }
                    2 -> { evalJs("window.__YTCleanPro && window.__YTCleanPro.clearLoop()"); toast("Đã xóa lặp A–B") }
                }
            }
            .show()
    }

    private fun showVoiceAnnouncerDialog() {
        val labels = arrayOf("Tắt nhắc giờ", "Nhắc giờ mỗi 30 phút", "Nhắc giờ mỗi 60 phút", "Đọc giờ hiện tại ngay")
        AlertDialog.Builder(this)
            .setTitle("Đọc Giờ & Pin (Giọng Tiếng Việt)")
            .setItems(labels) { _, idx ->
                when (idx) {
                    0 -> { prefs.voiceTimeIntervalMin = 0; voiceAnnouncer.configure(0, prefs.lowBatteryVoiceAlert); toast("Đã tắt nhắc giờ") }
                    1 -> { prefs.voiceTimeIntervalMin = 30; voiceAnnouncer.configure(30, prefs.lowBatteryVoiceAlert); toast("Nhắc giờ mỗi 30 phút") }
                    2 -> { prefs.voiceTimeIntervalMin = 60; voiceAnnouncer.configure(60, prefs.lowBatteryVoiceAlert); toast("Nhắc giờ mỗi 60 phút") }
                    3 -> voiceAnnouncer.announceCurrentTime()
                }
                if (activeTab == AppTab.SETTINGS) refreshSettingsTab()
            }
            .show()
    }

    private fun showKeywordFilterDialog() {
        val input = EditText(this).apply {
            hint = "Nhập từ khóa/kênh cách nhau bằng dấu phẩy"
            setText(prefs.blockedKeywords)
        }
        AlertDialog.Builder(this)
            .setTitle("Lọc Kênh / Từ Khóa")
            .setView(input)
            .setPositiveButton("Áp dụng") { _, _ ->
                prefs.blockedKeywords = input.text.toString()
                syncAllPreferencesToEngine()
                if (activeTab == AppTab.SETTINGS) refreshSettingsTab()
                toast("Đã cập nhật bộ lọc từ khóa")
            }
            .setNegativeButton("Hủy", null)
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
                        .setMessage("Phiên bản hiện tại: v3.2.0-android\nBạn có muốn mở trang tải bản cập nhật?")
                        .setPositiveButton("Mở GitHub Release") { _, _ ->
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.apkDownloadUrl ?: rel.htmlUrl)))
                        }
                        .setNegativeButton("Đóng", null)
                        .show()
                }
            }
        }
    }

    private var currentPositionMs = 0L
    private var currentDurationMs = 0L

    private fun openFullMusicPlayer(initialDrawerTab: Int = 0) {
        fullMusicPlayer.bindData(
            BookmarkAndQueueStore.parseQueue(prefs.queueJson),
            BookmarkAndQueueStore.parseRidePlaylists(prefs.quickRidePlaylistsJson),
            prefs.audioOnlyMode
        )
        fullMusicPlayer.updatePlayback(
            isCurrentlyPlaying,
            currentTitle,
            currentChannel,
            currentPositionMs,
            currentDurationMs,
            currentVideoId
        )
        fullMusicPlayer.selectTab(initialDrawerTab)
        fullMusicPlayer.visibility = View.VISIBLE
        fullMusicPlayer.bringToFront()
        pocketLock.bringToFront()
        nightDimmerView.bringToFront()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureBrowseWebView(): CleanWebView {
        browseWebView?.let { return it }
        val bwv = CleanWebView(this).apply {
            keepPlayingInBackground = false
            setBackgroundColor(UiKit.COLOR_BG_AMOLED)
            visibility = View.GONE
        }
        val ws = bwv.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.userAgentString = GoogleLoginActivity.buildExactSystemChromeUa(this)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(bwv, true)

        bwv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val u = request?.url?.toString()
                if (AdBlockUrlFilter.isGoogleAuthUrl(u)) return null
                if (AdBlockUrlFilter.shouldBlock(u, prefs.adBlockEnabled)) {
                    onAdBlocked(1)
                    return emptyBlockedResponse(u)
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                try {
                    bwv.evaluateJavascript(JsEngineInjector.loadEngineScript(this@MainActivity), null)
                    bwv.evaluateJavascript("window.__YTCleanPro && window.__YTCleanPro.setConfig(${prefs.toJsConfigJson()})", null)
                } catch (_: Throwable) {}
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val u = url ?: return
                val lower = u.lowercase()
                if (isBrowsingWithMiniPlayer && (lower.contains("/watch") || lower.contains("/shorts/"))) {
                    mainHandler.post {
                        view?.stopLoading()
                        if (view?.canGoBack() == true) view.goBack()
                        exitBrowseToActiveVideo()
                        switchTab(AppTab.HOME, reloadUrl = u)
                    }
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val urlStr = uri.toString()
                val lower = urlStr.lowercase()
                // When user taps ANY video/short while browsing main screen, switch main player to it cleanly!
                if (lower.contains("/watch") || lower.contains("/shorts/") || lower.contains("youtu.be/")) {
                    mainHandler.post {
                        exitBrowseToActiveVideo()
                        switchTab(AppTab.HOME, reloadUrl = urlStr)
                    }
                    return true
                }
                val host = (uri.host ?: "").lowercase()
                if (host.startsWith("accounts.google.") || (host.endsWith("youtube.com") && (uri.path ?: "").lowercase().startsWith("/signin"))) {
                    mainHandler.post { onGoogleLogin() }
                    return true
                }
                return !AdBlockUrlFilter.isInternalGoogleOrYouTubeHost(host)
            }
        }
        contentStack.addView(bwv, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        browseWebView = bwv
        return bwv
    }

    private fun minimizeVideoToBrowseHome() {
        val bwv = ensureBrowseWebView()
        isBrowsingWithMiniPlayer = true
        webView.visibility = View.VISIBLE
        bwv.visibility = View.VISIBLE
        bwv.bringToFront()
        miniPlayer.visibility = View.VISIBLE
        if (bwv.url.isNullOrBlank()) {
            bwv.loadUrl("https://m.youtube.com/")
        }
        toast("Đã thu nhỏ video — Lướt trang chủ chọn video khác (chạm thanh dưới để quay lại)")
    }

    private fun exitBrowseToActiveVideo() {
        if (!isBrowsingWithMiniPlayer) return
        isBrowsingWithMiniPlayer = false
        browseWebView?.visibility = View.GONE
        webView.bringToFront()
        if (activeTab == AppTab.HOME || activeTab == AppTab.MUSIC) {
            miniPlayer.visibility = View.GONE
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (pocketLock.visibility == View.VISIBLE) {
                    toast("Đang bật Khóa Túi — Nhấn giữ 2 giây để mở")
                    return
                }
                if (floatingDashboard.isShowing()) {
                    floatingDashboard.close()
                    floatingBubble.setOpenState(false)
                    return
                }
                if (fullMusicPlayer.visibility == View.VISIBLE) {
                    fullMusicPlayer.visibility = View.GONE
                    return
                }
                if (isBrowsingWithMiniPlayer) {
                    val bwv = browseWebView
                    if (bwv != null && bwv.canGoBack()) {
                        bwv.goBack()
                    } else {
                        exitBrowseToActiveVideo()
                    }
                    return
                }
                if (activeTab != AppTab.HOME && activeTab != AppTab.MUSIC) {
                    switchTab(if (isMusicMode) AppTab.MUSIC else AppTab.HOME)
                    return
                }
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun extractIncomingUrl(intent: Intent?): String? {
        if (intent == null) return null
        if (intent.action == Intent.ACTION_VIEW) return intent.dataString
        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            return Regex("https?://[^\\s]+").find(shared)?.value
        }
        return null
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
    }

    override fun onPause() {
        super.onPause()
        if (prefs.backgroundPlayEnabled) {
            webView.onResume()
            webView.resumeTimers()
        }
    }

    override fun onStop() {
        super.onStop()
        if (prefs.backgroundPlayEnabled) {
            webView.onResume()
            webView.resumeTimers()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = extractIncomingUrl(intent)
        if (!url.isNullOrBlank()) {
            switchTab(if (url.contains("music.youtube.com")) AppTab.MUSIC else AppTab.HOME, reloadUrl = url)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (prefs.autoPipEnabled && isCurrentlyPlaying && !prefs.audioOnlyMode && activeTab != AppTab.RIDER) {
            PipController.enterPip(this, isCurrentlyPlaying)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val vis = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        topBar.visibility = vis
        bottomNav.visibility = vis
        floatingBubble.visibility = if (!isInPictureInPictureMode && !AdBlockUrlFilter.isGoogleAuthUrl(webView.url)) View.VISIBLE else View.GONE
        if (isInPictureInPictureMode) {
            floatingDashboard.close()
            musicMoodBar.visibility = View.GONE
        } else {
            musicMoodBar.visibility = if (activeTab == AppTab.MUSIC && !AdBlockUrlFilter.isGoogleAuthUrl(webView.url)) View.VISIBLE else View.GONE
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
        oauthPopupDialog?.dismiss()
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
        try {
            browseWebView?.stopLoading()
            browseWebView?.destroy()
        } catch (_: Throwable) {}
        browseWebView = null
        miniPlayer.shutdown()
        fullMusicPlayer.shutdown()
        floatingDashboard.shutdown()
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val CLEAN_CHROME_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
    }
}
