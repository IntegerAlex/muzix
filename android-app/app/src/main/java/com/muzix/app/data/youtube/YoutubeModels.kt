package com.muzix.app.data.youtube

/** A YouTube result reduced to what the app stores and displays. */
data class YoutubeItem(
    val videoId: String,
    val title: String,
    val channel: String,
    val channelId: String,
    val durationMs: Long,
    val thumbnailUrl: String,
)

/** An extractable, audio-only stream URL for a video. */
data class AudioStream(
    val url: String,
    val mimeType: String,
    val durationMs: Long,
)

/** The result type requested from [YoutubeFacade.search]. */
enum class SearchKind { TRACKS, PLAYLISTS, CHANNELS }
