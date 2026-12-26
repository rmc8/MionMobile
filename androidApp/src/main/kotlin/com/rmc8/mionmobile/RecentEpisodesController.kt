package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.RecentEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal interface EpisodeSearchSource {
    suspend fun recentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean,
        favoritesOnly: Boolean,
        query: String?,
    ): List<RecentEpisode>

    suspend fun searchEpisodes(query: String, limit: Int): List<RecentEpisode>
}

internal class RepositoryEpisodeSearchSource(
    private val repository: LibraryRepository,
) : EpisodeSearchSource {
    override suspend fun recentEpisodes(
        limit: Int,
        offset: Int,
        unplayedOnly: Boolean,
        favoritesOnly: Boolean,
        query: String?,
    ): List<RecentEpisode> = repository.recentEpisodes(
        limit = limit,
        offset = offset,
        unplayedOnly = unplayedOnly,
        favoritesOnly = favoritesOnly,
        query = query,
    )

    override suspend fun searchEpisodes(query: String, limit: Int): List<RecentEpisode> =
        repository.searchEpisodes(query, limit)
}

internal class RecentEpisodesController(
    private val source: EpisodeSearchSource,
    private val scope: CoroutineScope,
) {
    private val _episodes = MutableStateFlow<List<RecentEpisode>>(emptyList())
    val episodes: StateFlow<List<RecentEpisode>> = _episodes.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    private val _hasMore = MutableStateFlow(true)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()

    private val _unplayedOnly = MutableStateFlow(false)
    val unplayedOnly: StateFlow<Boolean> = _unplayedOnly.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private var refreshJob: Job? = null
    private var refreshGeneration = 0

    fun refresh() {
        refreshJob?.cancel()
        val generation = ++refreshGeneration
        _loading.value = true
        val filterQuery = _query.value.trim().ifEmpty { null }
        refreshJob = scope.launch {
            try {
                val page = source.recentEpisodes(
                    limit = PAGE_SIZE,
                    offset = 0,
                    unplayedOnly = _unplayedOnly.value,
                    favoritesOnly = _favoritesOnly.value,
                    query = filterQuery,
                )
                _episodes.value = page
                _hasMore.value = page.size == PAGE_SIZE
            } finally {
                if (generation == refreshGeneration) {
                    _loading.value = false
                }
            }
        }
    }

    fun loadMore() {
        if (_loading.value || _loadingMore.value || !_hasMore.value) return
        _loadingMore.value = true
        val offset = _episodes.value.size
        val filterQuery = _query.value.trim().ifEmpty { null }
        scope.launch {
            try {
                val page = source.recentEpisodes(
                    limit = PAGE_SIZE,
                    offset = offset,
                    unplayedOnly = _unplayedOnly.value,
                    favoritesOnly = _favoritesOnly.value,
                    query = filterQuery,
                )
                val existingIds = _episodes.value.mapTo(mutableSetOf()) { it.episode.id }
                val fresh = page.filter { existingIds.add(it.episode.id) }
                _episodes.value = _episodes.value + fresh
                _hasMore.value = page.size == PAGE_SIZE
            } finally {
                _loadingMore.value = false
            }
        }
    }

    fun setUnplayedOnly(enabled: Boolean) {
        if (_unplayedOnly.value == enabled) return
        _unplayedOnly.value = enabled
        refresh()
    }

    fun setFavoritesOnly(enabled: Boolean) {
        if (_favoritesOnly.value == enabled) return
        _favoritesOnly.value = enabled
        refresh()
    }

    fun setQuery(query: String) {
        if (_query.value == query) return
        _query.value = query
        refresh()
    }

    fun updateCompleted(episodeId: Long, completed: Boolean) {
        _episodes.value = _episodes.value.map { item ->
            if (item.episode.id == episodeId) item.copy(completed = completed) else item
        }
    }

    fun updateFavorited(episodeId: Long, favorited: Boolean) {
        _episodes.value = _episodes.value.map { item ->
            if (item.episode.id == episodeId) item.copy(isFavorited = favorited) else item
        }
    }

    companion object {
        const val PAGE_SIZE = 30
    }
}
