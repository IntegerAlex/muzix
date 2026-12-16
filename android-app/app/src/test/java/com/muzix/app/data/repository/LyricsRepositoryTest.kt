package com.muzix.app.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun `text after a lyrics header is extracted`() {
        val description = """
            Official music video.

            Lyrics:
            I walked home in the rain
            and the streetlights knew my name
        """.trimIndent()

        assertEquals(
            "I walked home in the rain\nand the streetlights knew my name",
            extractLyrics(description),
        )
    }

    @Test
    fun `section markers are dropped and mark where lyrics begin`() {
        val description = """
            Stream it everywhere.
            [Verse 1]
            First line
            [Chorus: x2]
            Second line
            [Outro]
        """.trimIndent()

        assertEquals("First line\nSecond line", extractLyrics(description))
    }

    @Test
    fun `a marker in front of a line keeps the line text`() {
        assertEquals("First line\nSecond line", extractLyrics("[Verse 1] First line\n[Bridge] Second line"))
    }

    @Test
    fun `plain description returns null`() {
        assertNull(extractLyrics("Daft Punk - One More Time (Official Video)\nDirected by someone."))
    }

    @Test
    fun `blank description returns null`() {
        assertNull(extractLyrics(""))
        assertNull(extractLyrics("   \n  "))
    }

    @Test
    fun `timestamps are not mistaken for section markers`() {
        assertNull(extractLyrics("[00:12.34] no header here"))

        assertEquals(
            "[00:12.34] timed line",
            extractLyrics("Lyrics:\n[00:12.34] timed line"),
        )
    }

    @Test
    fun `repository extracts lyrics from the track description`() = runTest {
        val youtube = FakeYoutubeFacade(
            descriptions = mapOf("v1" to "Lyrics:\nHello\nWorld"),
        )

        assertEquals("Hello\nWorld", LyricsRepository(youtube).lyricsFor("v1"))
        assertEquals(listOf("v1"), youtube.descriptionCalls)
    }

    @Test
    fun `emoji lyrics header from a real uploader description is extracted`() {
        val description = """
            🎵 Follow the official playlist on Spotify

            ⭐ Listen the song on all platforms:

            .........
            🎤 Lyrics: Kesariya - Brahmastra

            Mujhko Itna Bataye Koyi
            Kaise Tujhse Dil Na Lagaye Koyi

            Kesariya Tera Ishq Hai Piya
            Rang Jaaun Jo Main Hath Lagaun
        """.trimIndent()

        val lyrics = extractLyrics(description)

        assertTrue(lyrics != null)
        assertTrue(lyrics!!.startsWith("Mujhko Itna Bataye Koyi"))
        assertTrue(lyrics.contains("Kesariya Tera Ishq Hai Piya"))
    }

    @Test
    fun `html description with br separators is normalized before parsing`() {
        val description =
            "Follow us<br>🎤 Lyrics: Kesariya - Brahmastra <br><br>Mujhko Itna Bataye Koyi<br>Kaise Tujhse Dil Na Lagaye Koyi"

        val lyrics = extractLyrics(description)

        assertTrue(lyrics != null)
        assertTrue(lyrics!!.startsWith("Mujhko Itna Bataye Koyi"))
        assertTrue(lyrics.contains("Kaise Tujhse Dil Na Lagaye Koyi"))
        assertFalse(lyrics.contains("<br>"))
    }

    @Test
    fun `repository returns null for a plain description`() = runTest {
        val youtube = FakeYoutubeFacade(descriptions = mapOf("v1" to "Just a video description"))

        assertNull(LyricsRepository(youtube).lyricsFor("v1"))
    }

    @Test
    fun `blank video id never reaches the facade`() = runTest {
        val youtube = FakeYoutubeFacade()

        assertNull(LyricsRepository(youtube).lyricsFor("  "))
        assertTrue(youtube.descriptionCalls.isEmpty())
    }
}
