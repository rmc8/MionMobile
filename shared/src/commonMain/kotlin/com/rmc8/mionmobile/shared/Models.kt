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
