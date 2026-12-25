package com.rmc8.mionmobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastFolder
import com.rmc8.mionmobile.shared.PodcastPlaybackSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

@OptIn(ExperimentalLayoutApi::class)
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        PodcastArtwork(
                            url = podcast.imageUrl,
                            contentDescription = podcast.title,
                            modifier = Modifier.size(84.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = podcast.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            podcast.author?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = stringResource(R.string.common_episode_count, episodes.size),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        onClick = onTogglePodcastFavorite,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = if (podcast.isFavorited) {
                                            ButtonDefaults.outlinedButtonColors(
                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                contentColor = MaterialTheme.colorScheme.onSecondary,
                                            )
                                        } else {
                                            ButtonDefaults.outlinedButtonColors()
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(
                                                if (podcast.isFavorited) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = stringResource(
                                                if (podcast.isFavorited) R.string.favorite_remove else R.string.favorite_add,
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onRefresh,
                                        enabled = !refreshing,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_refresh),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = stringResource(if (refreshing) R.string.common_refreshing else R.string.common_refresh),
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { playbackDialogOpen = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_playback),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { metaDialogOpen = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_tags_folders),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    TextButton(
                                        onClick = { unsubscribeDialogOpen = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(36.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.common_unsubscribe),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    podcast.description?.takeIf { it.isNotBlank() }?.let { desc ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (desc.length > 140 || desc.contains('\n')) {
                                Text(
                                    text = stringResource(if (descriptionExpanded) R.string.podcast_show_less else R.string.podcast_show_more),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.clickable { descriptionExpanded = !descriptionExpanded },
                                )
                            }
                        }
                    }
                }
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
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        cursorColor = MaterialTheme.colorScheme.onBackground,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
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
        var folderInput by remember(podcastFolder) { mutableStateOf(podcastFolder?.name.orEmpty()) }
        var tagsInput by remember(podcastTags) { mutableStateOf(podcastTags.joinToString(", ")) }
        AlertDialog(
            onDismissRequest = { metaDialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_tags_folders)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = folderInput,
                        onValueChange = { folderInput = it },
                        label = { Text(stringResource(R.string.settings_folder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tagsInput,
                        onValueChange = { tagsInput = it },
                        label = { Text(stringResource(R.string.settings_tags)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val tags = tagsInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        onSavePodcastMeta(tags, folderInput)
                        metaDialogOpen = false
                    },
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { metaDialogOpen = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (playbackDialogOpen && podcast != null) {
        var speedSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.speed ?: 0f) }
        var introSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.skipIntroSeconds ?: -1) }
        var outroSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.skipOutroSeconds ?: -1) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { playbackDialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_playback)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_default_speed),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        MionSelect(
                            selectedValue = speedSel,
                            options = listOf(0f to stringResource(R.string.swipe_none)) +
                                listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { s ->
                                    s to "${if (s % 1f == 0f) s.toInt() else s}x"
                                },
                            onSelect = { speedSel = it },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_skip_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        MionSelect(
                            selectedValue = introSel,
                            options = listOf(-1 to stringResource(R.string.swipe_none)) +
                                listOf(0, 15, 30, 60).map { sec -> sec to "${sec}s" },
                            onSelect = { introSel = it },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_skip_outro),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        MionSelect(
                            selectedValue = outroSel,
                            options = listOf(-1 to stringResource(R.string.swipe_none)) +
                                listOf(0, 15, 30, 60).map { sec -> sec to "${sec}s" },
                            onSelect = { outroSel = it },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSavePodcastSettings(
                            PodcastPlaybackSettings(
                                podcastId = podcast.id,
                                speed = speedSel.takeIf { it > 0f },
                                skipIntroSeconds = introSel.takeIf { it >= 0 },
                                skipOutroSeconds = outroSel.takeIf { it >= 0 },
                            ),
                        )
                        playbackDialogOpen = false
                    },
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { playbackDialogOpen = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (unsubscribeDialogOpen && podcast != null) {
        AlertDialog(
            onDismissRequest = { unsubscribeDialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.podcast_unsubscribe_title)) },
            text = { Text(stringResource(R.string.podcast_unsubscribe_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        unsubscribeDialogOpen = false
                        onUnsubscribe()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.common_unsubscribe))
                }
            },
            dismissButton = {
                TextButton(onClick = { unsubscribeDialogOpen = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun PodcastEpisodeDetailRow(
    view: EpisodeView,
    isDownloaded: Boolean,
    isPlaying: Boolean,
    onOpenDetail: () -> Unit,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val ep = view.episode
    val durationSec = if (view.durationMs > 0) view.durationMs / 1000L else ep.durationSeconds
    val posSec = view.positionMs / 1000L
    val remainingSec = (durationSec - posSec).coerceAtLeast(0L)
    val progress = if (durationSec > 0 && posSec > 0 && !view.completed) {
        (posSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onOpenDetail)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isPlaying) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = ep.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (view.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                formatDate(ep.publishedAt)?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    view.completed -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondary,
                        ) {
                            Text(
                                text = stringResource(R.string.status_completed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }

                    posSec > 0 && durationSec > 0 -> {
                        Text(
                            text = stringResource(R.string.episode_remaining, formatDurationSeconds(remainingSec)),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    durationSec > 0 -> {
                        Text(
                            text = formatDurationSeconds(durationSec),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(120.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.outline),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPlay, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.common_play),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
            EpisodeMoreMenu(
                isFavorited = view.isFavorited,
                completed = view.completed,
                isDownloaded = isDownloaded,
                onPlayNext = onPlayNext,
                onEnqueue = onEnqueue,
                onToggleFavorite = onToggleFavorite,
                onToggleCompleted = onToggleCompleted,
                onToggleDownload = onToggleDownload,
                onAddToPlaylist = onAddToPlaylist,
                onOpenDetail = onOpenDetail,
            )
        }
    }
}
