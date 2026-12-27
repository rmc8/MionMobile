package com.rmc8.mionmobile.shared

data class MionMediaCapabilities(
    val proxyEnabled: Boolean = false,
    val transcodeEnabled: Boolean = false,
    val transcodeCacheEnabled: Boolean = false,
    val qualities: List<String> = emptyList(),
    val defaultQuality: String = "original",
)

data class MionCapabilities(
    val serverVersion: String,
    val syncEventsSupported: Boolean,
    val media: MionMediaCapabilities? = null,
    val isAdmin: Boolean = false,
)

data class MionSyncEvent(
    val id: Long,
    val kind: String,
    val origin: String? = null,
)

fun mionServerSupportsSyncEvents(version: String): Boolean {
    val parsed = parseMionVersion(version) ?: return false
    val major = parsed[0]
    val minor = parsed[1]
    val patch = parsed[2]
    return major > 0 || (major == 0 && (minor > 1 || (minor == 1 && patch >= 10)))
}

internal fun parseMionVersion(version: String): List<Int>? {
    val core = version.trim().substringBefore('-').substringBefore('+')
    if (core.isEmpty()) return null
    val parts = core.split('.')
    if (parts.size < 2 || parts.size > 3) return null
    val numbers = parts.map { it.toIntOrNull() ?: return null }
    return when (numbers.size) {
        2 -> listOf(numbers[0], numbers[1], 0)
        else -> numbers
    }
}
