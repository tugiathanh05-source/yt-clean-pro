package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.data.QueueItem
import com.ytclean.pro.data.VideoBookmark

/**
 * Dedicated Native Library Tab (Tab 4):
 * 1. Official YouTube 6-Tile Personal Hub (Subscriptions, History, Watch Later, Liked, Trending, Playlists)
 * 2. Saved Timestamp Bookmarks
 * 3. Local Play Queue
 */
class LibraryTabView(
    context: Context,
    private val onOpenYouTubeFeed: (String) -> Unit,
    private val onOpenBookmark: (VideoBookmark) -> Unit,
    private val onDeleteBookmark: (Int) -> Unit,
    private val onOpenQueueItem: (QueueItem) -> Unit,
    private val onDeleteQueueItem: (Int) -> Unit,
    private val onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    private val onClearQueue: () -> Unit = {}
) : ScrollView(context) {

    private val bookmarkList: LinearLayout
    private val queueList: LinearLayout

    init {
        setBackgroundColor(UiKit.COLOR_BG_AMOLED)
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 14), UiKit.dp(context, 16), UiKit.dp(context, 24))
        }

        // 1. Official YouTube 6-Tile Quick Hub (3 rows x 2 columns)
        root.addView(sectionHeader(R.drawable.ic_home, "YOUTUBE CỦA BẠN (TRUY CẬP 1 CHẠM)"))
        root.addView(hubRow(
            R.drawable.ic_account, "Kênh đăng ký", "https://m.youtube.com/feed/subscriptions",
            R.drawable.ic_timer, "Lịch sử xem", "https://m.youtube.com/feed/history"
        ))
        root.addView(hubRow(
            R.drawable.ic_bookmark, "Xem sau", "https://m.youtube.com/playlist?list=WL",
            R.drawable.ic_heart, "Video đã thích", "https://m.youtube.com/playlist?list=LL"
        ))
        root.addView(hubRow(
            R.drawable.ic_bolt, "Thịnh hành", "https://m.youtube.com/feed/trending",
            R.drawable.ic_library, "Playlist YouTube", "https://m.youtube.com/feed/library"
        ))

        // 2. Local Bookmarks
        root.addView(sectionHeader(R.drawable.ic_bookmark, "BOOKMARK MỐC THỜI GIAN"))
        bookmarkList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(bookmarkList, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 18) })

        // 3. Local Play Queue
        root.addView(sectionHeader(R.drawable.ic_queue, "HÀNG CHỜ CỤC BỘ (LOCAL QUEUE)"))
        queueList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(queueList, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        addView(root)
    }

    private fun hubRow(
        icon1: Int, label1: String, url1: String,
        icon2: Int, label2: String, url2: String
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(context, 10) }
        }
        row.addView(hubTile(icon1, label1, url1), LinearLayout.LayoutParams(0, UiKit.dp(context, 54), 1f).apply {
            rightMargin = UiKit.dp(context, 5)
        })
        row.addView(hubTile(icon2, label2, url2), LinearLayout.LayoutParams(0, UiKit.dp(context, 54), 1f).apply {
            leftMargin = UiKit.dp(context, 5)
        })
        return row
    }

    private fun hubTile(iconRes: Int, label: String, url: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = "YT Hub $label"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 14), 0, UiKit.dp(context, 10), 0)
            setOnClickListener { onOpenYouTubeFeed(url) }
            addView(UiKit.iconView(context, iconRes, 20, UiKit.COLOR_ACCENT_GREEN))
            addView(TextView(context).apply {
                text = label
                textSize = 13f
                setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                setTypeface(null, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(UiKit.dp(context, 10), 0, 0, 0)
            })
        }
    }

    private fun sectionHeader(iconRes: Int, title: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiKit.dp(context, 6), 0, UiKit.dp(context, 10))
            addView(UiKit.iconView(context, iconRes, 18, UiKit.COLOR_ACCENT_GREEN))
            addView(TextView(context).apply {
                text = title
                textSize = 12f
                setTextColor(UiKit.COLOR_ACCENT_GREEN)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 8), 0, 0, 0)
            })
        }
    }

    fun refresh(bookmarks: List<VideoBookmark>, queue: List<QueueItem>) {
        bookmarkList.removeAllViews()
        if (bookmarks.isEmpty()) {
            bookmarkList.addView(emptyCard("Chưa có Bookmark nào. Bấm nút \"Lưu mốc\" khi xem video để lưu đúng giây đang xem."))
        } else {
            bookmarks.forEachIndexed { idx, b ->
                val timeStr = "${b.timestampSec / 60}:${String.format("%02d", b.timestampSec % 60)}"
                bookmarkList.addView(
                    itemCard(b.title, "Mốc thời gian: $timeStr", { onOpenBookmark(b) }, { onDeleteBookmark(idx) })
                )
            }
        }

        queueList.removeAllViews()
        if (queue.isEmpty()) {
            queueList.addView(emptyCard("Hàng chờ cục bộ đang trống. Bấm \"+ Hàng chờ\" để thêm video phát sau."))
        } else {
            val clearBtn = TextView(context).apply {
                text = "Xóa toàn bộ hàng chờ (${queue.size} bài)"
                textSize = 12f
                setTextColor(UiKit.COLOR_ACCENT_RED_SOFT)
                setTypeface(null, Typeface.BOLD)
                setPadding(UiKit.dp(context, 4), 0, 0, UiKit.dp(context, 8))
                setOnClickListener { onClearQueue() }
            }
            queueList.addView(clearBtn)
            queue.forEachIndexed { idx, q ->
                queueList.addView(
                    queueItemCard(idx, queue.size, q)
                )
            }
        }
    }

    private fun queueItemCard(idx: Int, total: Int, q: QueueItem): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 12), UiKit.dp(context, 8), UiKit.dp(context, 12))
            setOnClickListener { onOpenQueueItem(q) }
        }
        val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(context).apply {
            text = "${idx + 1}. ${q.title}"
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textCol.addView(TextView(context).apply {
            text = q.url
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 3), 0, 0)
        })
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        if (idx > 0) {
            row.addView(miniTextBtn("↑") { onMoveQueueItem(idx, -1) })
        }
        if (idx < total - 1) {
            row.addView(miniTextBtn("↓") { onMoveQueueItem(idx, 1) })
        }
        val delBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_delete)
            setColorFilter(UiKit.COLOR_TEXT_SECONDARY)
            contentDescription = "Delete Queue Item"
            val pad = UiKit.dp(context, 8)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onDeleteQueueItem(idx) }
        }
        row.addView(delBtn, LinearLayout.LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)))

        val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })
        return wrap
    }

    private fun miniTextBtn(symbol: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = symbol
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_MUTED, 10)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(UiKit.dp(context, 32), UiKit.dp(context, 32)).apply {
                rightMargin = UiKit.dp(context, 4)
            }
        }
    }

    private fun emptyCard(msg: String): TextView {
        return TextView(context).apply {
            text = msg
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            background = UiKit.cardBg(context, 14)
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 14), UiKit.dp(context, 16), UiKit.dp(context, 14))
        }
    }

    private fun itemCard(title: String, subtitle: String, onOpen: () -> Unit, onDelete: () -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 14, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 14), UiKit.dp(context, 12), UiKit.dp(context, 8), UiKit.dp(context, 12))
            setOnClickListener { onOpen() }
        }
        val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        textCol.addView(TextView(context).apply {
            text = title
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textCol.addView(TextView(context).apply {
            text = subtitle
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, UiKit.dp(context, 3), 0, 0)
        })
        row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val delBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_delete)
            setColorFilter(UiKit.COLOR_TEXT_SECONDARY)
            contentDescription = "Delete Item"
            val pad = UiKit.dp(context, 8)
            setPadding(pad, pad, pad, pad)
            setOnClickListener { onDelete() }
        }
        row.addView(delBtn, LinearLayout.LayoutParams(UiKit.dp(context, 38), UiKit.dp(context, 38)))

        val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 10) })
        return wrap
    }
}
