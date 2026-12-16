package com.muzix.app.data.repository

import com.muzix.app.data.db.MuzixDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnalyticsRepositoryTest {

    private val day = 86_400_000L
    private lateinit var db: MuzixDatabase
    private lateinit var repository: AnalyticsRepository

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        repository = AnalyticsRepository(db.listeningEventDao(), db.trackDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seed() {
        db.trackDao().upsert(trackEntity("a", channelId = "ch-a"))
        db.trackDao().upsert(trackEntity("b", channelId = "ch-b"))
        db.trackDao().upsert(trackEntity("c", channelId = "ch-a"))

        val dao = db.listeningEventDao()
        dao.insert(listeningEvent("a", startedAt = day, playedMs = 100))
        dao.insert(listeningEvent("a", startedAt = 2 * day, playedMs = 10, terminal = TERMINAL_SKIP))
        dao.insert(listeningEvent("b", startedAt = 3 * day, playedMs = 50))
        // Unknown duration must not blow up the completion math.
        dao.insert(
            listeningEvent("c", startedAt = 4 * day, playedMs = 0, durationMs = 0, terminal = TERMINAL_SKIP),
        )
    }

    @Test
    fun `totals sum the event log`() = runTest {
        seed()
        assertEquals(AnalyticsTotals(events = 4, tracks = 3, playedMs = 160, completions = 2, skips = 2), repository.totals())
    }

    @Test
    fun `skip rate is the share of abandoned sessions`() = runTest {
        assertEquals(0.0, repository.skipRate(), 0.0)
        seed()
        assertEquals(0.5, repository.skipRate(), 1e-9)
    }

    @Test
    fun `completion rate averages the heard fraction`() = runTest {
        seed()
        // (100/100 + 10/100 + 50/100 + 0/unknown) / 4
        assertEquals(0.4, repository.completionRate(), 1e-9)
    }

    @Test
    fun `top songs order by plays then listened time`() = runTest {
        seed()
        val songs = repository.topSongs()
        assertEquals(listOf("a", "b", "c"), songs.map { it.track.videoId })
        assertEquals(2, songs[0].plays)
        assertEquals(110L, songs[0].playedMs)
        assertEquals(1, songs[0].completions)
        assertEquals(1, songs[0].skips)
        assertEquals(listOf("a", "b"), repository.topSongs(limit = 2).map { it.track.videoId })
        assertTrue(repository.topSongs(limit = 0).isEmpty())
    }

    @Test
    fun `recent activity is newest first and limited`() = runTest {
        seed()
        val recent = repository.recentActivity(limit = 2)
        assertEquals(listOf("c", "b"), recent.map { it.videoId })
        assertTrue(repository.recentActivity(limit = 0).isEmpty())
    }

    @Test
    fun `discovery counts tracks, channels and the recent window`() = runTest {
        seed()
        val stats = repository.discovery(now = 10 * day, windowDays = 7)
        assertEquals(3, stats.distinctTracks)
        assertEquals(2, stats.distinctChannels)
        // First heard: a=1d, b=3d, c=4d; cutoff is 3d.
        assertEquals(2, stats.newTracksInWindow)
        assertEquals(7, stats.windowDays)
    }

    @Test
    fun `channel affinity orders by listened time`() = runTest {
        seed()
        val channels = repository.channelAffinity()
        assertEquals(listOf("ch-a", "ch-b"), channels.map { it.channelId })
        assertEquals(3, channels[0].plays)
        assertEquals(110L, channels[0].playedMs)
        assertEquals("Channel a", channels[0].channel)
        assertTrue(repository.channelAffinity(limit = 0).isEmpty())
    }

    @Test
    fun `empty history is all zeros`() = runTest {
        assertEquals(AnalyticsTotals(0, 0, 0, 0, 0), repository.totals())
        assertEquals(0.0, repository.skipRate(), 0.0)
        assertEquals(0.0, repository.completionRate(), 0.0)
        assertTrue(repository.topSongs().isEmpty())
        assertTrue(repository.recentActivity().isEmpty())
        assertTrue(repository.channelAffinity().isEmpty())
        assertEquals(DiscoveryStats(0, 0, 0, 7), repository.discovery(now = 0))
    }
}
