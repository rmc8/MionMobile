package com.rmc8.mionmobile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.BookmarkView
import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.ListeningStatsSummary
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(
        store = createPlatformStore(File(application.filesDir, "mionmobile.db").absolutePath),
        fetcher = createRssFetcher(),
    )
    private val settingsStore = MionSettingsStore(application)

    val podcasts: StateFlow<List<Podcast>> = repository.podcasts

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode: StateFlow<Episode?> = _selectedEpisode.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val mionSync = MionSyncManager(
        context = application,
        scope = viewModelScope,
        repository = repository,
        podcasts = podcasts,
        onLibraryChanged = {
            refreshStats()
            refreshRecentEpisodes()
            refreshQueue()
            refreshHistory()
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

    private val directoryController = DirectoryController(
        repository = RepositoryDirectorySource(repository),
        directory = createPodcastDirectory(),
        scope = viewModelScope,
        mionServerUrl = { mionSync.serverUrl.value },
        mionApiKey = { mionSync.apiKey.value },
        addPodcastViaMion = mionSync::addPodcastViaMion,
        podcasts = podcasts,
        getString = { resId, arg ->
            if (arg == null) application.getString(resId) else application.getString(resId, arg)
        },
        errorMessage = { err, resId -> formatErrorMessage(application, err, resId) },
        onLibraryChanged = {
            refreshStats()
            refreshRecentEpisodes()
        },
        onQueueChanged = { refreshQueue() },
        onPodcastRemoved = { podcastId ->
            if (_selectedEpisode.value?.podcastId == podcastId) {
                _selectedEpisode.value = null
            }
        },
        onMessage = { _message.value = it },
    )

    private val insights = MionInsightsController(
        application = application,
        repository = repository,
        scope = viewModelScope,
        mionSync = mionSync,
    )

    val connectionSettings: StateFlow<ConnectionSettings> = settingsStore.connectionSettings
    val biometricLockEnabled: StateFlow<Boolean> = settingsStore.biometricLockEnabled
    val backgroundSyncEnabled: StateFlow<Boolean> = settingsStore.backgroundSyncEnabled
    val wifiOnlySync: StateFlow<Boolean> = settingsStore.wifiOnlySync
    val newEpisodeNotify: StateFlow<Boolean> = settingsStore.newEpisodeNotify
    val autoDownloadEnabled: StateFlow<Boolean> = settingsStore.autoDownloadEnabled
    val autoDownloadWifiOnly: StateFlow<Boolean> = settingsStore.autoDownloadWifiOnly
    val autoDeletePlayed: StateFlow<Boolean> = settingsStore.autoDeletePlayed
    val autoBackupEnabled: StateFlow<Boolean> = settingsStore.autoBackupEnabled
    val downloadLimitCount: StateFlow<Int> = settingsStore.downloadLimitCount
    val downloadLimitMb: StateFlow<Int> = settingsStore.downloadLimitMb
    val themeMode: StateFlow<ThemeMode> = settingsStore.themeMode
    val accentColor: StateFlow<AccentColor> = settingsStore.accentColor
    val playbackSettings: StateFlow<PlaybackSettings> = settingsStore.playbackSettings

    private val downloadController = DownloadController(
        application = application,
        repository = repository,
        scope = viewModelScope,
        settings = settingsStore,
        onMessage = { _message.value = it },
    )
    val downloads: StateFlow<Map<Long, DownloadRecord>> = downloadController.downloads
    val downloadingIds: StateFlow<Set<Long>> = downloadController.downloadingIds
    val pausedDownloadIds: StateFlow<Set<Long>> = downloadController.pausedDownloadIds

    private val queuePrefs = application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
    private val queueController = QueueController(
        source = RepositoryQueueSource(repository),
        scope = viewModelScope,
        getString = { resId -> application.getString(resId) },
        onMessage = { _message.value = it },
        onSelectEpisode = { _selectedEpisode.value = it },
        initialAutoPlay = queuePrefs.getBoolean("mion-queue-autoplay", true),
        onAutoPlayPersist = { next ->
            queuePrefs.edit().putBoolean("mion-queue-autoplay", next).apply()
        },
    )
    val queue: StateFlow<List<QueueItemView>> = queueController.queue
    val autoPlay: StateFlow<Boolean> = queueController.autoPlay

    val transcriptLoading: StateFlow<Boolean> = insights.transcriptLoading
    val transcript: StateFlow<MionTranscript?> = insights.transcript
    val transcriptError: StateFlow<String?> = insights.transcriptError
    val semanticResults: StateFlow<List<MionSearchResult>> = insights.semanticResults
    val semanticAnswer: StateFlow<MionAskAnswer?> = insights.semanticAnswer
    val semanticLoading: StateFlow<Boolean> = insights.semanticLoading
    val semanticError: StateFlow<String?> = insights.semanticError
    val mionStats: StateFlow<MionStatsOverview?> = insights.mionStats
    val mionStatsLoading: StateFlow<Boolean> = insights.mionStatsLoading
    val mionStatsError: StateFlow<String?> = insights.mionStatsError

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

    private val _allBookmarks = MutableStateFlow<List<BookmarkView>>(emptyList())
    val allBookmarks: StateFlow<List<BookmarkView>> = _allBookmarks.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _playlistEpisodes = MutableStateFlow<List<EpisodeView>>(emptyList())
    val playlistEpisodes: StateFlow<List<EpisodeView>> = _playlistEpisodes.asStateFlow()

    val adding: StateFlow<Boolean> = directoryController.adding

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

    val subscribingUrls: StateFlow<Set<String>> = directoryController.subscribingUrls
    val optimisticPodcasts: StateFlow<Map<String, Podcast>> = directoryController.optimisticPodcasts
    val optimisticUnsubscribedIds: StateFlow<Set<Long>> = directoryController.optimisticUnsubscribedIds
    val searchResults: StateFlow<List<DirectoryPodcast>> = directoryController.searchResults
    val searching: StateFlow<Boolean> = directoryController.searching
    val hasSearched: StateFlow<Boolean> = directoryController.hasSearched
    val searchPage: StateFlow<Int> = directoryController.searchPage
    val searchHasMore: StateFlow<Boolean> = directoryController.searchHasMore
    val searchError: StateFlow<String?> = directoryController.searchError
    val charts: StateFlow<List<DirectoryPodcast>> = directoryController.charts
    val chartsLoading: StateFlow<Boolean> = directoryController.chartsLoading
    val chartsError: StateFlow<String?> = directoryController.chartsError
    val previewSeed: StateFlow<DirectoryPodcast?> = directoryController.previewSeed
    val previewFeed: StateFlow<ParsedFeed?> = directoryController.previewFeed
    val previewLoading: StateFlow<Boolean> = directoryController.previewLoading
    val previewError: StateFlow<String?> = directoryController.previewError

    init {
        if (settingsStore.backgroundSyncEnabled.value) {
            GpodderBackgroundSync.apply(application, enabled = true, wifiOnly = settingsStore.wifiOnlySync.value)
        }
        if (settingsStore.autoDownloadEnabled.value) {
            AutoDownloadScheduler.apply(application, enabled = true, wifiOnly = settingsStore.autoDownloadWifiOnly.value)
        }
        if (settingsStore.autoBackupEnabled.value) {
            AutoBackupScheduler.apply(application, enabled = true)
        }
        if (settingsStore.newEpisodeNotify.value) {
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

    fun updateConnectionSettings(settings: ConnectionSettings) = settingsStore.updateConnectionSettings(settings)

    fun setBiometricLockEnabled(enabled: Boolean) = settingsStore.setBiometricLockEnabled(enabled)

    fun setBackgroundSyncEnabled(enabled: Boolean) = settingsStore.setBackgroundSyncEnabled(enabled)

    fun setWifiOnlySync(wifiOnly: Boolean) = settingsStore.setWifiOnlySync(wifiOnly)

    fun setAutoDownloadEnabled(enabled: Boolean) = settingsStore.setAutoDownloadEnabled(enabled)

    fun setAutoDownloadWifiOnly(wifiOnly: Boolean) = settingsStore.setAutoDownloadWifiOnly(wifiOnly)

    fun setAutoDeletePlayed(enabled: Boolean) = settingsStore.setAutoDeletePlayed(enabled)

    fun setAutoBackupEnabled(enabled: Boolean) = settingsStore.setAutoBackupEnabled(enabled)

    fun setDownloadLimitCount(count: Int) {
        settingsStore.setDownloadLimitCount(count)
        downloadController.enforceDownloadLimits()
    }

    fun setDownloadLimitMb(mb: Int) {
        settingsStore.setDownloadLimitMb(mb)
        downloadController.enforceDownloadLimits()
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

    fun setNewEpisodeNotify(enabled: Boolean) = settingsStore.setNewEpisodeNotify(enabled)

    fun refreshDownloads() = downloadController.refreshDownloads()

    fun localAudioPath(episodeId: Long): String? = downloadController.localAudioPath(episodeId)

    fun toggleDownload(episode: Episode) = downloadController.toggleDownload(episode)

    fun clearAllDownloads() = downloadController.clearAllDownloads()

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

    fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)

    fun setAccentColor(color: AccentColor) = settingsStore.setAccentColor(color)

    fun updatePlaybackSettings(settings: PlaybackSettings) = settingsStore.updatePlaybackSettings(settings)

    suspend fun databaseSizeBytes(): Long = withContext(Dispatchers.IO) {
        File(getApplication<Application>().filesDir, "mionmobile.db").length()
    }

    suspend fun copyDatabaseTo(output: java.io.OutputStream): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dbFile = File(getApplication<Application>().filesDir, "mionmobile.db")
            dbFile.inputStream().use { input -> input.copyTo(output) }
            true
        }.getOrDefault(false)
    }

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

    fun loadTranscript(episodeId: Long) = insights.loadTranscript(episodeId)

    fun runSemanticSearch(query: String) = insights.runSemanticSearch(query)

    fun askLibrary(question: String) = insights.askLibrary(question)

    suspend fun resolveLocalEpisodeId(remoteId: Long): Long? = insights.resolveLocalEpisodeId(remoteId)

    fun refreshMionStats() = insights.refreshMionStats()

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

    fun refreshQueue() = queueController.refreshQueue()

    fun toggleAutoPlay() = queueController.toggleAutoPlay()

    fun enqueueEpisode(episodeId: Long, playNext: Boolean = false) =
        queueController.enqueueEpisode(episodeId, playNext)

    fun removeFromQueue(episodeId: Long, showMessage: Boolean = true) =
        queueController.removeFromQueue(episodeId, showMessage)

    fun moveQueueItem(index: Int, delta: Int) = queueController.moveQueueItem(index, delta)

    fun sortQueueByTitle() = queueController.sortQueueByTitle()

    fun sortQueueByDuration() = queueController.sortQueueByDuration()

    fun shuffleQueue() = queueController.shuffleQueue()

    fun clearQueue() = queueController.clearQueue()

    fun advanceQueueAfter(finishedEpisodeId: Long): Episode? =
        queueController.advanceQueueAfter(finishedEpisodeId)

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
            if (next) downloadController.maybeAutoDeletePlayedDownload(view.episode.id)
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
            if (next) downloadController.maybeAutoDeletePlayedDownload(item.episode.id)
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

    fun addPodcast(url: String, optimisticItem: DirectoryPodcast? = null) =
        directoryController.addPodcast(url, optimisticItem)

    fun unsubscribePodcast(podcastId: Long, title: String, feedUrl: String? = null) =
        directoryController.unsubscribePodcast(podcastId, title, feedUrl)

    fun searchPodcasts(query: String, country: String, lang: String, page: Int = 1) =
        directoryController.searchPodcasts(query, country, lang, page)

    fun loadCharts(country: String, genreId: String?, limit: Int, force: Boolean = false) =
        directoryController.loadCharts(country, genreId, limit, force)

    fun openPreview(item: DirectoryPodcast) = directoryController.openPreview(item)

    fun closePreview() = directoryController.closePreview()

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
        val thresholdMs = playbackSettings.value.autoCompleteRemainingSeconds * 1000L
        viewModelScope.launch { repository.saveProgress(episodeId, positionMs, durationMs, thresholdMs) }
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        private const val RECENT_PAGE_SIZE = 30
    }
}
