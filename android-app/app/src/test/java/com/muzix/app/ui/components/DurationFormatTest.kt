package com.muzix.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {

    @Test
    fun `formats minutes and seconds`() {
        assertEquals("3:45", formatDuration(225_000))
        assertEquals("0:59", formatDuration(59_000))
        assertEquals("1:00", formatDuration(60_000))
    }

    @Test
    fun `formats hours`() {
        assertEquals("1:02:03", formatDuration(3_723_000))
        assertEquals("10:00:00", formatDuration(36_000_000))
    }

    @Test
    fun `unknown or invalid duration`() {
        assertEquals("--:--", formatDuration(0))
        assertEquals("--:--", formatDuration(-1))
    }
}
