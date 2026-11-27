package com.waveline.timeline.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.waveline.timeline.data.local.entity.TaskWithDetails

class ReminderScheduler(private val context: Context) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        val manager = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun syncReminders(item: TaskWithDetails) {
        val task = item.task
        cancelReminders(task.id)

        if (task.isCompleted || task.isArchived) return

        val now = System.currentTimeMillis()
        val categoryName = item.category?.name.orEmpty()

        val startTime = task.startTimeMillis
        val startLead = task.startReminderMinutesBefore
        if (startTime != null && startLead != null) {
            val triggerAt = startTime - startLead * 60_000L
            if (triggerAt > now) {
                scheduleSingleAlarm(
                    taskId = task.id,
                    kind = NotificationHelper.KIND_START,
                    title = task.title,
                    categoryName = categoryName,
                    targetTimeMillis = startTime,
                    triggerAtMillis = triggerAt
                )
            }
        }

        val deadlineTime = task.deadlineMillis
        val deadlineLead = task.deadlineReminderMinutesBefore
        if (deadlineTime != null && deadlineLead != null) {
            val triggerAt = deadlineTime - deadlineLead * 60_000L
            if (triggerAt > now) {
                scheduleSingleAlarm(
                    taskId = task.id,
                    kind = NotificationHelper.KIND_DEADLINE,
                    title = task.title,
                    categoryName = categoryName,
                    targetTimeMillis = deadlineTime,
                    triggerAtMillis = triggerAt
                )
            }
        }
    }

    fun cancelReminders(taskId: Long) {
        val manager = alarmManager ?: return
        manager.cancel(buildPendingIntent(taskId, NotificationHelper.KIND_START, "", "", 0L))
        manager.cancel(buildPendingIntent(taskId, NotificationHelper.KIND_DEADLINE, "", "", 0L))
    }

    private fun scheduleSingleAlarm(
        taskId: Long,
        kind: String,
        title: String,
        categoryName: String,
        targetTimeMillis: Long,
        triggerAtMillis: Long
    ) {
        val manager = alarmManager ?: return
        val pendingIntent = buildPendingIntent(
            taskId = taskId,
            kind = kind,
            title = title,
            categoryName = categoryName,
            targetTimeMillis = targetTimeMillis
        )

        try {
            if (canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildPendingIntent(
        taskId: Long,
        kind: String,
        title: String,
        categoryName: String,
        targetTimeMillis: Long
    ): PendingIntent {
        val isDeadline = kind == NotificationHelper.KIND_DEADLINE
        val requestCode = NotificationHelper.computeNotificationId(taskId, isDeadline)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = "com.waveline.timeline.REMINDER_${taskId}_$kind"
            putExtra(NotificationHelper.EXTRA_TASK_ID, taskId)
            putExtra(NotificationHelper.EXTRA_REMINDER_KIND, kind)
            putExtra(NotificationHelper.EXTRA_TASK_TITLE, title)
            putExtra(NotificationHelper.EXTRA_CATEGORY_NAME, categoryName)
            putExtra(NotificationHelper.EXTRA_TARGET_TIME, targetTimeMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
