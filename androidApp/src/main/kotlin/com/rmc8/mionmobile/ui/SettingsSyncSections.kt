package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.BackgroundStatusItem
import com.rmc8.mionmobile.ConnectionSettings
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.SettingsSyncActions
import com.rmc8.mionmobile.SettingsSyncState

internal val MION_SYNC_INTERVAL_CHOICES = listOf(15, 30, 60, 180, 360, 720, 1440)

@Composable
internal fun SettingsMionBackgroundSection(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
    onSaveCredentials: () -> Unit,
) {
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_mion_background_sync)) {
        Switch(
            checked = state.mionBackgroundSyncEnabled,
            onCheckedChange = { enabled ->
                if (enabled) onSaveCredentials()
                actions.onToggleMionBackgroundSync(enabled)
            },
            modifier = Modifier.mionLabel(R.string.settings_mion_background_sync),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_mion_sync_interval)) {
        MionSelect(
            selectedValue = state.mionBackgroundSyncIntervalMinutes,
            options = MION_SYNC_INTERVAL_CHOICES.map { minutes ->
                minutes to if (minutes % 60 == 0) {
                    stringResource(R.string.settings_sync_interval_hours, minutes / 60)
                } else {
                    stringResource(R.string.settings_feed_refresh_minutes, minutes)
                }
            },
            onSelect = actions.onSelectMionBackgroundSyncInterval,
            modifier = Modifier.width(120.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_mion_wifi_only)) {
        Switch(
            checked = state.mionBackgroundSyncWifiOnly,
            onCheckedChange = actions.onToggleMionBackgroundSyncWifiOnly,
            modifier = Modifier.mionLabel(R.string.settings_mion_wifi_only),
        )
    }
}

@Composable
internal fun SettingsGpodderBackgroundSection(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
) {
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_gpodder_background_sync)) {
        Switch(
            checked = state.backgroundSyncEnabled,
            onCheckedChange = actions.onToggleBackgroundSync,
            modifier = Modifier.mionLabel(R.string.settings_gpodder_background_sync),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_gpodder_wifi_only)) {
        Switch(
            checked = state.wifiOnlySync,
            onCheckedChange = actions.onToggleWifiOnly,
            modifier = Modifier.mionLabel(R.string.settings_gpodder_wifi_only),
        )
    }
}

@Composable
internal fun SettingsConnectionSection(
    connectionSettings: ConnectionSettings,
    onUpdateConnectionSettings: (ConnectionSettings) -> Unit,
) {
    SettingsSectionHeader(stringResource(R.string.settings_connection_title))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        SettingsRow(title = stringResource(R.string.settings_allow_self_signed)) {
            Switch(
                checked = connectionSettings.allowSelfSignedCerts,
                onCheckedChange = { onUpdateConnectionSettings(connectionSettings.copy(allowSelfSignedCerts = it)) },
                modifier = Modifier.mionLabel(R.string.settings_allow_self_signed),
            )
        }
        OutlinedTextField(
            value = connectionSettings.userAgent,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(userAgent = it)) },
            label = { Text(stringResource(R.string.settings_user_agent)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_user_agent),
        )
        OutlinedTextField(
            value = connectionSettings.customHeaders,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(customHeaders = it)) },
            label = { Text(stringResource(R.string.settings_custom_headers)) },
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_custom_headers),
        )
        OutlinedTextField(
            value = connectionSettings.proxyUrl,
            onValueChange = { onUpdateConnectionSettings(connectionSettings.copy(proxyUrl = it)) },
            label = { Text(stringResource(R.string.settings_proxy_url)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = mionOutlineTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .mionFieldLabel(R.string.settings_proxy_url),
        )
    }
}

@Composable
internal fun SettingsBackgroundStatusSection(backgroundStatuses: List<BackgroundStatusItem>) {
    SettingsSectionHeader(stringResource(R.string.settings_bg_status))
    backgroundStatuses.forEach { item ->
        val snapshot = item.snapshot
        val statusText = when (snapshot.success) {
            null -> "—"
            true -> "✓ ${formatHistoryDate(snapshot.timestampMs)}"
            false -> "✗ ${formatHistoryDate(snapshot.timestampMs)}"
        }
        SettingsRow(title = stringResource(item.labelRes)) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (snapshot.success == false) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        SettingsDivider()
    }
}
