package com.waveline.timeline.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.TimelineOrientationMode
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.ui.components.SimultaneousClusterSheet
import com.waveline.timeline.ui.components.Spatial3DTimelineView
import com.waveline.timeline.ui.components.VerticalWaveTimelineView
import com.waveline.timeline.ui.components.WaveTimelineView
import com.waveline.timeline.ui.state.TimelineUiState
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import kotlinx.coroutines.flow.SharedFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TimelineScreen(
    uiState: TimelineUiState,
    isDeviceLandscape: Boolean,
    dismissPanelsSignal: Int,
    scrollToNowSignal: SharedFlow<Unit>,
    scrollToXSignal: SharedFlow<Float>,
    onSelectCategory: (Long?) -> Unit,
    onToggleIsolateCategory: (Boolean) -> Unit,
    onSelectCurveStyle: (WaveCurveStyle) -> Unit,
    onSelectOrientationMode: (TimelineOrientationMode) -> Unit,
    onToggleLayoutMode: (TimelineLayoutMode) -> Unit,
    onSelectTimeScale: (TimeScale) -> Unit,
    onToggleShowCompleted: (Boolean) -> Unit,
    onScrollToNow: () -> Unit,
    onJumpToNode: (Float, Long?) -> Unit,
    onOpenTaskDetail: (Long) -> Unit,
    onToggleFocusTask: (Long) -> Unit,
    onClearFocusTask: () -> Unit,
    onToggleTaskComplete: (Long, Boolean) -> Unit,
    onAddNewTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val prefs = uiState.preferences

    var showStylePicker by remember { mutableStateOf(false) }
    var showViewControls by remember { mutableStateOf(false) }
    var activeClusterMinuteBucket by remember { mutableStateOf<Long?>(null) }

    val dismissPanels = {
        showStylePicker = false
        showViewControls = false
    }
    val hasOpenPanel by rememberUpdatedState(showStylePicker || showViewControls)
    val latestDismissPanels by rememberUpdatedState(dismissPanels)

    // Auto-retract open Curve Style / View panels when user interacts with bottom dock, FAB, etc.
    LaunchedEffect(dismissPanelsSignal) {
        if (dismissPanelsSignal > 0) {
            dismissPanels()
        }
    }

    BackHandler(enabled = showStylePicker || showViewControls) {
        dismissPanels()
    }

    val activeStageMode = when (prefs.orientationMode) {
        TimelineOrientationMode.SPATIAL_3D -> 0
        TimelineOrientationMode.VERTICAL -> 1
        TimelineOrientationMode.HORIZONTAL -> 2
        TimelineOrientationMode.AUTO -> if (isDeviceLandscape) 2 else 1
    }

    val todayShort = remember(uiState.nowMillis) {
        val z = Instant.ofEpochMilli(uiState.nowMillis).atZone(ZoneId.systemDefault())
        z.format(DateTimeFormatter.ofPattern("M/d", Locale.CHINA))
    }

    val activeClusterColumn = remember(activeClusterMinuteBucket, uiState.layout.timeColumns) {
        val targetBucket = activeClusterMinuteBucket ?: return@remember null
        uiState.layout.timeColumns.firstOrNull {
            Math.floorDiv(it.timestampMillis, 60_000L) == targetBucket && it.nodes.size >= 2
        }
    }
    LaunchedEffect(activeClusterColumn) {
        if (activeClusterMinuteBucket != null && activeClusterColumn == null) {
            activeClusterMinuteBucket = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(waveColors.canvasBackgroundTop)
            .statusBarsPadding()
    ) {
        // 1. Adaptive Top Bar (Steady height — floating dropdown panels below never cause layout jump!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isDeviceLandscape) 10.dp else 16.dp,
                    vertical = if (isDeviceLandscape) 4.dp else 5.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isDeviceLandscape) 4.dp else 5.dp)
        ) {
            if (isDeviceLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                if (hasOpenPanel) latestDismissPanels()
                            }
                        }
                    ) {
                        Text(
                            text = "曲流",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (uiState.stats.overdueCount > 0) {
                            TinyAlertBadge("逾期 ${uiState.stats.overdueCount}", waveColors.overdueColor)
                        } else if (uiState.stats.urgentCount > 0) {
                            TinyAlertBadge("紧急 ${uiState.stats.urgentCount}", waveColors.deadlineNodeColor)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    if (hasOpenPanel) latestDismissPanels()
                                }
                            }
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialCategoryTab(
                            selected = uiState.selectedCategoryId == null,
                            label = "全部",
                            dotColor = MaterialTheme.colorScheme.primary,
                            onClick = {
                                dismissPanels()
                                onSelectCategory(null)
                            }
                        )
                        uiState.categories.forEach { category ->
                            EditorialCategoryTab(
                                selected = uiState.selectedCategoryId == category.id,
                                label = category.name,
                                dotColor = Color(category.colorHex),
                                onClick = {
                                    dismissPanels()
                                    onSelectCategory(category.id)
                                }
                            )
                        }
                    }

                    TopActionPillGroup(
                        curveStyle = prefs.curveStyle,
                        showStylePicker = showStylePicker,
                        showViewControls = showViewControls,
                        onToggleStylePicker = {
                            showStylePicker = !showStylePicker
                            if (showStylePicker) showViewControls = false
                        },
                        onScrollToNow = {
                            dismissPanels()
                            onScrollToNow()
                        },
                        onToggleViewControls = {
                            showViewControls = !showViewControls
                            if (showViewControls) showStylePicker = false
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    if (hasOpenPanel) latestDismissPanels()
                                }
                            }
                    ) {
                        Text(
                            text = "曲流",
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = todayShort,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.stats.overdueCount > 0) {
                            TinyAlertBadge("逾期 ${uiState.stats.overdueCount}", waveColors.overdueColor)
                        } else if (uiState.stats.urgentCount > 0) {
                            TinyAlertBadge("紧急 ${uiState.stats.urgentCount}", waveColors.deadlineNodeColor)
                        } else if (uiState.stats.inProgressCount > 0) {
                            TinyAlertBadge("进行中 ${uiState.stats.inProgressCount}", waveColors.inProgressColor)
                        }
                    }

                    TopActionPillGroup(
                        curveStyle = prefs.curveStyle,
                        showStylePicker = showStylePicker,
                        showViewControls = showViewControls,
                        onToggleStylePicker = {
                            showStylePicker = !showStylePicker
                            if (showStylePicker) showViewControls = false
                        },
                        onScrollToNow = {
                            dismissPanels()
                            onScrollToNow()
                        },
                        onToggleViewControls = {
                            showViewControls = !showViewControls
                            if (showViewControls) showStylePicker = false
                        }
                    )
                }

                // Portrait borderless category rail (auto-retract panels on touch/scroll/select)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                if (hasOpenPanel) latestDismissPanels()
                            }
                        }
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialCategoryTab(
                        selected = uiState.selectedCategoryId == null,
                        label = "全部",
                        dotColor = MaterialTheme.colorScheme.primary,
                        onClick = {
                            dismissPanels()
                            onSelectCategory(null)
                        }
                    )
                    uiState.categories.forEach { category ->
                        EditorialCategoryTab(
                            selected = uiState.selectedCategoryId == category.id,
                            label = category.name,
                            dotColor = Color(category.colorHex),
                            onClick = {
                                dismissPanels()
                                onSelectCategory(category.id)
                            }
                        )
                    }
                    if (uiState.selectedCategoryId != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            onClick = {
                                dismissPanels()
                                onToggleIsolateCategory(!prefs.filterIsolateCategory)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FilterAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (prefs.filterIsolateCategory) "仅看此类" else "高亮此类",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Main Stage Box: Floating Settings Panels live ABOVE the timeline without causing vertical reflow!
        //    Touching, scrolling, pinching, or tapping ANYWHERE on the timeline immediately auto-retracts the panel
        //    on PointerEventPass.Initial WITHOUT blocking or stealing the scroll/tap gesture!
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (hasOpenPanel) latestDismissPanels()
                        }
                    }
            ) {
                // Sleek Single-Row Long-Horizon Capsule Strip (compact ~34dp height)
                val activeLongSpans = remember(uiState.layout.spanArcs) {
                    uiState.layout.spanArcs.filter { it.isLongSpan && !it.isCompleted }
                }
                AnimatedVisibility(visible = activeLongSpans.isNotEmpty() && !isDeviceLandscape) {
                    LongSpanHorizonStrip(
                        longSpans = activeLongSpans,
                        nowMillis = uiState.nowMillis,
                        focusedTaskId = uiState.focusedTaskId,
                        onJumpStart = { arc ->
                            dismissPanels()
                            onJumpToNode(arc.startXDp, arc.taskId)
                        },
                        onJumpEnd = { arc ->
                            dismissPanels()
                            onJumpToNode(arc.endXDp, arc.taskId)
                        },
                        onOpenDetail = { id ->
                            dismissPanels()
                            onOpenTaskDetail(id)
                        }
                    )
                }

                // Focused task indicator banner
                AnimatedVisibility(visible = uiState.focusedTaskId != null) {
                    val focusedTitle = uiState.allTimelineTasks
                        .firstOrNull { it.task.id == uiState.focusedTaskId }
                        ?.task?.title
                        ?: "已选事项"

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                dismissPanels()
                                onClearFocusTask()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "聚焦星桥：「$focusedTitle」 · 点击恢复全局",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "退出聚焦",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Kinetic Wave Stage
                if (uiState.layout.nodes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Waves,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (uiState.selectedCategoryId != null) {
                                    "该分类下暂无显示的时间节点"
                                } else {
                                    "在波浪曲线上种下第一个节点"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "支持单独记录开始时间、单独记录截止 DDL，或同时设置起止时间自动生成彩色连接弧。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    dismissPanels()
                                    onAddNewTask()
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("记录时间节点")
                            }
                        }
                    }
                } else {
                    AnimatedContent(
                        targetState = activeStageMode,
                        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                        label = "timeline_axis_switch",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) { stageMode ->
                        when (stageMode) {
                            0 -> Spatial3DTimelineView(
                                layout = uiState.layout,
                                curveStyle = prefs.curveStyle,
                                nowMillis = uiState.nowMillis,
                                focusedTaskId = uiState.focusedTaskId,
                                scrollToNowSignal = scrollToNowSignal,
                                scrollToXSignal = scrollToXSignal,
                                onNodeClick = onOpenTaskDetail,
                                onNodeFocusToggle = onToggleFocusTask,
                                onJumpToNode = onJumpToNode,
                                onToggleComplete = onToggleTaskComplete,
                                onOpenSimultaneousCluster = { col ->
                                    activeClusterMinuteBucket = Math.floorDiv(col.timestampMillis, 60_000L)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            1 -> VerticalWaveTimelineView(
                                layout = uiState.layout,
                                curveStyle = prefs.curveStyle,
                                nowMillis = uiState.nowMillis,
                                focusedTaskId = uiState.focusedTaskId,
                                scrollToNowSignal = scrollToNowSignal,
                                scrollToXSignal = scrollToXSignal,
                                onNodeClick = onOpenTaskDetail,
                                onNodeFocusToggle = onToggleFocusTask,
                                onJumpToNode = onJumpToNode,
                                onToggleComplete = onToggleTaskComplete,
                                onOpenSimultaneousCluster = { col ->
                                    activeClusterMinuteBucket = Math.floorDiv(col.timestampMillis, 60_000L)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> WaveTimelineView(
                                layout = uiState.layout,
                                curveStyle = prefs.curveStyle,
                                nowMillis = uiState.nowMillis,
                                focusedTaskId = uiState.focusedTaskId,
                                scrollToNowSignal = scrollToNowSignal,
                                scrollToXSignal = scrollToXSignal,
                                onNodeClick = onOpenTaskDetail,
                                onNodeFocusToggle = onToggleFocusTask,
                                onJumpToNode = onJumpToNode,
                                onToggleComplete = onToggleTaskComplete,
                                onOpenSimultaneousCluster = { col ->
                                    activeClusterMinuteBucket = Math.floorDiv(col.timestampMillis, 60_000L)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // Floating Glass Overlay: 5-Style Curve Gallery (auto-retracts on ANY outside touch/scroll!)
            androidx.compose.animation.AnimatedVisibility(
                visible = showStylePicker,
                enter = slideInVertically(tween(200)) { -it / 3 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(130)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = if (isDeviceLandscape) 10.dp else 14.dp, vertical = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = waveColors.cardSurface.copy(alpha = 0.97f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, waveColors.cardBorder.copy(alpha = 0.90f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "切换曲线形态（滑动下方时间线自动收起）",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "完成",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { dismissPanels() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WaveCurveStyle.entries.forEach { style ->
                                CurveStylePreviewChip(
                                    style = style,
                                    selected = prefs.curveStyle == style,
                                    onClick = { onSelectCurveStyle(style) }
                                )
                            }
                        }
                    }
                }
            }

            // Floating Glass Overlay: View Controls (auto-retracts on ANY outside touch/scroll!)
            androidx.compose.animation.AnimatedVisibility(
                visible = showViewControls,
                enter = slideInVertically(tween(200)) { -it / 3 } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(130)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = if (isDeviceLandscape) 10.dp else 14.dp, vertical = 4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = waveColors.cardSurface.copy(alpha = 0.97f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, waveColors.cardBorder.copy(alpha = 0.90f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "视图设置（滑动下方时间线自动收起）",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "完成",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { dismissPanels() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Orientation / Spatial Mode Selector: 3D 星河 / 2D 自动 / 2D 竖向 / 2D 横向
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TimelineOrientationMode.entries.forEach { mode ->
                                val selected = prefs.orientationMode == mode
                                val icon = when (mode) {
                                    TimelineOrientationMode.SPATIAL_3D -> Icons.Rounded.ViewInAr
                                    TimelineOrientationMode.AUTO -> Icons.Rounded.ScreenRotation
                                    TimelineOrientationMode.VERTICAL -> Icons.Rounded.StayCurrentPortrait
                                    TimelineOrientationMode.HORIZONTAL -> Icons.Rounded.StayCurrentLandscape
                                }
                                Surface(
                                    onClick = { onSelectOrientationMode(mode) },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = mode.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = { onToggleShowCompleted(!prefs.showCompletedOnTimeline) },
                                shape = RoundedCornerShape(11.dp),
                                color = if (prefs.showCompletedOnTimeline) {
                                    waveColors.startNodeColor.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (prefs.showCompletedOnTimeline) waveColors.startNodeColor else Color.Transparent
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = if (prefs.showCompletedOnTimeline) waveColors.startNodeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (prefs.showCompletedOnTimeline) "已完成：显示" else "已完成：隐藏",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (prefs.showCompletedOnTimeline) waveColors.startNodeColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            val isProportional = prefs.layoutMode == TimelineLayoutMode.PROPORTIONAL
                            Surface(
                                onClick = {
                                    onToggleLayoutMode(
                                        if (isProportional) TimelineLayoutMode.PEAK_TROUGH
                                        else TimelineLayoutMode.PROPORTIONAL
                                    )
                                },
                                shape = RoundedCornerShape(11.dp),
                                color = if (isProportional) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isProportional) MaterialTheme.colorScheme.primary else Color.Transparent
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Straighten,
                                        contentDescription = null,
                                        tint = if (isProportional) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "排布：${prefs.layoutMode.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isProportional) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = prefs.layoutMode == TimelineLayoutMode.PROPORTIONAL) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "刻度比例：",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TimeScale.entries.forEach { scale ->
                                    val selected = prefs.timeScale == scale
                                    Surface(
                                        onClick = { onSelectTimeScale(scale) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = scale.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Simultaneous Moment Sheet for viewing/managing 2+ events occurring at the exact same time
    activeClusterColumn?.let { col ->
        SimultaneousClusterSheet(
            column = col,
            nowMillis = uiState.nowMillis,
            focusedTaskId = uiState.focusedTaskId,
            onDismiss = { activeClusterMinuteBucket = null },
            onOpenTaskDetail = onOpenTaskDetail,
            onFocusTask = onToggleFocusTask,
            onToggleComplete = onToggleTaskComplete
        )
    }
}

@Composable
private fun TopActionPillGroup(
    curveStyle: WaveCurveStyle,
    showStylePicker: Boolean,
    showViewControls: Boolean,
    onToggleStylePicker: () -> Unit,
    onScrollToNow: () -> Unit,
    onToggleViewControls: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            onClick = onToggleStylePicker,
            shape = RoundedCornerShape(999.dp),
            color = if (showStylePicker) waveColors.dockSurface else waveColors.cardSurface.copy(alpha = 0.88f),
            border = BorderStroke(
                1.dp,
                if (showStylePicker) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else waveColors.cardBorder.copy(alpha = 0.8f)
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                MiniCurveGlyph(
                    style = curveStyle,
                    color = if (showStylePicker) waveColors.dockActionBg else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = curveStyle.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (showStylePicker) waveColors.dockActiveFg else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Surface(
            onClick = onScrollToNow,
            shape = RoundedCornerShape(999.dp),
            color = waveColors.nowBeaconColor.copy(alpha = 0.12f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "回到此刻",
                    tint = waveColors.nowBeaconColor,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "此刻",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = waveColors.nowBeaconColor
                )
            }
        }

        Surface(
            onClick = onToggleViewControls,
            shape = RoundedCornerShape(999.dp),
            color = if (showViewControls) waveColors.dockSurface else waveColors.cardSurface.copy(alpha = 0.88f),
            border = BorderStroke(
                1.dp,
                if (showViewControls) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else waveColors.cardBorder.copy(alpha = 0.8f)
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "视图控制",
                    tint = if (showViewControls) waveColors.dockActiveFg else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "视图",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (showViewControls) waveColors.dockActiveFg else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MiniCurveGlyph(
    style: WaveCurveStyle,
    color: Color
) {
    Canvas(modifier = Modifier.size(width = 16.dp, height = 9.dp)) {
        val midY = size.height * 0.5f
        val amp = size.height * 0.42f
        val path = Path()
        val samples = 18
        for (i in 0..samples) {
            val t = i.toFloat() / samples
            val x = t * size.width
            val y = midY + amp * WaveLayoutEngine.normalizedWaveFactor(t * 2.0, style)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun CurveStylePreviewChip(
    style: WaveCurveStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val primary = MaterialTheme.colorScheme.primary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) primary else waveColors.cardBorder
        )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .width(78.dp)
                .padding(horizontal = 7.dp, vertical = 6.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
            ) {
                val midY = size.height * 0.5f
                val amp = size.height * 0.36f
                val path = Path()
                val samples = 36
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
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                if (style == WaveCurveStyle.HORIZON_ARC) {
                    val arch = Path().apply {
                        moveTo(size.width * 0.2f, midY)
                        quadraticTo(size.width * 0.5f, 1f, size.width * 0.8f, midY)
                    }
                    drawPath(
                        path = arch,
                        color = waveColors.startNodeColor,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
            Text(
                text = style.displayName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EditorialCategoryTab(
    selected: Boolean,
    label: String,
    dotColor: Color,
    onClick: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) waveColors.dockSurface else Color.Transparent,
        animationSpec = tween(200),
        label = "cat_tab_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) waveColors.dockActiveFg else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "cat_tab_fg"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }
    }
}

/**
 * Sleek Single-Row Long-Horizon Capsule Strip (~34dp tall — saves +20dp vertical canvas height!)
 */
@Composable
private fun LongSpanHorizonStrip(
    longSpans: List<WaveSpanArcLayout>,
    nowMillis: Long,
    focusedTaskId: Long?,
    onJumpStart: (WaveSpanArcLayout) -> Unit,
    onJumpEnd: (WaveSpanArcLayout) -> Unit,
    onOpenDetail: (Long) -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "长周期",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        longSpans.forEach { arc ->
            val catColor = Color(arc.categoryColorHex)
            val isFocused = focusedTaskId == arc.taskId
            val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: nowMillis
            val remainingLabel = UrgencyCalculator.formatCountdown(
                targetMillis = deadlineMillis,
                nowMillis = nowMillis,
                nodeType = TimelineNodeType.DEADLINE,
                isCompleted = arc.isCompleted
            )

            Surface(
                onClick = { onOpenDetail(arc.taskId) },
                shape = RoundedCornerShape(999.dp),
                color = if (isFocused) catColor.copy(alpha = 0.16f) else waveColors.cardSurface.copy(alpha = 0.88f),
                border = BorderStroke(
                    width = if (isFocused) 1.3.dp else 0.85.dp,
                    color = if (isFocused) catColor else catColor.copy(alpha = 0.34f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(catColor)
                    )
                    Text(
                        text = arc.taskWithDetails.task.title,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 78.dp)
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (arc.isInProgress) arc.progressFraction.coerceAtLeast(0.05f)
                            else arc.progressFraction
                        },
                        color = catColor,
                        trackColor = catColor.copy(alpha = 0.18f),
                        modifier = Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Text(
                        text = remainingLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = catColor,
                        maxLines = 1
                    )
                    Surface(
                        onClick = { onJumpStart(arc) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.startNodeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "起点",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = waveColors.startNodeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                    Surface(
                        onClick = { onJumpEnd(arc) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.deadlineNodeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "截止",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = waveColors.deadlineNodeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TinyAlertBadge(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}
