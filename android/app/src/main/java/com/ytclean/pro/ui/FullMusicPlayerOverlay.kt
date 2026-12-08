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
import android.view.Gravity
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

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
    private val onPocketLockClick: () -> Unit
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
    private var currentDurationMs = 0L
    private var isDraggingSeek = false
    private var shuffleEnabled = false
    private var loopOneEnabled = false
    private var activeDrawerTab = 0 // 0=UpNext, 1=Lyrics, 2=AudioEQ

    private var cachedQueue: List<QueueItem> = emptyList()
    private var cachedPlaylists: List<RidePlaylist> = emptyList()

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#18182C"), Color.parseColor("#0A0A14"), Color.BLACK)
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

        val timeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        elapsedText = TextView(context).apply {
            text = "00:00"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        durationText = TextView(context).apply {
            text = "00:00"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            gravity = Gravity.END
        }
        timeRow.addView(elapsedText)
        timeRow.addView(durationText)
        root.addView(timeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 18) })

        // 5. OFFICIAL 5-BUTTON TRANSPORT CONTROLS
        val transportRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        shuffleIcon = transportIconBtn(R.drawable.ic_shuffle, 22, "Music Shuffle") {
            shuffleEnabled = !shuffleEnabled
            shuffleIcon.setColorFilter(if (shuffleEnabled) UiKit.COLOR_ACCENT_GREEN else UiKit.COLOR_TEXT_SECONDARY)
        }
        val prevBtn = transportIconBtn(R.drawable.ic_prev, 30, "Music Prev") { onPrev() }

        val playWrap = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            contentDescription = "Music Play Pause"
            background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 34)
            setOnClickListener { onPlayPause() }
        }
        playPauseIcon = UiKit.iconView(context, R.drawable.ic_play, 34, UiKit.COLOR_ON_ACCENT)
        playWrap.addView(playPauseIcon)

        val nextBtn = transportIconBtn(R.drawable.ic_next, 30, "Music Next") { onNext() }

        repeatIcon = transportIconBtn(R.drawable.ic_repeat, 22, "Music Repeat One") {
            loopOneEnabled = !loopOneEnabled
            repeatIcon.setColorFilter(if (loopOneEnabled) UiKit.COLOR_ACCENT_GREEN else UiKit.COLOR_TEXT_SECONDARY)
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
            songModeBtn.background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 16)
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
        currentDurationMs = durationMs

        titleView.text = currentTitle
        artistView.text = currentArtist
        playPauseIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        durationText.text = formatTime(durationMs)

        if (!isDraggingSeek && durationMs > 0) {
            elapsedText.text = formatTime(positionMs)
            val pct = ((positionMs * 1000L) / durationMs).toInt().coerceIn(0, 1000)
            seekBar.progress = pct
        }

        if (videoId.isNotBlank() && videoId != currentVideoId) {
            currentVideoId = videoId
            loadAlbumArtwork(videoId)
            if (activeDrawerTab == 1) renderDrawerContent()
        }
    }

    fun bindData(queue: List<QueueItem>, ridePlaylists: List<RidePlaylist>, audioOnly: Boolean) {
        cachedQueue = queue
        cachedPlaylists = ridePlaylists
        updateSongVideoToggle(audioOnly)
        renderDrawerContent()
    }

    private fun selectDrawerTab(idx: Int) {
        activeDrawerTab = idx
        val tabs = listOf(tabUpNext, tabLyrics, tabAudio)
        tabs.forEachIndexed { i, tv ->
            if (i == idx) {
                tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 10)
                tv.setTextColor(UiKit.COLOR_ACCENT_GREEN)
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
                    setPadding(0, UiKit.dp(context, 4), 0, UiKit.dp(context, 14))
                })
                card.addView(drawerRow(R.drawable.ic_lyrics, "Mở Lời bài hát (Lyrics) ngay", "Tìm kiếm lời đầy đủ cho bài đang phát") {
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
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://i.ytimg.com/vi/$videoId/hqdefault.jpg").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                if (conn.responseCode == 200) {
                    bmp = BitmapFactory.decodeStream(conn.inputStream)
                }
            } catch (_: Throwable) {
            } finally {
                conn?.disconnect()
            }
            mainHandler.post {
                if (bmp != null) {
                    artworkView.clearColorFilter()
                    artworkView.setPadding(0, 0, 0, 0)
                    artworkView.setImageBitmap(bmp)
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
