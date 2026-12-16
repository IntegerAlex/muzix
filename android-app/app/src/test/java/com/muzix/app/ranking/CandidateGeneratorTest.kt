package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateGeneratorTest {

  private val now = 1_700_000_000_000L
  private val co = CoOccurrenceIndex()
  private val generator = CandidateGenerator(HistoryRanker(), co)

  private fun item(id: String, channelId: String = "ch-$id", title: String = "Title $id") =
    YoutubeItem(
      videoId = id,
      title = title,
      channel = "Channel $id",
      channelId = channelId,
      durationMs = 180_000,
      thumbnailUrl = "",
    )

  private fun stats(
    id: String,
    plays: Int = 0,
    completions: Int = 0,
    skips: Int = 0,
    repeats: Int = 0,
    liked: Boolean = false,
    lastPlayedAt: Long = now,
    channelId: String = "ch-$id",
  ) = TrackStats(id, plays, completions, skips, repeats, liked, lastPlayedAt, channelId)

  @Test
  fun `emptyCandidatesReturnEmpty`() {
    assertTrue(generator.rank(emptyList(), emptyMap(), emptySet(), now).isEmpty())
  }

  @Test
  fun `duplicateVideoIdsCollapse`() {
    val out = generator.rank(listOf(item("a"), item("a"), item("b")), emptyMap(), emptySet(), now)
    assertEquals(listOf("a", "b"), out.map { it.videoId })
  }

  @Test
  fun `tiesAreBrokenByVideoId`() {
    val out = generator.rank(listOf(item("z"), item("a")), emptyMap(), emptySet(), now)
    assertEquals(listOf("a", "z"), out.map { it.videoId })
  }

  @Test
  fun `higherHistoryScoreComesFirst`() {
    val stats = mapOf(
      "a" to stats("a", plays = 5, completions = 5, liked = true),
      "b" to stats("b", plays = 1, completions = 0, skips = 1),
    )
    val out = generator.rank(listOf(item("b"), item("a")), stats, emptySet(), now)
    assertEquals(listOf("a", "b"), out.map { it.videoId })
  }

  @Test
  fun `alreadyPlayedCandidatesArePenalized`() {
    val out = generator.rank(listOf(item("a"), item("b")), emptyMap(), setOf("a"), now)
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `coOccurrenceWithPlayedSeedsBoostsCandidates`() {
    co.record(listOf("seed", "a"), 1.0)
    val out = generator.rank(listOf(item("b"), item("a")), emptyMap(), setOf("seed"), now)
    assertEquals(listOf("a", "b"), out.map { it.videoId })
  }

  @Test
  fun `playedChannelsArePenalized`() {
    val stats = mapOf("seed" to stats("seed", channelId = "ch-a"))
    val out = generator.rank(
      listOf(item("a", channelId = "ch-a"), item("b", channelId = "ch-b")),
      stats,
      setOf("seed"),
      now,
    )
    assertEquals(listOf("b", "a"), out.map { it.videoId })
  }

  @Test
  fun `capsTracksPerChannel`() {
    val out = generator.rank(
      listOf(item("a", "ch"), item("b", "ch"), item("c", "ch")),
      emptyMap(),
      emptySet(),
      now,
      perChannelCap = 2,
    )
    assertEquals(listOf("a", "b"), out.map { it.videoId })
  }

  @Test
  fun `capOneKeepsFirstPerChannel`() {
    val out = generator.rank(
      listOf(item("a", "ch1"), item("b", "ch1"), item("c", "ch2")),
      emptyMap(),
      emptySet(),
      now,
      perChannelCap = 1,
    )
    assertEquals(listOf("a", "c"), out.map { it.videoId })
  }

  @Test
  fun `nonPositiveCapMeansUnlimited`() {
    val out = generator.rank(
      listOf(item("a", "ch"), item("b", "ch"), item("c", "ch")),
      emptyMap(),
      emptySet(),
      now,
      perChannelCap = 0,
    )
    assertEquals(3, out.size)
  }

  @Test
  fun `blankChannelsAreNotCappedTogether`() {
    val out = generator.rank(
      listOf(item("a", ""), item("b", "")),
      emptyMap(),
      emptySet(),
      now,
      perChannelCap = 1,
    )
    assertEquals(2, out.size)
  }
}
