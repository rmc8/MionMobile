package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
private const val ITUNES_LOOKUP_URL = "https://itunes.apple.com/lookup"
private const val ITUNES_RSS_BASE_URL = "https://itunes.apple.com"
private const val MAX_ITUNES_FETCH = 200

class AndroidPodcastDirectory(
    private val userAgent: String = "MionMobile",
) : PodcastDirectory {
    override suspend fun search(
        query: String,
        country: String,
        lang: String,
        page: Int,
        pageSize: Int,
    ): SearchPodcastsResult = withContext(Dispatchers.IO) {
        val term = query.trim()
        if (term.isEmpty()) {
            throw MionException(MionErrorCode.EMPTY_SEARCH_QUERY)
        }

        val normalizedCountry = normalizeCountry(country)
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 50)
        val offset = (safePage - 1) * safePageSize
        val fetchLimit = (offset + safePageSize + 1).coerceAtMost(MAX_ITUNES_FETCH)

        val encodedTerm = URLEncoder.encode(term, Charsets.UTF_8.name())
        val encodedLang = URLEncoder.encode(lang.trim().ifEmpty { "ja_jp" }, Charsets.UTF_8.name())
        val url = "$ITUNES_SEARCH_URL?media=podcast&entity=podcast&term=$encodedTerm" +
            "&country=$normalizedCountry&lang=$encodedLang&limit=$fetchLimit"

        val body = fetchJson(url)
        val root = JSONObject(body)
        val resultsArray = root.optJSONArray("results") ?: return@withContext SearchPodcastsResult(
            results = emptyList(),
            page = safePage,
            hasMore = false,
        )

        val allItems = buildList {
            for (i in 0 until resultsArray.length()) {
                val item = resultsArray.optJSONObject(i) ?: continue
                val feedUrl = item.optString("feedUrl").trim()
                if (feedUrl.isEmpty()) continue
                add(
                    DirectoryPodcast(
                        id = item.optLong("collectionId", i.toLong()).toString(),
                        title = item.optString("collectionName").ifBlank { "Untitled" },
                        author = item.optStringOrNull("artistName"),
                        rssUrl = feedUrl,
                        imageUrl = item.optStringOrNull("artworkUrl600") ?: item.optStringOrNull("artworkUrl100"),
                        genre = item.optStringOrNull("primaryGenreName"),
                        episodeCount = item.optInt("trackCount").takeIf { it > 0 },
                    ),
                )
            }
        }

        val hasMore = allItems.size > offset + safePageSize
        val pageItems = allItems.drop(offset).take(safePageSize)
        SearchPodcastsResult(
            results = pageItems,
            page = safePage,
            hasMore = hasMore,
        )
    }

    override suspend fun topCharts(
        country: String,
        genreId: String?,
        limit: Int,
    ): List<DirectoryPodcast> = withContext(Dispatchers.IO) {
        val countryLower = normalizeCountry(country).lowercase()
        val safeLimit = limit.coerceIn(1, 100)
        val genrePart = genreId?.trim()?.takeIf { it.isNotEmpty() && it != "all" }?.let { "/genre=$it" }.orEmpty()
        val chartUrl = "$ITUNES_RSS_BASE_URL/$countryLower/rss/toppodcasts/limit=$safeLimit$genrePart/json"

        val chartBody = fetchJson(chartUrl)
        val feed = JSONObject(chartBody).optJSONObject("feed") ?: return@withContext emptyList()
        val entries = feed.optJSONArray("entry") ?: return@withContext emptyList()

        data class RawChartItem(
            val id: String,
            val rank: Int,
            val title: String,
            val author: String?,
            val imageUrl: String?,
            val genre: String?,
        )

        val rawItems = buildList {
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                val id = entry.optJSONObject("id")?.optJSONObject("attributes")?.optString("im:id")?.trim()
                if (id.isNullOrEmpty()) continue
                val title = entry.optJSONObject("im:name")?.optString("label")?.trim().orEmpty()
                val author = entry.optJSONObject("im:artist")?.optString("label")?.trim()?.takeIf { it.isNotEmpty() }
                val images = entry.optJSONArray("im:image")
                val imageUrl = if (images != null && images.length() > 0) {
                    images.optJSONObject(images.length() - 1)?.optString("label")?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val genre = entry.optJSONObject("category")
                    ?.optJSONObject("attributes")
                    ?.optString("label")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                add(RawChartItem(id = id, rank = i + 1, title = title.ifBlank { "Untitled" }, author = author, imageUrl = imageUrl, genre = genre))
            }
        }

        if (rawItems.isEmpty()) return@withContext emptyList()

        val resolvedById = lookupFeedInfo(rawItems.map { it.id })
        rawItems.map { raw ->
            val lookup = resolvedById[raw.id]
            DirectoryPodcast(
                id = raw.id,
                title = raw.title,
                author = raw.author,
                rssUrl = lookup?.feedUrl,
                imageUrl = lookup?.artworkUrl ?: raw.imageUrl,
                genre = raw.genre,
                rank = raw.rank,
            )
        }
    }

    private data class LookupInfo(val feedUrl: String?, val artworkUrl: String?)

    private fun lookupFeedInfo(ids: List<String>): Map<String, LookupInfo> {
        if (ids.isEmpty()) return emptyMap()
        return runCatching {
            val joined = ids.joinToString(",")
            val body = fetchJson("$ITUNES_LOOKUP_URL?id=$joined")
            val results = JSONObject(body).optJSONArray("results") ?: return emptyMap()
            buildMap {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val id = item.optLong("collectionId", -1L)
                    if (id <= 0) continue
                    val feedUrl = item.optStringOrNull("feedUrl")
                    val artworkUrl = item.optStringOrNull("artworkUrl600") ?: item.optStringOrNull("artworkUrl100")
                    put(id.toString(), LookupInfo(feedUrl, artworkUrl))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun fetchJson(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = code)
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun normalizeCountry(value: String): String {
        val trimmed = value.trim()
        return if (trimmed.length == 2 && trimmed.all { it in 'A'..'Z' || it in 'a'..'z' }) {
            trimmed.uppercase()
        } else {
            "JP"
        }
    }
}

private fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).trim().takeIf { it.isNotEmpty() }
}
