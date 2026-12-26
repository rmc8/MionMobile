package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.AndroidRssFetcher
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidRssFetcherTest {
    private suspend fun <T> withServer(
        routes: Map<String, Pair<Int, String>>,
        block: suspend (baseUrl: String) -> T,
    ): T {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        routes.forEach { (path, response) ->
            server.createContext(path) { exchange ->
                val (status, body) = response
                val bytes = body.toByteArray()
                exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
                exchange.close()
            }
        }
        server.start()
        return try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private val rss = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"
             xmlns:podcast="https://podcastindex.org/namespace/1.0">
          <channel>
            <title>Test Show</title>
            <itunes:author>Host Name</itunes:author>
            <description>Show &amp; notes</description>
            <itunes:image href="https://example.com/cover.jpg"/>
            <item>
              <title>Episode 1</title>
              <guid>g1</guid>
              <enclosure url="https://example.com/1.mp3" type="audio/mpeg"/>
              <itunes:duration>1:02:03</itunes:duration>
              <pubDate>Wed, 02 Jan 2019 03:04:05 +0000</pubDate>
              <description>&lt;p&gt;Episode &amp;amp; notes&lt;/p&gt;</description>
              <podcast:chapters url="https://example.com/chapters.json" type="application/json+chapters"/>
            </item>
            <item>
              <title>Episode without audio</title>
              <guid>g2</guid>
            </item>
          </channel>
        </rss>
    """.trimIndent()

    @Test
    fun parsesFeedMetadataEpisodeFieldsAndChaptersUrl() = runBlocking {
        withServer(mapOf("/feed.xml" to (200 to rss))) { baseUrl ->
            val feed = AndroidRssFetcher().fetch("$baseUrl/feed.xml")

            assertEquals("Test Show", feed.title)
            assertEquals("Host Name", feed.author)
            assertEquals("Show & notes", feed.description)
            assertEquals("https://example.com/cover.jpg", feed.imageUrl)
            assertEquals(1, feed.episodes.size)

            val episode = feed.episodes.single()
            assertEquals("g1", episode.guid)
            assertEquals("Episode 1", episode.title)
            assertEquals("https://example.com/1.mp3", episode.audioUrl)
            assertEquals(3723L, episode.durationSeconds)
            assertEquals(1546398245000L, episode.publishedAt)
            assertEquals("Episode & notes", episode.description)
            assertEquals("https://example.com/chapters.json", episode.chaptersUrl)
        }
    }

    @Test
    fun cleansHtmlBlocksWithoutJoiningWordsAndDropsDuplicateParagraphs() = runBlocking {
        val htmlFeed = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>HTML Show</title>
                <item>
                  <title>Episode</title>
                  <enclosure url="https://example.com/1.mp3" type="audio/mpeg"/>
                  <description>&lt;p&gt;First sentence.&lt;/p&gt;&lt;p&gt;Second &amp;amp; third.&lt;/p&gt;&lt;p&gt;Second &amp;amp; third.&lt;/p&gt;&lt;p&gt;Fourth&lt;br/&gt;line&lt;/p&gt;</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()
        withServer(mapOf("/feed.xml" to (200 to htmlFeed))) { baseUrl ->
            val feed = AndroidRssFetcher().fetch("$baseUrl/feed.xml")
            assertEquals(
                "First sentence.\n\nSecond & third.\n\nFourth\nline",
                feed.episodes.single().description,
            )
        }
    }

    @Test
    fun chapterUrlIsNullWhenFeedDoesNotIncludeChapters() = runBlocking {
        val noChapters = rss.replace(
            """<podcast:chapters url="https://example.com/chapters.json" type="application/json+chapters"/>""",
            "",
        )
        withServer(mapOf("/feed.xml" to (200 to noChapters))) { baseUrl ->
            val feed = AndroidRssFetcher().fetch("$baseUrl/feed.xml")
            assertEquals(null, feed.episodes.single().chaptersUrl)
        }
    }

    @Test
    fun nonSuccessHttpStatusThrowsHttpError() = runBlocking {
        withServer(mapOf("/feed.xml" to (500 to "error"))) { baseUrl ->
            val error = runCatching { AndroidRssFetcher().fetch("$baseUrl/feed.xml") }.exceptionOrNull()
            assertTrue(error is MionException)
            error as MionException
            assertEquals(MionErrorCode.HTTP_ERROR, error.code)
            assertEquals(500, error.httpStatus)
        }
    }
}
