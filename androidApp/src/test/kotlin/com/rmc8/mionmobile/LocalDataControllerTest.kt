package com.rmc8.mionmobile

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.OpmlCodec
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.RssFetcher
import com.rmc8.mionmobile.shared.createPlatformStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalDataControllerTest {
    private lateinit var app: Application
    private lateinit var repository: LibraryRepository
    private lateinit var scope: CoroutineScope
    private lateinit var podcasts: MutableStateFlow<List<Podcast>>
    private val messages = mutableListOf<String>()
    private val requests = CopyOnWriteArrayList<String>()
    private lateinit var server: HttpServer

    private val fetcher = object : RssFetcher {
        override suspend fun fetch(url: String): ParsedFeed {
            requests += url
            return ParsedFeed(
                title = "Fresh Feed",
                author = "Author",
                description = null,
                imageUrl = null,
                episodes = emptyList(),
            )
        }
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        File(app.filesDir, "mionmobile.db").delete()
        repository = LibraryRepository(
            createPlatformStore(File(app.filesDir, "local-data-test.db").absolutePath),
            fetcher,
        )
        podcasts = MutableStateFlow(emptyList())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests += exchange.requestURI.path
            val body = """
                <?xml version="1.0"?>
                <rss version="2.0"><channel>
                <title>Server Feed</title>
                <item><title>Ep</title><guid>g-1</guid>
                <enclosure url="http://127.0.0.1:${server.address.port}/audio.mp3" type="audio/mpeg"/>
                </item>
                </channel></rss>
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
        scope.cancel()
    }

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("Timed out; messages=$messages requests=$requests")
            Thread.sleep(10)
        }
    }

    private fun controller(
        onRestored: () -> Unit = {},
        onUpdated: () -> Unit = {},
    ) = LocalDataController(
        application = app,
        repository = repository,
        podcasts = podcasts,
        scope = scope,
        onLibraryRestored = onRestored,
        onLibraryUpdated = onUpdated,
        onMessage = { messages += it },
    )

    @Test
    fun exportOpmlTextSerializesCurrentPodcasts() {
        podcasts.value = listOf(
            Podcast(1, "Show A", null, "https://example.com/a.xml", null, null),
            Podcast(2, "Show B & More", null, "https://example.com/b.xml", null, null),
        )
        val xml = controller().exportOpmlText()
        assertTrue(xml.contains("xmlUrl=\"https://example.com/a.xml\""))
        assertTrue(xml.contains("Show B &amp; More"))
        assertEquals(
            listOf("https://example.com/a.xml", "https://example.com/b.xml"),
            OpmlCodec.parseFeedUrls(xml),
        )
    }

    @Test
    fun importOpmlSkipsExistingPodcastsAndAddsOnlyFreshFeeds() {
        val base = "http://127.0.0.1:${server.address.port}"
        val existing = Podcast(1, "Existing", null, "$base/existing.xml", null, null)
        val fresh = Podcast(2, "Fresh", null, "$base/fresh.xml", null, null)
        podcasts.value = listOf(existing)
        val xml = OpmlCodec.export(listOf(existing, fresh))
        var updated = 0
        val controller = controller(onUpdated = { updated++ })

        controller.importOpmlText(xml)
        waitUntil { updated == 1 }

        assertEquals(listOf("$base/fresh.xml"), requests.toList())
        assertEquals(listOf("Fresh Feed"), repository.podcasts.value.map { it.title })
        assertTrue(messages.single().contains("1"))
    }

    @Test
    fun copyDatabaseToAndSizeReportMissingAndExistingFiles() {
        val controller = controller()
        val missingOut = ByteArrayOutputStream()
        assertFalse(runBlocking { controller.copyDatabaseTo(missingOut) })
        assertEquals(0L, runBlocking { controller.databaseSizeBytes() })

        val bytes = "sqlite-test-bytes".toByteArray()
        File(app.filesDir, "mionmobile.db").writeBytes(bytes)
        val out = ByteArrayOutputStream()
        assertTrue(runBlocking { controller.copyDatabaseTo(out) })
        assertArrayEquals(bytes, out.toByteArray())
        assertEquals(bytes.size.toLong(), runBlocking { controller.databaseSizeBytes() })
    }

    @Test
    fun restoreValidBackupInvokesCallbackAndSuccessMessage() {
        val dbFile = File(app.filesDir, "mionmobile.db")
        val seedRepository = LibraryRepository(
            createPlatformStore(dbFile.absolutePath),
            fetcher,
        )
        runBlocking {
            seedRepository.importLocalAudio("Local", "Track", "file:///tmp/a.mp3", 10, 1000)
        }
        val backupBytes = dbFile.readBytes()

        var restored = 0
        val controller = controller(onRestored = { restored++ })
        controller.restoreSqliteBackup(backupBytes)
        waitUntil { restored == 1 }
        assertEquals(app.getString(R.string.msg_sqlite_restored), messages.last())
    }

    @Test
    fun importLocalAudioFallsBackToFileNameWhenMetadataIsUnavailable() {
        var updated = 0
        val controller = controller(onUpdated = { updated++ })
        controller.importLocalAudio(emptyList())
        assertEquals(0, updated)
        assertTrue(messages.isEmpty())

        controller.importLocalAudio(listOf(Uri.parse("file:///tmp/my-clip.mp3")))
        waitUntil { updated == 1 }

        val podcast = repository.podcasts.value.single()
        assertEquals(app.getString(R.string.local_audio_podcast), podcast.title)
        val episodes = runBlocking { repository.episodes(podcast.id) }
        val episode = episodes.single()
        assertEquals("my-clip.mp3", episode.title)
        assertEquals("file:///tmp/my-clip.mp3", episode.audioUrl)
        assertEquals(0L, episode.durationSeconds)
        assertEquals(app.getString(R.string.msg_local_audio_imported, 1), messages.last())
    }

    @Test
    fun notifyHelpersEmitLocalizedMessages() {
        val controller = controller()
        controller.notifySqliteExported(true)
        controller.notifySqliteExported(false)
        controller.notifySqliteRestoreFailed()
        controller.notifyOpmlExported()
        controller.notifyOpmlImportFailed()
        assertEquals(
            listOf(
                app.getString(R.string.msg_sqlite_exported),
                app.getString(R.string.msg_sqlite_export_failed),
                app.getString(R.string.msg_sqlite_restore_failed),
                app.getString(R.string.msg_opml_exported),
                app.getString(R.string.msg_opml_import_failed),
            ),
            messages,
        )
    }
}
