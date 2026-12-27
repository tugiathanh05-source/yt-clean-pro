package com.ytclean.pro.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.data.AppPrefs
import com.ytclean.pro.data.BookmarkAndQueueStore
import com.ytclean.pro.data.QueueItem
import com.ytclean.pro.data.VideoBookmark
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

interface DashboardActions {
    fun onNavBack()
    fun onNavForward()
    fun onNavReload()
    fun onMinimizeBrowse()
    fun onOpenShorts()
    fun onSeekBySec(delta: Int)
    fun onTogglePlayPause()
    fun onNextTrack()
    fun onOpenFullPlayer(initialDrawerTab: Int = 0)
    fun onJumpAhead()
    fun onPip()
    fun onToggleAudioOnly()
    fun onToggleStableVolume()
    fun onABLoop()
    fun onSleepTimer()
    fun onCaptions()
    fun onSnapshot()
    fun onBookmark()
    fun onAddQueue()
    fun onPickEq()
    fun onToggleMono()
    fun onPocketLock()
    fun onPocketCoolMode()
    fun onSelectSpeed(rate: Float)
    fun onSelectQuality(qCode: String)
    fun onOpenTrackUrl(url: String)
    fun onOpenQueueItem(item: QueueItem)
    fun onMoveQueueItem(index: Int, delta: Int)
    fun onDeleteQueueItem(index: Int)
    fun onClearQueue()
    fun onOpenBookmark(b: VideoBookmark)
    fun onOpenLyricsSearch(query: String)
    fun onOpenAdvancedSettings()
    fun onSyncConfig()
    fun onDismissed()
}

/**
 * Web-Style 4-Tab Glassmorphic Premium Command Center opened from the Floating Bubble:
 * Mirrors the Web PC #ytclean-panel (Điều khiển | Hàng chờ | Lời bài hát | Cài đặt) on Android.
 */
class FloatingDashboardOverlay(
    context: Context,
    private val prefs: AppPrefs,
    private val actions: DashboardActions
) : FrameLayout(context) {

    private val cardFrame: LinearLayout
    private val hdrBlockedText: TextView
    private val hdrTimerText: TextView
    private val tabBtns = mutableListOf<TextView>()
    private val tabPanes = mutableListOf<LinearLayout>()
    private val bodyScroll: ScrollView

    // Controls Pane dynamic views
    private val npThumbView: ImageView
    private val npTitleView: TextView
    private val npSubView: TextView
    private val npProgTrack: FrameLayout
    private val npProgFill: View
    private val npPlayPauseBtn: TextView

    private lateinit var audioTile: TextView
    private lateinit var stableTile: TextView
    private lateinit var eqTile: TextView
    private lateinit var monoTile: TextView

    private val speedBtns = mutableMapOf<Float, TextView>()
    private val qualityBtns = mutableMapOf<String, TextView>()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExec = Executors.newSingleThreadExecutor()
    private var lastLoadedVid = ""
    private var currentTitle = "YT Clean Premium"
    private var currentChannel = "YouTube"
    private var currentPosMs = 0L
    private var currentDurMs = 0L
    private var activeTabIdx = 0

    init {
        setBackgroundColor(Color.argb(172, 0, 0, 0))
        visibility = GONE
        isClickable = true
        isFocusable = true
        setOnClickListener { close() }

        val cardWrap = FrameLayout(context)
        val maxCardW = UiKit.dp(context, 420)
        val screenW = context.resources.displayMetrics.widthPixels
        val screenH = context.resources.displayMetrics.heightPixels
        val targetW = (screenW - UiKit.dp(context, 24)).coerceAtMost(maxCardW)
        val maxH = (screenH * 0.84f).toInt()

        cardFrame = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            isFocusable = true
            elevation = UiKit.dp(context, 16).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#121218"))
                cornerRadius = UiKit.dp(context, 22).toFloat()
                setStroke(UiKit.dp(context, 1), UiKit.COLOR_BORDER)
            }
            clipToOutline = true
        }

        // --- TOP BRAND + NAV + TAB HEADER ---
        val topHeader = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 12), UiKit.dp(context, 14), UiKit.dp(context, 10))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(38, 255, 0, 51), Color.parseColor("#121218"))
            )
        }

        val hdrRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brandCrest = FrameLayout(context).apply {
            background = UiKit.premiumGradientBg(context, 7)
        }
        brandCrest.addView(
            UiKit.iconView(context, R.drawable.ic_play, 13, Color.WHITE),
            LayoutParams(UiKit.dp(context, 13), UiKit.dp(context, 13), Gravity.CENTER)
        )
        hdrRow.addView(brandCrest, LinearLayout.LayoutParams(UiKit.dp(context, 26), UiKit.dp(context, 19)).apply {
            rightMargin = UiKit.dp(context, 8)
        })

        hdrRow.addView(TextView(context).apply {
            text = "YT Clean Premium"
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        hdrTimerText = TextView(context).apply {
            textSize = 10.5f
            setTextColor(UiKit.COLOR_ACCENT_AMBER)
            setTypeface(null, Typeface.BOLD)
            visibility = GONE
            background = UiKit.roundedBg(context, Color.argb(42, 245, 158, 11), 12, UiKit.COLOR_ACCENT_AMBER, 1)
            setPadding(UiKit.dp(context, 7), UiKit.dp(context, 2), UiKit.dp(context, 7), UiKit.dp(context, 2))
        }
        hdrRow.addView(hdrTimerText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = UiKit.dp(context, 6) })

        hdrBlockedText = TextView(context).apply {
            text = "0 chặn"
            textSize = 10.5f
            setTextColor(Color.parseColor("#4ADE80"))
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, Color.argb(44, 22, 163, 74), 12, Color.argb(100, 74, 222, 128), 1)
            setPadding(UiKit.dp(context, 8), UiKit.dp(context, 2), UiKit.dp(context, 8), UiKit.dp(context, 2))
        }
        hdrRow.addView(hdrBlockedText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { rightMargin = UiKit.dp(context, 6) })

        val closeBtn = TextView(context).apply {
            text = "✕"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            contentDescription = "Close Dashboard"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 14)
            setOnClickListener { close() }
        }
        hdrRow.addView(closeBtn, LinearLayout.LayoutParams(UiKit.dp(context, 28), UiKit.dp(context, 28)))
        topHeader.addView(hdrRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 9) })

        // Quick Browser Nav Row (← Lùi | → Tiến | ↻ Tải lại | Thu nhỏ | Shorts)
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val navItems = listOf(
            "← Lùi" to { actions.onNavBack(); close() },
            "→ Tiến" to { actions.onNavForward(); close() },
            "↻ Tải lại" to { actions.onNavReload(); close() },
            "Thu nhỏ" to { actions.onMinimizeBrowse(); close() },
            "Shorts" to { actions.onOpenShorts(); close() }
        )
        navItems.forEachIndexed { idx, (lbl, act) ->
            val btn = TextView(context).apply {
                text = lbl
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setTypeface(null, Typeface.BOLD)
                background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
                setOnClickListener { act() }
            }
            val lp = LinearLayout.LayoutParams(0, UiKit.dp(context, 30), 1f)
            if (idx < navItems.lastIndex) lp.rightMargin = UiKit.dp(context, 5)
            navRow.addView(btn, lp)
        }
        topHeader.addView(navRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 9) })

        // 4 Segmented Tabs (matching Web Panel!)
        val tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiKit.roundedBg(context, Color.parseColor("#0A0A0D"), 12, UiKit.COLOR_DIVIDER, 1)
            setPadding(UiKit.dp(context, 4), UiKit.dp(context, 4), UiKit.dp(context, 4), UiKit.dp(context, 4))
        }
        val tabTitles = listOf("Điều khiển", "Hàng chờ", "Lời bài hát", "Cài đặt")
        tabTitles.forEachIndexed { idx, title ->
            val tv = TextView(context).apply {
                text = title
                textSize = 11.5f
                gravity = Gravity.CENTER
                contentDescription = "Dashboard Tab $title"
                setOnClickListener { selectTab(idx) }
            }
            tabBtns.add(tv)
            tabBar.addView(tv, LinearLayout.LayoutParams(0, UiKit.dp(context, 32), 1f))
        }
        topHeader.addView(tabBar)

        cardFrame.addView(topHeader)

        val divider = View(context).apply { setBackgroundColor(UiKit.COLOR_DIVIDER) }
        cardFrame.addView(divider, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 1)
        ))

        // Scrollable 4-tab Body
        bodyScroll = ScrollView(context).apply { isFillViewport = true }
        val paneHost = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 12), UiKit.dp(context, 14), UiKit.dp(context, 14))
        }
        for (i in 0 until 4) {
            val pane = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (i == 0) VISIBLE else GONE
            }
            tabPanes.add(pane)
            paneHost.addView(pane)
        }
        bodyScroll.addView(paneHost)
        cardFrame.addView(bodyScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        // ================== TAB 0: CONTROLS STUDIO ==================
        val ctrlPane = tabPanes[0]
        val npCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardBg(context, 16)
            setPadding(UiKit.dp(context, 12), UiKit.dp(context, 10), UiKit.dp(context, 12), UiKit.dp(context, 10))
        }

        val npRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val npThumbWrap = FrameLayout(context).apply {
            background = UiKit.roundedBg(context, UiKit.COLOR_BG_AMOLED, 8)
            clipToOutline = true
        }
        npThumbView = ImageView(context).apply {
            setImageResource(R.drawable.ic_music)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setColorFilter(UiKit.COLOR_ACCENT_RED)
            setPadding(UiKit.dp(context, 8), UiKit.dp(context, 8), UiKit.dp(context, 8), UiKit.dp(context, 8))
        }
        npThumbWrap.addView(npThumbView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        npRow.addView(npThumbWrap, LinearLayout.LayoutParams(UiKit.dp(context, 56), UiKit.dp(context, 42)).apply {
            rightMargin = UiKit.dp(context, 10)
        })

        val npMeta = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        npTitleView = TextView(context).apply {
            text = "YT Clean Premium"
            textSize = 13f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        npSubView = TextView(context).apply {
            text = "YouTube · 00:00 / 00:00"
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 2), 0, 0)
        }
        npMeta.addView(npTitleView)
        npMeta.addView(npSubView)
        npRow.addView(npMeta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        npCard.addView(npRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 8) })

        npProgTrack = FrameLayout(context).apply {
            background = UiKit.roundedBg(context, Color.argb(36, 255, 255, 255), 3)
        }
        npProgFill = View(context).apply { setBackgroundColor(UiKit.COLOR_ACCENT_RED) }
        npProgTrack.addView(npProgFill, LayoutParams(0, LayoutParams.MATCH_PARENT))
        npCard.addView(npProgTrack, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 3)
        ).apply { bottomMargin = UiKit.dp(context, 8) })

        val transportRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        transportRow.addView(gridTile("⟲ 10s", false) { actions.onSeekBySec(-10) }, gridLp(true))
        npPlayPauseBtn = gridTile("▶ Phát", false) { actions.onTogglePlayPause() }
        transportRow.addView(npPlayPauseBtn, gridLp(true))
        transportRow.addView(gridTile("10s ⟳", false) { actions.onSeekBySec(10) }, gridLp(true))
        transportRow.addView(gridTile("Tiếp ▶|", false) { actions.onNextTrack() }, gridLp(false))
        npCard.addView(transportRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 8) })

        val fullPlayerBtn = TextView(context).apply {
            text = "♪  Mở Trình phát Nhạc Toàn màn hình"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.premiumGradientBg(context, 12)
            setPadding(0, UiKit.dp(context, 8), 0, UiKit.dp(context, 8))
            setOnClickListener {
                close()
                actions.onOpenFullPlayer(0)
            }
        }
        npCard.addView(fullPlayerBtn)

        ctrlPane.addView(npCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })

        // Feature Grid Row 1
        val grid1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        grid1.addView(gridTile("⚡ Điểm hay", false) { actions.onJumpAhead(); close() }, gridLp(true))
        grid1.addView(gridTile("Popup PiP", false) { close(); actions.onPip() }, gridLp(true))
        audioTile = gridTile("Chỉ Audio", prefs.audioOnlyMode) { actions.onToggleAudioOnly(); syncControlsState() }
        grid1.addView(audioTile, gridLp(true))
        stableTile = gridTile("Âm chuẩn", prefs.stableVolumeEnabled) { actions.onToggleStableVolume(); syncControlsState() }
        grid1.addView(stableTile, gridLp(false))
        ctrlPane.addView(grid1, gridRowLp())

        // Feature Grid Row 2
        val grid2 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        grid2.addView(gridTile("Lặp A–B", false) { close(); actions.onABLoop() }, gridLp(true))
        grid2.addView(gridTile("Hẹn giờ tắt", false) { close(); actions.onSleepTimer() }, gridLp(true))
        grid2.addView(gridTile("Phụ đề CC", false) { actions.onCaptions(); close() }, gridLp(true))
        grid2.addView(gridTile("Chụp ảnh", false) { close(); actions.onSnapshot() }, gridLp(false))
        ctrlPane.addView(grid2, gridRowLp())

        // Feature Grid Row 3
        val grid3 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        grid3.addView(gridTile("Lưu mốc", false) { actions.onBookmark() }, gridLp(true))
        grid3.addView(gridTile("+ Hàng chờ", false) { actions.onAddQueue() }, gridLp(true))
        eqTile = gridTile("EQ Hi-Fi", prefs.eqPreset != 0) { close(); actions.onPickEq() }
        grid3.addView(eqTile, gridLp(true))
        monoTile = gridTile("Mono 1 Tai", prefs.monoMixEnabled) { actions.onToggleMono(); syncControlsState() }
        grid3.addView(monoTile, gridLp(false))
        ctrlPane.addView(grid3, gridRowLp())

        // Feature Grid Row 4 (Motorbike Pro Shield Pack)
        val grid4 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        grid4.addView(gridTile("Khóa Túi Đi Mưa", false) { close(); actions.onPocketLock() }, gridLp(true))
        grid4.addView(gridTile("Bỏ túi Mát máy (1 Chạm)", false) { close(); actions.onPocketCoolMode() }, gridLp(false))
        ctrlPane.addView(grid4, gridRowLp())

        // Speed Pills
        ctrlPane.addView(sectionLabel("TỐC ĐỘ PHÁT"))
        val speedRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f)
        speeds.forEachIndexed { idx, sp ->
            val sb = pillBtn("${sp}x") {
                actions.onSelectSpeed(sp)
                syncControlsState()
            }
            speedBtns[sp] = sb
            val lp = LinearLayout.LayoutParams(0, UiKit.dp(context, 30), 1f)
            if (idx < speeds.lastIndex) lp.rightMargin = UiKit.dp(context, 4)
            speedRow.addView(sb, lp)
        }
        ctrlPane.addView(speedRow, gridRowLp())

        // Quality Pills
        ctrlPane.addView(sectionLabel("CHẤT LƯỢNG ƯU TIÊN"))
        val qRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val quals = listOf("auto" to "Tự động", "hd1080" to "1080p", "hd720" to "720p", "large" to "480p")
        quals.forEachIndexed { idx, (code, label) ->
            val qb = pillBtn(label) {
                actions.onSelectQuality(code)
                syncControlsState()
            }
            qualityBtns[code] = qb
            val lp = LinearLayout.LayoutParams(0, UiKit.dp(context, 30), 1f)
            if (idx < quals.lastIndex) lp.rightMargin = UiKit.dp(context, 4)
            qRow.addView(qb, lp)
        }
        ctrlPane.addView(qRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        cardWrap.addView(cardFrame, LayoutParams(targetW, maxH, Gravity.CENTER))
        addView(cardWrap, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        selectTab(0)
        syncControlsState()
    }

    fun open() {
        refreshAllDynamicPanes()
        visibility = VISIBLE
        bringToFront()
    }

    fun close() {
        if (visibility == VISIBLE) {
            visibility = GONE
            actions.onDismissed()
        }
    }

    fun isShowing(): Boolean = visibility == VISIBLE

    fun updateAdAndTimer(blockedCount: Long, timerFormatted: String?) {
        hdrBlockedText.text = "$blockedCount chặn"
        if (timerFormatted.isNullOrBlank() || timerFormatted == "Tắt") {
            hdrTimerText.visibility = GONE
        } else {
            hdrTimerText.text = "⏱ $timerFormatted"
            hdrTimerText.visibility = VISIBLE
        }
    }

    fun updatePlayback(
        playing: Boolean,
        title: String,
        channel: String,
        posMs: Long,
        durMs: Long,
        videoId: String
    ) {
        currentTitle = title.ifBlank { "YT Clean Premium" }
        currentChannel = channel.ifBlank { "YouTube" }
        currentPosMs = posMs
        currentDurMs = durMs

        npTitleView.text = currentTitle
        npSubView.text = "$currentChannel · ${formatMs(posMs)} / ${formatMs(durMs)}"
        npPlayPauseBtn.text = if (playing) "⏸ Dừng" else "▶ Phát"

        val w = npProgTrack.width
        if (w > 0 && durMs > 0L) {
            val ratio = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
            val lp = npProgFill.layoutParams
            lp.width = (w * ratio).toInt()
            npProgFill.layoutParams = lp
        }

        if (videoId.isNotBlank() && videoId != lastLoadedVid) {
            lastLoadedVid = videoId
            artExec.execute {
                var bmp: Bitmap? = null
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("https://i.ytimg.com/vi/$videoId/mqdefault.jpg").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3500
                        readTimeout = 3500
                    }
                    if (conn.responseCode == 200) bmp = BitmapFactory.decodeStream(conn.inputStream)
                } catch (_: Throwable) {
                } finally {
                    conn?.disconnect()
                }
                mainHandler.post {
                    if (bmp != null && lastLoadedVid == videoId) {
                        npThumbView.clearColorFilter()
                        npThumbView.setPadding(0, 0, 0, 0)
                        npThumbView.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    fun syncControlsState() {
        styleTile(audioTile, prefs.audioOnlyMode)
        styleTile(stableTile, prefs.stableVolumeEnabled)
        styleTile(eqTile, prefs.eqPreset != 0)
        styleTile(monoTile, prefs.monoMixEnabled)
        eqTile.text = when (prefs.eqPreset) {
            1 -> "EQ Bass"
            2 -> "EQ Gió"
            3 -> "EQ Giọng"
            4 -> "EQ Sáng"
            else -> "EQ Hi-Fi"
        }

        speedBtns.forEach { (sp, tv) ->
            val act = kotlin.math.abs(prefs.playbackRate - sp) < 0.02f
            stylePill(tv, act)
        }
        qualityBtns.forEach { (code, tv) ->
            stylePill(tv, prefs.preferredQuality == code)
        }
    }

    private fun selectTab(idx: Int) {
        activeTabIdx = idx
        tabBtns.forEachIndexed { i, tv ->
            if (i == idx) {
                tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 8)
                tv.setTextColor(Color.WHITE)
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                tv.background = null
                tv.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                tv.setTypeface(null, Typeface.NORMAL)
            }
        }
        tabPanes.forEachIndexed { i, pane ->
            pane.visibility = if (i == idx) VISIBLE else GONE
        }
        bodyScroll.scrollTo(0, 0)
        refreshAllDynamicPanes()
    }

    private fun refreshAllDynamicPanes() {
        syncControlsState()
        renderQueueTab()
        renderLyricsTab()
        renderSettingsTab()
    }

    private fun renderQueueTab() {
        val pane = tabPanes[1]
        pane.removeAllViews()

        val addQBtn = TextView(context).apply {
            text = "+ Thêm video đang phát vào Hàng chờ"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, Color.argb(60, 255, 0, 51), 12, UiKit.COLOR_ACCENT_RED_SOFT, 1)
            setPadding(0, UiKit.dp(context, 9), 0, UiKit.dp(context, 9))
            setOnClickListener {
                actions.onAddQueue()
                renderQueueTab()
            }
        }
        pane.addView(addQBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })

        val queue = BookmarkAndQueueStore.parseQueue(prefs.queueJson)
        pane.addView(sectionLabel("HÀNG CHỜ PHÁT TIẾP (${queue.size})"))
        if (queue.isEmpty()) {
            pane.addView(mutedCard("Hàng chờ trống — khi thêm ≥ 2 bài, nút Chuyển bài |◀ ▶| và Auto-Next sẽ phát theo thứ tự ưu tiên."))
        } else {
            val clearAll = TextView(context).apply {
                text = "Xóa toàn bộ hàng chờ"
                textSize = 11.5f
                setTextColor(UiKit.COLOR_ACCENT_RED_SOFT)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 2), 0, 0, UiKit.dp(context, 6))
                setOnClickListener { actions.onClearQueue(); renderQueueTab() }
            }
            pane.addView(clearAll)
            queue.forEachIndexed { idx, q ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
                    setPadding(UiKit.dp(context, 10), UiKit.dp(context, 8), UiKit.dp(context, 8), UiKit.dp(context, 8))
                    setOnClickListener { close(); actions.onOpenQueueItem(q) }
                }
                val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                col.addView(TextView(context).apply {
                    text = "${idx + 1}. ${q.title}"
                    textSize = 12.5f
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (idx > 0) row.addView(miniBtn("↑") { actions.onMoveQueueItem(idx, -1); renderQueueTab() })
                if (idx < queue.lastIndex) row.addView(miniBtn("↓") { actions.onMoveQueueItem(idx, 1); renderQueueTab() })
                row.addView(miniBtn("✕") { actions.onDeleteQueueItem(idx); renderQueueTab() })
                pane.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 6) })
            }
        }

        val bookmarks = BookmarkAndQueueStore.parseBookmarks(prefs.bookmarksJson)
        pane.addView(sectionLabel("MỐC ĐÃ LƯU (${bookmarks.size})"))
        if (bookmarks.isEmpty()) {
            pane.addView(mutedCard("Chưa có Bookmark nào — bấm \"Lưu mốc\" ở tab Điều khiển để lưu giây đang xem."))
        } else {
            bookmarks.take(8).forEach { b ->
                val secStr = "${b.timestampSec / 60}:${String.format("%02d", b.timestampSec % 60)}"
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
                    setPadding(UiKit.dp(context, 10), UiKit.dp(context, 8), UiKit.dp(context, 10), UiKit.dp(context, 8))
                    setOnClickListener { close(); actions.onOpenBookmark(b) }
                }
                row.addView(TextView(context).apply {
                    text = b.title
                    textSize = 12f
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    setTypeface(null, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                row.addView(TextView(context).apply {
                    text = "Mở tiếp tại $secStr"
                    textSize = 11f
                    setTextColor(UiKit.COLOR_ACCENT_INDIGO)
                })
                pane.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(context, 6) })
            }
        }
    }

    private fun renderLyricsTab() {
        val pane = tabPanes[2]
        pane.removeAllViews()

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardBg(context, 14)
            setPadding(UiKit.dp(context, 12), UiKit.dp(context, 12), UiKit.dp(context, 12), UiKit.dp(context, 12))
        }
        card.addView(TextView(context).apply {
            text = currentTitle
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        })
        card.addView(TextView(context).apply {
            text = "Nghệ sĩ / Kênh: $currentChannel"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setPadding(0, UiKit.dp(context, 2), 0, UiKit.dp(context, 10))
        })

        val openSyncLyrics = TextView(context).apply {
            text = "♪  Mở Lời bài hát Đồng bộ (Synced LRC)"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.premiumGradientBg(context, 12)
            setPadding(0, UiKit.dp(context, 10), 0, UiKit.dp(context, 10))
            setOnClickListener {
                close()
                actions.onOpenFullPlayer(1)
            }
        }
        card.addView(openSyncLyrics, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 8) })

        val searchLrc = TextView(context).apply {
            text = "Tìm kiếm Lyrics trên YouTube"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 12)
            setPadding(0, UiKit.dp(context, 8), 0, UiKit.dp(context, 8))
            setOnClickListener {
                close()
                actions.onOpenLyricsSearch("$currentTitle lyrics")
            }
        }
        card.addView(searchLrc)
        pane.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })

        pane.addView(sectionLabel("KÊNH NHẠC YT MUSIC NHANH"))
        val moods = listOf(
            "Đi đường" to "https://music.youtube.com/search?q=nhac+chill+di+duong+khong+loi",
            "Thư giãn" to "https://music.youtube.com/search?q=nhac+thu+gian+acoustic+chill",
            "Năng lượng" to "https://music.youtube.com/search?q=nhac+remix+soi+dong+tinh+ngu",
            "Tập trung" to "https://music.youtube.com/search?q=lofi+hip+hop+beats+study+focus",
            "Bolero" to "https://music.youtube.com/search?q=nhac+bolero+tru+tinh+hay+nhat",
            "V-Pop Hot" to "https://music.youtube.com/search?q=vpop+top+hits+moi+nhat"
        )
        for (i in moods.indices step 2) {
            val r = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val (l1, u1) = moods[i]
            r.addView(gridTile(l1, false) { close(); actions.onOpenTrackUrl(u1) }, gridLp(true))
            if (i + 1 < moods.size) {
                val (l2, u2) = moods[i + 1]
                r.addView(gridTile(l2, false) { close(); actions.onOpenTrackUrl(u2) }, gridLp(false))
            }
            pane.addView(r, gridRowLp())
        }
    }

    private fun renderSettingsTab() {
        val pane = tabPanes[3]
        pane.removeAllViews()

        val toggles = listOf(
            Triple("Chặn quảng cáo 3 lớp", prefs.adBlockEnabled) { v: Boolean -> prefs.adBlockEnabled = v },
            Triple("SponsorBlock (Tự tua tài trợ)", prefs.sponsorBlockEnabled) { v: Boolean -> prefs.sponsorBlockEnabled = v },
            Triple("Tự chuyển bài tiếp (Auto-Next)", prefs.autoNextEnabled) { v: Boolean -> prefs.autoNextEnabled = v },
            Triple("Phát nền (tự nhường cuộc gọi/app khác)", prefs.backgroundPlayEnabled) { v: Boolean -> prefs.backgroundPlayEnabled = v },
            Triple("Tiếp tục xem đúng giây dở", prefs.continueWatchingEnabled) { v: Boolean -> prefs.continueWatchingEnabled = v },
            Triple("Ánh sáng xung quanh (Ambient Mode)", prefs.ambientModeEnabled) { v: Boolean -> prefs.ambientModeEnabled = v },
            Triple("Cân bằng âm lượng (Stable Volume)", prefs.stableVolumeEnabled) { v: Boolean -> prefs.stableVolumeEnabled = v },
            Triple("Ẩn YouTube Shorts", prefs.hideShorts) { v: Boolean -> prefs.hideShorts = v },
            Triple("Ẩn khu vực Bình luận", prefs.hideComments) { v: Boolean -> prefs.hideComments = v },
            Triple("Giao diện Đen Tuyền AMOLED", prefs.amoledBlackEnabled) { v: Boolean -> prefs.amoledBlackEnabled = v },
            Triple("Tự động PiP khi ấn Home", prefs.autoPipEnabled) { v: Boolean -> prefs.autoPipEnabled = v }
        )

        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbs = ColorStateList(states, intArrayOf(UiKit.COLOR_ACCENT_RED_SOFT, UiKit.COLOR_TEXT_SECONDARY))
        val tracks = ColorStateList(states, intArrayOf(Color.argb(120, 255, 0, 51), UiKit.COLOR_SURFACE_MUTED))

        for ((label, checked, setter) in toggles) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
                setPadding(UiKit.dp(context, 12), UiKit.dp(context, 6), UiKit.dp(context, 10), UiKit.dp(context, 6))
            }
            val sw = Switch(context).apply {
                text = label
                isChecked = checked
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                textSize = 12.5f
                thumbTintList = thumbs
                trackTintList = tracks
                setOnCheckedChangeListener { _, isChecked ->
                    setter(isChecked)
                    actions.onSyncConfig()
                    syncControlsState()
                }
            }
            row.addView(sw, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            pane.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 6) })
        }

        val advBtn = TextView(context).apply {
            text = "Mở Trang Cài Đặt Đầy Đủ (Xe máy / Backup JSON / Google)"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 12, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 10), UiKit.dp(context, 10), UiKit.dp(context, 10))
            setOnClickListener {
                close()
                actions.onOpenAdvancedSettings()
            }
        }
        pane.addView(advBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = UiKit.dp(context, 4) })
    }

    private fun sectionLabel(title: String): TextView {
        return TextView(context).apply {
            text = title
            textSize = 10.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 2), UiKit.dp(context, 4), 0, UiKit.dp(context, 5))
        }
    }

    private fun mutedCard(msg: String): TextView {
        return TextView(context).apply {
            text = msg
            textSize = 11.5f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            background = UiKit.cardBg(context, 12)
            setPadding(UiKit.dp(context, 12), UiKit.dp(context, 10), UiKit.dp(context, 12), UiKit.dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 8) }
        }
    }

    private fun gridTile(label: String, active: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(UiKit.dp(context, 4), UiKit.dp(context, 9), UiKit.dp(context, 4), UiKit.dp(context, 9))
            setOnClickListener { onClick() }
            styleTile(this, active)
        }
    }

    private fun styleTile(tv: TextView, active: Boolean) {
        if (active) {
            tv.background = UiKit.roundedBg(context, Color.argb(58, 255, 0, 51), 11, UiKit.COLOR_ACCENT_RED_SOFT, 1)
            tv.setTextColor(Color.WHITE)
        } else {
            tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 11, UiKit.COLOR_BORDER, 1)
            tv.setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        }
    }

    private fun pillBtn(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { onClick() }
        }
    }

    private fun stylePill(tv: TextView, active: Boolean) {
        if (active) {
            tv.background = UiKit.roundedBg(context, Color.WHITE, 9)
            tv.setTextColor(UiKit.COLOR_BG_AMOLED)
        } else {
            tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 9, UiKit.COLOR_BORDER, 1)
            tv.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
    }

    private fun miniBtn(symbol: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = symbol
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 8)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 26), UiKit.dp(context, 26)).apply {
                leftMargin = UiKit.dp(context, 4)
            }
        }
    }

    private fun gridLp(withRightGap: Boolean): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (withRightGap) rightMargin = UiKit.dp(context, 6)
        }
    }

    private fun gridRowLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 7) }
    }

    private fun formatMs(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val s = ms / 1000L
        return String.format("%02d:%02d", s / 60L, s % 60L)
    }

    fun shutdown() {
        artExec.shutdownNow()
    }
}
