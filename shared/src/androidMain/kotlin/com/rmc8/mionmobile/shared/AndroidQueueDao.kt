package com.rmc8.mionmobile.shared

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidQueueDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun listQueue(): List<QueueItemView> = withContext(Dispatchers.IO) {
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

    suspend fun enqueue(episodeId: Long, playNext: Boolean, addedAt: Long) = withContext(Dispatchers.IO) {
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

    suspend fun removeFromQueue(episodeId: Long) = withContext(Dispatchers.IO) {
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

    suspend fun reorderQueue(episodeIds: List<Long>) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            val deduped = episodeIds.distinct()
            writeQueueOrder(deduped, System.currentTimeMillis())
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun clearQueue() = withContext(Dispatchers.IO) {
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
}
