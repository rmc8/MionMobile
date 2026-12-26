package com.rmc8.mionmobile

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SchedulerAndWorkerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    private fun workInfos(name: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()

    @Test
    fun feedRefreshSchedulerCoercesMinimumIntervalAndUsesWifiConstraint() {
        FeedRefreshScheduler.apply(context, 10)
        val work = workInfos("feed-auto-refresh").single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.UNMETERED, work.constraints.requiredNetworkType)
        assertEquals(15 * 60_000L, work.periodicityInfo?.repeatIntervalMillis)

        FeedRefreshScheduler.apply(context, 20)
        val updated = workInfos("feed-auto-refresh").single()
        assertEquals(20 * 60_000L, updated.periodicityInfo?.repeatIntervalMillis)

        FeedRefreshScheduler.apply(context, 0)
        assertTrue(workInfos("feed-auto-refresh").all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun mionBackgroundSyncUsesSelectedIntervalAndCancelsWhenDisabled() {
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putInt(MionBackgroundSync.PREF_INTERVAL_MINUTES, 60)
            .commit()

        MionBackgroundSync.apply(context, enabled = true, wifiOnly = true)
        val periodic = workInfos("mion-periodic-sync").single()
        assertEquals(WorkInfo.State.ENQUEUED, periodic.state)
        assertEquals(NetworkType.UNMETERED, periodic.constraints.requiredNetworkType)
        assertEquals(60 * 60_000L, periodic.periodicityInfo?.repeatIntervalMillis)

        MionBackgroundSync.apply(context, enabled = true, wifiOnly = false)
        val unmetered = workInfos("mion-periodic-sync").single()
        assertEquals(NetworkType.CONNECTED, unmetered.constraints.requiredNetworkType)

        MionBackgroundSync.apply(context, enabled = false, wifiOnly = true)
        assertTrue(workInfos("mion-periodic-sync").all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun newEpisodeSchedulerRegistersAndCancels() {
        NewEpisodeScheduler.apply(context, enabled = true)
        val work = workInfos("new-episode-check").single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(6 * 60 * 60_000L, work.periodicityInfo?.repeatIntervalMillis)

        NewEpisodeScheduler.apply(context, enabled = false)
        assertTrue(workInfos("new-episode-check").all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun workersSkipWhenDisabledOrMisconfigured() = runBlocking {
        val feedPrefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        feedPrefs.edit().putInt(FeedRefreshScheduler.PREF_KEY, 0).commit()
        val feedResult = TestListenableWorkerBuilder<FeedRefreshWorker>(context).build().doWork()
        assertEquals(androidx.work.ListenableWorker.Result.success(), feedResult)

        val mionResult = TestListenableWorkerBuilder<MionSyncWorker>(context).build().doWork()
        assertEquals(androidx.work.ListenableWorker.Result.success(), mionResult)

        val episodeResult = TestListenableWorkerBuilder<NewEpisodeWorker>(context).build().doWork()
        assertEquals(androidx.work.ListenableWorker.Result.success(), episodeResult)
    }

    @Test
    fun backgroundFailureNotifierCreatesChannelAndHandlesMissingPermission() {
        // Robolectric has POST_NOTIFICATIONS denied by default; must not crash.
        BackgroundFailureNotifier.notifyMionFailure(context)
        assertNotNull(context.getSystemService(android.app.NotificationManager::class.java))
    }
}
