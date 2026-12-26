package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.SettingsSyncActions
import com.rmc8.mionmobile.SettingsSyncState

@Composable
internal fun SettingsGpodderSection(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
    urlInput: String,
    userInput: String,
    secretInput: String,
    deviceInput: String,
    captionInput: String,
    onUrlChange: (String) -> Unit,
    onUserChange: (String) -> Unit,
    onSecretChange: (String) -> Unit,
    onDeviceChange: (String) -> Unit,
    onCaptionChange: (String) -> Unit,
) {
    val gpodderSyncing = state.gpodderSyncing
    val gpodderStatus = state.gpodderStatus
    val gpodderDevices = state.gpodderDevices
    val gpodderDevicesLoading = state.gpodderDevicesLoading
    val gpodderDevicesStatus = state.gpodderDevicesStatus
    val onSyncGpodder = actions.onSyncGpodder
    val onLoadGpodderDevices = actions.onLoadGpodderDevices
    val onSaveGpodderDevice = actions.onSaveGpodderDevice

    SettingsSectionHeader(stringResource(R.string.settings_gpodder_title))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = urlInput,
            onValueChange = onUrlChange,
            label = { Text(stringResource(R.string.settings_gpodder_url)) },
            placeholder = { Text("https://mion.example.com") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(
                    contextLabel(
                        R.string.settings_gpodder_url,
                        stringResource(R.string.settings_gpodder_title),
                    ),
                ),
        )
        OutlinedTextField(
            value = userInput,
            onValueChange = onUserChange,
            label = { Text(stringResource(R.string.settings_gpodder_username)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_gpodder_username),
        )
        MionSecureField(
            value = secretInput,
            onValueChange = onSecretChange,
            label = stringResource(R.string.settings_gpodder_secret),
            modifier = Modifier.fillMaxWidth(),
        )
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        OutlinedTextField(
            value = deviceInput,
            onValueChange = onDeviceChange,
            label = { Text(stringResource(R.string.settings_gpodder_device)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_gpodder_device),
        )
        OutlinedTextField(
            value = captionInput,
            onValueChange = onCaptionChange,
            label = { Text(stringResource(R.string.settings_gpodder_device_caption)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_gpodder_device_caption),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    onSyncGpodder(urlInput, userInput, secretInput, deviceInput)
                },
                enabled = !gpodderSyncing && urlInput.isNotBlank() && userInput.isNotBlank() && secretInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(
                        if (gpodderSyncing) R.string.settings_gpodder_syncing else R.string.settings_gpodder_sync,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = {
                    onLoadGpodderDevices(urlInput, userInput, secretInput)
                },
                enabled = !gpodderDevicesLoading && urlInput.isNotBlank() && userInput.isNotBlank() && secretInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_gpodder_devices_load),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = {
                    onSaveGpodderDevice(
                        urlInput,
                        userInput,
                        secretInput,
                        deviceInput,
                        captionInput,
                    )
                },
                enabled = !gpodderDevicesLoading && urlInput.isNotBlank() && userInput.isNotBlank() && secretInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_gpodder_device_register),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        gpodderStatus?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        gpodderDevicesStatus?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        gpodderDevices.forEach { device ->
            val lastSync = device.lastSyncAtSeconds?.let { seconds ->
                android.text.format.DateUtils.getRelativeTimeSpanString(
                    seconds * 1000L,
                    System.currentTimeMillis(),
                    android.text.format.DateUtils.MINUTE_IN_MILLIS,
                ).toString()
            }
            val details = buildString {
                append("${device.caption} (${device.id}) · ${device.type} · ${device.subscriptions}")
                if (lastSync != null) append(" · $lastSync")
            }
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
