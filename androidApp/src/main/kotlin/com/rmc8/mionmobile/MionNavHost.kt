package com.rmc8.mionmobile

import android.os.Build
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.BookmarksScreen
import com.rmc8.mionmobile.ui.DiscoverScreen
import com.rmc8.mionmobile.ui.EpisodeDetailScreen
import com.rmc8.mionmobile.ui.HistoryScreen
import com.rmc8.mionmobile.ui.HostsScreen
import com.rmc8.mionmobile.ui.NewEpisodesScreen
import com.rmc8.mionmobile.ui.PlaylistDetailScreen
import com.rmc8.mionmobile.ui.PlaylistPickerDialog
import com.rmc8.mionmobile.ui.PlaylistsScreen
import com.rmc8.mionmobile.ui.PodcastDetailScreen
import com.rmc8.mionmobile.ui.QueueScreen
import com.rmc8.mionmobile.ui.SemanticSearchScreen
import com.rmc8.mionmobile.ui.SettingsScreen
import com.rmc8.mionmobile.ui.StatsScreen
import com.rmc8.mionmobile.ui.SubscriptionsScreen
import com.rmc8.mionmobile.ui.TranscriptScreen
import kotlinx.coroutines.launch

@Composable
internal fun MionNavHost(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    podcasts: List<Podcast>,
    visiblePodcasts: List<Podcast>,
    player: PlayerController,
    launchers: MionFileLaunchers,
    onSelectTopLevel: (NavKey) -> Unit,
    contentPadding: PaddingValues,
) {
    val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val playbackSettings by viewModel.playbackSettings.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var playlistPickerEpisodeId by remember { mutableStateOf<Long?>(null) }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        modifier = Modifier.fillMaxSize().consumeWindowInsets(contentPadding),
        entryProvider = entryProvider {
            entry<NewEpisodesRoute> {
                val recentEpisodes by viewModel.recentEpisodes.collectAsStateWithLifecycle()
                val recentLoading by viewModel.recentLoading.collectAsStateWithLifecycle()
                val recentLoadingMore by viewModel.recentLoadingMore.collectAsStateWithLifecycle()
                val recentHasMore by viewModel.recentHasMore.collectAsStateWithLifecycle()
                NewEpisodesScreen(
                    items = recentEpisodes,
                    loading = recentLoading,
                    loadingMore = recentLoadingMore,
                    hasMore = recentHasMore,
                    selectedEpisodeId = selectedEpisode?.id,
                    swipeRightAction = playbackSettings.swipeRightAction,
                    swipeLeftAction = playbackSettings.swipeLeftAction,
                    contentPadding = contentPadding,
                    onLoadMore = viewModel::loadMoreRecentEpisodes,
                    onPlayEpisode = viewModel::selectEpisode,
                    onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                    onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
                    onToggleFavorite = { item ->
                        viewModel.toggleEpisodeFavorite(item.episode.id, item.episode.podcastId, item.isFavorited)
                    },
                    onToggleCompleted = { item -> viewModel.toggleRecentEpisodeCompleted(item) },
                    onAddToPlaylist = { epId ->
                        viewModel.refreshPlaylists()
                        playlistPickerEpisodeId = epId
                    },
                    onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                    onOpenPodcast = { podcastId -> backStack.add(PodcastRoute(podcastId)) },
                    onOpenDiscover = { onSelectTopLevel(DiscoverRoute) },
                )
            }
            entry<SubscriptionsRoute> {
                SubscriptionsScreen(
                    podcasts = visiblePodcasts,
                    contentPadding = contentPadding,
                    onOpenPodcast = { podcast ->
                        if (podcast.id > 0L) backStack.add(PodcastRoute(podcast.id))
                    },
                    onOpenDiscover = { onSelectTopLevel(DiscoverRoute) },
                )
            }
            entry<DiscoverRoute> {
                val subscribedByUrl = remember(visiblePodcasts) {
                    visiblePodcasts.associate { it.feedUrl to it.id }
                }
                val subscribingUrls by viewModel.subscribingUrls.collectAsStateWithLifecycle()
                val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
                val searching by viewModel.searching.collectAsStateWithLifecycle()
                val hasSearched by viewModel.hasSearched.collectAsStateWithLifecycle()
                val searchPage by viewModel.searchPage.collectAsStateWithLifecycle()
                val searchHasMore by viewModel.searchHasMore.collectAsStateWithLifecycle()
                val searchError by viewModel.searchError.collectAsStateWithLifecycle()
                val charts by viewModel.charts.collectAsStateWithLifecycle()
                val chartsLoading by viewModel.chartsLoading.collectAsStateWithLifecycle()
                val chartsError by viewModel.chartsError.collectAsStateWithLifecycle()
                val previewSeed by viewModel.previewSeed.collectAsStateWithLifecycle()
                val previewFeed by viewModel.previewFeed.collectAsStateWithLifecycle()
                val previewLoading by viewModel.previewLoading.collectAsStateWithLifecycle()
                val previewError by viewModel.previewError.collectAsStateWithLifecycle()
                val adding by viewModel.adding.collectAsStateWithLifecycle()
                DiscoverScreen(
                    subscribedByUrl = subscribedByUrl,
                    subscribingUrls = subscribingUrls,
                    searchResults = searchResults,
                    searching = searching,
                    hasSearched = hasSearched,
                    searchPage = searchPage,
                    searchHasMore = searchHasMore,
                    searchError = searchError,
                    charts = charts,
                    chartsLoading = chartsLoading,
                    chartsError = chartsError,
                    previewSeed = previewSeed,
                    previewFeed = previewFeed,
                    previewLoading = previewLoading,
                    previewError = previewError,
                    addingRss = adding,
                    contentPadding = contentPadding,
                    onSearch = viewModel::searchPodcasts,
                    onLoadCharts = viewModel::loadCharts,
                    onOpenPreview = viewModel::openPreview,
                    onClosePreview = viewModel::closePreview,
                    onSubscribe = { url, item -> viewModel.addPodcast(url, item) },
                    onUnsubscribe = viewModel::unsubscribePodcast,
                    onOpenPodcast = { id ->
                        if (id > 0L) backStack.add(PodcastRoute(id))
                    },
                )
            }
            entry<HistoryRoute> {
                val history by viewModel.history.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.refreshHistory() }
                HistoryScreen(
                    items = history,
                    contentPadding = contentPadding,
                    onPlay = { ep -> viewModel.playEpisodeAt(ep) },
                    onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                )
            }
            entry<HostsRoute> {
                HostsScreen(
                    podcasts = podcasts,
                    contentPadding = contentPadding,
                    onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
                )
            }
            entry<BookmarksRoute> {
                val allBookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.refreshAllBookmarks() }
                BookmarksScreen(
                    items = allBookmarks,
                    contentPadding = contentPadding,
                    onOpenEpisode = { epId, posMs ->
                        if (posMs != null) {
                            viewModel.loadEpisodeDetail(epId)
                        }
                        backStack.add(EpisodeRoute(epId))
                    },
                    onDeleteBookmark = { epId, bmId -> viewModel.deleteBookmark(epId, bmId) },
                )
            }
            entry<PlaylistsRoute> {
                LaunchedEffect(Unit) { viewModel.refreshPlaylists() }
                PlaylistsScreen(
                    playlists = playlists,
                    contentPadding = contentPadding,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onOpenPlaylist = { id -> backStack.add(PlaylistRoute(id)) },
                )
            }
            entry<PlaylistRoute> { route ->
                val playlistEpisodes by viewModel.playlistEpisodes.collectAsStateWithLifecycle()
                LaunchedEffect(route.playlistId) {
                    viewModel.refreshPlaylists()
                    viewModel.loadPlaylistEpisodes(route.playlistId)
                }
                PlaylistDetailScreen(
                    episodes = playlistEpisodes,
                    selectedEpisodeId = selectedEpisode?.id,
                    contentPadding = contentPadding,
                    onPlay = { ep -> viewModel.playEpisodeAt(ep) },
                    onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                    onRemove = { epId -> viewModel.removeFromPlaylist(route.playlistId, epId) },
                )
            }
            entry<QueueRoute> {
                val queueItems by viewModel.queue.collectAsStateWithLifecycle()
                val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
                QueueScreen(
                    items = queueItems,
                    autoPlay = autoPlay,
                    playbackSpeed = player.playbackSpeed,
                    selectedEpisodeId = selectedEpisode?.id,
                    contentPadding = contentPadding,
                    onPlay = viewModel::selectEpisode,
                    onMove = viewModel::moveQueueItem,
                    onShuffle = viewModel::shuffleQueue,
                    onToggleAutoPlay = viewModel::toggleAutoPlay,
                    onRemove = { id -> viewModel.removeFromQueue(id) },
                    onClear = viewModel::clearQueue,
                    onOpenNewEpisodes = { onSelectTopLevel(NewEpisodesRoute) },
                    onSortTitle = viewModel::sortQueueByTitle,
                    onSortDuration = viewModel::sortQueueByDuration,
                )
            }
            entry<StatsRoute> {
                val stats by viewModel.stats.collectAsStateWithLifecycle()
                val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
                val mionStats by viewModel.mionStats.collectAsStateWithLifecycle()
                val mionStatsLoading by viewModel.mionStatsLoading.collectAsStateWithLifecycle()
                val mionStatsError by viewModel.mionStatsError.collectAsStateWithLifecycle()
                val yearReview by viewModel.yearReview.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    viewModel.refreshStats()
                    viewModel.refreshMionStats()
                }
                StatsScreen(
                    libraryStats = stats,
                    listeningStats = listeningStats,
                    mionStats = mionStats,
                    mionStatsLoading = mionStatsLoading,
                    mionStatsError = mionStatsError,
                    yearReview = yearReview,
                    contentPadding = contentPadding,
                    onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
                )
            }
            entry<SettingsRoute> {
                val context = LocalContext.current
                val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                val accentColor by viewModel.accentColor.collectAsStateWithLifecycle()
                val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
                val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                val stats by viewModel.stats.collectAsStateWithLifecycle()
                val mionServerUrl by viewModel.mionServerUrl.collectAsStateWithLifecycle()
                val mionApiKey by viewModel.mionApiKey.collectAsStateWithLifecycle()
                val mionTesting by viewModel.mionTesting.collectAsStateWithLifecycle()
                val mionSyncing by viewModel.mionSyncing.collectAsStateWithLifecycle()
                val mionConnectionStatus by viewModel.mionConnectionStatus.collectAsStateWithLifecycle()
                val gpodderServerUrl by viewModel.gpodderServerUrl.collectAsStateWithLifecycle()
                val gpodderUsername by viewModel.gpodderUsername.collectAsStateWithLifecycle()
                val gpodderSecret by viewModel.gpodderSecret.collectAsStateWithLifecycle()
                val gpodderDeviceId by viewModel.gpodderDeviceId.collectAsStateWithLifecycle()
                val gpodderSyncing by viewModel.gpodderSyncing.collectAsStateWithLifecycle()
                val gpodderStatus by viewModel.gpodderStatus.collectAsStateWithLifecycle()
                val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
                val backgroundSyncEnabled by viewModel.backgroundSyncEnabled.collectAsStateWithLifecycle()
                val wifiOnlySync by viewModel.wifiOnlySync.collectAsStateWithLifecycle()
                val connectionSettings by viewModel.connectionSettings.collectAsStateWithLifecycle()
                val autoDownloadEnabled by viewModel.autoDownloadEnabled.collectAsStateWithLifecycle()
                val autoDownloadWifiOnly by viewModel.autoDownloadWifiOnly.collectAsStateWithLifecycle()
                val autoDeletePlayed by viewModel.autoDeletePlayed.collectAsStateWithLifecycle()
                val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
                val downloadLimitCount by viewModel.downloadLimitCount.collectAsStateWithLifecycle()
                val downloadLimitMb by viewModel.downloadLimitMb.collectAsStateWithLifecycle()
                val newEpisodeNotify by viewModel.newEpisodeNotify.collectAsStateWithLifecycle()
                val dbBytes by produceState(0L) {
                    value = viewModel.databaseSizeBytes()
                }
                val currentLanguage = remember(context) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val lm = context.getSystemService(android.app.LocaleManager::class.java)
                        AppLanguage.fromTag(lm?.applicationLocales?.toLanguageTags()?.substringBefore(','))
                    } else {
                        AppLanguage.SYSTEM
                    }
                }
                SettingsScreen(
                    themeMode = themeMode,
                    accentColor = accentColor,
                    currentLanguage = currentLanguage,
                    playbackSettings = playbackSettings,
                    autoPlay = autoPlay,
                    downloadCount = downloads.size,
                    downloadBytes = downloads.values.sumOf { it.sizeBytes },
                    dbBytes = dbBytes,
                    podcastCount = podcasts.size,
                    episodeCount = stats.episodeCount,
                    mionServerUrl = mionServerUrl,
                    mionApiKey = mionApiKey,
                    mionTesting = mionTesting,
                    mionSyncing = mionSyncing,
                    mionConnectionStatus = mionConnectionStatus,
                    gpodderServerUrl = gpodderServerUrl,
                    gpodderUsername = gpodderUsername,
                    gpodderSecret = gpodderSecret,
                    gpodderDeviceId = gpodderDeviceId,
                    gpodderSyncing = gpodderSyncing,
                    gpodderStatus = gpodderStatus,
                    biometricLockEnabled = biometricLockEnabled,
                    backgroundSyncEnabled = backgroundSyncEnabled,
                    wifiOnlySync = wifiOnlySync,
                    connectionSettings = connectionSettings,
                    autoDownloadEnabled = autoDownloadEnabled,
                    autoDownloadWifiOnly = autoDownloadWifiOnly,
                    autoDeletePlayed = autoDeletePlayed,
                    autoBackupEnabled = autoBackupEnabled,
                    downloadLimitCount = downloadLimitCount,
                    downloadLimitMb = downloadLimitMb,
                    newEpisodeNotify = newEpisodeNotify,
                    contentPadding = contentPadding,
                    onSelectTheme = viewModel::setThemeMode,
                    onSelectAccent = viewModel::setAccentColor,
                    onSelectLanguage = { lang ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val lm = context.getSystemService(android.app.LocaleManager::class.java)
                            lm?.applicationLocales = if (lang == AppLanguage.SYSTEM) {
                                android.os.LocaleList.getEmptyLocaleList()
                            } else {
                                android.os.LocaleList.forLanguageTags(lang.tag)
                            }
                        }
                    },
                    onUpdatePlaybackSettings = { next ->
                        viewModel.updatePlaybackSettings(next)
                        player.setSpeed(next.defaultSpeed)
                    },
                    onToggleAutoPlay = viewModel::toggleAutoPlay,
                    onClearDownloads = viewModel::clearAllDownloads,
                    onExportOpml = launchers.exportOpml,
                    onImportOpml = launchers.importOpml,
                    onExportSqliteBackup = launchers.exportSqlite,
                    onTestMionConnection = viewModel::saveAndTestMionServer,
                    onSyncMionSubscriptions = viewModel::syncSubscriptionsFromMion,
                    onDownloadMionBackup = launchers.exportMionBackup,
                    onSyncGpodder = viewModel::syncGpodder,
                    onToggleBiometricLock = viewModel::setBiometricLockEnabled,
                    onToggleBackgroundSync = viewModel::setBackgroundSyncEnabled,
                    onToggleWifiOnly = viewModel::setWifiOnlySync,
                    onUpdateConnectionSettings = viewModel::updateConnectionSettings,
                    onToggleAutoDownload = viewModel::setAutoDownloadEnabled,
                    onToggleAutoDownloadWifi = viewModel::setAutoDownloadWifiOnly,
                    onRestoreSqliteBackup = launchers.restoreSqlite,
                    onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayed,
                    onToggleAutoBackup = viewModel::setAutoBackupEnabled,
                    onSelectDownloadLimitCount = viewModel::setDownloadLimitCount,
                    onSelectDownloadLimitMb = viewModel::setDownloadLimitMb,
                    onImportLocalAudio = launchers.importLocalAudio,
                    onToggleNewEpisodeNotify = viewModel::setNewEpisodeNotify,
                    onScanMionQr = {
                        val options = GmsBarcodeScannerOptions.Builder()
                            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                            .enableAutoZoom()
                            .build()
                        GmsBarcodeScanning.getClient(context, options)
                            .startScan()
                            .addOnSuccessListener { barcode ->
                                val raw = barcode.rawValue
                                if (raw != null) {
                                    viewModel.applyMionQrPayload(raw)
                                }
                            }
                            .addOnFailureListener {
                                viewModel.notifyQrScanFailed()
                            }
                    },
                )
            }
            entry<PodcastRoute> { route ->
                val episodeViews by viewModel.episodeViews.collectAsStateWithLifecycle()
                val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                val refreshingPodcastId by viewModel.refreshingPodcastId.collectAsStateWithLifecycle()
                val podcastSettings by viewModel.podcastSettings.collectAsStateWithLifecycle()
                val podcastTags by viewModel.podcastTags.collectAsStateWithLifecycle()
                val podcastFolder by viewModel.podcastFolder.collectAsStateWithLifecycle()
                val folders by viewModel.folders.collectAsStateWithLifecycle()
                LaunchedEffect(route.podcastId) {
                    viewModel.loadEpisodeViews(route.podcastId)
                    viewModel.loadPodcastSettings(route.podcastId)
                    viewModel.loadPodcastMeta(route.podcastId)
                }
                val targetPodcast = podcasts.firstOrNull { it.id == route.podcastId }
                PodcastDetailScreen(
                    podcast = targetPodcast,
                    episodes = episodeViews,
                    downloadedIds = downloads.keys,
                    refreshing = refreshingPodcastId == route.podcastId,
                    selectedEpisodeId = selectedEpisode?.id,
                    swipeRightAction = playbackSettings.swipeRightAction,
                    swipeLeftAction = playbackSettings.swipeLeftAction,
                    contentPadding = contentPadding,
                    onRefresh = { targetPodcast?.let(viewModel::refreshPodcast) },
                    onTogglePodcastFavorite = { targetPodcast?.let(viewModel::togglePodcastFavorite) },
                    onUnsubscribe = {
                        targetPodcast?.let {
                            viewModel.unsubscribePodcast(it.id, it.title, it.feedUrl)
                            backStack.removeLastOrNull()
                        }
                    },
                    onPlayEpisode = { ep -> viewModel.playEpisodeAt(ep) },
                    onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                    onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
                    onToggleCompleted = viewModel::toggleEpisodeCompleted,
                    onToggleFavorite = { view ->
                        viewModel.toggleEpisodeFavorite(view.episode.id, view.episode.podcastId, view.isFavorited)
                    },
                    onToggleDownload = viewModel::toggleDownload,
                    onAddToPlaylist = { epId ->
                        viewModel.refreshPlaylists()
                        playlistPickerEpisodeId = epId
                    },
                    onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                    podcastSettings = podcastSettings,
                    onSavePodcastSettings = viewModel::savePodcastSettings,
                    podcastTags = podcastTags,
                    podcastFolder = podcastFolder,
                    folders = folders,
                    onSavePodcastMeta = { tags, folderName ->
                        viewModel.savePodcastMeta(route.podcastId, tags, folderName)
                    },
                )
            }
            entry<EpisodeRoute> { route ->
                val currentEpisodeView by viewModel.currentEpisodeView.collectAsStateWithLifecycle()
                val episodeBookmarks by viewModel.episodeBookmarks.collectAsStateWithLifecycle()
                val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                val downloadingIds by viewModel.downloadingIds.collectAsStateWithLifecycle()
                val pausedDownloadIds by viewModel.pausedDownloadIds.collectAsStateWithLifecycle()
                LaunchedEffect(route.episodeId) { viewModel.loadEpisodeDetail(route.episodeId) }
                EpisodeDetailScreen(
                    view = currentEpisodeView,
                    bookmarks = episodeBookmarks,
                    isDownloaded = route.episodeId in downloads,
                    isDownloading = route.episodeId in downloadingIds,
                    isCurrentPlayingEpisode = selectedEpisode?.id == route.episodeId,
                    isDownloadPaused = route.episodeId in pausedDownloadIds,
                    currentPositionMs = player.positionMs,
                    contentPadding = contentPadding,
                    onPlay = { ep, seekMs -> viewModel.playEpisodeAt(ep, seekMs) },
                    onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                    onToggleCompleted = viewModel::toggleEpisodeCompleted,
                    onToggleFavorite = { view ->
                        viewModel.toggleEpisodeFavorite(view.episode.id, view.episode.podcastId, view.isFavorited)
                    },
                    onToggleDownload = viewModel::toggleDownload,
                    onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
                    onAddBookmark = { posSec, note -> viewModel.addBookmark(route.episodeId, posSec, note) },
                    onDeleteBookmark = { bmId -> viewModel.deleteBookmark(route.episodeId, bmId) },
                    onOpenTranscript = { backStack.add(TranscriptRoute(route.episodeId)) },
                )
            }
            entry<TranscriptRoute> { route ->
                val transcriptLoading by viewModel.transcriptLoading.collectAsStateWithLifecycle()
                val transcript by viewModel.transcript.collectAsStateWithLifecycle()
                val transcriptError by viewModel.transcriptError.collectAsStateWithLifecycle()
                LaunchedEffect(route.episodeId) { viewModel.loadTranscript(route.episodeId) }
                TranscriptScreen(
                    loading = transcriptLoading,
                    transcript = transcript,
                    error = transcriptError,
                    contentPadding = contentPadding,
                )
            }
            entry<SemanticSearchRoute> {
                val scope = rememberCoroutineScope()
                val semanticResults by viewModel.semanticResults.collectAsStateWithLifecycle()
                val semanticAnswer by viewModel.semanticAnswer.collectAsStateWithLifecycle()
                val semanticLoading by viewModel.semanticLoading.collectAsStateWithLifecycle()
                val semanticError by viewModel.semanticError.collectAsStateWithLifecycle()
                SemanticSearchScreen(
                    results = semanticResults,
                    answer = semanticAnswer,
                    loading = semanticLoading,
                    error = semanticError,
                    contentPadding = contentPadding,
                    onSearch = viewModel::runSemanticSearch,
                    onAsk = viewModel::askLibrary,
                    onOpenEpisode = { remoteId ->
                        scope.launch {
                            val localId = viewModel.resolveLocalEpisodeId(remoteId)
                            if (localId != null) {
                                viewModel.loadEpisodeDetail(localId)
                                backStack.add(EpisodeRoute(localId))
                            }
                        }
                    },
                )
            }
        },
    )

    playlistPickerEpisodeId?.let { targetEpisodeId ->
        PlaylistPickerDialog(
            playlists = playlists,
            episodeId = targetEpisodeId,
            onDismiss = { playlistPickerEpisodeId = null },
            onAddToPlaylist = { playlistId, episodeId ->
                viewModel.addToPlaylist(playlistId, episodeId)
                playlistPickerEpisodeId = null
            },
        )
    }
}
