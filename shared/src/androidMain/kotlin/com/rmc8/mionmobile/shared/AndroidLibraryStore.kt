package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidLibraryStore(path: String) : LibraryStore {
    private val dbPath = path
    private var db = SQLiteDatabase.openOrCreateDatabase(path, null)

    init {
        ensureLibrarySchema(db)
    }

    private fun openDatabase(): SQLiteDatabase =
        SQLiteDatabase.openOrCreateDatabase(dbPath, null).also { ensureLibrarySchema(it) }

    override suspend fun restoreDatabase(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            db.close()
            java.io.File("$dbPath-wal").delete()
            java.io.File("$dbPath-shm").delete()
            java.io.File(dbPath).writeBytes(bytes)
            db = openDatabase()
            true
        }.getOrElse {
            runCatching { db = openDatabase() }
            false
        }
    }

    override suspend fun listPodcasts(): List<Podcast> = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id, title, author, feed_url, image_url, description, is_favorited FROM podcasts ORDER BY title COLLATE NOCASE",
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Podcast(
                            id = cursor.getLong(0),
                            title = cursor.getString(1),
                            author = cursor.getStringOrNull(2),
                            feedUrl = cursor.getString(3),
                            imageUrl = cursor.getStringOrNull(4),
                            description = cursor.getStringOrNull(5),
                            isFavorited = cursor.getInt(6) != 0,
                        ),
                    )
                }
            }
        }
    }

    override suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast = withContext(Dispatchers.IO) {
        val title = feed.title.ifBlank { feedUrl }
        val existingRow = db.rawQuery(
            "SELECT id, is_favorited FROM podcasts WHERE feed_url = ?",
            arrayOf(feedUrl),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) to (cursor.getInt(1) != 0) else null
        }
        val existingId = existingRow?.first
        val isFavorited = existingRow?.second ?: false
        val values = ContentValues().apply {
            put("title", title)
            put("author", feed.author)
            put("feed_url", feedUrl)
            put("image_url", feed.imageUrl)
            put("description", feed.description)
        }
        val podcastId = if (existingId == null) {
            db.insertOrThrow("podcasts", null, values)
        } else {
            db.update("podcasts", values, "id = ?", arrayOf(existingId.toString()))
            existingId
        }
        upsertEpisodes(podcastId, feed.episodes)
        Podcast(
            id = podcastId,
            title = title,
            author = feed.author,
            feedUrl = feedUrl,
            imageUrl = feed.imageUrl,
            description = feed.description,
            isFavorited = isFavorited,
        )
    }

    private fun upsertEpisodes(podcastId: Long, episodes: List<ParsedEpisode>) {
        if (episodes.isEmpty()) return
        val existingIds = HashMap<String, Long>(episodes.size)
        db.rawQuery(
            "SELECT id, guid FROM episodes WHERE podcast_id = ?",
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                existingIds[cursor.getString(1)] = cursor.getLong(0)
            }
        }

        val insertSql = """
            INSERT INTO episodes (podcast_id, guid, title, audio_url, duration_seconds, published_at, description)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        val updateSql = """
            UPDATE episodes
            SET title = ?, audio_url = ?, duration_seconds = ?, published_at = ?, description = ?
            WHERE id = ?
        """.trimIndent()

        val seenInBatch = HashSet<String>(episodes.size)
        db.beginTransaction()
        try {
            val insertStmt = db.compileStatement(insertSql)
            val updateStmt = db.compileStatement(updateSql)
            try {
                for (episode in episodes) {
                    if (!seenInBatch.add(episode.guid)) continue
                    val existingId = existingIds[episode.guid]
                    if (existingId == null) {
                        insertStmt.clearBindings()
                        insertStmt.bindLong(1, podcastId)
                        insertStmt.bindString(2, episode.guid)
                        insertStmt.bindString(3, episode.title)
                        insertStmt.bindString(4, episode.audioUrl)
                        insertStmt.bindLong(5, episode.durationSeconds)
                        insertStmt.bindLong(6, episode.publishedAt)
                        val desc = episode.description
                        if (desc != null) insertStmt.bindString(7, desc) else insertStmt.bindNull(7)
                        insertStmt.executeInsert()
                    } else {
                        updateStmt.clearBindings()
                        updateStmt.bindString(1, episode.title)
                        updateStmt.bindString(2, episode.audioUrl)
                        updateStmt.bindLong(3, episode.durationSeconds)
                        updateStmt.bindLong(4, episode.publishedAt)
                        val desc = episode.description
                        if (desc != null) updateStmt.bindString(5, desc) else updateStmt.bindNull(5)
                        updateStmt.bindLong(6, existingId)
                        updateStmt.executeUpdateDelete()
                    }
                }
            } finally {
                insertStmt.close()
                updateStmt.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun deletePodcast(podcastId: Long) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            db.execSQL(
                "DELETE FROM playback_progress WHERE episode_id IN (SELECT id FROM episodes WHERE podcast_id = ?)",
                arrayOf(podcastId.toString()),
            )
            db.execSQL(
                "DELETE FROM queue_items WHERE episode_id IN (SELECT id FROM episodes WHERE podcast_id = ?)",
                arrayOf(podcastId.toString()),
            )
            db.execSQL(
                "DELETE FROM bookmarks WHERE episode_id IN (SELECT id FROM episodes WHERE podcast_id = ?)",
                arrayOf(podcastId.toString()),
            )
            db.execSQL(
                "DELETE FROM downloads WHERE episode_id IN (SELECT id FROM episodes WHERE podcast_id = ?)",
                arrayOf(podcastId.toString()),
            )
            db.execSQL(
                "DELETE FROM playlist_items WHERE episode_id IN (SELECT id FROM episodes WHERE podcast_id = ?)",
                arrayOf(podcastId.toString()),
            )
            db.execSQL("DELETE FROM listening_events WHERE podcast_id = ?", arrayOf(podcastId.toString()))
            db.delete("podcast_settings", "podcast_id = ?", arrayOf(podcastId.toString()))
            db.delete("podcast_tags", "podcast_id = ?", arrayOf(podcastId.toString()))
            db.delete("podcast_folders", "podcast_id = ?", arrayOf(podcastId.toString()))
            db.delete("episodes", "podcast_id = ?", arrayOf(podcastId.toString()))
            db.delete("podcasts", "id = ?", arrayOf(podcastId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun listEpisodes(podcastId: Long): List<Episode> = withContext(Dispatchers.IO) {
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

    override suspend fun listRecentEpisodes(limit: Int, offset: Int): List<RecentEpisode> = withContext(Dispatchers.IO) {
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

    override suspend fun countEpisodes(): Int = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT COUNT(*) FROM episodes", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    override suspend fun getProgress(episodeId: Long): PlaybackProgress? = withContext(Dispatchers.IO) {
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

    override suspend fun saveProgress(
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

    override suspend fun listEpisodeSyncStates(sinceMs: Long): List<EpisodeSyncState> = withContext(Dispatchers.IO) {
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

    override suspend fun findEpisodeByUrls(podcastFeedUrl: String, episodeAudioUrl: String): Long? =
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

    override suspend fun applyRemoteProgress(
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

    override suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("remote_id", remoteId) }
        db.update("podcasts", values, "feed_url = ?", arrayOf(feedUrl.trim()))
        Unit
    }

    override suspend fun setEpisodeRemoteId(podcastFeedUrl: String, episodeGuid: String, remoteId: Long) =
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

    override suspend fun getEpisodeRemoteId(episodeId: Long): Long? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT remote_id FROM episodes WHERE id = ? AND remote_id IS NOT NULL",
            arrayOf(episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    override suspend fun findEpisodeIdByRemoteId(remoteId: Long): Long? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id FROM episodes WHERE remote_id = ? LIMIT 1",
            arrayOf(remoteId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    override suspend fun listBookmarkSyncStates(): List<BookmarkSyncState> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.guid, b.position_seconds, b.note
            FROM bookmarks b
            INNER JOIN episodes e ON e.id = b.episode_id
            ORDER BY b.created_at ASC, b.id ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        BookmarkSyncState(
                            episodeGuid = cursor.getString(0),
                            positionSeconds = cursor.getLong(1),
                            note = cursor.getStringOrNull(2),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun listQueue(): List<QueueItemView> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url, COALESCE(pp.position_ms, 0)
            FROM queue_items q
            INNER JOIN episodes e ON e.id = q.episode_id
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            ORDER BY q.position ASC, q.added_at ASC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val durationSec = cursor.getLong(5)
                    val posMs = cursor.getLong(10).coerceAtLeast(0L)
                    val remaining = (durationSec - (posMs / 1000L)).coerceAtLeast(0L)
                    add(
                        QueueItemView(
                            episode = Episode(
                                id = cursor.getLong(0),
                                podcastId = cursor.getLong(1),
                                guid = cursor.getString(2),
                                title = cursor.getString(3),
                                audioUrl = cursor.getString(4),
                                durationSeconds = durationSec,
                                publishedAt = cursor.getLong(6),
                                description = cursor.getStringOrNull(7),
                            ),
                            podcastTitle = cursor.getString(8),
                            podcastImageUrl = cursor.getStringOrNull(9),
                            positionMs = posMs,
                            remainingSeconds = remaining,
                        ),
                    )
                }
            }
        }
    }

    override suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            val currentIds = readQueueIds()
            val updated = currentIds.filter { it != episodeId }.toMutableList()
            if (playNext) {
                updated.add(0, episodeId)
            } else {
                updated.add(episodeId)
            }
            writeQueueOrder(updated, addedAt)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun removeFromQueue(episodeId: Long) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            db.delete("queue_items", "episode_id = ?", arrayOf(episodeId.toString()))
            val remaining = readQueueIds()
            writeQueueOrder(remaining, System.currentTimeMillis())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun reorderQueue(episodeIds: List<Long>) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            val deduped = episodeIds.distinct()
            writeQueueOrder(deduped, System.currentTimeMillis())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun clearQueue() = withContext(Dispatchers.IO) {
        db.delete("queue_items", null, null)
        Unit
    }

    private fun readQueueIds(): List<Long> = db.rawQuery(
        "SELECT episode_id FROM queue_items ORDER BY position ASC, added_at ASC",
        null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.getLong(0))
        }
    }

    private fun writeQueueOrder(episodeIds: List<Long>, addedAtFallback: Long) {
        val existingAddedAt = HashMap<Long, Long>()
        db.rawQuery("SELECT episode_id, added_at FROM queue_items", null).use { cursor ->
            while (cursor.moveToNext()) {
                existingAddedAt[cursor.getLong(0)] = cursor.getLong(1)
            }
        }
        db.delete("queue_items", null, null)
        val stmt = db.compileStatement(
            "INSERT INTO queue_items (episode_id, position, added_at) VALUES (?, ?, ?)",
        )
        try {
            episodeIds.forEachIndexed { index, id ->
                stmt.clearBindings()
                stmt.bindLong(1, id)
                stmt.bindLong(2, index.toLong())
                stmt.bindLong(3, existingAddedAt[id] ?: addedAtFallback)
                stmt.executeInsert()
            }
        } finally {
            stmt.close()
        }
    }

    override suspend fun listEpisodeViews(podcastId: Long): List<EpisodeView> = withContext(Dispatchers.IO) {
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

    override suspend fun getEpisodeView(episodeId: Long): EpisodeView? = withContext(Dispatchers.IO) {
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

    override suspend fun setEpisodeCompleted(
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

    override suspend fun listHistory(limit: Int): List<EpisodeView> = withContext(Dispatchers.IO) {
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

    override suspend fun listBookmarks(episodeId: Long): List<Bookmark> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT id, episode_id, position_seconds, note, created_at
            FROM bookmarks
            WHERE episode_id = ?
            ORDER BY position_seconds ASC, created_at ASC
            """.trimIndent(),
            arrayOf(episodeId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Bookmark(
                            id = cursor.getLong(0),
                            episodeId = cursor.getLong(1),
                            positionSeconds = cursor.getLong(2),
                            note = cursor.getStringOrNull(3),
                            createdAt = cursor.getLong(4),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun addBookmark(
        episodeId: Long,
        positionSeconds: Long,
        note: String?,
        createdAt: Long,
    ): Bookmark = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("episode_id", episodeId)
            put("position_seconds", positionSeconds)
            put("note", note)
            put("created_at", createdAt)
        }
        val id = db.insertOrThrow("bookmarks", null, values)
        Bookmark(id, episodeId, positionSeconds, note, createdAt)
    }

    override suspend fun deleteBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
        db.delete("bookmarks", "id = ?", arrayOf(bookmarkId.toString()))
        Unit
    }

    override suspend fun recordListening(
        episodeId: Long,
        podcastId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("episode_id", episodeId)
            put("podcast_id", podcastId)
            put("listened_seconds", listenedSeconds)
            put("occurred_at", occurredAt)
        }
        db.insertOrThrow("listening_events", null, values)
        Unit
    }

    override suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary = withContext(Dispatchers.IO) {
        val dayMs = 86_400_000L
        val todayStart = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val windowStart = todayStart - (days - 1).toLong() * dayMs

        val totalSeconds = db.rawQuery(
            "SELECT COALESCE(SUM(listened_seconds), 0) FROM listening_events",
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

        val completedCount = db.rawQuery(
            "SELECT COUNT(*) FROM playback_progress WHERE completed = 1",
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }

        val bucketSeconds = LongArray(days)
        val hourlySeconds = LongArray(24)
        val weekdaySeconds = LongArray(7) // 0=Mon .. 6=Sun
        val cal = java.util.Calendar.getInstance()
        db.rawQuery(
            "SELECT occurred_at, listened_seconds FROM listening_events WHERE occurred_at >= ?",
            arrayOf(windowStart.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val occurred = cursor.getLong(0)
                val sec = cursor.getLong(1)
                val idx = ((occurred - windowStart) / dayMs).toInt()
                if (idx in 0 until days) {
                    bucketSeconds[idx] += sec
                }
                cal.timeInMillis = occurred
                val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
                if (hour in 0..23) hourlySeconds[hour] += sec
                val dow = when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
                    java.util.Calendar.MONDAY -> 0
                    java.util.Calendar.TUESDAY -> 1
                    java.util.Calendar.WEDNESDAY -> 2
                    java.util.Calendar.THURSDAY -> 3
                    java.util.Calendar.FRIDAY -> 4
                    java.util.Calendar.SATURDAY -> 5
                    else -> 6
                }
                weekdaySeconds[dow] += sec
            }
        }

        val daily = bucketSeconds.mapIndexed { idx, sec -> DailyListening(idx, sec) }
        val activeDays = bucketSeconds.count { it > 0L }

        var longestStreak = 0
        var run = 0
        for (sec in bucketSeconds) {
            if (sec > 0L) {
                run++
                if (run > longestStreak) longestStreak = run
            } else {
                run = 0
            }
        }

        var streak = 0
        var checkIdx = days - 1
        if (checkIdx >= 0 && bucketSeconds[checkIdx] == 0L) checkIdx--
        while (checkIdx >= 0 && bucketSeconds[checkIdx] > 0L) {
            streak++
            checkIdx--
        }

        val topPodcasts = db.rawQuery(
            """
            SELECT p.id, p.title, p.image_url, SUM(le.listened_seconds) AS total
            FROM listening_events le
            INNER JOIN podcasts p ON p.id = le.podcast_id
            GROUP BY p.id, p.title, p.image_url
            ORDER BY total DESC
            LIMIT 5
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        PodcastListeningStat(
                            podcastId = cursor.getLong(0),
                            podcastTitle = cursor.getString(1),
                            podcastImageUrl = cursor.getStringOrNull(2),
                            totalSeconds = cursor.getLong(3),
                        ),
                    )
                }
            }
        }

        ListeningStatsSummary(
            totalSeconds = totalSeconds,
            completedCount = completedCount,
            streakDays = streak,
            daily = daily,
            topPodcasts = topPodcasts,
            activeDays = activeDays,
            longestStreakDays = longestStreak,
            hourly = hourlySeconds.toList(),
            weekdays = weekdaySeconds.toList(),
        )
    }

    override suspend fun listDownloads(): List<DownloadRecord> = withContext(Dispatchers.IO) {
        queryDownloads(db)
    }

    override suspend fun getDownload(episodeId: Long): DownloadRecord? = withContext(Dispatchers.IO) {
        queryDownload(db, episodeId)
    }

    override suspend fun saveDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        upsertDownload(db, record)
    }

    override suspend fun deleteDownload(episodeId: Long) = withContext(Dispatchers.IO) {
        db.delete("downloads", "episode_id = ?", arrayOf(episodeId.toString()))
        Unit
    }

    override suspend fun listAllBookmarks(): List<BookmarkView> = withContext(Dispatchers.IO) {
        queryAllBookmarks(db)
    }

    override suspend fun listPlaylists(): List<Playlist> = withContext(Dispatchers.IO) {
        queryPlaylists(db)
    }

    override suspend fun createPlaylist(name: String, createdAt: Long): Playlist = withContext(Dispatchers.IO) {
        insertPlaylist(db, name, createdAt)
    }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        removePlaylist(db, playlistId)
    }

    override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) = withContext(Dispatchers.IO) {
        insertPlaylistItem(db, playlistId, episodeId, addedAt)
    }

    override suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) = withContext(Dispatchers.IO) {
        db.delete(
            "playlist_items",
            "playlist_id = ? AND episode_id = ?",
            arrayOf(playlistId.toString(), episodeId.toString()),
        )
        Unit
    }

    override suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView> = withContext(Dispatchers.IO) {
        queryPlaylistEpisodes(db, playlistId)
    }

    override suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_favorited", if (favorited) 1 else 0) }
        db.update("podcasts", values, "id = ?", arrayOf(podcastId.toString()))
        Unit
    }

    override suspend fun setEpisodeFavorited(episodeId: Long, favorited: Boolean) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_favorited", if (favorited) 1 else 0) }
        db.update("episodes", values, "id = ?", arrayOf(episodeId.toString()))
        Unit
    }

    override suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? =
        withContext(Dispatchers.IO) {
            db.rawQuery(
                "SELECT speed, skip_intro_seconds, skip_outro_seconds FROM podcast_settings WHERE podcast_id = ?",
                arrayOf(podcastId.toString()),
            ).use { cursor ->
                if (!cursor.moveToFirst()) return@withContext null
                PodcastPlaybackSettings(
                    podcastId = podcastId,
                    speed = if (cursor.isNull(0)) null else cursor.getFloat(0),
                    skipIntroSeconds = if (cursor.isNull(1)) null else cursor.getInt(1),
                    skipOutroSeconds = if (cursor.isNull(2)) null else cursor.getInt(2),
                )
            }
        }

    override suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) = withContext(Dispatchers.IO) {
        if (settings.speed == null && settings.skipIntroSeconds == null && settings.skipOutroSeconds == null) {
            db.delete("podcast_settings", "podcast_id = ?", arrayOf(settings.podcastId.toString()))
            return@withContext
        }
        val values = ContentValues().apply {
            put("podcast_id", settings.podcastId)
            if (settings.speed != null) put("speed", settings.speed) else putNull("speed")
            if (settings.skipIntroSeconds != null) put("skip_intro_seconds", settings.skipIntroSeconds) else putNull("skip_intro_seconds")
            if (settings.skipOutroSeconds != null) put("skip_outro_seconds", settings.skipOutroSeconds) else putNull("skip_outro_seconds")
        }
        db.insertWithOnConflict("podcast_settings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    override suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary =
        withContext(Dispatchers.IO) {
            val daySeconds = mutableMapOf<Long, Long>()
            var total = 0L
            db.rawQuery(
                "SELECT occurred_at, listened_seconds FROM listening_events WHERE occurred_at >= ? AND occurred_at < ?",
                arrayOf(startMs.toString(), endMs.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val at = cursor.getLong(0)
                    val seconds = cursor.getLong(1)
                    total += seconds
                    val day = at.floorDiv(86_400_000L)
                    daySeconds[day] = (daySeconds[day] ?: 0L) + seconds
                }
            }
            val days = daySeconds.filterValues { it > 0L }.keys.sorted()
            var longest = 0
            var current = 0
            var previous: Long? = null
            for (day in days) {
                current = if (previous != null && day == previous + 1) current + 1 else 1
                if (current > longest) longest = current
                previous = day
            }
            val topPodcasts = db.rawQuery(
                """
                SELECT p.id, p.title, p.image_url, SUM(le.listened_seconds) AS total
                FROM listening_events le
                INNER JOIN podcasts p ON p.id = le.podcast_id
                WHERE le.occurred_at >= ? AND le.occurred_at < ?
                GROUP BY p.id, p.title, p.image_url
                ORDER BY total DESC
                LIMIT 5
                """.trimIndent(),
                arrayOf(startMs.toString(), endMs.toString()),
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            PodcastListeningStat(
                                podcastId = cursor.getLong(0),
                                podcastTitle = cursor.getString(1),
                                podcastImageUrl = cursor.getStringOrNull(2),
                                totalSeconds = cursor.getLong(3),
                            ),
                        )
                    }
                }
            }
            val completedCount = db.rawQuery(
                "SELECT COUNT(*) FROM playback_progress WHERE completed = 1 AND updated_at >= ? AND updated_at < ?",
                arrayOf(startMs.toString(), endMs.toString()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
            YearReviewSummary(
                year = year,
                totalSeconds = total,
                activeDays = days.size,
                longestStreakDays = longest,
                completedCount = completedCount,
                topPodcasts = topPodcasts,
            )
        }

    override suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id, title, author, feed_url, image_url, description, is_favorited FROM podcasts WHERE feed_url = ?",
            arrayOf(feedUrl),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return@withContext Podcast(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    author = cursor.getStringOrNull(2),
                    feedUrl = cursor.getString(3),
                    imageUrl = cursor.getStringOrNull(4),
                    description = cursor.getStringOrNull(5),
                    isFavorited = cursor.getInt(6) != 0,
                )
            }
        }
        val values = ContentValues().apply {
            put("title", title)
            put("feed_url", feedUrl)
        }
        val id = db.insertOrThrow("podcasts", null, values)
        Podcast(id = id, title = title, author = null, feedUrl = feedUrl, imageUrl = null, description = null)
    }

    override suspend fun upsertLocalEpisode(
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

    override suspend fun listPodcastTags(podcastId: Long): List<String> = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT tag FROM podcast_tags WHERE podcast_id = ? ORDER BY tag COLLATE NOCASE",
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    override suspend fun setPodcastTags(podcastId: Long, tags: List<String>) = withContext(Dispatchers.IO) {
        val cleaned = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        db.beginTransaction()
        try {
            db.delete("podcast_tags", "podcast_id = ?", arrayOf(podcastId.toString()))
            for (tag in cleaned) {
                val values = ContentValues().apply {
                    put("podcast_id", podcastId)
                    put("tag", tag)
                }
                db.insertWithOnConflict("podcast_tags", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun findOrCreateFolder(name: String): PodcastFolder = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        db.rawQuery("SELECT id, name FROM folders WHERE name = ?", arrayOf(trimmed)).use { cursor ->
            if (cursor.moveToFirst()) return@withContext PodcastFolder(cursor.getLong(0), cursor.getString(1))
        }
        val values = ContentValues().apply { put("name", trimmed) }
        val id = db.insertWithOnConflict("folders", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        if (id > 0) {
            PodcastFolder(id, trimmed)
        } else {
            db.rawQuery("SELECT id, name FROM folders WHERE name = ?", arrayOf(trimmed)).use { cursor ->
                if (cursor.moveToFirst()) PodcastFolder(cursor.getLong(0), cursor.getString(1))
                else PodcastFolder(0, trimmed)
            }
        }
    }

    override suspend fun listFolders(): List<PodcastFolder> = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT id, name FROM folders ORDER BY name COLLATE NOCASE", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(PodcastFolder(cursor.getLong(0), cursor.getString(1)))
            }
        }
    }

    override suspend fun getPodcastFolder(podcastId: Long): PodcastFolder? = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT f.id, f.name
            FROM podcast_folders pf
            INNER JOIN folders f ON f.id = pf.folder_id
            WHERE pf.podcast_id = ?
            """.trimIndent(),
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) PodcastFolder(cursor.getLong(0), cursor.getString(1)) else null
        }
    }

    override suspend fun setPodcastFolder(podcastId: Long, folderId: Long?) {
        withContext(Dispatchers.IO) {
            if (folderId == null) {
                db.delete("podcast_folders", "podcast_id = ?", arrayOf(podcastId.toString()))
            } else {
                val values = ContentValues().apply {
                    put("podcast_id", podcastId)
                    put("folder_id", folderId)
                }
                db.insertWithOnConflict("podcast_folders", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }
}
