package com.ytclean.pro.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.ImageView

/**
 * Shared OLED Material 3 Design System tokens & helpers from MASTER.md.
 */
object UiKit {
    val COLOR_BG_AMOLED = Color.parseColor("#000000")
    val COLOR_SURFACE_BAR = Color.parseColor("#0F0F23")
    val COLOR_SURFACE_CARD = Color.parseColor("#1B1B30")
    val COLOR_SURFACE_MUTED = Color.parseColor("#27273B")
    val COLOR_BORDER = Color.parseColor("#312E81")
    val COLOR_ACCENT_GREEN = Color.parseColor("#22C55E")
    val COLOR_ACCENT_RED = Color.parseColor("#EF4444")
    val COLOR_ACCENT_AMBER = Color.parseColor("#F59E0B")
    val COLOR_ACCENT_INDIGO = Color.parseColor("#4338CA")
    val COLOR_TEXT_PRIMARY = Color.parseColor("#F8FAFC")
    val COLOR_TEXT_SECONDARY = Color.parseColor("#94A3B8")
    val COLOR_ON_ACCENT = Color.parseColor("#0F172A")

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    fun roundedBg(
        context: Context,
        fillColor: Int,
        radiusDp: Int = 14,
        strokeColor: Int? = null,
        strokeWidthDp: Int = 1
    ): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (strokeColor != null) {
                setStroke(dp(context, strokeWidthDp), strokeColor)
            }
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(60, 255, 255, 255)),
            shape,
            null
        )
    }

    fun cardBg(context: Context, radiusDp: Int = 16): GradientDrawable {
        return GradientDrawable().apply {
            setColor(COLOR_SURFACE_CARD)
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 1), COLOR_BORDER)
        }
    }

    fun iconView(context: Context, resId: Int, sizeDp: Int = 22, tint: Int = COLOR_TEXT_PRIMARY): ImageView {
        return ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(tint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val px = dp(context, sizeDp)
            layoutParams = android.widget.LinearLayout.LayoutParams(px, px)
        }
    }
}
