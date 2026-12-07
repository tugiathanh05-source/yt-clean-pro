package com.ytclean.pro.rider

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import androidx.core.content.ContextCompat

/**
 * GPS Speed-Adaptive Volume for Motorbike Riders.
 * Nudges volume gently up at road/highway speeds (against wind/helmet noise)
 * and lowers smoothly back to baseline when stopping at traffic lights.
 */
class SpeedVolumeController(
    private val context: Context,
    private val onSpeedKmhChanged: (Int) -> Unit
) : LocationListener {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var baseVolume = -1
    private var currentBoostSteps = 0
    private var active = false

    fun start(): Boolean {
        if (active) return true
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return false

        baseVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        currentBoostSteps = 0
        return try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                3000L,
                5f,
                this
            )
            active = true
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun stop() {
        if (!active) return
        try {
            locationManager.removeUpdates(this)
        } catch (_: Throwable) {}
        if (baseVolume >= 0 && currentBoostSteps != 0) {
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, baseVolume, 0)
            } catch (_: Throwable) {}
        }
        currentBoostSteps = 0
        active = false
    }

    override fun onLocationChanged(location: Location) {
        val speedKmh = (location.speed * 3.6f).coerceAtLeast(0f)
        onSpeedKmhChanged(speedKmh.toInt())

        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (baseVolume < 0) baseVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

        val targetBoost = computeBoostSteps(speedKmh, currentBoostSteps, maxVol)
        if (targetBoost != currentBoostSteps) {
            currentBoostSteps = targetBoost
            val newVol = (baseVolume + currentBoostSteps).coerceIn(1, maxVol)
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
            } catch (_: Throwable) {}
        }
    }

    companion object {
        /**
         * Hysteresis speed-to-volume mapping:
         * - >= 65 km/h: +20% of max volume (min +2 steps)
         * - >= 38 km/h: +12% of max volume (min +1 step)
         * - <= 12 km/h (stopped / traffic light): 0 boost (baseline safe volume)
         * Between thresholds, retain previous boost to prevent volume jitter.
         */
        fun computeBoostSteps(speedKmh: Float, previousBoost: Int, maxVolume: Int): Int {
            val highStep = (maxVolume * 0.20f).toInt().coerceAtLeast(2)
            val midStep = (maxVolume * 0.12f).toInt().coerceAtLeast(1)
            return when {
                speedKmh >= 65f -> highStep
                speedKmh >= 38f -> if (previousBoost >= highStep && speedKmh >= 55f) highStep else midStep
                speedKmh <= 12f -> 0
                else -> if (previousBoost > 0 && speedKmh <= 28f) 0 else previousBoost
            }
        }
    }
}
