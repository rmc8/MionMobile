package com.rmc8.mionmobile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.PlaybackSettings
import com.rmc8.mionmobile.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MionSettingsStoreTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @Test
    fun defaultsMatchExpectedState() {
        val store = MionSettingsStore(app)
        assertEquals(ConnectionSettings(), store.connectionSettings.value)
        assertEquals(false, store.biometricLockEnabled.value)
        assertEquals(false, store.backgroundSyncEnabled.value)
        assertEquals(true, store.wifiOnlySync.value)
        assertEquals(false, store.newEpisodeNotify.value)
        assertEquals(0, store.feedRefreshIntervalMinutes.value)
        assertEquals(false, store.mionBackgroundSyncEnabled.value)
        assertEquals(true, store.mionBackgroundSyncWifiOnly.value)
        assertEquals(MionBackgroundSync.DEFAULT_INTERVAL_MINUTES, store.mionBackgroundSyncIntervalMinutes.value)
        assertEquals(false, store.autoDownloadEnabled.value)
        assertEquals(true, store.autoDownloadWifiOnly.value)
        assertEquals(false, store.autoDeletePlayed.value)
        assertEquals(false, store.autoBackupEnabled.value)
        assertEquals(0, store.downloadLimitCount.value)
        assertEquals(0, store.downloadLimitMb.value)
        assertEquals(ThemeMode.SYSTEM, store.themeMode.value)
        assertEquals(AccentColor.NEUTRAL, store.accentColor.value)
        assertEquals(PlaybackSettings(), store.playbackSettings.value)
    }

    @Test
    fun settersPersistStateAcrossNewStoreInstances() {
        val store = MionSettingsStore(app)
        store.setBiometricLockEnabled(true)
        store.setAutoDeletePlayed(true)
        store.setDownloadLimitCount(5)
        store.setDownloadLimitMb(250)
        store.setThemeMode(ThemeMode.DARK)
        store.setAccentColor(AccentColor.TEAL)
        val playback = PlaybackSettings(
            defaultSpeed = 1.5f,
            skipBackSeconds = 10,
            skipForwardSeconds = 45,
            autoCompleteRemainingSeconds = 30,
            skipIntroSeconds = 20,
            skipOutroSeconds = 15,
            resumeRewindSeconds = 5,
            skipSilence = true,
            volumeBoostDb = 6,
        )
        store.updatePlaybackSettings(playback)
        val connection = ConnectionSettings(
            allowSelfSignedCerts = true,
            userAgent = "  TestAgent/1.0  ",
            customHeaders = "X-Token: abc",
            proxyUrl = "  http://proxy:8080  ",
        )
        store.updateConnectionSettings(connection)

        val reloaded = MionSettingsStore(app)
        assertEquals(true, reloaded.biometricLockEnabled.value)
        assertEquals(true, reloaded.autoDeletePlayed.value)
        assertEquals(5, reloaded.downloadLimitCount.value)
        assertEquals(250, reloaded.downloadLimitMb.value)
        assertEquals(ThemeMode.DARK, reloaded.themeMode.value)
        assertEquals(AccentColor.TEAL, reloaded.accentColor.value)
        assertEquals(playback, reloaded.playbackSettings.value)
        assertEquals("TestAgent/1.0", reloaded.connectionSettings.value.userAgent)
        assertEquals("http://proxy:8080", reloaded.connectionSettings.value.proxyUrl)
    }

    @Test
    fun intervalSettersEnforceMinimumsAndZeroDisablesFeedRefresh() {
        val store = MionSettingsStore(app)
        store.setFeedRefreshInterval(5)
        assertEquals(FeedRefreshScheduler.MIN_INTERVAL_MINUTES, store.feedRefreshIntervalMinutes.value)
        store.setFeedRefreshInterval(-10)
        assertEquals(0, store.feedRefreshIntervalMinutes.value)

        store.setMionBackgroundSyncInterval(1)
        assertEquals(MionBackgroundSync.MIN_INTERVAL_MINUTES, store.mionBackgroundSyncIntervalMinutes.value)

        val reloaded = MionSettingsStore(app)
        assertEquals(0, reloaded.feedRefreshIntervalMinutes.value)
        assertEquals(MionBackgroundSync.MIN_INTERVAL_MINUTES, reloaded.mionBackgroundSyncIntervalMinutes.value)
    }

    @Test
    fun togglingSchedulersPersistsFlagsWithoutCrashing() {
        val store = MionSettingsStore(app)
        store.setBackgroundSyncEnabled(true)
        store.setWifiOnlySync(false)
        store.setAutoDownloadEnabled(true)
        store.setAutoDownloadWifiOnly(false)
        store.setAutoBackupEnabled(true)
        store.setNewEpisodeNotify(true)
        store.setMionBackgroundSyncEnabled(true)
        store.setMionBackgroundSyncWifiOnly(false)

        val reloaded = MionSettingsStore(app)
        assertTrue(reloaded.backgroundSyncEnabled.value)
        assertEquals(false, reloaded.wifiOnlySync.value)
        assertTrue(reloaded.autoDownloadEnabled.value)
        assertEquals(false, reloaded.autoDownloadWifiOnly.value)
        assertTrue(reloaded.autoBackupEnabled.value)
        assertTrue(reloaded.newEpisodeNotify.value)
        assertTrue(reloaded.mionBackgroundSyncEnabled.value)
        assertEquals(false, reloaded.mionBackgroundSyncWifiOnly.value)
    }
}
