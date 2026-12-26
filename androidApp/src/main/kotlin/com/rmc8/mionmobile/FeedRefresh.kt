package com.rmc8.mionmobile

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import java.io.File
import java.util.concurrent.TimeUnit

object FeedRefreshScheduler {
    const val PREF_KEY = "mion-feed-refresh-minutes"
    const val MIN_INTERVAL_MINUTES = 15
    private const val WORK_NAME = "feed-auto-refresh"

    fun apply(context: Context, intervalMinutes: Int) {
        val workManager = WorkManager.getInstance(context)
        if (intervalMinutes <= 0) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .build()
        val request = PeriodicWorkRequestBuilder<FeedRefreshWorker>(
            intervalMinutes.coerceAtLeast(MIN_INTERVAL_MINUTES).toLong(),
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class FeedRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (prefs.getInt(FeedRefreshScheduler.PREF_KEY, 0) <= 0) return Result.success()
        val repository = LibraryRepository(
            store = createPlatformStore(File(applicationContext.filesDir, "mionmobile.db").absolutePath),
            fetcher = createRssFetcher(defaultUserAgent()),
        )
        repository.load()
        repository.refreshAllPodcasts()
        BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_FEED_REFRESH, true)
        MionWidgetProvider.updateAll(applicationContext)
        return Result.success()
    }
}
