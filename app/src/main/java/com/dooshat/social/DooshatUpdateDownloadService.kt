package com.dooshat.social

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class DooshatUpdateDownloadService : Service() {
    companion object {
        const val ACTION_START = "com.dooshat.social.UPDATE_DOWNLOAD_START"
        const val EXTRA_URL = "update_url"
        const val EXTRA_VERSION = "update_version"
        const val EXTRA_SIZE = "update_size"
        private const val CHANNEL_ID = "dooshat_update_download_v2"
        private const val NOTIFICATION_ID = 91089
    }

    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var cancelled = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_START) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
        val expectedSize = intent.getLongExtra(EXTRA_SIZE, 0L)
        if (url.isBlank() || version.isBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        cancelled = false
        startForeground(NOTIFICATION_ID, buildNotification(version, 0L, expectedSize, true, "جاري تجهيز التحميل"))
        worker.execute { download(url, version, expectedSize, startId) }
        return START_NOT_STICKY
    }

    private fun download(url: String, version: String, expectedSize: Long, startId: Int) {
        val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
        val directory = getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: filesDir
        if (!directory.exists()) directory.mkdirs()
        val part = File(directory, "dooshat-update.part")
        val ready = File(directory, "dooshat-update.apk")
        try {
            part.delete()
            ready.delete()
            prefs.edit().putString("download_state", "running").putLong("downloaded_bytes", 0L).commit()
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.android.package-archive")
            }
            try {
                val response = connection.responseCode
                if (response !in 200..299) throw IllegalStateException("HTTP $response")
                val total = connection.contentLengthLong.takeIf { it > 0L } ?: expectedSize
                var downloaded = 0L
                var lastUpdate = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled) throw InterruptedException("تم إيقاف التنزيل")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastUpdate >= 400L) {
                                lastUpdate = now
                                prefs.edit().putLong("downloaded_bytes", downloaded).commit()
                                val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                                updateNotification(version, downloaded, total, false, "جاري التحميل • $percent%")
                            }
                        }
                        output.fd.sync()
                    }
                }
                prefs.edit().putLong("downloaded_bytes", downloaded).commit()
                if (expectedSize > 0L && downloaded != expectedSize) {
                    throw IllegalStateException("حجم الملف غير مكتمل: $downloaded / $expectedSize")
                }
                updateNotification(version, downloaded, total, false, "اكتمل التنزيل • جارٍ فحص الملف")
                prefs.edit().putString("download_state", "completed").commit()
                stopForeground(false)
                stopSelf(startId)
            } finally {
                connection.disconnect()
            }
        } catch (error: Exception) {
            prefs.edit().putString("download_state", "failed").commit()
            updateNotification(version, part.length(), expectedSize, false, "فشل التحميل — افتح DOOSHAT لإعادة المحاولة")
            stopForeground(false)
            stopSelf(startId)
            android.util.Log.e("DOOSHAT_UPDATE", "App-owned update download failed", error)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, "تنزيل تحديث DOOSHAT", NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "نسبة وحجم تنزيل تحديث التطبيق"
                    setShowBadge(false)
                })
            }
        }
    }

    private fun buildNotification(version: String, downloaded: Long, total: Long, indeterminate: Boolean, status: String): Notification {
        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", "app_update")
        }
        val pending = PendingIntent.getActivity(
            this, NOTIFICATION_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val details = if (total > 0L) "${formatSize(downloaded)} من ${formatSize(total)} ميجابايت • $percent%" else "${formatSize(downloaded)} ميجابايت"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle("DOOSHAT • تحديث الإصدار $version")
            .setContentText("$status — $details")
            .setStyle(NotificationCompat.BigTextStyle().bigText("الإصدار $version\n$status\nتم تحميل $details"))
            .setProgress(100, percent, indeterminate)
            .setOngoing(status.startsWith("جاري") || status.startsWith("بدأ"))
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(pending)
            .build()
    }

    private fun updateNotification(version: String, downloaded: Long, total: Long, indeterminate: Boolean, status: String) {
        try {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, buildNotification(version, downloaded, total, indeterminate, status))
        } catch (error: Exception) {
            android.util.Log.w("DOOSHAT_UPDATE", "Could not update app download notification", error)
        }
    }

    private fun formatSize(bytes: Long): String = String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0))

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cancelled = true
        worker.shutdownNow()
        super.onDestroy()
    }
}
