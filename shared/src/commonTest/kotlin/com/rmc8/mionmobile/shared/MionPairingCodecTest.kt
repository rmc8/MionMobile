package com.rmc8.mionmobile.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MionPairingCodecTest {
    @Test
    fun parsesCustomSchemeUri() {
        val config = MionPairingCodec.parse(
            "mion://pair?url=https%3A%2F%2Fmion.example.com%2F&api_key=abc123",
        )
        assertEquals(MionServerConfig("https://mion.example.com", "abc123"), config)
    }

    @Test
    fun parsesJsonPayload() {
        val config = MionPairingCodec.parse(
            """{"url":"https://mion.example.com/","api_key":"secret-key"}""",
        )
        assertEquals(MionServerConfig("https://mion.example.com", "secret-key"), config)
    }

    @Test
    fun parsesPlainUrl() {
        val config = MionPairingCodec.parse("https://mion.example.com/")
        assertEquals(MionServerConfig("https://mion.example.com", ""), config)
    }

    @Test
    fun rejectsInvalidPayload() {
        assertNull(MionPairingCodec.parse("hello world"))
        assertNull(MionPairingCodec.parse("mion://pair?url=ftp://example.com"))
    }
}
