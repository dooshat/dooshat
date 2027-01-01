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

// Update download supports byte-range resume; keep this file in the release build trigger.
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
            val initialOffset = if (part.exists()) part.length() else 0L
            if (expectedSize > 0L && initialOffset > expectedSize) part.delete()
            val resumeOffset = if (part.exists()) part.length() else 0L
            // Recover a complete partial file if the app UI stopped before verification.
            if (expectedSize > 0L && resumeOffset == expectedSize) {
                prefs.edit().putString("download_state", "completed")
                    .putLong("downloaded_bytes", resumeOffset).commit()
                finishDownload(version, resumeOffset, expectedSize)
                stopForeground(false)
                stopSelf(startId)
                return
            }
            prefs.edit().putString("download_state", "running").putLong("downloaded_bytes", resumeOffset).commit()
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.android.package-archive")
                if (resumeOffset > 0L) setRequestProperty("Range", "bytes=$resumeOffset-")
            }
            try {
                val response = connection.responseCode
                if (response != HttpURLConnection.HTTP_PARTIAL && response !in 200..299) {
                    throw IllegalStateException("HTTP $response")
                }
                // 206 confirms range support; 200 means restart safely to avoid a corrupt APK.
                val append = resumeOffset > 0L && response == HttpURLConnection.HTTP_PARTIAL
                if (append) {
                    val contentRange = connection.getHeaderField("Content-Range").orEmpty()
                    if (contentRange.isNotBlank() && !contentRange.startsWith("bytes $resumeOffset-")) {
                        throw IllegalStateException("استجابة استكمال غير متطابقة: $contentRange")
                    }
                }
                if (!append) {
                    part.delete()
                    prefs.edit().putLong("downloaded_bytes", 0L).commit()
                }
                val baseOffset = if (append) resumeOffset else 0L
                val responseLength = connection.contentLengthLong
                val total = if (expectedSize > 0L) expectedSize else
                    if (responseLength > 0L) baseOffset + responseLength else 0L
                var downloaded = baseOffset
                var lastUpdate = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelled || Thread.currentThread().isInterrupted) throw InterruptedException("تم إيقاف التنزيل")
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
                prefs.edit().putString("download_state", "completed")
                    .putLong("downloaded_bytes", downloaded)
                    .putLong("download_completed_at", System.currentTimeMillis())
                    .commit()
                finishDownload(version, downloaded, total)
                stopForeground(false)
                stopSelf(startId)
            } finally {
                connection.disconnect()
            }
        } catch (error: Exception) {
            val keptBytes = if (part.exists()) part.length() else 0L
            prefs.edit().putString("download_state", "failed").putLong("downloaded_bytes", keptBytes).commit()
            val status = if (keptBytes > 0L) "التحميل متوقف — اضغط استكمال" else "تعذر التحميل — اضغط إعادة المحاولة"
            updateNotification(version, keptBytes, expectedSize, false, status)
            stopForeground(false)
            stopSelf(startId)
            android.util.Log.e("DOOSHAT_UPDATE", "App-owned update download failed", error)
        }
    }

    private fun finishDownload(version: String, downloaded: Long, total: Long) {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", "app_update_ready")
            putExtra("notification_target", version)
        }
        if (MainActivity.isAppVisible) {
            try { startActivity(open) }
            catch (error: Exception) {
                android.util.Log.e("DOOSHAT_UPDATE", "Could not open installer page while app is visible", error)
            }
            return
        }
        val channelId = "dooshat_update_ready_service_v1"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(NotificationChannel(
                    channelId, "اكتمال تحديث DOOSHAT", NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "تنبيه عند اكتمال تنزيل تحديث التطبيق"
                    enableVibration(true)
                })
            }
        }
        val pending = PendingIntent.getActivity(
            this, 91090, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val details = if (total > 0L) formatSize(downloaded) + " من " + formatSize(total) + " ميجابايت" else formatSize(downloaded) + " ميجابايت"
        val body = "الإصدار " + version + " • تم التحميل (" + details + "). اضغط لفتح صفحة التثبيت."
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تم تحميل تحديث DOOSHAT")
            .setContentText("الإصدار " + version + " جاهز — اضغط لفتح صفحة التثبيت")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(91090, notification) }
        catch (error: Exception) { android.util.Log.e("DOOSHAT_UPDATE", "Could not show completed-download notification", error) }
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
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تحديث التطبيق")
            .setContentText("$status • $details")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$status • $details"))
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
