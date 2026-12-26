package com.dooshat.social

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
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
        val type = data["type"]
        val targetId = data["targetId"]
        if (type == "message") {
            sendBroadcast(Intent("com.dooshat.social.IN_APP_MESSAGE").apply {
                setPackage(packageName)
                putExtra("type", type)
                putExtra("targetId", targetId ?: "")
                putExtra("senderUid", data["senderUid"] ?: data["fromUid"] ?: "")
                putExtra("title", title)
                putExtra("body", body)
            })
        }
        // In the foreground, the in-app banner replaces the system alert for chat messages.
        if (type == "message" && MainActivity.isAppVisible) return
        showNotification(title, body, type, targetId, data["senderUid"] ?: data["fromUid"])
    }

    private fun saveToken(token: String) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        FirebaseFirestore.getInstance().collection("userDevices").document(user.uid)
            .collection("tokens").document(token)
            .set(mapOf("uid" to user.uid, "token" to token, "platform" to "android",
                "updatedAt" to FieldValue.serverTimestamp()))
    }

    private fun showNotification(title: String, body: String, type: String?, targetId: String?, senderUid: String?) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val channelId = "dooshat_social_v2"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(NotificationChannel(
                channelId, "إشعارات DOOSHAT", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "الرسائل والمنشورات وطلبات الصداقة وتحديثات التطبيق"
                setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                enableVibration(true)
            })
        }
        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", type ?: "general")
            putExtra("notification_target", targetId ?: "")
            putExtra("notification_sender", senderUid ?: "")
        }
        val pendingIntent = PendingIntent.getActivity(this,
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt(), openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true).setContentIntent(pendingIntent).build()
        try {
            NotificationManagerCompat.from(this).notify(
                (System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        } catch (_: SecurityException) { }
    }
}
