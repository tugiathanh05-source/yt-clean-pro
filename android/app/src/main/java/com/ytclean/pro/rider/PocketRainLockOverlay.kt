package com.ytclean.pro.rider

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.ytclean.pro.R
import com.ytclean.pro.ui.UiKit

/**
 * Full-screen Pocket & Rain Touch Lock overlay for Motorbike Riders (Zero Emoji, OLED SVG).
 * Intercepts all accidental thigh presses in pockets and raindrops on handlebar mounts.
 * Unlock requires holding the unlock target continuously for 2 seconds.
 */
class PocketRainLockOverlay(
    context: Context,
    private val onUnlocked: () -> Unit
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private var holding = false
    private val unlockHint: TextView

    private val unlockRunnable = Runnable {
        if (holding) {
            holding = false
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            visibility = GONE
            onUnlocked()
        }
    }

    init {
        setBackgroundColor(Color.argb(242, 0, 0, 0))
        isClickable = true
        isFocusable = true
        visibility = GONE

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(UiKit.dp(context, 28), UiKit.dp(context, 28), UiKit.dp(context, 28), UiKit.dp(context, 28))
        }

        val iconWrap = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 36, UiKit.COLOR_ACCENT_GREEN, 2)
        }
        iconWrap.addView(UiKit.iconView(context, R.drawable.ic_lock, 36, UiKit.COLOR_ACCENT_GREEN))
        box.addView(iconWrap, LinearLayout.LayoutParams(UiKit.dp(context, 72), UiKit.dp(context, 72)).apply {
            bottomMargin = UiKit.dp(context, 18)
        })

        val title = TextView(context).apply {
            text = "KHÓA TÚI / CHỐNG NƯỚC MƯA"
            textSize = 20f
            setTextColor(UiKit.COLOR_ACCENT_GREEN)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(context).apply {
            text = "Đã khóa cảm ứng chống cấn túi & giọt mưa.\nÂm thanh vẫn phát nền liên tục."
            textSize = 14f
            setTextColor(UiKit.COLOR_TEXT_SECONDARY)
            gravity = Gravity.CENTER
            setPadding(0, UiKit.dp(context, 10), 0, UiKit.dp(context, 32))
        }

        unlockHint = TextView(context).apply {
            text = "NHẤN GIỮ 2 GIÂY ĐỂ MỞ KHÓA"
            textSize = 15f
            setTextColor(UiKit.COLOR_TEXT_PRIMARY)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            contentDescription = "Pocket Unlock Target"
            background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 18, UiKit.COLOR_BORDER, 1)
            setPadding(UiKit.dp(context, 28), UiKit.dp(context, 24), UiKit.dp(context, 28), UiKit.dp(context, 24))
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        holding = true
                        text = "ĐANG MỞ KHÓA... GIỮ NGUYÊN (2s)"
                        background = UiKit.roundedBg(context, UiKit.COLOR_ACCENT_GREEN, 18)
                        setTextColor(UiKit.COLOR_ON_ACCENT)
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        handler.postDelayed(unlockRunnable, 2000L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        holding = false
                        handler.removeCallbacks(unlockRunnable)
                        text = "NHẤN GIỮ 2 GIÂY ĐỂ MỞ KHÓA"
                        background = UiKit.roundedBg(context, UiKit.COLOR_SURFACE_CARD, 18, UiKit.COLOR_BORDER, 1)
                        setTextColor(UiKit.COLOR_TEXT_PRIMARY)
                        true
                    }
                    else -> true
                }
            }
        }

        box.addView(title)
        box.addView(subtitle)
        box.addView(unlockHint, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun lock() {
        visibility = VISIBLE
        bringToFront()
    }
}
