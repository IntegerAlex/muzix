package com.muzix.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muzix.app.data.db.SearchHistoryDao
import com.muzix.app.data.db.SearchHistoryEntity
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.repository.MusicRepository
import com.muzix.app.data.repository.toYoutubeItem
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.DownloadManager
import com.muzix.app.playback.PlayerRepository
import com.muzix.app.ranking.Bm25
import com.muzix.app.ranking.ReciprocalRankFusion
import com.muzix.app.ranking.SearchRanker
import com.muzix.app.ui.components.ToastController
import com.muzix.app.ui.components.ToastMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val filter: SearchKind = SearchKind.TRACKS,
    val loading: Boolean = false,
    val results: List<YoutubeItem> = emptyList(),
    val error: String? = null,
)

/**
 * One search field, two sources: the local catalog answers instantly from Room, YouTube
 * results merge in as they arrive, and [SearchRanker] orders the union by relevance.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    youtube: YoutubeFacade,
    private val trackDao: TrackDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val player: PlayerRepository,
    private val downloads: DownloadManager,
) : ViewModel() {

    private val music = MusicRepository(youtube, trackDao)
    private val ranker = SearchRanker()

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    val recent: StateFlow<List<SearchHistoryEntity>> = searchHistoryDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val toasts = ToastController()

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(SearchKind.TRACKS)
    private var lastRun: Pair<String, SearchKind> = "" to SearchKind.TRACKS

    init {
        viewModelScope.launch {
            combine(query.debounce(250), filter) { q, kind -> q to kind }
                .distinctUntilChanged()
                .collectLatest { (q, kind) ->
                    lastRun = q to kind
                    search(q, kind)
                }
        }
    }

    fun setQuery(value: String) {
        query.value = value
        _state.update { it.copy(query = value) }
    }

    fun setFilter(kind: SearchKind) {
        filter.value = kind
        _state.update { it.copy(filter = kind) }
    }

    /** Persists the query as a recent search; the results themselves are already on screen. */
    fun submit() {
        val q = query.value.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            searchHistoryDao.record(SearchHistoryEntity(query = q, searchedAt = System.currentTimeMillis()))
        }
    }

    fun removeRecent(entry: SearchHistoryEntity) {
        viewModelScope.launch { searchHistoryDao.delete(entry.query) }
    }

    fun clearRecent() {
        viewModelScope.launch { searchHistoryDao.clear() }
    }

    fun retry() {
        viewModelScope.launch { search(lastRun.first, lastRun.second) }
    }

    fun play(item: YoutubeItem) {
        val queue = _state.value.results
        // Using a search result is what makes it worth remembering.
        val query = _state.value.query.trim()
        if (query.isNotEmpty()) {
            viewModelScope.launch {
                searchHistoryDao.record(SearchHistoryEntity(query = query, searchedAt = System.currentTimeMillis()))
            }
        }
        viewModelScope.launch { player.play(item, queue.ifEmpty { listOf(item) }) }
    }

    fun queue(item: YoutubeItem) {
        player.addToQueue(item)
        toasts.show(ToastMessage.Success("Queued ${item.title}"))
    }

    fun toggleLike(videoId: String) {
        viewModelScope.launch { player.toggleLike(videoId) }
    }

    /** Queues the track for DownloadWorker and pins it so eviction never removes it. */
    fun download(item: YoutubeItem) {
        viewModelScope.launch {
            downloads.enqueue(item.videoId)
            toasts.show(ToastMessage.Info("Downloading ${item.title}"))
        }
    }

    private suspend fun search(rawQuery: String, kind: SearchKind) {
        val q = rawQuery.trim()
        if (q.isEmpty()) {
            _state.update { it.copy(loading = false, results = emptyList(), error = null) }
            return
        }
        _state.update { it.copy(loading = true, error = null) }

        // Local matches only make sense for tracks: playlists and channels live on YouTube.
        val local = if (kind == SearchKind.TRACKS) {
            runCatching { trackDao.search(q).first().map { it.toYoutubeItem() } }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        var remoteError: String? = null
        val remote = try {
            music.search(q, kind)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            remoteError = error.message ?: "YouTube search failed"
            emptyList()
        }

        // BM25 orders the local catalog, then RRF fuses it with YouTube's own ranking
        // instead of trying to compare their incomparable scores.
        val localIds = if (local.size > 1) {
            Bm25(local.map { "${it.title} ${it.channel}" }).rank(q).map { local[it].videoId }
        } else {
            local.map { it.videoId }
        }
        val fused = ReciprocalRankFusion.merge(listOf(localIds, remote.map { it.videoId }))
        val byId = (local + remote).associateBy { it.videoId }
        val merged = fused.mapNotNull { byId[it] }
        _state.update {
            it.copy(
                loading = false,
                results = merged,
                error = if (merged.isEmpty()) remoteError else null,
            )
        }
    }
}
