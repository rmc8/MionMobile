package com.rmc8.mionmobile.shared

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class MionSseTest {
    @Test
    fun streamsSyncEventsFromSseWithAuthAndLastEventIdHeaders() = runBlocking {
        var apiKey: String? = null
        var lastEventId: String? = null
        var accept: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/sync/events") { exchange ->
            apiKey = exchange.requestHeaders.getFirst("X-API-Key")
            lastEventId = exchange.requestHeaders.getFirst("Last-Event-ID")
            accept = exchange.requestHeaders.getFirst("Accept")
            val body = """
                : keep-alive

                id: 7
                event: sync
                data: {"id":7,"kind":"progress"}

                id: 8
                event: sync
                data: {"id":8,"kind":"bookmarks"}

            """.trimIndent().toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val events = mutableListOf<MionSyncEvent>()
            val result = AndroidMionClient().streamSyncEvents(
                config = MionServerConfig(baseUrl, "sse-key"),
                lastEventId = 5L,
            ) { events += it }

            assertTrue(result.isSuccess)
            assertEquals(
                listOf(MionSyncEvent(7L, "progress"), MionSyncEvent(8L, "bookmarks")),
                events,
            )
            assertEquals("sse-key", apiKey)
            assertEquals("5", lastEventId)
            assertEquals("text/event-stream", accept)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun reportsHttpStatusWhenSseEndpointRejectsConnection() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/sync/events") { exchange ->
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val result = AndroidMionClient().streamSyncEvents(
                MionServerConfig(baseUrl, "bad-key"),
                lastEventId = 0L,
            ) {}
            val error = result.exceptionOrNull()
            assertTrue(error is MionException)
            assertEquals(MionErrorCode.HTTP_ERROR, (error as MionException).code)
            assertEquals(401, error.httpStatus)
        } finally {
            server.stop(0)
        }
    }
}
