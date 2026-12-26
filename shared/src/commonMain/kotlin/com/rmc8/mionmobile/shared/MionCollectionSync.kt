package com.rmc8.mionmobile.shared

internal data class BookmarkSyncResult(
    val imported: Int,
    val appliedRemote: Int,
    val deletedLocal: Int,
    val deletedRemote: Int,
    val baseline: Set<String>,
)

internal data class QueueSyncResult(
    val syncedItems: Int,
    val remoteIds: List<Long>,
)

private data class MutableListeningSession(
    val remoteEpisodeId: Long,
    val firstEventId: Long,
    var deltaSeconds: Long,
    var lastOccurredAt: Long,
    val rowIds: MutableList<Long>,
)

private data class ListeningSessionUpload(
    val event: MionListeningEventUpload,
    val rowIds: List<Long>,
)

private const val SESSION_GAP_MS = 30 * 60 * 1000L
private const val PENDING_EVENT_PAGE_SIZE = 2000
private const val LISTENING_BATCH_SIZE = 200
private const val LISTENING_PULL_PAGE_SIZE = 500
private const val MAX_LISTENING_ROUNDS = 50
private const val MAX_LISTENING_PULL_PAGES = 20

private fun bookmarkSyncKey(remoteEpisodeId: Long, positionSeconds: Long): String =
    "$remoteEpisodeId:$positionSeconds"

internal suspend fun syncMionBookmarks(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    knownBookmarkKeys: Set<String>,
): BookmarkSyncResult {
    val remoteAll = client.fetchBookmarks(config).getOrThrow()
    val remoteByKey = LinkedHashMap<String, MionRemoteBookmark>()
    for (remote in remoteAll) {
        if (repository.findEpisodeIdByRemoteId(remote.episodeId) == null) continue
        remoteByKey[bookmarkSyncKey(remote.episodeId, remote.positionSeconds)] = remote
    }

    val localAll = repository.bookmarkSyncStates()
    val localByKey = LinkedHashMap<String, BookmarkSyncState>()
    for (local in localAll) {
        val remoteEpisodeId = repository.episodeRemoteId(local.episodeId) ?: continue
        localByKey[bookmarkSyncKey(remoteEpisodeId, local.positionSeconds)] = local
    }

    val diff = computeSyncDiff(localByKey.keys, remoteByKey.keys, knownBookmarkKeys)
    val nextBaseline = knownBookmarkKeys.toMutableSet()
    nextBaseline.addAll(localByKey.keys.intersect(remoteByKey.keys))

    var appliedRemote = 0
    var deletedLocal = 0
    var deletedRemote = 0
    val toImport = mutableListOf<MionBookmarkImport>()

    for (key in diff.remoteAdded) {
        if (key in localByKey) {
            nextBaseline.add(key)
            continue
        }
        val remote = remoteByKey[key] ?: continue
        val localEpisodeId = repository.findEpisodeIdByRemoteId(remote.episodeId) ?: continue
        val createdAtMs = if (remote.createdAtSeconds > 0L) remote.createdAtSeconds * 1000L else currentTimeMillis()
        repository.addBookmarkAt(
            episodeId = localEpisodeId,
            positionSeconds = remote.positionSeconds,
            note = remote.note,
            createdAt = createdAtMs,
            recordOutbox = false,
        )
        appliedRemote++
        nextBaseline.add(key)
    }

    for (key in diff.remoteRemoved) {
        if (key in diff.localAdded) continue
        val local = localByKey[key]
        if (local != null && local.id > 0L) {
            repository.deleteBookmark(local.id, recordOutbox = false)
            deletedLocal++
        }
        nextBaseline.remove(key)
    }

    val localAddedKeysToUpload = mutableListOf<String>()
    for (key in diff.localAdded) {
        if (key in remoteByKey) {
            nextBaseline.add(key)
            continue
        }
        val local = localByKey[key] ?: continue
        toImport += MionBookmarkImport(
            episodeGuid = local.episodeGuid,
            positionSeconds = local.positionSeconds,
            note = local.note,
        )
        localAddedKeysToUpload += key
    }

    for (key in localByKey.keys.intersect(remoteByKey.keys)) {
        val local = localByKey[key] ?: continue
        val remote = remoteByKey[key] ?: continue
        val localNote = local.note?.trim().orEmpty()
        val remoteNote = remote.note?.trim().orEmpty()
        if (localNote.isNotEmpty() && remoteNote.isEmpty()) {
            toImport += MionBookmarkImport(
                episodeGuid = local.episodeGuid,
                positionSeconds = local.positionSeconds,
                note = local.note,
            )
        } else if (localNote.isEmpty() && remoteNote.isNotEmpty() && local.id > 0L) {
            repository.updateBookmarkNote(local.id, remote.note)
        }
    }

    if (toImport.isNotEmpty()) {
        client.importBookmarks(config, toImport).getOrThrow()
        nextBaseline.addAll(localAddedKeysToUpload)
    }

    for (key in diff.localRemoved) {
        if (key in diff.remoteAdded) continue
        val remote = remoteByKey[key]
        if (remote != null) {
            client.deleteBookmark(config, remote.episodeId, remote.id).getOrThrow()
            deletedRemote++
        }
        nextBaseline.remove(key)
    }

    return BookmarkSyncResult(
        imported = toImport.size,
        appliedRemote = appliedRemote,
        deletedLocal = deletedLocal,
        deletedRemote = deletedRemote,
        baseline = nextBaseline,
    )
}

internal suspend fun uploadMionListeningEvents(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    deviceId: String,
): Int {
    var uploaded = 0
    var rounds = 0
    while (rounds < MAX_LISTENING_ROUNDS) {
        val pending = repository.pendingListeningEvents(PENDING_EVENT_PAGE_SIZE)
        if (pending.isEmpty()) break
        val sessions = buildListeningSessions(pending, deviceId)
        if (sessions.isEmpty()) break
        var index = 0
        while (index < sessions.size) {
            val chunk = sessions.subList(index, minOf(index + LISTENING_BATCH_SIZE, sessions.size))
            client.uploadListeningEvents(config, chunk.map { it.event }).getOrThrow()
            repository.markListeningEventsSynced(chunk.flatMap { it.rowIds })
            uploaded += chunk.size
            index += chunk.size
        }
        rounds++
    }
    return uploaded
}

internal suspend fun pullMionListeningEvents(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    initialCursor: Long,
    deviceId: String,
): Pair<Int, Long> {
    var cursor = initialCursor.coerceAtLeast(0L)
    var imported = 0
    var pages = 0
    while (pages < MAX_LISTENING_PULL_PAGES) {
        val page = client.fetchListeningEvents(config, cursor, LISTENING_PULL_PAGE_SIZE).getOrThrow()
        val skewMs = if (page.serverTimeMs > 0L) page.serverTimeMs - currentTimeMillis() else 0L
        for (event in page.items) {
            if (event.id > cursor) cursor = event.id
            if (event.deltaSeconds <= 0L) continue
            if (event.clientEventId?.startsWith("$deviceId:") == true) continue
            val localEpisodeId = repository.findEpisodeIdByRemoteId(event.episodeId) ?: continue
            val inserted = repository.insertRemoteListeningEvent(
                remoteId = event.id,
                episodeId = localEpisodeId,
                listenedSeconds = event.deltaSeconds,
                occurredAt = event.listenedAtSeconds * 1000L + skewMs,
            )
            if (inserted) imported++
        }
        if (!page.hasMore || page.items.isEmpty()) break
        if (page.nextAfterId > cursor) cursor = page.nextAfterId
        pages++
    }
    return imported to cursor
}

private fun buildListeningSessions(
    events: List<PendingListeningEvent>,
    deviceId: String,
): List<ListeningSessionUpload> {
    val sessions = mutableListOf<MutableListeningSession>()
    for (event in events) {
        val current = sessions.lastOrNull()
        if (current != null &&
            current.remoteEpisodeId == event.episodeRemoteId &&
            event.occurredAt - current.lastOccurredAt in 0..SESSION_GAP_MS
        ) {
            current.deltaSeconds += event.listenedSeconds
            current.lastOccurredAt = maxOf(current.lastOccurredAt, event.occurredAt)
            current.rowIds += event.id
        } else {
            sessions += MutableListeningSession(
                remoteEpisodeId = event.episodeRemoteId,
                firstEventId = event.id,
                deltaSeconds = event.listenedSeconds,
                lastOccurredAt = event.occurredAt,
                rowIds = mutableListOf(event.id),
            )
        }
    }
    return sessions.map { session ->
        ListeningSessionUpload(
            event = MionListeningEventUpload(
                clientEventId = "$deviceId:${session.firstEventId}",
                episodeId = session.remoteEpisodeId,
                deltaSeconds = session.deltaSeconds,
                atMs = session.lastOccurredAt,
            ),
            rowIds = session.rowIds,
        )
    }
}

internal suspend fun syncMionQueue(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    baselineRemoteIds: List<Long>,
): QueueSyncResult {
    val remoteRawIds = client.fetchQueueEpisodeIds(config).getOrThrow().distinct()
    val remoteMappedIds = remoteRawIds.filter { repository.findEpisodeIdByRemoteId(it) != null }
    val localQueue = repository.queue()
    val localRemoteIds = localQueue.mapNotNull { repository.episodeRemoteId(it.episode.id) }.distinct()
    val baseline = baselineRemoteIds.distinct()
    val localChanged = localRemoteIds != baseline

    val targetRemoteIds: List<Long> = if (localChanged) {
        val baselineSet = baseline.toSet()
        val localSet = localRemoteIds.toSet()
        val remoteSet = remoteMappedIds.toSet()
        val remoteRemoved = baselineSet - remoteSet
        val remoteAdded = remoteMappedIds.filter { it !in baselineSet && it !in localSet }
        val filteredLocal = localRemoteIds.filter { it !in remoteRemoved }
        (filteredLocal + remoteAdded.filter { it !in filteredLocal }).distinct()
    } else {
        remoteMappedIds
    }

    val unmappedLocalIds = localQueue.filter { repository.episodeRemoteId(it.episode.id) == null }
        .map { it.episode.id }
    val desiredLocalIds = targetRemoteIds.mapNotNull { repository.findEpisodeIdByRemoteId(it) }
    val fullLocalOrder = desiredLocalIds + unmappedLocalIds
    if (localQueue.map { it.episode.id } != fullLocalOrder) {
        repository.reorderQueue(fullLocalOrder, recordOutbox = false)
    }

    if (localChanged) {
        val targetSet = targetRemoteIds.toSet()
        val remoteMappedSet = remoteMappedIds.toSet()
        val removeRemoteIds = remoteMappedIds.filter { it !in targetSet }
        val addRemoteIds = targetRemoteIds.filter { it !in remoteMappedSet }
        for (episodeId in removeRemoteIds) {
            client.removeQueueItem(config, episodeId).getOrThrow()
        }
        for (episodeId in addRemoteIds) {
            client.addQueueItem(config, episodeId, playNext = false).getOrThrow()
        }
        val unknownRemoteIds = remoteRawIds.filter { it !in remoteMappedSet }
        val desiredRemoteOrder = targetRemoteIds + unknownRemoteIds
        if (remoteRawIds != desiredRemoteOrder) {
            client.reorderQueue(config, desiredRemoteOrder).getOrThrow()
        }
    }

    return QueueSyncResult(
        syncedItems = targetRemoteIds.size,
        remoteIds = targetRemoteIds,
    )
}

internal data class PlaylistSyncResult(
    val synced: Int,
    val remoteIds: Set<Long>,
    val deletedLocal: Int = 0,
    val deletedRemote: Int = 0,
)

internal suspend fun syncMionPlaylists(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    knownPlaylistRemoteIds: Set<Long> = emptySet(),
): PlaylistSyncResult {
    val remotePlaylists = client.fetchPlaylists(config).getOrThrow()
    val activeRemoteIds = remotePlaylists.map { it.id }.toMutableSet()
    val baseline = knownPlaylistRemoteIds.toMutableSet()
    val nextBaseline = mutableSetOf<Long>()
    val localInitial = repository.playlists()
    val localByRemoteId = localInitial.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val localByName = localInitial.groupBy { it.name.trim() }
    val matchedLocalIds = mutableSetOf<Long>()
    var synced = 0
    var deletedLocal = 0
    var deletedRemote = 0

    for (remote in remotePlaylists) {
        val local = localByRemoteId[remote.id]
            ?: localByName[remote.name.trim()]?.firstOrNull { candidate ->
                candidate.id !in matchedLocalIds &&
                    (candidate.remoteId == null || candidate.remoteId == remote.id)
            }
        if (local != null) {
            matchedLocalIds += local.id
            if (local.remoteId != remote.id) {
                repository.setPlaylistRemoteId(local.id, remote.id)
            }
            nextBaseline.add(remote.id)
            continue
        }
        if (remote.id in baseline) {
            client.deletePlaylist(config, remote.id).getOrThrow()
            activeRemoteIds.remove(remote.id)
            deletedRemote++
            continue
        }
        val created = repository.createPlaylist(remote.name)
        repository.setPlaylistRemoteId(created.id, remote.id)
        val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remote.id).getOrThrow()
        for (remoteItemId in remoteItemIds) {
            val localEpisodeId = repository.findEpisodeIdByRemoteId(remoteItemId) ?: continue
            repository.addToPlaylist(created.id, localEpisodeId)
        }
        matchedLocalIds += created.id
        nextBaseline.add(remote.id)
    }

    for (remoteId in baseline) {
        if (remoteId in activeRemoteIds) continue
        val local = localByRemoteId[remoteId] ?: localInitial.firstOrNull { it.remoteId == remoteId }
        if (local != null && local.id !in matchedLocalIds) {
            repository.deletePlaylist(local.id)
            deletedLocal++
            matchedLocalIds += local.id
        }
        nextBaseline.remove(remoteId)
    }

    val localAfterRemote = repository.playlists()
    for (local in localAfterRemote) {
        val existingRemoteId = local.remoteId
        val remoteId = if (existingRemoteId != null && existingRemoteId in activeRemoteIds) {
            existingRemoteId
        } else {
            // Stale or missing remote IDs (for example after switching servers) are recreated,
            // never used to delete a local playlist.
            existingRemoteId?.let { nextBaseline.remove(it) }
            val created = client.createPlaylist(config, local.name).getOrThrow()
            repository.setPlaylistRemoteId(local.id, created)
            activeRemoteIds.add(created)
            created
        }
        val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remoteId).getOrThrow()
        val localRemoteIds = repository.playlistEpisodes(local.id)
            .mapNotNull { repository.episodeRemoteId(it.episode.id) }
            .distinct()
        for (remoteItemId in remoteItemIds) {
            if (remoteItemId !in localRemoteIds) {
                client.removePlaylistItem(config, remoteId, remoteItemId).getOrThrow()
            }
        }
        for (remoteItemId in localRemoteIds) {
            if (remoteItemId !in remoteItemIds) {
                client.addPlaylistItem(config, remoteId, remoteItemId).getOrThrow()
            }
        }
        if (remoteItemIds.filter { it in localRemoteIds } != localRemoteIds) {
            client.reorderPlaylist(config, remoteId, localRemoteIds).getOrThrow()
        }
        nextBaseline.add(remoteId)
        synced++
    }

    return PlaylistSyncResult(
        synced = synced,
        remoteIds = nextBaseline,
        deletedLocal = deletedLocal,
        deletedRemote = deletedRemote,
    )
}
