package com.muzix.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.MuzixDatabase
import com.muzix.app.data.db.PlaylistDao
import com.muzix.app.data.db.SearchHistoryDao
import com.muzix.app.data.db.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.muzixDataStore: DataStore<Preferences> by preferencesDataStore(name = "muzix_prefs")

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MuzixDatabase =
        Room.databaseBuilder(context, MuzixDatabase::class.java, "muzix.db").build()

    @Provides
    fun provideTrackDao(db: MuzixDatabase): TrackDao = db.trackDao()

    @Provides
    fun provideAudioCacheDao(db: MuzixDatabase): AudioCacheDao = db.audioCacheDao()

    @Provides
    fun provideListeningEventDao(db: MuzixDatabase): ListeningEventDao = db.listeningEventDao()

    @Provides
    fun providePlaylistDao(db: MuzixDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideLikeDao(db: MuzixDatabase): LikeDao = db.likeDao()

    @Provides
    fun provideSearchHistoryDao(db: MuzixDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.muzixDataStore
}
