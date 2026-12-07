package com.ytclean.pro.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer

/**
 * Native Android AudioEffect controller attached to global output mix (session 0).
 * Includes dedicated Motorbike Wind-Noise Reduction & Vocal Podcast presets.
 */
class AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null

    enum class Preset(val id: Int, val label: String) {
        OFF(0, "Mặc định (Tắt EQ)"),
        BASS_BOOST(1, "Bass Mạnh"),
        WIND_RIDER(2, "Đi Xe Máy (Chống Gió)"),
        VOCAL_PODCAST(3, "Podcast / Sách Nói Rõ Giọng"),
        BALANCED(4, "Cân Bằng Sáng")
    }

    fun initIfNeeded() {
        if (equalizer != null) return
        try {
            equalizer = Equalizer(0, 0)
            bassBoost = BassBoost(0, 0)
            loudness = LoudnessEnhancer(0)
        } catch (_: Throwable) {
            release()
        }
    }

    fun applyPreset(presetId: Int, extraLoudnessMb: Int = 0) {
        initIfNeeded()
        val eq = equalizer ?: return
        try {
            if (presetId == Preset.OFF.id && extraLoudnessMb <= 0) {
                eq.enabled = false
                bassBoost?.enabled = false
                loudness?.enabled = false
                return
            }

            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            val minLv = eq.bandLevelRange[0].toInt()
            val maxLv = eq.bandLevelRange[1].toInt()

            // Normalized curves across up to 5 bands: [60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz]
            val curve = when (presetId) {
                Preset.BASS_BOOST.id -> floatArrayOf(0.8f, 0.5f, 0.0f, 0.15f, 0.25f)
                Preset.WIND_RIDER.id -> floatArrayOf(-0.45f, 0.15f, 0.55f, 0.75f, 0.45f)
                Preset.VOCAL_PODCAST.id -> floatArrayOf(-0.6f, -0.2f, 0.65f, 0.85f, 0.25f)
                Preset.BALANCED.id -> floatArrayOf(0.25f, 0.1f, 0.1f, 0.25f, 0.3f)
                else -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
            }

            for (i in 0 until bands) {
                val factor = curve[i.coerceAtMost(curve.size - 1)]
                val target = if (factor >= 0f) {
                    (factor * maxLv).toInt()
                } else {
                    (-factor * minLv).toInt()
                }
                eq.setBandLevel(i.toShort(), target.coerceIn(minLv, maxLv).toShort())
            }

            bassBoost?.let { bb ->
                val strength: Short = when (presetId) {
                    Preset.BASS_BOOST.id -> 700
                    Preset.BALANCED.id -> 250
                    else -> 0
                }
                bb.enabled = strength > 0
                if (strength > 0) bb.setStrength(strength)
            }

            loudness?.let { ld ->
                val presetBoost = when (presetId) {
                    Preset.WIND_RIDER.id -> 450
                    Preset.VOCAL_PODCAST.id -> 350
                    else -> 0
                }
                val totalGain = (presetBoost + extraLoudnessMb).coerceIn(0, 1000)
                ld.enabled = totalGain > 0
                if (totalGain > 0) ld.setTargetGain(totalGain)
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        try { loudness?.release() } catch (_: Throwable) {}
        equalizer = null
        bassBoost = null
        loudness = null
    }
}
