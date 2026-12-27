package com.rmc8.mionmobile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.ParsedEpisode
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
import org.junit.Assert.assertArrayEquals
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
                override suspend fun fetch(url: String): ParsedFeed = ParsedFeed(
                    title = "Show",
                    author = null,
                    description = null,
                    imageUrl = null,
                    episodes = listOf(
                        ParsedEpisode(
                            guid = "g-1",
                            title = "Episode 1",
                            audioUrl = "https://example.com/1.mp3",
                            durationSeconds = 60L,
                            publishedAt = 1L,
                            description = null,
                        ),
                    ),
                )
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
            val (status, bytes) = routes["${exchange.requestMethod} $path"] ?: routes[path] ?: (404 to ByteArray(0))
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
        route("/api/v1/auth/me", body = """{"role":"admin"}""")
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
        assertTrue(caps.isAdmin)
        assertEquals("high", caps.media!!.defaultQuality)
        assertTrue(caps.media!!.transcodeCacheEnabled)

        val reloaded = mionManager()
        assertEquals(caps, reloaded.capabilities.value)
    }

    @Test
    fun mionQrPairingCodeExchangesKeyAndExpiredCodeDoesNotFallbackToLegacyKey() {
        route("/api/v1/pairing/exchange", body = """{"plaintext_key":"mobile-key","role":"user"}""")
        route("/api/v1/version", body = """{"mion":"0.1.16","laravel":"0.1.16"}""")
        route("/api/v1/auth/me", body = """{"role":"user"}""")
        val manager = mionManager()

        manager.applyQrPayload("mion://pair?url=$baseUrl&api_key=legacy-key&code=mion_pair_123")
        waitUntil {
            !manager.testing.value &&
                manager.connectionStatus.value?.contains("0.1.16") == true
        }
        assertEquals("mobile-key", manager.apiKey.value)
        assertEquals(false, manager.capabilities.value?.isAdmin)
        val exchangeRequest = observedRequests.last { it.second == "/api/v1/pairing/exchange" }
        assertTrue(exchangeRequest.third.contains("mion_pair_123"))
        assertTrue(exchangeRequest.third.contains("MionMobile"))

        routes["/api/v1/pairing/exchange"] = 401 to """{"error":"PAIRING_CODE_INVALID"}""".toByteArray()
        manager.applyQrPayload("mion://pair?url=$baseUrl&api_key=legacy-key&code=mion_pair_expired")
        waitUntil { manager.connectionStatus.value == app.getString(R.string.msg_qr_pairing_expired) }
        assertEquals("mobile-key", manager.apiKey.value)
        assertEquals("mobile-key", app.getSharedPreferences("mion_prefs", 0).getString("mion-api-key", null))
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

    private fun authorizeAdmin(manager: MionSyncManager) {
        route("/api/v1/version", body = """{"mion":"0.1.16","laravel":"0.1.16"}""")
        route("/api/v1/auth/me", body = """{"role":"admin"}""")
        manager.saveAndTestServer(baseUrl, "admin-key")
        waitUntil { !manager.testing.value && manager.capabilities.value?.isAdmin == true }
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

        authorizeAdmin(manager)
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
    fun mionBackupRequiresAdminRole() {
        route("/api/v1/version", body = """{"mion":"0.1.16","laravel":"0.1.16"}""")
        route("/api/v1/auth/me", body = """{"role":"user"}""")
        val manager = mionManager()
        manager.saveAndTestServer(baseUrl, "mobile-key")
        waitUntil { !manager.testing.value && manager.capabilities.value != null }
        assertEquals(false, manager.capabilities.value?.isAdmin)

        var downloadResult: Result<ByteArray>? = null
        manager.downloadBackup { downloadResult = it }
        waitUntil { downloadResult != null }
        val downloadError = downloadResult!!.exceptionOrNull() as MionException
        assertEquals(MionErrorCode.HTTP_ERROR, downloadError.code)
        assertEquals(403, downloadError.httpStatus)
        assertFalse(requests.contains("/api/v1/system/backup"))

        var restoreResult: Result<Unit>? = null
        manager.restoreBackup("backup".toByteArray()) { restoreResult = it }
        waitUntil { restoreResult != null }
        val restoreError = restoreResult!!.exceptionOrNull() as MionException
        assertEquals(MionErrorCode.HTTP_ERROR, restoreError.code)
        assertEquals(403, restoreError.httpStatus)
        assertFalse(requests.contains("/api/v1/system/backup/restore"))
    }

    @Test
    fun mionRestoreBackupStreamsUriContent() {
        route("/api/v1/system/backup/restore", body = """{"restored":true}""")
        val manager = mionManager()
        authorizeAdmin(manager)
        val restoredPlaylist = runBlocking {
            val playlist = repository.createPlaylist("Trip")
            repository.setPlaylistRemoteId(playlist.id, 700L)
            playlist
        }
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putLong("mion-library-last-sync-ms", 111L)
            .putStringSet("mion-subscriptions-baseline", setOf("https://old.example/feed.xml"))
            .putStringSet("mion-playlists-remote-ids", setOf("700"))
            .commit()
        val file = File(app.cacheDir, "restore-${System.nanoTime()}.sqlite").apply {
            writeBytes("SQLite format 3-stream".toByteArray())
        }
        var result: Result<Unit>? = null
        manager.restoreBackup(android.net.Uri.fromFile(file)) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isSuccess)
        val request = observedRequests.last { it.first == "POST" && it.second == "/api/v1/system/backup/restore" }
        assertEquals("SQLite format 3-stream", request.third)
        assertEquals(0L, prefs.getLong("mion-library-last-sync-ms", 0L))
        assertTrue(prefs.getStringSet("mion-subscriptions-baseline", emptySet()).orEmpty().isEmpty())
        assertTrue(prefs.getStringSet("mion-playlists-remote-ids", emptySet()).orEmpty().isEmpty())
        assertNull(runBlocking { repository.playlists().single { it.id == restoredPlaylist.id }.remoteId })

        val emptyFile = File(app.cacheDir, "empty-${System.nanoTime()}.sqlite").apply { writeBytes(ByteArray(0)) }
        result = null
        manager.restoreBackup(android.net.Uri.fromFile(emptyFile)) { result = it }
        waitUntil { result != null && !manager.restoringBackup.value }
        assertTrue(result!!.isFailure)
    }

    @Test
    fun mionSseNotFoundDisablesSyncEventsCapability() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putBoolean(MionBackgroundSync.PREF_WIFI_ONLY, false)
            .commit()
        route("/api/v1/sync/events", status = 404, body = """{"error":"not found"}""")
        val manager = mionManager()
        manager.saveCredentials(baseUrl, "key")

        manager.startEventStream()
        waitUntil { manager.capabilities.value?.syncEventsSupported == false && !manager.isEventStreamActive }
        assertEquals(false, manager.capabilities.value?.syncEventsSupported)
        assertEquals(1, requests.count { it.startsWith("/api/v1/sync/events") })
    }

    @Test
    fun mionSseReconnectsAfterStreamClosesAndStopsCleanly() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putBoolean(MionBackgroundSync.PREF_ENABLED, true)
            .putBoolean(MionBackgroundSync.PREF_WIFI_ONLY, false)
            .commit()
        route("/api/v1/sync/events", body = "id: 21\nevent: sync\ndata: {\"id\":21,\"kind\":\"progress\"}\n\n")
        route("/api/v1/podcasts", body = "[]")
        route("/api/v1/progress", body = """{"server_time_ms":0,"items":[]}""")
        route("/api/v1/listening-events", body = """{"server_time_ms":0,"items":[],"has_more":false,"next_after_id":0}""")
        route("/api/v1/bookmarks", body = "[]")
        route("/api/v1/queue", body = """{"items":[]}""")
        route("/api/v1/playlists", body = "[]")
        val manager = mionManager()
        manager.saveCredentials(baseUrl, "key")

        manager.startEventStream()
        waitUntil(timeoutMs = 8_000) {
            requests.count { it.startsWith("/api/v1/sync/events") } >= 2
        }
        manager.stopEventStream()
        val requestsAfterStop = requests.count { it.startsWith("/api/v1/sync/events") }
        assertFalse(manager.isEventStreamActive)

        Thread.sleep(2_300)
        assertEquals(requestsAfterStop, requests.count { it.startsWith("/api/v1/sync/events") })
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
        authorizeAdmin(manager)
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
        assertEquals(123L, prefs.getLong("gpodder-subscription-cursor", 0L))
        assertEquals(123L, prefs.getLong("gpodder-action-cursor", 0L))
        assertTrue(requests.any { it.startsWith("/api/2/subscriptions/user/mionmobile") && it.contains("since=0") })
        assertTrue(requests.any { it.startsWith("/api/2/episodes/user") && it.contains("since=0") })

        val secondManager = gpodderManager()
        secondManager.sync("$baseUrl", "user", "secret", "mionmobile")
        waitUntil {
            !secondManager.syncing.value &&
                secondManager.status.value != null &&
                requests.count {
                    it.startsWith("/api/2/subscriptions/user/mionmobile") && it.contains("since=123")
                } >= 1
        }
        assertTrue(requests.any { it.startsWith("/api/2/episodes/user") && it.contains("since=123") })
    }

    @Test
    fun gpodderCredentialChangeClearsSyncStateButDeviceIdChangeDoesNot() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putString("gpodder-server-url", baseUrl)
            .putString("gpodder-username", "olduser")
            .putString("gpodder-secret", "oldsecret")
            .putString("gpodder-device-id", "mionmobile")
            .putLong("gpodder-subscription-cursor", 999L)
            .putLong("gpodder-action-cursor", 999L)
            .putLong("gpodder-last-sync-ms", 888L)
            .putString("gpodder-known-subscriptions", "https://old.example/feed.xml")
            .putStringSet("gpodder-favorites-baseline", setOf("old-favorite"))
            .putStringSet("gpodder-pending-subscription-adds", setOf("https://pending.example/feed.xml"))
            .commit()
        route("/api/2/subscriptions/olduser/mionmobile", status = 500, body = "boom")
        val manager = gpodderManager()

        manager.sync(baseUrl, "olduser", "oldsecret", "newdevice")
        waitUntil { !manager.syncing.value && manager.status.value != null }
        assertEquals(999L, prefs.getLong("gpodder-subscription-cursor", 0L))
        assertEquals(999L, prefs.getLong("gpodder-action-cursor", 0L))
        assertEquals(setOf("https://pending.example/feed.xml"), prefs.getStringSet("gpodder-pending-subscription-adds", emptySet()))
        assertEquals(888L, prefs.getLong("gpodder-last-sync-ms", 0L))
        assertEquals("https://old.example/feed.xml", prefs.getString("gpodder-known-subscriptions", null))
        assertEquals(setOf("old-favorite"), prefs.getStringSet("gpodder-favorites-baseline", emptySet()))
        assertEquals("newdevice", prefs.getString("gpodder-device-id", null))

        manager.sync("", "newuser", "newsecret", "newdevice")
        assertEquals(0L, prefs.getLong("gpodder-subscription-cursor", 0L))
        assertEquals(0L, prefs.getLong("gpodder-action-cursor", 0L))
        assertEquals(0L, prefs.getLong("gpodder-last-sync-ms", 0L))
        assertTrue(prefs.getStringSet("gpodder-pending-subscription-adds", emptySet()).orEmpty().isEmpty())
        assertNull(prefs.getString("gpodder-known-subscriptions", null))
        assertTrue(prefs.getStringSet("gpodder-favorites-baseline", emptySet()).orEmpty().isEmpty())
    }

    @Test
    fun gpodderReloginDoesNotUnfavoriteLocalEpisodeAndUsesClearedCursor() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        val feedUrl = "https://example.com/feed.xml"
        val episode = runBlocking {
            val podcast = repository.addPodcast(feedUrl).getOrThrow()
            val ep = repository.episodes(podcast.id).single()
            repository.setEpisodeFavorited(ep.id, true)
            ep
        }
        prefs.edit()
            .putString("gpodder-server-url", "https://old.example")
            .putString("gpodder-username", "olduser")
            .putString("gpodder-secret", "oldsecret")
            .putString("gpodder-device-id", "mionmobile")
            .putLong("gpodder-subscription-cursor", 999L)
            .putLong("gpodder-action-cursor", 999L)
            .putLong("gpodder-last-sync-ms", 888L)
            .putString("gpodder-known-subscriptions", "https://old.example/old.xml")
            .putStringSet(
                "gpodder-favorites-baseline",
                setOf("$feedUrl\n${episode.audioUrl}"),
            )
            .commit()
        routes["GET /api/2/subscriptions/newuser/newdevice"] = 200 to
            """{"add":[],"remove":[],"timestamp":500}""".toByteArray()
        routes["POST /api/2/subscriptions/newuser/newdevice"] = 200 to
            """{"timestamp":500}""".toByteArray()
        routes["GET /api/2/episodes/newuser"] = 200 to
            """{"actions":[],"timestamp":500}""".toByteArray()
        routes["GET /api/2/favorites/newuser"] = 200 to "[]".toByteArray()
        routes["POST /api/2/favorites/newuser"] = 204 to ByteArray(0)
        val manager = gpodderManager()

        manager.sync(baseUrl, "newuser", "newsecret", "newdevice")
        waitUntil { !manager.syncing.value && manager.status.value != null }

        val favorites = runBlocking { repository.favoriteEpisodes().map { it.episode.id } }
        assertTrue(favorites.contains(episode.id))
        assertTrue(requests.any { it.startsWith("/api/2/subscriptions/newuser/newdevice") && it.contains("since=0") })
        assertTrue(observedRequests.any { it.first == "GET" && it.second.startsWith("/api/2/episodes/newuser") && it.second.contains("since=0") })
        assertEquals(1, observedRequests.count { it.first == "POST" && it.second == "/api/2/favorites/newuser" })
        assertEquals(500L, prefs.getLong("gpodder-subscription-cursor", 0L))
        assertEquals(500L, prefs.getLong("gpodder-action-cursor", 0L))
    }

    @Test
    fun mionCredentialChangeClearsBaselinesAndPlaylistRemoteIdsButResaveDoesNot() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putString("mion-server-url", "https://old.example")
            .putString("mion-api-key", "old-key")
            .commit()
        val playlist = runBlocking {
            val podcast = repository.addPodcast("https://example.com/feed.xml").getOrThrow()
            val episode = repository.episodes(podcast.id).single()
            val created = repository.createPlaylist("Trip")
            repository.addToPlaylist(created.id, episode.id)
            repository.setPlaylistRemoteId(created.id, 700L)
            created
        }
        prefs.edit()
            .putLong("mion-library-last-sync-ms", 111L)
            .putLong("mion-listening-cursor", 222L)
            .putString("mion-queue-remote-ids", "1,2")
            .putStringSet("mion-subscriptions-baseline", setOf("https://old.example/feed.xml"))
            .putStringSet("mion-bookmarks-baseline", setOf("101:30"))
            .putStringSet("mion-playlists-remote-ids", setOf("700"))
            .commit()
        val manager = mionManager()

        manager.saveCredentials("https://old.example", "old-key")
        assertEquals(111L, prefs.getLong("mion-library-last-sync-ms", 0L))
        assertEquals(222L, prefs.getLong("mion-listening-cursor", 0L))
        assertEquals("1,2", prefs.getString("mion-queue-remote-ids", null))
        assertEquals(setOf("https://old.example/feed.xml"), prefs.getStringSet("mion-subscriptions-baseline", emptySet()))
        assertEquals(setOf("101:30"), prefs.getStringSet("mion-bookmarks-baseline", emptySet()))
        assertEquals(setOf("700"), prefs.getStringSet("mion-playlists-remote-ids", emptySet()))
        assertEquals(700L, runBlocking { repository.playlists().single { it.id == playlist.id }.remoteId })

        manager.saveCredentials(baseUrl, "new-key")
        waitUntil { runBlocking { repository.playlists().single { it.id == playlist.id }.remoteId == null } }
        assertEquals(0L, prefs.getLong("mion-library-last-sync-ms", 0L))
        assertEquals(0L, prefs.getLong("mion-listening-cursor", 0L))
        assertNull(prefs.getString("mion-queue-remote-ids", null))
        assertTrue(prefs.getStringSet("mion-subscriptions-baseline", emptySet()).orEmpty().isEmpty())
        assertTrue(prefs.getStringSet("mion-bookmarks-baseline", emptySet()).orEmpty().isEmpty())
        assertTrue(prefs.getStringSet("mion-playlists-remote-ids", emptySet()).orEmpty().isEmpty())
    }

    @Test
    fun mionServerSwitchKeepsLocalPlaylistAndRecreatesItOnNewServer() {
        val prefs = app.getSharedPreferences("mion_prefs", 0)
        prefs.edit()
            .putString("mion-server-url", "https://old.example")
            .putString("mion-api-key", "old-key")
            .commit()
        val playlist = runBlocking {
            val podcast = repository.addPodcast("https://example.com/feed.xml").getOrThrow()
            val episode = repository.episodes(podcast.id).single()
            val created = repository.createPlaylist("Trip")
            repository.addToPlaylist(created.id, episode.id)
            repository.setPlaylistRemoteId(created.id, 700L)
            created
        }
        prefs.edit()
            .putStringSet("mion-subscriptions-baseline", setOf("https://example.com/feed.xml"))
            .putStringSet("mion-playlists-remote-ids", setOf("700"))
            .commit()
        route("GET /api/v1/podcasts", body = "[]")
        route("POST /api/v1/podcasts", status = 201, body = """{"id":900,"rss_url":"https://example.com/feed.xml","title":"Show"}""")
        route("GET /api/v1/episodes", body = "[]")
        route("GET /api/v1/progress", body = """{"server_time_ms":0,"items":[]}""")
        route("GET /api/v1/listening-events", body = """{"server_time_ms":0,"items":[],"has_more":false,"next_after_id":0}""")
        route("GET /api/v1/bookmarks", body = "[]")
        route("GET /api/v1/queue", body = """{"items":[]}""")
        route("GET /api/v1/playlists", body = "[]")
        route("POST /api/v1/playlists", status = 201, body = """{"id":950}""")
        route("GET /api/v1/playlists/950", body = """{"items":[]}""")
        val manager = mionManager()

        manager.saveCredentials(baseUrl, "new-key")
        waitUntil { runBlocking { repository.playlists().single { it.id == playlist.id }.remoteId == null } }
        manager.syncSubscriptions(baseUrl, "new-key")
        waitUntil { !manager.syncing.value && manager.connectionStatus.value != null }

        val local = runBlocking { repository.playlists().single { it.id == playlist.id } }
        assertEquals("Trip", local.name)
        assertEquals(950L, local.remoteId)
        assertTrue(observedRequests.any { it.first == "POST" && it.second == "/api/v1/playlists" && it.third.contains("Trip") })
        assertFalse(observedRequests.any { it.first == "DELETE" && it.second.startsWith("/api/v1/playlists/") })
        assertEquals(setOf("950"), prefs.getStringSet("mion-playlists-remote-ids", emptySet()))
    }
}
