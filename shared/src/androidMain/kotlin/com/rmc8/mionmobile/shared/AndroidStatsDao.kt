package com.rmc8.mionmobile.shared

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidStatsDao(private val database: AndroidLibraryDatabase) {
    private val db: SQLiteDatabase get() = database.db

    suspend fun recordListening(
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

    suspend fun listPendingListeningEvents(limit: Int): List<PendingListeningEvent> = withContext(Dispatchers.IO) {
        db.rawQuery(
            """
            SELECT le.id, le.episode_id, e.remote_id, le.listened_seconds, le.occurred_at
            FROM listening_events le
            INNER JOIN episodes e ON e.id = le.episode_id
            WHERE le.synced = 0 AND e.remote_id IS NOT NULL
            ORDER BY le.episode_id ASC, le.occurred_at ASC, le.id ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        PendingListeningEvent(
                            id = cursor.getLong(0),
                            episodeId = cursor.getLong(1),
                            episodeRemoteId = cursor.getLong(2),
                            listenedSeconds = cursor.getLong(3),
                            occurredAt = cursor.getLong(4),
                        ),
                    )
                }
            }
        }
    }

    suspend fun markListeningEventsSynced(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        db.beginTransaction()
        try {
            val statement = db.compileStatement("UPDATE listening_events SET synced = 1 WHERE id = ?")
            try {
                for (id in ids) {
                    statement.clearBindings()
                    statement.bindLong(1, id)
                    statement.executeUpdateDelete()
                }
            } finally {
                statement.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun insertRemoteListeningEvent(
        remoteId: Long,
        episodeId: Long,
        listenedSeconds: Long,
        occurredAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val podcastId = db.rawQuery(
            "SELECT podcast_id FROM episodes WHERE id = ?",
            arrayOf(episodeId.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null } ?: return@withContext false
        val values = ContentValues().apply {
            put("episode_id", episodeId)
            put("podcast_id", podcastId)
            put("listened_seconds", listenedSeconds)
            put("occurred_at", occurredAt)
            put("synced", 1)
            put("remote_id", remoteId)
        }
        db.insertWithOnConflict("listening_events", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    suspend fun getListeningStats(days: Int, nowMs: Long): ListeningStatsSummary = withContext(Dispatchers.IO) {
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

    suspend fun getYearReview(year: Int, startMs: Long, endMs: Long): YearReviewSummary =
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
}
