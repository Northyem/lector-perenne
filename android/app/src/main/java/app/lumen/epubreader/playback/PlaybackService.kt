package app.lumen.epubreader.playback

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import app.lumen.epubreader.LumenApplication
import app.lumen.epubreader.MainActivity

/**
 * Lightweight foreground media service displaying EPUB playback controls
 * (Previous, Play/Pause, Next, Stop) on the notification shade and lock screen.
 */
class PlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Lector Perenne"
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: "Reproduciendo EPUB"
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val notification = buildNotification(title, subtitle, isPlaying)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(title: String, subtitle: String, isPlaying: Boolean) =
        NotificationCompat.Builder(this, LumenApplication.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setColor(0xFF0B4674.toInt())
            .setColorized(true)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_media_previous,
                "Anterior",
                broadcastActionIntent(BROADCAST_PREV, 10)
            )
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pausar" else "Reproducir",
                broadcastActionIntent(BROADCAST_TOGGLE, 11)
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "Siguiente",
                broadcastActionIntent(BROADCAST_NEXT, 12)
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Detener",
                broadcastActionIntent(BROADCAST_STOP, 13)
            )
            .setStyle(MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun broadcastActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(packageName)
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val NOTIFICATION_ID = 4074
        const val ACTION_UPDATE = "app.lumen.epubreader.ACTION_UPDATE_PLAYBACK"
        const val ACTION_STOP = "app.lumen.epubreader.ACTION_STOP_PLAYBACK"
        const val BROADCAST_PREV = "app.lumen.epubreader.PLAYBACK_PREV"
        const val BROADCAST_TOGGLE = "app.lumen.epubreader.PLAYBACK_TOGGLE"
        const val BROADCAST_NEXT = "app.lumen.epubreader.PLAYBACK_NEXT"
        const val BROADCAST_STOP = "app.lumen.epubreader.PLAYBACK_STOP"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_IS_PLAYING = "is_playing"

        fun startOrUpdate(context: Context, title: String, subtitle: String, isPlaying: Boolean) {
            val intent = Intent(context, PlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            runCatching {
                if (isPlaying) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
        }
    }
}
