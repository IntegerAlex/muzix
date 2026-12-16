package com.muzix.app.ranking

import kotlin.math.exp
import kotlin.math.pow

/**
 * First-order transitions between tracks, learned from this user's own sessions.
 *
 * Counts decay with a half-life so taste drifts instead of being frozen. This is the
 * "what usually follows this" signal from session-based recommendation literature.
 *
 * ponytail: decay is applied globally on each write, O(edges). Fine for a personal
 * library; if it ever grows, store a timestamp per edge and decay lazily on read.
 */
class SessionModel(
    private val halfLifeDays: Double = 14.0,
) {
    private val transitions = mutableMapOf<String, MutableMap<String, Double>>()
    private var lastUpdated: Long? = null

    /** Records consecutive pairs in [session], weighted by how much of the track was heard. */
    fun observe(session: List<String>, completionRatio: Double, at: Long) {
        if (session.size < 2) return
        val weight = completionRatio.coerceIn(0.0, 1.0)
        if (weight <= 0.0) return
        decay(at)
        for (index in 0 until session.lastIndex) {
            val from = session[index]
            val to = session[index + 1]
            if (from == to) continue
            val row = transitions.getOrPut(from) { mutableMapOf() }
            row[to] = (row[to] ?: 0.0) + weight
        }
        lastUpdated = at
    }

    /** Normalized probability of each follower of [after], strongest first. */
    fun nextProbabilities(after: String, at: Long, limit: Int = 20): List<Pair<String, Double>> {
        if (limit <= 0) return emptyList()
        val row = transitions[after] ?: return emptyList()
        val decayed = row.mapValues { (_, count) -> count * decayFactor(at) }
        val total = decayed.values.sum()
        if (total <= 0.0) return emptyList()
        return decayed.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key to it.value / total }
    }

    /** Normalized probability of [to] following [from], or 0 when unobserved. */
    fun probability(from: String, to: String, at: Long): Double {
        val row = transitions[from] ?: return 0.0
        val decayed = row.mapValues { (_, count) -> count * decayFactor(at) }
        val total = decayed.values.sum()
        if (total <= 0.0) return 0.0
        return (decayed[to] ?: 0.0) / total
    }

    fun snapshot(): Map<String, Map<String, Double>> =
        transitions.mapValues { (_, row) -> row.toMap() }

    fun restore(snapshot: Map<String, Map<String, Double>>, at: Long) {
        transitions.clear()
        snapshot.forEach { (from, row) -> transitions[from] = row.toMutableMap() }
        lastUpdated = at
    }

    private fun decay(at: Long) {
        val last = lastUpdated ?: return
        if (at <= last) return
        val factor = decayFactor(at)
        transitions.values.forEach { row ->
            row.entries.forEach { entry -> entry.setValue(entry.value * factor) }
        }
        lastUpdated = at
    }

    private fun decayFactor(at: Long): Double {
        val last = lastUpdated ?: return 1.0
        if (halfLifeDays <= 0.0) return 1.0
        val days = (at - last).coerceAtLeast(0L) / 86_400_000.0
        return 0.5.pow(days / halfLifeDays)
    }
}

/** Exponential recency weight used by the ranker: 1.0 now, 0.5 after [halfLifeDays]. */
fun recencyWeight(ageMs: Long, halfLifeDays: Double = 14.0): Double {
    if (ageMs <= 0L) return 1.0
    val days = ageMs / 86_400_000.0
    return exp(-days * kotlin.math.ln(2.0) / halfLifeDays)
}
