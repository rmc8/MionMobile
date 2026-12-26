package com.rmc8.mionmobile.ui

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.rmc8.mionmobile.SettingsSyncActions
import com.rmc8.mionmobile.SettingsSyncState

@Composable
internal fun SettingsSyncTab(
    state: SettingsSyncState,
    actions: SettingsSyncActions,
) {
    var serverUrlInput by remember(state.mionServerUrl) { mutableStateOf(state.mionServerUrl) }
    var apiKeyInput by remember(state.mionApiKey) { mutableStateOf(state.mionApiKey) }
    var gpodderUrlInput by remember(state.gpodderServerUrl) { mutableStateOf(state.gpodderServerUrl) }
    var gpodderUserInput by remember(state.gpodderUsername) { mutableStateOf(state.gpodderUsername) }
    var gpodderSecretInput by remember(state.gpodderSecret) { mutableStateOf(state.gpodderSecret) }
    var gpodderDeviceInput by remember(state.gpodderDeviceId) { mutableStateOf(state.gpodderDeviceId) }
    var gpodderCaptionInput by remember(state.gpodderDeviceId) { mutableStateOf(state.gpodderDeviceId) }

    SettingsMionSection(
        state = state,
        actions = actions,
        serverUrlInput = serverUrlInput,
        apiKeyInput = apiKeyInput,
        onServerUrlChange = { serverUrlInput = it },
        onApiKeyChange = { apiKeyInput = it },
        onServerDiscovered = { url -> gpodderUrlInput = url },
    )
    SettingsMionBackgroundSection(
        state = state,
        actions = actions,
        onSaveCredentials = { actions.onSaveMionCredentials(serverUrlInput, apiKeyInput) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    SettingsGpodderSection(
        state = state,
        actions = actions,
        urlInput = gpodderUrlInput,
        userInput = gpodderUserInput,
        secretInput = gpodderSecretInput,
        deviceInput = gpodderDeviceInput,
        captionInput = gpodderCaptionInput,
        onUrlChange = { gpodderUrlInput = it },
        onUserChange = { gpodderUserInput = it },
        onSecretChange = { gpodderSecretInput = it },
        onDeviceChange = { gpodderDeviceInput = it },
        onCaptionChange = { gpodderCaptionInput = it },
    )
    SettingsGpodderBackgroundSection(state = state, actions = actions)
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SettingsConnectionSection(
        connectionSettings = state.connectionSettings,
        onUpdateConnectionSettings = actions.onUpdateConnectionSettings,
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    SettingsBackgroundStatusSection(backgroundStatuses = state.backgroundStatuses)
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
