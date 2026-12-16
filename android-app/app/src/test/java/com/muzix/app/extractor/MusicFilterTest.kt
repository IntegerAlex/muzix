package com.muzix.app.extractor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

class MusicFilterTest {

    private fun item(
        duration: Long = 200,
        type: StreamType = StreamType.VIDEO_STREAM,
    ) = StreamInfoItem(
        0,
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        "Never Gonna Give You Up",
        type,
    ).apply { this.duration = duration }

    @Test
    fun `a normal track is music`() {
        assertTrue(item().isMusicLike())
        assertTrue(item(type = StreamType.AUDIO_STREAM).isMusicLike())
    }

    @Test
    fun `live streams are not music`() {
        assertFalse(item(type = StreamType.LIVE_STREAM).isMusicLike())
        assertFalse(item(type = StreamType.AUDIO_LIVE_STREAM).isMusicLike())
    }

    @Test
    fun `shorts and jingles are not music`() {
        assertFalse(item(duration = 15).isMusicLike())
        assertFalse(item(duration = 0).isMusicLike())
        assertFalse(item(duration = -1).isMusicLike())
    }

    @Test
    fun `very long uploads are not treated as tracks`() {
        assertFalse(item(duration = 4 * 60 * 60).isMusicLike())
        assertTrue(item(duration = 60 * 60).isMusicLike())
    }
}
