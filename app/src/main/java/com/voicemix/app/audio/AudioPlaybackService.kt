package com.voicemix.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.voicemix.app.MainActivity

class AudioPlaybackService : Service() {
    private lateinit var engine: VoiceMixAudioEngine

    override fun onCreate() {
        super.onCreate()
        engine = VoiceMixAudioEngine(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_PLAYERS -> engine.stopAll()
            ACTION_PAUSE_ALL -> engine.pauseAll()
            ACTION_RESUME_ALL -> engine.resumeAll()
            ACTION_STOP_ALL -> {
                engine.stopAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PLAY_URI -> {
                val uri = intent.getParcelableExtra<Uri>(EXTRA_URI)
                if (uri != null) engine.play(uri)
            }
            ACTION_SET_GAIN -> engine.setMasterGain(intent.getFloatExtra(EXTRA_GAIN, 0.7f))
            ACTION_SET_DEVICE -> engine.setPreferredOutput(intent.getIntExtra(EXTRA_DEVICE_ID, -1).takeIf { it >= 0 })
            ACTION_SET_OVERLAY -> engine.setOverlayMode(intent.getBooleanExtra(EXTRA_OVERLAY, true))
            else -> Unit
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "VOICEMIX audio", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Controles de reproducción de VOICEMIX"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, AudioPlaybackService::class.java).setAction(ACTION_STOP_ALL)
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val openIntent = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("VOICEMIX está activo")
            .setContentText("Salida de audio local preparada")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Detener todo", stopPending)
            .build()
    }

    override fun onDestroy() {
        if (::engine.isInitialized) engine.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP_PLAYERS = "com.voicemix.app.audio.STOP_PLAYERS"
        const val ACTION_PAUSE_ALL = "com.voicemix.app.audio.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.voicemix.app.audio.RESUME_ALL"
        const val ACTION_STOP_ALL = "com.voicemix.app.audio.STOP_ALL"
        const val ACTION_PLAY_URI = "com.voicemix.app.audio.PLAY_URI"
        const val ACTION_SET_GAIN = "com.voicemix.app.audio.SET_GAIN"
        const val ACTION_SET_DEVICE = "com.voicemix.app.audio.SET_DEVICE"
        const val ACTION_SET_OVERLAY = "com.voicemix.app.audio.SET_OVERLAY"
        const val EXTRA_URI = "uri"
        const val EXTRA_GAIN = "gain"
        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_OVERLAY = "overlay"
        private const val CHANNEL_ID = "voicemix_playback"
        private const val NOTIFICATION_ID = 4102
    }
}