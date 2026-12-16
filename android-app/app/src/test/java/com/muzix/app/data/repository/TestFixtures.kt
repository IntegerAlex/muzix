package com.muzix.app.data.repository

import androidx.room.Room
import com.muzix.app.data.db.AudioCacheEntity
import com.muzix.app.data.db.ListeningEventEntity
import com.muzix.app.data.db.MuzixDatabase
import com.muzix.app.data.db.TrackEntity
import com.muzix.app.data.youtube.YoutubeItem
import org.robolectric.RuntimeEnvironment

internal fun inMemoryDatabase(): MuzixDatabase = Room.inMemoryDatabaseBuilder(
    RuntimeEnvironment.getApplication(),
    MuzixDatabase::class.java,
).allowMainThreadQueries().build()

internal fun youtubeItem(
    id: String,
    title: String = "Title $id",
    channel: String = "Channel $id",
    channelId: String = "ch-$id",
    durationMs: Long = 180_000,
) = YoutubeItem(
    videoId = id,
    title = title,
    channel = channel,
    channelId = channelId,
    durationMs = durationMs,
    thumbnailUrl = "https://example.test/$id.jpg",
)

internal fun trackEntity(
    id: String,
    lastSeenAt: Long = 0L,
    channelId: String = "ch-$id",
    title: String = "Title $id",
) = TrackEntity(
    videoId = id,
    title = title,
    channel = "Channel $id",
    channelId = channelId,
    durationMs = 180_000L,
    thumbnailUrl = "",
    firstSeenAt = 0L,
    lastSeenAt = lastSeenAt,
)

internal fun listeningEvent(
    id: String,
    startedAt: Long,
    playedMs: Long = 100L,
    durationMs: Long = 100L,
    terminal: String = TERMINAL_COMPLETE,
) = ListeningEventEntity(
    videoId = id,
    startedAt = startedAt,
    playedMs = playedMs,
    durationMs = durationMs,
    terminal = terminal,
    source = "test",
)

internal fun cacheEntry(id: String, bytes: Long) = AudioCacheEntity(
    videoId = id,
    filePath = "/tmp/$id.m4a",
    bytes = bytes,
    sha256 = "hash-$id",
    durationMs = 1_000L,
    pinned = false,
    lastPlayedAt = 0L,
    playCount = 0,
    fetchedAt = 0L,
)
