package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import com.rmc8.mionmobile.shared.QueueItemView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    episode: Episode?,
    podcastTitle: String?,
    podcastImageUrl: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    skipBackSeconds: Int = 15,
    skipForwardSeconds: Int = 30,
    autoPlay: Boolean,
    queueItems: List<QueueItemView>,
    bookmarks: List<Bookmark>,
    chapters: List<EpisodeChapter> = emptyList(),
    sleepTimerRemainingSeconds: Long?,
    sleepAtEpisodeEnd: Boolean,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onPlayQueueItem: (Episode) -> Unit,
    onPlayQueueItemFromStart: (Episode) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit,
    onSetSleepAtEpisodeEnd: () -> Unit,
    onQuickBookmark: () -> Unit,
    onOpenNewEpisodes: () -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
    mediaController: MediaController? = null,
    onEnterPip: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null,
    ) {
        if (episode == null) {
            PlayerEmptyContent(
                onDismiss = onDismiss,
                onOpenNewEpisodes = onOpenNewEpisodes,
            )
        } else {
            val hasNext = queueItems.isNotEmpty()
            var selectedTab by remember { mutableStateOf(PlayerTab.QUEUE) }
            val tabs = if (chapters.isEmpty()) PlayerTab.entries.filter { it != PlayerTab.CHAPTERS } else PlayerTab.entries
            LaunchedEffect(episode.id, chapters.isEmpty()) {
                if (selectedTab !in tabs) selectedTab = PlayerTab.QUEUE
            }
            val isVideo = remember(episode.audioUrl) {
                val lower = episode.audioUrl.lowercase()
                listOf(".mp4", ".m4v", ".webm", ".mov", ".mkv").any { lower.contains(it) } ||
                    lower.contains("video/")
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayerHeader(
                    isVideo = isVideo,
                    onDismiss = onDismiss,
                    onEnterPip = onEnterPip,
                )

                Spacer(Modifier.height(16.dp))

                PlayerMediaHeader(
                    isVideo = isVideo,
                    mediaController = mediaController,
                    podcastImageUrl = podcastImageUrl,
                    podcastTitle = podcastTitle,
                    episode = episode,
                    onDismiss = onDismiss,
                    onOpenEpisode = onOpenEpisode,
                    onOpenPodcast = onOpenPodcast,
                )

                Spacer(Modifier.height(20.dp))

                PlayerSeekBar(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onSeekTo = onSeekTo,
                    markers = chapters.map { it.startTimeMs },
                )

                Spacer(Modifier.height(20.dp))

                PlayerTransportControls(
                    isPlaying = isPlaying,
                    hasNext = hasNext,
                    skipBackSeconds = skipBackSeconds,
                    skipForwardSeconds = skipForwardSeconds,
                    onTogglePlay = onTogglePlay,
                    onSkipPrevious = onSkipPrevious,
                    onSkipBy = onSkipBy,
                    onSkipNext = onSkipNext,
                )

                Spacer(Modifier.height(20.dp))

                PlayerUtilityRow(
                    playbackSpeed = playbackSpeed,
                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                    sleepAtEpisodeEnd = sleepAtEpisodeEnd,
                    autoPlay = autoPlay,
                    onSetSpeed = onSetSpeed,
                    onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                    onSetSleepAtEpisodeEnd = onSetSleepAtEpisodeEnd,
                    onToggleAutoPlay = onToggleAutoPlay,
                    onQuickBookmark = {
                        onQuickBookmark()
                        selectedTab = PlayerTab.BOOKMARKS
                    },
                )

                Spacer(Modifier.height(24.dp))

                PlayerTabSelector(
                    selectedTab = selectedTab,
                    tabs = tabs,
                    onSelect = { selectedTab = it },
                )

                Spacer(Modifier.height(12.dp))

                when (selectedTab) {
                    PlayerTab.QUEUE -> PlayerQueueTab(
                        queueItems = queueItems,
                        onPlayQueueItem = onPlayQueueItem,
                        onPlayQueueItemFromStart = onPlayQueueItemFromStart,
                        onMoveQueueItem = onMoveQueueItem,
                        onRemoveQueueItem = onRemoveQueueItem,
                    )

                    PlayerTab.NOTES -> PlayerNotesTab(description = episode.description)

                    PlayerTab.CHAPTERS -> PlayerChaptersTab(
                        chapters = chapters,
                        positionMs = positionMs,
                        onSeekTo = onSeekTo,
                    )

                    PlayerTab.BOOKMARKS -> PlayerBookmarksTab(
                        bookmarks = bookmarks,
                        onSeekTo = onSeekTo,
                        onDeleteBookmark = onDeleteBookmark,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerMediaHeader(
    isVideo: Boolean,
    mediaController: MediaController?,
    podcastImageUrl: String?,
    podcastTitle: String?,
    episode: Episode,
    onDismiss: () -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    if (isVideo && mediaController != null) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    player = mediaController
                }
            },
            update = { view -> view.player = mediaController },
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp)),
        )
    } else {
        PodcastArtwork(
            url = podcastImageUrl,
            contentDescription = podcastTitle,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(1f),
        )
    }

    Spacer(Modifier.height(24.dp))

    Text(
        text = episode.title,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable {
                onDismiss()
                onOpenEpisode(episode.id)
            }
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .basicMarquee(
                iterations = Int.MAX_VALUE,
                velocity = 28.dp,
                repeatDelayMillis = 2000,
            ),
    )
    podcastTitle?.let {
        Spacer(Modifier.height(4.dp))
        Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    onDismiss()
                    onOpenPodcast(episode.podcastId)
                }
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
