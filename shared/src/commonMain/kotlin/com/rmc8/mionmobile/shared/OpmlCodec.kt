package com.rmc8.mionmobile.shared

object OpmlCodec {
    private val XML_URL_ATTR = Regex("""xmlUrl\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun export(podcasts: List<Podcast>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<opml version="2.0">""")
        appendLine("  <head><title>Mion Subscriptions</title></head>")
        appendLine("  <body>")
        for (podcast in podcasts) {
            val title = escapeXml(podcast.title)
            val url = escapeXml(podcast.feedUrl)
            appendLine("""    <outline type="rss" text="$title" title="$title" xmlUrl="$url" />""")
        }
        appendLine("  </body>")
        appendLine("</opml>")
    }

    fun parseFeedUrls(opml: String): List<String> = XML_URL_ATTR.findAll(opml)
        .map { unescapeXml(it.groupValues[1]).trim() }
        .filter { it.startsWith("http://") || it.startsWith("https://") }
        .distinct()
        .toList()

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun unescapeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
