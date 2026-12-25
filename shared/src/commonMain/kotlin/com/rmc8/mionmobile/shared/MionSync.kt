package com.rmc8.mionmobile.shared

data class MionServerConfig(
    val baseUrl: String,
    val apiKey: String,
    val network: NetworkOptions = NetworkOptions(),
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isValid: Boolean
        get() {
            val url = normalizedBaseUrl
            return url.startsWith("http://") || url.startsWith("https://")
        }
}

data class MionServerInfo(
    val version: String,
)

data class MionRemotePodcast(
    val id: Long,
    val rssUrl: String,
    val title: String,
    val author: String?,
    val imageUrl: String?,
    val isFavorited: Boolean,
    val subscribed: Boolean,
    val isLocal: Boolean,
)

data class MionRemoteEpisode(
    val id: Long,
    val guid: String,
    val audioUrl: String,
)

data class MionProgressUpdate(
    val episodeId: Long,
    val positionSeconds: Long,
    val atSeconds: Long,
    val listenedSeconds: Long,
    val durationSeconds: Long,
    val finished: Boolean,
)

data class MionRemoteProgress(
    val episodeId: Long,
    val positionSeconds: Long,
    val durationSeconds: Long,
    val completed: Boolean,
    val observedAtSeconds: Long?,
)

data class MionProgressSnapshot(
    val serverTimeMs: Long,
    val items: List<MionRemoteProgress>,
)

data class MionListeningEventUpload(
    val clientEventId: String,
    val episodeId: Long,
    val deltaSeconds: Long,
    val atMs: Long,
    val speedSavedSeconds: Long = 0L,
    val skipSavedSeconds: Long = 0L,
    val startPositionSeconds: Long = 0L,
    val endPositionSeconds: Long = 0L,
)

data class MionRemoteListeningEvent(
    val id: Long,
    val episodeId: Long,
    val clientEventId: String?,
    val deltaSeconds: Long,
    val listenedAtSeconds: Long,
)

data class MionListeningEventPage(
    val serverTimeMs: Long,
    val items: List<MionRemoteListeningEvent>,
    val hasMore: Boolean,
    val nextAfterId: Long,
)

data class MionBookmarkImport(
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
)

data class MionRemoteBookmark(
    val id: Long,
    val episodeId: Long,
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
    val createdAtSeconds: Long = 0L,
    val updatedAtSeconds: Long = 0L,
)

data class MionRemotePlaylist(
    val id: Long,
    val name: String,
)

data class MionTranscriptSegment(
    val startTimeSeconds: Double,
    val text: String,
)

data class MionTranscript(
    val content: String,
    val language: String?,
    val segments: List<MionTranscriptSegment>,
)

data class MionSearchResult(
    val episodeId: Long,
    val episodeTitle: String,
    val podcastTitle: String,
    val snippet: String,
    val startTimeSeconds: Double,
    val imageUrl: String? = null,
)

data class MionAskAnswer(
    val answer: String,
    val citations: List<MionSearchResult>,
)

data class MionAddedPodcast(
    val id: Long,
    val rssUrl: String,
    val title: String,
    val imageUrl: String?,
)

data class MionPodcastStat(
    val title: String,
    val seconds: Long,
)

data class MionStatsOverview(
    val totalSeconds: Long,
    val sessionCount: Long,
    val avgSessionSeconds: Long,
    val speedSavedSeconds: Long,
    val skipSavedSeconds: Long,
    val topPodcasts: List<MionPodcastStat>,
)

interface MionClient {
    suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo>
    suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>>
    suspend fun fetchEpisodes(
        config: MionServerConfig,
        podcastRemoteId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<MionRemoteEpisode>>
    suspend fun uploadProgress(config: MionServerConfig, updates: List<MionProgressUpdate>): Result<Unit>
    suspend fun fetchProgress(config: MionServerConfig): Result<MionProgressSnapshot>
    suspend fun uploadListeningEvents(config: MionServerConfig, events: List<MionListeningEventUpload>): Result<Int>
    suspend fun fetchListeningEvents(
        config: MionServerConfig,
        afterId: Long,
        limit: Int,
    ): Result<MionListeningEventPage>
    suspend fun fetchBookmarks(config: MionServerConfig): Result<List<MionRemoteBookmark>>
    suspend fun importBookmarks(config: MionServerConfig, bookmarks: List<MionBookmarkImport>): Result<Unit>
    suspend fun deleteBookmark(config: MionServerConfig, episodeId: Long, bookmarkId: Long): Result<Unit>
    suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray>
    suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>>
    suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit>
    suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit>
    suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit>
    suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>>
    suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long>
    suspend fun fetchPlaylistEpisodeIds(config: MionServerConfig, playlistId: Long): Result<List<Long>>
    suspend fun addPlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun removePlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun reorderPlaylist(config: MionServerConfig, playlistId: Long, episodeIds: List<Long>): Result<Unit>
    suspend fun fetchTranscript(config: MionServerConfig, remoteEpisodeId: Long): Result<MionTranscript?>
    suspend fun semanticSearch(config: MionServerConfig, query: String, limit: Int): Result<List<MionSearchResult>>
    suspend fun askLibrary(config: MionServerConfig, question: String, limit: Int): Result<MionAskAnswer>
    suspend fun addPodcast(config: MionServerConfig, rssUrl: String): Result<MionAddedPodcast>
    suspend fun unsubscribePodcast(config: MionServerConfig, podcastRemoteId: Long): Result<Unit>
    suspend fun fetchStatsOverview(config: MionServerConfig): Result<MionStatsOverview>
}

data class MionLibrarySyncReport(
    val mappedPodcasts: Int,
    val mappedEpisodes: Int,
    val uploadedProgress: Int,
    val importedBookmarks: Int,
    val syncedQueueItems: Int = 0,
    val syncedPlaylists: Int = 0,
    val appliedRemoteProgress: Int = 0,
    val uploadedListeningEvents: Int = 0,
    val importedListeningEvents: Int = 0,
    val listeningCursor: Long = 0L,
    val queueRemoteIds: List<Long> = emptyList(),
    val addedSubscriptions: Int = 0,
    val uploadedSubscriptions: Int = 0,
    val removedLocalSubscriptions: Int = 0,
    val removedRemoteSubscriptions: Int = 0,
    val activeRemoteSubscriptions: Int = 0,
    val subscriptionBaseline: Set<String> = emptySet(),
    val appliedRemoteBookmarks: Int = 0,
    val deletedLocalBookmarks: Int = 0,
    val deletedRemoteBookmarks: Int = 0,
    val bookmarkBaseline: Set<String> = emptySet(),
)

class MionLibrarySyncService(
    private val repository: LibraryRepository,
    private val client: MionClient,
) {
    suspend fun sync(
        config: MionServerConfig,
        lastSyncAtMs: Long,
        listeningCursor: Long = 0L,
        queueRemoteIds: List<Long> = emptyList(),
        knownSubscriptions: Set<String> = emptySet(),
        knownBookmarkKeys: Set<String> = emptySet(),
        deviceId: String = "mionmobile",
    ): Result<MionLibrarySyncReport> = runCatching {
        require(config.isValid) { "Invalid Mion configuration" }
        val subscriptionResult = syncSubscriptions(config, knownSubscriptions)
        val remoteIdByFeed = subscriptionResult.remoteIdByFeed
        var mappedPodcasts = 0
        val localPodcasts = repository.podcasts.value
        for (podcast in localPodcasts) {
            val remoteId = remoteIdByFeed[podcast.feedUrl] ?: continue
            repository.setPodcastRemoteId(podcast.feedUrl, remoteId)
            mappedPodcasts++
        }

        var mappedEpisodes = 0
        for (podcast in localPodcasts) {
            val remotePodcastId = remoteIdByFeed[podcast.feedUrl] ?: continue
            var offset = 0
            while (true) {
                val page = client.fetchEpisodes(config, remotePodcastId, limit = EPISODE_PAGE_SIZE, offset = offset)
                    .getOrThrow()
                for (episode in page) {
                    repository.setEpisodeRemoteId(podcast.feedUrl, episode.guid, episode.id)
                    mappedEpisodes++
                }
                if (page.size < EPISODE_PAGE_SIZE) break
                offset += page.size
            }
        }

        val localStates = repository.syncStatesSince(lastSyncAtMs)
        val localStateById = localStates.associateBy { it.episodeId }

        val progressSnapshot = client.fetchProgress(config).getOrThrow()
        val skewMs = if (progressSnapshot.serverTimeMs > 0L) {
            progressSnapshot.serverTimeMs - currentTimeMillis()
        } else {
            0L
        }
        var appliedRemoteProgress = 0
        val overwrittenLocal = mutableSetOf<Long>()
        for (remote in progressSnapshot.items) {
            val localEpisodeId = repository.findEpisodeIdByRemoteId(remote.episodeId) ?: continue
            val localProgress = repository.progress(localEpisodeId)
            val observedLocalMs = remote.observedAtSeconds?.let { it * 1000L + skewMs } ?: 0L
            val remoteHasState = remote.positionSeconds > 0L || remote.completed
            if (localProgress == null) {
                if (!remoteHasState) continue
                val applied = repository.applyRemoteProgress(
                    episodeId = localEpisodeId,
                    positionMs = remote.positionSeconds * 1000L,
                    durationMs = remote.durationSeconds * 1000L,
                    completed = remote.completed,
                    observedAtMs = observedLocalMs.coerceAtLeast(1L),
                )
                if (applied) appliedRemoteProgress++
                continue
            }
            if (observedLocalMs > localProgress.updatedAt) {
                val applied = repository.applyRemoteProgress(
                    episodeId = localEpisodeId,
                    positionMs = remote.positionSeconds * 1000L,
                    durationMs = remote.durationSeconds * 1000L,
                    completed = remote.completed,
                    observedAtMs = observedLocalMs,
                )
                if (applied) {
                    appliedRemoteProgress++
                    if (localStateById.containsKey(localEpisodeId)) overwrittenLocal += localEpisodeId
                }
            }
        }

        val updates = mutableListOf<MionProgressUpdate>()
        for (state in localStates) {
            if (state.episodeId in overwrittenLocal) continue
            val remoteEpisodeId = repository.episodeRemoteId(state.episodeId) ?: continue
            val durationMs = state.durationMs.takeIf { it > 0L } ?: (state.episodeDurationSeconds * 1000L)
            updates += MionProgressUpdate(
                episodeId = remoteEpisodeId,
                positionSeconds = (state.positionMs / 1000L).coerceAtLeast(0L),
                atSeconds = state.updatedAt / 1000L,
                listenedSeconds = 0L,
                durationSeconds = (durationMs / 1000L).coerceAtLeast(0L),
                finished = state.completed,
            )
        }
        if (updates.isNotEmpty()) {
            client.uploadProgress(config, updates).getOrThrow()
        }

        val uploadedListeningEvents = uploadListeningEvents(config, deviceId)
        val (importedListeningEvents, newListeningCursor) = pullListeningEvents(config, listeningCursor, deviceId)

        val bookmarkResult = syncBookmarks(config, knownBookmarkKeys)

        val queueResult = syncQueue(config, queueRemoteIds)
        val syncedPlaylists = syncPlaylists(config)

        MionLibrarySyncReport(
            mappedPodcasts = mappedPodcasts,
            mappedEpisodes = mappedEpisodes,
            uploadedProgress = updates.size,
            importedBookmarks = bookmarkResult.imported,
            syncedQueueItems = queueResult.syncedItems,
            syncedPlaylists = syncedPlaylists,
            appliedRemoteProgress = appliedRemoteProgress,
            uploadedListeningEvents = uploadedListeningEvents,
            importedListeningEvents = importedListeningEvents,
            listeningCursor = newListeningCursor,
            queueRemoteIds = queueResult.remoteIds,
            addedSubscriptions = subscriptionResult.addedLocal,
            uploadedSubscriptions = subscriptionResult.uploaded,
            removedLocalSubscriptions = subscriptionResult.removedLocal,
            removedRemoteSubscriptions = subscriptionResult.removedRemote,
            activeRemoteSubscriptions = subscriptionResult.activeRemoteCount,
            subscriptionBaseline = subscriptionResult.baseline,
            appliedRemoteBookmarks = bookmarkResult.appliedRemote,
            deletedLocalBookmarks = bookmarkResult.deletedLocal,
            deletedRemoteBookmarks = bookmarkResult.deletedRemote,
            bookmarkBaseline = bookmarkResult.baseline,
        )
    }

    private suspend fun syncSubscriptions(
        config: MionServerConfig,
        knownSubscriptions: Set<String>,
    ): SubscriptionSyncResult {
        val remoteAll = client.fetchSubscriptions(config).getOrThrow()
            .filter { !it.isLocal && isHttpFeedUrl(it.rssUrl) }
        val remoteIdByFeed = remoteAll.associate { it.rssUrl to it.id }.toMutableMap()
        val remoteActive = remoteAll.filter { it.subscribed }
        val remoteActiveByUrl = remoteActive.associateBy { it.rssUrl }
        val remoteUrls = remoteActiveByUrl.keys

        val localPodcasts = repository.podcasts.value.filter { isHttpFeedUrl(it.feedUrl) }
        val localByUrl = localPodcasts.associateBy { it.feedUrl }
        val localUrls = localByUrl.keys
        val baseline = knownSubscriptions.filter(::isHttpFeedUrl).toSet()

        val localAdded: Set<String>
        val localRemoved: Set<String>
        val remoteAdded: Set<String>
        val remoteRemoved: Set<String>
        if (baseline.isEmpty()) {
            localAdded = localUrls - remoteUrls
            localRemoved = emptySet()
            remoteAdded = remoteUrls - localUrls
            remoteRemoved = emptySet()
        } else {
            localAdded = localUrls - baseline
            localRemoved = baseline - localUrls
            remoteAdded = remoteUrls - baseline
            remoteRemoved = baseline - remoteUrls
        }

        val nextBaseline = baseline.toMutableSet()
        // Ensure already-synced items stay in baseline.
        nextBaseline.addAll(localUrls.intersect(remoteUrls))

        var addedLocal = 0
        var removedLocal = 0
        var uploaded = 0
        var removedRemote = 0

        for (url in remoteAdded) {
            val remote = remoteActiveByUrl[url] ?: continue
            val existing = localByUrl[url]
            if (existing == null) {
                repository.addPodcast(url).onSuccess { created ->
                    addedLocal++
                    nextBaseline.add(url)
                    if (remote.isFavorited) {
                        repository.setPodcastFavorited(created.id, true)
                    }
                }
            } else {
                nextBaseline.add(url)
                if (remote.isFavorited && !existing.isFavorited) {
                    repository.setPodcastFavorited(existing.id, true)
                }
            }
        }

        for (url in localUrls.intersect(remoteUrls)) {
            val remote = remoteActiveByUrl[url] ?: continue
            val local = localByUrl[url] ?: continue
            if (remote.isFavorited && !local.isFavorited) {
                repository.setPodcastFavorited(local.id, true)
            }
        }

        for (url in remoteRemoved) {
            if (url in localAdded) continue
            val local = localByUrl[url]
            if (local != null) {
                repository.removePodcast(local.id)
                removedLocal++
            }
            nextBaseline.remove(url)
        }

        for (url in localAdded) {
            if (url in remoteUrls) {
                nextBaseline.add(url)
                continue
            }
            client.addPodcast(config, url).onSuccess { added ->
                uploaded++
                if (added.id > 0L) remoteIdByFeed[url] = added.id
                nextBaseline.add(url)
            }
        }

        for (url in localRemoved) {
            if (url in remoteAdded) continue
            val remote = remoteActiveByUrl[url]
            if (remote != null) {
                client.unsubscribePodcast(config, remote.id).onSuccess {
                    removedRemote++
                    nextBaseline.remove(url)
                }
            } else {
                nextBaseline.remove(url)
            }
        }

        return SubscriptionSyncResult(
            remoteIdByFeed = remoteIdByFeed,
            addedLocal = addedLocal,
            uploaded = uploaded,
            removedLocal = removedLocal,
            removedRemote = removedRemote,
            activeRemoteCount = remoteUrls.size + uploaded - removedRemote,
            baseline = nextBaseline,
        )
    }

    private suspend fun syncBookmarks(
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

        val baseline = knownBookmarkKeys
        val localAdded: Set<String>
        val localRemoved: Set<String>
        val remoteAdded: Set<String>
        val remoteRemoved: Set<String>
        if (baseline.isEmpty()) {
            localAdded = localByKey.keys - remoteByKey.keys
            localRemoved = emptySet()
            remoteAdded = remoteByKey.keys - localByKey.keys
            remoteRemoved = emptySet()
        } else {
            localAdded = localByKey.keys - baseline
            localRemoved = baseline - localByKey.keys
            remoteAdded = remoteByKey.keys - baseline
            remoteRemoved = baseline - remoteByKey.keys
        }

        val nextBaseline = baseline.toMutableSet()
        nextBaseline.addAll(localByKey.keys.intersect(remoteByKey.keys))

        var appliedRemote = 0
        var deletedLocal = 0
        var deletedRemote = 0
        val toImport = mutableListOf<MionBookmarkImport>()

        for (key in remoteAdded) {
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
            )
            appliedRemote++
            nextBaseline.add(key)
        }

        for (key in remoteRemoved) {
            if (key in localAdded) continue
            val local = localByKey[key]
            if (local != null && local.id > 0L) {
                repository.deleteBookmark(local.id)
                deletedLocal++
            }
            nextBaseline.remove(key)
        }

        val localAddedKeysToUpload = mutableListOf<String>()
        for (key in localAdded) {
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

        for (key in localRemoved) {
            if (key in remoteAdded) continue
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

    private fun isHttpFeedUrl(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")

    private fun bookmarkSyncKey(remoteEpisodeId: Long, positionSeconds: Long): String =
        "$remoteEpisodeId:$positionSeconds"

    private suspend fun uploadListeningEvents(config: MionServerConfig, deviceId: String): Int {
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

    private suspend fun pullListeningEvents(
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

    private suspend fun syncQueue(
        config: MionServerConfig,
        baselineRemoteIds: List<Long>,
    ): QueueSyncResult {
        val remoteRawIds = client.fetchQueueEpisodeIds(config).getOrThrow().distinct()
        val remoteMappedIds = remoteRawIds.filter { repository.findEpisodeIdByRemoteId(it) != null }
        val localQueue = repository.queue()
        val localRemoteIds = localQueue.mapNotNull { repository.episodeRemoteId(it.episode.id) }.distinct()
        val baseline = baselineRemoteIds.distinct()
        val localChanged = localRemoteIds != baseline

        val targetRemoteIds: List<Long>
        if (localChanged) {
            val baselineSet = baseline.toSet()
            val localSet = localRemoteIds.toSet()
            val remoteSet = remoteMappedIds.toSet()
            val remoteRemoved = baselineSet - remoteSet
            val remoteAdded = remoteMappedIds.filter { it !in baselineSet && it !in localSet }
            val filteredLocal = localRemoteIds.filter { it !in remoteRemoved }
            targetRemoteIds = (filteredLocal + remoteAdded.filter { it !in filteredLocal }).distinct()
        } else {
            targetRemoteIds = remoteMappedIds
        }

        val unmappedLocalIds = localQueue.filter { repository.episodeRemoteId(it.episode.id) == null }
            .map { it.episode.id }
        val desiredLocalIds = targetRemoteIds.mapNotNull { repository.findEpisodeIdByRemoteId(it) }
        val fullLocalOrder = desiredLocalIds + unmappedLocalIds
        if (localQueue.map { it.episode.id } != fullLocalOrder) {
            repository.reorderQueue(fullLocalOrder)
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

    private suspend fun syncPlaylists(config: MionServerConfig): Int {
        val remotePlaylists = client.fetchPlaylists(config).getOrThrow()
        val remoteByName = remotePlaylists.associate { it.name.trim() to it.id }.toMutableMap()
        val localNames = repository.playlists().map { it.name }.toSet()
        for (remote in remotePlaylists) {
            if (remote.name in localNames) continue
            val created = repository.createPlaylist(remote.name)
            val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remote.id).getOrThrow()
            for (remoteId in remoteItemIds) {
                val localId = repository.findEpisodeIdByRemoteId(remoteId) ?: continue
                repository.addToPlaylist(created.id, localId)
            }
        }
        var synced = 0
        for (playlist in repository.playlists()) {
            val remoteId = remoteByName[playlist.name]
                ?: client.createPlaylist(config, playlist.name).getOrThrow().also { remoteByName[playlist.name] = it }
            val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remoteId).getOrThrow()
            val localRemoteIds = repository.playlistEpisodes(playlist.id)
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
            synced++
        }
        return synced
    }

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

    private data class SubscriptionSyncResult(
        val remoteIdByFeed: Map<String, Long>,
        val addedLocal: Int,
        val uploaded: Int,
        val removedLocal: Int,
        val removedRemote: Int,
        val activeRemoteCount: Int,
        val baseline: Set<String>,
    )

    private data class BookmarkSyncResult(
        val imported: Int,
        val appliedRemote: Int,
        val deletedLocal: Int,
        val deletedRemote: Int,
        val baseline: Set<String>,
    )

    private data class QueueSyncResult(
        val syncedItems: Int,
        val remoteIds: List<Long>,
    )

    companion object {
        private const val EPISODE_PAGE_SIZE = 100
        private const val SESSION_GAP_MS = 30 * 60 * 1000L
        private const val PENDING_EVENT_PAGE_SIZE = 2000
        private const val LISTENING_BATCH_SIZE = 200
        private const val LISTENING_PULL_PAGE_SIZE = 500
        private const val MAX_LISTENING_ROUNDS = 50
        private const val MAX_LISTENING_PULL_PAGES = 20
    }
}
