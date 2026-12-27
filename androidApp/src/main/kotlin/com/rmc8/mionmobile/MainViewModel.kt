package com.rmc8.mionmobile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.BookmarkView
import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.ListeningStatsSummary
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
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
import com.rmc8.mionmobile.shared.fetchEpisodeChapters
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.ThemeMode
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private var outboxStatusRefresh: (() -> Unit)? = null
    private val repository = LibraryRepository(
        store = createPlatformStore(File(application.filesDir, "mionmobile.db").absolutePath),
        fetcher = createRssFetcher(defaultUserAgent()),
        onOutboxChanged = {
            MionBackgroundSync.scheduleImmediateRetry(application)
            outboxStatusRefresh?.invoke()
        },
    )
    private val settingsStore = MionSettingsStore(application)
    private val prefs = application.getSharedPreferences("mion_prefs", android.content.Context.MODE_PRIVATE)
    private val episodeSearchSource = RepositoryEpisodeSearchSource(repository)
    private val recentController = RecentEpisodesController(episodeSearchSource, viewModelScope)
    private val localSearchController = LocalSearchController(episodeSearchSource, viewModelScope)
    private val chaptersController = EpisodeChaptersController(
        fetchChapters = { url ->
            fetchEpisodeChapters(url, ConnectionSettings.load(prefs).toNetworkOptions())
        },
        scope = viewModelScope,
    )

    val recentEpisodes: StateFlow<List<RecentEpisode>> = recentController.episodes
    val recentLoading: StateFlow<Boolean> = recentController.loading
    val recentLoadingMore: StateFlow<Boolean> = recentController.loadingMore
    val recentHasMore: StateFlow<Boolean> = recentController.hasMore
    val recentUnplayedOnly: StateFlow<Boolean> = recentController.unplayedOnly
    val recentFavoritesOnly: StateFlow<Boolean> = recentController.favoritesOnly
    val recentQuery: StateFlow<String> = recentController.query
    val localSearchQuery: StateFlow<String> = localSearchController.query
    val localSearchResults: StateFlow<List<RecentEpisode>> = localSearchController.results
    val localSearchLoading: StateFlow<Boolean> = localSearchController.loading
    val episodeChapters: StateFlow<List<EpisodeChapter>> = chaptersController.chapters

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
    val mionPendingOutboxCount: StateFlow<Int> = mionSync.pendingOutboxCount
    val mionPendingOutboxError: StateFlow<String?> = mionSync.pendingOutboxError
    val mionCapabilities: StateFlow<com.rmc8.mionmobile.shared.MionCapabilities?> = mionSync.capabilities
    val mionRestoringBackup: StateFlow<Boolean> = mionSync.restoringBackup

    init {
        outboxStatusRefresh = { mionSync.refreshOutboxStatusAsync() }
    }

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
    val gpodderDevices: StateFlow<List<com.rmc8.mionmobile.shared.GpodderDevice>> = gpodderSync.devices
    val gpodderDevicesLoading: StateFlow<Boolean> = gpodderSync.devicesLoading
    val gpodderDevicesStatus: StateFlow<String?> = gpodderSync.devicesStatus

    private val directoryController = DirectoryController(
        repository = RepositoryDirectorySource(repository),
        directory = createPodcastDirectory(defaultUserAgent()),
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
    val feedRefreshIntervalMinutes: StateFlow<Int> = settingsStore.feedRefreshIntervalMinutes
    val mionBackgroundSyncEnabled: StateFlow<Boolean> = settingsStore.mionBackgroundSyncEnabled
    val mionBackgroundSyncWifiOnly: StateFlow<Boolean> = settingsStore.mionBackgroundSyncWifiOnly
    val mionBackgroundSyncIntervalMinutes: StateFlow<Int> = settingsStore.mionBackgroundSyncIntervalMinutes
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
        onSelectEpisode = { playEpisodeAt(it) },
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

    private val _refreshingAll = MutableStateFlow(false)
    val refreshingAll: StateFlow<Boolean> = _refreshingAll.asStateFlow()

    private val _pendingSeekMs = MutableStateFlow<Long?>(null)
    val pendingSeekMs: StateFlow<Long?> = _pendingSeekMs.asStateFlow()

    private val _playRequestId = MutableStateFlow(0L)
    val playRequestId: StateFlow<Long> = _playRequestId.asStateFlow()

    private val _allBookmarks = MutableStateFlow<List<BookmarkView>>(emptyList())
    val allBookmarks: StateFlow<List<BookmarkView>> = _allBookmarks.asStateFlow()

    private val playlistController = PlaylistController(
        application = application,
        repository = repository,
        scope = viewModelScope,
        onMessage = { _message.value = it },
    )
    val playlists: StateFlow<List<Playlist>> = playlistController.playlists
    val playlistEpisodes: StateFlow<List<EpisodeView>> = playlistController.playlistEpisodes

    private val localData = LocalDataController(
        application = application,
        repository = repository,
        podcasts = podcasts,
        scope = viewModelScope,
        onLibraryRestored = {
            mionSync.clearSyncState()
            gpodderSync.clearSyncState()
            if (mionBackgroundSyncEnabled.value) mionSync.startEventStream()
            refreshStats()
            refreshRecentEpisodes()
            refreshHistory()
            refreshQueue()
            refreshDownloads()
            refreshPlaylists()
            refreshAllBookmarks()
        },
        onLibraryUpdated = {
            refreshStats()
            refreshRecentEpisodes()
        },
        onMessage = { _message.value = it },
    )

    val adding: StateFlow<Boolean> = directoryController.adding

    private val _stats = MutableStateFlow(LibraryStats(0, 0))
    val stats: StateFlow<LibraryStats> = _stats.asStateFlow()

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
        if (settingsStore.feedRefreshIntervalMinutes.value > 0) {
            FeedRefreshScheduler.apply(application, settingsStore.feedRefreshIntervalMinutes.value)
        }
        if (settingsStore.mionBackgroundSyncEnabled.value) {
            MionBackgroundSync.apply(application, true, settingsStore.mionBackgroundSyncWifiOnly.value)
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

    fun notifySqliteRestoreFailed() = localData.notifySqliteRestoreFailed()

    fun restoreSqliteBackup(bytes: ByteArray) = localData.restoreSqliteBackup(bytes)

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

    fun setFeedRefreshInterval(minutes: Int) = settingsStore.setFeedRefreshInterval(minutes)

    fun setMionBackgroundSyncEnabled(enabled: Boolean) {
        settingsStore.setMionBackgroundSyncEnabled(enabled)
        if (enabled) mionSync.startEventStream() else mionSync.stopEventStream()
    }

    fun startMionEventStream() = mionSync.startEventStream()

    fun stopMionEventStream() = mionSync.stopEventStream()

    fun setMionBackgroundSyncWifiOnly(wifiOnly: Boolean) = settingsStore.setMionBackgroundSyncWifiOnly(wifiOnly)

    fun setMionBackgroundSyncInterval(minutes: Int) = settingsStore.setMionBackgroundSyncInterval(minutes)

    fun saveMionCredentials(baseUrl: String, apiKey: String) =
        mionSync.saveCredentials(baseUrl.trim(), apiKey.trim())

    fun refreshDownloads() = downloadController.refreshDownloads()

    fun localAudioPath(episodeId: Long): String? = downloadController.localAudioPath(episodeId)

    fun toggleDownload(episode: Episode) = downloadController.toggleDownload(episode)

    fun clearAllDownloads() = downloadController.clearAllDownloads()

    fun refreshAllBookmarks() {
        viewModelScope.launch {
            _allBookmarks.value = repository.allBookmarks()
        }
    }

    fun refreshPlaylists() = playlistController.refreshPlaylists()

    fun createPlaylist(name: String) = playlistController.createPlaylist(name)

    fun deletePlaylist(playlistId: Long) = playlistController.deletePlaylist(playlistId)

    fun loadPlaylistEpisodes(playlistId: Long) = playlistController.loadPlaylistEpisodes(playlistId)

    fun addToPlaylist(playlistId: Long, episodeId: Long) = playlistController.addToPlaylist(playlistId, episodeId)

    fun removeFromPlaylist(playlistId: Long, episodeId: Long) =
        playlistController.removeFromPlaylist(playlistId, episodeId)

    fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)

    fun setAccentColor(color: AccentColor) = settingsStore.setAccentColor(color)

    fun updatePlaybackSettings(settings: PlaybackSettings) = settingsStore.updatePlaybackSettings(settings)

    suspend fun databaseSizeBytes(): Long = localData.databaseSizeBytes()

    suspend fun copyDatabaseTo(output: java.io.OutputStream): Boolean = localData.copyDatabaseTo(output)

    fun notifySqliteExported(success: Boolean) = localData.notifySqliteExported(success)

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

    fun restoreMionBackup(uri: android.net.Uri) {
        mionSync.restoreBackup(uri) { result ->
            result.onSuccess {
                _message.value = getApplication<Application>().getString(R.string.msg_mion_backup_restored)
            }.onFailure { err ->
                _message.value = formatErrorMessage(
                    getApplication(),
                    err,
                    R.string.msg_mion_backup_restore_failed,
                )
            }
        }
    }

    suspend fun remoteStreamUrl(episodeId: Long): String? {
        val baseUrl = mionServerUrl.value.trim().trimEnd('/')
        val apiKey = mionApiKey.value.trim()
        if (baseUrl.isEmpty() || apiKey.isEmpty()) return null
        val remoteId = repository.episodeRemoteId(episodeId) ?: return null
        return com.rmc8.mionmobile.shared.buildMionMediaUrl(baseUrl, remoteId)
    }

    fun loadTranscript(episodeId: Long) = insights.loadTranscript(episodeId)

    fun runSemanticSearch(query: String) = insights.runSemanticSearch(query)

    fun askLibrary(question: String) = insights.askLibrary(question)

    suspend fun resolveLocalEpisodeId(remoteId: Long): Long? = insights.resolveLocalEpisodeId(remoteId)

    fun refreshMionStats() = insights.refreshMionStats()

    fun syncGpodder(baseUrl: String, username: String, secret: String, deviceId: String) {
        gpodderSync.sync(baseUrl, username, secret, deviceId)
    }

    fun loadGpodderDevices(baseUrl: String, username: String, secret: String) {
        gpodderSync.loadDevices(baseUrl, username, secret)
    }

    fun saveGpodderDevice(baseUrl: String, username: String, secret: String, deviceId: String, caption: String) {
        gpodderSync.saveDevice(baseUrl, username, secret, deviceId, caption)
    }

    fun exportOpmlText(): String = localData.exportOpmlText()

    fun notifyOpmlExported() = localData.notifyOpmlExported()

    fun importOpmlText(xml: String) = localData.importOpmlText(xml)

    fun notifyOpmlImportFailed() = localData.notifyOpmlImportFailed()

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
            MionWidgetProvider.updateAll(getApplication())
        }
    }

    fun importLocalAudio(uris: List<android.net.Uri>) = localData.importLocalAudio(uris)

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

    fun refreshAllPodcasts() {
        if (_refreshingAll.value) return
        val podcasts = repository.podcasts.value
        if (podcasts.isEmpty()) return
        _refreshingAll.value = true
        viewModelScope.launch {
            try {
                val updated = repository.refreshAllPodcasts()
                refreshStats()
                refreshRecentEpisodes()
                _message.value = getApplication<Application>().getString(
                    R.string.msg_refreshed_all,
                    updated,
                    podcasts.size,
                )
            } finally {
                _refreshingAll.value = false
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
            recentController.updateCompleted(view.episode.id, next)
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
            recentController.updateCompleted(item.episode.id, next)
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
            recentController.updateFavorited(episodeId, next)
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
        _playRequestId.value += 1L
        _selectedEpisode.value = episode
    }

    fun consumePendingSeekMs(): Long? {
        val value = _pendingSeekMs.value
        _pendingSeekMs.value = null
        return value
    }

    fun restoreSelectedEpisode(episodeId: Long) {
        if (_selectedEpisode.value != null) return
        viewModelScope.launch {
            val episode = repository.episodeView(episodeId)?.episode ?: return@launch
            if (_selectedEpisode.value == null) {
                _selectedEpisode.value = episode
            }
        }
    }

    fun loadEpisodeChapters(episode: Episode?) = chaptersController.load(episode)

    fun refreshRecentEpisodes() = recentController.refresh()

    fun loadMoreRecentEpisodes() = recentController.loadMore()

    fun setRecentUnplayedOnly(enabled: Boolean) = recentController.setUnplayedOnly(enabled)

    fun setRecentFavoritesOnly(enabled: Boolean) = recentController.setFavoritesOnly(enabled)

    fun setRecentQuery(query: String) = recentController.setQuery(query)

    fun searchLocalEpisodes(query: String) = localSearchController.search(query)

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

    suspend fun savedPositionMs(episodeId: Long): Long = repository.progress(episodeId)?.positionMs ?: 0L

    fun saveProgress(episodeId: Long, positionMs: Long, durationMs: Long) {
        val thresholdMs = playbackSettings.value.autoCompleteRemainingSeconds * 1000L
        viewModelScope.launch { repository.saveProgress(episodeId, positionMs, durationMs, thresholdMs) }
    }

    fun clearMessage() {
        _message.value = null
    }
}
