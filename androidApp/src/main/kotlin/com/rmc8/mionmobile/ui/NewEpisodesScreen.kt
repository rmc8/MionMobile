package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.RecentEpisode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewEpisodesScreen(
    items: List<RecentEpisode>,
    loading: Boolean,
    loadingMore: Boolean,
    refreshingAll: Boolean,
    onRefreshAll: () -> Unit,
    unplayedOnly: Boolean,
    favoritesOnly: Boolean,
    query: String,
    onToggleUnplayed: (Boolean) -> Unit,
    onToggleFavorites: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    hasMore: Boolean,
    selectedEpisodeId: Long?,
    swipeRightAction: SwipeAction = SwipeAction.QUEUE,
    swipeLeftAction: SwipeAction = SwipeAction.MARK_PLAYED,
    contentPadding: PaddingValues,
    onLoadMore: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onEnqueue: (Long) -> Unit,
    onPlayNext: (Long) -> Unit,
    onToggleFavorite: (RecentEpisode) -> Unit,
    onToggleCompleted: (RecentEpisode) -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
    onOpenDiscover: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState, items.size, hasMore, loading, loadingMore) {
        if (!hasMore || loading || loadingMore || items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= items.lastIndex - 6
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        NewEpisodesHeader(
            refreshingAll = refreshingAll,
            onRefreshAll = onRefreshAll,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        NewEpisodesFilters(
            unplayedOnly = unplayedOnly,
            favoritesOnly = favoritesOnly,
            query = query,
            onToggleUnplayed = onToggleUnplayed,
            onToggleFavorites = onToggleFavorites,
            onQueryChange = onQueryChange,
        )
        PullToRefreshBox(
            isRefreshing = refreshingAll,
            onRefresh = onRefreshAll,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                loading && items.isEmpty() -> NewEpisodesLoadingState()
                items.isEmpty() -> NewEpisodesEmptyState(onOpenDiscover = onOpenDiscover)
                else -> NewEpisodesList(
                    items = items,
                    listState = listState,
                    loadingMore = loadingMore,
                    hasMore = hasMore,
                    selectedEpisodeId = selectedEpisodeId,
                    swipeRightAction = swipeRightAction,
                    swipeLeftAction = swipeLeftAction,
                    contentPadding = contentPadding,
                    onPlayEpisode = onPlayEpisode,
                    onEnqueue = onEnqueue,
                    onPlayNext = onPlayNext,
                    onToggleFavorite = onToggleFavorite,
                    onToggleCompleted = onToggleCompleted,
                    onAddToPlaylist = onAddToPlaylist,
                    onOpenEpisode = onOpenEpisode,
                    onOpenPodcast = onOpenPodcast,
                )
            }
        }
    }
}

@Composable
private fun NewEpisodesHeader(
    refreshingAll: Boolean,
    onRefreshAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.recent_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        IconButton(
            onClick = onRefreshAll,
            enabled = !refreshingAll,
            modifier = Modifier.size(48.dp),
        ) {
            if (refreshingAll) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.common_refresh),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun NewEpisodesFilters(
    unplayedOnly: Boolean,
    favoritesOnly: Boolean,
    query: String,
    onToggleUnplayed: (Boolean) -> Unit,
    onToggleFavorites: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = !unplayedOnly && !favoritesOnly,
            onClick = {
                if (unplayedOnly) onToggleUnplayed(false)
                if (favoritesOnly) onToggleFavorites(false)
            },
            label = { Text(stringResource(R.string.status_all)) },
        )
        FilterChip(
            selected = unplayedOnly,
            onClick = { onToggleUnplayed(!unplayedOnly) },
            label = { Text(stringResource(R.string.status_unplayed)) },
        )
        FilterChip(
            selected = favoritesOnly,
            onClick = { onToggleFavorites(!favoritesOnly) },
            label = { Text(stringResource(R.string.favorites_filter)) },
        )
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.podcast_search_episodes)) },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        colors = mionOutlineTextFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .mionFieldLabel(R.string.podcast_search_episodes),
    )
}

@Composable
private fun NewEpisodesLoadingState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NewEpisodesEmptyState(onOpenDiscover: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.recent_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onOpenDiscover,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(stringResource(R.string.recent_find_podcasts))
        }
    }
}

@Composable
private fun NewEpisodesList(
    items: List<RecentEpisode>,
    listState: LazyListState,
    loadingMore: Boolean,
    hasMore: Boolean,
    selectedEpisodeId: Long?,
    swipeRightAction: SwipeAction,
    swipeLeftAction: SwipeAction,
    contentPadding: PaddingValues,
    onPlayEpisode: (Episode) -> Unit,
    onEnqueue: (Long) -> Unit,
    onPlayNext: (Long) -> Unit,
    onToggleFavorite: (RecentEpisode) -> Unit,
    onToggleCompleted: (RecentEpisode) -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.episode.id },
            contentType = { _, _ -> "recent_episode" },
        ) { index, item ->
            EpisodeSwipeRow(
                completed = item.completed,
                isFavorited = item.isFavorited,
                rightAction = swipeRightAction,
                leftAction = swipeLeftAction,
                onEnqueue = { onEnqueue(item.episode.id) },
                onPlayNext = { onPlayNext(item.episode.id) },
                onToggleFavorite = { onToggleFavorite(item) },
                onToggleCompleted = { onToggleCompleted(item) },
            ) {
                RecentEpisodeRow(
                    item = item,
                    isPlaying = item.episode.id == selectedEpisodeId,
                    onPlay = { onPlayEpisode(item.episode) },
                    onEnqueue = { onEnqueue(item.episode.id) },
                    onPlayNext = { onPlayNext(item.episode.id) },
                    onToggleFavorite = { onToggleFavorite(item) },
                    onToggleCompleted = { onToggleCompleted(item) },
                    onAddToPlaylist = { onAddToPlaylist(item.episode.id) },
                    onOpenDetail = { onOpenEpisode(item.episode.id) },
                    onOpenPodcast = { onOpenPodcast(item.episode.podcastId) },
                )
            }
            if (index < items.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        item(contentType = "footer") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loadingMore -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    !hasMore -> {
                        Text(
                            text = stringResource(R.string.recent_end_of_list),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentEpisodeRow(
    item: RecentEpisode,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenPodcast: () -> Unit,
) {
    val episode = item.episode
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastArtwork(
            url = item.podcastImageUrl,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onOpenPodcast)
                .mionLabel(
                    stringResource(
                        R.string.accessibility_label_with_context,
                        stringResource(R.string.discover_open_show),
                        "${item.podcastTitle} — ${episode.title}",
                    ),
                ),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            val date = formatDate(episode.publishedAt)
            val duration = formatDurationSeconds(episode.durationSeconds)
            val tail = if (date != null) " · $date · $duration" else " · $duration"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.podcastTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = tail,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onPlay,
                modifier = Modifier
                    .size(48.dp)
                    .mionLabel(contextLabel(R.string.common_play, episode.title)),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
            EpisodeMoreMenu(
                isFavorited = item.isFavorited,
                completed = item.completed,
                itemTitle = episode.title,
                onPlayNext = onPlayNext,
                onEnqueue = onEnqueue,
                onToggleFavorite = onToggleFavorite,
                onToggleCompleted = onToggleCompleted,
                onAddToPlaylist = onAddToPlaylist,
                onOpenDetail = onOpenDetail,
            )
        }
    }
}
