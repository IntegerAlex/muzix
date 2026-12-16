package com.muzix.app.data.repository

import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.ListeningEventEntity
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.db.TrackEntity

/** Aggregate listening numbers shown on the Profile screen. */
data class AnalyticsTotals(
    val events: Int,
    val tracks: Int,
    val playedMs: Long,
    val completions: Int,
    val skips: Int,
)

/** One song's listening numbers, joined with its catalog metadata. */
data class SongStat(
    val track: TrackEntity,
    val plays: Int,
    val playedMs: Long,
    val completions: Int,
    val skips: Int,
)

/** How much of the YouTube world this device has explored. */
data class DiscoveryStats(
    val distinctTracks: Int,
    val distinctChannels: Int,
    val newTracksInWindow: Int,
    val windowDays: Int,
)

/** How much one channel has been listened to. */
data class ChannelAffinity(
    val channelId: String,
    val channel: String,
    val plays: Int,
    val playedMs: Long,
)

/**
 * Reads the local listening log and turns it into the numbers the Profile screen
 * shows. Everything is computed on device from `listening_events`; nothing leaves it.
 */
class AnalyticsRepository(
    private val listening: ListeningEventDao,
    private val tracks: TrackDao,
) {

    suspend fun totals(): AnalyticsTotals {
        val events = listening.getAll()
        return AnalyticsTotals(
            events = events.size,
            tracks = events.map { it.videoId }.distinct().size,
            playedMs = events.sumOf { it.playedMs },
            completions = events.count { it.terminal.isComplete() },
            skips = events.count { it.terminal.isSkip() },
        )
    }

    /** Most played songs first, ties broken by listened time then video id. */
    suspend fun topSongs(limit: Int = 10): List<SongStat> {
        if (limit <= 0) return emptyList()
        val catalog = tracks.getAll().associateBy { it.videoId }
        return listening.getAll()
            .groupBy { it.videoId }
            .mapNotNull { (videoId, rows) ->
                val track = catalog[videoId] ?: return@mapNotNull null
                SongStat(
                    track = track,
                    plays = rows.size,
                    playedMs = rows.sumOf { it.playedMs },
                    completions = rows.count { it.terminal.isComplete() },
                    skips = rows.count { it.terminal.isSkip() },
                )
            }
            .sortedWith(
                compareByDescending<SongStat> { it.plays }
                    .thenByDescending { it.playedMs }
                    .thenBy { it.track.videoId },
            )
            .take(limit)
    }

    suspend fun recentActivity(limit: Int = 20): List<ListeningEventEntity> =
        if (limit <= 0) emptyList() else listening.recent(limit)

    /** Share of sessions abandoned early; 0 when nothing has been played. */
    suspend fun skipRate(): Double {
        val events = listening.getAll()
        return if (events.isEmpty()) 0.0 else events.count { it.terminal.isSkip() }.toDouble() / events.size
    }

    /**
     * Mean fraction of each track actually heard, clamped to [0, 1]. This is the honest
     * number: a session that was skipped halfway counts as 0.5, not as a full play or a
     * zero. Sessions with an unknown duration count as 0.
     */
    suspend fun completionRate(): Double {
        val events = listening.getAll()
        return if (events.isEmpty()) 0.0 else events.map { it.completionRatio() }.average()
    }

    /**
     * Distinct tracks and channels heard, plus how many tracks were heard for the
     * first time inside the last [windowDays].
     */
    suspend fun discovery(now: Long = System.currentTimeMillis(), windowDays: Int = 7): DiscoveryStats {
        val events = listening.getAll()
        val channelOf = tracks.getAll().associate { it.videoId to it.channelId }
        val cutoff = now - windowDays.coerceAtLeast(0) * DAY_MS
        val firstHeard = events.groupBy { it.videoId }
            .mapValues { (_, rows) -> rows.minOf { it.startedAt } }
        return DiscoveryStats(
            distinctTracks = firstHeard.size,
            distinctChannels = firstHeard.keys
                .mapNotNull { channelOf[it] }
                .filter { it.isNotBlank() }
                .distinct()
                .size,
            newTracksInWindow = firstHeard.count { it.value >= cutoff },
            windowDays = windowDays,
        )
    }

    /** Channels ordered by listened time, then plays. */
    suspend fun channelAffinity(limit: Int = 10): List<ChannelAffinity> {
        if (limit <= 0) return emptyList()
        val catalog = tracks.getAll().associateBy { it.videoId }
        return listening.getAll()
            .mapNotNull { event -> catalog[event.videoId]?.let { it to event } }
            .groupBy { it.first.channelId }
            .map { (channelId, rows) ->
                ChannelAffinity(
                    channelId = channelId,
                    channel = rows.first().first.channel,
                    plays = rows.size,
                    playedMs = rows.sumOf { it.second.playedMs },
                )
            }
            .sortedWith(
                compareByDescending<ChannelAffinity> { it.playedMs }
                    .thenByDescending { it.plays }
                    .thenBy { it.channelId },
            )
            .take(limit)
    }

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
