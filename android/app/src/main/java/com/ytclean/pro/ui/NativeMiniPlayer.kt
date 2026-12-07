package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R

/**
 * 58dp Native Mini-Player Bar shown above BottomNavBar when user browses Library or Settings.
 */
class NativeMiniPlayer(
    context: Context,
    private val onExpandVideo: () -> Unit,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit
) : LinearLayout(context) {

    private val titleView: TextView
    private val channelView: TextView
    private val playPauseIcon: ImageView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(UiKit.COLOR_SURFACE_CARD)
        setPadding(UiKit.dp(context, 12), UiKit.dp(context, 6), UiKit.dp(context, 8), UiKit.dp(context, 6))
        visibility = View.GONE

        val infoCol = LinearLayout(context).apply {
            orientation = VERTICAL
            contentDescription = "Mini Player Expand"
            setOnClickListener { onExpandVideo() }
        }
        titleView = TextView(context).apply {
            text = "YT Clean Pro"
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        channelView = TextView(context).apply {
            text = "Sẵn sàng phát nền"
            textSize = 11f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        infoCol.addView(titleView)
        infoCol.addView(channelView)
        addView(infoCol, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = UiKit.dp(context, 8)
        })

        addActionIcon(R.drawable.ic_prev, "Mini Prev", onPrev)
        playPauseIcon = addActionIcon(R.drawable.ic_play, "Mini Play Pause", onPlayPause)
        addActionIcon(R.drawable.ic_next, "Mini Next", onNext)
    }

    private fun addActionIcon(resId: Int, desc: String, onClick: () -> Unit): ImageView {
        val iv = ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(UiKit.COLOR_TEXT_PRIMARY)
            contentDescription = desc
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 20)
            val pad = UiKit.dp(context, 9)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
        }
        addView(iv, LayoutParams(UiKit.dp(context, 40), UiKit.dp(context, 40)).apply {
            leftMargin = UiKit.dp(context, 4)
        })
        return iv
    }

    fun update(title: String, channel: String, playing: Boolean) {
        titleView.text = title.ifBlank { "YT Clean Pro" }
        channelView.text = channel.ifBlank { "YouTube" }
        playPauseIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        playPauseIcon.setColorFilter(if (playing) UiKit.COLOR_ACCENT_GREEN else UiKit.COLOR_TEXT_PRIMARY)
    }
}
