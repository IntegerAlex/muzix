package com.muzix.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ListeningRecorderTest {

    private val accumulator = ListenAccumulator()

    @Test
    fun `terminal event is emitted exactly once`() {
        accumulator.start("v1", 60_000, startedAt = 1_000)
        accumulator.onPosition(20_000)
        accumulator.onPosition(40_000)

        val event = accumulator.finish()
        assertNotNull(event)
        assertEquals(TERMINAL_COMPLETE, event!!.terminal)
        assertNull(accumulator.finish())
        assertNull(accumulator.finish(reachedEnd = true))
    }

    @Test
    fun `played time is clamped to the duration`() {
        accumulator.start("v1", durationMs = 10_000, startedAt = 0)
        listOf(3_000L, 6_000L, 9_000L, 12_000L).forEach(accumulator::onPosition)

        assertEquals(10_000L, accumulator.finish()!!.playedMs)
    }

    @Test
    fun `less than half played is a skip`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(10_000)

        assertEquals(TERMINAL_SKIP, accumulator.finish()!!.terminal)
    }

    @Test
    fun `half played is a completion`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(30_000)

        assertEquals(TERMINAL_COMPLETE, accumulator.finish()!!.terminal)
    }

    @Test
    fun `reaching the end completes even after a short listen`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(1_000)

        assertEquals(TERMINAL_COMPLETE, accumulator.finish(reachedEnd = true)!!.terminal)
    }

    @Test
    fun `a seek is not counted as listened time`() {
        accumulator.start("v1", durationMs = 600_000, startedAt = 0)
        accumulator.onPosition(10_000)
        accumulator.onSeek(500_000)
        accumulator.onPosition(505_000)

        assertEquals(15_000L, accumulator.finish()!!.playedMs)
    }

    @Test
    fun `a backwards position never subtracts`() {
        accumulator.start("v1", durationMs = 600_000, startedAt = 0)
        accumulator.onPosition(20_000)
        accumulator.onPosition(5_000)
        accumulator.onPosition(8_000)

        assertEquals(23_000L, accumulator.finish()!!.playedMs)
    }

    @Test
    fun `starting a new track resets the accumulator`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(30_000)
        accumulator.start("v2", durationMs = 60_000, startedAt = 1_000)

        val event = accumulator.finish()!!
        assertEquals("v2", event.videoId)
        assertEquals(0L, event.playedMs)
    }

    @Test
    fun `restore resumes where the previous process left off`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(20_000)
        val progress = accumulator.current

        val restored = ListenAccumulator()
        restored.restore(progress)
        restored.onPosition(30_000)

        assertEquals(30_000L, restored.finish()!!.playedMs)
    }

    @Test
    fun `restore ignores an already finished track`() {
        accumulator.start("v1", durationMs = 60_000, startedAt = 0)
        accumulator.onPosition(20_000)
        accumulator.finish()

        val restored = ListenAccumulator()
        restored.restore(accumulator.current)

        assertNull(restored.current)
        assertNull(restored.finish())
    }
}
