package com.muzix.app.data.repository

import com.muzix.app.data.db.MuzixDatabase
import com.muzix.app.data.youtube.SearchKind
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MusicRepositoryTest {

    private lateinit var db: MuzixDatabase
    private lateinit var youtube: FakeYoutubeFacade
    private var clock = 1_000L
    private lateinit var repository: MusicRepository

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        youtube = FakeYoutubeFacade()
        repository = MusicRepository(youtube, db.trackDao(), now = { clock })
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `search upserts tracks and keeps the first sighting`() = runTest {
        youtube.searchResults = listOf(youtubeItem("a"), youtubeItem("b"), youtubeItem("a"))
        assertEquals(listOf("a", "b"), repository.search("  daft punk  ").map { it.videoId })
        assertEquals(listOf("daft punk" to SearchKind.TRACKS), youtube.searchCalls)
        assertEquals(1_000L, db.trackDao().get("a")!!.firstSeenAt)
        assertEquals(1_000L, db.trackDao().get("a")!!.lastSeenAt)

        clock = 2_000L
        youtube.searchResults = listOf(youtubeItem("a", title = "Updated title"), youtubeItem("c"))
        repository.search("daft punk")

        val a = db.trackDao().get("a")!!
        assertEquals("Updated title", a.title)
        assertEquals(1_000L, a.firstSeenAt)
        assertEquals(2_000L, a.lastSeenAt)
        assertEquals(3, db.trackDao().getAll().size)
    }

    @Test
    fun `blank query never reaches the network`() = runTest {
        assertTrue(repository.search("   ").isEmpty())
        assertTrue(youtube.searchCalls.isEmpty())
        assertEquals(0, db.trackDao().getAll().size)
    }

    @Test
    fun `related and playlist results are stored`() = runTest {
        youtube.relatedResults = mapOf("seed" to listOf(youtubeItem("r")))
        youtube.playlistResults = listOf(youtubeItem("p"))

        assertEquals(listOf("r"), repository.related("seed").map { it.videoId })
        assertEquals(listOf("p"), repository.playlist("PL123").map { it.videoId })

        assertEquals(listOf("seed"), youtube.relatedCalls)
        assertEquals(listOf("PL123"), youtube.playlistCalls)
        assertEquals("Title r", db.trackDao().get("r")!!.title)
        assertEquals("Title p", db.trackDao().get("p")!!.title)
    }

    @Test
    fun `channel results are stored like every other source`() = runTest {
        youtube.channelResults = mapOf("ch1" to listOf(youtubeItem("a"), youtubeItem("b")))

        assertEquals(listOf("a", "b"), repository.channel("ch1", limit = 10).map { it.videoId })

        assertEquals(listOf("ch1"), youtube.channelCalls)
        assertEquals("Title a", db.trackDao().get("a")!!.title)
        assertEquals("Title b", db.trackDao().get("b")!!.title)
    }

    @Test
    fun `track reads from the catalog and is null when unknown`() = runTest {
        assertNull(repository.track("missing"))

        youtube.searchResults = listOf(youtubeItem("a", title = "A Song", channel = "A Channel"))
        repository.search("a")

        val item = repository.track("a")!!
        assertEquals("A Song", item.title)
        assertEquals("A Channel", item.channel)
        assertEquals("ch-a", item.channelId)
        assertEquals(180_000L, item.durationMs)
    }
}
