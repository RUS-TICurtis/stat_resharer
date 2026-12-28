package com.stat_resharer.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.stat_resharer.MainActivity
import com.stat_resharer.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlaybackUiState(
    val activeItemId: String? = null,
    val title: String = "",
    val isPlaying: Boolean = false
)

/**
 * Lightweight foreground service for background MP3 playback with notification controls.
 */
class Mp3PlaybackService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var currentId: String? = null
    private var currentTitle: String = ""
    private var isPrepared: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val id = intent.getStringExtra(EXTRA_ITEM_ID)
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "MP3 Audio"
                val uriStr = intent.getStringExtra(EXTRA_URI)
                if (id == null || uriStr == null) {
                    startForegroundWithNotification(title, isPlaying = false)
                    stopAndRelease()
                    return START_NOT_STICKY
                }
                val uri = Uri.parse(uriStr)
                if (currentId == id && mediaPlayer != null) {
                    togglePauseResume()
                } else {
                    startForegroundWithNotification(title, isPlaying = false)
                    startNewTrack(id, title, uri)
                }
            }

            ACTION_TOGGLE -> togglePauseResume()
            ACTION_STOP -> stopAndRelease()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startNewTrack(id: String, title: String, uri: Uri) {
        releasePlayerOnly()
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnCompletionListener {
                stopAndRelease()
            }
            setOnErrorListener { _, _, _ ->
                stopAndRelease()
                true
            }
        }

        runCatching {
            mp.setDataSource(this, uri)
            mp.setOnPreparedListener { prepared ->
                if (mediaPlayer !== prepared) return@setOnPreparedListener
                isPrepared = true
                prepared.start()
                _playbackState.value = PlaybackUiState(activeItemId = id, title = title, isPlaying = true)
                updateNotification(title, isPlaying = true)
            }
            mediaPlayer = mp
            currentId = id
            currentTitle = title
            _playbackState.value = PlaybackUiState(activeItemId = id, title = title, isPlaying = false)
            mp.prepareAsync()
        }.onFailure {
            runCatching { mp.release() }
            stopAndRelease()
        }
    }

    private fun togglePauseResume() {
        val mp = mediaPlayer ?: run {
            stopAndRelease()
            return
        }
        if (!isPrepared) return
        if (mp.isPlaying) {
            mp.pause()
            _playbackState.value = PlaybackUiState(activeItemId = currentId, title = currentTitle, isPlaying = false)
            updateNotification(currentTitle, isPlaying = false)
        } else {
            mp.start()
            _playbackState.value = PlaybackUiState(activeItemId = currentId, title = currentTitle, isPlaying = true)
            updateNotification(currentTitle, isPlaying = true)
        }
    }

    private fun stopAndRelease() {
        releasePlayerOnly()
        currentId = null
        currentTitle = ""
        _playbackState.value = PlaybackUiState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePlayerOnly() {
        isPrepared = false
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
    }

    override fun onDestroy() {
        releasePlayerOnly()
        _playbackState.value = PlaybackUiState()
        super.onDestroy()
    }

    private fun startForegroundWithNotification(title: String, isPlaying: Boolean) {
        val notification = buildNotification(title, isPlaying)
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

    private fun updateNotification(title: String, isPlaying: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(title, isPlaying))
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, Mp3PlaybackService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, Mp3PlaybackService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(if (isPlaying) "Playing MP3" else "Paused")
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                toggleIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopIntent
            )
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "MP3 Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Controls for playing converted MP3 audio"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "mp3_playback_channel"
        private const val NOTIFICATION_ID = 4041
        private const val ACTION_PLAY = "com.stat_resharer.action.MP3_PLAY"
        private const val ACTION_TOGGLE = "com.stat_resharer.action.MP3_TOGGLE"
        private const val ACTION_STOP = "com.stat_resharer.action.MP3_STOP"
        private const val EXTRA_ITEM_ID = "extra_item_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_URI = "extra_uri"

        private val _playbackState = MutableStateFlow(PlaybackUiState())
        val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

        fun toggleOrPlay(context: Context, item: ConvertedMp3Item) {
            val intent = Intent(context, Mp3PlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_ITEM_ID, item.id)
                putExtra(EXTRA_TITLE, item.displayName)
                putExtra(EXTRA_URI, item.uri.toString())
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            if (_playbackState.value.activeItemId == null) return
            val intent = Intent(context, Mp3PlaybackService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
