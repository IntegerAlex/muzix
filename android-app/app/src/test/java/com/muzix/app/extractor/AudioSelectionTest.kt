package com.muzix.app.extractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioSelectionTest {

    @Test
    fun `prefers m4a over webm even at a lower bitrate`() {
        val best = pickBestAudio(
            listOf(
                AudioCandidate("https://a/webm", "audio/webm; codecs=opus", 160),
                AudioCandidate("https://a/m4a", "audio/mp4; codecs=mp4a.40.2", 128),
            ),
        )

        assertEquals("https://a/m4a", best?.url)
    }

    @Test
    fun `highest bitrate wins within the preferred format`() {
        val best = pickBestAudio(
            listOf(
                AudioCandidate("https://a/128", "audio/mp4", 128),
                AudioCandidate("https://a/256", "audio/mp4", 256),
                AudioCandidate("https://a/192", "audio/mp4", 192),
            ),
        )

        assertEquals("https://a/256", best?.url)
    }

    @Test
    fun `falls back to the best of any format when no m4a exists`() {
        val best = pickBestAudio(
            listOf(
                AudioCandidate("https://a/low", "audio/webm", 96),
                AudioCandidate("https://a/high", "audio/webm", 160),
            ),
        )

        assertEquals("https://a/high", best?.url)
    }

    @Test
    fun `blank urls are ignored`() {
        val best = pickBestAudio(
            listOf(
                AudioCandidate("", "audio/mp4", 999),
                AudioCandidate("https://a/webm", "audio/webm", 64),
            ),
        )

        assertEquals("https://a/webm", best?.url)
    }

    @Test
    fun `no candidates means no stream`() {
        assertNull(pickBestAudio(emptyList()))
        assertNull(pickBestAudio(listOf(AudioCandidate("", "audio/mp4", 128))))
    }
}
