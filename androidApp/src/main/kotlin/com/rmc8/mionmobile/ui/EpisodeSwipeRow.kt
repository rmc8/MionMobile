package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import kotlinx.coroutines.launch

/**
 * Configurable snap-back swipe actions for episode rows.
 */
@Composable
internal fun EpisodeSwipeRow(
    completed: Boolean,
    isFavorited: Boolean,
    rightAction: SwipeAction,
    leftAction: SwipeAction,
    onEnqueue: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (rightAction == SwipeAction.NONE && leftAction == SwipeAction.NONE) {
        content()
        return
    }

    val haptic = LocalHapticFeedback.current
    val currentOnEnqueue = rememberUpdatedState(onEnqueue)
    val currentOnPlayNext = rememberUpdatedState(onPlayNext)
    val currentOnToggleFavorite = rememberUpdatedState(onToggleFavorite)
    val currentOnToggleCompleted = rememberUpdatedState(onToggleCompleted)

    fun trigger(action: SwipeAction) {
        if (action == SwipeAction.NONE) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (action) {
            SwipeAction.QUEUE -> currentOnEnqueue.value()
            SwipeAction.PLAY_NEXT -> currentOnPlayNext.value()
            SwipeAction.FAVORITE -> currentOnToggleFavorite.value()
            SwipeAction.MARK_PLAYED -> currentOnToggleCompleted.value()
            SwipeAction.NONE -> Unit
        }
    }

    val scope = rememberCoroutineScope()
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.35f },
    )
    val dismissHandler = rememberUpdatedState<(SwipeToDismissBoxValue) -> Unit>(
        newValue = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> trigger(rightAction)
                SwipeToDismissBoxValue.EndToStart -> trigger(leftAction)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { runCatching { dismissState.reset() } }
            Unit
        },
    )
    val onDismiss = remember {
        { value: SwipeToDismissBoxValue -> dismissHandler.value(value) }
    }

    SwipeToDismissBox(
        state = dismissState,
        onDismiss = onDismiss,
        enableDismissFromStartToEnd = rightAction != SwipeAction.NONE,
        enableDismissFromEndToStart = leftAction != SwipeAction.NONE,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val isStartToEnd = direction == SwipeToDismissBoxValue.StartToEnd
            val isEndToStart = direction == SwipeToDismissBoxValue.EndToStart
            val activeAction = when {
                isStartToEnd -> rightAction
                isEndToStart -> leftAction
                else -> SwipeAction.NONE
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (activeAction != SwipeAction.NONE) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.background
                        },
                    )
                    .padding(horizontal = 20.dp),
                horizontalArrangement = if (isEndToStart) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (activeAction != SwipeAction.NONE) {
                    val iconRes = when (activeAction) {
                        SwipeAction.QUEUE -> R.drawable.ic_list_plus
                        SwipeAction.PLAY_NEXT -> R.drawable.ic_list_start
                        SwipeAction.FAVORITE -> if (isFavorited) R.drawable.ic_heart else R.drawable.ic_heart_filled
                        SwipeAction.MARK_PLAYED -> R.drawable.ic_check
                        SwipeAction.NONE -> R.drawable.ic_check
                    }
                    val labelRes = when (activeAction) {
                        SwipeAction.QUEUE -> R.string.queue_add
                        SwipeAction.PLAY_NEXT -> R.string.action_play_next
                        SwipeAction.FAVORITE -> if (isFavorited) R.string.favorite_remove else R.string.favorite_add
                        SwipeAction.MARK_PLAYED -> if (completed) R.string.episode_mark_unplayed else R.string.episode_mark_completed
                        SwipeAction.NONE -> R.string.swipe_none
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isStartToEnd) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondary,
                        )
                        if (isEndToStart) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        },
        content = { content() },
    )
}
