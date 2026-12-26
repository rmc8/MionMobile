package com.rmc8.mionmobile.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rmc8.mionmobile.R

@Composable
internal fun SettingsPlaybackTab(
    playbackSettings: PlaybackSettings,
    autoPlay: Boolean,
    onUpdatePlaybackSettings: (PlaybackSettings) -> Unit,
    onToggleAutoPlay: () -> Unit,
) {
    val context = LocalContext.current
    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    fun ensureBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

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
            modifier = Modifier.mionLabel(R.string.player_auto_play),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_skip_silence)) {
        Switch(
            checked = playbackSettings.skipSilence,
            onCheckedChange = { enabled ->
                onUpdatePlaybackSettings(playbackSettings.copy(skipSilence = enabled))
            },
            modifier = Modifier.mionLabel(R.string.settings_skip_silence),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_volume_boost)) {
        MionSelect(
            selectedValue = playbackSettings.volumeBoostDb,
            options = listOf(0, 2, 4, 6).map { db -> db to if (db == 0) stringResource(R.string.swipe_none) else "$db dB" },
            onSelect = { db -> onUpdatePlaybackSettings(playbackSettings.copy(volumeBoostDb = db)) },
            modifier = Modifier.width(148.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_resume_rewind)) {
        MionSelect(
            selectedValue = playbackSettings.resumeRewindSeconds,
            options = listOf(0, 5, 10, 15, 30).map { sec ->
                sec to if (sec == 0) stringResource(R.string.swipe_none) else "${sec}s"
            },
            onSelect = { sec -> onUpdatePlaybackSettings(playbackSettings.copy(resumeRewindSeconds = sec)) },
            modifier = Modifier.width(148.dp),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_bt_auto_pause)) {
        Switch(
            checked = playbackSettings.bluetoothAutoPause,
            onCheckedChange = { enabled ->
                if (enabled) ensureBluetoothPermission()
                onUpdatePlaybackSettings(playbackSettings.copy(bluetoothAutoPause = enabled))
            },
            modifier = Modifier.mionLabel(R.string.settings_bt_auto_pause),
        )
    }
    SettingsDivider()
    SettingsRow(title = stringResource(R.string.settings_bt_auto_play)) {
        Switch(
            checked = playbackSettings.bluetoothAutoPlay,
            onCheckedChange = { enabled ->
                if (enabled) ensureBluetoothPermission()
                onUpdatePlaybackSettings(playbackSettings.copy(bluetoothAutoPlay = enabled))
            },
            modifier = Modifier.mionLabel(R.string.settings_bt_auto_play),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
