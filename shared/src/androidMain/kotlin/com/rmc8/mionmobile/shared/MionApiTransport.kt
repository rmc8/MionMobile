package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

internal class MionApiTransport(private val config: MionServerConfig) {
    suspend fun <T> get(path: String, parse: (String) -> T): Result<T> =
        requestStream("GET", path, null) { stream ->
            parse(stream.bufferedReader().use { it.readText() })
        }

    suspend fun <T> post(path: String, body: String, parse: (String) -> T): Result<T> =
        requestStream("POST", path, body) { stream ->
            parse(stream.bufferedReader().use { it.readText() })
        }

    suspend fun <T> request(
        method: String,
        path: String,
        body: String?,
        parse: (String) -> T,
    ): Result<T> = requestStream(method, path, body) { stream ->
        val text = stream.bufferedReader().use { it.readText() }
        if (text.isBlank()) parse("{}") else parse(text)
    }

    suspend fun <T> requestStream(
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

internal fun progressBody(updates: List<MionProgressUpdate>): String {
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

internal fun listeningEventsBody(events: List<MionListeningEventUpload>): String {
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

internal fun bookmarksBody(bookmarks: List<MionBookmarkImport>): String {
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
