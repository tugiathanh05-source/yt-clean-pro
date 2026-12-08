package com.ytclean.pro.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager

/**
 * Handles Auto-Pause on Headset Unplug (ACTION_AUDIO_BECOMING_NOISY).
 *
 * IMPORTANT: Primary Android AudioFocus (AUDIOFOCUS_GAIN, Maps/VietMap ducking,
 * and Phone Call pause) is owned directly by Chromium WebView's built-in
 * AudioFocusDelegate. Requesting a separate AUDIOFOCUS_GAIN from the Activity
 * would steal focus FROM our own WebView and cause playback to immediately pause!
 */
class AudioFocusController(
    private val context: Context,
    private val onDuckVolume: (Float) -> Unit,
    private val onPauseRequested: () -> Unit,
    private val onResumeRequested: () -> Unit
) {
    private var noisyRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                onPauseRequested()
            }
        }
    }

    fun requestFocus(): Boolean {
        if (!noisyRegistered) {
            try {
                context.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
                noisyRegistered = true
            } catch (_: Throwable) {}
        }
        return true
    }

    fun abandonFocus() {
        if (noisyRegistered) {
            try {
                context.unregisterReceiver(noisyReceiver)
            } catch (_: Throwable) {}
            noisyRegistered = false
        }
    }
}
