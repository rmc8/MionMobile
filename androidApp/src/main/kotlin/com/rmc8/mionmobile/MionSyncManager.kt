package com.rmc8.mionmobile

import android.content.Context
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionAddedPodcast
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionCapabilities
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionLibrarySyncService
import com.rmc8.mionmobile.shared.MionMediaCapabilities
import com.rmc8.mionmobile.shared.MionPairingCodec
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionServerConfig
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionSyncEvent
import com.rmc8.mionmobile.shared.MionTranscript
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.mionServerSupportsSyncEvents
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val PREF_LAST_SYNC_EVENT_ID = "mion-last-sync-event-id"
private const val PREF_CAP_VERSION = "mion-capabilities-version"
private const val PREF_CAP_SYNC_EVENTS = "mion-capabilities-sync-events"
private const val PREF_CAP_MEDIA_VALID = "mion-capabilities-media-valid"
private const val PREF_CAP_PROXY = "mion-capabilities-media-proxy"
private const val PREF_CAP_TRANSCODE = "mion-capabilities-media-transcode"
private const val PREF_CAP_TRANSCODE_CACHE = "mion-capabilities-media-transcode-cache"
private const val PREF_CAP_QUALITIES = "mion-capabilities-media-qualities"
private const val PREF_CAP_DEFAULT_QUALITY = "mion-capabilities-media-default-quality"
private const val REMOTE_EVENT_SUPPRESS_MS = 5_000L
private const val MAX_BACKUP_UPLOAD_BYTES = 512L * 1024L * 1024L
private const val REMOTE_EVENT_DEBOUNCE_MS = 400L

internal class MionSyncManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: LibraryRepository,
    private val podcasts: StateFlow<List<Podcast>>,
    private val onLibraryChanged: () -> Unit,
) {
    private val client = AndroidMionClient()
    private val librarySync = MionLibrarySyncService(repository, client)
    private val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)

    private val _serverUrl = MutableStateFlow(prefs.getString("mion-server-url", "") ?: "")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _apiKey = MutableStateFlow(prefs.getString("mion-api-key", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _connectionStatus = MutableStateFlow<String?>(null)
    val connectionStatus: StateFlow<String?> = _connectionStatus.asStateFlow()

    private val _pendingOutboxCount = MutableStateFlow(0)
    val pendingOutboxCount: StateFlow<Int> = _pendingOutboxCount.asStateFlow()

    private val _pendingOutboxError = MutableStateFlow<String?>(null)
    val pendingOutboxError: StateFlow<String?> = _pendingOutboxError.asStateFlow()

    private val _restoringBackup = MutableStateFlow(false)
    val restoringBackup: StateFlow<Boolean> = _restoringBackup.asStateFlow()

    private val _capabilities = MutableStateFlow(loadCapabilities())
    val capabilities: StateFlow<MionCapabilities?> = _capabilities.asStateFlow()

    private var streamJob: Job? = null
    private var eventSyncJob: Job? = null
    @Volatile
    private var suppressRemoteEventsUntilMs: Long = 0L

    init {
        scope.launch { refreshOutboxStatus() }
    }

    fun saveAndTestServer(baseUrl: String, apiKey: String) {
        val trimmedUrl = baseUrl.trim()
        val trimmedKey = apiKey.trim()
        saveCredentials(trimmedUrl, trimmedKey)
        _testing.value = true
        _connectionStatus.value = null
        scope.launch {
            val network = ConnectionSettings.load(prefs).toNetworkOptions()
            val config = MionServerConfig(trimmedUrl, trimmedKey, network)
            val result = client.testConnection(config)
            result.onSuccess { info ->
                val media = client.fetchMediaCapabilities(config).getOrNull()
                val caps = MionCapabilities(
                    serverVersion = info.version,
                    syncEventsSupported = mionServerSupportsSyncEvents(info.version),
                    media = media,
                )
                saveCapabilities(caps)
                _connectionStatus.value = context.getString(R.string.settings_mion_connected, info.version)
                if (prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) {
                    stopEventStream()
                    startEventStream()
                }
            }.onFailure { err ->
                _connectionStatus.value = formatErrorMessage(context, err)
            }
            _testing.value = false
        }
    }

    fun syncSubscriptions(baseUrl: String, apiKey: String) {
        val trimmedUrl = baseUrl.trim()
        val trimmedKey = apiKey.trim()
        saveCredentials(trimmedUrl, trimmedKey)
        _syncing.value = true
        _connectionStatus.value = null
        val network = ConnectionSettings.load(prefs).toNetworkOptions()
        val config = MionServerConfig(trimmedUrl, trimmedKey, network)
        scope.launch {
            val result = MionSyncRunner.sync(prefs, librarySync, config)
            result.onSuccess { report ->
                _connectionStatus.value = context.getString(
                    R.string.settings_mion_synced_full,
                    report.addedSubscriptions,
                    report.activeRemoteSubscriptions,
                    report.uploadedProgress,
                    report.importedBookmarks + report.appliedRemoteBookmarks,
                    report.syncedQueueItems,
                    report.syncedPlaylists,
                )
            }.onFailure { err ->
                _connectionStatus.value = formatErrorMessage(context, err)
                if (MionBackgroundSync.shouldRetryImmediately(err)) {
                    MionBackgroundSync.scheduleImmediateRetry(context)
                }
            }
            suppressRemoteEventsUntilMs = System.currentTimeMillis() + REMOTE_EVENT_SUPPRESS_MS
            refreshOutboxStatus()
            onLibraryChanged()
            _syncing.value = false
            if (prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false) && streamJob?.isActive != true) {
                startEventStream()
            }
        }
    }

    fun downloadBackup(onResult: (Result<ByteArray>) -> Unit) {
        val config = MionServerConfig(
            baseUrl = _serverUrl.value.trim(),
            apiKey = _apiKey.value.trim(),
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
        )
        if (!config.isValid) {
            onResult(Result.failure(MionException(MionErrorCode.INVALID_FEED_URL)))
            return
        }
        scope.launch { onResult(client.downloadBackup(config)) }
    }

    fun restoreBackup(backupBytes: ByteArray, onResult: (Result<Unit>) -> Unit) {
        performRestore(onResult) { config ->
            client.restoreBackup(config, backupBytes)
        }
    }

    fun restoreBackup(uri: android.net.Uri, onResult: (Result<Unit>) -> Unit) {
        performRestore(onResult) { config ->
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                val contentLength = runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                }.getOrDefault(-1L)
                if (contentLength > MAX_BACKUP_UPLOAD_BYTES) {
                    Result.failure(MionException(MionErrorCode.PARSE_ERROR))
                } else {
                    client.restoreBackup(config, contentLength) {
                        context.contentResolver.openInputStream(uri)
                            ?: throw java.io.IOException("Unable to open backup file")
                    }
                }
            }
        }
    }

    private fun performRestore(
        onResult: (Result<Unit>) -> Unit,
        upload: suspend (MionServerConfig) -> Result<Unit>,
    ) {
        if (_restoringBackup.value) return
        val config = MionServerConfig(
            baseUrl = _serverUrl.value.trim(),
            apiKey = _apiKey.value.trim(),
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
        )
        if (!config.isValid || config.apiKey.isBlank()) {
            onResult(Result.failure(MionException(MionErrorCode.INVALID_FEED_URL)))
            return
        }
        _restoringBackup.value = true
        stopEventStream()
        scope.launch {
            val result = upload(config)
            _restoringBackup.value = false
            if (result.isSuccess) {
                suppressRemoteEventsUntilMs = System.currentTimeMillis() + REMOTE_EVENT_SUPPRESS_MS
                if (prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) {
                    startEventStream()
                }
            }
            onResult(result)
        }
    }

    fun saveCredentials(url: String, key: String) {
        val changed = url != _serverUrl.value || key != _apiKey.value
        _serverUrl.value = url
        _apiKey.value = key
        prefs.edit()
            .putString("mion-server-url", url)
            .putString("mion-api-key", key)
            .apply()
        if (changed) {
            stopEventStream()
            prefs.edit()
                .remove(PREF_LAST_SYNC_EVENT_ID)
                .remove(PREF_CAP_VERSION)
                .remove(PREF_CAP_SYNC_EVENTS)
                .remove(PREF_CAP_MEDIA_VALID)
                .apply()
            _capabilities.value = null
        }
    }

    internal val isEventStreamActive: Boolean
        get() = streamJob?.isActive == true

    fun startEventStream() {
        if (streamJob?.isActive == true) return
        if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return
        val config = currentConfig()
        if (!config.isValid || config.apiKey.isBlank()) return
        val currentCaps = _capabilities.value
        if (currentCaps != null && !currentCaps.syncEventsSupported) return
        streamJob = scope.launch(Dispatchers.IO) { runEventStreamLoop() }
    }

    fun stopEventStream() {
        streamJob?.cancel()
        streamJob = null
        eventSyncJob?.cancel()
        eventSyncJob = null
    }

    private suspend fun runEventStreamLoop() {
        var backoffMs = 2_000L
        while (true) {
            if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return
            val config = currentConfig()
            if (!config.isValid || config.apiKey.isBlank()) return
            val lastEventId = prefs.getLong(PREF_LAST_SYNC_EVENT_ID, 0L)
            val result = client.streamSyncEvents(config, lastEventId) { event ->
                if (event.id > 0L) {
                    prefs.edit().putLong(PREF_LAST_SYNC_EVENT_ID, event.id).apply()
                }
                backoffMs = 2_000L
                handleRemoteSyncEvent(event)
            }
            val error = result.exceptionOrNull()
            if (error is kotlinx.coroutines.CancellationException) return
            if (error is MionException && error.httpStatus in 400..499) {
                if (error.httpStatus == 404) {
                    val current = _capabilities.value
                    val updated = (current ?: MionCapabilities(
                        serverVersion = prefs.getString(PREF_CAP_VERSION, "") ?: "",
                        syncEventsSupported = false,
                    )).copy(syncEventsSupported = false)
                    saveCapabilities(updated)
                } else {
                    _connectionStatus.value = formatErrorMessage(context, error)
                }
                return
            }
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
        }
    }

    private fun handleRemoteSyncEvent(event: MionSyncEvent) {
        if (_testing.value || _syncing.value) return
        val now = System.currentTimeMillis()
        if (now < suppressRemoteEventsUntilMs) return
        eventSyncJob?.cancel()
        eventSyncJob = scope.launch {
            delay(REMOTE_EVENT_DEBOUNCE_MS)
            if (_syncing.value || System.currentTimeMillis() < suppressRemoteEventsUntilMs) return@launch
            if (!prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false)) return@launch
            val config = currentConfig()
            if (!config.isValid || config.apiKey.isBlank()) return@launch
            syncSubscriptions(_serverUrl.value, _apiKey.value)
        }
    }

    private fun loadCapabilities(): MionCapabilities? {
        val version = prefs.getString(PREF_CAP_VERSION, null)?.takeIf { it.isNotBlank() } ?: return null
        val media = if (prefs.getBoolean(PREF_CAP_MEDIA_VALID, false)) {
            MionMediaCapabilities(
                proxyEnabled = prefs.getBoolean(PREF_CAP_PROXY, false),
                transcodeEnabled = prefs.getBoolean(PREF_CAP_TRANSCODE, false),
                transcodeCacheEnabled = prefs.getBoolean(PREF_CAP_TRANSCODE_CACHE, false),
                qualities = prefs.getString(PREF_CAP_QUALITIES, "").orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
                defaultQuality = prefs.getString(PREF_CAP_DEFAULT_QUALITY, "original") ?: "original",
            )
        } else {
            null
        }
        return MionCapabilities(
            serverVersion = version,
            syncEventsSupported = prefs.getBoolean(
                PREF_CAP_SYNC_EVENTS,
                mionServerSupportsSyncEvents(version),
            ),
            media = media,
        )
    }

    private fun saveCapabilities(caps: MionCapabilities) {
        _capabilities.value = caps
        prefs.edit()
            .putString(PREF_CAP_VERSION, caps.serverVersion)
            .putBoolean(PREF_CAP_SYNC_EVENTS, caps.syncEventsSupported)
            .putBoolean(PREF_CAP_MEDIA_VALID, caps.media != null)
            .putBoolean(PREF_CAP_PROXY, caps.media?.proxyEnabled == true)
            .putBoolean(PREF_CAP_TRANSCODE, caps.media?.transcodeEnabled == true)
            .putBoolean(PREF_CAP_TRANSCODE_CACHE, caps.media?.transcodeCacheEnabled == true)
            .putString(PREF_CAP_QUALITIES, caps.media?.qualities?.joinToString(",") ?: "")
            .putString(PREF_CAP_DEFAULT_QUALITY, caps.media?.defaultQuality ?: "original")
            .apply()
    }

    fun applyQrPayload(raw: String) {
        val parsed = MionPairingCodec.parse(raw)
        if (parsed == null) {
            _connectionStatus.value = context.getString(R.string.msg_qr_invalid)
            return
        }
        val apiKey = parsed.apiKey.ifBlank { _apiKey.value }
        saveAndTestServer(parsed.baseUrl, apiKey)
    }

    fun notifyQrScanFailed() {
        _connectionStatus.value = context.getString(R.string.msg_qr_failed)
    }

    private suspend fun refreshOutboxStatus() {
        val operations = runCatching { repository.outboxOperations(100) }.getOrElse { emptyList() }
        _pendingOutboxCount.value = operations.size
        _pendingOutboxError.value = operations.firstOrNull { !it.lastError.isNullOrBlank() }?.lastError
    }

    private fun currentConfig(): MionServerConfig = MionServerConfig(
        baseUrl = _serverUrl.value.trim(),
        apiKey = _apiKey.value.trim(),
        network = ConnectionSettings.load(prefs).toNetworkOptions(),
    )

    suspend fun fetchTranscript(remoteEpisodeId: Long): Result<MionTranscript?> =
        client.fetchTranscript(currentConfig(), remoteEpisodeId)

    suspend fun semanticSearch(query: String, limit: Int = 20): Result<List<MionSearchResult>> =
        client.semanticSearch(currentConfig(), query, limit)

    suspend fun askLibrary(question: String, limit: Int = 8): Result<MionAskAnswer> =
        client.askLibrary(currentConfig(), question, limit)

    suspend fun addPodcastViaMion(rssUrl: String): Result<MionAddedPodcast> =
        client.addPodcast(currentConfig(), rssUrl)

    suspend fun fetchStatsOverview(): Result<MionStatsOverview> =
        client.fetchStatsOverview(currentConfig())
}
