package com.rmc8.mionmobile

import android.content.Context
import com.rmc8.mionmobile.shared.AndroidGpodderClient
import com.rmc8.mionmobile.shared.GpodderServerConfig
import com.rmc8.mionmobile.shared.GpodderSyncService
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.currentTimeMillis
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class GpodderSyncManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: LibraryRepository,
    private val onLibraryChanged: () -> Unit,
) {
    private val service = GpodderSyncService(repository, AndroidGpodderClient())
    private val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)

    private val _serverUrl = MutableStateFlow(prefs.getString(KEY_SERVER_URL, "") ?: "")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _username = MutableStateFlow(prefs.getString(KEY_USERNAME, "") ?: "")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _secret = MutableStateFlow(prefs.getString(KEY_SECRET, "") ?: "")
    val secret: StateFlow<String> = _secret.asStateFlow()

    private val _deviceId = MutableStateFlow(prefs.getString(KEY_DEVICE_ID, DEFAULT_DEVICE_ID) ?: DEFAULT_DEVICE_ID)
    val deviceId: StateFlow<String> = _deviceId.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    fun sync(baseUrl: String, username: String, secret: String, deviceId: String) {
        val trimmedUrl = baseUrl.trim()
        val trimmedUser = username.trim()
        val trimmedSecret = secret.trim()
        val trimmedDevice = deviceId.trim().ifEmpty { DEFAULT_DEVICE_ID }
        saveCredentials(trimmedUrl, trimmedUser, trimmedSecret, trimmedDevice)

        val config = GpodderServerConfig(
            baseUrl = trimmedUrl,
            username = trimmedUser,
            secret = trimmedSecret,
            deviceId = trimmedDevice,
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
        )
        if (!config.isValid) {
            _status.value = context.getString(R.string.settings_gpodder_invalid)
            return
        }
        if (_syncing.value) return
        _syncing.value = true
        _status.value = null

        scope.launch {
            val syncStartedAt = currentTimeMillis()
            val lastSyncAt = prefs.getLong(KEY_LAST_SYNC_MS, 0L)
            val known = readKnownSubscriptions()
            val result = service.sync(config, lastSyncAt, known)
            result.onSuccess { report ->
                saveKnownSubscriptions(report.knownSubscriptions)
                prefs.edit().putLong(KEY_LAST_SYNC_MS, syncStartedAt).apply()
                onLibraryChanged()
                _status.value = context.getString(
                    R.string.settings_gpodder_synced,
                    report.addedSubscriptions,
                    report.removedSubscriptions,
                    report.uploadedActions,
                    report.appliedActions,
                )
            }.onFailure { err ->
                _status.value = formatErrorMessage(context, err)
            }
            _syncing.value = false
        }
    }

    private fun saveCredentials(url: String, username: String, secret: String, deviceId: String) {
        _serverUrl.value = url
        _username.value = username
        _secret.value = secret
        _deviceId.value = deviceId
        prefs.edit()
            .putString(KEY_SERVER_URL, url)
            .putString(KEY_USERNAME, username)
            .putString(KEY_SECRET, secret)
            .putString(KEY_DEVICE_ID, deviceId)
            .apply()
    }

    private fun readKnownSubscriptions(): Set<String> =
        prefs.getString(KEY_KNOWN_SUBSCRIPTIONS, "")
            .orEmpty()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun saveKnownSubscriptions(urls: Set<String>) {
        prefs.edit()
            .putString(KEY_KNOWN_SUBSCRIPTIONS, urls.sorted().joinToString("\n"))
            .apply()
    }

    companion object {
        private const val KEY_SERVER_URL = "gpodder-server-url"
        private const val KEY_USERNAME = "gpodder-username"
        private const val KEY_SECRET = "gpodder-secret"
        private const val KEY_DEVICE_ID = "gpodder-device-id"
        private const val KEY_LAST_SYNC_MS = "gpodder-last-sync-ms"
        private const val KEY_KNOWN_SUBSCRIPTIONS = "gpodder-known-subscriptions"
        private const val DEFAULT_DEVICE_ID = "mionmobile"
    }
}
