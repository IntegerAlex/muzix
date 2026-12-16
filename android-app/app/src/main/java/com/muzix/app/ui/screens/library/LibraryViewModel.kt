package com.muzix.app.ui.screens.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.PlaylistDao
import com.muzix.app.data.db.PlaylistEntity
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.repository.toYoutubeItem
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.DownloadManager
import com.muzix.app.playback.PlayerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One cached audio file joined with its catalog metadata. */
data class DownloadEntry(
    val videoId: String,
    val item: YoutubeItem?,
    val bytes: Long,
    val pinned: Boolean,
)

data class LibraryUiState(
    val loading: Boolean = true,
    val playlists: List<PlaylistEntity> = emptyList(),
    val liked: List<YoutubeItem> = emptyList(),
    val downloads: List<DownloadEntry> = emptyList(),
    val history: List<YoutubeItem> = emptyList(),
    val error: String? = null,
)

/**
 * Library: everything the user has saved on this device, read straight from Room -
 * playlists, liked songs, downloaded audio and listening history.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val likeDao: LikeDao,
    private val audioCacheDao: AudioCacheDao,
    private val listeningDao: ListeningEventDao,
    private val trackDao: TrackDao,
    private val player: PlayerRepository,
    private val downloads: DownloadManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    private var observeJob: Job? = null

    init {
        observe()
    }

    /** Re-subscribes to the library tables; also used as the retry action after a read error. */
    fun retry() {
        _state.update { it.copy(loading = true, error = null) }
        observe()
    }

    private fun observe() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            combine(
                playlistDao.observeAll(),
                likeDao.observeAll(),
                audioCacheDao.observeAll(),
                listeningDao.observeRecent(HISTORY_LIMIT),
                trackDao.observeAll(),
            ) { playlists, likes, cache, events, tracks ->
                val catalog = tracks.associateBy { it.videoId }
                LibraryUiState(
                    loading = false,
                    playlists = playlists,
                    liked = likes.mapNotNull { catalog[it.videoId]?.toYoutubeItem() },
                    downloads = cache.filter { it.pinned }.map { row ->
                        DownloadEntry(
                            videoId = row.videoId,
                            item = catalog[row.videoId]?.toYoutubeItem(),
                            bytes = row.bytes,
                            pinned = row.pinned,
                        )
                    },
                    history = events.mapNotNull { catalog[it.videoId]?.toYoutubeItem() }
                        .distinctBy { it.videoId },
                )
            }.catch { error ->
                _state.update {
                    it.copy(loading = false, error = error.message ?: "Could not read your library")
                }
            }.collect { next -> _state.value = next }
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            playlistDao.insert(PlaylistEntity(name = trimmed, createdAt = now, updatedAt = now))
        }
    }

    fun play(item: YoutubeItem, queue: List<YoutubeItem>) {
        viewModelScope.launch { player.play(item, queue) }
    }

    fun toggleLike(videoId: String) {
        viewModelScope.launch { player.toggleLike(videoId) }
    }

    /**
     * Removes the cached file and its index row, and cancels any queued download so it
     * cannot come back; the audio cache re-fetches on demand.
     */
    fun removeDownload(entry: DownloadEntry) {
        viewModelScope.launch {
            downloads.cancel(entry.videoId)
            audioCacheDao.get(entry.videoId)?.let { row ->
                withContext(Dispatchers.IO) { runCatching { File(row.filePath).delete() } }
            }
            audioCacheDao.delete(entry.videoId)
        }
    }

    /** Keeping a track offline queues its download; letting it go unpins and cancels it. */
    fun setPinned(videoId: String, pinned: Boolean) {
        viewModelScope.launch {
            if (pinned) downloads.enqueue(videoId) else downloads.cancel(videoId)
        }
    }

    private companion object {
        const val HISTORY_LIMIT = 100
    }
}
