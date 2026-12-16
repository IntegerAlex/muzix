package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem

data class RankedItem(val item: YoutubeItem, val score: Double)

/**
 * Maximal Marginal Relevance: greedily pick the best item that is not a copy of what
 * is already in the list, plus a hard cap per channel.
 *
 * Without this, a ranked list collapses into one artist and the Home carousels all
 * look the same (the filter-bubble problem studied by Mehrotra et al., WSDM 2021).
 */
class DiversityReranker(
    private val lambda: Double = 0.7,
    private val channelCap: Int = 2,
) {
    fun rerank(ranked: List<RankedItem>, limit: Int): List<YoutubeItem> {
        if (limit <= 0) return emptyList()
        val remaining = ranked.distinctBy { it.item.videoId }.toMutableList()
        if (remaining.isEmpty()) return emptyList()

        val maxScore = remaining.maxOf { it.score }.takeIf { it > 0.0 } ?: 1.0
        val selected = mutableListOf<RankedItem>()
        val perChannel = mutableMapOf<String, Int>()

        while (selected.size < limit && remaining.isNotEmpty()) {
            var best: RankedItem? = null
            var bestValue = Double.NEGATIVE_INFINITY
            for (candidate in remaining) {
                val channel = candidate.item.channelId.ifBlank { candidate.item.channel }
                if (channel.isNotBlank() && (perChannel[channel] ?: 0) >= channelCap) continue
                val relevance = (candidate.score / maxScore).coerceIn(0.0, 1.0)
                val similarity = selected.maxOfOrNull { similarity(candidate.item, it.item) } ?: 0.0
                val value = lambda * relevance - (1.0 - lambda) * similarity
                if (value > bestValue) {
                    bestValue = value
                    best = candidate
                }
            }
            if (best == null) break
            selected += best
            remaining.remove(best)
            val channel = best.item.channelId.ifBlank { best.item.channel }
            if (channel.isNotBlank()) perChannel[channel] = (perChannel[channel] ?: 0) + 1
        }
        return selected.map { it.item }
    }

    private fun similarity(a: YoutubeItem, b: YoutubeItem): Double {
        if (a.videoId == b.videoId) return 1.0
        val sameChannel = a.channelId.isNotBlank() && a.channelId == b.channelId
        if (sameChannel) return 0.8
        val wordsA = titleWords(a.title)
        val wordsB = titleWords(b.title)
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0.0
        val shared = wordsA.intersect(wordsB).size
        return shared.toDouble() / wordsA.union(wordsB).size
    }

    private fun titleWords(title: String): Set<String> =
        title.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length > 2 && it !in STOP_WORDS }
            .toSet()

    private companion object {
        val STOP_WORDS = setOf("the", "and", "for", "with", "official", "video", "audio", "song", "lyrics")
    }
}
