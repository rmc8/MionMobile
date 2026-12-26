package com.rmc8.mionmobile

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import com.rmc8.mionmobile.ui.PlaylistPickerDialog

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
                NewEpisodesNavEntry(
                    viewModel = viewModel,
                    backStack = backStack,
                    selectedEpisode = selectedEpisode,
                    playbackSettings = playbackSettings,
                    contentPadding = contentPadding,
                    onSelectTopLevel = onSelectTopLevel,
                    onAddToPlaylist = { epId ->
                        viewModel.refreshPlaylists()
                        playlistPickerEpisodeId = epId
                    },
                )
            }
            entry<SubscriptionsRoute> {
                SubscriptionsNavEntry(
                    visiblePodcasts = visiblePodcasts,
                    contentPadding = contentPadding,
                    backStack = backStack,
                    onSelectTopLevel = onSelectTopLevel,
                )
            }
            entry<DiscoverRoute> {
                DiscoverNavEntry(
                    viewModel = viewModel,
                    visiblePodcasts = visiblePodcasts,
                    backStack = backStack,
                    contentPadding = contentPadding,
                )
            }
            entry<HistoryRoute> {
                HistoryNavEntry(viewModel, backStack, contentPadding)
            }
            entry<HostsRoute> {
                HostsNavEntry(podcasts, backStack, contentPadding)
            }
            entry<BookmarksRoute> {
                BookmarksNavEntry(viewModel, backStack, contentPadding)
            }
            entry<PlaylistsRoute> {
                PlaylistsNavEntry(viewModel, backStack, contentPadding)
            }
            entry<PlaylistRoute> { route ->
                PlaylistDetailNavEntry(
                    route = route,
                    viewModel = viewModel,
                    backStack = backStack,
                    selectedEpisodeId = selectedEpisode?.id,
                    contentPadding = contentPadding,
                )
            }
            entry<QueueRoute> {
                QueueNavEntry(
                    viewModel = viewModel,
                    backStack = backStack,
                    player = player,
                    selectedEpisodeId = selectedEpisode?.id,
                    contentPadding = contentPadding,
                    onSelectTopLevel = onSelectTopLevel,
                )
            }
            entry<StatsRoute> {
                StatsNavEntry(viewModel, backStack, contentPadding)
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
            entry<LocalSearchRoute> {
                LocalSearchNavEntry(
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
