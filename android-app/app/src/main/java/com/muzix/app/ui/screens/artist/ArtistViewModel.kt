package com.muzix.app.ui.screens.artist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.repository.MusicRepository
import com.muzix.app.data.repository.toYoutubeItem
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

data class ArtistUiState(
    val loading: Boolean = true,
    val name: String = "Artist",
    val tracks: List<YoutubeItem> = emptyList(),
    val error: String? = null,
)

/**
 * Artist detail, mapped onto YouTube: an artist is a channel. The facade reads the
 * channel's videos by channel id, and the local catalog fills in tracks we already
 * know so the screen still works when extraction fails.
 */
@HiltViewModel
class ArtistViewModel @Inject constructor(
    private val trackDao: TrackDao,
    youtube: YoutubeFacade,
    private val player: PlayerRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val music = MusicRepository(youtube, trackDao)
    private val channelId: String = savedStateHandle.get<String>(Routes.ARG_ID).orEmpty()

    private val _state = MutableStateFlow(ArtistUiState())
    val state: StateFlow<ArtistUiState> = _state.asStateFlow()

    /** Video id of the track the player currently holds, for the accent on the tracklist. */
    val playingId: StateFlow<String?> = player.state
        .map { it.current?.videoId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val local = trackDao.getAll()
                    .filter { it.channelId == channelId && it.videoId != channelId }
                    .map { it.toYoutubeItem() }
                val remote = try {
                    music.channel(channelId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    emptyList()
                }
                val tracks = (remote + local).distinctBy { it.videoId }
                if (tracks.isEmpty()) {
                    _state.update {
                        it.copy(
                            loading = false,
                            error = "This channel has no tracks we can show yet.",
                        )
                    }
                    return@launch
                }
                val name = tracks.first().channel
                _state.update { it.copy(loading = false, name = name, tracks = tracks) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(loading = false, error = error.message ?: "Could not load the artist")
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
