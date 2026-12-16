package com.muzix.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Local source of truth. Schema export is off: there is one device and one
 * developer, and migrations are handled explicitly when the schema changes.
 */
@Database(
    entities = [
        TrackEntity::class,
        AudioCacheEntity::class,
        ListeningEventEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        LikeEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MuzixDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun audioCacheDao(): AudioCacheDao
    abstract fun listeningEventDao(): ListeningEventDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun likeDao(): LikeDao
    abstract fun searchHistoryDao(): SearchHistoryDao
}
