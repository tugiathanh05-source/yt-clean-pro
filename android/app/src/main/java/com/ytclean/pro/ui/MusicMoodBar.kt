package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R

/**
 * Official YouTube Music-style Mood & Genre Filter Ribbon shown on the YT Music tab,
 * plus a 1-tap "Trình phát" button to open the Full-Screen Native Music Player.
 */
class MusicMoodBar(
    context: Context,
    private val onOpenFullPlayer: () -> Unit,
    private val onMoodSelected: (label: String, targetUrl: String) -> Unit
) : HorizontalScrollView(context) {

    private data class MoodItem(val label: String, val url: String)

    private val moods = listOf(
        MoodItem("Tất cả", "https://music.youtube.com/"),
        MoodItem("Đi đường", "https://music.youtube.com/search?q=nhac+chill+di+duong+khong+loi"),
        MoodItem("Thư giãn", "https://music.youtube.com/search?q=nhac+thu+gian+acoustic+chill"),
        MoodItem("Năng lượng", "https://music.youtube.com/search?q=nhac+remix+soi+dong+tinh+ngu"),
        MoodItem("Tập trung", "https://music.youtube.com/search?q=lofi+hip+hop+beats+study+focus"),
        MoodItem("Bolero", "https://music.youtube.com/search?q=nhac+bolero+tru+tinh+hay+nhat"),
        MoodItem("V-Pop Hot", "https://music.youtube.com/search?q=vpop+top+hits+moi+nhat"),
        MoodItem("Podcast", "https://music.youtube.com/search?q=podcast+tieng+viet+hay")
    )

    private val moodViews = mutableListOf<TextView>()

    init {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
        setPadding(UiKit.dp(context, 8), UiKit.dp(context, 4), UiKit.dp(context, 8), UiKit.dp(context, 6))

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Featured 1-tap button to open Full-Screen Native Music Player
        val playerPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = "Open Full Music Player"
            background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 18)
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 6), UiKit.dp(context, 12), UiKit.dp(context, 6))
            setOnClickListener { onOpenFullPlayer() }
        }
        playerPill.addView(UiKit.iconView(context, R.drawable.ic_music, 15, UiKit.COLOR_ON_ACCENT))
        playerPill.addView(TextView(context).apply {
            text = "Trình phát"
            textSize = 12f
            setTextColor(UiKit.COLOR_ON_ACCENT)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 5), 0, 0, 0)
        })
        row.addView(playerPill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, UiKit.dp(context, 34)
        ).apply { rightMargin = UiKit.dp(context, 8) })

        // Official YT Music Mood Chips
        moods.forEachIndexed { idx, item ->
            val tv = TextView(context).apply {
                text = item.label
                textSize = 12f
                gravity = Gravity.CENTER
                contentDescription = "Music Mood ${item.label}"
                setPadding(UiKit.dp(context, 13), UiKit.dp(context, 6), UiKit.dp(context, 13), UiKit.dp(context, 6))
                setOnClickListener {
                    highlightIndex(idx)
                    onMoodSelected(item.label, item.url)
                }
            }
            moodViews.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, UiKit.dp(context, 34)
            ).apply { rightMargin = UiKit.dp(context, 7) })
        }

        highlightIndex(0)
        addView(row)
    }

    private fun highlightIndex(activeIdx: Int) {
        moodViews.forEachIndexed { idx, tv ->
            if (idx == activeIdx) {
                tv.background = UiKit.roundedBg(context, UiKit.COLOR_TEXT_PRIMARY, 18)
                tv.setTextColor(UiKit.COLOR_BG_AMOLED)
                tv.setTypeface(null, Typeface.BOLD)
            } else {
                tv.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 18, UiKit.COLOR_BORDER, 1)
                tv.setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                tv.setTypeface(null, Typeface.NORMAL)
            }
        }
    }
}
