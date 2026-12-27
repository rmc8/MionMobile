package com.rmc8.mionmobile.shared

interface LibraryStore {
    suspend fun listPodcasts(): List<Podcast>
    suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast
    suspend fun deletePodcast(podcastId: Long)
    suspend fun listEpisodes(podcastId: Long): List<Episode>
    suspend fun listRecentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean = false,
        favoritesOnly: Boolean = false,
        query: String? = null,
    ): List<RecentEpisode>
    suspend fun countEpisodes(): Int
    suspend fun getProgress(episodeId: Long): PlaybackProgress?
    suspend fun saveProgress(progress: PlaybackProgress, autoCompleteThresholdMs: Long = 15_000L)
    suspend fun listEpisodeSyncStates(sinceMs: Long): List<EpisodeSyncState>
    suspend fun listEpisodeSyncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState>
    suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long?
    suspend fun applyRemoteProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        observedAtMs: Long,
    ): Boolean
    suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long)
    suspend fun getPodcastRemoteId(feedUrl: String): Long?
    suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long)
    suspend fun getEpisodeRemoteId(episodeId: Long): Long?
    suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long?
    suspend fun listBookmarkSyncStates(): List<BookmarkSyncState>
    suspend fun listQueue(): List<QueueItemView>
    suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long)
    suspend fun removeFromQueue(episodeId: Long)
    suspend fun reorderQueue(episodeIds: List<Long>)
    suspend fun clearQueue()
    suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView>
    suspend fun getEpisodeView(episodeId: Long): EpisodeView?
    suspend fun setEpisodeCompleted(episodeId: Long, completed: Boolean, durationMs: Long, updatedAt: Long)
    suspend fun listHistory(limit: Int): List<EpisodeView>
    suspend fun listBookmarks(episodeId: Long): List<Bookmark>
    suspend fun addBookmark(episodeId: Long, positionSeconds: Long, note: String?, createdAt: Long): Bookmark
    suspend fun getBookmark(bookmarkId: Long): Bookmark?
    suspend fun updateBookmarkNote(bookmarkId: Long, note: String?)
    suspend fun deleteBookmark(bookmarkId: Long)
    suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long, occurredAt: Long)
    suspend fun listPendingListeningEvents(limit: Int): List<PendingListeningEvent>
    suspend fun markListeningEventsSynced(ids: List<Long>)
    suspend fun insertRemoteListeningEvent(
        remoteId: Long,
        episodeId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ): Boolean
    suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary
    suspend fun listDownloads(): List<DownloadRecord>
    suspend fun getDownload(episodeId: Long): DownloadRecord?
    suspend fun saveDownload(record: DownloadRecord)
    suspend fun deleteDownload(episodeId: Long)
    suspend fun listAllBookmarks(): List<BookmarkView>
    suspend fun listPlaylists(): List<Playlist>
    suspend fun createPlaylist(name: String, createdAt: Long): Playlist
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun setPlaylistRemoteId(playlistId: Long, remoteId: Long?) {}
    suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long)
    suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long)
    suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>)
    suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView>
    suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean)
    suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean)
    suspend fun listFavoriteEpisodes(limit: Int): List<EpisodeView>
    suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings?
    suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings)
    suspend fun restoreDatabase(bytes: ByteArray): Boolean
    suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary
    suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast
    suspend fun upsertLocalEpisode(
        podcastId: Long,
        guid: String,
        title: String,
        audioUrl: String,
        durationSeconds: Long,
        publishedAt: Long,
    ): Episode
    suspend fun listPodcastTags(podcastId: Long): List<String>
    suspend fun setPodcastTags(podcastId: Long, tags: List<String>)
    suspend fun findOrCreateFolder(name: String): PodcastFolder
    suspend fun listFolders(): List<PodcastFolder>
    suspend fun getPodcastFolder(podcastId: Long): PodcastFolder?
    suspend fun setPodcastFolder(podcastId: Long, folderId: Long?)
    suspend fun enqueueOutbox(operation: MionOutboxOperation)
    suspend fun listOutbox(limit: Int): List<MionOutboxOperation>
    suspend fun deleteOutbox(id: Long)
    suspend fun markOutboxFailed(id: Long, error: String)
}

interface RssFetcher {
    suspend fun fetch(url: String): ParsedFeed
}

interface PodcastDirectory {
    suspend fun search(
        query: String,
        country: String = "JP",
        lang: String = "ja_jp",
        page: Int = 1,
        pageSize: Int = 20,
    ): SearchPodcastsResult

    suspend fun topCharts(
        country: String = "JP",
        genreId: String? = null,
        limit: Int = 20,
    ): List<DirectoryPodcast>
}

expect fun createPlatformStore(path: String): LibraryStore

expect fun createRssFetcher(userAgent: String = "MionMobile"): RssFetcher

expect fun createPodcastDirectory(userAgent: String = "MionMobile"): PodcastDirectory

expect fun currentTimeMillis(): Long
