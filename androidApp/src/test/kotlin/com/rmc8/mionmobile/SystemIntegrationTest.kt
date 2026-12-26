package com.rmc8.mionmobile

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemIntegrationTest {
    private lateinit var app: Application
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        notificationManager = app.getSystemService(NotificationManager::class.java)
        notificationManager.cancelAll()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        PlaybackStateHolder.title = ""
        PlaybackStateHolder.artist = null
        PlaybackStateHolder.isPlaying = false
        app.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private fun grantNotificationPermission() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun activeNotificationIds(): Set<Int> =
        Shadows.shadowOf(notificationManager).activeNotifications.map { it.id }.toSet()

    @Test
    fun tileDisplayStateReflectsPlaybackAndNowPlaying() {
        val stopped = tileDisplayState(app, playing = false)
        assertFalse(stopped.active)
        assertEquals("Mion", stopped.label)
        assertEquals("Nothing playing", stopped.subtitle)

        PlaybackStateHolder.title = "Episode A"
        PlaybackStateHolder.artist = "Show B"
        val playing = tileDisplayState(app, playing = true)
        assertTrue(playing.active)
        assertEquals("Episode A · Show B", playing.subtitle)
    }

    @Test
    fun downloadNotifierRespectsPermissionAndCanCancel() {
        DownloadNotifier.ensureChannel(app)
        DownloadNotifier.complete(app, 5L, "Episode")
        assertTrue(activeNotificationIds().isEmpty())

        grantNotificationPermission()
        DownloadNotifier.complete(app, 5L, "Episode")
        assertTrue(2005 in activeNotificationIds())
        assertEquals("downloads", notificationManager.activeNotifications.single().notification.channelId)

        DownloadNotifier.failed(app, 6L, "Episode 6")
        assertTrue(2006 in activeNotificationIds())
        DownloadNotifier.cancel(app, 5L)
        assertFalse(2005 in activeNotificationIds())
    }

    @Test
    fun newEpisodeNotifierRespectsPermissionAndCreatesChannel() {
        NewEpisodeNotifier.show(app, episodeId = 1L, title = "Episode", count = 2)
        assertTrue(activeNotificationIds().isEmpty())

        grantNotificationPermission()
        NewEpisodeNotifier.show(app, episodeId = 1L, title = "Episode", count = 2)
        assertTrue(NewEpisodeNotifier.NOTIFICATION_ID in activeNotificationIds())
        val notification = notificationManager.activeNotifications.single().notification
        assertEquals(NewEpisodeNotifier.CHANNEL_ID, notification.channelId)
        assertTrue(notificationManager.getNotificationChannel(NewEpisodeNotifier.CHANNEL_ID) != null)
    }

    @Test
    fun mionFailureNotifierRespectsPermission() {
        BackgroundFailureNotifier.notifyMionFailure(app)
        assertTrue(activeNotificationIds().isEmpty())

        grantNotificationPermission()
        BackgroundFailureNotifier.notifyMionFailure(app)
        assertTrue(BackgroundFailureNotifier.NOTIFICATION_MION in activeNotificationIds())
        assertTrue(notificationManager.getNotificationChannel(BackgroundFailureNotifier.CHANNEL_MION) != null)
    }

    @Test
    fun mionRetryReceiverCancelsFailureNotificationAndEnqueuesWork() {
        grantNotificationPermission()
        BackgroundFailureNotifier.notifyMionFailure(app)
        assertTrue(BackgroundFailureNotifier.NOTIFICATION_MION in activeNotificationIds())

        MionSyncRetryReceiver().onReceive(
            app,
            Intent(app, MionSyncRetryReceiver::class.java).setAction(MionSyncRetryReceiver.ACTION_RETRY),
        )

        assertFalse(BackgroundFailureNotifier.NOTIFICATION_MION in activeNotificationIds())
        val enqueued = WorkManager.getInstance(app)
            .getWorkInfos(WorkQuery.Builder.fromStates(listOf(WorkInfo.State.ENQUEUED)).build())
            .get()
        assertTrue(enqueued.isNotEmpty())
    }

    @Test
    fun notificationPermissionGateRequiresAndroid13AndDeniedState() {
        assertFalse(shouldRequestNotificationPermission(32, granted = false))
        assertTrue(shouldRequestNotificationPermission(33, granted = false))
        assertFalse(shouldRequestNotificationPermission(33, granted = true))
        assertFalse(shouldRequestNotificationPermission(37, granted = true))
    }

    @Test
    fun castOptionsUseDefaultMediaReceiverAndNoExtraSessions() {
        val provider = CastOptionsProvider()
        val options = provider.getCastOptions(app)
        assertEquals("CC1AD845", options.receiverApplicationId)
        assertNull(provider.getAdditionalSessionProviders(app))
    }

    @Test
    fun biometricAvailabilityReflectsSystemCapability() {
        val platformManager = app.getSystemService("biometric") as android.hardware.biometrics.BiometricManager
        val shadow = org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowBiometricManager>(platformManager)

        shadow.setCanAuthenticate(true)
        assertTrue(canUseBiometric(app))

        shadow.setCanAuthenticate(false)
        assertFalse(canUseBiometric(app))
    }
}
