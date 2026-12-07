package com.shaderemote.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.shaderemote.app.MainActivity
import com.shaderemote.app.R

class MediaBridgeService : Service() {

    private lateinit var mediaSession: MediaSessionCompat

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "ShadeRemoteMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    dispatchCommandToUi(CMD_PLAY_PAUSE)
                }

                override fun onPause() {
                    dispatchCommandToUi(CMD_PLAY_PAUSE)
                }

                override fun onSkipToNext() {
                    dispatchCommandToUi(CMD_NEXT)
                }

                override fun onSkipToPrevious() {
                    dispatchCommandToUi(CMD_PREV)
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_METADATA -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "ShadeTube PC" }
                val artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty().ifBlank { "Conectado por Wi-Fi" }
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
                updatePlaybackState(title, artist, isPlaying)
                startForeground(NOTIFICATION_ID, buildNotification(title, artist, isPlaying))
            }
            else -> {
                updatePlaybackState("ShadeTube PC", "Control remoto activo", true)
                startForeground(NOTIFICATION_ID, buildNotification("ShadeTube PC", "Control remoto activo", true))
            }
        }
        return START_STICKY
    }

    private fun updatePlaybackState(title: String, artist: String, isPlaying: Boolean) {
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .build()
        )
        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build()
        )
    }

    private fun buildNotification(title: String, artist: String, isPlaying: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = androidx.media.session.MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
        )
        val playPauseIntent = androidx.media.session.MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            PlaybackStateCompat.ACTION_PLAY_PAUSE
        )
        val nextIntent = androidx.media.session.MediaButtonReceiver.buildMediaButtonPendingIntent(
            this,
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Anterior", prevIntent)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pausar" else "Reproducir",
                playPauseIntent
            )
            .addAction(android.R.drawable.ic_media_next, "Siguiente", nextIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun dispatchCommandToUi(command: String) {
        sendBroadcast(
            Intent(BROADCAST_REMOTE_CMD).apply {
                setPackage(packageName)
                putExtra(EXTRA_CMD, command)
            }
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Control Remoto ShadeTube",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controles multimedia en pantalla de bloqueo para ShadeTube PC"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "shade_remote_media_channel"
        const val NOTIFICATION_ID = 4091
        const val ACTION_UPDATE_METADATA = "com.shaderemote.app.UPDATE_METADATA"
        const val ACTION_STOP = "com.shaderemote.app.STOP_SERVICE"
        const val BROADCAST_REMOTE_CMD = "com.shaderemote.app.REMOTE_CMD"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_CMD = "extra_cmd"

        const val CMD_PLAY_PAUSE = "PLAY_PAUSE"
        const val CMD_NEXT = "NEXT"
        const val CMD_PREV = "PREV"
    }
}
