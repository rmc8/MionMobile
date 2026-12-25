package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

class AndroidMionClient : MionClient {
    override suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo> =
        getJson(config, "/api/v1/version") { body ->
            val version = JSONObject(body).optString("version").ifBlank { "unknown" }
            MionServerInfo(version = version)
        }

    override suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>> =
        getJson(config, "/api/v1/podcasts") { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val rssUrl = obj.optString("rss_url").trim()
                    if (rssUrl.isEmpty()) continue
                    add(
                        MionRemotePodcast(
                            id = obj.optLong("id", 0L),
                            rssUrl = rssUrl,
                            title = obj.optString("title", rssUrl),
                            author = obj.optString("author").takeIf { it.isNotBlank() && it != "null" },
                            imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
                            isFavorited = obj.optBoolean("is_favorited", false),
                            subscribed = obj.optBoolean("subscribed", true),
                            isLocal = obj.optBoolean("is_local", false),
                        ),
                    )
                }
            }
        }

    override suspend fun fetchEpisodes(
        config: MionServerConfig,
        podcastRemoteId: Long,
        limit: Int,
        offset: Int,
    ): Result<List<MionRemoteEpisode>> =
        getJson(config, "/api/v1/episodes?podcast_id=$podcastRemoteId&limit=$limit&offset=$offset") { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val guid = obj.optString("guid").trim()
                    if (guid.isEmpty()) continue
                    add(
                        MionRemoteEpisode(
                            id = obj.optLong("id", 0L),
                            guid = guid,
                            audioUrl = obj.optString("audio_url").trim(),
                        ),
                    )
                }
            }
        }

    override suspend fun uploadProgress(
        config: MionServerConfig,
        updates: List<MionProgressUpdate>,
    ): Result<Unit> = postJson(config, "/api/v1/progress", progressBody(updates)) { }

    override suspend fun fetchProgress(config: MionServerConfig): Result<MionProgressSnapshot> =
        getJson(config, "/api/v1/progress") { body ->
            val obj = JSONObject(body)
            val items = obj.optJSONArray("items") ?: JSONArray()
            MionProgressSnapshot(
                serverTimeMs = obj.optLong("server_time_ms", 0L),
                items = buildList {
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        add(
                            MionRemoteProgress(
                                episodeId = item.optLong("episode_id", 0L),
                                positionSeconds = item.optLong("position_seconds", 0L),
                                durationSeconds = item.optLong("duration_seconds", 0L),
                                completed = item.optBoolean("completed", false),
                                observedAtSeconds = item.optLong("observed_at", 0L).takeIf { it > 0L },
                            ),
                        )
                    }
                },
            )
        }

    override suspend fun uploadListeningEvents(
        config: MionServerConfig,
        events: List<MionListeningEventUpload>,
    ): Result<Int> = postJson(config, "/api/v1/listening-events", listeningEventsBody(events)) { body ->
        JSONObject(body).optInt("inserted", 0)
    }

    override suspend fun fetchListeningEvents(
        config: MionServerConfig,
        afterId: Long,
        limit: Int,
    ): Result<MionListeningEventPage> =
        getJson(config, "/api/v1/listening-events?after_id=$afterId&limit=$limit") { body ->
            val obj = JSONObject(body)
            val items = obj.optJSONArray("items") ?: JSONArray()
            MionListeningEventPage(
                serverTimeMs = obj.optLong("server_time_ms", 0L),
                items = buildList {
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        add(
                            MionRemoteListeningEvent(
                                id = item.optLong("id", 0L),
                                episodeId = item.optLong("episode_id", 0L),
                                clientEventId = item.optString("client_event_id")
                                    .takeIf { it.isNotBlank() && it != "null" },
                                deltaSeconds = item.optLong("delta_seconds", 0L),
                                listenedAtSeconds = item.optLong("listened_at", 0L),
                            ),
                        )
                    }
                },
                hasMore = obj.optBoolean("has_more", false),
                nextAfterId = obj.optLong("next_after_id", afterId),
            )
        }

    override suspend fun fetchBookmarks(config: MionServerConfig): Result<List<MionRemoteBookmark>> =
        getJson(config, "/api/v1/bookmarks") { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optLong("id", 0L)
                    val episodeId = obj.optLong("episode_id", 0L)
                    val episodeObj = obj.optJSONObject("episode")
                    val guid = episodeObj?.optString("guid")?.trim().orEmpty()
                    if (id <= 0L || episodeId <= 0L) continue
                    add(
                        MionRemoteBookmark(
                            id = id,
                            episodeId = episodeId,
                            episodeGuid = guid,
                            positionSeconds = obj.optLong("position_seconds", 0L),
                            note = obj.optString("note").takeIf { it.isNotBlank() && it != "null" },
                            createdAtSeconds = obj.optLong("created_at", 0L),
                            updatedAtSeconds = obj.optLong("updated_at", 0L),
                        ),
                    )
                }
            }
        }

    override suspend fun importBookmarks(
        config: MionServerConfig,
        bookmarks: List<MionBookmarkImport>,
    ): Result<Unit> = postJson(config, "/api/v1/bookmarks/import", bookmarksBody(bookmarks)) { }

    override suspend fun deleteBookmark(
        config: MionServerConfig,
        episodeId: Long,
        bookmarkId: Long,
    ): Result<Unit> = requestJson(config, "DELETE", "/api/v1/episodes/$episodeId/bookmarks/$bookmarkId", null) { }

    override suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray> =
        runRequest(config, "GET", "/api/v1/system/backup", null) { stream -> stream.readBytes() }

    override suspend fun fetchQueueEpisodeIds(config: MionServerConfig): Result<List<Long>> =
        getJson(config, "/api/v1/queue") { body ->
            val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
            idsFromArray(items) { obj ->
                obj.optJSONObject("episode")?.optLong("id") ?: obj.optLong("episode_id", 0L)
            }
        }

    override suspend fun addQueueItem(config: MionServerConfig, episodeId: Long, playNext: Boolean): Result<Unit> =
        postJson(
            config,
            "/api/v1/queue",
            JSONObject()
                .put("episode_id", episodeId)
                .put("mode", if (playNext) "play_next" else "append")
                .toString(),
        ) { }

    override suspend fun removeQueueItem(config: MionServerConfig, episodeId: Long): Result<Unit> =
        requestJson(config, "DELETE", "/api/v1/queue/$episodeId", null) { }

    override suspend fun reorderQueue(config: MionServerConfig, episodeIds: List<Long>): Result<Unit> =
        requestJson(
            config,
            "PUT",
            "/api/v1/queue/reorder",
            JSONObject().put("episode_ids", jsonLongArray(episodeIds)).toString(),
        ) { }

    override suspend fun fetchPlaylists(config: MionServerConfig): Result<List<MionRemotePlaylist>> =
        getJson(config, "/api/v1/playlists") { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(MionRemotePlaylist(id = obj.optLong("id", 0L), name = name))
                }
            }
        }

    override suspend fun createPlaylist(config: MionServerConfig, name: String): Result<Long> =
        postJson(config, "/api/v1/playlists", JSONObject().put("name", name).toString()) { body ->
            JSONObject(body).optLong("id", 0L)
        }

    override suspend fun fetchPlaylistEpisodeIds(
        config: MionServerConfig,
        playlistId: Long,
    ): Result<List<Long>> = getJson(config, "/api/v1/playlists/$playlistId") { body ->
        val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
        idsFromArray(items) { obj ->
            obj.optLong("episode_id", 0L).takeIf { it > 0L }
                ?: obj.optJSONObject("episode")?.optLong("id", 0L)
                ?: 0L
        }
    }

    override suspend fun addPlaylistItem(
        config: MionServerConfig,
        playlistId: Long,
        episodeId: Long,
    ): Result<Unit> = postJson(
        config,
        "/api/v1/playlists/$playlistId/items",
        JSONObject().put("episode_id", episodeId).toString(),
    ) { }

    override suspend fun removePlaylistItem(
        config: MionServerConfig,
        playlistId: Long,
        episodeId: Long,
    ): Result<Unit> = requestJson(config, "DELETE", "/api/v1/playlists/$playlistId/items/$episodeId", null) { }

    override suspend fun reorderPlaylist(
        config: MionServerConfig,
        playlistId: Long,
        episodeIds: List<Long>,
    ): Result<Unit> = requestJson(
        config,
        "PUT",
        "/api/v1/playlists/$playlistId/reorder",
        JSONObject().put("episode_ids", jsonLongArray(episodeIds)).toString(),
    ) { }

    override suspend fun fetchTranscript(
        config: MionServerConfig,
        remoteEpisodeId: Long,
    ): Result<MionTranscript?> = getJson(config, "/api/v1/episodes/$remoteEpisodeId/transcript") { body ->
        val transcript = JSONObject(body).optJSONObject("transcript") ?: return@getJson null
        val segments = transcript.optJSONArray("segments") ?: JSONArray()
        MionTranscript(
            content = transcript.optString("content"),
            language = transcript.optString("language").takeIf { it.isNotBlank() && it != "null" },
            segments = buildList {
                for (i in 0 until segments.length()) {
                    val obj = segments.optJSONObject(i) ?: continue
                    val text = obj.optString("text")
                    if (text.isNotBlank()) {
                        add(MionTranscriptSegment(startTimeSeconds = obj.optDouble("start_time", 0.0), text = text))
                    }
                }
            },
        )
    }

    override suspend fun semanticSearch(
        config: MionServerConfig,
        query: String,
        limit: Int,
    ): Result<List<MionSearchResult>> =
        getJson(config, "/api/v1/semantic/search?q=${encodeQuery(query)}&limit=$limit") { body ->
            val results = JSONObject(body).optJSONArray("results") ?: JSONArray()
            parseSearchResults(results)
        }

    override suspend fun addPodcast(config: MionServerConfig, rssUrl: String): Result<MionAddedPodcast> =
        postJson(config, "/api/v1/podcasts", JSONObject().put("rss_url", rssUrl).toString()) { body ->
            val obj = JSONObject(body)
            MionAddedPodcast(
                id = obj.optLong("id", 0L),
                rssUrl = obj.optString("rss_url").trim(),
                title = obj.optString("title", rssUrl),
                imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
            )
        }

    override suspend fun unsubscribePodcast(config: MionServerConfig, podcastRemoteId: Long): Result<Unit> =
        requestJson(config, "DELETE", "/api/v1/subscriptions/$podcastRemoteId", null) { }

    override suspend fun fetchStatsOverview(config: MionServerConfig): Result<MionStatsOverview> =
        getJson(config, "/api/v1/stats/overview?year=all") { body ->
            val obj = JSONObject(body)
            val top = obj.optJSONArray("top_podcasts") ?: JSONArray()
            MionStatsOverview(
                totalSeconds = obj.optLong("total_seconds", 0L),
                sessionCount = obj.optLong("session_count", 0L),
                avgSessionSeconds = obj.optLong("avg_session_seconds", 0L),
                speedSavedSeconds = obj.optLong("speed_saved_seconds", 0L),
                skipSavedSeconds = obj.optLong("skip_saved_seconds", 0L),
                topPodcasts = buildList {
                    for (i in 0 until top.length()) {
                        val item = top.optJSONObject(i) ?: continue
                        add(MionPodcastStat(title = item.optString("title"), seconds = item.optLong("seconds", 0L)))
                    }
                },
            )
        }

    override suspend fun askLibrary(
        config: MionServerConfig,
        question: String,
        limit: Int,
    ): Result<MionAskAnswer> = postJson(
        config,
        "/api/v1/semantic/ask",
        JSONObject().put("question", question).put("limit", limit).toString(),
    ) { body ->
        val obj = JSONObject(body)
        val citations = obj.optJSONArray("citations") ?: JSONArray()
        MionAskAnswer(
            answer = obj.optString("answer"),
            citations = parseSearchResults(citations),
        )
    }

    private fun parseSearchResults(array: JSONArray): List<MionSearchResult> = buildList {
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            add(
                MionSearchResult(
                    episodeId = obj.optLong("episode_id", 0L),
                    episodeTitle = obj.optString("episode_title"),
                    podcastTitle = obj.optString("podcast_title"),
                    snippet = obj.optString("snippet"),
                    startTimeSeconds = obj.optDouble("start_time", 0.0),
                    imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
                ),
            )
        }
    }

    private fun idsFromArray(array: JSONArray, extract: (JSONObject) -> Long): List<Long> = buildList {
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = extract(obj)
            if (id > 0L) add(id)
        }
    }

    private fun jsonLongArray(ids: List<Long>): JSONArray = JSONArray().apply { ids.forEach { put(it) } }

    private fun encodeQuery(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun progressBody(updates: List<MionProgressUpdate>): String {
        val array = JSONArray()
        for (update in updates) {
            array.put(
                JSONObject()
                    .put("episode_id", update.episodeId)
                    .put("position", update.positionSeconds)
                    .put("at", update.atSeconds)
                    .put("listened", update.listenedSeconds)
                    .put("duration", update.durationSeconds)
                    .put("finished", update.finished),
            )
        }
        return JSONObject()
            .put("client", "mionmobile")
            .put("sent_at", currentTimeMillis())
            .put("updates", array)
            .toString()
    }

    private fun listeningEventsBody(events: List<MionListeningEventUpload>): String {
        val array = JSONArray()
        for (event in events) {
            array.put(
                JSONObject()
                    .put("client_event_id", event.clientEventId)
                    .put("episode_id", event.episodeId)
                    .put("delta_seconds", event.deltaSeconds)
                    .put("at", event.atMs)
                    .put("speed_saved_seconds", event.speedSavedSeconds)
                    .put("skip_saved_seconds", event.skipSavedSeconds)
                    .put("start_position", event.startPositionSeconds)
                    .put("end_position", event.endPositionSeconds),
            )
        }
        return JSONObject()
            .put("client", "mobile")
            .put("sent_at", currentTimeMillis())
            .put("events", array)
            .toString()
    }

    private fun bookmarksBody(bookmarks: List<MionBookmarkImport>): String {
        val array = JSONArray()
        for (bookmark in bookmarks) {
            val item = JSONObject()
                .put("episode_guid", bookmark.episodeGuid)
                .put("position_seconds", bookmark.positionSeconds)
            if (bookmark.note.isNullOrBlank()) {
                item.put("note", JSONObject.NULL)
            } else {
                item.put("note", bookmark.note)
            }
            array.put(item)
        }
        return JSONObject().put("bookmarks", array).toString()
    }

    private suspend fun <T> getJson(
        config: MionServerConfig,
        path: String,
        parse: (String) -> T,
    ): Result<T> = runRequest(config, "GET", path, null) { stream ->
        parse(stream.bufferedReader().use { it.readText() })
    }

    private suspend fun <T> postJson(
        config: MionServerConfig,
        path: String,
        body: String,
        parse: (String) -> T,
    ): Result<T> = runRequest(config, "POST", path, body) { stream ->
        parse(stream.bufferedReader().use { it.readText() })
    }

    private suspend fun <T> requestJson(
        config: MionServerConfig,
        method: String,
        path: String,
        body: String?,
        parse: (String) -> T,
    ): Result<T> = runRequest(config, method, path, body) { stream ->
        val text = stream.bufferedReader().use { it.readText() }
        if (text.isBlank()) parse("{}") else parse(text)
    }

    private suspend fun <T> runRequest(
        config: MionServerConfig,
        method: String,
        path: String,
        requestBody: String?,
        parse: (java.io.InputStream) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isValid) {
                throw MionException(MionErrorCode.INVALID_FEED_URL)
            }
            val endpoint = "${config.normalizedBaseUrl}$path"
            val connection = openHttpConnection(endpoint, config.network, method).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                val key = config.apiKey.trim()
                if (key.isNotEmpty()) {
                    setRequestProperty("X-API-Key", key)
                }
                if (requestBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (requestBody != null) {
                    connection.outputStream.use { out ->
                        out.write(requestBody.toByteArray(Charsets.UTF_8))
                    }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = status)
                }
                runCatching {
                    connection.inputStream.use(parse)
                }.getOrElse {
                    throw MionException(MionErrorCode.PARSE_ERROR, cause = it)
                }
            } catch (e: MionException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw MionException(MionErrorCode.TIMEOUT, cause = e)
            } catch (e: SSLException) {
                throw MionException(MionErrorCode.TLS_ERROR, cause = e)
            } catch (e: IOException) {
                val msg = e.message.orEmpty()
                if (msg.contains("CLEARTEXT", ignoreCase = true)) {
                    throw MionException(MionErrorCode.CLEARTEXT_HTTP_BLOCKED, cause = e)
                }
                throw MionException(MionErrorCode.NETWORK_ERROR, cause = e)
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
    }
}
