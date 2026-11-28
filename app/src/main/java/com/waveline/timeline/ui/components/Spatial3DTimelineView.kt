package com.waveline.timeline.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.waveline.timeline.domain.layout.Camera3DPreset
import com.waveline.timeline.domain.layout.Camera3DProjection
import com.waveline.timeline.domain.layout.Camera3DState
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.ProjectedPoint
import com.waveline.timeline.domain.layout.Spatial3DEngine
import com.waveline.timeline.domain.layout.Spatial3DSpanSpec
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.Vec3
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.WaveLineExtraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val S3D_MIN_ZOOM = 0.62f
private const val S3D_MAX_ZOOM = 1.75f
private const val S3D_MAX_YAW = 40f
private const val S3D_MAX_PITCH = 14f

@Immutable
private sealed interface Spatial3DColumnUiModel {
    val key: String
    val columnIndex: Int

    @Immutable
    data class Single(
        override val key: String,
        override val columnIndex: Int,
        val taskId: Long,
        val title: String,
        val timeClockOnly: String,
        val shortTypeLabel: String,
        val countdownText: String,
        val categoryName: String?,
        val categoryColorArgb: Long,
        val isStart: Boolean,
        val isPaired: Boolean,
        val isCompleted: Boolean,
        val isDimmed: Boolean,
        val urgency: TaskUrgency,
        val completedSubtasks: Int,
        val totalSubtasks: Int,
        val isFocused: Boolean
    ) : Spatial3DColumnUiModel

    @Immutable
    data class Group(
        override val key: String,
        override val columnIndex: Int,
        val clockOnly: String,
        val totalNodeCount: Int,
        val allDimmed: Boolean,
        val anyFocused: Boolean,
        val rows: List<GroupRow>
    ) : Spatial3DColumnUiModel

    @Immutable
    data class GroupRow(
        val taskId: Long,
        val title: String,
        val shortTypeLabel: String,
        val countdownText: String,
        val categoryName: String?,
        val categoryColorArgb: Long,
        val isStart: Boolean,
        val isCompleted: Boolean,
        val isDimmed: Boolean
    )
}

private data class StarDust3D(
    val nx: Float,
    val ny: Float,
    val depth: Float,
    val radiusDp: Float,
    val alpha: Float
)

private data class ProjectedSpan3D(
    val spec: Spatial3DSpanSpec,
    val centerCamZ: Float,
    val hitPts: List<ProjectedPoint>
)

/**
 * WaveLine v7.1.0 — 120fps Architectural 3D Glass Relief Timeline.
 *
 * Clean dual-zone 3D stage built specifically for smartphone ergonomics:
 * - Left ~44%: Pure unobstructed 3D luminous timeline sculpture stage.
 *   • In `山峦峰`/`潮汐波`/`丝带阶`/`节拍脉`: pure 3D Z-depth extruded layered wave ribbons (max 3 layers +
 *     subtle translucent glass ribbon walls + C2 endpoint turnouts — ZERO random sky hoops!).
 *   • In `星桥轨`: sleek straight 3D glass spine + multi-plane 3D Rainbow Star Bridges (`z = -24, 0, +28dp`),
 *     strictly <= 2 inner layers per depth plane & 0 crossings!
 *   • Long-span tasks float on a dedicated foreground outer 3D Z-rail with one-tap jump pills (0 crossings).
 * - Right ~54%: Wide, crisp, ZERO-overlap 3D floating pebble-capsule cards (~195dp+ wide, full Chinese legibility)
 *   connected straight left by clean horizontal 3D light beams (0 spiderweb crossings).
 * - Gestures: Direction-locked 1-finger vertical = smooth inertial chronological scroll; 1-finger horizontal =
 *   free 3D yaw orbit (`-40°..+40°`); 2-finger pinch = zoom; 2-finger vertical = subtle pitch tilt;
 *   bottom-left presets (`立体` / `侧翼` / `平视`) + compass reset.
 */
@Composable
fun Spatial3DTimelineView(
    layout: WaveTimelineLayout,
    curveStyle: WaveCurveStyle,
    nowMillis: Long,
    focusedTaskId: Long?,
    scrollToNowSignal: SharedFlow<Unit>,
    scrollToXSignal: SharedFlow<Float>,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onJumpToNode: (Float, Long?) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenSimultaneousCluster: (TimeColumnLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val density = LocalDensity.current
    val densityPx = density.density
    val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    // Smooth curve-style morphing in 3D space across all 5 styles
    var previousStyle by remember { mutableStateOf(curveStyle) }
    var activeStyle by remember { mutableStateOf(curveStyle) }
    val styleMorphAnim = remember { Animatable(1f) }
    LaunchedEffect(curveStyle) {
        if (curveStyle != activeStyle) {
            previousStyle = activeStyle
            activeStyle = curveStyle
            styleMorphAnim.snapTo(0f)
            styleMorphAnim.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
    }
    val morphProgress = styleMorphAnim.value
    val horizonArchFactor = remember(previousStyle, activeStyle, morphProgress) {
        val prevH = if (previousStyle == WaveCurveStyle.HORIZON_ARC) 1f else 0f
        val curH = if (activeStyle == WaveCurveStyle.HORIZON_ARC) 1f else 0f
        prevH + (curH - prevH) * morphProgress
    }

    val infiniteTransition = rememberInfiniteTransition(label = "spatial3d_relief_ambient")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "s3d_pulse"
    )
    val flowPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "s3d_flow"
    )

    val timeColumns = remember(layout) {
        layout.timeColumns.ifEmpty {
            layout.nodes.mapIndexed { idx, n -> TimeColumnLayout(idx, n.timestampMillis, n.xDp, listOf(n)) }
        }
    }
    val nodesByTaskAndType = remember(layout.nodes) {
        layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
    val nowMinuteBucket = nowMillis / 60_000L
    val nowClockText = remember(nowMinuteBucket) {
        Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFormatter)
    }
    val todayDate = remember(nowMinuteBucket) {
        Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
    }
    val isNewDayFlags = remember(timeColumns, zoneId) {
        var lastDate: LocalDate? = null
        timeColumns.map { col ->
            val d = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).toLocalDate()
            val isNew = d != lastDate
            lastDate = d
            isNew
        }
    }
    val dayLabelsByColIdx = remember(timeColumns, isNewDayFlags, todayDate, zoneId) {
        val map = LinkedHashMap<Int, Pair<String, Boolean>>()
        timeColumns.forEachIndexed { idx, col ->
            if (isNewDayFlags[idx]) {
                val d = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).toLocalDate()
                map[idx] = UrgencyCalculator.formatDayBadge(d, todayDate) to (d == todayDate)
            }
        }
        map
    }

    // Card height budgeting (identical generous non-clipping heights as vertical mode!)
    val singleCardHeightDp = (72f * fontScaleFactor).dp
    val groupHeaderHeightDp = (22f * fontScaleFactor).dp
    val groupRowHeightDp = (40f * fontScaleFactor).dp
    val groupFooterHeightDp = (22f * fontScaleFactor).dp
    fun columnCardHeightDp(col: TimeColumnLayout): Dp = if (col.nodes.size == 1) {
        singleCardHeightDp
    } else {
        val visibleRows = min(col.nodes.size, 3)
        val extraFooter = if (col.nodes.size > 3) groupFooterHeightDp else 0.dp
        groupHeaderHeightDp + groupRowHeightDp * visibleRows + extraFooter + 12.dp
    }
    val columnHeightsPx = remember(timeColumns, fontScaleFactor, density) {
        timeColumns.map { with(density) { columnCardHeightDp(it).toPx() } }
    }

    // Build @Immutable UI models once per task/minute update (ZERO camera/scroll dependency!)
    val columnUiModels = remember(timeColumns, nowMinuteBucket, focusedTaskId) {
        timeColumns.mapIndexed { idx, col ->
            if (col.nodes.size == 1) {
                val n = col.nodes.first()
                val t = n.taskWithDetails.task
                val c = n.taskWithDetails.category
                Spatial3DColumnUiModel.Single(
                    key = n.nodeKey,
                    columnIndex = idx,
                    taskId = t.id,
                    title = t.title,
                    timeClockOnly = Instant.ofEpochMilli(n.timestampMillis).atZone(zoneId).format(clockFormatter),
                    shortTypeLabel = n.nodeType.shortLabel,
                    countdownText = UrgencyCalculator.formatCountdown(n.timestampMillis, nowMillis, n.nodeType, t.isCompleted),
                    categoryName = c?.name,
                    categoryColorArgb = c?.colorHex ?: 0xFF38BDF8L,
                    isStart = n.nodeType == TimelineNodeType.START,
                    isPaired = n.isPaired,
                    isCompleted = t.isCompleted,
                    isDimmed = n.isDimmed,
                    urgency = n.urgency,
                    completedSubtasks = n.taskWithDetails.completedSubtaskCount,
                    totalSubtasks = n.taskWithDetails.totalSubtaskCount,
                    isFocused = focusedTaskId == t.id
                )
            } else {
                Spatial3DColumnUiModel.Group(
                    key = "s3d_grp_${col.columnIndex}_${col.timestampMillis}",
                    columnIndex = idx,
                    clockOnly = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter),
                    totalNodeCount = col.nodes.size,
                    allDimmed = col.nodes.all { it.isDimmed },
                    anyFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId },
                    rows = col.nodes.take(3).map { n ->
                        val t = n.taskWithDetails.task
                        val c = n.taskWithDetails.category
                        Spatial3DColumnUiModel.GroupRow(
                            taskId = t.id,
                            title = t.title,
                            shortTypeLabel = n.nodeType.shortLabel,
                            countdownText = UrgencyCalculator.formatCountdown(n.timestampMillis, nowMillis, n.nodeType, t.isCompleted),
                            categoryName = c?.name,
                            categoryColorArgb = c?.colorHex ?: 0xFF38BDF8L,
                            isStart = n.nodeType == TimelineNodeType.START,
                            isCompleted = t.isCompleted,
                            isDimmed = n.isDimmed
                        )
                    }
                )
            }
        }
    }

    // Subtle cosmic star dust (minimal & serene)
    val starField = remember {
        List(36) { i ->
            val s1 = sin(i * 12.9898 + 4.1414) * 43758.5453
            val s2 = sin(i * 78.233 + 1.618) * 19283.719
            val s3 = sin(i * 39.425 + 9.21) * 8491.32
            val fx = (s1 - kotlin.math.floor(s1)).toFloat()
            val fy = (s2 - kotlin.math.floor(s2)).toFloat()
            val fz = (s3 - kotlin.math.floor(s3)).toFloat()
            StarDust3D(fx, fy, 0.25f + fz * 0.75f, 0.75f + fz * 1.15f, 0.14f + fz * 0.28f)
        }
    }

    val countTextStyle = remember(waveColors.waveBaseStart) {
        TextStyle(
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            color = waveColors.waveBaseStart
        )
    }
    val dayTextStyle = remember {
        TextStyle(fontSize = 9.5.sp, lineHeight = 11.5.sp, fontWeight = FontWeight.Bold)
    }
    val nowTextStyle = remember {
        TextStyle(fontSize = 9.5.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
    val clusterCountLayouts = remember(timeColumns, countTextStyle, textMeasurer) {
        val map = HashMap<Int, TextLayoutResult>()
        timeColumns.forEach { col ->
            if (col.nodes.size >= 3 && !map.containsKey(col.nodes.size)) {
                map[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", countTextStyle)
            }
        }
        map
    }
    val dayBadgeLayouts = remember(dayLabelsByColIdx, dayTextStyle, textMeasurer) {
        dayLabelsByColIdx.mapValues { (_, pair) -> pair to textMeasurer.measure(pair.first, dayTextStyle) }
    }
    val nowBadgeLayout = remember(nowClockText, nowTextStyle, textMeasurer) {
        textMeasurer.measure("此刻 $nowClockText", nowTextStyle)
    }

    // 3D Camera & Smooth Inertial Scroll State
    var activePreset by remember { mutableStateOf(Camera3DPreset.SCULPTED) }
    val scrollYAnim = remember { Animatable(0f) }
    val yawAnim = remember { Animatable(Camera3DPreset.SCULPTED.yawDeg) }
    val pitchAnim = remember { Animatable(Camera3DPreset.SCULPTED.pitchDeg) }
    val focalAnim = remember { Animatable(Camera3DPreset.SCULPTED.focalFactor) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var hasAutoCenteredNow by remember { mutableStateOf(false) }
    var presetFlyJob by remember { mutableStateOf<Job?>(null) }
    var scrollFlingJob by remember { mutableStateOf<Job?>(null) }

    fun flyToPreset(preset: Camera3DPreset) {
        activePreset = preset
        presetFlyJob?.cancel()
        presetFlyJob = coroutineScope.launch {
            val spec = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            launch { yawAnim.animateTo(preset.yawDeg, spec) }
            launch { pitchAnim.animateTo(preset.pitchDeg, spec) }
            launch { focalAnim.animateTo(preset.focalFactor, spec) }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(320f)
        val isDarkCanvas = waveColors.canvasBackgroundTop.luminance() < 0.45f

        // Dual-Zone Architectural Stage Proportions:
        // Left ~44%: Unobstructed 3D Architectural Glass Stage (3 disjoint Z-depth corridors + long outer rail);
        // Right ~54%: Wide crisp 3D Floating Card Gallery!
        val spineAnchorScreenX = (viewportWidthPx * 0.39f).coerceIn(124f * densityPx, 176f * densityPx)
        val waveAmpXPx = (spineAnchorScreenX * 0.145f).coerceIn(11f * densityPx, 20f * densityPx)
        val cardLeftScreenX = spineAnchorScreenX + waveAmpXPx + 18f * densityPx
        val cardRightMarginPx = 11f * densityPx
        val cardWidthPx = (viewportWidthPx - cardLeftScreenX - cardRightMarginPx).coerceAtLeast(166f * densityPx)
        val cardWidthDp = with(density) { cardWidthPx.toDp() }
        val maxLeftArchPx = (spineAnchorScreenX - waveAmpXPx - 14f * densityPx).coerceIn(58f * densityPx, 112f * densityPx)

        // Vertical chronological flow spacing (GUARANTEED 0 card overlap!)
        val verticalScaleRatio = 0.78f * zoomScale
        val topFloorPx = 30f * densityPx
        val dayHeaderBandPx = (28f * fontScaleFactor) * densityPx
        val minCardGapPx = 10f * densityPx
        val startOffsetY = topFloorPx + dayHeaderBandPx + with(density) { singleCardHeightDp.toPx() * 0.5f }
        val halfWaveY = layout.halfWaveLengthDp * verticalScaleRatio * densityPx

        fun rawMapY(xDp: Float): Float =
            startOffsetY + (xDp - layout.startOffsetDp) * verticalScaleRatio * densityPx

        val flowResolution = remember(timeColumns, columnHeightsPx, isNewDayFlags, zoomScale, densityPx, fontScaleFactor) {
            StarBridgeGeometry.resolveVerticalColumnYs(
                rawColumnYs = timeColumns.map { rawMapY(it.xDp) },
                columnHeightsPx = columnHeightsPx,
                isNewDayFlags = isNewDayFlags,
                dayHeaderBandPx = dayHeaderBandPx,
                minCardGapPx = minCardGapPx,
                topFloorPx = topFloorPx
            )
        }
        val columnYs = flowResolution.columnYs

        fun mapResolvedY(xDp: Float): Float {
            if (timeColumns.isEmpty()) return rawMapY(xDp)
            val firstCol = timeColumns.first()
            if (xDp <= firstCol.xDp) {
                return (columnYs.first() - (firstCol.xDp - xDp) * verticalScaleRatio * densityPx)
                    .coerceAtLeast(22f * densityPx)
            }
            val lastIdx = timeColumns.lastIndex
            val lastCol = timeColumns[lastIdx]
            if (xDp >= lastCol.xDp) {
                return columnYs[lastIdx] + (xDp - lastCol.xDp) * verticalScaleRatio * densityPx
            }
            for (i in 0 until lastIdx) {
                val c0 = timeColumns[i]
                val c1 = timeColumns[i + 1]
                if (xDp in c0.xDp..c1.xDp) {
                    val span = (c1.xDp - c0.xDp).coerceAtLeast(0.5f)
                    val frac = ((xDp - c0.xDp) / span).coerceIn(0f, 1f)
                    return columnYs[i] + frac * (columnYs[i + 1] - columnYs[i])
                }
            }
            return columnYs.first()
        }

        val nowY = mapResolvedY(layout.nowXDp)
        val minScrollY = (min(columnYs.firstOrNull() ?: startOffsetY, nowY) - viewportHeightPx * 0.28f)
            .coerceAtLeast(viewportHeightPx * 0.25f)
        val maxScrollY = max(
            minScrollY + 40f,
            max(flowResolution.contentBottomY, nowY) - viewportHeightPx * 0.22f + 92f * densityPx
        )

        fun flyToScrollY(targetY: Float) {
            val clamped = targetY.coerceIn(minScrollY, maxScrollY)
            scrollFlingJob?.cancel()
            scrollFlingJob = coroutineScope.launch {
                scrollYAnim.animateTo(
                    targetValue = clamped,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }

        LaunchedEffect(layout.nodes.isNotEmpty(), nowY, minScrollY, maxScrollY) {
            if (!hasAutoCenteredNow && layout.nodes.isNotEmpty()) {
                hasAutoCenteredNow = true
                scrollYAnim.snapTo(nowY.coerceIn(minScrollY, maxScrollY))
            }
        }
        LaunchedEffect(scrollToNowSignal, nowY, minScrollY, maxScrollY) {
            scrollToNowSignal.collect { flyToScrollY(nowY) }
        }
        LaunchedEffect(scrollToXSignal, columnYs, zoomScale) {
            scrollToXSignal.collect { targetXDp -> flyToScrollY(mapResolvedY(targetXDp)) }
        }

        fun evalSpineX(y: Float): Float = Spatial3DEngine.evalSpineOffsetX(
            y = y,
            columnYs = columnYs,
            startOffsetY = startOffsetY,
            halfWaveY = halfWaveY,
            amplitudeXPx = waveAmpXPx,
            fromStyle = previousStyle,
            toStyle = activeStyle,
            morphProgress = morphProgress
        )

        // Resolve 3D spans (Wavy Z-depth layers + Star Bridge 3D depth planes + Long-Span foreground outer rails)
        val spatialSpans = remember(
            layout.spanArcs, columnYs, previousStyle, activeStyle, morphProgress,
            maxLeftArchPx, densityPx, nowMinuteBucket, focusedTaskId
        ) {
            val colYByIdx = timeColumns.indices.associate { i -> timeColumns[i].columnIndex to columnYs[i] }
            val starts = HashMap<Long, GeoPoint>(layout.spanArcs.size)
            val ends = HashMap<Long, GeoPoint>(layout.spanArcs.size)
            for (arc in layout.spanArcs) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIdx[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIdx[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                starts[arc.taskId] = GeoPoint(evalSpineX(sy), sy)
                ends[arc.taskId] = GeoPoint(evalSpineX(ey), ey)
            }
            Spatial3DEngine.buildSpatial3DSpans(
                spanArcs = layout.spanArcs,
                startPoints = starts,
                endPoints = ends,
                maxArchWidthPx = maxLeftArchPx,
                densityPx = densityPx,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )
        }

        // Smooth camera fly-to-focus when user long-presses a node or bridge
        LaunchedEffect(focusedTaskId) {
            val fid = focusedTaskId ?: return@LaunchedEffect
            val span = spatialSpans.firstOrNull { it.arc.taskId == fid }
            if (span != null) {
                val target = if (span.isLongOuterRail) span.sy else (span.sy + span.ey) * 0.5f
                flyToScrollY(target)
            } else {
                val node = layout.nodes.firstOrNull { it.taskWithDetails.task.id == fid }
                if (node != null) flyToScrollY(mapResolvedY(node.xDp))
            }
        }

        val cameraState = Camera3DState(
            scrollYPx = scrollYAnim.value,
            yawDeg = yawAnim.value,
            pitchDeg = pitchAnim.value,
            focalFactor = focalAnim.value,
            zoomScale = zoomScale
        )
        val camera = Camera3DProjection(
            state = cameraState,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx,
            spineAnchorScreenX = spineAnchorScreenX
        )

        // Resolve right-column 3D cards (GUARANTEED 0 overlap!)
        val resolvedCards = Spatial3DEngine.resolveRightColumnCards3D(
            timeColumns = timeColumns,
            columnYs = columnYs,
            columnHeightsPx = columnHeightsPx,
            cardLeftScreenX = cardLeftScreenX,
            cardWidthPx = cardWidthPx,
            camera = camera,
            densityPx = densityPx,
            evalSpineX = ::evalSpineX,
            focusedTaskId = focusedTaskId
        )

        val visYMin = cameraState.scrollYPx - viewportHeightPx * 0.85f
        val visYMax = cameraState.scrollYPx + viewportHeightPx * 0.85f

        // Depth-sort visible 3D spans Far-to-Near (Painter's Order) + pre-project hit samples
        val sortedSpans = remember(
            spatialSpans, cameraState, viewportWidthPx, viewportHeightPx,
            horizonArchFactor, previousStyle, activeStyle, morphProgress, focusedTaskId
        ) {
            spatialSpans.mapNotNull { spec ->
                if (spec.ey < visYMin - 80f || spec.sy > visYMax + 80f) return@mapNotNull null
                val midWorld = if (spec.isLongOuterRail) {
                    val tailY = min(48f * densityPx, (spec.ey - spec.sy) * 0.25f).coerceAtLeast(24f * densityPx)
                    Spatial3DEngine.evalLongRailWingPoint(spec, true, 0.7f, tailY, ::evalSpineX)
                } else {
                    Spatial3DEngine.evalSpanWorldPoint(spec, 0.5f, horizonArchFactor, densityPx, ::evalSpineX)
                }
                val midCamZ = camera.project(midWorld).cameraZ
                val hitPts = if (spec.isLongOuterRail) {
                    val tailY = min(48f * densityPx, (spec.ey - spec.sy) * 0.25f).coerceAtLeast(24f * densityPx)
                    (0..8).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalLongRailWingPoint(spec, true, k / 8f, tailY, ::evalSpineX))
                        if (p.visible) p else null
                    } + (0..8).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalLongRailWingPoint(spec, false, k / 8f, tailY, ::evalSpineX))
                        if (p.visible) p else null
                    }
                } else {
                    (0..20).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalSpanWorldPoint(spec, k / 20f, horizonArchFactor, densityPx, ::evalSpineX))
                        if (p.visible) p else null
                    }
                }
                ProjectedSpan3D(spec, midCamZ, hitPts)
            }.sortedWith(
                compareBy<ProjectedSpan3D>(
                    {
                        val isQuiet = focusedTaskId != it.spec.arc.taskId &&
                            (if (horizonArchFactor > 0.5f) it.spec.isDemotedInHorizon else it.spec.isWaveOverflow)
                        when {
                            focusedTaskId == it.spec.arc.taskId -> 3
                            isQuiet -> 0
                            it.spec.isLongOuterRail -> 2
                            else -> 1
                        }
                    },
                    { -it.centerCamZ } // Far-to-Near Painter's Order!
                )
            )
        }

        val projectedNodes = timeColumns.indices.map { idx ->
            val wy = columnYs[idx]
            val wx = evalSpineX(wy)
            val isFoc = focusedTaskId != null && timeColumns[idx].nodes.any { it.taskWithDetails.task.id == focusedTaskId }
            val wz = if (isFoc) -8f * densityPx else 0f
            Triple(timeColumns[idx], Vec3(wx, wy, wz), camera.project(Vec3(wx, wy, wz)))
        }

        val latestProjectedNodes by rememberUpdatedState(projectedNodes)
        val latestSortedSpans by rememberUpdatedState(sortedSpans)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)
        val latestOnNodeClick by rememberUpdatedState(onNodeClick)
        val latestOnFocusToggle by rememberUpdatedState(onNodeFocusToggle)
        val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)
        val latestMinScrollY by rememberUpdatedState(minScrollY)
        val latestMaxScrollY by rememberUpdatedState(maxScrollY)
        val latestZoom by rememberUpdatedState(zoomScale)
        val scratchPath = remember { Path() }

        // 1. ARCHITECTURAL 3D GLASS RELIEF CANVAS + DIRECTION-LOCKED 120fps GESTURES
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        scrollFlingJob?.cancel()
                        presetFlyJob?.cancel()
                        var lastTimeMs = System.nanoTime() / 1_000_000L
                        var velY = 0f
                        var lockAxis = 0 // 0 = undecided, 1 = vertical scroll, 2 = horizontal 3D yaw orbit
                        var wasMultiTouch = false
                        var accumX = 0f
                        var accumY = 0f
                        val touchSlop = viewConfiguration.touchSlop

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount == 0) break

                            val nowMs = System.nanoTime() / 1_000_000L
                            val dtSec = ((nowMs - lastTimeMs).coerceAtLeast(1L)) / 1000f
                            lastTimeMs = nowMs

                            if (pressedCount >= 2) {
                                wasMultiTouch = true
                                lockAxis = 0
                                val zoomChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (abs(zoomChange - 1f) > 0.002f) {
                                    zoomScale = (latestZoom * zoomChange).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM)
                                }
                                if (abs(pan.y) > 0.4f) {
                                    val nextPitch = (pitchAnim.value + pan.y * 0.08f).coerceIn(-S3D_MAX_PITCH, S3D_MAX_PITCH)
                                    coroutineScope.launch { pitchAnim.snapTo(nextPitch) }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!wasMultiTouch) {
                                val pan = event.calculatePan()
                                if (lockAxis == 0) {
                                    accumX += pan.x
                                    accumY += pan.y
                                    val dist = hypot(accumX, accumY)
                                    if (dist > touchSlop) {
                                        // Clean directional lock: vertical thumb swipe NEVER wobbles 3D yaw!
                                        lockAxis = if (abs(accumY) >= abs(accumX) * 0.9f) 1 else 2
                                    }
                                }
                                when (lockAxis) {
                                    1 -> {
                                        val dy = -pan.y
                                        if (abs(dy) > 0.2f) {
                                            val nextY = (scrollYAnim.value + dy).coerceIn(latestMinScrollY, latestMaxScrollY)
                                            coroutineScope.launch { scrollYAnim.snapTo(nextY) }
                                            val instVel = (dy / dtSec).coerceIn(-4800f, 4800f)
                                            velY = velY * 0.42f + instVel * 0.58f
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                    2 -> {
                                        if (abs(pan.x) > 0.2f) {
                                            val nextYaw = (yawAnim.value + pan.x * 0.16f).coerceIn(-S3D_MAX_YAW, S3D_MAX_YAW)
                                            coroutineScope.launch { yawAnim.snapTo(nextYaw) }
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (lockAxis == 1 && !wasMultiTouch && abs(velY) > 85f) {
                            scrollFlingJob?.cancel()
                            scrollFlingJob = coroutineScope.launch {
                                scrollYAnim.updateBounds(lowerBound = latestMinScrollY, upperBound = latestMaxScrollY)
                                scrollYAnim.animateDecay(
                                    initialVelocity = velY,
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.4f)
                                )
                                scrollYAnim.updateBounds(lowerBound = null, upperBound = null)
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    fun findHitSpanTaskId(pt: Offset, tolPx: Float): Long? {
                        var bestId: Long? = null
                        var bestDist = tolPx
                        for (entry in latestSortedSpans.asReversed()) {
                            val pts = entry.hitPts
                            for (k in 0 until pts.lastIndex) {
                                val d = s3dPointToSegDist(pt.x, pt.y, pts[k].screenX, pts[k].screenY, pts[k + 1].screenX, pts[k + 1].screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestId = entry.spec.arc.taskId
                                }
                            }
                        }
                        return bestId
                    }

                    detectTapGestures(
                        onLongPress = { pressOffset ->
                            val hitR = 30.dp.toPx()
                            var bestCol: TimeColumnLayout? = null
                            var bestDist = hitR
                            for ((col, _, proj) in latestProjectedNodes) {
                                if (!proj.visible) continue
                                val d = hypot(pressOffset.x - proj.screenX, pressOffset.y - proj.screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestCol = col
                                }
                            }
                            if (bestCol != null) {
                                val target = bestCol.nodes.firstOrNull { it.isPaired } ?: bestCol.nodes.first()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnFocusToggle(target.taskWithDetails.task.id)
                                return@detectTapGestures
                            }
                            val hitSpan = findHitSpanTaskId(pressOffset, 18.dp.toPx())
                            if (hitSpan != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnFocusToggle(hitSpan)
                            }
                        },
                        onTap = { tapOffset ->
                            val hitR = 26.dp.toPx()
                            var bestCol: TimeColumnLayout? = null
                            var bestDist = hitR
                            for ((col, _, proj) in latestProjectedNodes) {
                                if (!proj.visible) continue
                                val d = hypot(tapOffset.x - proj.screenX, tapOffset.y - proj.screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestCol = col
                                }
                            }
                            if (bestCol != null) {
                                if (bestCol.nodes.size >= 2) {
                                    latestOnOpenCluster(bestCol)
                                } else {
                                    latestOnNodeClick(bestCol.nodes.first().taskWithDetails.task.id)
                                }
                                return@detectTapGestures
                            }
                            val hitSpan = findHitSpanTaskId(tapOffset, 16.dp.toPx())
                            if (hitSpan != null) {
                                latestOnFocusToggle(hitSpan)
                            } else if (latestFocusedId != null) {
                                latestOnFocusToggle(latestFocusedId!!)
                            }
                        }
                    )
                }
        ) {
            val pulseProgress = pulseProgressState.value
            val flowPhase = flowPhaseState.value

            // --- A. Serene Deep Cosmic Backdrop + Subtle 3D Yaw-Parallax Orbs & Starlight ---
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(waveColors.canvasBackgroundTop, waveColors.canvasBackgroundBottom)
                )
            )
            val orbYawShift = -cameraState.yawDeg * 1.8f
            val scrollParallaxY = -(cameraState.scrollYPx * 0.10f) % (size.height * 1.2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = if (isDarkCanvas) 0.11f else 0.07f), Color.Transparent),
                    center = Offset(spineAnchorScreenX + orbYawShift, size.height * 0.28f + scrollParallaxY * 0.35f),
                    radius = 185.dp.toPx()
                ),
                radius = 185.dp.toPx(),
                center = Offset(spineAnchorScreenX + orbYawShift, size.height * 0.28f + scrollParallaxY * 0.35f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = if (isDarkCanvas) 0.09f else 0.05f), Color.Transparent),
                    center = Offset(size.width * 0.72f + orbYawShift * 0.6f, size.height * 0.72f - scrollParallaxY * 0.25f),
                    radius = 200.dp.toPx()
                ),
                radius = 200.dp.toPx(),
                center = Offset(size.width * 0.72f + orbYawShift * 0.6f, size.height * 0.72f - scrollParallaxY * 0.25f)
            )

            // Whisper-quiet parallax star dust
            val dustColor = if (isDarkCanvas) Color.White else waveColors.waveBaseStart
            starField.forEach { star ->
                val sx = ((star.nx * size.width + orbYawShift * star.depth * 0.45f) % size.width + size.width) % size.width
                val sy = ((star.ny * size.height - cameraState.scrollYPx * 0.14f * star.depth) % size.height + size.height) % size.height
                drawCircle(
                    color = dustColor.copy(alpha = star.alpha * (if (isDarkCanvas) 0.65f else 0.28f)),
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(sx, sy)
                )
            }

            // --- A2. Architectural 3D Glass Depth Stage (VisionOS-style frosted backplane + per-node Z-ticks) ---
            val backZ = Spatial3DEngine.DEEP_BACKPLANE_Z_DP * densityPx
            val frontZ = Spatial3DEngine.FOREGROUND_PLANE_Z_DP * densityPx
            val stageLeftX = -maxLeftArchPx * 1.04f
            val stageRightX = 10f * densityPx
            val stageTopY = max(topFloorPx - 70f * densityPx, visYMin)
            val stageBotY = min(flowResolution.contentBottomY + 130f * densityPx, visYMax)
            if (stageBotY > stageTopY + 16f) {
                val tl = camera.project(Vec3(stageLeftX, stageTopY, backZ))
                val tr = camera.project(Vec3(stageRightX, stageTopY, backZ))
                val br = camera.project(Vec3(stageRightX, stageBotY, backZ))
                val bl = camera.project(Vec3(stageLeftX, stageBotY, backZ))
                if (tl.visible && tr.visible && br.visible && bl.visible) {
                    scratchPath.reset()
                    scratchPath.moveTo(tl.screenX, tl.screenY)
                    scratchPath.lineTo(tr.screenX, tr.screenY)
                    scratchPath.lineTo(br.screenX, br.screenY)
                    scratchPath.lineTo(bl.screenX, bl.screenY)
                    scratchPath.close()
                    drawPath(
                        path = scratchPath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                waveColors.waveBaseStart.copy(alpha = if (isDarkCanvas) 0.042f else 0.038f),
                                waveColors.waveBaseEnd.copy(alpha = if (isDarkCanvas) 0.022f else 0.020f),
                                Color.Transparent
                            ),
                            startX = min(tl.screenX, bl.screenX),
                            endX = max(tr.screenX, br.screenX)
                        )
                    )
                }

                // 3 architectural depth-plane rail hairlines (deep +34dp, spine 0dp, foreground -46dp)
                val depthGuideZs = floatArrayOf(frontZ, 0f, backZ)
                depthGuideZs.forEachIndexed { idx, gz ->
                    val seg = camera.projectClippedSegment(Vec3(0f, stageTopY, gz), Vec3(0f, stageBotY, gz))
                    if (seg != null) {
                        val alpha = when (idx) {
                            1 -> 0.12f
                            0 -> 0.08f
                            else -> 0.07f
                        }
                        drawLine(
                            color = waveColors.subtleGuideLine.copy(alpha = alpha),
                            start = Offset(seg.first.screenX, seg.first.screenY),
                            end = Offset(seg.second.screenX, seg.second.screenY),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }
                }

                // Per-node perspective Z-axis optical ticks: instantly reveal genuine 3D depth orientation!
                projectedNodes.forEach { (_, worldPt, centerProj) ->
                    if (!centerProj.visible || centerProj.screenY < -30f || centerProj.screenY > size.height + 30f) return@forEach
                    val tickSeg = camera.projectClippedSegment(Vec3(worldPt.x, worldPt.y, backZ), Vec3(worldPt.x, worldPt.y, frontZ))
                    if (tickSeg != null) {
                        val (pBack, pFront) = tickSeg
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    waveColors.subtleGuideLine.copy(alpha = 0.08f),
                                    waveColors.waveBaseStart.copy(alpha = 0.24f),
                                    waveColors.subtleGuideLine.copy(alpha = 0.14f)
                                ),
                                start = Offset(pBack.screenX, pBack.screenY),
                                end = Offset(pFront.screenX, pFront.screenY)
                            ),
                            start = Offset(pBack.screenX, pBack.screenY),
                            end = Offset(pFront.screenX, pFront.screenY),
                            strokeWidth = 0.75.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = waveColors.subtleGuideLine.copy(alpha = 0.22f),
                            radius = 1.6.dp.toPx(),
                            center = Offset(pBack.screenX, pBack.screenY)
                        )
                        drawCircle(
                            color = waveColors.waveBaseStart.copy(alpha = 0.30f),
                            radius = 1.7.dp.toPx(),
                            center = Offset(pFront.screenX, pFront.screenY)
                        )
                    }
                }
            }

            // --- B. Clean Floating Day Headers (aligned seamlessly above each new-day card!) ---
            flowResolution.dayHeaderYs.forEach { (colIdx, headerWorldY) ->
                if (headerWorldY < visYMin || headerWorldY > visYMax) return@forEach
                val badgeEntry = dayBadgeLayouts[colIdx] ?: return@forEach
                val (pair, layoutRes) = badgeEntry
                val (_, isToday) = pair
                val proj = camera.project(Vec3(0f, headerWorldY, 0f))
                if (!proj.visible || proj.screenY < 4f || proj.screenY > size.height - 20f) return@forEach

                val pillW = layoutRes.size.width + 16.dp.toPx()
                val pillH = layoutRes.size.height + 5.dp.toPx()
                val tl = Offset(cardLeftScreenX, proj.screenY - pillH * 0.5f)
                val accent = if (isToday) waveColors.nowBeaconColor else waveColors.waveBaseStart
                drawRoundRect(
                    color = if (isToday) accent.copy(alpha = 0.16f) else waveColors.cardSurface.copy(alpha = 0.84f),
                    topLeft = tl,
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f)
                )
                drawRoundRect(
                    color = accent.copy(alpha = if (isToday) 0.45f else 0.28f),
                    topLeft = tl,
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
                    style = Stroke(width = 0.8.dp.toPx())
                )
                drawText(
                    textLayoutResult = layoutRes,
                    color = if (isToday) accent else waveColors.waveBaseStart.copy(alpha = 0.90f),
                    topLeft = Offset(tl.x + 8.dp.toPx(), tl.y + 2.5.dp.toPx())
                )
            }

            // --- C. Sculpted 3D Main Luminous Spine (Z = 0) ---
            val spineStart = max(topFloorPx - 40f, visYMin)
            val spineEnd = min(flowResolution.contentBottomY + 110f * densityPx, visYMax)
            if (spineEnd > spineStart + 4f) {
                val spineSteps = 72
                var prevPt = Vec3(evalSpineX(spineStart), spineStart, 0f)
                for (k in 1..spineSteps) {
                    val f = k.toFloat() / spineSteps
                    val y = spineStart + (spineEnd - spineStart) * f
                    val curPt = Vec3(evalSpineX(y), y, 0f)
                    camera.projectClippedSegment(prevPt, curPt)?.let { (a, b) ->
                        val s = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.65f, 1.35f)
                        val cCol = lerp(waveColors.waveBaseStart, waveColors.waveBaseEnd, f)
                        drawLine(
                            color = waveColors.waveGlow.copy(alpha = 0.28f),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (10.5f * s).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = cCol.copy(alpha = 0.64f),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (2.6f * s).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    prevPt = curPt
                }
            }

            // --- D. Clean Horizontal 3D Laser Guide Beams (Card Left Rim <-> Exact 3D Node Jewel, ZERO Crossings!) ---
            resolvedCards.forEach { card ->
                val col = card.column
                val lead = col.nodes.first()
                val accent = when {
                    col.nodes.size >= 2 -> waveColors.waveBaseStart
                    lead.nodeType == TimelineNodeType.START -> waveColors.startNodeColor
                    else -> waveColors.deadlineNodeColor
                }
                val allDim = col.nodes.all { it.isDimmed }
                val allDone = col.nodes.all { it.taskWithDetails.task.isCompleted }
                val alpha = card.alpha * when {
                    card.isFocusedPop -> 1f
                    allDim -> 0.16f
                    allDone -> 0.34f
                    else -> 0.88f
                }
                val nodeEdgeX = card.nodeScreenX + (if (col.nodes.size >= 2) 12.dp.toPx() else 9.dp.toPx())
                if (card.tetherDockX > nodeEdgeX) {
                    val start = Offset(nodeEdgeX, card.nodeScreenY)
                    val end = Offset(card.tetherDockX, card.tetherDockY)
                    if (abs(start.y - end.y) < 1.5f) {
                        if (card.isFocusedPop) {
                            drawLine(
                                color = accent.copy(alpha = 0.26f * alpha),
                                start = start,
                                end = end,
                                strokeWidth = 4.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accent.copy(alpha = 0.85f * alpha), accent.copy(alpha = 0.65f * alpha), accent.copy(alpha = 0.92f * alpha)),
                                startX = start.x,
                                endX = end.x
                            ),
                            start = start,
                            end = end,
                            strokeWidth = (if (card.isFocusedPop) 1.75f else 1.35f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    } else {
                        val midX = (start.x + end.x) * 0.5f
                        scratchPath.reset()
                        scratchPath.moveTo(start.x, start.y)
                        scratchPath.cubicTo(midX, start.y, midX, end.y, end.x, end.y)
                        drawPath(
                            path = scratchPath,
                            color = accent.copy(alpha = 0.82f * alpha),
                            style = Stroke(width = (if (card.isFocusedPop) 1.75f else 1.35f).dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawCircle(
                        color = accent.copy(alpha = alpha),
                        radius = (if (card.isFocusedPop) 2.3f else 1.9f).dp.toPx(),
                        center = end
                    )
                }
            }

            // --- E. 3D Painter-Sorted Spans: Pure Z-Extruded Wave Ribbons (Wavy) OR Multi-Plane 3D Star Bridges (Horizon) ---
            for (entry in sortedSpans) {
                val spec = entry.spec
                val isFocused = focusedTaskId == spec.arc.taskId
                if (spec.isLongOuterRail) {
                    drawRelief3DLongRail(
                        spec = spec,
                        camera = camera,
                        nowY = nowY,
                        isFocused = isFocused,
                        flowPhase = flowPhase,
                        pulseProgress = pulseProgress,
                        densityPx = densityPx,
                        waveColors = waveColors,
                        evalSpineX = ::evalSpineX
                    )
                } else {
                    drawRelief3DSpan(
                        spec = spec,
                        camera = camera,
                        horizonArchFactor = horizonArchFactor,
                        nowY = nowY,
                        isFocused = isFocused,
                        flowPhase = flowPhase,
                        pulseProgress = pulseProgress,
                        densityPx = densityPx,
                        waveColors = waveColors,
                        evalSpineX = ::evalSpineX,
                        scratchPath = scratchPath
                    )
                }
            }

            // --- F. 3D NOW Radar Gate + Crisp Floating "此刻 HH:mm" Pill ---
            if (nowY in visYMin..visYMax) {
                val nowX = evalSpineX(nowY)
                val nowProj = camera.project(Vec3(nowX, nowY, 0f))
                if (nowProj.visible && nowProj.screenY in -20f..(size.height + 20f)) {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                waveColors.nowBeaconColor.copy(alpha = 0.64f),
                                waveColors.nowBeaconColor.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(8.dp.toPx(), nowProj.screenY),
                        end = Offset(size.width - 12.dp.toPx(), nowProj.screenY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), flowPhase * 24f)
                    )
                    val c = Offset(nowProj.screenX, nowProj.screenY)
                    val r1 = (6.dp + 13.dp * pulseProgress).toPx()
                    val r2 = (6.dp + 13.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.40f),
                        radius = r1,
                        center = c,
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.24f),
                        radius = r2,
                        center = c,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 5.2.dp.toPx(), center = c)
                    drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = c)

                    // Place crisp NOW pill cleanly on the left cosmic edge so it NEVER covers cards!
                    val bw = nowBadgeLayout.size.width + 18.dp.toPx()
                    val bh = nowBadgeLayout.size.height + 6.dp.toPx()
                    val bx = 8.dp.toPx().coerceAtMost((c.x - bw - 12.dp.toPx()).coerceAtLeast(6.dp.toPx()))
                    val by = (c.y - bh * 0.5f).coerceIn(6.dp.toPx(), size.height - bh - 46.dp.toPx())
                    drawRoundRect(
                        color = waveColors.nowBeaconColor.copy(alpha = 0.94f),
                        topLeft = Offset(bx, by),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(bh * 0.5f, bh * 0.5f)
                    )
                    drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = Offset(bx + 7.5.dp.toPx(), by + bh * 0.5f))
                    drawText(
                        textLayoutResult = nowBadgeLayout,
                        color = Color.White,
                        topLeft = Offset(bx + 12.5.dp.toPx(), by + 3.dp.toPx())
                    )
                }
            }

            // --- G. 3D Sculpted Node Jewels & Simultaneous Pods ---
            projectedNodes.forEach { (col, _, proj) ->
                if (!proj.visible || proj.screenY < -40f || proj.screenY > size.height + 40f) return@forEach
                val c = Offset(proj.screenX, proj.screenY)
                val ns = proj.perspScale.coerceIn(0.84f, 1.18f)
                if (col.nodes.size == 1) {
                    val node = col.nodes.first()
                    drawRelief3DNodeJewel(
                        node = node,
                        center = c,
                        scale = ns,
                        isFocused = focusedTaskId == node.taskWithDetails.task.id,
                        pulseProgress = pulseProgress,
                        waveColors = waveColors,
                        scratchPath = scratchPath
                    )
                } else {
                    drawRelief3DSimultaneousCapsule(
                        column = col,
                        center = c,
                        scale = ns,
                        focusedTaskId = focusedTaskId,
                        pulseProgress = pulseProgress,
                        waveColors = waveColors,
                        countLayout = clusterCountLayouts[col.nodes.size],
                        scratchPath = scratchPath
                    )
                }
            }
        }

        // 2. WIDE ZERO-OVERLAP 3D FLOATING CARDS LAYER (Right ~54% Gallery!)
        resolvedCards.forEach { card ->
            val model = columnUiModels.getOrNull(card.columnIndex) ?: return@forEach
            val heightDp = with(density) { card.heightPx.toDp() }
            key(model.key) {
                val cardMod = Modifier
                    .zIndex(if (card.isFocusedPop) 10_000f else (5_000f - card.cameraZ))
                    .offset { IntOffset(card.screenLeft.roundToInt(), card.screenTop.roundToInt()) }
                    .width(cardWidthDp)
                    .height(heightDp)
                    .graphicsLayer {
                        scaleX = card.scale
                        scaleY = card.scale
                        rotationY = card.rotationYDeg
                        cameraDistance = 18f * densityPx
                        alpha = card.alpha
                    }

                when (model) {
                    is Spatial3DColumnUiModel.Single -> {
                        Relief3DSingleCard(
                            model = model,
                            onClick = { onNodeClick(model.taskId) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onNodeFocusToggle(model.taskId)
                            },
                            onToggleComplete = { onToggleComplete(model.taskId, model.isCompleted) },
                            modifier = cardMod
                        )
                    }
                    is Spatial3DColumnUiModel.Group -> {
                        Relief3DGroupCard(
                            model = model,
                            onNodeClick = onNodeClick,
                            onNodeFocusToggle = { id ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onNodeFocusToggle(id)
                            },
                            onToggleComplete = onToggleComplete,
                            onOpenAll = { onOpenSimultaneousCluster(card.column) },
                            modifier = cardMod
                        )
                    }
                }
            }
        }

        // 2B. CLICKABLE 3D LONG-SPAN FOREGROUND ORBITAL JUMP PILLS
        spatialSpans.forEach { spec ->
            if (!spec.isLongOuterRail) return@forEach
            val arc = spec.arc
            val task = arc.taskWithDetails.task
            val sMs = task.startTimeMillis ?: return@forEach
            val eMs = task.deadlineMillis ?: return@forEach
            val spanY = spec.ey - spec.sy
            if (spanY <= 20f) return@forEach
            val tailLenY = min(46f * densityPx, spanY * 0.26f).coerceAtLeast(22f * densityPx)
            val catColor = Color(arc.categoryColorHex)
            val isTaskFocused = focusedTaskId == arc.taskId

            val startTip = camera.project(Spatial3DEngine.evalLongRailWingPoint(spec, true, 1f, tailLenY, ::evalSpineX))
            if (startTip.visible && startTip.screenY in 28f..(viewportHeightPx - 64f)) {
                key("s3d_lp_s_${arc.taskId}") {
                    val px = (startTip.screenX - 30f * densityPx).coerceIn(6f, cardLeftScreenX - 66f * densityPx)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isTaskFocused) 9_500f else 4_800f)
                            .offset { IntOffset(px.roundToInt(), (startTip.screenY - 9f * densityPx).roundToInt()) }
                            .graphicsLayer { alpha = if (arc.isDimmed && !isTaskFocused) 0.30f else 0.94f }
                            .clip(RoundedCornerShape(999.dp))
                            .background(waveColors.cardSurface.copy(alpha = 0.92f))
                            .clickable { onJumpToNode(arc.endXDp, arc.taskId) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "跨${UrgencyCalculator.formatShortPortalDuration(sMs, eMs)} ↓",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            val endTip = camera.project(Spatial3DEngine.evalLongRailWingPoint(spec, false, 1f, tailLenY, ::evalSpineX))
            if (endTip.visible && endTip.screenY in 28f..(viewportHeightPx - 64f)) {
                key("s3d_lp_e_${arc.taskId}") {
                    val px = (endTip.screenX - 24f * densityPx).coerceIn(6f, cardLeftScreenX - 54f * densityPx)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isTaskFocused) 9_500f else 4_800f)
                            .offset { IntOffset(px.roundToInt(), (endTip.screenY - 9f * densityPx).roundToInt()) }
                            .graphicsLayer { alpha = if (arc.isDimmed && !isTaskFocused) 0.30f else 0.94f }
                            .clip(RoundedCornerShape(999.dp))
                            .background(waveColors.cardSurface.copy(alpha = 0.92f))
                            .clickable { onJumpToNode(arc.startXDp, arc.taskId) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "↑ 起点",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. FLOATING 3D CAMERA PRESETS HUD (Bottom-Left: 立体 / 侧翼 / 平视 + Orbit Reset)
        val isAngleOffPreset = abs(yawAnim.value - activePreset.yawDeg) > 3f ||
            abs(pitchAnim.value - activePreset.pitchDeg) > 3f
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 8.dp)
                .zIndex(20_000f)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = waveColors.cardSurface.copy(alpha = 0.92f),
                border = BorderStroke(0.9.dp, waveColors.cardBorder.copy(alpha = 0.85f)),
                shadowElevation = 4.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    Camera3DPreset.entries.forEach { preset ->
                        val selected = activePreset == preset && !isAngleOffPreset
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                    else Color.Transparent
                                )
                                .clickable { flyToPreset(preset) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isAngleOffPreset,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Surface(
                    onClick = { flyToPreset(activePreset) },
                    shape = CircleShape,
                    color = waveColors.cardSurface.copy(alpha = 0.92f),
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = "回正3D视角",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 4. FLOATING 3D ZOOM HUD (Bottom-Right)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = waveColors.cardSurface.copy(alpha = 0.92f),
            border = BorderStroke(0.9.dp, waveColors.cardBorder.copy(alpha = 0.85f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 8.dp)
                .zIndex(20_000f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { zoomScale = (zoomScale - 0.16f).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM) }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "缩小",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "${(zoomScale * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { zoomScale = 1f }
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { zoomScale = (zoomScale + 0.16f).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM) }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "放大",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun s3dPointToSegDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 0.001f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
}

private fun DrawScope.drawRelief3DSpan(
    spec: Spatial3DSpanSpec,
    camera: Camera3DProjection,
    horizonArchFactor: Float,
    nowY: Float,
    isFocused: Boolean,
    flowPhase: Float,
    pulseProgress: Float,
    densityPx: Float,
    waveColors: WaveLineExtraColors,
    evalSpineX: (Float) -> Float,
    scratchPath: Path
) {
    val arc = spec.arc
    val spanY = spec.ey - spec.sy
    if (spanY <= 2f) return
    val categoryColor = Color(arc.categoryColorHex)
    val rawAlpha = when {
        isFocused -> 1f
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.38f
        else -> 1f
    }

    // Quiet overflow-folded lower-priority tracks (4th+ overlapping in wavy mode)
    val isQuietOverflow = !isFocused && horizonArchFactor < 0.5f && spec.isWaveOverflow
    val isCalmDemotedHorizon = !isFocused && horizonArchFactor >= 0.5f && spec.isDemotedInHorizon

    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)
    fun rainbowColorAt(t: Float): Color = when {
        t < 0.25f -> lerp(waveColors.startNodeColor, blendStartCat, t / 0.25f)
        t < 0.50f -> lerp(blendStartCat, categoryColor, (t - 0.25f) / 0.25f)
        t < 0.75f -> lerp(categoryColor, blendCatEnd, (t - 0.50f) / 0.25f)
        else -> lerp(blendCatEnd, waveColors.deadlineNodeColor, (t - 0.75f) / 0.25f)
    }

    // Depth cue attenuation: foreground Z-plane brightest & thickest; recessed Z-planes softly misty!
    val depthAlphaFactor = when {
        isFocused -> 1.0f
        isQuietOverflow -> 0.22f
        isCalmDemotedHorizon -> 0.52f
        horizonArchFactor >= 0.5f -> when (spec.depthPlane) {
            1 -> 1.0f   // Foreground plane (-24dp)
            0 -> 0.92f  // Mid plane (0dp)
            else -> 0.78f // Deep plane (+28dp)
        }
        else -> when (spec.waveDepthLayer) {
            0 -> 1.0f
            1 -> 0.88f
            else -> 0.74f
        }
    }
    val effectiveAlpha = rawAlpha * depthAlphaFactor

    val segments = if (horizonArchFactor >= 0.5f && !spec.isDemotedInHorizon) 32 else 40
    val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
    val progressT = if (isActiveNow) ((nowY - spec.sy) / spanY).coerceIn(0f, 1f) else 1f

    // Pass 1A (3D Sculpted Extruded Glass Ribbon Side-Wall): In wavy modes (`山峦峰`/`潮汐`/`丝带`/`脉冲`),
    // give EVERY visible track physical 3D ribbon thickness (+16dp extruded translucent acrylic side-wall + rear rim)!
    if (!isQuietOverflow && !isCalmDemotedHorizon && horizonArchFactor < 0.65f) {
        val extrudeDepthZ = 16f * densityPx
        val wallAlpha = (if (isFocused) 0.20f else 0.125f) * (1f - horizonArchFactor) * effectiveAlpha
        val rimAlpha = (if (isFocused) 0.36f else 0.22f) * (1f - horizonArchFactor) * effectiveAlpha
        var prevFront = Spatial3DEngine.evalSpanWorldPoint(spec, 0f, horizonArchFactor, densityPx, evalSpineX)
        var prevRear = Vec3(prevFront.x, prevFront.y, prevFront.z + extrudeDepthZ)
        for (k in 1..segments) {
            val t = k.toFloat() / segments
            val curFront = Spatial3DEngine.evalSpanWorldPoint(spec, t, horizonArchFactor, densityPx, evalSpineX)
            val curRear = Vec3(curFront.x, curFront.y, curFront.z + extrudeDepthZ)
            val f0 = camera.project(prevFront)
            val f1 = camera.project(curFront)
            val r1 = camera.project(curRear)
            val r0 = camera.project(prevRear)
            if (f0.visible && f1.visible && r0.visible && r1.visible) {
                val col = rainbowColorAt(t)
                scratchPath.reset()
                scratchPath.moveTo(f0.screenX, f0.screenY)
                scratchPath.lineTo(f1.screenX, f1.screenY)
                scratchPath.lineTo(r1.screenX, r1.screenY)
                scratchPath.lineTo(r0.screenX, r0.screenY)
                scratchPath.close()
                drawPath(path = scratchPath, color = col.copy(alpha = wallAlpha))
                drawLine(
                    color = col.copy(alpha = rimAlpha),
                    start = Offset(r0.screenX, r0.screenY),
                    end = Offset(r1.screenX, r1.screenY),
                    strokeWidth = 1.0.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            prevFront = curFront
            prevRear = curRear
        }
    }

    // Pass 1B (3D Floating Bridge Soft Diffuse Drop-Reflection onto Glass Backplane):
    // Pure atmospheric frosted-glass glow (NO competing sharp core line!) so foreground bridges float vividly!
    if (!isQuietOverflow && !isCalmDemotedHorizon && horizonArchFactor >= 0.35f && spec.depthPlane != 2) {
        val backZ = Spatial3DEngine.DEEP_BACKPLANE_Z_DP * densityPx
        val shadowAlpha = (if (spec.depthPlane == 1 || isFocused) 0.085f else 0.055f) * horizonArchFactor * effectiveAlpha
        val shadowPts = ArrayList<ProjectedPoint>(segments + 1)
        for (k in 0..segments) {
            val t = k.toFloat() / segments
            val wp = Spatial3DEngine.evalSpanWorldPoint(spec, t, horizonArchFactor, densityPx, evalSpineX)
            val sp = camera.project(Vec3(wp.x, wp.y, backZ))
            if (sp.visible) shadowPts.add(sp)
        }
        if (shadowPts.size >= 2) {
            scratchPath.reset()
            scratchPath.moveTo(shadowPts[0].screenX, shadowPts[0].screenY)
            for (i in 1..shadowPts.lastIndex) {
                scratchPath.lineTo(shadowPts[i].screenX, shadowPts[i].screenY)
            }
            drawPath(
                path = scratchPath,
                color = categoryColor.copy(alpha = shadowAlpha),
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    // Pass 2: Smooth quadratic-Bezier luminous 3D curve (radiant aurora glow, ZERO dark trenches!)
    val projectedPts = ArrayList<ProjectedPoint>(segments + 1)
    for (k in 0..segments) {
        val t = k.toFloat() / segments
        val pt = camera.project(Spatial3DEngine.evalSpanWorldPoint(spec, t, horizonArchFactor, densityPx, evalSpineX))
        if (pt.visible) projectedPts.add(pt)
    }
    if (projectedPts.size < 2) return

    fun buildSmoothPath(fromIdx: Int, toIdx: Int): Path {
        val p = Path()
        val sIdx = fromIdx.coerceIn(0, projectedPts.lastIndex)
        val eIdx = toIdx.coerceIn(sIdx, projectedPts.lastIndex)
        var prevX = projectedPts[sIdx].screenX
        var prevY = projectedPts[sIdx].screenY
        p.moveTo(prevX, prevY)
        for (i in (sIdx + 1)..eIdx) {
            val x = projectedPts[i].screenX
            val y = projectedPts[i].screenY
            if (i == sIdx + 1) {
                p.lineTo((prevX + x) * 0.5f, (prevY + y) * 0.5f)
            } else {
                p.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
            }
            prevX = x
            prevY = y
        }
        p.lineTo(prevX, prevY)
        return p
    }

    val startScreenY = projectedPts.first().screenY
    val endScreenY = projectedPts.last().screenY
    val safeStartY = min(startScreenY, endScreenY)
    val safeEndY = max(startScreenY, endScreenY).coerceAtLeast(safeStartY + 1f)
    val avgScale = projectedPts[projectedPts.size / 2].perspScale.coerceIn(0.75f, 1.25f)

    if (isQuietOverflow) {
        val fullPath = buildSmoothPath(0, projectedPts.lastIndex)
        drawPath(
            path = fullPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    waveColors.startNodeColor.copy(alpha = effectiveAlpha),
                    categoryColor.copy(alpha = effectiveAlpha * 1.15f),
                    waveColors.deadlineNodeColor.copy(alpha = effectiveAlpha)
                ),
                startY = safeStartY,
                endY = safeEndY
            ),
            style = Stroke(width = (1.8f * avgScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }

    val widthScale = when {
        isFocused -> 1.24f
        isCalmDemotedHorizon -> 0.65f
        horizonArchFactor < 0.5f && spec.waveDepthLayer > 0 -> 0.90f
        else -> 1.0f
    } * avgScale
    val auraScale = when {
        isFocused -> 1.28f
        isCalmDemotedHorizon -> 0.45f
        horizonArchFactor < 0.5f && spec.waveDepthLayer > 0 -> 0.72f
        else -> 0.96f
    } * avgScale

    val outerAura = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * effectiveAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.38f else 0.24f) * effectiveAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * effectiveAlpha)
        ),
        startY = safeStartY,
        endY = safeEndY
    )
    val midGlow = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.29f) * effectiveAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.48f else 0.32f) * effectiveAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.29f) * effectiveAlpha)
        ),
        startY = safeStartY,
        endY = safeEndY
    )
    val coreRainbow = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = effectiveAlpha),
            blendStartCat.copy(alpha = effectiveAlpha),
            categoryColor.copy(alpha = effectiveAlpha),
            blendCatEnd.copy(alpha = effectiveAlpha),
            waveColors.deadlineNodeColor.copy(alpha = effectiveAlpha)
        ),
        startY = safeStartY,
        endY = safeEndY
    )

    fun drawRadiantTube(path: Path) {
        drawPath(path = path, brush = outerAura, style = Stroke(width = (14f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path = path, brush = midGlow, style = Stroke(width = (7.8f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path = path, brush = coreRainbow, style = Stroke(width = (4.5f * widthScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path = path, color = Color.White.copy(alpha = 0.40f * effectiveAlpha), style = Stroke(width = (1.1f * widthScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    if (isActiveNow) {
        val splitIdx = (progressT * projectedPts.lastIndex).roundToInt().coerceIn(0, projectedPts.lastIndex)
        if (splitIdx < projectedPts.lastIndex) {
            val remPath = buildSmoothPath(splitIdx, projectedPts.lastIndex)
            drawPath(
                path = remPath,
                color = categoryColor.copy(alpha = (if (isCalmDemotedHorizon) 0.18f else 0.30f) * effectiveAlpha),
                style = Stroke(
                    width = (3.6f * widthScale).dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
                )
            )
        }
        if (splitIdx > 0) {
            val elapsedPath = buildSmoothPath(0, splitIdx)
            drawRadiantTube(elapsedPath)

            if (!isCalmDemotedHorizon && progressT > 0.08f) {
                val beadT = progressT * flowPhase
                val beadProj = camera.project(Spatial3DEngine.evalSpanWorldPoint(spec, beadT, horizonArchFactor, densityPx, evalSpineX))
                if (beadProj.visible) {
                    val bc = Offset(beadProj.screenX, beadProj.screenY)
                    drawCircle(color = categoryColor.copy(alpha = 0.48f * effectiveAlpha), radius = (4.5f * avgScale).dp.toPx(), center = bc)
                    drawCircle(color = Color.White.copy(alpha = 0.94f * effectiveAlpha), radius = (1.9f * avgScale).dp.toPx(), center = bc)
                }
            }
        }
        val cometProj = camera.project(Spatial3DEngine.evalSpanWorldPoint(spec, progressT, horizonArchFactor, densityPx, evalSpineX))
        if (cometProj.visible) {
            val cc = Offset(cometProj.screenX, cometProj.screenY)
            if (isCalmDemotedHorizon) {
                drawCircle(color = categoryColor.copy(alpha = 0.70f * effectiveAlpha), radius = 2.4.dp.toPx(), center = cc)
            } else {
                drawCircle(color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.38f), radius = ((6.5f + 3f * pulseProgress) * avgScale).dp.toPx(), center = cc)
                drawCircle(color = categoryColor.copy(alpha = 0.46f), radius = (5.2f * avgScale).dp.toPx(), center = cc)
                drawCircle(color = lerp(categoryColor, waveColors.nowBeaconColor, 0.35f), radius = (3.5f * avgScale).dp.toPx(), center = cc)
                drawCircle(color = Color.White, radius = (1.8f * avgScale).dp.toPx(), center = cc)
            }
        }
    } else {
        drawRadiantTube(buildSmoothPath(0, projectedPts.lastIndex))
    }
}

private fun DrawScope.drawRelief3DLongRail(
    spec: Spatial3DSpanSpec,
    camera: Camera3DProjection,
    nowY: Float,
    isFocused: Boolean,
    flowPhase: Float,
    pulseProgress: Float,
    densityPx: Float,
    waveColors: WaveLineExtraColors,
    evalSpineX: (Float) -> Float
) {
    val arc = spec.arc
    val spanY = spec.ey - spec.sy
    if (spanY <= 2f) return
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        isFocused -> 1f
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.34f
        else -> 0.96f
    }
    val tailLenY = min(46f * densityPx, spanY * 0.26f).coerceAtLeast(22f * densityPx)
    val fadeLenY = 12f * densityPx

    listOf(true, false).forEach { isStart ->
        val steps = 12
        var prev = Spatial3DEngine.evalLongRailWingPoint(spec, isStart, 0f, tailLenY, evalSpineX)
        for (k in 1..steps) {
            val f = k.toFloat() / steps
            val cur = Spatial3DEngine.evalLongRailWingPoint(spec, isStart, f, tailLenY, evalSpineX)
            camera.projectClippedSegment(prev, cur)?.let { (a, b) ->
                val col = if (isStart) lerp(waveColors.startNodeColor, categoryColor, f) else lerp(waveColors.deadlineNodeColor, categoryColor, f)
                drawLine(color = col.copy(alpha = 0.24f * baseAlpha), start = Offset(a.screenX, a.screenY), end = Offset(b.screenX, b.screenY), strokeWidth = 11.dp.toPx(), cap = StrokeCap.Round)
                drawLine(color = col.copy(alpha = baseAlpha), start = Offset(a.screenX, a.screenY), end = Offset(b.screenX, b.screenY), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                drawLine(color = Color.White.copy(alpha = 0.36f * baseAlpha), start = Offset(a.screenX, a.screenY), end = Offset(b.screenX, b.screenY), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
            }
            prev = cur
        }
        val tipY = if (isStart) spec.sy + tailLenY + fadeLenY else spec.ey - tailLenY - fadeLenY
        val tipWorld = Vec3(evalSpineX(tipY) + spec.longRailOffsetXPx, tipY, spec.longRailZPx)
        camera.projectClippedSegment(prev, tipWorld)?.let { (a, b) ->
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(categoryColor.copy(alpha = 0.56f * baseAlpha), Color.Transparent),
                    start = Offset(a.screenX, a.screenY),
                    end = Offset(b.screenX, b.screenY)
                ),
                start = Offset(a.screenX, a.screenY),
                end = Offset(b.screenX, b.screenY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
            )
        }
    }

    if (arc.isInProgress && !arc.isDimmed && !arc.isCompleted) {
        val sp = camera.project(Spatial3DEngine.evalLongRailWingPoint(spec, true, flowPhase * 0.92f, tailLenY, evalSpineX))
        if (sp.visible) {
            drawCircle(color = categoryColor.copy(alpha = 0.50f), radius = 4.dp.toPx(), center = Offset(sp.screenX, sp.screenY))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.8.dp.toPx(), center = Offset(sp.screenX, sp.screenY))
        }
    }

    if (isFocused) {
        val sweepSteps = 36
        var prev = Spatial3DEngine.evalFocusedLongArcPoint(spec, 0f, evalSpineX)
        val progT = ((nowY - spec.sy) / spanY).coerceIn(0f, 1f)
        for (k in 1..sweepSteps) {
            val t = k.toFloat() / sweepSteps
            val cur = Spatial3DEngine.evalFocusedLongArcPoint(spec, t, evalSpineX)
            camera.projectClippedSegment(prev, cur)?.let { (a, b) ->
                val col = if (t < 0.5f) lerp(waveColors.startNodeColor, categoryColor, t * 2f)
                else lerp(categoryColor, waveColors.deadlineNodeColor, (t - 0.5f) * 2f)
                if (arc.isInProgress && t > progT) {
                    drawLine(
                        color = col.copy(alpha = 0.34f),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), -flowPhase * 28f)
                    )
                } else {
                    drawLine(color = col.copy(alpha = 0.24f), start = Offset(a.screenX, a.screenY), end = Offset(b.screenX, b.screenY), strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(color = col.copy(alpha = 0.96f), start = Offset(a.screenX, a.screenY), end = Offset(b.screenX, b.screenY), strokeWidth = 3.2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            prev = cur
        }
        if (arc.isInProgress) {
            val np = camera.project(Spatial3DEngine.evalFocusedLongArcPoint(spec, progT, evalSpineX))
            if (np.visible) {
                val cc = Offset(np.screenX, np.screenY)
                drawCircle(color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.42f), radius = (6.5.dp + 3.dp * pulseProgress).toPx(), center = cc)
                drawCircle(color = Color.White, radius = 2.dp.toPx(), center = cc)
            }
        }
    }
}

private fun DrawScope.drawRelief3DNodeJewel(
    node: WaveNodeLayout,
    center: Offset,
    scale: Float,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isCompleted = node.taskWithDetails.task.isCompleted
    val alpha = when {
        isFocused -> 1f
        node.isDimmed -> 0.18f
        isCompleted -> 0.54f
        else -> 1f
    }
    val isUrgentPulse = !isCompleted && !node.isDimmed &&
        (node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL)

    when (node.nodeType) {
        TimelineNodeType.START -> {
            val core = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            drawCircle(
                brush = Brush.radialGradient(listOf(core.copy(alpha = 0.30f * alpha), Color.Transparent), center, (17f * scale).dp.toPx()),
                radius = (17f * scale).dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawCircle(
                    color = core.copy(alpha = (1f - pulseProgress) * 0.48f),
                    radius = ((9f + 12f * pulseProgress) * scale).dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            val outerR = ((if (isFocused) 11.4f else 9f) * scale).dp.toPx()
            val innerR = ((if (isFocused) 8.4f else 6.6f) * scale).dp.toPx()
            drawCircle(color = waveColors.cardSurface.copy(alpha = alpha), radius = outerR, center = center)
            drawCircle(color = categoryColor.copy(alpha = 0.90f * alpha), radius = outerR, center = center, style = Stroke(width = 1.8.dp.toPx()))
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.42f * alpha), core.copy(alpha = alpha)),
                    Offset(center.x - innerR * 0.28f, center.y - innerR * 0.28f),
                    innerR * 1.35f
                ),
                radius = innerR,
                center = center
            )
            val tri = (2.7f * scale).dp.toPx()
            scratchPath.reset()
            scratchPath.moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
            scratchPath.lineTo(center.x + tri * 1.02f, center.y)
            scratchPath.lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
            scratchPath.close()
            drawPath(path = scratchPath, color = Color.White.copy(alpha = alpha))
        }
        TimelineNodeType.DEADLINE -> {
            val core = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            drawCircle(
                brush = Brush.radialGradient(listOf(core.copy(alpha = 0.32f * alpha), Color.Transparent), center, (19f * scale).dp.toPx()),
                radius = (19f * scale).dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawPath(
                    path = fillReliefDiamond(scratchPath, center, ((10f + 13f * pulseProgress) * scale).dp.toPx()),
                    color = core.copy(alpha = (1f - pulseProgress) * 0.50f),
                    style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerH = ((if (isFocused) 12.2f else 10.2f) * scale).dp.toPx()
            val innerH = ((if (isFocused) 8.8f else 7.4f) * scale).dp.toPx()
            drawPath(path = fillReliefDiamond(scratchPath, center, outerH), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(path = fillReliefDiamond(scratchPath, center, outerH), color = categoryColor.copy(alpha = 0.90f * alpha), style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(
                path = fillReliefDiamond(scratchPath, center, innerH),
                brush = Brush.linearGradient(
                    listOf(core.copy(alpha = alpha), core.copy(alpha = 0.78f * alpha)),
                    Offset(center.x, center.y - innerH),
                    Offset(center.x, center.y + innerH)
                )
            )
            drawPath(path = fillReliefDiamond(scratchPath, center, (2.2f * scale).dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawRelief3DSimultaneousCapsule(
    column: TimeColumnLayout,
    center: Offset,
    scale: Float,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = if (allDimmed && !anyFocused) 0.22f else 1f
    val isThreePlus = column.nodes.size >= 3
    val halfW = ((if (isThreePlus) 10.5f else 10f) * scale).dp.toPx()
    val halfH = ((if (isThreePlus) 19.5f else 15f) * scale).dp.toPx()
    val poleOffset = ((if (isThreePlus) 11.5f else 7f) * scale).dp.toPx()

    drawRoundRect(
        color = waveColors.waveBaseStart.copy(alpha = (if (anyFocused) 0.28f else 0.14f) * alpha),
        topLeft = Offset(center.x - halfW - 3.dp.toPx(), center.y - halfH - 3.dp.toPx()),
        size = Size((halfW + 3.dp.toPx()) * 2f, (halfH + 3.dp.toPx()) * 2f),
        cornerRadius = CornerRadius(halfW + 3.dp.toPx(), halfW + 3.dp.toPx())
    )
    drawRoundRect(
        color = waveColors.cardSurface.copy(alpha = 0.96f * alpha),
        topLeft = Offset(center.x - halfW, center.y - halfH),
        size = Size(halfW * 2f, halfH * 2f),
        cornerRadius = CornerRadius(halfW, halfW)
    )
    drawRoundRect(
        color = (if (anyFocused) waveColors.waveBaseStart else waveColors.cardBorder).copy(alpha = 0.92f * alpha),
        topLeft = Offset(center.x - halfW, center.y - halfH),
        size = Size(halfW * 2f, halfH * 2f),
        cornerRadius = CornerRadius(halfW, halfW),
        style = Stroke(width = (if (anyFocused) 1.5f else 1.1f).dp.toPx())
    )
    if (isThreePlus && countLayout != null) {
        drawText(
            textLayoutResult = countLayout,
            topLeft = Offset(center.x - countLayout.size.width * 0.5f, center.y - countLayout.size.height * 0.5f),
            alpha = alpha
        )
    } else {
        drawLine(
            color = waveColors.subtleGuideLine.copy(alpha = 0.55f * alpha),
            start = Offset(center.x, center.y - poleOffset),
            end = Offset(center.x, center.y + poleOffset),
            strokeWidth = 1.1.dp.toPx()
        )
    }

    listOf(column.nodes.first() to (center.y - poleOffset), column.nodes[1] to (center.y + poleOffset)).forEach { (n, py) ->
        val c = Offset(center.x, py)
        val isStart = n.nodeType == TimelineNodeType.START
        val core = when {
            n.taskWithDetails.task.isCompleted -> waveColors.completedMutedColor
            isStart -> waveColors.startNodeColor
            n.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
            else -> waveColors.deadlineNodeColor
        }
        if (isStart) {
            drawCircle(color = core.copy(alpha = alpha), radius = (4.6f * scale).dp.toPx(), center = c)
            drawCircle(color = Color.White.copy(alpha = alpha), radius = (1.6f * scale).dp.toPx(), center = c)
        } else {
            drawPath(path = fillReliefDiamond(scratchPath, c, (5f * scale).dp.toPx()), color = core.copy(alpha = alpha))
            drawPath(path = fillReliefDiamond(scratchPath, c, (1.6f * scale).dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
        if (!n.taskWithDetails.task.isCompleted && !n.isDimmed &&
            (n.urgency == TaskUrgency.OVERDUE || n.urgency == TaskUrgency.CRITICAL)
        ) {
            drawCircle(
                color = core.copy(alpha = (1f - pulseProgress) * 0.42f),
                radius = ((6f + 7f * pulseProgress) * scale).dp.toPx(),
                center = c,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

private fun fillReliefDiamond(target: Path, center: Offset, halfDiagonal: Float): Path {
    target.reset()
    target.moveTo(center.x, center.y - halfDiagonal)
    target.lineTo(center.x + halfDiagonal, center.y)
    target.lineTo(center.x, center.y + halfDiagonal)
    target.lineTo(center.x - halfDiagonal, center.y)
    target.close()
    return target
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Relief3DSingleCard(
    model: Spatial3DColumnUiModel.Single,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val categoryColor = Color(model.categoryColorArgb)
    val typeAccent = if (model.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isFocused = model.isFocused
    val urgencyColor = when (model.urgency) {
        TaskUrgency.COMPLETED -> waveColors.completedMutedColor
        TaskUrgency.OVERDUE -> waveColors.overdueColor
        TaskUrgency.CRITICAL -> waveColors.deadlineNodeColor
        TaskUrgency.IN_PROGRESS -> waveColors.inProgressColor
        TaskUrgency.SOON -> MaterialTheme.colorScheme.onSurfaceVariant
        TaskUrgency.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "r3d_press"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            isFocused -> 1f
            model.isDimmed -> 0.24f
            model.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "r3d_alpha"
    )

    val surfaceFill = lerp(
        waveColors.cardSurface,
        if (model.urgency == TaskUrgency.OVERDUE && !model.isCompleted) waveColors.overdueColor else categoryColor,
        if (isFocused) 0.10f else 0.04f
    ).copy(alpha = 0.95f)
    val borderColor = when {
        isFocused -> categoryColor.copy(alpha = 0.90f)
        model.urgency == TaskUrgency.OVERDUE && !model.isCompleted -> waveColors.overdueColor.copy(alpha = 0.58f)
        else -> waveColors.cardBorder.copy(alpha = 0.84f)
    }
    val topSheenColor = Color.White.copy(alpha = if (isFocused) 0.14f else 0.07f)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = cardAlpha
            }
            .drawWithCache {
                val radius = (size.height * 0.42f).coerceIn(18.dp.toPx(), 26.dp.toPx())
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (isFocused) 1.4.dp.toPx() else 0.9.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.45f)
                val dockY = size.height * 0.5f
                val anchorR = 2.1.dp.toPx()

                onDrawBehind {
                    if (isFocused) {
                        drawRoundRect(
                            color = categoryColor.copy(alpha = 0.20f),
                            topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                            size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                            cornerRadius = CornerRadius(radius + 3.dp.toPx(), radius + 3.dp.toPx())
                        )
                    }
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(
                        brush = innerSheen,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = innerCorner
                    )
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = typeAccent.copy(alpha = 0.84f), radius = anchorR, center = Offset(0f, dockY))
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Canvas(modifier = Modifier.size(5.5.dp)) {
                        if (model.isStart) drawCircle(color = typeAccent)
                        else drawPath(path = fillReliefDiamond(Path(), center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = model.timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = typeAccent
                    )
                    Text(
                        text = model.shortTypeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                        color = typeAccent.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium
                    )
                    if (model.isPaired) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(10.5.dp)
                        )
                    }
                }

                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 16.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (model.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = model.countdownText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.5.sp),
                        fontWeight = if (model.urgency == TaskUrgency.OVERDUE || model.urgency == TaskUrgency.CRITICAL) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                        color = urgencyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (model.categoryName != null) {
                        Box(
                            modifier = Modifier
                                .size(3.8.dp)
                                .clip(CircleShape)
                                .background(categoryColor.copy(alpha = 0.78f))
                        )
                        Text(
                            text = model.categoryName,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Relief3DCircularMedallion(
                isCompleted = model.isCompleted,
                completedSubtasks = model.completedSubtasks,
                totalSubtasks = model.totalSubtasks,
                categoryColor = categoryColor,
                typeAccent = typeAccent,
                completedColor = waveColors.startNodeColor,
                sizeDp = 28.dp,
                onClick = onToggleComplete
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Relief3DGroupCard(
    model: Spatial3DColumnUiModel.Group,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val surfaceFill = lerp(waveColors.cardSurface, waveColors.waveBaseStart, 0.04f).copy(alpha = 0.95f)
    val borderColor = if (model.anyFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.86f) else waveColors.cardBorder.copy(alpha = 0.84f)
    val topSheenColor = Color.White.copy(alpha = 0.07f)

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (model.allDimmed && !model.anyFocused) 0.28f else 1f }
            .drawWithCache {
                val radius = 22.dp.toPx().coerceAtMost(size.height * 0.34f)
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (model.anyFocused) 1.4.dp.toPx() else 0.9.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.35f)
                val dockY = size.height * 0.5f
                onDrawBehind {
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(
                        brush = innerSheen,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = innerCorner
                    )
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = waveColors.waveBaseStart.copy(alpha = 0.84f), radius = 2.1.dp.toPx(), center = Offset(0f, dockY))
                }
            }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = model.clockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "同时刻 · ${model.totalNodeCount}项",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (model.totalNodeCount > 3) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable(onClick = onOpenAll)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = "展开全部",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            model.rows.forEachIndexed { idx, row ->
                if (idx > 0) {
                    HorizontalDivider(color = waveColors.cardBorder.copy(alpha = 0.45f), thickness = 0.6.dp)
                }
                val catColor = Color(row.categoryColorArgb)
                val typeAccent = if (row.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .alpha(if (row.isDimmed) 0.35f else if (row.isCompleted) 0.62f else 1f)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onNodeClick(row.taskId) },
                            onLongClick = { onNodeFocusToggle(row.taskId) }
                        )
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Canvas(modifier = Modifier.size(5.5.dp)) {
                                if (row.isStart) drawCircle(color = typeAccent)
                                else drawPath(path = fillReliefDiamond(Path(), center, size.minDimension / 2f), color = typeAccent)
                            }
                            Text(
                                text = row.shortTypeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = typeAccent
                            )
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textDecoration = if (row.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = row.countdownText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (row.categoryName != null) {
                                Text(
                                    text = row.categoryName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    color = catColor.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(if (row.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.08f))
                            .clickable { onToggleComplete(row.taskId, row.isCompleted) }
                    ) {
                        if (row.isCompleted) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        } else {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val sw = 1.3.dp.toPx()
                                val inset = sw * 0.5f + 0.5.dp.toPx()
                                drawArc(
                                    color = catColor.copy(alpha = 0.50f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = Size(size.width - inset * 2f, size.height - inset * 2f),
                                    style = Stroke(width = sw)
                                )
                                drawCircle(color = typeAccent.copy(alpha = 0.52f), radius = 2.dp.toPx(), center = center)
                            }
                        }
                    }
                }
            }

            if (model.totalNodeCount > 3) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable(onClick = onOpenAll)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "还有 ${model.totalNodeCount - 3} 个同时刻节点 · 点击查看全部",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun Relief3DCircularMedallion(
    isCompleted: Boolean,
    completedSubtasks: Int,
    totalSubtasks: Int,
    categoryColor: Color,
    typeAccent: Color,
    completedColor: Color,
    sizeDp: Dp,
    onClick: () -> Unit
) {
    val hasSubtasks = totalSubtasks > 0 && !isCompleted
    val progress = if (totalSubtasks > 0) (completedSubtasks.toFloat() / totalSubtasks.toFloat()).coerceIn(0f, 1f) else 0f
    val fillColor by animateColorAsState(
        targetValue = if (isCompleted) completedColor else categoryColor.copy(alpha = 0.08f),
        animationSpec = tween(180),
        label = "r3d_medallion_fill"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(fillColor)
            .clickable(onClick = onClick)
    ) {
        if (isCompleted) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "已完成",
                tint = Color.White,
                modifier = Modifier.size(sizeDp * 0.54f)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 1.7.dp.toPx()
                val inset = strokeW * 0.5f + 0.5.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                if (hasSubtasks) {
                    drawArc(
                        color = categoryColor.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = categoryColor.copy(alpha = 0.90f),
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                } else {
                    drawArc(
                        color = categoryColor.copy(alpha = 0.48f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 1.35.dp.toPx())
                    )
                    drawCircle(color = typeAccent.copy(alpha = 0.52f), radius = 2.5.dp.toPx(), center = center)
                }
            }
            if (hasSubtasks) {
                Text(
                    text = "$completedSubtasks/$totalSubtasks",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        letterSpacing = (-0.4).sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = categoryColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
