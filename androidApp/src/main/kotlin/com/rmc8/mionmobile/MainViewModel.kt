package com.rmc8.mionmobile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(
        store = createPlatformStore(File(application.filesDir, "mionmobile.db").absolutePath),
        fetcher = createRssFetcher(),
    )

    val podcasts: StateFlow<List<Podcast>> = repository.podcasts

    private val _episodes = MutableStateFlow<List<Episode>>(emptyList())
    val episodes: StateFlow<List<Episode>> = _episodes.asStateFlow()

    private val _selectedEpisode = MutableStateFlow<Episode?>(null)
    val selectedEpisode: StateFlow<Episode?> = _selectedEpisode.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _adding = MutableStateFlow(false)
    val adding: StateFlow<Boolean> = _adding.asStateFlow()

    private val _stats = MutableStateFlow(LibraryStats(0, 0))
    val stats: StateFlow<LibraryStats> = _stats.asStateFlow()

    init {
        viewModelScope.launch {
            repository.load()
            refreshStats()
        }
    }

    fun refreshStats() {
        viewModelScope.launch { _stats.value = repository.libraryStats() }
    }

    fun addPodcast(url: String) {
        if (url.isBlank() || _adding.value) return
        _adding.value = true
        viewModelScope.launch {
            repository.addPodcast(url)
                .onSuccess {
                    _message.value = "追加しました: ${it.title}"
                    refreshStats()
                }
                .onFailure { _message.value = it.message ?: "追加に失敗しました" }
            _adding.value = false
        }
    }

    fun loadEpisodes(podcastId: Long) {
        viewModelScope.launch {
            _episodes.value = repository.episodes(podcastId)
        }
    }

    fun selectEpisode(episode: Episode) {
        _selectedEpisode.value = episode
    }

    suspend fun savedPositionMs(episodeId: Long): Long = repository.progress(episodeId)?.positionMs ?: 0L

    fun saveProgress(episodeId: Long, positionMs: Long, durationMs: Long) {
        viewModelScope.launch { repository.saveProgress(episodeId, positionMs, durationMs) }
    }

    fun clearMessage() {
        _message.value = null
    }
}
