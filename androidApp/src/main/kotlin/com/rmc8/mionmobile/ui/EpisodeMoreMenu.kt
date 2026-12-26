package com.rmc8.mionmobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R

@Composable
internal fun EpisodeMoreMenu(
    isFavorited: Boolean,
    completed: Boolean,
    itemTitle: String? = null,
    isDownloaded: Boolean = false,
    onPlayNext: () -> Unit,
    onEnqueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenDetail: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val menuLabel = if (itemTitle.isNullOrBlank()) {
        stringResource(R.string.action_more)
    } else {
        stringResource(R.string.action_more_for, itemTitle)
    }
    Box {
        IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier
                .size(48.dp)
                .mionLabel(menuLabel),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_more_horizontal),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            shape = RoundedCornerShape(10.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            DropdownMenuItem(
                leadingIcon = { Icon(painterResource(R.drawable.ic_list_start), null, Modifier.size(18.dp)) },
                text = { Text(stringResource(R.string.action_play_next), style = MaterialTheme.typography.bodySmall) },
                onClick = { menuOpen = false; onPlayNext() },
            )
            DropdownMenuItem(
                leadingIcon = { Icon(painterResource(R.drawable.ic_list_plus), null, Modifier.size(18.dp)) },
                text = { Text(stringResource(R.string.queue_add), style = MaterialTheme.typography.bodySmall) },
                onClick = { menuOpen = false; onEnqueue() },
            )
            DropdownMenuItem(
                leadingIcon = {
                    Icon(
                        painterResource(if (isFavorited) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                        null,
                        Modifier.size(18.dp),
                    )
                },
                text = {
                    Text(
                        stringResource(if (isFavorited) R.string.favorite_remove else R.string.favorite_add),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                onClick = { menuOpen = false; onToggleFavorite() },
            )
            DropdownMenuItem(
                leadingIcon = { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) },
                text = {
                    Text(
                        stringResource(if (completed) R.string.episode_mark_unplayed else R.string.episode_mark_completed),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                onClick = { menuOpen = false; onToggleCompleted() },
            )
            if (onToggleDownload != null) {
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            painterResource(if (isDownloaded) R.drawable.ic_trash else R.drawable.ic_download),
                            null,
                            Modifier.size(18.dp),
                        )
                    },
                    text = {
                        Text(
                            stringResource(if (isDownloaded) R.string.download_remove else R.string.download_save),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    onClick = { menuOpen = false; onToggleDownload() },
                )
            }
            if (onAddToPlaylist != null) {
                DropdownMenuItem(
                    leadingIcon = { Icon(painterResource(R.drawable.ic_playlist), null, Modifier.size(18.dp)) },
                    text = { Text(stringResource(R.string.playlist_add_episode), style = MaterialTheme.typography.bodySmall) },
                    onClick = { menuOpen = false; onAddToPlaylist() },
                )
            }
            DropdownMenuItem(
                leadingIcon = { Icon(painterResource(R.drawable.ic_info), null, Modifier.size(18.dp)) },
                text = { Text(stringResource(R.string.action_view_details), style = MaterialTheme.typography.bodySmall) },
                onClick = { menuOpen = false; onOpenDetail() },
            )
        }
    }
}
