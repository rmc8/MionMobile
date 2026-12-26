package com.rmc8.mionmobile.shared

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class MionMediaRequestsTest {
    @Test
    fun buildsMediaUrlFromNormalizedBaseAndRejectsInvalidInputs() {
        assertEquals(
            "https://mion.example.com/media/episodes/42",
            buildMionMediaUrl("  https://mion.example.com/  ", 42L),
        )
        assertEquals(
            "http://192.168.1.5:8080/media/episodes/7",
            buildMionMediaUrl("http://192.168.1.5:8080/", 7L),
        )
        assertNull(buildMionMediaUrl("ftp://mion.example.com", 42L))
        assertNull(buildMionMediaUrl("https://mion.example.com", 0L))
        assertNull(buildMionMediaUrl("https://mion.example.com", -1L))
    }

    @Test
    fun originCheckMatchesSchemeHostAndEffectivePort() {
        assertTrue(isSameServerOrigin("https://mion.example.com/media/episodes/1", "https://mion.example.com"))
        assertTrue(isSameServerOrigin("https://MION.example.com:443/media/episodes/1", "https://mion.example.com"))
        assertTrue(isSameServerOrigin("http://127.0.0.1:8080/media/episodes/1", "http://127.0.0.1:8080/"))

        assertFalse(isSameServerOrigin("http://mion.example.com/media/episodes/1", "https://mion.example.com"))
        assertFalse(isSameServerOrigin("https://mion.example.com:8443/media/episodes/1", "https://mion.example.com"))
        assertFalse(isSameServerOrigin("https://other.example.com/media/episodes/1", "https://mion.example.com"))
        assertFalse(isSameServerOrigin("not a url", "https://mion.example.com"))
        assertFalse(isSameServerOrigin("https://mion.example.com/media/episodes/1", "not a base"))
    }

    @Test
    fun mionMediaHeadersOnlyAttachApiKeyToMatchingOrigin() {
        assertEquals(
            mapOf("X-API-Key" to "secret"),
            mionMediaRequestHeaders("https://mion.example.com/media/episodes/1", "https://mion.example.com", " secret "),
        )
        assertEquals(
            emptyMap<String, String>(),
            mionMediaRequestHeaders("https://cdn.example.com/audio.mp3", "https://mion.example.com", "secret"),
        )
        assertEquals(
            emptyMap<String, String>(),
            mionMediaRequestHeaders("https://mion.example.com/media/episodes/1", "https://mion.example.com", "  "),
        )
    }

    @Test
    fun openMediaHttpConnectionAppliesNetworkOptionsAndMionApiKey() {
        var seenHeaders: Map<String, String> = emptyMap()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            seenHeaders = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") }
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { }
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val options = NetworkOptions(
                userAgent = "CustomAgent/2.0",
                customHeaders = mapOf("X-Custom" to "value"),
            )
            val connection = openMediaHttpConnection(
                url = "$baseUrl/media/episodes/5",
                options = options,
                mionBaseUrl = baseUrl,
                mionApiKey = "key-123",
                method = "GET",
            )
            assertEquals(200, connection.responseCode)
            connection.disconnect()
            assertEquals("key-123", seenHeaders["x-api-key"])
            assertEquals("value", seenHeaders["x-custom"])
            assertEquals("CustomAgent/2.0", seenHeaders["user-agent"])
        } finally {
            server.stop(0)
        }
    }
}
