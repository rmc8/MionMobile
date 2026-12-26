package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.MionLibrarySyncReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncStateStoreTest {
    @Test
    fun recordAndReadSuccessAndFailure() {
        val prefs = FakeSharedPreferences()

        BackgroundStatus.record(prefs, BackgroundStatus.TASK_MION, true)
        val success = BackgroundStatus.read(prefs, BackgroundStatus.TASK_MION)
        assertEquals(true, success.success)
        assertTrue(success.timestampMs > 0L)

        BackgroundStatus.record(prefs, BackgroundStatus.TASK_MION, false)
        val failure = BackgroundStatus.read(prefs, BackgroundStatus.TASK_MION)
        assertEquals(false, failure.success)
    }

    @Test
    fun unrecordedTaskHasNullSuccessAndZeroTimestamp() {
        val prefs = FakeSharedPreferences()

        val snapshot = BackgroundStatus.read(prefs, BackgroundStatus.TASK_GPODDER)

        assertNull(snapshot.success)
        assertEquals(0L, snapshot.timestampMs)
    }

    @Test
    fun readAllReturnsFourTasksInOrder() {
        val prefs = FakeSharedPreferences()
        BackgroundStatus.record(prefs, BackgroundStatus.TASK_FEED_REFRESH, true)

        val items = BackgroundStatus.readAll(prefs)

        assertEquals(4, items.size)
        assertNull(items[0].snapshot.success)
        assertNull(items[1].snapshot.success)
        assertEquals(true, items[2].snapshot.success)
        assertNull(items[3].snapshot.success)
        assertNotEquals(0, items[0].labelRes)
    }
}

class MionSyncStateStoreTest {
    @Test
    fun readsDefaultsWhenNothingStored() {
        val state = MionSyncStateStore.read(FakeSharedPreferences())

        assertEquals(0L, state.lastSyncAtMs)
        assertEquals(0L, state.listeningCursor)
        assertTrue(state.queueRemoteIds.isEmpty())
        assertTrue(state.knownSubscriptions.isEmpty())
        assertTrue(state.knownBookmarkKeys.isEmpty())
    }

    @Test
    fun writesAndReadsSyncReport() {
        val prefs = FakeSharedPreferences()
        val report = MionLibrarySyncReport(
            mappedPodcasts = 1,
            mappedEpisodes = 2,
            uploadedProgress = 3,
            importedBookmarks = 4,
            listeningCursor = 99L,
            queueRemoteIds = listOf(5L, 6L),
            subscriptionBaseline = setOf("https://a/feed.xml", "https://b/feed.xml"),
            bookmarkBaseline = setOf("guid-1:10"),
        )

        MionSyncStateStore.write(prefs, syncStartedAt = 123456L, report = report)
        val state = MionSyncStateStore.read(prefs)

        assertEquals(123456L, state.lastSyncAtMs)
        assertEquals(99L, state.listeningCursor)
        assertEquals(listOf(5L, 6L), state.queueRemoteIds)
        assertEquals(setOf("https://a/feed.xml", "https://b/feed.xml"), state.knownSubscriptions)
        assertEquals(setOf("guid-1:10"), state.knownBookmarkKeys)
    }

    @Test
    fun queueIdsIgnoreInvalidEntries() {
        val prefs = FakeSharedPreferences()
        val report = MionLibrarySyncReport(0, 0, 0, 0, queueRemoteIds = listOf(7L))
        MionSyncStateStore.write(prefs, 1L, report)
        // Simulate legacy/corrupted comma-separated content.
        prefs.edit().putString("mion-queue-remote-ids", " 1, ,abc,2 , ").apply()

        val state = MionSyncStateStore.read(prefs)

        assertEquals(listOf(1L, 2L), state.queueRemoteIds)
    }

    @Test
    fun deviceIdIsGeneratedOnceAndStable() {
        val prefs = FakeSharedPreferences()

        val first = MionSyncStateStore.deviceId(prefs)
        val second = MionSyncStateStore.deviceId(prefs)

        assertTrue(first.isNotBlank())
        assertEquals(first, second)
    }
}
