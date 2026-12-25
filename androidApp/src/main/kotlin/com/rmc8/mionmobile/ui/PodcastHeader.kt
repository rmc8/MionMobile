package com.rmc8.mionmobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Podcast

@Composable
internal fun PodcastHeader(
    podcast: Podcast,
    episodeCount: Int,
    refreshing: Boolean,
    descriptionExpanded: Boolean,
    onToggleDescription: () -> Unit,
    onTogglePodcastFavorite: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPlaybackSettings: () -> Unit,
    onOpenMetaSettings: () -> Unit,
    onOpenUnsubscribe: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            PodcastArtwork(
                url = podcast.imageUrl,
                contentDescription = podcast.title,
                modifier = Modifier.size(84.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                podcast.author?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = stringResource(R.string.common_episode_count, episodeCount),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    PodcastHeaderActions(
                        podcast = podcast,
                        refreshing = refreshing,
                        onTogglePodcastFavorite = onTogglePodcastFavorite,
                        onRefresh = onRefresh,
                        onOpenPlaybackSettings = onOpenPlaybackSettings,
                        onOpenMetaSettings = onOpenMetaSettings,
                        onOpenUnsubscribe = onOpenUnsubscribe,
                    )
                }
            }
        }

        podcast.description?.takeIf { it.isNotBlank() }?.let { desc ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (desc.length > 140 || desc.contains('\n')) {
                    Text(
                        text = stringResource(if (descriptionExpanded) R.string.podcast_show_less else R.string.podcast_show_more),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.clickable { onToggleDescription() },
                    )
                }
            }
        }
    }
}
