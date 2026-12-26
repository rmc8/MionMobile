package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.BuildConfig
import com.rmc8.mionmobile.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsGeneralTab(
    themeMode: ThemeMode,
    accentColor: AccentColor,
    currentLanguage: AppLanguage,
    biometricLockEnabled: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentColor) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
) {
    val uriHandler = LocalUriHandler.current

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
    SettingsDivider()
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
                val accentLabel = stringResource(accent.labelRes)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onSelectAccent(accent) },
                        )
                        .mionLabel(accentLabel),
                    contentAlignment = Alignment.Center,
                ) {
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
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = checkTint,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    SettingsSectionHeader(stringResource(R.string.settings_security_title))
    SettingsRow(title = stringResource(R.string.settings_biometric_lock)) {
        Switch(
            checked = biometricLockEnabled,
            onCheckedChange = onToggleBiometricLock,
            modifier = Modifier.mionLabel(R.string.settings_biometric_lock),
        )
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
                text = "${BuildConfig.VERSION_NAME} · MPL-2.0",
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
