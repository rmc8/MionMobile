package com.rmc8.mionmobile

import android.content.Context
import android.net.Uri
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionAddedPodcast
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionCapabilities
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionLibrarySyncService
import com.rmc8.mionmobile.shared.MionPairingCodec
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionServerConfig
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.mionServerSupportsSyncEvents
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val REMOTE_EVENT_SUPPRESS_MS = 5_000L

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
    private val capabilitiesStore = MionCapabilitiesStore(prefs)
    private val backupTransfer = MionBackupTransfer(context, client)
    private var playlistResetJob: Job? = null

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

    private val _capabilities = MutableStateFlow(capabilitiesStore.load())
    val capabilities: StateFlow<MionCapabilities?> = _capabilities.asStateFlow()

    private val eventStream = MionEventStreamManager(
        prefs = prefs,
        client = client,
        scope = scope,
        currentConfig = { currentConfig() },
        currentCapabilities = { _capabilities.value },
        isBusy = { _testing.value || _syncing.value },
        onSyncRequested = { config -> syncSubscriptions(config.baseUrl, config.apiKey) },
        onClientError = { error -> _connectionStatus.value = formatErrorMessage(context, error) },
        onSyncEventsUnsupported = {
            val updated = (_capabilities.value ?: MionCapabilities(
                serverVersion = capabilitiesStore.load()?.serverVersion.orEmpty(),
                syncEventsSupported = false,
            )).copy(syncEventsSupported = false)
            saveCapabilities(updated)
        },
    )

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
            val config = MionServerConfig(
                trimmedUrl,
                trimmedKey,
                network,
                deviceId = MionSyncStateStore.deviceId(prefs),
            )
            val result = client.testConnection(config)
            result.onSuccess { info ->
                val media = client.fetchMediaCapabilities(config).getOrNull()
                val auth = client.fetchAuthMe(config).getOrNull()
                val caps = MionCapabilities(
                    serverVersion = info.version,
                    syncEventsSupported = mionServerSupportsSyncEvents(info.version),
                    media = media,
                    isAdmin = auth?.role.equals("admin", ignoreCase = true),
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
        if (_syncing.value) return
        val resetJob = playlistResetJob
        _syncing.value = true
        _connectionStatus.value = null
        val network = ConnectionSettings.load(prefs).toNetworkOptions()
        val config = MionServerConfig(
            trimmedUrl,
            trimmedKey,
            network,
            deviceId = MionSyncStateStore.deviceId(prefs),
        )
        scope.launch {
            resetJob?.join()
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
            eventStream.suppressFor(
                REMOTE_EVENT_SUPPRESS_MS,
                wroteChanges = result.getOrNull()?.wroteRemoteChanges() == true,
            )
            refreshOutboxStatus()
            onLibraryChanged()
            _syncing.value = false
            if (prefs.getBoolean(MionBackgroundSync.PREF_ENABLED, false) && !eventStream.isActive) {
                startEventStream()
            }
        }
    }

    fun downloadBackup(onResult: (Result<ByteArray>) -> Unit) {
        val config = currentConfig()
        if (!config.isValid) {
            onResult(Result.failure(MionException(MionErrorCode.INVALID_FEED_URL)))
            return
        }
        if (_capabilities.value?.isAdmin != true) {
            onResult(Result.failure(MionException(MionErrorCode.HTTP_ERROR, httpStatus = 403)))
            return
        }
        scope.launch { onResult(backupTransfer.download(config)) }
    }

    fun restoreBackup(backupBytes: ByteArray, onResult: (Result<Unit>) -> Unit) {
        performRestore(onResult) { config -> backupTransfer.restore(config, backupBytes) }
    }

    fun restoreBackup(uri: Uri, onResult: (Result<Unit>) -> Unit) {
        performRestore(onResult) { config -> backupTransfer.restore(config, uri) }
    }

    private fun performRestore(
        onResult: (Result<Unit>) -> Unit,
        upload: suspend (MionServerConfig) -> Result<Unit>,
    ) {
        if (_restoringBackup.value) return
        val config = currentConfig()
        if (!config.isValid || config.apiKey.isBlank()) {
            onResult(Result.failure(MionException(MionErrorCode.INVALID_FEED_URL)))
            return
        }
        if (_capabilities.value?.isAdmin != true) {
            onResult(Result.failure(MionException(MionErrorCode.HTTP_ERROR, httpStatus = 403)))
            return
        }
        _restoringBackup.value = true
        stopEventStream()
        scope.launch {
            val result = upload(config)
            _restoringBackup.value = false
            if (result.isSuccess) {
                MionSyncStateStore.clear(prefs)
                repository.clearPlaylistRemoteIds()
                eventStream.suppressFor(REMOTE_EVENT_SUPPRESS_MS)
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
            MionSyncStateStore.clear(prefs)
            playlistResetJob?.cancel()
            playlistResetJob = scope.launch { repository.clearPlaylistRemoteIds() }
            stopEventStream()
            eventStream.resetCursor()
            capabilitiesStore.clear()
            _capabilities.value = null
        }
    }

    internal val isEventStreamActive: Boolean
        get() = eventStream.isActive

    fun startEventStream() {
        eventStream.start()
    }

    fun stopEventStream() {
        eventStream.stop()
    }

    private fun saveCapabilities(caps: MionCapabilities) {
        _capabilities.value = caps
        capabilitiesStore.save(caps)
    }

    fun applyQrPayload(raw: String) {
        val parsed = MionPairingCodec.parse(raw)
        if (parsed == null) {
            _connectionStatus.value = context.getString(R.string.msg_qr_invalid)
            return
        }
        if (parsed.pairingCode.isNotBlank()) {
            _connectionStatus.value = null
            scope.launch {
                val network = ConnectionSettings.load(prefs).toNetworkOptions()
                val exchangeConfig = MionServerConfig(
                    baseUrl = parsed.baseUrl,
                    apiKey = "",
                    network = network,
                )
                val exchanged = client.exchangePairingCode(exchangeConfig, parsed.pairingCode)
                exchanged.onSuccess { plaintextKey ->
                    saveAndTestServer(parsed.baseUrl, plaintextKey)
                }.onFailure { err ->
                    val expired = err is MionException && err.httpStatus == 401
                    _connectionStatus.value = if (expired) {
                        context.getString(R.string.msg_qr_pairing_expired)
                    } else {
                        formatErrorMessage(context, err, R.string.msg_qr_pairing_failed)
                    }
                }
            }
            return
        }
        val apiKey = parsed.apiKey.ifBlank { _apiKey.value }
        saveAndTestServer(parsed.baseUrl, apiKey)
    }

    fun notifyQrScanFailed() {
        _connectionStatus.value = context.getString(R.string.msg_qr_failed)
    }

    fun refreshOutboxStatusAsync() {
        scope.launch { refreshOutboxStatus() }
    }

    fun clearSyncState() {
        MionSyncStateStore.clear(prefs)
        stopEventStream()
        eventStream.resetCursor()
    }

    private fun com.rmc8.mionmobile.shared.MionLibrarySyncReport.wroteRemoteChanges(): Boolean =
        uploadedProgress > 0 ||
            uploadedListeningEvents > 0 ||
            importedBookmarks > 0 ||
            deletedRemoteBookmarks > 0 ||
            syncedQueueItems > 0 ||
            syncedPlaylists > 0 ||
            deletedRemotePlaylists > 0 ||
            uploadedSubscriptions > 0 ||
            addedSubscriptions > 0 ||
            removedRemoteSubscriptions > 0 ||
            replayedOutboxOperations > 0

    private suspend fun refreshOutboxStatus() {
        val operations = runCatching { repository.outboxOperations(100) }.getOrElse { emptyList() }
        _pendingOutboxCount.value = operations.size
        _pendingOutboxError.value = operations.firstOrNull { !it.lastError.isNullOrBlank() }?.lastError
    }

    private fun currentConfig(): MionServerConfig = MionServerConfig(
        baseUrl = _serverUrl.value.trim(),
        apiKey = _apiKey.value.trim(),
        network = ConnectionSettings.load(prefs).toNetworkOptions(),
        deviceId = MionSyncStateStore.deviceId(prefs),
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
