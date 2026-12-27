package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import com.rmc8.mionmobile.shared.QueueItemView

internal enum class PlayerTab(val labelRes: Int) {
    QUEUE(R.string.player_tab_queue),
    NOTES(R.string.player_tab_notes),
    CHAPTERS(R.string.player_tab_chapters),
    BOOKMARKS(R.string.player_tab_bookmarks),
}

@Composable
internal fun PlayerTabSelector(
    selectedTab: PlayerTab,
    tabs: List<PlayerTab> = PlayerTab.entries,
    onSelect: (PlayerTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .clickable { onSelect(tab) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun PlayerQueueTab(
    queueItems: List<QueueItemView>,
    onPlayQueueItem: (Episode) -> Unit,
    onPlayQueueItemFromStart: (Episode) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Long) -> Unit,
) {
    var pendingPlay by remember { mutableStateOf<QueueItemView?>(null) }
    if (queueItems.isEmpty()) {
        Text(
            text = stringResource(R.string.empty_queue_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            textAlign = TextAlign.Center,
        )
        return
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    pendingPlay?.let { pending ->
        QueuePlayChoiceDialog(
            episodeTitle = pending.episode.title,
            positionMs = pending.positionMs,
            onResume = {
                pendingPlay = null
                onPlayQueueItem(pending.episode)
            },
            onRestart = {
                pendingPlay = null
                onPlayQueueItemFromStart(pending.episode)
            },
            onDismiss = { pendingPlay = null },
        )
    }
    queueItems.forEachIndexed { index, item ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (item.positionMs > 0L) {
                        pendingPlay = item
                    } else {
                        onPlayQueueItem(item.episode)
                    }
                }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PodcastArtwork(
                url = item.podcastImageUrl,
                contentDescription = item.podcastTitle,
                modifier = Modifier.size(40.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.episode.title,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatDurationSeconds(item.remainingSeconds),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onMoveQueueItem(index, -1) },
                    enabled = index > 0,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_up),
                        contentDescription = null,
                        tint = if (index > 0) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = { onMoveQueueItem(index, 1) },
                    enabled = index < queueItems.lastIndex,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_down),
                        contentDescription = null,
                        tint = if (index < queueItems.lastIndex) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = { onRemoveQueueItem(item.episode.id) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash),
                        contentDescription = stringResource(R.string.common_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
internal fun PlayerChaptersTab(
    chapters: List<EpisodeChapter>,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
) {
    if (chapters.isEmpty()) {
        Text(
            text = stringResource(R.string.player_chapters_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            textAlign = TextAlign.Center,
        )
        return
    }
    val currentIndex = chapters.indexOfLast { it.startTimeMs <= positionMs }.coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.common_prev),
            style = MaterialTheme.typography.labelMedium,
            color = if (currentIndex > 0) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = currentIndex > 0) {
                    onSeekTo(chapters[(currentIndex - 1).coerceAtLeast(0)].startTimeMs)
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Text(
            text = stringResource(R.string.common_next),
            style = MaterialTheme.typography.labelMedium,
            color = if (currentIndex < chapters.lastIndex) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.outline
            },
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = currentIndex < chapters.lastIndex) {
                    onSeekTo(chapters[(currentIndex + 1).coerceAtMost(chapters.lastIndex)].startTimeMs)
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    chapters.forEachIndexed { index, chapter ->
        val isCurrent = index == currentIndex
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSeekTo(chapter.startTimeMs) }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = formatDurationSeconds(chapter.startTimeMs / 1000L),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodySmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
internal fun PlayerNotesTab(description: String?) {
    val notes = description?.trim().orEmpty()
    Text(
        text = notes.ifEmpty { stringResource(R.string.player_notes_empty) },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    )
}

@Composable
internal fun PlayerBookmarksTab(
    bookmarks: List<Bookmark>,
    onSeekTo: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
) {
    if (bookmarks.isEmpty()) {
        Text(
            text = stringResource(R.string.empty_bookmarks_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            textAlign = TextAlign.Center,
        )
        return
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    bookmarks.forEach { bm ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSeekTo(bm.positionSeconds * 1000L) }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = formatDurationSeconds(bm.positionSeconds),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = bm.note?.takeIf { it.isNotBlank() } ?: "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { onDeleteBookmark(bm.id) },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_trash),
                    contentDescription = stringResource(R.string.common_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}
