package com.rmc8.mionmobile.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ChaptersTest {
    @Test
    fun parsesAndSortsChaptersWithMillisecondTimestamps() {
        val json = """
            {
              "version": "1.2.0",
              "chapters": [
                { "startTime": 65.5, "title": "Second", "img": "https://example.com/2.jpg" },
                { "startTime": 0, "title": "Intro" },
                { "startTime": 120, "title": "  Third  " }
              ]
            }
        """.trimIndent()

        val chapters = parseEpisodeChapters(json)

        assertEquals(listOf("Intro", "Second", "Third"), chapters.map { it.title })
        assertEquals(listOf(0L, 65_500L, 120_000L), chapters.map { it.startTimeMs })
        assertEquals("https://example.com/2.jpg", chapters[1].imageUrl)
    }

    @Test
    fun skipsInvalidEntriesAndFallsBackToGeneratedTitle() {
        val json = """
            {
              "chapters": [
                { "startTime": -1, "title": "Negative" },
                null,
                { "title": "No start" },
                { "startTime": 10 }
              ]
            }
        """.trimIndent()

        val chapters = parseEpisodeChapters(json)

        // JSONObject.optString for missing title returns ""; fallback is applied.
        assertEquals(1, chapters.size)
        assertEquals(10_000L, chapters.single().startTimeMs)
        assertTrue(chapters.single().title.startsWith("Chapter "))
    }

    @Test
    fun emptyOrMissingChaptersReturnsEmptyList() {
        assertTrue(parseEpisodeChapters("{}").isEmpty())
        assertTrue(parseEpisodeChapters("""{"chapters":[]}""").isEmpty())
    }

    @Test
    fun malformedJsonThrows() {
        assertFailsWith<Exception> { parseEpisodeChapters("not json") }
    }
}
