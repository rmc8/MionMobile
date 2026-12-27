package com.rmc8.mionmobile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.BookmarksScreen
import com.rmc8.mionmobile.ui.DiscoverScreen
import com.rmc8.mionmobile.ui.HistoryScreen
import com.rmc8.mionmobile.ui.HostsScreen
import com.rmc8.mionmobile.ui.LocalSearchScreen
import com.rmc8.mionmobile.ui.NewEpisodesScreen
import com.rmc8.mionmobile.ui.PlaylistDetailScreen
import com.rmc8.mionmobile.ui.PlaylistsScreen
import com.rmc8.mionmobile.ui.QueueScreen
import com.rmc8.mionmobile.ui.StatsScreen
import com.rmc8.mionmobile.ui.SubscriptionsScreen

@Composable
internal fun NewEpisodesNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    selectedEpisode: com.rmc8.mionmobile.shared.Episode?,
    playbackSettings: com.rmc8.mionmobile.ui.PlaybackSettings,
    contentPadding: PaddingValues,
    onSelectTopLevel: (NavKey) -> Unit,
    onAddToPlaylist: (Long) -> Unit,
) {
    val recentEpisodes by viewModel.recentEpisodes.collectAsStateWithLifecycle()
    val recentLoading by viewModel.recentLoading.collectAsStateWithLifecycle()
    val recentLoadingMore by viewModel.recentLoadingMore.collectAsStateWithLifecycle()
    val refreshingAll by viewModel.refreshingAll.collectAsStateWithLifecycle()
    val recentHasMore by viewModel.recentHasMore.collectAsStateWithLifecycle()
    val recentUnplayedOnly by viewModel.recentUnplayedOnly.collectAsStateWithLifecycle()
    val recentFavoritesOnly by viewModel.recentFavoritesOnly.collectAsStateWithLifecycle()
    val recentQuery by viewModel.recentQuery.collectAsStateWithLifecycle()
    NewEpisodesScreen(
        items = recentEpisodes,
        loading = recentLoading,
        loadingMore = recentLoadingMore,
        refreshingAll = refreshingAll,
        onRefreshAll = viewModel::refreshAllPodcasts,
        unplayedOnly = recentUnplayedOnly,
        favoritesOnly = recentFavoritesOnly,
        query = recentQuery,
        onToggleUnplayed = viewModel::setRecentUnplayedOnly,
        onToggleFavorites = viewModel::setRecentFavoritesOnly,
        onQueryChange = viewModel::setRecentQuery,
        hasMore = recentHasMore,
        selectedEpisodeId = selectedEpisode?.id,
        swipeRightAction = playbackSettings.swipeRightAction,
        swipeLeftAction = playbackSettings.swipeLeftAction,
        contentPadding = contentPadding,
        onLoadMore = viewModel::loadMoreRecentEpisodes,
        onPlayEpisode = viewModel::playEpisodeAt,
        onEnqueue = { id -> viewModel.enqueueEpisode(id) },
        onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
        onToggleFavorite = { item ->
            viewModel.toggleEpisodeFavorite(item.episode.id, item.episode.podcastId, item.isFavorited)
        },
        onToggleCompleted = { item -> viewModel.toggleRecentEpisodeCompleted(item) },
        onAddToPlaylist = onAddToPlaylist,
        onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
        onOpenPodcast = { podcastId -> backStack.add(PodcastRoute(podcastId)) },
        onOpenDiscover = { onSelectTopLevel(DiscoverRoute) },
    )
}

@Composable
internal fun SubscriptionsNavEntry(
    visiblePodcasts: List<Podcast>,
    contentPadding: PaddingValues,
    backStack: NavBackStack<NavKey>,
    onSelectTopLevel: (NavKey) -> Unit,
) {
    SubscriptionsScreen(
        podcasts = visiblePodcasts,
        contentPadding = contentPadding,
        onOpenPodcast = { podcast ->
            if (podcast.id > 0L) backStack.add(PodcastRoute(podcast.id))
        },
        onOpenDiscover = { onSelectTopLevel(DiscoverRoute) },
    )
}

@Composable
internal fun DiscoverNavEntry(
    viewModel: MainViewModel,
    visiblePodcasts: List<Podcast>,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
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

@Composable
internal fun HistoryNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshHistory() }
    HistoryScreen(
        items = history,
        contentPadding = contentPadding,
        onPlay = { ep -> viewModel.playEpisodeAt(ep) },
        onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
    )
}

@Composable
internal fun HostsNavEntry(
    podcasts: List<Podcast>,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
    HostsScreen(
        podcasts = podcasts,
        contentPadding = contentPadding,
        onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
    )
}

@Composable
internal fun BookmarksNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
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

@Composable
internal fun PlaylistsNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshPlaylists() }
    PlaylistsScreen(
        playlists = playlists,
        contentPadding = contentPadding,
        onCreatePlaylist = viewModel::createPlaylist,
        onDeletePlaylist = viewModel::deletePlaylist,
        onOpenPlaylist = { id -> backStack.add(PlaylistRoute(id)) },
    )
}

@Composable
internal fun PlaylistDetailNavEntry(
    route: PlaylistRoute,
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    selectedEpisodeId: Long?,
    contentPadding: PaddingValues,
) {
    val playlistEpisodes by viewModel.playlistEpisodes.collectAsStateWithLifecycle()
    LaunchedEffect(route.playlistId) {
        viewModel.refreshPlaylists()
        viewModel.loadPlaylistEpisodes(route.playlistId)
    }
    PlaylistDetailScreen(
        episodes = playlistEpisodes,
        selectedEpisodeId = selectedEpisodeId,
        contentPadding = contentPadding,
        onPlay = { ep -> viewModel.playEpisodeAt(ep) },
        onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
        onRemove = { epId -> viewModel.removeFromPlaylist(route.playlistId, epId) },
    )
}

@Composable
internal fun QueueNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    player: PlayerController,
    selectedEpisodeId: Long?,
    contentPadding: PaddingValues,
    onSelectTopLevel: (NavKey) -> Unit,
) {
    val queueItems by viewModel.queue.collectAsStateWithLifecycle()
    val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
    QueueScreen(
        items = queueItems,
        autoPlay = autoPlay,
        playbackSpeed = player.playbackSpeed,
        selectedEpisodeId = selectedEpisodeId,
        contentPadding = contentPadding,
        onPlay = viewModel::playEpisodeAt,
        onPlayFromStart = { ep -> viewModel.playEpisodeAt(ep, startPositionMs = 0L) },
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

@Composable
internal fun StatsNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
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

@Composable
internal fun LocalSearchNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
    val query by viewModel.localSearchQuery.collectAsStateWithLifecycle()
    val results by viewModel.localSearchResults.collectAsStateWithLifecycle()
    val loading by viewModel.localSearchLoading.collectAsStateWithLifecycle()
    LocalSearchScreen(
        query = query,
        results = results,
        loading = loading,
        contentPadding = contentPadding,
        onQueryChange = viewModel::searchLocalEpisodes,
        onOpenEpisode = { episodeId -> backStack.add(EpisodeRoute(episodeId)) },
    )
}
