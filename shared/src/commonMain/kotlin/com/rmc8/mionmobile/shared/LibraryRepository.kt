package com.rmc8.mionmobile.shared

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LibraryRepository(
    private val store: LibraryStore,
    private val fetcher: RssFetcher,
    private val now: () -> Long = ::currentTimeMillis,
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

    suspend fun removePodcast(podcastId: Long) {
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

    suspend fun recentEpisodes(limit: Int, offset: Int): List<RecentEpisode> =
        store.listRecentEpisodes(limit.coerceAtLeast(0), offset.coerceAtLeast(0))

    suspend fun libraryStats(): LibraryStats = LibraryStats(
        podcastCount = store.listPodcasts().size,
        episodeCount = store.countEpisodes(),
    )

    suspend fun progress(episodeId: Long): PlaybackProgress? = store.getProgress(episodeId)

    suspend fun saveProgress(episodeId: Long, positionMs: Long, durationMs: Long) {
        store.saveProgress(
            PlaybackProgress(
                episodeId = episodeId,
                positionMs = positionMs.coerceAtLeast(0),
                durationMs = durationMs.coerceAtLeast(0),
                updatedAt = now(),
            ),
        )
    }

    suspend fun queue(): List<QueueItemView> = store.listQueue()

    suspend fun enqueue(episodeId: Long, playNext: Boolean = false) {
        store.enqueue(episodeId = episodeId, playNext = playNext, addedAt = now())
    }

    suspend fun removeFromQueue(episodeId: Long) {
        store.removeFromQueue(episodeId)
    }

    suspend fun reorderQueue(episodeIds: List<Long>) {
        store.reorderQueue(episodeIds)
    }

    suspend fun clearQueue() {
        store.clearQueue()
    }

    suspend fun episodeViews(podcastId: Long): List<EpisodeView> = store.listEpisodeViews(podcastId)

    suspend fun episodeView(episodeId: Long): EpisodeView? = store.getEpisodeView(episodeId)

    suspend fun setEpisodeCompleted(episodeId: Long, completed: Boolean, durationMs: Long) {
        store.setEpisodeCompleted(
            episodeId = episodeId,
            completed = completed,
            durationMs = durationMs.coerceAtLeast(0L),
            updatedAt = now(),
        )
    }

    suspend fun history(limit: Int = 100): List<EpisodeView> = store.listHistory(limit.coerceAtLeast(1))

    suspend fun bookmarks(episodeId: Long): List<Bookmark> = store.listBookmarks(episodeId)

    suspend fun addBookmark(episodeId: Long, positionSeconds: Long, note: String?): Bookmark =
        store.addBookmark(
            episodeId = episodeId,
            positionSeconds = positionSeconds.coerceAtLeast(0L),
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = now(),
        )

    suspend fun deleteBookmark(bookmarkId: Long) {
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

    suspend fun addToPlaylist(playlistId: Long, episodeId: Long) {
        store.addToPlaylist(playlistId, episodeId, now())
    }

    suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
        store.removeFromPlaylist(playlistId, episodeId)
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
}
