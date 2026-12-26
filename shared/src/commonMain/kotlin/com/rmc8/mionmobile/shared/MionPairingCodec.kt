package com.rmc8.mionmobile.shared

data class MionPairingPayload(
    val baseUrl: String,
    val apiKey: String = "",
    val pairingCode: String = "",
)

object MionPairingCodec {
    /**
     * Parses a QR pairing payload into a [MionPairingPayload].
     * Supported formats:
     * 1. `mion://pair?url=...&api_key=...&code=...` (also accepts `server`, `key`, `token`)
     * 2. JSON object with `url` (`server_url` / `base_url`), optional `api_key` (`key` / `token`), and `code`
     * 3. Plain `http://` or `https://` URL
     */
    fun parse(raw: String): MionPairingPayload? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("mion://", ignoreCase = true)) {
            return parseUri(trimmed)
        }
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            return parseJson(trimmed)
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return MionPairingPayload(baseUrl = trimmed.trimEnd('/'))
        }
        return null
    }

    private fun parseUri(uri: String): MionPairingPayload? {
        val queryStart = uri.indexOf('?')
        if (queryStart < 0) return null
        val params = parseQuery(uri.substring(queryStart + 1))
        val url = (params["url"] ?: params["server"] ?: params["base_url"])?.trim().orEmpty()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val apiKey = (params["api_key"] ?: params["key"] ?: params["token"])?.trim().orEmpty()
        val pairingCode = params["code"]?.trim().orEmpty()
        return MionPairingPayload(baseUrl = url.trimEnd('/'), apiKey = apiKey, pairingCode = pairingCode)
    }

    private fun parseQuery(query: String): Map<String, String> = buildMap {
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = decodeComponent(pair.substring(0, eq))
            val value = decodeComponent(pair.substring(eq + 1))
            put(key.lowercase(), value)
        }
    }

    private fun decodeComponent(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '+' -> {
                    out.append(' ')
                    i++
                }
                c == '%' && i + 2 < value.length -> {
                    val byte = value.substring(i + 1, i + 3).toIntOrNull(16)
                    if (byte != null) {
                        out.append(byte.toChar())
                        i += 3
                    } else {
                        out.append(c)
                        i++
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun parseJson(json: String): MionPairingPayload? {
        val map = mutableMapOf<String, String>()
        val pairRegex = Regex(""""([^"]+)"\s*:\s*"((?:\\.|[^"\\])*)"""")
        for (match in pairRegex.findAll(json)) {
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2]
                .replace("\\/", "/")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
            map[key] = value
        }
        val url = (map["url"] ?: map["server_url"] ?: map["base_url"] ?: map["server"])?.trim().orEmpty()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val apiKey = (map["api_key"] ?: map["apikey"] ?: map["key"] ?: map["token"])?.trim().orEmpty()
        val pairingCode = (map["code"] ?: map["pairing_code"])?.trim().orEmpty()
        return MionPairingPayload(baseUrl = url.trimEnd('/'), apiKey = apiKey, pairingCode = pairingCode)
    }
}
