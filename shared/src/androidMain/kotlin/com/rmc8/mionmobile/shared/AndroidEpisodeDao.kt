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
            SELECT $EPISODE_SELECT_COLUMNS
            FROM episodes e WHERE e.podcast_id = ? ORDER BY e.published_at DESC, e.id DESC
            """.trimIndent(),
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEpisode())
            }
        }
    }

    suspend fun listRecentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean = false,
        favoritesOnly: Boolean = false,
        query: String? = null,
    ): List<RecentEpisode> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (unplayedOnly) conditions += "COALESCE(pp.completed, 0) = 0"
        if (favoritesOnly) conditions += "e.is_favorited = 1"
        val term = query?.trim().orEmpty()
        if (term.isNotEmpty()) {
            val escaped = term
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
            val pattern = "%$escaped%"
            conditions += "(e.title LIKE ? ESCAPE '!' OR p.title LIKE ? ESCAPE '!' OR COALESCE(e.description, '') LIKE ? ESCAPE '!')"
            repeat(3) { args += pattern }
        }
        val where = if (conditions.isEmpty()) "" else "WHERE ${conditions.joinToString(" AND ")}"
        args += limit.toString()
        args += offset.coerceAtLeast(0).toString()
        db.rawQuery(
            """
            SELECT $EPISODE_SELECT_COLUMNS, p.title, p.image_url, e.is_favorited, COALESCE(pp.completed, 0)
            FROM episodes e
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            $where
            ORDER BY e.published_at DESC, e.id DESC
            LIMIT ? OFFSET ?
            """.trimIndent(),
            args.toTypedArray(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        RecentEpisode(
                            episode = cursor.toEpisode(),
                            podcastTitle = cursor.getString(9),
                            podcastImageUrl = cursor.getStringOrNull(10),
                            isFavorited = cursor.getInt(11) != 0,
                            completed = cursor.getInt(12) != 0,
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

    suspend fun listEpisodeSyncStatesByIds(episodeIds: List<Long>): List<EpisodeSyncState> =
        withContext(Dispatchers.IO) {
            if (episodeIds.isEmpty()) return@withContext emptyList()
            val placeholders = episodeIds.joinToString(",") { "?" }
            db.rawQuery(
                """
                SELECT e.id, p.feed_url, e.guid, e.audio_url, e.duration_seconds,
                       pp.position_ms, pp.duration_ms, pp.updated_at, pp.completed
                FROM playback_progress pp
                INNER JOIN episodes e ON e.id = pp.episode_id
                INNER JOIN podcasts p ON p.id = e.podcast_id
                WHERE e.id IN ($placeholders)
                ORDER BY pp.updated_at ASC
                """.trimIndent(),
                episodeIds.map { it.toString() }.toTypedArray(),
            ).use { cursor -> cursor.readSyncStates() }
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
        ).use { cursor -> cursor.readSyncStates() }
    }

    private fun android.database.Cursor.readSyncStates(): List<EpisodeSyncState> = buildList {
        while (moveToNext()) {
            add(
                EpisodeSyncState(
                    episodeId = getLong(0),
                    podcastFeedUrl = getString(1),
                    episodeGuid = getString(2),
                    episodeAudioUrl = getString(3),
                    episodeDurationSeconds = getLong(4),
                    positionMs = getLong(5),
                    durationMs = getLong(6),
                    updatedAt = getLong(7),
                    completed = getInt(8) != 0,
                ),
            )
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
            SELECT $EPISODE_VIEW_SELECT_COLUMNS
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

    suspend fun listFavoriteEpisodes(limit: Int): List<EpisodeView> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        db.rawQuery(
            """
            SELECT $EPISODE_VIEW_SELECT_COLUMNS
            FROM episodes e
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            WHERE e.is_favorited = 1
            ORDER BY e.published_at DESC, e.id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEpisodeView())
            }
        }
    }

    suspend fun getEpisodeView(episodeId: Long): EpisodeView? = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT $EPISODE_VIEW_SELECT_COLUMNS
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
            SELECT $EPISODE_VIEW_SELECT_COLUMNS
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
