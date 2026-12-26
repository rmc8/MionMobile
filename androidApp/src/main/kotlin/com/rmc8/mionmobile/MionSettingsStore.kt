package com.rmc8.mionmobile

import android.app.Application
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.ThemeMode

internal class MionSettingsStore(private val application: Application) {
    private val prefs = application.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)

    private val _connectionSettings = MutableStateFlow(ConnectionSettings.load(prefs))
    val connectionSettings: StateFlow<ConnectionSettings> = _connectionSettings.asStateFlow()

    private val _biometricLockEnabled = MutableStateFlow(prefs.getBoolean("mion-biometric-lock", false))
    val biometricLockEnabled: StateFlow<Boolean> = _biometricLockEnabled.asStateFlow()

    private val _backgroundSyncEnabled = MutableStateFlow(prefs.getBoolean("mion-gpodder-background-sync", false))
    val backgroundSyncEnabled: StateFlow<Boolean> = _backgroundSyncEnabled.asStateFlow()

    private val _wifiOnlySync = MutableStateFlow(prefs.getBoolean("mion-gpodder-wifi-only", true))
    val wifiOnlySync: StateFlow<Boolean> = _wifiOnlySync.asStateFlow()

    private val _newEpisodeNotify = MutableStateFlow(prefs.getBoolean("mion-new-episode-notify", false))
    val newEpisodeNotify: StateFlow<Boolean> = _newEpisodeNotify.asStateFlow()

    private val _feedRefreshIntervalMinutes = MutableStateFlow(prefs.getInt(FeedRefreshScheduler.PREF_KEY, 0))
    val feedRefreshIntervalMinutes: StateFlow<Int> = _feedRefreshIntervalMinutes.asStateFlow()

    private val _mionBackgroundSyncEnabled = MutableStateFlow(prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false))
    val mionBackgroundSyncEnabled: StateFlow<Boolean> = _mionBackgroundSyncEnabled.asStateFlow()

    private val _mionBackgroundSyncWifiOnly = MutableStateFlow(prefs.getBoolean(MionBackgroundSync.PREF_WIFI_ONLY, true))
    val mionBackgroundSyncWifiOnly: StateFlow<Boolean> = _mionBackgroundSyncWifiOnly.asStateFlow()

    private val _mionBackgroundSyncIntervalMinutes = MutableStateFlow(
        prefs.getInt(MionBackgroundSync.PREF_INTERVAL_MINUTES, MionBackgroundSync.DEFAULT_INTERVAL_MINUTES),
    )
    val mionBackgroundSyncIntervalMinutes: StateFlow<Int> = _mionBackgroundSyncIntervalMinutes.asStateFlow()

    private val _autoDownloadEnabled = MutableStateFlow(prefs.getBoolean("mion-auto-download", false))
    val autoDownloadEnabled: StateFlow<Boolean> = _autoDownloadEnabled.asStateFlow()

    private val _autoDownloadWifiOnly = MutableStateFlow(prefs.getBoolean("mion-auto-download-wifi", true))
    val autoDownloadWifiOnly: StateFlow<Boolean> = _autoDownloadWifiOnly.asStateFlow()

    private val _autoDeletePlayed = MutableStateFlow(prefs.getBoolean("mion-auto-delete-played", false))
    val autoDeletePlayed: StateFlow<Boolean> = _autoDeletePlayed.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(prefs.getBoolean("mion-auto-backup", false))
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _downloadLimitCount = MutableStateFlow(prefs.getInt("mion-download-limit-count", 0))
    val downloadLimitCount: StateFlow<Int> = _downloadLimitCount.asStateFlow()

    private val _downloadLimitMb = MutableStateFlow(prefs.getInt("mion-download-limit-mb", 0))
    val downloadLimitMb: StateFlow<Int> = _downloadLimitMb.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStorage(prefs.getString("mion-theme-mode", null)),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(
        AccentColor.fromStorage(prefs.getString("mion-accent-color", null)),
    )
    val accentColor: StateFlow<AccentColor> = _accentColor.asStateFlow()

    private val _playbackSettings = MutableStateFlow(PlaybackSettings.load(prefs))
    val playbackSettings: StateFlow<PlaybackSettings> = _playbackSettings.asStateFlow()

    fun updateConnectionSettings(settings: ConnectionSettings) {
        _connectionSettings.value = settings
        ConnectionSettings.save(prefs, settings)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        _biometricLockEnabled.value = enabled
        prefs.edit().putBoolean("mion-biometric-lock", enabled).apply()
    }

    fun setBackgroundSyncEnabled(enabled: Boolean) {
        _backgroundSyncEnabled.value = enabled
        prefs.edit().putBoolean("mion-gpodder-background-sync", enabled).apply()
        GpodderBackgroundSync.apply(application, enabled, _wifiOnlySync.value)
    }

    fun setWifiOnlySync(wifiOnly: Boolean) {
        _wifiOnlySync.value = wifiOnly
        prefs.edit().putBoolean("mion-gpodder-wifi-only", wifiOnly).apply()
        if (_backgroundSyncEnabled.value) {
            GpodderBackgroundSync.apply(application, true, wifiOnly)
        }
    }

    fun setAutoDownloadEnabled(enabled: Boolean) {
        _autoDownloadEnabled.value = enabled
        prefs.edit().putBoolean("mion-auto-download", enabled).apply()
        AutoDownloadScheduler.apply(application, enabled, _autoDownloadWifiOnly.value)
    }

    fun setAutoDownloadWifiOnly(wifiOnly: Boolean) {
        _autoDownloadWifiOnly.value = wifiOnly
        prefs.edit().putBoolean("mion-auto-download-wifi", wifiOnly).apply()
        if (_autoDownloadEnabled.value) {
            AutoDownloadScheduler.apply(application, true, wifiOnly)
        }
    }

    fun setAutoDeletePlayed(enabled: Boolean) {
        _autoDeletePlayed.value = enabled
        prefs.edit().putBoolean("mion-auto-delete-played", enabled).apply()
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        _autoBackupEnabled.value = enabled
        prefs.edit().putBoolean("mion-auto-backup", enabled).apply()
        AutoBackupScheduler.apply(application, enabled)
    }

    fun setDownloadLimitCount(count: Int) {
        _downloadLimitCount.value = count
        prefs.edit().putInt("mion-download-limit-count", count).apply()
    }

    fun setDownloadLimitMb(mb: Int) {
        _downloadLimitMb.value = mb
        prefs.edit().putInt("mion-download-limit-mb", mb).apply()
    }

    fun setNewEpisodeNotify(enabled: Boolean) {
        _newEpisodeNotify.value = enabled
        prefs.edit().putBoolean("mion-new-episode-notify", enabled).apply()
        NewEpisodeScheduler.apply(application, enabled)
    }

    fun setFeedRefreshInterval(minutes: Int) {
        val normalized = if (minutes <= 0) 0 else minutes.coerceAtLeast(FeedRefreshScheduler.MIN_INTERVAL_MINUTES)
        _feedRefreshIntervalMinutes.value = normalized
        prefs.edit().putInt(FeedRefreshScheduler.PREF_KEY, normalized).apply()
        FeedRefreshScheduler.apply(application, normalized)
    }

    fun setMionBackgroundSyncEnabled(enabled: Boolean) {
        _mionBackgroundSyncEnabled.value = enabled
        prefs.edit().putBoolean(MionBackgroundSync.PREF_ENABLED, enabled).apply()
        MionBackgroundSync.apply(application, enabled, _mionBackgroundSyncWifiOnly.value)
    }

    fun setMionBackgroundSyncWifiOnly(wifiOnly: Boolean) {
        _mionBackgroundSyncWifiOnly.value = wifiOnly
        prefs.edit().putBoolean(MionBackgroundSync.PREF_WIFI_ONLY, wifiOnly).apply()
        if (_mionBackgroundSyncEnabled.value) {
            MionBackgroundSync.apply(application, true, wifiOnly)
        }
    }

    fun setMionBackgroundSyncInterval(minutes: Int) {
        val normalized = minutes.coerceAtLeast(MionBackgroundSync.MIN_INTERVAL_MINUTES)
        _mionBackgroundSyncIntervalMinutes.value = normalized
        prefs.edit().putInt(MionBackgroundSync.PREF_INTERVAL_MINUTES, normalized).apply()
        if (_mionBackgroundSyncEnabled.value) {
            MionBackgroundSync.apply(application, true, _mionBackgroundSyncWifiOnly.value)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("mion-theme-mode", mode.storageValue).apply()
    }

    fun setAccentColor(color: AccentColor) {
        _accentColor.value = color
        prefs.edit().putString("mion-accent-color", color.storageValue).apply()
    }

    fun updatePlaybackSettings(settings: PlaybackSettings) {
        _playbackSettings.value = settings
        PlaybackSettings.save(prefs, settings)
    }
}
