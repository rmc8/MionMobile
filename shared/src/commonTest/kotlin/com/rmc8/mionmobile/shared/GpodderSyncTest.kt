package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GpodderSyncTest {
    private class FakeGpodderClient(
        var subscriptionDelta: Result<GpodderSubscriptionDelta> = Result.success(GpodderSubscriptionDelta()),
        var remoteActions: Result<GpodderEpisodeActionDelta> = Result.success(GpodderEpisodeActionDelta()),
    ) : GpodderClient {
        var lastSubsSinceSeconds: Long? = null
        var lastActionsSinceSeconds: Long? = null
        val uploadedAdds = mutableListOf<String>()
        val uploadedRemoves = mutableListOf<String>()
        val uploadedActions = mutableListOf<GpodderEpisodeAction>()

        override suspend fun fetchSubscriptionChanges(
            config: GpodderServerConfig,
            sinceSeconds: Long,
        ): Result<GpodderSubscriptionDelta> {
            lastSubsSinceSeconds = sinceSeconds
            return subscriptionDelta
        }

        override suspend fun uploadSubscriptionChanges(
            config: GpodderServerConfig,
            add: List<String>,
            remove: List<String>,
        ): Result<Long?> {
            uploadedAdds += add
            uploadedRemoves += remove
            return Result.success(1_700_000_100L)
        }

        override suspend fun fetchEpisodeActions(
            config: GpodderServerConfig,
            sinceSeconds: Long,
        ): Result<GpodderEpisodeActionDelta> {
            lastActionsSinceSeconds = sinceSeconds
            return remoteActions
        }

        override suspend fun uploadEpisodeActions(
            config: GpodderServerConfig,
            actions: List<GpodderEpisodeAction>,
        ): Result<Long?> {
            uploadedActions += actions
            return Result.success(1_700_000_200L)
        }

        override suspend fun fetchDevices(config: GpodderServerConfig): Result<List<GpodderDevice>> =
            Result.success(emptyList())

        override suspend fun saveDevice(
            config: GpodderServerConfig,
            caption: String,
            type: String,
        ): Result<GpodderDevice> =
            Result.success(GpodderDevice(config.normalizedDeviceId, caption, type, 0))

        var remoteFavorites: Result<List<GpodderFavorite>> = Result.success(emptyList())
        val uploadedFavorites = mutableListOf<GpodderFavorite>()
        val deletedFavorites = mutableListOf<GpodderFavorite>()

        override suspend fun fetchFavorites(config: GpodderServerConfig): Result<List<GpodderFavorite>> =
            remoteFavorites

        override suspend fun uploadFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> {
            uploadedFavorites += favorite
            remoteFavorites = Result.success(remoteFavorites.getOrNull().orEmpty() + favorite)
            return Result.success(Unit)
        }

        override suspend fun deleteFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> {
            deletedFavorites += favorite
            remoteFavorites = Result.success(
                remoteFavorites.getOrNull().orEmpty().filterNot {
                    it.podcastUrl == favorite.podcastUrl && it.episodeUrl == favorite.episodeUrl
                },
            )
            return Result.success(Unit)
        }
    }

    private class MinimalGpodderStore : LibraryStore {
        val podcasts = mutableListOf<Podcast>()
        val episodes = mutableListOf<Episode>()
        val progress = mutableMapOf<Long, PlaybackProgress>()
        val completedIds = mutableSetOf<Long>()
        val favoriteEpisodeIds = mutableSetOf<Long>()
        private var nextPodcastId = 1L
        private var nextEpisodeId = 1L

        override suspend fun listPodcasts(): List<Podcast> = podcasts.toList()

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
            for (ep in feed.episodes) {
                if (episodes.none { it.podcastId == podcast.id && it.guid == ep.guid }) {
                    episodes += Episode(
                        id = nextEpisodeId++,
                        podcastId = podcast.id,
                        guid = ep.guid,
                        title = ep.title,
                        audioUrl = ep.audioUrl,
                        durationSeconds = ep.durationSeconds,
                        publishedAt = ep.publishedAt,
                        description = ep.description,
                    )
                }
            }
            return podcast
        }

        override suspend fun deletePodcast(podcastId: Long) {
            val removedIds = episodes.filter { it.podcastId == podcastId }.map { it.id }.toSet()
            removedIds.forEach { progress.remove(it) }
            episodes.removeAll { it.podcastId == podcastId }
            podcasts.removeAll { it.id == podcastId }
        }

        override suspend fun listEpisodes(podcastId: Long): List<Episode> =
            episodes.filter { it.podcastId == podcastId }

        override suspend fun listRecentEpisodes(
            limit: Int,
            offset: Int,
            unplayedOnly: Boolean,
            favoritesOnly: Boolean,
            query: String?,
        ): List<RecentEpisode> {
            if (!favoritesOnly) return emptyList()
            return episodes.filter { it.id in favoriteEpisodeIds }.map { ep ->
                RecentEpisode(
                    episode = ep,
                    podcastTitle = podcasts.firstOrNull { it.id == ep.podcastId }?.title.orEmpty(),
                    podcastImageUrl = null,
                    isFavorited = true,
                    completed = ep.id in completedIds,
                )
            }
        }
        override suspend fun countEpisodes(): Int = episodes.size
        override suspend fun getProgress(episodeId: Long): PlaybackProgress? = progress[episodeId]

        override suspend fun saveProgress(progress: PlaybackProgress, autoCompleteThresholdMs: Long) {
            this.progress[progress.episodeId] = progress
        }

        override suspend fun listEpisodeSyncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState> =
            listEpisodeSyncStates(0L).filter { it.episodeId in episodeIds }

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
            if (existing != null && observedAtMs <= existing.updatedAt) return false
            progress[episodeId] = PlaybackProgress(episodeId, positionMs, durationMs, observedAtMs)
            if (completed) completedIds += episodeId else completedIds -= episodeId
            return true
        }

        override suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) {}
        override suspend fun getPodcastRemoteId(feedUrl: String): Long? = null
        override suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) {}
        override suspend fun getEpisodeRemoteId(episodeId: Long): Long? = null
        override suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? = null
        override suspend fun listBookmarkSyncStates(): List<BookmarkSyncState> = emptyList()
        override suspend fun listQueue(): List<QueueItemView> = emptyList()
        override suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long) {}
        override suspend fun removeFromQueue(episodeId: Long) {}
        override suspend fun reorderQueue(episodeIds: List<Long>) {}
        override suspend fun clearQueue() {}
        override suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView> = emptyList()
        override suspend fun getEpisodeView(episodeId: Long): EpisodeView? = null
        override suspend fun setEpisodeCompleted(episodeId: Long, completed: Boolean, durationMs: Long, updatedAt: Long) {}
        override suspend fun listHistory(limit: Int): List<EpisodeView> = emptyList()
        override suspend fun listBookmarks(episodeId: Long): List<Bookmark> = emptyList()
        override suspend fun addBookmark(episodeId: Long, positionSeconds: Long, note: String?, createdAt: Long): Bookmark =
            error("unused")
        override suspend fun getBookmark(bookmarkId: Long): Bookmark? = null
        override suspend fun updateBookmarkNote(bookmarkId: Long, note: String?) {}
        override suspend fun deleteBookmark(bookmarkId: Long) {}
        override suspend fun recordListening(episodeId: Long, podcastId: Long, listenedSeconds: Long, occurredAt: Long) {}
        override suspend fun listPendingListeningEvents(limit: Int): List<PendingListeningEvent> = emptyList()
        override suspend fun markListeningEventsSynced(ids: List<Long>) {}
        override suspend fun insertRemoteListeningEvent(
            remoteId: Long,
            episodeId: Long,
            listenedSeconds: Long,
            occurredAt: Long,
        ): Boolean = false
        override suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary =
            ListeningStatsSummary(0L, 0, 0, emptyList(), emptyList())
        override suspend fun listDownloads(): List<DownloadRecord> = emptyList()
        override suspend fun getDownload(episodeId: Long): DownloadRecord? = null
        override suspend fun saveDownload(record: DownloadRecord) {}
        override suspend fun deleteDownload(episodeId: Long) {}
        override suspend fun listAllBookmarks(): List<BookmarkView> = emptyList()
        override suspend fun listPlaylists(): List<Playlist> = emptyList()
        override suspend fun createPlaylist(name: String, createdAt: Long): Playlist = error("unused")
        override suspend fun deletePlaylist(playlistId: Long) {}
        override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) {}
        override suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) {}
        override suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>) {}
        override suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView> = emptyList()
        override suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) {}
        override suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) {
            if (favorited) favoriteEpisodeIds += episodeId else favoriteEpisodeIds -= episodeId
        }

        override suspend fun listFavoriteEpisodes(limit: Int): List<EpisodeView> {
            if (limit <= 0) return emptyList()
            return episodes
                .filter { it.id in favoriteEpisodeIds }
                .sortedWith(compareByDescending<Episode> { it.publishedAt }.thenByDescending { it.id })
                .take(limit)
                .mapNotNull { ep ->
                    val podcast = podcasts.firstOrNull { it.id == ep.podcastId } ?: return@mapNotNull null
                    EpisodeView(
                        episode = ep,
                        podcastTitle = podcast.title,
                        podcastImageUrl = podcast.imageUrl,
                        positionMs = progress[ep.id]?.positionMs ?: 0L,
                        durationMs = progress[ep.id]?.durationMs ?: 0L,
                        completed = ep.id in completedIds,
                        updatedAt = progress[ep.id]?.updatedAt ?: 0L,
                        isFavorited = true,
                    )
                }
        }
        override suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? = null
        override suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) {}
        override suspend fun restoreDatabase(bytes: ByteArray): Boolean = false
        override suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary =
            YearReviewSummary(year, 0L, 0, 0, 0, emptyList())
        override suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast = error("unused")
        override suspend fun upsertLocalEpisode(
            podcastId: Long,
            guid: String,
            title: String,
            audioUrl: String,
            durationSeconds: Long,
            publishedAt: Long,
        ): Episode = error("unused")
        override suspend fun listPodcastTags(podcastId: Long): List<String> = emptyList()
        override suspend fun setPodcastTags(podcastId: Long, tags: List<String>) {}
        override suspend fun findOrCreateFolder(name: String): PodcastFolder = error("unused")
        override suspend fun listFolders(): List<PodcastFolder> = emptyList()
        override suspend fun getPodcastFolder(podcastId: Long): PodcastFolder? = null
        override suspend fun setPodcastFolder(podcastId: Long, folderId: Long?) {}
        override suspend fun enqueueOutbox(operation: MionOutboxOperation) {}
        override suspend fun listOutbox(limit: Int): List<MionOutboxOperation> = emptyList()
        override suspend fun deleteOutbox(id: Long) {}
        override suspend fun markOutboxFailed(id: Long, error: String) {}
    }

    private fun validConfig() = GpodderServerConfig(
        baseUrl = "https://gpodder.example/api/2/",
        username = "alice",
        secret = "token",
        deviceId = "",
    )

    private fun feedFor(url: String, title: String, episodeUrl: String, durationSeconds: Long = 600L) = ParsedFeed(
        title = title,
        author = "Host",
        imageUrl = null,
        description = "Desc",
        episodes = listOf(
            ParsedEpisode(
                guid = "guid-$episodeUrl",
                title = "Episode",
                audioUrl = episodeUrl,
                durationSeconds = durationSeconds,
                publishedAt = 1_700_000_000_000L,
                description = null,
            ),
        ),
    )

    @Test
    fun config_normalizesUrlDeviceIdAndValidatesFields() {
        val cfg = validConfig()
        assertEquals("https://gpodder.example", cfg.normalizedBaseUrl)
        assertEquals("alice", cfg.normalizedUsername)
        assertEquals("mionmobile", cfg.normalizedDeviceId)
        assertTrue(cfg.isValid)

        assertFalse(cfg.copy(baseUrl = "ftp://gpodder.example").isValid)
        assertFalse(cfg.copy(username = "   ").isValid)
        assertFalse(cfg.copy(secret = "").isValid)
    }

    @Test
    fun timestamps_roundTripAndParseOffsets() {
        val epochMs = 1_700_000_000_000L // 2023-11-14T22:13:20Z
        val formatted = GpodderTimestamps.formatRfc3339(epochMs)
        assertEquals("2023-11-14T22:13:20Z", formatted)
        assertEquals(epochMs, GpodderTimestamps.parseRfc3339(formatted))

        assertEquals(epochMs, GpodderTimestamps.parseRfc3339("2023-11-15T07:13:20+09:00"))
        assertEquals(epochMs, GpodderTimestamps.parseRfc3339("2023-11-14T17:13:20.123-0500"))
        assertEquals(1_672_531_200_000L, GpodderTimestamps.yearStartMs(2023))
        assertNull(GpodderTimestamps.parseRfc3339(""))
        assertNull(GpodderTimestamps.parseRfc3339("not-a-timestamp"))
    }

    @Test
    fun sync_failsOnInvalidConfig() = runTest {
        val store = MinimalGpodderStore()
        val repository = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feedFor(url, "Show", "https://cdn/ep.mp3")
        })
        val service = GpodderSyncService(repository, FakeGpodderClient())

        val result = service.sync(validConfig().copy(secret = ""), lastSyncAtMs = 0L, knownSubscriptions = emptySet())
        assertTrue(result.isFailure)
    }

    @Test
    fun syncUploadsLocalFavoritesAndAppliesRemoteFavorites() = runTest {
        val store = MinimalGpodderStore()
        val repository = LibraryRepository(
            store = store,
            fetcher = object : RssFetcher {
                override suspend fun fetch(url: String) = ParsedFeed("Podcast", null, null, null, emptyList())
            },
        )
        val feedUrl = "https://example.com/feed.xml"
        val podcast = Podcast(1L, "Podcast", null, feedUrl, null, null)
        val episodeA = Episode(
            id = 1L,
            podcastId = podcast.id,
            guid = "guid-a",
            title = "A",
            audioUrl = "https://example.com/a.mp3",
            durationSeconds = 60,
            publishedAt = 1L,
            description = null,
        )
        val episodeB = Episode(
            id = 2L,
            podcastId = podcast.id,
            guid = "guid-b",
            title = "B",
            audioUrl = "https://example.com/b.mp3",
            durationSeconds = 60,
            publishedAt = 2L,
            description = null,
        )
        store.podcasts += podcast
        store.episodes += listOf(episodeA, episodeB)
        repository.load()
        repository.setEpisodeFavorited(episodeA.id, true)
        val client = FakeGpodderClient().apply {
            remoteFavorites = Result.success(
                listOf(GpodderFavorite(podcastUrl = feedUrl, episodeUrl = episodeB.audioUrl)),
            )
        }
        val config = GpodderServerConfig("https://mion.example.com", "user", "secret", "device")

        val report = GpodderSyncService(repository, client).sync(config, 0L, setOf(feedUrl)).getOrThrow()

        assertEquals(1, report.uploadedFavorites)
        assertEquals(1, report.appliedFavorites)
        assertEquals(
            listOf(GpodderFavorite(podcastUrl = feedUrl, episodeUrl = episodeA.audioUrl)),
            client.uploadedFavorites,
        )
        assertTrue(store.favoriteEpisodeIds.contains(episodeB.id))
    }

    @Test
    fun sync_pullsAndPushesSubscriptionsAndActions() = runTest {
        val feeds = mapOf(
            "https://feed.example/local.xml" to feedFor("https://feed.example/local.xml", "Local", "https://cdn/local-1.mp3"),
            "https://feed.example/remote-add.xml" to feedFor("https://feed.example/remote-add.xml", "Remote", "https://cdn/remote-1.mp3", durationSeconds = 300L),
            "https://feed.example/remove.xml" to feedFor("https://feed.example/remove.xml", "Remove", "https://cdn/remove-1.mp3"),
        )
        val store = MinimalGpodderStore()
        val repository = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feeds.getValue(url)
        })
        repository.addPodcast("https://feed.example/local.xml").getOrThrow()
        repository.addPodcast("https://feed.example/remove.xml").getOrThrow()
        val localEp = store.episodes.first { it.audioUrl == "https://cdn/local-1.mp3" }
        store.progress[localEp.id] = PlaybackProgress(
            episodeId = localEp.id,
            positionMs = 120_000L,
            durationMs = 600_000L,
            updatedAt = 1_700_000_050_000L,
        )

        val client = FakeGpodderClient(
            subscriptionDelta = Result.success(
                GpodderSubscriptionDelta(
                    add = listOf("https://feed.example/remote-add.xml"),
                    remove = listOf("https://feed.example/remove.xml"),
                ),
            ),
            remoteActions = Result.success(
                GpodderEpisodeActionDelta(
                    actions = listOf(
                        GpodderEpisodeAction(
                            podcastUrl = "https://feed.example/remote-add.xml",
                            episodeUrl = "https://cdn/remote-1.mp3",
                            action = "play",
                            positionSeconds = 290L,
                            totalSeconds = 300L,
                            timestampSeconds = 1_700_000_060L,
                        ),
                        GpodderEpisodeAction(
                            podcastUrl = "https://feed.example/unknown.xml",
                            episodeUrl = "https://cdn/unknown.mp3",
                            action = "play",
                            positionSeconds = 10L,
                            totalSeconds = 100L,
                            timestampSeconds = 1_700_000_060L,
                        ),
                    ),
                ),
            ),
        )
        val service = GpodderSyncService(repository, client)

        val report = service.sync(
            config = validConfig(),
            lastSyncAtMs = 1_700_000_000_000L,
            knownSubscriptions = setOf("https://feed.example/remove.xml", "https://feed.example/stale.xml"),
            subscriptionCursorSeconds = 1_700_000_000L,
            actionCursorSeconds = 1_700_000_000L,
        ).getOrThrow()

        assertEquals(1_700_000_000L, client.lastSubsSinceSeconds)
        assertEquals(1_700_000_000L, client.lastActionsSinceSeconds)
        assertEquals(1_700_000_100L, report.subscriptionCursorSeconds)
        assertEquals(1_700_000_200L, report.actionCursorSeconds)
        assertEquals(1, report.addedSubscriptions)
        assertEquals(1, report.removedSubscriptions)
        assertEquals(2, report.uploadedSubscriptions)
        assertEquals(1, report.uploadedActions)
        assertEquals(1, report.appliedActions)
        assertEquals(
            setOf("https://feed.example/local.xml", "https://feed.example/remote-add.xml"),
            report.knownSubscriptions,
        )
        assertEquals(listOf("https://feed.example/local.xml"), client.uploadedAdds)
        assertEquals(listOf("https://feed.example/stale.xml"), client.uploadedRemoves)
        assertEquals(1, client.uploadedActions.size)
        assertEquals(120L, client.uploadedActions.first().positionSeconds)
        assertEquals(600L, client.uploadedActions.first().totalSeconds)

        val remoteEp = store.episodes.first { it.audioUrl == "https://cdn/remote-1.mp3" }
        val remoteProgress = store.progress[remoteEp.id]
        assertNotNull(remoteProgress)
        assertEquals(290_000L, remoteProgress.positionMs)
        assertTrue(remoteEp.id in store.completedIds)
    }

    @Test
    fun syncFavoritesHandlesAddRemoteDeleteLocalDeleteAndResync() = runTest {
        val store = MinimalGpodderStore()
        val repository = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feedFor(url, "Podcast", "https://cdn/episode.mp3")
        })
        val podcast = repository.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repository.episodes(podcast.id).single()
        val client = FakeGpodderClient()
        val service = GpodderSyncService(repository, client)

        repository.setEpisodeFavorited(episode.id, true)
        val first = service.sync(validConfig(), 0L, setOf(podcast.feedUrl)).getOrThrow()
        assertEquals(1, first.uploadedFavorites)
        assertEquals(1, first.favoriteBaseline.size)
        assertEquals(1, client.remoteFavorites.getOrThrow().size)

        client.remoteFavorites = Result.success(emptyList())
        val second = service.sync(
            validConfig(),
            0L,
            setOf(podcast.feedUrl),
            knownFavorites = first.favoriteBaseline,
        ).getOrThrow()
        assertEquals(1, second.deletedLocalFavorites)
        assertEquals(0, second.deletedRemoteFavorites)
        assertFalse(store.favoriteEpisodeIds.contains(episode.id))
        assertTrue(second.favoriteBaseline.isEmpty())

        repository.setEpisodeFavorited(episode.id, true)
        val third = service.sync(
            validConfig(),
            0L,
            setOf(podcast.feedUrl),
            knownFavorites = second.favoriteBaseline,
        ).getOrThrow()
        assertEquals(1, third.uploadedFavorites)
        assertEquals(1, third.favoriteBaseline.size)
        assertEquals(1, client.remoteFavorites.getOrThrow().size)

        repository.setEpisodeFavorited(episode.id, false)
        val fourth = service.sync(
            validConfig(),
            0L,
            setOf(podcast.feedUrl),
            knownFavorites = third.favoriteBaseline,
        ).getOrThrow()
        assertEquals(1, fourth.deletedRemoteFavorites)
        assertEquals(1, client.deletedFavorites.size)
        assertTrue(client.remoteFavorites.getOrThrow().isEmpty())
        assertTrue(fourth.favoriteBaseline.isEmpty())

        val fifth = service.sync(
            validConfig(),
            0L,
            setOf(podcast.feedUrl),
            knownFavorites = fourth.favoriteBaseline,
        ).getOrThrow()
        assertEquals(0, fifth.uploadedFavorites)
        assertEquals(0, fifth.deletedRemoteFavorites)
        assertEquals(0, fifth.deletedLocalFavorites)
        assertEquals(1, client.deletedFavorites.size)
    }

    @Test
    fun failedRemoteSubscriptionAddsAreRetriedOnNextSync() = runTest {
        val store = MinimalGpodderStore()
        var failFetch = true
        val repository = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String): ParsedFeed {
                if (failFetch) throw IllegalStateException("feed unavailable")
                return feedFor(url, "Podcast", "https://cdn/episode.mp3")
            }
        })
        val feedUrl = "https://feed.example/remote.xml"
        val client = FakeGpodderClient(
            subscriptionDelta = Result.success(GpodderSubscriptionDelta(add = listOf(feedUrl))),
        )
        val service = GpodderSyncService(repository, client)

        val first = service.sync(validConfig(), 0L, emptySet()).getOrThrow()
        assertEquals(0, first.addedSubscriptions)
        assertEquals(setOf(feedUrl), first.pendingSubscriptionAdds)

        // Server no longer returns the add because the cursor advanced, but the pending URL is retried.
        client.subscriptionDelta = Result.success(GpodderSubscriptionDelta())
        failFetch = false
        val second = service.sync(
            validConfig(),
            0L,
            emptySet(),
            pendingSubscriptionAdds = first.pendingSubscriptionAdds,
        ).getOrThrow()
        assertEquals(1, second.addedSubscriptions)
        assertTrue(second.pendingSubscriptionAdds.isEmpty())
        assertEquals(listOf(feedUrl), repository.podcasts.value.map { it.feedUrl })
    }

    @Test
    fun syncUsesServerCursorAndReturnsLatestServerTimestamp() = runTest {
        val store = MinimalGpodderStore()
        val repository = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feedFor(url, "Podcast", "https://cdn/episode.mp3")
        })
        val client = FakeGpodderClient(
            subscriptionDelta = Result.success(GpodderSubscriptionDelta(timestampSeconds = 500L)),
            remoteActions = Result.success(GpodderEpisodeActionDelta(timestampSeconds = 600L)),
        )
        val service = GpodderSyncService(repository, client)

        val report = service.sync(
            validConfig(),
            999_000L,
            emptySet(),
            subscriptionCursorSeconds = 400L,
            actionCursorSeconds = 400L,
        ).getOrThrow()

        assertEquals(400L, client.lastSubsSinceSeconds)
        assertEquals(400L, client.lastActionsSinceSeconds)
        assertEquals(500L, report.subscriptionCursorSeconds)
        assertEquals(600L, report.actionCursorSeconds)
    }
}
