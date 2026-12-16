package com.muzix.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM tracks")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM tracks WHERE videoId = :videoId")
    suspend fun get(videoId: String): TrackEntity?

    @Query("SELECT * FROM tracks")
    suspend fun getAll(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE videoId IN (:videoIds)")
    suspend fun getByIds(videoIds: List<String>): List<TrackEntity>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%' OR channel LIKE '%' || :query || '%'
        ORDER BY lastSeenAt DESC
        LIMIT :limit
        """,
    )
    fun search(query: String, limit: Int = 50): Flow<List<TrackEntity>>

    @Upsert
    suspend fun upsert(track: TrackEntity)

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE videoId = :videoId")
    suspend fun delete(videoId: String)
}

@Dao
interface AudioCacheDao {
    @Query("SELECT * FROM audio_cache WHERE videoId = :videoId")
    suspend fun get(videoId: String): AudioCacheEntity?

    @Query("SELECT * FROM audio_cache ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<AudioCacheEntity>>

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM audio_cache")
    fun observeTotalBytes(): Flow<Long>

    @Query("SELECT * FROM audio_cache WHERE pinned = 0 ORDER BY lastPlayedAt ASC")
    suspend fun unpinnedLeastRecentlyPlayed(): List<AudioCacheEntity>

    @Upsert
    suspend fun upsert(entry: AudioCacheEntity)

    @Query("UPDATE audio_cache SET pinned = :pinned WHERE videoId = :videoId")
    suspend fun setPinned(videoId: String, pinned: Boolean)

    @Query(
        "UPDATE audio_cache SET lastPlayedAt = :playedAt, playCount = playCount + 1 " +
            "WHERE videoId = :videoId",
    )
    suspend fun markPlayed(videoId: String, playedAt: Long)

    @Query("DELETE FROM audio_cache WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("DELETE FROM audio_cache")
    suspend fun clear()

    @Query("DELETE FROM audio_cache WHERE pinned = 0")
    suspend fun deleteUnpinned()
}

@Dao
interface ListeningEventDao {
    @Insert
    suspend fun insert(event: ListeningEventEntity): Long

    @Insert
    suspend fun insertAll(events: List<ListeningEventEntity>)

    @Query("SELECT * FROM listening_events ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<ListeningEventEntity>>

    /** Every event, oldest first: the order listening sessions are rebuilt in. */
    @Query("SELECT * FROM listening_events ORDER BY startedAt ASC")
    suspend fun getAll(): List<ListeningEventEntity>

    @Query("SELECT * FROM listening_events ORDER BY startedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ListeningEventEntity>

    @Query("SELECT * FROM listening_events ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<ListeningEventEntity>>

    @Query("SELECT COUNT(*) FROM listening_events")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM listening_events")
    suspend fun clear()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun get(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: Long): Flow<PlaylistEntity?>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, name: String, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrack(track: PlaylistTrackEntity): Long

    @Query("UPDATE playlist_tracks SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: Long, position: Int)

    @Query("DELETE FROM playlist_tracks WHERE id = :id")
    suspend fun deleteTrack(id: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksOf(playlistId: Long)
}

@Dao
interface LikeDao {
    @Query("SELECT * FROM likes ORDER BY likedAt DESC")
    fun observeAll(): Flow<List<LikeEntity>>

    @Query("SELECT * FROM likes ORDER BY likedAt DESC")
    suspend fun getAll(): List<LikeEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM likes WHERE videoId = :videoId)")
    fun observeIsLiked(videoId: String): Flow<Boolean>

    @Query("SELECT COUNT(*) FROM likes")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun like(like: LikeEntity)

    @Query("DELETE FROM likes WHERE videoId = :videoId")
    suspend fun unlike(videoId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 8): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun record(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}
