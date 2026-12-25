package com.rmc8.mionmobile.shared

interface LibraryStore {
    suspend fun listPodcasts(): List<Podcast>
    suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast
    suspend fun deletePodcast(podcastId: Long)
    suspend fun listEpisodes(podcastId: Long): List<Episode>
    suspend fun listRecentEpisodes(limit: Int, offset: Int): List<RecentEpisode>
    suspend fun countEpisodes(): Int
    suspend fun getProgress(episodeId: Long): PlaybackProgress?
    suspend fun saveProgress(progress: PlaybackProgress)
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
    suspend fun deleteBookmark(bookmarkId: Long)
    suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long, occurredAt: Long)
    suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary
    suspend fun listDownloads(): List<DownloadRecord>
    suspend fun getDownload(episodeId: Long): DownloadRecord?
    suspend fun saveDownload(record: DownloadRecord)
    suspend fun deleteDownload(episodeId: Long)
    suspend fun listAllBookmarks(): List<BookmarkView>
    suspend fun listPlaylists(): List<Playlist>
    suspend fun createPlaylist(name: String, createdAt: Long): Playlist
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long)
    suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long)
    suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView>
    suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean)
    suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean)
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

expect fun createRssFetcher(): RssFetcher

expect fun createPodcastDirectory(): PodcastDirectory

expect fun currentTimeMillis(): Long
