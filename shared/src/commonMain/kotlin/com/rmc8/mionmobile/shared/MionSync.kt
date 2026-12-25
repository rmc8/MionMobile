package com.rmc8.mionmobile.shared

data class MionServerConfig(
    val baseUrl: String,
    val apiKey: String,
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isValid: Boolean
        get() {
            val url = normalizedBaseUrl
            return url.startsWith("http://") || url.startsWith("https://")
        }
}

data class MionServerInfo(
    val version: String,
)

interface MionClient {
    suspend fun testConnection(config: MionServerConfig): Result<MionServerInfo>
}
