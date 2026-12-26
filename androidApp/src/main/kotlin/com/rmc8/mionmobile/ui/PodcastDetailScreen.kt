package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastFolder
import com.rmc8.mionmobile.shared.PodcastPlaybackSettings

private enum class EpisodeStatusFilter(val labelRes: Int) {
    ALL(R.string.status_all),
    UNPLAYED(R.string.status_unplayed),
    IN_PROGRESS(R.string.status_in_progress),
    COMPLETED(R.string.status_completed),
    FAVORITES(R.string.status_favorites),
    DOWNLOADED(R.string.status_downloaded),
}

private enum class EpisodeSortOrder(val labelRes: Int) {
    NEWEST(R.string.sort_newest),
    OLDEST(R.string.sort_oldest),
    LONGEST(R.string.sort_longest),
    SHORTEST(R.string.sort_shortest),
    TITLE(R.string.sort_title),
}

@Composable
fun PodcastDetailScreen(
    podcast: Podcast?,
    episodes: List<EpisodeView>,
    downloadedIds: Set<Long>,
    refreshing: Boolean,
    selectedEpisodeId: Long?,
    swipeRightAction: SwipeAction = SwipeAction.QUEUE,
    swipeLeftAction: SwipeAction = SwipeAction.MARK_PLAYED,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onTogglePodcastFavorite: () -> Unit,
    onUnsubscribe: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onEnqueue: (Long) -> Unit,
    onPlayNext: (Long) -> Unit,
    onToggleCompleted: (EpisodeView) -> Unit,
    onToggleFavorite: (EpisodeView) -> Unit,
    onToggleDownload: (Episode) -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onOpenEpisode: (Long) -> Unit,
    podcastSettings: PodcastPlaybackSettings? = null,
    onSavePodcastSettings: (PodcastPlaybackSettings) -> Unit = {},
    podcastTags: List<String> = emptyList(),
    podcastFolder: PodcastFolder? = null,
    folders: List<PodcastFolder> = emptyList(),
    onSavePodcastMeta: (List<String>, String) -> Unit = { _, _ -> },
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf(EpisodeStatusFilter.ALL) }
    var sortOrder by rememberSaveable { mutableStateOf(EpisodeSortOrder.NEWEST) }
    var descriptionExpanded by rememberSaveable { mutableStateOf(false) }
    var unsubscribeDialogOpen by remember { mutableStateOf(false) }
    var playbackDialogOpen by remember { mutableStateOf(false) }
    var metaDialogOpen by remember { mutableStateOf(false) }

    val filteredEpisodes = remember(episodes, searchQuery, statusFilter, sortOrder, downloadedIds) {
        val q = searchQuery.trim().lowercase()
        val matched = episodes.filter { view ->
            val matchQuery = q.isEmpty() ||
                view.episode.title.lowercase().contains(q) ||
                view.episode.description?.lowercase()?.contains(q) == true
            val matchStatus = when (statusFilter) {
                EpisodeStatusFilter.ALL -> true
                EpisodeStatusFilter.UNPLAYED -> !view.completed && view.positionMs <= 0L
                EpisodeStatusFilter.IN_PROGRESS -> !view.completed && view.positionMs > 0L
                EpisodeStatusFilter.COMPLETED -> view.completed
                EpisodeStatusFilter.FAVORITES -> view.isFavorited
                EpisodeStatusFilter.DOWNLOADED -> view.episode.id in downloadedIds
            }
            matchQuery && matchStatus
        }
        when (sortOrder) {
            EpisodeSortOrder.NEWEST -> matched.sortedWith(compareByDescending<EpisodeView> { it.episode.publishedAt }.thenByDescending { it.episode.id })
            EpisodeSortOrder.OLDEST -> matched.sortedWith(compareBy<EpisodeView> { it.episode.publishedAt }.thenBy { it.episode.id })
            EpisodeSortOrder.LONGEST -> matched.sortedByDescending { it.episode.durationSeconds }
            EpisodeSortOrder.SHORTEST -> matched.sortedBy { it.episode.durationSeconds }
            EpisodeSortOrder.TITLE -> matched.sortedBy { it.episode.title.lowercase() }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        if (podcast != null) {
            item {
                PodcastHeader(
                    podcast = podcast,
                    episodeCount = episodes.size,
                    refreshing = refreshing,
                    descriptionExpanded = descriptionExpanded,
                    onToggleDescription = { descriptionExpanded = !descriptionExpanded },
                    onTogglePodcastFavorite = onTogglePodcastFavorite,
                    onRefresh = onRefresh,
                    onOpenPlaybackSettings = { playbackDialogOpen = true },
                    onOpenMetaSettings = { metaDialogOpen = true },
                    onOpenUnsubscribe = { unsubscribeDialogOpen = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.podcast_search_episodes)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = mionTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .mionFieldLabel(R.string.podcast_search_episodes),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MionSelect(
                        selectedValue = statusFilter,
                        options = EpisodeStatusFilter.entries.map { it to stringResource(it.labelRes) },
                        onSelect = { statusFilter = it },
                        modifier = Modifier.weight(1f),
                    )
                    MionSelect(
                        selectedValue = sortOrder,
                        options = EpisodeSortOrder.entries.map { it to stringResource(it.labelRes) },
                        onSelect = { sortOrder = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }

        if (filteredEpisodes.isEmpty()) {
            item {
                Text(
                    text = stringResource(
                        if (searchQuery.isNotBlank() || statusFilter != EpisodeStatusFilter.ALL) {
                            R.string.podcast_no_matching_episodes
                        } else {
                            R.string.common_no_episodes
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                )
            }
        } else {
            itemsIndexed(
                items = filteredEpisodes,
                key = { _, view -> view.episode.id },
                contentType = { _, _ -> "podcast_episode" },
            ) { index, view ->
                EpisodeSwipeRow(
                    completed = view.completed,
                    isFavorited = view.isFavorited,
                    rightAction = swipeRightAction,
                    leftAction = swipeLeftAction,
                    onEnqueue = { onEnqueue(view.episode.id) },
                    onPlayNext = { onPlayNext(view.episode.id) },
                    onToggleFavorite = { onToggleFavorite(view) },
                    onToggleCompleted = { onToggleCompleted(view) },
                ) {
                    PodcastEpisodeDetailRow(
                        view = view,
                        isDownloaded = view.episode.id in downloadedIds,
                        isPlaying = view.episode.id == selectedEpisodeId,
                        onOpenDetail = { onOpenEpisode(view.episode.id) },
                        onPlay = { onPlayEpisode(view.episode) },
                        onEnqueue = { onEnqueue(view.episode.id) },
                        onPlayNext = { onPlayNext(view.episode.id) },
                        onToggleCompleted = { onToggleCompleted(view) },
                        onToggleFavorite = { onToggleFavorite(view) },
                        onToggleDownload = { onToggleDownload(view.episode) },
                        onAddToPlaylist = { onAddToPlaylist(view.episode.id) },
                    )
                }
                if (index < filteredEpisodes.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
        }
    }

    if (metaDialogOpen && podcast != null) {
        PodcastMetaDialog(
            podcastTags = podcastTags,
            podcastFolder = podcastFolder,
            onDismiss = { metaDialogOpen = false },
            onSave = { tags, folderName ->
                onSavePodcastMeta(tags, folderName)
                metaDialogOpen = false
            },
        )
    }

    if (playbackDialogOpen && podcast != null) {
        PodcastPlaybackDialog(
            podcast = podcast,
            podcastSettings = podcastSettings,
            onDismiss = { playbackDialogOpen = false },
            onSave = { settings ->
                onSavePodcastSettings(settings)
                playbackDialogOpen = false
            },
        )
    }

    if (unsubscribeDialogOpen && podcast != null) {
        PodcastUnsubscribeDialog(
            onDismiss = { unsubscribeDialogOpen = false },
            onConfirm = {
                unsubscribeDialogOpen = false
                onUnsubscribe()
            },
        )
    }
}
