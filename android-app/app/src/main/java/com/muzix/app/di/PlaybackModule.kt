package com.muzix.app.di

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.SessionToken
import com.muzix.app.data.db.AudioCacheDao
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.extractor.NewPipeYoutubeFacade
import com.muzix.app.playback.AudioCache
import com.muzix.app.playback.AudioResolver
import com.muzix.app.playback.MusicService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import okhttp3.OkHttpClient

/** Playback singletons: the session the UI connects to and the cache-first audio pipeline. */
@Module
@InstallIn(SingletonComponent::class)
object PlaybackModule {

    @Provides
    @Singleton
    fun provideSessionToken(@ApplicationContext context: Context): SessionToken =
        SessionToken(context, ComponentName(context, MusicService::class.java))

    /**
     * The extractor binding lives here because playback is its first consumer; move it to a
     * dedicated extractor module if one is added.
     */
    @Provides
    @Singleton
    fun provideYoutubeFacade(): YoutubeFacade = NewPipeYoutubeFacade()

    @Provides
    @Singleton
    fun provideAudioCache(
        @ApplicationContext context: Context,
        audioCacheDao: AudioCacheDao,
    ): AudioCache = AudioCache(audioCacheDao, File(context.filesDir, "audio"))

    @Provides
    @Singleton
    fun provideAudioResolver(
        audioCache: AudioCache,
        youtubeFacade: YoutubeFacade,
        okHttpClient: OkHttpClient,
    ): AudioResolver = AudioResolver(audioCache, youtubeFacade, okHttpClient)
}
