package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.QueueItemView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal interface QueueSource {
    suspend fun queue(): List<QueueItemView>
    suspend fun enqueue(episodeId: Long, playNext: Boolean)
    suspend fun removeFromQueue(episodeId: Long)
    suspend fun reorderQueue(episodeIds: List<Long>)
    suspend fun clearQueue()
}

internal class RepositoryQueueSource(private val repository: LibraryRepository) : QueueSource {
    override suspend fun queue(): List<QueueItemView> = repository.queue()
    override suspend fun enqueue(episodeId: Long, playNext: Boolean) = repository.enqueue(episodeId, playNext)
    override suspend fun removeFromQueue(episodeId: Long) = repository.removeFromQueue(episodeId)
    override suspend fun reorderQueue(episodeIds: List<Long>) = repository.reorderQueue(episodeIds)
    override suspend fun clearQueue() = repository.clearQueue()
}

internal class QueueController(
    private val source: QueueSource,
    private val scope: CoroutineScope,
    private val getString: (Int) -> String,
    private val onMessage: (String) -> Unit,
    private val onSelectEpisode: (Episode) -> Unit,
    initialAutoPlay: Boolean,
    private val onAutoPlayPersist: (Boolean) -> Unit,
) {
    private val _queue = MutableStateFlow<List<QueueItemView>>(emptyList())
    val queue: StateFlow<List<QueueItemView>> = _queue.asStateFlow()

    private val _autoPlay = MutableStateFlow(initialAutoPlay)
    val autoPlay: StateFlow<Boolean> = _autoPlay.asStateFlow()

    fun refreshQueue() {
        scope.launch { _queue.value = source.queue() }
    }

    fun toggleAutoPlay() {
        val next = !_autoPlay.value
        _autoPlay.value = next
        onAutoPlayPersist(next)
    }

    fun enqueueEpisode(episodeId: Long, playNext: Boolean = false) {
        scope.launch {
            source.enqueue(episodeId, playNext)
            _queue.value = source.queue()
            onMessage(
                getString(
                    if (playNext) R.string.msg_queue_play_next else R.string.msg_queue_added,
                ),
            )
        }
    }

    fun removeFromQueue(episodeId: Long, showMessage: Boolean = true) {
        _queue.value = _queue.value.filter { it.episode.id != episodeId }
        scope.launch {
            source.removeFromQueue(episodeId)
            _queue.value = source.queue()
            if (showMessage) {
                onMessage(getString(R.string.msg_queue_removed))
            }
        }
    }

    fun moveQueueItem(index: Int, delta: Int) {
        val current = _queue.value
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val next = current.toMutableList()
        val moved = next.removeAt(index)
        next.add(target, moved)
        _queue.value = next
        scope.launch {
            source.reorderQueue(next.map { it.episode.id })
        }
    }

    fun sortQueueByTitle() {
        val next = _queue.value.sortedBy { it.episode.title.lowercase() }
        if (next.size < 2) return
        _queue.value = next
        scope.launch { source.reorderQueue(next.map { it.episode.id }) }
    }

    fun sortQueueByDuration() {
        val next = _queue.value.sortedByDescending { it.episode.durationSeconds }
        if (next.size < 2) return
        _queue.value = next
        scope.launch { source.reorderQueue(next.map { it.episode.id }) }
    }

    fun shuffleQueue() {
        val current = _queue.value
        if (current.size < 2) return
        val next = current.shuffled().toMutableList()
        if (next.indices.all { next[it].episode.id == current[it].episode.id }) {
            val first = next.removeAt(0)
            next.add(first)
        }
        _queue.value = next
        scope.launch {
            source.reorderQueue(next.map { it.episode.id })
        }
    }

    fun clearQueue() {
        _queue.value = emptyList()
        scope.launch {
            source.clearQueue()
            onMessage(getString(R.string.msg_queue_cleared))
        }
    }

    fun advanceQueueAfter(finishedEpisodeId: Long): Episode? {
        if (!_autoPlay.value) return null
        val current = _queue.value
        val idx = current.indexOfFirst { it.episode.id == finishedEpisodeId }
        val nextItem = when {
            idx >= 0 && idx + 1 < current.size -> current[idx + 1]
            idx < 0 && current.isNotEmpty() -> current.first()
            else -> null
        }
        if (idx >= 0) {
            removeFromQueue(finishedEpisodeId, showMessage = false)
        }
        if (nextItem != null) {
            onSelectEpisode(nextItem.episode)
        }
        return nextItem?.episode
    }
}
