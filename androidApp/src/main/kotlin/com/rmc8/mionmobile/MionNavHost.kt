package com.rmc8.mionmobile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.BookmarksScreen
import com.rmc8.mionmobile.ui.DiscoverScreen
import com.rmc8.mionmobile.ui.HistoryScreen
import com.rmc8.mionmobile.ui.HostsScreen
import com.rmc8.mionmobile.ui.NewEpisodesScreen
import com.rmc8.mionmobile.ui.PlaylistDetailScreen
import com.rmc8.mionmobile.ui.PlaylistPickerDialog
import com.rmc8.mionmobile.ui.PlaylistsScreen
import com.rmc8.mionmobile.ui.QueueScreen
import com.rmc8.mionmobile.ui.StatsScreen
import com.rmc8.mionmobile.ui.SubscriptionsScreen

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
                SettingsNavEntry(
                    viewModel = viewModel,
                    podcasts = podcasts,
                    playbackSettings = playbackSettings,
                    player = player,
                    launchers = launchers,
                    contentPadding = contentPadding,
                )
            }
            entry<PodcastRoute> { route ->
                PodcastNavEntry(
                    route = route,
                    viewModel = viewModel,
                    backStack = backStack,
                    podcasts = podcasts,
                    selectedEpisode = selectedEpisode,
                    playbackSettings = playbackSettings,
                    contentPadding = contentPadding,
                    onAddToPlaylist = { epId ->
                        viewModel.refreshPlaylists()
                        playlistPickerEpisodeId = epId
                    },
                )
            }
            entry<EpisodeRoute> { route ->
                EpisodeNavEntry(
                    route = route,
                    viewModel = viewModel,
                    backStack = backStack,
                    selectedEpisode = selectedEpisode,
                    player = player,
                    contentPadding = contentPadding,
                )
            }
            entry<TranscriptRoute> { route ->
                TranscriptNavEntry(
                    route = route,
                    viewModel = viewModel,
                    contentPadding = contentPadding,
                )
            }
            entry<SemanticSearchRoute> {
                SemanticSearchNavEntry(
                    viewModel = viewModel,
                    backStack = backStack,
                    contentPadding = contentPadding,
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
