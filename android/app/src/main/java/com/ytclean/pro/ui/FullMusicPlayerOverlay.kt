package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.data.QueueItem
import com.ytclean.pro.data.RidePlaylist
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Full-Screen Native YouTube Music Player (Official YT Music + Pure Tuber aesthetic):
 * - Song / Video mode toggle pill (Audio-Only saves 70% 4G & keeps phone cool)
 * - HD Album Artwork with gradient backdrop
 * - Live interactive SeekBar with elapsed / total timestamps
 * - Transport controls: Shuffle · Prev · Giant Play/Pause · Next · Repeat-1
 * - Bottom 3-tab drawer: TIẾP THEO (Up Next) · LỜI BÀI HÁT (Lyrics) · ÂM THANH & EQ
 */
class FullMusicPlayerOverlay(
    context: Context,
    private val onCollapse: () -> Unit,
    private val onSwitchSongVideoMode: (audioOnly: Boolean) -> Unit,
    private val onPipClick: () -> Unit,
    private val onSleepTimerClick: () -> Unit,
    private val onBookmarkClick: () -> Unit,
    private val onAddQueueClick: () -> Unit,
    private val onSeekToSec: (Int) -> Unit,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onToggleLoopOne: (Boolean) -> Unit,
    private val onOpenTrackUrl: (String) -> Unit,
    private val onOpenLyricsSearch: (String) -> Unit,
    private val onEqClick: () -> Unit,
    private val onSpeedClick: () -> Unit,
    private val onMonoToggle: () -> Unit,
    private val onPocketLockClick: () -> Unit,
    private val onSeekBySec: (Int) -> Unit = {},
    private val onJumpAheadClick: () -> Unit = {},
    private val onQueueUpdated: (List<QueueItem>) -> Unit = {}
) : FrameLayout(context) {

    private val songModeBtn: TextView
    private val videoModeBtn: TextView
    private val artworkView: ImageView
    private val titleView: TextView
    private val artistView: TextView
    private val seekBar: SeekBar
    private val elapsedText: TextView
    private val durationText: TextView
    private val playPauseIcon: ImageView
    private val shuffleIcon: ImageView
    private val repeatIcon: ImageView

    private val tabUpNext: TextView
    private val tabLyrics: TextView
    private val tabAudio: TextView
    private val drawerContent: LinearLayout

    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExecutor = Executors.newSingleThreadExecutor()

    private var currentVideoId = ""
    private var currentTitle = "YT Clean Pro Music"
    private var currentArtist = "YouTube Music"
    private var currentPositionMs = 0L
    private var currentDurationMs = 0L
    private var isDraggingSeek = false
    private var shuffleEnabled = false
    private var loopOneEnabled = false
    private var activeDrawerTab = 0 // 0=UpNext, 1=Lyrics, 2=AudioEQ

    private data class LrcLine(val timeMs: Long, val text: String)
    private var lyricsVideoId = ""
    private var lyricsLoading = false
    private var syncedLines: List<LrcLine> = emptyList()
    private var plainLyricsText: String = ""
    private var lyricViews: List<TextView> = emptyList()
    private var activeLyricIdx: Int = -1

    private var cachedQueue: List<QueueItem> = emptyList()
    private var cachedPlaylists: List<RidePlaylist> = emptyList()

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#2A0B14"), Color.parseColor("#111111"), Color.BLACK)
        )
        isClickable = true
        isFocusable = true
        visibility = GONE

        val scroll = ScrollView(context).apply { isFillViewport = true }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(UiKit.dp(context, 20), UiKit.dp(context, 14), UiKit.dp(context, 20), UiKit.dp(context, 24))
        }

        // 1. TOP BAR: Collapse | [Bài hát | Video] | PiP | Timer
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val collapseBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Collapse Music Player"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20)
            setOnClickListener {
                this@FullMusicPlayerOverlay.visibility = GONE
                onCollapse()
            }
        }
        collapseBtn.addView(UiKit.iconView(context, R.drawable.ic_expand_down, 24, UiKit.COLOR_TEXT_PRIMARY))
        topBar.addView(collapseBtn, LinearLayout.LayoutParams(UiKit.dp(context, 40), UiKit.dp(context, 40)))

        // Song / Video Toggle Pill
        val modeWrap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 3), UiKit.dp(context, 3), UiKit.dp(context, 3), UiKit.dp(context, 3))
        }
        songModeBtn = TextView(context).apply {
            text = "Bài hát"
            textSize = 12f
            contentDescription = "Music Mode Song"
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 6), UiKit.dp(context, 14), UiKit.dp(context, 6))
            setOnClickListener {
                updateSongVideoToggle(audioOnly = true)
                onSwitchSongVideoMode(true)
            }
        }
        videoModeBtn = TextView(context).apply {
            text = "Video"
            textSize = 12f
            contentDescription = "Music Mode Video"
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 6), UiKit.dp(context, 14), UiKit.dp(context, 6))
            setOnClickListener {
                updateSongVideoToggle(audioOnly = false)
                onSwitchSongVideoMode(false)
                this@FullMusicPlayerOverlay.visibility = GONE
                onCollapse()
            }
        }
        modeWrap.addView(songModeBtn)
        modeWrap.addView(videoModeBtn)

        val modeCenter = LinearLayout(context).apply { gravity = Gravity.CENTER }
        modeCenter.addView(modeWrap)
        topBar.addView(modeCenter, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val pipBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Player PiP"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20)
            setOnClickListener { onPipClick() }
        }
        pipBtn.addView(UiKit.iconView(context, R.drawable.ic_pip, 20, UiKit.COLOR_TEXT_PRIMARY))
        topBar.addView(pipBtn, LinearLayout.LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)).apply {
            rightMargin = UiKit.dp(context, 6)
        })

        val timerBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Player Timer"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20)
            setOnClickListener { onSleepTimerClick() }
        }
        timerBtn.addView(UiKit.iconView(context, R.drawable.ic_timer, 20, UiKit.COLOR_ACCENT_AMBER))
        topBar.addView(timerBtn, LinearLayout.LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)))

        root.addView(topBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 22) })

        // 2. LARGE ALBUM ARTWORK CARD
        val artFrame = FrameLayout(context).apply {
            background = UiKit.cardBg(context, 22)
            clipToOutline = true
        }
        val swipeDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) > abs(dy) && abs(dx) > 90f && abs(velocityX) > 250f) {
                    if (dx < 0) onNext() else onPrev()
                    return true
                }
                if (dy > 140f && abs(dy) > abs(dx) && velocityY > 300f) {
                    this@FullMusicPlayerOverlay.visibility = GONE
                    onCollapse()
                    return true
                }
                return false
            }
        })
        artFrame.setOnTouchListener { _, ev ->
            swipeDetector.onTouchEvent(ev)
            true
        }
        artworkView = ImageView(context).apply {
            setImageResource(R.drawable.ic_music)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setColorFilter(UiKit.COLOR_ACCENT_GREEN)
            setPadding(UiKit.dp(context, 64), UiKit.dp(context, 64), UiKit.dp(context, 64), UiKit.dp(context, 64))
        }
        artFrame.addView(artworkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        root.addView(artFrame, LinearLayout.LayoutParams(UiKit.dp(context, 260), UiKit.dp(context, 260)).apply {
            bottomMargin = UiKit.dp(context, 22)
        })

        // 3. TITLE + ARTIST + HEART / QUEUE ROW
        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titleView = TextView(context).apply {
            text = "YT Clean Pro Music"
            textSize = 20f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        artistView = TextView(context).apply {
            text = "Chưa có bài đang phát"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 4), 0, 0)
        }
        titleCol.addView(titleView)
        titleCol.addView(artistView)
        metaRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = UiKit.dp(context, 10)
        })

        val heartBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Save Bookmark"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20)
            setOnClickListener { onBookmarkClick() }
        }
        heartBtn.addView(UiKit.iconView(context, R.drawable.ic_heart, 20, UiKit.COLOR_ACCENT_RED))
        metaRow.addView(heartBtn, LinearLayout.LayoutParams(UiKit.dp(context, 42), UiKit.dp(context, 42)).apply {
            rightMargin = UiKit.dp(context, 8)
        })

        val addQBtn = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Add Queue"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 20)
            setOnClickListener { onAddQueueClick() }
        }
        addQBtn.addView(UiKit.iconView(context, R.drawable.ic_queue, 20, UiKit.COLOR_TEXT_PRIMARY))
        metaRow.addView(addQBtn, LinearLayout.LayoutParams(UiKit.dp(context, 42), UiKit.dp(context, 42)))

        root.addView(metaRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 14) })

        // 4. INTERACTIVE SEEKBAR + TIMESTAMPS
        seekBar = SeekBar(context).apply {
            max = 1000
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(UiKit.COLOR_ACCENT_RED)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x45FFFFFF)
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser && currentDurationMs > 0) {
                        val targetMs = (progress.toLong() * currentDurationMs) / 1000L
                        elapsedText.text = formatTime(targetMs)
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { isDraggingSeek = true }
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    isDraggingSeek = false
                    if (currentDurationMs > 0 && sb != null) {
                        val targetSec = ((sb.progress.toLong() * currentDurationMs) / 1000L / 1000L).toInt()
                        onSeekToSec(targetSec)
                    }
                }
            })
        }
        root.addView(seekBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val timeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        elapsedText = TextView(context).apply {
            text = "00:00"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
        }
        val seekBack10 = miniScrubChip("-10s") { onSeekBySec(-10) }
        val jumpAheadChip = miniScrubChip("⚡ Điểm hay") { onJumpAheadClick() }
        val seekFwd10 = miniScrubChip("+10s") { onSeekBySec(10) }
        durationText = TextView(context).apply {
            text = "00:00"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            gravity = Gravity.END
        }
        timeRow.addView(elapsedText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        timeRow.addView(seekBack10)
        timeRow.addView(jumpAheadChip)
        timeRow.addView(seekFwd10)
        timeRow.addView(durationText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(timeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = UiKit.dp(context, 4); bottomMargin = UiKit.dp(context, 16) })

        // 5. OFFICIAL 5-BUTTON TRANSPORT CONTROLS
        val transportRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        shuffleIcon = transportIconBtn(R.drawable.ic_shuffle, 22, "Music Shuffle") {
            shuffleEnabled = !shuffleEnabled
            shuffleIcon.setColorFilter(if (shuffleEnabled) UiKit.COLOR_ACCENT_RED else UiKit.COLOR_TEXT_SECONDARY)
            if (shuffleEnabled && cachedQueue.size > 1) {
                cachedQueue = cachedQueue.shuffled()
                onQueueUpdated(cachedQueue)
                if (activeDrawerTab == 0) renderDrawerContent()
            }
        }
        val prevBtn = transportIconBtn(R.drawable.ic_prev, 30, "Music Prev") { onPrev() }

        val playWrap = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Play Pause"
            background = UiKit.roundedBg(context, Color.WHITE, 34)
            setOnClickListener { onPlayPause() }
        }
        playPauseIcon = UiKit.iconView(context, R.drawable.ic_play, 34, UiKit.COLOR_ON_ACCENT)
        playWrap.addView(playPauseIcon)

        val nextBtn = transportIconBtn(R.drawable.ic_next, 30, "Music Next") { onNext() }

        repeatIcon = transportIconBtn(R.drawable.ic_repeat, 22, "Music Repeat One") {
            loopOneEnabled = !loopOneEnabled
            repeatIcon.setColorFilter(if (loopOneEnabled) UiKit.COLOR_ACCENT_RED else UiKit.COLOR_TEXT_SECONDARY)
            onToggleLoopOne(loopOneEnabled)
        }

        transportRow.addView(shuffleIcon, LinearLayout.LayoutParams(UiKit.dp(context, 46), UiKit.dp(context, 46)).apply { rightMargin = UiKit.dp(context, 12) })
        transportRow.addView(prevBtn, LinearLayout.LayoutParams(UiKit.dp(context, 52), UiKit.dp(context, 52)).apply { rightMargin = UiKit.dp(context, 14) })
        transportRow.addView(playWrap, LinearLayout.LayoutParams(UiKit.dp(context, 68), UiKit.dp(context, 68)))
        transportRow.addView(nextBtn, LinearLayout.LayoutParams(UiKit.dp(context, 52), UiKit.dp(context, 52)).apply { leftMargin = UiKit.dp(context, 14) })
        transportRow.addView(repeatIcon, LinearLayout.LayoutParams(UiKit.dp(context, 46), UiKit.dp(context, 46)).apply { leftMargin = UiKit.dp(context, 12) })

        root.addView(transportRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 24) })

        // 6. OFFICIAL 3-TAB DRAWER: TIẾP THEO | LỜI BÀI HÁT | ÂM THANH & EQ
        val tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiKit.cardBg(context, 14)
            setPadding(UiKit.dp(context, 4), UiKit.dp(context, 4), UiKit.dp(context, 4), UiKit.dp(context, 4))
        }
        tabUpNext = drawerTabBtn("TIẾP THEO", "Music Tab UpNext") { selectDrawerTab(0) }
        tabLyrics = drawerTabBtn("LỜI BÀI HÁT", "Music Tab Lyrics") { selectDrawerTab(1) }
        tabAudio = drawerTabBtn("ÂM THANH & EQ", "Music Tab AudioEQ") { selectDrawerTab(2) }
        tabBar.addView(tabUpNext, LinearLayout.LayoutParams(0, UiKit.dp(context, 38), 1f))
        tabBar.addView(tabLyrics, LinearLayout.LayoutParams(0, UiKit.dp(context, 38), 1f))
        tabBar.addView(tabAudio, LinearLayout.LayoutParams(0, UiKit.dp(context, 38), 1f))
        root.addView(tabBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 12) })

        drawerContent = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(drawerContent, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        scroll.addView(root)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        updateSongVideoToggle(audioOnly = false)
        selectDrawerTab(0)
    }

    private fun miniScrubChip(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 12, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 9), UiKit.dp(context, 4), UiKit.dp(context, 9), UiKit.dp(context, 4))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = UiKit.dp(context, 4)
                rightMargin = UiKit.dp(context, 4)
            }
        }
    }

    private fun transportIconBtn(resId: Int, iconDp: Int, desc: String, onClick: () -> Unit): ImageView {
        return ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(UiKit.COLOR_TEXT_PRIMARY)
            contentDescription = desc
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 26)
            val pad = UiKit.dp(context, (48 - iconDp) / 2)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
        }
    }

    private fun drawerTabBtn(label: String, desc: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 11f
            gravity = Gravity.CENTER
            contentDescription = desc
            setOnClickListener { onClick() }
        }
    }

    fun updateSongVideoToggle(audioOnly: Boolean) {
        if (audioOnly) {
            songModeBtn.background = UiKit.roundedBg(context, UiKit.COLOR_TEXT_PRIMARY, 16)
            songModeBtn.setTextColor(UiKit.COLOR_ON_ACCENT)
            songModeBtn.setTypeface(null, Typeface.BOLD)
            videoModeBtn.background = null
            videoModeBtn.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            videoModeBtn.setTypeface(null, Typeface.NORMAL)
        } else {
            videoModeBtn.background = UiKit.roundedBg(context, UiKit.COLOR_TEXT_PRIMARY, 16)
            videoModeBtn.setTextColor(UiKit.COLOR_BG_AMOLED)
            videoModeBtn.setTypeface(null, Typeface.BOLD)
            songModeBtn.background = null
            songModeBtn.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            songModeBtn.setTypeface(null, Typeface.NORMAL)
        }
    }

    fun updatePlayback(
        playing: Boolean,
        title: String,
        artist: String,
        positionMs: Long,
        durationMs: Long,
        videoId: String
    ) {
        currentTitle = title.ifBlank { "YT Clean Pro Music" }
        currentArtist = artist.ifBlank { "YouTube Music" }
        currentPositionMs = positionMs
        currentDurationMs = durationMs

        titleView.text = currentTitle
        artistView.text = currentArtist
        playPauseIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        durationText.text = formatTime(durationMs)

        if (!isDraggingSeek) {
            if (durationMs > 0) {
                elapsedText.text = formatTime(positionMs)
                val pct = ((positionMs * 1000L) / durationMs).toInt().coerceIn(0, 1000)
                seekBar.progress = pct
            } else {
                elapsedText.text = "00:00"
                seekBar.progress = 0
            }
        }

        if (videoId.isNotBlank() && videoId != currentVideoId) {
            currentVideoId = videoId
            syncedLines = emptyList()
            plainLyricsText = ""
            activeLyricIdx = -1
            loadAlbumArtwork(videoId)
            if (activeDrawerTab == 1) {
                fetchLyricsForCurrentTrack()
                renderDrawerContent()
            }
        } else if (activeDrawerTab == 1 && syncedLines.isNotEmpty()) {
            highlightActiveLyric(positionMs)
        }
    }

    fun bindData(queue: List<QueueItem>, ridePlaylists: List<RidePlaylist>, audioOnly: Boolean) {
        cachedQueue = queue
        cachedPlaylists = ridePlaylists
        updateSongVideoToggle(audioOnly)
        renderDrawerContent()
    }

    fun selectTab(idx: Int) = selectDrawerTab(idx.coerceIn(0, 2))

    private fun selectDrawerTab(idx: Int) {
        activeDrawerTab = idx
        val tabs = listOf(tabUpNext, tabLyrics, tabAudio)
        tabs.forEachIndexed { i, tv ->
            if (i == idx) {
                tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 10)
                tv.setTextColor(Color.WHITE)
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                tv.background = null
                tv.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                tv.setTypeface(null, Typeface.NORMAL)
            }
        }
        renderDrawerContent()
    }

    private fun renderDrawerContent() {
        drawerContent.removeAllViews()
        when (activeDrawerTab) {
            0 -> {
                if (cachedQueue.isNotEmpty()) {
                    drawerContent.addView(sectionLabel("HÀNG CHỜ CỦA BẠN"))
                    cachedQueue.forEach { item ->
                        drawerContent.addView(drawerRow(R.drawable.ic_play, item.title, item.url) {
                            onOpenTrackUrl(item.url)
                        })
                    }
                }
                drawerContent.addView(sectionLabel("PLAYLIST NHẠC NHANH"))
                cachedPlaylists.forEach { pl ->
                    drawerContent.addView(drawerRow(R.drawable.ic_music, pl.name, pl.url) {
                        onOpenTrackUrl(pl.url)
                    })
                }
            }
            1 -> {
                if (currentVideoId.isNotBlank() && lyricsVideoId != currentVideoId && !lyricsLoading) {
                    fetchLyricsForCurrentTrack()
                }
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = UiKit.cardBg(context, 16)
                    setPadding(UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16))
                }
                card.addView(TextView(context).apply {
                    text = currentTitle
                    textSize = 15f
                    setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                    setTypeface(null, Typeface.BOLD)
                })
                card.addView(TextView(context).apply {
                    text = "Nghệ sĩ / Kênh: $currentArtist"
                    textSize = 13f
                    setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                    setPadding(0, UiKit.dp(context, 4), 0, UiKit.dp(context, 12))
                })
                if (lyricsLoading) {
                    card.addView(TextView(context).apply {
                        text = "Đang tải lời bài hát đồng bộ..."
                        textSize = 13f
                        setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                        setPadding(0, UiKit.dp(context, 6), 0, UiKit.dp(context, 12))
                    })
                    lyricViews = emptyList()
                } else if (syncedLines.isNotEmpty()) {
                    val created = mutableListOf<TextView>()
                    syncedLines.forEach { line ->
                        val tv = TextView(context).apply {
                            text = line.text.ifBlank { "♪ ♪ ♪" }
                            textSize = 14f
                            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                            setPadding(0, UiKit.dp(context, 6), 0, UiKit.dp(context, 6))
                            setOnClickListener {
                                val sec = (line.timeMs / 1000L).toInt().coerceAtLeast(0)
                                onSeekToSec(sec)
                            }
                        }
                        created.add(tv)
                        card.addView(tv)
                    }
                    lyricViews = created
                    activeLyricIdx = -1
                    highlightActiveLyric(currentPositionMs)
                } else if (plainLyricsText.isNotBlank()) {
                    lyricViews = emptyList()
                    card.addView(TextView(context).apply {
                        text = plainLyricsText
                        textSize = 14f
                        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                        setLineSpacing(UiKit.dp(context, 4).toFloat(), 1f)
                        setPadding(0, UiKit.dp(context, 4), 0, UiKit.dp(context, 12))
                    })
                } else {
                    lyricViews = emptyList()
                    card.addView(TextView(context).apply {
                        text = "Chưa tìm thấy LRC đồng bộ cho bài này."
                        textSize = 13f
                        setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                        setPadding(0, UiKit.dp(context, 4), 0, UiKit.dp(context, 10))
                    })
                }
                card.addView(drawerRow(R.drawable.ic_lyrics, "Tìm kiếm Lời bài hát trên YouTube", "Mở kết quả lyrics đầy đủ nếu bài chưa có LRC") {
                    onOpenLyricsSearch("$currentTitle lyrics")
                })
                drawerContent.addView(card)
            }
            2 -> {
                drawerContent.addView(drawerRow(R.drawable.ic_equalizer, "Bộ lọc Equalizer & Chống Gió Xe Máy", "Đổi preset EQ 5 băng tần + BassBoost + Loudness") { onEqClick() })
                drawerContent.addView(drawerRow(R.drawable.ic_speed, "Tốc độ phát (0.5x – 3.0x)", "Chỉnh tốc độ nghe nhạc / Podcast / Sách nói") { onSpeedClick() })
                drawerContent.addView(drawerRow(R.drawable.ic_ear, "Bật/Tắt Nghe 1 Tai An Toàn (Mono L+R)", "Gộp kênh Stereo thành Mono khi đi xe máy") { onMonoToggle() })
                drawerContent.addView(drawerRow(R.drawable.ic_lock, "Khóa Túi / Chống Nước Mưa", "Khóa toàn bộ cảm ứng, nhạc vẫn phát nền") { onPocketLockClick() })
            }
        }
    }

    private fun sectionLabel(text: String): TextView {
        return TextView(context).apply {
            this.text = text
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, UiKit.dp(context, 6), 0, UiKit.dp(context, 8))
        }
    }

    private fun drawerRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 12), UiKit.dp(context, 10), UiKit.dp(context, 12), UiKit.dp(context, 10))
            setOnClickListener { onClick() }
        }
        row.addView(UiKit.iconView(context, iconRes, 20, UiKit.COLOR_ACCENT_GREEN))
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 12), 0, 0, 0)
        }
        col.addView(TextView(context).apply {
            text = title
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        col.addView(TextView(context).apply {
            text = subtitle
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 8) })
        return wrap
    }

    private fun loadAlbumArtwork(videoId: String) {
        artExecutor.execute {
            var bmp: Bitmap? = null
            for (variant in arrayOf("maxresdefault.jpg", "mqdefault.jpg")) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("https://i.ytimg.com/vi/$videoId/$variant").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3500
                        readTimeout = 3500
                    }
                    if (conn.responseCode == 200) {
                        bmp = BitmapFactory.decodeStream(conn.inputStream)
                        if (bmp != null) break
                    }
                } catch (_: Throwable) {
                } finally {
                    conn?.disconnect()
                }
            }
            mainHandler.post {
                if (bmp != null) {
                    artworkView.clearColorFilter()
                    artworkView.setPadding(0, 0, 0, 0)
                    artworkView.setImageBitmap(bmp)
                    // YouTube Music Premium dynamic ambient gradient sampled from album cover
                    val ambientTop = extractDarkAmbientColor(bmp)
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(ambientTop, Color.parseColor("#111111"), Color.BLACK)
                    )
                }
            }
        }
    }

    private fun extractDarkAmbientColor(bmp: Bitmap): Int {
        return try {
            val w = bmp.width
            val h = bmp.height
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var count = 0
            val stepX = (w / 8).coerceAtLeast(1)
            val stepY = (h / 8).coerceAtLeast(1)
            var y = stepY
            while (y < h) {
                var x = stepX
                while (x < w) {
                    val px = bmp.getPixel(x, y)
                    rSum += Color.red(px)
                    gSum += Color.green(px)
                    bSum += Color.blue(px)
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0) return Color.parseColor("#2A0B14")
            val r = ((rSum / count) * 0.35).toInt().coerceIn(18, 92)
            val g = ((gSum / count) * 0.35).toInt().coerceIn(10, 68)
            val b = ((bSum / count) * 0.35).toInt().coerceIn(14, 84)
            Color.rgb(r, g, b)
        } catch (_: Throwable) {
            Color.parseColor("#2A0B14")
        }
    }

    private fun highlightActiveLyric(posMs: Long) {
        if (syncedLines.isEmpty() || lyricViews.isEmpty()) return
        var idx = -1
        for (i in syncedLines.indices) {
            if (syncedLines[i].timeMs <= posMs + 300L) {
                idx = i
            } else {
                break
            }
        }
        if (idx == activeLyricIdx) return
        activeLyricIdx = idx
        lyricViews.forEachIndexed { i, tv ->
            if (i == idx) {
                tv.setTextColor(Color.WHITE)
                tv.setTypeface(null, Typeface.BOLD)
                tv.textSize = 16f
            } else {
                tv.setTextColor(UiKit.COLOR_TEXT_SECONDARY)
                tv.setTypeface(null, Typeface.NORMAL)
                tv.textSize = 14f
            }
        }
    }

    private fun cleanTrackNameForLyrics(raw: String): String {
        return raw
            .replace(Regex("\\([^)]*(Official|Video|Audio|MV|Lyric|4K|HD|Remaster|Remix)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[[^]]*(Official|Video|Audio|MV|Lyric|4K|HD)[^]]*]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*[|•]\\s*.*$"), "")
            .trim()
    }

    private fun parseLrcLines(lrc: String): List<LrcLine> {
        val out = mutableListOf<LrcLine>()
        val regex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]\\s*(.*)")
        for (rawLine in lrc.lines()) {
            val m = regex.find(rawLine) ?: continue
            val min = m.groupValues[1].toLongOrNull() ?: continue
            val sec = m.groupValues[2].toLongOrNull() ?: continue
            val fracStr = m.groupValues[3]
            val msPart = when (fracStr.length) {
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                3 -> fracStr.toLongOrNull() ?: 0L
                else -> 0L
            }
            val txt = m.groupValues[4].trim()
            if (txt.isNotEmpty()) {
                out.add(LrcLine(min * 60_000L + sec * 1000L + msPart, txt))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun fetchLyricsForCurrentTrack() {
        val vid = currentVideoId
        if (vid.isBlank()) return
        lyricsVideoId = vid
        lyricsLoading = true
        val trackClean = cleanTrackNameForLyrics(currentTitle)
        val artistClean = cleanTrackNameForLyrics(currentArtist)
        artExecutor.execute {
            var parsedSynced: List<LrcLine> = emptyList()
            var plainTxt = ""
            var conn: HttpURLConnection? = null
            try {
                val qTrack = URLEncoder.encode(trackClean, "UTF-8")
                val qArtist = URLEncoder.encode(artistClean, "UTF-8")
                val apiUrl = "https://lrclib.net/api/get?track_name=$qTrack&artist_name=$qArtist"
                conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "YTCleanPro/3.2.0")
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val s = json.optString("syncedLyrics", "")
                    if (s.isNotBlank()) parsedSynced = parseLrcLines(s)
                    plainTxt = json.optString("plainLyrics", "")
                }
            } catch (_: Throwable) {
            } finally {
                conn?.disconnect()
            }
            mainHandler.post {
                if (currentVideoId == vid) {
                    lyricsLoading = false
                    syncedLines = parsedSynced
                    plainLyricsText = plainTxt
                    if (activeDrawerTab == 1) renderDrawerContent()
                }
            }
        }
    }

    private fun formatTime(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSec = ms / 1000L
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format("%02d:%02d", m, s)
    }

    fun shutdown() {
        artExecutor.shutdownNow()
    }
}
