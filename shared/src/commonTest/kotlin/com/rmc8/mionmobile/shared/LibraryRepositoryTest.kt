package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryRepositoryTest {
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
        val error = result.exceptionOrNull() as? MionException
        assertEquals(MionErrorCode.INVALID_FEED_URL, error?.code)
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

    @Test
    fun recentEpisodesPaginatesNewestFirst() = runTest {
        val store = FakeStore()
        val multiFeed = ParsedFeed(
            title = "Multi Show",
            author = "Host",
            description = null,
            imageUrl = "https://example.com/cover.jpg",
            episodes = listOf(
                ParsedEpisode("g1", "Old", "https://example.com/1.mp3", 60, 100L, null),
                ParsedEpisode("g2", "Mid", "https://example.com/2.mp3", 60, 200L, null),
                ParsedEpisode("g3", "New", "https://example.com/3.mp3", 60, 300L, null),
            ),
        )
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = multiFeed
        })

        repo.addPodcast("https://example.com/feed.xml")

        val page1 = repo.recentEpisodes(limit = 2, offset = 0)
        assertEquals(listOf("New", "Mid"), page1.map { it.episode.title })
        assertEquals("Multi Show", page1.first().podcastTitle)
        assertEquals("https://example.com/cover.jpg", page1.first().podcastImageUrl)

        val page2 = repo.recentEpisodes(limit = 2, offset = 2)
        assertEquals(listOf("Old"), page2.map { it.episode.title })
    }

    @Test
    fun removePodcastDeletesPodcastEpisodesAndProgress() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })

        val added = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episodeId = repo.episodes(added.id).single().id
        repo.saveProgress(episodeId, 1000L, 60_000L)

        repo.removePodcast(added.id)

        assertTrue(repo.podcasts.value.isEmpty())
        assertTrue(repo.episodes(added.id).isEmpty())
        assertEquals(null, repo.progress(episodeId))
    }

    @Test
    fun saveFetchedPodcastStoresWithoutRefetching() = runTest {
        var fetchCount = 0
        val repo = LibraryRepository(FakeStore(), object : RssFetcher {
            override suspend fun fetch(url: String): ParsedFeed {
                fetchCount++
                return feed
            }
        })

        val result = repo.saveFetchedPodcast("https://example.com/feed.xml", feed)

        assertTrue(result.isSuccess)
        assertEquals(0, fetchCount)
        assertEquals(listOf("Test Show"), repo.podcasts.value.map { it.title })
    }

    @Test
    fun queueSupportsAppendPlayNextReorderAndClear() = runTest {
        val store = FakeStore()
        val multiFeed = ParsedFeed(
            title = "Queue Show",
            author = "Host",
            description = null,
            imageUrl = null,
            episodes = listOf(
                ParsedEpisode("g1", "E1", "https://example.com/1.mp3", 120, 100L, null),
                ParsedEpisode("g2", "E2", "https://example.com/2.mp3", 180, 200L, null),
                ParsedEpisode("g3", "E3", "https://example.com/3.mp3", 240, 300L, null),
            ),
        )
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = multiFeed
        })
        val added = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val eps = repo.episodes(added.id)

        repo.enqueue(eps[0].id)
        repo.enqueue(eps[1].id)
        repo.enqueue(eps[2].id, playNext = true)
        assertEquals(listOf("E3", "E1", "E2"), repo.queue().map { it.episode.title })

        repo.reorderQueue(listOf(eps[1].id, eps[0].id, eps[2].id))
        assertEquals(listOf("E2", "E1", "E3"), repo.queue().map { it.episode.title })

        repo.removeFromQueue(eps[0].id)
        assertEquals(listOf("E2", "E3"), repo.queue().map { it.episode.title })

        repo.clearQueue()
        assertTrue(repo.queue().isEmpty())
    }

    @Test
    fun bookmarksCompletedAndStatsWork() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 1_000L })

        val added = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val ep = repo.episodes(added.id).single()

        val bm = repo.addBookmark(ep.id, 45L, "Interesting point")
        assertEquals(listOf(bm), repo.bookmarks(ep.id))
        repo.deleteBookmark(bm.id)
        assertTrue(repo.bookmarks(ep.id).isEmpty())

        repo.setEpisodeCompleted(ep.id, true, 60_000L)
        assertEquals(true, repo.episodeView(ep.id)?.completed)
        assertEquals(1, repo.history().size)

        repo.recordListening(ep.id, added.id, 120L)
        val stats = repo.listeningStats(days = 14)
        assertEquals(120L, stats.totalSeconds)
        assertEquals(1, stats.completedCount)
        assertEquals(1, stats.topPodcasts.size)
    }

    @Test
    fun opmlExportAndParseRoundTrip() = runTest {
        val sample = listOf(
            Podcast(1, "Show & One", "A", "https://example.com/a.xml", null, null),
            Podcast(2, "Show \"Two\"", "B", "https://example.com/b.xml?x=1&y=2", null, null),
        )
        val xml = OpmlCodec.export(sample)
        val urls = OpmlCodec.parseFeedUrls(xml)
        assertEquals(
            listOf("https://example.com/a.xml", "https://example.com/b.xml?x=1&y=2"),
            urls,
        )
    }

    @Test
    fun favoritesToggleForPodcastAndEpisode() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })
        val added = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val ep = repo.episodes(added.id).single()

        repo.setPodcastFavorited(added.id, true)
        assertTrue(repo.podcasts.value.single().isFavorited)
        repo.setPodcastFavorited(added.id, false)
        assertTrue(!repo.podcasts.value.single().isFavorited)

        repo.setEpisodeFavorited(ep.id, true)
        assertTrue(repo.episodeView(ep.id)?.isFavorited == true)
        repo.setEpisodeFavorited(ep.id, false)
        assertTrue(repo.episodeView(ep.id)?.isFavorited == false)
    }

}
