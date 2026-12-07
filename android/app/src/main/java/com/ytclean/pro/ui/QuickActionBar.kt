package com.ytclean.pro.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R

data class QuickChipState(
    val speedLabel: String,
    val audioOnly: Boolean,
    val monoMix: Boolean,
    val eqActive: Boolean,
    val eqLabel: String
)

/**
 * 44dp Horizontal 1-Tap Quick Action Chip Ribbon directly below Top Bar.
 * Uses crisp 18dp SVG vector icons + active Play Green highlight.
 */
class QuickActionBar(
    context: Context,
    private val onSpeed: () -> Unit,
    private val onABLoop: () -> Unit,
    private val onAudioOnly: () -> Unit,
    private val onEq: () -> Unit,
    private val onMono: () -> Unit,
    private val onPip: () -> Unit,
    private val onBookmark: () -> Unit,
    private val onQueue: () -> Unit,
    private val onSnapshot: () -> Unit,
    private val onPocketLock: () -> Unit
) : HorizontalScrollView(context) {

    private data class ChipHolder(
        val container: LinearLayout,
        val icon: ImageView,
        val label: TextView
    )

    private val row: LinearLayout
    private val speedChip: ChipHolder
    private val audioChip: ChipHolder
    private val eqChip: ChipHolder
    private val monoChip: ChipHolder

    init {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(UiKit.COLOR_SURFACE_BAR)
        setPadding(UiKit.dp(context, 8), UiKit.dp(context, 4), UiKit.dp(context, 8), UiKit.dp(context, 6))

        row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        speedChip = addChip(R.drawable.ic_speed, "1.0x", "Quick Speed", onSpeed)
        addChip(R.drawable.ic_repeat, "Lặp A-B", "Quick AB Loop", onABLoop)
        audioChip = addChip(R.drawable.ic_headphones, "Chỉ Audio", "Quick Audio Only", onAudioOnly)
        eqChip = addChip(R.drawable.ic_equalizer, "EQ", "Quick Equalizer", onEq)
        monoChip = addChip(R.drawable.ic_ear, "Mono 1 Tai", "Quick Mono Mix", onMono)
        addChip(R.drawable.ic_pip, "PiP", "Quick PiP", onPip)
        addChip(R.drawable.ic_bookmark, "Lưu mốc", "Quick Bookmark", onBookmark)
        addChip(R.drawable.ic_queue, "+ Hàng chờ", "Quick Add Queue", onQueue)
        addChip(R.drawable.ic_camera, "Chụp ảnh", "Quick Snapshot", onSnapshot)
        addChip(R.drawable.ic_lock, "Khóa Túi", "Quick Pocket Lock", onPocketLock)

        addView(row)
    }

    private fun addChip(iconRes: Int, title: String, desc: String, onClick: () -> Unit): ChipHolder {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = desc
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 18, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 10), UiKit.dp(context, 6), UiKit.dp(context, 12), UiKit.dp(context, 6))
            setOnClickListener { onClick() }
        }
        val iv = UiKit.iconView(context, iconRes, 15, UiKit.COLOR_TEXT_PRIMARY)
        val tv = TextView(context).apply {
            text = title
            textSize = 12f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            setPadding(UiKit.dp(context, 5), 0, 0, 0)
        }
        box.addView(iv)
        box.addView(tv)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            UiKit.dp(context, 34)
        ).apply { rightMargin = UiKit.dp(context, 7) }
        row.addView(box, lp)
        return ChipHolder(box, iv, tv)
    }

    fun updateState(st: QuickChipState) {
        speedChip.label.text = st.speedLabel
        styleChip(audioChip, st.audioOnly)
        styleChip(monoChip, st.monoMix)
        eqChip.label.text = st.eqLabel
        styleChip(eqChip, st.eqActive)
    }

    private fun styleChip(holder: ChipHolder, active: Boolean) {
        if (active) {
            holder.container.background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 18)
            holder.icon.setColorFilter(UiKit.COLOR_ON_ACCENT)
            holder.label.setTextColor(UiKit.COLOR_ON_ACCENT)
        } else {
            holder.container.background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 18, UiKit.COLOR_BORDER, 1)
            holder.icon.setColorFilter(UiKit.COLOR_TEXT_PRIMARY)
            holder.label.setTextColor(UiKit.COLOR_TEXT_PRIMARY)
        }
    }
}
