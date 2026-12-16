package com.muzix.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.util.Log
import com.muzix.app.R
import com.muzix.app.data.db.LikeEntity
import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.db.TrackEntity
import com.muzix.app.data.prefs.UserPreferences
import com.muzix.app.data.youtube.YoutubeItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class RepeatMode { OFF, ALL, ONE }

/** Everything the UI renders about the player, mirrored from the [MediaController]. */
data class PlayerState(
    val current: YoutubeItem? = null,
    val queue: List<YoutubeItem> = emptyList(),
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val sleepTimerEndsAt: Long? = null,
    val likedIds: Set<String> = emptySet(),
    val autoplay: Boolean = true,
    val volume: Float = 0.7f,
    val error: String? = null,
)

/**
 * The app's playback facade: owns the [MediaController] connection to [MusicService], the visible
 * queue, shuffle/repeat/sleep state, likes, and the listening history hand-off.
 *
 * The queue is persisted in DataStore as video ids and reconciled against Room on startup, so a
 * process death loses nothing the database still knows about.
 */
@Singleton
class PlayerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionToken: SessionToken,
    private val dataStore: DataStore<Preferences>,
    private val trackDao: TrackDao,
    private val likeDao: LikeDao,
    private val audioResolver: AudioResolver,
    private val listeningRecorder: ListeningRecorder,
    private val userPreferences: UserPreferences,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    val likes: StateFlow<Set<String>> = likeDao.observeAll()
        .map { rows -> rows.mapTo(mutableSetOf()) { it.videoId } }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val connectLock = Mutex()
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var prefetchJob: Job? = null
    private var sleepJob: Job? = null
    private var sleepAfterTrack = false
    private var lastVideoId: String? = null
    private var unshuffledQueue: List<YoutubeItem>? = null

    /** Resolved playable media, keyed by video id. */
    private val resolvedMediaItems = mutableMapOf<String, MediaItem>()
    private val resolvingIds = mutableSetOf<String>()
    private val failedIds = mutableSetOf<String>()
    private val recoveryAttempts = mutableMapOf<String, Int>()

    init {
        scope.launch {
            listeningRecorder.restore()
            restoreQueue()
        }
        scope.launch {
            likes.collect { liked -> _state.update { it.copy(likedIds = liked) } }
        }
        scope.launch {
            userPreferences.autoplay.collect { enabled -> _state.update { it.copy(autoplay = enabled) } }
        }
    }

    // ------------------------------------------------------------------ playback

    suspend fun play(item: YoutubeItem, queue: List<YoutubeItem> = listOf(item), index: Int = 0) {
        withContext(Dispatchers.Main.immediate) {
            val sourceQueue = queue.ifEmpty { listOf(item) }
            val requestedIndex = sourceQueue.indexOfFirst { it.videoId == item.videoId }
                .takeIf { it >= 0 }
                ?: index.coerceIn(0, sourceQueue.lastIndex)
            failedIds.clear()
            recoveryAttempts.clear()

            val (targetQueue, targetIndex) = if (_state.value.shuffle) {
                PlayerQueueLogic.reshuffle(sourceQueue, requestedIndex)
            } else {
                sourceQueue to requestedIndex
            }
            val current = targetQueue.getOrNull(targetIndex) ?: return@withContext
            val previous = _state.value
            prefetchJob?.cancel()
            audioResolver.cancelAllExcept(current.videoId)
            // Stop the old audio the moment a new song is chosen; it must never keep playing
            // while the new one resolves.
            mediaController?.pause()
            // Show the tapped song right away; the download only gates the audio, not the UI.
            _state.update {
                it.copy(
                    queue = targetQueue,
                    index = targetIndex,
                    current = current,
                    positionMs = 0,
                    durationMs = current.durationMs,
                    isLoading = true,
                    error = null,
                )
            }
            val resolved = resolveOrNull(current)
            if (resolved == null) {
                // Never leave a failed item as "current" while the old track is what the
                // controller still holds: that desyncs the sheet from the audio.
                if (previous.current != null) {
                    _state.update { previous.copy(error = "Can't play ${current.title}") }
                } else {
                    _state.update { it.copy(isLoading = false, error = "Can't play ${current.title}") }
                }
                return@withContext
            }

            val player = controller()
            player.setMediaItems(targetQueue.map(::mediaItemFor), targetIndex, 0L)
            player.repeatMode = repeatModeFor(_state.value.repeat)
            player.prepare()
            player.play()
            persist()
            prefetch(targetIndex)
        }
    }

    fun togglePlayPause() {
        scope.launch {
            val player = controller()
            when {
                player.isPlaying -> player.pause()
                player.mediaItemCount == 0 && _state.value.queue.isNotEmpty() ->
                    seekToIndex(_state.value.index)
                player.playbackState == Player.STATE_IDLE -> {
                    player.prepare()
                    player.play()
                }
                else -> player.play()
            }
        }
    }

    fun next() {
        scope.launch {
            val snapshot = _state.value
            val target = PlayerQueueLogic.advanceIndex(
                snapshot.index,
                snapshot.queue.size,
                snapshot.repeat,
                fromCompletion = false,
            )
            if (target != null && target != snapshot.index) seekToIndex(target)
        }
    }

    fun previous() {
        scope.launch {
            val snapshot = _state.value
            if (snapshot.queue.isEmpty()) return@launch
            seekToIndex(PlayerQueueLogic.previousIndex(snapshot.index, snapshot.queue.size, snapshot.repeat))
        }
    }

    fun seekTo(ms: Long) {
        scope.launch {
            val position = ms.coerceAtLeast(0)
            controller().seekTo(position)
            listeningRecorder.onSeek(position)
            _state.update { it.copy(positionMs = position) }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        mediaController?.volume = clamped
        _state.update { it.copy(volume = clamped) }
        scope.launch { userPreferences.setVolume(clamped) }
    }

    // ------------------------------------------------------------------ queue

    fun toggleShuffle() {
        scope.launch {
            val snapshot = _state.value
            val enabled = !snapshot.shuffle
            val (queue, index) = if (enabled) {
                unshuffledQueue = snapshot.queue
                PlayerQueueLogic.reshuffle(snapshot.queue, snapshot.index)
            } else {
                val original = unshuffledQueue ?: snapshot.queue
                val restoredIndex = original.indexOfFirst { it.videoId == snapshot.current?.videoId }
                    .takeIf { it >= 0 }
                    ?: snapshot.index.coerceIn(0, maxOf(0, original.lastIndex))
                unshuffledQueue = null
                original to restoredIndex
            }
            _state.update {
                it.copy(shuffle = enabled, queue = queue, index = index, current = queue.getOrNull(index))
            }
            applyQueueFromState(play = snapshot.isPlaying)
            persist()
        }
    }

    fun cycleRepeat() {
        scope.launch {
            val next = when (_state.value.repeat) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            _state.update { it.copy(repeat = next) }
            mediaController?.repeatMode = repeatModeFor(next)
            persist()
        }
    }

    fun addToQueue(item: YoutubeItem) {
        scope.launch {
            val queue = _state.value.queue + item
            _state.update { it.copy(queue = queue) }
            mediaController?.addMediaItem(mediaItemFor(item))
            persist()
        }
    }

    fun playNext(item: YoutubeItem) {
        scope.launch {
            val snapshot = _state.value
            val insertAt = (snapshot.index + 1).coerceIn(0, snapshot.queue.size)
            val queue = snapshot.queue.toMutableList().apply { add(insertAt, item) }
            _state.update { it.copy(queue = queue) }
            mediaController?.addMediaItem(insertAt, mediaItemFor(item))
            persist()
        }
    }

    fun removeFromQueue(videoId: String) {
        scope.launch {
            val snapshot = _state.value
            val removeIndex = snapshot.queue.indexOfFirst { it.videoId == videoId }
            if (removeIndex < 0) return@launch
            val queue = snapshot.queue.toMutableList().apply { removeAt(removeIndex) }
            val index = when {
                queue.isEmpty() -> 0
                removeIndex < snapshot.index -> snapshot.index - 1
                else -> snapshot.index.coerceAtMost(queue.lastIndex)
            }
            _state.update { it.copy(queue = queue, index = index, current = queue.getOrNull(index)) }
            mediaController?.removeMediaItem(removeIndex)
            if (queue.isEmpty()) mediaController?.stop()
            persist()
        }
    }

    fun reorderQueue(from: Int, to: Int) {
        scope.launch {
            val snapshot = _state.value
            if (from !in snapshot.queue.indices || to !in snapshot.queue.indices || from == to) return@launch
            val queue = PlayerQueueLogic.moveItem(snapshot.queue, from, to)
            val index = queue.indexOfFirst { it.videoId == snapshot.current?.videoId }
                .takeIf { it >= 0 } ?: snapshot.index
            _state.update { it.copy(queue = queue, index = index) }
            mediaController?.moveMediaItem(from, to)
            persist()
        }
    }

    fun clearQueue() {
        scope.launch {
            listeningRecorder.finishTrack(reachedEnd = false)
            lastVideoId = null
            _state.update {
                it.copy(
                    queue = emptyList(),
                    index = 0,
                    current = null,
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0,
                    durationMs = 0,
                )
            }
            mediaController?.apply {
                clearMediaItems()
                stop()
            }
            persist()
        }
    }

    // ------------------------------------------------------------------ sleep timer

    fun setSleepTimer(durationMs: Long?) {
        val endsAt = durationMs?.let { System.currentTimeMillis() + it }
        _state.update { it.copy(sleepTimerEndsAt = endsAt) }
        scheduleSleep(endsAt)
        persist()
    }

    fun setSleepAfterTrack(enabled: Boolean) {
        sleepAfterTrack = enabled
        persist()
    }

    // ------------------------------------------------------------------ likes

    suspend fun toggleLike(videoId: String) {
        if (videoId in likes.value) {
            likeDao.unlike(videoId)
        } else {
            likeDao.like(LikeEntity(videoId = videoId, likedAt = System.currentTimeMillis()))
        }
    }

    /** Flips the persisted autoplay preference; the state mirrors it back. */
    fun toggleAutoplay() {
        scope.launch { userPreferences.setAutoplay(!_state.value.autoplay) }
    }

    // ------------------------------------------------------------------ controller

    private suspend fun controller(): MediaController = connectLock.withLock {
        mediaController ?: connect()
    }

    private suspend fun connect(): MediaController {
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        val connected = suspendCancellableCoroutine<MediaController> { continuation ->
            future.addListener(
                {
                    try {
                        continuation.resume(future.get())
                    } catch (error: Exception) {
                        continuation.resumeWithException(error)
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
        connected.addListener(playerListener)
        connected.volume = userPreferences.volume.first()
        _state.update { it.copy(volume = connected.volume) }
        mediaController = connected
        startPositionTicker(connected)
        return connected
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val newIndex = controller.currentMediaItemIndex
            val item = _state.value.queue.getOrNull(newIndex)
                ?: _state.value.queue.firstOrNull { it.videoId == mediaItem?.mediaId }
            val videoId = mediaItem?.mediaId

            // A playlist edit (shuffle, reorder, remove) can keep the same track playing.
            // A REPEAT transition is a real new play of the same track, so it is not ignored.
            if (videoId != null && videoId == lastVideoId &&
                reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            ) {
                _state.update { it.copy(index = newIndex, current = item) }
                return
            }
            val reachedEnd = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            listeningRecorder.finishTrack(reachedEnd)
            if (videoId == null) {
                lastVideoId = null
                _state.update { it.copy(current = null) }
                return
            }
            listeningRecorder.startTrack(videoId, item?.durationMs ?: 0L, controller.currentPosition)
            lastVideoId = videoId
            _state.update {
                it.copy(
                    index = newIndex,
                    current = item,
                    positionMs = 0,
                    durationMs = item?.durationMs ?: 0,
                    isLoading = true,
                )
            }
            // The item may still be a silent placeholder while its download runs. Hold the
            // player there, resolve, then swap in the real file and resume.
            if (!resolvedMediaItems.containsKey(videoId)) {
                controller.pause()
                scope.launch {
                    val queued = _state.value.queue.getOrNull(newIndex) ?: return@launch
                    val resolved = resolveOrNull(queued) ?: return@launch
                    if (controller.currentMediaItemIndex == newIndex &&
                        controller.getMediaItemAt(newIndex).mediaId == videoId
                    ) {
                        controller.replaceMediaItem(newIndex, resolved)
                        controller.prepare()
                        controller.play()
                    }
                }
            }
            if (sleepAfterTrack && reachedEnd) {
                sleepAfterTrack = false
                controller.pause()
            }
            prefetch(newIndex)
            persist()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            // Reconciles a replay after the queue ended: startTrack is a no-op while the same
            // track is still unfinished, and opens a new event once the previous one closed.
            if (isPlaying) {
                val videoId = lastVideoId ?: return
                listeningRecorder.startTrack(
                    videoId,
                    _state.value.current?.durationMs ?: 0L,
                    mediaController?.currentPosition ?: 0L,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isLoading = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_ENDED) {
                listeningRecorder.finishTrack(reachedEnd = true)
                lastVideoId = null
                if (sleepAfterTrack) {
                    sleepAfterTrack = false
                    mediaController?.pause()
                    persist()
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            _state.update { it.copy(positionMs = newPosition.positionMs) }
            if (reason == Player.DISCONTINUITY_REASON_SEEK) listeningRecorder.onSeek(newPosition.positionMs)
        }

        override fun onPlayerError(error: PlaybackException) {
            scope.launch { recoverFromError(error) }
        }
    }

    private fun startPositionTicker(controller: MediaController) {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                if (controller.isPlaying) {
                    val position = controller.currentPosition
                    val duration = controller.duration
                    _state.update {
                        it.copy(
                            positionMs = position,
                            durationMs = duration.takeIf { value -> value > 0 } ?: it.durationMs,
                        )
                    }
                    listeningRecorder.onPosition(position)
                }
                delay(POSITION_POLL_MS)
            }
        }
    }

    /** Re-resolves a track that failed to play, retrying once before skipping it. */
    private suspend fun recoverFromError(error: PlaybackException) {
        val controller = mediaController ?: return
        val index = controller.currentMediaItemIndex
        val item = _state.value.queue.getOrNull(index) ?: return
        val attempts = recoveryAttempts[item.videoId] ?: 0
        if (attempts >= MAX_RECOVERY_ATTEMPTS) {
            failedIds += item.videoId
            _state.update { it.copy(error = "Skipping ${item.title}") }
            skipFrom(index)
            return
        }
        recoveryAttempts[item.videoId] = attempts + 1
        // Force a fresh cache check: the file may have been evicted or corrupted.
        resolvedMediaItems.remove(item.videoId)
        val mediaItem = resolveOrNull(item)
        if (mediaItem == null) {
            _state.update { it.copy(error = "Can't play ${item.title}") }
            skipFrom(index)
            return
        }
        if (index < controller.mediaItemCount) controller.replaceMediaItem(index, mediaItem)
        controller.seekTo(index, 0L)
        controller.prepare()
        controller.play()
    }

    private suspend fun skipFrom(index: Int) {
        val snapshot = _state.value
        val target = PlayerQueueLogic.advanceIndex(
            index,
            snapshot.queue.size,
            snapshot.repeat,
            fromCompletion = false,
        )
        if (target == null || target == index) mediaController?.pause() else seekToIndex(target)
    }

    /** Moves the controller to [index], resolving the track first and skipping failures. */
    private suspend fun seekToIndex(index: Int, play: Boolean = true, attempts: Int = 0) {
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        if (attempts > snapshot.queue.size) {
            mediaController?.pause()
            return
        }
        val item = snapshot.queue[index]
        val resolved = resolveOrNull(item)
        if (resolved == null) {
            _state.update { it.copy(error = "Can't play ${item.title}") }
            val target = PlayerQueueLogic.advanceIndex(
                index,
                snapshot.queue.size,
                snapshot.repeat,
                fromCompletion = false,
            )
            if (target != null && target != index) seekToIndex(target, play, attempts + 1) else mediaController?.pause()
            return
        }
        val player = controller()
        if (index < player.mediaItemCount && player.getMediaItemAt(index).mediaId == item.videoId) {
            player.replaceMediaItem(index, resolved)
        }
        player.seekTo(index, 0L)
        player.prepare()
        if (play) player.play()
        prefetch(index)
    }

    private fun applyQueueFromState(play: Boolean) {
        scope.launch {
            val snapshot = _state.value
            if (snapshot.queue.isEmpty()) {
                mediaController?.clearMediaItems()
                return@launch
            }
            val player = controller()
            player.setMediaItems(
                snapshot.queue.map(::mediaItemFor),
                snapshot.index.coerceIn(snapshot.queue.indices),
                snapshot.positionMs,
            )
            player.repeatMode = repeatModeFor(snapshot.repeat)
            player.prepare()
            if (play) player.play()
            prefetch(snapshot.index)
        }
    }

    // ------------------------------------------------------------------ resolution

    private suspend fun resolveOrNull(item: YoutubeItem): MediaItem? {
        resolvedMediaItems[item.videoId]?.let { return it }
        if (item.videoId in failedIds) return null
        resolvingIds += item.videoId
        return try {
            val file = audioResolver.resolve(item.videoId)
            resolvedMediaItem(item, file).also { resolvedMediaItems[item.videoId] = it }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "resolve failed for ${item.videoId}", error)
            failedIds += item.videoId
            null
        } finally {
            resolvingIds -= item.videoId
        }
    }

    /** Warms the next few queue entries so playback does not stall between tracks. */
    private fun prefetch(fromIndex: Int) {
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            if (!shouldPrefetch()) return@launch
            val queue = _state.value.queue
            val end = minOf(fromIndex + PREFETCH_AHEAD, queue.lastIndex)
            for (index in (fromIndex + 1)..end) {
                if (!isActive) return@launch
                val item = queue[index]
                if (resolvedMediaItems.containsKey(item.videoId) ||
                    item.videoId in resolvingIds ||
                    item.videoId in failedIds
                ) {
                    continue
                }
                val mediaItem = resolveOrNull(item) ?: continue
                val controller = mediaController ?: continue
                if (index < controller.mediaItemCount && controller.getMediaItemAt(index).mediaId == item.videoId) {
                    controller.replaceMediaItem(index, mediaItem)
                }
            }
        }
    }

    private suspend fun shouldPrefetch(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        val metered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        return !metered || userPreferences.prefetchOnCellular.first()
    }

    private fun mediaItemFor(item: YoutubeItem): MediaItem =
        resolvedMediaItems[item.videoId] ?: pendingMediaItem(item)

    private fun pendingMediaItem(item: YoutubeItem): MediaItem = baseMediaItem(item)
        .buildUpon()
        // Playable silence, not a fake scheme: ExoPlayer starts loading the item as soon as it
        // becomes current, so an unplayable URI would error before we finish resolving it.
        .setUri(Uri.parse("android.resource://${context.packageName}/${R.raw.silence}"))
        .build()

    private fun resolvedMediaItem(item: YoutubeItem, file: File): MediaItem = baseMediaItem(item)
        .buildUpon()
        .setUri(Uri.fromFile(file))
        .build()

    private fun baseMediaItem(item: YoutubeItem): MediaItem = MediaItem.Builder()
        .setMediaId(item.videoId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(item.title)
                .setArtist(item.channel)
                .apply {
                    item.thumbnailUrl.takeIf { it.isNotBlank() }?.let { setArtworkUri(Uri.parse(it)) }
                }
                .build(),
        )
        .build()

    private fun repeatModeFor(mode: RepeatMode): Int = when (mode) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    // ------------------------------------------------------------------ persistence

    private fun persist() {
        val snapshot = _state.value
        val afterTrack = sleepAfterTrack
        scope.launch {
            dataStore.edit { preferences ->
                preferences[Keys.QueueIds] = snapshot.queue.joinToString(SEPARATOR) { it.videoId }
                preferences[Keys.QueueIndex] = snapshot.index
                preferences[Keys.Shuffle] = snapshot.shuffle
                preferences[Keys.Repeat] = snapshot.repeat.name
                preferences[Keys.SleepAfterTrack] = afterTrack
                val endsAt = snapshot.sleepTimerEndsAt
                if (endsAt == null) preferences.remove(Keys.SleepTimerEndsAt) else preferences[Keys.SleepTimerEndsAt] = endsAt
            }
        }
    }

    private suspend fun restoreQueue() {
        val preferences = dataStore.data.first()
        val ids = preferences[Keys.QueueIds]
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()
        // Reconcile with Room: ids with no track row are dropped.
        val queue = ids.mapNotNull { id -> trackDao.get(id)?.toYoutubeItem() }
        val index = (preferences[Keys.QueueIndex] ?: 0).coerceIn(0, maxOf(0, queue.lastIndex))
        val repeat = preferences[Keys.Repeat]
            ?.let { name -> RepeatMode.entries.firstOrNull { it.name == name } }
            ?: RepeatMode.OFF
        val sleepEndsAt = preferences[Keys.SleepTimerEndsAt]?.takeIf { it > System.currentTimeMillis() }
        sleepAfterTrack = preferences[Keys.SleepAfterTrack] ?: false

        _state.update {
            it.copy(
                current = queue.getOrNull(index),
                queue = queue,
                index = index,
                shuffle = preferences[Keys.Shuffle] ?: false,
                repeat = repeat,
                sleepTimerEndsAt = sleepEndsAt,
                durationMs = queue.getOrNull(index)?.durationMs ?: 0,
            )
        }
        scheduleSleep(sleepEndsAt)
    }

    private fun scheduleSleep(endsAt: Long?) {
        sleepJob?.cancel()
        if (endsAt == null) return
        sleepJob = scope.launch {
            val waitMs = endsAt - System.currentTimeMillis()
            if (waitMs > 0) delay(waitMs)
            if (PlayerQueueLogic.sleepExpired(endsAt, System.currentTimeMillis())) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimerEndsAt = null, isPlaying = false) }
                persist()
            }
        }
    }

    private fun TrackEntity.toYoutubeItem(): YoutubeItem = YoutubeItem(
        videoId = videoId,
        title = title,
        channel = channel,
        channelId = channelId,
        durationMs = durationMs,
        thumbnailUrl = thumbnailUrl,
    )

    private object Keys {
        val QueueIds = stringPreferencesKey("player_queue_ids")
        val QueueIndex = intPreferencesKey("player_queue_index")
        val Shuffle = booleanPreferencesKey("player_shuffle")
        val Repeat = stringPreferencesKey("player_repeat")
        val SleepTimerEndsAt = longPreferencesKey("player_sleep_timer_ends_at")
        val SleepAfterTrack = booleanPreferencesKey("player_sleep_after_track")
    }

    private companion object {
        const val TAG = "MuzixPlayer"
        const val SEPARATOR = ","
        const val PREFETCH_AHEAD = 3
        const val POSITION_POLL_MS = 500L
        const val MAX_RECOVERY_ATTEMPTS = 1
    }
}

/**
 * Pure queue rules, kept free of Android so they can be unit tested directly.
 *
 * Repeat semantics: [RepeatMode.ONE] only repeats when a track finishes on its own
 * (`fromCompletion = true`); pressing next still moves on. [RepeatMode.ALL] wraps in both cases,
 * and [RepeatMode.OFF] stops at the last track.
 */
object PlayerQueueLogic {

    /** Puts the current track first and shuffles the rest, so the playing track never jumps. */
    fun reshuffle(
        queue: List<YoutubeItem>,
        currentIndex: Int,
        random: Random = Random.Default,
    ): Pair<List<YoutubeItem>, Int> {
        if (queue.isEmpty()) return emptyList<YoutubeItem>() to 0
        val index = currentIndex.coerceIn(0, queue.lastIndex)
        val current = queue[index]
        val rest = queue.filterIndexed { i, _ -> i != index }.shuffled(random)
        return (listOf(current) + rest) to 0
    }

    /** The index to play next, or null when the queue has ended and repeat is off. */
    fun advanceIndex(
        index: Int,
        size: Int,
        repeat: RepeatMode,
        fromCompletion: Boolean = true,
    ): Int? {
        if (size <= 0) return null
        val current = index.coerceIn(0, size - 1)
        if (fromCompletion && repeat == RepeatMode.ONE) return current
        if (current + 1 < size) return current + 1
        return if (repeat == RepeatMode.ALL) 0 else null
    }

    /** Previous index: restarts the first track unless repeat-all wraps to the end. */
    fun previousIndex(index: Int, size: Int, repeat: RepeatMode): Int {
        if (size <= 0) return 0
        val current = index.coerceIn(0, size - 1)
        if (current > 0) return current - 1
        return if (repeat == RepeatMode.ALL) size - 1 else 0
    }

    /** True once the sleep timer's deadline has passed. */
    fun sleepExpired(endsAt: Long?, now: Long): Boolean = endsAt != null && now >= endsAt

    /** Moves an entry, returning the list unchanged for out-of-range indices. */
    fun moveItem(items: List<YoutubeItem>, from: Int, to: Int): List<YoutubeItem> {
        if (from == to || from !in items.indices || to !in items.indices) return items
        val moved = items.toMutableList()
        moved.add(to, moved.removeAt(from))
        return moved
    }
}
