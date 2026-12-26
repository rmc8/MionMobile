package com.rmc8.mionmobile

import android.app.Application
import com.rmc8.mionmobile.ui.formatErrorMessage
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.buildMionMediaUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

internal class DownloadController(
    private val application: Application,
    private val repository: LibraryRepository,
    private val scope: CoroutineScope,
    private val settings: MionSettingsStore,
    private val onMessage: (String) -> Unit,
) {
    private val downloadsDir = File(application.filesDir, "downloads")
    private val downloadJobs = mutableMapOf<Long, Job>()

    private val _downloads = MutableStateFlow<Map<Long, DownloadRecord>>(emptyMap())
    val downloads: StateFlow<Map<Long, DownloadRecord>> = _downloads.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadingIds: StateFlow<Set<Long>> = _downloadingIds.asStateFlow()

    private val _pausedDownloadIds = MutableStateFlow<Set<Long>>(emptySet())
    val pausedDownloadIds: StateFlow<Set<Long>> = _pausedDownloadIds.asStateFlow()

    fun refreshDownloads() {
        scope.launch {
            _downloads.value = repository.downloads().associateBy { it.episodeId }
        }
    }

    fun localAudioPath(episodeId: Long): String? =
        _downloads.value[episodeId]?.localPath?.takeIf { File(it).exists() }

    fun enforceDownloadLimits() {
        scope.launch {
            DownloadRetention.apply(
                context = application,
                repository = repository,
                maxCount = settings.downloadLimitCount.value,
                maxMb = settings.downloadLimitMb.value,
            )
            refreshDownloads()
        }
    }

    fun maybeAutoDeletePlayedDownload(episodeId: Long) {
        if (!settings.autoDeletePlayed.value) return
        val existing = _downloads.value[episodeId] ?: return
        EpisodeDownloader.deleteFile(existing.localPath)
        DownloadNotifier.cancel(application, episodeId)
        scope.launch {
            repository.deleteDownload(episodeId)
            refreshDownloads()
        }
    }

    fun toggleDownload(episode: Episode) {
        val existing = _downloads.value[episode.id]
        if (existing != null) {
            EpisodeDownloader.deleteFile(existing.localPath)
            DownloadNotifier.cancel(application, episode.id)
            scope.launch {
                repository.deleteDownload(episode.id)
                refreshDownloads()
                onMessage(application.getString(R.string.msg_download_deleted))
            }
            return
        }
        if (episode.id in _downloadingIds.value) {
            downloadJobs.remove(episode.id)?.cancel()
            _downloadingIds.value = _downloadingIds.value - episode.id
            _pausedDownloadIds.value = _pausedDownloadIds.value + episode.id
            DownloadNotifier.cancel(application, episode.id)
            return
        }
        if (episode.id in _pausedDownloadIds.value) {
            _pausedDownloadIds.value = _pausedDownloadIds.value - episode.id
        }
        DownloadNotifier.ensureChannel(application)
        DownloadNotifier.progress(application, episode.id, episode.title, 0)
        _downloadingIds.value = _downloadingIds.value + episode.id
        val job = scope.launch {
            var lastPercent = -1
            try {
                val prefs = application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
                val mionBaseUrl = prefs.getString("mion-server-url", "").orEmpty().trim()
                val mionApiKey = prefs.getString("mion-api-key", "").orEmpty().trim()
                val remoteId = repository.episodeRemoteId(episode.id)
                val mionUrl = if (mionBaseUrl.isNotEmpty() && mionApiKey.isNotEmpty() && remoteId != null) {
                    buildMionMediaUrl(mionBaseUrl, remoteId)
                } else {
                    null
                }
                val networkOptions = ConnectionSettings.load(prefs).toNetworkOptions()
                val (path, size) = EpisodeDownloader.download(
                    downloadsDir = downloadsDir,
                    episodeId = episode.id,
                    audioUrl = mionUrl ?: episode.audioUrl,
                    networkOptions = networkOptions,
                    mionBaseUrl = mionBaseUrl,
                    mionApiKey = mionApiKey,
                    onProgress = { downloaded, total ->
                        if (total > 0L) {
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent >= lastPercent + 5 || percent == 100) {
                                lastPercent = percent
                                DownloadNotifier.progress(application, episode.id, episode.title, percent)
                            }
                        }
                    },
                )
                repository.saveDownload(episode.id, path, size)
                DownloadNotifier.complete(application, episode.id, episode.title)
                refreshDownloads()
                onMessage(application.getString(R.string.msg_downloaded, episode.title))
                DownloadRetention.apply(
                    context = application,
                    repository = repository,
                    maxCount = settings.downloadLimitCount.value,
                    maxMb = settings.downloadLimitMb.value,
                )
                refreshDownloads()
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                DownloadNotifier.failed(application, episode.id, episode.title)
                onMessage(formatErrorMessage(application, err, R.string.error_network))
            } finally {
                downloadJobs.remove(episode.id)
                _downloadingIds.value = _downloadingIds.value - episode.id
            }
        }
        downloadJobs[episode.id] = job
    }

    fun clearAllDownloads() {
        downloadJobs.values.forEach { it.cancel() }
        downloadJobs.clear()
        _downloadingIds.value = emptySet()
        _pausedDownloadIds.value = emptySet()
        val current = _downloads.value.values.toList()
        EpisodeDownloader.clearDir(downloadsDir)
        scope.launch {
            current.forEach { repository.deleteDownload(it.episodeId) }
            refreshDownloads()
            onMessage(application.getString(R.string.msg_downloads_cleared))
        }
    }
}
