package com.muzix.app.extractor

import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/** Shortest thing we treat as a song: anything shorter is a Short, a jingle or noise. */
private const val MIN_TRACK_SECONDS = 30L

/** Longest thing we treat as a song: longer is a live stream, a podcast or a huge mix. */
private const val MAX_TRACK_SECONDS = 3L * 60 * 60

/**
 * Whether a YouTube list entry is plausibly music.
 *
 * The extractor happily returns podcasts, vlogs, Shorts and live radio for a music query.
 * A track has a known, finite duration and is neither live nor short-form.
 */
internal fun StreamInfoItem.isMusicLike(): Boolean =
    (streamType == StreamType.VIDEO_STREAM || streamType == StreamType.AUDIO_STREAM) &&
        !isShortFormContent &&
        duration in MIN_TRACK_SECONDS..MAX_TRACK_SECONDS
