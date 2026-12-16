package com.muzix.app.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.ListeningEventEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Values stored in `listening_events.terminal`. */
const val TERMINAL_COMPLETE = "complete"
const val TERMINAL_SKIP = "skip"

/** Values stored in `listening_events.source`. */
const val LISTEN_SOURCE_PLAYER = "player"

/** One finished listening event, ready to become a Room row. */
data class ListeningEvent(
    val videoId: String,
    val startedAt: Long,
    val playedMs: Long,
    val durationMs: Long,
    val terminal: String,
    val source: String = LISTEN_SOURCE_PLAYER,
)

/** The in-progress play of one track, persisted so it survives process death. */
data class ListenProgress(
    val videoId: String,
    val startedAt: Long,
    val durationMs: Long,
    val playedMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val finished: Boolean = false,
)

/**
 * Pure accounting for one track: position deltas in, one terminal event out.
 *
 * It accrues only forward position movement, clamps played time to the duration, and
 * [finish] returns an event exactly once before the track is marked finished. A track counts as
 * complete when it reached the end or at least half of it was heard; anything shorter is a skip.
 * [restore] rehydrates the state after process death.
 */
class ListenAccumulator(private val skipThreshold: Double = 0.5) {

    var current: ListenProgress? = null
        private set

    fun start(videoId: String, durationMs: Long, startedAt: Long, positionMs: Long = 0L) {
        current = ListenProgress(
            videoId = videoId,
            startedAt = startedAt,
            durationMs = durationMs.coerceAtLeast(0L),
            lastPositionMs = positionMs.coerceAtLeast(0L),
        )
    }

    fun onPosition(positionMs: Long) {
        val progress = current ?: return
        if (progress.finished) return
        val position = positionMs.coerceAtLeast(0L)
        val delta = (position - progress.lastPositionMs).coerceAtLeast(0L)
        val played = progress.playedMs + delta
        current = progress.copy(
            playedMs = if (progress.durationMs > 0) played.coerceAtMost(progress.durationMs) else played,
            lastPositionMs = position,
        )
    }

    /** A jump the user made (seek, track restart) is not listened time. */
    fun onSeek(positionMs: Long) {
        val progress = current ?: return
        if (progress.finished) return
        current = progress.copy(lastPositionMs = positionMs.coerceAtLeast(0L))
    }

    fun finish(reachedEnd: Boolean = false): ListeningEvent? {
        val progress = current ?: return null
        if (progress.finished) return null
        val played = if (progress.durationMs > 0) {
            progress.playedMs.coerceAtMost(progress.durationMs)
        } else {
            progress.playedMs
        }
        val completed = reachedEnd || (progress.durationMs > 0 && played >= progress.durationMs * skipThreshold)
        current = progress.copy(playedMs = played, finished = true)
        return ListeningEvent(
            videoId = progress.videoId,
            startedAt = progress.startedAt,
            playedMs = played,
            durationMs = progress.durationMs,
            terminal = if (completed) TERMINAL_COMPLETE else TERMINAL_SKIP,
        )
    }

    fun restore(progress: ListenProgress?) {
        current = progress?.takeUnless { it.finished }
    }
}

/**
 * Writes listening history to Room in batches and keeps the unfinished session in DataStore.
 *
 * A session starts with the first track of a playback run and ends with the last terminal event.
 * Terminal rows are queued and inserted in batches; the snapshot (current progress, session
 * boundaries, queued rows) is persisted frequently enough that process death loses at most a few
 * seconds of played time. On startup [restore] re-queues unfinished progress and inserts any
 * events that had not reached Room yet, de-duplicating against rows already there by
 * `(videoId, startedAt, terminal)`.
 */
@Singleton
class ListeningRecorder @Inject constructor(
    private val dao: ListeningEventDao,
    private val dataStore: DataStore<Preferences>,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val accumulator = ListenAccumulator()
    private val pending = mutableListOf<ListeningEventEntity>()
    private var sessionStartedAt: Long? = null
    private var sessionEndedAt: Long? = null
    private var lastPersistedAt = 0L

    fun startTrack(
        videoId: String,
        durationMs: Long,
        positionMs: Long = 0L,
        startedAt: Long = System.currentTimeMillis(),
    ) {
        val existing = accumulator.current
        if (existing != null && existing.videoId == videoId && !existing.finished) {
            // Restored or still running: keep the accrual, just resync the position.
            accumulator.onSeek(positionMs)
            return
        }
        accumulator.start(videoId, durationMs, startedAt, positionMs)
        if (sessionStartedAt == null) sessionStartedAt = startedAt
        sessionEndedAt = null
        persistSnapshot(force = true)
    }

    fun onPosition(positionMs: Long) {
        accumulator.onPosition(positionMs)
        persistSnapshot(force = false)
    }

    fun onSeek(positionMs: Long) {
        accumulator.onSeek(positionMs)
        persistSnapshot(force = false)
    }

    fun finishTrack(reachedEnd: Boolean) {
        val event = accumulator.finish(reachedEnd) ?: return
        pending += event.toEntity()
        sessionEndedAt = System.currentTimeMillis()
        persistSnapshot(force = true)
        if (pending.size >= BATCH_SIZE) flush()
    }

    /** Re-queues the snapshot left by a previous process and inserts unflushed events. */
    suspend fun restore() {
        val stored = dataStore.data.first()[Keys.Snapshot] ?: return
        val snapshot = parseSnapshot(stored)
        accumulator.restore(snapshot.progress)
        sessionStartedAt = snapshot.sessionStartedAt
        sessionEndedAt = snapshot.sessionEndedAt
        if (snapshot.events.isNotEmpty()) {
            val existing = dao.observeAll().first().mapTo(mutableSetOf()) { it.dedupeKey() }
            val fresh = snapshot.events.filter { it.dedupeKey() !in existing }
            if (fresh.isNotEmpty()) dao.insertAll(fresh)
        }
        persistSnapshot(force = true)
    }

    /** Writes every queued row now, keeping it queued until the insert succeeds. */
    fun flush() {
        if (pending.isEmpty()) return
        val batch = pending.toList()
        scope.launch {
            val inserted = runCatching { dao.insertAll(batch) }.isSuccess
            if (inserted) {
                withContext(Dispatchers.Main.immediate) {
                    pending.removeAll(batch)
                    persistSnapshot(force = true)
                }
            }
        }
    }

    // ------------------------------------------------------------------ persistence

    private fun persistSnapshot(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPersistedAt < PERSIST_INTERVAL_MS) return
        lastPersistedAt = now
        val snapshot = snapshot()
        scope.launch { dataStore.edit { it[Keys.Snapshot] = snapshot } }
    }

    private fun snapshot(): String = buildString {
        val progress = accumulator.current
        if (progress == null) {
            append(PROGRESS).append(";-")
        } else {
            append(PROGRESS).append(';')
                .append(progress.videoId).append(';')
                .append(progress.startedAt).append(';')
                .append(progress.durationMs).append(';')
                .append(progress.playedMs).append(';')
                .append(progress.lastPositionMs).append(';')
                .append(if (progress.finished) 1 else 0)
        }
        append('\n')
        append(SESSION).append(';').append(sessionStartedAt ?: NO_VALUE).append(';').append(sessionEndedAt ?: NO_VALUE)
        pending.forEach { event ->
            append('\n')
            append(EVENT).append(';')
                .append(event.videoId).append(';')
                .append(event.startedAt).append(';')
                .append(event.playedMs).append(';')
                .append(event.durationMs).append(';')
                .append(event.terminal).append(';')
                .append(event.source)
        }
    }

    private data class Snapshot(
        val progress: ListenProgress?,
        val sessionStartedAt: Long?,
        val sessionEndedAt: Long?,
        val events: List<ListeningEventEntity>,
    )

    private fun parseSnapshot(raw: String): Snapshot {
        var progress: ListenProgress? = null
        var sessionStartedAt: Long? = null
        var sessionEndedAt: Long? = null
        val events = mutableListOf<ListeningEventEntity>()
        raw.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val parts = line.split(';')
            when (parts.firstOrNull()) {
                PROGRESS -> {
                    if (parts.size >= 7 && parts[1] != "-") {
                        progress = ListenProgress(
                            videoId = parts[1],
                            startedAt = parts[2].toLongOrNull() ?: 0L,
                            durationMs = parts[3].toLongOrNull() ?: 0L,
                            playedMs = parts[4].toLongOrNull() ?: 0L,
                            lastPositionMs = parts[5].toLongOrNull() ?: 0L,
                            finished = parts[6] == "1",
                        )
                    }
                }

                SESSION -> {
                    sessionStartedAt = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it != NO_VALUE }
                    sessionEndedAt = parts.getOrNull(2)?.toLongOrNull()?.takeIf { it != NO_VALUE }
                }

                EVENT -> if (parts.size >= 7) {
                    events += ListeningEventEntity(
                        videoId = parts[1],
                        startedAt = parts[2].toLongOrNull() ?: 0L,
                        playedMs = parts[3].toLongOrNull() ?: 0L,
                        durationMs = parts[4].toLongOrNull() ?: 0L,
                        terminal = parts[5],
                        source = parts[6],
                    )
                }
            }
        }
        return Snapshot(progress, sessionStartedAt, sessionEndedAt, events)
    }

    private fun ListeningEvent.toEntity() = ListeningEventEntity(
        videoId = videoId,
        startedAt = startedAt,
        playedMs = playedMs,
        durationMs = durationMs,
        terminal = terminal,
        source = source,
    )

    private fun ListeningEventEntity.dedupeKey(): String = "$videoId:$startedAt:$terminal"

    private object Keys {
        val Snapshot = stringPreferencesKey("listening_session_snapshot")
    }

    private companion object {
        const val PROGRESS = "P"
        const val SESSION = "S"
        const val EVENT = "E"
        const val NO_VALUE = -1L
        const val BATCH_SIZE = 10
        const val PERSIST_INTERVAL_MS = 5_000L
    }
}
