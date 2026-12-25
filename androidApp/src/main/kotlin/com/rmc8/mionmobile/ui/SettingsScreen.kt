package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.ConnectionSettings

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    accentColor: AccentColor,
    currentLanguage: AppLanguage,
    playbackSettings: PlaybackSettings,
    autoPlay: Boolean,
    downloadCount: Int,
    downloadBytes: Long,
    dbBytes: Long,
    podcastCount: Int,
    episodeCount: Int,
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
    biometricLockEnabled: Boolean,
    backgroundSyncEnabled: Boolean,
    wifiOnlySync: Boolean,
    connectionSettings: ConnectionSettings,
    autoDownloadEnabled: Boolean,
    autoDownloadWifiOnly: Boolean,
    autoDeletePlayed: Boolean,
    autoBackupEnabled: Boolean,
    downloadLimitCount: Int,
    downloadLimitMb: Int,
    newEpisodeNotify: Boolean,
    contentPadding: PaddingValues,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentColor) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onToggleAutoPlay: () -> Unit,
    onClearDownloads: () -> Unit,
    onExportOpml: () -> Unit,
    onImportOpml: () -> Unit,
    onExportSqliteBackup: () -> Unit,
    onTestMionConnection: (String, String) -> Unit,
    onSyncMionSubscriptions: (String, String) -> Unit,
    onScanMionQr: () -> Unit,
    onDownloadMionBackup: () -> Unit,
    onSyncGpodder: (String, String, String, String) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleBackgroundSync: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onUpdateConnectionSettings: (ConnectionSettings) -> Unit,
    onToggleAutoDownload: (Boolean) -> Unit,
    onToggleAutoDownloadWifi: (Boolean) -> Unit,
    onRestoreSqliteBackup: () -> Unit,
    onToggleAutoDeletePlayed: (Boolean) -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onSelectDownloadLimitCount: (Int) -> Unit,
    onSelectDownloadLimitMb: (Int) -> Unit,
    onImportLocalAudio: () -> Unit,
    onToggleNewEpisodeNotify: (Boolean) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        SettingsTabSelector(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            when (selectedTab) {
                SettingsTab.GENERAL -> SettingsGeneralTab(
                    themeMode = themeMode,
                    accentColor = accentColor,
                    currentLanguage = currentLanguage,
                    biometricLockEnabled = biometricLockEnabled,
                    onSelectTheme = onSelectTheme,
                    onSelectAccent = onSelectAccent,
                    onSelectLanguage = onSelectLanguage,
                    onToggleBiometricLock = onToggleBiometricLock,
                )

                SettingsTab.PLAYBACK -> SettingsPlaybackTab(
                    playbackSettings = playbackSettings,
                    autoPlay = autoPlay,
                    onUpdatePlaybackSettings = onUpdatePlaybackSettings,
                    onToggleAutoPlay = onToggleAutoPlay,
                )

                SettingsTab.DATA -> SettingsDataTab(
                    downloadCount = downloadCount,
                    downloadBytes = downloadBytes,
                    dbBytes = dbBytes,
                    podcastCount = podcastCount,
                    episodeCount = episodeCount,
                    onClearDownloads = onClearDownloads,
                    onExportOpml = onExportOpml,
                    onImportOpml = onImportOpml,
                    onExportSqliteBackup = onExportSqliteBackup,
                    autoDownloadEnabled = autoDownloadEnabled,
                    autoDownloadWifiOnly = autoDownloadWifiOnly,
                    onToggleAutoDownload = onToggleAutoDownload,
                    onToggleAutoDownloadWifi = onToggleAutoDownloadWifi,
                    onRestoreSqliteBackup = onRestoreSqliteBackup,
                    autoDeletePlayed = autoDeletePlayed,
                    onToggleAutoDeletePlayed = onToggleAutoDeletePlayed,
                    autoBackupEnabled = autoBackupEnabled,
                    onToggleAutoBackup = onToggleAutoBackup,
                    downloadLimitCount = downloadLimitCount,
                    downloadLimitMb = downloadLimitMb,
                    onSelectDownloadLimitCount = onSelectDownloadLimitCount,
                    onSelectDownloadLimitMb = onSelectDownloadLimitMb,
                    onImportLocalAudio = onImportLocalAudio,
                    newEpisodeNotify = newEpisodeNotify,
                    onToggleNewEpisodeNotify = onToggleNewEpisodeNotify,
                )

                SettingsTab.SYNC -> SettingsSyncTab(
                    mionServerUrl = mionServerUrl,
                    mionApiKey = mionApiKey,
                    mionTesting = mionTesting,
                    mionSyncing = mionSyncing,
                    mionConnectionStatus = mionConnectionStatus,
                    gpodderServerUrl = gpodderServerUrl,
                    gpodderUsername = gpodderUsername,
                    gpodderSecret = gpodderSecret,
                    gpodderDeviceId = gpodderDeviceId,
                    gpodderSyncing = gpodderSyncing,
                    gpodderStatus = gpodderStatus,
                    backgroundSyncEnabled = backgroundSyncEnabled,
                    wifiOnlySync = wifiOnlySync,
                    connectionSettings = connectionSettings,
                    onTestMionConnection = onTestMionConnection,
                    onSyncMionSubscriptions = onSyncMionSubscriptions,
                    onScanMionQr = onScanMionQr,
                    onDownloadMionBackup = onDownloadMionBackup,
                    onSyncGpodder = onSyncGpodder,
                    onToggleBackgroundSync = onToggleBackgroundSync,
                    onToggleWifiOnly = onToggleWifiOnly,
                    onUpdateConnectionSettings = onUpdateConnectionSettings,
                )
            }
        }
    }
}
