package com.rmc8.mionmobile

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal object DownloadNotifier {
    private const val CHANNEL_ID = "downloads"
    private const val ID_BASE = 2000

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    fun progress(context: Context, episodeId: Long, title: String, percent: Int) {
        notify(
            context,
            episodeId,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.download_in_progress))
                .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent(context))
                .build(),
        )
    }

    fun complete(context: Context, episodeId: Long, title: String) {
        notify(
            context,
            episodeId,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.download_complete_notif))
                .setAutoCancel(true)
                .setContentIntent(openIntent(context))
                .build(),
        )
    }

    fun failed(context: Context, episodeId: Long, title: String) {
        notify(
            context,
            episodeId,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.download_failed_notif))
                .setAutoCancel(true)
                .setContentIntent(openIntent(context))
                .build(),
        )
    }

    fun cancel(context: Context, episodeId: Long) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId(episodeId)) }
    }

    private fun notify(context: Context, episodeId: Long, notification: android.app.Notification) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(episodeId), notification) }
    }

    private fun notificationId(episodeId: Long): Int = ID_BASE + (episodeId % 1_000_000L).toInt()

    private fun openIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
