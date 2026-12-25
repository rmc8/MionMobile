package com.rmc8.mionmobile.shared

data class Podcast(
    val id: Long,
    val title: String,
    val author: String?,
    val feedUrl: String,
    val imageUrl: String?,
    val description: String?,
)

data class Episode(
    val id: Long,
    val podcastId: Long,
    val guid: String,
    val title: String,
    val audioUrl: String,
    val durationSeconds: Long,
    val publishedAt: Long,
    val description: String?,
)

data class PlaybackProgress(
    val episodeId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

data class ParsedEpisode(
    val guid: String,
    val title: String,
    val audioUrl: String,
    val durationSeconds: Long,
    val publishedAt: Long,
    val description: String?,
)

data class ParsedFeed(
    val title: String,
    val author: String?,
    val description: String?,
    val imageUrl: String?,
    val episodes: List<ParsedEpisode>,
)

data class LibraryStats(
    val podcastCount: Int,
    val episodeCount: Int,
)

data class RecentEpisode(
    val episode: Episode,
    val podcastTitle: String,
    val podcastImageUrl: String?,
)

data class DirectoryPodcast(
    val id: String,
    val title: String,
    val author: String?,
    val rssUrl: String?,
    val imageUrl: String?,
    val genre: String?,
    val rank: Int? = null,
    val episodeCount: Int? = null,
)

data class SearchPodcastsResult(
    val results: List<DirectoryPodcast>,
    val page: Int,
    val hasMore: Boolean,
)

data class QueueItemView(
    val episode: Episode,
    val podcastTitle: String,
    val podcastImageUrl: String?,
    val positionMs: Long,
    val remainingSeconds: Long,
)

data class EpisodeView(
    val episode: Episode,
    val podcastTitle: String,
    val podcastImageUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAt: Long,
)

data class Bookmark(
    val id: Long,
    val episodeId: Long,
    val positionSeconds: Long,
    val note: String?,
    val createdAt: Long,
)

data class DailyListening(
    val dayIndex: Int,
    val totalSeconds: Long,
)

data class PodcastListeningStat(
    val podcastId: Long,
    val podcastTitle: String,
    val podcastImageUrl: String?,
    val totalSeconds: Long,
)

data class ListeningStatsSummary(
    val totalSeconds: Long,
    val completedCount: Int,
    val streakDays: Int,
    val daily: List<DailyListening>,
    val topPodcasts: List<PodcastListeningStat>,
)
