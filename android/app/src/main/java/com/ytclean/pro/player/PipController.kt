package com.ytclean.pro.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import com.ytclean.pro.R

object PipController {
    const val ACTION_PIP_PREV = "com.ytclean.pro.PIP_PREV"
    const val ACTION_PIP_TOGGLE = "com.ytclean.pro.PIP_TOGGLE"
    const val ACTION_PIP_NEXT = "com.ytclean.pro.PIP_NEXT"

    fun buildParams(activity: Activity, isPlaying: Boolean): PictureInPictureParams {
        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(activity, R.drawable.ic_prev),
                "Lùi",
                "Lùi bài",
                PendingIntent.getBroadcast(
                    activity, 101, Intent(ACTION_PIP_PREV).setPackage(activity.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            ),
            RemoteAction(
                Icon.createWithResource(activity, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                if (isPlaying) "Tạm dừng" else "Phát",
                "Phát hoặc tạm dừng",
                PendingIntent.getBroadcast(
                    activity, 102, Intent(ACTION_PIP_TOGGLE).setPackage(activity.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            ),
            RemoteAction(
                Icon.createWithResource(activity, R.drawable.ic_next),
                "Tiếp",
                "Qua bài",
                PendingIntent.getBroadcast(
                    activity, 103, Intent(ACTION_PIP_NEXT).setPackage(activity.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(false)
        }
        return builder.build()
    }

    fun enterPip(activity: Activity, isPlaying: Boolean) {
        try {
            activity.enterPictureInPictureMode(buildParams(activity, isPlaying))
        } catch (_: Throwable) {
        }
    }
}
