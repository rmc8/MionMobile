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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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

@Composable
internal fun SettingsSyncTab(
    mionServerUrl: String,
    mionApiKey: String,
    mionTesting: Boolean,
    mionSyncing: Boolean,
    mionConnectionStatus: String?,
    gpodderServerUrl: String,
    gpodderUsername: String,
    gpodderSecret: String,
    gpodderDeviceId: String,
    gpodderSyncing: Boolean,
    gpodderStatus: String?,
    backgroundSyncEnabled: Boolean,
    wifiOnlySync: Boolean,
    connectionSettings: ConnectionSettings,
    onTestMionConnection: (String, String) -> Unit,
    onSyncMionSubscriptions: (String, String) -> Unit,
    onScanMionQr: () -> Unit,
    onDownloadMionBackup: () -> Unit,
    onSyncGpodder: (String, String, String, String) -> Unit,
    onToggleBackgroundSync: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onUpdateConnectionSettings: (ConnectionSettings) -> Unit,
) {
    var serverUrlInput by remember(mionServerUrl) { mutableStateOf(mionServerUrl) }
    var apiKeyInput by remember(mionApiKey) { mutableStateOf(mionApiKey) }
    var gpodderUrlInput by remember(gpodderServerUrl) { mutableStateOf(gpodderServerUrl) }
    var gpodderUserInput by remember(gpodderUsername) { mutableStateOf(gpodderUsername) }
    var gpodderSecretInput by remember(gpodderSecret) { mutableStateOf(gpodderSecret) }
    var gpodderDeviceInput by remember(gpodderDeviceId) { mutableStateOf(gpodderDeviceId) }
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
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it },
            label = { Text(stringResource(R.string.settings_mion_api_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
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
        OutlinedButton(
            onClick = onDownloadMionBackup,
            enabled = !mionTesting && !mionSyncing && serverUrlInput.isNotBlank(),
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
    }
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
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderUserInput,
            onValueChange = { gpodderUserInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_username)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderSecretInput,
            onValueChange = { gpodderSecretInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_secret)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = gpodderDeviceInput,
            onValueChange = { gpodderDeviceInput = it },
            label = { Text(stringResource(R.string.settings_gpodder_device)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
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
        gpodderStatus?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_gpodder_background_sync)) {
        Switch(
            checked = backgroundSyncEnabled,
            onCheckedChange = onToggleBackgroundSync,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_gpodder_wifi_only)) {
        Switch(
            checked = wifiOnlySync,
            onCheckedChange = onToggleWifiOnly,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    SettingsSectionHeader(stringResource(R.string.settings_connection_title))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingsRow(title = stringResource(R.string.settings_allow_self_signed)) {
            Switch(
                checked = connectionSettings.allowSelfSignedCerts,
                onCheckedChange = { onUpdateConnectionSettings(connectionSettings.copy(allowSelfSignedCerts = it)) },
            )
        }
        OutlinedTextField(
            value = connectionSettings.userAgent,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(userAgent = it)) },
            label = { Text(stringResource(R.string.settings_user_agent)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = connectionSettings.customHeaders,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(customHeaders = it)) },
            label = { Text(stringResource(R.string.settings_custom_headers)) },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = connectionSettings.proxyUrl,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(proxyUrl = it)) },
            label = { Text(stringResource(R.string.settings_proxy_url)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
