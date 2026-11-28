package com.waveline.timeline.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.waveline.timeline.BuildConfig
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.AppThemePalette
import com.waveline.timeline.domain.model.ThemeMode
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineOrientationMode
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.UserPreferences
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.notification.NotificationHelper
import com.waveline.timeline.notification.ReminderScheduler
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.ThemePalettes
import com.waveline.timeline.update.GitHubUpdateManager
import com.waveline.timeline.update.UpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    reminderScheduler: ReminderScheduler,
    updateState: UpdateUiState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectPalette: (AppThemePalette) -> Unit,
    onSelectCurveStyle: (WaveCurveStyle) -> Unit,
    onSelectOrientationMode: (TimelineOrientationMode) -> Unit,
    onSelectLayoutMode: (TimelineLayoutMode) -> Unit,
    onToggleShowCompleted: (Boolean) -> Unit,
    onToggleProximityPopOut: (Boolean) -> Unit,
    onToggle3DFloatingArches: (Boolean) -> Unit,
    onToggle3DGyroParallax: (Boolean) -> Unit,
    onSelectDefaultStartReminder: (Int?) -> Unit,
    onSelectDefaultDeadlineReminder: (Int?) -> Unit,
    onSaveGithubRepo: (String) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onSaveUpdateMirror: (String) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onOpenAvailableUpdate: () -> Unit,
    onResetDemoData: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val waveColors = LocalWaveLineColors.current
    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    val canExactAlarm = remember { reminderScheduler.canScheduleExactAlarms() }
    var showResetConfirm by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        onShowMessage(if (granted) "已开启本地通知权限" else "未授予通知权限，可在系统设置中开启")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(waveColors.canvasBackgroundTop)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "美学与提醒",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "自定义曲线形态、主题配色、深色模式与定时推送",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Curve Style Gallery
        SettingsSectionCard(title = "曲线形态样式") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WaveCurveStyle.entries.forEach { style ->
                    val selected = preferences.curveStyle == style
                    Surface(
                        onClick = { onSelectCurveStyle(style) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.6.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .size(width = 60.dp, height = 28.dp)
                                ) {
                                    val midY = size.height * 0.5f
                                    val amp = size.height * 0.36f
                                    val path = Path()
                                    val samples = 40
                                    for (i in 0..samples) {
                                        val t = i.toFloat() / samples
                                        val x = t * size.width
                                        val y = midY + amp * WaveLayoutEngine.normalizedWaveFactor(t * 2.5, style)
                                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        brush = Brush.horizontalGradient(
                                            listOf(waveColors.waveBaseStart, waveColors.waveBaseEnd)
                                        ),
                                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    if (style == WaveCurveStyle.HORIZON_ARC) {
                                        val arch = Path().apply {
                                            moveTo(size.width * 0.2f, midY)
                                            quadraticTo(size.width * 0.5f, 1f, size.width * 0.8f, midY)
                                        }
                                        drawPath(
                                            path = arch,
                                            color = waveColors.startNodeColor,
                                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = style.shortDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "已启用",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Dark / Light / System mode selector
        SettingsSectionCard(title = "显示模式") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemeModeCard(
                    selected = preferences.themeMode == ThemeMode.SYSTEM,
                    label = ThemeMode.SYSTEM.label,
                    icon = Icons.Rounded.BrightnessAuto,
                    onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                    modifier = Modifier.weight(1f)
                )
                ThemeModeCard(
                    selected = preferences.themeMode == ThemeMode.LIGHT,
                    label = ThemeMode.LIGHT.label,
                    icon = Icons.Rounded.LightMode,
                    onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f)
                )
                ThemeModeCard(
                    selected = preferences.themeMode == ThemeMode.DARK,
                    label = ThemeMode.DARK.label,
                    icon = Icons.Rounded.DarkMode,
                    onClick = { onSelectThemeMode(ThemeMode.DARK) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Multi-theme palettes with mini wave preview
        SettingsSectionCard(title = "波浪主题配色") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppThemePalette.entries.forEach { palette ->
                    val selected = preferences.palette == palette
                    val swatches = ThemePalettes.previewSwatches(palette)

                    Surface(
                        onClick = { onSelectPalette(palette) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.8.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(swatches[0])
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                        val path = Path().apply {
                                            moveTo(0f, size.height * 0.55f)
                                            cubicTo(
                                                size.width * 0.25f, 0f,
                                                size.width * 0.55f, size.height,
                                                size.width, size.height * 0.42f
                                            )
                                        }
                                        drawPath(
                                            path = path,
                                            brush = Brush.horizontalGradient(listOf(swatches[1], swatches[2])),
                                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                        drawCircle(
                                            color = swatches[2],
                                            radius = 3.2.dp.toPx(),
                                            center = Offset(size.width * 0.28f, size.height * 0.26f)
                                        )
                                        drawCircle(
                                            color = swatches[3],
                                            radius = 3.2.dp.toPx(),
                                            center = Offset(size.width * 0.72f, size.height * 0.72f)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = palette.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = palette.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (selected) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "已启用",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Local Notification & Exact Alarm Settings
        SettingsSectionCard(title = "本地通知与定时提醒") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (hasNotificationPermission) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (hasNotificationPermission) waveColors.startNodeColor else waveColors.deadlineNodeColor
                        )
                        Column {
                            Text(
                                text = if (hasNotificationPermission) "通知权限已开启" else "通知权限未开启",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "用于发送开始前与截止前(DDL)本地推送",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("去授权")
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canExactAlarm) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Alarm, contentDescription = null, tint = waveColors.soonColor)
                            Column {
                                Text("精确闹钟提醒", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "开启后可在锁屏/休眠下准时触发 DDL 推送",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text("设置")
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "默认「开始时间」提醒：${UrgencyCalculator.formatReminderLead(preferences.defaultStartReminderMinutes)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = waveColors.startNodeColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UrgencyCalculator.reminderPresetOptions.forEach { (mins, label) ->
                            FilterChip(
                                selected = preferences.defaultStartReminderMinutes == mins,
                                onClick = { onSelectDefaultStartReminder(mins) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "默认「截止时间」提醒：${UrgencyCalculator.formatReminderLead(preferences.defaultDeadlineReminderMinutes)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = waveColors.deadlineNodeColor
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UrgencyCalculator.reminderPresetOptions.forEach { (mins, label) ->
                            FilterChip(
                                selected = preferences.defaultDeadlineReminderMinutes == mins,
                                onClick = { onSelectDefaultDeadlineReminder(mins) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (!NotificationHelper.hasNotificationPermission(context) &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val sent = NotificationHelper.showReminderNotification(
                                context = context,
                                taskId = 99999L,
                                kind = NotificationHelper.KIND_DEADLINE,
                                title = "曲流时间线测试提醒",
                                categoryName = "系统测试",
                                formattedTargetTime = UrgencyCalculator.formatFullDateTime(
                                    System.currentTimeMillis() + 15 * 60_000L
                                )
                            )
                            onShowMessage(if (sent) "已发送一条测试通知到状态栏" else "通知权限受限，无法发送")
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("发送测试通知")
                }
            }
        }

        // 5. Timeline preferences & Reset demo data
        SettingsSectionCard(title = "时间线偏好") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("时间线视图模式", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "支持自动横竖屏 2D 曲线，以及全新「浮光 3D」立体浮雕时间舞台",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TimelineOrientationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.orientationMode == mode,
                                onClick = { onSelectOrientationMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("2D 时间块随动弹出", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "开启后滑入焦点区自动弹出圆润卡片，画面更通透且解锁超宽缩放展桥",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.proximityPopOutCards,
                        onCheckedChange = onToggleProximityPopOut
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("3D 自适应玻璃光拱", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "根据焦点与缩放自适应升起 1–2 座不交叉透明 3D 彩虹拱桥（关闭则仅聚焦升起）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.show3DFloatingArches,
                        onCheckedChange = onToggle3DFloatingArches
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("3D 陀螺仪微视差", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "手持微倾感受 ±3.5° 立体景深视差，后台自动关闭零耗电",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.enable3DGyroParallax,
                        onCheckedChange = onToggle3DGyroParallax
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("节点分布方式", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "节奏分布：防重叠舒适阅读；真实刻度：按实际小时比例展开",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TimelineLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.layoutMode == mode,
                                onClick = { onSelectLayoutMode(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("时间线显示已完成节点", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "关闭后仅在曲线上保留未完成节点，已完成记录可在归档页查看",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.showCompletedOnTimeline,
                        onCheckedChange = onToggleShowCompleted
                    )
                }

                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("重置示例时间线数据")
                }
            }
        }

        // 6. GitHub Remote App Updates Section
        SettingsSectionCard(title = "版本与 GitHub 远程更新") {
            var repoInput by remember(preferences.githubRepo) { mutableStateOf(preferences.githubRepo) }
            var mirrorInput by remember(preferences.updateMirrorPrefix) { mutableStateOf(preferences.updateMirrorPrefix) }
            val isChecking = updateState is UpdateUiState.Checking
            val availableRelease = (updateState as? UpdateUiState.Available)?.release

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (availableRelease != null) Icons.Rounded.SystemUpdate else Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            tint = if (availableRelease != null) waveColors.startNodeColor else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "当前版本 v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when (updateState) {
                                    is UpdateUiState.Checking -> "正在连接 GitHub Releases..."
                                    is UpdateUiState.Available -> "发现新版本 v${updateState.release.versionName}，可立即升级"
                                    is UpdateUiState.UpToDate -> "已是最新正式版本"
                                    is UpdateUiState.Downloading -> "正在后台下载新版本安装包..."
                                    is UpdateUiState.ReadyToInstall -> "安装包已下载完成，点击安装"
                                    is UpdateUiState.Error -> updateState.message
                                    UpdateUiState.Idle -> "仓库源：${preferences.githubRepo}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (availableRelease != null) {
                                    waveColors.startNodeColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (availableRelease != null) onOpenAvailableUpdate() else onCheckUpdatesNow()
                        },
                        enabled = !isChecking && updateState !is UpdateUiState.Downloading,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(if (availableRelease != null) "去更新" else "检查更新")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("启动时自动检查更新", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "检测到 GitHub 新 Release 时自动弹窗提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.autoCheckUpdates,
                        onCheckedChange = onToggleAutoCheckUpdates
                    )
                }

                // Editable GitHub repository
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "GitHub 仓库（owner/repo）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            placeholder = { Text(GitHubUpdateManager.DEFAULT_REPO) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onSaveGithubRepo(repoInput) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("保存")
                        }
                    }
                }

                // Optional China download acceleration mirror
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "APK 下载通道（国内慢时可选加速镜像）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GitHubUpdateManager.MIRROR_PRESETS.forEach { (prefix, label) ->
                            FilterChip(
                                selected = preferences.updateMirrorPrefix.trim() == prefix,
                                onClick = {
                                    mirrorInput = prefix
                                    onSaveUpdateMirror(prefix)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = mirrorInput,
                            onValueChange = { mirrorInput = it },
                            placeholder = { Text("留空直连，或填镜像前缀如 https://gh-proxy.com/") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                onSaveUpdateMirror(mirrorInput)
                                onShowMessage(if (mirrorInput.isBlank()) "已切换为 GitHub 直连" else "已保存下载加速前缀")
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("应用")
                        }
                    }
                }

                Text(
                    text = "发版说明：每次在 github.com/${preferences.githubRepo}/releases 发布新版（Tag 如 v3.3.0 并附带 APK），所有用户打开或切回 App 时会自动弹出强制更新窗口要求升级；若某次仅需可选更新，在 Release 描述中加入 [可选更新] 即可允许跳过。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("重置示例数据？") },
            text = { Text("这将清空当前所有事项和自定义分类，并重新生成包含起止弧线、单点开始和紧急 DDL 的演示数据。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetDemoData()
                        showResetConfirm = false
                    }
                ) {
                    Text("确认重置", color = waveColors.overdueColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = waveColors.cardSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, waveColors.cardBorder)
        ) {
            Box(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ThemeModeCard(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
        ),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
