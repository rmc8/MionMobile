package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidLibraryStore(path: String) : LibraryStore {
    private val database = AndroidLibraryDatabase(path)
    private val podcasts = AndroidPodcastDao(database)
    private val episodes = AndroidEpisodeDao(database)
    private val queue = AndroidQueueDao(database)
    private val stats = AndroidStatsDao(database)
    private val media = AndroidMediaDao(database)
    private val outbox = AndroidOutboxDao(database)

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    override suspend fun listPodcasts(): List<Podcast> = io { podcasts.listPodcasts() }

    override suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast = io { podcasts.upsertPodcast(feedUrl, feed) }

    override suspend fun deletePodcast(podcastId: Long) = io { podcasts.deletePodcast(podcastId) }

    override suspend fun listEpisodes(podcastId: Long): List<Episode> = io { episodes.listEpisodes(podcastId) }

    override suspend fun listRecentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean,
        favoritesOnly: Boolean,
        query: String?,
    ): List<RecentEpisode> = io { episodes.listRecentEpisodes(limit, offset, unplayedOnly, favoritesOnly, query) }

    override suspend fun countEpisodes(): Int = io { episodes.countEpisodes() }

    override suspend fun getProgress(episodeId: Long): PlaybackProgress? = io { episodes.getProgress(episodeId) }

    override suspend fun saveProgress(progress: PlaybackProgress, autoCompleteThresholdMs: Long) = io { episodes.saveProgress(progress, autoCompleteThresholdMs) }

    override suspend fun listEpisodeSyncStates(sinceMs: Long): List<EpisodeSyncState> = io { episodes.listEpisodeSyncStates(sinceMs) }
    override suspend fun listEpisodeSyncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState> =
        io { episodes.listEpisodeSyncStatesByIds(episodeIds) }

    override suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long? = io { episodes.findEpisodeByUrls(podcastFeedUrl, episodeAudioUrl) }

    override suspend fun applyRemoteProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        observedAtMs: Long,
    ): Boolean = io { episodes.applyRemoteProgress(episodeId, positionMs, durationMs, completed, observedAtMs) }

    override suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) = io { podcasts.setPodcastRemoteId(feedUrl, remoteId) }

    override suspend fun getPodcastRemoteId(feedUrl: String): Long? = io { podcasts.getPodcastRemoteId(feedUrl) }

    override suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) = io { episodes.setEpisodeRemoteId(podcastFeedUrl, episodeGuid, remoteId) }

    override suspend fun getEpisodeRemoteId(episodeId: Long): Long? = io { episodes.getEpisodeRemoteId(episodeId) }

    override suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? = io { episodes.findEpisodeIdByRemoteId(remoteId) }

    override suspend fun listBookmarkSyncStates(): List<BookmarkSyncState> = io { media.listBookmarkSyncStates() }

    override suspend fun listQueue(): List<QueueItemView> = io { queue.listQueue() }

    override suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long) = io { queue.enqueue(episodeId, playNext, addedAt) }

    override suspend fun removeFromQueue(episodeId: Long) = io { queue.removeFromQueue(episodeId) }

    override suspend fun reorderQueue(episodeIds: List<Long>) = io { queue.reorderQueue(episodeIds) }

    override suspend fun clearQueue() = io { queue.clearQueue() }

    override suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView> = io { episodes.listEpisodeViews(podcastId) }

    override suspend fun getEpisodeView(episodeId: Long): EpisodeView? = io { episodes.getEpisodeView(episodeId) }

    override suspend fun setEpisodeCompleted(
        episodeId: Long,
        completed: Boolean,
        durationMs: Long,
        updatedAt: Long,
    ) = io { episodes.setEpisodeCompleted(episodeId, completed, durationMs, updatedAt) }

    override suspend fun listHistory(limit: Int): List<EpisodeView> = io { episodes.listHistory(limit) }

    override suspend fun listBookmarks(episodeId: Long): List<Bookmark> = io { media.listBookmarks(episodeId) }

    override suspend fun addBookmark(
        episodeId: Long,
        positionSeconds: Long,
        note: String?,
        createdAt: Long,
    ): Bookmark = io { media.addBookmark(episodeId, positionSeconds, note, createdAt) }

    override suspend fun getBookmark(bookmarkId: Long): Bookmark? = io { media.getBookmark(bookmarkId) }

    override suspend fun updateBookmarkNote(bookmarkId: Long, note: String?) = io { media.updateBookmarkNote(bookmarkId, note) }

    override suspend fun deleteBookmark(bookmarkId: Long) = io { media.deleteBookmark(bookmarkId) }

    override suspend fun recordListening(
        episodeId: Long,
        podcastId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ) = io { stats.recordListening(episodeId, podcastId, listenedSeconds, occurredAt) }

    override suspend fun listPendingListeningEvents(limit: Int): List<PendingListeningEvent> = io { stats.listPendingListeningEvents(limit) }

    override suspend fun markListeningEventsSynced(ids: List<Long>) = io { stats.markListeningEventsSynced(ids) }

    override suspend fun insertRemoteListeningEvent(
        remoteId: Long,
        episodeId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ): Boolean = io { stats.insertRemoteListeningEvent(remoteId, episodeId, listenedSeconds, occurredAt) }

    override suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary = io { stats.getListeningStats(days, nowMs) }

    override suspend fun listDownloads(): List<DownloadRecord> = io { media.listDownloads() }

    override suspend fun getDownload(episodeId: Long): DownloadRecord? = io { media.getDownload(episodeId) }

    override suspend fun saveDownload(record: DownloadRecord) = io { media.saveDownload(record) }

    override suspend fun deleteDownload(episodeId: Long) = io { media.deleteDownload(episodeId) }

    override suspend fun listAllBookmarks(): List<BookmarkView> = io { media.listAllBookmarks() }

    override suspend fun listPlaylists(): List<Playlist> = io { media.listPlaylists() }

    override suspend fun createPlaylist(name: String, createdAt: Long): Playlist = io { media.createPlaylist(name, createdAt) }

    override suspend fun deletePlaylist(playlistId: Long) = io { media.deletePlaylist(playlistId) }

    override suspend fun setPlaylistRemoteId(playlistId: Long, remoteId: Long?) = io { media.setPlaylistRemoteId(playlistId, remoteId) }

    override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) = io { media.addToPlaylist(playlistId, episodeId, addedAt) }

    override suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) = io { media.removeFromPlaylist(playlistId, episodeId) }

    override suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>) =
        io { media.reorderPlaylistItems(playlistId, episodeIds) }

    override suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView> = io { media.listPlaylistEpisodes(playlistId) }

    override suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) = io { podcasts.setPodcastFavorited(podcastId, favorited) }

    override suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) = io { episodes.setEpisodeFavorited(episodeId, favorited) }

    override suspend fun listFavoriteEpisodes(limit: Int): List<EpisodeView> = io { episodes.listFavoriteEpisodes(limit) }

    override suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? = io { podcasts.getPodcastPlaybackSettings(podcastId) }

    override suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) = io { podcasts.savePodcastPlaybackSettings(settings) }

    override suspend fun restoreDatabase(bytes: ByteArray): Boolean = io { database.restore(bytes) }

    override suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary = io { stats.getYearReview(year, startMs, endMs) }

    override suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast = io { podcasts.ensureLocalPodcast(feedUrl, title) }

    override suspend fun upsertLocalEpisode(
        podcastId: Long,
        guid: String,
        title: String,
        audioUrl: String,
        durationSeconds: Long,
        publishedAt: Long,
    ): Episode = io {
        episodes.upsertLocalEpisode(
            podcastId,
            guid,
            title,
            audioUrl,
            durationSeconds,
            publishedAt,
        )
    }

    override suspend fun listPodcastTags(podcastId: Long): List<String> = io { podcasts.listPodcastTags(podcastId) }

    override suspend fun setPodcastTags(podcastId: Long, tags: List<String>) = io { podcasts.setPodcastTags(podcastId, tags) }

    override suspend fun findOrCreateFolder(name: String): PodcastFolder = io { podcasts.findOrCreateFolder(name) }

    override suspend fun listFolders(): List<PodcastFolder> = io { podcasts.listFolders() }

    override suspend fun getPodcastFolder(podcastId: Long): PodcastFolder? = io { podcasts.getPodcastFolder(podcastId) }

    override suspend fun setPodcastFolder(podcastId: Long, folderId: Long?) = io { podcasts.setPodcastFolder(podcastId, folderId) }

    override suspend fun enqueueOutbox(operation: MionOutboxOperation) = io { outbox.enqueue(operation) }

    override suspend fun listOutbox(limit: Int): List<MionOutboxOperation> = io { outbox.list(limit) }

    override suspend fun deleteOutbox(id: Long) = io { outbox.delete(id) }

    override suspend fun markOutboxFailed(id: Long, error: String) = io { outbox.markFailed(id, error) }
}
