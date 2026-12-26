package com.rmc8.mionmobile

import android.content.SharedPreferences
import com.rmc8.mionmobile.shared.MionCapabilities
import com.rmc8.mionmobile.shared.MionMediaCapabilities
import com.rmc8.mionmobile.shared.mionServerSupportsSyncEvents

internal class MionCapabilitiesStore(private val prefs: SharedPreferences) {
    fun load(): MionCapabilities? {
        val version = prefs.getString(KEY_VERSION, null)?.takeIf { it.isNotBlank() } ?: return null
        val media = if (prefs.getBoolean(KEY_MEDIA_VALID, false)) {
            MionMediaCapabilities(
                proxyEnabled = prefs.getBoolean(KEY_PROXY, false),
                transcodeEnabled = prefs.getBoolean(KEY_TRANSCODE, false),
                transcodeCacheEnabled = prefs.getBoolean(KEY_TRANSCODE_CACHE, false),
                qualities = prefs.getString(KEY_QUALITIES, "").orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
                defaultQuality = prefs.getString(KEY_DEFAULT_QUALITY, "original") ?: "original",
            )
        } else {
            null
        }
        return MionCapabilities(
            serverVersion = version,
            syncEventsSupported = prefs.getBoolean(KEY_SYNC_EVENTS, mionServerSupportsSyncEvents(version)),
            media = media,
            isAdmin = prefs.getBoolean(KEY_IS_ADMIN, false),
        )
    }

    fun save(caps: MionCapabilities) {
        prefs.edit()
            .putString(KEY_VERSION, caps.serverVersion)
            .putBoolean(KEY_SYNC_EVENTS, caps.syncEventsSupported)
            .putBoolean(KEY_IS_ADMIN, caps.isAdmin)
            .putBoolean(KEY_MEDIA_VALID, caps.media != null)
            .putBoolean(KEY_PROXY, caps.media?.proxyEnabled == true)
            .putBoolean(KEY_TRANSCODE, caps.media?.transcodeEnabled == true)
            .putBoolean(KEY_TRANSCODE_CACHE, caps.media?.transcodeCacheEnabled == true)
            .putString(KEY_QUALITIES, caps.media?.qualities?.joinToString(",") ?: "")
            .putString(KEY_DEFAULT_QUALITY, caps.media?.defaultQuality ?: "original")
            .apply()
    }

    fun clear() {
        prefs.edit()
            .remove(KEY_VERSION)
            .remove(KEY_SYNC_EVENTS)
            .remove(KEY_IS_ADMIN)
            .remove(KEY_MEDIA_VALID)
            .apply()
    }

    private companion object {
        const val KEY_VERSION = "mion-capabilities-version"
        const val KEY_SYNC_EVENTS = "mion-capabilities-sync-events"
        const val KEY_IS_ADMIN = "mion-capabilities-is-admin"
        const val KEY_MEDIA_VALID = "mion-capabilities-media-valid"
        const val KEY_PROXY = "mion-capabilities-media-proxy"
        const val KEY_TRANSCODE = "mion-capabilities-media-transcode"
        const val KEY_TRANSCODE_CACHE = "mion-capabilities-media-transcode-cache"
        const val KEY_QUALITIES = "mion-capabilities-media-qualities"
        const val KEY_DEFAULT_QUALITY = "mion-capabilities-media-default-quality"
    }
}
