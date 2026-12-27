package com.ytclean.pro.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.ytclean.pro.R
import com.ytclean.pro.ui.MainActivity
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

interface MediaControlCallback {
    fun onMediaPlay()
    fun onMediaPause()
    fun onMediaNext()
    fun onMediaPrev()
    fun onMediaStop()
    fun onMediaSeekTo(positionMs: Long) {}
}

/**
 * Foreground mediaPlayback service holding MediaSessionCompat & PARTIAL_WAKE_LOCK
 * so YouTube / YT Music audio runs uninterrupted with screen off, lock-screen controls,
 * steering-wheel/helmet Bluetooth AVRCP buttons, and notification actions.
 */
class PlaybackForegroundService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): PlaybackForegroundService = this@PlaybackForegroundService
    }

    private val binder = LocalBinder()
    private lateinit var mediaSession: MediaSessionCompat
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val lockHandler = Handler(Looper.getMainLooper())
    private val releaseLocksRunnable = Runnable {
        if (!isPlaying) {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    var controlCallback: MediaControlCallback? = null

    private var currentTitle = "YT Clean Pro"
    private var currentChannel = "Sẵn sàng phát nền"
    private var currentVideoId = ""
    private var currentArtwork: Bitmap? = null
    private var lastArtVideoId = ""
    private val artExecutor = Executors.newSingleThreadExecutor()
    private var isPlaying = false
    private var currentPositionMs = 0L
    private var currentDurationMs = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "YTCleanProSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { controlCallback?.onMediaPlay() }
                override fun onPause() { controlCallback?.onMediaPause() }
                override fun onSkipToNext() { controlCallback?.onMediaNext() }
                override fun onSkipToPrevious() { controlCallback?.onMediaPrev() }
                override fun onStop() { controlCallback?.onMediaStop() }
                override fun onSeekTo(pos: Long) { controlCallback?.onMediaSeekTo(pos) }
            })
            isActive = true
        }

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "YTCleanPro::BgAudioLock").apply {
            setReferenceCounted(false)
        }
        try {
            val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "YTCleanPro::BgWifiLock").apply {
                setReferenceCounted(false)
            }
        } catch (_: Throwable) {}
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        when (intent?.action) {
            ACTION_PLAY -> controlCallback?.onMediaPlay()
            ACTION_PAUSE -> controlCallback?.onMediaPause()
            ACTION_NEXT -> controlCallback?.onMediaNext()
            ACTION_PREV -> controlCallback?.onMediaPrev()
            ACTION_STOP -> {
                controlCallback?.onMediaStop()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startOrUpdateForeground()
        }
        return START_STICKY
    }

    fun updatePlaybackState(
        playing: Boolean,
        title: String,
        channel: String,
        positionMs: Long,
        durationMs: Long,
        videoId: String = ""
    ) {
        isPlaying = playing
        currentTitle = title.ifBlank { "YT Clean Pro" }
        currentChannel = channel.ifBlank { "YouTube" }
        currentPositionMs = positionMs.coerceAtLeast(0L)
        currentDurationMs = durationMs.coerceAtLeast(0L)
        if (videoId.isNotBlank() && videoId != lastArtVideoId) {
            currentVideoId = videoId
            fetchArtworkAsync(videoId)
        }

        if (playing) {
            lockHandler.removeCallbacks(releaseLocksRunnable)
            if (wakeLock?.isHeld != true) wakeLock?.acquire(6 * 60 * 60 * 1000L)
            if (wifiLock?.isHeld != true) wifiLock?.acquire()
        } else {
            // Keep CPU & Wi-Fi awake for 30s across transient buffering / track transitions!
            lockHandler.removeCallbacks(releaseLocksRunnable)
            lockHandler.postDelayed(releaseLocksRunnable, 30_000L)
        }

        val stateBuilder = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_SEEK_TO or
                    PlaybackStateCompat.ACTION_STOP
            )
            .setState(
                if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                currentPositionMs,
                if (playing) 1.0f else 0.0f
            )
        mediaSession.setPlaybackState(stateBuilder.build())

        publishMetadata()
        startOrUpdateForeground()
    }

    private fun publishMetadata() {
        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentChannel)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, currentDurationMs)
        currentArtwork?.let { bmp ->
            metaBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bmp)
        }
        mediaSession.setMetadata(metaBuilder.build())
    }

    private fun fetchArtworkAsync(vid: String) {
        lastArtVideoId = vid
        artExecutor.execute {
            var bmp: Bitmap? = null
            for (variant in arrayOf("maxresdefault.jpg", "mqdefault.jpg")) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL("https://i.ytimg.com/vi/$vid/$variant").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 3000
                        readTimeout = 3000
                    }
                    if (conn.responseCode == 200) {
                        bmp = BitmapFactory.decodeStream(conn.inputStream)
                        if (bmp != null) break
                    }
                } catch (_: Throwable) {
                } finally {
                    conn?.disconnect()
                }
            }
            if (bmp != null && lastArtVideoId == vid) {
                lockHandler.post {
                    currentArtwork = bmp
                    publishMetadata()
                    startOrUpdateForeground()
                }
            }
        }
    }

    private fun startOrUpdateForeground() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Throwable) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPi = serviceActionPi(ACTION_PREV, 1)
        val togglePi = serviceActionPi(if (isPlaying) ACTION_PAUSE else ACTION_PLAY, 2)
        val nextPi = serviceActionPi(ACTION_NEXT, 3)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(currentTitle)
            .setContentText(currentChannel)
            .setContentIntent(contentPi)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(R.drawable.ic_prev, "Lùi", prevPi)
            .addAction(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) "Tạm dừng" else "Phát",
                togglePi
            )
            .addAction(R.drawable.ic_next, "Tiếp", nextPi)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        currentArtwork?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun serviceActionPi(action: String, reqCode: Int): PendingIntent {
        val i = Intent(this, PlaybackForegroundService::class.java).setAction(action)
        return PendingIntent.getService(
            this, reqCode, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun stopForegroundCompat() {
        lockHandler.removeCallbacks(releaseLocksRunnable)
        if (wakeLock?.isHeld == true) wakeLock?.release()
        if (wifiLock?.isHeld == true) wifiLock?.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        lockHandler.removeCallbacks(releaseLocksRunnable)
        if (wakeLock?.isHeld == true) wakeLock?.release()
        if (wifiLock?.isHeld == true) wifiLock?.release()
        artExecutor.shutdownNow()
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "yt_clean_playback_channel"
        const val NOTIF_ID = 4001
        const val ACTION_PLAY = "com.ytclean.pro.ACTION_PLAY"
        const val ACTION_PAUSE = "com.ytclean.pro.ACTION_PAUSE"
        const val ACTION_NEXT = "com.ytclean.pro.ACTION_NEXT"
        const val ACTION_PREV = "com.ytclean.pro.ACTION_PREV"
        const val ACTION_STOP = "com.ytclean.pro.ACTION_STOP"
    }
}
