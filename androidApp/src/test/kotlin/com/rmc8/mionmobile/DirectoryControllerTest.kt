package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.MionAddedPodcast
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastDirectory
import com.rmc8.mionmobile.shared.SearchPodcastsResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun podcast(
    id: Long = 1L,
    title: String = "Saved",
    feedUrl: String = "https://example.com/feed.xml",
) = Podcast(
    id = id,
    title = title,
    author = null,
    feedUrl = feedUrl,
    imageUrl = null,
    description = null,
)

private fun parsedFeed(title: String = "Fetched") = ParsedFeed(
    title = title,
    author = "Author",
    description = null,
    imageUrl = null,
    episodes = emptyList(),
)

private fun directoryPodcast(
    id: String = "dir-1",
    title: String = "Directory Title",
    rssUrl: String? = "https://example.com/feed.xml",
) = DirectoryPodcast(
    id = id,
    title = title,
    author = "Author",
    rssUrl = rssUrl,
    imageUrl = null,
    genre = null,
)

private class FakeDirectorySource : DirectorySource {
    var addGate: CompletableDeferred<Unit>? = null
    var addResult: (String) -> Result<Podcast> = { Result.success(podcast(feedUrl = it)) }
    var saveFetchedResult: (String, ParsedFeed) -> Result<Podcast> = { url, feed ->
        Result.success(podcast(feedUrl = url, title = feed.title))
    }
    var previewResult: (String) -> Result<ParsedFeed> = { Result.success(parsedFeed()) }
    var removeError: Throwable? = null
    val addedUrls = mutableListOf<String>()
    val savedFetched = mutableListOf<Pair<String, ParsedFeed>>()
    val removedIds = mutableListOf<Long>()

    override suspend fun addPodcast(feedUrl: String): Result<Podcast> {
        addGate?.await()
        addedUrls.add(feedUrl)
        return addResult(feedUrl)
    }

    override suspend fun saveFetchedPodcast(feedUrl: String, feed: ParsedFeed): Result<Podcast> {
        savedFetched.add(feedUrl to feed)
        return saveFetchedResult(feedUrl, feed)
    }

    override suspend fun previewFeed(feedUrl: String): Result<ParsedFeed> = previewResult(feedUrl)

    override suspend fun removePodcast(podcastId: Long) {
        removeError?.let { throw it }
        removedIds.add(podcastId)
    }
}

private class FakePodcastDirectory : PodcastDirectory {
    var searchHandler: suspend (String, String, String, Int, Int) -> SearchPodcastsResult =
        { _, _, _, page, _ -> SearchPodcastsResult(emptyList(), page, false) }
    var chartsHandler: suspend (String, String?, Int) -> List<DirectoryPodcast> =
        { _, _, _ -> emptyList() }
    var searchCalls = 0
    var chartsCalls = 0

    override suspend fun search(
        query: String,
        country: String,
        lang: String,
        page: Int,
        pageSize: Int,
    ): SearchPodcastsResult {
        searchCalls++
        return searchHandler(query, country, lang, page, pageSize)
    }

    override suspend fun topCharts(country: String, genreId: String?, limit: Int): List<DirectoryPodcast> {
        chartsCalls++
        return chartsHandler(country, genreId, limit)
    }
}

private class DirectoryHarness(scope: TestScope) {
    val source = FakeDirectorySource()
    val directory = FakePodcastDirectory()
    val podcasts = MutableStateFlow<List<Podcast>>(emptyList())
    val messages = mutableListOf<String>()
    val errors = mutableListOf<Pair<Throwable, Int>>()
    val removedPodcastCallbacks = mutableListOf<Long>()
    val mionUrls = mutableListOf<String>()
    var libraryChanged = 0
    var queueChanged = 0
    var mionServer = "https://mion.example"
    var mionKey = "key"
    var mionResult: suspend (String) -> Result<MionAddedPodcast> =
        { Result.failure(IllegalStateException("mion unavailable")) }

    val controller = DirectoryController(
        repository = source,
        directory = directory,
        scope = scope,
        mionServerUrl = { mionServer },
        mionApiKey = { mionKey },
        addPodcastViaMion = { url ->
            mionUrls.add(url)
            mionResult(url)
        },
        podcasts = podcasts,
        getString = { resId, arg -> "s$resId:$arg" },
        errorMessage = { err, resId ->
            errors.add(err to resId)
            "e$resId:${err.message}"
        },
        onLibraryChanged = { libraryChanged++ },
        onQueueChanged = { queueChanged++ },
        onPodcastRemoved = { removedPodcastCallbacks.add(it) },
        onMessage = { messages.add(it) },
    )
}

class DirectoryControllerTest {
    @Test
    fun addPodcast_blankOrAlreadySubscribed_isIgnored() = runTest {
        val h = DirectoryHarness(this)
        h.podcasts.value = listOf(podcast(feedUrl = "https://existing/feed.xml"))
        h.controller.addPodcast("   ")
        h.controller.addPodcast("https://existing/feed.xml")
        advanceUntilIdle()
        assertTrue(h.source.addedUrls.isEmpty())
        assertFalse(h.controller.adding.value)
        assertTrue(h.controller.subscribingUrls.value.isEmpty())
        assertTrue(h.messages.isEmpty())
    }

    @Test
    fun addPodcast_applePodcastsUrl_resolvesViaMionFirst() = runTest {
        val h = DirectoryHarness(this)
        h.mionResult = { url ->
            Result.success(
                MionAddedPodcast(
                    id = 1L,
                    rssUrl = "https://resolved.example.com/feed.xml",
                    title = "Resolved Show",
                    imageUrl = null,
                ),
            )
        }
        h.source.addResult = { Result.success(podcast(feedUrl = it, title = "Resolved Show")) }
        h.controller.addPodcast("https://podcasts.apple.com/jp/podcast/id123456")
        advanceUntilIdle()

        assertEquals(listOf("https://podcasts.apple.com/jp/podcast/id123456"), h.mionUrls)
        assertEquals(listOf("https://resolved.example.com/feed.xml"), h.source.addedUrls)
        assertTrue(h.errors.isEmpty())
    }

    @Test
    fun addPodcast_successTracksProgressAndNotifies() = runTest {
        val h = DirectoryHarness(this)
        val gate = CompletableDeferred<Unit>()
        h.source.addGate = gate
        h.controller.addPodcast("https://a/feed.xml")
        runCurrent()
        assertTrue(h.controller.adding.value)
        assertEquals(setOf("https://a/feed.xml"), h.controller.subscribingUrls.value)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(h.controller.adding.value)
        assertTrue(h.controller.subscribingUrls.value.isEmpty())
        assertEquals(listOf("https://a/feed.xml"), h.source.addedUrls)
        assertEquals(1, h.libraryChanged)
        assertEquals(listOf("s${R.string.msg_subscribed}:Saved"), h.messages)
    }

    @Test
    fun addPodcast_withOptimisticItem_publishesTempPodcastAndClearsOnSuccess() = runTest {
        val h = DirectoryHarness(this)
        val gate = CompletableDeferred<Unit>()
        h.source.addGate = gate
        val url = "https://a/feed.xml"
        h.controller.addPodcast(
            url,
            optimisticItem = directoryPodcast(title = "Optimistic").copy(rssUrl = url),
        )
        runCurrent()
        assertFalse(h.controller.adding.value)
        val optimistic = h.controller.optimisticPodcasts.value[url]
        assertNotNull(optimistic)
        assertEquals(-1L, optimistic!!.id)
        assertEquals("Optimistic", optimistic.title)
        assertEquals(setOf(url), h.controller.subscribingUrls.value)
        assertEquals(listOf("s${R.string.msg_subscribed}:Optimistic"), h.messages)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(h.controller.optimisticPodcasts.value.isEmpty())
        assertTrue(h.controller.subscribingUrls.value.isEmpty())
        assertEquals(listOf(url), h.source.addedUrls)
        assertEquals(1, h.libraryChanged)
        assertEquals(1, h.messages.size)
    }

    @Test
    fun addPodcast_failureClearsOptimisticStateAndReportsError() = runTest {
        val h = DirectoryHarness(this)
        val url = "https://a/feed.xml"
        h.source.addResult = { Result.failure(IllegalStateException("boom")) }
        h.controller.addPodcast(
            url,
            optimisticItem = directoryPodcast(title = "Optimistic").copy(rssUrl = url),
        )
        advanceUntilIdle()
        assertTrue(h.controller.optimisticPodcasts.value.isEmpty())
        assertTrue(h.controller.subscribingUrls.value.isEmpty())
        assertFalse(h.controller.adding.value)
        assertEquals(0, h.libraryChanged)
        assertEquals(
            listOf("s${R.string.msg_subscribed}:Optimistic", "e${R.string.error_add_failed}:boom"),
            h.messages,
        )
        assertEquals(1, h.errors.size)
    }

    @Test
    fun addPodcast_usesCachedPreviewFeedInsteadOfRefetching() = runTest {
        val h = DirectoryHarness(this)
        val url = "https://a/feed.xml"
        val feed = parsedFeed(title = "Previewed")
        h.source.previewResult = { Result.success(feed) }
        val item = directoryPodcast(title = "Previewed").copy(rssUrl = url)
        h.controller.openPreview(item)
        advanceUntilIdle()
        assertEquals(feed, h.controller.previewFeed.value)
        h.controller.addPodcast(url)
        advanceUntilIdle()
        assertEquals(listOf(url to feed), h.source.savedFetched)
        assertTrue(h.source.addedUrls.isEmpty())
        assertEquals(1, h.libraryChanged)
    }

    @Test
    fun addPodcast_youtubeUrl_usesMionWhenConfigured() = runTest {
        val h = DirectoryHarness(this)
        val youtubeUrl = "https://www.youtube.com/watch?v=abc"
        val rssUrl = "https://rss.example/feed.xml"
        h.mionResult = { Result.success(MionAddedPodcast(1L, rssUrl, "YT", null)) }
        h.controller.addPodcast(youtubeUrl)
        advanceUntilIdle()
        assertEquals(listOf(youtubeUrl), h.mionUrls)
        assertEquals(listOf(rssUrl), h.source.addedUrls)
        assertFalse(h.controller.adding.value)
    }

    @Test
    fun addPodcast_youtubeUrl_fallsBackToRepositoryWithoutMion() = runTest {
        val h = DirectoryHarness(this)
        h.mionServer = ""
        val youtubeUrl = "https://www.youtube.com/watch?v=abc"
        h.controller.addPodcast(youtubeUrl)
        advanceUntilIdle()
        assertTrue(h.mionUrls.isEmpty())
        assertEquals(listOf(youtubeUrl), h.source.addedUrls)
    }

    @Test
    fun unsubscribePodcast_negativeId_removesPendingOptimisticEntry() = runTest {
        val h = DirectoryHarness(this)
        val gate = CompletableDeferred<Unit>()
        h.source.addGate = gate
        val url = "https://a/feed.xml"
        h.controller.addPodcast(url, optimisticItem = directoryPodcast(title = "Optimistic").copy(rssUrl = url))
        runCurrent()
        assertEquals(setOf(url), h.controller.optimisticPodcasts.value.keys)

        h.controller.unsubscribePodcast(-1L, "Optimistic", url)
        advanceUntilIdle()
        assertTrue(h.controller.optimisticPodcasts.value.isEmpty())
        assertTrue(h.controller.subscribingUrls.value.isEmpty())
        assertTrue(h.source.addedUrls.isEmpty())
        assertTrue(h.controller.optimisticUnsubscribedIds.value.isEmpty())
        assertTrue(h.removedPodcastCallbacks.isEmpty())
        assertEquals(
            listOf("s${R.string.msg_subscribed}:Optimistic", "s${R.string.msg_unsubscribed}:Optimistic"),
            h.messages,
        )
    }

    @Test
    fun unsubscribePodcast_positiveId_tracksOptimisticStateAndNotifies() = runTest {
        val h = DirectoryHarness(this)
        h.podcasts.value = listOf(podcast(id = 5L, feedUrl = "https://p/feed.xml"))
        h.controller.unsubscribePodcast(5L, "Title")
        assertEquals(setOf(5L), h.controller.optimisticUnsubscribedIds.value)
        assertEquals(listOf(5L), h.removedPodcastCallbacks)
        assertEquals(listOf("s${R.string.msg_unsubscribed}:Title"), h.messages)

        advanceUntilIdle()
        assertTrue(h.controller.optimisticUnsubscribedIds.value.isEmpty())
        assertEquals(listOf(5L), h.source.removedIds)
        assertEquals(1, h.libraryChanged)
        assertEquals(1, h.queueChanged)
    }

    @Test
    fun unsubscribePodcast_repositoryFailure_reportsErrorAndClearsState() = runTest {
        val h = DirectoryHarness(this)
        h.source.removeError = IllegalStateException("boom")
        h.controller.unsubscribePodcast(5L, "Title")
        advanceUntilIdle()
        assertTrue(h.controller.optimisticUnsubscribedIds.value.isEmpty())
        assertEquals(
            listOf("s${R.string.msg_unsubscribed}:Title", "e${R.string.error_unknown}:boom"),
            h.messages,
        )
    }

    @Test
    fun searchPodcasts_successFailureAndBlankQuery() = runTest {
        val h = DirectoryHarness(this)
        val results = listOf(directoryPodcast(id = "r1", title = "Result"))
        h.directory.searchHandler = { _, _, _, page, _ -> SearchPodcastsResult(results, page, true) }
        h.controller.searchPodcasts(" topic ", "JP", "ja_jp", 2)
        advanceUntilIdle()
        assertEquals(results, h.controller.searchResults.value)
        assertEquals(2, h.controller.searchPage.value)
        assertTrue(h.controller.searchHasMore.value)
        assertTrue(h.controller.hasSearched.value)
        assertFalse(h.controller.searching.value)
        assertNull(h.controller.searchError.value)

        val callsAfterSuccess = h.directory.searchCalls
        h.controller.searchPodcasts("   ", "JP", "ja_jp")
        advanceUntilIdle()
        assertEquals(callsAfterSuccess, h.directory.searchCalls)

        h.directory.searchHandler = { _, _, _, _, _ -> throw IllegalStateException("net") }
        h.controller.searchPodcasts("again", "JP", "ja_jp")
        advanceUntilIdle()
        assertEquals("e${R.string.error_search_failed}:net", h.controller.searchError.value)
        assertTrue(h.controller.searchResults.value.isEmpty())
        assertFalse(h.controller.searchHasMore.value)
        assertFalse(h.controller.searching.value)
    }

    @Test
    fun loadCharts_cachesByKeyAndSupportsForceAndFailure() = runTest {
        val h = DirectoryHarness(this)
        val charts = listOf(directoryPodcast(id = "c1", title = "Chart"))
        h.directory.chartsHandler = { _, _, _ -> charts }
        h.controller.loadCharts("JP", null, 20)
        advanceUntilIdle()
        assertEquals(charts, h.controller.charts.value)
        assertEquals(1, h.directory.chartsCalls)

        h.controller.loadCharts("JP", null, 20)
        advanceUntilIdle()
        assertEquals(1, h.directory.chartsCalls)

        h.controller.loadCharts("JP", null, 20, force = true)
        advanceUntilIdle()
        assertEquals(2, h.directory.chartsCalls)

        h.controller.loadCharts("US", "1301", 50)
        advanceUntilIdle()
        assertEquals(3, h.directory.chartsCalls)

        h.directory.chartsHandler = { _, _, _ -> throw IllegalStateException("bad") }
        h.controller.loadCharts("US", "1301", 50, force = true)
        advanceUntilIdle()
        assertEquals("e${R.string.error_charts_failed}:bad", h.controller.chartsError.value)
        assertTrue(h.controller.charts.value.isEmpty())
        assertFalse(h.controller.chartsLoading.value)
    }

    @Test
    fun openPreview_andClosePreview_manageState() = runTest {
        val h = DirectoryHarness(this)
        val feed = parsedFeed(title = "Preview")
        h.source.previewResult = { Result.success(feed) }
        val item = directoryPodcast(id = "p1", title = "Preview").copy(rssUrl = "https://p/feed.xml")
        h.controller.openPreview(item)
        advanceUntilIdle()
        assertEquals(item, h.controller.previewSeed.value)
        assertEquals(feed, h.controller.previewFeed.value)
        assertFalse(h.controller.previewLoading.value)
        assertNull(h.controller.previewError.value)

        h.controller.closePreview()
        assertNull(h.controller.previewSeed.value)
        assertNull(h.controller.previewFeed.value)
        assertNull(h.controller.previewError.value)
        assertFalse(h.controller.previewLoading.value)

        val noRss = directoryPodcast(id = "p2").copy(rssUrl = "  ")
        h.controller.openPreview(noRss)
        assertNull(h.controller.previewSeed.value)
        assertFalse(h.controller.previewLoading.value)

        h.source.previewResult = { Result.failure(IllegalStateException("badfeed")) }
        val failing = directoryPodcast(id = "p3").copy(rssUrl = "https://bad/feed.xml")
        h.controller.openPreview(failing)
        advanceUntilIdle()
        assertEquals(failing, h.controller.previewSeed.value)
        assertEquals("e${R.string.error_preview_failed}:badfeed", h.controller.previewError.value)
        assertFalse(h.controller.previewLoading.value)
    }
}
