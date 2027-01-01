package com.dooshat.social

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class DooshatMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        saveToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val title = data["title"] ?: message.notification?.title ?: "DOOSHAT"
        val body = data["body"] ?: message.notification?.body ?: "لديك إشعار جديد"
        val type = data["type"] ?: "general"
        val targetId = data["targetId"]
        val senderUid = data["senderUid"] ?: data["fromUid"]
        val signedInUid = FirebaseAuth.getInstance().currentUser?.uid
        if (!senderUid.isNullOrBlank() && signedInUid != null && senderUid == signedInUid) {
            Log.i(TAG, "Ignored self-generated notification: type=$type")
            return
        }

        Log.i(TAG, "FCM received: type=$type messageId=${message.messageId ?: "none"}")
        if (type == "app_update" && MainActivity.isAppVisible) {
            Log.i(TAG, "Opening the in-app update page without a system notification")
            try {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra("notification_type", "app_update")
                    putExtra("notification_target", targetId ?: "")
                })
            } catch (error: Exception) {
                Log.e(TAG, "Could not open the in-app update page", error)
            }
            return
        }
        if (type == "message") {
            sendBroadcast(Intent("com.dooshat.social.IN_APP_MESSAGE").apply {
                setPackage(packageName)
                putExtra("type", type)
                putExtra("targetId", targetId ?: "")
                putExtra("senderUid", senderUid ?: "")
                putExtra("title", title)
                putExtra("body", body)
            })
        }
        showNotification(title, body, type, targetId, senderUid)
    }

    private fun saveToken(token: String) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        FirebaseFirestore.getInstance().collection("userDevices").document(user.uid)
            .collection("tokens").document(token)
            .set(mapOf(
                "uid" to user.uid,
                "token" to token,
                "platform" to "android",
                "updatedAt" to FieldValue.serverTimestamp()
            ), SetOptions.merge())
            .addOnFailureListener { Log.e(TAG, "Unable to save refreshed FCM token", it) }
    }

    private fun ensureNotificationChannel(manager: NotificationManager, channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || manager.getNotificationChannel(channelId) != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        manager.createNotificationChannel(NotificationChannel(
            channelId, "إشعارات DOOSHAT", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "الرسائل والمنشورات وطلبات الصداقة وتحديثات التطبيق"
            setSound(sound, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 120, 250)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
    }

    private fun showNotification(title: String, body: String, type: String?, targetId: String?, senderUid: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "FCM arrived but POST_NOTIFICATIONS permission is not granted")
            return
        }

        val channelId = "dooshat_social_v3"
        val manager = getSystemService(NotificationManager::class.java)
        ensureNotificationChannel(manager, channelId)

        val notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", type ?: "general")
            putExtra("notification_target", targetId ?: "")
            putExtra("notification_sender", senderUid ?: "")
        }
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Android requires a simple monochrome status-bar glyph; show the full DOOSHAT
        // brand artwork separately as the notification's large icon.
        val brandLargeIcon = BitmapFactory.decodeResource(resources, R.drawable.dooshat_logo_black)
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notifications)
            .setLargeIcon(brandLargeIcon)
            .setContentTitle(title.ifBlank { "DOOSHAT" })
            .setContentText(body.ifBlank { "لديك إشعار جديد" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(notificationId, notification)
            Log.i(TAG, "Displayed system notification: type=$type")
        } catch (error: SecurityException) {
            Log.e(TAG, "Android blocked notification display", error)
        } finally {
            brandLargeIcon?.recycle()
        }
    }

    companion object {
        private const val TAG = "DOOSHAT_FCM"
    }
}
