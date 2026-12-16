package com.muzix.app.ui.screens.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `empty input yields no lines`() {
        assertTrue(LrcParser.parse(null).isEmpty())
        assertTrue(LrcParser.parse("").isEmpty())
        assertTrue(LrcParser.parse("   \n\t\n  ").isEmpty())
    }

    @Test
    fun `metadata only yields no lines`() {
        val raw = """
            [ar:Some Artist]
            [ti:Some Title]
            [al:Some Album]
            [by:Somebody]
            [offset:250]
        """.trimIndent()

        assertTrue(LrcParser.parse(raw).isEmpty())
    }

    @Test
    fun `multiple timestamps on one line produce one entry each`() {
        val lines = LrcParser.parse("[00:10.00][00:40.50]Chorus")

        assertEquals(
            listOf(LyricLine(10_000, "Chorus"), LyricLine(40_500, "Chorus")),
            lines,
        )
    }

    @Test
    fun `centisecond and millisecond formats parse`() {
        assertEquals(listOf(LyricLine(1_500, "a")), LrcParser.parse("[00:01.50]a"))
        assertEquals(listOf(LyricLine(1_123, "b")), LrcParser.parse("[00:01.123]b"))
        assertEquals(listOf(LyricLine(61_000, "c")), LrcParser.parse("[01:01]c"))
        assertEquals(listOf(LyricLine(500, "d")), LrcParser.parse("[00:00.5]d"))
        assertEquals(listOf(LyricLine(125_000, "e")), LrcParser.parse("[02:05.00]e"))
    }

    @Test
    fun `metadata tags are ignored in a timestamped file`() {
        val raw = "[ar:Artist]\n[00:05.00]Hello\n[ti:Title]\n[00:08.00]World"

        assertEquals(
            listOf(LyricLine(5_000, "Hello"), LyricLine(8_000, "World")),
            LrcParser.parse(raw),
        )
    }

    @Test
    fun `plain text is distributed across the default duration`() {
        val lines = LrcParser.parse("one\ntwo\nthree\nfour")

        val step = LrcParser.DEFAULT_PLAIN_DURATION_MS / 4
        assertEquals(4, lines.size)
        assertEquals(listOf(0L, step, step * 2, step * 3), lines.map { it.timeMs })
        assertEquals(listOf("one", "two", "three", "four"), lines.map { it.text })
    }

    @Test
    fun `plain text skips metadata and blank lines`() {
        val lines = LrcParser.parse("[ar:Artist]\n\nfirst\n\nsecond")

        assertEquals(listOf("first", "second"), lines.map { it.text })
        assertEquals(LrcParser.DEFAULT_PLAIN_DURATION_MS / 2, lines[1].timeMs)
    }

    @Test
    fun `plain text keeps bracketed section markers`() {
        val lines = LrcParser.parse("[Chorus]\nla la la")

        assertEquals(listOf("[Chorus]", "la la la"), lines.map { it.text })
    }

    @Test
    fun `lines are sorted by time`() {
        val lines = LrcParser.parse("[00:20.00]later\n[00:02.00]earlier\n[00:10.00]middle")

        assertEquals(listOf("earlier", "middle", "later"), lines.map { it.text })
    }

    @Test
    fun `equal timestamps keep document order`() {
        val lines = LrcParser.parse("[00:01.00]a\n[00:01.00]b")

        assertEquals(listOf("a", "b"), lines.map { it.text })
    }
}
