package com.rmc8.mionmobile

import android.content.Context
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionAddedPodcast
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionLibrarySyncService
import com.rmc8.mionmobile.shared.MionPairingCodec
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionServerConfig
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
            val result = client.testConnection(MionServerConfig(trimmedUrl, trimmedKey, network))
            result.onSuccess { info ->
                _connectionStatus.value = context.getString(R.string.settings_mion_connected, info.version)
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
            MionSyncRunner.sync(prefs, librarySync, config).onSuccess { report ->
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
            }
            refreshOutboxStatus()
            onLibraryChanged()
            _syncing.value = false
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

    fun saveCredentials(url: String, key: String) {
        _serverUrl.value = url
        _apiKey.value = key
        prefs.edit()
            .putString("mion-server-url", url)
            .putString("mion-api-key", key)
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
