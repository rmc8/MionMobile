package com.rmc8.mionmobile

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rmc8.mionmobile.shared.currentTimeMillis

data class BackgroundStatusSnapshot(
    val success: Boolean?,
    val timestampMs: Long,
)

data class BackgroundStatusItem(
    val labelRes: Int,
    val snapshot: BackgroundStatusSnapshot,
)

object BackgroundStatus {
    const val TASK_MION = "mion"
    const val TASK_GPODDER = "gpodder"
    const val TASK_FEED_REFRESH = "feed_refresh"
    const val TASK_NEW_EPISODES = "new_episodes"

    fun record(context: Context, task: String, success: Boolean) =
        record(prefs(context), task, success)

    fun record(prefs: SharedPreferences, task: String, success: Boolean) {
        prefs.edit()
            .putBoolean("bg-status-$task-ok", success)
            .putLong("bg-status-$task-at", currentTimeMillis())
            .apply()
    }

    fun read(context: Context, task: String): BackgroundStatusSnapshot = read(prefs(context), task)

    fun read(prefs: SharedPreferences, task: String): BackgroundStatusSnapshot {
        val at = prefs.getLong("bg-status-$task-at", 0L)
        val success = if (at > 0L) prefs.getBoolean("bg-status-$task-ok", false) else null
        return BackgroundStatusSnapshot(success, at)
    }

    fun readAll(context: Context): List<BackgroundStatusItem> = readAll(prefs(context))

    fun readAll(prefs: SharedPreferences): List<BackgroundStatusItem> = listOf(
        BackgroundStatusItem(R.string.settings_mion_server, read(prefs, TASK_MION)),
        BackgroundStatusItem(R.string.settings_gpodder_title, read(prefs, TASK_GPODDER)),
        BackgroundStatusItem(R.string.settings_feed_auto_refresh, read(prefs, TASK_FEED_REFRESH)),
        BackgroundStatusItem(R.string.settings_new_episode_notify, read(prefs, TASK_NEW_EPISODES)),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
}

object BackgroundFailureNotifier {
    const val CHANNEL_MION = "mion_sync"
    const val NOTIFICATION_MION = 1002

    fun clearMionFailure(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_MION) }
    }

    fun notifyMionFailure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MION,
                context.getString(R.string.settings_mion_server),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val retryIntent = PendingIntent.getBroadcast(
            context,
            1003,
            Intent(context, MionSyncRetryReceiver::class.java).setAction(MionSyncRetryReceiver.ACTION_RETRY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openIntent = PendingIntent.getActivity(
            context,
            1004,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MION)
            .setSmallIcon(R.drawable.ic_cloud_check)
            .setContentTitle(context.getString(R.string.settings_mion_server))
            .setContentText(context.getString(R.string.settings_mion_sync_failed))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.settings_mion_sync_subs), retryIntent)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_MION, notification) }
    }
}
