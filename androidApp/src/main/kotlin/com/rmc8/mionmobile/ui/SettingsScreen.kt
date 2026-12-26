package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.SettingsUiActions
import com.rmc8.mionmobile.SettingsUiState

@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsUiActions,
    contentPadding: PaddingValues,
) {
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        SettingsTabSelector(
            selectedTab = selectedTab,
            onSelect = { selectedTab = it },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            when (selectedTab) {
                SettingsTab.GENERAL -> SettingsGeneralTab(
                    themeMode = state.themeMode,
                    accentColor = state.accentColor,
                    currentLanguage = state.currentLanguage,
                    biometricLockEnabled = state.biometricLockEnabled,
                    onSelectTheme = actions.onSelectTheme,
                    onSelectAccent = actions.onSelectAccent,
                    onSelectLanguage = actions.onSelectLanguage,
                    onToggleBiometricLock = actions.onToggleBiometricLock,
                )

                SettingsTab.PLAYBACK -> SettingsPlaybackTab(
                    playbackSettings = state.playbackSettings,
                    autoPlay = state.autoPlay,
                    onUpdatePlaybackSettings = actions.onUpdatePlaybackSettings,
                    onToggleAutoPlay = actions.onToggleAutoPlay,
                )

                SettingsTab.DATA -> SettingsDataTab(
                    state = state.data,
                    actions = actions.data,
                )

                SettingsTab.SYNC -> SettingsSyncTab(
                    state = state.sync,
                    actions = actions.sync,
                )
            }
        }
    }
}
