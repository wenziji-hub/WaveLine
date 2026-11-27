package com.waveline.timeline

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waveline.timeline.domain.model.ThemeMode
import com.waveline.timeline.notification.NotificationHelper
import com.waveline.timeline.ui.WaveLineApp
import com.waveline.timeline.ui.state.WaveLineViewModel
import com.waveline.timeline.ui.theme.WaveLineTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val deepLinkTaskIdFlow = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)

        val appContainer = (application as WaveLineApplication).container

        setContent {
            val viewModel: WaveLineViewModel = viewModel(
                factory = WaveLineViewModel.provideFactory(appContainer)
            )
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val pendingDeepLinkId by deepLinkTaskIdFlow.collectAsStateWithLifecycle()

            LaunchedEffect(pendingDeepLinkId) {
                val targetId = pendingDeepLinkId
                if (targetId != null && targetId > 0L) {
                    viewModel.openTaskFromDeepLink(targetId)
                    deepLinkTaskIdFlow.value = null
                }
            }

            val isDark = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            WaveLineTheme(
                palette = preferences.palette,
                darkTheme = isDark
            ) {
                WaveLineApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val taskId = intent?.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L) ?: -1L
        if (taskId > 0L) {
            deepLinkTaskIdFlow.value = taskId
        }
    }
}
