package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.ListeningStatsSummary
import java.util.Locale

@Composable
fun StatsScreen(
    libraryStats: LibraryStats,
    listeningStats: ListeningStatsSummary,
    contentPadding: PaddingValues,
    onOpenPodcast: (Long) -> Unit,
) {
    val maxDaySeconds = listeningStats.daily.maxOfOrNull { it.totalSeconds }?.coerceAtLeast(1L) ?: 1L
    val maxPodcastSeconds = listeningStats.topPodcasts.maxOfOrNull { it.totalSeconds }?.coerceAtLeast(1L) ?: 1L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 16.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Summary metrics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SummaryMetric(
                label = stringResource(R.string.stats_total_time),
                value = formatStatsDuration(listeningStats.totalSeconds),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = stringResource(R.string.stats_completed),
                value = listeningStats.completedCount.toString(),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = stringResource(R.string.stats_streak),
                value = stringResource(R.string.stats_days, listeningStats.streakDays),
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SummaryMetric(
                label = stringResource(R.string.common_podcasts_label),
                value = libraryStats.podcastCount.toString(),
            )
            SummaryMetric(
                label = stringResource(R.string.common_episodes_label),
                value = libraryStats.episodeCount.toString(),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // 12-week heatmap
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.stats_heatmap_title),
                style = MaterialTheme.typography.labelLarge,
            )
            val weeks = listeningStats.daily.chunked(7)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                weeks.forEach { week ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        week.forEach { day ->
                            val ratio = day.totalSeconds.toFloat() / maxDaySeconds.toFloat()
                            val cellColor = when {
                                day.totalSeconds <= 0L -> MaterialTheme.colorScheme.secondary
                                ratio < 0.25f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                ratio < 0.5f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                ratio < 0.75f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(cellColor),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Top shows
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.stats_top_shows),
                style = MaterialTheme.typography.labelLarge,
            )
            if (listeningStats.topPodcasts.isEmpty()) {
                Text(
                    text = stringResource(R.string.empty_stats_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                listeningStats.topPodcasts.forEach { stat ->
                    val ratio = (stat.totalSeconds.toFloat() / maxPodcastSeconds.toFloat()).coerceIn(0.04f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPodcast(stat.podcastId) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PodcastArtwork(
                            url = stat.podcastImageUrl,
                            contentDescription = stat.podcastTitle,
                            modifier = Modifier.size(40.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stat.podcastTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatStatsDuration(stat.totalSeconds),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.secondary),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

private fun formatStatsDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val isJa = Locale.getDefault().language == "ja"
    return if (isJa) {
        if (h > 0) "${h}時間${m}分" else "${m}分"
    } else {
        if (h > 0) "${h}h ${m}m" else "${m}m"
    }
}
