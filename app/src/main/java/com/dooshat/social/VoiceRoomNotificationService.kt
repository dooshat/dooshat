package com.dooshat.social

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.widget.RemoteViews
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Matrix
import android.os.Build
import android.os.IBinder
import android.view.View
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL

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

        fun show(
            context: Context,
            roomName: String,
            count: Int,
            muted: Boolean,
            speakerOn: Boolean,
            participantNames: List<String> = emptyList(),
            participantPhotos: List<String> = emptyList(),
            participantPhotoData: List<String> = emptyList()
        ) {
            val intent = Intent(context, VoiceRoomNotificationService::class.java).apply {
                action = ACTION_UPDATE
                putExtra("roomName", roomName)
                putExtra("count", count)
                putExtra("muted", muted)
                putExtra("speakerOn", speakerOn)
                putStringArrayListExtra("participantNames", ArrayList(participantNames.take(4)))
                putStringArrayListExtra("participantPhotos", ArrayList(participantPhotos.take(4)))
                putStringArrayListExtra("participantPhotoData", ArrayList(participantPhotoData.take(4)))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun update(
            context: Context,
            roomName: String,
            count: Int,
            muted: Boolean,
            speakerOn: Boolean,
            participantNames: List<String> = emptyList(),
            participantPhotos: List<String> = emptyList(),
            participantPhotoData: List<String> = emptyList()
        ) = show(context, roomName, count, muted, speakerOn, participantNames, participantPhotos, participantPhotoData)

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceRoomNotificationService::class.java))
        }
    }

    private var renderVersion = 0
    private var lastRoomName = "غرفة صوتية"
    private var lastCount = 1
    private var lastMuted = false
    private var lastSpeakerOn = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "مكالمات DOOSHAT", NotificationManager.IMPORTANCE_LOW
            ).apply {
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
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
        val names = intent?.getStringArrayListExtra("participantNames").orEmpty()
        val photos = intent?.getStringArrayListExtra("participantPhotos").orEmpty()
        val photoData = intent?.getStringArrayListExtra("participantPhotoData").orEmpty()
        lastRoomName = roomName
        lastCount = count
        lastMuted = muted
        lastSpeakerOn = speakerOn
        val version = ++renderVersion

        val compact = buildParticipantViews(roomName, count, names)
        val expanded = buildParticipantViews(roomName, count, names)
        val notification = buildNotification(roomName, count, muted, speakerOn, compact, expanded)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        loadAvatars(photos, photoData, compact, expanded, version)
        return START_NOT_STICKY
    }

    private fun buildParticipantViews(roomName: String, count: Int, names: List<String>): RemoteViews {
        val views = RemoteViews(packageName, R.layout.notification_voice_room)
        views.setTextViewText(R.id.voice_notification_title, roomName)
        views.setTextViewText(R.id.voice_notification_count, "$count مشارك")
        val slots = intArrayOf(
            R.id.voice_member_1, R.id.voice_member_2, R.id.voice_member_3, R.id.voice_member_4
        )
        val avatars = intArrayOf(
            R.id.voice_avatar_1, R.id.voice_avatar_2, R.id.voice_avatar_3, R.id.voice_avatar_4
        )
        val labels = intArrayOf(
            R.id.voice_name_1, R.id.voice_name_2, R.id.voice_name_3, R.id.voice_name_4
        )
        for (i in slots.indices) {
            if (i < names.size) {
                views.setViewVisibility(slots[i], View.VISIBLE)
                views.setTextViewText(labels[i], names[i].take(18))
                views.setImageViewResource(avatars[i], android.R.drawable.sym_def_app_icon)
            } else {
                views.setViewVisibility(slots[i], View.GONE)
            }
        }
        return views
    }

    private fun loadAvatars(
        photos: List<String>,
        photoData: List<String>,
        compact: RemoteViews,
        expanded: RemoteViews,
        version: Int
    ) {
        if (photos.none { it.isNotBlank() } && photoData.none { it.isNotBlank() }) return
        Thread {
            val ids = intArrayOf(
                R.id.voice_avatar_1, R.id.voice_avatar_2, R.id.voice_avatar_3, R.id.voice_avatar_4
            )
            for (index in 0 until minOf(4, maxOf(photos.size, photoData.size))) {
                val encoded = photoData.getOrNull(index).orEmpty()
                val url = photos.getOrNull(index).orEmpty()
                val bitmap = if (encoded.isNotBlank()) {
                    try {
                        val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } catch (_: Exception) { null }
                } else if (url.isNotBlank()) {
                    try {
                        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 5000
                            instanceFollowRedirects = true
                        }
                        try { connection.inputStream.use { BitmapFactory.decodeStream(it) } }
                        finally { connection.disconnect() }
                    } catch (_: Exception) { null }
                } else null
                if (bitmap != null) {
                    val circle = circularBitmap(bitmap, 96)
                    compact.setImageViewBitmap(ids[index], circle)
                    expanded.setImageViewBitmap(ids[index], circle)
                }
            }
            android.os.Handler(mainLooper).post {
                if (version == renderVersion) {
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(
                        NOTIFICATION_ID,
                        buildNotification(lastRoomName, lastCount, lastMuted, lastSpeakerOn, compact, expanded)
                    )
                }
            }
        }.start()
    }

    private fun circularBitmap(source: Bitmap, size: Int): Bitmap {
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val cropped = Bitmap.createBitmap(source, left, top, side, side)
        val shader = android.graphics.BitmapShader(
            cropped,
            android.graphics.Shader.TileMode.CLAMP,
            android.graphics.Shader.TileMode.CLAMP
        )
        shader.setLocalMatrix(Matrix().apply {
            setScale(size.toFloat() / side, size.toFloat() / side)
        })
        paint.shader = shader
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.shader = null
        return output
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, VoiceRoomNotificationService::class.java).setAction(action)
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildNotification(
        roomName: String,
        count: Int,
        muted: Boolean,
        speakerOn: Boolean,
        compact: RemoteViews,
        expanded: RemoteViews
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 7319,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle("مكالمة DOOSHAT • $roomName")
            .setContentText("$count مشارك · الميكروفون ${if (muted) "مكتوم" else "مفتوح"}")
            .setSubText(if (speakerOn) "الصوت على السماعة" else "الصوت على الهاتف")
            .setContentIntent(openIntent)
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setCustomHeadsUpContentView(compact)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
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
