package app.lumen.epubreader.playback

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import app.lumen.epubreader.LumenApplication
import app.lumen.epubreader.MainActivity
import app.lumen.epubreader.R
import java.io.File

/**
 * Media-session foreground service displaying EPUB read-aloud controls in Android / One UI's
 * native frosted translucent media card with real book cover art, chapter progress,
 * lock-screen & Bluetooth transport actions, and swipe-to-dismiss behavior when paused.
 */
class PlaybackService : Service() {

    private var mediaSession: MediaSessionCompat? = null
    private var inForeground: Boolean = false
    private var lastIsPlaying: Boolean = false
    private var cachedCoverPath: String? = null
    private var cachedCoverBitmap: Bitmap? = null
    private var fallbackCoverBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        val session = MediaSessionCompat(this, "LectorPerennePlayback").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    dispatchControlBroadcast(BROADCAST_PLAY)
                }

                override fun onPause() {
                    dispatchControlBroadcast(BROADCAST_PAUSE)
                }

                override fun onSkipToPrevious() {
                    dispatchControlBroadcast(BROADCAST_PREV)
                }

                override fun onSkipToNext() {
                    dispatchControlBroadcast(BROADCAST_NEXT)
                }

                override fun onStop() {
                    dispatchControlBroadcast(BROADCAST_STOP)
                }
            })
            setSessionActivity(openAppIntent())
        }
        mediaSession = session
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndDismiss()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Lector Perenne"
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)?.takeIf { it.isNotBlank() } ?: "Lectura en voz alta"
                val coverPath = intent.getStringExtra(EXTRA_COVER_PATH)?.takeIf { it.isNotBlank() }
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val cueIndex = intent.getIntExtra(EXTRA_CUE_INDEX, 0).coerceAtLeast(0)
                val totalCues = intent.getIntExtra(EXTRA_TOTAL_CUES, 1).coerceAtLeast(1)
                val speed = intent.getFloatExtra(EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.5f)

                lastIsPlaying = isPlaying
                val coverBitmap = resolveCoverBitmap(coverPath)
                updateMediaSession(
                    title = title,
                    subtitle = subtitle,
                    coverBitmap = coverBitmap,
                    isPlaying = isPlaying,
                    cueIndex = cueIndex,
                    totalCues = totalCues,
                    speed = speed,
                )
                val notification = buildNotification(
                    title = title,
                    subtitle = subtitle,
                    coverBitmap = coverBitmap,
                    isPlaying = isPlaying,
                )

                if (isPlaying) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    inForeground = true
                } else {
                    // When paused, detach foreground ongoing lock so the user can swipe to dismiss
                    // the notification at any time (which cleanly triggers BROADCAST_STOP).
                    if (inForeground) {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                        inForeground = false
                    }
                    postNotificationSafely(notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!lastIsPlaying) {
            stopAndDismiss()
        }
    }

    override fun onDestroy() {
        mediaSession?.let { s ->
            runCatching {
                s.isActive = false
                s.release()
            }
        }
        mediaSession = null
        cachedCoverBitmap = null
        cachedCoverPath = null
        fallbackCoverBitmap = null
        inForeground = false
        super.onDestroy()
    }

    private fun stopAndDismiss() {
        lastIsPlaying = false
        mediaSession?.let { s ->
            runCatching {
                s.setPlaybackState(
                    PlaybackStateCompat.Builder()
                        .setState(PlaybackStateCompat.STATE_STOPPED, 0L, 0f)
                        .build()
                )
                s.isActive = false
            }
        }
        if (inForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        runCatching { NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID) }
        stopSelf()
    }

    private fun postNotificationSafely(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun updateMediaSession(
        title: String,
        subtitle: String,
        coverBitmap: Bitmap,
        isPlaying: Boolean,
        cueIndex: Int,
        totalCues: Int,
        speed: Float,
    ) {
        val session = mediaSession ?: return
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_STOP

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(
                if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                cueIndex.toLong() * 1000L,
                if (isPlaying) speed else 0f,
            )
            .build()

        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, subtitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Lector Perenne")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, totalCues.toLong() * 1000L)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, coverBitmap)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, coverBitmap)
            .build()

        session.setPlaybackState(playbackState)
        session.setMetadata(metadata)
        session.isActive = true
    }

    private fun buildNotification(
        title: String,
        subtitle: String,
        coverBitmap: Bitmap,
        isPlaying: Boolean,
    ): Notification {
        val style = MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            style.setMediaSession(token)
        }

        return NotificationCompat.Builder(this, LumenApplication.PLAYBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_book)
            .setLargeIcon(coverBitmap)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSubText("Lector Perenne")
            // Deep ocean tone with colorized=false lets Android 13-16 / One UI apply its
            // sleek frosted cover-art glass treatment instead of a harsh solid-blue box.
            .setColor(0xFF071A2B.toInt())
            .setColorized(false)
            .setOngoing(isPlaying)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())
            .setDeleteIntent(broadcastActionIntent(BROADCAST_STOP, 14))
            .addAction(
                R.drawable.ic_notif_prev,
                "Anterior",
                broadcastActionIntent(BROADCAST_PREV, 10),
            )
            .addAction(
                if (isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play,
                if (isPlaying) "Pausar" else "Reproducir",
                broadcastActionIntent(BROADCAST_TOGGLE, 11),
            )
            .addAction(
                R.drawable.ic_notif_next,
                "Siguiente",
                broadcastActionIntent(BROADCAST_NEXT, 12),
            )
            .addAction(
                R.drawable.ic_notif_close,
                "Cerrar",
                broadcastActionIntent(BROADCAST_STOP, 13),
            )
            .setStyle(style)
            .build()
    }

    private fun resolveCoverBitmap(coverPath: String?): Bitmap {
        if (!coverPath.isNullOrBlank()) {
            if (coverPath == cachedCoverPath && cachedCoverBitmap != null) {
                return cachedCoverBitmap!!
            }
            val decoded = decodeSquareCoverBitmap(coverPath, 256)
            if (decoded != null) {
                cachedCoverPath = coverPath
                cachedCoverBitmap = decoded
                return decoded
            }
        }
        return fallbackCoverBitmap ?: createOceanFallbackArt(256).also {
            fallbackCoverBitmap = it
        }
    }

    private fun decodeSquareCoverBitmap(path: String, sizePx: Int): Bitmap? = runCatching {
        val file = File(path)
        if (!file.exists() || !file.isFile) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) {
            sample *= 2
        }
        val raw = BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return@runCatching null

        val minSide = minOf(raw.width, raw.height)
        val srcLeft = (raw.width - minSide) / 2
        val srcTop = (raw.height - minSide) / 2
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            raw,
            Rect(srcLeft, srcTop, srcLeft + minSide, srcTop + minSide),
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            paint,
        )
        if (raw !== out) raw.recycle()
        out
    }.getOrNull()

    private fun createOceanFallbackArt(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                sizePx.toFloat(),
                sizePx.toFloat(),
                intArrayOf(0xFF061624.toInt(), 0xFF0B4674.toInt(), 0xFF08263F.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)
        ContextCompat.getDrawable(this, R.drawable.ic_notif_book)?.mutate()?.let { drawable ->
            val inset = (sizePx * 0.28f).toInt()
            drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
            drawable.alpha = 230
            drawable.draw(canvas)
        }
        return bmp
    }

    private fun dispatchControlBroadcast(action: String) {
        sendBroadcast(Intent(action).setPackage(packageName))
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun broadcastActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(packageName)
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val NOTIFICATION_ID = 4074
        const val ACTION_UPDATE = "app.lumen.epubreader.ACTION_UPDATE_PLAYBACK"
        const val ACTION_STOP = "app.lumen.epubreader.ACTION_STOP_PLAYBACK"
        const val BROADCAST_PREV = "app.lumen.epubreader.PLAYBACK_PREV"
        const val BROADCAST_PLAY = "app.lumen.epubreader.PLAYBACK_PLAY"
        const val BROADCAST_PAUSE = "app.lumen.epubreader.PLAYBACK_PAUSE"
        const val BROADCAST_TOGGLE = "app.lumen.epubreader.PLAYBACK_TOGGLE"
        const val BROADCAST_NEXT = "app.lumen.epubreader.PLAYBACK_NEXT"
        const val BROADCAST_STOP = "app.lumen.epubreader.PLAYBACK_STOP"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_COVER_PATH = "cover_path"
        private const val EXTRA_IS_PLAYING = "is_playing"
        private const val EXTRA_CUE_INDEX = "cue_index"
        private const val EXTRA_TOTAL_CUES = "total_cues"
        private const val EXTRA_SPEED = "speed"

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            coverPath: String?,
            isPlaying: Boolean,
            cueIndex: Int,
            totalCues: Int,
            speed: Float = 1.0f,
        ) {
            val intent = Intent(context, PlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_COVER_PATH, coverPath)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_CUE_INDEX, cueIndex)
                putExtra(EXTRA_TOTAL_CUES, totalCues)
                putExtra(EXTRA_SPEED, speed)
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
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            }
            runCatching {
                context.stopService(Intent(context, PlaybackService::class.java))
            }
        }
    }
}
