package com.rmc8.mionmobile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionLibrarySyncReport
import com.rmc8.mionmobile.shared.MionLibrarySyncService
import com.rmc8.mionmobile.shared.MionServerConfig
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import com.rmc8.mionmobile.shared.currentTimeMillis
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

internal data class MionSyncState(
    val lastSyncAtMs: Long,
    val listeningCursor: Long,
    val queueRemoteIds: List<Long>,
    val knownSubscriptions: Set<String>,
    val knownBookmarkKeys: Set<String>,
    val knownBookmarkNoteKeys: Set<String> = emptySet(),
    val knownPlaylistRemoteIds: Set<Long>,
    val knownPlaylistItemKeys: Set<String> = emptySet(),
    val knownPlaylistOrders: Map<Long, List<Long>> = emptyMap(),
    val pendingProgressEpisodeIds: Set<Long> = emptySet(),
    val knownFavoritePodcastUrls: Set<String> = emptySet(),
)

internal object MionSyncStateStore {
    private const val KEY_LIBRARY_LAST_SYNC_MS = "mion-library-last-sync-ms"
    private const val KEY_LISTENING_CURSOR = "mion-listening-cursor"
    private const val KEY_QUEUE_REMOTE_IDS = "mion-queue-remote-ids"
    private const val KEY_SUBSCRIPTIONS_BASELINE = "mion-subscriptions-baseline"
    private const val KEY_BOOKMARKS_BASELINE = "mion-bookmarks-baseline"
    private const val KEY_BOOKMARK_NOTES_BASELINE = "mion-bookmark-note-baseline"
    private const val KEY_PLAYLISTS_REMOTE_IDS = "mion-playlists-remote-ids"
    private const val KEY_PLAYLIST_ITEM_KEYS = "mion-playlist-item-keys"
    private const val KEY_PLAYLIST_ORDER_BASELINE = "mion-playlist-order-baseline"
    private const val KEY_PENDING_PROGRESS_IDS = "mion-pending-progress-episode-ids"
    private const val KEY_FAVORITE_PODCASTS_BASELINE = "mion-favorite-podcasts-baseline"
    private const val KEY_DEVICE_ID = "mion-device-id"

    fun read(prefs: SharedPreferences): MionSyncState = MionSyncState(
        lastSyncAtMs = prefs.getLong(KEY_LIBRARY_LAST_SYNC_MS, 0L),
        listeningCursor = prefs.getLong(KEY_LISTENING_CURSOR, 0L),
        queueRemoteIds = prefs.getString(KEY_QUEUE_REMOTE_IDS, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() },
        knownSubscriptions = prefs.getStringSet(KEY_SUBSCRIPTIONS_BASELINE, emptySet())?.toSet().orEmpty(),
        knownBookmarkKeys = prefs.getStringSet(KEY_BOOKMARKS_BASELINE, emptySet())?.toSet().orEmpty(),
        knownBookmarkNoteKeys = prefs.getStringSet(KEY_BOOKMARK_NOTES_BASELINE, emptySet())?.toSet().orEmpty(),
        knownPlaylistRemoteIds = prefs.getStringSet(KEY_PLAYLISTS_REMOTE_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet(),
        knownPlaylistItemKeys = prefs.getStringSet(KEY_PLAYLIST_ITEM_KEYS, emptySet())?.toSet().orEmpty(),
        knownPlaylistOrders = decodePlaylistOrders(prefs.getStringSet(KEY_PLAYLIST_ORDER_BASELINE, emptySet()).orEmpty()),
        pendingProgressEpisodeIds = prefs.getStringSet(KEY_PENDING_PROGRESS_IDS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet(),
        knownFavoritePodcastUrls = prefs.getStringSet(KEY_FAVORITE_PODCASTS_BASELINE, emptySet())
            ?.toSet()
            .orEmpty(),
    )

    fun write(prefs: SharedPreferences, syncStartedAt: Long, report: MionLibrarySyncReport) {
        prefs.edit()
            .putLong(KEY_LIBRARY_LAST_SYNC_MS, syncStartedAt)
            .putLong(KEY_LISTENING_CURSOR, report.listeningCursor)
            .putString(KEY_QUEUE_REMOTE_IDS, report.queueRemoteIds.joinToString(","))
            .putStringSet(KEY_SUBSCRIPTIONS_BASELINE, report.subscriptionBaseline.toHashSet())
            .putStringSet(KEY_BOOKMARKS_BASELINE, report.bookmarkBaseline.toHashSet())
            .putStringSet(KEY_BOOKMARK_NOTES_BASELINE, report.bookmarkNoteBaseline.toHashSet())
            .putStringSet(KEY_PLAYLISTS_REMOTE_IDS, report.playlistRemoteIds.map { it.toString() }.toHashSet())
            .putStringSet(KEY_PLAYLIST_ITEM_KEYS, report.playlistItemBaseline.toHashSet())
            .putStringSet(
                KEY_PLAYLIST_ORDER_BASELINE,
                report.playlistOrderBaseline.map { (playlistId, ids) ->
                    "$playlistId:${ids.joinToString(",")}"
                }.toHashSet(),
            )
            .putStringSet(KEY_PENDING_PROGRESS_IDS, report.pendingProgressEpisodeIds.map { it.toString() }.toHashSet())
            .putStringSet(KEY_FAVORITE_PODCASTS_BASELINE, report.favoritePodcastBaseline.toHashSet())
            .apply()
    }

    fun clear(prefs: SharedPreferences) {
        prefs.edit()
            .remove(KEY_LIBRARY_LAST_SYNC_MS)
            .remove(KEY_LISTENING_CURSOR)
            .remove(KEY_QUEUE_REMOTE_IDS)
            .remove(KEY_SUBSCRIPTIONS_BASELINE)
            .remove(KEY_BOOKMARKS_BASELINE)
            .remove(KEY_BOOKMARK_NOTES_BASELINE)
            .remove(KEY_PLAYLISTS_REMOTE_IDS)
            .remove(KEY_PLAYLIST_ITEM_KEYS)
            .remove(KEY_PLAYLIST_ORDER_BASELINE)
            .remove(KEY_PENDING_PROGRESS_IDS)
            .remove(KEY_FAVORITE_PODCASTS_BASELINE)
            .apply()
    }

    fun deviceId(prefs: SharedPreferences): String =
        prefs.getString(KEY_DEVICE_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE_ID, it).apply() }
}

private fun decodePlaylistOrders(raw: Set<String>): Map<Long, List<Long>> = buildMap {
    for (entry in raw) {
        val separator = entry.indexOf(':')
        if (separator <= 0) continue
        val playlistId = entry.substring(0, separator).toLongOrNull() ?: continue
        val ids = entry.substring(separator + 1)
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }
        put(playlistId, ids)
    }
}

internal object MionSyncRunner {
    suspend fun sync(
        prefs: SharedPreferences,
        librarySync: MionLibrarySyncService,
        config: MionServerConfig,
    ): Result<MionLibrarySyncReport> {
        val syncStartedAt = currentTimeMillis()
        val state = MionSyncStateStore.read(prefs)
        val result = librarySync.sync(
            config = config,
            lastSyncAtMs = state.lastSyncAtMs,
            listeningCursor = state.listeningCursor,
            queueRemoteIds = state.queueRemoteIds,
            knownSubscriptions = state.knownSubscriptions,
            knownBookmarkKeys = state.knownBookmarkKeys,
            knownBookmarkNoteKeys = state.knownBookmarkNoteKeys,
            knownPlaylistRemoteIds = state.knownPlaylistRemoteIds,
            knownPlaylistItemKeys = state.knownPlaylistItemKeys,
            knownPlaylistOrders = state.knownPlaylistOrders,
            pendingProgressEpisodeIds = state.pendingProgressEpisodeIds,
            knownFavoriteUrls = state.knownFavoritePodcastUrls,
            deviceId = MionSyncStateStore.deviceId(prefs),
        )
        result.onSuccess { report ->
            MionSyncStateStore.write(prefs, syncStartedAt, report)
        }
        return result
    }
}

internal object SyncRetryPolicy {
    fun shouldRetryImmediately(error: Throwable?): Boolean {
        val ex = error as? MionException ?: return true
        return when (ex.code) {
            MionErrorCode.NETWORK_ERROR,
            MionErrorCode.TIMEOUT,
            MionErrorCode.TLS_ERROR,
            MionErrorCode.CLEARTEXT_HTTP_BLOCKED,
            MionErrorCode.UNKNOWN,
            -> true
            MionErrorCode.HTTP_ERROR -> {
                val status = ex.httpStatus ?: return true
                status == 408 || status == 429 || status >= 500
            }
            else -> false
        }
    }
}

object MionBackgroundSync {
    const val PREF_ENABLED = "mion-background-sync"
    const val PREF_WIFI_ONLY = "mion-background-sync-wifi"
    const val PREF_INTERVAL_MINUTES = "mion-background-sync-minutes"
    const val MIN_INTERVAL_MINUTES = 15
    const val DEFAULT_INTERVAL_MINUTES = 360
    const val IMMEDIATE_WORK_NAME = "mion-immediate-sync"
    private const val WORK_NAME = "mion-periodic-sync"

    fun apply(context: Context, enabled: Boolean, wifiOnly: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            workManager.cancelUniqueWork(IMMEDIATE_WORK_NAME)
            BackgroundFailureNotifier.clearMionFailure(context)
            return
        }
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        val intervalMinutes = prefs.getInt(PREF_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES)
            .coerceAtLeast(MIN_INTERVAL_MINUTES)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<MionSyncWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun scheduleImmediateRetry(context: Context) {
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PREF_ENABLED, false)) return
        val serverUrl = prefs.getString("mion-server-url", "").orEmpty().trim()
        val apiKey = prefs.getString("mion-api-key", "").orEmpty().trim()
        if (serverUrl.isEmpty() || apiKey.isEmpty()) return
        enqueueImmediateRetry(context, prefs.getBoolean(PREF_WIFI_ONLY, true))
    }

    fun shouldRetryImmediately(error: Throwable?): Boolean =
        SyncRetryPolicy.shouldRetryImmediately(error)

    internal fun enqueueImmediateRetry(context: Context, wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<MionSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }
}

class MionSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return Result.success()
        val config = MionServerConfig(
            baseUrl = prefs.getString("mion-server-url", "").orEmpty().trim(),
            apiKey = prefs.getString("mion-api-key", "").orEmpty().trim(),
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
            deviceId = MionSyncStateStore.deviceId(prefs),
        )
        if (!config.isValid) return Result.success()

        val repository = LibraryRepository(
            store = createPlatformStore(File(applicationContext.filesDir, "mionmobile.db").absolutePath),
            fetcher = createRssFetcher(defaultUserAgent()),
        )
        repository.load()
        val librarySync = MionLibrarySyncService(repository, AndroidMionClient())
        return MionSyncRunner.sync(prefs, librarySync, config).fold(
            onSuccess = {
                BackgroundFailureNotifier.clearMionFailure(applicationContext)
                BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_MION, true)
                Result.success()
            },
            onFailure = { error ->
                Log.w(TAG, "Mion background sync failed: ${error.message ?: error::class.simpleName}", error)
                BackgroundStatus.record(applicationContext, BackgroundStatus.TASK_MION, false)
                val retryable = MionBackgroundSync.shouldRetryImmediately(error)
                if (!retryable) {
                    BackgroundFailureNotifier.notifyMionFailure(applicationContext)
                }
                if (retryable) Result.retry() else Result.failure()
            },
        )
    }

    private companion object {
        const val TAG = "MionSyncWorker"
    }
}

class MionSyncRetryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RETRY) return
        BackgroundFailureNotifier.clearMionFailure(context)
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        MionBackgroundSync.enqueueImmediateRetry(
            context = context,
            wifiOnly = prefs.getBoolean(MionBackgroundSync.PREF_WIFI_ONLY, true),
        )
    }

    companion object {
        const val ACTION_RETRY = "com.rmc8.mionmobile.MION_RETRY"
    }
}
