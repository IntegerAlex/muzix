package com.muzix.app.data.repository

import com.muzix.app.data.db.LikeEntity
import com.muzix.app.data.db.MuzixDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeRepositoryTest {

    private lateinit var db: MuzixDatabase
    private lateinit var youtube: FakeYoutubeFacade

    @Before
    fun setUp() {
        db = inMemoryDatabase()
        youtube = FakeYoutubeFacade()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun repository() = HomeRepository(
        youtube = youtube,
        trackDao = db.trackDao(),
        listeningDao = db.listeningEventDao(),
        likeDao = db.likeDao(),
        now = { 1_000L },
    )

    @Test
    fun `sections are ordered and de-duplicated`() = runTest {
        // a, b, c, g have history; d, e, f were only seen (never played).
        listOf("a", "b", "c", "g").forEach { db.trackDao().upsert(trackEntity(it)) }
        db.trackDao().upsert(trackEntity("d", lastSeenAt = 10))
        db.trackDao().upsert(trackEntity("e", lastSeenAt = 9))
        db.trackDao().upsert(trackEntity("f", lastSeenAt = 8))

        db.listeningEventDao().insert(listeningEvent("a", startedAt = 100))
        db.listeningEventDao().insert(
            listeningEvent("b", startedAt = 200, playedMs = 20, terminal = TERMINAL_SKIP),
        )
        db.listeningEventDao().insert(listeningEvent("c", startedAt = 300))
        db.listeningEventDao().insert(listeningEvent("c", startedAt = 400))
        db.listeningEventDao().insert(listeningEvent("g", startedAt = 500))
        db.likeDao().like(LikeEntity(videoId = "e", likedAt = 900))

        youtube.relatedResults = mapOf(
            "c" to listOf(youtubeItem("x"), youtubeItem("y"), youtubeItem("b")),
            "d" to listOf(youtubeItem("q"), youtubeItem("x")),
            "e" to listOf(youtubeItem("r"), youtubeItem("q")),
        )

        val sections = repository().sections()
        val byTitle = sections.associateBy { it.title }

        assertEquals(
            listOf(
                "Continue listening",
                "For you",
                "New for you",
                "Because you liked Title e",
                "Top picks",
                "Recently played",
            ),
            sections.map { it.title },
        )

        // Unfinished session only.
        assertEquals(listOf("b"), byTitle.getValue("Continue listening").items.map { it.videoId })

        // Strongest seed is c; b is already on screen above, so it is dropped here.
        val forYou = byTitle.getValue("For you")
        assertEquals(3, forYou.items.size)
        assertTrue(forYou.items.map { it.videoId }.containsAll(listOf("g", "x", "y")))
        assertFalse(forYou.items.any { it.videoId == "b" })
        assertEquals("Because you played Title c", forYou.reason)

        // x was already shown, so only q survives.
        assertEquals(listOf("q"), byTitle.getValue("New for you").items.map { it.videoId })
        assertEquals("New from Channel d", byTitle.getValue("New for you").reason)

        // q was already shown, so only r survives.
        val likedSection = byTitle.getValue("Because you liked Title e")
        assertEquals(listOf("r"), likedSection.items.map { it.videoId })
        assertEquals("More from Channel e", likedSection.reason)

        // g was claimed by "For you"; b has a negative score.
        assertEquals(listOf("c", "a"), byTitle.getValue("Top picks").items.map { it.videoId })

        // History row on purpose repeats what the rows above already showed.
        assertEquals(
            listOf("g", "c", "b", "a"),
            byTitle.getValue("Recently played").items.map { it.videoId },
        )

        sections.forEach { section ->
            assertEquals(
                "duplicate inside ${section.title}",
                section.items.size,
                section.items.map { it.videoId }.distinct().size,
            )
        }
    }

    @Test
    fun `empty database yields no sections and no network`() = runTest {
        assertTrue(repository().sections().isEmpty())
        assertTrue(youtube.relatedCalls.isEmpty())
    }

    @Test
    fun `related failure drops its row instead of the screen`() = runTest {
        db.trackDao().upsert(trackEntity("a"))
        db.listeningEventDao().insert(listeningEvent("a", startedAt = 100))
        youtube.failRelated = true

        val sections = repository().sections()
        assertTrue("failed extraction must hide its row", sections.none { it.title == "For you" })
        assertTrue("local rows still render", sections.any { it.title == "Recently played" })
        assertEquals(listOf("a"), youtube.relatedCalls)
    }
}
