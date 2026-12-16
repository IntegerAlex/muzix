package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankerTest {

  private val ranker = SearchRanker()

  private fun item(id: String, title: String = "Title $id", channel: String = "Channel $id") =
    YoutubeItem(
      videoId = id,
      title = title,
      channel = channel,
      channelId = "ch-$id",
      durationMs = 180_000,
      thumbnailUrl = "",
    )

  @Test
  fun `exactTitleMatchComesFirst`() {
    val out = ranker.order(
      "Song",
      local = listOf(item("a", title = "Song Two")),
      remote = listOf(item("b", title = "Song"), item("c", title = "Other")),
    )
    assertEquals(listOf("b", "a", "c"), out.map { it.videoId })
  }

  @Test
  fun `prefixMatchBeatsChannelMatch`() {
    val out = ranker.order(
      "muzix",
      local = listOf(item("a", title = "Other", channel = "Muzix")),
      remote = listOf(item("b", title = "Muzix mix")),
    )
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `titleMatchIgnoresCase`() {
    val out = ranker.order(
      "song",
      local = listOf(item("a", title = "Other")),
      remote = listOf(item("b", title = "SONG")),
    )
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `titleMatchOutranksHistoryBoost`() {
    val out = ranker.order(
      "Song",
      local = listOf(item("a", title = "Song two")),
      remote = listOf(item("b", title = "Unrelated")),
      historyBoost = mapOf("b" to 100.0),
    )
    assertEquals(listOf("a", "b"), out.map { it.videoId })
  }

  @Test
  fun `historyBoostBreaksTies`() {
    val out = ranker.order(
      "q",
      local = listOf(item("a"), item("b")),
      remote = emptyList(),
      historyBoost = mapOf("b" to 5.0),
    )
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `localMetadataWinsOnDuplicateVideoId`() {
    val out = ranker.order(
      "x",
      local = listOf(item("dup", title = "Local")),
      remote = listOf(item("dup", title = "Remote")),
    )
    assertEquals(1, out.size)
    assertEquals("Local", out.single().title)
  }

  @Test
  fun `duplicatesWithinLocalCollapse`() {
    val out = ranker.order(
      "q",
      local = listOf(item("a", title = "First"), item("a", title = "Second")),
      remote = emptyList(),
    )
    assertEquals(1, out.size)
    assertEquals("First", out.single().title)
  }

  @Test
  fun `mergesLocalBeforeRemoteOnTies`() {
    val out = ranker.order(
      "q",
      local = listOf(item("l1"), item("l2")),
      remote = listOf(item("r1")),
    )
    assertEquals(listOf("l1", "l2", "r1"), out.map { it.videoId })
  }

  @Test
  fun `blankQueryFallsBackToHistoryBoostThenMergeOrder`() {
    val out = ranker.order(
      "  ",
      local = listOf(item("a")),
      remote = listOf(item("b")),
      historyBoost = mapOf("b" to 1.0),
    )
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `emptyInputsReturnEmpty`() {
    assertTrue(ranker.order("q", emptyList(), emptyList()).isEmpty())
  }
}
