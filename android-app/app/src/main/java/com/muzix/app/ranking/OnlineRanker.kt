package com.muzix.app.ranking

import kotlin.math.exp

/** The signals a Home candidate carries, in a fixed order. */
enum class RankFeature {
    HISTORY,
    CO_OCCURRENCE,
    TRANSITION,
    CHANNEL_AFFINITY,
    NOVELTY,
    RECENCY,
    LIKED,
}

/**
 * A tiny logistic regression that adapts its weights from this user's feedback.
 *
 * One user gives no collaborative signal, but they do give a reward stream: a
 * completed listen is positive, a skip is negative, a like is strongly positive.
 * Each reward nudges the weights toward whatever features preceded it, so ranking
 * personalizes over time without a server.
 */
class OnlineRanker(
    private val learningRate: Double = 0.05,
) {
    // Priors: history and co-occurrence lead, novelty is penalized, exploration stays small.
    private var weights = doubleArrayOf(1.0, 1.0, 1.0, 0.5, -0.5, 0.5, 1.0)

    init {
        require(weights.size == RankFeature.entries.size)
    }

    /** Predicted probability that the user wants this candidate, in (0, 1). */
    fun score(features: DoubleArray): Double {
        require(features.size == weights.size) { "expected ${weights.size} features, got ${features.size}" }
        return sigmoid(dot(weights, features))
    }

    /** One SGD step; [reward] is 0 (skip), 0.5 (partial) or 1 (complete/like). */
    fun update(features: DoubleArray, reward: Double) {
        require(features.size == weights.size)
        val error = reward.coerceIn(0.0, 1.0) - sigmoid(dot(weights, features))
        for (index in weights.indices) {
            weights[index] += learningRate * error * features[index]
        }
    }

    fun weights(): DoubleArray = weights.copyOf()

    fun restore(saved: DoubleArray) {
        if (saved.size == weights.size) weights = saved.copyOf()
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (index in a.indices) sum += a[index] * b[index]
        return sum
    }

    private fun sigmoid(value: Double): Double = 1.0 / (1.0 + exp(-value))
}
