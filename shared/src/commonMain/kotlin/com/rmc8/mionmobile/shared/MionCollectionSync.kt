package com.rmc8.mionmobile.shared

internal data class BookmarkSyncResult(
    val imported: Int,
    val appliedRemote: Int,
    val deletedLocal: Int,
    val deletedRemote: Int,
    val baseline: Set<String>,
    val noteBaseline: Set<String> = emptySet(),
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
    knownBookmarkNoteKeys: Set<String> = emptySet(),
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
    val nextNoteBaseline = mutableSetOf<String>()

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
        if (!remote.note.isNullOrBlank()) nextNoteBaseline.add(key)
    }

    for (key in diff.remoteRemoved) {
        if (key in diff.localAdded) continue
        val local = localByKey[key]
        if (local != null && local.id > 0L) {
            repository.deleteBookmark(local.id, recordOutbox = false)
            deletedLocal++
        }
        nextBaseline.remove(key)
        nextNoteBaseline.remove(key)
    }

    val localAddedKeysToUpload = mutableListOf<String>()
    for (key in diff.localAdded) {
        if (key in remoteByKey) {
            nextBaseline.add(key)
            if (!localByKey[key]?.note.isNullOrBlank()) nextNoteBaseline.add(key)
            continue
        }
        val local = localByKey[key] ?: continue
        toImport += MionBookmarkImport(
            episodeGuid = local.episodeGuid,
            positionSeconds = local.positionSeconds,
            note = local.note,
        )
        localAddedKeysToUpload += key
        if (!local.note.isNullOrBlank()) nextNoteBaseline.add(key)
    }

    for (key in localByKey.keys.intersect(remoteByKey.keys)) {
        val local = localByKey[key] ?: continue
        val remote = remoteByKey[key] ?: continue
        val localNote = local.note?.trim().orEmpty()
        val remoteNote = remote.note?.trim().orEmpty()
        if (localNote.isNotEmpty() && localNote != remoteNote) {
            // Local edits win on conflicting notes so both sides converge.
            toImport += MionBookmarkImport(
                episodeGuid = local.episodeGuid,
                positionSeconds = local.positionSeconds,
                note = local.note,
            )
            nextNoteBaseline.add(key)
        } else if (localNote.isEmpty() && remoteNote.isNotEmpty()) {
            if (key in knownBookmarkNoteKeys) {
                // The baseline had a note and it is now empty locally: propagate the clear.
                client.updateBookmarkNote(config, remote.episodeId, remote.id, null).getOrThrow()
            } else if (local.id > 0L) {
                repository.updateBookmarkNote(local.id, remote.note)
                nextNoteBaseline.add(key)
            }
        } else if (localNote.isNotEmpty() && localNote == remoteNote) {
            nextNoteBaseline.add(key)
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
        nextNoteBaseline.remove(key)
    }

    return BookmarkSyncResult(
        imported = toImport.size,
        appliedRemote = appliedRemote,
        deletedLocal = deletedLocal,
        deletedRemote = deletedRemote,
        baseline = nextBaseline,
        noteBaseline = nextNoteBaseline,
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

    val desiredLocalIds = targetRemoteIds.mapNotNull { repository.findEpisodeIdByRemoteId(it) }
    val currentQueueIds = localQueue.map { it.episode.id }
    val remoteIdByLocalId = currentQueueIds.associateWith { repository.episodeRemoteId(it) }
    val mergedLocalOrder = mutableListOf<Long>()
    var desiredIndex = 0
    for (episodeId in currentQueueIds) {
        if (remoteIdByLocalId[episodeId] == null) {
            // Keep unmapped local entries at their existing slot instead of pushing them to the end.
            mergedLocalOrder += episodeId
        } else if (desiredIndex < desiredLocalIds.size) {
            val next = desiredLocalIds[desiredIndex++]
            if (next !in mergedLocalOrder) mergedLocalOrder += next
        }
    }
    while (desiredIndex < desiredLocalIds.size) {
        val next = desiredLocalIds[desiredIndex++]
        if (next !in mergedLocalOrder) mergedLocalOrder += next
    }
    if (currentQueueIds != mergedLocalOrder) {
        repository.reorderQueue(mergedLocalOrder, recordOutbox = false)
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
    val itemBaseline: Set<String> = emptySet(),
    val orderBaseline: Map<Long, List<Long>> = emptyMap(),
)

private fun playlistItemKey(playlistRemoteId: Long, remoteEpisodeId: Long): String =
    "$playlistRemoteId:$remoteEpisodeId"

internal suspend fun syncMionPlaylists(
    repository: LibraryRepository,
    client: MionClient,
    config: MionServerConfig,
    knownPlaylistRemoteIds: Set<Long> = emptySet(),
    knownPlaylistItemKeys: Set<String> = emptySet(),
    knownPlaylistOrders: Map<Long, List<Long>> = emptyMap(),
): PlaylistSyncResult {
    val remotePlaylists = client.fetchPlaylists(config).getOrThrow()
    val activeRemoteIds = remotePlaylists.map { it.id }.toMutableSet()
    val baseline = knownPlaylistRemoteIds.toMutableSet()
    val nextBaseline = mutableSetOf<Long>()
    val nextItemBaseline = mutableSetOf<String>()
    val nextOrderBaseline = mutableMapOf<Long, List<Long>>()
    val localInitial = repository.playlists()
    val localByRemoteId = localInitial.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val localByName = localInitial.filter { it.remoteId == null }.groupBy { it.name.trim() }
    val remoteByName = remotePlaylists.groupBy { it.name.trim() }
    val matchedLocalIds = mutableSetOf<Long>()
    var synced = 0
    var deletedLocal = 0
    var deletedRemote = 0
    val itemBaselineByPlaylist = knownPlaylistItemKeys.mapNotNull { key ->
        val separator = key.indexOf(':')
        if (separator <= 0) return@mapNotNull null
        val playlistId = key.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
        val episodeId = key.substring(separator + 1).toLongOrNull() ?: return@mapNotNull null
        playlistId to episodeId
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }.toMutableMap()

    for (remote in remotePlaylists) {
        var local = localByRemoteId[remote.id]
        if (local == null) {
            val uniqueName = remoteByName[remote.name.trim()].orEmpty().size == 1
            val candidates = localByName[remote.name.trim()].orEmpty().filter { candidate ->
                candidate.id !in matchedLocalIds
            }
            if (uniqueName && candidates.size == 1) local = candidates.single()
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
        itemBaselineByPlaylist.remove(remoteId)
    }

    val localAfterRemote = repository.playlists()
    for (local in localAfterRemote) {
        val existingRemoteId = local.remoteId
        val reusedRemote = existingRemoteId != null && existingRemoteId in activeRemoteIds
        val remoteId = if (reusedRemote) {
            existingRemoteId!!
        } else {
            // Stale or missing remote IDs (for example after switching servers) are recreated,
            // never used to delete a local playlist.
            existingRemoteId?.let {
                nextBaseline.remove(it)
                itemBaselineByPlaylist.remove(it)
            }
            val created = client.createPlaylist(config, local.name).getOrThrow()
            repository.setPlaylistRemoteId(local.id, created)
            activeRemoteIds.add(created)
            created
        }
        val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remoteId).getOrThrow().distinct()
        val localEpisodeIds = repository.playlistEpisodes(local.id).map { it.episode.id }
        val localRemoteIds = localEpisodeIds.mapNotNull { repository.episodeRemoteId(it) }.distinct()
        val playlistBaseline = if (reusedRemote) itemBaselineByPlaylist[remoteId].orEmpty() else emptySet()
        val diff = computeSyncDiff(localRemoteIds.toSet(), remoteItemIds.toSet(), playlistBaseline)

        for (remoteEpisodeId in diff.remoteAdded) {
            if (remoteEpisodeId !in remoteItemIds) continue
            val localEpisodeId = repository.findEpisodeIdByRemoteId(remoteEpisodeId) ?: continue
            if (localEpisodeId !in localEpisodeIds) {
                repository.addToPlaylist(local.id, localEpisodeId)
            }
        }
        for (remoteEpisodeId in diff.remoteRemoved) {
            if (remoteEpisodeId in diff.localAdded) continue
            val localEpisodeId = repository.findEpisodeIdByRemoteId(remoteEpisodeId) ?: continue
            if (localEpisodeId in localEpisodeIds) {
                repository.removeFromPlaylist(local.id, localEpisodeId)
            }
        }

        val mergedRemoteIds = repository.playlistEpisodes(local.id)
            .mapNotNull { repository.episodeRemoteId(it.episode.id) }
            .distinct()
        val mergedSet = mergedRemoteIds.toSet()
        val remoteSet = remoteItemIds.toSet()
        for (remoteEpisodeId in mergedSet - remoteSet) {
            client.addPlaylistItem(config, remoteId, remoteEpisodeId).getOrThrow()
        }
        for (remoteEpisodeId in remoteSet - mergedSet) {
            // Unmapped remote items are left untouched on the server.
            if (remoteEpisodeId in diff.remoteAdded) continue
            client.removePlaylistItem(config, remoteId, remoteEpisodeId).getOrThrow()
        }

        val knownOrder = if (reusedRemote) knownPlaylistOrders[remoteId] else null
        val remoteMergedOrder = remoteItemIds.filter { it in mergedSet }
        val commonWithBaseline = knownOrder.orEmpty().filter { it in mergedSet }
        val localCommonOrder = mergedRemoteIds.filter { it in commonWithBaseline.toSet() }
        val localReordered = commonWithBaseline.isNotEmpty() && localCommonOrder != commonWithBaseline
        val finalOrder = if (!localReordered && knownOrder != null && remoteMergedOrder.isNotEmpty()) {
            // Local order did not change since the last sync, so adopt the remote order.
            remoteMergedOrder + mergedRemoteIds.filter { it !in remoteMergedOrder }
        } else {
            mergedRemoteIds
        }
        if (finalOrder != mergedRemoteIds) {
            val unmappedLocalIds = localEpisodeIds.filter { repository.episodeRemoteId(it) == null }
            val reorderedLocalIds = finalOrder.mapNotNull { repository.findEpisodeIdByRemoteId(it) } + unmappedLocalIds
            repository.reorderPlaylistItems(local.id, reorderedLocalIds)
        }
        val desiredRemoteOrder = finalOrder + remoteItemIds.filter { it !in mergedSet }
        if (remoteItemIds != desiredRemoteOrder) {
            client.reorderPlaylist(config, remoteId, desiredRemoteOrder).getOrThrow()
        }
        nextBaseline.add(remoteId)
        nextOrderBaseline[remoteId] = finalOrder
        for (remoteEpisodeId in mergedSet) {
            nextItemBaseline += playlistItemKey(remoteId, remoteEpisodeId)
        }
        synced++
    }

    return PlaylistSyncResult(
        synced = synced,
        remoteIds = nextBaseline,
        deletedLocal = deletedLocal,
        deletedRemote = deletedRemote,
        itemBaseline = nextItemBaseline,
        orderBaseline = nextOrderBaseline,
    )
}
