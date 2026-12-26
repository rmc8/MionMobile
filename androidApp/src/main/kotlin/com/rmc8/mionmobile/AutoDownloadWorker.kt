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

object AutoDownloadScheduler {
    private const val WORK_NAME = "auto-download-periodic"

    fun apply(context: Context, enabled: Boolean, wifiOnly: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AutoDownloadWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class AutoDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("mion-auto-download", false)) return Result.success()
        DownloadNotifier.ensureChannel(applicationContext)
        val repository = LibraryRepository(
            store = createPlatformStore(File(applicationContext.filesDir, "mionmobile.db").absolutePath),
            fetcher = createRssFetcher(defaultUserAgent()),
        )
        repository.load()
        val recent = repository.recentEpisodes(limit = 150, offset = 0)
        val existing = repository.downloads().mapTo(mutableSetOf()) { it.episodeId }
        val downloadsDir = File(applicationContext.filesDir, "downloads")
        val perPodcast = mutableMapOf<Long, Int>()
        var downloadedAny = false

        for (item in recent) {
            val episode = item.episode
            if (item.completed || episode.id in existing) continue
            val count = perPodcast[episode.podcastId] ?: 0
            if (count >= 1) continue
            perPodcast[episode.podcastId] = count + 1
            val result = runCatching {
                EpisodeDownloader.download(downloadsDir, episode.id, episode.audioUrl)
            }
            result.onSuccess { (path, size) ->
                repository.saveDownload(episode.id, path, size)
                downloadedAny = true
                DownloadNotifier.complete(applicationContext, episode.id, episode.title)
            }.onFailure {
                DownloadNotifier.failed(applicationContext, episode.id, episode.title)
            }
        }
        DownloadRetention.apply(
            context = applicationContext,
            repository = repository,
            maxCount = prefs.getInt("mion-download-limit-count", 0),
            maxMb = prefs.getInt("mion-download-limit-mb", 0),
        )
        return Result.success()
    }
}
