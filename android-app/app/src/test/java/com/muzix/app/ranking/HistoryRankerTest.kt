package com.muzix.app.ranking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class HistoryRankerTest {

  private val ranker = HistoryRanker()
  private val now = 1_700_000_000_000L
  private val day = 86_400_000L

  private fun stats(
    id: String = "v",
    plays: Int = 0,
    completions: Int = 0,
    skips: Int = 0,
    repeats: Int = 0,
    liked: Boolean = false,
    lastPlayedAt: Long = now,
    channelId: String = "c",
  ) = TrackStats(id, plays, completions, skips, repeats, liked, lastPlayedAt, channelId)

  @Test
  fun `completedTrackOutranksSkippedTrack`() {
    val completed = ranker.score(stats(plays = 5, completions = 5), now)
    val skipped = ranker.score(stats(plays = 5, completions = 0, skips = 5), now)
    assertTrue("completed=$completed should beat skipped=$skipped", completed > skipped)
  }

  @Test
  fun `completionContributesRateTimesWeight`() {
    // 2 of 4 plays completed -> completion rate 0.5; played just now -> full recency.
    val score = ranker.score(stats(plays = 4, completions = 2, lastPlayedAt = now), now)
    assertEquals(RankingWeights.COMPLETION * 0.5 + RankingWeights.RECENCY, score, 1e-9)
  }

  @Test
  fun `completionRateIsClampedToOne`() {
    // Bad data: more completions than plays must not score above a perfect track.
    val score = ranker.score(stats(plays = 2, completions = 5, lastPlayedAt = now), now)
    assertEquals(RankingWeights.COMPLETION + RankingWeights.RECENCY, score, 1e-9)
  }

  @Test
  fun `zeroPlaysHasNoCompletionTerm`() {
    val score = ranker.score(stats(plays = 0, completions = 3, lastPlayedAt = now), now)
    assertEquals(RankingWeights.RECENCY, score, 1e-9)
  }

  @Test
  fun `recencyDecaysWithAge`() {
    val fresh = ranker.score(stats(plays = 1, completions = 1, lastPlayedAt = now), now)
    val old = ranker.score(stats(plays = 1, completions = 1, lastPlayedAt = now - 60 * day), now)

    assertTrue("fresh=$fresh should beat old=$old", fresh > old)
    val expectedOld = RankingWeights.COMPLETION +
      RankingWeights.RECENCY * exp(-60.0 / RankingWeights.RECENCY_DECAY)
    assertEquals(expectedOld, old, 1e-9)
  }

  @Test
  fun `futureLastPlayedIsTreatedAsNow`() {
    val future = ranker.score(stats(plays = 1, completions = 1, lastPlayedAt = now + 5 * day), now)
    val fresh = ranker.score(stats(plays = 1, completions = 1, lastPlayedAt = now), now)
    assertEquals(fresh, future, 1e-9)
  }

  @Test
  fun `eachSkipLowersScoreByTheSkipPenalty`() {
    val clean = ranker.score(stats(plays = 3, completions = 3), now)
    val skipped = ranker.score(stats(plays = 3, completions = 3, skips = 2), now)
    assertEquals(clean - 2 * RankingWeights.SKIP_PENALTY, skipped, 1e-9)
  }

  @Test
  fun `repeatsAndLikesIncreaseScore`() {
    val base = ranker.score(stats(plays = 1, completions = 1), now)
    val repeated = ranker.score(stats(plays = 1, completions = 1, repeats = 3), now)
    val liked = ranker.score(stats(plays = 1, completions = 1, liked = true), now)

    assertEquals(base + 3 * RankingWeights.REPEAT, repeated, 1e-9)
    assertEquals(base + RankingWeights.LIKE, liked, 1e-9)
  }

  @Test
  fun `neverPlayedScoresZero`() {
    assertEquals(0.0, ranker.score(stats(lastPlayedAt = 0L), now), 1e-9)
  }
}
