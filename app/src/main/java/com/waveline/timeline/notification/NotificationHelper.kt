package com.waveline.timeline.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.waveline.timeline.MainActivity
import com.waveline.timeline.R

object NotificationHelper {
    const val CHANNEL_START_ID = "waveline_start_reminders"
    const val CHANNEL_DEADLINE_ID = "waveline_deadline_reminders"
    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_REMINDER_KIND = "extra_reminder_kind"
    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_CATEGORY_NAME = "extra_category_name"
    const val EXTRA_TARGET_TIME = "extra_target_time"

    const val KIND_START = "START"
    const val KIND_DEADLINE = "DEADLINE"

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val startChannel = NotificationChannel(
            CHANNEL_START_ID,
            context.getString(R.string.channel_start_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_start_desc)
            enableVibration(true)
        }

        val deadlineChannel = NotificationChannel(
            CHANNEL_DEADLINE_ID,
            context.getString(R.string.channel_deadline_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_deadline_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 260, 140, 260)
        }

        manager.createNotificationChannel(startChannel)
        manager.createNotificationChannel(deadlineChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showReminderNotification(
        context: Context,
        taskId: Long,
        kind: String,
        title: String,
        categoryName: String,
        formattedTargetTime: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false

        val isDeadline = kind == KIND_DEADLINE
        val channelId = if (isDeadline) CHANNEL_DEADLINE_ID else CHANNEL_START_ID
        val badgePrefix = if (isDeadline) "截止提醒 (DDL)" else "开始提醒"
        val contentText = buildString {
            if (categoryName.isNotBlank()) {
                append("[$categoryName] ")
            }
            if (isDeadline) {
                append("截止于 $formattedTargetTime，请及时完成")
            } else {
                append("将于 $formattedTargetTime 开始")
            }
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TASK_ID, taskId)
        }

        val notificationId = computeNotificationId(taskId, isDeadline)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_wave)
            .setContentTitle("$badgePrefix · $title")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun computeNotificationId(taskId: Long, isDeadline: Boolean): Int {
        val base = ((taskId % 100_000L).toInt()) * 10
        return if (isDeadline) base + 2 else base + 1
    }
}
