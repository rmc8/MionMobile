package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryRepositoryTest {
    private class FakeStore : LibraryStore {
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

        override suspend fun saveProgress(progress: PlaybackProgress, autoCompleteThresholdMs: Long) {
            this.progress[progress.episodeId] = progress
            val reachedEnd = progress.durationMs > 0L &&
                progress.positionMs >= progress.durationMs - autoCompleteThresholdMs
            if (reachedEnd) completedIds.add(progress.episodeId)
        }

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

        override suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) {
            podcastRemoteIds[feedUrl] = remoteId
        }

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

    private class FakeGpodderClient : GpodderClient {
        var remoteDelta = GpodderSubscriptionDelta()
        var remoteActions = emptyList<GpodderEpisodeAction>()
        var uploadedAdds = emptyList<String>()
        var uploadedRemoves = emptyList<String>()
        var uploadedActions = emptyList<GpodderEpisodeAction>()

        override suspend fun fetchSubscriptionChanges(
            config: GpodderServerConfig,
            sinceSeconds: Long,
        ): Result<GpodderSubscriptionDelta> = Result.success(remoteDelta)

        override suspend fun uploadSubscriptionChanges(
            config: GpodderServerConfig,
            add: List<String>,
            remove: List<String>,
        ): Result<Long?> {
            uploadedAdds = add
            uploadedRemoves = remove
            return Result.success(1L)
        }

        override suspend fun fetchEpisodeActions(
            config: GpodderServerConfig,
            sinceSeconds: Long,
        ): Result<List<GpodderEpisodeAction>> = Result.success(remoteActions)

        override suspend fun uploadEpisodeActions(
            config: GpodderServerConfig,
            actions: List<GpodderEpisodeAction>,
        ): Result<Long?> {
            uploadedActions = actions
            return Result.success(1L)
        }
    }

    @Test
    fun gpodderTimestampsRoundTrip() {
        assertEquals("1970-01-01T00:00:00Z", GpodderTimestamps.formatRfc3339(0L))
        assertEquals("2026-12-25T12:34:56Z", GpodderTimestamps.formatRfc3339(GpodderTimestamps.parseRfc3339("2026-12-25T12:34:56")!!))
        assertEquals(
            GpodderTimestamps.parseRfc3339("2026-12-25T12:34:56Z"),
            GpodderTimestamps.parseRfc3339("2026-12-25T21:34:56+09:00"),
        )
        assertEquals(null, GpodderTimestamps.parseRfc3339("not-a-date"))
    }

    @Test
    fun gpodderSyncUploadsLocalProgressAndAppliesNewerRemote() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 5_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        repo.saveProgress(episode.id, 12_000L, 60_000L)

        val client = FakeGpodderClient().apply {
            remoteActions = listOf(
                GpodderEpisodeAction(
                    podcastUrl = "https://example.com/feed.xml",
                    episodeUrl = "https://example.com/1.mp3",
                    action = "play",
                    positionSeconds = 30L,
                    totalSeconds = 60L,
                    timestampSeconds = 6L,
                ),
            )
        }
        val service = GpodderSyncService(repo, client)
        val config = GpodderServerConfig("https://mion.example.com", "user", "key", "device")
        val report = service.sync(config, lastSyncAtMs = 1_000L, knownSubscriptions = setOf("https://example.com/feed.xml")).getOrThrow()

        assertEquals(1, report.uploadedActions)
        assertEquals(0, report.uploadedSubscriptions)
        assertEquals(1, report.appliedActions)
        assertEquals(30_000L, repo.progress(episode.id)?.positionMs)
    }

    @Test
    fun gpodderBaseUrlAcceptsApi2Suffix() {
        assertEquals(
            "https://mion.example.com",
            GpodderServerConfig("https://mion.example.com/api/2/", "user", "key", "device").normalizedBaseUrl,
        )
        assertEquals(
            "https://mion.example.com/sub",
            GpodderServerConfig("https://mion.example.com/sub/", "user", "key", "device").normalizedBaseUrl,
        )
    }

    @Test
    fun gpodderSyncPushesLocalUnsubscribe() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })
        val client = FakeGpodderClient()
        val service = GpodderSyncService(repo, client)
        val config = GpodderServerConfig("https://mion.example.com", "user", "key", "device")

        val report = service.sync(
            config,
            lastSyncAtMs = 1_000L,
            knownSubscriptions = setOf("https://example.com/removed.xml"),
        ).getOrThrow()

        assertEquals(listOf("https://example.com/removed.xml"), client.uploadedRemoves)
        assertEquals(1, report.uploadedSubscriptions)
    }

    private class FakeMionClient : MionClient {
        var remotePodcasts = emptyList<MionRemotePodcast>()
        var remoteEpisodes = emptyList<MionRemoteEpisode>()
        var uploadedProgress = emptyList<MionProgressUpdate>()
        var remoteBookmarks = mutableListOf<MionRemoteBookmark>()
        var importedBookmarks = emptyList<MionBookmarkImport>()
        val deletedBookmarks = mutableListOf<Pair<Long, Long>>()
        val addedPodcastUrls = mutableListOf<String>()
        val unsubscribedPodcastIds = mutableListOf<Long>()
        var nextRemotePodcastId = 500L
        var remoteProgress = MionProgressSnapshot(0L, emptyList())
        var uploadedListeningEvents = emptyList<MionListeningEventUpload>()
        var remoteListeningEvents = emptyList<MionRemoteListeningEvent>()
        var remoteListeningServerTimeMs = 0L
        var remoteQueueIds = mutableListOf<Long>()
        val addedQueueIds = mutableListOf<Long>()
        val removedQueueIds = mutableListOf<Long>()
        val reorderedQueueIds = mutableListOf<List<Long>>()

        override suspend fun testConnection(config: MionServerConfig) = Result.success(MionServerInfo("0.1.0"))

        override suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>> =
            Result.success(remotePodcasts)

        override suspend fun fetchEpisodes(
            config: MionServerConfig,
            podcastRemoteId: Long,
            limit: Int,
            offset: Int,
        ): Result<List<MionRemoteEpisode>> =
            Result.success(if (offset == 0) remoteEpisodes.take(limit) else emptyList())

        override suspend fun uploadProgress(
            config: MionServerConfig,
            updates: List<MionProgressUpdate>,
        ): Result<Unit> {
            uploadedProgress = updates
            return Result.success(Unit)
        }

        override suspend fun fetchProgress(config: MionServerConfig): Result<MionProgressSnapshot> =
            Result.success(remoteProgress)

        override suspend fun uploadListeningEvents(
            config: MionServerConfig,
            events: List<MionListeningEventUpload>,
        ): Result<Int> {
            uploadedListeningEvents = uploadedListeningEvents + events
            return Result.success(events.size)
        }

        override suspend fun fetchListeningEvents(
            config: MionServerConfig,
            afterId: Long,
            limit: Int,
        ): Result<MionListeningEventPage> {
            val items = remoteListeningEvents.filter { it.id > afterId }.sortedBy { it.id }.take(limit)
            val lastId = items.lastOrNull()?.id ?: afterId
            val hasMore = remoteListeningEvents.any { it.id > lastId }
            return Result.success(
                MionListeningEventPage(
                    serverTimeMs = remoteListeningServerTimeMs,
                    items = items,
                    hasMore = hasMore,
                    nextAfterId = lastId,
                ),
            )
        }

        override suspend fun fetchBookmarks(config: MionServerConfig): Result<List<MionRemoteBookmark>> =
            Result.success(remoteBookmarks.toList())

        override suspend fun importBookmarks(
            config: MionServerConfig,
            bookmarks: List<MionBookmarkImport>,
        ): Result<Unit> {
            importedBookmarks = bookmarks
            for (item in bookmarks) {
                val ep = remoteEpisodes.firstOrNull { it.guid == item.episodeGuid } ?: continue
                val existingIdx = remoteBookmarks.indexOfFirst {
                    it.episodeId == ep.id && it.positionSeconds == item.positionSeconds
                }
                if (existingIdx >= 0) {
                    if (!item.note.isNullOrBlank()) {
                        remoteBookmarks[existingIdx] = remoteBookmarks[existingIdx].copy(note = item.note)
                    }
                } else {
                    val newId = (remoteBookmarks.maxOfOrNull { it.id } ?: 0L) + 1L
                    remoteBookmarks.add(
                        MionRemoteBookmark(newId, ep.id, ep.guid, item.positionSeconds, item.note, 1_000L, 1_000L),
                    )
                }
            }
            return Result.success(Unit)
        }

        override suspend fun deleteBookmark(
            config: MionServerConfig,
            episodeId: Long,
            bookmarkId: Long,
        ): Result<Unit> {
            deletedBookmarks += episodeId to bookmarkId
            remoteBookmarks.removeAll { it.episodeId == episodeId && it.id == bookmarkId }
            return Result.success(Unit)
        }

        override suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray> =
            Result.success(byteArrayOf(1, 2, 3))

        override suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>> =
            Result.success(remoteQueueIds.toList())

        override suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit> {
            addedQueueIds += episodeId
            if (episodeId !in remoteQueueIds) remoteQueueIds.add(episodeId)
            return Result.success(Unit)
        }

        override suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit> {
            removedQueueIds += episodeId
            remoteQueueIds.remove(episodeId)
            return Result.success(Unit)
        }

        override suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit> {
            reorderedQueueIds += episodeIds
            remoteQueueIds.clear()
            remoteQueueIds.addAll(episodeIds)
            return Result.success(Unit)
        }

        override suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>> =
            Result.success(emptyList())

        override suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long> =
            Result.success(1L)

        override suspend fun fetchPlaylistEpisodeIds(config: MionServerConfig, playlistId: Long): Result<List<Long>> =
            Result.success(emptyList())

        override suspend fun addPlaylistItem(
            config: MionServerConfig,
            playlistId: Long,
            episodeId: Long,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun removePlaylistItem(
            config: MionServerConfig,
            playlistId: Long,
            episodeId: Long,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun reorderPlaylist(
            config: MionServerConfig,
            playlistId: Long,
            episodeIds: List<Long>,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun fetchTranscript(
            config: MionServerConfig,
            remoteEpisodeId: Long,
        ): Result<MionTranscript?> = Result.success(null)

        override suspend fun semanticSearch(
            config: MionServerConfig,
            query: String,
            limit: Int,
        ): Result<List<MionSearchResult>> = Result.success(emptyList())

        override suspend fun askLibrary(
            config: MionServerConfig,
            question: String,
            limit: Int,
        ): Result<MionAskAnswer> = Result.success(MionAskAnswer("", emptyList()))

        override suspend fun addPodcast(config: MionServerConfig, rssUrl: String): Result<MionAddedPodcast> {
            addedPodcastUrls += rssUrl
            val existing = remotePodcasts.firstOrNull { it.rssUrl == rssUrl }
            val id = existing?.id ?: nextRemotePodcastId++
            if (existing != null) {
                remotePodcasts = remotePodcasts.map {
                    if (it.id == existing.id) it.copy(subscribed = true) else it
                }
            } else {
                remotePodcasts = remotePodcasts + MionRemotePodcast(id, rssUrl, "Show", null, null, false, true, false)
            }
            return Result.success(MionAddedPodcast(id, rssUrl, "Show", null))
        }

        override suspend fun unsubscribePodcast(config: MionServerConfig, podcastRemoteId: Long): Result<Unit> {
            unsubscribedPodcastIds += podcastRemoteId
            remotePodcasts = remotePodcasts.map {
                if (it.id == podcastRemoteId) it.copy(subscribed = false) else it
            }
            return Result.success(Unit)
        }

        override suspend fun fetchStatsOverview(config: MionServerConfig): Result<MionStatsOverview> =
            Result.success(
                MionStatsOverview(
                    totalSeconds = 0L,
                    sessionCount = 0L,
                    avgSessionSeconds = 0L,
                    speedSavedSeconds = 0L,
                    skipSavedSeconds = 0L,
                    topPodcasts = emptyList(),
                ),
            )
    }

    @Test
    fun mionLibrarySyncMapsRemoteIdsAndUploadsProgressAndBookmarks() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 5_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        repo.saveProgress(episode.id, 12_000L, 60_000L)
        repo.addBookmark(episode.id, 30L, "note")

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(
                    id = 10L,
                    rssUrl = "https://example.com/feed.xml",
                    title = "Test Show",
                    author = null,
                    imageUrl = null,
                    isFavorited = false,
                    subscribed = true,
                    isLocal = false,
                ),
            )
            remoteEpisodes = listOf(
                MionRemoteEpisode(id = 101L, guid = "ep-1", audioUrl = "https://example.com/1.mp3"),
            )
        }
        val service = MionLibrarySyncService(repo, client)
        val report = service.sync(
            MionServerConfig("https://mion.example.com", "key"),
            lastSyncAtMs = 1_000L,
        ).getOrThrow()

        assertEquals(1, report.mappedPodcasts)
        assertEquals(1, report.mappedEpisodes)
        assertEquals(1, report.uploadedProgress)
        assertEquals(1, report.importedBookmarks)
        assertEquals(101L, client.uploadedProgress.single().episodeId)
        assertEquals(12L, client.uploadedProgress.single().positionSeconds)
        assertEquals("ep-1", client.importedBookmarks.single().episodeGuid)
        assertEquals(101L, repo.episodeRemoteId(episode.id))
    }

    @Test
    fun mionSyncUploadsLocalListeningSessionsAndMarksThemSynced() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 5_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        repo.recordListening(episode.id, podcast.id, 20L)
        repo.recordListening(episode.id, podcast.id, 10L)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"))
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        val report = service.sync(config, lastSyncAtMs = 1_000L, deviceId = "dev-a").getOrThrow()

        assertEquals(1, report.uploadedListeningEvents)
        val uploaded = client.uploadedListeningEvents.single()
        assertEquals("dev-a:1", uploaded.clientEventId)
        assertEquals(101L, uploaded.episodeId)
        assertEquals(30L, uploaded.deltaSeconds)
        assertEquals(5_000L, uploaded.atMs)
        assertTrue(store.listeningEvents.all { it.synced })

        val second = service.sync(config, lastSyncAtMs = 1_000L, deviceId = "dev-a").getOrThrow()
        assertEquals(0, second.uploadedListeningEvents)
        assertEquals(1, client.uploadedListeningEvents.size)
    }

    @Test
    fun mionSyncImportsRemoteListeningEventsAndSkipsOwnEvents() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 100_000L })
        repo.addPodcast("https://example.com/feed.xml").getOrThrow()

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"))
            remoteListeningEvents = listOf(
                MionRemoteListeningEvent(7L, 101L, null, 45L, 10L),
                MionRemoteListeningEvent(8L, 101L, "dev-a:1", 20L, 20L),
            )
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        val report = service.sync(config, lastSyncAtMs = 1_000L, listeningCursor = 0L, deviceId = "dev-a").getOrThrow()

        assertEquals(1, report.importedListeningEvents)
        assertEquals(8L, report.listeningCursor)
        assertEquals(45L, repo.listeningStats(days = 84).totalSeconds)

        val again = service.sync(
            config,
            lastSyncAtMs = 1_000L,
            listeningCursor = report.listeningCursor,
            deviceId = "dev-a",
        ).getOrThrow()
        assertEquals(0, again.importedListeningEvents)
        assertEquals(45L, repo.listeningStats(days = 84).totalSeconds)
    }

    @Test
    fun mionSyncPullsNewerRemoteProgressAndKeepsNewerLocalProgress() = runTest {
        var now = 5_000L
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { now })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        repo.saveProgress(episode.id, 10_000L, 60_000L)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"))
            remoteProgress = MionProgressSnapshot(
                serverTimeMs = 0L,
                items = listOf(MionRemoteProgress(101L, 30L, 60L, false, 10L)),
            )
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        val remoteWins = service.sync(config, lastSyncAtMs = 1_000L).getOrThrow()
        assertEquals(1, remoteWins.appliedRemoteProgress)
        assertEquals(0, remoteWins.uploadedProgress)
        assertEquals(30_000L, repo.progress(episode.id)?.positionMs)

        now = 20_000L
        repo.saveProgress(episode.id, 40_000L, 60_000L)
        client.remoteProgress = MionProgressSnapshot(
            serverTimeMs = 0L,
            items = listOf(MionRemoteProgress(101L, 15L, 60L, false, 15L)),
        )

        val localWins = service.sync(config, lastSyncAtMs = 1_000L).getOrThrow()
        assertEquals(0, localWins.appliedRemoteProgress)
        assertEquals(1, localWins.uploadedProgress)
        assertEquals(40_000L, repo.progress(episode.id)?.positionMs)
        assertEquals(101L, client.uploadedProgress.single().episodeId)
        assertEquals(40L, client.uploadedProgress.single().positionSeconds)
    }

    @Test
    fun mionSyncMergesQueueChangesInBothDirections() = runTest {
        val store = FakeStore()
        val multiFeed = ParsedFeed(
            title = "Multi Show",
            author = "Host",
            description = null,
            imageUrl = null,
            episodes = listOf(
                ParsedEpisode("g1", "E1", "https://example.com/1.mp3", 120, 100L, null),
                ParsedEpisode("g2", "E2", "https://example.com/2.mp3", 180, 200L, null),
            ),
        )
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = multiFeed
        }, now = { 1_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episodes = repo.episodes(podcast.id)
        val ep1 = episodes.first { it.guid == "g1" }
        val ep2 = episodes.first { it.guid == "g2" }
        repo.enqueue(ep2.id)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Multi Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(
                MionRemoteEpisode(101L, "g1", "https://example.com/1.mp3"),
                MionRemoteEpisode(102L, "g2", "https://example.com/2.mp3"),
            )
            remoteQueueIds = mutableListOf(101L)
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        // Local added ep2 and removed ep1; push that change to the server.
        val pushed = service.sync(config, lastSyncAtMs = 1_000L, queueRemoteIds = listOf(101L)).getOrThrow()
        assertEquals(1, pushed.syncedQueueItems)
        assertEquals(listOf(102L), pushed.queueRemoteIds)
        assertEquals(listOf(101L), client.removedQueueIds)
        assertEquals(listOf(102L), client.addedQueueIds)
        assertEquals(listOf(102L), client.remoteQueueIds)
        assertEquals(listOf("E2"), repo.queue().map { it.episode.title })

        // Local queue is unchanged; a remote removal and addition is adopted locally.
        client.remoteQueueIds.clear()
        client.remoteQueueIds.add(101L)
        val pulled = service.sync(config, lastSyncAtMs = 1_000L, queueRemoteIds = pushed.queueRemoteIds).getOrThrow()
        assertEquals(listOf(101L), pulled.queueRemoteIds)
        assertEquals(listOf("E1"), repo.queue().map { it.episode.title })
        assertEquals(emptyList(), client.removedQueueIds.drop(1))
        assertEquals(emptyList(), client.addedQueueIds.drop(1))

        // Clearing the local queue now propagates because a baseline exists.
        repo.clearQueue()
        val cleared = service.sync(config, lastSyncAtMs = 1_000L, queueRemoteIds = pulled.queueRemoteIds).getOrThrow()
        assertEquals(emptyList(), cleared.queueRemoteIds)
        assertTrue(repo.queue().isEmpty())
        assertTrue(client.remoteQueueIds.isEmpty())
    }

    @Test
    fun mionSyncSyncsSubscriptionsBidirectionally() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed.copy(title = url.substringAfterLast('/'))
        }, now = { 1_000L })
        repo.addPodcast("https://example.com/local.xml").getOrThrow()

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(20L, "https://example.com/remote.xml", "Remote", null, null, true, true, false),
            )
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        // First sync unions local and remote subscriptions.
        val first = service.sync(config, lastSyncAtMs = 0L).getOrThrow()
        assertEquals(1, first.addedSubscriptions)
        assertEquals(1, first.uploadedSubscriptions)
        assertEquals(listOf("https://example.com/local.xml"), client.addedPodcastUrls)
        assertEquals(
            setOf("https://example.com/local.xml", "https://example.com/remote.xml"),
            first.subscriptionBaseline,
        )
        assertEquals(
            setOf("https://example.com/local.xml", "https://example.com/remote.xml"),
            repo.podcasts.value.map { it.feedUrl }.toSet(),
        )
        assertTrue(repo.podcasts.value.first { it.feedUrl == "https://example.com/remote.xml" }.isFavorited)

        // Second sync: unsubscribe local.xml locally, unsubscribe remote.xml remotely, and add remote2.xml remotely.
        val localPodcast = repo.podcasts.value.first { it.feedUrl == "https://example.com/local.xml" }
        repo.removePodcast(localPodcast.id)
        client.remotePodcasts = client.remotePodcasts.map {
            if (it.rssUrl == "https://example.com/remote.xml") it.copy(subscribed = false) else it
        } + MionRemotePodcast(30L, "https://example.com/remote2.xml", "Remote2", null, null, false, true, false)

        val second = service.sync(
            config,
            lastSyncAtMs = 1_000L,
            knownSubscriptions = first.subscriptionBaseline,
        ).getOrThrow()
        assertEquals(1, second.removedRemoteSubscriptions)
        assertEquals(1, second.removedLocalSubscriptions)
        assertEquals(1, second.addedSubscriptions)
        assertEquals(listOf(500L), client.unsubscribedPodcastIds)
        assertEquals(setOf("https://example.com/remote2.xml"), second.subscriptionBaseline)
        assertEquals(listOf("https://example.com/remote2.xml"), repo.podcasts.value.map { it.feedUrl })
    }

    @Test
    fun mionSyncSyncsBookmarksBidirectionally() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 2_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val ep = repo.episodes(podcast.id).single()
        repo.addBookmark(ep.id, 30L, "local note")
        repo.addBookmark(ep.id, 90L, null)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(
                MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"),
            )
            remoteBookmarks = mutableListOf(
                MionRemoteBookmark(1L, 101L, "ep-1", 60L, "remote note", 1_000L, 1_000L),
                MionRemoteBookmark(2L, 101L, "ep-1", 90L, "filled from remote", 1_500L, 1_500L),
            )
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        // First sync unions bookmarks and fills missing local note.
        val first = service.sync(config, lastSyncAtMs = 0L).getOrThrow()
        assertEquals(1, first.importedBookmarks)
        assertEquals(1, first.appliedRemoteBookmarks)
        assertEquals(setOf("101:30", "101:60", "101:90"), first.bookmarkBaseline)
        assertEquals(listOf(30L, 60L, 90L), repo.bookmarks(ep.id).map { it.positionSeconds })
        assertEquals("filled from remote", repo.bookmarks(ep.id).first { it.positionSeconds == 90L }.note)
        assertEquals(setOf(30L, 60L, 90L), client.remoteBookmarks.map { it.positionSeconds }.toSet())

        // Second sync: delete 30s locally, delete 60s remotely, add 120s remotely and 150s locally.
        val bm30 = repo.bookmarks(ep.id).first { it.positionSeconds == 30L }
        repo.deleteBookmark(bm30.id)
        repo.addBookmark(ep.id, 150L, "new local")
        client.remoteBookmarks.removeAll { it.positionSeconds == 60L }
        client.remoteBookmarks.add(
            MionRemoteBookmark(4L, 101L, "ep-1", 120L, "new remote", 3_000L, 3_000L),
        )

        val second = service.sync(
            config,
            lastSyncAtMs = 2_000L,
            knownBookmarkKeys = first.bookmarkBaseline,
        ).getOrThrow()
        assertEquals(1, second.deletedRemoteBookmarks)
        assertEquals(1, second.deletedLocalBookmarks)
        assertEquals(1, second.appliedRemoteBookmarks)
        assertEquals(1, second.importedBookmarks)
        assertEquals(setOf("101:90", "101:120", "101:150"), second.bookmarkBaseline)
        assertEquals(listOf(90L, 120L, 150L), repo.bookmarks(ep.id).map { it.positionSeconds })
        assertEquals(setOf(90L, 120L, 150L), client.remoteBookmarks.map { it.positionSeconds }.toSet())
    }
}
