package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.MionMdnsDiscovery
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.SettingsSyncActions
import com.rmc8.mionmobile.SettingsSyncState

@Composable
internal fun SettingsMionSection(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
    serverUrlInput: String,
    apiKeyInput: String,
    onServerUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onServerDiscovered: (String) -> Unit,
) {
    val mionTesting = state.mionTesting
    val mionSyncing = state.mionSyncing
    val mionConnectionStatus = state.mionConnectionStatus
    val mionPendingOutboxCount = state.mionPendingOutboxCount
    val mionPendingOutboxError = state.mionPendingOutboxError
    val mionCapabilities = state.mionCapabilities
    val mionRestoringBackup = state.mionRestoringBackup
    val onTestMionConnection = actions.onTestMionConnection
    val onSyncMionSubscriptions = actions.onSyncMionSubscriptions
    val onScanMionQr = actions.onScanMionQr
    val onDownloadMionBackup = actions.onDownloadMionBackup
    val onRestoreMionBackup = actions.onRestoreMionBackup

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
                        onServerUrlChange(server.url)
                        onServerDiscovered(server.url)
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
            onValueChange = onServerUrlChange,
            label = { Text(stringResource(R.string.settings_mion_url)) },
            placeholder = { Text("https://mion.example.com") },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(
                    contextLabel(
                        R.string.settings_mion_url,
                        stringResource(R.string.settings_mion_server),
                    ),
                ),
        )
        MionSecureField(
            value = apiKeyInput,
            onValueChange = onApiKeyChange,
            label = stringResource(R.string.settings_mion_api_key),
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
        val mionIsAdmin = mionCapabilities?.isAdmin == true
        if (!mionIsAdmin && serverUrlInput.isNotBlank()) {
            Text(
                text = stringResource(R.string.settings_mion_backup_admin_required),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onDownloadMionBackup,
                enabled = mionIsAdmin && !mionTesting && !mionSyncing && !mionRestoringBackup && serverUrlInput.isNotBlank(),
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
                enabled = mionIsAdmin && !mionTesting && !mionSyncing && !mionRestoringBackup && serverUrlInput.isNotBlank(),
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
}
