package com.rmc8.mionmobile.shared

import java.net.HttpURLConnection
import java.net.URI

fun isSameServerOrigin(url: String, baseUrl: String): Boolean {
    val target = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val base = runCatching { URI(baseUrl.trim()) }.getOrNull() ?: return false
    val targetScheme = target.scheme?.lowercase() ?: return false
    val baseScheme = base.scheme?.lowercase() ?: return false
    if (targetScheme != "http" && targetScheme != "https") return false
    if (targetScheme != baseScheme) return false
    val targetHost = target.host?.lowercase() ?: return false
    val baseHost = base.host?.lowercase() ?: return false
    if (targetHost != baseHost) return false
    return effectivePort(target) == effectivePort(base)
}

fun mionMediaRequestHeaders(
    url: String,
    mionBaseUrl: String,
    apiKey: String,
): Map<String, String> {
    val key = apiKey.trim()
    if (key.isEmpty()) return emptyMap()
    if (!isSameServerOrigin(url, mionBaseUrl)) return emptyMap()
    return mapOf("X-API-Key" to key)
}

fun openMediaHttpConnection(
    url: String,
    options: NetworkOptions,
    mionBaseUrl: String,
    mionApiKey: String,
    method: String = "GET",
): HttpURLConnection {
    val connection = openHttpConnection(url, options, method)
    for ((name, value) in mionMediaRequestHeaders(url, mionBaseUrl, mionApiKey)) {
        connection.setRequestProperty(name, value)
    }
    return connection
}

private fun effectivePort(uri: URI): Int = when {
    uri.port > 0 -> uri.port
    uri.scheme.equals("https", ignoreCase = true) -> 443
    else -> 80
}
