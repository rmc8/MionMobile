package com.rmc8.mionmobile

import android.content.Context
import android.content.SharedPreferences
import com.rmc8.mionmobile.shared.AndroidGpodderClient
import com.rmc8.mionmobile.shared.GpodderDevice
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
    private val client = AndroidGpodderClient()
    private val service = GpodderSyncService(repository, client)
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

    private val _devices = MutableStateFlow<List<GpodderDevice>>(emptyList())
    val devices: StateFlow<List<GpodderDevice>> = _devices.asStateFlow()

    private val _devicesLoading = MutableStateFlow(false)
    val devicesLoading: StateFlow<Boolean> = _devicesLoading.asStateFlow()

    private val _devicesStatus = MutableStateFlow<String?>(null)
    val devicesStatus: StateFlow<String?> = _devicesStatus.asStateFlow()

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
            val (subscriptionCursor, actionCursor) = migrateLegacyGpodderCursor(prefs)
            val known = readKnownSubscriptions()
            val knownFavorites = prefs.getStringSet(KEY_FAVORITES_BASELINE, emptySet())?.toSet().orEmpty()
            val pendingAdds = prefs.getStringSet(KEY_PENDING_ADDS, emptySet())?.toSet().orEmpty()
            val result = service.sync(
                config,
                lastSyncAt,
                known,
                subscriptionCursorSeconds = subscriptionCursor,
                actionCursorSeconds = actionCursor,
                knownFavorites = knownFavorites,
                pendingSubscriptionAdds = pendingAdds,
            )
            result.onSuccess { report ->
                saveKnownSubscriptions(report.knownSubscriptions)
                prefs.edit()
                    .putLong(KEY_LAST_SYNC_MS, syncStartedAt)
                    .putLong(KEY_SUBSCRIPTION_CURSOR, report.subscriptionCursorSeconds)
                    .putLong(KEY_ACTION_CURSOR, report.actionCursorSeconds)
                    .putStringSet(KEY_FAVORITES_BASELINE, report.favoriteBaseline.toSet())
                    .putStringSet(KEY_PENDING_ADDS, report.pendingSubscriptionAdds.toSet())
                    .apply()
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

    fun loadDevices(baseUrl: String, username: String, secret: String) {
        val config = GpodderServerConfig(
            baseUrl = baseUrl.trim(),
            username = username.trim(),
            secret = secret.trim(),
            deviceId = _deviceId.value,
            network = ConnectionSettings.load(prefs).toNetworkOptions(),
        )
        if (!config.isValid) {
            _devicesStatus.value = context.getString(R.string.settings_gpodder_invalid)
            return
        }
        if (_devicesLoading.value) return
        _devicesLoading.value = true
        _devicesStatus.value = null
        scope.launch {
            client.fetchDevices(config).onSuccess { devices ->
                _devices.value = devices
                _devicesStatus.value = context.getString(R.string.settings_gpodder_devices_loaded, devices.size)
            }.onFailure { err ->
                _devicesStatus.value = formatErrorMessage(context, err)
            }
            _devicesLoading.value = false
        }
    }

    fun saveDevice(baseUrl: String, username: String, secret: String, deviceId: String, caption: String) {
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
            _devicesStatus.value = context.getString(R.string.settings_gpodder_invalid)
            return
        }
        if (_devicesLoading.value) return
        _devicesLoading.value = true
        _devicesStatus.value = null
        scope.launch {
            client.saveDevice(config, caption.trim().ifEmpty { trimmedDevice }).onSuccess { saved ->
                val existing = _devices.value.filterNot { it.id == saved.id }
                _devices.value = existing + saved
                _devicesStatus.value = context.getString(R.string.settings_gpodder_device_saved)
            }.onFailure { err ->
                _devicesStatus.value = formatErrorMessage(context, err)
            }
            _devicesLoading.value = false
        }
    }

    private fun saveCredentials(url: String, username: String, secret: String, deviceId: String) {
        val credentialsChanged = url != _serverUrl.value ||
            username != _username.value ||
            secret != _secret.value
        _serverUrl.value = url
        _username.value = username
        _secret.value = secret
        _deviceId.value = deviceId
        val editor = prefs.edit()
            .putString(KEY_SERVER_URL, url)
            .putString(KEY_USERNAME, username)
            .putString(KEY_SECRET, secret)
            .putString(KEY_DEVICE_ID, deviceId)
        if (credentialsChanged) {
            editor
                .remove(KEY_SUBSCRIPTION_CURSOR)
                .remove(KEY_ACTION_CURSOR)
                .remove(KEY_FAVORITES_BASELINE)
                .remove(KEY_KNOWN_SUBSCRIPTIONS)
                .remove(KEY_LAST_SYNC_MS)
                .remove(KEY_PENDING_ADDS)
                .remove(LEGACY_SERVER_CURSOR_KEY)
        }
        editor.apply()
    }

    fun clearSyncState() {
        prefs.edit()
            .remove(KEY_SUBSCRIPTION_CURSOR)
            .remove(KEY_ACTION_CURSOR)
            .remove(KEY_FAVORITES_BASELINE)
            .remove(KEY_KNOWN_SUBSCRIPTIONS)
            .remove(KEY_LAST_SYNC_MS)
            .remove(KEY_PENDING_ADDS)
            .remove(LEGACY_SERVER_CURSOR_KEY)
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
        private const val KEY_SUBSCRIPTION_CURSOR = "gpodder-subscription-cursor"
        private const val KEY_ACTION_CURSOR = "gpodder-action-cursor"
        private const val KEY_FAVORITES_BASELINE = "gpodder-favorites-baseline"
        private const val KEY_KNOWN_SUBSCRIPTIONS = "gpodder-known-subscriptions"
        private const val KEY_PENDING_ADDS = "gpodder-pending-subscription-adds"
        private const val DEFAULT_DEVICE_ID = "mionmobile"
        internal const val LEGACY_SERVER_CURSOR_KEY = "gpodder-server-cursor"
    }
}

internal fun migrateLegacyGpodderCursor(prefs: SharedPreferences): Pair<Long, Long> {
    val subscriptionKey = "gpodder-subscription-cursor"
    val actionKey = "gpodder-action-cursor"
    if (!prefs.contains(subscriptionKey) && !prefs.contains(actionKey)) {
        val legacy = prefs.getLong(GpodderSyncManager.LEGACY_SERVER_CURSOR_KEY, 0L)
        if (legacy > 0L) {
            prefs.edit()
                .putLong(subscriptionKey, legacy)
                .putLong(actionKey, legacy)
                .remove(GpodderSyncManager.LEGACY_SERVER_CURSOR_KEY)
                .apply()
            return legacy to legacy
        }
    }
    return prefs.getLong(subscriptionKey, 0L) to prefs.getLong(actionKey, 0L)
}
