package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R

private enum class SettingsTab(val labelRes: Int) {
    GENERAL(R.string.settings_tab_general),
    PLAYBACK(R.string.settings_tab_playback),
    DATA(R.string.settings_tab_data),
    SYNC(R.string.settings_tab_sync),
}

private val SPEED_CHOICES = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
private val SKIP_BACK_CHOICES = listOf(5, 10, 15, 30)
private val SKIP_FORWARD_CHOICES = listOf(10, 15, 30, 45, 60)
private val SECONDS_CHOICES = listOf(0, 15, 30, 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    accentColor: AccentColor,
    currentLanguage: AppLanguage,
    playbackSettings: PlaybackSettings,
    autoPlay: Boolean,
    downloadCount: Int,
    downloadBytes: Long,
    dbBytes: Long,
    podcastCount: Int,
    episodeCount: Int,
    mionServerUrl: String,
    mionApiKey: String,
    mionTesting: Boolean,
    mionSyncing: Boolean,
    mionConnectionStatus: String?,
    contentPadding: PaddingValues,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentColor) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onToggleAutoPlay: () -> Unit,
    onClearDownloads: () -> Unit,
    onExportOpml: () -> Unit,
    onImportOpml: () -> Unit,
    onExportSqliteBackup: () -> Unit,
    onTestMionConnection: (String, String) -> Unit,
    onSyncMionSubscriptions: (String, String) -> Unit,
    onScanMionQr: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }
    var serverUrlInput by remember(mionServerUrl) { mutableStateOf(mionServerUrl) }
    var apiKeyInput by remember(mionApiKey) { mutableStateOf(mionApiKey) }
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        // Segmented tabs matching Mion Web aesthetic
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingsTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable { selectedTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            when (selectedTab) {
                SettingsTab.GENERAL -> {
                    SettingsSectionHeader(stringResource(R.string.settings_appearance))
                    SettingsRow(title = stringResource(R.string.settings_language)) {
                        MionSelect(
                            selectedValue = currentLanguage,
                            options = AppLanguage.entries.map { lang ->
                                lang to if (lang == AppLanguage.SYSTEM) {
                                    stringResource(R.string.lang_system)
                                } else {
                                    lang.nativeLabel
                                }
                            },
                            onSelect = onSelectLanguage,
                            modifier = Modifier.width(168.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_theme)) {
                        MionSelect(
                            selectedValue = themeMode,
                            options = ThemeMode.entries.map { it to stringResource(it.labelRes) },
                            onSelect = onSelectTheme,
                            modifier = Modifier.width(148.dp),
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_accent),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AccentColor.entries.forEach { accent ->
                                val selected = accent == accentColor
                                val swatch = (if (isDark) accent.darkPrimary else accent.lightPrimary)
                                    ?: MaterialTheme.colorScheme.onBackground
                                val checkTint = if (swatch.luminance() > 0.5f) {
                                    Color(0xFF0A0A0A)
                                } else {
                                    Color(0xFFFFFFFF)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape,
                                        )
                                        .clickable { onSelectAccent(accent) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_check),
                                            contentDescription = stringResource(accent.labelRes),
                                            tint = checkTint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    SettingsSectionHeader(stringResource(R.string.settings_about))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Mion", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "0.1.0 · MPL-2.0",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { uriHandler.openUri("https://mion.rmc-8.com/") },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_website),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            OutlinedButton(
                                onClick = { uriHandler.openUri("https://github.com/rmc8/MionMobile") },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_github),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                SettingsTab.PLAYBACK -> {
                    SettingsSectionHeader(stringResource(R.string.settings_playback))
                    SettingsRow(title = stringResource(R.string.settings_default_speed)) {
                        MionSelect(
                            selectedValue = playbackSettings.defaultSpeed,
                            options = SPEED_CHOICES.map { s -> s to "${if (s % 1f == 0f) s.toInt() else s}x" },
                            onSelect = { s -> onUpdatePlaybackSettings(playbackSettings.copy(defaultSpeed = s)) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_skip_back)) {
                        MionSelect(
                            selectedValue = playbackSettings.skipBackSeconds,
                            options = SKIP_BACK_CHOICES.map { sec -> sec to "-${sec}s" },
                            onSelect = { sec -> onUpdatePlaybackSettings(playbackSettings.copy(skipBackSeconds = sec)) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_skip_forward)) {
                        MionSelect(
                            selectedValue = playbackSettings.skipForwardSeconds,
                            options = SKIP_FORWARD_CHOICES.map { sec -> sec to "+${sec}s" },
                            onSelect = { sec -> onUpdatePlaybackSettings(playbackSettings.copy(skipForwardSeconds = sec)) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_auto_complete)) {
                        MionSelect(
                            selectedValue = playbackSettings.autoCompleteRemainingSeconds,
                            options = SECONDS_CHOICES.map { sec -> sec to "${sec}s" },
                            onSelect = { sec ->
                                onUpdatePlaybackSettings(playbackSettings.copy(autoCompleteRemainingSeconds = sec))
                            },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_skip_intro)) {
                        MionSelect(
                            selectedValue = playbackSettings.skipIntroSeconds,
                            options = SECONDS_CHOICES.map { sec -> sec to "${sec}s" },
                            onSelect = { sec -> onUpdatePlaybackSettings(playbackSettings.copy(skipIntroSeconds = sec)) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_skip_outro)) {
                        MionSelect(
                            selectedValue = playbackSettings.skipOutroSeconds,
                            options = SECONDS_CHOICES.map { sec -> sec to "${sec}s" },
                            onSelect = { sec -> onUpdatePlaybackSettings(playbackSettings.copy(skipOutroSeconds = sec)) },
                            modifier = Modifier.width(120.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_swipe_right)) {
                        MionSelect(
                            selectedValue = playbackSettings.swipeRightAction,
                            options = SwipeAction.entries.map { it to stringResource(it.labelRes) },
                            onSelect = { action ->
                                onUpdatePlaybackSettings(playbackSettings.copy(swipeRightAction = action))
                            },
                            modifier = Modifier.width(148.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.settings_swipe_left)) {
                        MionSelect(
                            selectedValue = playbackSettings.swipeLeftAction,
                            options = SwipeAction.entries.map { it to stringResource(it.labelRes) },
                            onSelect = { action ->
                                onUpdatePlaybackSettings(playbackSettings.copy(swipeLeftAction = action))
                            },
                            modifier = Modifier.width(148.dp),
                        )
                    }
                    SettingsDivider()
                    SettingsRow(title = stringResource(R.string.player_auto_play)) {
                        Switch(
                            checked = autoPlay,
                            onCheckedChange = { onToggleAutoPlay() },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                SettingsTab.DATA -> {
                    SettingsSectionHeader(stringResource(R.string.settings_storage))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_downloads_usage),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${stringResource(R.string.common_episode_count, downloadCount)} · ${formatBytes(downloadBytes)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onClearDownloads,
                            enabled = downloadCount > 0,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_clear_downloads),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_db_size),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "$podcastCount · $episodeCount · ${formatBytes(dbBytes)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onExportSqliteBackup,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sqlite_backup),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    SettingsSectionHeader(stringResource(R.string.settings_backup))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_opml),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_opml_desc, podcastCount),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onImportOpml,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_import),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            OutlinedButton(
                                onClick = onExportOpml,
                                enabled = podcastCount > 0,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_export),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                SettingsTab.SYNC -> {
                    SettingsSectionHeader(stringResource(R.string.settings_mion_server))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onScanMionQr,
                            enabled = !mionTesting && !mionSyncing,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_mion_scan_qr),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = { Text(stringResource(R.string.settings_mion_url)) },
                            placeholder = { Text("https://mion.example.com") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(stringResource(R.string.settings_mion_api_key)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onTestMionConnection(serverUrlInput, apiKeyInput) },
                                enabled = !mionTesting && !mionSyncing && serverUrlInput.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (mionTesting) R.string.settings_mion_testing else R.string.settings_mion_test,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            OutlinedButton(
                                onClick = { onSyncMionSubscriptions(serverUrlInput, apiKeyInput) },
                                enabled = !mionTesting && !mionSyncing && serverUrlInput.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (mionSyncing) R.string.settings_mion_syncing else R.string.settings_mion_sync_subs,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        mionConnectionStatus?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        control()
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

private fun formatBytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
}
