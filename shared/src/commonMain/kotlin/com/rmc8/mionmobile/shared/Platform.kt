package com.rmc8.mionmobile.shared

interface LibraryStore {
    suspend fun listPodcasts(): List<Podcast>
    suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast
    suspend fun listEpisodes(podcastId: Long): List<Episode>
    suspend fun countEpisodes(): Int
    suspend fun getProgress(episodeId: Long): PlaybackProgress?
    suspend fun saveProgress(progress: PlaybackProgress)
}

interface RssFetcher {
    suspend fun fetch(url: String): ParsedFeed
}

expect fun createPlatformStore(path: String): LibraryStore

expect fun createRssFetcher(): RssFetcher

expect fun currentTimeMillis(): Long
