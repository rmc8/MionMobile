package com.rmc8.mionmobile.ui

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.ListeningStatsSummary
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.YearReviewSummary
import java.text.NumberFormat
import java.util.Locale

private val WEEKDAY_LABELS_JA = listOf("月", "火", "水", "木", "金", "土", "日")
private val WEEKDAY_FULL_JA = listOf("月曜", "火曜", "水曜", "木曜", "金曜", "土曜", "日曜")
private val WEEKDAY_LABELS_EN = listOf("M", "T", "W", "T", "F", "S", "S")
private val WEEKDAY_FULL_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
internal const val DAY_MS = 86_400_000L

@Composable
fun StatsScreen(
    libraryStats: LibraryStats,
    listeningStats: ListeningStatsSummary,
    mionStats: MionStatsOverview? = null,
    mionStatsLoading: Boolean = false,
    mionStatsError: String? = null,
    yearReview: YearReviewSummary? = null,
    contentPadding: PaddingValues,
    onOpenPodcast: (Long) -> Unit,
) {
    val maxDaySeconds = listeningStats.daily.maxOfOrNull { it.totalSeconds }?.coerceAtLeast(1L) ?: 1L
    val maxPodcastSeconds = listeningStats.topPodcasts.maxOfOrNull { it.totalSeconds }?.coerceAtLeast(1L) ?: 1L
    val avgDailySeconds = if (listeningStats.activeDays > 0) {
        listeningStats.totalSeconds / listeningStats.activeDays
    } else {
        0L
    }
    val isJa = LocalConfiguration.current.locales[0].language == "ja"
    val weekdayLabels = if (isJa) WEEKDAY_LABELS_JA else WEEKDAY_LABELS_EN
    val weekdayFull = if (isJa) WEEKDAY_FULL_JA else WEEKDAY_FULL_EN
    var selectedHeatmapDayIdx by remember { mutableStateOf<Int?>(null) }
    val todayMs = remember { System.currentTimeMillis() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 16.dp,
                bottom = contentPadding.calculateBottomPadding() + 28.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        StatsHeaderRow(libraryStats = libraryStats, listeningStats = listeningStats)
        StatsSummaryMetrics(listeningStats = listeningStats, avgDailySeconds = avgDailySeconds)

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        val last7 = listeningStats.daily.takeLast(7).map { it.totalSeconds }
        if (last7.isNotEmpty()) {
            val labels7 = List(last7.size) { i ->
                val daysAgo = last7.lastIndex - i
                if (daysAgo == 0) (if (isJa) "今日" else "Now") else "-$daysAgo"
            }
            val detailLabels7 = List(last7.size) { i ->
                val daysAgo = last7.lastIndex - i
                val dateStr = formatDate(todayMs - daysAgo * DAY_MS).orEmpty()
                if (daysAgo == 0 && isJa) "今日 ($dateStr)" else dateStr
            }
            BarChartSection(
                title = stringResource(R.string.stats_last_7_days),
                values = last7,
                labels = labels7,
                detailLabels = detailLabels7,
                barHeight = 76.dp,
                barSpacing = 14.dp,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }

        ListeningHeatmapSection(
            daily = listeningStats.daily,
            selectedDayIdx = selectedHeatmapDayIdx,
            onSelectDay = { selectedHeatmapDayIdx = it },
            maxDaySeconds = maxDaySeconds,
            todayMs = todayMs,
            isJa = isJa,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (listeningStats.hourly.size == 24) {
            BarChartSection(
                title = stringResource(R.string.stats_by_hour),
                values = listeningStats.hourly,
                labels = List(24) { h -> if (h % 6 == 0) h.toString() else "" },
                detailLabels = List(24) { h -> if (isJa) "${h}時台" else "$h:00" },
                barHeight = 56.dp,
                barSpacing = 3.dp,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }

        if (listeningStats.weekdays.size == 7) {
            BarChartSection(
                title = stringResource(R.string.stats_by_weekday),
                values = listeningStats.weekdays,
                labels = weekdayLabels,
                detailLabels = weekdayFull,
                barHeight = 56.dp,
                barSpacing = 14.dp,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }

        yearReview?.let { review ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            YearReviewSection(review)
        }

        if (mionStatsLoading || mionStatsError != null || mionStats != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            MionStatsSection(
                mionStats = mionStats,
                loading = mionStatsLoading,
                error = mionStatsError,
            )
        }

        TopShowsSection(
            topPodcasts = listeningStats.topPodcasts,
            maxPodcastSeconds = maxPodcastSeconds,
            onOpenPodcast = onOpenPodcast,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StatsHeaderRow(
    libraryStats: LibraryStats,
    listeningStats: ListeningStatsSummary,
) {
    val numFmt = NumberFormat.getIntegerInstance()
    val context = LocalContext.current
    val shareDescription = stringResource(R.string.common_share)
    val shareTotalLabel = stringResource(R.string.stats_total_time)
    val shareCompletedLabel = stringResource(R.string.stats_completed)
    val shareStreakLabel = stringResource(R.string.stats_streak)
    val shareDaysLabel = stringResource(R.string.stats_days, listeningStats.streakDays)
    val shareTopLabel = stringResource(R.string.stats_top_shows)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "${numFmt.format(libraryStats.podcastCount)} ${stringResource(R.string.common_podcasts_label)}  ·  ${numFmt.format(libraryStats.episodeCount)} ${stringResource(R.string.common_episodes_label)}",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = {
                val lines = buildString {
                    append("MionMobile\n")
                    append("$shareTotalLabel: ${formatStatsDuration(listeningStats.totalSeconds)}\n")
                    append("$shareCompletedLabel: ${numFmt.format(listeningStats.completedCount)}\n")
                    append("$shareStreakLabel: $shareDaysLabel\n")
                    if (listeningStats.topPodcasts.isNotEmpty()) {
                        append("$shareTopLabel: ")
                        append(listeningStats.topPodcasts.take(3).joinToString(", ") { it.podcastTitle })
                    }
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, lines)
                }
                context.startActivity(Intent.createChooser(send, null))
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
}

@Composable
private fun StatsSummaryMetrics(
    listeningStats: ListeningStatsSummary,
    avgDailySeconds: Long,
) {
    val numFmt = NumberFormat.getIntegerInstance()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            SummaryMetric(
                label = stringResource(R.string.stats_total_time),
                value = formatStatsDuration(listeningStats.totalSeconds),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = stringResource(R.string.stats_completed),
                value = numFmt.format(listeningStats.completedCount),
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            SummaryMetric(
                label = stringResource(R.string.stats_active_days),
                value = stringResource(R.string.stats_days, listeningStats.activeDays),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = stringResource(R.string.stats_longest_streak),
                value = stringResource(R.string.stats_days, listeningStats.longestStreakDays),
                modifier = Modifier.weight(1f),
            )
            SummaryMetric(
                label = stringResource(R.string.stats_daily_avg),
                value = formatStatsDuration(avgDailySeconds),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BarChartSection(
    title: String,
    values: List<Long>,
    labels: List<String>,
    detailLabels: List<String>,
    barHeight: Dp,
    barSpacing: Dp,
) {
    val maxVal = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    var selectedIdx by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
            )
            selectedIdx?.let { idx ->
                val v = values.getOrNull(idx) ?: 0L
                val lbl = detailLabels.getOrNull(idx).orEmpty()
                Text(
                    text = "$lbl · ${formatStatsDuration(v)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
            horizontalArrangement = Arrangement.spacedBy(barSpacing),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEachIndexed { idx, v ->
                val isSelected = selectedIdx == idx
                val fraction = if (v > 0L) (v.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f) else 0.04f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(barHeight)
                        .clickable { selectedIdx = if (isSelected) null else idx },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(barHeight * fraction)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                when {
                                    v > 0L && (selectedIdx == null || isSelected) -> MaterialTheme.colorScheme.primary
                                    v > 0L -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    isSelected -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.secondary
                                },
                            ),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(barSpacing),
        ) {
            labels.forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFeatureSettings = "tnum",
                lineHeight = 28.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                lineHeight = 16.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

internal fun formatStatsDuration(seconds: Long): String {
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
