package com.rmc8.mionmobile.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.Podcast

private const val PREFS_NAME = "mion_prefs"
private const val PODCASTS_VIEW_KEY = "mion-podcasts-view"

private enum class PodcastsViewMode(val storageValue: String) {
    LIST("list"),
    GRID("grid"),
    ;

    companion object {
        fun fromStorage(value: String?): PodcastsViewMode =
            entries.firstOrNull { it.storageValue == value } ?: LIST
    }
}

@Composable
internal fun SubscriptionsScreen(
    podcasts: List<Podcast>,
    contentPadding: PaddingValues,
    onOpenPodcast: (Podcast) -> Unit,
    onOpenDiscover: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var viewMode by remember {
        mutableStateOf(PodcastsViewMode.fromStorage(prefs.getString(PODCASTS_VIEW_KEY, null)))
    }
    var favoritesOnly by remember { mutableStateOf(false) }
    val displayedPodcasts = remember(podcasts, favoritesOnly) {
        if (favoritesOnly) podcasts.filter { it.isFavorited } else podcasts
    }

    fun selectViewMode(mode: PodcastsViewMode) {
        viewMode = mode
        prefs.edit().putString(PODCASTS_VIEW_KEY, mode.storageValue).apply()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.subscriptions_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    onClick = { favoritesOnly = !favoritesOnly },
                    shape = RoundedCornerShape(8.dp),
                    color = if (favoritesOnly) MaterialTheme.colorScheme.secondary else Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.height(36.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (favoritesOnly) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                            ),
                            contentDescription = null,
                            tint = if (favoritesOnly) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.favorites_filter),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (favoritesOnly) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
                ViewModeButton(
                    iconRes = R.drawable.ic_view_list,
                    contentDescription = stringResource(R.string.subscriptions_view_list),
                    selected = viewMode == PodcastsViewMode.LIST,
                    onClick = { selectViewMode(PodcastsViewMode.LIST) },
                )
                ViewModeButton(
                    iconRes = R.drawable.ic_view_grid,
                    contentDescription = stringResource(R.string.subscriptions_view_grid),
                    selected = viewMode == PodcastsViewMode.GRID,
                    onClick = { selectViewMode(PodcastsViewMode.GRID) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (displayedPodcasts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        if (favoritesOnly) R.string.favorites_empty_podcasts else R.string.subscriptions_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!favoritesOnly) {
                    OutlinedButton(
                        onClick = onOpenDiscover,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(stringResource(R.string.recent_find_podcasts))
                    }
                }
            }
        } else if (viewMode == PodcastsViewMode.LIST) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsIndexed(
                    items = displayedPodcasts,
                    key = { _, podcast -> podcast.id },
                    contentType = { _, _ -> "podcast_row" },
                ) { index, podcast ->
                    PodcastListRow(
                        podcast = podcast,
                        onClick = { onOpenPodcast(podcast) },
                    )
                    if (index < displayedPodcasts.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item(contentType = "footer") { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 16.dp + contentPadding.calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                gridItems(
                    items = displayedPodcasts,
                    key = { it.id },
                    contentType = { "podcast_tile" },
                ) { podcast ->
                    PodcastGridTile(
                        podcast = podcast,
                        onClick = { onOpenPodcast(podcast) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeButton(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PodcastListRow(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastArtwork(
            url = podcast.imageUrl,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (podcast.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            podcast.author?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PodcastGridTile(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PodcastArtwork(
            url = podcast.imageUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (podcast.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            podcast.author?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
