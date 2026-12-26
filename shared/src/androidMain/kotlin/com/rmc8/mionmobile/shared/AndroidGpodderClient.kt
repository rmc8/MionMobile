package com.rmc8.mionmobile.shared

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.SSLException

class AndroidGpodderClient : GpodderClient {
    override suspend fun fetchSubscriptionChanges(
        config: GpodderServerConfig,
        sinceSeconds: Long,
    ): Result<GpodderSubscriptionDelta> = runRequest(config, "GET", subscriptionsPath(config, sinceSeconds), null) { body ->
        val obj = JSONObject(body)
        GpodderSubscriptionDelta(
            add = obj.optJSONArray("add").toStringList(),
            remove = obj.optJSONArray("remove").toStringList(),
            timestampSeconds = obj.optLong("timestamp", 0L).takeIf { it > 0L },
        )
    }

    override suspend fun uploadSubscriptionChanges(
        config: GpodderServerConfig,
        add: List<String>,
        remove: List<String>,
    ): Result<Long?> = runRequest(config, "POST", subscriptionsPath(config, null), subscriptionBody(add, remove)) { body ->
        runCatching { JSONObject(body).optLong("timestamp", 0L).takeIf { it > 0L } }.getOrNull()
    }

    override suspend fun fetchEpisodeActions(
        config: GpodderServerConfig,
        sinceSeconds: Long,
    ): Result<GpodderEpisodeActionDelta> = runRequest(config, "GET", episodesPath(config, sinceSeconds), null) { body ->
        val obj = JSONObject(body)
        val array = obj.optJSONArray("actions") ?: JSONArray()
        val actions = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val podcast = item.optString("podcast").trim()
                val episode = item.optString("episode").trim()
                if (podcast.isEmpty() || episode.isEmpty()) continue
                add(
                    GpodderEpisodeAction(
                        podcastUrl = podcast,
                        episodeUrl = episode,
                        action = item.optString("action", "play"),
                        positionSeconds = item.optLongOrNull("position")?.coerceAtLeast(0L),
                        totalSeconds = item.optLongOrNull("total")?.coerceAtLeast(0L),
                        timestampSeconds = GpodderTimestamps.parseRfc3339(item.optString("timestamp"))?.div(1000L),
                    ),
                )
            }
        }
        GpodderEpisodeActionDelta(
            actions = actions,
            timestampSeconds = obj.optLong("timestamp", 0L).takeIf { it > 0L },
        )
    }

    override suspend fun uploadEpisodeActions(
        config: GpodderServerConfig,
        actions: List<GpodderEpisodeAction>,
    ): Result<Long?> = runRequest(config, "POST", episodesPath(config, null), episodeActionsBody(actions)) { body ->
        runCatching { JSONObject(body).optLong("timestamp", 0L).takeIf { it > 0L } }.getOrNull()
    }

    override suspend fun fetchDevices(config: GpodderServerConfig): Result<List<GpodderDevice>> =
        runRequest(config, "GET", devicesPath(config), null) { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    parseDevice(item)?.let { add(it) }
                }
            }
        }

    override suspend fun saveDevice(
        config: GpodderServerConfig,
        caption: String,
        type: String,
    ): Result<GpodderDevice> {
        val user = encodePathSegment(config.normalizedUsername)
        val device = encodePathSegment(config.normalizedDeviceId)
        val body = JSONObject()
            .put("caption", caption.trim().ifBlank { config.normalizedDeviceId })
            .put("type", type.ifBlank { "mobile" })
            .toString()
        return runRequest(config, "POST", "/api/2/devices/$user/$device", body) { response ->
            parseDevice(JSONObject(response))
                ?: throw IllegalArgumentException("Missing device id")
        }
    }

    override suspend fun fetchFavorites(config: GpodderServerConfig): Result<List<GpodderFavorite>> =
        runRequest(config, "GET", favoritesPath(config), null) { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val podcast = item.optString("podcast").trim()
                    val episode = item.optString("episode").trim()
                    if (podcast.isNotEmpty() && episode.isNotEmpty()) {
                        add(GpodderFavorite(podcastUrl = podcast, episodeUrl = episode))
                    }
                }
            }
        }

    override suspend fun uploadFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> =
        runRequest(
            config,
            "POST",
            favoritesPath(config),
            favoriteBody(favorite),
        ) { }

    override suspend fun deleteFavorite(config: GpodderServerConfig, favorite: GpodderFavorite): Result<Unit> =
        runRequest(
            config,
            "DELETE",
            favoritesPath(config),
            favoriteBody(favorite),
            allowNotFound = true,
        ) { }

    private fun favoriteBody(favorite: GpodderFavorite): String =
        JSONObject()
            .put("podcast", favorite.podcastUrl)
            .put("episode", favorite.episodeUrl)
            .toString()

    private fun favoritesPath(config: GpodderServerConfig): String {
        val user = encodePathSegment(config.normalizedUsername)
        return "/api/2/favorites/$user"
    }

    private fun devicesPath(config: GpodderServerConfig): String {
        val user = encodePathSegment(config.normalizedUsername)
        return "/api/2/devices/$user"
    }

    private fun parseDevice(item: JSONObject): GpodderDevice? {
        val id = item.optString("id").trim()
        if (id.isEmpty()) return null
        return GpodderDevice(
            id = id,
            caption = item.optString("caption").trim().ifBlank { id },
            type = item.optString("type").trim().ifBlank { "mobile" },
            subscriptions = item.optInt("subscriptions", 0).coerceAtLeast(0),
            lastSyncAtSeconds = item.optLongOrNull("last_sync_at")?.takeIf { it > 0L },
        )
    }

    private fun subscriptionsPath(config: GpodderServerConfig, sinceSeconds: Long?): String {
        val user = encodePathSegment(config.normalizedUsername)
        val device = encodePathSegment(config.normalizedDeviceId)
        val query = sinceSeconds?.let { "?since=$it" }.orEmpty()
        return "/api/2/subscriptions/$user/$device$query"
    }

    private fun episodesPath(config: GpodderServerConfig, sinceSeconds: Long?): String {
        val user = encodePathSegment(config.normalizedUsername)
        val query = sinceSeconds?.let { "?since=$it" }.orEmpty()
        return "/api/2/episodes/$user$query"
    }

    private fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun subscriptionBody(add: List<String>, remove: List<String>): String =
        JSONObject()
            .put("add", JSONArray(add))
            .put("remove", JSONArray(remove))
            .toString()

    private fun episodeActionsBody(actions: List<GpodderEpisodeAction>): String {
        val array = JSONArray()
        for (action in actions) {
            val item = JSONObject()
                .put("podcast", action.podcastUrl)
                .put("episode", action.episodeUrl)
                .put("action", action.action)
            action.positionSeconds?.let { item.put("position", it) }
            action.totalSeconds?.let { item.put("total", it) }
            action.timestampSeconds?.let { seconds ->
                item.put("timestamp", GpodderTimestamps.formatRfc3339(seconds * 1000L))
            }
            array.put(item)
        }
        return array.toString()
    }

    private suspend fun <T> runRequest(
        config: GpodderServerConfig,
        method: String,
        path: String,
        requestBody: String?,
        allowNotFound: Boolean = false,
        parse: (String) -> T,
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
                val credentials = Base64.encodeToString(
                    "${config.normalizedUsername}:${config.secret}".toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP,
                )
                setRequestProperty("Authorization", "Basic $credentials")
                setRequestProperty("X-API-Key", config.secret)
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
                if (status !in 200..299 && !(allowNotFound && status == 404)) {
                    throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = status)
                }
                val body = if (status == 204 || status == 404) "" else {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
                runCatching { parse(body) }.getOrElse {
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

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val value = optString(i).trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
    }
}
