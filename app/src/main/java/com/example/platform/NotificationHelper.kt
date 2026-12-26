package com.example.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object NotificationHelper {
    const val CHANNEL_MESSAGES = "homelink_messages"
    const val CHANNEL_EMERGENCY = "homelink_emergency"
    const val CHANNEL_CALLS = "homelink_calls"
    const val CHANNEL_LOCATION = "homelink_location"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_MESSAGES,
                "Family Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Instant text messages and voice notes from your household" },
            NotificationChannel(
                CHANNEL_EMERGENCY,
                "Emergency SOS Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "High-priority emergency SOS alerts (subject to device DND settings)"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_CALLS,
                "Intercom & Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Active voice, video, screen, and camera sharing session notices" },
            NotificationChannel(
                CHANNEL_LOCATION,
                "Location Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Persistent indicator while sharing location with household" }
        )
        nm.createNotificationChannels(channels)
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        urgent: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (urgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }
}
