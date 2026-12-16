package com.muzix.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.muzix.app.playback.AudioCache
import com.muzix.app.playback.AudioResolver
import com.muzix.app.playback.AudioWorkerDependencies
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MuzixApplication : Application() {

    @Inject lateinit var audioCache: AudioCache

    @Inject lateinit var audioResolver: AudioResolver

    override fun onCreate() {
        super.onCreate()
        createPlaybackChannel()
        // Leftovers from killed downloads would otherwise sit in the cache forever.
        audioCache.cleanupPartials()
        // WorkManager builds workers reflectively, so the graph hands them what they need.
        AudioWorkerDependencies.cache = audioCache
        AudioWorkerDependencies.resolver = audioResolver
    }

    private fun createPlaybackChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            PLAYBACK_CHANNEL_ID,
            getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Playback controls and now playing"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "playback"
    }
}
