package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidOutboxDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun enqueue(operation: MionOutboxOperation) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("type", operation.type.name)
            put("created_at", operation.createdAt)
            operation.remotePodcastId?.let { put("remote_podcast_id", it) }
            operation.feedUrl?.let { put("feed_url", it) }
            operation.remoteEpisodeId?.let { put("remote_episode_id", it) }
            operation.episodeGuid?.let { put("episode_guid", it) }
            operation.completed?.let { put("completed", if (it) 1 else 0) }
            operation.durationSeconds?.let { put("duration_seconds", it) }
            operation.positionSeconds?.let { put("position_seconds", it) }
            operation.note?.let { put("note", it) }
            put("play_next", if (operation.playNext) 1 else 0)
            put("remote_episode_ids", operation.remoteEpisodeIds.joinToString(","))
            put("attempts", operation.attempts)
            operation.lastError?.let { put("last_error", it) }
        }
        db.insertOrThrow("sync_outbox", null, values)
        Unit
    }

    suspend fun list(limit: Int): List<MionOutboxOperation> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT id, type, created_at, remote_podcast_id, feed_url, remote_episode_id,
                   episode_guid, completed, duration_seconds, position_seconds, note,
                   play_next, remote_episode_ids, attempts, last_error
            FROM sync_outbox
            ORDER BY id ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.coerceAtLeast(0).toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val type = runCatching { MionOutboxType.valueOf(cursor.getString(1)) }.getOrNull()
                        ?: continue
                    add(
                        MionOutboxOperation(
                            id = cursor.getLong(0),
                            type = type,
                            createdAt = cursor.getLong(2),
                            remotePodcastId = cursor.getLongOrNull(3),
                            feedUrl = cursor.getStringOrNull(4),
                            remoteEpisodeId = cursor.getLongOrNull(5),
                            episodeGuid = cursor.getStringOrNull(6),
                            completed = cursor.getIntOrNull(7)?.let { it != 0 },
                            durationSeconds = cursor.getLongOrNull(8),
                            positionSeconds = cursor.getLongOrNull(9),
                            note = cursor.getStringOrNull(10),
                            playNext = cursor.getInt(11) != 0,
                            remoteEpisodeIds = cursor.getString(12).orEmpty()
                                .split(',')
                                .mapNotNull { it.trim().toLongOrNull() },
                            attempts = cursor.getInt(13),
                            lastError = cursor.getStringOrNull(14),
                        ),
                    )
                }
            }
        }
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        db.delete("sync_outbox", "id = ?", arrayOf(id.toString()))
        Unit
    }

    suspend fun markFailed(id: Long, error: String) = withContext(Dispatchers.IO) {
        db.execSQL(
            "UPDATE sync_outbox SET attempts = attempts + 1, last_error = ? WHERE id = ?",
            arrayOf(error, id.toString()),
        )
        Unit
    }

    private fun android.database.Cursor.getLongOrNull(index: Int): Long? =
        if (isNull(index)) null else getLong(index)

    private fun android.database.Cursor.getIntOrNull(index: Int): Int? =
        if (isNull(index)) null else getInt(index)

    private fun android.database.Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)
}
