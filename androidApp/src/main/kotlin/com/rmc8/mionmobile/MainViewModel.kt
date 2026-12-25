package com.rmc8.mionmobile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.BookmarkView
import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.ListeningStatsSummary
import com.rmc8.mionmobile.shared.OpmlCodec
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.Playlist
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastFolder
import com.rmc8.mionmobile.shared.PodcastPlaybackSettings
import com.rmc8.mionmobile.shared.QueueItemView
import com.rmc8.mionmobile.shared.RecentEpisode
import com.rmc8.mionmobile.shared.YearReviewSummary
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createPodcastDirectory
import com.rmc8.mionmobile.shared.createRssFetcher
import com.rmc8.mionmobile.shared.currentTimeMillis
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.ThemeMode
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(
        store = createPlatformStore(File(application.filesDir, "mionmobile.db").absolutePath),
        fetcher = createRssFetcher(),
    )
    private val directory = createPodcastDirectory()

    val podcasts: StateFlow<List<Podcast>> = repository.podcasts

    private val mionSync = MionSyncManager(
        context = application,
        scope = viewModelScope,
        repository = repository,
        podcasts = podcasts,
        onLibraryChanged = {
            refreshStats()
            refreshRecentEpisodes()
        },
    )
    val mionServerUrl: StateFlow<String> = mionSync.serverUrl
    val mionApiKey: StateFlow<String> = mionSync.apiKey
    val mionTesting: StateFlow<Boolean> = mionSync.testing
    val mionSyncing: StateFlow<Boolean> = mionSync.syncing
    val mionConnectionStatus: StateFlow<String?> = mionSync.connectionStatus

    private val gpodderSync = GpodderSyncManager(
        context = application,
        scope = viewModelScope,
        repository = repository,
        onLibraryChanged = {
            refreshStats()
            refreshRecentEpisodes()
            refreshHistory()
        },
    )
    val gpodderServerUrl: StateFlow<String> = gpodderSync.serverUrl
    val gpodderUsername: StateFlow<String> = gpodderSync.username
    val gpodderSecret: StateFlow<String> = gpodderSync.secret
    val gpodderDeviceId: StateFlow<String> = gpodderSync.deviceId
    val gpodderSyncing: StateFlow<Boolean> = gpodderSync.syncing
    val gpodderStatus: StateFlow<String?> = gpodderSync.status

    private val appPrefs = application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)

    private val _connectionSettings = MutableStateFlow(ConnectionSettings.load(appPrefs))
    val connectionSettings: StateFlow<ConnectionSettings> = _connectionSettings.asStateFlow()

    private val _biometricLockEnabled = MutableStateFlow(appPrefs.getBoolean("mion-biometric-lock", false))
    val biometricLockEnabled: StateFlow<Boolean> = _biometricLockEnabled.asStateFlow()

    private val _backgroundSyncEnabled = MutableStateFlow(appPrefs.getBoolean("mion-gpodder-background-sync", false))
    val backgroundSyncEnabled: StateFlow<Boolean> = _backgroundSyncEnabled.asStateFlow()

    private val _wifiOnlySync = MutableStateFlow(appPrefs.getBoolean("mion-gpodder-wifi-only", true))
    val wifiOnlySync: StateFlow<Boolean> = _wifiOnlySync.asStateFlow()

    private val _transcriptLoading = MutableStateFlow(false)
    val transcriptLoading: StateFlow<Boolean> = _transcriptLoading.asStateFlow()

    private val _transcript = MutableStateFlow<MionTranscript?>(null)
    val transcript: StateFlow<MionTranscript?> = _transcript.asStateFlow()

    private val _transcriptError = MutableStateFlow<String?>(null)
    val transcriptError: StateFlow<String?> = _transcriptError.asStateFlow()

    private val _semanticResults = MutableStateFlow<List<MionSearchResult>>(emptyList())
    val semanticResults: StateFlow<List<MionSearchResult>> = _semanticResults.asStateFlow()

    private val _semanticAnswer = MutableStateFlow<MionAskAnswer?>(null)
    val semanticAnswer: StateFlow<MionAskAnswer?> = _semanticAnswer.asStateFlow()

    private val _semanticLoading = MutableStateFlow(false)
    val semanticLoading: StateFlow<Boolean> = _semanticLoading.asStateFlow()

    private val _semanticError = MutableStateFlow<String?>(null)
    val semanticError: StateFlow<String?> = _semanticError.asStateFlow()

    private val _mionStats = MutableStateFlow<MionStatsOverview?>(null)
    val mionStats: StateFlow<MionStatsOverview?> = _mionStats.asStateFlow()

    private val _mionStatsLoading = MutableStateFlow(false)
    val mionStatsLoading: StateFlow<Boolean> = _mionStatsLoading.asStateFlow()

    private val _mionStatsError = MutableStateFlow<String?>(null)
    val mionStatsError: StateFlow<String?> = _mionStatsError.asStateFlow()

    private val _yearReview = MutableStateFlow<YearReviewSummary?>(null)
    val yearReview: StateFlow<YearReviewSummary?> = _yearReview.asStateFlow()

    private val _podcastSettings = MutableStateFlow<PodcastPlaybackSettings?>(null)
    val podcastSettings: StateFlow<PodcastPlaybackSettings?> = _podcastSettings.asStateFlow()

    private val _podcastTags = MutableStateFlow<List<String>>(emptyList())
    val podcastTags: StateFlow<List<String>> = _podcastTags.asStateFlow()

    private val _podcastFolder = MutableStateFlow<PodcastFolder?>(null)
    val podcastFolder: StateFlow<PodcastFolder?> = _podcastFolder.asStateFlow()

    private val _folders = MutableStateFlow<List<PodcastFolder>>(emptyList())
    val folders: StateFlow<List<PodcastFolder>> = _folders.asStateFlow()

    private val _newEpisodeNotify = MutableStateFlow(appPrefs.getBoolean("mion-new-episode-notify", false))
    val newEpisodeNotify: StateFlow<Boolean> = _newEpisodeNotify.asStateFlow()

    private val _autoDownloadEnabled = MutableStateFlow(appPrefs.getBoolean("mion-auto-download", false))
    val autoDownloadEnabled: StateFlow<Boolean> = _autoDownloadEnabled.asStateFlow()

    private val _autoDownloadWifiOnly = MutableStateFlow(appPrefs.getBoolean("mion-auto-download-wifi", true))
    val autoDownloadWifiOnly: StateFlow<Boolean> = _autoDownloadWifiOnly.asStateFlow()

    private val _autoDeletePlayed = MutableStateFlow(appPrefs.getBoolean("mion-auto-delete-played", false))
    val autoDeletePlayed: StateFlow<Boolean> = _autoDeletePlayed.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(appPrefs.getBoolean("mion-auto-backup", false))
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _pausedDownloadIds = MutableStateFlow<Set<Long>>(emptySet())
    val pausedDownloadIds: StateFlow<Set<Long>> = _pausedDownloadIds.asStateFlow()

    private val _downloadLimitCount = MutableStateFlow(appPrefs.getInt("mion-download-limit-count", 0))
    val downloadLimitCount: StateFlow<Int> = _downloadLimitCount.asStateFlow()

    private val _downloadLimitMb = MutableStateFlow(appPrefs.getInt("mion-download-limit-mb", 0))
    val downloadLimitMb: StateFlow<Int> = _downloadLimitMb.asStateFlow()

    private val downloadJobs = mutableMapOf<Long, Job>()

    private val _episodes = MutableStateFlow<List<Episode>>(emptyList())
    val episodes: StateFlow<List<Episode>> = _episodes.asStateFlow()

    private val _episodeViews = MutableStateFlow<List<EpisodeView>>(emptyList())
    val episodeViews: StateFlow<List<EpisodeView>> = _episodeViews.asStateFlow()

    private val _currentEpisodeView = MutableStateFlow<EpisodeView?>(null)
    val currentEpisodeView: StateFlow<EpisodeView?> = _currentEpisodeView.asStateFlow()

    private val _episodeBookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val episodeBookmarks: StateFlow<List<Bookmark>> = _episodeBookmarks.asStateFlow()

    private val _history = MutableStateFlow<List<EpisodeView>>(emptyList())
    val history: StateFlow<List<EpisodeView>> = _history.asStateFlow()

    private val _listeningStats = MutableStateFlow(ListeningStatsSummary(0L, 0, 0, emptyList(), emptyList()))
    val listeningStats: StateFlow<ListeningStatsSummary> = _listeningStats.asStateFlow()

    private val _refreshingPodcastId = MutableStateFlow<Long?>(null)
    val refreshingPodcastId: StateFlow<Long?> = _refreshingPodcastId.asStateFlow()

    private val _pendingSeekMs = MutableStateFlow<Long?>(null)
    val pendingSeekMs: StateFlow<Long?> = _pendingSeekMs.asStateFlow()

    private val downloadsDir = File(application.filesDir, "downloads")

    private val _downloads = MutableStateFlow<Map<Long, DownloadRecord>>(emptyMap())
    val downloads: StateFlow<Map<Long, DownloadRecord>> = _downloads.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadingIds: StateFlow<Set<Long>> = _downloadingIds.asStateFlow()

    private val _allBookmarks = MutableStateFlow<List<BookmarkView>>(emptyList())
    val allBookmarks: StateFlow<List<BookmarkView>> = _allBookmarks.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _playlistEpisodes = MutableStateFlow<List<EpisodeView>>(emptyList())
    val playlistEpisodes: StateFlow<List<EpisodeView>> = _playlistEpisodes.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStorage(
            application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
                .getString("mion-theme-mode", null),
        ),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(
        AccentColor.fromStorage(
            application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
                .getString("mion-accent-color", null),
        ),
    )
    val accentColor: StateFlow<AccentColor> = _accentColor.asStateFlow()

    private val _playbackSettings = MutableStateFlow(
        PlaybackSettings.load(
            application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE),
        ),
    )
    val playbackSettings: StateFlow<PlaybackSettings> = _playbackSettings.asStateFlow()

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode: StateFlow<Episode?> = _selectedEpisode.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    private val _stats = MutableStateFlow(LibraryStats(0, 0))
    val stats: StateFlow<LibraryStats> = _stats.asStateFlow()

    private val _recentEpisodes = MutableStateFlow<List<RecentEpisode>>(emptyList())
    val recentEpisodes: StateFlow<List<RecentEpisode>> = _recentEpisodes.asStateFlow()

    private val _recentLoading = MutableStateFlow(false)
    val recentLoading: StateFlow<Boolean> = _recentLoading.asStateFlow()

    private val _recentLoadingMore = MutableStateFlow(false)
    val recentLoadingMore: StateFlow<Boolean> = _recentLoadingMore.asStateFlow()

    private val _recentHasMore = MutableStateFlow(true)
    val recentHasMore: StateFlow<Boolean> = _recentHasMore.asStateFlow()

    private val _subscribingUrls = MutableStateFlow<Set<String>>(emptySet())
    val subscribingUrls: StateFlow<Set<String>> = _subscribingUrls.asStateFlow()

    private val _optimisticPodcasts = MutableStateFlow<Map<String, Podcast>>(emptyMap())
    val optimisticPodcasts: StateFlow<Map<String, Podcast>> = _optimisticPodcasts.asStateFlow()

    private val _optimisticUnsubscribedIds = MutableStateFlow<Set<Long>>(emptySet())
    val optimisticUnsubscribedIds: StateFlow<Set<Long>> = _optimisticUnsubscribedIds.asStateFlow()

    private val activeSubscribeJobs = mutableMapOf<String, Job>()
    private var nextTempPodcastId = -1L

    private val _searchResults = MutableStateFlow<List<DirectoryPodcast>>(emptyList())
    val searchResults: StateFlow<List<DirectoryPodcast>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _hasSearched = MutableStateFlow(false)
    val hasSearched: StateFlow<Boolean> = _hasSearched.asStateFlow()

    private val _searchPage = MutableStateFlow(1)
    val searchPage: StateFlow<Int> = _searchPage.asStateFlow()

    private val _searchHasMore = MutableStateFlow(false)
    val searchHasMore: StateFlow<Boolean> = _searchHasMore.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _charts = MutableStateFlow<List<DirectoryPodcast>>(emptyList())
    val charts: StateFlow<List<DirectoryPodcast>> = _charts.asStateFlow()

    private val _chartsLoading = MutableStateFlow(false)
    val chartsLoading: StateFlow<Boolean> = _chartsLoading.asStateFlow()

    private val _chartsError = MutableStateFlow<String?>(null)
    val chartsError: StateFlow<String?> = _chartsError.asStateFlow()
    private var loadedChartsKey: String? = null

    private val _previewSeed = MutableStateFlow<DirectoryPodcast?>(null)
    val previewSeed: StateFlow<DirectoryPodcast?> = _previewSeed.asStateFlow()

    private val _previewFeed = MutableStateFlow<ParsedFeed?>(null)
    val previewFeed: StateFlow<ParsedFeed?> = _previewFeed.asStateFlow()

    private val _previewLoading = MutableStateFlow(false)
    val previewLoading: StateFlow<Boolean> = _previewLoading.asStateFlow()

    private val _previewError = MutableStateFlow<String?>(null)
    val previewError: StateFlow<String?> = _previewError.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItemView>>(emptyList())
    val queue: StateFlow<List<QueueItemView>> = _queue.asStateFlow()

    private val queuePrefs = application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
    private val _autoPlay = MutableStateFlow(queuePrefs.getBoolean("mion-queue-autoplay", true))
    val autoPlay: StateFlow<Boolean> = _autoPlay.asStateFlow()

    init {
        if (_backgroundSyncEnabled.value) {
            GpodderBackgroundSync.apply(application, enabled = true, wifiOnly = _wifiOnlySync.value)
        }
        if (_autoDownloadEnabled.value) {
            AutoDownloadScheduler.apply(application, enabled = true, wifiOnly = _autoDownloadWifiOnly.value)
        }
        if (_autoBackupEnabled.value) {
            AutoBackupScheduler.apply(application, enabled = true)
        }
        if (_newEpisodeNotify.value) {
            NewEpisodeScheduler.apply(application, enabled = true)
        }
        viewModelScope.launch {
            repository.load()
            refreshStats()
            refreshRecentEpisodes()
            refreshQueue()
            refreshDownloads()
        }
    }

    fun updateConnectionSettings(settings: ConnectionSettings) {
        _connectionSettings.value = settings
        ConnectionSettings.save(appPrefs, settings)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        _biometricLockEnabled.value = enabled
        appPrefs.edit().putBoolean("mion-biometric-lock", enabled).apply()
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        _backgroundSyncEnabled.value = enabled
        appPrefs.edit().putBoolean("mion-gpodder-background-sync", enabled).apply()
        GpodderBackgroundSync.apply(getApplication(), enabled, _wifiOnlySync.value)
    }

    fun setWifiOnlySync(wifiOnly: Boolean) {
        _wifiOnlySync.value = wifiOnly
        appPrefs.edit().putBoolean("mion-gpodder-wifi-only", wifiOnly).apply()
        if (_backgroundSyncEnabled.value) {
            GpodderBackgroundSync.apply(getApplication(), true, wifiOnly)
        }
    }

    fun setAutoDownloadEnabled(enabled: Boolean) {
        _autoDownloadEnabled.value = enabled
        appPrefs.edit().putBoolean("mion-auto-download", enabled).apply()
        AutoDownloadScheduler.apply(getApplication(), enabled, _autoDownloadWifiOnly.value)
    }

    fun setAutoDownloadWifiOnly(wifiOnly: Boolean) {
        _autoDownloadWifiOnly.value = wifiOnly
        appPrefs.edit().putBoolean("mion-auto-download-wifi", wifiOnly).apply()
        if (_autoDownloadEnabled.value) {
            AutoDownloadScheduler.apply(getApplication(), true, wifiOnly)
        }
    }

    fun setAutoDeletePlayed(enabled: Boolean) {
        _autoDeletePlayed.value = enabled
        appPrefs.edit().putBoolean("mion-auto-delete-played", enabled).apply()
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        _autoBackupEnabled.value = enabled
        appPrefs.edit().putBoolean("mion-auto-backup", enabled).apply()
        AutoBackupScheduler.apply(getApplication(), enabled)
    }

    fun setDownloadLimitCount(count: Int) {
        _downloadLimitCount.value = count
        appPrefs.edit().putInt("mion-download-limit-count", count).apply()
        enforceDownloadLimits()
    }

    fun setDownloadLimitMb(mb: Int) {
        _downloadLimitMb.value = mb
        appPrefs.edit().putInt("mion-download-limit-mb", mb).apply()
        enforceDownloadLimits()
    }

    private fun enforceDownloadLimits() {
        viewModelScope.launch {
            DownloadRetention.apply(
                context = getApplication(),
                repository = repository,
                maxCount = _downloadLimitCount.value,
                maxMb = _downloadLimitMb.value,
            )
            refreshDownloads()
        }
    }

    fun notifySqliteRestoreFailed() {
        _message.value = getApplication<Application>().getString(R.string.msg_sqlite_restore_failed)
    }

    fun restoreSqliteBackup(bytes: ByteArray) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = runCatching { repository.restoreDatabase(bytes) }.getOrDefault(false)
            if (ok) {
                refreshStats()
                refreshRecentEpisodes()
                refreshHistory()
                refreshQueue()
                refreshDownloads()
                refreshPlaylists()
                refreshAllBookmarks()
                _message.value = app.getString(R.string.msg_sqlite_restored)
            } else {
                _message.value = app.getString(R.string.msg_sqlite_restore_failed)
            }
        }
    }

    private fun maybeAutoDeletePlayedDownload(episodeId: Long) {
        if (!_autoDeletePlayed.value) return
        val existing = _downloads.value[episodeId] ?: return
        EpisodeDownloader.deleteFile(existing.localPath)
        DownloadNotifier.cancel(getApplication(), episodeId)
        viewModelScope.launch {
            repository.deleteDownload(episodeId)
            refreshDownloads()
        }
    }

    fun loadPodcastSettings(podcastId: Long) {
        viewModelScope.launch {
            _podcastSettings.value = repository.podcastPlaybackSettings(podcastId)
        }
    }

    fun savePodcastSettings(settings: PodcastPlaybackSettings) {
        _podcastSettings.value = settings
        viewModelScope.launch { repository.savePodcastPlaybackSettings(settings) }
    }

    suspend fun podcastPlaybackSettingsFor(podcastId: Long): PodcastPlaybackSettings? =
        repository.podcastPlaybackSettings(podcastId)

    fun loadPodcastMeta(podcastId: Long) {
        viewModelScope.launch {
            _podcastTags.value = repository.podcastTags(podcastId)
            _podcastFolder.value = repository.podcastFolder(podcastId)
            _folders.value = repository.folders()
        }
    }

    fun savePodcastMeta(podcastId: Long, tags: List<String>, folderName: String) {
        viewModelScope.launch {
            repository.setPodcastTags(podcastId, tags)
            repository.savePodcastFolder(podcastId, folderName)
            _podcastTags.value = repository.podcastTags(podcastId)
            _podcastFolder.value = repository.podcastFolder(podcastId)
            _folders.value = repository.folders()
        }
    }

    fun setNewEpisodeNotify(enabled: Boolean) {
        _newEpisodeNotify.value = enabled
        appPrefs.edit().putBoolean("mion-new-episode-notify", enabled).apply()
        NewEpisodeScheduler.apply(getApplication(), enabled)
    }

    fun refreshDownloads() {
        viewModelScope.launch {
            _downloads.value = repository.downloads().associateBy { it.episodeId }
        }
    }

    fun localAudioPath(episodeId: Long): String? =
        _downloads.value[episodeId]?.localPath?.takeIf { File(it).exists() }

    fun toggleDownload(episode: Episode) {
        val existing = _downloads.value[episode.id]
        if (existing != null) {
            EpisodeDownloader.deleteFile(existing.localPath)
            DownloadNotifier.cancel(getApplication(), episode.id)
            viewModelScope.launch {
                repository.deleteDownload(episode.id)
                refreshDownloads()
                _message.value = getApplication<Application>().getString(R.string.msg_download_deleted)
            }
            return
        }
        val app = getApplication<Application>()
        if (episode.id in _downloadingIds.value) {
            downloadJobs.remove(episode.id)?.cancel()
            _downloadingIds.value = _downloadingIds.value - episode.id
            _pausedDownloadIds.value = _pausedDownloadIds.value + episode.id
            DownloadNotifier.cancel(app, episode.id)
            return
        }
        if (episode.id in _pausedDownloadIds.value) {
            _pausedDownloadIds.value = _pausedDownloadIds.value - episode.id
        }
        DownloadNotifier.ensureChannel(app)
        DownloadNotifier.progress(app, episode.id, episode.title, 0)
        _downloadingIds.value = _downloadingIds.value + episode.id
        val job = viewModelScope.launch {
            var lastPercent = -1
            try {
                val (path, size) = EpisodeDownloader.download(
                    downloadsDir = downloadsDir,
                    episodeId = episode.id,
                    audioUrl = episode.audioUrl,
                    onProgress = { downloaded, total ->
                        if (total > 0L) {
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent >= lastPercent + 5 || percent == 100) {
                                lastPercent = percent
                                DownloadNotifier.progress(app, episode.id, episode.title, percent)
                            }
                        }
                    },
                )
                repository.saveDownload(episode.id, path, size)
                DownloadNotifier.complete(app, episode.id, episode.title)
                refreshDownloads()
                _message.value = app.getString(R.string.msg_downloaded, episode.title)
                DownloadRetention.apply(
                    context = app,
                    repository = repository,
                    maxCount = _downloadLimitCount.value,
                    maxMb = _downloadLimitMb.value,
                )
                refreshDownloads()
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                DownloadNotifier.failed(app, episode.id, episode.title)
                _message.value = formatErrorMessage(app, err, R.string.error_network)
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
        viewModelScope.launch {
            current.forEach { repository.deleteDownload(it.episodeId) }
            refreshDownloads()
            _message.value = getApplication<Application>().getString(R.string.msg_downloads_cleared)
        }
    }

    fun refreshAllBookmarks() {
        viewModelScope.launch {
            _allBookmarks.value = repository.allBookmarks()
        }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            _playlists.value = repository.playlists()
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
            refreshPlaylists()
            _message.value = getApplication<Application>().getString(R.string.msg_playlist_created)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            refreshPlaylists()
            _message.value = getApplication<Application>().getString(R.string.msg_playlist_deleted)
        }
    }

    fun loadPlaylistEpisodes(playlistId: Long) {
        viewModelScope.launch {
            _playlistEpisodes.value = repository.playlistEpisodes(playlistId)
        }
    }

    fun addToPlaylist(playlistId: Long, episodeId: Long) {
        viewModelScope.launch {
            repository.addToPlaylist(playlistId, episodeId)
            refreshPlaylists()
            _message.value = getApplication<Application>().getString(R.string.msg_added_to_playlist)
        }
    }

    fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
        viewModelScope.launch {
            repository.removeFromPlaylist(playlistId, episodeId)
            _playlistEpisodes.value = _playlistEpisodes.value.filterNot { it.episode.id == episodeId }
            refreshPlaylists()
            _message.value = getApplication<Application>().getString(R.string.msg_removed_from_playlist)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        queuePrefs.edit().putString("mion-theme-mode", mode.storageValue).apply()
    }

    fun setAccentColor(color: AccentColor) {
        _accentColor.value = color
        queuePrefs.edit().putString("mion-accent-color", color.storageValue).apply()
    }

    fun updatePlaybackSettings(settings: PlaybackSettings) {
        _playbackSettings.value = settings
        PlaybackSettings.save(queuePrefs, settings)
    }

    fun databaseSizeBytes(): Long =
        File(getApplication<Application>().filesDir, "mionmobile.db").length()

    fun copyDatabaseTo(output: java.io.OutputStream): Boolean = runCatching {
        val dbFile = File(getApplication<Application>().filesDir, "mionmobile.db")
        dbFile.inputStream().use { input -> input.copyTo(output) }
        true
    }.getOrDefault(false)

    fun notifySqliteExported(success: Boolean) {
        _message.value = getApplication<Application>().getString(
            if (success) R.string.msg_sqlite_exported else R.string.msg_sqlite_export_failed,
        )
    }

    fun saveAndTestMionServer(baseUrl: String, apiKey: String) {
        mionSync.saveAndTestServer(baseUrl, apiKey)
    }

    fun syncSubscriptionsFromMion(baseUrl: String, apiKey: String) {
        mionSync.syncSubscriptions(baseUrl, apiKey)
    }

    fun applyMionQrPayload(raw: String) {
        mionSync.applyQrPayload(raw)
    }

    fun notifyQrScanFailed() {
        mionSync.notifyQrScanFailed()
    }

    fun downloadMionBackup(onResult: (Result<ByteArray>) -> Unit) {
        mionSync.downloadBackup(onResult)
    }

    fun notifyMionBackup(success: Boolean) {
        _message.value = getApplication<Application>().getString(
            if (success) R.string.msg_mion_backup_saved else R.string.msg_mion_backup_failed,
        )
    }

    suspend fun remoteStreamUrl(episodeId: Long): String? {
        val baseUrl = mionServerUrl.value.trim().trimEnd('/')
        val apiKey = mionApiKey.value.trim()
        if (baseUrl.isEmpty() || apiKey.isEmpty()) return null
        val remoteId = repository.episodeRemoteId(episodeId) ?: return null
        return "$baseUrl/media/episodes/$remoteId"
    }

    fun loadTranscript(episodeId: Long) {
        viewModelScope.launch {
            _transcriptLoading.value = true
            _transcriptError.value = null
            _transcript.value = null
            val app = getApplication<Application>()
            if (mionServerUrl.value.isBlank() || mionApiKey.value.isBlank()) {
                _transcriptError.value = app.getString(R.string.transcript_mion_required)
                _transcriptLoading.value = false
                return@launch
            }
            val remoteId = repository.episodeRemoteId(episodeId)
            if (remoteId == null) {
                _transcriptError.value = app.getString(R.string.transcript_empty)
                _transcriptLoading.value = false
                return@launch
            }
            mionSync.fetchTranscript(remoteId)
                .onSuccess { transcript ->
                    _transcript.value = transcript
                    if (transcript == null) {
                        _transcriptError.value = app.getString(R.string.transcript_empty)
                    }
                }
                .onFailure { err ->
                    _transcriptError.value = formatErrorMessage(app, err)
                }
            _transcriptLoading.value = false
        }
    }

    fun runSemanticSearch(query: String) {
        val term = query.trim()
        if (term.isEmpty()) return
        _semanticLoading.value = true
        _semanticError.value = null
        _semanticAnswer.value = null
        viewModelScope.launch {
            mionSync.semanticSearch(term)
                .onSuccess { _semanticResults.value = it }
                .onFailure { err ->
                    _semanticError.value = formatErrorMessage(getApplication(), err)
                    _semanticResults.value = emptyList()
                }
            _semanticLoading.value = false
        }
    }

    fun askLibrary(question: String) {
        val term = question.trim()
        if (term.isEmpty()) return
        _semanticLoading.value = true
        _semanticError.value = null
        _semanticResults.value = emptyList()
        viewModelScope.launch {
            mionSync.askLibrary(term)
                .onSuccess { _semanticAnswer.value = it }
                .onFailure { err ->
                    _semanticError.value = formatErrorMessage(getApplication(), err)
                    _semanticAnswer.value = null
                }
            _semanticLoading.value = false
        }
    }

    suspend fun resolveLocalEpisodeId(remoteId: Long): Long? = repository.findEpisodeIdByRemoteId(remoteId)

    fun refreshMionStats() {
        if (mionServerUrl.value.isBlank() || mionApiKey.value.isBlank()) {
            _mionStats.value = null
            _mionStatsError.value = null
            return
        }
        _mionStatsLoading.value = true
        _mionStatsError.value = null
        viewModelScope.launch {
            mionSync.fetchStatsOverview()
                .onSuccess { _mionStats.value = it }
                .onFailure { err ->
                    _mionStatsError.value = formatErrorMessage(getApplication(), err)
                }
            _mionStatsLoading.value = false
        }
    }

    fun syncGpodder(baseUrl: String, username: String, secret: String, deviceId: String) {
        gpodderSync.sync(baseUrl, username, secret, deviceId)
    }

    fun exportOpmlText(): String = OpmlCodec.export(podcasts.value)

    fun notifyOpmlExported() {
        _message.value = getApplication<Application>().getString(R.string.msg_opml_exported)
    }

    fun importOpmlText(xml: String) {
        viewModelScope.launch {
            val urls = OpmlCodec.parseFeedUrls(xml)
            val existing = podcasts.value.mapTo(mutableSetOf()) { it.feedUrl }
            val fresh = urls.filter { it !in existing }
            var added = 0
            for (url in fresh) {
                repository.addPodcast(url).onSuccess { added++ }
            }
            refreshStats()
            refreshRecentEpisodes()
            _message.value = getApplication<Application>().getString(R.string.msg_opml_imported, added)
        }
    }

    fun notifyOpmlImportFailed() {
        _message.value = getApplication<Application>().getString(R.string.msg_opml_import_failed)
    }

    fun refreshQueue() {
        viewModelScope.launch { _queue.value = repository.queue() }
    }

    fun toggleAutoPlay() {
        val next = !_autoPlay.value
        _autoPlay.value = next
        queuePrefs.edit().putBoolean("mion-queue-autoplay", next).apply()
    }

    fun enqueueEpisode(episodeId: Long, playNext: Boolean = false) {
        viewModelScope.launch {
            repository.enqueue(episodeId, playNext)
            _queue.value = repository.queue()
            _message.value = getApplication<Application>().getString(
                if (playNext) R.string.msg_queue_play_next else R.string.msg_queue_added,
            )
        }
    }

    fun removeFromQueue(episodeId: Long, showMessage: Boolean = true) {
        _queue.value = _queue.value.filter { it.episode.id != episodeId }
        viewModelScope.launch {
            repository.removeFromQueue(episodeId)
            _queue.value = repository.queue()
            if (showMessage) {
                _message.value = getApplication<Application>().getString(R.string.msg_queue_removed)
            }
        }
    }

    fun moveQueueItem(index: Int, delta: Int) {
        val current = _queue.value
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val next = current.toMutableList()
        val moved = next.removeAt(index)
        next.add(target, moved)
        _queue.value = next
        viewModelScope.launch {
            repository.reorderQueue(next.map { it.episode.id })
        }
    }

    fun sortQueueByTitle() {
        val next = _queue.value.sortedBy { it.episode.title.lowercase() }
        if (next.size < 2) return
        _queue.value = next
        viewModelScope.launch { repository.reorderQueue(next.map { it.episode.id }) }
    }

    fun sortQueueByDuration() {
        val next = _queue.value.sortedByDescending { it.episode.durationSeconds }
        if (next.size < 2) return
        _queue.value = next
        viewModelScope.launch { repository.reorderQueue(next.map { it.episode.id }) }
    }

    fun shuffleQueue() {
        val current = _queue.value
        if (current.size < 2) return
        val next = current.shuffled().toMutableList()
        if (next.indices.all { next[it].episode.id == current[it].episode.id }) {
            val first = next.removeAt(0)
            next.add(first)
        }
        _queue.value = next
        viewModelScope.launch {
            repository.reorderQueue(next.map { it.episode.id })
        }
    }

    fun clearQueue() {
        _queue.value = emptyList()
        viewModelScope.launch {
            repository.clearQueue()
            _message.value = getApplication<Application>().getString(R.string.msg_queue_cleared)
        }
    }

    fun advanceQueueAfter(finishedEpisodeId: Long): Episode? {
        if (!_autoPlay.value) return null
        val current = _queue.value
        val idx = current.indexOfFirst { it.episode.id == finishedEpisodeId }
        val nextItem = when {
            idx >= 0 && idx + 1 < current.size -> current[idx + 1]
            idx < 0 && current.isNotEmpty() -> current.first()
            else -> null
        }
        if (idx >= 0) {
            removeFromQueue(finishedEpisodeId, showMessage = false)
        }
        if (nextItem != null) {
            _selectedEpisode.value = nextItem.episode
        }
        return nextItem?.episode
    }

    fun refreshStats() {
        viewModelScope.launch {
            _stats.value = repository.libraryStats()
            _listeningStats.value = repository.listeningStats(days = 84)
            val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            _yearReview.value = repository.yearReview(year)
        }
    }

    fun importLocalAudio(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            var imported = 0
            for (uri in uris) {
                val title = runCatching {
                    app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                }.getOrNull()?.substringBeforeLast('.') ?: uri.lastPathSegment ?: "Audio"
                val durationMs = runCatching {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(app, uri)
                        retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                    } finally {
                        runCatching { retriever.release() }
                    }
                }.getOrDefault(0L)
                runCatching {
                    repository.importLocalAudio(
                        podcastTitle = app.getString(R.string.local_audio_podcast),
                        title = title,
                        uri = uri.toString(),
                        durationSeconds = durationMs / 1000L,
                        publishedAt = currentTimeMillis(),
                    )
                }.onSuccess { imported++ }
            }
            refreshStats()
            refreshRecentEpisodes()
            _message.value = app.getString(R.string.msg_local_audio_imported, imported)
        }
    }

    fun refreshHistory() {
        viewModelScope.launch {
            _history.value = repository.history(limit = 100)
        }
    }

    fun loadEpisodeViews(podcastId: Long) {
        viewModelScope.launch {
            _episodeViews.value = repository.episodeViews(podcastId)
        }
    }

    fun loadEpisodeDetail(episodeId: Long) {
        viewModelScope.launch {
            _currentEpisodeView.value = repository.episodeView(episodeId)
            _episodeBookmarks.value = repository.bookmarks(episodeId)
        }
    }

    fun refreshPodcast(podcast: Podcast) {
        if (_refreshingPodcastId.value == podcast.id) return
        _refreshingPodcastId.value = podcast.id
        viewModelScope.launch {
            repository.addPodcast(podcast.feedUrl)
                .onSuccess { updated ->
                    _message.value = getApplication<Application>().getString(R.string.msg_refreshed, updated.title)
                    loadEpisodeViews(podcast.id)
                    refreshStats()
                    refreshRecentEpisodes()
                }
                .onFailure {
                    _message.value = formatErrorMessage(getApplication(), it, R.string.error_add_failed)
                }
            if (_refreshingPodcastId.value == podcast.id) {
                _refreshingPodcastId.value = null
            }
        }
    }

    fun toggleEpisodeCompleted(view: EpisodeView) {
        val next = !view.completed
        val durMs = if (view.durationMs > 0L) view.durationMs else view.episode.durationSeconds * 1000L
        viewModelScope.launch {
            repository.setEpisodeCompleted(view.episode.id, next, durMs)
            loadEpisodeViews(view.episode.podcastId)
            if (_currentEpisodeView.value?.episode?.id == view.episode.id) {
                _currentEpisodeView.value = repository.episodeView(view.episode.id)
            }
            _recentEpisodes.value = _recentEpisodes.value.map { item ->
                if (item.episode.id == view.episode.id) item.copy(completed = next) else item
            }
            if (next) maybeAutoDeletePlayedDownload(view.episode.id)
            refreshHistory()
            refreshStats()
        }
    }

    fun toggleRecentEpisodeCompleted(item: RecentEpisode) {
        val next = !item.completed
        val durMs = item.episode.durationSeconds * 1000L
        viewModelScope.launch {
            repository.setEpisodeCompleted(item.episode.id, next, durMs)
            _recentEpisodes.value = _recentEpisodes.value.map {
                if (it.episode.id == item.episode.id) it.copy(completed = next) else it
            }
            if (next) maybeAutoDeletePlayedDownload(item.episode.id)
            loadEpisodeViews(item.episode.podcastId)
            refreshHistory()
            refreshStats()
        }
    }

    fun togglePodcastFavorite(podcast: Podcast) {
        val next = !podcast.isFavorited
        viewModelScope.launch {
            repository.setPodcastFavorited(podcast.id, next)
        }
    }

    fun toggleEpisodeFavorite(episodeId: Long, podcastId: Long, current: Boolean) {
        val next = !current
        viewModelScope.launch {
            repository.setEpisodeFavorited(episodeId, next)
            _recentEpisodes.value = _recentEpisodes.value.map { item ->
                if (item.episode.id == episodeId) item.copy(isFavorited = next) else item
            }
            _episodeViews.value = _episodeViews.value.map { view ->
                if (view.episode.id == episodeId) view.copy(isFavorited = next) else view
            }
            if (_currentEpisodeView.value?.episode?.id == episodeId) {
                _currentEpisodeView.value = _currentEpisodeView.value?.copy(isFavorited = next)
            }
        }
    }

    fun addBookmark(episodeId: Long, positionSeconds: Long, note: String) {
        viewModelScope.launch {
            repository.addBookmark(episodeId, positionSeconds, note)
            _episodeBookmarks.value = repository.bookmarks(episodeId)
            _message.value = getApplication<Application>().getString(R.string.msg_bookmark_added)
        }
    }

    fun deleteBookmark(episodeId: Long, bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmarkId)
            _episodeBookmarks.value = repository.bookmarks(episodeId)
            _allBookmarks.value = repository.allBookmarks()
            _message.value = getApplication<Application>().getString(R.string.msg_bookmark_deleted)
        }
    }

    fun recordListening(episodeId: Long, podcastId: Long, seconds: Long) {
        viewModelScope.launch {
            repository.recordListening(episodeId, podcastId, seconds)
        }
    }

    fun playEpisodeAt(episode: Episode, startPositionMs: Long? = null) {
        _pendingSeekMs.value = startPositionMs
        _selectedEpisode.value = episode
    }

    fun consumePendingSeekMs(): Long? {
        val value = _pendingSeekMs.value
        _pendingSeekMs.value = null
        return value
    }

    fun refreshRecentEpisodes() {
        if (_recentLoading.value) return
        _recentLoading.value = true
        viewModelScope.launch {
            try {
                val page = repository.recentEpisodes(limit = RECENT_PAGE_SIZE, offset = 0)
                _recentEpisodes.value = page
                _recentHasMore.value = page.size == RECENT_PAGE_SIZE
            } finally {
                _recentLoading.value = false
            }
        }
    }

    fun loadMoreRecentEpisodes() {
        if (_recentLoading.value || _recentLoadingMore.value || !_recentHasMore.value) return
        _recentLoadingMore.value = true
        val offset = _recentEpisodes.value.size
        viewModelScope.launch {
            try {
                val page = repository.recentEpisodes(limit = RECENT_PAGE_SIZE, offset = offset)
                val existingIds = _recentEpisodes.value.mapTo(mutableSetOf()) { it.episode.id }
                val fresh = page.filter { existingIds.add(it.episode.id) }
                _recentEpisodes.value = _recentEpisodes.value + fresh
                _recentHasMore.value = page.size == RECENT_PAGE_SIZE
            } finally {
                _recentLoadingMore.value = false
            }
        }
    }

    fun addPodcast(url: String, optimisticItem: DirectoryPodcast? = null) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        if (trimmed in _subscribingUrls.value) return
        if (podcasts.value.any { it.feedUrl == trimmed && it.id !in _optimisticUnsubscribedIds.value }) return

        val isYoutube = trimmed.contains("youtube.com", ignoreCase = true) ||
            trimmed.contains("youtu.be", ignoreCase = true)
        if (isYoutube && mionServerUrl.value.isNotBlank() && mionApiKey.value.isNotBlank()) {
            if (_adding.value) return
            _adding.value = true
            viewModelScope.launch {
                mionSync.addPodcastViaMion(trimmed)
                    .onSuccess { added ->
                        if (added.rssUrl.isNotBlank() && added.rssUrl != trimmed) {
                            addPodcast(added.rssUrl)
                        }
                    }
                    .onFailure { err ->
                        _message.value = formatErrorMessage(getApplication(), err, R.string.error_add_failed)
                    }
                _adding.value = false
            }
            return
        }

        val cachedFeed = if (_previewSeed.value?.rssUrl?.trim() == trimmed) _previewFeed.value else null
        val optimisticTitle = cachedFeed?.title?.takeIf { it.isNotBlank() }
            ?: optimisticItem?.title
            ?: trimmed
        val optimisticPodcast = optimisticItem?.let {
            Podcast(
                id = nextTempPodcastId--,
                title = optimisticTitle,
                author = cachedFeed?.author ?: it.author,
                feedUrl = trimmed,
                imageUrl = cachedFeed?.imageUrl ?: it.imageUrl,
                description = cachedFeed?.description,
            )
        }

        if (optimisticPodcast != null) {
            _optimisticPodcasts.value = _optimisticPodcasts.value + (trimmed to optimisticPodcast)
            _message.value = getApplication<Application>().getString(R.string.msg_subscribed, optimisticPodcast.title)
        }
        _adding.value = optimisticItem == null
        _subscribingUrls.value = _subscribingUrls.value + trimmed

        val job = viewModelScope.launch {
            try {
                val result = if (cachedFeed != null) {
                    repository.saveFetchedPodcast(trimmed, cachedFeed)
                } else {
                    repository.addPodcast(trimmed)
                }
                result
                    .onSuccess { saved ->
                        _optimisticPodcasts.value = _optimisticPodcasts.value - trimmed
                        if (optimisticPodcast == null) {
                            _message.value = getApplication<Application>().getString(R.string.msg_subscribed, saved.title)
                        }
                        refreshStats()
                        refreshRecentEpisodes()
                    }
                    .onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        _optimisticPodcasts.value = _optimisticPodcasts.value - trimmed
                        _message.value = formatErrorMessage(getApplication(), err, R.string.error_add_failed)
                    }
            } finally {
                activeSubscribeJobs.remove(trimmed)
                _subscribingUrls.value = _subscribingUrls.value - trimmed
                if (optimisticItem == null) _adding.value = false
            }
        }
        activeSubscribeJobs[trimmed] = job
    }

    fun unsubscribePodcast(podcastId: Long, title: String, feedUrl: String? = null) {
        if (podcastId < 0L) {
            if (feedUrl != null) {
                activeSubscribeJobs.remove(feedUrl)?.cancel()
                _optimisticPodcasts.value = _optimisticPodcasts.value - feedUrl
                _subscribingUrls.value = _subscribingUrls.value - feedUrl
            }
            _message.value = getApplication<Application>().getString(R.string.msg_unsubscribed, title)
            return
        }
        if (podcastId in _optimisticUnsubscribedIds.value) return
        _optimisticUnsubscribedIds.value = _optimisticUnsubscribedIds.value + podcastId
        if (_selectedEpisode.value?.podcastId == podcastId) {
            _selectedEpisode.value = null
        }
        _message.value = getApplication<Application>().getString(R.string.msg_unsubscribed, title)

        viewModelScope.launch {
            try {
                repository.removePodcast(podcastId)
                refreshStats()
                refreshRecentEpisodes()
                refreshQueue()
            } catch (err: Throwable) {
                _message.value = formatErrorMessage(getApplication(), err, R.string.error_unknown)
            } finally {
                _optimisticUnsubscribedIds.value = _optimisticUnsubscribedIds.value - podcastId
            }
        }
    }

    fun searchPodcasts(query: String, country: String, lang: String, page: Int = 1) {
        val term = query.trim()
        if (term.isEmpty()) return
        _searching.value = true
        _hasSearched.value = true
        _searchError.value = null
        viewModelScope.launch {
            runCatching {
                directory.search(
                    query = term,
                    country = country,
                    lang = lang,
                    page = page,
                    pageSize = SEARCH_PAGE_SIZE,
                )
            }.onSuccess { res ->
                _searchResults.value = res.results
                _searchPage.value = res.page
                _searchHasMore.value = res.hasMore
            }.onFailure { err ->
                _searchError.value = formatErrorMessage(getApplication(), err, R.string.error_search_failed)
                _searchResults.value = emptyList()
                _searchHasMore.value = false
            }
            _searching.value = false
        }
    }

    fun loadCharts(country: String, genreId: String?, limit: Int, force: Boolean = false) {
        val key = "$country:${genreId ?: "all"}:$limit"
        if (!force && key == loadedChartsKey && _charts.value.isNotEmpty()) return
        _chartsLoading.value = true
        _chartsError.value = null
        viewModelScope.launch {
            runCatching {
                directory.topCharts(country = country, genreId = genreId, limit = limit)
            }.onSuccess { list ->
                _charts.value = list
                loadedChartsKey = key
            }.onFailure { err ->
                _chartsError.value = formatErrorMessage(getApplication(), err, R.string.error_charts_failed)
                _charts.value = emptyList()
            }
            _chartsLoading.value = false
        }
    }

    fun openPreview(item: DirectoryPodcast) {
        val url = item.rssUrl?.takeIf { it.isNotBlank() } ?: return
        _previewSeed.value = item
        _previewFeed.value = null
        _previewError.value = null
        _previewLoading.value = true
        viewModelScope.launch {
            repository.previewFeed(url)
                .onSuccess { feed ->
                    if (_previewSeed.value?.rssUrl == url) {
                        _previewFeed.value = feed
                    }
                }
                .onFailure { err ->
                    if (_previewSeed.value?.rssUrl == url) {
                        _previewError.value = formatErrorMessage(getApplication(), err, R.string.error_preview_failed)
                    }
                }
            if (_previewSeed.value?.rssUrl == url) {
                _previewLoading.value = false
            }
        }
    }

    fun closePreview() {
        _previewSeed.value = null
        _previewFeed.value = null
        _previewError.value = null
        _previewLoading.value = false
    }

    fun loadEpisodes(podcastId: Long) {
        viewModelScope.launch {
            _episodes.value = repository.episodes(podcastId)
        }
    }

    fun selectEpisode(episode: Episode) {
        _selectedEpisode.value = episode
    }

    suspend fun savedPositionMs(episodeId: Long): Long = repository.progress(episodeId)?.positionMs ?: 0L

    fun saveProgress(episodeId: Long, positionMs: Long, durationMs: Long) {
        val thresholdMs = _playbackSettings.value.autoCompleteRemainingSeconds * 1000L
        viewModelScope.launch { repository.saveProgress(episodeId, positionMs, durationMs, thresholdMs) }
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        private const val RECENT_PAGE_SIZE = 30
        private const val SEARCH_PAGE_SIZE = 15
    }
}
