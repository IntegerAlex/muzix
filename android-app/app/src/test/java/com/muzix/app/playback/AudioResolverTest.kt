package com.muzix.app.playback

import androidx.room.Room
import com.muzix.app.data.db.AudioCacheEntity
import com.muzix.app.data.db.MuzixDatabase
import com.muzix.app.data.youtube.AudioStream
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import java.io.File
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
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
class AudioResolverTest {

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
    fun cacheHitDoesNotCallYoutube() = runTest {
        val file = File(dir, "v1.m4a").apply { writeText("already cached") }
        db.audioCacheDao().upsert(entry("v1", file))
        val youtube = FakeYoutube()

        val resolved = AudioResolver(cache, youtube, okHttpClient()).resolve("v1")

        assertEquals(file, resolved)
        assertEquals(0, youtube.resolveCalls)
    }

    @Test
    fun corruptCacheFileIsRejectedAndRefetched() = runTest {
        val stale = File(dir, "v1.m4a").apply { writeText("truncated") }
        db.audioCacheDao().upsert(entry("v1", stale, sha256 = "stale-hash"))
        val youtube = FakeYoutube()

        val resolved = AudioResolver(cache, youtube, okHttpClient(body = "fresh audio".toByteArray()))
            .resolve("v1")

        assertEquals(1, youtube.resolveCalls)
        assertEquals("fresh audio", resolved.readText())
        assertEquals(sha256Hex(resolved), db.audioCacheDao().get("v1")!!.sha256)
    }

    @Test
    fun concurrentResolvesShareOneDownload() = runTest {
        val youtube = FakeYoutube(delayMs = 50)
        val resolver = AudioResolver(cache, youtube, okHttpClient())

        val first = async { resolver.resolve("v1") }
        val second = async { resolver.resolve("v1") }

        assertEquals(first.await(), second.await())
        assertEquals(1, youtube.resolveCalls)
    }

    @Test
    fun failedDownloadLeavesNoPartAndNoRow() = runTest {
        val resolver = AudioResolver(cache, FakeYoutube(), okHttpClient(code = 500))

        val error = runCatching { resolver.resolve("v1") }.exceptionOrNull()

        assertTrue(error is IOException)
        assertNull(db.audioCacheDao().get("v1"))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    private fun okHttpClient(
        body: ByteArray = "audio bytes".toByteArray(),
        code: Int = 200,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code == 200) "OK" else "Error")
                .body(body.toResponseBody("audio/mp4".toMediaType()))
                .build()
        }
        .build()

    private fun entry(
        videoId: String,
        file: File,
        sha256: String = sha256Hex(file),
    ) = AudioCacheEntity(
        videoId = videoId,
        filePath = file.absolutePath,
        bytes = file.length(),
        sha256 = sha256,
        durationMs = 1_000,
        pinned = false,
        lastPlayedAt = 0,
        playCount = 0,
        fetchedAt = 0,
    )

    private class FakeYoutube(private val delayMs: Long = 0) : YoutubeFacade {
        var resolveCalls = 0
            private set

        override suspend fun resolveAudio(videoId: String): AudioStream {
            resolveCalls++
            if (delayMs > 0) delay(delayMs)
            return AudioStream(
                url = "https://example.test/$videoId.m4a",
                mimeType = "audio/mp4",
                durationMs = 1_000,
            )
        }

        override suspend fun search(query: String, kind: SearchKind): List<YoutubeItem> =
            error("not used")

        override suspend fun related(videoId: String, limit: Int): List<YoutubeItem> =
            error("not used")

        override suspend fun playlist(playlistId: String): List<YoutubeItem> =
            error("not used")

        override suspend fun channel(channelId: String, limit: Int): List<YoutubeItem> =
            error("not used")

        override suspend fun description(videoId: String): String? =
            error("not used")
    }
}
