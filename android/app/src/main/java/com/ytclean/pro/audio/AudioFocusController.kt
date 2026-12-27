package com.ytclean.pro.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Handles Auto-Pause on Headset Unplug, Phone/VoIP Calls, and Other Media Apps:
 *
 * - Primary Android AudioFocus is owned by Chromium WebView's AudioFocusDelegate so MainActivity
 *   never steals focus from itself.
 * - Simultaneously attaches native AudioManager.AudioPlaybackCallback (API 26+) and OnModeChangedListener
 *   (API 31+) to pause immediately whenever a phone/VoIP call or another video/music app starts playing,
 *   and prevents background auto-resume from hijacking audio back over active calls or other apps.
 */
class AudioFocusController(
    private val context: Context,
    private val onDuckVolume: (Float) -> Unit,
    private val onPauseRequested: () -> Unit,
    private val onResumeRequested: () -> Unit,
    private val onExternalInterrupt: (isCall: Boolean) -> Unit = { onPauseRequested() },
    private val onCallEnded: () -> Unit = {}
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var noisyRegistered = false
    private var callbacksRegistered = false
    private var isMonitoring = false
    @Volatile
    private var ourAppPlaying = false
    @Volatile
    private var inCallInterrupt = false

    private val externalMediaDebounce = Runnable {
        if (!ourAppPlaying) return@Runnable
        val status = currentStatusSnapshot()
        if (status.callActive) {
            inCallInterrupt = true
            onExternalInterrupt(true)
        } else if (status.otherMediaCompetingWhenPlaying) {
            onExternalInterrupt(false)
        }
    }

    private val legacyModePollRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return
            evaluateAudioState()
            mainHandler.postDelayed(this, 800L)
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                onPauseRequested()
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            evaluateAudioState(configs)
        }
    }

    private val modeChangedListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AudioManager.OnModeChangedListener { mode ->
            handleModeChange(mode)
        }
    } else {
        null
    }

    fun setOurPlaybackActive(playing: Boolean) {
        ourAppPlaying = playing
    }

    fun requestFocus(): Boolean {
        isMonitoring = true
        if (!noisyRegistered) {
            try {
                context.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
                noisyRegistered = true
            } catch (_: Throwable) {}
        }
        if (!callbacksRegistered) {
            try {
                audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modeChangedListener != null) {
                    audioManager.addOnModeChangedListener(
                        { r -> mainHandler.post(r) },
                        modeChangedListener as AudioManager.OnModeChangedListener
                    )
                } else {
                    mainHandler.postDelayed(legacyModePollRunnable, 800L)
                }
                callbacksRegistered = true
            } catch (_: Throwable) {}
        }
        return true
    }

    fun shouldAllowAutoResume(): Boolean {
        return try {
            // JS calls this only when <video> is already paused, so any active media stream belongs to another app.
            val status = currentStatusSnapshot(assumePaused = true)
            !status.callActive && !status.otherMediaActiveWhilePaused
        } catch (_: Throwable) {
            true
        }
    }

    private fun handleModeChange(mode: Int) {
        if (isCallAudioMode(mode)) {
            if (!inCallInterrupt) {
                inCallInterrupt = true
                onExternalInterrupt(true)
            }
        } else {
            evaluateAudioState()
        }
    }

    private fun evaluateAudioState(configsOverride: List<AudioPlaybackConfiguration>? = null) {
        val configs = configsOverride ?: try {
            audioManager.activePlaybackConfigurations
        } catch (_: Throwable) {
            emptyList()
        }
        val mode = try {
            audioManager.mode
        } catch (_: Throwable) {
            AudioManager.MODE_NORMAL
        }
        val usages = configs.mapNotNull {
            try {
                it.audioAttributes.usage
            } catch (_: Throwable) {
                null
            }
        }
        val status = classifyAudioEnvironment(mode, usages, ourAppPlaying)

        if (status.callActive) {
            mainHandler.removeCallbacks(externalMediaDebounce)
            if (!inCallInterrupt) {
                inCallInterrupt = true
                onExternalInterrupt(true)
            }
            return
        }

        if (inCallInterrupt) {
            inCallInterrupt = false
            mainHandler.postDelayed({
                val after = currentStatusSnapshot()
                if (!after.callActive && after.mediaUsageCount == 0) {
                    onCallEnded()
                }
            }, 700L)
            return
        }

        if (ourAppPlaying && status.otherMediaCompetingWhenPlaying) {
            mainHandler.removeCallbacks(externalMediaDebounce)
            mainHandler.postDelayed(externalMediaDebounce, 120L)
        } else {
            mainHandler.removeCallbacks(externalMediaDebounce)
        }
    }

    private fun currentStatusSnapshot(assumePaused: Boolean = false): AudioEnvStatus {
        val mode = try {
            audioManager.mode
        } catch (_: Throwable) {
            AudioManager.MODE_NORMAL
        }
        val usages = try {
            audioManager.activePlaybackConfigurations.mapNotNull {
                try {
                    it.audioAttributes.usage
                } catch (_: Throwable) {
                    null
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
        val musicActive = try {
            audioManager.isMusicActive
        } catch (_: Throwable) {
            false
        }
        return classifyAudioEnvironment(
            audioMode = mode,
            activeUsages = usages,
            ourAppPlaying = if (assumePaused) false else ourAppPlaying,
            isMusicActive = musicActive
        )
    }

    fun abandonFocus() {
        isMonitoring = false
        mainHandler.removeCallbacks(externalMediaDebounce)
        mainHandler.removeCallbacks(legacyModePollRunnable)
        if (noisyRegistered) {
            try {
                context.unregisterReceiver(noisyReceiver)
            } catch (_: Throwable) {}
            noisyRegistered = false
        }
        if (callbacksRegistered) {
            try {
                audioManager.unregisterAudioPlaybackCallback(playbackCallback)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && modeChangedListener != null) {
                    audioManager.removeOnModeChangedListener(
                        modeChangedListener as AudioManager.OnModeChangedListener
                    )
                }
            } catch (_: Throwable) {}
            callbacksRegistered = false
        }
    }

    data class AudioEnvStatus(
        val callActive: Boolean,
        val mediaUsageCount: Int,
        val otherMediaCompetingWhenPlaying: Boolean,
        val otherMediaActiveWhilePaused: Boolean
    )

    companion object {
        fun isCallAudioMode(mode: Int): Boolean {
            return mode == AudioManager.MODE_RINGTONE ||
                mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION
        }

        fun isCallUsage(usage: Int): Boolean {
            return usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
                usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING ||
                usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE
        }

        fun isMediaOrGameUsage(usage: Int): Boolean {
            return usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
        }

        fun classifyAudioEnvironment(
            audioMode: Int,
            activeUsages: List<Int>,
            ourAppPlaying: Boolean,
            isMusicActive: Boolean = false
        ): AudioEnvStatus {
            val callActive = isCallAudioMode(audioMode) || activeUsages.any { isCallUsage(it) }
            val mediaCount = activeUsages.count { isMediaOrGameUsage(it) }
            return AudioEnvStatus(
                callActive = callActive,
                mediaUsageCount = mediaCount,
                otherMediaCompetingWhenPlaying = ourAppPlaying && mediaCount >= 2,
                otherMediaActiveWhilePaused = !ourAppPlaying && (mediaCount >= 1 || isMusicActive)
            )
        }
    }
}
