package com.rmc8.mionmobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.QueueItemView
import java.util.Locale

@Composable
fun QueueScreen(
    items: List<QueueItemView>,
    autoPlay: Boolean,
    playbackSpeed: Float,
    selectedEpisodeId: Long?,
    contentPadding: PaddingValues,
    onPlay: (Episode) -> Unit,
    onPlayFromStart: (Episode) -> Unit,
    onMove: (index: Int, delta: Int) -> Unit,
    onShuffle: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onRemove: (Long) -> Unit,
    onClear: () -> Unit,
    onOpenNewEpisodes: () -> Unit,
    onSortTitle: () -> Unit = {},
    onSortDuration: () -> Unit = {},
) {
    val totalRemainingSeconds = items.sumOf { it.remainingSeconds }
    val adjustedSeconds = (totalRemainingSeconds / playbackSpeed.coerceAtLeast(0.5f)).toLong()
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingPlay by remember { mutableStateOf<QueueItemView?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        QueueSummarySection(
            adjustedSeconds = adjustedSeconds,
            itemCount = items.size,
            autoPlay = autoPlay,
            onSortTitle = onSortTitle,
            onSortDuration = onSortDuration,
            onShuffle = onShuffle,
            onToggleAutoPlay = onToggleAutoPlay,
            onClear = { showClearConfirm = true },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (items.isEmpty()) {
            QueueEmptyState(onOpenNewEpisodes = onOpenNewEpisodes)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.episode.id },
                    contentType = { _, _ -> "queue_item" },
                ) { index, item ->
                    QueueRow(
                        index = index,
                        total = items.size,
                        item = item,
                        isPlaying = item.episode.id == selectedEpisodeId,
                        onPlay = {
                            if (item.positionMs > 0L) {
                                pendingPlay = item
                            } else {
                                onPlay(item.episode)
                            }
                        },
                        onMoveUp = { onMove(index, -1) },
                        onMoveDown = { onMove(index, 1) },
                        onRemove = { onRemove(item.episode.id) },
                    )
                    if (index < items.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
            }
        }
    }

    pendingPlay?.let { pending ->
        QueuePlayChoiceDialog(
            episodeTitle = pending.episode.title,
            positionMs = pending.positionMs,
            onResume = {
                pendingPlay = null
                onPlay(pending.episode)
            },
            onRestart = {
                pendingPlay = null
                onPlayFromStart(pending.episode)
            },
            onDismiss = { pendingPlay = null },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(R.string.queue_clear_title)) },
            text = { Text(stringResource(R.string.queue_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClear()
                    },
                ) {
                    Text(stringResource(R.string.queue_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueSummarySection(
    adjustedSeconds: Long,
    itemCount: Int,
    autoPlay: Boolean,
    onSortTitle: () -> Unit,
    onSortDuration: () -> Unit,
    onShuffle: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.queue_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.height(36.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.queue_remaining)}: ${formatHumanDuration(adjustedSeconds)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSecondary,
                            maxLines = 1,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSortTitle,
                    enabled = itemCount >= 2,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sort_title),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                OutlinedButton(
                    onClick = onSortDuration,
                    enabled = itemCount >= 2,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sort_longest),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                OutlinedButton(
                    onClick = onShuffle,
                    enabled = itemCount >= 2,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_shuffle),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.queue_shuffle),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                if (autoPlay) {
                    Button(
                        onClick = onToggleAutoPlay,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.queue_auto_play),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onToggleAutoPlay,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.queue_auto_play),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
                if (itemCount > 0) {
                    TextButton(
                        onClick = onClear,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.queue_clear),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueEmptyState(onOpenNewEpisodes: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.empty_queue_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.empty_queue_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onOpenNewEpisodes,
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(stringResource(R.string.player_open_new))
        }
    }
}

@Composable
private fun QueueRow(
    index: Int,
    total: Int,
    item: QueueItemView,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val episode = item.episode
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = (index + 1).toString(),
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = if (isPlaying) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(20.dp),
        )
        PodcastArtwork(
            url = item.podcastImageUrl,
            contentDescription = item.podcastTitle,
            modifier = Modifier.size(40.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = "${formatDurationSeconds(item.remainingSeconds)} · ${item.podcastTitle}"
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                modifier = Modifier
                    .size(48.dp)
                    .mionLabel(contextLabel(R.string.queue_move_up, episode.title)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_up),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = index < total - 1,
                modifier = Modifier
                    .size(48.dp)
                    .mionLabel(contextLabel(R.string.queue_move_down, episode.title)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_down),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onPlay,
                modifier = Modifier
                    .size(48.dp)
                    .mionLabel(contextLabel(R.string.common_play, episode.title)),
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .size(48.dp)
                    .mionLabel(contextLabel(R.string.queue_remove, episode.title)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun QueuePlayChoiceDialog(
    episodeTitle: String,
    positionMs: Long,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.queue_resume_title)) },
        text = {
            Text(
                stringResource(
                    R.string.queue_resume_message,
                    episodeTitle,
                    formatDurationMs(positionMs),
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onResume) {
                Text(stringResource(R.string.queue_resume_continue))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRestart) {
                    Text(stringResource(R.string.queue_resume_start_over))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    )
}

private fun formatHumanDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val isJa = Locale.getDefault().language == "ja"
    return if (isJa) {
        when {
            hours > 0 && minutes > 0 -> "${hours}時間${minutes}分"
            hours > 0 -> "${hours}時間"
            else -> "${minutes}分"
        }
    } else {
        when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }
}
