package com.rmc8.mionmobile

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import com.rmc8.mionmobile.shared.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

object NewEpisodeScheduler {
    private const val WORK_NAME = "new-episode-check"

    fun apply(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<NewEpisodeWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class NewEpisodeWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("mion-new-episode-notify", false)) return Result.success()
        val repository = LibraryRepository(
            store = createPlatformStore(File(applicationContext.filesDir, "mionmobile.db").absolutePath),
            fetcher = createRssFetcher(defaultUserAgent()),
        )
        repository.load()
        val now = currentTimeMillis()
        val lastCheck = prefs.getLong("mion-new-episode-last-check", now - 24L * 60 * 60 * 1000)
        for (podcast in repository.podcasts.value) {
            runCatching { repository.addPodcast(podcast.feedUrl) }
        }
        val recent = repository.recentEpisodes(limit = 60, offset = 0)
        val downloaded = repository.downloads().mapTo(mutableSetOf()) { it.episodeId }
        val fresh = recent.filter {
            it.episode.publishedAt > lastCheck && !it.completed && it.episode.id !in downloaded
        }
        prefs.edit().putLong("mion-new-episode-last-check", now).apply()
        BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_NEW_EPISODES, true)
        MionWidgetProvider.updateAll(applicationContext)
        if (fresh.isEmpty()) return Result.success()
        val first = fresh.first().episode
        NewEpisodeNotifier.show(applicationContext, first.id, first.title, fresh.size)
        return Result.success()
    }
}

object NewEpisodeNotifier {
    const val CHANNEL_ID = "new_episodes"
    const val NOTIFICATION_ID = 3001
    const val EXTRA_EPISODE_ID = "episode_id"

    fun show(context: Context, episodeId: Long, title: String, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.nav_new),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        fun action(action: String, labelRes: Int, requestCode: Int): NotificationCompat.Action {
            val intent = Intent(context, NewEpisodeActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_EPISODE_ID, episodeId)
            val pending = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Action(0, context.getString(labelRes), pending)
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mion_mark)
            .setContentTitle(context.getString(R.string.nav_new))
            .setContentText(context.getString(R.string.new_episode_text, count, title))
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(action(NewEpisodeActionReceiver.ACTION_DOWNLOAD, R.string.download_save, 1))
            .addAction(action(NewEpisodeActionReceiver.ACTION_ENQUEUE, R.string.queue_add, 2))
            .addAction(action(NewEpisodeActionReceiver.ACTION_MARK_PLAYED, R.string.episode_mark_completed, 3))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}

class NewEpisodeActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val episodeId = intent.getLongExtra(NewEpisodeNotifier.EXTRA_EPISODE_ID, -1L)
        if (episodeId <= 0L) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = LibraryRepository(
                    store = createPlatformStore(File(context.filesDir, "mionmobile.db").absolutePath),
                    fetcher = createRssFetcher(defaultUserAgent()),
                )
                repository.load()
                when (intent.action) {
                    ACTION_DOWNLOAD -> {
                        val episode = repository.episodeView(episodeId)?.episode
                        if (episode != null) {
                            val (path, size) = EpisodeDownloader.download(
                                File(context.filesDir, "downloads"),
                                episode.id,
                                episode.audioUrl,
                            )
                            repository.saveDownload(episode.id, path, size)
                        }
                    }

                    ACTION_ENQUEUE -> repository.enqueue(episodeId)

                    ACTION_MARK_PLAYED -> {
                        val view = repository.episodeView(episodeId)
                        repository.setEpisodeCompleted(
                            episodeId = episodeId,
                            completed = true,
                            durationMs = (view?.episode?.durationSeconds ?: 0L) * 1000L,
                        )
                    }
                }
                NotificationManagerCompat.from(context).cancel(NewEpisodeNotifier.NOTIFICATION_ID)
            } catch (_: Throwable) {
                // Keep the notification so the user can retry.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DOWNLOAD = "com.rmc8.mionmobile.NOTIF_DOWNLOAD"
        const val ACTION_ENQUEUE = "com.rmc8.mionmobile.NOTIF_ENQUEUE"
        const val ACTION_MARK_PLAYED = "com.rmc8.mionmobile.NOTIF_MARK_PLAYED"
    }
}
