package com.rmc8.mionmobile.shared

import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

internal fun openHttpConnection(
    url: String,
    options: NetworkOptions,
    method: String,
): HttpURLConnection {
    val proxy = parseProxy(options.proxyUrl)
    val connection = (
        if (proxy != null) {
            URL(url).openConnection(proxy)
        } else {
            URL(url).openConnection()
        }
        ) as HttpURLConnection
    connection.requestMethod = method
    connection.instanceFollowRedirects = true
    connection.setRequestProperty("User-Agent", options.userAgent.trim().ifBlank { "MionMobile/0.1.0" })
    for ((key, value) in options.customHeaders) {
        val trimmedKey = key.trim()
        val trimmedValue = value.trim()
        if (trimmedKey.isNotEmpty() && trimmedValue.isNotEmpty()) {
            connection.setRequestProperty(trimmedKey, trimmedValue)
        }
    }
    if (options.allowSelfSignedCerts && connection is HttpsURLConnection) {
        configureTrustAll(connection)
    }
    return connection
}

private fun parseProxy(raw: String): Proxy? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    return runCatching {
        val uri = URI(if (value.contains("://")) value else "http://$value")
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 8080
        Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    }.getOrNull()
}

private fun configureTrustAll(connection: HttpsURLConnection) {
    val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    val context = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trustAll), SecureRandom())
    }
    connection.sslSocketFactory = context.socketFactory
    connection.hostnameVerifier = { _, _ -> true }
}
