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
import com.rmc8.mionmobile.shared.currentTimeMillis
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
            val syncStartedAt = currentTimeMillis()
            val result = client.fetchSubscriptions(config)
            result.onSuccess { remoteList ->
                val active = remoteList.filter {
                    it.subscribed && !it.isLocal &&
                        (it.rssUrl.startsWith("http://") || it.rssUrl.startsWith("https://"))
                }
                val localByUrl = podcasts.value.associateBy { it.feedUrl }
                var added = 0
                for (remote in active) {
                    val existing = localByUrl[remote.rssUrl]
                    if (existing == null) {
                        repository.addPodcast(remote.rssUrl).onSuccess { created ->
                            added++
                            if (remote.isFavorited) {
                                repository.setPodcastFavorited(created.id, true)
                            }
                        }
                    } else if (remote.isFavorited && !existing.isFavorited) {
                        repository.setPodcastFavorited(existing.id, true)
                    }
                }
                onLibraryChanged()

                val lastLibrarySync = prefs.getLong(KEY_LIBRARY_LAST_SYNC_MS, 0L)
                val libraryResult = librarySync.sync(config, lastLibrarySync)
                libraryResult.onSuccess { report ->
                    prefs.edit().putLong(KEY_LIBRARY_LAST_SYNC_MS, syncStartedAt).apply()
                    _connectionStatus.value = context.getString(
                        R.string.settings_mion_synced_full,
                        added,
                        active.size,
                        report.uploadedProgress,
                        report.importedBookmarks,
                        report.syncedQueueItems,
                        report.syncedPlaylists,
                    )
                }.onFailure { err ->
                    val base = context.getString(R.string.settings_mion_synced, added, active.size)
                    _connectionStatus.value = "$base / ${formatErrorMessage(context, err)}"
                }
            }.onFailure { err ->
                _connectionStatus.value = formatErrorMessage(context, err)
            }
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

    private fun saveCredentials(url: String, key: String) {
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

    companion object {
        private const val KEY_LIBRARY_LAST_SYNC_MS = "mion-library-last-sync-ms"
    }
}
