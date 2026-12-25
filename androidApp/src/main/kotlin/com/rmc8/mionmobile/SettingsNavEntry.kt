package com.rmc8.mionmobile

import android.os.Build
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.SettingsScreen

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
    val gpodderServerUrl by viewModel.gpodderServerUrl.collectAsStateWithLifecycle()
    val gpodderUsername by viewModel.gpodderUsername.collectAsStateWithLifecycle()
    val gpodderSecret by viewModel.gpodderSecret.collectAsStateWithLifecycle()
    val gpodderDeviceId by viewModel.gpodderDeviceId.collectAsStateWithLifecycle()
    val gpodderSyncing by viewModel.gpodderSyncing.collectAsStateWithLifecycle()
    val gpodderStatus by viewModel.gpodderStatus.collectAsStateWithLifecycle()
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
    SettingsScreen(
        themeMode = themeMode,
        accentColor = accentColor,
        currentLanguage = currentLanguage,
        playbackSettings = playbackSettings,
        autoPlay = autoPlay,
        downloadCount = downloads.size,
        downloadBytes = downloads.values.sumOf { it.sizeBytes },
        dbBytes = dbBytes,
        podcastCount = podcasts.size,
        episodeCount = stats.episodeCount,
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
        biometricLockEnabled = biometricLockEnabled,
        backgroundSyncEnabled = backgroundSyncEnabled,
        wifiOnlySync = wifiOnlySync,
        connectionSettings = connectionSettings,
        autoDownloadEnabled = autoDownloadEnabled,
        autoDownloadWifiOnly = autoDownloadWifiOnly,
        autoDeletePlayed = autoDeletePlayed,
        autoBackupEnabled = autoBackupEnabled,
        downloadLimitCount = downloadLimitCount,
        downloadLimitMb = downloadLimitMb,
        newEpisodeNotify = newEpisodeNotify,
        contentPadding = contentPadding,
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
        onClearDownloads = viewModel::clearAllDownloads,
        onExportOpml = launchers.exportOpml,
        onImportOpml = launchers.importOpml,
        onExportSqliteBackup = launchers.exportSqlite,
        onTestMionConnection = viewModel::saveAndTestMionServer,
        onSyncMionSubscriptions = viewModel::syncSubscriptionsFromMion,
        onDownloadMionBackup = launchers.exportMionBackup,
        onSyncGpodder = viewModel::syncGpodder,
        onToggleBiometricLock = viewModel::setBiometricLockEnabled,
        onToggleBackgroundSync = viewModel::setBackgroundSyncEnabled,
        onToggleWifiOnly = viewModel::setWifiOnlySync,
        onUpdateConnectionSettings = viewModel::updateConnectionSettings,
        onToggleAutoDownload = viewModel::setAutoDownloadEnabled,
        onToggleAutoDownloadWifi = viewModel::setAutoDownloadWifiOnly,
        onRestoreSqliteBackup = launchers.restoreSqlite,
        onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayed,
        onToggleAutoBackup = viewModel::setAutoBackupEnabled,
        onSelectDownloadLimitCount = viewModel::setDownloadLimitCount,
        onSelectDownloadLimitMb = viewModel::setDownloadLimitMb,
        onImportLocalAudio = launchers.importLocalAudio,
        onToggleNewEpisodeNotify = viewModel::setNewEpisodeNotify,
        onScanMionQr = {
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
                    }
                }
                .addOnFailureListener {
                    viewModel.notifyQrScanFailed()
                }
        },
    )
}
