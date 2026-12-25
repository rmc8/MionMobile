package com.rmc8.mionmobile.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Bookmark
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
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
    var posInput by remember(ep.id, defaultPosSec) { mutableStateOf(formatDurationSeconds(defaultPosSec)) }
    var noteInput by remember(ep.id) { mutableStateOf("") }
    var clipDialogOpen by remember(ep.id) { mutableStateOf(false) }
    var clipStartInput by remember(ep.id, defaultPosSec) { mutableStateOf(formatDurationSeconds(defaultPosSec)) }
    var clipEndInput by remember(ep.id, defaultPosSec) {
        mutableStateOf(formatDurationSeconds(defaultPosSec + 30L))
    }
    val context = LocalContext.current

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

            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onPlay(ep, null) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.common_play),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { onEnqueue(ep.id) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_list_plus),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.queue_add),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleCompleted(view) },
                        shape = RoundedCornerShape(10.dp),
                        colors = if (view.completed) {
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
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(
                                if (view.completed) R.string.episode_mark_unplayed else R.string.episode_mark_completed,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleFavorite(view) },
                        shape = RoundedCornerShape(10.dp),
                        colors = if (view.isFavorited) {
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
                                if (view.isFavorited) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(
                                if (view.isFavorited) R.string.favorite_remove else R.string.favorite_add,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenTranscript,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.transcript_open),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipStartInput = formatDurationSeconds(defaultPosSec)
                            clipEndInput = formatDurationSeconds(defaultPosSec + 30L)
                            clipDialogOpen = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.clip_share),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleDownload(ep) },
                        shape = RoundedCornerShape(10.dp),
                        colors = if (isDownloaded) {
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
                                if (isDownloaded) R.drawable.ic_trash else R.drawable.ic_download,
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(
                                when {
                                    isDownloading -> R.string.download_in_progress
                                    isDownloadPaused -> R.string.download_paused
                                    isDownloaded -> R.string.download_remove
                                    else -> R.string.download_save
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Show notes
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

        // Bookmarks
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.nav_bookmarks),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = posInput,
                    onValueChange = { posInput = it },
                    placeholder = { Text("0:00", maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.width(84.dp).height(56.dp),
                )
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = { Text(stringResource(R.string.bookmark_note_placeholder), maxLines = 1) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier.weight(1f).height(56.dp),
                )
                Button(
                    onClick = {
                        val parsedSec = parseTimestamp(posInput) ?: defaultPosSec
                        onAddBookmark(parsedSec, noteInput)
                        noteInput = ""
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(56.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bookmark_add),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (bookmarks.isEmpty()) {
                Text(
                    text = stringResource(R.string.empty_bookmarks_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                bookmarks.forEachIndexed { index, bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(ep, bm.positionSeconds * 1000L) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_bookmark),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = formatDurationSeconds(bm.positionSeconds),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = bm.note.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onPlay(ep, bm.positionSeconds * 1000L) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.common_play),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                val shareText = buildString {
                                    append(ep.title)
                                    append("\n")
                                    if (!bm.note.isNullOrBlank()) {
                                        append(bm.note)
                                        append("\n")
                                    }
                                    append("${view.podcastTitle} @ ${formatDurationSeconds(bm.positionSeconds)}")
                                }
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(send, null))
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onDeleteBookmark(bm.id) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_trash),
                                contentDescription = stringResource(R.string.common_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (index < bookmarks.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (clipDialogOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { clipDialogOpen = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.clip_share_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = clipStartInput,
                            onValueChange = { clipStartInput = it },
                            label = { Text(stringResource(R.string.clip_start)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = clipEndInput,
                            onValueChange = { clipEndInput = it },
                            label = { Text(stringResource(R.string.clip_end)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        val start = (parseTimestamp(clipStartInput) ?: defaultPosSec).coerceAtLeast(0L)
                        val end = (parseTimestamp(clipEndInput) ?: (start + 30L)).coerceAtLeast(start)
                        val shareText = buildString {
                            append(ep.title)
                            append("\n")
                            append(view.podcastTitle)
                            append(" ")
                            append(formatDurationSeconds(start))
                            append("–")
                            append(formatDurationSeconds(end))
                            append("\n")
                            append(ep.audioUrl)
                        }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(send, null))
                        clipDialogOpen = false
                    },
                ) {
                    Text(stringResource(R.string.common_share))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { clipDialogOpen = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

private fun parseTimestamp(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    trimmed.toLongOrNull()?.let { return it.coerceAtLeast(0L) }
    val parts = trimmed.split(":").map { it.trim().toLongOrNull() ?: return null }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> null
    }
}
