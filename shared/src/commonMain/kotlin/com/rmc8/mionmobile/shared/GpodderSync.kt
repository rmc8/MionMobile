package com.rmc8.mionmobile.shared

import kotlinx.coroutines.sync.withLock

data class GpodderServerConfig(
    val baseUrl: String,
    val username: String,
    val secret: String,
    val deviceId: String,
    val network: NetworkOptions = NetworkOptions(),
) {
    val normalizedBaseUrl: String
        get() {
            val trimmed = baseUrl.trim().trimEnd('/')
            return if (trimmed.endsWith("/api/2")) trimmed.removeSuffix("/api/2") else trimmed
        }

    val normalizedUsername: String
        get() = username.trim()

    val normalizedDeviceId: String
        get() = deviceId.trim().ifEmpty { "mionmobile" }

    val isValid: Boolean
        get() {
            val url = normalizedBaseUrl
            return (url.startsWith("http://") || url.startsWith("https://")) &&
                normalizedUsername.isNotEmpty() && secret.isNotEmpty()
        }
}

data class GpodderSubscriptionDelta(
    val add: List<String> = emptyList(),
    val remove: List<String> = emptyList(),
    val timestampSeconds: Long? = null,
)

data class GpodderEpisodeAction(
    val podcastUrl: String,
    val episodeUrl: String,
    val action: String,
    val positionSeconds: Long? = null,
    val totalSeconds: Long? = null,
    val timestampSeconds: Long? = null,
)

data class GpodderEpisodeActionDelta(
    val actions: List<GpodderEpisodeAction> = emptyList(),
    val timestampSeconds: Long? = null,
)

data class GpodderDevice(
    val id: String,
    val caption: String,
    val type: String,
    val subscriptions: Int,
    val lastSyncAtSeconds: Long? = null,
)

data class GpodderFavorite(
    val podcastUrl: String,
    val episodeUrl: String,
)

interface GpodderClient {
    suspend fun fetchSubscriptionChanges(config: GpodderServerConfig, sinceSeconds: Long): Result<GpodderSubscriptionDelta>
    suspend fun uploadSubscriptionChanges(config: GpodderServerConfig, add: List<String>, remove: List<String>): Result<Long?>
    suspend fun fetchEpisodeActions(config: GpodderServerConfig, sinceSeconds: Long): Result<GpodderEpisodeActionDelta>
    suspend fun uploadEpisodeActions(config: GpodderServerConfig, actions: List<GpodderEpisodeAction>): Result<Long?>
    suspend fun fetchDevices(config: GpodderServerConfig): Result<List<GpodderDevice>>
    suspend fun saveDevice(config: GpodderServerConfig, caption: String, type: String = "mobile"): Result<GpodderDevice>
    suspend fun fetchFavorites(config: GpodderServerConfig): Result<List<GpodderFavorite>>
    suspend fun uploadFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit>
    suspend fun deleteFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit>
}

data class GpodderSyncReport(
    val addedSubscriptions: Int,
    val removedSubscriptions: Int,
    val uploadedSubscriptions: Int,
    val uploadedActions: Int,
    val appliedActions: Int,
    val knownSubscriptions: Set<String>,
    val uploadedFavorites: Int = 0,
    val appliedFavorites: Int = 0,
    val favoriteBaseline: Set<String> = emptySet(),
    val deletedLocalFavorites: Int = 0,
    val deletedRemoteFavorites: Int = 0,
    val subscriptionCursorSeconds: Long = 0L,
    val actionCursorSeconds: Long = 0L,
    val pendingSubscriptionAdds: Set<String> = emptySet(),
)

class GpodderSyncService(
    private val repository: LibraryRepository,
    private val client: GpodderClient,
) {
    private data class SubscriptionSyncResult(
        val added: Int,
        val removed: Int,
        val uploaded: Int,
        val localUrls: Set<String>,
        val cursorSeconds: Long? = null,
        val pendingAdds: Set<String> = emptySet(),
    )

    private data class ActionSyncResult(
        val uploaded: Int,
        val applied: Int,
        val cursorSeconds: Long? = null,
    )

    private data class FavoriteSyncResult(
        val uploaded: Int,
        val applied: Int,
        val baseline: Set<String>,
        val deletedLocal: Int = 0,
        val deletedRemote: Int = 0,
    )

    suspend fun sync(
        config: GpodderServerConfig,
        lastSyncAtMs: Long,
        knownSubscriptions: Set<String>,
        subscriptionCursorSeconds: Long = 0L,
        actionCursorSeconds: Long = 0L,
        knownFavorites: Set<String> = emptySet(),
        pendingSubscriptionAdds: Set<String> = emptySet(),
    ): Result<GpodderSyncReport> = SyncLocks.gpodder.withLock {
        runCatching {
            require(config.isValid) { "Invalid gPodder configuration" }
            val initialSubscriptionCursor = subscriptionCursorSeconds.coerceAtLeast(0L)
            val initialActionCursor = actionCursorSeconds.coerceAtLeast(0L)

            val subscriptions = syncSubscriptions(
                config,
                initialSubscriptionCursor,
                knownSubscriptions,
                pendingSubscriptionAdds,
            )
            val actions = syncEpisodeActions(config, initialActionCursor, lastSyncAtMs)
            val favorites = syncFavorites(config, knownFavorites)
            val subscriptionCursor = maxOf(
                initialSubscriptionCursor,
                subscriptions.cursorSeconds ?: 0L,
            )
            val actionCursor = maxOf(
                initialActionCursor,
                actions.cursorSeconds ?: 0L,
            )

            GpodderSyncReport(
                addedSubscriptions = subscriptions.added,
                removedSubscriptions = subscriptions.removed,
                uploadedSubscriptions = subscriptions.uploaded,
                uploadedActions = actions.uploaded,
                appliedActions = actions.applied,
                knownSubscriptions = subscriptions.localUrls,
                uploadedFavorites = favorites.uploaded,
                appliedFavorites = favorites.applied,
                favoriteBaseline = favorites.baseline,
                deletedLocalFavorites = favorites.deletedLocal,
                deletedRemoteFavorites = favorites.deletedRemote,
                subscriptionCursorSeconds = subscriptionCursor,
                actionCursorSeconds = actionCursor,
                pendingSubscriptionAdds = subscriptions.pendingAdds,
            )
        }
    }

    private suspend fun syncSubscriptions(
        config: GpodderServerConfig,
        sinceSeconds: Long,
        knownSubscriptions: Set<String>,
        pendingSubscriptionAdds: Set<String>,
    ): SubscriptionSyncResult {
        val remoteDelta = client.fetchSubscriptionChanges(config, sinceSeconds).getOrThrow()
        val remoteAdds = remoteDelta.add.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val remoteRemoves = remoteDelta.remove.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val serverState = (knownSubscriptions - remoteRemoves) + remoteAdds + pendingSubscriptionAdds

        var added = 0
        var removed = 0
        for (url in remoteRemoves) {
            val local = repository.podcasts.value.firstOrNull { it.feedUrl == url } ?: continue
            repository.removePodcast(local.id, recordOutbox = false)
            removed++
        }
        val retryAdds = pendingSubscriptionAdds + remoteAdds
        val failedAdds = mutableSetOf<String>()
        for (url in retryAdds) {
            if (url in remoteRemoves) continue
            if (repository.podcasts.value.none { it.feedUrl == url }) {
                val result = repository.addPodcast(url)
                if (result.isSuccess) {
                    added++
                } else {
                    failedAdds += url
                }
            }
        }

        val localUrls = repository.podcasts.value.map { it.feedUrl }.toSet()
        val unresolvedAdds = failedAdds + (pendingSubscriptionAdds - remoteRemoves).filterTo(mutableSetOf()) {
            it !in localUrls
        }
        val pushAdd = localUrls - serverState
        val pushRemove = (serverState - localUrls) - unresolvedAdds
        val uploadCursor = if (pushAdd.isNotEmpty() || pushRemove.isNotEmpty()) {
            client.uploadSubscriptionChanges(config, pushAdd.toList(), pushRemove.toList()).getOrThrow()
        } else {
            null
        }
        return SubscriptionSyncResult(
            added = added,
            removed = removed,
            uploaded = pushAdd.size + pushRemove.size,
            localUrls = localUrls,
            cursorSeconds = maxOf(remoteDelta.timestampSeconds ?: 0L, uploadCursor ?: 0L).takeIf { it > 0L },
            pendingAdds = failedAdds,
        )
    }

    private suspend fun syncEpisodeActions(
        config: GpodderServerConfig,
        sinceSeconds: Long,
        lastSyncAtMs: Long,
    ): ActionSyncResult {
        val localStates = repository.syncStatesSince(lastSyncAtMs)
        val uploadActions = localStates.map { state ->
            val positionMs = state.positionMs.coerceAtLeast(0L)
            val durationMs = state.durationMs.takeIf { it > 0L } ?: (state.episodeDurationSeconds * 1000L)
            GpodderEpisodeAction(
                podcastUrl = state.podcastFeedUrl,
                episodeUrl = state.episodeAudioUrl,
                action = "play",
                positionSeconds = positionMs / 1000L,
                totalSeconds = durationMs / 1000L,
                timestampSeconds = state.updatedAt / 1000L,
            )
        }
        val uploadCursor = if (uploadActions.isNotEmpty()) {
            client.uploadEpisodeActions(config, uploadActions).getOrThrow()
        } else {
            null
        }

        val remoteDelta = client.fetchEpisodeActions(config, sinceSeconds).getOrThrow()
        var applied = 0
        for (action in remoteDelta.actions) {
            val episodeId = repository.findEpisodeByUrls(action.podcastUrl, action.episodeUrl) ?: continue
            val observedMs = action.timestampSeconds?.let { it * 1000L } ?: 0L
            when (action.action.trim().lowercase()) {
                "play" -> {
                    val positionMs = (action.positionSeconds ?: 0L).coerceAtLeast(0L) * 1000L
                    val totalMs = (action.totalSeconds ?: 0L).coerceAtLeast(0L) * 1000L
                    val completed = totalMs > 0L && positionMs >= totalMs - REMOTE_COMPLETE_MARGIN_MS
                    if (repository.applyRemoteProgress(episodeId, positionMs, totalMs, completed, observedMs)) {
                        applied++
                    }
                }

                "new" -> {
                    if (repository.applyRemoteProgress(episodeId, 0L, 0L, false, observedMs)) {
                        applied++
                    }
                }
            }
        }
        return ActionSyncResult(
            uploaded = uploadActions.size,
            applied = applied,
            cursorSeconds = maxOf(remoteDelta.timestampSeconds ?: 0L, uploadCursor ?: 0L).takeIf { it > 0L },
        )
    }

    private suspend fun syncFavorites(
        config: GpodderServerConfig,
        knownFavorites: Set<String>,
    ): FavoriteSyncResult {
        var uploaded = 0
        var applied = 0
        var deletedLocal = 0
        var deletedRemote = 0
        val favoritesResult = client.fetchFavorites(config)
        if (favoritesResult.isFailure) {
            val error = favoritesResult.exceptionOrNull()
            if (!(error is MionException && error.httpStatus == 404)) {
                favoritesResult.getOrThrow()
            }
            return FavoriteSyncResult(uploaded = 0, applied = 0, baseline = knownFavorites)
        }

        val remoteFavorites = favoritesResult.getOrThrow()
        val remoteByKey = remoteFavorites.associateBy { favoriteKey(it.podcastUrl, it.episodeUrl) }
        val podcastFeedById = repository.podcasts.value.associate { it.id to it.feedUrl }
        val localFavorites = repository.favoriteEpisodes()
        val localByKey = buildMap<String, Pair<Long, GpodderFavorite>> {
            for (episode in localFavorites) {
                val feedUrl = podcastFeedById[episode.episode.podcastId] ?: continue
                val favorite = GpodderFavorite(
                    podcastUrl = feedUrl.trim(),
                    episodeUrl = episode.episode.audioUrl.trim(),
                )
                put(favoriteKey(favorite.podcastUrl, favorite.episodeUrl), episode.episode.id to favorite)
            }
        }
        val remoteKeys = remoteByKey.keys
        val localKeys = localByKey.keys
        val diff = computeSyncDiff(localKeys, remoteKeys, knownFavorites)
        val nextBaseline = knownFavorites.toMutableSet()
        nextBaseline.addAll(localKeys.intersect(remoteKeys))

        for (key in diff.remoteAdded) {
            val favorite = remoteByKey[key] ?: continue
            val localEpisodeId = repository.findEpisodeByUrls(favorite.podcastUrl, favorite.episodeUrl) ?: continue
            repository.setEpisodeFavorited(localEpisodeId, true)
            if (key !in localKeys) applied++
            nextBaseline.add(key)
        }

        for (key in diff.remoteRemoved) {
            if (key in diff.localAdded) continue
            val local = localByKey[key]
            if (local != null) {
                repository.setEpisodeFavorited(local.first, false)
                deletedLocal++
            }
            nextBaseline.remove(key)
        }

        for (key in diff.localAdded) {
            if (key in remoteKeys) {
                nextBaseline.add(key)
                continue
            }
            val favorite = localByKey[key]?.second ?: continue
            val uploadResult = client.uploadFavorite(config, favorite)
            if (uploadResult.isSuccess) {
                uploaded++
                nextBaseline.add(key)
            } else {
                val error = uploadResult.exceptionOrNull()
                if (!(error is MionException && error.httpStatus == 404)) {
                    uploadResult.getOrThrow()
                }
            }
        }

        for (key in diff.localRemoved) {
            if (key in diff.remoteAdded) continue
            val remote = remoteByKey[key]
            if (remote != null) {
                client.deleteFavorite(config, remote).getOrThrow()
                deletedRemote++
            }
            nextBaseline.remove(key)
        }

        return FavoriteSyncResult(
            uploaded = uploaded,
            applied = applied,
            baseline = nextBaseline,
            deletedLocal = deletedLocal,
            deletedRemote = deletedRemote,
        )
    }

    private fun favoriteKey(podcastUrl: String, episodeUrl: String): String =
        "${podcastUrl.trim()}\n${episodeUrl.trim()}"

    companion object {
        private const val REMOTE_COMPLETE_MARGIN_MS = 30_000L
    }
}

object GpodderTimestamps {
    fun yearStartMs(year: Int): Long = daysFromCivil(year, 1, 1) * 86_400_000L

    fun formatRfc3339(epochMs: Long): String {
        val totalSeconds = floorDiv(epochMs, 1000L)
        val days = floorDiv(totalSeconds, 86_400L)
        val secondOfDay = floorMod(totalSeconds, 86_400L)
        val (year, month, day) = civilFromDays(days)
        val hour = secondOfDay / 3600L
        val minute = (secondOfDay % 3600L) / 60L
        val second = secondOfDay % 60L
        return buildString {
            append(year.toString().padStart(4, '0'))
            append('-')
            append(month.toString().padStart(2, '0'))
            append('-')
            append(day.toString().padStart(2, '0'))
            append('T')
            append(hour.toString().padStart(2, '0'))
            append(':')
            append(minute.toString().padStart(2, '0'))
            append(':')
            append(second.toString().padStart(2, '0'))
            append('Z')
        }
    }

    fun parseRfc3339(value: String?): Long? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val match = TIMESTAMP_REGEX.matchEntire(raw) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        val hour = match.groupValues[4].toIntOrNull() ?: return null
        val minute = match.groupValues[5].toIntOrNull() ?: return null
        val second = match.groupValues[6].toIntOrNull() ?: return null
        val zone = match.groupValues[7]
        val offsetSeconds = parseZoneOffset(zone)
        val days = daysFromCivil(year, month, day)
        val epochSeconds = days * 86_400L + hour * 3600L + minute * 60L + second - offsetSeconds
        return epochSeconds * 1000L
    }

    private val TIMESTAMP_REGEX =
        Regex("""^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?$""")

    private fun parseZoneOffset(zone: String): Long {
        if (zone.isEmpty() || zone == "Z") return 0L
        val sign = if (zone.startsWith("-")) -1L else 1L
        val digits = zone.substring(1).replace(":", "")
        val hours = digits.take(2).toLongOrNull() ?: 0L
        val minutes = digits.drop(2).take(2).toLongOrNull() ?: 0L
        return sign * (hours * 3600L + minutes * 60L)
    }

    private fun floorDiv(a: Long, b: Long): Long {
        var q = a / b
        if ((a xor b) < 0 && q * b != a) q--
        return q
    }

    private fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b

    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        var y = year.toLong()
        val m = month.toLong()
        val d = day.toLong()
        y -= if (m <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    private fun civilFromDays(days: Long): Triple<Int, Int, Int> {
        val z = days + 719_468
        val era = (if (z >= 0) z else z - 146_096) / 146_097
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + (if (mp < 10) 3 else -9)
        val year = y + if (m <= 2) 1 else 0
        return Triple(year.toInt(), m.toInt(), d.toInt())
    }
}
