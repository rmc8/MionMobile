package com.rmc8.mionmobile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.RssFetcher
import com.rmc8.mionmobile.shared.createPlatformStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncManagersTest {
    private lateinit var app: Application
    private lateinit var repository: LibraryRepository
    private lateinit var scope: CoroutineScope
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val routes = mutableMapOf<String, Pair<Int, ByteArray>>()
    private val requests = CopyOnWriteArrayList<String>()
    private val observedRequests = CopyOnWriteArrayList<Triple<String, String, String>>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        val dbPath = File(app.filesDir, "sync-managers-${System.nanoTime()}.db").absolutePath
        repository = LibraryRepository(
            createPlatformStore(dbPath),
            object : RssFetcher {
                override suspend fun fetch(url: String): ParsedFeed = error("unused")
            },
        )
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery?.let { "?$it" }.orEmpty()
            requests += path + query
            observedRequests += Triple(
                exchange.requestMethod,
                path + query,
                exchange.requestBody.bufferedReader().use { it.readText() },
            )
            val (status, bytes) = routes[path] ?: (404 to ByteArray(0))
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
        scope.cancel()
    }

    private fun route(path: String, status: Int = 200, body: String) {
        routes[path] = status to body.toByteArray()
    }

    private fun waitUntil(timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out; requests=$requests")
            }
            Thread.sleep(10)
        }
    }

    private fun mionManager(onChanged: () -> Unit = {}) = MionSyncManager(
        context = app,
        scope = scope,
        repository = repository,
        podcasts = repository.podcasts,
        onLibraryChanged = onChanged,
    )

    private fun gpodderManager(onChanged: () -> Unit = {}) = GpodderSyncManager(
        context = app,
        scope = scope,
        repository = repository,
        onLibraryChanged = onChanged,
    )

    @Test
    fun mionQrPayloadTestsConnectionAndPersistsCredentials() {
        route("/api/v1/version", body = """{"mion":"9.9.9","laravel":"0.1.0"}""")
        route(
            "/api/v1/media/capabilities",
            body = """{"proxy_enabled":true,"transcode_enabled":true,"transcode_cache_enabled":false,"qualities":["original","high"],"default_quality":"original"}""",
        )
        val manager = mionManager()
        manager.applyQrPayload("not-a-valid-payload")
        assertEquals(app.getString(R.string.msg_qr_invalid), manager.connectionStatus.value)
        assertTrue(requests.isEmpty())

        manager.applyQrPayload("mion://pair?url=$baseUrl&api_key=qr-key")
        waitUntil { !manager.testing.value && manager.connectionStatus.value != null }
        assertTrue(manager.connectionStatus.value!!.contains("9.9.9"))
        assertEquals(baseUrl, manager.serverUrl.value)
        assertEquals("qr-key", manager.apiKey.value)
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        assertEquals(baseUrl, prefs.getString("mion-server-url", null))
        assertEquals("qr-key", prefs.getString("mion-api-key", null))
        assertTrue(requests.any { it.startsWith("/api/v1/version") })
        val caps = manager.capabilities.value!!
        assertEquals("9.9.9", caps.serverVersion)
        assertTrue(caps.syncEventsSupported)
        assertTrue(caps.media!!.proxyEnabled)
        assertTrue(caps.media!!.transcodeEnabled)
        assertEquals(listOf("original", "high"), caps.media!!.qualities)
    }

    @Test
    fun mionCapabilitiesAreDetectedAndPersistedAcrossManagerInstances() {
        route("/api/v1/version", body = """{"mion":"0.1.15","laravel":"0.1.15"}""")
        route(
            "/api/v1/media/capabilities",
            body = """{"proxy_enabled":true,"transcode_enabled":true,"transcode_cache_enabled":true,"qualities":["original","smooth","standard","high"],"default_quality":"high"}""",
        )
        val manager = mionManager()
        manager.saveAndTestServer(baseUrl, "key")
        waitUntil { !manager.testing.value && manager.connectionStatus.value != null }
        val caps = manager.capabilities.value!!
        assertEquals("0.1.15", caps.serverVersion)
        assertTrue(caps.syncEventsSupported)
        assertEquals("high", caps.media!!.defaultQuality)
        assertTrue(caps.media!!.transcodeCacheEnabled)

        val reloaded = mionManager()
        assertEquals(caps, reloaded.capabilities.value)
    }

    @Test
    fun mionSseEventTriggersDebouncedSyncAndStoresLastEventId() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putBoolean(MionBackgroundSync.PREF_WIFI_ONLY, false)
            .commit()
        route("/api/v1/sync/events", body = "id: 11\nevent: sync\ndata: {\"id\":11,\"kind\":\"progress\"}\n\n")
        route("/api/v1/podcasts", body = "[]")
        route("/api/v1/progress", body = """{"server_time_ms":0,"items":[]}""")
        route("/api/v1/listening-events", body = """{"server_time_ms":0,"items":[],"has_more":false,"next_after_id":0}""")
        route("/api/v1/bookmarks", body = "[]")
        route("/api/v1/queue", body = """{"items":[]}""")
        route("/api/v1/playlists", body = "[]")
        val manager = mionManager()
        manager.saveCredentials(baseUrl, "key")

        manager.startEventStream()
        waitUntil { requests.any { it.startsWith("/api/v1/sync/events") } }
        waitUntil { requests.contains("/api/v1/podcasts") && manager.connectionStatus.value != null }
        manager.stopEventStream()

        assertEquals(11L, prefs.getLong("mion-last-sync-event-id", 0L))
        val sseIndex = requests.indexOfFirst { it.startsWith("/api/v1/sync/events") }
        val syncIndex = requests.indexOf("/api/v1/podcasts")
        assertTrue(sseIndex >= 0 && syncIndex > sseIndex)
    }

    @Test
    fun mionRestoreBackupUploadsRawBytesAndReportsAdminErrors() {
        route("/api/v1/system/backup/restore", body = """{"restored":true}""")
        val manager = mionManager()
        var result: Result<Unit>? = null
        manager.restoreBackup("SQLite format 3".toByteArray()) { result = it }
        assertTrue(result!!.isFailure)
        assertEquals(
            MionErrorCode.INVALID_FEED_URL,
            (result!!.exceptionOrNull() as MionException).code,
        )

        manager.saveCredentials(baseUrl, "admin-key")
        result = null
        manager.restoreBackup("SQLite format 3".toByteArray()) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isSuccess)
        val request = observedRequests.last { it.first == "POST" && it.second == "/api/v1/system/backup/restore" }
        assertEquals("SQLite format 3", request.third)

        routes["/api/v1/system/backup/restore"] = 403 to """{"error":"forbidden"}""".toByteArray()
        result = null
        manager.restoreBackup("backup".toByteArray()) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isFailure)
        val error = result!!.exceptionOrNull() as MionException
        assertEquals(MionErrorCode.HTTP_ERROR, error.code)
        assertEquals(403, error.httpStatus)
    }

    @Test
    fun mionRestoreBackupStreamsUriContent() {
        route("/api/v1/system/backup/restore", body = """{"restored":true}""")
        val manager = mionManager()
        manager.saveCredentials(baseUrl, "admin-key")
        val file = File(app.cacheDir, "restore-${System.nanoTime()}.sqlite").apply {
            writeBytes("SQLite format 3-stream".toByteArray())
        }
        var result: Result<Unit>? = null
        manager.restoreBackup(android.net.Uri.fromFile(file)) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isSuccess)
        val request = observedRequests.last { it.first == "POST" && it.second == "/api/v1/system/backup/restore" }
        assertEquals("SQLite format 3-stream", request.third)

        val emptyFile = File(app.cacheDir, "empty-${System.nanoTime()}.sqlite").apply { writeBytes(ByteArray(0)) }
        result = null
        manager.restoreBackup(android.net.Uri.fromFile(emptyFile)) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isFailure)
    }

    @Test
    fun mionSseAuthFailureStopsReconnectLoop() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putBoolean(MionBackgroundSync.PREF_WIFI_ONLY, false)
            .commit()
        route("/api/v1/sync/events", status = 401, body = """{"error":"unauthorized"}""")
        val manager = mionManager()
        manager.saveCredentials(baseUrl, "bad-key")

        manager.startEventStream()
        waitUntil { !manager.isEventStreamActive && manager.connectionStatus.value != null }
        assertEquals(1, requests.count { it.startsWith("/api/v1/sync/events") })
        assertTrue(manager.connectionStatus.value!!.contains("401"))
    }

    @Test
    fun mionDownloadBackupRejectsInvalidConfigAndReturnsServerBytes() {
        val manager = mionManager()
        var result: Result<ByteArray>? = null
        manager.downloadBackup { result = it }
        assertTrue(result!!.isFailure)
        assertEquals(
            MionErrorCode.INVALID_FEED_URL,
            (result!!.exceptionOrNull() as MionException).code,
        )

        routes["/api/v1/system/backup"] = 200 to "backup-bytes".toByteArray()
        manager.saveCredentials(baseUrl, "key")
        result = null
        manager.downloadBackup { result = it }
        waitUntil { result != null }
        assertArrayEquals("backup-bytes".toByteArray(), result!!.getOrThrow())
    }

    @Test
    fun mionSyncSubscriptionsRunsAgainstEmptyServerAndRecordsStatus() {
        route("/api/v1/podcasts", body = "[]")
        route("/api/v1/progress", body = """{"server_time_ms":0,"items":[]}""")
        route("/api/v1/listening-events", body = """{"server_time_ms":0,"items":[],"has_more":false,"next_after_id":0}""")
        route("/api/v1/bookmarks", body = "[]")
        route("/api/v1/queue", body = """{"items":[]}""")
        route("/api/v1/playlists", body = "[]")

        var changed = 0
        val manager = mionManager { changed++ }
        manager.syncSubscriptions("  $baseUrl  ", "  key  ")
        waitUntil { !manager.syncing.value && manager.connectionStatus.value != null }
        assertEquals(baseUrl, manager.serverUrl.value)
        assertEquals("key", manager.apiKey.value)
        assertEquals(1, changed)
        assertNotNull(manager.connectionStatus.value)
        assertTrue(requests.contains("/api/v1/podcasts"))
        assertTrue(requests.any { it.startsWith("/api/v1/progress") })
        assertTrue(requests.any { it.startsWith("/api/v1/queue") })
        assertTrue(requests.contains("/api/v1/playlists"))
    }

    @Test
    fun gpodderSyncInvalidConfigPersistsTrimmedCredentialsAndReportsInvalid() {
        val manager = gpodderManager()
        manager.sync("  ", "  user  ", "  secret  ", "   ")
        assertEquals("", manager.serverUrl.value)
        assertEquals("user", manager.username.value)
        assertEquals("secret", manager.secret.value)
        assertEquals("mionmobile", manager.deviceId.value)
        assertEquals(app.getString(R.string.settings_gpodder_invalid), manager.status.value)
        assertFalse(manager.syncing.value)
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        assertEquals("user", prefs.getString("gpodder-username", null))
        assertEquals("secret", prefs.getString("gpodder-secret", null))
        assertEquals("mionmobile", prefs.getString("gpodder-device-id", null))
    }

    @Test
    fun gpodderDevicesLoadAndSaveThroughServerApi() {
        route(
            "/api/2/devices/user",
            body = """[{"id":"phone","caption":"Pixel","type":"mobile","subscriptions":4,"last_sync_at":1700000000}]""",
        )
        route(
            "/api/2/devices/user/phone",
            body = """{"id":"phone","caption":"My Pixel","type":"mobile","subscriptions":4}""",
        )
        val manager = gpodderManager()

        manager.loadDevices(baseUrl, " user ", " secret ")
        waitUntil { !manager.devicesLoading.value && manager.devicesStatus.value != null }
        assertEquals(1, manager.devices.value.size)
        assertEquals("phone", manager.devices.value.single().id)
        assertEquals("Pixel", manager.devices.value.single().caption)
        assertEquals(4, manager.devices.value.single().subscriptions)
        assertEquals(1_700_000_000L, manager.devices.value.single().lastSyncAtSeconds)
        assertEquals(app.getString(R.string.settings_gpodder_devices_loaded, 1), manager.devicesStatus.value)
        assertTrue(observedRequests.any { it.first == "GET" && it.second == "/api/2/devices/user" })

        manager.saveDevice(baseUrl, "user", "secret", " phone ", "  My Pixel  ")
        waitUntil { !manager.devicesLoading.value && manager.devices.value.single().caption == "My Pixel" }
        assertEquals(app.getString(R.string.settings_gpodder_device_saved), manager.devicesStatus.value)
        val saved = observedRequests.last { it.first == "POST" && it.second == "/api/2/devices/user/phone" }
        assertTrue(saved.third.contains("\"caption\":\"My Pixel\""))
        assertTrue(saved.third.contains("\"type\":\"mobile\""))
    }

    @Test
    fun gpodderSyncSuccessStoresTimestampAndEmitsSyncedStatus() {
        route("/api/2/subscriptions/user/mionmobile", body = """{"add":[],"remove":[],"timestamp":123}""")
        route("/api/2/episodes/user", body = """{"actions":[],"timestamp":123}""")

        var changed = 0
        val manager = gpodderManager { changed++ }
        manager.sync("  $baseUrl  ", "  user  ", "  secret  ", "  ")
        waitUntil { !manager.syncing.value && manager.status.value != null }
        assertEquals(baseUrl, manager.serverUrl.value)
        assertEquals("user", manager.username.value)
        assertEquals("secret", manager.secret.value)
        assertEquals("mionmobile", manager.deviceId.value)
        assertEquals(1, changed)
        assertEquals(app.getString(R.string.settings_gpodder_synced, 0, 0, 0, 0), manager.status.value)
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        assertTrue(prefs.getLong("gpodder-last-sync-ms", 0L) > 0L)
        assertTrue(requests.any { it.startsWith("/api/2/subscriptions/user/mionmobile") && it.contains("since=0") })
        assertTrue(requests.any { it.startsWith("/api/2/episodes/user") && it.contains("since=0") })
    }
}
