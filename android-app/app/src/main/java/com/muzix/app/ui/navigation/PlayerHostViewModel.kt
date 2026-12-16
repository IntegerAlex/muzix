package com.muzix.app.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.repository.LyricsRepository
import com.muzix.app.playback.PlayerRepository
import com.muzix.app.playback.PlayerState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Hosts the global player surfaces (MiniPlayer, NowPlaying sheet, QueuePanel):
 * forwards [PlayerRepository] actions and resolves the current track's lyrics
 * from its YouTube description.
 */
@HiltViewModel
class PlayerHostViewModel @Inject constructor(
    private val player: PlayerRepository,
    lyricsRepository: LyricsRepository,
) : ViewModel() {

    val playerState: StateFlow<PlayerState> = player.state

    private val _lyrics = MutableStateFlow<String?>(null)
    val lyrics: StateFlow<String?> = _lyrics.asStateFlow()

    init {
        viewModelScope.launch {
            player.state
                .map { it.current?.videoId }
                .distinctUntilChanged()
                .collectLatest { videoId ->
                    _lyrics.value = videoId?.let { lyricsRepository.lyricsFor(it) }
                }
        }
    }

    fun togglePlayPause() = player.togglePlayPause()
    fun next() = player.next()
    fun previous() = player.previous()
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeat() = player.cycleRepeat()
    fun setVolume(volume: Float) = player.setVolume(volume)
    fun removeFromQueue(videoId: String) = player.removeFromQueue(videoId)
    fun reorderQueue(from: Int, to: Int) = player.reorderQueue(from, to)
    fun clearQueue() = player.clearQueue()
    fun setSleepTimer(durationMs: Long?) = player.setSleepTimer(durationMs)
    fun toggleAutoplay() = player.toggleAutoplay()

    fun toggleLike(videoId: String) {
        viewModelScope.launch { player.toggleLike(videoId) }
    }

    /** The controller's current position in the queue is the source of truth for the index. */
    fun playAt(index: Int) {
        val snapshot = player.state.value
        val item = snapshot.queue.getOrNull(index) ?: return
        viewModelScope.launch { player.play(item, snapshot.queue, index) }
    }
}
