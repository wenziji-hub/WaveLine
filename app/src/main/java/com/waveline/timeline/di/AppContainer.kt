package com.waveline.timeline.di

import android.content.Context
import com.waveline.timeline.data.local.WaveLineDatabase
import com.waveline.timeline.data.preferences.UserPreferencesRepository
import com.waveline.timeline.data.repository.WaveLineRepository
import com.waveline.timeline.notification.ReminderScheduler
import com.waveline.timeline.update.GitHubUpdateManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: WaveLineDatabase by lazy {
        WaveLineDatabase.getInstance(appContext)
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext)
    }

    val updateManager: GitHubUpdateManager by lazy {
        GitHubUpdateManager(appContext)
    }

    val repository: WaveLineRepository by lazy {
        WaveLineRepository(
            categoryDao = database.categoryDao(),
            taskDao = database.taskDao(),
            preferencesRepository = preferencesRepository,
            reminderScheduler = reminderScheduler
        )
    }
}
