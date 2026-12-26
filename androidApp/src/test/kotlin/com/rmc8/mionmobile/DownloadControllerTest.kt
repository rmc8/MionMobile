package com.rmc8.mionmobile

import android.Manifest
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DownloadControllerTest {
    private lateinit var app: Application
    private lateinit var repository: LibraryRepository
    private lateinit var settings: MionSettingsStore
    private lateinit var scope: CoroutineScope
    private lateinit var controller: DownloadController
    private lateinit var server: HttpServer
    private val messages = mutableListOf<String>()
    private val serverStatus = AtomicReference(200)
    private val serverBody = AtomicReference("podcast-audio".toByteArray())
    private val requestPaths = CopyOnWriteArrayList<String>()
    private val requestHeaders = CopyOnWriteArrayList<Map<String, String>>()

    private val unusedFetcher = object : RssFetcher {
        override suspend fun fetch(url: String): ParsedFeed = error("not used")
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.filesDir.mkdirs()
        val dbFile = File(app.filesDir, "download-test-${System.nanoTime()}.db")
        repository = LibraryRepository(createPlatformStore(dbFile.absolutePath), unusedFetcher)
        settings = MionSettingsStore(app)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        controller = DownloadController(app, repository, scope, settings) { messages += it }
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requestPaths += exchange.requestURI.path
            requestHeaders += exchange.requestHeaders.entries.associate {
                it.key.lowercase() to it.value.joinToString(",")
            }
            val status = serverStatus.get()
            val bytes = serverBody.get()
            exchange.sendResponseHeaders(status, if (status == 200) bytes.size.toLong() else -1)
            if (status == 200) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
        scope.cancel()
    }

    private fun episode(id: Long, title: String = "Episode $id") = Episode(
        id = id,
        podcastId = 1,
        guid = "guid-$id",
        title = title,
        audioUrl = "http://127.0.0.1:${server.address.port}/audio/$id",
        durationSeconds = 60,
        publishedAt = 1,
        description = null,
    )

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out waiting; downloads=${controller.downloads.value}, " +
                    "downloading=${controller.downloadingIds.value}, messages=$messages")
            }
            Thread.sleep(10)
        }
    }

    @Test
    fun toggleDownloadDownloadsStoresAndDeletes() {
        controller.toggleDownload(episode(1, "Ep One"))
        waitUntil { 1L in controller.downloads.value && 1L !in controller.downloadingIds.value }

        val record = controller.downloads.value.getValue(1L)
        assertEquals(13L, record.sizeBytes)
        assertTrue(File(record.localPath).exists())
        assertEquals(record.localPath, controller.localAudioPath(1L))
        assertEquals("podcast-audio", File(record.localPath).readText())
        assertTrue(messages.any { it.contains("Ep One") })

        controller.toggleDownload(episode(1, "Ep One"))
        waitUntil { 1L !in controller.downloads.value }
        assertFalse(File(record.localPath).exists())
        assertNull(controller.localAudioPath(1L))
        assertTrue(messages.isNotEmpty())
    }

    @Test
    fun autoDeletePlayedRemovesFileAndRecord() {
        settings.setAutoDeletePlayed(true)
        controller.toggleDownload(episode(2))
        waitUntil { 2L in controller.downloads.value && 2L !in controller.downloadingIds.value }
        val path = controller.downloads.value.getValue(2L).localPath
        assertNotNull(controller.localAudioPath(2L))

        controller.maybeAutoDeletePlayedDownload(2L)
        waitUntil { 2L !in controller.downloads.value }
        assertFalse(File(path).exists())
        assertNull(controller.localAudioPath(2L))
    }

    @Test
    fun failedDownloadReportsFailureAndDoesNotRecordDownload() {
        serverStatus.set(500)
        controller.toggleDownload(episode(3, "Broken Ep"))
        waitUntil { 3L !in controller.downloadingIds.value && messages.isNotEmpty() }

        assertFalse(controller.downloads.value.containsKey(3L))
        assertTrue(controller.pausedDownloadIds.value.isEmpty())
        val downloadsDir = File(app.filesDir, "downloads")
        assertFalse(File(downloadsDir, "ep_3.part").exists())
        assertFalse(File(downloadsDir, "ep_3.audio").exists())
    }

    @Test
    fun downloadsMionEpisodeThroughAuthenticatedMediaEndpoint() {
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        app.getSharedPreferences("mion_prefs", 0).edit()
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "mion-secret")
            .commit()
        val imported = runBlocking {
            repository.importLocalAudio("Local", "Track", "file:///tmp/local-audio.mp3", 60, 1L)
        }
        runBlocking {
            repository.setEpisodeRemoteId("local://audio", imported.guid, 55L)
        }

        controller.toggleDownload(imported)
        waitUntil { imported.id in controller.downloads.value && imported.id !in controller.downloadingIds.value }

        assertEquals("/media/episodes/55", requestPaths.last())
        assertEquals("mion-secret", requestHeaders.last()["x-api-key"])
        assertTrue(File(controller.downloads.value.getValue(imported.id).localPath).exists())
    }

    @Test
    fun clearAllDownloadsDeletesFilesRecordsAndResetsActiveSets() {
        controller.toggleDownload(episode(4))
        waitUntil { 4L in controller.downloads.value && 4L !in controller.downloadingIds.value }
        val path = controller.downloads.value.getValue(4L).localPath

        controller.clearAllDownloads()
        waitUntil { controller.downloads.value.isEmpty() }
        assertFalse(File(path).exists())
        assertTrue(controller.downloadingIds.value.isEmpty())
        assertTrue(controller.pausedDownloadIds.value.isEmpty())
        assertTrue(messages.any { it.contains("clear", ignoreCase = true) || it.contains("削除") || it.contains("クリア") })
    }
}
