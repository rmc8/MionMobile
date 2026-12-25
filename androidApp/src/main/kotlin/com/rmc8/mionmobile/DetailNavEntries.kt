package com.rmc8.mionmobile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.EpisodeDetailScreen
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.PodcastDetailScreen
import com.rmc8.mionmobile.ui.SemanticSearchScreen
import com.rmc8.mionmobile.ui.TranscriptScreen
import kotlinx.coroutines.launch

@Composable
internal fun PodcastNavEntry(
    route: PodcastRoute,
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    podcasts: List<Podcast>,
    selectedEpisode: Episode?,
    playbackSettings: PlaybackSettings,
    contentPadding: PaddingValues,
    onAddToPlaylist: (Long) -> Unit,
) {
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
        onAddToPlaylist = onAddToPlaylist,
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

@Composable
internal fun EpisodeNavEntry(
    route: EpisodeRoute,
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    selectedEpisode: Episode?,
    player: PlayerController,
    contentPadding: PaddingValues,
) {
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

@Composable
internal fun TranscriptNavEntry(
    route: TranscriptRoute,
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
) {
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

@Composable
internal fun SemanticSearchNavEntry(
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues,
) {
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
