package com.ytclean.pro.player

import android.os.CountDownTimer

/**
 * Sleep timer with smooth 10-second linear audio fade-out before pausing.
 * Pure calculation helpers are exposed for unit testing.
 */
class SleepTimerManager(
    private val onTickRemainingMs: (Long) -> Unit,
    private val onVolumeScale: (Float) -> Unit,
    private val onTimerFinished: () -> Unit
) {
    private var timer: CountDownTimer? = null
    @Volatile
    var remainingMs: Long = 0L
        private set

    fun startMinutes(minutes: Int) {
        cancel()
        if (minutes <= 0) return
        val totalMs = minutes * 60_000L
        remainingMs = totalMs
        timer = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                remainingMs = millisUntilFinished
                onTickRemainingMs(millisUntilFinished)
                val scale = computeFadeScale(millisUntilFinished, FADE_DURATION_MS)
                onVolumeScale(scale)
            }

            override fun onFinish() {
                remainingMs = 0L
                onVolumeScale(0f)
                onTimerFinished()
                // Restore scale back to 1.0 after pause so next manual play has full audio
                onVolumeScale(1.0f)
            }
        }.start()
    }

    fun cancel() {
        timer?.cancel()
        timer = null
        remainingMs = 0L
        onVolumeScale(1.0f)
        onTickRemainingMs(0L)
    }

    fun isActive(): Boolean = remainingMs > 0L

    companion object {
        const val FADE_DURATION_MS = 10_000L

        fun computeFadeScale(remainingMs: Long, fadeDurationMs: Long = FADE_DURATION_MS): Float {
            if (remainingMs <= 0L) return 0f
            if (fadeDurationMs <= 0L || remainingMs >= fadeDurationMs) return 1.0f
            return (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
        }

        fun formatRemaining(remainingMs: Long): String {
            if (remainingMs <= 0L) return "Tắt"
            val totalSec = remainingMs / 1000L
            val min = totalSec / 60L
            val sec = totalSec % 60L
            return String.format("%02d:%02d", min, sec)
        }
    }
}
