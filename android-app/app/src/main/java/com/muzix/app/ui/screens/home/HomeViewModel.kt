package com.muzix.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.prefs.UserPreferences
import com.muzix.app.data.repository.HomeRepository
import com.muzix.app.data.repository.HomeSection
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.PlayerRepository
import com.muzix.app.ranking.OnlineRanker
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val sections: List<HomeSection> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    youtube: YoutubeFacade,
    trackDao: TrackDao,
    listeningDao: ListeningEventDao,
    likeDao: LikeDao,
    private val preferences: UserPreferences,
    private val player: PlayerRepository,
) : ViewModel() {

    // One ranker for this graph: Home trains it, then its weights are saved.
    private val ranker = OnlineRanker()
    private val home = HomeRepository(youtube, trackDao, listeningDao, likeDao, ranker = ranker)

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    val playingId: StateFlow<String?> = player.state
        .map { it.current?.videoId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            val hadContent = _state.value.sections.isNotEmpty()
            _state.update { it.copy(loading = !hadContent, refreshing = hadContent, error = null) }
            try {
                ranker.restore(preferences.rankerWeights.first())
                val sections = home.sections()
                preferences.setRankerWeights(ranker.weights())
                _state.update { it.copy(loading = false, refreshing = false, sections = sections) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = error.message ?: "Could not load Home",
                    )
                }
            }
        }
    }

    fun play(item: YoutubeItem, section: HomeSection) {
        viewModelScope.launch { player.play(item, section.items) }
    }
}

/**
 * Time-of-day greeting, pure so it is trivially testable:
 * morning 5-11, afternoon 12-16, evening 17-21, otherwise night.
 */
internal fun greetingFor(hour: Int): String {
    val h = hour.coerceIn(0, 23)
    return when (h) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}
