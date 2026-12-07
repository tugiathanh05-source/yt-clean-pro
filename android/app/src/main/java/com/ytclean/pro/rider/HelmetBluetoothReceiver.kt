package com.ytclean.pro.rider

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.ytclean.pro.data.AppPrefs
import com.ytclean.pro.player.PlaybackForegroundService

/**
 * Listens for Helmet Bluetooth / Intercom ACL connect & disconnect events.
 * Auto-resumes playback when the rider turns on their helmet headset,
 * and auto-pauses immediately when turned off.
 */
class HelmetBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val prefs = AppPrefs(context)
        if (!prefs.autoResumeOnHelmetBt) return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

        val savedTarget = prefs.helmetBluetoothName.trim()
        if (savedTarget.isNotEmpty()) {
            val deviceName = safeDeviceName(context, device)
            if (deviceName != null && !deviceName.contains(savedTarget, ignoreCase = true)) {
                return
            }
        }

        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val i = Intent(context, PlaybackForegroundService::class.java)
                    .setAction(PlaybackForegroundService.ACTION_PLAY)
                try {
                    context.startService(i)
                } catch (_: Throwable) {}
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val i = Intent(context, PlaybackForegroundService::class.java)
                    .setAction(PlaybackForegroundService.ACTION_PAUSE)
                try {
                    context.startService(i)
                } catch (_: Throwable) {}
            }
        }
    }

    private fun safeDeviceName(context: Context, device: BluetoothDevice?): String? {
        if (device == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return null
        }
        return try {
            device.name
        } catch (_: SecurityException) {
            null
        }
    }
}
