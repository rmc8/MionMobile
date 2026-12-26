package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.GpodderDevice
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.ThemeMode

internal data class SettingsDataState(
    val downloadCount: Int,
    val downloadBytes: Long,
    val dbBytes: Long,
    val podcastCount: Int,
    val episodeCount: Int,
    val autoDownloadEnabled: Boolean,
    val autoDownloadWifiOnly: Boolean,
    val autoDeletePlayed: Boolean,
    val autoBackupEnabled: Boolean,
    val downloadLimitCount: Int,
    val downloadLimitMb: Int,
    val newEpisodeNotify: Boolean,
    val feedRefreshIntervalMinutes: Int,
)

internal data class SettingsDataActions(
    val onClearDownloads: () -> Unit,
    val onExportOpml: () -> Unit,
    val onImportOpml: () -> Unit,
    val onExportSqliteBackup: () -> Unit,
    val onRestoreSqliteBackup: () -> Unit,
    val onToggleAutoDownload: (Boolean) -> Unit,
    val onToggleAutoDownloadWifi: (Boolean) -> Unit,
    val onToggleAutoDeletePlayed: (Boolean) -> Unit,
    val onToggleAutoBackup: (Boolean) -> Unit,
    val onSelectDownloadLimitCount: (Int) -> Unit,
    val onSelectDownloadLimitMb: (Int) -> Unit,
    val onImportLocalAudio: () -> Unit,
    val onToggleNewEpisodeNotify: (Boolean) -> Unit,
    val onSelectFeedRefreshInterval: (Int) -> Unit,
)

internal data class SettingsSyncState(
    val mionServerUrl: String,
    val mionApiKey: String,
    val mionTesting: Boolean,
    val mionSyncing: Boolean,
    val mionConnectionStatus: String?,
    val mionPendingOutboxCount: Int,
    val mionPendingOutboxError: String?,
    val mionCapabilities: com.rmc8.mionmobile.shared.MionCapabilities?,
    val mionRestoringBackup: Boolean,
    val gpodderServerUrl: String,
    val gpodderUsername: String,
    val gpodderSecret: String,
    val gpodderDeviceId: String,
    val gpodderSyncing: Boolean,
    val gpodderStatus: String?,
    val gpodderDevices: List<GpodderDevice>,
    val gpodderDevicesLoading: Boolean,
    val gpodderDevicesStatus: String?,
    val backgroundSyncEnabled: Boolean,
    val wifiOnlySync: Boolean,
    val connectionSettings: ConnectionSettings,
    val mionBackgroundSyncEnabled: Boolean,
    val mionBackgroundSyncWifiOnly: Boolean,
    val mionBackgroundSyncIntervalMinutes: Int,
    val backgroundStatuses: List<BackgroundStatusItem>,
)

internal data class SettingsSyncActions(
    val onTestMionConnection: (String, String) -> Unit,
    val onSyncMionSubscriptions: (String, String) -> Unit,
    val onScanMionQr: () -> Unit,
    val onDownloadMionBackup: () -> Unit,
    val onRestoreMionBackup: () -> Unit,
    val onSyncGpodder: (String, String, String, String) -> Unit,
    val onLoadGpodderDevices: (String, String, String) -> Unit,
    val onSaveGpodderDevice: (String, String, String, String, String) -> Unit,
    val onToggleBackgroundSync: (Boolean) -> Unit,
    val onToggleWifiOnly: (Boolean) -> Unit,
    val onUpdateConnectionSettings: (ConnectionSettings) -> Unit,
    val onToggleMionBackgroundSync: (Boolean) -> Unit,
    val onToggleMionBackgroundSyncWifiOnly: (Boolean) -> Unit,
    val onSelectMionBackgroundSyncInterval: (Int) -> Unit,
    val onSaveMionCredentials: (String, String) -> Unit,
)

internal data class SettingsUiState(
    val themeMode: ThemeMode,
    val accentColor: AccentColor,
    val currentLanguage: AppLanguage,
    val playbackSettings: PlaybackSettings,
    val autoPlay: Boolean,
    val biometricLockEnabled: Boolean,
    val data: SettingsDataState,
    val sync: SettingsSyncState,
)

internal data class SettingsUiActions(
    val onSelectTheme: (ThemeMode) -> Unit,
    val onSelectAccent: (AccentColor) -> Unit,
    val onSelectLanguage: (AppLanguage) -> Unit,
    val onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    val onToggleAutoPlay: () -> Unit,
    val onToggleBiometricLock: (Boolean) -> Unit,
    val data: SettingsDataActions,
    val sync: SettingsSyncActions,
)
