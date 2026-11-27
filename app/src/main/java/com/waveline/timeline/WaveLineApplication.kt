package com.waveline.timeline

import android.app.Application
import com.waveline.timeline.di.AppContainer
import com.waveline.timeline.notification.NotificationHelper

class WaveLineApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.createNotificationChannels(this)
    }
}
