package com.rmc8.mionmobile

import android.app.Application
import com.rmc8.mionmobile.shared.EpisodeView
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.Playlist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class PlaylistController(
    private val application: Application,
    private val repository: LibraryRepository,
    private val scope: CoroutineScope,
    private val onMessage: (String) -> Unit,
) {
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _playlistEpisodes = MutableStateFlow<List<EpisodeView>>(emptyList())
    val playlistEpisodes: StateFlow<List<EpisodeView>> = _playlistEpisodes.asStateFlow()

    fun refreshPlaylists() {
        scope.launch {
            _playlists.value = repository.playlists()
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        scope.launch {
            repository.createPlaylist(name)
            refreshPlaylists()
            onMessage(application.getString(R.string.msg_playlist_created))
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch {
            repository.deletePlaylist(playlistId)
            refreshPlaylists()
            onMessage(application.getString(R.string.msg_playlist_deleted))
        }
    }

    fun loadPlaylistEpisodes(playlistId: Long) {
        scope.launch {
            _playlistEpisodes.value = repository.playlistEpisodes(playlistId)
        }
    }

    fun addToPlaylist(playlistId: Long, episodeId: Long) {
        scope.launch {
            repository.addToPlaylist(playlistId, episodeId)
            refreshPlaylists()
            onMessage(application.getString(R.string.msg_added_to_playlist))
        }
    }

    fun removeFromPlaylist(playlistId: Long, episodeId: Long) {
        scope.launch {
            repository.removeFromPlaylist(playlistId, episodeId)
            _playlistEpisodes.value = _playlistEpisodes.value.filterNot { it.episode.id == episodeId }
            refreshPlaylists()
            onMessage(application.getString(R.string.msg_removed_from_playlist))
        }
    }
}
