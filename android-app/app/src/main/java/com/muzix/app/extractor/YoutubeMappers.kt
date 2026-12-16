package com.muzix.app.extractor

import com.muzix.app.data.youtube.YoutubeItem
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URI

private val VIDEO_ID_IN_URL = Regex("""[?&]v=([A-Za-z0-9_-]{6,})""")
private val PLAYLIST_ID_IN_URL = Regex("""[?&]list=([A-Za-z0-9_-]+)""")
private val VALID_ID = Regex("""[A-Za-z0-9_-]{6,}""")

/** Search/related/playlist video preview -> app model. Returns null when the URL has no id. */
fun StreamInfoItem.toYoutubeItem(): YoutubeItem? {
    val videoId = extractVideoId(url ?: return null) ?: return null
    return YoutubeItem(
        videoId = videoId,
        title = name.orEmpty(),
        channel = uploaderName.orEmpty(),
        channelId = extractChannelId(uploaderUrl.orEmpty()),
        durationMs = duration.coerceAtLeast(0L) * 1000L,
        thumbnailUrl = thumbnails.bestImageUrl(),
    )
}

/**
 * Any list entry -> app model. Playlist and channel entries reuse [YoutubeItem.videoId] to carry
 * the playlist/channel id, since the facade returns one shape for every [com.muzix.app.data.youtube.SearchKind].
 */
fun InfoItem.toYoutubeItem(): YoutubeItem? = when (this) {
    is StreamInfoItem -> toYoutubeItem()

    is PlaylistInfoItem -> {
        val playlistId = extractPlaylistId(url ?: return null) ?: return null
        YoutubeItem(
            videoId = playlistId,
            title = name.orEmpty(),
            channel = uploaderName.orEmpty(),
            channelId = extractChannelId(uploaderUrl.orEmpty()),
            durationMs = 0L,
            thumbnailUrl = thumbnails.bestImageUrl(),
        )
    }

    is ChannelInfoItem -> {
        val channelId = extractChannelId(url ?: return null).ifBlank { return null }
        YoutubeItem(
            videoId = channelId,
            title = name.orEmpty(),
            channel = name.orEmpty(),
            channelId = channelId,
            durationMs = 0L,
            thumbnailUrl = thumbnails.bestImageUrl(),
        )
    }

    else -> null
}

/** Handles `watch?v=`, `youtu.be/`, `/shorts/`, `/embed/`, `/live/` and `/v/` URLs. */
fun extractVideoId(url: String): String? {
    if (url.isBlank()) return null
    VIDEO_ID_IN_URL.find(url)?.groupValues?.get(1)?.let { return it }

    val uri = url.toUri() ?: return null
    val segments = uri.pathSegments()
    val fromPath = when {
        uri.host.orEmpty().endsWith("youtu.be") -> segments.firstOrNull()
        segments.size >= 2 && segments[0] in PATH_ID_PREFIXES -> segments[1]
        else -> null
    }
    return fromPath?.takeIf { it.matches(VALID_ID) }
}

/** `.../channel/UC...`, `.../@handle`, `.../c/Name`, `.../user/Name` -> a stable channel id. */
fun extractChannelId(channelUrl: String): String {
    if (channelUrl.isBlank()) return ""
    val segments = channelUrl.toUri()?.pathSegments() ?: return ""

    val channelIndex = segments.indexOf("channel")
    if (channelIndex >= 0 && channelIndex + 1 < segments.size) return segments[channelIndex + 1]

    segments.firstOrNull { it.startsWith("@") }?.let { return it }
    if (segments.size >= 2 && segments[0] in setOf("c", "user")) return segments[1]
    return segments.lastOrNull().orEmpty()
}

fun extractPlaylistId(url: String): String? =
    PLAYLIST_ID_IN_URL.find(url)?.groupValues?.get(1)

private val PATH_ID_PREFIXES = setOf("shorts", "embed", "live", "v")

private fun List<Image>.bestImageUrl(): String =
    maxByOrNull { it.height }?.url ?: firstOrNull()?.url ?: ""

private fun String.toUri(): URI? = runCatching { URI(this) }.getOrNull()

private fun URI.pathSegments(): List<String> =
    path.orEmpty().split('/').filter { it.isNotBlank() }
