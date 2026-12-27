package com.rmc8.mionmobile

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rmc8.mionmobile.shared.AndroidGpodderClient
import com.rmc8.mionmobile.shared.GpodderServerConfig
import com.rmc8.mionmobile.shared.GpodderSyncService
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import com.rmc8.mionmobile.shared.currentTimeMillis
import java.io.File
import java.util.concurrent.TimeUnit

object GpodderBackgroundSync {
    private const val WORK_NAME = "gpodder-periodic-sync"

    fun apply(context: Context, enabled: Boolean, wifiOnly: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<GpodderSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class GpodderSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("mion-gpodder-background-sync", false)) return Result.success()
        val url = prefs.getString("gpodder-server-url", "").orEmpty().trim()
        val username = prefs.getString("gpodder-username", "").orEmpty().trim()
        val secret = prefs.getString("gpodder-secret", "").orEmpty().trim()
        val deviceId = prefs.getString("gpodder-device-id", "mionmobile").orEmpty()
        val config = GpodderServerConfig(
            baseUrl = url,
            username = username,
            secret = secret,
            deviceId = deviceId,
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
        )
        if (!config.isValid) return Result.success()

        val repository = LibraryRepository(
            store = createPlatformStore(File(applicationContext.filesDir, "mionmobile.db").absolutePath),
            fetcher = createRssFetcher(defaultUserAgent()),
        )
        repository.load()
        val service = GpodderSyncService(repository, AndroidGpodderClient())
        val known = prefs.getString("gpodder-known-subscriptions", "").orEmpty()
            .split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val lastSyncAt = prefs.getLong("gpodder-last-sync-ms", 0L)
        val (subscriptionCursor, actionCursor) = migrateLegacyGpodderCursor(prefs)
        val knownFavorites = prefs.getStringSet("gpodder-favorites-baseline", emptySet())?.toSet().orEmpty()
        val pendingAdds = prefs.getStringSet("gpodder-pending-subscription-adds", emptySet())?.toSet().orEmpty()
        val syncStartedAt = currentTimeMillis()
        return service.sync(
            config,
            lastSyncAt,
            known,
            subscriptionCursorSeconds = subscriptionCursor,
            actionCursorSeconds = actionCursor,
            knownFavorites = knownFavorites,
            pendingSubscriptionAdds = pendingAdds,
        ).fold(
            onSuccess = { report ->
                NotificationManagerCompat.from(applicationContext).cancel(NOTIFICATION_ID)
                prefs.edit()
                    .putString("gpodder-known-subscriptions", report.knownSubscriptions.sorted().joinToString("\n"))
                    .putLong("gpodder-last-sync-ms", syncStartedAt)
                    .putLong("gpodder-subscription-cursor", report.subscriptionCursorSeconds)
                    .putLong("gpodder-action-cursor", report.actionCursorSeconds)
                    .putStringSet("gpodder-favorites-baseline", report.favoriteBaseline.toSet())
                    .putStringSet("gpodder-pending-subscription-adds", report.pendingSubscriptionAdds.toSet())
                    .apply()
                BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_GPODDER, true)
                Result.success()
            },
            onFailure = { error ->
                Log.w("GpodderSyncWorker", "gPodder background sync failed: ${error.message ?: error::class.simpleName}", error)
                BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_GPODDER, false)
                if (SyncRetryPolicy.shouldRetryImmediately(error)) {
                    Result.retry()
                } else {
                    notifyFailure()
                    Result.failure()
                }
            },
        )
    }

    private fun notifyFailure() {
        val context = applicationContext
        val channelId = "gpodder_sync"
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(channelId, context.getString(R.string.settings_gpodder_title), NotificationManager.IMPORTANCE_LOW),
        )
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val retryIntent = PendingIntent.getBroadcast(
            context,
            1001,
            Intent(context, GpodderSyncRetryReceiver::class.java).setAction(GpodderSyncRetryReceiver.ACTION_RETRY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openIntent = PendingIntent.getActivity(
            context,
            1002,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_cloud_check)
            .setContentTitle(context.getString(R.string.settings_gpodder_title))
            .setContentText(context.getString(R.string.settings_gpodder_sync_failed))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.settings_gpodder_sync), retryIntent)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        const val NOTIFICATION_ID = 1001
    }
}

class GpodderSyncRetryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RETRY) return
        NotificationManagerCompat.from(context).cancel(GpodderSyncWorker.NOTIFICATION_ID)
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        val wifiOnly = prefs.getBoolean("mion-gpodder-wifi-only", true)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = androidx.work.OneTimeWorkRequestBuilder<GpodderSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    companion object {
        const val ACTION_RETRY = "com.rmc8.mionmobile.GPODDER_RETRY"
    }
}
