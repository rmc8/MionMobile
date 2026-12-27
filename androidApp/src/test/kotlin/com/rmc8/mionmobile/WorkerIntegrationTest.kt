package com.rmc8.mionmobile

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.rmc8.mionmobile.shared.AndroidLibraryStore
import com.rmc8.mionmobile.shared.ParsedEpisode
import com.rmc8.mionmobile.shared.ParsedFeed
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkerIntegrationTest {
    private lateinit var context: Context
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val routes = mutableMapOf<String, Pair<Int, String>>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSystemService(NotificationManager::class.java).cancelAll()
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.filesDir.mkdirs()
        File(context.filesDir, "mionmobile.db").delete()
        File(context.filesDir, "mionmobile.db-wal").delete()
        File(context.filesDir, "mionmobile.db-shm").delete()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val response = routes[path] ?: (404 to "")
            val bytes = response.second.toByteArray()
            exchange.sendResponseHeaders(response.first, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun mionServer() {
        routes["/api/v1/podcasts"] = 200 to "[]"
        routes["/api/v1/progress"] = 200 to """{"server_time_ms":0,"items":[]}"""
        routes["/api/v1/listening-events"] = 200 to """{"server_time_ms":0,"items":[],"has_more":false,"next_after_id":0}"""
        routes["/api/v1/bookmarks"] = 200 to "[]"
        routes["/api/v1/queue"] = 200 to """{"items":[]}"""
        routes["/api/v1/playlists"] = 200 to "[]"
    }

    @Test
    fun mionSyncWorkerSuccessRecordsStatus() = runBlocking {
        mionServer()
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "test-key")
            .commit()

        val result = TestListenableWorkerBuilder<MionSyncWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val status = BackgroundStatus.read(
            context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE),
            BackgroundStatus.TASK_MION,
        )
        assertEquals(true, status.success)
        assertTrue(status.timestampMs > 0L)
    }

    @Test
    fun mionSyncWorkerFailureReturnsRetryAndRecordsFailure() = runBlocking {
        mionServer()
        routes["/api/v1/podcasts"] = 500 to "boom"
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "test-key")
            .commit()

        val result = TestListenableWorkerBuilder<MionSyncWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        val status = BackgroundStatus.read(
            context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE),
            BackgroundStatus.TASK_MION,
        )
        assertEquals(false, status.success)
        assertTrue(status.timestampMs > 0L)
    }

    @Test
    fun mionSyncWorkerPermanentErrorReturnsFailureAndNotifies() = runBlocking {
        mionServer()
        routes["/api/v1/podcasts"] = 401 to "unauthorized"
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "test-key")
            .commit()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val result = TestListenableWorkerBuilder<MionSyncWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.failure(), result)
        val status = BackgroundStatus.read(
            context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE),
            BackgroundStatus.TASK_MION,
        )
        assertEquals(false, status.success)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        assertTrue(
            BackgroundFailureNotifier.NOTIFICATION_MION in
                Shadows.shadowOf(notificationManager).activeNotifications.map { it.id },
        )
    }

    @Test
    fun mionSyncWorkerRetryableFailureDoesNotNotify() = runBlocking {
        mionServer()
        routes["/api/v1/podcasts"] = 500 to "boom"
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "test-key")
            .commit()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val result = TestListenableWorkerBuilder<MionSyncWorker>(context)
            .setRunAttemptCount(3)
            .build()
            .doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        assertTrue(
            BackgroundFailureNotifier.NOTIFICATION_MION !in
                Shadows.shadowOf(notificationManager).activeNotifications.map { it.id },
        )
    }

    @Test
    fun mionSyncWorkerSuccessClearsStaleFailureNotification() = runBlocking {
        mionServer()
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putString("mion-server-url", baseUrl)
            .putString("mion-api-key", "test-key")
            .commit()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        BackgroundFailureNotifier.notifyMionFailure(context)
        assertTrue(
            BackgroundFailureNotifier.NOTIFICATION_MION in
                Shadows.shadowOf(notificationManager).activeNotifications.map { it.id },
        )

        val result = TestListenableWorkerBuilder<MionSyncWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(
            BackgroundFailureNotifier.NOTIFICATION_MION !in
                Shadows.shadowOf(notificationManager).activeNotifications.map { it.id },
        )
    }

    @Test
    fun gpodderSyncWorkerPersistsServerCursor() = runBlocking {
        routes["/api/2/subscriptions/user/mionmobile"] = 200 to """{"add":[],"remove":[],"timestamp":321}"""
        routes["/api/2/episodes/user"] = 200 to """{"actions":[],"timestamp":321}"""
        routes["/api/2/favorites/user"] = 200 to "[]"
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("mion-gpodder-background-sync", true)
            .putString("gpodder-server-url", baseUrl)
            .putString("gpodder-username", "user")
            .putString("gpodder-secret", "secret")
            .putString("gpodder-device-id", "mionmobile")
            .commit()

        val result = TestListenableWorkerBuilder<GpodderSyncWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        assertEquals(321L, prefs.getLong("gpodder-subscription-cursor", 0L))
        assertEquals(321L, prefs.getLong("gpodder-action-cursor", 0L))
    }

    @Test
    fun newEpisodeWorkerRefreshesFeedRecordsStatusAndDetectsNewEpisode() = runBlocking {
        val now = System.currentTimeMillis()
        val feedUrl = "$baseUrl/feed.xml"
        routes["/feed.xml"] = 200 to """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>Test Show</title>
                <item>
                  <title>Brand New Episode</title>
                  <guid>g-new</guid>
                  <enclosure url="https://example.com/new.mp3" type="audio/mpeg"/>
                  <itunes:duration>60</itunes:duration>
                  <pubDate>Mon, 01 Jan 2024 00:00:00 +0000</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val dbPath = File(context.filesDir, "mionmobile.db").absolutePath
        val preexisting = AndroidLibraryStore(dbPath).upsertPodcast(
            feedUrl,
            ParsedFeed(
                title = "Test Show",
                author = null,
                description = null,
                imageUrl = null,
                episodes = listOf(
                    ParsedEpisode(
                        guid = "g-old",
                        title = "Old Episode",
                        audioUrl = "https://example.com/old.mp3",
                        durationSeconds = 60L,
                        publishedAt = 1L,
                        description = null,
                    ),
                ),
            ),
        )
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("mion-new-episode-notify", true)
            .putLong("mion-new-episode-last-check", 0L)
            .commit()

        val result = TestListenableWorkerBuilder<NewEpisodeWorker>(context).build().doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val status = BackgroundStatus.read(
            context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE),
            BackgroundStatus.TASK_NEW_EPISODES,
        )
        assertEquals(true, status.success)
        val episodes = AndroidLibraryStore(dbPath).listEpisodes(preexisting.id)
        assertEquals(setOf("g-old", "g-new"), episodes.map { it.guid }.toSet())
        val lastCheck = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
            .getLong("mion-new-episode-last-check", 0L)
        assertTrue(lastCheck > 0L)
    }
}
