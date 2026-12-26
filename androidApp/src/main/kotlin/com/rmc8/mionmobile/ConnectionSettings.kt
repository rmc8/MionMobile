package com.rmc8.mionmobile

import android.content.SharedPreferences
import com.rmc8.mionmobile.shared.NetworkOptions

private val AUTO_USER_AGENT_REGEX = Regex("""MionMobile/\d+(?:\.\d+)*""")

internal fun defaultUserAgent(): String = "MionMobile/${BuildConfig.VERSION_NAME}"

data class ConnectionSettings(
    val allowSelfSignedCerts: Boolean = false,
    val userAgent: String = defaultUserAgent(),
    val customHeaders: String = "",
    val proxyUrl: String = "",
) {
    fun toNetworkOptions(): NetworkOptions = NetworkOptions(
        allowSelfSignedCerts = allowSelfSignedCerts,
        userAgent = userAgent.trim().ifBlank { defaultUserAgent() },
        customHeaders = parseHeaders(customHeaders),
        proxyUrl = proxyUrl.trim(),
    )

    companion object {
        private const val KEY_ALLOW_SELF_SIGNED = "mion-conn-allow-self-signed"
        private const val KEY_USER_AGENT = "mion-conn-user-agent"
        private const val KEY_USER_AGENT_CUSTOM = "mion-conn-user-agent-custom"
        private const val KEY_CUSTOM_HEADERS = "mion-conn-custom-headers"
        private const val KEY_PROXY_URL = "mion-conn-proxy-url"

        fun load(prefs: SharedPreferences): ConnectionSettings {
            val storedUserAgent = prefs.getString(KEY_USER_AGENT, null)?.trim().orEmpty()
            val hasCustomFlag = prefs.contains(KEY_USER_AGENT_CUSTOM)
            val customUserAgent = hasCustomFlag && prefs.getBoolean(KEY_USER_AGENT_CUSTOM, false)
            val userAgent = when {
                customUserAgent -> storedUserAgent.ifEmpty { defaultUserAgent() }
                hasCustomFlag -> defaultUserAgent()
                storedUserAgent.isEmpty() || AUTO_USER_AGENT_REGEX.matches(storedUserAgent) -> defaultUserAgent()
                else -> storedUserAgent
            }
            return ConnectionSettings(
                allowSelfSignedCerts = prefs.getBoolean(KEY_ALLOW_SELF_SIGNED, false),
                userAgent = userAgent,
                customHeaders = prefs.getString(KEY_CUSTOM_HEADERS, "") ?: "",
                proxyUrl = prefs.getString(KEY_PROXY_URL, "") ?: "",
            )
        }

        fun save(prefs: SharedPreferences, settings: ConnectionSettings) {
            val trimmedUserAgent = settings.userAgent.trim()
            val normalizedUserAgent = trimmedUserAgent.ifBlank { defaultUserAgent() }
            val isCustomUserAgent = trimmedUserAgent.isNotEmpty() && normalizedUserAgent != defaultUserAgent()
            prefs.edit()
                .putBoolean(KEY_ALLOW_SELF_SIGNED, settings.allowSelfSignedCerts)
                .putString(KEY_USER_AGENT, normalizedUserAgent)
                .putBoolean(KEY_USER_AGENT_CUSTOM, isCustomUserAgent)
                .putString(KEY_CUSTOM_HEADERS, settings.customHeaders)
                .putString(KEY_PROXY_URL, settings.proxyUrl.trim())
                .apply()
        }

        fun parseHeaders(raw: String): Map<String, String> =
            raw.lineSequence()
                .mapNotNull { line ->
                    val idx = line.indexOf(':')
                    if (idx <= 0) return@mapNotNull null
                    val name = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    if (name.isEmpty() || value.isEmpty()) null else name to value
                }
                .toMap()
    }
}
