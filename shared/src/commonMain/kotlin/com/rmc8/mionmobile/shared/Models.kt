package com.rmc8.mionmobile.shared

data class Podcast(
    val id: Long,
    val title: String,
    val author: String?,
    val feedUrl: String,
    val imageUrl: String?,
    val description: String?,
    val isFavorited: Boolean = false,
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
    val chaptersUrl: String? = null,
)

data class EpisodeChapter(
    val startTimeMs: Long,
    val title: String,
    val imageUrl: String? = null,
)

data class PlaybackProgress(
    val episodeId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

data class EpisodeSyncState(
    val episodeId: Long,
    val podcastFeedUrl: String,
    val episodeGuid: String,
    val episodeAudioUrl: String,
    val episodeDurationSeconds: Long,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val completed: Boolean,
)

data class BookmarkSyncState(
    val episodeGuid: String,
    val positionSeconds: Long,
    val note: String?,
    val id: Long = 0L,
    val episodeId: Long = 0L,
    val createdAt: Long = 0L,
)

data class PendingListeningEvent(
    val id: Long,
    val episodeId: Long,
    val episodeRemoteId: Long,
    val listenedSeconds: Long,
    val occurredAt: Long,
)

data class PodcastFolder(
    val id: Long,
    val name: String,
)

data class PodcastPlaybackSettings(
    val podcastId: Long,
    val speed: Float? = null,
    val skipIntroSeconds: Int? = null,
    val skipOutroSeconds: Int? = null,
)

data class ParsedEpisode(
    val guid: String,
    val title: String,
    val audioUrl: String,
    val durationSeconds: Long,
    val publishedAt: Long,
    val description: String?,
    val chaptersUrl: String? = null,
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
    val isFavorited: Boolean = false,
    val completed: Boolean = false,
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
    val isFavorited: Boolean = false,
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

data class YearReviewSummary(
    val year: Int,
    val totalSeconds: Long,
    val activeDays: Int,
    val longestStreakDays: Int,
    val completedCount: Int,
    val topPodcasts: List<PodcastListeningStat> = emptyList(),
)

data class ListeningStatsSummary(
    val totalSeconds: Long,
    val completedCount: Int,
    val streakDays: Int,
    val daily: List<DailyListening>,
    val topPodcasts: List<PodcastListeningStat>,
    val activeDays: Int = 0,
    val longestStreakDays: Int = 0,
    val hourly: List<Long> = List(24) { 0L },
    val weekdays: List<Long> = List(7) { 0L },
)

data class DownloadRecord(
    val episodeId: Long,
    val localPath: String,
    val sizeBytes: Long,
    val downloadedAt: Long,
)

data class BookmarkView(
    val bookmark: Bookmark,
    val episodeTitle: String,
    val podcastId: Long,
    val podcastTitle: String,
    val podcastImageUrl: String?,
)

data class Playlist(
    val id: Long,
    val name: String,
    val episodeCount: Int,
    val createdAt: Long,
    val remoteId: Long? = null,
)
