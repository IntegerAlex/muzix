package com.muzix.app.ranking

import com.muzix.app.data.youtube.YoutubeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionModelTest {

    private val day = 86_400_000L

    @Test
    fun recordsConsecutiveTransitionsOnly() {
        val model = SessionModel()
        model.observe(listOf("a", "b", "c"), completionRatio = 1.0, at = 0)

        assertEquals(listOf("b"), model.nextProbabilities("a", 0).map { it.first })
        assertEquals(listOf("c"), model.nextProbabilities("b", 0).map { it.first })
        assertTrue(model.nextProbabilities("c", 0).isEmpty())
    }

    @Test
    fun probabilitiesAreNormalized() {
        val model = SessionModel()
        model.observe(listOf("a", "b"), 1.0, 0)
        model.observe(listOf("a", "c"), 1.0, 0)

        val probabilities = model.nextProbabilities("a", 0)
        assertEquals(2, probabilities.size)
        assertEquals(1.0, probabilities.sumOf { it.second }, 1e-9)
        assertEquals(0.5, probabilities.first().second, 1e-9)
    }

    @Test
    fun singleItemSessionsRecordNothing() {
        val model = SessionModel()
        model.observe(listOf("a"), 1.0, 0)
        assertTrue(model.nextProbabilities("a", 0).isEmpty())
    }

    @Test
    fun zeroCompletionRecordsNothing() {
        val model = SessionModel()
        model.observe(listOf("a", "b"), 0.0, 0)
        assertTrue(model.nextProbabilities("a", 0).isEmpty())
    }

    @Test
    fun olderTransitionsDecayAgainstNewerOnes() {
        val model = SessionModel(halfLifeDays = 7.0)
        model.observe(listOf("a", "b"), 1.0, 0)
        model.observe(listOf("a", "c"), 1.0, 14 * day)

        val probabilities = model.nextProbabilities("a", 14 * day).toMap()
        assertTrue("newer follower should dominate", probabilities.getValue("c") > probabilities.getValue("b"))
    }

    @Test
    fun probabilityIsNormalizedPerSource() {
        val model = SessionModel()
        model.observe(listOf("a", "b"), 1.0, 0)
        model.observe(listOf("a", "c"), 1.0, 0)

        assertEquals(0.5, model.probability("a", "b", 0), 1e-9)
        assertEquals(0.0, model.probability("a", "zzz", 0), 1e-9)
        assertEquals(0.0, model.probability("unknown", "b", 0), 1e-9)
    }

    @Test
    fun snapshotRoundTrips() {
        val model = SessionModel()
        model.observe(listOf("a", "b", "c"), 0.8, 0)
        val restored = SessionModel()
        restored.restore(model.snapshot(), at = 0)

        assertEquals(model.nextProbabilities("a", 0), restored.nextProbabilities("a", 0))
    }
}

class OnlineRankerTest {

    private val features = DoubleArray(RankFeature.entries.size) { 1.0 }

    @Test
    fun scoreIsAProbability() {
        val ranker = OnlineRanker()
        val score = ranker.score(features)
        assertTrue(score > 0.0 && score < 1.0)
    }

    @Test
    fun positiveRewardRaisesTheScoreForSeenFeatures() {
        val ranker = OnlineRanker()
        val before = ranker.score(features)
        repeat(10) { ranker.update(features, reward = 1.0) }
        assertTrue(ranker.score(features) > before)
    }

    @Test
    fun negativeRewardLowersTheScoreForSeenFeatures() {
        val ranker = OnlineRanker()
        val before = ranker.score(features)
        repeat(10) { ranker.update(features, reward = 0.0) }
        assertTrue(ranker.score(features) < before)
    }

    @Test
    fun weightsCanBeSavedAndRestored() {
        val ranker = OnlineRanker()
        repeat(5) { ranker.update(features, reward = 1.0) }
        val saved = ranker.weights()

        val restored = OnlineRanker()
        restored.restore(saved)

        assertEquals(ranker.score(features), restored.score(features), 1e-9)
    }
}

class DiversityRerankerTest {

    @Test
    fun capsTracksPerChannel() {
        val ranked = listOf(
            RankedItem(item("a", "one", "ch1"), 10.0),
            RankedItem(item("b", "two", "ch1"), 9.0),
            RankedItem(item("c", "three", "ch1"), 8.0),
            RankedItem(item("d", "four", "ch2"), 1.0),
        )
        val result = DiversityReranker(channelCap = 2).rerank(ranked, limit = 4)
        assertEquals(2, result.count { it.channelId == "ch1" })
        assertTrue(result.any { it.videoId == "d" })
    }

    @Test
    fun prefersADissimilarItemOverANearDuplicate() {
        val ranked = listOf(
            RankedItem(item("a", "love song", "ch1"), 10.0),
            RankedItem(item("b", "love song official", "ch2"), 9.9),
            RankedItem(item("c", "rainy jazz", "ch3"), 5.0),
        )
        val result = DiversityReranker(lambda = 0.5, channelCap = 5).rerank(ranked, limit = 2)
        assertEquals(listOf("a", "c"), result.map { it.videoId })
    }

    @Test
    fun deduplicatesAndRespectsLimit() {
        val ranked = listOf(
            RankedItem(item("a", "one", "ch1"), 3.0),
            RankedItem(item("a", "one", "ch1"), 2.0),
            RankedItem(item("b", "two", "ch2"), 1.0),
        )
        assertEquals(listOf("a"), DiversityReranker().rerank(ranked, limit = 1).map { it.videoId })
    }

    @Test
    fun emptyInputIsEmpty() {
        assertTrue(DiversityReranker().rerank(emptyList(), 5).isEmpty())
        assertTrue(DiversityReranker().rerank(listOf(RankedItem(item("a", "x", "c"), 1.0)), 0).isEmpty())
    }
}

class TextRankTest {

    @Test
    fun bm25RanksTheMatchingDocumentFirst() {
        val index = Bm25(listOf("kesariya brahmastra", "lofi beats to relax", "rain sounds"))
        assertEquals(listOf(0), index.rank("kesariya"))
    }

    @Test
    fun bm25IgnoresUnknownTerms() {
        val index = Bm25(listOf("a b c"))
        assertEquals(0.0, index.score("zzz", 0), 1e-9)
        assertTrue(index.rank("zzz").isEmpty())
    }

    @Test
    fun bm25PrefersTheShorterDocumentForTheSameTerm() {
        val index = Bm25(listOf("rain", "rain sounds for sleeping with thunder"))
        assertTrue(index.score("rain", 0) > index.score("rain", 1))
    }

    @Test
    fun rrfMergesAndDeduplicates() {
        val merged = ReciprocalRankFusion.merge(
            listOf(
                listOf("a", "b", "c"),
                listOf("b", "d"),
            ),
        )
        assertEquals("b", merged.first())
        assertEquals(merged.size, merged.distinct().size)
        assertTrue(merged.containsAll(listOf("a", "b", "c", "d")))
    }

    @Test
    fun rrfHandlesEmptyLists() {
        assertTrue(ReciprocalRankFusion.merge<String>(listOf(emptyList(), emptyList())).isEmpty())
    }
}

private fun item(id: String, title: String, channelId: String) = YoutubeItem(
    videoId = id,
    title = title,
    channel = "channel $channelId",
    channelId = channelId,
    durationMs = 180_000,
    thumbnailUrl = "",
)
