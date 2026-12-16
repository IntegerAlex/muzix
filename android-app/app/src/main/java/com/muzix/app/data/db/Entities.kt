package com.muzix.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A YouTube video we have seen, keyed by video id. */
@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val channel: String,
    val channelId: String,
    val durationMs: Long,
    val thumbnailUrl: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
)

/** Index of files in the audio cache, one row per verified file. */
@Entity(tableName = "audio_cache")
data class AudioCacheEntity(
    @PrimaryKey val videoId: String,
    val filePath: String,
    val bytes: Long,
    val sha256: String,
    val durationMs: Long,
    val pinned: Boolean,
    val lastPlayedAt: Long,
    val playCount: Int,
    val fetchedAt: Long,
)

/** One row per playback session, with exactly one terminal outcome. */
@Entity(tableName = "listening_events", indices = [Index("videoId"), Index("startedAt")])
data class ListeningEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val videoId: String,
    val startedAt: Long,
    val playedMs: Long,
    val durationMs: Long,
    val terminal: String,
    val source: String,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playlist_tracks",
    indices = [Index("playlistId"), Index("videoId")],
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val videoId: String,
    val position: Int,
    val addedAt: Long,
)

@Entity(tableName = "likes")
data class LikeEntity(
    @PrimaryKey val videoId: String,
    val likedAt: Long,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long,
)
