package com.rmc8.mionmobile

import android.content.SharedPreferences
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.MionCapabilities
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class MionEventStreamManager(
    private val prefs: SharedPreferences,
    private val client: AndroidMionClient,
    private val scope: CoroutineScope,
    private val currentConfig: () -> MionServerConfig,
    private val currentCapabilities: () -> MionCapabilities?,
    private val isBusy: () -> Boolean,
    private val onSyncRequested: (MionServerConfig) -> Unit,
    private val onClientError: (MionException) -> Unit,
    private val onSyncEventsUnsupported: () -> Unit,
) {
    private var streamJob: Job? = null
    private var eventSyncJob: Job? = null

    @Volatile
    private var suppressUntilMs: Long = 0L

    val isActive: Boolean
        get() = streamJob?.isActive == true

    fun suppressFor(durationMs: Long) {
        suppressUntilMs = System.currentTimeMillis() + durationMs
    }

    fun resetCursor() {
        prefs.edit().remove(PREF_LAST_SYNC_EVENT_ID).apply()
    }

    fun start() {
        if (streamJob?.isActive == true) return
        if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return
        val config = currentConfig()
        if (!config.isValid || config.apiKey.isBlank()) return
        val capabilities = currentCapabilities()
        if (capabilities != null && !capabilities.syncEventsSupported) return
        streamJob = scope.launch(Dispatchers.IO) { runLoop() }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        eventSyncJob?.cancel()
        eventSyncJob = null
    }

    private suspend fun runLoop() {
        var backoffMs = INITIAL_BACKOFF_MS
        while (true) {
            if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return
            val config = currentConfig()
            if (!config.isValid || config.apiKey.isBlank()) return
            val lastEventId = prefs.getLong(PREF_LAST_SYNC_EVENT_ID, 0L)
            val result = client.streamSyncEvents(config, lastEventId) { event ->
                if (event.id > 0L) {
                    prefs.edit().putLong(PREF_LAST_SYNC_EVENT_ID, event.id).apply()
                }
                backoffMs = INITIAL_BACKOFF_MS
                handleRemoteEvent()
            }
            val error = result.exceptionOrNull()
            if (error is kotlinx.coroutines.CancellationException) return
            if (error is MionException && error.httpStatus in 400..499) {
                if (error.httpStatus == 404) {
                    onSyncEventsUnsupported()
                } else {
                    onClientError(error)
                }
                return
            }
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
        }
    }

    private fun handleRemoteEvent() {
        if (isBusy()) return
        if (System.currentTimeMillis() < suppressUntilMs) return
        eventSyncJob?.cancel()
        eventSyncJob = scope.launch {
            delay(DEBOUNCE_MS)
            if (isBusy() || System.currentTimeMillis() < suppressUntilMs) return@launch
            if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return@launch
            val config = currentConfig()
            if (!config.isValid || config.apiKey.isBlank()) return@launch
            onSyncRequested(config)
        }
    }

    private companion object {
        const val PREF_LAST_SYNC_EVENT_ID = "mion-last-sync-event-id"
        const val INITIAL_BACKOFF_MS = 2_000L
        const val MAX_BACKOFF_MS = 60_000L
        const val DEBOUNCE_MS = 400L
    }
}
