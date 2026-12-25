package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.QueueItemView
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun queueItem(
    id: Long,
    title: String = "Episode $id",
    durationSeconds: Long = 100L,
) = QueueItemView(
    episode = Episode(
        id = id,
        podcastId = 1L,
        guid = "guid-$id",
        title = title,
        audioUrl = "https://example.com/$id.mp3",
        durationSeconds = durationSeconds,
        publishedAt = id,
        description = null,
    ),
    podcastTitle = "Podcast",
    podcastImageUrl = null,
    positionMs = 0L,
    remainingSeconds = durationSeconds,
)

private class FakeQueueSource : QueueSource {
    val items = mutableListOf<QueueItemView>()
    val catalog = mutableMapOf<Long, QueueItemView>()
    val reorderCalls = mutableListOf<List<Long>>()
    var clearCalls = 0

    override suspend fun queue(): List<QueueItemView> = items.toList()

    override suspend fun enqueue(episodeId: Long, playNext: Boolean) {
        items.removeAll { it.episode.id == episodeId }
        val item = catalog[episodeId] ?: return
        if (playNext) items.add(0, item) else items.add(item)
    }

    override suspend fun removeFromQueue(episodeId: Long) {
        items.removeAll { it.episode.id == episodeId }
    }

    override suspend fun reorderQueue(episodeIds: List<Long>) {
        reorderCalls.add(episodeIds)
        val byId = items.associateBy { it.episode.id }
        val reordered = episodeIds.mapNotNull { byId[it] }
        items.clear()
        items.addAll(reordered)
    }

    override suspend fun clearQueue() {
        clearCalls++
        items.clear()
    }
}

private class QueueHarness(scope: TestScope, initialAutoPlay: Boolean = true) {
    val source = FakeQueueSource()
    val messages = mutableListOf<String>()
    val selectedEpisodes = mutableListOf<Episode>()
    val autoPlayPersisted = mutableListOf<Boolean>()
    val controller = QueueController(
        source = source,
        scope = scope,
        getString = { it.toString() },
        onMessage = { messages.add(it) },
        onSelectEpisode = { selectedEpisodes.add(it) },
        initialAutoPlay = initialAutoPlay,
        onAutoPlayPersist = { autoPlayPersisted.add(it) },
    )

    fun setQueue(vararg items: QueueItemView) {
        source.items.clear()
        source.items.addAll(items)
        items.forEach { source.catalog[it.episode.id] = it }
    }
}

class QueueControllerTest {
    @Test
    fun refreshQueue_loadsItemsFromSource() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), h.controller.queue.value.map { it.episode.id })
    }

    @Test
    fun enqueueEpisode_appendsAndNotifies() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1))
        h.source.catalog[3] = queueItem(3)
        h.controller.enqueueEpisode(3)
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L), h.controller.queue.value.map { it.episode.id })
        assertEquals(listOf("${R.string.msg_queue_added}"), h.messages)
    }

    @Test
    fun enqueueEpisode_playNextInsertsAtFront() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1))
        h.source.catalog[3] = queueItem(3)
        h.controller.enqueueEpisode(3, playNext = true)
        advanceUntilIdle()
        assertEquals(listOf(3L, 1L), h.controller.queue.value.map { it.episode.id })
        assertEquals(listOf("${R.string.msg_queue_play_next}"), h.messages)
    }

    @Test
    fun removeFromQueue_removesItemAndNotifiesWhenRequested() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()

        h.controller.removeFromQueue(1, showMessage = false)
        advanceUntilIdle()
        assertEquals(listOf(2L), h.controller.queue.value.map { it.episode.id })
        assertTrue(h.messages.isEmpty())

        h.controller.removeFromQueue(2)
        advanceUntilIdle()
        assertTrue(h.controller.queue.value.isEmpty())
        assertEquals(listOf("${R.string.msg_queue_removed}"), h.messages)
    }

    @Test
    fun moveQueueItem_reordersAndPersists() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2), queueItem(3))
        h.controller.refreshQueue()
        advanceUntilIdle()

        h.controller.moveQueueItem(0, 1)
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L, 3L), h.controller.queue.value.map { it.episode.id })
        assertEquals(listOf(listOf(2L, 1L, 3L)), h.source.reorderCalls)

        h.controller.moveQueueItem(5, 1)
        advanceUntilIdle()
        assertEquals(1, h.source.reorderCalls.size)
    }

    @Test
    fun sortQueueByTitle_sortsCaseInsensitive() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1, title = "beta"), queueItem(2, title = "Alpha"), queueItem(3, title = "charlie"))
        h.controller.refreshQueue()
        advanceUntilIdle()
        h.controller.sortQueueByTitle()
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L, 3L), h.controller.queue.value.map { it.episode.id })
        assertEquals(listOf(listOf(2L, 1L, 3L)), h.source.reorderCalls)
    }

    @Test
    fun sortQueueByDuration_sortsDescending() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1, durationSeconds = 10), queueItem(2, durationSeconds = 30), queueItem(3, durationSeconds = 20))
        h.controller.refreshQueue()
        advanceUntilIdle()
        h.controller.sortQueueByDuration()
        advanceUntilIdle()
        assertEquals(listOf(2L, 3L, 1L), h.controller.queue.value.map { it.episode.id })
    }

    @Test
    fun sortQueueWithSingleItem_doesNotPersist() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1))
        h.controller.refreshQueue()
        advanceUntilIdle()
        h.controller.sortQueueByTitle()
        h.controller.sortQueueByDuration()
        advanceUntilIdle()
        assertTrue(h.source.reorderCalls.isEmpty())
    }

    @Test
    fun shuffleQueue_preservesItemsAndChangesOrder() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()
        h.controller.shuffleQueue()
        advanceUntilIdle()
        val ids = h.controller.queue.value.map { it.episode.id }
        assertEquals(listOf(1L, 2L), ids.sorted())
        assertEquals(listOf(2L, 1L), ids)
        assertEquals(listOf(listOf(2L, 1L)), h.source.reorderCalls)
    }

    @Test
    fun clearQueue_clearsSourceAndNotifies() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()
        h.controller.clearQueue()
        advanceUntilIdle()
        assertTrue(h.controller.queue.value.isEmpty())
        assertTrue(h.source.items.isEmpty())
        assertEquals(1, h.source.clearCalls)
        assertEquals(listOf("${R.string.msg_queue_cleared}"), h.messages)
    }

    @Test
    fun toggleAutoPlay_flipsAndPersists() = runTest {
        val h = QueueHarness(this, initialAutoPlay = true)
        assertTrue(h.controller.autoPlay.value)
        h.controller.toggleAutoPlay()
        assertFalse(h.controller.autoPlay.value)
        h.controller.toggleAutoPlay()
        assertTrue(h.controller.autoPlay.value)
        assertEquals(listOf(false, true), h.autoPlayPersisted)
    }

    @Test
    fun advanceQueueAfter_whenAutoPlayDisabled_returnsNull() = runTest {
        val h = QueueHarness(this, initialAutoPlay = false)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()
        assertNull(h.controller.advanceQueueAfter(1))
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), h.controller.queue.value.map { it.episode.id })
        assertTrue(h.selectedEpisodes.isEmpty())
    }

    @Test
    fun advanceQueueAfter_selectsNextAndRemovesFinished() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2), queueItem(3))
        h.controller.refreshQueue()
        advanceUntilIdle()

        val next = h.controller.advanceQueueAfter(1)
        advanceUntilIdle()
        assertEquals(2L, next?.id)
        assertEquals(listOf(2L), h.selectedEpisodes.map { it.id })
        assertEquals(listOf(2L, 3L), h.controller.queue.value.map { it.episode.id })
        assertTrue(h.messages.isEmpty())
    }

    @Test
    fun advanceQueueAfter_unknownEpisode_selectsFirstWithoutRemoving() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()

        val next = h.controller.advanceQueueAfter(99)
        advanceUntilIdle()
        assertEquals(1L, next?.id)
        assertEquals(listOf(1L), h.selectedEpisodes.map { it.id })
        assertEquals(listOf(1L, 2L), h.controller.queue.value.map { it.episode.id })
    }

    @Test
    fun advanceQueueAfter_lastEpisode_returnsNullAndRemovesIt() = runTest {
        val h = QueueHarness(this)
        h.setQueue(queueItem(1), queueItem(2))
        h.controller.refreshQueue()
        advanceUntilIdle()

        assertNull(h.controller.advanceQueueAfter(2))
        advanceUntilIdle()
        assertEquals(listOf(1L), h.controller.queue.value.map { it.episode.id })
        assertTrue(h.selectedEpisodes.isEmpty())
    }
}
