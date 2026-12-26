package com.rmc8.mionmobile.shared

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private const val FEED_BUFFER_BYTES = 16 * 1024
private val HTML_TAG_REGEX = Regex("<[^>]*>")
private val HTML_BREAK_TAG_REGEX = Regex("(?i)<\\s*br\\s*/?\\s*>")
private val HTML_BLOCK_END_TAG_REGEX = Regex("(?i)<\\s*/\\s*(?:p|div|li|h[1-6]|blockquote|tr|section|article)\\s*>")
private val HTML_LIST_ITEM_START_TAG_REGEX = Regex("(?i)<\\s*li(?:\\s[^>]*)?>")
private val HTML_ENTITY_REGEX = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
private val HTML_HORIZONTAL_SPACE_REGEX = Regex("[\\t\\u00A0 ]+")
private val DATE_PATTERNS = listOf(
    "EEE, dd MMM yyyy HH:mm:ss ZZZ",
    "EEE, dd MMM yyyy HH:mm:ss zzz",
    "yyyy-MM-dd'T'HH:mm:ssXXX",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
)

class AndroidRssFetcher(
    private val userAgent: String = "MionMobile",
) : RssFetcher {
    override suspend fun fetch(url: String): ParsedFeed = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, */*")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = code)
            }
            BufferedInputStream(connection.inputStream, FEED_BUFFER_BYTES).use { stream ->
                val parser = Xml.newPullParser().apply {
                    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    setInput(stream, null)
                }
                parseFeed(parser)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseFeed(parser: XmlPullParser): ParsedFeed {
        val dateFormats = DATE_PATTERNS.map { pattern ->
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }

        var feedTitle: String? = null
        var author: String? = null
        var description: String? = null
        var imageUrl: String? = null
        val episodes = mutableListOf<ParsedEpisode>()

        var inItem = false
        var itemTitle: String? = null
        var itemGuid: String? = null
        var itemAudioUrl: String? = null
        var itemDuration: Long = 0
        var itemPublishedAt: Long = 0
        var itemDescription: String? = null
        var itemChaptersUrl: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "item" -> {
                            inItem = true
                            itemTitle = null
                            itemGuid = null
                            itemAudioUrl = null
                            itemDuration = 0
                            itemPublishedAt = 0
                            itemDescription = null
                            itemChaptersUrl = null
                        }
                        "title" -> {
                            val text = readText(parser)
                            if (inItem) itemTitle = text else if (feedTitle == null) feedTitle = text
                        }
                        "itunes:author", "author" -> {
                            val text = readText(parser)
                            if (!inItem && author == null) author = text
                        }
                        "itunes:duration" -> {
                            if (inItem) itemDuration = parseDuration(readText(parser))
                        }
                        "guid" -> {
                            if (inItem) itemGuid = readText(parser)
                        }
                        "pubDate", "published" -> {
                            if (inItem) itemPublishedAt = parseDate(readText(parser), dateFormats)
                        }
                        "enclosure" -> {
                            if (inItem) {
                                val url = parser.getAttributeValue(null, "url")
                                if (!url.isNullOrBlank() && itemAudioUrl == null) itemAudioUrl = url.trim()
                            }
                        }
                        "podcast:chapters" -> {
                            if (inItem) {
                                val url = parser.getAttributeValue(null, "url")
                                if (!url.isNullOrBlank() && itemChaptersUrl == null) itemChaptersUrl = url.trim()
                            }
                        }
                        "itunes:image" -> {
                            val href = parser.getAttributeValue(null, "href")
                            if (!inItem && !href.isNullOrBlank() && imageUrl == null) imageUrl = href.trim()
                        }
                        "description", "summary" -> {
                            val text = readText(parser)
                            if (inItem) {
                                if (itemDescription == null) itemDescription = text
                            } else if (description == null) {
                                description = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item") {
                        inItem = false
                        val audio = itemAudioUrl
                        if (!audio.isNullOrBlank()) {
                            val title = itemTitle?.takeIf { it.isNotBlank() } ?: "Untitled episode"
                            episodes += ParsedEpisode(
                                guid = itemGuid?.takeIf { it.isNotBlank() } ?: "$audio#$title",
                                title = title,
                                audioUrl = audio,
                                durationSeconds = itemDuration,
                                publishedAt = itemPublishedAt,
                                description = cleanHtml(itemDescription),
                                chaptersUrl = itemChaptersUrl,
                            )
                        }
                    }
                }
            }
            event = parser.next()
        }
        return ParsedFeed(
            title = feedTitle?.trim().orEmpty(),
            author = author?.trim()?.takeIf { it.isNotEmpty() },
            description = cleanHtml(description),
            imageUrl = imageUrl,
            episodes = episodes,
        )
    }

    private fun readText(parser: XmlPullParser): String {
        val builder = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.TEXT -> builder.append(parser.text)
                XmlPullParser.END_DOCUMENT -> return builder.toString()
            }
        }
        return builder.toString()
    }

    private fun cleanHtml(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val noTags = if ('<' in value) {
            value
                .replace(HTML_BREAK_TAG_REGEX, "\n")
                .replace(HTML_BLOCK_END_TAG_REGEX, "\n\n")
                .replace(HTML_LIST_ITEM_START_TAG_REGEX, "\n• ")
                .replace(HTML_TAG_REGEX, "")
        } else {
            value
        }
        val decoded = if ('&' in noTags) {
            HTML_ENTITY_REGEX.replace(noTags) { match ->
                when (val token = match.groupValues[1]) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    else -> when {
                        token.startsWith("#x", ignoreCase = true) ->
                            token.substring(2).toIntOrNull(16)?.takeIf { Character.isValidCodePoint(it) }
                                ?.let { String(Character.toChars(it)) } ?: match.value
                        token.startsWith("#") ->
                            token.substring(1).toIntOrNull()?.takeIf { Character.isValidCodePoint(it) }
                                ?.let { String(Character.toChars(it)) } ?: match.value
                        else -> match.value
                    }
                }
            }
        } else {
            noTags
        }
        val paragraphs = decoded
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split(Regex("\\n\\s*\\n"))
            .map { block ->
                block.split('\n')
                    .joinToString("\n") { line ->
                        HTML_HORIZONTAL_SPACE_REGEX.replace(line, " ").trim()
                    }
                    .trim()
            }
            .filter { it.isNotEmpty() }
        val deduped = paragraphs.filterIndexed { index, paragraph ->
            index == 0 || paragraph != paragraphs[index - 1]
        }
        return deduped.joinToString("\n\n").trim().takeIf { it.isNotEmpty() }
    }

    private fun parseDuration(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0
        text.toLongOrNull()?.let { return it.coerceAtLeast(0) }
        val parts = text.split(':').mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }

    private fun parseDate(raw: String, formats: List<SimpleDateFormat>): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0
        for (format in formats) {
            try {
                return format.parse(text)?.time ?: continue
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return 0
    }
}
