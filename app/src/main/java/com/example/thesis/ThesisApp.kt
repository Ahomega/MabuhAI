package com.example.thesis

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class ThesisApp : Application() {
    companion object {
        const val CHANNEL_ID = "mabuhai_notifications"
    }

    override fun onCreate() {
        super.onCreate()
        val urlManager = UrlManager(this)
        Constants.BASE_URL = urlManager.baseUrl

        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "MabuhAI Alerts"
            val descriptionText = "Notifications for health alerts and messages"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }
}
