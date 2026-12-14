package io.github.dangtuyencanh.readingbooks.service.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.dangtuyencanh.readingbooks.MainActivity
import io.github.dangtuyencanh.readingbooks.R
import javax.inject.Inject

/**
 * Non-exported Foreground Service displaying TTS playback controls with FLAG_IMMUTABLE PendingIntents.
 */
@AndroidEntryPoint
class TtsMediaSessionService : Service() {

    @Inject lateinit var ttsManager: TtsManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> ttsManager.togglePlayPause()
            ACTION_PREV -> ttsManager.previousSentence()
            ACTION_NEXT -> ttsManager.nextSentence()
            ACTION_STOP -> {
                ttsManager.stop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val state = ttsManager.state.value
        if (!state.isActive) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification(this, state))
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "readingbooks_tts_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_TOGGLE = "io.github.dangtuyencanh.readingbooks.TTS_TOGGLE"
        const val ACTION_PREV = "io.github.dangtuyencanh.readingbooks.TTS_PREV"
        const val ACTION_NEXT = "io.github.dangtuyencanh.readingbooks.TTS_NEXT"
        const val ACTION_STOP = "io.github.dangtuyencanh.readingbooks.TTS_STOP"

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, TtsMediaSessionService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun updateNotification(context: Context, state: TtsUiState) {
            if (!state.isActive) {
                stopService(context)
                return
            }
            runCatching {
                ensureChannel(context)
                val nm = context.getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildNotification(context, state))
            }
        }

        fun stopService(context: Context) {
            runCatching { context.stopService(Intent(context, TtsMediaSessionService::class.java)) }
        }

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.tts_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                )
                nm.createNotificationChannel(channel)
            }
        }

        private fun buildNotification(context: Context, state: TtsUiState): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val contentPi = PendingIntent.getActivity(
                context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val isPlaying = state.status == TtsPlaybackStatus.PLAYING
            val toggleLabel = context.getString(if (isPlaying) R.string.audio_pause else R.string.audio_play)
            val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle(state.bookTitle.ifBlank { context.getString(R.string.app_name) })
                .setContentText(state.chapterTitle.ifBlank { state.currentSentenceText })
                .setContentIntent(contentPi)
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .addAction(
                    android.R.drawable.ic_media_previous,
                    context.getString(R.string.audio_prev_sentence),
                    actionPi(context, ACTION_PREV, 1)
                )
                .addAction(toggleIcon, toggleLabel, actionPi(context, ACTION_TOGGLE, 2))
                .addAction(
                    android.R.drawable.ic_media_next,
                    context.getString(R.string.audio_next_sentence),
                    actionPi(context, ACTION_NEXT, 3)
                )
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.audio_stop),
                    actionPi(context, ACTION_STOP, 4)
                )
                .build()
        }

        private fun actionPi(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, TtsMediaSessionService::class.java).setAction(action)
            return PendingIntent.getService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
