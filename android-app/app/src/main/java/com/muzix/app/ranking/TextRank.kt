package com.muzix.app.ranking

import kotlin.math.ln

/**
 * Okapi BM25 over a small local corpus (cached titles, channels, playlists).
 *
 * Used for the local half of search, where the catalog is text in Room and exact
 * substring matching is too dumb.
 */
class Bm25(
    documents: List<String>,
    private val k1: Double = 1.2,
    private val b: Double = 0.75,
) {
    private val tokenized = documents.map(::tokenize)
    private val documentLengths = tokenized.map { it.size.toDouble() }
    private val averageLength =
        documentLengths.average().takeIf { !it.isNaN() && it > 0.0 } ?: 1.0
    private val documentFrequency = mutableMapOf<String, Int>().apply {
        tokenized.forEach { tokens ->
            tokens.toSet().forEach { token -> this[token] = (this[token] ?: 0) + 1 }
        }
    }

    fun score(query: String, documentIndex: Int): Double {
        if (documentIndex !in tokenized.indices) return 0.0
        val terms = tokenize(query)
        if (terms.isEmpty()) return 0.0
        val tokens = tokenized[documentIndex]
        if (tokens.isEmpty()) return 0.0
        val frequencies = tokens.groupingBy { it }.eachCount()
        val length = documentLengths[documentIndex]
        var total = 0.0
        for (term in terms) {
            val tf = frequencies[term] ?: continue
            val df = documentFrequency[term] ?: 0
            if (df == 0) continue
            val idf = ln(1.0 + (tokenized.size - df + 0.5) / (df + 0.5))
            val numerator = tf * (k1 + 1)
            val denominator = tf + k1 * (1 - b + b * length / averageLength)
            total += idf * numerator / denominator
        }
        return total
    }

    fun rank(query: String): List<Int> = tokenized.indices
        .map { it to score(query, it) }
        .filter { it.second > 0.0 }
        .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first })
        .map { it.first }

    private fun tokenize(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
}

/**
 * Reciprocal Rank Fusion: merge ranked lists from different sources without having to
 * calibrate their scores. Each list votes 1/(k + rank); the best average wins.
 */
object ReciprocalRankFusion {
    fun <T> merge(lists: List<List<T>>, k: Int = 60): List<T> {
        val scores = LinkedHashMap<T, Double>()
        for (list in lists) {
            list.distinct().forEachIndexed { index, item ->
                scores[item] = (scores[item] ?: 0.0) + 1.0 / (k + index + 1)
            }
        }
        return scores.entries
            .sortedWith(compareByDescending<Map.Entry<T, Double>> { it.value }.thenBy { it.key.toString() })
            .map { it.key }
    }
}
