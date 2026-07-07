package com.example.thesis

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.database.FirebaseDatabase

object NotificationHelper {

    fun sendSystemNotification(context: Context, title: String, message: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val intent = Intent(context, NotificationsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, ThesisApp.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
    }

    fun createDatabaseNotification(targetUid: String, title: String, message: String, details: String = "") {
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        val rootRef = FirebaseDatabase.getInstance(databaseUrl).reference
        
        val notificationId = rootRef.child("notifications").child(targetUid).push().key ?: return
        
        val notification = NotificationItem(
            title = title,
            message = message,
            timestamp = System.currentTimeMillis().toString(),
            details = details
        )
        
        rootRef.child("notifications").child(targetUid).child(notificationId).setValue(notification)
    }
}
