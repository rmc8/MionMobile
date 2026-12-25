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
        val queueIds = mutableListOf<Long>()
        val completedIds = mutableSetOf<Long>()
        val favPodcastIds = mutableSetOf<Long>()
        val favEpisodeIds = mutableSetOf<Long>()
        val bookmarks = mutableListOf<Bookmark>()
        val events = mutableListOf<Triple<Long, Long, Long>>() // epId, podId, sec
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

        override suspend fun listRecentEpisodes(limit: Int, offset: Int): List<RecentEpisode> {
            if (limit <= 0) return emptyList()
            val podcastMap = podcasts.associateBy { it.id }
            return episodes
                .sortedWith(compareByDescending<Episode> { it.publishedAt }.thenByDescending { it.id })
                .drop(offset.coerceAtLeast(0))
                .take(limit)
                .mapNotNull { ep ->
                    val podcast = podcastMap[ep.podcastId] ?: return@mapNotNull null
                    RecentEpisode(
                        episode = ep,
                        podcastTitle = podcast.title,
                        podcastImageUrl = podcast.imageUrl,
                    )
                }
        }

        override suspend fun countEpisodes() = episodes.size

        override suspend fun getProgress(episodeId: Long) = progress[episodeId]

        override suspend fun saveProgress(progress: PlaybackProgress) {
            this.progress[progress.episodeId] = progress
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

        override suspend fun deleteBookmark(bookmarkId: Long) {
            bookmarks.removeAll { it.id == bookmarkId }
        }

        override suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long, occurredAt: Long) {
            events.add(Triple(episodeId, podcastId, listenedSeconds))
        }

        override suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary {
            val total = events.sumOf { it.third }
            val byPod = events.groupBy { it.second }.mapNotNull { (pid, list) ->
                val p = podcasts.firstOrNull { it.id == pid } ?: return@mapNotNull null
                PodcastListeningStat(pid, p.title, p.imageUrl, list.sumOf { it.third })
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

        override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) {
            val list = playlistItems.getOrPut(playlistId) { mutableListOf() }
            if (episodeId !in list) list.add(episodeId)
        }

        override suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
            playlistItems[playlistId]?.remove(episodeId)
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
