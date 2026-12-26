package com.rmc8.mionmobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.rmc8.mionmobile.R

private val SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@Composable
internal fun PlayerEmptyContent(
    onDismiss: () -> Unit,
    onOpenNewEpisodes: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.player_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.player_empty_description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(
            onClick = {
                onDismiss()
                onOpenNewEpisodes()
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text(stringResource(R.string.player_open_new))
        }
    }
}

@Composable
internal fun PlayerHeader(
    isVideo: Boolean,
    onDismiss: () -> Unit,
    onEnterPip: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.common_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.player_now_playing),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Center),
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AndroidView(
                factory = { context ->
                    val themed = android.view.ContextThemeWrapper(context, R.style.Theme_MionMobile)
                    val minSize = (48 * context.resources.displayMetrics.density).toInt()
                    MediaRouteButton(themed).also { button ->
                        button.minimumWidth = minSize
                        button.minimumHeight = minSize
                        CastButtonFactory.setUpMediaRouteButton(themed, button)
                    }
                },
                modifier = Modifier.size(48.dp),
            )
            if (isVideo && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                TextButton(onClick = onEnterPip) {
                    Text("PiP")
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    markers: List<Long> = emptyList(),
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.coerceIn(0L, safeDuration)).toFloat() / safeDuration.toFloat()
    var showRemainingTime by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val sliderState = rememberSliderState(progress)
    sliderState.value = progress
    val markerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Box(modifier = Modifier.fillMaxWidth()) {
        if (markers.isNotEmpty()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val edge = 7.dp.toPx()
                val usable = (size.width - edge * 2).coerceAtLeast(1f)
                val halfHeight = 4.dp.toPx()
                val centerY = size.height / 2f
                markers.forEach { markerMs ->
                    if (markerMs <= 0L || markerMs >= safeDuration) return@forEach
                    val x = edge + usable * (markerMs.toFloat() / safeDuration.toFloat())
                    drawLine(
                        color = markerColor,
                        start = Offset(x, centerY - halfHeight),
                        end = Offset(x, centerY + halfHeight),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Slider(
            state = sliderState,
            onValueChange = { frac -> onSeekTo((frac * safeDuration).toLong()) },
            interactionSource = interactionSource,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                )
            },
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    colors = SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline,
                    ),
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 2.dp,
                    drawStopIndicator = {},
                    modifier = Modifier.height(4.dp),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .mionLabel(R.string.player_seek_bar),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatDurationMs(positionMs),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val rightTimeLabel = if (showRemainingTime) {
            "-${formatDurationMs((durationMs - positionMs).coerceAtLeast(0L))}"
        } else {
            formatDurationMs(durationMs)
        }
        Text(
            text = rightTimeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable { showRemainingTime = !showRemainingTime }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun PlayerTransportControls(
    isPlaying: Boolean,
    hasNext: Boolean,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipBy: (Long) -> Unit,
    onSkipNext: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(
            onClick = onSkipPrevious,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous),
                contentDescription = stringResource(R.string.player_skip_previous),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(
            onClick = { onSkipBy(-skipBackSeconds * 1000L) },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_replay_15),
                contentDescription = stringResource(R.string.player_skip_back_15),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(26.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            if (isPlaying) {
                Icon(
                    painter = painterResource(R.drawable.ic_pause),
                    contentDescription = stringResource(R.string.common_pause),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.common_play),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        IconButton(
            onClick = { onSkipBy(skipForwardSeconds * 1000L) },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_forward_30),
                contentDescription = stringResource(R.string.player_skip_forward_30),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(26.dp),
            )
        }
        IconButton(
            onClick = onSkipNext,
            enabled = hasNext,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next),
                contentDescription = stringResource(R.string.player_skip_next),
                tint = if (hasNext) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.outline
                },
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
internal fun PlayerUtilityRow(
    playbackSpeed: Float,
    sleepTimerRemainingSeconds: Long?,
    sleepAtEpisodeEnd: Boolean,
    autoPlay: Boolean,
    onSetSpeed: (Float) -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit,
    onSetSleepAtEpisodeEnd: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onQuickBookmark: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerSpeedSelector(playbackSpeed = playbackSpeed, onSetSpeed = onSetSpeed)
        PlayerSleepTimerSelector(
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            sleepAtEpisodeEnd = sleepAtEpisodeEnd,
            onSetSleepTimerMinutes = onSetSleepTimerMinutes,
            onSetSleepAtEpisodeEnd = onSetSleepAtEpisodeEnd,
        )
        PlayerAutoPlayToggle(autoPlay = autoPlay, onToggleAutoPlay = onToggleAutoPlay)
        PlayerQuickBookmarkButton(onQuickBookmark = onQuickBookmark)
    }
}

@Composable
private fun PlayerSpeedSelector(playbackSpeed: Float, onSetSpeed: (Float) -> Unit) {
    var speedMenuOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { speedMenuOpen = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${formatSpeed(playbackSpeed)}x",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = speedMenuOpen,
            onDismissRequest = { speedMenuOpen = false },
            shape = RoundedCornerShape(10.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            SPEED_OPTIONS.forEach { speed ->
                val selected = kotlin.math.abs(playbackSpeed - speed) < 0.01f
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${formatSpeed(speed)}x",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        speedMenuOpen = false
                        onSetSpeed(speed)
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerSleepTimerSelector(
    sleepTimerRemainingSeconds: Long?,
    sleepAtEpisodeEnd: Boolean,
    onSetSleepTimerMinutes: (Int?) -> Unit,
    onSetSleepAtEpisodeEnd: () -> Unit,
) {
    var sleepMenuOpen by remember { mutableStateOf(false) }
    Box {
        val sleepActive = sleepTimerRemainingSeconds != null || sleepAtEpisodeEnd
        val sleepLabel = when {
            sleepAtEpisodeEnd -> stringResource(R.string.sleep_end_of_ep)
            sleepTimerRemainingSeconds != null -> formatDurationMs(sleepTimerRemainingSeconds * 1000L)
            else -> stringResource(R.string.player_sleep_timer)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (sleepActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.background,
                )
                .clickable { sleepMenuOpen = true }
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                text = sleepLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (sleepActive) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = sleepMenuOpen,
            onDismissRequest = { sleepMenuOpen = false },
            shape = RoundedCornerShape(10.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            listOf(
                null to stringResource(R.string.sleep_off),
                15 to "15m",
                30 to "30m",
                60 to "60m",
            ).forEach { (mins, label) ->
                val isSelected = mins == null && !sleepActive
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        sleepMenuOpen = false
                        onSetSleepTimerMinutes(mins)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.sleep_end_of_ep),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingIcon = if (sleepAtEpisodeEnd) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    null
                },
                onClick = {
                    sleepMenuOpen = false
                    onSetSleepAtEpisodeEnd()
                },
            )
        }
    }
}

@Composable
private fun PlayerAutoPlayToggle(autoPlay: Boolean, onToggleAutoPlay: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (autoPlay) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.background,
            )
            .clickable(onClick = onToggleAutoPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.player_auto_play),
            style = MaterialTheme.typography.labelLarge,
            color = if (autoPlay) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayerQuickBookmarkButton(onQuickBookmark: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onQuickBookmark()
        },
        modifier = Modifier.size(48.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bookmark),
            contentDescription = stringResource(R.string.player_quick_bookmark),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

internal fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()
