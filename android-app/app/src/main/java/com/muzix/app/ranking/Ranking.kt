package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem
import kotlin.math.exp
import kotlin.math.max

private const val DAY_MS = 86_400_000.0

/**
 * Aggregate listening signals for one track, observed on this device.
 *
 * @param plays number of times the track was started.
 * @param completions number of plays that reached the end.
 * @param skips number of plays that were abandoned early.
 * @param repeats number of times the track was replayed back to back.
 * @param liked whether the user liked the track.
 * @param lastPlayedAt epoch millis of the last play, or 0 when never played.
 * @param channelId the YouTube channel that published the track.
 */
data class TrackStats(
  val videoId: String,
  val plays: Int,
  val completions: Int,
  val skips: Int,
  val repeats: Int,
  val liked: Boolean,
  val lastPlayedAt: Long,
  val channelId: String,
)

/**
 * Weights for the local ranker, in one place so they can be tuned together.
 * Positive signals (finishing, repeating, liking, freshness) add up; skips,
 * replayed tracks and saturated channels subtract.
 */
object RankingWeights {
  /** Points for a fully completed play, scaled by the completion rate. */
  const val COMPLETION = 2.0

  /** Points per repeat of a track. */
  const val REPEAT = 0.4

  /** Points removed per skip. */
  const val SKIP_PENALTY = 1.5

  /** Bonus for a liked track. */
  const val LIKE = 2.5

  /** Weight of the recency term; a track played just now gets this many points. */
  const val RECENCY = 1.0

  /** Days after which recency has decayed to 1/e: recency = exp(-ageDays / RECENCY_DECAY). */
  const val RECENCY_DECAY = 14.0

  /** Multiplier for how often a candidate co-occurs with the played seeds. */
  const val CO_OCCURRENCE = 1.5

  /** Points removed when a candidate has already been played.
   *  ponytail: binary penalty, upgrade to a per-play penalty if the queue
   *  starts repeating too many old picks. */
  const val PLAYED_PENALTY = 2.0

  /** Points removed per already-played track from the candidate's channel. */
  const val CHANNEL = 0.75
}

/**
 * Scores a track from the user's own history: completion rate, repeats, likes
 * and recency add up, skips subtract. Higher is better; the scale is arbitrary
 * and only meaningful relative to other tracks.
 */
class HistoryRanker(val weights: RankingWeights = RankingWeights) {

  fun score(stats: TrackStats, now: Long): Double {
    // Guard against completions > plays from bad data; the rate stays in [0, 1].
    val completionRate = if (stats.plays > 0) {
      stats.completions.coerceIn(0, stats.plays).toDouble() / stats.plays
    } else {
      0.0
    }
    val ageDays = max(0L, now - stats.lastPlayedAt).toDouble() / DAY_MS
    // Never played: no recency credit, even though epoch 0 would decay to ~0 anyway.
    val recency = if (stats.lastPlayedAt > 0L) exp(-ageDays / RankingWeights.RECENCY_DECAY) else 0.0

    return RankingWeights.COMPLETION * completionRate +
      RankingWeights.REPEAT * stats.repeats +
      (if (stats.liked) RankingWeights.LIKE else 0.0) +
      RankingWeights.RECENCY * recency -
      RankingWeights.SKIP_PENALTY * stats.skips
  }
}

/**
 * Item-to-item co-occurrence learned from listening sessions: consecutive
 * tracks in a session are counted as neighbours of each other (symmetric),
 * weighted by how much of the session was actually listened to.
 */
class CoOccurrenceIndex {
  private val pairs = LinkedHashMap<String, LinkedHashMap<String, Double>>()

  /**
   * Records one session, in play order. [completionRatio] in [0, 1] scales the
   * weight so a session that was mostly skipped barely counts.
   */
  fun record(session: List<String>, completionRatio: Double) {
    if (session.size < 2) return
    val weight = completionRatio.coerceIn(0.0, 1.0)
    if (weight <= 0.0) return
    session.zipWithNext().forEach { (a, b) ->
      if (a == b) return@forEach // a track is never its own neighbour
      add(a, b, weight)
      add(b, a, weight)
    }
  }

  private fun add(from: String, to: String, weight: Double) {
    val row = pairs.getOrPut(from) { LinkedHashMap() }
    row[to] = (row[to] ?: 0.0) + weight
  }

  /**
   * Neighbours of [videoId], strongest first. Scores are normalized so the
   * strongest neighbour is 1.0. Returns at most [limit] entries; ties are
   * broken by video id so the result is deterministic.
   */
  fun neighbors(videoId: String, limit: Int): List<Pair<String, Double>> {
    if (limit <= 0) return emptyList()
    val row = pairs[videoId] ?: return emptyList()
    val strongest = row.values.maxOrNull() ?: return emptyList()
    if (strongest <= 0.0) return emptyList()
    return row.entries
      .map { it.key to it.value / strongest }
      .sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
      .take(limit)
  }

  /** Raw weighted counts, exposed as a defensive copy: source -> neighbour -> weight. */
  fun counts(): Map<String, Map<String, Double>> = pairs.mapValues { it.value.toMap() }
}

/**
 * Turns a pool of candidates into a ranked, de-duplicated, channel-diverse list.
 *
 * Each candidate is scored as
 * `history + CO_OCCURRENCE * co-occurrence with played seeds - played penalty - channel penalty`,
 * then selected greedily with a per-channel cap.
 */
class CandidateGenerator(
  private val history: HistoryRanker,
  private val co: CoOccurrenceIndex,
) {

  /**
   * @param candidates raw YouTube results; duplicates by video id are collapsed (first wins).
   * @param stats per-track history, keyed by video id.
   * @param played video ids already played in this context; they are penalized and feed co-occurrence.
   * @param now epoch millis used for recency decay.
   * @param perChannelCap maximum results per channel; non-positive means unlimited.
   *        Candidates with a blank channel id are never capped.
   */
  fun rank(
    candidates: List<YoutubeItem>,
    stats: Map<String, TrackStats>,
    played: Set<String>,
    now: Long,
    perChannelCap: Int = 2,
  ): List<YoutubeItem> {
    val unique = LinkedHashMap<String, YoutubeItem>()
    for (item in candidates) unique.getOrPut(item.videoId) { item }

    // Normalized neighbour maps for each seed, computed once.
    val seedNeighbors: List<Map<String, Double>> =
      played.map { co.neighbors(it, Int.MAX_VALUE).toMap() }
    val playedChannelCounts: Map<String, Int> = played
      .mapNotNull { stats[it]?.channelId }
      .filter { it.isNotBlank() }
      .groupingBy { it }
      .eachCount()

    val scored = unique.values.map { item ->
      val historyScore = stats[item.videoId]?.let { history.score(it, now) } ?: 0.0
      val coScore = if (seedNeighbors.isEmpty()) {
        0.0
      } else {
        seedNeighbors.sumOf { it[item.videoId] ?: 0.0 } / seedNeighbors.size
      }
      val playedPenalty = if (item.videoId in played) RankingWeights.PLAYED_PENALTY else 0.0
      val channelPenalty = RankingWeights.CHANNEL * (playedChannelCounts[item.channelId] ?: 0)
      item to (historyScore + RankingWeights.CO_OCCURRENCE * coScore - playedPenalty - channelPenalty)
    }.sortedWith(
      compareByDescending<Pair<YoutubeItem, Double>> { it.second }.thenBy { it.first.videoId },
    )

    val perChannel = HashMap<String, Int>()
    val result = ArrayList<YoutubeItem>(scored.size)
    for ((item, _) in scored) {
      val channel = item.channelId
      if (perChannelCap > 0 && channel.isNotBlank()) {
        val taken = perChannel[channel] ?: 0
        if (taken >= perChannelCap) continue
        perChannel[channel] = taken + 1
      }
      result.add(item)
    }
    return result
  }
}
