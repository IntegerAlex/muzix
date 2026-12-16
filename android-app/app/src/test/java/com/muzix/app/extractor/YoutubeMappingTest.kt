package com.muzix.app.extractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class YoutubeMappingTest {

    private fun streamItem(
        url: String = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        name: String = "Never Gonna Give You Up",
        uploader: String = "Rick Astley",
        uploaderUrl: String = "https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw",
        duration: Long = 213,
        thumbnails: List<Image> = listOf(
            Image("https://img.example/low.jpg", 90, 120, Image.ResolutionLevel.UNKNOWN),
            Image("https://img.example/high.jpg", 720, 1280, Image.ResolutionLevel.UNKNOWN),
        ),
    ) = StreamInfoItem(0, url, name, StreamType.VIDEO_STREAM).apply {
        uploaderName = uploader
        this.uploaderUrl = uploaderUrl
        this.duration = duration
        setThumbnails(thumbnails)
    }

    @Test
    fun `stream item maps every field`() {
        val item = streamItem().toYoutubeItem()

        assertEquals("dQw4w9WgXcQ", item?.videoId)
        assertEquals("Never Gonna Give You Up", item?.title)
        assertEquals("Rick Astley", item?.channel)
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", item?.channelId)
        assertEquals(213_000L, item?.durationMs)
        assertEquals("https://img.example/high.jpg", item?.thumbnailUrl)
    }

    @Test
    fun `stream item without a video id is dropped`() {
        assertNull(streamItem(url = "https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw").toYoutubeItem())
    }

    @Test
    fun `negative duration is clamped to zero`() {
        assertEquals(0L, streamItem(duration = -1).toYoutubeItem()?.durationMs)
    }

    @Test
    fun `video id is read from every youtube url shape`() {
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"))
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractVideoId("https://www.youtube.com/live/dQw4w9WgXcQ"))
    }

    @Test
    fun `non video url has no video id`() {
        assertNull(extractVideoId("https://www.youtube.com/playlist?list=PL1234567890"))
        assertNull(extractVideoId(""))
    }

    @Test
    fun `channel id is read from channel handle and legacy urls`() {
        assertEquals(
            "UCuAXFkgsw1L7xaCfnd5JJOw",
            extractChannelId("https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw"),
        )
        assertEquals("@RickAstleyYT", extractChannelId("https://www.youtube.com/@RickAstleyYT"))
        assertEquals("RickAstley", extractChannelId("https://www.youtube.com/c/RickAstley"))
        assertEquals("RickAstley", extractChannelId("https://www.youtube.com/user/RickAstley"))
        assertEquals("", extractChannelId(""))
    }

    @Test
    fun `playlist id is read from the list parameter`() {
        assertEquals(
            "PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI",
            extractPlaylistId("https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"),
        )
        assertNull(extractPlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }
}
