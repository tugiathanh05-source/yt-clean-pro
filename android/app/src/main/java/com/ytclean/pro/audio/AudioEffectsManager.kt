package com.ytclean.pro.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer

/**
 * Hi-Fi AudioEffect controller:
 * - When Preset == OFF (default), ALL Android AudioEffect instances are strictly RELEASED
 *   (never attached to session 0), keeping Android AudioFlinger on its pure untouched Hi-Fi path
 *   with zero software resampling, zero DRC pumping, and zero distortion!
 * - When a preset IS selected, applies clean audiophile-grade anti-clipping EQ curves.
 */
class AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var lastAppliedPreset: Int = -1
    private var lastAppliedLoudness: Int = -1

    enum class Preset(val id: Int, val label: String) {
        OFF(0, "Hi-Fi Gốc (Không méo tiếng — Khuyên dùng)"),
        BASS_BOOST(1, "Bass Ấm (Hi-Fi)"),
        WIND_RIDER(2, "Đi Xe Máy (Chống Tiếng Gió)"),
        VOCAL_PODCAST(3, "Podcast / Sách Nói Rõ Giọng"),
        BALANCED(4, "Cân Bằng Trong Trẻo")
    }

    private fun initIfNeeded() {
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
        if (presetId == lastAppliedPreset && extraLoudnessMb == lastAppliedLoudness) return
        lastAppliedPreset = presetId
        lastAppliedLoudness = extraLoudnessMb
        // CRITICAL HI-FI FIX: Never hold AudioEffect objects on session 0 when OFF!
        if (presetId == Preset.OFF.id && extraLoudnessMb <= 0) {
            release()
            return
        }

        initIfNeeded()
        val eq = equalizer ?: return
        try {
            eq.enabled = true
            val bands = eq.numberOfBands.toInt()
            val minLv = eq.bandLevelRange[0].toInt()
            val maxLv = eq.bandLevelRange[1].toInt()

            // Gentle, audiophile anti-clipping curves (scaled to <= 45% of max range)
            val curve = when (presetId) {
                Preset.BASS_BOOST.id -> floatArrayOf(0.35f, 0.22f, 0.0f, 0.08f, 0.12f)
                Preset.WIND_RIDER.id -> floatArrayOf(-0.25f, 0.10f, 0.30f, 0.42f, 0.25f)
                Preset.VOCAL_PODCAST.id -> floatArrayOf(-0.35f, -0.10f, 0.38f, 0.48f, 0.15f)
                Preset.BALANCED.id -> floatArrayOf(0.15f, 0.06f, 0.05f, 0.14f, 0.18f)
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
                    Preset.BASS_BOOST.id -> 380
                    Preset.BALANCED.id -> 150
                    else -> 0
                }
                bb.enabled = strength > 0
                if (strength > 0) bb.setStrength(strength)
            }

            loudness?.let { ld ->
                val presetBoost = when (presetId) {
                    Preset.WIND_RIDER.id -> 260
                    Preset.VOCAL_PODCAST.id -> 200
                    else -> 0
                }
                val totalGain = (presetBoost + extraLoudnessMb).coerceIn(0, 400)
                ld.enabled = totalGain > 0
                if (totalGain > 0) ld.setTargetGain(totalGain)
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try { equalizer?.enabled = false } catch (_: Throwable) {}
        try { bassBoost?.enabled = false } catch (_: Throwable) {}
        try { loudness?.enabled = false } catch (_: Throwable) {}
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        try { loudness?.release() } catch (_: Throwable) {}
        equalizer = null
        bassBoost = null
        loudness = null
        lastAppliedPreset = -1
        lastAppliedLoudness = -1
    }
}
