package com.rmc8.mionmobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView

@Composable
fun EpisodeDetailScreen(
    view: EpisodeView?,
    bookmarks: List<Bookmark>,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isCurrentPlayingEpisode: Boolean,
    isDownloadPaused: Boolean = false,
    currentPositionMs: Long,
    contentPadding: PaddingValues,
    onPlay: (Episode, Long?) -> Unit,
    onEnqueue: (Long) -> Unit,
    onToggleCompleted: (EpisodeView) -> Unit,
    onToggleFavorite: (EpisodeView) -> Unit,
    onToggleDownload: (Episode) -> Unit,
    onOpenPodcast: (Long) -> Unit,
    onAddBookmark: (positionSeconds: Long, note: String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onOpenTranscript: () -> Unit = {},
) {
    if (view == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = contentPadding.calculateTopPadding() + 24.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
        ) {
            Text(
                text = stringResource(R.string.common_no_episodes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val ep = view.episode
    val defaultPosSec = if (isCurrentPlayingEpisode) {
        (currentPositionMs / 1000L).coerceAtLeast(0L)
    } else {
        (view.positionMs / 1000L).coerceAtLeast(0L)
    }
    var clipDialogOpen by remember(ep.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 32.dp,
            ),
    ) {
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
                    url = view.podcastImageUrl,
                    contentDescription = view.podcastTitle,
                    modifier = Modifier
                        .size(80.dp)
                        .clickable { onOpenPodcast(ep.podcastId) },
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = ep.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = view.podcastTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpenPodcast(ep.podcastId) },
                    )
                    val date = formatDate(ep.publishedAt)
                    val dur = formatDurationSeconds(ep.durationSeconds)
                    val meta = if (date != null) "$date · $dur" else dur
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            EpisodeActionRow(
                view = view,
                ep = ep,
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                isDownloadPaused = isDownloadPaused,
                onPlay = { onPlay(ep, null) },
                onEnqueue = { onEnqueue(ep.id) },
                onToggleCompleted = { onToggleCompleted(view) },
                onToggleFavorite = { onToggleFavorite(view) },
                onToggleDownload = { onToggleDownload(ep) },
                onOpenTranscript = onOpenTranscript,
                onOpenClip = { clipDialogOpen = true },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.episode_show_notes),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = ep.description?.takeIf { it.isNotBlank() } ?: stringResource(R.string.episode_no_notes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        EpisodeBookmarksSection(
            ep = ep,
            podcastTitle = view.podcastTitle,
            bookmarks = bookmarks,
            defaultPosSec = defaultPosSec,
            onPlayAt = { posMs -> onPlay(ep, posMs) },
            onAddBookmark = onAddBookmark,
            onDeleteBookmark = onDeleteBookmark,
        )
        Spacer(Modifier.height(8.dp))
    }

    if (clipDialogOpen) {
        ClipShareDialog(
            ep = ep,
            podcastTitle = view.podcastTitle,
            defaultPosSec = defaultPosSec,
            onDismiss = { clipDialogOpen = false },
        )
    }
}
