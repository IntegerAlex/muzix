package com.muzix.app.data.youtube

/**
 * The app's only door to YouTube content.
 *
 * Implementations must be safe to call from a coroutine: they do their own IO dispatching and
 * throw [com.muzix.app.extractor.ExtractionException] with a typed kind on failure.
 */
interface YoutubeFacade {
    suspend fun search(query: String, kind: SearchKind = SearchKind.TRACKS): List<YoutubeItem>
    suspend fun resolveAudio(videoId: String): AudioStream
    suspend fun related(videoId: String, limit: Int = 25): List<YoutubeItem>
    suspend fun playlist(playlistId: String): List<YoutubeItem>
    suspend fun channel(channelId: String, limit: Int = 50): List<YoutubeItem>

    /** The video's description text, where uploaders often put lyrics. Null when absent. */
    suspend fun description(videoId: String): String?
}
