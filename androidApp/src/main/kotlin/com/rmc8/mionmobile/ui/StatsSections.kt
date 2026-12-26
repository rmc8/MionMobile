package com.rmc8.mionmobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.DailyListening
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.PodcastListeningStat
import com.rmc8.mionmobile.shared.YearReviewSummary
import java.text.NumberFormat

@Composable
internal fun ListeningHeatmapSection(
    daily: List<DailyListening>,
    selectedDayIdx: Int?,
    onSelectDay: (Int?) -> Unit,
    maxDaySeconds: Long,
    todayMs: Long,
    isJa: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.stats_heatmap_title),
                style = MaterialTheme.typography.labelLarge,
            )
            selectedDayIdx?.let { idx ->
                val day = daily.getOrNull(idx)
                if (day != null) {
                    val daysAgo = (daily.lastIndex - idx).coerceAtLeast(0)
                    val dateStr = formatDate(todayMs - daysAgo * DAY_MS).orEmpty()
                    Text(
                        text = "$dateStr · ${formatStatsDuration(day.totalSeconds)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
        val weeks = daily.chunked(7)
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            weeks.forEachIndexed { wIdx, week ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    week.forEachIndexed { dIdx, day ->
                        val globalIdx = wIdx * 7 + dIdx
                        val isSelected = selectedDayIdx == globalIdx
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
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cellColor)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            shape = RoundedCornerShape(4.dp),
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    onSelectDay(if (isSelected) null else globalIdx)
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun YearReviewSection(review: YearReviewSummary) {
    val context = LocalContext.current
    val numFmt = NumberFormat.getIntegerInstance()
    val shareDescription = stringResource(R.string.common_share)
    val shareTotalLabel = stringResource(R.string.stats_total_time)
    val shareTopLabel = stringResource(R.string.stats_top_shows)
    val activeDaysLabel = stringResource(R.string.stats_active_days)
    val longestStreakLabel = stringResource(R.string.stats_longest_streak)
    val streakValue = stringResource(R.string.stats_days, review.longestStreakDays)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = review.year.toString(),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(
                onClick = {
                    shareYearReview(
                        context = context,
                        review = review,
                        totalLabel = shareTotalLabel,
                        activeDaysLabel = activeDaysLabel,
                        longestStreakLabel = longestStreakLabel,
                        streakValue = streakValue,
                        topLabel = shareTopLabel,
                    )
                },
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = shareDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            SummaryMetric(
                label = shareTotalLabel,
                value = formatStatsDuration(review.totalSeconds),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = activeDaysLabel,
                value = numFmt.format(review.activeDays),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = longestStreakLabel,
                value = stringResource(R.string.stats_days, review.longestStreakDays),
                modifier = Modifier.weight(1f),
            )
        }
        if (review.topPodcasts.isNotEmpty()) {
            Text(
                text = shareTopLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            review.topPodcasts.take(3).forEach { stat ->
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
            }
        }
    }
}

@Composable
internal fun MionStatsSection(
    mionStats: MionStatsOverview?,
    loading: Boolean,
    error: String?,
) {
    if (!loading && error == null && mionStats == null) return
    val numFmt = NumberFormat.getIntegerInstance()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Mion (Web)",
            style = MaterialTheme.typography.labelLarge,
        )
        when {
            loading -> Text(
                text = stringResource(R.string.common_processing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            error != null -> Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            mionStats != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    SummaryMetric(
                        label = stringResource(R.string.stats_total_time),
                        value = formatStatsDuration(mionStats.totalSeconds),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryMetric(
                        label = stringResource(R.string.stats_mion_sessions),
                        value = numFmt.format(mionStats.sessionCount),
                        modifier = Modifier.weight(1f),
                    )
                }
                val savedSeconds = mionStats.speedSavedSeconds + mionStats.skipSavedSeconds
                if (savedSeconds > 0L) {
                    Text(
                        text = "${stringResource(R.string.stats_mion_saved)}: ${formatStatsDuration(savedSeconds)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (mionStats.topPodcasts.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.stats_top_shows),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    mionStats.topPodcasts.forEach { stat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stat.title,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatStatsDuration(stat.seconds),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TopShowsSection(
    topPodcasts: List<PodcastListeningStat>,
    maxPodcastSeconds: Long,
    onOpenPodcast: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.stats_top_shows),
            style = MaterialTheme.typography.labelLarge,
        )
        if (topPodcasts.isEmpty()) {
            Text(
                text = stringResource(R.string.empty_stats_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            topPodcasts.forEach { stat ->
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
}
