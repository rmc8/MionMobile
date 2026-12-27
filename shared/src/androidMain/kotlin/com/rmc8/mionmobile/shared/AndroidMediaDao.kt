package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidMediaDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun listBookmarkSyncStates(): List<BookmarkSyncState> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT e.guid, b.position_seconds, b.note, b.id, b.episode_id, b.created_at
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
                            id = cursor.getLong(3),
                            episodeId = cursor.getLong(4),
                            createdAt = cursor.getLong(5),
                        ),
                    )
                }
            }
        }
    }

    suspend fun listBookmarks(episodeId: Long): List<Bookmark> = withContext(Dispatchers.IO) {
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

    suspend fun addBookmark(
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

    suspend fun getBookmark(bookmarkId: Long): Bookmark? = withContext(Dispatchers.IO) {
        db.rawQuery(
            "SELECT id, episode_id, position_seconds, note, created_at FROM bookmarks WHERE id = ?",
            arrayOf(bookmarkId.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                Bookmark(
                    id = cursor.getLong(0),
                    episodeId = cursor.getLong(1),
                    positionSeconds = cursor.getLong(2),
                    note = cursor.getStringOrNull(3),
                    createdAt = cursor.getLong(4),
                )
            } else {
                null
            }
        }
    }

    suspend fun updateBookmarkNote(bookmarkId: Long, note: String?) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            if (note == null) putNull("note") else put("note", note)
        }
        db.update("bookmarks", values, "id = ?", arrayOf(bookmarkId.toString()))
        Unit
    }

    suspend fun deleteBookmark(bookmarkId: Long) = withContext(Dispatchers.IO) {
        db.delete("bookmarks", "id = ?", arrayOf(bookmarkId.toString()))
        Unit
    }

    suspend fun listAllBookmarks(): List<BookmarkView> = withContext(Dispatchers.IO) {
        queryAllBookmarks(db)
    }

    suspend fun listDownloads(): List<DownloadRecord> = withContext(Dispatchers.IO) {
        queryDownloads(db)
    }

    suspend fun getDownload(episodeId: Long): DownloadRecord? = withContext(Dispatchers.IO) {
        queryDownload(db, episodeId)
    }

    suspend fun saveDownload(record: DownloadRecord) = withContext(Dispatchers.IO) {
        upsertDownload(db, record)
    }

    suspend fun deleteDownload(episodeId: Long) = withContext(Dispatchers.IO) {
        db.delete("downloads", "episode_id = ?", arrayOf(episodeId.toString()))
        Unit
    }

    suspend fun listPlaylists(): List<Playlist> = withContext(Dispatchers.IO) {
        queryPlaylists(db)
    }

    suspend fun createPlaylist(name: String, createdAt: Long): Playlist = withContext(Dispatchers.IO) {
        insertPlaylist(db, name, createdAt)
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        removePlaylist(db, playlistId)
    }

    suspend fun setPlaylistRemoteId(playlistId: Long, remoteId: Long?) = withContext(Dispatchers.IO) {
        updatePlaylistRemoteId(db, playlistId, remoteId)
    }

    suspend fun addToPlaylist(playlistId: Long, episodeId: Long, addedAt: Long) = withContext(Dispatchers.IO) {
        insertPlaylistItem(db, playlistId, episodeId, addedAt)
    }

    suspend fun removeFromPlaylist(playlistId: Long, episodeId: Long) = withContext(Dispatchers.IO) {
        db.delete(
            "playlist_items",
            "playlist_id = ? AND episode_id = ?",
            arrayOf(playlistId.toString(), episodeId.toString()),
        )
        Unit
    }

    suspend fun reorderPlaylistItems(playlistId: Long, episodeIds: List<Long>) = withContext(Dispatchers.IO) {
        reorderPlaylistItems(db, playlistId, episodeIds)
    }

    suspend fun listPlaylistEpisodes(playlistId: Long): List<EpisodeView> = withContext(Dispatchers.IO) {
        queryPlaylistEpisodes(db, playlistId)
    }
}
