package com.muzix.app.playback

import androidx.room.Room
import com.muzix.app.data.db.AudioCacheEntity
import com.muzix.app.data.db.MuzixDatabase
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: MuzixDatabase
    private lateinit var cache: AudioCache
    private lateinit var dir: File

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MuzixDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dir = tmp.newFolder("audio")
        cache = AudioCache(db.audioCacheDao(), dir)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun corruptFileIsRejectedAndRowDeleted() = runTest {
        val file = File(dir, "v1.m4a").apply { writeText("truncated") }
        db.audioCacheDao().upsert(entry("v1", file, sha256 = "not-the-real-hash"))

        assertNull(cache.get("v1"))
        assertNull(db.audioCacheDao().get("v1"))
        assertFalse(file.exists())
    }

    @Test
    fun verifiedFileIsReturned() = runTest {
        val file = File(dir, "v1.m4a").apply { writeText("good bytes") }
        db.audioCacheDao().upsert(entry("v1", file))

        assertEquals(file, cache.get("v1"))
    }

    @Test
    fun missingFileIsRejectedAndRowDeleted() = runTest {
        db.audioCacheDao().upsert(entry("gone", File(dir, "gone.m4a"), sha256 = "0".repeat(64)))

        assertNull(cache.get("gone"))
        assertNull(db.audioCacheDao().get("gone"))
    }

    @Test
    fun putIsAtomicWhenTempFileIsMissing() = runTest {
        val missing = File(dir, "v1.m4a.part")

        val error = runCatching { cache.put("v1", missing, durationMs = 1_000) }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertNull(db.audioCacheDao().get("v1"))
        assertEquals(0, dir.listFiles()!!.size)
    }

    @Test
    fun putMovesFileAndInsertsRow() = runTest {
        val temp = File(dir, "v1.m4a.part").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val expectedSha = sha256Hex(temp)

        val cached = cache.put("v1", temp, durationMs = 1_234)

        assertEquals(File(dir, "v1.m4a"), cached)
        assertFalse(temp.exists())
        assertEquals(4L, cached.length())

        val row = db.audioCacheDao().get("v1")!!
        assertEquals(cached.absolutePath, row.filePath)
        assertEquals(4L, row.bytes)
        assertEquals(expectedSha, row.sha256)
        assertEquals(1_234L, row.durationMs)
        assertFalse(row.pinned)
        assertTrue(row.fetchedAt > 0)
    }

    @Test
    fun evictionIsLeastRecentlyPlayedFirst() = runTest {
        val a = seed("a", bytes = 100, playedAt = 1)
        val b = seed("b", bytes = 100, playedAt = 2)
        val c = seed("c", bytes = 100, playedAt = 3)

        cache.evictIfNeeded(capBytes = 250)

        assertNull(db.audioCacheDao().get("a"))
        assertNotNull(db.audioCacheDao().get("b"))
        assertNotNull(db.audioCacheDao().get("c"))
        assertFalse(a.exists())
        assertTrue(b.exists())
        assertTrue(c.exists())
    }

    @Test
    fun pinnedAndProtectedRowsSurviveEviction() = runTest {
        seed("pinned", bytes = 100, playedAt = 1, pinned = true)
        seed("protected", bytes = 100, playedAt = 2)
        seed("old", bytes = 100, playedAt = 3)
        seed("new", bytes = 100, playedAt = 4)

        cache.evictIfNeeded(capBytes = 250, protected = setOf("protected"))

        assertNotNull(db.audioCacheDao().get("pinned"))
        assertNotNull(db.audioCacheDao().get("protected"))
        assertNull(db.audioCacheDao().get("old"))
        assertNull(db.audioCacheDao().get("new"))
    }

    @Test
    fun totalBytesSumsRows() = runTest {
        seed("a", bytes = 100, playedAt = 1)
        seed("b", bytes = 250, playedAt = 2)

        assertEquals(350L, cache.totalBytes().first())
    }

    @Test
    fun markPlayedUpdatesRecencyAndCount() = runTest {
        seed("a", bytes = 100, playedAt = 1)

        cache.markPlayed("a")

        val row = db.audioCacheDao().get("a")!!
        assertTrue(row.lastPlayedAt > 1)
        assertEquals(1, row.playCount)
    }

    @Test
    fun cleanupPartialsRemovesOnlyPartFiles() {
        val part = File(dir, "v1.m4a.part").apply { writeText("partial") }
        val completed = File(dir, "v2.m4a").apply { writeText("done") }

        assertEquals(1, cache.cleanupPartials())
        assertFalse(part.exists())
        assertTrue(completed.exists())
    }

    private fun entry(
        videoId: String,
        file: File,
        sha256: String = sha256Hex(file),
    ) = AudioCacheEntity(
        videoId = videoId,
        filePath = file.absolutePath,
        bytes = if (file.exists()) file.length() else 0L,
        sha256 = sha256,
        durationMs = 1_000,
        pinned = false,
        lastPlayedAt = 0,
        playCount = 0,
        fetchedAt = 0,
    )

    private suspend fun seed(
        videoId: String,
        bytes: Long,
        playedAt: Long,
        pinned: Boolean = false,
    ): File {
        val file = File(dir, "$videoId.m4a").apply { writeBytes(ByteArray(bytes.toInt()) { 1 }) }
        db.audioCacheDao().upsert(
            AudioCacheEntity(
                videoId = videoId,
                filePath = file.absolutePath,
                bytes = bytes,
                sha256 = sha256Hex(file),
                durationMs = 1_000,
                pinned = pinned,
                lastPlayedAt = playedAt,
                playCount = 0,
                fetchedAt = 0,
            ),
        )
        return file
    }
}
