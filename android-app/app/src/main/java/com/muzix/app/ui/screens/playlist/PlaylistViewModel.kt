package com.muzix.app.ui.screens.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.PlaylistDao
import com.muzix.app.data.db.PlaylistEntity
import com.muzix.app.data.db.PlaylistTrackEntity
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One playlist entry joined with the catalog metadata for its video. */
data class PlaylistTrack(
    val entryId: Long,
    val position: Int,
    val item: YoutubeItem,
)

data class PlaylistUiState(
    val playlist: PlaylistEntity? = null,
    val tracks: List<PlaylistTrack> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val addingSongs: Boolean = false,
    val searchQuery: String = "",
    val searching: Boolean = false,
    val searchResults: List<YoutubeItem> = emptyList(),
)

/**
 * Playlist detail over the Room playlist tables: play, rename, reorder, remove,
 * delete, and add songs from a YouTube search.
 */
@HiltViewModel
class PlaylistViewModel @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val trackDao: TrackDao,
    youtube: YoutubeFacade,
    private val player: PlayerRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val music = MusicRepository(youtube, trackDao)
    private val playlistId: Long? = savedStateHandle.get<String>(Routes.ARG_ID)?.toLongOrNull()

    private val _state = MutableStateFlow(PlaylistUiState())
    val state: StateFlow<PlaylistUiState> = _state.asStateFlow()

    /** Video id of the track the player currently holds, for the accent on the tracklist. */
    val playingId: StateFlow<String?> = player.state
        .map { it.current?.videoId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var searchJob: Job? = null

    init {
        val id = playlistId
        if (id == null) {
            _state.update { it.copy(loading = false, error = "Playlist not found") }
        } else {
            viewModelScope.launch {
                combine(
                    playlistDao.observe(id),
                    playlistDao.observeTracks(id),
                    trackDao.observeAll(),
                ) { playlist, entries, tracks ->
                    val catalog = tracks.associateBy { it.videoId }
                    playlist to entries.mapNotNull { entry ->
                        catalog[entry.videoId]?.let { track ->
                            PlaylistTrack(entry.id, entry.position, track.toYoutubeItem())
                        }
                    }
                }.collect { (playlist, tracks) ->
                    _state.update {
                        it.copy(
                            playlist = playlist,
                            tracks = tracks,
                            loading = false,
                            error = if (playlist == null) "Playlist not found" else null,
                        )
                    }
                }
            }
        }
    }

    fun play(index: Int) {
        val queue = _state.value.tracks.map { it.item }
        val item = queue.getOrNull(index) ?: return
        viewModelScope.launch { player.play(item, queue, index) }
    }

    fun shuffle() {
        val shuffled = _state.value.tracks.map { it.item }.shuffled()
        val first = shuffled.firstOrNull() ?: return
        viewModelScope.launch { player.play(first, shuffled) }
    }

    fun rename(name: String) {
        val id = playlistId ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { playlistDao.rename(id, trimmed, System.currentTimeMillis()) }
    }

    fun remove(entry: PlaylistTrack) {
        viewModelScope.launch { playlistDao.deleteTrack(entry.entryId) }
    }

    /** Moves one entry by [delta] (-1 up, +1 down) and re-numbers the whole list. */
    fun move(index: Int, delta: Int) {
        val current = _state.value.tracks
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val reordered = current.toMutableList().apply {
            add(target, removeAt(index))
        }
        viewModelScope.launch {
            reordered.forEachIndexed { position, entry ->
                if (entry.position != position) playlistDao.updatePosition(entry.entryId, position)
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = playlistId ?: return
        viewModelScope.launch {
            playlistDao.deleteTracksOf(id)
            playlistDao.delete(id)
            onDeleted()
        }
    }

    fun openAddSongs() {
        _state.update { it.copy(addingSongs = true) }
    }

    fun closeAddSongs() {
        searchJob?.cancel()
        _state.update {
            it.copy(addingSongs = false, searchQuery = "", searchResults = emptyList(), searching = false)
        }
    }

    fun setSearchQuery(value: String) {
        _state.update { it.copy(searchQuery = value) }
        searchJob?.cancel()
        val query = value.trim()
        if (query.isEmpty()) {
            _state.update { it.copy(searching = false, searchResults = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            _state.update { it.copy(searching = true) }
            try {
                val results = music.search(query)
                _state.update { it.copy(searching = false, searchResults = results) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update { it.copy(searching = false, searchResults = emptyList()) }
            }
        }
    }

    fun add(item: YoutubeItem) {
        val id = playlistId ?: return
        if (_state.value.tracks.any { it.item.videoId == item.videoId }) return
        val position = (_state.value.tracks.maxOfOrNull { it.position } ?: -1) + 1
        viewModelScope.launch {
            playlistDao.insertTrack(
                PlaylistTrackEntity(
                    playlistId = id,
                    videoId = item.videoId,
                    position = position,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }
    }
}
