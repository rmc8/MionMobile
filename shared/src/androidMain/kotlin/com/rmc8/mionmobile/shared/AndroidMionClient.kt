package com.rmc8.mionmobile.shared

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.SSLException

class AndroidMionClient : MionClient {
    override suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo> =
        getJson(config, "/api/v1/version") { body ->
            val version = JSONObject(body).optString("version").ifBlank { "unknown" }
            MionServerInfo(version = version)
        }

    override suspend fun fetchSubscriptions(config: MionServerConfig): Result<List<MionRemotePodcast>> =
        getJson(config, "/api/v1/podcasts") { body ->
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val rssUrl = obj.optString("rss_url").trim()
                    if (rssUrl.isEmpty()) continue
                    add(
                        MionRemotePodcast(
                            id = obj.optLong("id", 0L),
                            rssUrl = rssUrl,
                            title = obj.optString("title", rssUrl),
                            author = obj.optString("author").takeIf { it.isNotBlank() && it != "null" },
                            imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
                            isFavorited = obj.optBoolean("is_favorited", false),
                            subscribed = obj.optBoolean("subscribed", true),
                            isLocal = obj.optBoolean("is_local", false),
                        ),
                    )
                }
            }
        }

    private suspend fun <T> getJson(
        config: MionServerConfig,
        path: String,
        parse: (String) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        runCatching {
            if (!config.isValid) {
                throw MionException(MionErrorCode.INVALID_FEED_URL)
            }
            val endpoint = "${config.normalizedBaseUrl}$path"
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
                runCatching { parse(body) }.getOrElse {
                    throw MionException(MionErrorCode.PARSE_ERROR, cause = it)
                }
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
        private const val READ_TIMEOUT_MS = 15_000
    }
}
