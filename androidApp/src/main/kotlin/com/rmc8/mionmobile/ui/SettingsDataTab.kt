package com.rmc8.mionmobile.ui

import androidx.compose.runtime.Composable
import com.rmc8.mionmobile.SettingsDataActions
import com.rmc8.mionmobile.SettingsDataState

@Composable
internal fun SettingsDataTab(
    state: SettingsDataState,
    actions: SettingsDataActions,
) {
    DataStorageSettingsSection(state = state, actions = actions)
    DataUsageSection(state = state, actions = actions)
    DataBackupSection(state = state, actions = actions)
}
