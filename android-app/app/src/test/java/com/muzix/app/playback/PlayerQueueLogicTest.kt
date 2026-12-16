package com.muzix.app.playback

import com.muzix.app.data.youtube.YoutubeItem
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerQueueLogicTest {

    private val queue = listOf("a", "b", "c", "d", "e").map(::item)

    @Test
    fun `shuffle rebuild keeps the current track first`() {
        val (shuffled, index) = PlayerQueueLogic.reshuffle(queue, currentIndex = 2, random = Random(7))

        assertEquals(0, index)
        assertEquals("c", shuffled.first().videoId)
        assertEquals(queue.map { it.videoId }.toSet(), shuffled.map { it.videoId }.toSet())
        assertEquals(queue.size, shuffled.size)
    }

    @Test
    fun `shuffle of an empty queue stays empty`() {
        val (shuffled, index) = PlayerQueueLogic.reshuffle(emptyList(), currentIndex = 3)

        assertTrue(shuffled.isEmpty())
        assertEquals(0, index)
    }

    @Test
    fun `shuffle clamps an out of range index`() {
        val (shuffled, _) = PlayerQueueLogic.reshuffle(queue, currentIndex = 99)
        assertEquals("e", shuffled.first().videoId)
    }

    @Test
    fun `repeat one replays the same track when it completes`() {
        assertEquals(
            2,
            PlayerQueueLogic.advanceIndex(2, 5, RepeatMode.ONE, fromCompletion = true),
        )
    }

    @Test
    fun `repeat one still moves on when the user presses next`() {
        assertEquals(
            3,
            PlayerQueueLogic.advanceIndex(2, 5, RepeatMode.ONE, fromCompletion = false),
        )
    }

    @Test
    fun `repeat all wraps to the start`() {
        assertEquals(0, PlayerQueueLogic.advanceIndex(4, 5, RepeatMode.ALL))
    }

    @Test
    fun `repeat off stops at the end`() {
        assertNull(PlayerQueueLogic.advanceIndex(4, 5, RepeatMode.OFF))
    }

    @Test
    fun `next inside the queue advances`() {
        assertEquals(1, PlayerQueueLogic.advanceIndex(0, 5, RepeatMode.OFF))
    }

    @Test
    fun `previous at the start restarts or wraps`() {
        assertEquals(0, PlayerQueueLogic.previousIndex(0, 5, RepeatMode.OFF))
        assertEquals(4, PlayerQueueLogic.previousIndex(0, 5, RepeatMode.ALL))
        assertEquals(2, PlayerQueueLogic.previousIndex(3, 5, RepeatMode.OFF))
    }

    @Test
    fun `sleep timer expires at its deadline`() {
        assertFalse(PlayerQueueLogic.sleepExpired(null, now = 100))
        assertFalse(PlayerQueueLogic.sleepExpired(endsAt = 1_000, now = 999))
        assertTrue(PlayerQueueLogic.sleepExpired(endsAt = 1_000, now = 1_000))
        assertTrue(PlayerQueueLogic.sleepExpired(endsAt = 1_000, now = 5_000))
    }

    @Test
    fun `move item reorders and ignores bad indices`() {
        assertEquals(
            listOf("b", "c", "a"),
            PlayerQueueLogic.moveItem(listOf("a", "b", "c").map(::item), 0, 2).map { it.videoId },
        )
        assertEquals(queue, PlayerQueueLogic.moveItem(queue, 5, 0))
        assertEquals(queue, PlayerQueueLogic.moveItem(queue, 1, 1))
    }

    private fun item(videoId: String) = YoutubeItem(
        videoId = videoId,
        title = "Title $videoId",
        channel = "Channel",
        channelId = "channel",
        durationMs = 180_000,
        thumbnailUrl = "https://example.test/$videoId.jpg",
    )
}
