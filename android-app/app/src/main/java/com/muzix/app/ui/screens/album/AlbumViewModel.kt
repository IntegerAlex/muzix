package com.muzix.app.ui.screens.album

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.repository.MusicRepository
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.PlayerRepository
import com.muzix.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumUiState(
    val loading: Boolean = true,
    val title: String = "Playlist",
    val tracks: List<YoutubeItem> = emptyList(),
    val error: String? = null,
)

/**
 * Album detail, mapped onto YouTube: an "album" is a YouTube playlist or upload
 * collection, so its id is a playlist id resolved through [MusicRepository.playlist].
 * The facade returns only the items, not the playlist title, so the header falls
 * back to the first track's channel name.
 */
@HiltViewModel
class AlbumViewModel @Inject constructor(
    youtube: YoutubeFacade,
    trackDao: TrackDao,
    private val player: PlayerRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val music = MusicRepository(youtube, trackDao)
    private val playlistId: String = savedStateHandle.get<String>(Routes.ARG_ID).orEmpty()

    private val _state = MutableStateFlow(AlbumUiState())
    val state: StateFlow<AlbumUiState> = _state.asStateFlow()

    /** Video id of the track the player currently holds, for the accent on the tracklist. */
    val playingId: StateFlow<String?> = player.state
        .map { it.current?.videoId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        load()
    }

    fun load() {
        if (playlistId.isBlank()) {
            _state.update { it.copy(loading = false, error = "Playlist not found") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val tracks = music.playlist(playlistId)
                _state.update {
                    it.copy(
                        loading = false,
                        tracks = tracks,
                        title = "YouTube playlist",
                    )
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(loading = false, error = "This playlist could not be loaded.")
                }
            }
        }
    }

    fun play(index: Int) {
        val queue = _state.value.tracks
        val item = queue.getOrNull(index) ?: return
        viewModelScope.launch { player.play(item, queue, index) }
    }

    fun shuffle() {
        val shuffled = _state.value.tracks.shuffled()
        val first = shuffled.firstOrNull() ?: return
        viewModelScope.launch { player.play(first, shuffled) }
    }
}
