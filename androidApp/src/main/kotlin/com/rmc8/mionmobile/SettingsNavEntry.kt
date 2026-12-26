package com.rmc8.mionmobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.SettingsScreen

internal fun shouldRequestNotificationPermission(sdkInt: Int, granted: Boolean): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted

@Composable
internal fun SettingsNavEntry(
    viewModel: MainViewModel,
    podcasts: List<Podcast>,
    playbackSettings: PlaybackSettings,
    player: PlayerController,
    launchers: MionFileLaunchers,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    fun ensureNotificationPermission() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (shouldRequestNotificationPermission(Build.VERSION.SDK_INT, granted)) {
            runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentColor by viewModel.accentColor.collectAsStateWithLifecycle()
    val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val mionServerUrl by viewModel.mionServerUrl.collectAsStateWithLifecycle()
    val mionApiKey by viewModel.mionApiKey.collectAsStateWithLifecycle()
    val mionTesting by viewModel.mionTesting.collectAsStateWithLifecycle()
    val mionSyncing by viewModel.mionSyncing.collectAsStateWithLifecycle()
    val mionConnectionStatus by viewModel.mionConnectionStatus.collectAsStateWithLifecycle()
    val mionPendingOutboxCount by viewModel.mionPendingOutboxCount.collectAsStateWithLifecycle()
    val mionPendingOutboxError by viewModel.mionPendingOutboxError.collectAsStateWithLifecycle()
    val mionCapabilities by viewModel.mionCapabilities.collectAsStateWithLifecycle()
    val mionRestoringBackup by viewModel.mionRestoringBackup.collectAsStateWithLifecycle()
    val gpodderServerUrl by viewModel.gpodderServerUrl.collectAsStateWithLifecycle()
    val gpodderUsername by viewModel.gpodderUsername.collectAsStateWithLifecycle()
    val gpodderSecret by viewModel.gpodderSecret.collectAsStateWithLifecycle()
    val gpodderDeviceId by viewModel.gpodderDeviceId.collectAsStateWithLifecycle()
    val gpodderSyncing by viewModel.gpodderSyncing.collectAsStateWithLifecycle()
    val gpodderStatus by viewModel.gpodderStatus.collectAsStateWithLifecycle()
    val gpodderDevices by viewModel.gpodderDevices.collectAsStateWithLifecycle()
    val gpodderDevicesLoading by viewModel.gpodderDevicesLoading.collectAsStateWithLifecycle()
    val gpodderDevicesStatus by viewModel.gpodderDevicesStatus.collectAsStateWithLifecycle()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
    val backgroundSyncEnabled by viewModel.backgroundSyncEnabled.collectAsStateWithLifecycle()
    val wifiOnlySync by viewModel.wifiOnlySync.collectAsStateWithLifecycle()
    val connectionSettings by viewModel.connectionSettings.collectAsStateWithLifecycle()
    val autoDownloadEnabled by viewModel.autoDownloadEnabled.collectAsStateWithLifecycle()
    val autoDownloadWifiOnly by viewModel.autoDownloadWifiOnly.collectAsStateWithLifecycle()
    val autoDeletePlayed by viewModel.autoDeletePlayed.collectAsStateWithLifecycle()
    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val downloadLimitCount by viewModel.downloadLimitCount.collectAsStateWithLifecycle()
    val downloadLimitMb by viewModel.downloadLimitMb.collectAsStateWithLifecycle()
    val newEpisodeNotify by viewModel.newEpisodeNotify.collectAsStateWithLifecycle()
    val feedRefreshIntervalMinutes by viewModel.feedRefreshIntervalMinutes.collectAsStateWithLifecycle()
    val mionBackgroundSyncEnabled by viewModel.mionBackgroundSyncEnabled.collectAsStateWithLifecycle()
    val mionBackgroundSyncWifiOnly by viewModel.mionBackgroundSyncWifiOnly.collectAsStateWithLifecycle()
    val mionBackgroundSyncIntervalMinutes by viewModel.mionBackgroundSyncIntervalMinutes.collectAsStateWithLifecycle()
    val backgroundStatuses = BackgroundStatus.readAll(context)
    val dbBytes by produceState(0L) {
        value = viewModel.databaseSizeBytes()
    }
    val currentLanguage = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(android.app.LocaleManager::class.java)
            AppLanguage.fromTag(lm?.applicationLocales?.toLanguageTags()?.substringBefore(','))
        } else {
            AppLanguage.SYSTEM
        }
    }

    val state = SettingsUiState(
        themeMode = themeMode,
        accentColor = accentColor,
        currentLanguage = currentLanguage,
        playbackSettings = playbackSettings,
        autoPlay = autoPlay,
        biometricLockEnabled = biometricLockEnabled,
        data = SettingsDataState(
            downloadCount = downloads.size,
            downloadBytes = downloads.values.sumOf { it.sizeBytes },
            dbBytes = dbBytes,
            podcastCount = podcasts.size,
            episodeCount = stats.episodeCount,
            autoDownloadEnabled = autoDownloadEnabled,
            autoDownloadWifiOnly = autoDownloadWifiOnly,
            autoDeletePlayed = autoDeletePlayed,
            autoBackupEnabled = autoBackupEnabled,
            downloadLimitCount = downloadLimitCount,
            downloadLimitMb = downloadLimitMb,
            newEpisodeNotify = newEpisodeNotify,
            feedRefreshIntervalMinutes = feedRefreshIntervalMinutes,
        ),
        sync = SettingsSyncState(
            mionServerUrl = mionServerUrl,
            mionApiKey = mionApiKey,
            mionTesting = mionTesting,
            mionSyncing = mionSyncing,
            mionConnectionStatus = mionConnectionStatus,
            mionPendingOutboxCount = mionPendingOutboxCount,
            mionPendingOutboxError = mionPendingOutboxError,
            mionCapabilities = mionCapabilities,
            mionRestoringBackup = mionRestoringBackup,
            gpodderServerUrl = gpodderServerUrl,
            gpodderUsername = gpodderUsername,
            gpodderSecret = gpodderSecret,
            gpodderDeviceId = gpodderDeviceId,
            gpodderSyncing = gpodderSyncing,
            gpodderStatus = gpodderStatus,
            gpodderDevices = gpodderDevices,
            gpodderDevicesLoading = gpodderDevicesLoading,
            gpodderDevicesStatus = gpodderDevicesStatus,
            backgroundSyncEnabled = backgroundSyncEnabled,
            wifiOnlySync = wifiOnlySync,
            connectionSettings = connectionSettings,
            mionBackgroundSyncEnabled = mionBackgroundSyncEnabled,
            mionBackgroundSyncWifiOnly = mionBackgroundSyncWifiOnly,
            mionBackgroundSyncIntervalMinutes = mionBackgroundSyncIntervalMinutes,
            backgroundStatuses = backgroundStatuses,
        ),
    )

    val actions = SettingsUiActions(
        onSelectTheme = viewModel::setThemeMode,
        onSelectAccent = viewModel::setAccentColor,
        onSelectLanguage = { lang ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val lm = context.getSystemService(android.app.LocaleManager::class.java)
                lm?.applicationLocales = if (lang == AppLanguage.SYSTEM) {
                    android.os.LocaleList.getEmptyLocaleList()
                } else {
                    android.os.LocaleList.forLanguageTags(lang.tag)
                }
            }
        },
        onUpdatePlaybackSettings = { next ->
            viewModel.updatePlaybackSettings(next)
            player.setSpeed(next.defaultSpeed)
        },
        onToggleAutoPlay = viewModel::toggleAutoPlay,
        onToggleBiometricLock = viewModel::setBiometricLockEnabled,
        data = SettingsDataActions(
            onClearDownloads = viewModel::clearAllDownloads,
            onExportOpml = launchers.exportOpml,
            onImportOpml = launchers.importOpml,
            onExportSqliteBackup = launchers.exportSqlite,
            onRestoreSqliteBackup = launchers.restoreSqlite,
            onToggleAutoDownload = { enabled ->
                if (enabled) ensureNotificationPermission()
                viewModel.setAutoDownloadEnabled(enabled)
            },
            onToggleAutoDownloadWifi = viewModel::setAutoDownloadWifiOnly,
            onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayed,
            onToggleAutoBackup = viewModel::setAutoBackupEnabled,
            onSelectDownloadLimitCount = viewModel::setDownloadLimitCount,
            onSelectDownloadLimitMb = viewModel::setDownloadLimitMb,
            onImportLocalAudio = launchers.importLocalAudio,
            onToggleNewEpisodeNotify = { enabled ->
                if (enabled) ensureNotificationPermission()
                viewModel.setNewEpisodeNotify(enabled)
            },
            onSelectFeedRefreshInterval = viewModel::setFeedRefreshInterval,
        ),
        sync = SettingsSyncActions(
            onTestMionConnection = viewModel::saveAndTestMionServer,
            onSyncMionSubscriptions = viewModel::syncSubscriptionsFromMion,
            onDownloadMionBackup = launchers.exportMionBackup,
            onRestoreMionBackup = launchers.restoreMionBackup,
            onSyncGpodder = viewModel::syncGpodder,
            onLoadGpodderDevices = viewModel::loadGpodderDevices,
            onSaveGpodderDevice = viewModel::saveGpodderDevice,
            onToggleBackgroundSync = { enabled ->
                if (enabled) ensureNotificationPermission()
                viewModel.setBackgroundSyncEnabled(enabled)
            },
            onToggleWifiOnly = viewModel::setWifiOnlySync,
            onUpdateConnectionSettings = viewModel::updateConnectionSettings,
            onToggleMionBackgroundSync = { enabled ->
                if (enabled) ensureNotificationPermission()
                viewModel.setMionBackgroundSyncEnabled(enabled)
            },
            onToggleMionBackgroundSyncWifiOnly = viewModel::setMionBackgroundSyncWifiOnly,
            onSelectMionBackgroundSyncInterval = viewModel::setMionBackgroundSyncInterval,
            onSaveMionCredentials = viewModel::saveMionCredentials,
            onScanMionQr = {
                runCatching {
                    val options = GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                        .enableAutoZoom()
                        .build()
                    GmsBarcodeScanning.getClient(context, options)
                        .startScan()
                        .addOnSuccessListener { barcode ->
                            val raw = barcode.rawValue
                            if (raw != null) {
                                viewModel.applyMionQrPayload(raw)
                            } else {
                                viewModel.notifyQrScanFailed()
                            }
                        }
                        .addOnFailureListener {
                            viewModel.notifyQrScanFailed()
                        }
                }.onFailure {
                    viewModel.notifyQrScanFailed()
                }
            },
        ),
    )

    SettingsScreen(
        state = state,
        actions = actions,
        contentPadding = contentPadding,
    )
}
