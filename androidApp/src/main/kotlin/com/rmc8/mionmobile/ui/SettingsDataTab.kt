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

@Composable
internal fun SettingsDataTab(
    downloadCount: Int,
    downloadBytes: Long,
    dbBytes: Long,
    podcastCount: Int,
    episodeCount: Int,
    onClearDownloads: () -> Unit,
    onExportOpml: () -> Unit,
    onImportOpml: () -> Unit,
    onExportSqliteBackup: () -> Unit,
    autoDownloadEnabled: Boolean = false,
    autoDownloadWifiOnly: Boolean = true,
    onToggleAutoDownload: (Boolean) -> Unit = {},
    onToggleAutoDownloadWifi: (Boolean) -> Unit = {},
    onRestoreSqliteBackup: () -> Unit = {},
    autoDeletePlayed: Boolean = false,
    onToggleAutoDeletePlayed: (Boolean) -> Unit = {},
    autoBackupEnabled: Boolean = false,
    onToggleAutoBackup: (Boolean) -> Unit = {},
    downloadLimitCount: Int = 0,
    downloadLimitMb: Int = 0,
    onSelectDownloadLimitCount: (Int) -> Unit = {},
    onSelectDownloadLimitMb: (Int) -> Unit = {},
    onImportLocalAudio: () -> Unit = {},
    newEpisodeNotify: Boolean = false,
    onToggleNewEpisodeNotify: (Boolean) -> Unit = {},
) {
    SettingsSectionHeader(stringResource(R.string.settings_storage))
    SettingsRow(title = stringResource(R.string.settings_auto_download)) {
        Switch(
            checked = autoDownloadEnabled,
            onCheckedChange = onToggleAutoDownload,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_download_wifi)) {
        Switch(
            checked = autoDownloadWifiOnly,
            onCheckedChange = onToggleAutoDownloadWifi,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_delete_played)) {
        Switch(
            checked = autoDeletePlayed,
            onCheckedChange = onToggleAutoDeletePlayed,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_auto_backup)) {
        Switch(
            checked = autoBackupEnabled,
            onCheckedChange = onToggleAutoBackup,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_new_episode_notify)) {
        Switch(
            checked = newEpisodeNotify,
            onCheckedChange = onToggleNewEpisodeNotify,
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_download_limit_count)) {
        MionSelect(
            selectedValue = downloadLimitCount,
            options = listOf(0, 10, 20, 50).map { count ->
                count to if (count == 0) stringResource(R.string.swipe_none) else count.toString()
            },
            onSelect = onSelectDownloadLimitCount,
            modifier = Modifier.width(120.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_download_limit_size)) {
        MionSelect(
            selectedValue = downloadLimitMb,
            options = listOf(0, 500, 1000, 2000).map { mb ->
                mb to if (mb == 0) stringResource(R.string.swipe_none) else "$mb MB"
            },
            onSelect = onSelectDownloadLimitMb,
            modifier = Modifier.width(120.dp),
        )
    }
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
                text = "${stringResource(R.string.common_episode_count, downloadCount)} · ${formatBytes(downloadBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = onClearDownloads,
            enabled = downloadCount > 0,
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
                text = "$podcastCount · $episodeCount · ${formatBytes(dbBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = onExportSqliteBackup,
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
            onClick = onImportLocalAudio,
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
            onClick = onRestoreSqliteBackup,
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
                text = stringResource(R.string.settings_opml_desc, podcastCount),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onImportOpml,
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
                onClick = onExportOpml,
                enabled = podcastCount > 0,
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
