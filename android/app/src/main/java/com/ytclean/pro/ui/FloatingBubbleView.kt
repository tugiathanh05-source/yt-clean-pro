package com.ytclean.pro.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.ytclean.pro.R
import kotlin.math.abs

/**
 * Draggable Floating YouTube Premium Orb matching Web PC #ytclean-bubble:
 * - Crimson glowing circle crest + compact green Ad-Block count pill
 * - Snaps cleanly to left/right screen edge on release
 * - 1-tap opens the full 4-tab Premium Dashboard Overlay
 */
@SuppressLint("ClickableViewAccessibility")
class FloatingBubbleView(
    context: Context,
    private val onTapOpenDashboard: () -> Unit,
    private val onPositionCommitted: (edgeRight: Boolean, yFraction: Float) -> Unit
) : FrameLayout(context) {

    private val orbView: FrameLayout
    private val orbBg: GradientDrawable
    private val iconView: ImageView
    private val badgeView: TextView

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0f
    private var startY = 0f
    private var isDragging = false

    private var savedEdgeRight = true
    private var savedYFrac = 0.72f
    private var positioned = false

    init {
        contentDescription = "YT Clean Floating Bubble"
        clipChildren = false
        clipToPadding = false
        elevation = UiKit.dp(context, 12).toFloat()

        orbBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#FF2A55"),
                Color.parseColor("#B80025"),
                Color.parseColor("#18181F")
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(UiKit.dp(context, 2), Color.argb(95, 255, 255, 255))
        }

        orbView = FrameLayout(context).apply {
            background = orbBg
        }
        iconView = ImageView(context).apply {
            setImageResource(R.drawable.ic_play)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val iconPx = UiKit.dp(context, 24)
        orbView.addView(iconView, LayoutParams(iconPx, iconPx, Gravity.CENTER))

        val orbPx = UiKit.dp(context, 54)
        addView(orbView, LayoutParams(orbPx, orbPx, Gravity.BOTTOM or Gravity.START))

        badgeView = TextView(context).apply {
            text = "0"
            textSize = 10f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(UiKit.dp(context, 5), UiKit.dp(context, 1), UiKit.dp(context, 5), UiKit.dp(context, 1))
            background = GradientDrawable().apply {
                setColor(UiKit.COLOR_ACCENT_GREEN)
                cornerRadius = UiKit.dp(context, 10).toFloat()
                setStroke(UiKit.dp(context, 2), UiKit.COLOR_BG_AMOLED)
            }
        }
        addView(
            badgeView,
            LayoutParams(LayoutParams.WRAP_CONTENT, UiKit.dp(context, 19), Gravity.TOP or Gravity.END)
        )

        setOnTouchListener { _, ev ->
            val p = parent as? FrameLayout ?: return@setOnTouchListener false
            val pw = p.width.toFloat().coerceAtLeast(1f)
            val ph = p.height.toFloat().coerceAtLeast(1f)
            val margin = UiKit.dp(context, 12).toFloat()
            val topMin = UiKit.dp(context, 64).toFloat()
            val bottomMax = (ph - height - UiKit.dp(context, 72)).coerceAtLeast(topMin + 20f)

            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    startX = x
                    startY = y
                    isDragging = false
                    animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        x = (startX + dx).coerceIn(margin, (pw - width - margin).coerceAtLeast(margin))
                        y = (startY + dy).coerceIn(topMin, bottomMax)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    if (isDragging) {
                        val centerX = x + width / 2f
                        val edgeRight = centerX >= pw / 2f
                        val targetX = if (edgeRight) {
                            (pw - width - margin).coerceAtLeast(margin)
                        } else {
                            margin
                        }
                        savedEdgeRight = edgeRight
                        savedYFrac = (y / ph).coerceIn(0.12f, 0.85f)
                        animate().x(targetX).setDuration(180).start()
                        onPositionCommitted(edgeRight, savedYFrac)
                    } else if (ev.actionMasked == MotionEvent.ACTION_UP) {
                        onTapOpenDashboard()
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun updateAdCount(count: Long) {
        badgeView.text = when {
            count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000f).replace(".0", "")
            count >= 10_000L -> "${count / 1000L}k"
            else -> count.toString()
        }
    }

    fun setOpenState(open: Boolean) {
        if (open) {
            orbBg.colors = intArrayOf(Color.parseColor("#2A2A35"), Color.parseColor("#14141A"))
            orbBg.setStroke(UiKit.dp(context, 2), UiKit.COLOR_ACCENT_RED_SOFT)
        } else {
            orbBg.colors = intArrayOf(
                Color.parseColor("#FF2A55"),
                Color.parseColor("#B80025"),
                Color.parseColor("#18181F")
            )
            orbBg.setStroke(UiKit.dp(context, 2), Color.argb(95, 255, 255, 255))
        }
    }

    fun restorePosition(edgeRight: Boolean, yFraction: Float) {
        savedEdgeRight = edgeRight
        savedYFrac = yFraction.coerceIn(0.12f, 0.85f)
        positioned = false
        applySavedPosition()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!positioned && w > 0 && h > 0) {
            post { applySavedPosition() }
        }
    }

    fun applySavedPosition() {
        val p = parent as? FrameLayout ?: return
        if (p.width <= 0 || p.height <= 0 || width <= 0 || height <= 0) return
        val margin = UiKit.dp(context, 12).toFloat()
        val topMin = UiKit.dp(context, 64).toFloat()
        val bottomMax = (p.height - height - UiKit.dp(context, 72)).toFloat().coerceAtLeast(topMin + 20f)
        x = if (savedEdgeRight) {
            (p.width - width - margin).coerceAtLeast(margin)
        } else {
            margin
        }
        y = (p.height * savedYFrac).coerceIn(topMin, bottomMax)
        positioned = true
    }
}
