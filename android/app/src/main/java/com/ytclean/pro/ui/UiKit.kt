package com.ytclean.pro.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.ImageView

/**
 * YouTube Premium OLED Material 3 Design System tokens & helpers.
 */
object UiKit {
    val COLOR_BG_AMOLED = Color.parseColor("#08080A")
    val COLOR_SURFACE_BAR = Color.parseColor("#0F0F13")
    val COLOR_SURFACE_CARD = Color.parseColor("#18181F")
    val COLOR_SURFACE_MUTED = Color.parseColor("#262630")
    val COLOR_BORDER = Color.parseColor("#2C2C36")
    val COLOR_DIVIDER = Color.parseColor("#1D1D25")
    val COLOR_ACCENT_GREEN = Color.parseColor("#16A34A")
    val COLOR_ACCENT_RED = Color.parseColor("#FF0033")
    val COLOR_ACCENT_RED_SOFT = Color.parseColor("#FF4E45")
    val COLOR_ACCENT_AMBER = Color.parseColor("#F59E0B")
    val COLOR_ACCENT_INDIGO = Color.parseColor("#3EA6FF")
    val COLOR_TEXT_PRIMARY = Color.parseColor("#F4F4F6")
    val COLOR_TEXT_SECONDARY = Color.parseColor("#9CA3AF")
    val COLOR_ON_ACCENT = Color.parseColor("#09090B")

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
            ColorStateList.valueOf(Color.argb(56, 255, 255, 255)),
            shape,
            null
        )
    }

    fun premiumGradientBg(context: Context, radiusDp: Int = 18): RippleDrawable {
        val shape = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(COLOR_ACCENT_RED, COLOR_ACCENT_RED_SOFT)
        ).apply {
            cornerRadius = dp(context, radiusDp).toFloat()
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(72, 255, 255, 255)),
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
