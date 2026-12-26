package com.rmc8.mionmobile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.RssFetcher
import com.rmc8.mionmobile.shared.createPlatformStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MionInsightsControllerTest {
    private lateinit var app: Application
    private lateinit var repository: LibraryRepository
    private lateinit var scope: CoroutineScope
    private lateinit var controller: MionInsightsController
    private lateinit var episode: Episode
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val routes = mutableMapOf<String, Pair<Int, String>>()
    private val requests = mutableListOf<Pair<String, String>>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        val dbPath = File(app.filesDir, "insights-test-${System.nanoTime()}.db").absolutePath
        repository = LibraryRepository(
            createPlatformStore(dbPath),
            object : RssFetcher {
                override suspend fun fetch(url: String): ParsedFeed = error("unused")
            },
        )
        episode = runBlocking {
            repository.importLocalAudio("Local", "Track", "file:///tmp/insights-a.mp3", 120, 1000)
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val sync = MionSyncManager(
            context = app,
            scope = scope,
            repository = repository,
            podcasts = repository.podcasts,
            onLibraryChanged = {},
        )
        controller = MionInsightsController(app, repository, scope, sync)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery.orEmpty()
            requests += path to query
            exchange.requestBody.readBytes()
            val (status, body) = routes[path] ?: (404 to "")
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
        savedSync = sync
    }

    private lateinit var savedSync: MionSyncManager

    @After
    fun tearDown() {
        server.stop(0)
        scope.cancel()
    }

    private fun withCredentials() {
        savedSync.saveCredentials(baseUrl, "test-key")
    }

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out; requests=$requests errors=${controller.transcriptError.value}/${controller.semanticError.value}/${controller.mionStatsError.value}")
            }
            Thread.sleep(10)
        }
    }

    @Test
    fun loadTranscriptRequiresConfigThenRemoteId() {
        controller.loadTranscript(episode.id)
        waitUntil { !controller.transcriptLoading.value }
        assertEquals(app.getString(R.string.transcript_mion_required), controller.transcriptError.value)
        assertTrue(requests.isEmpty())

        withCredentials()
        controller.loadTranscript(episode.id)
        waitUntil { !controller.transcriptLoading.value }
        assertEquals(app.getString(R.string.transcript_empty), controller.transcriptError.value)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun loadTranscriptSuccessAndFailureUpdateState() {
        withCredentials()
        runBlocking { repository.setEpisodeRemoteId("local://audio", episode.guid, 77L) }
        routes["/api/v1/episodes/77/transcript"] = 200 to """
            {"transcript":{"content":"Hello world","language":"en",
            "segments":[{"start_time":1.5,"text":"Hello"},{"start_time":2.0,"text":""}]}}
        """.trimIndent()
        controller.loadTranscript(episode.id)
        waitUntil { controller.transcript.value != null }
        val transcript = controller.transcript.value!!
        assertEquals("Hello world", transcript.content)
        assertEquals("en", transcript.language)
        assertEquals(1, transcript.segments.size)
        assertEquals("Hello", transcript.segments.single().text)
        assertEquals(1.5, transcript.segments.single().startTimeSeconds, 0.0001)
        assertNull(controller.transcriptError.value)
        assertFalse(controller.transcriptLoading.value)

        routes["/api/v1/episodes/77/transcript"] = 500 to "error"
        controller.loadTranscript(episode.id)
        waitUntil { controller.transcriptError.value != null && !controller.transcriptLoading.value }
        assertNull(controller.transcript.value)
    }

    @Test
    fun semanticSearchIgnoresBlankQueryAndHandlesSuccessAndFailure() {
        controller.runSemanticSearch("   ")
        assertTrue(requests.isEmpty())
        assertFalse(controller.semanticLoading.value)

        withCredentials()
        routes["/api/v1/semantic/search"] = 200 to """
            {"results":[{"episode_id":77,"episode_title":"Ep","podcast_title":"Pod",
            "snippet":"match","start_time":2.5,"image_url":""}]}
        """.trimIndent()
        controller.runSemanticSearch("  radio news  ")
        waitUntil { !controller.semanticLoading.value && controller.semanticResults.value.isNotEmpty() }
        val result = controller.semanticResults.value.single()
        assertEquals(77L, result.episodeId)
        assertEquals("Ep", result.episodeTitle)
        assertEquals("Pod", result.podcastTitle)
        assertEquals("match", result.snippet)
        assertEquals(2.5, result.startTimeSeconds, 0.0001)
        assertNull(result.imageUrl)
        assertEquals("/api/v1/semantic/search", requests.single().first)
        assertTrue(requests.single().second.contains("q=radio%20news"))

        routes["/api/v1/semantic/search"] = 500 to "boom"
        controller.runSemanticSearch("fail")
        waitUntil { controller.semanticError.value != null && !controller.semanticLoading.value }
        assertTrue(controller.semanticResults.value.isEmpty())
    }

    @Test
    fun askLibraryPopulatesAnswerAndCitations() {
        controller.askLibrary("   ")
        assertTrue(requests.isEmpty())
        assertFalse(controller.semanticLoading.value)

        withCredentials()
        routes["/api/v1/semantic/ask"] = 200 to """
            {"answer":"Answer","citations":[{"episode_id":77,"episode_title":"Ep",
            "podcast_title":"Pod","snippet":"s","start_time":1.0,"image_url":""}]}
        """.trimIndent()
        controller.askLibrary("  what happened?  ")
        waitUntil { !controller.semanticLoading.value && controller.semanticAnswer.value != null }
        assertEquals("Answer", controller.semanticAnswer.value!!.answer)
        assertEquals(1, controller.semanticAnswer.value!!.citations.size)
        assertTrue(controller.semanticResults.value.isEmpty())
        assertNull(controller.semanticError.value)
        assertEquals("/api/v1/semantic/ask", requests.single().first)
    }

    @Test
    fun refreshMionStatsHandlesMissingConfigAndSuccess() {
        controller.refreshMionStats()
        assertNull(controller.mionStats.value)
        assertNull(controller.mionStatsError.value)
        assertFalse(controller.mionStatsLoading.value)
        assertTrue(requests.isEmpty())

        withCredentials()
        routes["/api/v1/stats/overview"] = 200 to """
            {"total_seconds":3600,"session_count":10,"avg_session_seconds":360,
            "speed_saved_seconds":120,"skip_saved_seconds":60,
            "top_podcasts":[{"title":"Show A","seconds":1800}]}
        """.trimIndent()
        controller.refreshMionStats()
        waitUntil { !controller.mionStatsLoading.value && controller.mionStats.value != null }
        val stats = controller.mionStats.value!!
        assertEquals(3600L, stats.totalSeconds)
        assertEquals(10L, stats.sessionCount)
        assertEquals(360L, stats.avgSessionSeconds)
        assertEquals(120L, stats.speedSavedSeconds)
        assertEquals(60L, stats.skipSavedSeconds)
        assertEquals(1, stats.topPodcasts.size)
        assertEquals("Show A", stats.topPodcasts.single().title)
        assertEquals(1800L, stats.topPodcasts.single().seconds)
        assertNull(controller.mionStatsError.value)
        assertEquals("/api/v1/stats/overview", requests.single().first)
    }

    @Test
    fun resolveLocalEpisodeIdMapsRemoteIds() = runBlocking {
        assertNull(controller.resolveLocalEpisodeId(77L))
        repository.setEpisodeRemoteId("local://audio", episode.guid, 77L)
        assertEquals(episode.id, controller.resolveLocalEpisodeId(77L))
        assertNull(controller.resolveLocalEpisodeId(88L))
    }
}
