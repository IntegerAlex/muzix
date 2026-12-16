package com.muzix.app.data.repository

import com.muzix.app.data.db.ListeningEventEntity
import com.muzix.app.data.db.TrackEntity
import com.muzix.app.data.youtube.YoutubeItem

/** Terminal values written by the listening recorder for a finished session. */
internal const val TERMINAL_COMPLETE = "complete"
internal const val TERMINAL_SKIP = "skip"

internal fun TrackEntity.toYoutubeItem(): YoutubeItem = YoutubeItem(
    videoId = videoId,
    title = title,
    channel = channel,
    channelId = channelId,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
)

/**
 * A YouTube result as a catalog row. [existing] keeps the original first sighting,
 * so re-seeing a track only moves [TrackEntity.lastSeenAt] and refreshes metadata.
 */
internal fun YoutubeItem.toTrackEntity(seenAt: Long, existing: TrackEntity? = null): TrackEntity =
    TrackEntity(
        videoId = videoId,
        title = title,
        channel = channel,
        channelId = channelId,
        durationMs = durationMs,
        thumbnailUrl = thumbnailUrl,
        firstSeenAt = existing?.firstSeenAt ?: seenAt,
        lastSeenAt = seenAt,
    )

/** Fraction of the track actually heard, clamped to [0, 1]; unknown duration counts as 0. */
internal fun ListeningEventEntity.completionRatio(): Double =
    if (durationMs <= 0L) 0.0 else (playedMs.toDouble() / durationMs).coerceIn(0.0, 1.0)

internal fun String.isComplete(): Boolean = equals(TERMINAL_COMPLETE, ignoreCase = true)

internal fun String.isSkip(): Boolean = equals(TERMINAL_SKIP, ignoreCase = true)
