package com.muzix.app.data.repository

import com.muzix.app.data.youtube.AudioStream
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem

/** Scriptable [YoutubeFacade] for repository tests: no network, every call recorded. */
internal class FakeYoutubeFacade(
    var searchResults: List<YoutubeItem> = emptyList(),
    var relatedResults: Map<String, List<YoutubeItem>> = emptyMap(),
    var playlistResults: List<YoutubeItem> = emptyList(),
    var channelResults: Map<String, List<YoutubeItem>> = emptyMap(),
    var descriptions: Map<String, String> = emptyMap(),
    var failRelated: Boolean = false,
) : YoutubeFacade {

    val searchCalls = mutableListOf<Pair<String, SearchKind>>()
    val relatedCalls = mutableListOf<String>()
    val playlistCalls = mutableListOf<String>()
    val channelCalls = mutableListOf<String>()
    val descriptionCalls = mutableListOf<String>()

    override suspend fun search(query: String, kind: SearchKind): List<YoutubeItem> {
        searchCalls += query to kind
        return searchResults
    }

    override suspend fun resolveAudio(videoId: String): AudioStream =
        error("resolveAudio is not used by repositories")

    override suspend fun related(videoId: String, limit: Int): List<YoutubeItem> {
        relatedCalls += videoId
        if (failRelated) error("extraction failed")
        return relatedResults[videoId].orEmpty()
    }

    override suspend fun playlist(playlistId: String): List<YoutubeItem> {
        playlistCalls += playlistId
        return playlistResults
    }

    override suspend fun channel(channelId: String, limit: Int): List<YoutubeItem> {
        channelCalls += channelId
        return channelResults[channelId].orEmpty().take(limit)
    }

    override suspend fun description(videoId: String): String? {
        descriptionCalls += videoId
        return descriptions[videoId]
    }
}
