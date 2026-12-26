package com.rmc8.mionmobile.shared

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MionApiTransportTest {
    private fun startServer(handler: (String, String, String?, Map<String, String>) -> Pair<Int, String>): Pair<HttpServer, String> {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val requestBody = exchange.requestBody.bufferedReader().use { it.readText() }
            val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
            val (status, body) = handler(
                exchange.requestMethod,
                exchange.requestURI.toString(),
                requestBody.ifBlank { null },
                headers,
            )
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) }
            exchange.close()
        }
        server.start()
        return server to "http://127.0.0.1:${server.address.port}"
    }

    private fun config(baseUrl: String, apiKey: String = "") = MionServerConfig(
        baseUrl = baseUrl,
        apiKey = apiKey,
        network = NetworkOptions(userAgent = "TestAgent/1.0"),
    )

    @Test
    fun getSendsApiKeyAndParsesBody() = runBlocking {
        var seenKey: String? = null
        var seenAccept: String? = null
        val (server, baseUrl) = startServer { method, path, _, headers ->
            seenKey = headers["x-api-key"]
            seenAccept = headers["accept"]
            assertEquals("GET", method)
            assertEquals("/api/v1/version", path)
            200 to """{"version":"1.2.3"}"""
        }
        try {
            val result = MionApiTransport(config(baseUrl, "secret")).get("/api/v1/version") { body ->
                JSONObject(body).optString("version")
            }
            assertEquals("1.2.3", result.getOrThrow())
            assertEquals("secret", seenKey)
            assertEquals("application/json", seenAccept)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun postWritesJsonBodyAndParsesResponse() = runBlocking {
        var seenMethod: String? = null
        var seenContentType: String? = null
        var seenBody: String? = null
        val (server, baseUrl) = startServer { method, path, body, headers ->
            seenMethod = method
            seenContentType = headers["content-type"]
            seenBody = body
            assertEquals("/api/v1/podcasts", path)
            201 to """{"id":42}"""
        }
        try {
            val result = MionApiTransport(config(baseUrl)).post(
                "/api/v1/podcasts",
                """{"rss_url":"https://example.com/feed.xml"}""",
            ) { body -> JSONObject(body).optLong("id") }
            assertEquals(42L, result.getOrThrow())
            assertEquals("POST", seenMethod)
            assertEquals("application/json", seenContentType)
            assertTrue(seenBody.orEmpty().contains("example.com/feed.xml"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun requestHandlesBlankResponseByPassingEmptyObject() = runBlocking {
        val (server, baseUrl) = startServer { _, _, _, _ -> 204 to "" }
        try {
            val result = MionApiTransport(config(baseUrl)).request<String>("DELETE", "/api/v1/item/1", null) { body ->
                body
            }
            assertEquals("{}", result.getOrThrow())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun nonSuccessStatusFailsWithHttpErrorCodeAndStatus() = runBlocking {
        val (server, baseUrl) = startServer { _, _, _, _ -> 503 to "unavailable" }
        try {
            val error = MionApiTransport(config(baseUrl)).get("/api/v1/version") { it }.exceptionOrNull()
            assertTrue(error is MionException)
            error as MionException
            assertEquals(MionErrorCode.HTTP_ERROR, error.code)
            assertEquals(503, error.httpStatus)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun invalidConfigFailsWithoutCallingServer() = runBlocking {
            val error = MionApiTransport(config("ftp://example.com")).get("/api/v1/version") { it }.exceptionOrNull()
            assertTrue(error is MionException)
            assertEquals(MionErrorCode.INVALID_FEED_URL, (error as MionException).code)
    }

    @Test
    fun parseFailureIsWrappedAsParseError() = runBlocking {
        val (server, baseUrl) = startServer { _, _, _, _ -> 200 to "not-json" }
        try {
            val error = MionApiTransport(config(baseUrl)).get("/api/v1/version") {
                throw IllegalArgumentException("bad payload")
            }.exceptionOrNull()
            assertTrue(error is MionException)
            assertEquals(MionErrorCode.PARSE_ERROR, (error as MionException).code)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun progressBodyContainsClientTimestampAndUpdates() {
        val body = JSONObject(
            progressBody(
                listOf(
                    MionProgressUpdate(
                        episodeId = 7L,
                        positionSeconds = 12L,
                        atMs = 1_700_000_000_123L,
                        listenedSeconds = 56L,
                        durationSeconds = 78L,
                        finished = true,
                        updateId = "update-7",
                    ),
                ),
            ),
        )
        assertEquals("mionmobile", body.optString("client"))
        assertTrue(body.optLong("sent_at") > 0L)
        val update = body.getJSONArray("updates").getJSONObject(0)
        assertEquals(7L, update.optLong("episode_id"))
        assertEquals(12L, update.optLong("position"))
        assertEquals(1_700_000_000_123L, update.optLong("at"))
        assertEquals(56L, update.optLong("listened"))
        assertTrue(update.optBoolean("finished"))
        assertEquals("update-7", update.optString("update_id"))
    }

    @Test
    fun listeningEventsBodyContainsEvents() {
        val body = JSONObject(
            listeningEventsBody(
                listOf(
                    MionListeningEventUpload(
                        clientEventId = "evt-1",
                        episodeId = 5L,
                        deltaSeconds = 10L,
                        atMs = 1234L,
                        speedSavedSeconds = 2L,
                        skipSavedSeconds = 3L,
                        startPositionSeconds = 1L,
                        endPositionSeconds = 11L,
                    ),
                ),
            ),
        )
        assertEquals("mobile", body.optString("client"))
        val event = body.getJSONArray("events").getJSONObject(0)
        assertEquals("evt-1", event.optString("client_event_id"))
        assertEquals(5L, event.optLong("episode_id"))
        assertEquals(10L, event.optLong("delta_seconds"))
    }

    @Test
    fun bookmarksBodyWritesNullNoteWhenBlank() {
        val body = JSONObject(
            bookmarksBody(
                listOf(
                    MionBookmarkImport(episodeGuid = "g1", positionSeconds = 30L, note = " "),
                    MionBookmarkImport(episodeGuid = "g2", positionSeconds = 40L, note = "keep"),
                ),
            ),
        )
        val items = body.getJSONArray("bookmarks")
        assertTrue(items.getJSONObject(0).isNull("note"))
        assertEquals("keep", items.getJSONObject(1).getString("note"))
    }

    @Test
    fun exchangePairingCodeSendsNoApiKeyAndParsesPlaintextKey() = runBlocking {
        var seenKey: String? = null
        var seenBody: String? = null
        val (server, baseUrl) = startServer { method, path, body, headers ->
            seenKey = headers["x-api-key"]
            seenBody = body
            assertEquals("POST", method)
            assertEquals("/api/v1/pairing/exchange", path)
            200 to """{"plaintext_key":"mobile-key","role":"user"}"""
        }
        try {
            val result = AndroidMionClient().exchangePairingCode(
                config(baseUrl),
                "mion_pair_abc",
            )
            assertEquals("mobile-key", result.getOrThrow())
            assertTrue(seenKey.isNullOrEmpty())
            val json = JSONObject(seenBody.orEmpty())
            assertEquals("mion_pair_abc", json.optString("code"))
            assertEquals("MionMobile", json.optString("device_name"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun mutatingQueuePlaylistBookmarkAndSubscriptionRoutesSendExpectedRequests() = runBlocking {
        val seen = mutableListOf<Triple<String, String, String?>>()
        val (server, baseUrl) = startServer { method, path, body, headers ->
            assertEquals("api-key", headers["x-api-key"])
            seen += Triple(method, path, body)
            when (method) {
                "DELETE" -> 204 to ""
                "POST" -> 201 to """{"id":5}"""
                else -> 200 to "{}"
            }
        }
        try {
            val client = AndroidMionClient()
            val config = config(baseUrl, "api-key")
            client.removeQueueItem(config, 42L).getOrThrow()
            client.reorderQueue(config, listOf(3L, 1L)).getOrThrow()
            client.deletePlaylist(config, 7L).getOrThrow()
            client.addPlaylistItem(config, 7L, 99L).getOrThrow()
            client.removePlaylistItem(config, 7L, 99L).getOrThrow()
            client.reorderPlaylist(config, 7L, listOf(99L, 100L)).getOrThrow()
            client.deleteBookmark(config, 11L, 22L).getOrThrow()
            client.unsubscribePodcast(config, 33L).getOrThrow()

            assertEquals(
                listOf(
                    "DELETE /api/v1/queue/42",
                    "PUT /api/v1/queue/reorder",
                    "DELETE /api/v1/playlists/7",
                    "POST /api/v1/playlists/7/items",
                    "DELETE /api/v1/playlists/7/items/99",
                    "PUT /api/v1/playlists/7/reorder",
                    "DELETE /api/v1/episodes/11/bookmarks/22",
                    "DELETE /api/v1/subscriptions/33",
                ),
                seen.map { "${it.first} ${it.second}" },
            )
            assertEquals("[3,1]", JSONObject(seen[1].third.orEmpty()).getJSONArray("episode_ids").toString())
            assertEquals(99L, JSONObject(seen[3].third.orEmpty()).optLong("episode_id"))
            assertEquals("[99,100]", JSONObject(seen[5].third.orEmpty()).getJSONArray("episode_ids").toString())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun fetchAuthMeParsesAdminRole() = runBlocking {
        val (server, baseUrl) = startServer { method, path, _, _ ->
            assertEquals("GET", method)
            assertEquals("/api/v1/auth/me", path)
            200 to """{"role":"admin","user":{"id":1}}"""
        }
        try {
            val result = AndroidMionClient().fetchAuthMe(config(baseUrl, "admin-key"))
            assertEquals(MionAuthMe("admin"), result.getOrThrow())
        } finally {
            server.stop(0)
        }
    }
}
