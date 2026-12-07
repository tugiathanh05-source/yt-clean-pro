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
 * Displays saved Timestamp Bookmarks and Local Play Queue as OLED Material cards.
 */
class LibraryTabView(
    context: Context,
    private val onOpenBookmark: (VideoBookmark) -> Unit,
    private val onDeleteBookmark: (Int) -> Unit,
    private val onOpenQueueItem: (QueueItem) -> Unit,
    private val onDeleteQueueItem: (Int) -> Unit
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

        root.addView(sectionHeader(R.drawable.ic_bookmark, "BOOKMARK MỐC THỜI GIAN"))
        bookmarkList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(bookmarkList, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(context, 20) })

        root.addView(sectionHeader(R.drawable.ic_queue, "HÀNG CHỜ CỤC BỘ (LOCAL QUEUE)"))
        queueList = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(queueList, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        addView(root)
    }

    private fun sectionHeader(iconRes: Int, title: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiKit.dp(context, 4), 0, UiKit.dp(context, 10))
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
            queue.forEachIndexed { idx, q ->
                queueList.addView(
                    itemCard("${idx + 1}. ${q.title}", q.url, { onOpenQueueItem(q) }, { onDeleteQueueItem(idx) })
                )
            }
        }
    }

    private fun emptyCard(msg: String): TextView {
        return TextView(context).apply {
            text = msg
            textSize = 13f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            background = UiKit.cardBg(context, 14)
            setPadding(UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16), UiKit.dp(context, 16))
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
