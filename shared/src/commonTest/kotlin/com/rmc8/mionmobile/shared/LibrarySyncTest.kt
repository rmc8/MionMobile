package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
class LibrarySyncTest {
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

        var actionTimestampSeconds: Long? = null

        override suspend fun fetchEpisodeActions(
            config: GpodderServerConfig,
            sinceSeconds: Long,
        ): Result<GpodderEpisodeActionDelta> = Result.success(
            GpodderEpisodeActionDelta(actions = remoteActions, timestampSeconds = actionTimestampSeconds),
        )

        override suspend fun uploadEpisodeActions(
            config: GpodderServerConfig,
            actions: List<GpodderEpisodeAction>,
        ): Result<Long?> {
            uploadedActions = actions
            return Result.success(1L)
        }

        var devices = emptyList<GpodderDevice>()
        var savedDevice: GpodderDevice? = null

        override suspend fun fetchDevices(config: GpodderServerConfig): Result<List<GpodderDevice>> =
            Result.success(devices)

        override suspend fun saveDevice(
            config: GpodderServerConfig,
            caption: String,
            type: String,
        ): Result<GpodderDevice> {
            val saved = GpodderDevice(config.normalizedDeviceId, caption, type, 0)
            savedDevice = saved
            return Result.success(saved)
        }

        var remoteFavorites: Result<List<GpodderFavorite>> = Result.success(emptyList())
        val uploadedFavorites = mutableListOf<GpodderFavorite>()

        override suspend fun fetchFavorites(config: GpodderServerConfig): Result<List<GpodderFavorite>> =
            remoteFavorites

        override suspend fun uploadFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> {
            uploadedFavorites += favorite
            return Result.success(Unit)
        }

        override suspend fun deleteFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> =
            Result.success(Unit)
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
        val outboxCallLog = mutableListOf<String>()
        var failOnCall: String? = null
        var clearedQueue = false

        override suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo> =
            Result.success(MionServerInfo(version = "0.1.12"))

        override suspend fun fetchAuthMe(config: MionServerConfig): Result<MionAuthMe> =
            Result.success(MionAuthMe("admin"))

        override suspend fun exchangePairingCode(config: MionServerConfig, code: String): Result<String> =
            Result.success("exchanged-key")

        override suspend fun fetchMediaCapabilities(config: MionServerConfig): Result<MionMediaCapabilities> =
            Result.success(MionMediaCapabilities())

        override suspend fun streamSyncEvents(
            config: MionServerConfig,
            lastEventId: Long,
            onEvent: suspend (MionSyncEvent) -> Unit,
        ): Result<Unit> = Result.success(Unit)

        var restoredBackup: ByteArray? = null
        override suspend fun restoreBackup(config: MionServerConfig, backupBytes: ByteArray): Result<Unit> {
            restoredBackup = backupBytes
            return Result.success(Unit)
        }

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
            outboxCallLog += "uploadProgress:${updates.joinToString(",") { "${it.episodeId}:${it.finished}:${it.positionSeconds}" }}"
            if (failOnCall == "uploadProgress") return Result.failure(IllegalStateException("uploadProgress failed"))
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
            outboxCallLog += "importBookmarks:${bookmarks.joinToString(",") { "${it.episodeGuid}@${it.positionSeconds}" }}"
            if (failOnCall == "importBookmarks") return Result.failure(IllegalStateException("importBookmarks failed"))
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
            outboxCallLog += "deleteBookmark:$episodeId:$bookmarkId"
            deletedBookmarks += episodeId to bookmarkId
            remoteBookmarks.removeAll { it.episodeId == episodeId && it.id == bookmarkId }
            return Result.success(Unit)
        }

        override suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray> =
            Result.success(byteArrayOf(1, 2, 3))

        override suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>> =
            Result.success(remoteQueueIds.toList())

        override suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit> {
            outboxCallLog += "addQueueItem:$episodeId:$playNext"
            addedQueueIds += episodeId
            if (episodeId !in remoteQueueIds) remoteQueueIds.add(episodeId)
            return Result.success(Unit)
        }

        override suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit> {
            outboxCallLog += "removeQueueItem:$episodeId"
            removedQueueIds += episodeId
            remoteQueueIds.remove(episodeId)
            return Result.success(Unit)
        }

        override suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit> {
            outboxCallLog += "reorderQueue:${episodeIds.joinToString(",")}"
            reorderedQueueIds += episodeIds
            remoteQueueIds.clear()
            remoteQueueIds.addAll(episodeIds)
            return Result.success(Unit)
        }

        override suspend fun clearQueue(config: MionServerConfig): Result<Unit> {
            outboxCallLog += "clearQueue"
            clearedQueue = true
            remoteQueueIds.clear()
            return Result.success(Unit)
        }

        var remotePlaylists = mutableListOf<MionRemotePlaylist>()
        val remotePlaylistItems = mutableMapOf<Long, MutableList<Long>>()
        var nextRemotePlaylistId = 700L
        val deletedPlaylistIds = mutableListOf<Long>()

        override suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>> =
            Result.success(remotePlaylists.toList())

        override suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long> {
            val id = nextRemotePlaylistId++
            remotePlaylists += MionRemotePlaylist(id = id, name = name)
            remotePlaylistItems[id] = mutableListOf()
            return Result.success(id)
        }

        override suspend fun deletePlaylist(config: MionServerConfig, playlistId: Long): Result<Unit> {
            deletedPlaylistIds += playlistId
            remotePlaylists.removeAll { it.id == playlistId }
            remotePlaylistItems.remove(playlistId)
            return Result.success(Unit)
        }

        override suspend fun fetchPlaylistEpisodeIds(config: MionServerConfig, playlistId: Long): Result<List<Long>> =
            Result.success(remotePlaylistItems[playlistId]?.toList().orEmpty())

        override suspend fun addPlaylistItem(
            config: MionServerConfig,
            playlistId: Long,
            episodeId: Long,
        ): Result<Unit> {
            val items = remotePlaylistItems.getOrPut(playlistId) { mutableListOf() }
            if (episodeId !in items) items += episodeId
            return Result.success(Unit)
        }

        override suspend fun removePlaylistItem(
            config: MionServerConfig,
            playlistId: Long,
            episodeId: Long,
        ): Result<Unit> {
            remotePlaylistItems[playlistId]?.remove(episodeId)
            return Result.success(Unit)
        }

        override suspend fun reorderPlaylist(
            config: MionServerConfig,
            playlistId: Long,
            episodeIds: List<Long>,
        ): Result<Unit> {
            remotePlaylistItems[playlistId] = episodeIds.toMutableList()
            return Result.success(Unit)
        }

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
            outboxCallLog += "unsubscribePodcast:$podcastRemoteId"
            if (failOnCall == "unsubscribePodcast") return Result.failure(IllegalStateException("unsubscribePodcast failed"))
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
        assertEquals(1, second.replayedOutboxOperations)
        assertEquals(setOf("https://example.com/remote2.xml"), second.subscriptionBaseline)
        assertEquals(listOf("https://example.com/remote2.xml"), repo.podcasts.value.map { it.feedUrl })
    }

    @Test
    fun mionSyncMapsSameNamePlaylistToRemoteId() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 1_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        val localPlaylist = repo.createPlaylist("Shared")
        repo.addToPlaylist(localPlaylist.id, episode.id)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"))
            remotePlaylists = mutableListOf(MionRemotePlaylist(555L, "Shared"))
            remotePlaylistItems[555L] = mutableListOf(101L)
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        val report = service.sync(config, lastSyncAtMs = 0L).getOrThrow()

        assertEquals(1, report.syncedPlaylists)
        assertEquals(setOf(555L), report.playlistRemoteIds)
        assertEquals(1, repo.playlists().size)
        assertEquals(555L, repo.playlists().single().remoteId)
        assertEquals(1, client.remotePlaylists.size)
        assertEquals(listOf(101L), client.remotePlaylistItems[555L].orEmpty().toList())
    }

    @Test
    fun mionSyncSyncsPlaylistDeletionBidirectionally() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 1_000L })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        val localPlaylist = repo.createPlaylist("Local")
        repo.addToPlaylist(localPlaylist.id, episode.id)

        val client = FakeMionClient().apply {
            remotePodcasts = listOf(
                MionRemotePodcast(10L, "https://example.com/feed.xml", "Test Show", null, null, false, true, false),
            )
            remoteEpisodes = listOf(MionRemoteEpisode(101L, "ep-1", "https://example.com/1.mp3"))
            remotePlaylists = mutableListOf(MionRemotePlaylist(600L, "Remote"))
            remotePlaylistItems[600L] = mutableListOf(101L)
        }
        val service = MionLibrarySyncService(repo, client)
        val config = MionServerConfig("https://mion.example.com", "key")

        val first = service.sync(config, lastSyncAtMs = 0L).getOrThrow()
        assertEquals(2, first.syncedPlaylists)
        assertEquals(setOf(600L, 700L), first.playlistRemoteIds)
        assertEquals(setOf("Local", "Remote"), repo.playlists().map { it.name }.toSet())
        assertEquals(600L, repo.playlists().first { it.name == "Remote" }.remoteId)
        assertEquals(700L, repo.playlists().first { it.name == "Local" }.remoteId)
        assertEquals(listOf(101L), client.remotePlaylistItems[700L].orEmpty().toList())

        // Remote deletion removes the local playlist and is not recreated on the next sync.
        client.remotePlaylists.removeAll { it.id == 600L }
        client.remotePlaylistItems.remove(600L)
        val second = service.sync(
            config,
            lastSyncAtMs = 0L,
            knownPlaylistRemoteIds = first.playlistRemoteIds,
        ).getOrThrow()
        assertEquals(1, second.deletedLocalPlaylists)
        assertEquals(setOf("Local"), repo.playlists().map { it.name }.toSet())
        assertEquals(setOf(700L), second.playlistRemoteIds)

        val third = service.sync(
            config,
            lastSyncAtMs = 0L,
            knownPlaylistRemoteIds = second.playlistRemoteIds,
        ).getOrThrow()
        assertEquals(0, third.deletedLocalPlaylists)
        assertEquals(setOf("Local"), repo.playlists().map { it.name }.toSet())

        // Local deletion deletes the remote playlist once and does not recreate it.
        repo.deletePlaylist(repo.playlists().single { it.name == "Local" }.id)
        val fourth = service.sync(
            config,
            lastSyncAtMs = 0L,
            knownPlaylistRemoteIds = third.playlistRemoteIds,
        ).getOrThrow()
        assertEquals(1, fourth.deletedRemotePlaylists)
        assertEquals(listOf(700L), client.deletedPlaylistIds)
        assertTrue(client.remotePlaylists.isEmpty())
        assertTrue(repo.playlists().isEmpty())

        val fifth = service.sync(
            config,
            lastSyncAtMs = 0L,
            knownPlaylistRemoteIds = fourth.playlistRemoteIds,
        ).getOrThrow()
        assertEquals(0, fifth.deletedRemotePlaylists)
        assertEquals(listOf(700L), client.deletedPlaylistIds)
        assertTrue(repo.playlists().isEmpty())
        assertTrue(client.remotePlaylists.isEmpty())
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
        assertEquals(2, second.replayedOutboxOperations)
        assertEquals(1, second.deletedLocalBookmarks)
        assertEquals(1, second.appliedRemoteBookmarks)
        assertEquals(1, second.importedBookmarks)
        assertEquals(setOf("101:90", "101:120", "101:150"), second.bookmarkBaseline)
        assertEquals(listOf(90L, 120L, 150L), repo.bookmarks(ep.id).map { it.positionSeconds })
        assertEquals(setOf(90L, 120L, 150L), client.remoteBookmarks.map { it.positionSeconds }.toSet())
    }

    @Test
    fun repositoryRecordsOrderedOutboxOperationsWithRemoteTargets() = runTest {
        val store = FakeStore()
        var outboxChanges = 0
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        }, now = { 5_000L }, onOutboxChanged = { outboxChanges++ })
        val podcast = repo.addPodcast("https://example.com/feed.xml").getOrThrow()
        val episode = repo.episodes(podcast.id).single()
        repo.setPodcastRemoteId("https://example.com/feed.xml", 500L)
        repo.setEpisodeRemoteId("https://example.com/feed.xml", "ep-1", 101L)

        repo.enqueue(episode.id, playNext = true)
        repo.removeFromQueue(episode.id)
        repo.reorderQueue(listOf(episode.id))
        repo.clearQueue()
        repo.setEpisodeCompleted(episode.id, completed = true, durationMs = 60_000L)
        val bookmark = repo.addBookmark(episode.id, 30L, "note")
        repo.deleteBookmark(bookmark.id)
        repo.removePodcast(podcast.id)

        val operations = repo.outboxOperations()
        assertEquals(
            listOf(
                MionOutboxType.QUEUE_ADD,
                MionOutboxType.QUEUE_REMOVE,
                MionOutboxType.QUEUE_REORDER,
                MionOutboxType.QUEUE_CLEAR,
                MionOutboxType.EPISODE_COMPLETED,
                MionOutboxType.BOOKMARK_ADD,
                MionOutboxType.BOOKMARK_DELETE,
                MionOutboxType.UNSUBSCRIBE_PODCAST,
            ),
            operations.map { it.type },
        )
        assertEquals(101L, operations[0].remoteEpisodeId)
        assertTrue(operations[0].playNext)
        assertEquals(101L, operations[1].remoteEpisodeId)
        assertEquals(listOf(101L), operations[2].remoteEpisodeIds)
        assertEquals(101L, operations[4].remoteEpisodeId)
        assertEquals(true, operations[4].completed)
        assertEquals(60L, operations[4].durationSeconds)
        assertEquals("ep-1", operations[5].episodeGuid)
        assertEquals(30L, operations[5].positionSeconds)
        assertEquals("note", operations[5].note)
        assertEquals(101L, operations[6].remoteEpisodeId)
        assertEquals(30L, operations[6].positionSeconds)
        assertEquals(500L, operations[7].remotePodcastId)
        assertEquals("https://example.com/feed.xml", operations[7].feedUrl)
        assertEquals(8, outboxChanges)
    }

    @Test
    fun outboxReplaysOperationsInOrderAndClearsQueue() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.UNSUBSCRIBE_PODCAST,
                createdAt = 1_000L,
                remotePodcastId = 500L,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.EPISODE_COMPLETED,
                createdAt = 2_000L,
                remoteEpisodeId = 101L,
                completed = true,
                durationSeconds = 60L,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.BOOKMARK_ADD,
                createdAt = 3_000L,
                remoteEpisodeId = 101L,
                episodeGuid = "ep-1",
                positionSeconds = 30L,
                note = "note",
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.BOOKMARK_DELETE,
                createdAt = 4_000L,
                remoteEpisodeId = 101L,
                positionSeconds = 60L,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.QUEUE_ADD,
                createdAt = 5_000L,
                remoteEpisodeId = 101L,
                playNext = true,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.QUEUE_REMOVE,
                createdAt = 6_000L,
                remoteEpisodeId = 101L,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.QUEUE_REORDER,
                createdAt = 7_000L,
                remoteEpisodeIds = listOf(101L, 102L),
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.QUEUE_CLEAR,
                createdAt = 8_000L,
            ),
        )
        val client = FakeMionClient().apply {
            remoteBookmarks += MionRemoteBookmark(7L, 101L, "ep-1", 60L, null, 1_000L, 1_000L)
        }

        val result = replayMionOutbox(repo, client, MionServerConfig("https://mion.example.com", "key"))

        assertEquals(8, result.replayed)
        assertEquals(0, result.remaining)
        assertEquals(1, result.unsubscribedPodcasts)
        assertEquals(1, result.addedBookmarks)
        assertEquals(1, result.deletedBookmarks)
        assertEquals(4, result.queueOperations)
        assertEquals(
            listOf(
                "unsubscribePodcast:500",
                "uploadProgress:101:true:60",
                "importBookmarks:ep-1@30",
                "deleteBookmark:101:7",
                "addQueueItem:101:true",
                "removeQueueItem:101",
                "reorderQueue:101,102",
                "clearQueue",
            ),
            client.outboxCallLog,
        )
        assertTrue(repo.outboxOperations().isEmpty())
    }

    @Test
    fun outboxReplayStopsAtFirstFailureAndRetriesInOrder() = runTest {
        val store = FakeStore()
        val repo = LibraryRepository(store, object : RssFetcher {
            override suspend fun fetch(url: String) = feed
        })
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.UNSUBSCRIBE_PODCAST,
                createdAt = 1_000L,
                remotePodcastId = 500L,
            ),
        )
        store.enqueueOutbox(
            MionOutboxOperation(
                type = MionOutboxType.BOOKMARK_ADD,
                createdAt = 2_000L,
                remoteEpisodeId = 101L,
                episodeGuid = "ep-1",
                positionSeconds = 30L,
            ),
        )
        val client = FakeMionClient().apply { failOnCall = "unsubscribePodcast" }
        val config = MionServerConfig("https://mion.example.com", "key")

        val error = runCatching { replayMionOutbox(repo, client, config) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(listOf("unsubscribePodcast:500"), client.outboxCallLog)
        val pending = repo.outboxOperations()
        assertEquals(2, pending.size)
        assertEquals(1, pending[0].attempts)
        assertTrue(pending[0].lastError.orEmpty().contains("unsubscribePodcast failed"))
        assertEquals(0, pending[1].attempts)

        client.failOnCall = null
        val retry = replayMionOutbox(repo, client, config)
        assertEquals(2, retry.replayed)
        assertEquals(0, retry.remaining)
        assertEquals(
            listOf(
                "unsubscribePodcast:500",
                "unsubscribePodcast:500",
                "importBookmarks:ep-1@30",
            ),
            client.outboxCallLog,
        )
        assertTrue(repo.outboxOperations().isEmpty())
    }
}
