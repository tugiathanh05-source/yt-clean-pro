package com.ytclean.pro.rider

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ytclean.pro.data.RidePlaylist
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Oversized AMOLED Rider HUD Mode:
 * - Giant blind-tap controls: Prev/Rew, Play/Pause, Next/Fwd, Voice Search
 * - Quick 1-Tap Ride Playlists shelf
 * - Instant Pocket/Rain Lock & Night Dimmer buttons
 */
class RiderHudOverlay(
    context: Context,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onVoiceSearch: () -> Unit,
    private val onPocketLock: () -> Unit,
    private val onToggleDimmer: () -> Unit,
    private val onPlaylistSelected: (String) -> Unit,
    private val onExitHud: () -> Unit
) : FrameLayout(context) {

    private val titleView: TextView
    private val statusView: TextView
    private val playPauseBtn: Button
    private val playlistContainer: LinearLayout

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = true
        isFocusable = true
        visibility = GONE

        val scroll = ScrollView(context).apply {
            isFillViewport = true
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 40, 32, 40)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // Top Header Bar
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        statusView = TextView(context).apply {
            text = "🏍️ RIDER HUD · ${currentClock()}"
            textSize = 15f
            setTextColor(Color.parseColor("#10B981"))
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val exitBtn = Button(context).apply {
            text = "✕ Thoát HUD"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            setOnClickListener {
                visibility = GONE
                onExitHud()
            }
        }
        topBar.addView(statusView)
        topBar.addView(exitBtn)
        root.addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Large Track Title
        titleView = TextView(context).apply {
            text = "YT Clean Pro — Sẵn sàng chạy xe"
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(8, 28, 8, 28)
        }
        root.addView(titleView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Giant Play / Pause Center Button
        playPauseBtn = Button(context).apply {
            text = "⏯  PHÁT / TẠM DỪNG"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.parseColor("#10B981"))
            setPadding(24, 64, 24, 64)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onPlayPause()
            }
        }
        val playLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = 20
        }
        root.addView(playPauseBtn, playLp)

        // Giant Prev / Next Row
        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val prevBtn = Button(context).apply {
            text = "⏮  LÙI BÀI"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(16, 52, 16, 52)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onPrev()
            }
        }
        val nextBtn = Button(context).apply {
            text = "QUA BÀI  ⏭"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(16, 52, 16, 52)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onNext()
            }
        }
        navRow.addView(prevBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 12 })
        navRow.addView(nextBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 12 })
        root.addView(navRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 20 })

        // Voice Search + Pocket Lock + Night Dimmer Row
        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val voiceBtn = Button(context).apply {
            text = "🎤 GIỌNG NÓI"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2563EB"))
            setPadding(8, 36, 8, 36)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onVoiceSearch()
            }
        }
        val lockBtn = Button(context).apply {
            text = "🔒 KHÓA TÚI"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#B45309"))
            setPadding(8, 36, 8, 36)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onPocketLock()
            }
        }
        val dimBtn = Button(context).apply {
            text = "🌙 CHỐNG CHÓI"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#334155"))
            setPadding(8, 36, 8, 36)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onToggleDimmer()
            }
        }
        actionRow.addView(voiceBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 8 })
        actionRow.addView(lockBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 4; rightMargin = 4 })
        actionRow.addView(dimBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 8 })
        root.addView(actionRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 24 })

        // Quick 1-Tap Ride Playlists Shelf
        val shelfHeader = TextView(context).apply {
            text = "PLAYLIST ĐI ĐƯỜNG (1 CHẠM)"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 8, 0, 12)
        }
        root.addView(shelfHeader, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        playlistContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(playlistContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        scroll.addView(root)
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun updateNowPlaying(title: String, playing: Boolean, speedKmh: Int = 0) {
        titleView.text = title.ifBlank { "YT Clean Pro" }
        playPauseBtn.text = if (playing) "⏸  TẠM DỪNG" else "▶  TIẾP TỤC PHÁT"
        val speedPart = if (speedKmh > 0) " · $speedKmh km/h" else ""
        statusView.text = "🏍️ RIDER HUD · ${currentClock()}$speedPart"
    }

    fun bindPlaylists(playlists: List<RidePlaylist>) {
        playlistContainer.removeAllViews()
        for (p in playlists) {
            val btn = Button(context).apply {
                text = "▶  ${p.name}"
                textSize = 15f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#0F172A"))
                setPadding(28, 28, 28, 28)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onPlaylistSelected(p.url)
                }
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 12
            }
            playlistContainer.addView(btn, lp)
        }
    }

    private fun currentClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
