package com.muzix.app.ui.screens.home

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {

    @Test
    fun `greeting follows the hour of day`() {
        assertEquals("Good night", greetingFor(0))
        assertEquals("Good morning", greetingFor(5))
        assertEquals("Good morning", greetingFor(11))
        assertEquals("Good afternoon", greetingFor(12))
        assertEquals("Good afternoon", greetingFor(16))
        assertEquals("Good evening", greetingFor(17))
        assertEquals("Good evening", greetingFor(21))
        assertEquals("Good night", greetingFor(22))
    }

    @Test
    fun `out-of-range hours are clamped instead of crashing`() {
        assertEquals("Good night", greetingFor(-3))
        assertEquals("Good night", greetingFor(42))
    }
}
