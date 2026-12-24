package com.omnidroid.ide.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object IdeNotificationManager {
    private const val CHANNEL_ID = "omnidroid_project_scaffold"
    private const val CHANNEL_NAME = "Project Scaffolding & Sync"
    private const val NOTIFICATION_ID = 4040

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows real-time scaffolding and dependency sync progress for projects"
                enableVibration(false)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun showScaffoldProgress(
        context: Context,
        projectName: String,
        progressPercent: Int,
        stepMessage: String
    ) {
        createNotificationChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionCheck = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            )
            if (permissionCheck != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }

        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("تهيئة المشروع: $projectName")
                .setContentText(stepMessage)
                .setStyle(NotificationCompat.BigTextStyle().bigText(stepMessage))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(progressPercent < 100)
                .setOnlyAlertOnce(true)
                .setProgress(100, progressPercent, false)

            if (progressPercent >= 100) {
                builder.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("اكتمل تجهيز المشروع: $projectName")
                    .setContentText("تم إعداد كافة الحزم والملفات بنجاح! جاهز للتطوير.")
                    .setProgress(0, 0, false)
                    .setOngoing(false)
                    .setAutoCancel(true)
            }

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: Exception) {
            // Gracefully ignore notification exceptions on restricted devices
        }
    }

    fun dismissNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }
}
