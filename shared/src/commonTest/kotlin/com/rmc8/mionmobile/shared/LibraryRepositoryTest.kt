package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryRepositoryTest {
    private class FakeStore : LibraryStore {
        val podcasts = mutableListOf<Podcast>()
        val episodes = mutableListOf<Episode>()
        val progress = mutableMapOf<Long, PlaybackProgress>()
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

        override suspend fun listEpisodes(podcastId: Long) = episodes.filter { it.podcastId == podcastId }

        override suspend fun countEpisodes() = episodes.size

        override suspend fun getProgress(episodeId: Long) = progress[episodeId]

        override suspend fun saveProgress(progress: PlaybackProgress) {
            this.progress[progress.episodeId] = progress
        }
    }

    private val feed = ParsedFeed(
        title = "Test Show",
        author = "Host",
        description = "desc",
        imageUrl = null,
        episodes = listOf(
            ParsedEpisode(
                guid = "ep-1",
                title = "Episode 1",
                audioUrl = "https://example.com/1.mp3",
                durationSeconds = 60,
                publishedAt = 1_700_000_000_000,
                description = null,
            ),
        ),
    )

    @Test
    fun addPodcastStoresFeedAndEpisodes() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })

        val result = repo.addPodcast(" https://example.com/feed.xml ")

        assertTrue(result.isSuccess)
        assertEquals("https://example.com/feed.xml", result.getOrThrow().feedUrl)
        assertEquals(listOf("Test Show"), repo.podcasts.value.map { it.title })
        val episodes = repo.episodes(result.getOrThrow().id)
        assertEquals(1, episodes.size)
        assertEquals("https://example.com/1.mp3", episodes.single().audioUrl)
    }

    @Test
    fun addPodcastRejectsInvalidUrl() = runTest {
        val repo = LibraryRepository(FakeStore(), object : RssFetcher {
            override suspend fun fetch(url: String) = error("should not fetch")
        })

        val result = repo.addPodcast("ftp://example.com/feed.xml")

        assertTrue(result.isFailure)
        assertTrue(repo.podcasts.value.isEmpty())
    }

    @Test
    fun libraryStatsCountsPodcastsAndEpisodes() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })

        repo.addPodcast("https://example.com/feed.xml")

        val stats = repo.libraryStats()
        assertEquals(1, stats.podcastCount)
        assertEquals(1, stats.episodeCount)
    }

    @Test
    fun progressIsSavedAndRestored() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 42L })

        repo.saveProgress(episodeId = 7, positionMs = 12_345, durationMs = 60_000)

        val restored = repo.progress(7)
        assertEquals(12_345, restored?.positionMs)
        assertEquals(60_000, restored?.durationMs)
        assertEquals(42, restored?.updatedAt)
    }
}
