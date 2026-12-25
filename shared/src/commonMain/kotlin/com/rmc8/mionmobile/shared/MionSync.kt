package com.rmc8.mionmobile.shared

data class MionServerConfig(
    val baseUrl: String,
    val apiKey: String,
    val network: NetworkOptions = NetworkOptions(),
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isValid: Boolean
        get() {
            val url = normalizedBaseUrl
            return url.startsWith("http://") || url.startsWith("https://")
        }
}

data class MionServerInfo(
    val version: String,
)

data class MionRemotePodcast(
    val id: Long,
    val rssUrl: String,
    val title: String,
    val author: String?,
    val imageUrl: String?,
    val isFavorited: Boolean,
    val subscribed: Boolean,
    val isLocal: Boolean,
)

data class MionRemoteEpisode(
    val id: Long,
    val guid: String,
    val audioUrl: String,
)

data class MionProgressUpdate(
    val episodeId: Long,
    val positionSeconds: Long,
    val atSeconds: Long,
    val listenedSeconds: Long,
    val durationSeconds: Long,
    val finished: Boolean,
)

data class MionBookmarkImport(
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
)

data class MionRemotePlaylist(
    val id: Long,
    val name: String,
)

data class MionTranscriptSegment(
    val startTimeSeconds: Double,
    val text: String,
)

data class MionTranscript(
    val content: String,
    val language: String?,
    val segments: List<MionTranscriptSegment>,
)

data class MionSearchResult(
    val episodeId: Long,
    val episodeTitle: String,
    val podcastTitle: String,
    val snippet: String,
    val startTimeSeconds: Double,
    val imageUrl: String? = null,
)

data class MionAskAnswer(
    val answer: String,
    val citations: List<MionSearchResult>,
)

data class MionAddedPodcast(
    val id: Long,
    val rssUrl: String,
    val title: String,
    val imageUrl: String?,
)

data class MionPodcastStat(
    val title: String,
    val seconds: Long,
)

data class MionStatsOverview(
    val totalSeconds: Long,
    val sessionCount: Long,
    val avgSessionSeconds: Long,
    val speedSavedSeconds: Long,
    val skipSavedSeconds: Long,
    val topPodcasts: List<MionPodcastStat>,
)

interface MionClient {
    suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo>
    suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>>
    suspend fun fetchEpisodes(
        config: MionServerConfig,
        podcastRemoteId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<MionRemoteEpisode>>
    suspend fun uploadProgress(config: MionServerConfig, updates: List<MionProgressUpdate>): Result<Unit>
    suspend fun importBookmarks(config: MionServerConfig, bookmarks: List<MionBookmarkImport>): Result<Unit>
    suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray>
    suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>>
    suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit>
    suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit>
    suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit>
    suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>>
    suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long>
    suspend fun fetchPlaylistEpisodeIds(config: MionServerConfig, playlistId: Long): Result<List<Long>>
    suspend fun addPlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun removePlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun reorderPlaylist(config: MionServerConfig, playlistId: Long, episodeIds: List<Long>): Result<Unit>
    suspend fun fetchTranscript(config: MionServerConfig, remoteEpisodeId: Long): Result<MionTranscript?>
    suspend fun semanticSearch(config: MionServerConfig, query: String, limit: Int): Result<List<MionSearchResult>>
    suspend fun askLibrary(config: MionServerConfig, question: String, limit: Int): Result<MionAskAnswer>
    suspend fun addPodcast(config: MionServerConfig, rssUrl: String): Result<MionAddedPodcast>
    suspend fun fetchStatsOverview(config: MionServerConfig): Result<MionStatsOverview>
}

data class MionLibrarySyncReport(
    val mappedPodcasts: Int,
    val mappedEpisodes: Int,
    val uploadedProgress: Int,
    val importedBookmarks: Int,
    val syncedQueueItems: Int = 0,
    val syncedPlaylists: Int = 0,
)

class MionLibrarySyncService(
    private val repository: LibraryRepository,
    private val client: MionClient,
) {
    suspend fun sync(
        config: MionServerConfig,
        lastSyncAtMs: Long,
    ): Result<MionLibrarySyncReport> = runCatching {
        require(config.isValid) { "Invalid Mion configuration" }
        val remotePodcasts = client.fetchSubscriptions(config).getOrThrow()
            .filter { !it.isLocal && it.rssUrl.startsWith("http") }
        val remoteIdByFeed = remotePodcasts.associate { it.rssUrl to it.id }
        var mappedPodcasts = 0
        val localPodcasts = repository.podcasts.value
        for (podcast in localPodcasts) {
            val remoteId = remoteIdByFeed[podcast.feedUrl] ?: continue
            repository.setPodcastRemoteId(podcast.feedUrl, remoteId)
            mappedPodcasts++
        }

        var mappedEpisodes = 0
        for (podcast in localPodcasts) {
            val remotePodcastId = remoteIdByFeed[podcast.feedUrl] ?: continue
            var offset = 0
            while (true) {
                val page = client.fetchEpisodes(config, remotePodcastId, limit = EPISODE_PAGE_SIZE, offset = offset)
                    .getOrThrow()
                for (episode in page) {
                    repository.setEpisodeRemoteId(podcast.feedUrl, episode.guid, episode.id)
                    mappedEpisodes++
                }
                if (page.size < EPISODE_PAGE_SIZE) break
                offset += page.size
            }
        }

        val states = repository.syncStatesSince(lastSyncAtMs)
        val updates = mutableListOf<MionProgressUpdate>()
        for (state in states) {
            val remoteEpisodeId = repository.episodeRemoteId(state.episodeId) ?: continue
            val durationMs = state.durationMs.takeIf { it > 0L } ?: (state.episodeDurationSeconds * 1000L)
            updates += MionProgressUpdate(
                episodeId = remoteEpisodeId,
                positionSeconds = (state.positionMs / 1000L).coerceAtLeast(0L),
                atSeconds = state.updatedAt / 1000L,
                listenedSeconds = 0L,
                durationSeconds = (durationMs / 1000L).coerceAtLeast(0L),
                finished = state.completed,
            )
        }
        if (updates.isNotEmpty()) {
            client.uploadProgress(config, updates).getOrThrow()
        }

        val bookmarks = repository.bookmarkSyncStates().map { state ->
            MionBookmarkImport(
                episodeGuid = state.episodeGuid,
                positionSeconds = state.positionSeconds,
                note = state.note,
            )
        }
        if (bookmarks.isNotEmpty()) {
            client.importBookmarks(config, bookmarks).getOrThrow()
        }

        val syncedQueueItems = syncQueue(config)
        val syncedPlaylists = syncPlaylists(config)

        MionLibrarySyncReport(
            mappedPodcasts = mappedPodcasts,
            mappedEpisodes = mappedEpisodes,
            uploadedProgress = updates.size,
            importedBookmarks = bookmarks.size,
            syncedQueueItems = syncedQueueItems,
            syncedPlaylists = syncedPlaylists,
        )
    }

    private suspend fun syncQueue(config: MionServerConfig): Int {
        val localQueue = repository.queue()
        val remoteIds = client.fetchQueueEpisodeIds(config).getOrThrow()
        if (localQueue.isEmpty()) {
            var pulled = 0
            for (remoteId in remoteIds) {
                val localId = repository.findEpisodeIdByRemoteId(remoteId) ?: continue
                repository.enqueue(localId)
                pulled++
            }
            return pulled
        }
        val localRemoteIds = localQueue.mapNotNull { repository.episodeRemoteId(it.episode.id) }.distinct()
        if (localRemoteIds.isEmpty()) return 0
        for (remoteId in remoteIds.filter { it !in localRemoteIds }) {
            client.removeQueueItem(config, remoteId).getOrThrow()
        }
        for (remoteId in localRemoteIds.filter { it !in remoteIds }) {
            client.addQueueItem(config, remoteId, playNext = false).getOrThrow()
        }
        if (remoteIds.filter { it in localRemoteIds } != localRemoteIds) {
            client.reorderQueue(config, localRemoteIds).getOrThrow()
        }
        return localRemoteIds.size
    }

    private suspend fun syncPlaylists(config: MionServerConfig): Int {
        val remotePlaylists = client.fetchPlaylists(config).getOrThrow()
        val remoteByName = remotePlaylists.associate { it.name.trim() to it.id }.toMutableMap()
        val localNames = repository.playlists().map { it.name }.toSet()
        for (remote in remotePlaylists) {
            if (remote.name in localNames) continue
            val created = repository.createPlaylist(remote.name)
            val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remote.id).getOrThrow()
            for (remoteId in remoteItemIds) {
                val localId = repository.findEpisodeIdByRemoteId(remoteId) ?: continue
                repository.addToPlaylist(created.id, localId)
            }
        }
        var synced = 0
        for (playlist in repository.playlists()) {
            val remoteId = remoteByName[playlist.name]
                ?: client.createPlaylist(config, playlist.name).getOrThrow().also { remoteByName[playlist.name] = it }
            val remoteItemIds = client.fetchPlaylistEpisodeIds(config, remoteId).getOrThrow()
            val localRemoteIds = repository.playlistEpisodes(playlist.id)
                .mapNotNull { repository.episodeRemoteId(it.episode.id) }
                .distinct()
            for (remoteItemId in remoteItemIds) {
                if (remoteItemId !in localRemoteIds) {
                    client.removePlaylistItem(config, remoteId, remoteItemId).getOrThrow()
                }
            }
            for (remoteItemId in localRemoteIds) {
                if (remoteItemId !in remoteItemIds) {
                    client.addPlaylistItem(config, remoteId, remoteItemId).getOrThrow()
                }
            }
            if (remoteItemIds.filter { it in localRemoteIds } != localRemoteIds) {
                client.reorderPlaylist(config, remoteId, localRemoteIds).getOrThrow()
            }
            synced++
        }
        return synced
    }

    companion object {
        private const val EPISODE_PAGE_SIZE = 100
    }
}
