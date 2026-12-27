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
    private var pendingCatchUp = false
    private var pendingNonBusyEvent = false
    private var catchUpInFlight = false

    @Volatile
    private var lastSyncWroteChanges = false

    @Volatile
    private var suppressUntilMs: Long = 0L

    val isActive: Boolean
        get() = streamJob?.isActive == true

    fun suppressFor(durationMs: Long, wroteChanges: Boolean = false) {
        lastSyncWroteChanges = wroteChanges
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
        pendingCatchUp = false
        pendingNonBusyEvent = false
        catchUpInFlight = false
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
                val ownDeviceId = config.deviceId?.trim().orEmpty()
                if (ownDeviceId.isNotEmpty() && event.origin == ownDeviceId) {
                    // Server confirmed the change originated from this device; no catch-up sync needed.
                    return@streamSyncEvents
                }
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
        val now = System.currentTimeMillis()
        if (!isBusy()) catchUpInFlight = false
        if (catchUpInFlight) return
        if (isBusy()) {
            // Could be an echo of our own sync writes. Decide after the sync finishes.
            pendingCatchUp = true
            scheduleCatchUp()
            return
        }
        if (now < suppressUntilMs && lastSyncWroteChanges) {
            // Delayed echo of the sync that just pushed local changes; skip an extra full sync.
            return
        }
        pendingNonBusyEvent = true
        pendingCatchUp = true
        scheduleCatchUp()
    }

    private fun scheduleCatchUp() {
        if (eventSyncJob?.isActive == true) return
        eventSyncJob = scope.launch {
            delay(DEBOUNCE_MS)
            while (pendingCatchUp) {
                if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) {
                    pendingCatchUp = false
                    pendingNonBusyEvent = false
                    return@launch
                }
                if (isBusy() || System.currentTimeMillis() < suppressUntilMs) {
                    delay(CATCH_UP_RETRY_MS)
                    continue
                }
                if (!pendingNonBusyEvent && lastSyncWroteChanges) {
                    // Events arrived only while our own sync was pushing changes: treat as echoes.
                    pendingCatchUp = false
                    return@launch
                }
                val config = currentConfig()
                if (!config.isValid || config.apiKey.isBlank()) {
                    pendingCatchUp = false
                    pendingNonBusyEvent = false
                    return@launch
                }
                pendingCatchUp = false
                pendingNonBusyEvent = false
                catchUpInFlight = true
                onSyncRequested(config)
            }
        }
    }

    private companion object {
        const val PREF_LAST_SYNC_EVENT_ID = "mion-last-sync-event-id"
        const val INITIAL_BACKOFF_MS = 2_000L
        const val MAX_BACKOFF_MS = 60_000L
        const val DEBOUNCE_MS = 400L
        const val CATCH_UP_RETRY_MS = 500L
    }
}
