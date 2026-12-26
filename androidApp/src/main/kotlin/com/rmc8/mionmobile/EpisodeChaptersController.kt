package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class EpisodeChaptersController(
    private val fetchChapters: suspend (String) -> Result<List<EpisodeChapter>>,
    private val scope: CoroutineScope,
) {
    private val _chapters = MutableStateFlow<List<EpisodeChapter>>(emptyList())
    val chapters: StateFlow<List<EpisodeChapter>> = _chapters.asStateFlow()

    private var job: Job? = null
    private val cache = mutableMapOf<Long, List<EpisodeChapter>>()

    fun load(episode: Episode?) {
        job?.cancel()
        if (episode == null) {
            _chapters.value = emptyList()
            return
        }
        cache[episode.id]?.let {
            _chapters.value = it
            return
        }
        val url = episode.chaptersUrl?.trim().orEmpty()
        if (url.isEmpty()) {
            _chapters.value = emptyList()
            return
        }
        _chapters.value = emptyList()
        job = scope.launch {
            fetchChapters(url).onSuccess { chapters ->
                cache[episode.id] = chapters
                _chapters.value = chapters
            }
        }
    }
}
