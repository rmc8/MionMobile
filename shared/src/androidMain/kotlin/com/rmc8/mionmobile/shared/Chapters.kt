package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

suspend fun fetchEpisodeChapters(url: String, network: NetworkOptions): Result<List<EpisodeChapter>> =
    withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = url.trim()
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                throw MionException(MionErrorCode.INVALID_FEED_URL)
            }
            val connection = openHttpConnection(trimmed, network, "GET").apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json, */*")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = code)
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                parseEpisodeChapters(body)
            } finally {
                connection.disconnect()
            }
        }
    }

internal fun parseEpisodeChapters(body: String): List<EpisodeChapter> {
    val root = JSONObject(body)
    val array = root.optJSONArray("chapters") ?: return emptyList()
    val chapters = mutableListOf<EpisodeChapter>()
    for (index in 0 until array.length()) {
        val obj = array.optJSONObject(index) ?: continue
        val startSeconds = obj.optDouble("startTime", -1.0)
        if (startSeconds.isNaN() || startSeconds < 0.0) continue
        val title = obj.optString("title").trim().ifEmpty { "Chapter ${index + 1}" }
        chapters += EpisodeChapter(
            startTimeMs = (startSeconds * 1000.0).toLong(),
            title = title,
            imageUrl = obj.optString("img").takeIf { it.isNotBlank() },
        )
    }
    return chapters.sortedBy { it.startTimeMs }
}
