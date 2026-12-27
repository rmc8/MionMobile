package com.rmc8.mionmobile.shared

import org.json.JSONArray
import org.json.JSONObject

class AndroidMionClient : MionClient {
    override suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo> =
        getJson(config, "/api/v1/version") { body ->
            val obj = JSONObject(body)
            val version = obj.optString("mion").ifBlank { obj.optString("version") }.ifBlank { "unknown" }
            val laravelVersion = obj.optString("laravel").takeIf { it.isNotBlank() && it != "null" }
            MionServerInfo(version = version, laravelVersion = laravelVersion)
        }

    override suspend fun fetchAuthMe(config: MionServerConfig): Result<MionAuthMe> =
        getJson(config, "/api/v1/auth/me") { body ->
            val obj = JSONObject(body)
            val role = obj.optString("role").ifBlank {
                obj.optJSONObject("user")?.optString("role").orEmpty()
            }.trim()
            MionAuthMe(role = role)
        }

    override suspend fun exchangePairingCode(config: MionServerConfig, code: String): Result<String> =
        postJson(
            config,
            "/api/v1/pairing/exchange",
            JSONObject()
                .put("code", code.trim())
                .put("device_name", "MionMobile")
                .toString(),
        ) { body ->
            val key = JSONObject(body).optString("plaintext_key").trim()
            require(key.isNotEmpty()) { "Missing plaintext_key" }
            key
        }

    override suspend fun fetchMediaCapabilities(config: MionServerConfig): Result<MionMediaCapabilities> =
        getJson(config, "/api/v1/media/capabilities") { body ->
            val obj = JSONObject(body)
            val rawQualities = obj.optJSONArray("qualities") ?: JSONArray()
            val qualities = buildList {
                for (i in 0 until rawQualities.length()) {
                    val value = rawQualities.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
            MionMediaCapabilities(
                proxyEnabled = obj.optBoolean("proxy_enabled", false),
                transcodeEnabled = obj.optBoolean("transcode_enabled", false),
                transcodeCacheEnabled = obj.optBoolean("transcode_cache_enabled", false),
                qualities = qualities,
                defaultQuality = obj.optString("default_quality").ifBlank { "original" },
            )
        }

    override suspend fun streamSyncEvents(
        config: MionServerConfig,
        lastEventId: Long,
        onEvent: suspend (MionSyncEvent) -> Unit,
    ): Result<Unit> = MionApiTransport(config).streamSse("/api/v1/sync/events", lastEventId, onEvent)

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

    override suspend fun updateBookmarkNote(
        config: MionServerConfig,
        episodeId: Long,
        bookmarkId: Long,
        note: String?,
    ): Result<Unit> {
        val payload = JSONObject().put("note", note ?: JSONObject.NULL).toString()
        return requestJson(config, "PATCH", "/api/v1/episodes/$episodeId/bookmarks/$bookmarkId", payload) { }
    }

    override suspend fun downloadBackup(config: MionServerConfig): Result<ByteArray> =
        runRequest(config, "GET", "/api/v1/system/backup", null) { stream -> stream.readBytes() }

    override suspend fun restoreBackup(config: MionServerConfig, backupBytes: ByteArray): Result<Unit> =
        MionApiTransport(config).postBinary("/api/v1/system/backup/restore", backupBytes)

    suspend fun restoreBackup(
        config: MionServerConfig,
        contentLength: Long,
        openStream: () -> java.io.InputStream,
    ): Result<Unit> = MionApiTransport(config).postStream(
        "/api/v1/system/backup/restore",
        contentLength,
        openStream,
    )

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

    override suspend fun clearQueue(config: MionServerConfig): Result<Unit> =
        requestJson(config, "DELETE", "/api/v1/queue", null) { }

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

    override suspend fun deletePlaylist(config: MionServerConfig, playlistId: Long): Result<Unit> =
        requestJson(config, "DELETE", "/api/v1/playlists/$playlistId", null) { }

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

    override suspend fun favoritePodcast(config: MionServerConfig, podcastId: Long): Result<Unit> =
        requestJson(config, "POST", "/api/v1/podcasts/$podcastId/favorite", null) { }

    override suspend fun unfavoritePodcast(config: MionServerConfig, podcastId: Long): Result<Unit> =
        requestJson(config, "DELETE", "/api/v1/podcasts/$podcastId/favorite", null) { }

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

    private suspend fun <T> getJson(
        config: MionServerConfig,
        path: String,
        parse: (String) -> T,
    ): Result<T> = MionApiTransport(config).get(path, parse)

    private suspend fun <T> postJson(
        config: MionServerConfig,
        path: String,
        body: String,
        parse: (String) -> T,
    ): Result<T> = MionApiTransport(config).post(path, body, parse)

    private suspend fun <T> requestJson(
        config: MionServerConfig,
        method: String,
        path: String,
        body: String?,
        parse: (String) -> T,
    ): Result<T> = MionApiTransport(config).request(method, path, body, parse)

    private suspend fun <T> runRequest(
        config: MionServerConfig,
        method: String,
        path: String,
        requestBody: String?,
        parse: (java.io.InputStream) -> T,
    ): Result<T> = MionApiTransport(config).requestStream(method, path, requestBody, parse)
}
