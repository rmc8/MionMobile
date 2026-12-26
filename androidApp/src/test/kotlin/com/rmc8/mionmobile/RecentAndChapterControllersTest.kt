package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import com.rmc8.mionmobile.shared.RecentEpisode
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun recentItem(id: Long, title: String = "Episode $id") = RecentEpisode(
    episode = Episode(
        id = id,
        podcastId = 1L,
        guid = "guid-$id",
        title = title,
        audioUrl = "https://example.com/$id.mp3",
        durationSeconds = 60L,
        publishedAt = id,
        description = null,
    ),
    podcastTitle = "Podcast",
    podcastImageUrl = null,
)

private class FakeEpisodeSearchSource : EpisodeSearchSource {
    data class RecentCall(
        val limit: Int,
        val offset: Int,
        val unplayedOnly: Boolean,
        val favoritesOnly: Boolean,
        val query: String?,
    )

    val recentCalls = mutableListOf<RecentCall>()
    val searchCalls = mutableListOf<Pair<String, Int>>()
    var recentResult: (RecentCall) -> List<RecentEpisode> = { emptyList() }
    var searchResult: (String) -> List<RecentEpisode> = { emptyList() }

    override suspend fun recentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean,
        favoritesOnly: Boolean,
        query: String?,
    ): List<RecentEpisode> {
        val call = RecentCall(limit, offset, unplayedOnly, favoritesOnly, query)
        recentCalls += call
        return recentResult(call)
    }

    override suspend fun searchEpisodes(query: String, limit: Int): List<RecentEpisode> {
        searchCalls += query to limit
        return searchResult(query)
    }
}

class RecentEpisodesControllerTest {
    @Test
    fun refreshPassesDefaultFiltersAndUpdatesState() = runTest {
        val source = FakeEpisodeSearchSource()
        source.recentResult = { listOf(recentItem(1), recentItem(2)) }
        val controller = RecentEpisodesController(source, this)

        controller.refresh()
        advanceUntilIdle()

        assertEquals(1, source.recentCalls.size)
        val call = source.recentCalls.single()
        assertEquals(RecentEpisodesController.PAGE_SIZE, call.limit)
        assertEquals(0, call.offset)
        assertFalse(call.unplayedOnly)
        assertFalse(call.favoritesOnly)
        assertEquals(null, call.query)
        assertEquals(listOf(1L, 2L), controller.episodes.value.map { it.episode.id })
        assertFalse(controller.hasMore.value)
        assertFalse(controller.loading.value)
    }

    @Test
    fun filterChangesPassTrimmedQueryAndRefresh() = runTest {
        val source = FakeEpisodeSearchSource()
        val controller = RecentEpisodesController(source, this)

        controller.setUnplayedOnly(true)
        advanceUntilIdle()
        controller.setFavoritesOnly(true)
        advanceUntilIdle()
        controller.setQuery("  news  ")
        advanceUntilIdle()

        val last = source.recentCalls.last()
        assertTrue(last.unplayedOnly)
        assertTrue(last.favoritesOnly)
        assertEquals("news", last.query)
        assertEquals(3, source.recentCalls.size)

        controller.setQuery("   ")
        advanceUntilIdle()
        assertEquals(null, source.recentCalls.last().query)
    }

    @Test
    fun hasMoreWhenPageIsFullAndLoadMoreUsesOffsetWithoutDuplicates() = runTest {
        val source = FakeEpisodeSearchSource()
        source.recentResult = { call ->
            if (call.offset == 0) {
                (1L..RecentEpisodesController.PAGE_SIZE).map { recentItem(it) }
            } else {
                listOf(recentItem(30), recentItem(31))
            }
        }
        val controller = RecentEpisodesController(source, this)

        controller.refresh()
        advanceUntilIdle()
        assertTrue(controller.hasMore.value)

        controller.loadMore()
        advanceUntilIdle()

        assertEquals(RecentEpisodesController.PAGE_SIZE, source.recentCalls.last().offset)
        assertEquals(RecentEpisodesController.PAGE_SIZE + 1, controller.episodes.value.size)
        assertFalse(controller.hasMore.value)
    }

    @Test
    fun updateHelpersMutateMatchingEpisodeOnly() = runTest {
        val source = FakeEpisodeSearchSource()
        source.recentResult = { listOf(recentItem(1), recentItem(2)) }
        val controller = RecentEpisodesController(source, this)
        controller.refresh()
        advanceUntilIdle()

        controller.updateCompleted(1L, true)
        controller.updateFavorited(2L, true)

        val items = controller.episodes.value
        assertTrue(items[0].completed)
        assertFalse(items[0].isFavorited)
        assertFalse(items[1].completed)
        assertTrue(items[1].isFavorited)
    }
}

class LocalSearchControllerTest {
    @Test
    fun blankQueryClearsWithoutCallingSource() = runTest {
        val source = FakeEpisodeSearchSource()
        val controller = LocalSearchController(source, this)

        controller.search("   ")
        advanceUntilIdle()

        assertTrue(source.searchCalls.isEmpty())
        assertTrue(controller.results.value.isEmpty())
        assertFalse(controller.loading.value)
        assertEquals("   ", controller.query.value)
    }

    @Test
    fun searchTrimsQueryAndStoresResults() = runTest {
        val source = FakeEpisodeSearchSource()
        source.searchResult = { listOf(recentItem(7, "Found")) }
        val controller = LocalSearchController(source, this)

        controller.search("  found  ")
        advanceUntilIdle()

        assertEquals(listOf("found" to 100), source.searchCalls)
        assertEquals(listOf(7L), controller.results.value.map { it.episode.id })
        assertFalse(controller.loading.value)
    }

    @Test
    fun emptyQueryAfterResultsClearsResults() = runTest {
        val source = FakeEpisodeSearchSource()
        source.searchResult = { listOf(recentItem(1)) }
        val controller = LocalSearchController(source, this)
        controller.search("a")
        advanceUntilIdle()

        controller.search("")
        advanceUntilIdle()

        assertTrue(controller.results.value.isEmpty())
        assertEquals(1, source.searchCalls.size)
    }
}

class EpisodeChaptersControllerTest {
    private fun episode(id: Long, chaptersUrl: String?) = Episode(
        id = id,
        podcastId = 1L,
        guid = "guid-$id",
        title = "Episode $id",
        audioUrl = "https://example.com/$id.mp3",
        durationSeconds = 600L,
        publishedAt = id,
        description = null,
        chaptersUrl = chaptersUrl,
    )

    @Test
    fun loadsChaptersAndCachesByEpisodeId() = runTest {
        val requested = mutableListOf<String>()
        val chapters = listOf(EpisodeChapter(0L, "Intro"), EpisodeChapter(60_000L, "Main"))
        val controller = EpisodeChaptersController(
            fetchChapters = { url ->
                requested += url
                Result.success(chapters)
            },
            scope = this,
        )

        controller.load(episode(1L, " https://example.com/chapters.json "))
        advanceUntilIdle()
        assertEquals(listOf("https://example.com/chapters.json"), requested)
        assertEquals(chapters, controller.chapters.value)

        controller.load(episode(1L, "https://example.com/chapters.json"))
        advanceUntilIdle()
        assertEquals(1, requested.size)
        assertEquals(chapters, controller.chapters.value)
    }

    @Test
    fun blankUrlClearsChaptersWithoutFetching() = runTest {
        var calls = 0
        val controller = EpisodeChaptersController(
            fetchChapters = {
                calls++
                Result.success(emptyList())
            },
            scope = this,
        )

        controller.load(episode(2L, "   "))
        advanceUntilIdle()

        assertEquals(0, calls)
        assertTrue(controller.chapters.value.isEmpty())
    }

    @Test
    fun failureIsNotCachedAndRetriesOnNextLoad() = runTest {
        var calls = 0
        val controller = EpisodeChaptersController(
            fetchChapters = {
                calls++
                if (calls == 1) Result.failure(IllegalStateException("boom"))
                else Result.success(listOf(EpisodeChapter(1_000L, "Recovered")))
            },
            scope = this,
        )

        controller.load(episode(3L, "https://example.com/c.json"))
        advanceUntilIdle()
        assertTrue(controller.chapters.value.isEmpty())

        controller.load(episode(3L, "https://example.com/c.json"))
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(listOf("Recovered"), controller.chapters.value.map { it.title })
    }

    @Test
    fun nullEpisodeClearsChapters() = runTest {
        val controller = EpisodeChaptersController(
            fetchChapters = { Result.success(listOf(EpisodeChapter(0L, "Intro"))) },
            scope = this,
        )
        controller.load(episode(4L, "https://example.com/c.json"))
        advanceUntilIdle()

        controller.load(null)
        advanceUntilIdle()

        assertTrue(controller.chapters.value.isEmpty())
    }
}
