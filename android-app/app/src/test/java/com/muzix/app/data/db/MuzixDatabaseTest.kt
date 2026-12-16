package com.muzix.app.data.db

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MuzixDatabaseTest {

    private lateinit var db: MuzixDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            MuzixDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun trackUpsertIsReadable() = runTest {
        val track = TrackEntity(
            videoId = "abc123",
            title = "A Song",
            channel = "A Channel",
            channelId = "chan1",
            durationMs = 180_000,
            thumbnailUrl = "https://example.test/thumb.jpg",
            firstSeenAt = 1L,
            lastSeenAt = 2L,
        )
        db.trackDao().upsert(track)

        assertEquals(track, db.trackDao().get("abc123"))
        assertEquals(1, db.trackDao().observeAll().first().size)
    }

    @Test
    fun audioCacheTotalsBytesAndPins() = runTest {
        val dao = db.audioCacheDao()
        dao.upsert(cacheEntry("a", bytes = 100))
        dao.upsert(cacheEntry("b", bytes = 250))

        assertEquals(350L, dao.observeTotalBytes().first())

        dao.setPinned("a", true)
        assertTrue(dao.get("a")!!.pinned)
    }

    @Test
    fun playlistTracksAreOrdered() = runTest {
        val dao = db.playlistDao()
        val playlistId = dao.insert(PlaylistEntity(name = "Mix", createdAt = 0L, updatedAt = 0L))
        dao.insertTrack(PlaylistTrackEntity(playlistId = playlistId, videoId = "v2", position = 1, addedAt = 0L))
        dao.insertTrack(PlaylistTrackEntity(playlistId = playlistId, videoId = "v1", position = 0, addedAt = 0L))

        assertEquals(listOf("v1", "v2"), dao.observeTracks(playlistId).first().map { it.videoId })
    }

    private fun cacheEntry(videoId: String, bytes: Long) = AudioCacheEntity(
        videoId = videoId,
        filePath = "/tmp/$videoId.m4a",
        bytes = bytes,
        sha256 = "hash-$videoId",
        durationMs = 1_000,
        pinned = false,
        lastPlayedAt = 0L,
        playCount = 0,
        fetchedAt = 0L,
    )
}
