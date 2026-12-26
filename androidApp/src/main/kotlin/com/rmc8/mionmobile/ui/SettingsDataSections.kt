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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.SettingsDataActions
import com.rmc8.mionmobile.SettingsDataState

private val FEED_REFRESH_CHOICES = listOf(0, 15, 30, 60, 120)

@Composable
internal fun DataStorageSettingsSection(
    state: SettingsDataState,
    actions: SettingsDataActions,
) {
    SettingsSectionHeader(stringResource(R.string.settings_storage))
    SettingsRow(title = stringResource(R.string.settings_auto_download)) {
        Switch(
            checked = state.autoDownloadEnabled,
            onCheckedChange = actions.onToggleAutoDownload,
            modifier = Modifier.mionLabel(R.string.settings_auto_download),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_download_wifi)) {
        Switch(
            checked = state.autoDownloadWifiOnly,
            onCheckedChange = actions.onToggleAutoDownloadWifi,
            modifier = Modifier.mionLabel(R.string.settings_auto_download_wifi),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_delete_played)) {
        Switch(
            checked = state.autoDeletePlayed,
            onCheckedChange = actions.onToggleAutoDeletePlayed,
            modifier = Modifier.mionLabel(R.string.settings_auto_delete_played),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_backup)) {
        Switch(
            checked = state.autoBackupEnabled,
            onCheckedChange = actions.onToggleAutoBackup,
            modifier = Modifier.mionLabel(R.string.settings_auto_backup),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_new_episode_notify)) {
        Switch(
            checked = state.newEpisodeNotify,
            onCheckedChange = actions.onToggleNewEpisodeNotify,
            modifier = Modifier.mionLabel(R.string.settings_new_episode_notify),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_feed_auto_refresh)) {
        MionSelect(
            selectedValue = state.feedRefreshIntervalMinutes,
            options = FEED_REFRESH_CHOICES.map { minutes ->
                minutes to if (minutes == 0) {
                    stringResource(R.string.swipe_none)
                } else {
                    stringResource(R.string.settings_feed_refresh_minutes, minutes)
                }
            },
            onSelect = actions.onSelectFeedRefreshInterval,
            modifier = Modifier.width(120.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_download_limit_count)) {
        MionSelect(
            selectedValue = state.downloadLimitCount,
            options = listOf(0, 10, 20, 50).map { count ->
                count to if (count == 0) stringResource(R.string.swipe_none) else count.toString()
            },
            onSelect = actions.onSelectDownloadLimitCount,
            modifier = Modifier.width(120.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_download_limit_size)) {
        MionSelect(
            selectedValue = state.downloadLimitMb,
            options = listOf(0, 500, 1000, 2000).map { mb ->
                mb to if (mb == 0) stringResource(R.string.swipe_none) else "$mb MB"
            },
            onSelect = actions.onSelectDownloadLimitMb,
            modifier = Modifier.width(120.dp),
        )
    }
}

@Composable
internal fun DataUsageSection(
    state: SettingsDataState,
    actions: SettingsDataActions,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.settings_downloads_usage),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "${stringResource(R.string.common_episode_count, state.downloadCount)} · ${formatBytes(state.downloadBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = actions.onClearDownloads,
            enabled = state.downloadCount > 0,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_clear_downloads),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    SettingsDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.settings_db_size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "${state.podcastCount} · ${state.episodeCount} · ${formatBytes(state.dbBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = actions.onExportSqliteBackup,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_sqlite_backup),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    SettingsDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.settings_import_local_audio),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        OutlinedButton(
            onClick = actions.onImportLocalAudio,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_import),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    SettingsDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.settings_restore_sqlite),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        OutlinedButton(
            onClick = actions.onRestoreSqliteBackup,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(36.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_import),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun DataBackupSection(
    state: SettingsDataState,
    actions: SettingsDataActions,
) {
    SettingsSectionHeader(stringResource(R.string.settings_backup))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.settings_opml),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.settings_opml_desc, state.podcastCount),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = actions.onImportOpml,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_import),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = actions.onExportOpml,
                enabled = state.podcastCount > 0,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_export),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
