package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidLibraryStore(path: String) : LibraryStore {
    private val db = SQLiteDatabase.openOrCreateDatabase(path, null)

    init {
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
    }

    override suspend fun listPodcasts(): List<Podcast> = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id, title, author, feed_url, image_url, description FROM podcasts ORDER BY title COLLATE NOCASE",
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
                        ),
                    )
                }
            }
        }
    }

    override suspend fun upsertPodcast(feedUrl: String, feed: ParsedFeed): Podcast = withContext(Dispatchers.IO) {
        val title = feed.title.ifBlank { feedUrl }
        val existingId = db.rawQuery("SELECT id FROM podcasts WHERE feed_url = ?", arrayOf(feedUrl)).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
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
        )
    }

    private fun upsertEpisodes(podcastId: Long, episodes: List<ParsedEpisode>) {
        db.beginTransaction()
        try {
            for (episode in episodes) {
                val values = ContentValues().apply {
                    put("podcast_id", podcastId)
                    put("guid", episode.guid)
                    put("title", episode.title)
                    put("audio_url", episode.audioUrl)
                    put("duration_seconds", episode.durationSeconds)
                    put("published_at", episode.publishedAt)
                    put("description", episode.description)
                }
                val existingId = db.rawQuery(
                    "SELECT id FROM episodes WHERE podcast_id = ? AND guid = ?",
                    arrayOf(podcastId.toString(), episode.guid),
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                if (existingId == null) {
                    db.insertOrThrow("episodes", null, values)
                } else {
                    db.update("episodes", values, "id = ?", arrayOf(existingId.toString()))
                }
            }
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
        val values = ContentValues().apply {
            put("episode_id", progress.episodeId)
            put("position_ms", progress.positionMs)
            put("duration_ms", progress.durationMs)
            put("updated_at", progress.updatedAt)
        }
        db.insertWithOnConflict("playback_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)
