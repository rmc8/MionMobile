package com.rmc8.mionmobile

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.RssFetcher
import com.rmc8.mionmobile.shared.createPlatformStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistControllerTest {
    private lateinit var app: Application
    private lateinit var repository: LibraryRepository
    private lateinit var scope: CoroutineScope
    private lateinit var controller: PlaylistController
    private lateinit var episode: Episode
    private val messages = mutableListOf<String>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        val dbPath = File(app.filesDir, "playlist-test-${System.nanoTime()}.db").absolutePath
        repository = LibraryRepository(
            createPlatformStore(dbPath),
            object : RssFetcher {
                override suspend fun fetch(url: String): ParsedFeed = error("unused")
            },
        )
        episode = runBlocking {
            repository.importLocalAudio("Local", "Track", "file:///tmp/playlist-a.mp3", 120, 1000)
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        controller = PlaylistController(app, repository, scope) { messages += it }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out; playlists=${controller.playlists.value} messages=$messages")
            }
            Thread.sleep(10)
        }
    }

    @Test
    fun createBlankNameIsIgnoredAndCreateListFormatsName() {
        controller.createPlaylist("   ")
        assertTrue(controller.playlists.value.isEmpty())
        assertTrue(messages.isEmpty())

        controller.createPlaylist("  Road Trips  ")
        waitUntil { controller.playlists.value.isNotEmpty() }
        assertEquals("Road Trips", controller.playlists.value.single().name)
        assertEquals(app.getString(R.string.msg_playlist_created), messages.last())
    }

    @Test
    fun addLoadRemoveAndDeletePlaylistMaintainsStateAndMessages() {
        controller.createPlaylist("Favorites")
        waitUntil { controller.playlists.value.isNotEmpty() }
        val playlistId = controller.playlists.value.single().id

        controller.addToPlaylist(playlistId, episode.id)
        waitUntil { messages.size >= 2 }
        assertEquals(app.getString(R.string.msg_added_to_playlist), messages.last())

        controller.loadPlaylistEpisodes(playlistId)
        waitUntil { controller.playlistEpisodes.value.isNotEmpty() }
        assertEquals(episode.id, controller.playlistEpisodes.value.single().episode.id)

        controller.removeFromPlaylist(playlistId, episode.id)
        waitUntil { controller.playlistEpisodes.value.isEmpty() }
        assertEquals(app.getString(R.string.msg_removed_from_playlist), messages.last())

        controller.deletePlaylist(playlistId)
        waitUntil { controller.playlists.value.isEmpty() }
        assertEquals(app.getString(R.string.msg_playlist_deleted), messages.last())
    }

    @Test
    fun refreshLoadsExistingPlaylistsFromRepository() {
        runBlocking { repository.createPlaylist("Synced") }
        controller.refreshPlaylists()
        waitUntil { controller.playlists.value.isNotEmpty() }
        assertEquals(listOf("Synced"), controller.playlists.value.map { it.name })
    }
}
