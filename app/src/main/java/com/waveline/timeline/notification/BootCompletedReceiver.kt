package com.waveline.timeline.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.waveline.timeline.data.local.WaveLineDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationHelper.createNotificationChannels(context)
                val db = WaveLineDatabase.getInstance(context)
                val scheduler = ReminderScheduler(context)
                val activeTasks = db.taskDao().getActiveTasksForReminders()
                activeTasks.forEach { scheduler.syncReminders(it) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
