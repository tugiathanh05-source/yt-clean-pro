package com.ytclean.pro.rider

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen Pocket & Rain Touch Lock overlay for Motorbike Riders.
 * Intercepts all accidental thigh presses in pockets and raindrops on handlebar mounts.
 * Unlock requires holding the bottom unlock target continuously for 2 seconds.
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
        setBackgroundColor(Color.argb(235, 0, 0, 0))
        isClickable = true
        isFocusable = true
        visibility = GONE

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(context).apply {
            text = "🔒 KHÓA TÚI / CHỐNG MƯA"
            textSize = 22f
            setTextColor(Color.parseColor("#10B981"))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(context).apply {
            text = "Đã khóa cảm ứng chống cấn túi & giọt mưa.\nNhạc vẫn phát nền bình thường."
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 48)
        }

        unlockHint = TextView(context).apply {
            text = "NHẤN GIỮ 2 GIÂY ĐỂ MỞ KHÓA"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#1E293B"))
            setPadding(48, 44, 48, 44)
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        holding = true
                        text = "ĐANG MỞ KHÓA... GIỮ NGUYÊN (2s)"
                        setBackgroundColor(Color.parseColor("#10B981"))
                        setTextColor(Color.BLACK)
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        handler.postDelayed(unlockRunnable, 2000L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        holding = false
                        handler.removeCallbacks(unlockRunnable)
                        text = "NHẤN GIỮ 2 GIÂY ĐỂ MỞ KHÓA"
                        setBackgroundColor(Color.parseColor("#1E293B"))
                        setTextColor(Color.WHITE)
                        true
                    }
                    else -> true
                }
            }
        }

        box.addView(title)
        box.addView(subtitle)
        box.addView(unlockHint)

        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun lock() {
        visibility = VISIBLE
        bringToFront()
    }
}
