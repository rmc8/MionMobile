package com.rmc8.mionmobile.shared

enum class MionOutboxType {
    UNSUBSCRIBE_PODCAST,
    EPISODE_COMPLETED,
    BOOKMARK_ADD,
    BOOKMARK_DELETE,
    QUEUE_ADD,
    QUEUE_REMOVE,
    QUEUE_REORDER,
    QUEUE_CLEAR,
}

data class MionOutboxOperation(
    val id: Long = 0L,
    val type: MionOutboxType,
    val createdAt: Long,
    val remotePodcastId: Long? = null,
    val feedUrl: String? = null,
    val remoteEpisodeId: Long? = null,
    val episodeGuid: String? = null,
    val completed: Boolean? = null,
    val durationSeconds: Long? = null,
    val positionSeconds: Long? = null,
    val note: String? = null,
    val playNext: Boolean = false,
    val remoteEpisodeIds: List<Long> = emptyList(),
    val attempts: Int = 0,
    val lastError: String? = null,
)

internal data class MionOutboxReplayResult(
    val replayed: Int,
    val remaining: Int,
    val unsubscribedPodcasts: Int = 0,
    val addedBookmarks: Int = 0,
    val deletedBookmarks: Int = 0,
    val queueOperations: Int = 0,
)

internal suspend fun replayMionOutbox(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    limit: Int = 100,
): MionOutboxReplayResult {
    val pending = repository.outboxOperations(limit)
    var replayed = 0
    var unsubscribed = 0
    var addedBookmarks = 0
    var deletedBookmarks = 0
    var queueOperations = 0
    for (operation in pending) {
        val error = runCatching { executeOutboxOperation(client, config, operation) }.exceptionOrNull()
        if (error == null || isIdempotentNotFound(operation, error)) {
            repository.deleteOutboxOperation(operation.id)
            replayed++
            when (operation.type) {
                MionOutboxType.UNSUBSCRIBE_PODCAST -> unsubscribed++
                MionOutboxType.BOOKMARK_ADD -> addedBookmarks++
                MionOutboxType.BOOKMARK_DELETE -> deletedBookmarks++
                MionOutboxType.QUEUE_ADD,
                MionOutboxType.QUEUE_REMOVE,
                MionOutboxType.QUEUE_REORDER,
                MionOutboxType.QUEUE_CLEAR,
                -> queueOperations++
                MionOutboxType.EPISODE_COMPLETED -> Unit
            }
        } else {
            val message = error.message ?: error::class.simpleName ?: "Outbox operation failed"
            repository.markOutboxOperationFailed(operation.id, message)
            if (error is MionException) throw error
            throw IllegalStateException("Pending sync operation failed: $message", error)
        }
    }
    return MionOutboxReplayResult(
        replayed = replayed,
        remaining = pending.size - replayed,
        unsubscribedPodcasts = unsubscribed,
        addedBookmarks = addedBookmarks,
        deletedBookmarks = deletedBookmarks,
        queueOperations = queueOperations,
    )
}

private suspend fun executeOutboxOperation(
    client: MionClient,
    config: MionServerConfig,
    operation: MionOutboxOperation,
) {
    when (operation.type) {
        MionOutboxType.UNSUBSCRIBE_PODCAST -> {
            val remoteId = operation.remotePodcastId
                ?: error("Missing remote podcast id")
            client.unsubscribePodcast(config, remoteId).getOrThrow()
        }

        MionOutboxType.EPISODE_COMPLETED -> {
            val remoteId = operation.remoteEpisodeId
                ?: error("Missing remote episode id")
            val durationSeconds = (operation.durationSeconds ?: 0L).coerceAtLeast(0L)
            val completed = operation.completed == true
            client.uploadProgress(
                config,
                listOf(
                    MionProgressUpdate(
                        episodeId = remoteId,
                        positionSeconds = if (completed) durationSeconds else 0L,
                        atSeconds = (operation.createdAt / 1000L).coerceAtLeast(0L),
                        listenedSeconds = 0L,
                        durationSeconds = durationSeconds,
                        finished = completed,
                        updateId = "mionmobile-outbox-$remoteId-${operation.createdAt}",
                    ),
                ),
            ).getOrThrow()
        }

        MionOutboxType.BOOKMARK_ADD -> {
            val guid = operation.episodeGuid
                ?: error("Missing episode guid")
            val position = operation.positionSeconds ?: error("Missing bookmark position")
            client.importBookmarks(
                config,
                listOf(
                    MionBookmarkImport(
                        episodeGuid = guid,
                        positionSeconds = position.coerceAtLeast(0L),
                        note = operation.note,
                    ),
                ),
            ).getOrThrow()
        }

        MionOutboxType.BOOKMARK_DELETE -> {
            val remoteEpisodeId = operation.remoteEpisodeId
                ?: error("Missing remote episode id")
            val position = operation.positionSeconds ?: error("Missing bookmark position")
            val remoteBookmarks = client.fetchBookmarks(config).getOrThrow()
            val matching = remoteBookmarks.firstOrNull {
                it.episodeId == remoteEpisodeId && it.positionSeconds == position
            }
            if (matching != null) {
                client.deleteBookmark(config, matching.episodeId, matching.id).getOrThrow()
            }
        }

        MionOutboxType.QUEUE_ADD -> {
            val remoteId = operation.remoteEpisodeId
                ?: error("Missing remote episode id")
            client.addQueueItem(config, remoteId, operation.playNext).getOrThrow()
        }

        MionOutboxType.QUEUE_REMOVE -> {
            val remoteId = operation.remoteEpisodeId
                ?: error("Missing remote episode id")
            client.removeQueueItem(config, remoteId).getOrThrow()
        }

        MionOutboxType.QUEUE_REORDER -> {
            if (operation.remoteEpisodeIds.isNotEmpty()) {
                client.reorderQueue(config, operation.remoteEpisodeIds).getOrThrow()
            }
        }

        MionOutboxType.QUEUE_CLEAR -> {
            client.clearQueue(config).getOrThrow()
        }
    }
}

private fun isIdempotentNotFound(operation: MionOutboxOperation, error: Throwable): Boolean {
    val status = (error as? MionException)?.httpStatus ?: return false
    if (status != 404) return false
    return operation.type == MionOutboxType.UNSUBSCRIBE_PODCAST ||
        operation.type == MionOutboxType.BOOKMARK_DELETE ||
        operation.type == MionOutboxType.QUEUE_REMOVE ||
        operation.type == MionOutboxType.QUEUE_CLEAR
}
