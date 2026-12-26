package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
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

    suspend fun postBinary(path: String, body: ByteArray): Result<Unit> {
        if (body.isEmpty()) return Result.failure(MionException(MionErrorCode.PARSE_ERROR))
        return postStream(path, body.size.toLong()) { ByteArrayInputStream(body) }
    }

    suspend fun postStream(
        path: String,
        contentLength: Long,
        openStream: () -> InputStream,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!config.isValid) throw MionException(MionErrorCode.INVALID_FEED_URL)
            if (contentLength == 0L) throw MionException(MionErrorCode.PARSE_ERROR)
            val endpoint = "${config.normalizedBaseUrl}$path"
            val connection = openHttpConnection(endpoint, config.network, "POST").apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 120_000
                setRequestProperty("Accept", "application/json")
                val key = config.apiKey.trim()
                if (key.isNotEmpty()) setRequestProperty("X-API-Key", key)
                doOutput = true
                setRequestProperty("Content-Type", "application/octet-stream")
                if (contentLength > 0L) {
                    setFixedLengthStreamingMode(contentLength)
                } else {
                    setChunkedStreamingMode(64 * 1024)
                }
            }
            try {
                openStream().use { input ->
                    connection.outputStream.use { out ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            total += read
                        }
                        if (total == 0L) throw MionException(MionErrorCode.PARSE_ERROR)
                    }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = status)
                }
                connection.inputStream.use { it.readBytes() }
                Result.success(Unit)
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
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: MionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(MionException(MionErrorCode.UNKNOWN, cause = e))
        }
    }

    suspend fun streamSse(
        path: String,
        lastEventId: Long,
        onEvent: suspend (MionSyncEvent) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!config.isValid) throw MionException(MionErrorCode.INVALID_FEED_URL)
            val endpoint = "${config.normalizedBaseUrl}$path"
            val connection = openHttpConnection(endpoint, config.network, "GET").apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 0
                setRequestProperty("Accept", "text/event-stream")
                val key = config.apiKey.trim()
                if (key.isNotEmpty()) setRequestProperty("X-API-Key", key)
                if (lastEventId > 0L) setRequestProperty("Last-Event-ID", lastEventId.toString())
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = status)
                }
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    var eventId = lastEventId
                    val data = StringBuilder()
                    var hasData = false
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readLine() ?: break
                        when {
                            line.isEmpty() -> {
                                if (hasData) {
                                    parseSseEvent(data.toString(), eventId)?.let { onEvent(it) }
                                    data.clear()
                                    hasData = false
                                }
                            }
                            line.startsWith(":") -> Unit
                            line.startsWith("id:") -> {
                                line.removePrefix("id:").trim().toLongOrNull()?.let { eventId = it }
                            }
                            line.startsWith("event:") -> Unit
                            line.startsWith("data:") -> {
                                if (hasData) data.append('\n')
                                data.append(line.removePrefix("data:").trimStart())
                                hasData = true
                            }
                        }
                    }
                    if (hasData) {
                        parseSseEvent(data.toString(), eventId)?.let { onEvent(it) }
                    }
                }
            } finally {
                connection.disconnect()
            }
            Result.success(Unit)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: MionException) {
            Result.failure(e)
        } catch (e: SocketTimeoutException) {
            Result.failure(MionException(MionErrorCode.TIMEOUT, cause = e))
        } catch (e: SSLException) {
            Result.failure(MionException(MionErrorCode.TLS_ERROR, cause = e))
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            val code = if (msg.contains("CLEARTEXT", ignoreCase = true)) {
                MionErrorCode.CLEARTEXT_HTTP_BLOCKED
            } else {
                MionErrorCode.NETWORK_ERROR
            }
            Result.failure(MionException(code, cause = e))
        }
    }

    private fun parseSseEvent(data: String, fallbackId: Long): MionSyncEvent? {
        val json = runCatching { JSONObject(data) }.getOrNull() ?: return null
        val id = json.optLong("id", fallbackId).takeIf { it > 0L } ?: fallbackId
        val kind = json.optString("kind").trim()
        if (kind.isEmpty()) return null
        return MionSyncEvent(id = id, kind = kind)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
    }
}

internal fun progressBody(updates: List<MionProgressUpdate>): String {
    val array = JSONArray()
    for (update in updates) {
        val item = JSONObject()
            .put("episode_id", update.episodeId)
            .put("position", update.positionSeconds)
            .put("at", update.atSeconds)
            .put("listened", update.listenedSeconds)
            .put("duration", update.durationSeconds)
            .put("finished", update.finished)
        update.updateId?.trim()?.takeIf { it.isNotEmpty() }?.let { item.put("update_id", it) }
        array.put(item)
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
