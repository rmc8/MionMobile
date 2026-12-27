package com.rmc8.mionmobile.shared

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LibraryRepository(
    private val store: LibraryStore,
    private val fetcher: RssFetcher,
    private val now: () -> Long = ::currentTimeMillis,
    private val onOutboxChanged: () -> Unit = {},
) {
    private val _podcasts = MutableStateFlow<List<Podcast>>(emptyList())
    val podcasts: StateFlow<List<Podcast>> = _podcasts.asStateFlow()

    suspend fun load() {
        _podcasts.value = store.listPodcasts()
    }

    suspend fun addPodcast(feedUrl: String): Result<Podcast> = runCatching {
        val trimmed = feedUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw MionException(MionErrorCode.INVALID_FEED_URL)
        }
        val feed = fetcher.fetch(trimmed)
        val podcast = store.upsertPodcast(trimmed, feed)
        _podcasts.value = store.listPodcasts()
        podcast
    }

    suspend fun refreshAllPodcasts(): Int {
        var updated = 0
        for (podcast in _podcasts.value.toList()) {
            if (addPodcast(podcast.feedUrl).isSuccess) updated++
        }
        return updated
    }

    suspend fun saveFetchedPodcast(feedUrl: String, feed: ParsedFeed): Result<Podcast> = runCatching {
        val trimmed = feedUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw MionException(MionErrorCode.INVALID_FEED_URL)
        }
        val podcast = store.upsertPodcast(trimmed, feed)
        _podcasts.value = store.listPodcasts()
        podcast
    }

    suspend fun episodes(podcastId: Long): List<Episode> = store.listEpisodes(podcastId)

    suspend fun removePodcast(podcastId: Long, recordOutbox: Boolean = true) {
        if (recordOutbox) {
            val podcast = _podcasts.value.firstOrNull { it.id == podcastId }
            val remoteId = podcast?.feedUrl?.let { store.getPodcastRemoteId(it) }
            if (podcast != null && remoteId != null) {
                recordOutbox(
                    MionOutboxOperation(
                        type = MionOutboxType.UNSUBSCRIBE_PODCAST,
                        createdAt = now(),
                        remotePodcastId = remoteId,
                        feedUrl = podcast.feedUrl,
                    ),
                )
            }
        }
        store.deletePodcast(podcastId)
        _podcasts.value = store.listPodcasts()
    }

    suspend fun previewFeed(feedUrl: String): Result<ParsedFeed> = runCatching {
        val trimmed = feedUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw MionException(MionErrorCode.INVALID_FEED_URL)
        }
        fetcher.fetch(trimmed)
    }

    suspend fun recentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean = false,
        favoritesOnly: Boolean = false,
        query: String? = null,
    ): List<RecentEpisode> = store.listRecentEpisodes(
        limit = limit.coerceAtLeast(0),
        offset = offset.coerceAtLeast(0),
        unplayedOnly = unplayedOnly,
        favoritesOnly = favoritesOnly,
        query = query,
    )

    suspend fun searchEpisodes(query: String, limit: Int = 100): List<RecentEpisode> =
        store.listRecentEpisodes(limit = limit.coerceAtLeast(0), offset = 0, query = query)

    suspend fun libraryStats(): LibraryStats = LibraryStats(
        podcastCount = store.listPodcasts().size,
        episodeCount = store.countEpisodes(),
    )

    suspend fun progress(episodeId: Long): PlaybackProgress? = store.getProgress(episodeId)

    suspend fun saveProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        autoCompleteRemainingMs: Long = 15_000L,
    ) {
        store.saveProgress(
            PlaybackProgress(
                episodeId = episodeId,
                positionMs = positionMs.coerceAtLeast(0),
                durationMs = durationMs.coerceAtLeast(0),
                updatedAt = now(),
            ),
            autoCompleteThresholdMs = autoCompleteRemainingMs.coerceAtLeast(0L),
        )
    }

    suspend fun syncStatesSince(sinceMs: Long): List<EpisodeSyncState> =
        store.listEpisodeSyncStates(sinceMs.coerceAtLeast(0L))

    suspend fun syncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState> =
        if (episodeIds.isEmpty()) emptyList() else store.listEpisodeSyncStatesByIds(episodeIds.distinct())

    suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long? =
        store.findEpisodeByUrls(podcastFeedUrl, episodeAudioUrl)

    suspend fun applyRemoteProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        observedAtMs: Long,
    ): Boolean = store.applyRemoteProgress(
        episodeId = episodeId,
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L),
        completed = completed,
        observedAtMs = observedAtMs,
    )

    suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) {
        store.setPodcastRemoteId(feedUrl, remoteId)
    }

    suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) {
        store.setEpisodeRemoteId(podcastFeedUrl, episodeGuid, remoteId)
    }

    suspend fun episodeRemoteId(episodeId: Long): Long? = store.getEpisodeRemoteId(episodeId)

    suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? = store.findEpisodeIdByRemoteId(remoteId)

    suspend fun bookmarkSyncStates(): List<BookmarkSyncState> = store.listBookmarkSyncStates()

    suspend fun queue(): List<QueueItemView> = store.listQueue()

    suspend fun enqueue(episodeId: Long, playNext: Boolean = false) {
        val createdAt = now()
        val remoteId = store.getEpisodeRemoteId(episodeId)
        if (remoteId != null) {
            recordOutbox(
                MionOutboxOperation(
                    type = MionOutboxType.QUEUE_ADD,
                    createdAt = createdAt,
                    remoteEpisodeId = remoteId,
                    playNext = playNext,
                ),
            )
        }
        store.enqueue(episodeId = episodeId, playNext = playNext, addedAt = createdAt)
    }

    suspend fun removeFromQueue(episodeId: Long) {
        val remoteId = store.getEpisodeRemoteId(episodeId)
        if (remoteId != null) {
            recordOutbox(
                MionOutboxOperation(
                    type = MionOutboxType.QUEUE_REMOVE,
                    createdAt = now(),
                    remoteEpisodeId = remoteId,
                ),
            )
        }
        store.removeFromQueue(episodeId)
    }

    suspend fun reorderQueue(episodeIds: List<Long>, recordOutbox: Boolean = true) {
        if (recordOutbox && episodeIds.isNotEmpty()) {
            val remoteIds = episodeIds.mapNotNull { store.getEpisodeRemoteId(it) }.distinct()
            if (remoteIds.isNotEmpty()) {
                recordOutbox(
                    MionOutboxOperation(
                        type = MionOutboxType.QUEUE_REORDER,
                        createdAt = now(),
                        remoteEpisodeIds = remoteIds,
                    ),
                )
            }
        }
        store.reorderQueue(episodeIds)
    }

    suspend fun clearQueue(recordOutbox: Boolean = true) {
        if (recordOutbox) {
            recordOutbox(
                MionOutboxOperation(
                    type = MionOutboxType.QUEUE_CLEAR,
                    createdAt = now(),
                ),
            )
        }
        store.clearQueue()
    }

    suspend fun episodeViews(podcastId: Long): List<EpisodeView> = store.listEpisodeViews(podcastId)

    suspend fun episodeView(episodeId: Long): EpisodeView? = store.getEpisodeView(episodeId)

    suspend fun setEpisodeCompleted(episodeId: Long, completed: Boolean, durationMs: Long) {
        val updatedAt = now()
        val remoteId = store.getEpisodeRemoteId(episodeId)
        if (remoteId != null) {
            recordOutbox(
                MionOutboxOperation(
                    type = MionOutboxType.EPISODE_COMPLETED,
                    createdAt = updatedAt,
                    remoteEpisodeId = remoteId,
                    completed = completed,
                    durationSeconds = durationMs.coerceAtLeast(0L) / 1000L,
                ),
            )
        }
        store.setEpisodeCompleted(
            episodeId = episodeId,
            completed = completed,
            durationMs = durationMs.coerceAtLeast(0L),
            updatedAt = updatedAt,
        )
    }

    suspend fun history(limit: Int = 100): List<EpisodeView> = store.listHistory(limit.coerceAtLeast(1))

    suspend fun bookmarks(episodeId: Long): List<Bookmark> = store.listBookmarks(episodeId)

    suspend fun addBookmark(episodeId: Long, positionSeconds: Long, note: String?): Bookmark {
        val createdAt = now()
        val bookmark = store.addBookmark(
            episodeId = episodeId,
            positionSeconds = positionSeconds.coerceAtLeast(0L),
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = createdAt,
        )
        recordBookmarkAddOutbox(episodeId, bookmark, createdAt)
        return bookmark
    }

    suspend fun addBookmarkAt(
        episodeId: Long,
        positionSeconds: Long,
        note: String?,
        createdAt: Long,
        recordOutbox: Boolean = true,
    ): Bookmark {
        val normalizedNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val createdAtMs = createdAt.coerceAtLeast(1L)
        val bookmark = store.addBookmark(
            episodeId = episodeId,
            positionSeconds = positionSeconds.coerceAtLeast(0L),
            note = normalizedNote,
            createdAt = createdAtMs,
        )
        if (recordOutbox) recordBookmarkAddOutbox(episodeId, bookmark, createdAtMs)
        return bookmark
    }

    private suspend fun recordBookmarkAddOutbox(episodeId: Long, bookmark: Bookmark, createdAt: Long) {
        val remoteId = store.getEpisodeRemoteId(episodeId) ?: return
        val episode = store.getEpisodeView(episodeId)?.episode ?: return
        recordOutbox(
            MionOutboxOperation(
                type = MionOutboxType.BOOKMARK_ADD,
                createdAt = createdAt,
                remoteEpisodeId = remoteId,
                episodeGuid = episode.guid,
                positionSeconds = bookmark.positionSeconds,
                note = bookmark.note,
            ),
        )
    }

    suspend fun updateBookmarkNote(bookmarkId: Long, note: String?) {
        store.updateBookmarkNote(bookmarkId, note?.trim()?.takeIf { it.isNotEmpty() })
    }

    suspend fun deleteBookmark(bookmarkId: Long, recordOutbox: Boolean = true) {
        if (recordOutbox) {
            val bookmark = store.getBookmark(bookmarkId)
            val remoteId = bookmark?.let { store.getEpisodeRemoteId(it.episodeId) }
            if (bookmark != null && remoteId != null) {
                val episode = store.getEpisodeView(bookmark.episodeId)?.episode
                recordOutbox(
                    MionOutboxOperation(
                        type = MionOutboxType.BOOKMARK_DELETE,
                        createdAt = now(),
                        remoteEpisodeId = remoteId,
                        episodeGuid = episode?.guid,
                        positionSeconds = bookmark.positionSeconds,
                        note = bookmark.note,
                    ),
                )
            }
        }
        store.deleteBookmark(bookmarkId)
    }

    suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long) {
        if (listenedSeconds <= 0L) return
        store.recordListening(
            episodeId = episodeId,
            podcastId = podcastId,
            listenedSeconds = listenedSeconds.coerceAtMost(3600L),
            occurredAt = now(),
        )
    }

    suspend fun pendingListeningEvents(limit: Int): List<PendingListeningEvent> =
        store.listPendingListeningEvents(limit.coerceAtLeast(1))

    suspend fun markListeningEventsSynced(ids: List<Long>) {
        if (ids.isNotEmpty()) store.markListeningEventsSynced(ids)
    }

    suspend fun insertRemoteListeningEvent(
        remoteId: Long,
        episodeId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ): Boolean {
        if (listenedSeconds <= 0L) return false
        return store.insertRemoteListeningEvent(
            remoteId = remoteId,
            episodeId = episodeId,
            listenedSeconds = listenedSeconds.coerceAtMost(3600L),
            occurredAt = occurredAt.coerceAtLeast(1L),
        )
    }

    suspend fun listeningStats(days: Int = 84): ListeningStatsSummary =
        store.getListeningStats(days = days.coerceAtLeast(7), nowMs = now())

    suspend fun downloads(): List<DownloadRecord> = store.listDownloads()

    suspend fun download(episodeId: Long): DownloadRecord? = store.getDownload(episodeId)

    suspend fun saveDownload(episodeId: Long, localPath: String, sizeBytes: Long) {
        store.saveDownload(
            DownloadRecord(
                episodeId = episodeId,
                localPath = localPath,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                downloadedAt = now(),
            ),
        )
    }

    suspend fun deleteDownload(episodeId: Long) {
        store.deleteDownload(episodeId)
    }

    suspend fun allBookmarks(): List<BookmarkView> = store.listAllBookmarks()

    suspend fun playlists(): List<Playlist> = store.listPlaylists()

    suspend fun createPlaylist(name: String): Playlist =
        store.createPlaylist(name.trim(), now())

    suspend fun deletePlaylist(playlistId: Long) {
        store.deletePlaylist(playlistId)
    }

    suspend fun setPlaylistRemoteId(playlistId: Long, remoteId: Long?) {
        store.setPlaylistRemoteId(playlistId, remoteId)
    }

    suspend fun clearPlaylistRemoteIds() {
        for (playlist in store.listPlaylists()) {
            if (playlist.remoteId != null) {
                store.setPlaylistRemoteId(playlist.id, null)
            }
        }
    }

    suspend fun addToPlaylist(playlistId: Long, episodeId: Long) {
        store.addToPlaylist(playlistId, episodeId, now())
    }

    suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
        store.removeFromPlaylist(playlistId, episodeId)
    }

    suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>) {
        store.reorderPlaylistItems(playlistId, episodeIds)
    }

    suspend fun playlistEpisodes(playlistId: Long): List<EpisodeView> =
        store.listPlaylistEpisodes(playlistId)

    suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) {
        store.setPodcastFavorited(podcastId, favorited)
        _podcasts.value = store.listPodcasts()
    }

    suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) {
        store.setEpisodeFavorited(episodeId, favorited)
    }

    suspend fun favoriteEpisodes(limit: Int = 10_000): List<EpisodeView> =
        store.listFavoriteEpisodes(limit.coerceAtLeast(1))

    suspend fun podcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? =
        store.getPodcastPlaybackSettings(podcastId)

    suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) {
        store.savePodcastPlaybackSettings(settings)
    }

    suspend fun restoreDatabase(bytes: ByteArray): Boolean {
        val ok = store.restoreDatabase(bytes)
        if (ok) {
            _podcasts.value = store.listPodcasts()
        }
        return ok
    }

    suspend fun yearReview(year: Int): YearReviewSummary =
        store.getYearReview(
            year = year,
            startMs = GpodderTimestamps.yearStartMs(year),
            endMs = GpodderTimestamps.yearStartMs(year + 1),
        )

    suspend fun podcastTags(podcastId: Long): List<String> = store.listPodcastTags(podcastId)

    suspend fun setPodcastTags(podcastId: Long, tags: List<String>) {
        store.setPodcastTags(podcastId, tags)
    }

    suspend fun folders(): List<PodcastFolder> = store.listFolders()

    suspend fun podcastFolder(podcastId: Long): PodcastFolder? = store.getPodcastFolder(podcastId)

    suspend fun savePodcastFolder(podcastId: Long, folderName: String) {
        val name = folderName.trim()
        if (name.isEmpty()) {
            store.setPodcastFolder(podcastId, null)
            return
        }
        val folder = store.findOrCreateFolder(name)
        if (folder.id > 0L) {
            store.setPodcastFolder(podcastId, folder.id)
        }
    }

    suspend fun importLocalAudio(
        podcastTitle: String,
        title: String,
        uri: String,
        durationSeconds: Long,
        publishedAt: Long,
    ): Episode {
        val podcast = store.ensureLocalPodcast("local://audio", podcastTitle)
        _podcasts.value = store.listPodcasts()
        return store.upsertLocalEpisode(
            podcastId = podcast.id,
            guid = uri,
            title = title,
            audioUrl = uri,
            durationSeconds = durationSeconds,
            publishedAt = publishedAt,
        )
    }

    suspend fun outboxOperations(limit: Int = 100): List<MionOutboxOperation> =
        store.listOutbox(limit.coerceAtLeast(1))

    suspend fun deleteOutboxOperation(id: Long) {
        store.deleteOutbox(id)
    }

    suspend fun markOutboxOperationFailed(id: Long, error: String) {
        store.markOutboxFailed(id, error)
    }

    suspend fun podcastRemoteId(feedUrl: String): Long? = store.getPodcastRemoteId(feedUrl)

    private suspend fun recordOutbox(operation: MionOutboxOperation) {
        store.enqueueOutbox(operation)
        onOutboxChanged()
    }
}
