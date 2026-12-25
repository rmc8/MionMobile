package com.rmc8.mionmobile.shared

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpmlCodecTest {
    @Test
    fun export_escapesXmlSpecialCharacters() {
        val podcasts = listOf(
            Podcast(
                id = 1L,
                title = "Tech & \"Code\" <Daily> 'Show'",
                author = "Author",
                feedUrl = "https://example.com/feed.xml?a=1&b=2",
                imageUrl = null,
                description = null,
            ),
        )

        val opml = OpmlCodec.export(podcasts)

        assertTrue(opml.contains("""title="Tech &amp; &quot;Code&quot; &lt;Daily&gt; &apos;Show&apos;""""))
        assertTrue(opml.contains("""xmlUrl="https://example.com/feed.xml?a=1&amp;b=2""""))
    }

    @Test
    fun parseFeedUrls_handlesEntitiesQuotesDeduplicationAndSchemes() {
        val opml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <opml version="2.0">
              <body>
                <outline xmlUrl="https://example.com/a.xml?x=1&amp;y=2" />
                <outline XMLURL='http://example.com/b.xml' />
                <outline xmlUrl="https://example.com/a.xml?x=1&amp;y=2" />
                <outline xmlUrl="ftp://example.com/ignored.xml" />
                <outline xmlUrl="  https://example.com/c.xml  " />
              </body>
            </opml>
        """.trimIndent()

        assertEquals(
            listOf(
                "https://example.com/a.xml?x=1&y=2",
                "http://example.com/b.xml",
                "https://example.com/c.xml",
            ),
            OpmlCodec.parseFeedUrls(opml),
        )
    }

    @Test
    fun exportAndParse_roundTripsAllHttpFeedUrls() {
        val podcasts = listOf(
            Podcast(1L, "Alpha & Co", "A", "https://alpha.example/rss?foo=1&bar=2", null, null),
            Podcast(2L, "Beta", "B", "http://beta.example/feed.xml", null, null),
        )

        val urls = OpmlCodec.parseFeedUrls(OpmlCodec.export(podcasts))

        assertEquals(
            listOf(
                "https://alpha.example/rss?foo=1&bar=2",
                "http://beta.example/feed.xml",
            ),
            urls,
        )
    }

    @Test
    fun parseFeedUrls_returnsEmptyWhenNoValidOutlines() {
        assertEquals(emptyList(), OpmlCodec.parseFeedUrls("<opml><body></body></opml>"))
    }
}
