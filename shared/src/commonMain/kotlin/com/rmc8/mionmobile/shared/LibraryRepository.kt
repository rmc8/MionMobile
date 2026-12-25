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
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "RSS URL must start with http:// or https://"
        }
        val feed = fetcher.fetch(trimmed)
        val podcast = store.upsertPodcast(trimmed, feed)
        _podcasts.value = store.listPodcasts()
        podcast
    }

    suspend fun episodes(podcastId: Long): List<Episode> = store.listEpisodes(podcastId)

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
}
