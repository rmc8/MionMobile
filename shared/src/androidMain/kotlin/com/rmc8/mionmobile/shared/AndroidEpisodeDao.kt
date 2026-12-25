package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidEpisodeDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun listEpisodes(podcastId: Long): List<Episode> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT id, podcast_id, guid, title, audio_url, duration_seconds, published_at, description
            FROM episodes WHERE podcast_id = ? ORDER BY published_at DESC, id DESC
            """.trimIndent(),
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Episode(
                            id = cursor.getLong(0),
                            podcastId = cursor.getLong(1),
                            guid = cursor.getString(2),
                            title = cursor.getString(3),
                            audioUrl = cursor.getString(4),
                            durationSeconds = cursor.getLong(5),
                            publishedAt = cursor.getLong(6),
                            description = cursor.getStringOrNull(7),
                        ),
                    )
                }
            }
        }
    }

    suspend fun listRecentEpisodes(limit: Int, offset: Int): List<RecentEpisode> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url, e.is_favorited, COALESCE(pp.completed, 0)
            FROM episodes e
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            ORDER BY e.published_at DESC, e.id DESC
            LIMIT ? OFFSET ?
            """.trimIndent(),
            arrayOf(limit.toString(), offset.coerceAtLeast(0).toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        RecentEpisode(
                            episode = Episode(
                                id = cursor.getLong(0),
                                podcastId = cursor.getLong(1),
                                guid = cursor.getString(2),
                                title = cursor.getString(3),
                                audioUrl = cursor.getString(4),
                                durationSeconds = cursor.getLong(5),
                                publishedAt = cursor.getLong(6),
                                description = cursor.getStringOrNull(7),
                            ),
                            podcastTitle = cursor.getString(8),
                            podcastImageUrl = cursor.getStringOrNull(9),
                            isFavorited = cursor.getInt(10) != 0,
                            completed = cursor.getInt(11) != 0,
                        ),
                    )
                }
            }
        }
    }

    suspend fun countEpisodes(): Int = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT COUNT(*) FROM episodes", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    suspend fun getProgress(episodeId: Long): PlaybackProgress? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT episode_id, position_ms, duration_ms, updated_at FROM playback_progress WHERE episode_id = ?",
            arrayOf(episodeId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                PlaybackProgress(
                    episodeId = cursor.getLong(0),
                    positionMs = cursor.getLong(1),
                    durationMs = cursor.getLong(2),
                    updatedAt = cursor.getLong(3),
                )
            } else {
                null
            }
        }
    }

    suspend fun saveProgress(
        progress: PlaybackProgress,
        autoCompleteThresholdMs: Long,
    ) = withContext(Dispatchers.IO) {
        val existingCompleted = db.rawQuery(
            "SELECT completed FROM playback_progress WHERE episode_id = ?",
            arrayOf(progress.episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) != 0 else false }

        val reachedEnd = progress.durationMs > 0L && (
            progress.positionMs >= progress.durationMs - autoCompleteThresholdMs ||
                progress.positionMs >= (progress.durationMs * 98L) / 100L
            )
        val completed = existingCompleted || reachedEnd

        val values = ContentValues().apply {
            put("episode_id", progress.episodeId)
            put("position_ms", progress.positionMs)
            put("duration_ms", progress.durationMs)
            put("updated_at", progress.updatedAt)
            put("completed", if (completed) 1 else 0)
        }
        db.insertWithOnConflict("playback_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun listEpisodeSyncStates(sinceMs: Long): List<EpisodeSyncState> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.id, p.feed_url, e.guid, e.audio_url, e.duration_seconds,
                   pp.position_ms, pp.duration_ms, pp.updated_at, pp.completed
            FROM playback_progress pp
            INNER JOIN episodes e ON e.id = pp.episode_id
            INNER JOIN podcasts p ON p.id = e.podcast_id
            WHERE pp.updated_at >= ?
            ORDER BY pp.updated_at ASC
            """.trimIndent(),
            arrayOf(sinceMs.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        EpisodeSyncState(
                            episodeId = cursor.getLong(0),
                            podcastFeedUrl = cursor.getString(1),
                            episodeGuid = cursor.getString(2),
                            episodeAudioUrl = cursor.getString(3),
                            episodeDurationSeconds = cursor.getLong(4),
                            positionMs = cursor.getLong(5),
                            durationMs = cursor.getLong(6),
                            updatedAt = cursor.getLong(7),
                            completed = cursor.getInt(8) != 0,
                        ),
                    )
                }
            }
        }
    }

    suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long? =
        withContext(Dispatchers.IO) {
            db.rawQuery(
                """
                SELECT e.id
                FROM episodes e
                INNER JOIN podcasts p ON p.id = e.podcast_id
                WHERE p.feed_url = ? AND e.audio_url = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(podcastFeedUrl.trim(), episodeAudioUrl.trim()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
        }

    suspend fun applyRemoteProgress(
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
        observedAtMs: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val existing = db.rawQuery(
            "SELECT updated_at, completed FROM playback_progress WHERE episode_id = ?",
            arrayOf(episodeId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to (cursor.getInt(1) != 0) else null
        }
        if (existing != null && existing.first >= observedAtMs) return@withContext false

        val reachedEnd = durationMs > 0L && positionMs >= durationMs - 15_000L
        val nextCompleted = completed || reachedEnd
        val values = ContentValues().apply {
            put("episode_id", episodeId)
            put("position_ms", positionMs)
            put("duration_ms", durationMs)
            put("updated_at", observedAtMs)
            put("completed", if (nextCompleted) 1 else 0)
        }
        db.insertWithOnConflict("playback_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        true
    }

    suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply { put("remote_id", remoteId) }
            db.update(
                "episodes",
                values,
                "guid = ? AND podcast_id IN (SELECT id FROM podcasts WHERE feed_url = ?)",
                arrayOf(episodeGuid, podcastFeedUrl.trim()),
            )
            Unit
        }

    suspend fun getEpisodeRemoteId(episodeId: Long): Long? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT remote_id FROM episodes WHERE id = ? AND remote_id IS NOT NULL",
            arrayOf(episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id FROM episodes WHERE remote_id = ? LIMIT 1",
            arrayOf(remoteId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url,
                   COALESCE(pp.position_ms, 0), COALESCE(pp.duration_ms, 0),
                   COALESCE(pp.completed, 0), COALESCE(pp.updated_at, 0), e.is_favorited
            FROM episodes e
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            WHERE e.podcast_id = ?
            ORDER BY e.published_at DESC, e.id DESC
            """.trimIndent(),
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEpisodeView())
            }
        }
    }

    suspend fun getEpisodeView(episodeId: Long): EpisodeView? = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url,
                   COALESCE(pp.position_ms, 0), COALESCE(pp.duration_ms, 0),
                   COALESCE(pp.completed, 0), COALESCE(pp.updated_at, 0), e.is_favorited
            FROM episodes e
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            WHERE e.id = ?
            """.trimIndent(),
            arrayOf(episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toEpisodeView() else null }
    }

    suspend fun setEpisodeCompleted(
        episodeId: Long,
        completed: Boolean,
        durationMs: Long,
        updatedAt: Long,
    ) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("episode_id", episodeId)
            put("position_ms", if (completed) durationMs else 0L)
            put("duration_ms", durationMs)
            put("updated_at", updatedAt)
            put("completed", if (completed) 1 else 0)
        }
        db.insertWithOnConflict("playback_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun listHistory(limit: Int): List<EpisodeView> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url,
                   pp.position_ms, pp.duration_ms, pp.completed, pp.updated_at, e.is_favorited
            FROM playback_progress pp
            INNER JOIN episodes e ON e.id = pp.episode_id
            INNER JOIN podcasts p ON p.id = e.podcast_id
            ORDER BY pp.updated_at DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.coerceAtLeast(1).toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEpisodeView())
            }
        }
    }

    suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_favorited", if (favorited) 1 else 0) }
        db.update("episodes", values, "id = ?", arrayOf(episodeId.toString()))
        Unit
    }

    suspend fun upsertLocalEpisode(
        podcastId: Long,
        guid: String,
        title: String,
        audioUrl: String,
        durationSeconds: Long,
        publishedAt: Long,
    ): Episode = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("podcast_id", podcastId)
            put("guid", guid)
            put("title", title)
            put("audio_url", audioUrl)
            put("duration_seconds", durationSeconds)
            put("published_at", publishedAt)
        }
        db.insertWithOnConflict("episodes", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        val id = db.rawQuery(
            "SELECT id FROM episodes WHERE podcast_id = ? AND guid = ?",
            arrayOf(podcastId.toString(), guid),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
        Episode(
            id = id,
            podcastId = podcastId,
            guid = guid,
            title = title,
            audioUrl = audioUrl,
            durationSeconds = durationSeconds,
            publishedAt = publishedAt,
            description = null,
        )
    }
}
