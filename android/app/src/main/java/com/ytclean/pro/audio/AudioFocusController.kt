package com.ytclean.pro.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Handles Android Audio Focus for Navigation Audio Ducking (Google Maps / VietMap),
 * Phone Calls, and Auto-Pause on Headset Unplug (ACTION_AUDIO_BECOMING_NOISY).
 */
class AudioFocusController(
    private val context: Context,
    private val onDuckVolume: (Float) -> Unit,
    private val onPauseRequested: () -> Unit,
    private val onResumeRequested: () -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var pausedByTransientLoss = false
    private var noisyRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                onPauseRequested()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Google Maps / VietMap reading turn-by-turn navigation -> duck smoothly to 20%
                onDuckVolume(0.20f)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // Phone call or voice assistant -> pause and remember to resume after
                pausedByTransientLoss = true
                onPauseRequested()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Navigation prompt or call finished -> restore full volume & resume if needed
                onDuckVolume(1.0f)
                if (pausedByTransientLoss) {
                    pausedByTransientLoss = false
                    onResumeRequested()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientLoss = false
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

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
        if (noisyRegistered) {
            try {
                context.unregisterReceiver(noisyReceiver)
            } catch (_: Throwable) {}
            noisyRegistered = false
        }
    }
}
