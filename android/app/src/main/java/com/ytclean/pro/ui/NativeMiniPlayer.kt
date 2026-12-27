package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * 58dp YouTube Premium Native Mini-Player Bar with album artwork thumbnail & live crimson progress hairline.
 */
class NativeMiniPlayer(
    context: Context,
    private val onExpandVideo: () -> Unit,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit
) : LinearLayout(context) {

    private val thumbView: ImageView
    private val titleView: TextView
    private val channelView: TextView
    private val playPauseIcon: ImageView
    private val progressTrack: FrameLayout
    private val progressFill: View
    private var lastLoadedVid: String = ""
    private val thumbExec = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        orientation = VERTICAL
        setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
        visibility = View.GONE

        progressTrack = FrameLayout(context).apply {
            setBackgroundColor(UiKit.COLOR_SURFACE_MUTED)
        }
        progressFill = View(context).apply {
            setBackgroundColor(UiKit.COLOR_ACCENT_RED)
        }
        progressTrack.addView(progressFill, FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT))
        addView(progressTrack, LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 2)))

        val bodyRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 6), UiKit.dp(context, 8), UiKit.dp(context, 6))
        }

        val thumbWrap = FrameLayout(context).apply {
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 8)
            clipToOutline = true
            setOnClickListener { onExpandVideo() }
        }
        thumbView = ImageView(context).apply {
            setImageResource(R.drawable.ic_music)
            scaleType = ImageView.ScaleType.CENTER_CROP
            setColorFilter(UiKit.COLOR_ACCENT_RED)
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 10), UiKit.dp(context, 10), UiKit.dp(context, 10))
        }
        thumbWrap.addView(thumbView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        bodyRow.addView(thumbWrap, LayoutParams(UiKit.dp(context, 42), UiKit.dp(context, 42)).apply {
            rightMargin = UiKit.dp(context, 10)
        })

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
        bodyRow.addView(infoCol, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            rightMargin = UiKit.dp(context, 8)
        })

        addActionIcon(bodyRow, R.drawable.ic_prev, "Mini Prev", onPrev)
        playPauseIcon = addActionIcon(bodyRow, R.drawable.ic_play, "Mini Play Pause", onPlayPause)
        addActionIcon(bodyRow, R.drawable.ic_next, "Mini Next", onNext)

        addView(bodyRow, LayoutParams(LayoutParams.MATCH_PARENT, UiKit.dp(context, 56)))
    }

    private fun addActionIcon(parent: LinearLayout, resId: Int, desc: String, onClick: () -> Unit): ImageView {
        val iv = ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(UiKit.COLOR_TEXT_PRIMARY)
            contentDescription = desc
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 20)
            val pad = UiKit.dp(context, 9)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onClick() }
        }
        parent.addView(iv, LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)).apply {
            leftMargin = UiKit.dp(context, 4)
        })
        return iv
    }

    fun update(
        title: String,
        channel: String,
        playing: Boolean,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        videoId: String = ""
    ) {
        titleView.text = title.ifBlank { "YT Clean Pro" }
        channelView.text = channel.ifBlank { "YouTube" }
        playPauseIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        playPauseIcon.setColorFilter(if (playing) ColorStateHelper.white() else UiKit.COLOR_TEXT_PRIMARY)

        if (videoId.isNotBlank() && videoId != lastLoadedVid) {
            lastLoadedVid = videoId
            thumbExec.execute {
                var bmp: Bitmap? = null
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("https://i.ytimg.com/vi/$videoId/mqdefault.jpg").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3500
                        readTimeout = 3500
                    }
                    if (conn.responseCode == 200) {
                        bmp = BitmapFactory.decodeStream(conn.inputStream)
                    }
                } catch (_: Throwable) {
                } finally {
                    conn?.disconnect()
                }
                mainHandler.post {
                    if (bmp != null && lastLoadedVid == videoId) {
                        thumbView.clearColorFilter()
                        thumbView.setPadding(0, 0, 0, 0)
                        thumbView.setImageBitmap(bmp)
                    }
                }
            }
        }

        val totalWidth = progressTrack.width
        if (totalWidth > 0 && durationMs > 0L) {
            val ratio = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val lp = progressFill.layoutParams
            lp.width = (totalWidth * ratio).toInt()
            progressFill.layoutParams = lp
        }
    }

    fun shutdown() {
        thumbExec.shutdownNow()
    }

    private object ColorStateHelper {
        fun white(): Int = android.graphics.Color.WHITE
    }
}
