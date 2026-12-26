package com.rmc8.mionmobile.shared

internal data class SyncSetDiff<T>(
    val localAdded: Set<T>,
    val localRemoved: Set<T>,
    val remoteAdded: Set<T>,
    val remoteRemoved: Set<T>,
)

internal fun <T> computeSyncDiff(
    localKeys: Set<T>,
    remoteKeys: Set<T>,
    baseline: Set<T>,
): SyncSetDiff<T> = if (baseline.isEmpty()) {
    SyncSetDiff(
        localAdded = localKeys - remoteKeys,
        localRemoved = emptySet(),
        remoteAdded = remoteKeys - localKeys,
        remoteRemoved = emptySet(),
    )
} else {
    SyncSetDiff(
        localAdded = localKeys - baseline,
        localRemoved = baseline - localKeys,
        remoteAdded = remoteKeys - baseline,
        remoteRemoved = baseline - remoteKeys,
    )
}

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
        knownPlaylistRemoteIds: Set<Long> = emptySet(),
        deviceId: String = "mionmobile",
    ): Result<MionLibrarySyncReport> = runCatching {
        require(config.isValid) { "Invalid Mion configuration" }
        val outboxResult = replayMionOutbox(repository, client, config)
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
                atMs = state.updatedAt,
                listenedSeconds = 0L,
                durationSeconds = (durationMs / 1000L).coerceAtLeast(0L),
                finished = state.completed,
                updateId = "mionmobile-$remoteEpisodeId-${state.updatedAt}",
            )
        }
        if (updates.isNotEmpty()) {
            client.uploadProgress(config, updates).getOrThrow()
        }

        val uploadedListeningEvents = uploadMionListeningEvents(repository, client, config, deviceId)
        val (importedListeningEvents, newListeningCursor) =
            pullMionListeningEvents(repository, client, config, listeningCursor, deviceId)

        val bookmarkResult = syncMionBookmarks(repository, client, config, knownBookmarkKeys)

        val queueResult = syncMionQueue(repository, client, config, queueRemoteIds)
        val playlistResult = syncMionPlaylists(repository, client, config, knownPlaylistRemoteIds)

        MionLibrarySyncReport(
            mappedPodcasts = mappedPodcasts,
            mappedEpisodes = mappedEpisodes,
            uploadedProgress = updates.size,
            importedBookmarks = bookmarkResult.imported + outboxResult.addedBookmarks,
            syncedQueueItems = queueResult.syncedItems,
            syncedPlaylists = playlistResult.synced,
            deletedLocalPlaylists = playlistResult.deletedLocal,
            deletedRemotePlaylists = playlistResult.deletedRemote,
            playlistRemoteIds = playlistResult.remoteIds,
            appliedRemoteProgress = appliedRemoteProgress,
            uploadedListeningEvents = uploadedListeningEvents,
            importedListeningEvents = importedListeningEvents,
            listeningCursor = newListeningCursor,
            queueRemoteIds = queueResult.remoteIds,
            addedSubscriptions = subscriptionResult.addedLocal,
            uploadedSubscriptions = subscriptionResult.uploaded,
            removedLocalSubscriptions = subscriptionResult.removedLocal,
            removedRemoteSubscriptions = subscriptionResult.removedRemote + outboxResult.unsubscribedPodcasts,
            activeRemoteSubscriptions = subscriptionResult.activeRemoteCount,
            subscriptionBaseline = subscriptionResult.baseline,
            appliedRemoteBookmarks = bookmarkResult.appliedRemote,
            deletedLocalBookmarks = bookmarkResult.deletedLocal,
            deletedRemoteBookmarks = bookmarkResult.deletedRemote + outboxResult.deletedBookmarks,
            bookmarkBaseline = bookmarkResult.baseline,
            replayedOutboxOperations = outboxResult.replayed,
            pendingOutboxOperations = outboxResult.remaining,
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
        val diff = computeSyncDiff(localUrls, remoteUrls, baseline)

        val nextBaseline = baseline.toMutableSet()
        // Ensure already-synced items stay in baseline.
        nextBaseline.addAll(localUrls.intersect(remoteUrls))

        var addedLocal = 0
        var removedLocal = 0
        var uploaded = 0
        var removedRemote = 0

        for (url in diff.remoteAdded) {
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

        for (url in diff.remoteRemoved) {
            if (url in diff.localAdded) continue
            val local = localByUrl[url]
            if (local != null) {
                repository.removePodcast(local.id, recordOutbox = false)
                removedLocal++
            }
            nextBaseline.remove(url)
        }

        for (url in diff.localAdded) {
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

        for (url in diff.localRemoved) {
            if (url in diff.remoteAdded) continue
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

    private fun isHttpFeedUrl(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://")

    private data class SubscriptionSyncResult(
        val remoteIdByFeed: Map<String, Long>,
        val addedLocal: Int,
        val uploaded: Int,
        val removedLocal: Int,
        val removedRemote: Int,
        val activeRemoteCount: Int,
        val baseline: Set<String>,
    )

    companion object {
        private const val EPISODE_PAGE_SIZE = 100
    }
}
