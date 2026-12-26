package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.RecentEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class LocalSearchController(
    private val source: EpisodeSearchSource,
    private val scope: CoroutineScope,
) {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<List<RecentEpisode>>(emptyList())
    val results: StateFlow<List<RecentEpisode>> = _results.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private var job: Job? = null

    fun search(query: String) {
        _query.value = query
        job?.cancel()
        val term = query.trim()
        if (term.isEmpty()) {
            _results.value = emptyList()
            _loading.value = false
            return
        }
        _loading.value = true
        job = scope.launch {
            try {
                _results.value = source.searchEpisodes(term, 100)
            } finally {
                _loading.value = false
            }
        }
    }
}
