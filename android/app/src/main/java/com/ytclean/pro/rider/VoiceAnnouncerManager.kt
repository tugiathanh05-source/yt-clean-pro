package com.ytclean.pro.rider

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Calendar
import java.util.Locale

/**
 * Vietnamese Voice Announcer for Motorbike Riders:
 * - Periodically speaks current time (every 30 or 60 min) so rider doesn't need to pull out phone.
 * - Speaks low-battery warning at 20% and 10%.
 */
class VoiceAnnouncerManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val handler = Handler(Looper.getMainLooper())
    private var intervalMin = 0
    private var lowBatteryEnabled = true
    private var warned20 = false
    private var warned10 = false
    private var batteryReceiverRegistered = false

    private val timeTicker = object : Runnable {
        override fun run() {
            if (intervalMin > 0) {
                announceCurrentTime()
                handler.postDelayed(this, intervalMin * 60_000L)
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!lowBatteryEnabled || intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (charging || level < 0 || scale <= 0) return

            val pct = (level * 100) / scale
            if (pct <= 10 && !warned10) {
                warned10 = true
                speak("Cảnh báo pin yếu, pin điện thoại chỉ còn $pct phần trăm.")
            } else if (pct <= 20 && !warned20) {
                warned20 = true
                speak("Pin điện thoại còn $pct phần trăm.")
            } else if (pct > 25) {
                warned20 = false
                warned10 = false
            }
        }
    }

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("vi", "VN"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
        if (!batteryReceiverRegistered) {
            try {
                context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                batteryReceiverRegistered = true
            } catch (_: Throwable) {}
        }
    }

    fun configure(timeIntervalMinutes: Int, lowBatteryAlert: Boolean) {
        intervalMin = timeIntervalMinutes
        lowBatteryEnabled = lowBatteryAlert
        handler.removeCallbacks(timeTicker)
        if (intervalMin > 0) {
            handler.postDelayed(timeTicker, intervalMin * 60_000L)
        }
    }

    fun announceCurrentTime() {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val text = if (min == 0) {
            "Bây giờ là $hour giờ đúng."
        } else {
            "Bây giờ là $hour giờ $min phút."
        }
        speak(text)
    }

    fun speak(message: String) {
        if (!ttsReady) return
        try {
            tts?.speak(message, TextToSpeech.QUEUE_ADD, null, "ytc_voice_${System.currentTimeMillis()}")
        } catch (_: Throwable) {}
    }

    fun release() {
        handler.removeCallbacks(timeTicker)
        if (batteryReceiverRegistered) {
            try {
                context.unregisterReceiver(batteryReceiver)
            } catch (_: Throwable) {}
            batteryReceiverRegistered = false
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {}
        tts = null
        ttsReady = false
    }
}
