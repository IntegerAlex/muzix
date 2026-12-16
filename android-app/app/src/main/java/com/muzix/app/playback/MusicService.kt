package com.muzix.app.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.muzix.app.MainActivity

/**
 * Foreground media playback: the single owner of the [ExoPlayer] and the [MediaSession].
 *
 * Everything outside this class talks to playback through a `MediaController` (see
 * [PlayerRepository]) or through the session notification, so the UI never touches the player.
 *
 * Audio becoming noisy (headphones unplugged, Bluetooth disconnected) pauses playback. Media
 * buttons are handled by the session while it runs; the manifest-declared
 * `androidx.media3.session.MediaButtonReceiver` wakes the service when it is not running.
 *
 * The service itself is declared in the app manifest with
 * `android:foregroundServiceType="mediaPlayback"` and the
 * `androidx.media3.session.MediaSessionService` intent filter; that wiring lives outside this
 * file.
 */
class MusicService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var noisyReceiverRegistered = false

    private val becomingNoisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                mediaSession?.player?.pause()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .build()
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppPendingIntent())
            .build()
        // Draws the media notification (play/pause/next/previous) for the session.
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this))

        ContextCompat.registerReceiver(
            this,
            becomingNoisy,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyReceiverRegistered = true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        if (noisyReceiverRegistered) {
            unregisterReceiver(becomingNoisy)
            noisyReceiverRegistered = false
        }
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun openAppPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
