package com.rmc8.mionmobile

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.rmc8.mionmobile.shared.AndroidLibraryStore
import com.rmc8.mionmobile.shared.ParsedEpisode
import com.rmc8.mionmobile.shared.ParsedFeed
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryStoreDaoTest {
    private fun newPath(): String =
        File.createTempFile("mion-store-", ".db").apply { delete() }.absolutePath

    private fun feed(title: String, vararg episodes: ParsedEpisode) = ParsedFeed(
        title = title,
        author = "Host",
        description = "Show description",
        imageUrl = null,
        episodes = episodes.toList(),
    )

    private fun episode(
        guid: String,
        title: String,
        publishedAt: Long,
        description: String? = null,
        chaptersUrl: String? = null,
    ) = ParsedEpisode(
        guid = guid,
        title = title,
        audioUrl = "https://example.com/$guid.mp3",
        durationSeconds = 600L,
        publishedAt = publishedAt,
        description = description,
        chaptersUrl = chaptersUrl,
    )

    @Test
    fun storesAndReturnsChaptersUrlAcrossQueries() = runBlocking {
        val store = AndroidLibraryStore(newPath())
        val podcast = store.upsertPodcast(
            "https://example.com/feed.xml",
            feed(
                "Show",
                episode("g1", "Episode 1", 100L, chaptersUrl = "https://example.com/chapters.json"),
            ),
        )

        val episodes = store.listEpisodes(podcast.id)
        assertEquals("https://example.com/chapters.json", episodes.single().chaptersUrl)

        val recent = store.listRecentEpisodes(10, 0)
        assertEquals("https://example.com/chapters.json", recent.single().episode.chaptersUrl)

        val view = store.getEpisodeView(episodes.single().id)
        assertEquals("https://example.com/chapters.json", view?.episode?.chaptersUrl)

        store.enqueue(episodes.single().id, playNext = false, addedAt = 1L)
        val queue = store.listQueue()
        assertEquals("https://example.com/chapters.json", queue.single().episode.chaptersUrl)
    }

    @Test
    fun recentEpisodeFiltersApplyUnplayedFavoritesAndSearch() = runBlocking {
        val store = AndroidLibraryStore(newPath())
        val showA = store.upsertPodcast(
            "https://example.com/a.xml",
            feed(
                "Alpha Show",
                episode("a1", "Apple news", 100L, description = "about fruit"),
                episode("a2", "100% done_! now", 200L),
            ),
        )
        store.upsertPodcast(
            "https://example.com/b.xml",
            feed("Beta Show", episode("b1", "Beta episode", 300L)),
        )
        val alphaEpisodes = store.listEpisodes(showA.id)
        val appleId = alphaEpisodes.first { it.guid == "a1" }.id
        val percentId = alphaEpisodes.first { it.guid == "a2" }.id
        store.setEpisodeCompleted(percentId, completed = true, durationMs = 600_000L, updatedAt = 10L)
        store.setEpisodeFavorited(appleId, favorited = true)

        val unplayed = store.listRecentEpisodes(10, 0, unplayedOnly = true)
        assertEquals(setOf("a1", "b1"), unplayed.map { it.episode.guid }.toSet())

        val favorites = store.listRecentEpisodes(10, 0, favoritesOnly = true)
        assertEquals(listOf("a1"), favorites.map { it.episode.guid })

        val byPodcast = store.listRecentEpisodes(10, 0, query = "alpha")
        assertEquals(setOf("a1", "a2"), byPodcast.map { it.episode.guid }.toSet())

        val byDescription = store.listRecentEpisodes(10, 0, query = "fruit")
        assertEquals(listOf("a1"), byDescription.map { it.episode.guid })

        val literalPercent = store.listRecentEpisodes(10, 0, query = "100%")
        assertEquals(listOf("a2"), literalPercent.map { it.episode.guid })
        assertTrue(store.listRecentEpisodes(10, 0, query = "%").none { it.episode.guid == "a1" })
        val literalUnderscore = store.listRecentEpisodes(10, 0, query = "done_!")
        assertEquals(listOf("a2"), literalUnderscore.map { it.episode.guid })
    }

    @Test
    fun openingLegacyDatabaseAddsChaptersUrlColumn() {
        val path = newPath()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL(
                """
                CREATE TABLE episodes (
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
        }

        AndroidLibraryStore(path)

        val db = SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY)
        val columns = db.rawQuery("PRAGMA table_info(episodes)", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(1))
            }
        }
        db.close()
        assertTrue("chapters_url" in columns)
    }
}
