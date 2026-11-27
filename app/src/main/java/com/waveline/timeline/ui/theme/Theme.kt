package com.waveline.timeline.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.waveline.timeline.domain.model.AppThemePalette

val LocalWaveLineColors = staticCompositionLocalOf<WaveLineExtraColors> {
    ThemePalettes.resolve(AppThemePalette.AURORA, darkTheme = false).extra
}

@Composable
fun WaveLineTheme(
    palette: AppThemePalette,
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val bundle = ThemePalettes.resolve(palette = palette, darkTheme = darkTheme)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalWaveLineColors provides bundle.extra) {
        MaterialTheme(
            colorScheme = bundle.colorScheme,
            typography = WaveLineTypography,
            content = content
        )
    }
}
