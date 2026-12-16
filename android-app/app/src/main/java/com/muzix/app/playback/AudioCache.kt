package com.muzix.app.playback

import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.db.AudioCacheEntity
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The on-disk audio cache: files under [directory], indexed by [dao].
 *
 * Every read re-hashes the file before handing it out, so a truncated or corrupted download is
 * never played: it is deleted together with its row and fetched again.
 */
class AudioCache(
    private val dao: AudioCacheDao,
    val directory: File,
) {
    /** The cached file for [videoId], or null when it is missing or fails its hash check. */
    suspend fun get(videoId: String): File? {
        val row = dao.get(videoId) ?: return null
        return withContext(Dispatchers.IO) {
            val file = File(row.filePath)
            if (!file.isFile || sha256Hex(file) != row.sha256) {
                dao.delete(videoId)
                file.delete()
                null
            } else {
                file
            }
        }
    }

    /**
     * Hashes [temp], atomically moves it to `<videoId>.<ext>` and upserts its row.
     *
     * The move happens first and the row is written afterwards, so a reader can never see a row
     * pointing at a half-written file. The single [AudioCacheDao.upsert] call is the row's
     * transaction: either the whole row lands or none of it does. If that write fails the moved
     * file is removed again.
     */
    suspend fun put(videoId: String, temp: File, durationMs: Long): File = withContext(Dispatchers.IO) {
        require(temp.isFile) { "temp file does not exist: $temp" }
        val sha256 = sha256Hex(temp)
        val bytes = temp.length()

        directory.mkdirs()
        val target = File(directory, "$videoId.${containerExtension(temp.name)}")
        moveAtomically(temp, target)

        val previous = dao.get(videoId)
        val now = System.currentTimeMillis()
        try {
            dao.upsert(
                AudioCacheEntity(
                    videoId = videoId,
                    filePath = target.absolutePath,
                    bytes = bytes,
                    sha256 = sha256,
                    durationMs = durationMs,
                    pinned = previous?.pinned ?: false,
                    lastPlayedAt = previous?.lastPlayedAt ?: now,
                    playCount = previous?.playCount ?: 0,
                    fetchedAt = now,
                ),
            )
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
        if (previous != null && previous.filePath != target.absolutePath) {
            File(previous.filePath).delete()
        }
        target
    }

    suspend fun setPinned(videoId: String, pinned: Boolean) = dao.setPinned(videoId, pinned)

    suspend fun markPlayed(videoId: String) = dao.markPlayed(videoId, System.currentTimeMillis())

    fun totalBytes(): Flow<Long> = dao.observeTotalBytes()

    /** Removes `.part` leftovers from downloads interrupted by a crash or a new track. */
    fun cleanupPartials(): Int {
        val parts = directory.listFiles { file -> file.isFile && file.name.endsWith(".part") } ?: return 0
        return parts.count { it.delete() }
    }

    /** Ids of explicitly downloaded tracks, for the downloads worker. */
    suspend fun pinnedIds(): List<String> =
        dao.observeAll().first().filter { it.pinned }.map { it.videoId }

    /**
     * Deletes unpinned rows oldest-[AudioCacheEntity.lastPlayedAt]-first until the cache fits
     * [capBytes]. Rows in [protected] (the current and next tracks) are never evicted, and pinned
     * rows are exempt by definition.
     */
    suspend fun evictIfNeeded(capBytes: Long, protected: Set<String> = emptySet()) {
        var total = dao.observeTotalBytes().first()
        if (total <= capBytes) return
        for (row in dao.unpinnedLeastRecentlyPlayed()) {
            if (total <= capBytes) break
            if (row.videoId in protected) continue
            File(row.filePath).delete()
            dao.delete(row.videoId)
            total -= row.bytes
        }
    }
}

private fun moveAtomically(from: File, to: File) {
    try {
        Files.move(
            from.toPath(),
            to.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } catch (unsupported: AtomicMoveNotSupportedException) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/** SHA-256 of [file] as lowercase hex, streamed so a large file is never fully in memory. */
internal fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

/**
 * The container extension for a file name, ignoring a trailing `.part`.
 * `v1.m4a.part` -> `m4a`, `v1.part` -> `bin`.
 */
internal fun containerExtension(fileName: String): String {
    val extension = fileName.removeSuffix(".part").substringAfterLast('.', "")
    return extension.ifBlank { "bin" }
}
