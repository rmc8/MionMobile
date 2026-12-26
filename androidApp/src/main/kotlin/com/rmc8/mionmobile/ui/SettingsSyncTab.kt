package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.ConnectionSettings
import com.rmc8.mionmobile.MionMdnsDiscovery
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.SettingsSyncActions
import com.rmc8.mionmobile.SettingsSyncState

@Composable
internal fun SettingsSyncTab(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
) {
    val mionServerUrl = state.mionServerUrl
    val mionApiKey = state.mionApiKey
    val mionTesting = state.mionTesting
    val mionSyncing = state.mionSyncing
    val mionConnectionStatus = state.mionConnectionStatus
    val mionPendingOutboxCount = state.mionPendingOutboxCount
    val mionPendingOutboxError = state.mionPendingOutboxError
    val mionCapabilities = state.mionCapabilities
    val mionRestoringBackup = state.mionRestoringBackup
    val gpodderServerUrl = state.gpodderServerUrl
    val gpodderUsername = state.gpodderUsername
    val gpodderSecret = state.gpodderSecret
    val gpodderDeviceId = state.gpodderDeviceId
    val gpodderSyncing = state.gpodderSyncing
    val gpodderStatus = state.gpodderStatus
    val gpodderDevices = state.gpodderDevices
    val gpodderDevicesLoading = state.gpodderDevicesLoading
    val gpodderDevicesStatus = state.gpodderDevicesStatus
    val backgroundSyncEnabled = state.backgroundSyncEnabled
    val wifiOnlySync = state.wifiOnlySync
    val connectionSettings = state.connectionSettings
    val onTestMionConnection = actions.onTestMionConnection
    val onSyncMionSubscriptions = actions.onSyncMionSubscriptions
    val onScanMionQr = actions.onScanMionQr
    val onDownloadMionBackup = actions.onDownloadMionBackup
    val onRestoreMionBackup = actions.onRestoreMionBackup
    val onSyncGpodder = actions.onSyncGpodder
    val onLoadGpodderDevices = actions.onLoadGpodderDevices
    val onSaveGpodderDevice = actions.onSaveGpodderDevice
    val onToggleBackgroundSync = actions.onToggleBackgroundSync
    val onToggleWifiOnly = actions.onToggleWifiOnly
    val onUpdateConnectionSettings = actions.onUpdateConnectionSettings
    val mionBackgroundSyncEnabled = state.mionBackgroundSyncEnabled
    val mionBackgroundSyncWifiOnly = state.mionBackgroundSyncWifiOnly
    val mionBackgroundSyncIntervalMinutes = state.mionBackgroundSyncIntervalMinutes
    val onToggleMionBackgroundSync = actions.onToggleMionBackgroundSync
    val onToggleMionBackgroundSyncWifiOnly = actions.onToggleMionBackgroundSyncWifiOnly
    val onSelectMionBackgroundSyncInterval = actions.onSelectMionBackgroundSyncInterval
    val onSaveMionCredentials = actions.onSaveMionCredentials
    val backgroundStatuses = state.backgroundStatuses
    var serverUrlInput by remember(mionServerUrl) { mutableStateOf(mionServerUrl) }
    var apiKeyInput by remember(mionApiKey) { mutableStateOf(mionApiKey) }
    var gpodderUrlInput by remember(gpodderServerUrl) { mutableStateOf(gpodderServerUrl) }
    var gpodderUserInput by remember(gpodderUsername) { mutableStateOf(gpodderUsername) }
    var gpodderSecretInput by remember(gpodderSecret) { mutableStateOf(gpodderSecret) }
    var gpodderDeviceInput by remember(gpodderDeviceId) { mutableStateOf(gpodderDeviceId) }
    var gpodderCaptionInput by remember(gpodderDeviceId) { mutableStateOf(gpodderDeviceId) }
    var showRestoreBackupConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val discovery = remember(context) { MionMdnsDiscovery(context) }
    var discoveredServers by remember { mutableStateOf<List<MionMdnsDiscovery.Server>>(emptyList()) }
    var discovering by remember { mutableStateOf(false) }
    var searchedByLan by remember { mutableStateOf(false) }
    var discoverError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(discovery) {
        onDispose { discovery.stop() }
    }

    SettingsSectionHeader(stringResource(R.string.settings_mion_server))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onScanMionQr,
                enabled = !mionTesting && !mionSyncing,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_mion_scan_qr),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = {
                    if (discovering) {
                        discovery.stop()
                        discovering = false
                    } else {
                        discoverError = null
                        discoveredServers = emptyList()
                        searchedByLan = true
                        discovering = true
                        discovery.start(
                            onUpdate = { discoveredServers = it },
                            onError = { err ->
                                discoverError = err
                                discovering = false
                            },
                        )
                    }
                },
                enabled = !mionTesting && !mionSyncing,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(
                        if (discovering) R.string.settings_mion_discovering else R.string.settings_mion_discover,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (discoveredServers.isNotEmpty()) {
            discoveredServers.forEach { server ->
                OutlinedButton(
                    onClick = {
                        serverUrlInput = server.url
                        gpodderUrlInput = server.url
                        discovery.stop()
                        discovering = false
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${server.name} · ${server.url}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        } else if (searchedByLan && !discovering && discoverError == null) {
            Text(
                text = stringResource(R.string.settings_mion_discover_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        discoverError?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = serverUrlInput,
            onValueChange = { serverUrlInput = it },
            label = { Text(stringResource(R.string.settings_mion_url)) },
            placeholder = { Text("https://mion.example.com") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            label = { Text(stringResource(R.string.settings_mion_api_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { onTestMionConnection(serverUrlInput, apiKeyInput) },
                enabled = !mionTesting && !mionSyncing && serverUrlInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(
                        if (mionTesting) R.string.settings_mion_testing else R.string.settings_mion_test,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = { onSyncMionSubscriptions(serverUrlInput, apiKeyInput) },
                enabled = !mionTesting && !mionSyncing && serverUrlInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(
                        if (mionSyncing) R.string.settings_mion_syncing else R.string.settings_mion_sync_subs,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        mionConnectionStatus?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        mionCapabilities?.let { caps ->
            val details = buildList {
                add("v${caps.serverVersion}")
                if (caps.syncEventsSupported) add("SSE")
                caps.media?.let { media ->
                    if (media.proxyEnabled) add("Proxy")
                    if (media.transcodeEnabled) add("Transcode")
                    if (media.qualities.isNotEmpty()) add(media.qualities.joinToString("/"))
                }
            }.joinToString(" · ")
            Text(
                text = stringResource(R.string.settings_mion_capabilities, details),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (mionPendingOutboxCount > 0) {
            Text(
                text = stringResource(R.string.settings_mion_pending_operations, mionPendingOutboxCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mionPendingOutboxError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onDownloadMionBackup,
                enabled = !mionTesting && !mionSyncing && !mionRestoringBackup && serverUrlInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_mion_backup),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = { showRestoreBackupConfirm = true },
                enabled = !mionTesting && !mionSyncing && !mionRestoringBackup && serverUrlInput.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_mion_restore_backup),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        if (showRestoreBackupConfirm) {
            AlertDialog(
                onDismissRequest = { showRestoreBackupConfirm = false },
                title = { Text(stringResource(R.string.settings_mion_restore_title)) },
                text = { Text(stringResource(R.string.settings_mion_restore_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRestoreBackupConfirm = false
                            onRestoreMionBackup()
                        },
                    ) {
                        Text(stringResource(R.string.settings_mion_restore_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreBackupConfirm = false }) {
                        Text(stringResource(R.string.settings_mion_restore_cancel))
                    }
                },
            )
        }
    }
    SettingsMionBackgroundSection(
        state = state,
        actions = actions,
        onSaveCredentials = { onSaveMionCredentials(serverUrlInput, apiKeyInput) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    SettingsSectionHeader(stringResource(R.string.settings_gpodder_title))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = gpodderUrlInput,
            onValueChange = { gpodderUrlInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_url)) },
            placeholder = { Text("https://mion.example.com") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderUserInput,
            onValueChange = { gpodderUserInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_username)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderSecretInput,
            onValueChange = { gpodderSecretInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_secret)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderDeviceInput,
            onValueChange = { gpodderDeviceInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_device)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderCaptionInput,
            onValueChange = { gpodderCaptionInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_device_caption)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    onSyncGpodder(gpodderUrlInput, gpodderUserInput, gpodderSecretInput, gpodderDeviceInput)
                },
                enabled = !gpodderSyncing && gpodderUrlInput.isNotBlank() && gpodderUserInput.isNotBlank() && gpodderSecretInput.isNotBlank(),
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
                    onLoadGpodderDevices(gpodderUrlInput, gpodderUserInput, gpodderSecretInput)
                },
                enabled = !gpodderDevicesLoading && gpodderUrlInput.isNotBlank() && gpodderUserInput.isNotBlank() && gpodderSecretInput.isNotBlank(),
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
                        gpodderUrlInput,
                        gpodderUserInput,
                        gpodderSecretInput,
                        gpodderDeviceInput,
                        gpodderCaptionInput,
                    )
                },
                enabled = !gpodderDevicesLoading && gpodderUrlInput.isNotBlank() && gpodderUserInput.isNotBlank() && gpodderSecretInput.isNotBlank(),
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
    SettingsGpodderBackgroundSection(state = state, actions = actions)
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SettingsConnectionSection(
        connectionSettings = connectionSettings,
        onUpdateConnectionSettings = onUpdateConnectionSettings,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SettingsBackgroundStatusSection(backgroundStatuses = backgroundStatuses)
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
