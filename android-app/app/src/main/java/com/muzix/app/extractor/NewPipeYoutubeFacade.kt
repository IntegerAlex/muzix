package com.muzix.app.extractor

import com.muzix.app.data.youtube.AudioStream
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * [YoutubeFacade] backed by NewPipeExtractor.
 *
 * The id passed to [YoutubeService] is only a tag stored on extracted Info objects; it does not
 * select a service (NewPipe's `ServiceList` does that), so the plan's `YoutubeService(2)` default
 * is kept as-is.
 */
class NewPipeYoutubeFacade(
    private val service: YoutubeService = YoutubeService(2),
    private val downloader: Downloader = OkHttpDownloader(),
) : YoutubeFacade {

    init {
        ensureNewPipeInitialized(downloader)
    }

    override suspend fun search(query: String, kind: SearchKind): List<YoutubeItem> = extract {
        val extractor = service.getSearchExtractor(query, listOf(kind.contentFilter()), "")
        extractor.fetchPage()
        extractor.initialPage.items
            .filter { it !is StreamInfoItem || it.isMusicLike() }
            .mapNotNull { it.toYoutubeItem() }
    }

    override suspend fun resolveAudio(videoId: String): AudioStream = extract {
        val info = StreamInfo.getInfo(service, watchUrl(videoId))
        // A live stream has no end: caching it would download forever.
        if (info.streamType == StreamType.LIVE_STREAM ||
            info.streamType == StreamType.AUDIO_LIVE_STREAM
        ) {
            throw ExtractionException(
                ExtractionErrorKind.UNAVAILABLE,
                "Live streams are not supported: $videoId",
            )
        }
        val candidates = info.audioStreams.mapNotNull { stream ->
            val url = stream.url ?: return@mapNotNull null
            AudioCandidate(url, stream.format?.mimeType.orEmpty(), stream.averageBitrate)
        }
        val best = pickBestAudio(candidates)
            ?: throw ExtractionException(
                ExtractionErrorKind.UNAVAILABLE,
                "No audio stream available for $videoId",
            )
        AudioStream(
            url = best.url,
            mimeType = best.mimeType,
            durationMs = info.duration.coerceAtLeast(0L) * 1000L,
        )
    }

    override suspend fun related(videoId: String, limit: Int): List<YoutubeItem> = extract {
        StreamInfo.getInfo(service, watchUrl(videoId)).relatedItems
            .filter { it !is StreamInfoItem || it.isMusicLike() }
            .mapNotNull { it.toYoutubeItem() }
            .take(limit.coerceAtLeast(0))
    }

    override suspend fun playlist(playlistId: String): List<YoutubeItem> = extract {
        val url = "https://www.youtube.com/playlist?list=$playlistId"
        val info = PlaylistInfo.getInfo(service, url)
        val items = ArrayList<YoutubeItem>()
        info.relatedItems.mapNotNullTo(items) { it.toYoutubeItem() }

        var nextPage: Page? = info.nextPage
        var pages = 0
        while (nextPage != null && items.size < MAX_PLAYLIST_ITEMS && pages < MAX_PLAYLIST_PAGES) {
            val page = PlaylistInfo.getMoreItems(service, url, nextPage)
            page.items.mapNotNullTo(items) { it.toYoutubeItem() }
            nextPage = page.nextPage
            pages++
        }
        items
    }

    override suspend fun channel(channelId: String, limit: Int): List<YoutubeItem> = extract {
        if (channelId.isBlank() || limit <= 0) return@extract emptyList()
        val url = channelUrl(channelId)
        // ChannelExtractor is metadata-only in this NewPipe version; the video list lives on
        // the channel's Videos tab, which the extractor exposes as a tab link handler.
        val channelExtractor = service.getChannelExtractor(service.getChannelLHFactory().fromUrl(url))
        channelExtractor.fetchPage()
        val videosTab = channelExtractor.tabs
            .firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
            ?: channelExtractor.tabs.firstOrNull()
            ?: service.getChannelTabLHFactory().fromUrl("$url/videos")

        val tabExtractor = service.getChannelTabExtractor(videosTab)
        tabExtractor.fetchPage()

        val items = ArrayList<YoutubeItem>()
        var page = tabExtractor.initialPage
        page.items.mapNotNullTo(items) { it.toYoutubeItem() }
        var pages = 0
        while (items.size < limit && page.hasNextPage() && pages < MAX_CHANNEL_PAGES) {
            page = tabExtractor.getPage(page.nextPage)
            page.items.mapNotNullTo(items) { it.toYoutubeItem() }
            pages++
        }
        items.take(limit)
    }

    override suspend fun description(videoId: String): String? = extract {
        StreamInfo.getInfo(service, watchUrl(videoId)).description?.content()
    }

    /** Runs extraction off the main thread and turns every failure into a typed exception. */
    private suspend fun <T> extract(block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExtractionException) {
            throw e
        } catch (e: Exception) {
            throw e.toExtractionException()
        }
    }

    private fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    /** Channel ids come from the catalog as `UC...`, `@handle` or a legacy custom name. */
    private fun channelUrl(channelId: String): String = when {
        channelId.startsWith("@") -> "https://www.youtube.com/$channelId"
        channelId.startsWith("UC") -> "https://www.youtube.com/channel/$channelId"
        else -> "https://www.youtube.com/c/$channelId"
    }

    private fun SearchKind.contentFilter(): String = when (this) {
        // YouTube Music's own filters: songs, playlists and artists instead of generic video.
        SearchKind.TRACKS -> YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
        SearchKind.PLAYLISTS -> YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
        SearchKind.CHANNELS -> YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
    }

    private companion object {
        const val MAX_PLAYLIST_ITEMS = 200
        const val MAX_PLAYLIST_PAGES = 10
        const val MAX_CHANNEL_PAGES = 10

        /**
         * NewPipe keeps the downloader in a global static, and every extractor constructor requires
         * it, so initialize once before any extractor is created.
         */
        @Synchronized
        fun ensureNewPipeInitialized(downloader: Downloader) {
            if (NewPipe.getDownloader() == null) NewPipe.init(downloader)
        }
    }
}
