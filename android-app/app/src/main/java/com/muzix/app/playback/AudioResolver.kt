package com.muzix.app.playback

import com.muzix.app.data.youtube.AudioStream
import com.muzix.app.data.youtube.YoutubeFacade
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Turns a video id into a playable file, cache first.
 *
 * On a miss it extracts the audio stream, downloads it to a `.part` file and hands it to
 * [AudioCache]. Concurrent requests for the same id await one shared download, so a queue that
 * repeats a track never fetches it twice.
 */
class AudioResolver(
    private val cache: AudioCache,
    private val youtube: YoutubeFacade,
    private val okHttpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Audio transfers are big and googlevideo can stall: the 10s OkHttp defaults are too tight.
    private val downloadClient = okHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, Deferred<File>>()
    // One audio download at a time: the current track keeps the slot, prefetch waits.
    private val downloadPermit = Semaphore(1)

    /** Drops every download except [keep], so a new track does not queue behind stale prefetches. */
    suspend fun cancelAllExcept(keep: String?) {
        mutex.withLock {
            val iterator = inFlight.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key != keep) {
                    entry.value.cancel()
                    iterator.remove()
                }
            }
        }
    }

    suspend fun resolve(videoId: String): File {
        cache.get(videoId)?.let { return it }

        val download = mutex.withLock {
            inFlight[videoId] ?: scope.async(start = CoroutineStart.LAZY) { download(videoId) }
                .also { deferred ->
                    inFlight[videoId] = deferred
                    deferred.invokeOnCompletion {
                        scope.launch {
                            mutex.withLock {
                                if (inFlight[videoId] === deferred) inFlight.remove(videoId)
                            }
                        }
                    }
                }
        }
        return download.await()
    }

    private suspend fun download(videoId: String): File = withContext(Dispatchers.IO) {
        val stream = youtube.resolveAudio(videoId)
        cache.directory.mkdirs()
        // The extension rides along in the .part name so AudioCache can name the final file.
        val part = File(cache.directory, "$videoId.${extensionOf(stream.mimeType)}.part")
        try {
            downloadPermit.withPermit {
                try {
                    downloadTo(stream, part)
                } catch (first: IOException) {
                    // One retry, resuming from whatever made it to disk.
                    downloadTo(stream, part)
                }
            }
            if (part.length() == 0L) throw IOException("empty download for $videoId")
            cache.put(videoId, part, stream.durationMs)
        } catch (error: Throwable) {
            part.delete()
            throw error
        }
    }

    private fun downloadTo(stream: AudioStream, part: File) {
        val offset = if (part.exists()) part.length() else 0L
        // googlevideo rejects requests without a browser User-Agent (HTTP 403).
        val request = Request.Builder()
            .url(stream.url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://www.youtube.com/")
            .apply { if (offset > 0) header("Range", "bytes=$offset-") }
            .build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${stream.url}")
            // Only append when the server honored the range; a 200 means it sent the whole file.
            val append = offset > 0 && response.code == 206
            response.body.byteStream().use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = if (append) offset else 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        // A stream that never ends (or is misreported) must not fill the disk.
                        if (total > MAX_DOWNLOAD_BYTES) {
                            throw IOException("Download exceeded $MAX_DOWNLOAD_BYTES bytes for ${stream.url}")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
    }
}

private const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:120.0) Gecko/20100101 Firefox/120.0"

/** Hard ceiling for one cached track: 250 MB is far above any real song. */
private const val MAX_DOWNLOAD_BYTES = 250L * 1024 * 1024

/** File extension for the container a mime type names, defaulting to a sniffable `bin`. */internal fun extensionOf(mimeType: String): String {
    val mime = mimeType.lowercase()
    return when {
        "mp4" in mime || "m4a" in mime || "aac" in mime -> "m4a"
        "webm" in mime -> "webm"
        "opus" in mime -> "opus"
        "ogg" in mime -> "ogg"
        "mpeg" in mime || "mp3" in mime -> "mp3"
        else -> "bin"
    }
}
