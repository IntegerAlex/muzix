package com.muzix.app.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.prefs.UserPreferences
import com.muzix.app.data.repository.AnalyticsRepository
import com.muzix.app.data.repository.AnalyticsTotals
import com.muzix.app.data.repository.DiscoveryStats
import com.muzix.app.data.repository.ProfileRepository
import com.muzix.app.data.repository.SongStat
import com.muzix.app.data.repository.toYoutubeItem
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.AudioCache
import com.muzix.app.playback.PlayerRepository
import com.muzix.app.ui.components.ToastController
import com.muzix.app.ui.components.ToastMessage
import java.io.File
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProfileUiState(
    val name: String = "",
    val cacheBytes: Long = 0,
    val liked: List<YoutubeItem> = emptyList(),
    val downloads: List<YoutubeItem> = emptyList(),
    val recentlyPlayed: List<YoutubeItem> = emptyList(),
    val totals: AnalyticsTotals? = null,
    val discovery: DiscoveryStats? = null,
    val topSongs: List<SongStat> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * Profile: the name-only identity, local listening analytics, and what the cache holds.
 * Nothing here leaves the device.
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    prefs: UserPreferences,
    private val audioCacheDao: AudioCacheDao,
    private val audioCache: AudioCache,
    likeDao: LikeDao,
    listeningDao: ListeningEventDao,
    trackDao: TrackDao,
    private val player: PlayerRepository,
) : ViewModel() {

    private val profile = ProfileRepository(prefs, audioCacheDao)
    private val analytics = AnalyticsRepository(listeningDao, trackDao)

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    val toasts = ToastController()

    init {
        val local = combine(
            likeDao.observeAll(),
            listeningDao.observeRecent(RECENT_LIMIT),
            trackDao.observeAll(),
            audioCacheDao.observeAll(),
        ) { likes, events, tracks, cache ->
            val catalog = tracks.associateBy { it.videoId }
            LocalLibrary(
                liked = likes.mapNotNull { catalog[it.videoId]?.toYoutubeItem() },
                recentlyPlayed = events
                    .mapNotNull { catalog[it.videoId]?.toYoutubeItem() }
                    .distinctBy { it.videoId },
                downloads = cache.filter { it.pinned }
                    .mapNotNull { catalog[it.videoId]?.toYoutubeItem() },
            )
        }
        viewModelScope.launch {
            combine(profile.name, profile.cacheBytes(), local) { name, cacheBytes, library ->
                _state.update {
                    it.copy(
                        name = name,
                        cacheBytes = cacheBytes,
                        liked = library.liked,
                        recentlyPlayed = library.recentlyPlayed,
                        downloads = library.downloads,
                    )
                }
            }.collect {}
        }
        refresh()
    }

    /** The on-device lists the profile surfaces, joined with their catalog metadata. */
    private data class LocalLibrary(
        val liked: List<YoutubeItem>,
        val recentlyPlayed: List<YoutubeItem>,
        val downloads: List<YoutubeItem>,
    )

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.totals == null, error = null) }
            try {
                val totals = analytics.totals()
                val discovery = analytics.discovery()
                val topSongs = analytics.topSongs(TOP_SONGS)
                _state.update {
                    it.copy(loading = false, totals = totals, discovery = discovery, topSongs = topSongs)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _state.update {
                    it.copy(loading = false, error = error.message ?: "Could not read your stats")
                }
            }
        }
    }

    fun setName(name: String) {
        viewModelScope.launch { profile.setName(name) }
    }

    /** Deletes cached audio that is not an explicit download; pinned tracks stay. */
    fun clearCache() {
        viewModelScope.launch {
            try {
                val rows = audioCacheDao.observeAll().first()
                withContext(Dispatchers.IO) {
                    rows.filterNot { it.pinned }.forEach { File(it.filePath).delete() }
                }
                audioCacheDao.deleteUnpinned()
                toasts.show(ToastMessage.Success("Cache cleared, downloads kept"))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                toasts.show(ToastMessage.Error("Could not clear the cache"))
            }
        }
    }

    fun playTopSong(stat: SongStat) {
        val queue: List<YoutubeItem> = _state.value.topSongs.map { it.track.toYoutubeItem() }
        viewModelScope.launch { player.play(stat.track.toYoutubeItem(), queue) }
    }

    fun play(item: YoutubeItem, queue: List<YoutubeItem>) {
        viewModelScope.launch { player.play(item, queue) }
    }

    private companion object {
        const val TOP_SONGS = 10
        const val RECENT_LIMIT = 10
    }
}
