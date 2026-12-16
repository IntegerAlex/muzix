package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem

/**
 * Merges local (Room) and remote (YouTube) search results into one ordered list.
 *
 * Local results come first and win metadata conflicts, because they carry the
 * titles and channels the user has already seen. Ordering is by title match
 * strength (exact, then prefix), then channel match, then the caller's history
 * boost; remaining ties keep the merged local-then-remote order.
 */
class SearchRanker {

  /**
   * @param query the raw search text; surrounding whitespace is ignored.
   * @param local matches from the local catalog.
   * @param remote matches from YouTube.
   * @param historyBoost per-video-id score from [HistoryRanker] or co-occurrence,
   *        used only to break ties between equally relevant results.
   */
  fun order(
    query: String,
    local: List<YoutubeItem>,
    remote: List<YoutubeItem>,
    historyBoost: Map<String, Double> = emptyMap(),
  ): List<YoutubeItem> {
    val q = query.trim()
    val merged = LinkedHashMap<String, YoutubeItem>()
    for (item in local) merged.getOrPut(item.videoId) { item }
    for (item in remote) merged.getOrPut(item.videoId) { item }

    fun relevance(item: YoutubeItem): Int = when {
      q.isEmpty() -> 0
      item.title.equals(q, ignoreCase = true) -> 3
      item.title.startsWith(q, ignoreCase = true) -> 2
      item.channel.equals(q, ignoreCase = true) -> 1
      else -> 0
    }

    // sortedWith is stable, so equal (relevance, boost) pairs keep merge order.
    return merged.values.sortedWith(
      compareByDescending<YoutubeItem> { relevance(it) }
        .thenByDescending { historyBoost[it.videoId] ?: 0.0 },
    )
  }
}
