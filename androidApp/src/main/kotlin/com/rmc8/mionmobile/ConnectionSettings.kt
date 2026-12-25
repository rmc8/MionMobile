package com.rmc8.mionmobile

import android.content.SharedPreferences
import com.rmc8.mionmobile.shared.NetworkOptions

data class ConnectionSettings(
    val allowSelfSignedCerts: Boolean = false,
    val userAgent: String = "MionMobile/0.1.0",
    val customHeaders: String = "",
    val proxyUrl: String = "",
) {
    fun toNetworkOptions(): NetworkOptions = NetworkOptions(
        allowSelfSignedCerts = allowSelfSignedCerts,
        userAgent = userAgent.trim().ifBlank { "MionMobile/0.1.0" },
        customHeaders = parseHeaders(customHeaders),
        proxyUrl = proxyUrl.trim(),
    )

    companion object {
        private const val KEY_ALLOW_SELF_SIGNED = "mion-conn-allow-self-signed"
        private const val KEY_USER_AGENT = "mion-conn-user-agent"
        private const val KEY_CUSTOM_HEADERS = "mion-conn-custom-headers"
        private const val KEY_PROXY_URL = "mion-conn-proxy-url"

        fun load(prefs: SharedPreferences): ConnectionSettings = ConnectionSettings(
            allowSelfSignedCerts = prefs.getBoolean(KEY_ALLOW_SELF_SIGNED, false),
            userAgent = prefs.getString(KEY_USER_AGENT, "MionMobile/0.1.0") ?: "MionMobile/0.1.0",
            customHeaders = prefs.getString(KEY_CUSTOM_HEADERS, "") ?: "",
            proxyUrl = prefs.getString(KEY_PROXY_URL, "") ?: "",
        )

        fun save(prefs: SharedPreferences, settings: ConnectionSettings) {
            prefs.edit()
                .putBoolean(KEY_ALLOW_SELF_SIGNED, settings.allowSelfSignedCerts)
                .putString(KEY_USER_AGENT, settings.userAgent.trim().ifBlank { "MionMobile/0.1.0" })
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
