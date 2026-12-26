package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.NetworkOptions
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EpisodeDownloaderTest {
    private fun withServer(
        handler: (path: String, rangeHeader: String?) -> Pair<Int, ByteArray?>,
        block: suspend (baseUrl: String) -> Unit,
    ) = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val response = handler(exchange.requestURI.path, exchange.requestHeaders.getFirst("Range"))
            val bytes = response.second ?: ByteArray(0)
            exchange.responseHeaders.add("Accept-Ranges", "bytes")
            if (response.first == 206) {
                exchange.responseHeaders.add("Content-Range", "bytes 3-5/6")
            }
            exchange.sendResponseHeaders(response.first, if (response.first == 416) -1 else bytes.size.toLong())
            if (response.first != 416 && bytes.isNotEmpty()) {
                exchange.responseBody.use { it.write(bytes) }
            }
            exchange.close()
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private fun tempDir(): File = Files.createTempDirectory("mion-dl-test").toFile()

    @Test
    fun downloadsFileReportsProgressAndPersistsFinalName() = withServer({ _, _ ->
        200 to "abcdef".toByteArray()
    }) { baseUrl ->
        val dir = tempDir()
        val progress = mutableListOf<Pair<Long, Long>>()
        val (path, size) = EpisodeDownloader.download(dir, 1L, "$baseUrl/audio") { d, t ->
            progress += d to t
        }
        assertEquals("ep_1.audio", File(path).name)
        assertEquals(6L, size)
        assertArrayEquals("abcdef".toByteArray(), File(path).readBytes())
        assertFalse(File(dir, "ep_1.part").exists())
        assertTrue(progress.isNotEmpty())
        assertEquals(6L to 6L, progress.last())
    }

    @Test
    fun resumesPartialDownloadWithRangeHeader() {
        var seenRange: String? = null
        withServer({ _, range ->
            seenRange = range
            if (range == "bytes=3-") 206 to "def".toByteArray() else 500 to null
        }) { baseUrl ->
            val dir = tempDir()
            File(dir, "ep_2.part").writeBytes("abc".toByteArray())
            val (path, size) = EpisodeDownloader.download(dir, 2L, "$baseUrl/audio")
            assertEquals("bytes=3-", seenRange)
            assertEquals(6L, size)
            assertArrayEquals("abcdef".toByteArray(), File(path).readBytes())
        }
    }

    @Test
    fun rangeNotSatisfiablePromotesExistingPartialFile() = withServer({ _, _ ->
        416 to null
    }) { baseUrl ->
        val dir = tempDir()
        File(dir, "ep_3.part").writeBytes("complete".toByteArray())
        val (path, size) = EpisodeDownloader.download(dir, 3L, "$baseUrl/audio")
        assertEquals("ep_3.audio", File(path).name)
        assertEquals(8L, size)
        assertFalse(File(dir, "ep_3.part").exists())
    }

    @Test
    fun sendsMionApiKeyAndNetworkOptionsOnlyForMatchingServer() = runBlocking {
        val headers = mutableListOf<Map<String, String>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            headers += exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
            val bytes = "audio".toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val dir = tempDir()
            val options = NetworkOptions(
                userAgent = "CustomAgent/1.0",
                customHeaders = mapOf("X-Custom" to "yes"),
            )
            EpisodeDownloader.download(
                downloadsDir = dir,
                episodeId = 31L,
                audioUrl = "$baseUrl/media/episodes/31",
                networkOptions = options,
                mionBaseUrl = baseUrl,
                mionApiKey = "secret-key",
            )
            val mionHeaders = headers.last()
            assertEquals("secret-key", mionHeaders["x-api-key"])
            assertEquals("yes", mionHeaders["x-custom"])
            assertEquals("CustomAgent/1.0", mionHeaders["user-agent"])

            EpisodeDownloader.download(
                downloadsDir = dir,
                episodeId = 32L,
                audioUrl = "$baseUrl/other.mp3",
                networkOptions = options,
                mionBaseUrl = "http://127.0.0.1:1",
                mionApiKey = "secret-key",
            )
            val otherHeaders = headers.last()
            assertNull(otherHeaders["x-api-key"])
            assertEquals("yes", otherHeaders["x-custom"])
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun httpErrorDeletesPartialFileAndThrows() = withServer({ _, _ ->
        404 to null
    }) { baseUrl ->
        val dir = tempDir()
        File(dir, "ep_4.part").writeBytes("stale".toByteArray())
        val error = runCatching {
            EpisodeDownloader.download(dir, 4L, "$baseUrl/audio")
        }.exceptionOrNull()
        assertTrue(error is MionException)
        assertEquals(MionErrorCode.HTTP_ERROR, (error as MionException).code)
        assertEquals(404, error.httpStatus)
        assertFalse(File(dir, "ep_4.part").exists())
    }
}

class MionIntentEffectsTest {
    @Test
    fun extractFirstUrlFindsUrlAndTrimsTrailingPunctuation() {
        assertEquals(
            "https://example.com/feed.xml",
            extractFirstUrl("Listen here: https://example.com/feed.xml。"),
        )
        assertEquals(
            "https://example.com/a?b=c",
            extractFirstUrl("https://example.com/a?b=c,"),
        )
        assertEquals(null, extractFirstUrl("no links here"))
    }

    @Test
    fun looksLikeFeedUrlMatchesKnownHintsCaseInsensitively() {
        assertTrue(looksLikeFeedUrl("https://example.com/show.XML"))
        assertTrue(looksLikeFeedUrl("https://example.com/rss/123"))
        assertTrue(looksLikeFeedUrl("https://youtu.be/abc"))
        assertFalse(looksLikeFeedUrl("https://example.com/article"))
    }
}
