package com.rmc8.mionmobile.shared

import android.database.sqlite.SQLiteDatabase

internal fun ensureLibrarySchema(db: SQLiteDatabase) {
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
    ensureColumnExists(db, "playback_progress", "completed", "INTEGER NOT NULL DEFAULT 0")
    ensureColumnExists(db, "podcasts", "is_favorited", "INTEGER NOT NULL DEFAULT 0")
    ensureColumnExists(db, "episodes", "is_favorited", "INTEGER NOT NULL DEFAULT 0")
    ensureColumnExists(db, "podcasts", "remote_id", "INTEGER")
    ensureColumnExists(db, "episodes", "remote_id", "INTEGER")
    ensureColumnExists(db, "episodes", "chapters_url", "TEXT")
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
            occurred_at INTEGER NOT NULL,
            synced INTEGER NOT NULL DEFAULT 0,
            remote_id INTEGER
        )
        """.trimIndent(),
    )
    ensureColumnExists(db, "listening_events", "synced", "INTEGER NOT NULL DEFAULT 0")
    ensureColumnExists(db, "listening_events", "remote_id", "INTEGER")
    db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_listening_events_remote_id ON listening_events(remote_id) WHERE remote_id IS NOT NULL",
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
        CREATE TABLE IF NOT EXISTS podcast_tags (
            podcast_id INTEGER NOT NULL,
            tag TEXT NOT NULL,
            PRIMARY KEY (podcast_id, tag)
        )
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS folders (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL UNIQUE
        )
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS podcast_folders (
            podcast_id INTEGER PRIMARY KEY,
            folder_id INTEGER NOT NULL
        )
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS podcast_settings (
            podcast_id INTEGER PRIMARY KEY,
            speed REAL,
            skip_intro_seconds INTEGER,
            skip_outro_seconds INTEGER
        )
        """.trimIndent(),
    )
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS playlists (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            remote_id INTEGER
        )
        """.trimIndent(),
    )
    ensureColumnExists(db, "playlists", "remote_id", "INTEGER")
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
    db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS sync_outbox (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            type TEXT NOT NULL,
            created_at INTEGER NOT NULL,
            remote_podcast_id INTEGER,
            feed_url TEXT,
            remote_episode_id INTEGER,
            episode_guid TEXT,
            completed INTEGER,
            duration_seconds INTEGER,
            position_seconds INTEGER,
            note TEXT,
            play_next INTEGER NOT NULL DEFAULT 0,
            remote_episode_ids TEXT NOT NULL DEFAULT '',
            attempts INTEGER NOT NULL DEFAULT 0,
            last_error TEXT
        )
        """.trimIndent(),
    )
}

private fun ensureColumnExists(
    db: SQLiteDatabase,
    table: String,
    column: String,
    definition: String,
) {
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
