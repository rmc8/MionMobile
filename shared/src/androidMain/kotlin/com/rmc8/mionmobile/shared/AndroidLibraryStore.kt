package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidLibraryStore(path: String) : LibraryStore {
    private val db = SQLiteDatabase.openOrCreateDatabase(path, null)

    init {
        db.enableWriteAheadLogging()
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS podcasts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                author TEXT,
                feed_url TEXT NOT NULL UNIQUE,
                image_url TEXT,
                description TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS episodes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                podcast_id INTEGER NOT NULL,
                guid TEXT NOT NULL,
                title TEXT NOT NULL,
                audio_url TEXT NOT NULL,
                duration_seconds INTEGER NOT NULL DEFAULT 0,
                published_at INTEGER NOT NULL DEFAULT 0,
                description TEXT,
                UNIQUE(podcast_id, guid)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playback_progress (
                episode_id INTEGER PRIMARY KEY,
                position_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_episodes_published_at ON episodes(published_at DESC, id DESC)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS queue_items (
                episode_id INTEGER PRIMARY KEY,
                position INTEGER NOT NULL,
                added_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        ensureColumnExists("playback_progress", "completed", "INTEGER NOT NULL DEFAULT 0")
        ensureColumnExists("podcasts", "is_favorited", "INTEGER NOT NULL DEFAULT 0")
        ensureColumnExists("episodes", "is_favorited", "INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmarks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                episode_id INTEGER NOT NULL,
                position_seconds INTEGER NOT NULL,
                note TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bookmarks_episode_id ON bookmarks(episode_id)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS listening_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                episode_id INTEGER NOT NULL,
                podcast_id INTEGER NOT NULL,
                listened_seconds INTEGER NOT NULL,
                occurred_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_listening_events_occurred_at ON listening_events(occurred_at)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS downloads (
                episode_id INTEGER PRIMARY KEY,
                local_path TEXT NOT NULL,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                downloaded_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_items (
                playlist_id INTEGER NOT NULL,
                episode_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, episode_id)
            )
            """.trimIndent(),
        )
    }

    private fun ensureColumnExists(table: String, column: String, definition: String) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == column) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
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

    override suspend fun saveProgress(progress: PlaybackProgress) = withContext(Dispatchers.IO) {
        val existingCompleted = db.rawQuery(
            "SELECT completed FROM playback_progress WHERE episode_id = ?",
            arrayOf(progress.episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) != 0 else false }

        val reachedEnd = progress.durationMs > 0L && (
            progress.positionMs >= progress.durationMs - 15_000L ||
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
            }
        }

        val daily = bucketSeconds.mapIndexed { idx, sec -> DailyListening(idx, sec) }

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
        )
    }

    private fun android.database.Cursor.toEpisodeView(): EpisodeView = EpisodeView(
        episode = Episode(
            id = getLong(0),
            podcastId = getLong(1),
            guid = getString(2),
            title = getString(3),
            audioUrl = getString(4),
            durationSeconds = getLong(5),
            publishedAt = getLong(6),
            description = getStringOrNull(7),
        ),
        podcastTitle = getString(8),
        podcastImageUrl = getStringOrNull(9),
        positionMs = getLong(10),
        durationMs = getLong(11),
        completed = getInt(12) != 0,
        updatedAt = getLong(13),
        isFavorited = getInt(14) != 0,
    )

    override suspend fun listDownloads(): List<DownloadRecord> = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT episode_id, local_path, size_bytes, downloaded_at FROM downloads ORDER BY downloaded_at DESC",
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        DownloadRecord(
                            episodeId = cursor.getLong(0),
                            localPath = cursor.getString(1),
                            sizeBytes = cursor.getLong(2),
                            downloadedAt = cursor.getLong(3),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun getDownload(episodeId: Long): DownloadRecord? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT episode_id, local_path, size_bytes, downloaded_at FROM downloads WHERE episode_id = ?",
            arrayOf(episodeId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                DownloadRecord(
                    episodeId = cursor.getLong(0),
                    localPath = cursor.getString(1),
                    sizeBytes = cursor.getLong(2),
                    downloadedAt = cursor.getLong(3),
                )
            } else {
                null
            }
        }
    }

    override suspend fun saveDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("episode_id", record.episodeId)
            put("local_path", record.localPath)
            put("size_bytes", record.sizeBytes)
            put("downloaded_at", record.downloadedAt)
        }
        db.insertWithOnConflict("downloads", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    override suspend fun deleteDownload(episodeId: Long) = withContext(Dispatchers.IO) {
        db.delete("downloads", "episode_id = ?", arrayOf(episodeId.toString()))
        Unit
    }

    override suspend fun listAllBookmarks(): List<BookmarkView> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT b.id, b.episode_id, b.position_seconds, b.note, b.created_at,
                   e.title, p.id, p.title, p.image_url
            FROM bookmarks b
            INNER JOIN episodes e ON e.id = b.episode_id
            INNER JOIN podcasts p ON p.id = e.podcast_id
            ORDER BY b.created_at DESC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        BookmarkView(
                            bookmark = Bookmark(
                                id = cursor.getLong(0),
                                episodeId = cursor.getLong(1),
                                positionSeconds = cursor.getLong(2),
                                note = cursor.getStringOrNull(3),
                                createdAt = cursor.getLong(4),
                            ),
                            episodeTitle = cursor.getString(5),
                            podcastId = cursor.getLong(6),
                            podcastTitle = cursor.getString(7),
                            podcastImageUrl = cursor.getStringOrNull(8),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun listPlaylists(): List<Playlist> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT pl.id, pl.name, COUNT(pi.episode_id), pl.created_at
            FROM playlists pl
            LEFT JOIN playlist_items pi ON pi.playlist_id = pl.id
            GROUP BY pl.id, pl.name, pl.created_at
            ORDER BY pl.created_at DESC
            """.trimIndent(),
            null,
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Playlist(
                            id = cursor.getLong(0),
                            name = cursor.getString(1),
                            episodeCount = cursor.getInt(2),
                            createdAt = cursor.getLong(3),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun createPlaylist(name: String, createdAt: Long): Playlist = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("name", name)
            put("created_at", createdAt)
        }
        val id = db.insertOrThrow("playlists", null, values)
        Playlist(id = id, name = name, episodeCount = 0, createdAt = createdAt)
    }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            db.delete("playlist_items", "playlist_id = ?", arrayOf(playlistId.toString()))
            db.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) = withContext(Dispatchers.IO) {
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_items WHERE playlist_id = ?",
            arrayOf(playlistId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        val values = ContentValues().apply {
            put("playlist_id", playlistId)
            put("episode_id", episodeId)
            put("position", nextPos)
            put("added_at", addedAt)
        }
        db.insertWithOnConflict("playlist_items", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        Unit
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
        db.rawQuery(
            """
            SELECT e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description,
                   p.title, p.image_url,
                   COALESCE(pp.position_ms, 0), COALESCE(pp.duration_ms, 0),
                   COALESCE(pp.completed, 0), COALESCE(pp.updated_at, 0), e.is_favorited
            FROM playlist_items pi
            INNER JOIN episodes e ON e.id = pi.episode_id
            INNER JOIN podcasts p ON p.id = e.podcast_id
            LEFT JOIN playback_progress pp ON pp.episode_id = e.id
            WHERE pi.playlist_id = ?
            ORDER BY pi.position ASC, pi.added_at ASC
            """.trimIndent(),
            arrayOf(playlistId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toEpisodeView())
            }
        }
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
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)
