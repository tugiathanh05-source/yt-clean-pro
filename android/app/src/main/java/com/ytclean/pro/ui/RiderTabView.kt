package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.data.RidePlaylist
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Native Motorbike Tab (Tab 3):
 * Oversized 76-88dp OLED buttons (zero emoji, 100% SVG icons), live clock/speed,
 * 4 large Rider utility tiles, and editable 1-Tap Quick Ride Playlists shelf.
 */
class RiderTabView(
    context: Context,
    private val onPrev: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onVoiceSearch: () -> Unit,
    private val onPocketCoolMode: () -> Unit,
    private val onPocketLock: () -> Unit,
    private val onToggleDimmer: () -> Unit,
    private val onAddPlaylist: () -> Unit,
    private val onDeletePlaylist: (Int) -> Unit,
    private val onPlaylistSelected: (String) -> Unit
) : ScrollView(context) {

    private val statusText: TextView
    private val titleText: TextView
    private val playIcon: ImageView
    private val playLabel: TextView
    private val playlistContainer: LinearLayout

    init {
        setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 14), UiKit.dp(context, 16), UiKit.dp(context, 24))
        }

        // Now Playing & Telemetry Card
        val heroCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardBg(context, 18)
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16))
        }

        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusRow.addView(UiKit.iconView(context, R.drawable.ic_motorbike, 18, UiKit.COLOR_ACCENT_GREEN))
        statusText = TextView(context).apply {
            text = "CHẾ ĐỘ XE MÁY · ${currentClock()}"
            textSize = 12f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 8), 0, 0, 0)
        }
        statusRow.addView(statusText)
        heroCard.addView(statusRow)

        titleText = TextView(context).apply {
            text = "YT Clean Pro — Sẵn sàng chạy xe"
            textSize = 20f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 2
            setPadding(0, UiKit.dp(context, 10), 0, UiKit.dp(context, 4))
        }
        heroCard.addView(titleText)
        root.addView(heroCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 14) })

        // Giant 84dp Play/Pause Primary Button
        val playBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Rider Play Pause"
            background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 20)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onPlayPause()
            }
        }
        playIcon = UiKit.iconView(context, R.drawable.ic_play, 34, UiKit.COLOR_ON_ACCENT)
        playLabel = TextView(context).apply {
            text = "PHÁT / TẠM DỪNG"
            textSize = 20f
            setTextColor(UiKit.COLOR_ON_ACCENT)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 12), 0, 0, 0)
        }
        playBtn.addView(playIcon)
        playBtn.addView(playLabel)
        root.addView(playBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(context, 84)
        ).apply { bottomMargin = UiKit.dp(context, 12) })

        // Giant 76dp Prev / Next Row
        val navRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val prevBtn = buildBigButton(R.drawable.ic_prev, "LÙI BÀI", UiKit.COLOR_SURFACE_CARD, "Rider Prev", onPrev)
        val nextBtn = buildBigButton(R.drawable.ic_next, "QUA BÀI", UiKit.COLOR_SURFACE_CARD, "Rider Next", onNext)
        navRow.addView(prevBtn, LinearLayout.LayoutParams(0, UiKit.dp(context, 76), 1f).apply { rightMargin = UiKit.dp(context, 6) })
        navRow.addView(nextBtn, LinearLayout.LayoutParams(0, UiKit.dp(context, 76), 1f).apply { leftMargin = UiKit.dp(context, 6) })
        root.addView(navRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 14) })

        // 2x2 Utility Grid (Voice, Pocket Cool Mode, Pocket Lock, Night Dimmer)
        val utilRow1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        utilRow1.addView(
            buildUtilTile(R.drawable.ic_mic, "Tìm Giọng Nói", UiKit.COLOR_ACCENT_INDIGO, "Rider Voice Search", onVoiceSearch),
            LinearLayout.LayoutParams(0, UiKit.dp(context, 64), 1f).apply { rightMargin = UiKit.dp(context, 6) }
        )
        utilRow1.addView(
            buildUtilTile(R.drawable.ic_bolt, "Bỏ Túi Mát Máy", UiKit.COLOR_SURFACE_CARD, "Rider Pocket Cool", onPocketCoolMode),
            LinearLayout.LayoutParams(0, UiKit.dp(context, 64), 1f).apply { leftMargin = UiKit.dp(context, 6) }
        )
        root.addView(utilRow1, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })

        val utilRow2 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        utilRow2.addView(
            buildUtilTile(R.drawable.ic_lock, "Khóa Túi / Mưa", UiKit.COLOR_SURFACE_CARD, "Rider Pocket Lock", onPocketLock),
            LinearLayout.LayoutParams(0, UiKit.dp(context, 64), 1f).apply { rightMargin = UiKit.dp(context, 6) }
        )
        utilRow2.addView(
            buildUtilTile(R.drawable.ic_moon, "Giảm Chói Đêm", UiKit.COLOR_SURFACE_CARD, "Rider Night Dimmer", onToggleDimmer),
            LinearLayout.LayoutParams(0, UiKit.dp(context, 64), 1f).apply { leftMargin = UiKit.dp(context, 6) }
        )
        root.addView(utilRow2, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 18) })

        // Quick Ride Playlists Header + Add Button
        val shelfHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val shelfTitle = TextView(context).apply {
            text = "PLAYLIST ĐI ĐƯỜNG (1 CHẠM)"
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val addBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = "Add Ride Playlist"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_ACCENT_GREEN, 1)
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 6), UiKit.dp(context, 12), UiKit.dp(context, 6))
            setOnClickListener { onAddPlaylist() }
        }
        addBtn.addView(UiKit.iconView(context, R.drawable.ic_add, 16, UiKit.COLOR_ACCENT_GREEN))
        addBtn.addView(TextView(context).apply {
            text = "Thêm"
            textSize = 12f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 4), 0, 0, 0)
        })
        shelfHeaderRow.addView(shelfTitle)
        shelfHeaderRow.addView(addBtn)
        root.addView(shelfHeaderRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })

        playlistContainer = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(playlistContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        addView(root)
    }

    private fun buildBigButton(iconRes: Int, label: String, bgColor: Int, desc: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            contentDescription = desc
            background = UiKit.roundedBg(context, bgColor, 18, UiKit.COLOR_BORDER, 1)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
            addView(UiKit.iconView(context, iconRes, 26, UiKit.COLOR_TEXT_PRIMARY))
            addView(TextView(context).apply {
                text = label
                textSize = 16f
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 8), 0, 0, 0)
            })
        }
    }

    private fun buildUtilTile(iconRes: Int, label: String, bgColor: Int, desc: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = desc
            background = UiKit.roundedBg(context, bgColor, 16, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 14), 0, UiKit.dp(context, 12), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
            addView(UiKit.iconView(context, iconRes, 22, UiKit.COLOR_ACCENT_GREEN))
            addView(TextView(context).apply {
                text = label
                textSize = 14f
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 10), 0, 0, 0)
            })
        }
    }

    fun updateNowPlaying(title: String, playing: Boolean, speedKmh: Int = 0) {
        titleText.text = title.ifBlank { "YT Clean Pro" }
        playIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        playLabel.text = if (playing) "TẠM DỪNG" else "TIẾP TỤC PHÁT"
        val speedPart = if (speedKmh > 0) " · $speedKmh km/h" else ""
        statusText.text = "CHẾ ĐỘ XE MÁY · ${currentClock()}$speedPart"
    }

    fun bindPlaylists(playlists: List<RidePlaylist>) {
        playlistContainer.removeAllViews()
        for ((idx, p) in playlists.withIndex()) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
                setPadding(UiKit.dp(context, 14), UiKit.dp(context, 10), UiKit.dp(context, 8), UiKit.dp(context, 10))
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onPlaylistSelected(p.url)
                }
            }
            row.addView(UiKit.iconView(context, R.drawable.ic_play, 20, UiKit.COLOR_ACCENT_GREEN))
            row.addView(TextView(context).apply {
                text = p.name
                textSize = 15f
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 12), 0, UiKit.dp(context, 8), 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val delBtn = ImageView(context).apply {
                setImageResource(R.drawable.ic_delete)
                setColorFilter(UiKit.COLOR_TEXT_SECONDARY)
                contentDescription = "Delete Ride Playlist"
                val pad = UiKit.dp(context, 8)
                setPadding(pad, pad, pad, pad)
                setOnClickListener { onDeletePlaylist(idx) }
            }
            row.addView(delBtn, LinearLayout.LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)))

            playlistContainer.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 10) })
        }
    }

    private fun currentClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
