package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionAddedPodcast
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.PodcastDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal interface DirectorySource {
    suspend fun addPodcast(feedUrl: String): Result<Podcast>
    suspend fun saveFetchedPodcast(feedUrl: String, feed: ParsedFeed): Result<Podcast>
    suspend fun previewFeed(feedUrl: String): Result<ParsedFeed>
    suspend fun removePodcast(podcastId: Long)
}

internal class RepositoryDirectorySource(private val repository: LibraryRepository) : DirectorySource {
    override suspend fun addPodcast(feedUrl: String): Result<Podcast> = repository.addPodcast(feedUrl)
    override suspend fun saveFetchedPodcast(feedUrl: String, feed: ParsedFeed): Result<Podcast> =
        repository.saveFetchedPodcast(feedUrl, feed)
    override suspend fun previewFeed(feedUrl: String): Result<ParsedFeed> = repository.previewFeed(feedUrl)
    override suspend fun removePodcast(podcastId: Long) = repository.removePodcast(podcastId)
}

internal class DirectoryController(
    private val repository: DirectorySource,
    private val directory: PodcastDirectory,
    private val scope: CoroutineScope,
    private val mionServerUrl: () -> String,
    private val mionApiKey: () -> String,
    private val addPodcastViaMion: suspend (String) -> Result<MionAddedPodcast>,
    private val podcasts: StateFlow<List<Podcast>>,
    private val getString: (Int, Any?) -> String,
    private val errorMessage: (Throwable, Int) -> String,
    private val onLibraryChanged: () -> Unit,
    private val onQueueChanged: () -> Unit,
    private val onPodcastRemoved: (Long) -> Unit,
    private val onMessage: (String) -> Unit,
) {
    private val _subscribingUrls = MutableStateFlow<Set<String>>(emptySet())
    val subscribingUrls: StateFlow<Set<String>> = _subscribingUrls.asStateFlow()

    private val _optimisticPodcasts = MutableStateFlow<Map<String, Podcast>>(emptyMap())
    val optimisticPodcasts: StateFlow<Map<String, Podcast>> = _optimisticPodcasts.asStateFlow()

    private val _optimisticUnsubscribedIds = MutableStateFlow<Set<Long>>(emptySet())
    val optimisticUnsubscribedIds: StateFlow<Set<Long>> = _optimisticUnsubscribedIds.asStateFlow()

    private val activeSubscribeJobs = mutableMapOf<String, Job>()
    private var nextTempPodcastId = -1L

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    private val _searchResults = MutableStateFlow<List<DirectoryPodcast>>(emptyList())
    val searchResults: StateFlow<List<DirectoryPodcast>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _hasSearched = MutableStateFlow(false)
    val hasSearched: StateFlow<Boolean> = _hasSearched.asStateFlow()

    private val _searchPage = MutableStateFlow(1)
    val searchPage: StateFlow<Int> = _searchPage.asStateFlow()

    private val _searchHasMore = MutableStateFlow(false)
    val searchHasMore: StateFlow<Boolean> = _searchHasMore.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _charts = MutableStateFlow<List<DirectoryPodcast>>(emptyList())
    val charts: StateFlow<List<DirectoryPodcast>> = _charts.asStateFlow()

    private val _chartsLoading = MutableStateFlow(false)
    val chartsLoading: StateFlow<Boolean> = _chartsLoading.asStateFlow()

    private val _chartsError = MutableStateFlow<String?>(null)
    val chartsError: StateFlow<String?> = _chartsError.asStateFlow()
    private var loadedChartsKey: String? = null

    private val _previewSeed = MutableStateFlow<DirectoryPodcast?>(null)
    val previewSeed: StateFlow<DirectoryPodcast?> = _previewSeed.asStateFlow()

    private val _previewFeed = MutableStateFlow<ParsedFeed?>(null)
    val previewFeed: StateFlow<ParsedFeed?> = _previewFeed.asStateFlow()

    private val _previewLoading = MutableStateFlow(false)
    val previewLoading: StateFlow<Boolean> = _previewLoading.asStateFlow()

    private val _previewError = MutableStateFlow<String?>(null)
    val previewError: StateFlow<String?> = _previewError.asStateFlow()

    fun addPodcast(url: String, optimisticItem: DirectoryPodcast? = null) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        if (trimmed in _subscribingUrls.value) return
        if (podcasts.value.any { it.feedUrl == trimmed && it.id !in _optimisticUnsubscribedIds.value }) return

        val needsMionResolution = trimmed.contains("youtube.com", ignoreCase = true) ||
            trimmed.contains("youtu.be", ignoreCase = true) ||
            trimmed.contains("podcasts.apple.com", ignoreCase = true) ||
            trimmed.contains("itunes.apple.com", ignoreCase = true)
        if (needsMionResolution && mionServerUrl().isNotBlank() && mionApiKey().isNotBlank()) {
            if (_adding.value) return
            _adding.value = true
            scope.launch {
                addPodcastViaMion(trimmed)
                    .onSuccess { added ->
                        if (added.rssUrl.isNotBlank() && added.rssUrl != trimmed) {
                            addPodcast(added.rssUrl)
                        }
                    }
                    .onFailure { err ->
                        onMessage(errorMessage(err, R.string.error_add_failed))
                    }
                _adding.value = false
            }
            return
        }

        val cachedFeed = if (_previewSeed.value?.rssUrl?.trim() == trimmed) _previewFeed.value else null
        val optimisticTitle = cachedFeed?.title?.takeIf { it.isNotBlank() }
            ?: optimisticItem?.title
            ?: trimmed
        val optimisticPodcast = optimisticItem?.let {
            Podcast(
                id = nextTempPodcastId--,
                title = optimisticTitle,
                author = cachedFeed?.author ?: it.author,
                feedUrl = trimmed,
                imageUrl = cachedFeed?.imageUrl ?: it.imageUrl,
                description = cachedFeed?.description,
            )
        }

        if (optimisticPodcast != null) {
            _optimisticPodcasts.value = _optimisticPodcasts.value + (trimmed to optimisticPodcast)
            onMessage(getString(R.string.msg_subscribed, optimisticPodcast.title))
        }
        _adding.value = optimisticItem == null
        _subscribingUrls.value = _subscribingUrls.value + trimmed

        val job = scope.launch {
            try {
                val result = if (cachedFeed != null) {
                    repository.saveFetchedPodcast(trimmed, cachedFeed)
                } else {
                    repository.addPodcast(trimmed)
                }
                result
                    .onSuccess { saved ->
                        _optimisticPodcasts.value = _optimisticPodcasts.value - trimmed
                        if (optimisticPodcast == null) {
                            onMessage(getString(R.string.msg_subscribed, saved.title))
                        }
                        onLibraryChanged()
                    }
                    .onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        _optimisticPodcasts.value = _optimisticPodcasts.value - trimmed
                        onMessage(errorMessage(err, R.string.error_add_failed))
                    }
            } finally {
                activeSubscribeJobs.remove(trimmed)
                _subscribingUrls.value = _subscribingUrls.value - trimmed
                if (optimisticItem == null) _adding.value = false
            }
        }
        activeSubscribeJobs[trimmed] = job
    }

    fun unsubscribePodcast(podcastId: Long, title: String, feedUrl: String? = null) {
        if (podcastId < 0L) {
            if (feedUrl != null) {
                activeSubscribeJobs.remove(feedUrl)?.cancel()
                _optimisticPodcasts.value = _optimisticPodcasts.value - feedUrl
                _subscribingUrls.value = _subscribingUrls.value - feedUrl
            }
            onMessage(getString(R.string.msg_unsubscribed, title))
            return
        }
        if (podcastId in _optimisticUnsubscribedIds.value) return
        _optimisticUnsubscribedIds.value = _optimisticUnsubscribedIds.value + podcastId
        onPodcastRemoved(podcastId)
        onMessage(getString(R.string.msg_unsubscribed, title))

        scope.launch {
            try {
                repository.removePodcast(podcastId)
                onLibraryChanged()
                onQueueChanged()
            } catch (err: Throwable) {
                onMessage(errorMessage(err, R.string.error_unknown))
            } finally {
                _optimisticUnsubscribedIds.value = _optimisticUnsubscribedIds.value - podcastId
            }
        }
    }

    fun searchPodcasts(query: String, country: String, lang: String, page: Int = 1) {
        val term = query.trim()
        if (term.isEmpty()) return
        _searching.value = true
        _hasSearched.value = true
        _searchError.value = null
        scope.launch {
            runCatching {
                directory.search(
                    query = term,
                    country = country,
                    lang = lang,
                    page = page,
                    pageSize = SEARCH_PAGE_SIZE,
                )
            }.onSuccess { res ->
                _searchResults.value = res.results
                _searchPage.value = res.page
                _searchHasMore.value = res.hasMore
            }.onFailure { err ->
                _searchError.value = errorMessage(err, R.string.error_search_failed)
                _searchResults.value = emptyList()
                _searchHasMore.value = false
            }
            _searching.value = false
        }
    }

    fun loadCharts(country: String, genreId: String?, limit: Int, force: Boolean = false) {
        val key = "$country:${genreId ?: "all"}:$limit"
        if (!force && key == loadedChartsKey && _charts.value.isNotEmpty()) return
        _chartsLoading.value = true
        _chartsError.value = null
        scope.launch {
            runCatching {
                directory.topCharts(country = country, genreId = genreId, limit = limit)
            }.onSuccess { list ->
                _charts.value = list
                loadedChartsKey = key
            }.onFailure { err ->
                _chartsError.value = errorMessage(err, R.string.error_charts_failed)
                _charts.value = emptyList()
            }
            _chartsLoading.value = false
        }
    }

    fun openPreview(item: DirectoryPodcast) {
        val url = item.rssUrl?.takeIf { it.isNotBlank() } ?: return
        _previewSeed.value = item
        _previewFeed.value = null
        _previewError.value = null
        _previewLoading.value = true
        scope.launch {
            repository.previewFeed(url)
                .onSuccess { feed ->
                    if (_previewSeed.value?.rssUrl == url) {
                        _previewFeed.value = feed
                    }
                }
                .onFailure { err ->
                    if (_previewSeed.value?.rssUrl == url) {
                        _previewError.value = errorMessage(err, R.string.error_preview_failed)
                    }
                }
            if (_previewSeed.value?.rssUrl == url) {
                _previewLoading.value = false
            }
        }
    }

    fun closePreview() {
        _previewSeed.value = null
        _previewFeed.value = null
        _previewError.value = null
        _previewLoading.value = false
    }

    companion object {
        private const val SEARCH_PAGE_SIZE = 15
    }
}
