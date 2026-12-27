package com.rmc8.mionmobile

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.rmc8.mionmobile.shared.Episode
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainViewModelTest {
    private lateinit var app: Application
    private lateinit var server: HttpServer
    private lateinit var feedUrl: String
    private var feedRequests = 0

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("mion_prefs", 0).edit().clear().commit()
        File(app.filesDir, "mionmobile.db").delete()
        File(app.filesDir, "mionmobile.db-wal").delete()
        File(app.filesDir, "mionmobile.db-shm").delete()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/feed.xml") { exchange ->
            feedRequests++
            val body = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
                <channel>
                <title>Test Show</title>
                <item>
                <title>Ep One</title>
                <guid>g-1</guid>
                <enclosure url="http://127.0.0.1:${server.address.port}/one.mp3" type="audio/mpeg"/>
                <itunes:duration>01:30</itunes:duration>
                </item>
                <item>
                <title>Ep Two</title>
                <guid>g-2</guid>
                <enclosure url="http://127.0.0.1:${server.address.port}/two.mp3" type="audio/mpeg"/>
                <itunes:duration>02:00</itunes:duration>
                </item>
                </channel></rss>
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        feedUrl = "http://127.0.0.1:${server.address.port}/feed.xml"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun idleMain() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            idleMain()
            if (condition()) return
            if (System.currentTimeMillis() > deadline) throw AssertionError("Timed out waiting for ViewModel state")
            Thread.sleep(10)
        }
    }

    private fun seedLibrary(viewModel: MainViewModel): List<Episode> {
        idleMain()
        viewModel.addPodcast(feedUrl)
        waitUntil {
            viewModel.podcasts.value.isNotEmpty() &&
                !viewModel.adding.value &&
                viewModel.optimisticPodcasts.value.isEmpty() &&
                viewModel.stats.value.podcastCount == 1 &&
                viewModel.stats.value.episodeCount == 2
        }
        val podcast = viewModel.podcasts.value.single()
        assertEquals("Test Show", podcast.title)
        assertEquals(1, viewModel.stats.value.podcastCount)
        assertEquals(2, viewModel.stats.value.episodeCount)
        viewModel.loadEpisodes(podcast.id)
        waitUntil { viewModel.episodes.value.size == 2 }
        return viewModel.episodes.value
    }

    @Test
    fun addPodcastLoadsFeedAndPopulatesEpisodesAndStats() {
        val viewModel = MainViewModel(app)
        val episodes = seedLibrary(viewModel)
        assertEquals(setOf("Ep One", "Ep Two"), episodes.map { it.title }.toSet())
        assertEquals(setOf(90L, 120L), episodes.map { it.durationSeconds }.toSet())
        assertEquals(1, feedRequests)
        assertEquals(app.getString(R.string.msg_subscribed, "Test Show"), viewModel.message.value)
    }

    @Test
    fun restoreSelectedEpisodeRestoresWhenSelectionIsMissing() {
        val viewModel = MainViewModel(app)
        val episodes = seedLibrary(viewModel)
        val first = episodes.first { it.title == "Ep One" }
        val second = episodes.first { it.title == "Ep Two" }

        assertNull(viewModel.selectedEpisode.value)
        viewModel.restoreSelectedEpisode(first.id)
        waitUntil { viewModel.selectedEpisode.value?.id == first.id }

        viewModel.playEpisodeAt(second)
        viewModel.restoreSelectedEpisode(first.id)
        idleMain()
        assertEquals(second.id, viewModel.selectedEpisode.value?.id)
    }

    @Test
    fun selectionPendingSeekAndQueueOperationsUpdateState() {
        val viewModel = MainViewModel(app)
        val episodes = seedLibrary(viewModel)
        val first = episodes.first { it.title == "Ep One" }
        val second = episodes.first { it.title == "Ep Two" }

        viewModel.playEpisodeAt(first)
        assertEquals(first.id, viewModel.selectedEpisode.value?.id)
        val requestBefore = viewModel.playRequestId.value
        viewModel.playEpisodeAt(second, startPositionMs = 12_345L)
        assertEquals(second.id, viewModel.selectedEpisode.value?.id)
        assertEquals(requestBefore + 1L, viewModel.playRequestId.value)
        assertEquals(12_345L, viewModel.consumePendingSeekMs())
        assertNull(viewModel.consumePendingSeekMs())

        // Re-playing the same episode must still trigger a new load, and a stale seek must not leak.
        viewModel.playEpisodeAt(second, startPositionMs = 0L)
        val requestBeforeReplay = viewModel.playRequestId.value
        viewModel.playEpisodeAt(second)
        assertEquals(requestBeforeReplay + 1L, viewModel.playRequestId.value)
        assertNull(viewModel.consumePendingSeekMs())

        viewModel.enqueueEpisode(first.id)
        waitUntil { viewModel.queue.value.size == 1 }
        viewModel.enqueueEpisode(second.id)
        waitUntil { viewModel.queue.value.size == 2 }
        assertEquals(setOf(first.id, second.id), viewModel.queue.value.map { it.episode.id }.toSet())

        viewModel.removeFromQueue(first.id, showMessage = false)
        waitUntil { viewModel.queue.value.size == 1 }
        assertEquals(second.id, viewModel.queue.value.single().episode.id)

        val initialAutoPlay = viewModel.autoPlay.value
        viewModel.toggleAutoPlay()
        assertEquals(!initialAutoPlay, viewModel.autoPlay.value)

        viewModel.clearQueue()
        waitUntil { viewModel.queue.value.isEmpty() }
    }

    @Test
    fun progressHistoryBookmarksFavoritesAndCompletionUpdateState() {
        val viewModel = MainViewModel(app)
        val episodes = seedLibrary(viewModel)
        val first = episodes.first { it.title == "Ep One" }

        waitUntil { viewModel.recentEpisodes.value.size == 2 }
        val recent = viewModel.recentEpisodes.value.first { it.episode.id == first.id }
        assertFalse(recent.completed)

        viewModel.saveProgress(first.id, 12_345L, 90_000L)
        waitUntil { runBlocking { viewModel.savedPositionMs(first.id) } == 12_345L }

        viewModel.refreshHistory()
        waitUntil { viewModel.history.value.any { it.episode.id == first.id } }

        viewModel.addBookmark(first.id, 42, "note")
        waitUntil { viewModel.message.value != null && viewModel.episodeBookmarks.value.isNotEmpty() }
        val bookmark = viewModel.episodeBookmarks.value.single()
        assertEquals(42L, bookmark.positionSeconds)

        viewModel.deleteBookmark(first.id, bookmark.id)
        waitUntil {
            viewModel.episodeBookmarks.value.isEmpty() &&
                viewModel.message.value == app.getString(R.string.msg_bookmark_deleted)
        }

        viewModel.toggleEpisodeFavorite(first.id, first.podcastId, current = false)
        waitUntil { viewModel.recentEpisodes.value.first { it.episode.id == first.id }.isFavorited }

        viewModel.toggleRecentEpisodeCompleted(viewModel.recentEpisodes.value.first { it.episode.id == first.id })
        waitUntil { viewModel.recentEpisodes.value.first { it.episode.id == first.id }.completed }
        assertNotNull(viewModel.recentEpisodes.value.first { it.episode.id == first.id }.completed)
    }

    @Test
    fun settingsDelegatesPersistThroughStore() {
        val viewModel = MainViewModel(app)
        idleMain()
        viewModel.setThemeMode(com.rmc8.mionmobile.ui.ThemeMode.DARK)
        viewModel.setAccentColor(com.rmc8.mionmobile.ui.AccentColor.BLUE)
        viewModel.setDownloadLimitCount(4)
        viewModel.setDownloadLimitMb(100)
        viewModel.toggleAutoPlay()

        val reloaded = MionSettingsStore(app)
        assertEquals(com.rmc8.mionmobile.ui.ThemeMode.DARK, reloaded.themeMode.value)
        assertEquals(com.rmc8.mionmobile.ui.AccentColor.BLUE, reloaded.accentColor.value)
        assertEquals(4, reloaded.downloadLimitCount.value)
        assertEquals(100, reloaded.downloadLimitMb.value)
        assertEquals(viewModel.autoPlay.value, app.getSharedPreferences("mion_prefs", 0).getBoolean("mion-queue-autoplay", true))
    }
}
