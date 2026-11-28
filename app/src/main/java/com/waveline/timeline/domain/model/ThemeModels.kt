package com.waveline.timeline.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式")
}

enum class AppThemePalette(
    val displayName: String,
    val subtitle: String
) {
    AURORA("极光深海", "深邃靛蓝 · 碧青流光"),
    WARM_SAND("晨雾暖砂", "温润陶土 · 琥珀折光"),
    FOREST_MIST("森屿青岚", "幽谷苔青 · 翠玉长波"),
    NEBULA_VIOLET("星夜紫韵", "暮色星云 · 薰衣草弧")
}

enum class WaveCurveStyle(
    val displayName: String,
    val shortDesc: String
) {
    ORGANIC_HILLS("山峦峰", "高低错落的自然起伏"),
    HORIZON_ARC("星桥轨", "极简地平与拱形跨弧"),
    SINE_TIDE("潮汐波", "舒缓优雅的经典正弦"),
    RIBBON_STEPS("丝带阶", "平缓托台与柔美S弯"),
    PULSE_BEAT("节拍脉", "富有张力的律动脉冲")
}

enum class TimelineOrientationMode(val label: String, val shortLabel: String) {
    AUTO("随屏幕旋转", "自动"),
    VERTICAL("竖屏曲线", "竖向"),
    HORIZONTAL("横屏曲线", "横向"),
    SPATIAL_3D("浮光 3D", "3D")
}

enum class TimelineLayoutMode(val label: String) {
    PEAK_TROUGH("节奏分布"),
    PROPORTIONAL("真实刻度")
}

enum class TimeScale(val label: String, val pixelsPerHourDp: Float) {
    DAY("日视图", 48f),
    WEEK("周视图", 14f),
    MONTH("月视图", 4.5f)
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val palette: AppThemePalette = AppThemePalette.AURORA,
    val curveStyle: WaveCurveStyle = WaveCurveStyle.ORGANIC_HILLS,
    val orientationMode: TimelineOrientationMode = TimelineOrientationMode.AUTO,
    val layoutMode: TimelineLayoutMode = TimelineLayoutMode.PEAK_TROUGH,
    val timeScale: TimeScale = TimeScale.DAY,
    val showCompletedOnTimeline: Boolean = true,
    val filterIsolateCategory: Boolean = false,
    val proximityPopOutCards: Boolean = true,
    val enable3DGyroParallax: Boolean = true,
    val show3DFloatingArches: Boolean = true,
    val defaultStartReminderMinutes: Int? = 15,
    val defaultDeadlineReminderMinutes: Int? = 30,
    val githubRepo: String = "wenziji-hub/WaveLine",
    val autoCheckUpdates: Boolean = true,
    val updateMirrorPrefix: String = "",
    val ignoredUpdateTag: String = ""
)
