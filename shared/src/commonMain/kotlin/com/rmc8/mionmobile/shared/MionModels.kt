package com.rmc8.mionmobile.shared

data class MionServerConfig(
    val baseUrl: String,
    val apiKey: String,
    val network: NetworkOptions = NetworkOptions(),
    val deviceId: String? = null,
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
    val laravelVersion: String? = null,
)

data class MionAuthMe(
    val role: String,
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
    val atMs: Long,
    val listenedSeconds: Long,
    val durationSeconds: Long,
    val finished: Boolean,
    val updateId: String? = null,
)

data class MionRemoteProgress(
    val episodeId: Long,
    val positionSeconds: Long,
    val durationSeconds: Long,
    val completed: Boolean,
    val observedAtSeconds: Long?,
)

data class MionProgressSnapshot(
    val serverTimeMs: Long,
    val items: List<MionRemoteProgress>,
)

data class MionListeningEventUpload(
    val clientEventId: String,
    val episodeId: Long,
    val deltaSeconds: Long,
    val atMs: Long,
    val speedSavedSeconds: Long = 0L,
    val skipSavedSeconds: Long = 0L,
    val startPositionSeconds: Long = 0L,
    val endPositionSeconds: Long = 0L,
)

data class MionRemoteListeningEvent(
    val id: Long,
    val episodeId: Long,
    val clientEventId: String?,
    val deltaSeconds: Long,
    val listenedAtSeconds: Long,
)

data class MionListeningEventPage(
    val serverTimeMs: Long,
    val items: List<MionRemoteListeningEvent>,
    val hasMore: Boolean,
    val nextAfterId: Long,
)

data class MionBookmarkImport(
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
)

data class MionRemoteBookmark(
    val id: Long,
    val episodeId: Long,
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
    val createdAtSeconds: Long = 0L,
    val updatedAtSeconds: Long = 0L,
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
    suspend fun fetchAuthMe(config: MionServerConfig): Result<MionAuthMe>
    suspend fun exchangePairingCode(config: MionServerConfig, code: String): Result<String>
    suspend fun fetchMediaCapabilities(config: MionServerConfig): Result<MionMediaCapabilities>
    suspend fun streamSyncEvents(
        config: MionServerConfig,
        lastEventId: Long,
        onEvent: suspend (MionSyncEvent) -> Unit,
    ): Result<Unit>
    suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>>
    suspend fun fetchEpisodes(
        config: MionServerConfig,
        podcastRemoteId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<MionRemoteEpisode>>
    suspend fun uploadProgress(config: MionServerConfig, updates: List<MionProgressUpdate>): Result<Unit>
    suspend fun fetchProgress(config: MionServerConfig): Result<MionProgressSnapshot>
    suspend fun uploadListeningEvents(config: MionServerConfig, events: List<MionListeningEventUpload>): Result<Int>
    suspend fun fetchListeningEvents(
        config: MionServerConfig,
        afterId: Long,
        limit: Int,
    ): Result<MionListeningEventPage>
    suspend fun fetchBookmarks(config: MionServerConfig): Result<List<MionRemoteBookmark>>
    suspend fun importBookmarks(config: MionServerConfig, bookmarks: List<MionBookmarkImport>): Result<Unit>
    suspend fun deleteBookmark(config: MionServerConfig, episodeId: Long, bookmarkId: Long): Result<Unit>
    suspend fun updateBookmarkNote(
        config: MionServerConfig,
        episodeId: Long,
        bookmarkId: Long,
        note: String?,
    ): Result<Unit>
    suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray>
    suspend fun restoreBackup(config: MionServerConfig, backupBytes: ByteArray): Result<Unit>
    suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>>
    suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit>
    suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit>
    suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit>
    suspend fun clearQueue(config: MionServerConfig): Result<Unit>
    suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>>
    suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long>
    suspend fun deletePlaylist(config: MionServerConfig, playlistId: Long): Result<Unit>
    suspend fun fetchPlaylistEpisodeIds(config: MionServerConfig, playlistId: Long): Result<List<Long>>
    suspend fun addPlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun removePlaylistItem(config: MionServerConfig, playlistId: Long, episodeId: Long): Result<Unit>
    suspend fun reorderPlaylist(config: MionServerConfig, playlistId: Long, episodeIds: List<Long>): Result<Unit>
    suspend fun fetchTranscript(config: MionServerConfig, remoteEpisodeId: Long): Result<MionTranscript?>
    suspend fun semanticSearch(config: MionServerConfig, query: String, limit: Int): Result<List<MionSearchResult>>
    suspend fun askLibrary(config: MionServerConfig, question: String, limit: Int): Result<MionAskAnswer>
    suspend fun addPodcast(config: MionServerConfig, rssUrl: String): Result<MionAddedPodcast>
    suspend fun unsubscribePodcast(config: MionServerConfig, podcastRemoteId: Long): Result<Unit>
    suspend fun favoritePodcast(config: MionServerConfig, podcastId: Long): Result<Unit>
    suspend fun unfavoritePodcast(config: MionServerConfig, podcastId: Long): Result<Unit>
    suspend fun fetchStatsOverview(config: MionServerConfig): Result<MionStatsOverview>
}

data class MionLibrarySyncReport(
    val mappedPodcasts: Int,
    val mappedEpisodes: Int,
    val uploadedProgress: Int,
    val importedBookmarks: Int,
    val syncedQueueItems: Int = 0,
    val syncedPlaylists: Int = 0,
    val deletedLocalPlaylists: Int = 0,
    val deletedRemotePlaylists: Int = 0,
    val playlistRemoteIds: Set<Long> = emptySet(),
    val playlistItemBaseline: Set<String> = emptySet(),
    val appliedRemoteProgress: Int = 0,
    val uploadedListeningEvents: Int = 0,
    val importedListeningEvents: Int = 0,
    val listeningCursor: Long = 0L,
    val queueRemoteIds: List<Long> = emptyList(),
    val addedSubscriptions: Int = 0,
    val uploadedSubscriptions: Int = 0,
    val removedLocalSubscriptions: Int = 0,
    val removedRemoteSubscriptions: Int = 0,
    val activeRemoteSubscriptions: Int = 0,
    val subscriptionBaseline: Set<String> = emptySet(),
    val appliedRemoteBookmarks: Int = 0,
    val deletedLocalBookmarks: Int = 0,
    val deletedRemoteBookmarks: Int = 0,
    val bookmarkBaseline: Set<String> = emptySet(),
    val replayedOutboxOperations: Int = 0,
    val pendingOutboxOperations: Int = 0,
    val pendingProgressEpisodeIds: Set<Long> = emptySet(),
    val favoritePodcastBaseline: Set<String> = emptySet(),
    val bookmarkNoteBaseline: Set<String> = emptySet(),
    val playlistOrderBaseline: Map<Long, List<Long>> = emptyMap(),
)
