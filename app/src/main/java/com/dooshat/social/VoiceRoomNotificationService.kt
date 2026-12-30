package com.dooshat.social

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class VoiceRoomNotificationService : Service() {
    companion object {
        const val ACTION_MIC = "com.dooshat.social.voice.MIC"
        const val ACTION_SPEAKER = "com.dooshat.social.voice.SPEAKER"
        const val ACTION_LEAVE = "com.dooshat.social.voice.LEAVE"
        private const val ACTION_UPDATE = "com.dooshat.social.voice.UPDATE"
        private const val ACTION_STOP = "com.dooshat.social.voice.STOP"
        private const val CHANNEL_ID = "dooshat_voice_call"
        private const val NOTIFICATION_ID = 7318
        @Volatile private var actionHandler: ((String) -> Unit)? = null
        fun setActionHandler(handler: ((String) -> Unit)?) { actionHandler = handler }
        fun show(context: Context, roomName: String, count: Int, muted: Boolean, speakerOn: Boolean) {
            val intent = Intent(context, VoiceRoomNotificationService::class.java).apply {
                action = ACTION_UPDATE
                putExtra("roomName", roomName)
                putExtra("count", count)
                putExtra("muted", muted)
                putExtra("speakerOn", speakerOn)
            }
            ContextCompat.startForegroundService(context, intent)
        }
        fun update(context: Context, roomName: String, count: Int, muted: Boolean, speakerOn: Boolean) =
            show(context, roomName, count, muted, speakerOn)
        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceRoomNotificationService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "مكالمات DOOSHAT", NotificationManager.IMPORTANCE_LOW).apply {
                description = "إشعار مستمر أثناء التواجد في غرفة صوتية"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_MIC, ACTION_SPEAKER, ACTION_LEAVE -> {
                actionHandler?.invoke(intent.action!!)
                return START_NOT_STICKY
            }
        }
        val roomName = intent?.getStringExtra("roomName") ?: "غرفة صوتية"
        val count = intent?.getIntExtra("count", 1) ?: 1
        val muted = intent?.getBooleanExtra("muted", false) ?: false
        val speakerOn = intent?.getBooleanExtra("speakerOn", true) ?: true
        val notification = buildNotification(roomName, count, muted, speakerOn)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, VoiceRoomNotificationService::class.java).setAction(action)
        return PendingIntent.getService(this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun buildNotification(roomName: String, count: Int, muted: Boolean, speakerOn: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(this, 7319,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle("مكالمة DOOSHAT • $roomName")
            .setContentText("المكالمة مستمرة · $count مشارك · الميكروفون ${if (muted) "مكتوم" else "مفتوح"}")
            .setSubText(if (speakerOn) "الصوت على السماعة" else "الصوت على الهاتف")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (muted) "فتح المايك" else "كتم المايك", actionIntent(ACTION_MIC, 7320))
            .addAction(0, if (speakerOn) "الهاتف" else "السماعة", actionIntent(ACTION_SPEAKER, 7321))
            .addAction(0, "إنهاء المكالمة", actionIntent(ACTION_LEAVE, 7322))
            .build()
    }
}
