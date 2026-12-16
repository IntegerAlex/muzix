package com.muzix.app.data.repository

import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem

/**
 * The single funnel from YouTube into the local catalog: every search, related or
 * playlist result the app shows is upserted into `tracks`, so ranking, analytics
 * and the Home rows all see it later without asking YouTube again.
 */
class MusicRepository(
    private val youtube: YoutubeFacade,
    private val trackDao: TrackDao,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** Searches YouTube and stores what came back. A blank query never hits the network. */
    suspend fun search(query: String, kind: SearchKind = SearchKind.TRACKS): List<YoutubeItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val items = youtube.search(q, kind).distinctBy { it.videoId }
        // Channels and playlists are not songs: caching them as tracks would let them be
        // queued and "played". Only real videos enter the catalog.
        return if (kind == SearchKind.TRACKS) upsert(items) else items
    }

    suspend fun related(videoId: String): List<YoutubeItem> = upsert(youtube.related(videoId))

    suspend fun playlist(playlistId: String): List<YoutubeItem> = upsert(youtube.playlist(playlistId))

    suspend fun channel(channelId: String, limit: Int = 50): List<YoutubeItem> =
        upsert(youtube.channel(channelId, limit))

    /**
     * A track already in the catalog, if we have ever seen it. YouTube has no
     * single-video metadata call, so this never falls back to the network.
     */
    suspend fun track(videoId: String): YoutubeItem? = trackDao.get(videoId)?.toYoutubeItem()

    /** Stores each item once (first occurrence wins) and returns the de-duplicated list. */
    private suspend fun upsert(items: List<YoutubeItem>): List<YoutubeItem> {
        val unique = items.distinctBy { it.videoId }
        if (unique.isEmpty()) return unique
        val seenAt = now()
        val existing = trackDao.getByIds(unique.map { it.videoId }).associateBy { it.videoId }
        trackDao.upsertAll(unique.map { it.toTrackEntity(seenAt, existing[it.videoId]) })
        return unique
    }
}
