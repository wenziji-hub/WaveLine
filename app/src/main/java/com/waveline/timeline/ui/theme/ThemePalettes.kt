package com.waveline.timeline.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.waveline.timeline.domain.model.AppThemePalette

@Immutable
data class WaveLineExtraColors(
    val canvasBackgroundTop: Color,
    val canvasBackgroundBottom: Color,
    val waveBaseStart: Color,
    val waveBaseEnd: Color,
    val waveGlow: Color,
    val startNodeColor: Color,
    val deadlineNodeColor: Color,
    val nowBeaconColor: Color,
    val overdueColor: Color,
    val soonColor: Color,
    val inProgressColor: Color,
    val completedMutedColor: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val subtleGuideLine: Color,
    val dockSurface: Color,
    val dockBorder: Color,
    val dockActiveBg: Color,
    val dockActiveFg: Color,
    val dockInactiveFg: Color,
    val dockActionBg: Color,
    val dockActionFg: Color
)

@Immutable
data class ThemeBundle(
    val colorScheme: ColorScheme,
    val extra: WaveLineExtraColors
)

object ThemePalettes {
    fun previewSwatches(palette: AppThemePalette): List<Color> = when (palette) {
        AppThemePalette.AURORA -> listOf(
            Color(0xFF0A1124),
            Color(0xFF38BDF8),
            Color(0xFF10B981),
            Color(0xFFF43F5E)
        )
        AppThemePalette.WARM_SAND -> listOf(
            Color(0xFF241B14),
            Color(0xFFE07A5F),
            Color(0xFF1F9D8B),
            Color(0xFFE63946)
        )
        AppThemePalette.FOREST_MIST -> listOf(
            Color(0xFF0C201A),
            Color(0xFF2DD4BF),
            Color(0xFF22C55E),
            Color(0xFFFB7185)
        )
        AppThemePalette.NEBULA_VIOLET -> listOf(
            Color(0xFF140D28),
            Color(0xFFA78BFA),
            Color(0xFF34D399),
            Color(0xFFFB7185)
        )
    }

    fun resolve(palette: AppThemePalette, darkTheme: Boolean): ThemeBundle {
        return when (palette) {
            AppThemePalette.AURORA -> if (darkTheme) auroraDark() else auroraLight()
            AppThemePalette.WARM_SAND -> if (darkTheme) warmSandDark() else warmSandLight()
            AppThemePalette.FOREST_MIST -> if (darkTheme) forestMistDark() else forestMistLight()
            AppThemePalette.NEBULA_VIOLET -> if (darkTheme) nebulaVioletDark() else nebulaVioletLight()
        }
    }

    private fun auroraLight() = ThemeBundle(
        colorScheme = lightColorScheme(
            primary = Color(0xFF0284C7),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE0F2FE),
            onPrimaryContainer = Color(0xFF0C4A6E),
            secondary = Color(0xFF0D9488),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF134E4A),
            tertiary = Color(0xFFE11D48),
            onTertiary = Color.White,
            background = Color(0xFFF3F6FB),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE6EEF7),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0xFFE2E8F0)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFFF2F6FC),
            canvasBackgroundBottom = Color(0xFFF9FBFE),
            waveBaseStart = Color(0xFF0284C7),
            waveBaseEnd = Color(0xFF6366F1),
            waveGlow = Color(0x2E0EA5E9),
            startNodeColor = Color(0xFF059669),
            deadlineNodeColor = Color(0xFFE11D48),
            nowBeaconColor = Color(0xFF0284C7),
            overdueColor = Color(0xFFDC2626),
            soonColor = Color(0xFFD97706),
            inProgressColor = Color(0xFF0284C7),
            completedMutedColor = Color(0xFF94A3B8),
            cardSurface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFD8E3F0),
            subtleGuideLine = Color(0x3364748B),
            dockSurface = Color(0xFF0F172A),
            dockBorder = Color(0xFF1E293B),
            dockActiveBg = Color(0xFF23324D),
            dockActiveFg = Color(0xFFF8FAFC),
            dockInactiveFg = Color(0xFF94A3B8),
            dockActionBg = Color(0xFF38BDF8),
            dockActionFg = Color(0xFF062033)
        )
    )

    private fun auroraDark() = ThemeBundle(
        colorScheme = darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF082F49),
            primaryContainer = Color(0xFF0C4A6E),
            onPrimaryContainer = Color(0xFFE0F2FE),
            secondary = Color(0xFF2DD4BF),
            onSecondary = Color(0xFF042F2E),
            secondaryContainer = Color(0xFF115E59),
            onSecondaryContainer = Color(0xFFCCFBF1),
            tertiary = Color(0xFFFB7185),
            onTertiary = Color(0xFF4C0519),
            background = Color(0xFF060C18),
            onBackground = Color(0xFFF1F5F9),
            surface = Color(0xFF0E182B),
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = Color(0xFF16243E),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF2A3E63),
            outlineVariant = Color(0xFF1C2B47)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFF060C18),
            canvasBackgroundBottom = Color(0xFF0C182E),
            waveBaseStart = Color(0xFF38BDF8),
            waveBaseEnd = Color(0xFF818CF8),
            waveGlow = Color(0x3D38BDF8),
            startNodeColor = Color(0xFF10B981),
            deadlineNodeColor = Color(0xFFF43F5E),
            nowBeaconColor = Color(0xFF38BDF8),
            overdueColor = Color(0xFFFF5252),
            soonColor = Color(0xFFFBBF24),
            inProgressColor = Color(0xFF38BDF8),
            completedMutedColor = Color(0xFF64748B),
            cardSurface = Color(0xFF121F38),
            cardBorder = Color(0xFF24395C),
            subtleGuideLine = Color(0x3394A3B8),
            dockSurface = Color(0xFF14233E),
            dockBorder = Color(0xFF2B426B),
            dockActiveBg = Color(0xFF223961),
            dockActiveFg = Color(0xFF7DD3FC),
            dockInactiveFg = Color(0xFF8AA0BF),
            dockActionBg = Color(0xFF38BDF8),
            dockActionFg = Color(0xFF051D2E)
        )
    )

    private fun warmSandLight() = ThemeBundle(
        colorScheme = lightColorScheme(
            primary = Color(0xFFC85A32),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE5D9),
            onPrimaryContainer = Color(0xFF5A210D),
            secondary = Color(0xFF2A9D8F),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFD6F5F0),
            onSecondaryContainer = Color(0xFF104B44),
            tertiary = Color(0xFFD62839),
            onTertiary = Color.White,
            background = Color(0xFFF8F3EC),
            onBackground = Color(0xFF201812),
            surface = Color(0xFFFFFDF9),
            onSurface = Color(0xFF201812),
            surfaceVariant = Color(0xFFEFE5D9),
            onSurfaceVariant = Color(0xFF645347),
            outline = Color(0xFFD8C6B4),
            outlineVariant = Color(0xFFE8DDD1)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFFF8F2E9),
            canvasBackgroundBottom = Color(0xFFFFFBF5),
            waveBaseStart = Color(0xFFD96B43),
            waveBaseEnd = Color(0xFFECA04E),
            waveGlow = Color(0x2EE07A5F),
            startNodeColor = Color(0xFF1F9D8B),
            deadlineNodeColor = Color(0xFFD92D46),
            nowBeaconColor = Color(0xFFC85A32),
            overdueColor = Color(0xFFDC2626),
            soonColor = Color(0xFFD97706),
            inProgressColor = Color(0xFFC85A32),
            completedMutedColor = Color(0xFFA08F82),
            cardSurface = Color(0xFFFFFDF9),
            cardBorder = Color(0xFFE6D7C6),
            subtleGuideLine = Color(0x337D695A),
            dockSurface = Color(0xFF231A14),
            dockBorder = Color(0xFF3A2D23),
            dockActiveBg = Color(0xFF3D2E23),
            dockActiveFg = Color(0xFFFFF7EE),
            dockInactiveFg = Color(0xFFB5A395),
            dockActionBg = Color(0xFFE07A5F),
            dockActionFg = Color.White
        )
    )

    private fun warmSandDark() = ThemeBundle(
        colorScheme = darkColorScheme(
            primary = Color(0xFFF29674),
            onPrimary = Color(0xFF3E1608),
            primaryContainer = Color(0xFF6B2D18),
            onPrimaryContainer = Color(0xFFFFE5D9),
            secondary = Color(0xFF4FD1C5),
            onSecondary = Color(0xFF0A332F),
            secondaryContainer = Color(0xFF184E49),
            onSecondaryContainer = Color(0xFFD6F5F0),
            tertiary = Color(0xFFFF6B7A),
            onTertiary = Color(0xFF4A0A14),
            background = Color(0xFF16100C),
            onBackground = Color(0xFFF6EFE8),
            surface = Color(0xFF221A14),
            onSurface = Color(0xFFF6EFE8),
            surfaceVariant = Color(0xFF2F241C),
            onSurfaceVariant = Color(0xFFBBA99B),
            outline = Color(0xFF4F3E32),
            outlineVariant = Color(0xFF3A2D23)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFF16100C),
            canvasBackgroundBottom = Color(0xFF231913),
            waveBaseStart = Color(0xFFF29674),
            waveBaseEnd = Color(0xFFF6C270),
            waveGlow = Color(0x3DF29674),
            startNodeColor = Color(0xFF2DD4BF),
            deadlineNodeColor = Color(0xFFFB7185),
            nowBeaconColor = Color(0xFFF59E0B),
            overdueColor = Color(0xFFFF5A5F),
            soonColor = Color(0xFFFBBF24),
            inProgressColor = Color(0xFFF29674),
            completedMutedColor = Color(0xFF8C7B6E),
            cardSurface = Color(0xFF291F18),
            cardBorder = Color(0xFF46362B),
            subtleGuideLine = Color(0x33BBA99B),
            dockSurface = Color(0xFF2E221A),
            dockBorder = Color(0xFF4F3C2F),
            dockActiveBg = Color(0xFF493629),
            dockActiveFg = Color(0xFFF7B296),
            dockInactiveFg = Color(0xFFA89687),
            dockActionBg = Color(0xFFF29674),
            dockActionFg = Color(0xFF2A0F05)
        )
    )

    private fun forestMistLight() = ThemeBundle(
        colorScheme = lightColorScheme(
            primary = Color(0xFF0F766E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFCCFBF1),
            onPrimaryContainer = Color(0xFF115E59),
            secondary = Color(0xFF15803D),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFDCFCE7),
            onSecondaryContainer = Color(0xFF14532D),
            tertiary = Color(0xFFE11D48),
            onTertiary = Color.White,
            background = Color(0xFFF0F8F5),
            onBackground = Color(0xFF0F241D),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F241D),
            surfaceVariant = Color(0xFFE0F0EA),
            onSurfaceVariant = Color(0xFF3F5E54),
            outline = Color(0xFFBDD7CD),
            outlineVariant = Color(0xFFD8E9E2)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFFEDF8F3),
            canvasBackgroundBottom = Color(0xFFF8FCFA),
            waveBaseStart = Color(0xFF0F766E),
            waveBaseEnd = Color(0xFF10B981),
            waveGlow = Color(0x2E14B8A6),
            startNodeColor = Color(0xFF16A34A),
            deadlineNodeColor = Color(0xFFE11D48),
            nowBeaconColor = Color(0xFF0F766E),
            overdueColor = Color(0xFFDC2626),
            soonColor = Color(0xFFD97706),
            inProgressColor = Color(0xFF0F766E),
            completedMutedColor = Color(0xFF8AA59B),
            cardSurface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFCCE4DB),
            subtleGuideLine = Color(0x33476A5E),
            dockSurface = Color(0xFF0F241E),
            dockBorder = Color(0xFF1F3E35),
            dockActiveBg = Color(0xFF1B3F35),
            dockActiveFg = Color(0xFFECFDF5),
            dockInactiveFg = Color(0xFF8AAEA2),
            dockActionBg = Color(0xFF2DD4BF),
            dockActionFg = Color(0xFF042724)
        )
    )

    private fun forestMistDark() = ThemeBundle(
        colorScheme = darkColorScheme(
            primary = Color(0xFF2DD4BF),
            onPrimary = Color(0xFF042F2E),
            primaryContainer = Color(0xFF115E59),
            onPrimaryContainer = Color(0xFFCCFBF1),
            secondary = Color(0xFF4ADE80),
            onSecondary = Color(0xFF052E16),
            secondaryContainer = Color(0xFF166534),
            onSecondaryContainer = Color(0xFFDCFCE7),
            tertiary = Color(0xFFFB7185),
            onTertiary = Color(0xFF4C0519),
            background = Color(0xFF061410),
            onBackground = Color(0xFFECFDF5),
            surface = Color(0xFF0D211B),
            onSurface = Color(0xFFECFDF5),
            surfaceVariant = Color(0xFF143028),
            onSurfaceVariant = Color(0xFF8FB5A8),
            outline = Color(0xFF264C41),
            outlineVariant = Color(0xFF1A382F)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFF061410),
            canvasBackgroundBottom = Color(0xFF0C221C),
            waveBaseStart = Color(0xFF2DD4BF),
            waveBaseEnd = Color(0xFF34D399),
            waveGlow = Color(0x3D2DD4BF),
            startNodeColor = Color(0xFF4ADE80),
            deadlineNodeColor = Color(0xFFFB7185),
            nowBeaconColor = Color(0xFF2DD4BF),
            overdueColor = Color(0xFFFF5252),
            soonColor = Color(0xFFFBBF24),
            inProgressColor = Color(0xFF2DD4BF),
            completedMutedColor = Color(0xFF688A7E),
            cardSurface = Color(0xFF112A22),
            cardBorder = Color(0xFF22483D),
            subtleGuideLine = Color(0x338FB5A8),
            dockSurface = Color(0xFF122C24),
            dockBorder = Color(0xFF275246),
            dockActiveBg = Color(0xFF1E473B),
            dockActiveFg = Color(0xFF5EEAD4),
            dockInactiveFg = Color(0xFF83A89C),
            dockActionBg = Color(0xFF2DD4BF),
            dockActionFg = Color(0xFF042624)
        )
    )

    private fun nebulaVioletLight() = ThemeBundle(
        colorScheme = lightColorScheme(
            primary = Color(0xFF6D28D9),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEDE9FE),
            onPrimaryContainer = Color(0xFF3B0764),
            secondary = Color(0xFF0891B2),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFCFFAFE),
            onSecondaryContainer = Color(0xFF164E63),
            tertiary = Color(0xFFDB2777),
            onTertiary = Color.White,
            background = Color(0xFFF6F3FC),
            onBackground = Color(0xFF181126),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF181126),
            surfaceVariant = Color(0xFFEBE5F9),
            onSurfaceVariant = Color(0xFF564A73),
            outline = Color(0xFFD0C5E9),
            outlineVariant = Color(0xFFE4DDF6)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFFF3EFFB),
            canvasBackgroundBottom = Color(0xFFFAF9FE),
            waveBaseStart = Color(0xFF7C3AED),
            waveBaseEnd = Color(0xFFEC4899),
            waveGlow = Color(0x2E7C3AED),
            startNodeColor = Color(0xFF059669),
            deadlineNodeColor = Color(0xFFE11D48),
            nowBeaconColor = Color(0xFF7C3AED),
            overdueColor = Color(0xFFDC2626),
            soonColor = Color(0xFFD97706),
            inProgressColor = Color(0xFF7C3AED),
            completedMutedColor = Color(0xFF9A8FB8),
            cardSurface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFDFD6F3),
            subtleGuideLine = Color(0x33635587),
            dockSurface = Color(0xFF1B1230),
            dockBorder = Color(0xFF332454),
            dockActiveBg = Color(0xFF35245C),
            dockActiveFg = Color(0xFFF5F3FF),
            dockInactiveFg = Color(0xFFA99CC9),
            dockActionBg = Color(0xFFA78BFA),
            dockActionFg = Color(0xFF1F0C42)
        )
    )

    private fun nebulaVioletDark() = ThemeBundle(
        colorScheme = darkColorScheme(
            primary = Color(0xFFA78BFA),
            onPrimary = Color(0xFF240F4A),
            primaryContainer = Color(0xFF4C1D95),
            onPrimaryContainer = Color(0xFFEDE9FE),
            secondary = Color(0xFF38BDF8),
            onSecondary = Color(0xFF082F49),
            secondaryContainer = Color(0xFF0E4F70),
            onSecondaryContainer = Color(0xFFE0F2FE),
            tertiary = Color(0xFFF472B6),
            onTertiary = Color(0xFF500724),
            background = Color(0xFF0B0717),
            onBackground = Color(0xFFF5F3FF),
            surface = Color(0xFF16102A),
            onSurface = Color(0xFFF5F3FF),
            surfaceVariant = Color(0xFF22193E),
            onSurfaceVariant = Color(0xFFB3A6D6),
            outline = Color(0xFF3D2F67),
            outlineVariant = Color(0xFF2A2049)
        ),
        extra = WaveLineExtraColors(
            canvasBackgroundTop = Color(0xFF0B0717),
            canvasBackgroundBottom = Color(0xFF170F2E),
            waveBaseStart = Color(0xFFA78BFA),
            waveBaseEnd = Color(0xFFF472B6),
            waveGlow = Color(0x3DA78BFA),
            startNodeColor = Color(0xFF34D399),
            deadlineNodeColor = Color(0xFFFB7185),
            nowBeaconColor = Color(0xFFC084FC),
            overdueColor = Color(0xFFFF5252),
            soonColor = Color(0xFFFBBF24),
            inProgressColor = Color(0xFFA78BFA),
            completedMutedColor = Color(0xFF7B6E9E),
            cardSurface = Color(0xFF1C1435),
            cardBorder = Color(0xFF34275A),
            subtleGuideLine = Color(0x33B3A6D6),
            dockSurface = Color(0xFF20173D),
            dockBorder = Color(0xFF3E2E6E),
            dockActiveBg = Color(0xFF372866),
            dockActiveFg = Color(0xFFD8B4FE),
            dockInactiveFg = Color(0xFFA092C4),
            dockActionBg = Color(0xFFA78BFA),
            dockActionFg = Color(0xFF1D0A3E)
        )
    )
}
