package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

internal fun Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)

internal const val EPISODE_SELECT_COLUMNS =
    "e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description, e.chapters_url"

internal const val EPISODE_VIEW_SELECT_COLUMNS =
    "e.id, e.podcast_id, e.guid, e.title, e.audio_url, e.duration_seconds, e.published_at, e.description, e.chapters_url, " +
        "p.title, p.image_url, COALESCE(pp.position_ms, 0), COALESCE(pp.duration_ms, 0), " +
        "COALESCE(pp.completed, 0), COALESCE(pp.updated_at, 0), e.is_favorited"

internal fun Cursor.toEpisode(offset: Int = 0): Episode = Episode(
    id = getLong(offset),
    podcastId = getLong(offset + 1),
    guid = getString(offset + 2),
    title = getString(offset + 3),
    audioUrl = getString(offset + 4),
    durationSeconds = getLong(offset + 5),
    publishedAt = getLong(offset + 6),
    description = getStringOrNull(offset + 7),
    chaptersUrl = getStringOrNull(offset + 8),
)

internal fun Cursor.toEpisodeView(): EpisodeView = EpisodeView(
    episode = toEpisode(),
    podcastTitle = getString(9),
    podcastImageUrl = getStringOrNull(10),
    positionMs = getLong(11),
    durationMs = getLong(12),
    completed = getInt(13) != 0,
    updatedAt = getLong(14),
    isFavorited = getInt(15) != 0,
)

internal fun queryDownloads(db: SQLiteDatabase): List<DownloadRecord> = db.rawQuery(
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

internal fun queryDownload(db: SQLiteDatabase, episodeId: Long): DownloadRecord? = db.rawQuery(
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

internal fun upsertDownload(db: SQLiteDatabase, record: DownloadRecord) {
    val values = ContentValues().apply {
        put("episode_id", record.episodeId)
        put("local_path", record.localPath)
        put("size_bytes", record.sizeBytes)
        put("downloaded_at", record.downloadedAt)
    }
    db.insertWithOnConflict("downloads", null, values, SQLiteDatabase.CONFLICT_REPLACE)
}

internal fun queryAllBookmarks(db: SQLiteDatabase): List<BookmarkView> = db.rawQuery(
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

internal fun queryPlaylists(db: SQLiteDatabase): List<Playlist> = db.rawQuery(
    """
    SELECT pl.id, pl.name, COUNT(pi.episode_id), pl.created_at, pl.remote_id
    FROM playlists pl
    LEFT JOIN playlist_items pi ON pi.playlist_id = pl.id
    GROUP BY pl.id, pl.name, pl.created_at, pl.remote_id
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
                    remoteId = if (cursor.isNull(4)) null else cursor.getLong(4),
                ),
            )
        }
    }
}

internal fun updatePlaylistRemoteId(db: SQLiteDatabase, playlistId: Long, remoteId: Long?) {
    val values = ContentValues().apply {
        if (remoteId == null) putNull("remote_id") else put("remote_id", remoteId)
    }
    db.update("playlists", values, "id = ?", arrayOf(playlistId.toString()))
}

internal fun insertPlaylist(db: SQLiteDatabase, name: String, createdAt: Long): Playlist {
    val values = ContentValues().apply {
        put("name", name)
        put("created_at", createdAt)
    }
    val id = db.insertOrThrow("playlists", null, values)
    return Playlist(id = id, name = name, episodeCount = 0, createdAt = createdAt)
}

internal fun removePlaylist(db: SQLiteDatabase, playlistId: Long) {
    db.beginTransaction()
    try {
        db.delete("playlist_items", "playlist_id = ?", arrayOf(playlistId.toString()))
        db.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}

internal fun reorderPlaylistItems(db: SQLiteDatabase, playlistId: Long, episodeIds: List<Long>) {
    db.beginTransaction()
    try {
        episodeIds.forEachIndexed { index, episodeId ->
            val values = ContentValues().apply { put("position", index) }
            db.update(
                "playlist_items",
                values,
                "playlist_id = ? AND episode_id = ?",
                arrayOf(playlistId.toString(), episodeId.toString()),
            )
        }
        db.setTransactionSuccessful()
    } finally {
        db.endTransaction()
    }
}

internal fun insertPlaylistItem(db: SQLiteDatabase, playlistId: Long, episodeId: Long, addedAt: Long) {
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
}

internal fun queryPlaylistEpisodes(db: SQLiteDatabase, playlistId: Long): List<EpisodeView> = db.rawQuery(
    """
    SELECT $EPISODE_VIEW_SELECT_COLUMNS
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
