package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastFolder
import com.rmc8.mionmobile.shared.PodcastPlaybackSettings

@Composable
internal fun PodcastMetaDialog(
    podcastTags: List<String>,
    podcastFolder: PodcastFolder?,
    onDismiss: () -> Unit,
    onSave: (tags: List<String>, folderName: String) -> Unit,
) {
    var folderInput by remember(podcastFolder) { mutableStateOf(podcastFolder?.name.orEmpty()) }
    var tagsInput by remember(podcastTags) { mutableStateOf(podcastTags.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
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
                    colors = mionOutlineTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .mionFieldLabel(R.string.settings_folder),
                )
                OutlinedTextField(
                    value = tagsInput,
                    onValueChange = { tagsInput = it },
                    label = { Text(stringResource(R.string.settings_tags)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = mionOutlineTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .mionFieldLabel(R.string.settings_tags),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = tagsInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(tags, folderInput)
                },
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
internal fun PodcastPlaybackDialog(
    podcast: Podcast,
    podcastSettings: PodcastPlaybackSettings?,
    onDismiss: () -> Unit,
    onSave: (PodcastPlaybackSettings) -> Unit,
) {
    var speedSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.speed ?: 0f) }
    var introSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.skipIntroSeconds ?: -1) }
    var outroSel by remember(podcastSettings) { mutableStateOf(podcastSettings?.skipOutroSeconds ?: -1) }
    AlertDialog(
        onDismissRequest = onDismiss,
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
                    onSave(
                        PodcastPlaybackSettings(
                            podcastId = podcast.id,
                            speed = speedSel.takeIf { it > 0f },
                            skipIntroSeconds = introSel.takeIf { it >= 0 },
                            skipOutroSeconds = outroSel.takeIf { it >= 0 },
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

@Composable
internal fun PodcastUnsubscribeDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.podcast_unsubscribe_title)) },
        text = { Text(stringResource(R.string.podcast_unsubscribe_desc)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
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
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
