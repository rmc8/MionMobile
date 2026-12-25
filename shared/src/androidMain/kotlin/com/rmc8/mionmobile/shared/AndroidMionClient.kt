package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.SSLException

class AndroidMionClient : MionClient {
    override suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!config.isValid) {
                    throw MionException(MionErrorCode.INVALID_FEED_URL)
                }
                val endpoint = "${config.normalizedBaseUrl}/api/v1/version"
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    val key = config.apiKey.trim()
                    if (key.isNotEmpty()) {
                        setRequestProperty("X-API-Key", key)
                    }
                }
                try {
                    val status = connection.responseCode
                    if (status !in 200..299) {
                        throw MionException(MionErrorCode.HTTP_ERROR, httpStatus = status)
                    }
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val version = runCatching {
                        JSONObject(body).optString("version").ifBlank { "unknown" }
                    }.getOrElse {
                        throw MionException(MionErrorCode.PARSE_ERROR, cause = it)
                    }
                    MionServerInfo(version = version)
                } catch (e: MionException) {
                    throw e
                } catch (e: SocketTimeoutException) {
                    throw MionException(MionErrorCode.TIMEOUT, cause = e)
                } catch (e: SSLException) {
                    throw MionException(MionErrorCode.TLS_ERROR, cause = e)
                } catch (e: IOException) {
                    val msg = e.message.orEmpty()
                    if (msg.contains("CLEARTEXT", ignoreCase = true)) {
                        throw MionException(MionErrorCode.CLEARTEXT_HTTP_BLOCKED, cause = e)
                    }
                    throw MionException(MionErrorCode.NETWORK_ERROR, cause = e)
                } finally {
                    connection.disconnect()
                }
            }
        }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000
    }
}
