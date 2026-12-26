package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidPodcastDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun listPodcasts(): List<Podcast> = withContext(Dispatchers.IO) {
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

    suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast = withContext(Dispatchers.IO) {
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
            INSERT INTO episodes (podcast_id, guid, title, audio_url, duration_seconds, published_at, description, chapters_url)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()
        val updateSql = """
            UPDATE episodes
            SET title = ?, audio_url = ?, duration_seconds = ?, published_at = ?, description = ?, chapters_url = ?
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
                        val chapters = episode.chaptersUrl
                        if (chapters != null) insertStmt.bindString(8, chapters) else insertStmt.bindNull(8)
                        insertStmt.executeInsert()
                    } else {
                        updateStmt.clearBindings()
                        updateStmt.bindString(1, episode.title)
                        updateStmt.bindString(2, episode.audioUrl)
                        updateStmt.bindLong(3, episode.durationSeconds)
                        updateStmt.bindLong(4, episode.publishedAt)
                        val desc = episode.description
                        if (desc != null) updateStmt.bindString(5, desc) else updateStmt.bindNull(5)
                        val chapters = episode.chaptersUrl
                        if (chapters != null) updateStmt.bindString(6, chapters) else updateStmt.bindNull(6)
                        updateStmt.bindLong(7, existingId)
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

    suspend fun deletePodcast(podcastId: Long) = withContext(Dispatchers.IO) {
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

    suspend fun setPodcastRemoteId(feedUrl: String, remoteId: Long) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("remote_id", remoteId) }
        db.update("podcasts", values, "feed_url = ?", arrayOf(feedUrl.trim()))
        Unit
    }

    suspend fun getPodcastRemoteId(feedUrl: String): Long? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT remote_id FROM podcasts WHERE feed_url = ?",
            arrayOf(feedUrl.trim()),
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    }

    suspend fun ensureLocalPodcast(feedUrl: String, title: String): Podcast = withContext(Dispatchers.IO) {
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

    suspend fun setPodcastFavorited(podcastId: Long, favorited: Boolean) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_favorited", if (favorited) 1 else 0) }
        db.update("podcasts", values, "id = ?", arrayOf(podcastId.toString()))
        Unit
    }

    suspend fun getPodcastPlaybackSettings(podcastId: Long): PodcastPlaybackSettings? =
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

    suspend fun savePodcastPlaybackSettings(settings: PodcastPlaybackSettings) = withContext(Dispatchers.IO) {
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

    suspend fun listPodcastTags(podcastId: Long): List<String> = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT tag FROM podcast_tags WHERE podcast_id = ? ORDER BY tag COLLATE NOCASE",
            arrayOf(podcastId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    suspend fun setPodcastTags(podcastId: Long, tags: List<String>) = withContext(Dispatchers.IO) {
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

    suspend fun findOrCreateFolder(name: String): PodcastFolder = withContext(Dispatchers.IO) {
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

    suspend fun listFolders(): List<PodcastFolder> = withContext(Dispatchers.IO) {
        db.rawQuery("SELECT id, name FROM folders ORDER BY name COLLATE NOCASE", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(PodcastFolder(cursor.getLong(0), cursor.getString(1)))
            }
        }
    }

    suspend fun getPodcastFolder(podcastId: Long): PodcastFolder? = withContext(Dispatchers.IO) {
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

    suspend fun setPodcastFolder(podcastId: Long, folderId: Long?) {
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
