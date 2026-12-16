package com.muzix.app.ranking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoOccurrenceIndexTest {

  private val index = CoOccurrenceIndex()

  @Test
  fun `recordsConsecutivePairsInBothDirections`() {
    index.record(listOf("a", "b", "c"), 1.0)
    val counts = index.counts()

    assertEquals(1.0, counts.getValue("a").getValue("b"), 1e-9)
    assertEquals(1.0, counts.getValue("b").getValue("a"), 1e-9)
    assertEquals(1.0, counts.getValue("b").getValue("c"), 1e-9)
    assertEquals(1.0, counts.getValue("c").getValue("b"), 1e-9)
    // a and c are not consecutive, so they are not neighbours.
    assertNull(counts["a"]?.get("c"))
  }

  @Test
  fun `pairsAccumulateWeightedByCompletionRatio`() {
    index.record(listOf("a", "b"), 0.5)
    index.record(listOf("a", "b"), 0.5)
    assertEquals(1.0, index.counts().getValue("a").getValue("b"), 1e-9)
  }

  @Test
  fun `sessionWithOneItemRecordsNothing`() {
    index.record(listOf("a"), 1.0)
    assertTrue(index.counts().isEmpty())
  }

  @Test
  fun `consecutiveDuplicatesAreNotNeighbours`() {
    index.record(listOf("a", "a", "b"), 1.0)

    assertFalse(index.counts().getValue("a").containsKey("a"))
    assertEquals(1.0, index.counts().getValue("a").getValue("b"), 1e-9)
  }

  @Test
  fun `neighboursAreNormalizedDescendingAndLimited`() {
    index.record(listOf("a", "b"), 1.0)
    index.record(listOf("a", "c"), 0.25)

    // The strongest neighbour is normalized to 1.0, the rest scale with it.
    assertEquals(listOf("b" to 1.0, "c" to 0.25), index.neighbors("a", 10))
    assertEquals(listOf("b" to 1.0), index.neighbors("a", 1))
  }

  @Test
  fun `neighbourTiesAreBrokenByVideoId`() {
    index.record(listOf("seed", "z"), 1.0)
    index.record(listOf("seed", "a"), 1.0)
    assertEquals(listOf("a", "z"), index.neighbors("seed", 10).map { it.first })
  }

  @Test
  fun `unknownVideoHasNoNeighbours`() {
    assertTrue(index.neighbors("missing", 5).isEmpty())
  }

  @Test
  fun `nonPositiveLimitReturnsEmpty`() {
    index.record(listOf("a", "b"), 1.0)
    assertTrue(index.neighbors("a", 0).isEmpty())
    assertTrue(index.neighbors("a", -1).isEmpty())
  }

  @Test
  fun `completionRatioIsClampedToUnitRange`() {
    index.record(listOf("a", "b"), 2.0)
    assertEquals(1.0, index.counts().getValue("a").getValue("b"), 1e-9)

    // A non-positive ratio contributes nothing at all.
    index.record(listOf("x", "y"), -1.0)
    assertFalse(index.counts().containsKey("x"))
  }

  @Test
  fun `countsReturnsFreshCopies`() {
    index.record(listOf("a", "b"), 1.0)
    assertNotSame(index.counts().getValue("a"), index.counts().getValue("a"))
  }
}
