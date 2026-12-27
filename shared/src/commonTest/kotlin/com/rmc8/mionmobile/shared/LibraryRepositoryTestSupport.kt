package com.rmc8.mionmobile.shared

internal class FakeStore : LibraryStore {
    data class ListeningRow(
        val id: Long,
        val episodeId: Long,
        val podcastId: Long,
        val listenedSeconds: Long,
        val occurredAt: Long,
        val synced: Boolean,
        val remoteId: Long?,
    )

    val podcasts = mutableListOf<Podcast>()
    val episodes = mutableListOf<Episode>()
    val progress = mutableMapOf<Long, PlaybackProgress>()
    val queueIds = mutableListOf<Long>()
    val completedIds = mutableSetOf<Long>()
    val favPodcastIds = mutableSetOf<Long>()
    val favEpisodeIds = mutableSetOf<Long>()
    val bookmarks = mutableListOf<Bookmark>()
    val listeningEvents = mutableListOf<ListeningRow>()
    private var nextListeningId = 1L
    val downloads = mutableMapOf<Long, DownloadRecord>()
    val playlists = mutableListOf<Playlist>()
    val playlistItems = mutableMapOf<Long, MutableList<Long>>()
    private var nextPlaylistId = 1L
    private var nextBookmarkId = 1L
    private var nextPodcastId = 1L
    private var nextEpisodeId = 1L

    override suspend fun listPodcasts() = podcasts.toList()

    override suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast {
        val existing = podcasts.firstOrNull { it.feedUrl == feedUrl }
        val podcast = Podcast(
            id = existing?.id ?: nextPodcastId++,
            title = feed.title.ifBlank { feedUrl },
            author = feed.author,
            feedUrl = feedUrl,
            imageUrl = feed.imageUrl,
            description = feed.description,
        )
        podcasts.removeAll { it.id == podcast.id }
        podcasts += podcast
        for (parsed in feed.episodes) {
            if (episodes.none { it.podcastId == podcast.id && it.guid == parsed.guid }) {
                episodes += Episode(
                    id = nextEpisodeId++,
                    podcastId = podcast.id,
                    guid = parsed.guid,
                    title = parsed.title,
                    audioUrl = parsed.audioUrl,
                    durationSeconds = parsed.durationSeconds,
                    publishedAt = parsed.publishedAt,
                    description = parsed.description,
                )
            }
        }
        return podcast
    }

    override suspend fun deletePodcast(podcastId: Long) {
        val removedIds = episodes.filter { it.podcastId == podcastId }.map { it.id }.toSet()
        removedIds.forEach { progress.remove(it) }
        queueIds.removeAll(removedIds)
        episodes.removeAll { it.podcastId == podcastId }
        podcasts.removeAll { it.id == podcastId }
    }

    override suspend fun listEpisodes(podcastId: Long) = episodes.filter { it.podcastId == podcastId }

    override suspend fun listRecentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean,
        favoritesOnly: Boolean,
        query: String?,
    ): List<RecentEpisode> {
        if (limit <= 0) return emptyList()
        val podcastMap = podcasts.associateBy { it.id }
        val term = query?.trim().orEmpty().lowercase()
        return episodes
            .sortedWith(compareByDescending<Episode> { it.publishedAt }.thenByDescending { it.id })
            .filter { ep ->
                val podcast = podcastMap[ep.podcastId] ?: return@filter false
                (!unplayedOnly || ep.id !in completedIds) &&
                    (!favoritesOnly || ep.id in favEpisodeIds) &&
                    (
                        term.isEmpty() ||
                            ep.title.lowercase().contains(term) ||
                            podcast.title.lowercase().contains(term) ||
                            ep.description.orEmpty().lowercase().contains(term)
                        )
            }
            .drop(offset.coerceAtLeast(0))
            .take(limit)
            .mapNotNull { ep ->
                val podcast = podcastMap[ep.podcastId] ?: return@mapNotNull null
                RecentEpisode(
                    episode = ep,
                    podcastTitle = podcast.title,
                    podcastImageUrl = podcast.imageUrl,
                    isFavorited = ep.id in favEpisodeIds,
                    completed = ep.id in completedIds,
                )
            }
    }

    override suspend fun countEpisodes() = episodes.size

    override suspend fun getProgress(episodeId: Long) = progress[episodeId]

    override suspend fun saveProgress(progress: PlaybackProgress, autoCompleteThresholdMs: Long) {
        this.progress[progress.episodeId] = progress
        val reachedEnd = progress.durationMs > 0L &&
            progress.positionMs >= progress.durationMs - autoCompleteThresholdMs
        if (reachedEnd) completedIds.add(progress.episodeId)
    }

    override suspend fun listEpisodeSyncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState> =
        listEpisodeSyncStates(0L).filter { it.episodeId in episodeIds }

    override suspend fun listEpisodeSyncStates(sinceMs: Long): List<EpisodeSyncState> =
        progress.values.filter { it.updatedAt >= sinceMs }.mapNotNull { p ->
            val ep = episodes.firstOrNull { it.id == p.episodeId } ?: return@mapNotNull null
            val podcast = podcasts.firstOrNull { it.id == ep.podcastId } ?: return@mapNotNull null
            EpisodeSyncState(
                episodeId = ep.id,
                podcastFeedUrl = podcast.feedUrl,
                episodeGuid = ep.guid,
                episodeAudioUrl = ep.audioUrl,
                episodeDurationSeconds = ep.durationSeconds,
                positionMs = p.positionMs,
                durationMs = p.durationMs,
                updatedAt = p.updatedAt,
                completed = ep.id in completedIds,
            )
        }

    override suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long? {
        val podcast = podcasts.firstOrNull { it.feedUrl == podcastFeedUrl } ?: return null
        return episodes.firstOrNull { it.podcastId == podcast.id && it.audioUrl == episodeAudioUrl }?.id
    }

    override suspend fun applyRemoteProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        observedAtMs: Long,
    ): Boolean {
        val existing = progress[episodeId]
        if (existing != null && existing.updatedAt >= observedAtMs) return false
        progress[episodeId] = PlaybackProgress(episodeId, positionMs, durationMs, observedAtMs)
        if (completed) completedIds.add(episodeId) else completedIds.remove(episodeId)
        return true
    }

    val podcastRemoteIds = mutableMapOf<String, Long>()
    val episodeRemoteIds = mutableMapOf<Long, Long>()
    val outbox = mutableListOf<MionOutboxOperation>()
    private var nextOutboxId = 1L

    override suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) {
        podcastRemoteIds[feedUrl] = remoteId
    }

    override suspend fun getPodcastRemoteId(feedUrl: String): Long? = podcastRemoteIds[feedUrl]

    override suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) {
        val podcast = podcasts.firstOrNull { it.feedUrl == podcastFeedUrl } ?: return
        val ep = episodes.firstOrNull { it.podcastId == podcast.id && it.guid == episodeGuid } ?: return
        episodeRemoteIds[ep.id] = remoteId
    }

    override suspend fun getEpisodeRemoteId(episodeId: Long): Long? = episodeRemoteIds[episodeId]

    override suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? =
        episodeRemoteIds.entries.firstOrNull { it.value == remoteId }?.key

    override suspend fun listBookmarkSyncStates(): List<BookmarkSyncState> = bookmarks.mapNotNull { bm ->
        val ep = episodes.firstOrNull { it.id == bm.episodeId } ?: return@mapNotNull null
        BookmarkSyncState(ep.guid, bm.positionSeconds, bm.note, bm.id, bm.episodeId, bm.createdAt)
    }

    override suspend fun listQueue(): List<QueueItemView> {
        val podcastMap = podcasts.associateBy { it.id }
        val epMap = episodes.associateBy { it.id }
        return queueIds.mapNotNull { id ->
            val ep = epMap[id] ?: return@mapNotNull null
            val podcast = podcastMap[ep.podcastId] ?: return@mapNotNull null
            val posMs = progress[id]?.positionMs ?: 0L
            QueueItemView(
                episode = ep,
                podcastTitle = podcast.title,
                podcastImageUrl = podcast.imageUrl,
                positionMs = posMs,
                remainingSeconds = (ep.durationSeconds - posMs / 1000L).coerceAtLeast(0L),
            )
        }
    }

    override suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long) {
        queueIds.remove(episodeId)
        if (playNext) queueIds.add(0, episodeId) else queueIds.add(episodeId)
    }

    override suspend fun removeFromQueue(episodeId: Long) {
        queueIds.remove(episodeId)
    }

    override suspend fun reorderQueue(episodeIds: List<Long>) {
        queueIds.clear()
        queueIds.addAll(episodeIds.distinct())
    }

    override suspend fun clearQueue() {
        queueIds.clear()
    }

    override suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView> {
        val podcastMap = podcasts.associateBy { it.id }
        return episodes.filter { it.podcastId == podcastId }.mapNotNull { ep ->
            val p = podcastMap[ep.podcastId] ?: return@mapNotNull null
            val prog = progress[ep.id]
            EpisodeView(ep, p.title, p.imageUrl, prog?.positionMs ?: 0L, prog?.durationMs ?: 0L, ep.id in completedIds, prog?.updatedAt ?: 0L, isFavorited = ep.id in favEpisodeIds)
        }
    }

    override suspend fun getEpisodeView(episodeId: Long): EpisodeView? {
        val ep = episodes.firstOrNull { it.id == episodeId } ?: return null
        val p = podcasts.firstOrNull { it.id == ep.podcastId } ?: return null
        val prog = progress[ep.id]
        return EpisodeView(ep, p.title, p.imageUrl, prog?.positionMs ?: 0L, prog?.durationMs ?: 0L, ep.id in completedIds, prog?.updatedAt ?: 0L, isFavorited = ep.id in favEpisodeIds)
    }

    override suspend fun setEpisodeCompleted(episodeId: Long, completed: Boolean, durationMs: Long, updatedAt: Long) {
        if (completed) completedIds.add(episodeId) else completedIds.remove(episodeId)
        progress[episodeId] = PlaybackProgress(episodeId, if (completed) durationMs else 0L, durationMs, updatedAt)
    }

    override suspend fun listHistory(limit: Int): List<EpisodeView> =
        progress.values.sortedByDescending { it.updatedAt }.take(limit).mapNotNull { prog ->
            getEpisodeView(prog.episodeId)
        }

    override suspend fun listBookmarks(episodeId: Long): List<Bookmark> =
        bookmarks.filter { it.episodeId == episodeId }.sortedBy { it.positionSeconds }

    override suspend fun addBookmark(episodeId: Long, positionSeconds: Long, note: String?, createdAt: Long): Bookmark {
        val bm = Bookmark(nextBookmarkId++, episodeId, positionSeconds, note, createdAt)
        bookmarks.add(bm)
        return bm
    }

    override suspend fun getBookmark(bookmarkId: Long): Bookmark? =
        bookmarks.firstOrNull { it.id == bookmarkId }

    override suspend fun updateBookmarkNote(bookmarkId: Long, note: String?) {
        val index = bookmarks.indexOfFirst { it.id == bookmarkId }
        if (index >= 0) {
            bookmarks[index] = bookmarks[index].copy(note = note)
        }
    }

    override suspend fun deleteBookmark(bookmarkId: Long) {
        bookmarks.removeAll { it.id == bookmarkId }
    }

    override suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long, occurredAt: Long) {
        listeningEvents.add(
            ListeningRow(
                id = nextListeningId++,
                episodeId = episodeId,
                podcastId = podcastId,
                listenedSeconds = listenedSeconds,
                occurredAt = occurredAt,
                synced = false,
                remoteId = null,
            ),
        )
    }

    override suspend fun listPendingListeningEvents(limit: Int): List<PendingListeningEvent> =
        listeningEvents
            .filter { !it.synced && episodeRemoteIds[it.episodeId] != null }
            .sortedWith(compareBy({ it.episodeId }, { it.occurredAt }, { it.id }))
            .take(limit)
            .map {
                PendingListeningEvent(
                    id = it.id,
                    episodeId = it.episodeId,
                    episodeRemoteId = episodeRemoteIds.getValue(it.episodeId),
                    listenedSeconds = it.listenedSeconds,
                    occurredAt = it.occurredAt,
                )
            }

    override suspend fun markListeningEventsSynced(ids: List<Long>) {
        val idSet = ids.toSet()
        listeningEvents.replaceAll { row ->
            if (row.id in idSet) row.copy(synced = true) else row
        }
    }

    override suspend fun insertRemoteListeningEvent(
        remoteId: Long,
        episodeId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ): Boolean {
        if (listeningEvents.any { it.remoteId == remoteId }) return false
        val episode = episodes.firstOrNull { it.id == episodeId } ?: return false
        listeningEvents.add(
            ListeningRow(
                id = nextListeningId++,
                episodeId = episodeId,
                podcastId = episode.podcastId,
                listenedSeconds = listenedSeconds,
                occurredAt = occurredAt,
                synced = true,
                remoteId = remoteId,
            ),
        )
        return true
    }

    override suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary {
        val total = listeningEvents.sumOf { it.listenedSeconds }
        val byPod = listeningEvents.groupBy { it.podcastId }.mapNotNull { (pid, list) ->
            val p = podcasts.firstOrNull { it.id == pid } ?: return@mapNotNull null
            PodcastListeningStat(pid, p.title, p.imageUrl, list.sumOf { it.listenedSeconds })
        }.sortedByDescending { it.totalSeconds }
        return ListeningStatsSummary(
            totalSeconds = total,
            completedCount = completedIds.size,
            streakDays = if (total > 0) 1 else 0,
            daily = List(days) { DailyListening(it, if (it == days - 1) total else 0L) },
            topPodcasts = byPod,
        )
    }

    override suspend fun listDownloads(): List<DownloadRecord> = downloads.values.toList()

    override suspend fun getDownload(episodeId: Long): DownloadRecord? = downloads[episodeId]

    override suspend fun saveDownload(record: DownloadRecord) {
        downloads[record.episodeId] = record
    }

    override suspend fun deleteDownload(episodeId: Long) {
        downloads.remove(episodeId)
    }

    override suspend fun listAllBookmarks(): List<BookmarkView> = bookmarks.mapNotNull { bm ->
        val ep = episodes.firstOrNull { it.id == bm.episodeId } ?: return@mapNotNull null
        val p = podcasts.firstOrNull { it.id == ep.podcastId } ?: return@mapNotNull null
        BookmarkView(bm, ep.title, p.id, p.title, p.imageUrl)
    }

    override suspend fun listPlaylists(): List<Playlist> = playlists.map { pl ->
        pl.copy(episodeCount = playlistItems[pl.id]?.size ?: 0)
    }

    override suspend fun createPlaylist(name: String, createdAt: Long): Playlist {
        val pl = Playlist(nextPlaylistId++, name, 0, createdAt)
        playlists.add(pl)
        playlistItems[pl.id] = mutableListOf()
        return pl
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlists.removeAll { it.id == playlistId }
        playlistItems.remove(playlistId)
    }

    override suspend fun setPlaylistRemoteId(playlistId: Long, remoteId: Long?) {
        val index = playlists.indexOfFirst { it.id == playlistId }
        if (index >= 0) playlists[index] = playlists[index].copy(remoteId = remoteId)
    }

    override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) {
        val list = playlistItems.getOrPut(playlistId) { mutableListOf() }
        if (episodeId !in list) list.add(episodeId)
    }

    override suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
        playlistItems[playlistId]?.remove(episodeId)
    }

    override suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>) {
        val existing = playlistItems[playlistId] ?: return
        val ordered = episodeIds.filter { it in existing } + existing.filter { it !in episodeIds }
        playlistItems[playlistId] = ordered.toMutableList()
    }

    override suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView> =
        playlistItems[playlistId].orEmpty().mapNotNull { getEpisodeView(it) }

    override suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) {
        if (favorited) favPodcastIds.add(podcastId) else favPodcastIds.remove(podcastId)
        val idx = podcasts.indexOfFirst { it.id == podcastId }
        if (idx >= 0) podcasts[idx] = podcasts[idx].copy(isFavorited = favorited)
    }

    override suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) {
        if (favorited) favEpisodeIds.add(episodeId) else favEpisodeIds.remove(episodeId)
    }

    override suspend fun listFavoriteEpisodes(limit: Int): List<EpisodeView> {
        if (limit <= 0) return emptyList()
        return episodes
            .filter { it.id in favEpisodeIds }
            .sortedWith(compareByDescending<Episode> { it.publishedAt }.thenByDescending { it.id })
            .take(limit)
            .mapNotNull { getEpisodeView(it.id) }
    }

    val podcastSettings = mutableMapOf<Long, PodcastPlaybackSettings>()

    override suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? =
        podcastSettings[podcastId]

    override suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) {
        if (settings.speed == null && settings.skipIntroSeconds == null && settings.skipOutroSeconds == null) {
            podcastSettings.remove(settings.podcastId)
        } else {
            podcastSettings[settings.podcastId] = settings
        }
    }

    override suspend fun restoreDatabase(bytes: ByteArray): Boolean = true

    override suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary {
        val total = listeningEvents.sumOf { it.listenedSeconds }
        val byPod = listeningEvents.groupBy { it.podcastId }.mapNotNull { (pid, list) ->
            val p = podcasts.firstOrNull { it.id == pid } ?: return@mapNotNull null
            PodcastListeningStat(pid, p.title, p.imageUrl, list.sumOf { it.listenedSeconds })
        }.sortedByDescending { it.totalSeconds }
        return YearReviewSummary(
            year = year,
            totalSeconds = total,
            activeDays = if (total > 0) 1 else 0,
            longestStreakDays = if (total > 0) 1 else 0,
            completedCount = completedIds.size,
            topPodcasts = byPod,
        )
    }

    override suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast {
        podcasts.firstOrNull { it.feedUrl == feedUrl }?.let { return it }
        val podcast = Podcast(nextPodcastId++, title, null, feedUrl, null, null)
        podcasts += podcast
        return podcast
    }

    override suspend fun listPodcastTags(podcastId: Long): List<String> = emptyList()
    override suspend fun setPodcastTags(podcastId: Long, tags: List<String>) {}
    override suspend fun findOrCreateFolder(name: String): PodcastFolder = PodcastFolder(1, name)
    override suspend fun listFolders(): List<PodcastFolder> = emptyList()
    override suspend fun getPodcastFolder(podcastId: Long): PodcastFolder? = null
    override suspend fun setPodcastFolder(podcastId: Long, folderId: Long?) {}

    override suspend fun enqueueOutbox(operation: MionOutboxOperation) {
        outbox += operation.copy(id = nextOutboxId++)
    }

    override suspend fun listOutbox(limit: Int): List<MionOutboxOperation> =
        outbox.sortedBy { it.id }.take(limit)

    override suspend fun deleteOutbox(id: Long) {
        outbox.removeAll { it.id == id }
    }

    override suspend fun markOutboxFailed(id: Long, error: String) {
        val index = outbox.indexOfFirst { it.id == id }
        if (index >= 0) {
            outbox[index] = outbox[index].copy(
                attempts = outbox[index].attempts + 1,
                lastError = error,
            )
        }
    }

    override suspend fun upsertLocalEpisode(
        podcastId: Long,
        guid: String,
        title: String,
        audioUrl: String,
        durationSeconds: Long,
        publishedAt: Long,
    ): Episode {
        val existing = episodes.firstOrNull { it.podcastId == podcastId && it.guid == guid }
        val episode = Episode(
            id = existing?.id ?: nextEpisodeId++,
            podcastId = podcastId,
            guid = guid,
            title = title,
            audioUrl = audioUrl,
            durationSeconds = durationSeconds,
            publishedAt = publishedAt,
            description = null,
        )
        episodes.removeAll { it.id == episode.id }
        episodes += episode
        return episode
    }
}
