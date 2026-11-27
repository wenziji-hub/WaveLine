package com.waveline.timeline.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.waveline.timeline.domain.model.UrgencyCalculator

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val kind = intent.getStringExtra(NotificationHelper.EXTRA_REMINDER_KIND)
            ?: NotificationHelper.KIND_START
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TASK_TITLE) ?: "时间线事项"
        val categoryName = intent.getStringExtra(NotificationHelper.EXTRA_CATEGORY_NAME).orEmpty()
        val targetTimeMillis = intent.getLongExtra(
            NotificationHelper.EXTRA_TARGET_TIME,
            System.currentTimeMillis()
        )

        NotificationHelper.createNotificationChannels(context)
        NotificationHelper.showReminderNotification(
            context = context,
            taskId = taskId,
            kind = kind,
            title = title,
            categoryName = categoryName,
            formattedTargetTime = UrgencyCalculator.formatFullDateTime(targetTimeMillis)
        )
    }
}
