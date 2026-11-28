package com.waveline.timeline.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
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
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.HorizontalFilamentObstacle
import com.waveline.timeline.domain.layout.NodeObstacle
import com.waveline.timeline.domain.layout.ResolvedVerticalBridge
import com.waveline.timeline.domain.layout.ResolvedVerticalPortal
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.VerticalFlowResolution
import com.waveline.timeline.domain.layout.VerticalZoomAnchor
import com.waveline.timeline.domain.layout.WaveLayoutEngine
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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val V_MIN_ZOOM = 0.62f
private const val V_MAX_ZOOM = 1.85f

private class VerticalZoomAnchorHolder {
    var pendingAnchor: VerticalZoomAnchor? = null
    var pendingViewportY: Float = 0f
}

private data class VMeasuredLabel(
    val text: String,
    val widthPx: Float,
    val heightPx: Float
)

private data class PremeasuredVerticalTexts(
    val regularDurations: Map<Long, VMeasuredLabel>,
    val portalStarts: Map<Long, VMeasuredLabel>,
    val portalEnds: Map<Long, VMeasuredLabel>,
    val dayWidthsPx: Map<Int, Float>,
    val nowFull: VMeasuredLabel,
    val nowCompact: VMeasuredLabel,
    val clusterCountLayouts: Map<Int, TextLayoutResult>
)

private enum class VerticalCardTier {
    COMPACT,
    STANDARD,
    HERO
}

@Immutable
private data class VerticalSingleCardModel(
    val key: String,
    val columnIndex: Int,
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
    val isFocused: Boolean,
    val tier: VerticalCardTier,
    val heightDp: Dp
)

@Immutable
private data class VerticalGroupRowModel(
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

@Immutable
private data class VerticalGroupCardModel(
    val key: String,
    val columnIndex: Int,
    val clockOnly: String,
    val totalNodeCount: Int,
    val allDimmed: Boolean,
    val anyFocused: Boolean,
    val rows: List<VerticalGroupRowModel>,
    val heightDp: Dp
)

@Immutable
private sealed interface VerticalColumnCardModel {
    val key: String
    val columnIndex: Int
    val heightDp: Dp

    @Immutable
    data class Single(val data: VerticalSingleCardModel) : VerticalColumnCardModel {
        override val key: String get() = data.key
        override val columnIndex: Int get() = data.columnIndex
        override val heightDp: Dp get() = data.heightDp
    }

    @Immutable
    data class Group(val data: VerticalGroupCardModel) : VerticalColumnCardModel {
        override val key: String get() = data.key
        override val columnIndex: Int get() = data.columnIndex
        override val heightDp: Dp get() = data.heightDp
    }
}

private data class CachedVerticalBridgeDraw(
    val bridge: ResolvedVerticalBridge,
    val fullPath: Path,
    val elapsedPath: Path?,
    val remainingPath: Path?,
    val progressEndX: Float,
    val progressEndY: Float,
    val isNowAlignedActive: Boolean,
    val startTurnoutDelta: Float,
    val endTurnoutDelta: Float
)

private data class CachedVerticalPortalDraw(
    val portal: ResolvedVerticalPortal,
    val launchFullPath: Path,
    val launchLitPath: Path?,
    val launchFuturePath: Path?,
    val launchNowPt: Offset?,
    val landFullPath: Path,
    val landLitPath: Path?,
    val landFuturePath: Path?,
    val landNowPt: Offset?,
    val landFullyBeforeNow: Boolean,
    val focusedFullPath: Path?,
    val focusedLitPath: Path?,
    val focusedFuturePath: Path?,
    val focusedNowPt: Offset?
)

@Immutable
private data class PlacedVerticalNowBadge(
    val center: GeoPoint,
    val label: String,
    val w: Float,
    val h: Float
)

@Immutable
private data class PlacedVerticalMicroPill(
    val key: String,
    val label: String,
    val accentColor: Color,
    val widthPx: Float,
    val heightPx: Float,
    val center: GeoPoint,
    val alpha: Float,
    val isDimmed: Boolean,
    val taskId: Long,
    val jumpTargetXDp: Float?
)

private data class VerticalStageCache(
    val flowResolution: VerticalFlowResolution,
    val columnYsPx: List<Float>,
    val columnXsPx: List<Float>,
    val cardTopsPx: IntArray,
    val nowXPx: Float,
    val nowYPx: Float,
    val totalHeightPx: Float,
    val baseWavePath: Path,
    val resolvedBridges: List<ResolvedVerticalBridge>,
    val bridgeDraws: List<CachedVerticalBridgeDraw>,
    val resolvedPortals: List<ResolvedVerticalPortal>,
    val portalDraws: List<CachedVerticalPortalDraw>,
    val placedNowBadge: PlacedVerticalNowBadge?,
    val placedPills: List<PlacedVerticalMicroPill>
)

/**
 * Refined v5.2.0 Portrait Vertical Curve Timeline:
 * - Locked 120fps pinch & button zoom: 0 card recompositions, 0 card re-measures, 0 TextMeasurer calls during zoom!
 * - Exact focal-anchored zooming across dynamic non-linear column heights
 * - Silky luminous pure-sine rainbow arches aligned pixel-accurately to the horizontal NOW line
 * - Clean border-framed right editorial cards (NO left vertical accent bars!)
 */
@Composable
fun VerticalWaveTimelineView(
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
    val textMeasurer = rememberTextMeasurer()
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var hasAutoScrolledInitial by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var isZoomInteracting by remember { mutableStateOf(false) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val zoomAnchorHolder = remember { VerticalZoomAnchorHolder() }
    val settledVPortalLaneDeltaCache = remember { HashMap<Long, Pair<Float, Float>>() }

    var previousStyle by remember { mutableStateOf(curveStyle) }
    val morphAnim = remember { Animatable(1f) }
    LaunchedEffect(curveStyle) {
        if (curveStyle != previousStyle) {
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing)
            )
            previousStyle = curveStyle
        }
    }
    val morphProgress = morphAnim.value
    val horizonArchFactor = when {
        curveStyle == WaveCurveStyle.HORIZON_ARC && previousStyle == WaveCurveStyle.HORIZON_ARC -> 1f
        curveStyle == WaveCurveStyle.HORIZON_ARC -> morphProgress
        previousStyle == WaveCurveStyle.HORIZON_ARC -> 1f - morphProgress
        else -> 0f
    }

    val infiniteTransition = rememberInfiniteTransition(label = "vertical_waveline_v52_kinetic")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "v_pulse"
    )
    val flowPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "v_flow"
    )
    val ambientBreathState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "v_breath"
    )

    val microPillTextStyle = remember {
        TextStyle(
            fontSize = 8.5.sp,
            lineHeight = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.1).sp
        )
    }
    val nowMonoStyle = remember {
        microPillTextStyle.copy(fontFamily = FontFamily.Monospace)
    }
    val vClusterCountStyle = remember(waveColors.waveBaseStart) {
        microPillTextStyle.copy(
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            color = waveColors.waveBaseStart
        )
    }

    val latestColumnYsRef = remember { mutableStateOf<List<Float>>(emptyList()) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        waveColors.canvasBackgroundTop,
                        waveColors.canvasBackgroundBottom
                    )
                )
            )
            // Two-finger anchored vertical pinch-to-zoom on Initial pass (never fights 1-finger verticalScroll!)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var isPinching = false
                    var anchor: VerticalZoomAnchor? = null
                    try {
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val focalY = if (centroid != Offset.Unspecified) centroid.y else size.height * 0.5f
                                val zoomChange = event.calculateZoom()
                                if (!isPinching) {
                                    isPinching = true
                                    isZoomInteracting = true
                                    zoomAnimJob?.cancel()
                                    anchor = StarBridgeGeometry.captureVerticalZoomAnchor(
                                        scrollPx = scrollState.value.toFloat(),
                                        anchorViewportPx = focalY,
                                        columnYsPx = latestColumnYsRef.value,
                                        zoom = zoomScale
                                    )
                                }
                                if (abs(zoomChange - 1f) > 0.001f) {
                                    val newZoom = (zoomScale * zoomChange).coerceIn(V_MIN_ZOOM, V_MAX_ZOOM)
                                    if (abs(newZoom - zoomScale) > 0.0004f) {
                                        zoomAnchorHolder.pendingAnchor = anchor
                                        zoomAnchorHolder.pendingViewportY = focalY
                                        zoomScale = newZoom
                                    }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (isPinching) {
                                isPinching = false
                                isZoomInteracting = false
                            }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        if (isPinching) {
                            isZoomInteracting = false
                        }
                    }
                }
            }
    ) {
        val viewportWidthDp = maxWidth
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val densityPx = density.density

        val timeColumns = remember(layout.timeColumns, layout.nodes) {
            if (layout.timeColumns.isNotEmpty()) layout.timeColumns
            else layout.nodes.groupBy { it.columnIndex }.toSortedMap().values.mapIndexed { idx, group ->
                TimeColumnLayout(idx, group.first().timestampMillis, group.first().xDp, group)
            }
        }
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }
        val regularVSpans = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val longVSpans = remember(layout.spanArcs) { layout.spanArcs.filter { it.isLongSpan } }

        // Semantic card heights (independent of zoomScale -> ZERO card re-measures during vertical pinch!)
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val heroCardHeightDp = (78f * fontScaleFactor).dp
        val standardCardHeightDp = (68f * fontScaleFactor).dp
        val compactCardHeightDp = (58f * fontScaleFactor).dp
        val singleCardHeightDp = standardCardHeightDp
        val groupHeaderHeightDp = (26f * fontScaleFactor).dp
        val groupRowHeightDp = (42f * fontScaleFactor).dp
        val groupFooterHeightDp = (22f * fontScaleFactor).dp

        fun verticalCardTierFor(node: WaveNodeLayout): VerticalCardTier {
            val t = node.taskWithDetails.task
            return when {
                t.isCompleted || node.isDimmed -> VerticalCardTier.COMPACT
                focusedTaskId == t.id ||
                    node.urgency == TaskUrgency.OVERDUE ||
                    node.urgency == TaskUrgency.CRITICAL ||
                    node.urgency == TaskUrgency.IN_PROGRESS ||
                    node.taskWithDetails.totalSubtaskCount > 0 -> VerticalCardTier.HERO
                else -> VerticalCardTier.STANDARD
            }
        }

        fun columnCardHeightDp(col: TimeColumnLayout) = if (col.nodes.size <= 1) {
            val node = col.nodes.firstOrNull()
            when (if (node != null) verticalCardTierFor(node) else VerticalCardTier.STANDARD) {
                VerticalCardTier.HERO -> heroCardHeightDp
                VerticalCardTier.STANDARD -> standardCardHeightDp
                VerticalCardTier.COMPACT -> compactCardHeightDp
            }
        } else {
            val visibleRows = min(col.nodes.size, 3)
            val extraFooter = if (col.nodes.size > 3) groupFooterHeightDp else 0.dp
            groupHeaderHeightDp + groupRowHeightDp * visibleRows + extraFooter + 12.dp
        }
        val columnHeightsPx = remember(timeColumns, fontScaleFactor, density, focusedTaskId) {
            timeColumns.map { with(density) { columnCardHeightDp(it).toPx() } }
        }

        val zoneId = remember { ZoneId.systemDefault() }
        val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val today = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
        }
        val nowTimeText = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFormatter)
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
        val dayLabelsByColIdx = remember(timeColumns, today, zoneId) {
            timeColumns.mapIndexedNotNull { idx, col ->
                if (!isNewDayFlags[idx]) null
                else {
                    val d = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).toLocalDate()
                    idx to (UrgencyCalculator.formatDayBadge(d, today) to (d == today))
                }
            }.toMap()
        }

        // =========================================================================================
        // TIER 1: PRE-MEASURED VERTICAL TEXT CACHE (NO zoomScale dependency -> 0 TextMeasurer on zoom!)
        // =========================================================================================
        val premeasured = remember(layout, nowTimeText, dayLabelsByColIdx, density, textMeasurer, vClusterCountStyle) {
            val pillPadHPx = 5.5f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val cache = HashMap<String, VMeasuredLabel>()
            fun mPill(text: String): VMeasuredLabel = cache.getOrPut(text) {
                val m = textMeasurer.measure(text, microPillTextStyle)
                VMeasuredLabel(text, m.size.width + pillPadHPx * 2f + pillBorderExtraPx, m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
            }
            val regDurs = HashMap<Long, VMeasuredLabel>(regularVSpans.size)
            regularVSpans.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                regDurs[arc.taskId] = mPill(UrgencyCalculator.formatSpanDuration(s, e))
            }
            val pStarts = HashMap<Long, VMeasuredLabel>(longVSpans.size)
            val pEnds = HashMap<Long, VMeasuredLabel>(longVSpans.size)
            val endMeasured = mPill("↑ 起点")
            longVSpans.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                pStarts[arc.taskId] = mPill("跨${UrgencyCalculator.formatShortPortalDuration(s, e)} ↓")
                pEnds[arc.taskId] = endMeasured
            }
            val dayWs = HashMap<Int, Float>(dayLabelsByColIdx.size)
            dayLabelsByColIdx.forEach { (colIdx, pair) ->
                dayWs[colIdx] = textMeasurer.measure(pair.first, microPillTextStyle).size.width + 20f * densityPx
            }
            val nowFullLabel = "此刻 $nowTimeText"
            val fm = textMeasurer.measure(nowFullLabel, nowMonoStyle)
            val cm = textMeasurer.measure(nowTimeText, nowMonoStyle)
            val clusterLayouts = HashMap<Int, TextLayoutResult>()
            timeColumns.forEach { col ->
                if (col.nodes.size >= 3 && !clusterLayouts.containsKey(col.nodes.size)) {
                    clusterLayouts[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", vClusterCountStyle)
                }
            }
            PremeasuredVerticalTexts(
                regularDurations = regDurs,
                portalStarts = pStarts,
                portalEnds = pEnds,
                dayWidthsPx = dayWs,
                nowFull = VMeasuredLabel(nowFullLabel, fm.size.width + 18f * densityPx, fm.size.height + 6f * densityPx),
                nowCompact = VMeasuredLabel(nowTimeText, cm.size.width + 18f * densityPx, cm.size.height + 6f * densityPx),
                clusterCountLayouts = clusterLayouts
            )
        }

        // =========================================================================================
        // TIER 2: @Immutable VERTICAL CARD MODELS (NO zoomScale key -> 0 card recompositions!)
        // =========================================================================================
        val cardModels = remember(timeColumns, nowMinuteBucket, focusedTaskId, fontScaleFactor) {
            timeColumns.mapIndexed { idx, col ->
                val hDp = columnCardHeightDp(col)
                if (col.nodes.size == 1) {
                    val node = col.nodes.first()
                    val task = node.taskWithDetails.task
                    val cat = node.taskWithDetails.category
                    val tier = verticalCardTierFor(node)
                    VerticalColumnCardModel.Single(
                        VerticalSingleCardModel(
                            key = node.nodeKey,
                            columnIndex = idx,
                            taskId = task.id,
                            title = task.title,
                            timeClockOnly = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).format(clockFormatter),
                            shortTypeLabel = node.nodeType.shortLabel,
                            countdownText = UrgencyCalculator.formatCountdown(node.timestampMillis, nowMillis, node.nodeType, task.isCompleted),
                            categoryName = cat?.name,
                            categoryColorArgb = cat?.colorHex ?: 0xFF38BDF8L,
                            isStart = node.nodeType == TimelineNodeType.START,
                            isPaired = node.isPaired,
                            isCompleted = task.isCompleted,
                            isDimmed = node.isDimmed,
                            urgency = node.urgency,
                            completedSubtasks = node.taskWithDetails.completedSubtaskCount,
                            totalSubtasks = node.taskWithDetails.totalSubtaskCount,
                            isFocused = focusedTaskId == task.id,
                            tier = tier,
                            heightDp = hDp
                        )
                    )
                } else {
                    VerticalColumnCardModel.Group(
                        VerticalGroupCardModel(
                            key = "vgrp_${col.columnIndex}_${col.timestampMillis}",
                            columnIndex = idx,
                            clockOnly = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter),
                            totalNodeCount = col.nodes.size,
                            allDimmed = col.nodes.all { it.isDimmed },
                            anyFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId },
                            rows = col.nodes.take(3).map { node ->
                                val t = node.taskWithDetails.task
                                val c = node.taskWithDetails.category
                                VerticalGroupRowModel(
                                    taskId = t.id,
                                    title = t.title,
                                    shortTypeLabel = node.nodeType.shortLabel,
                                    countdownText = UrgencyCalculator.formatCountdown(node.timestampMillis, nowMillis, node.nodeType, t.isCompleted),
                                    categoryName = c?.name,
                                    categoryColorArgb = c?.colorHex ?: 0xFF38BDF8L,
                                    isStart = node.nodeType == TimelineNodeType.START,
                                    isCompleted = t.isCompleted,
                                    isDimmed = node.isDimmed
                                )
                            },
                            heightDp = hDp
                        )
                    )
                }
            }
        }

        val verticalScaleRatio = 0.74f * zoomScale
        val topFloorPx = 18f * densityPx
        val dayHeaderBandPx = (28f * fontScaleFactor) * densityPx
        val minCardGapPx = 10f * densityPx
        val bottomPaddingPx = 96f * densityPx
        val startOffsetPx = topFloorPx + dayHeaderBandPx + with(density) { singleCardHeightDp.toPx() * 0.5f }
        val halfWavePx = layout.halfWaveLengthDp * verticalScaleRatio * densityPx

        val spineCenterXPx = (viewportWidthPx * 0.32f).coerceIn(106f * densityPx, 146f * densityPx)
        val waveAmplitudeXPx = (spineCenterXPx * 0.20f).coerceIn(11f * densityPx, 22f * densityPx)
        val cardLeftEdgePx = spineCenterXPx + waveAmplitudeXPx + 18f * densityPx
        val cardRightMarginPx = 12f * densityPx
        val cardTotalWidthDp = with(density) {
            (viewportWidthPx - cardLeftEdgePx - cardRightMarginPx).coerceAtLeast(168.dp.toPx()).toDp()
        }
        val regularVLaneStepPx = 6.6f * densityPx

        // =========================================================================================
        // TIER 3: ULTRA-FAST VERTICAL STAGE CACHE (0ms PillPlacer/TextMeasurer during zoom!)
        // =========================================================================================
        val stage = remember(
            layout,
            curveStyle,
            previousStyle,
            morphProgress,
            zoomScale,
            isZoomInteracting,
            viewportWidthPx,
            viewportHeightPx,
            density,
            focusedTaskId,
            premeasured
        ) {
            fun rawMapY(xDp: Float): Float =
                startOffsetPx + (xDp - layout.startOffsetDp) * verticalScaleRatio * densityPx

            val flowResolution = StarBridgeGeometry.resolveVerticalColumnYs(
                rawColumnYs = timeColumns.map { rawMapY(it.xDp) },
                columnHeightsPx = columnHeightsPx,
                isNewDayFlags = isNewDayFlags,
                dayHeaderBandPx = dayHeaderBandPx,
                minCardGapPx = minCardGapPx,
                topFloorPx = topFloorPx
            )
            val columnYsPx = flowResolution.columnYs
            val cardTopsPx = IntArray(timeColumns.size) { idx ->
                (columnYsPx[idx] - columnHeightsPx[idx] * 0.5f).coerceAtLeast(4f).roundToInt()
            }

            fun mapResolvedY(xDp: Float): Float {
                if (timeColumns.isEmpty()) return rawMapY(xDp)
                val firstCol = timeColumns.first()
                if (xDp <= firstCol.xDp) {
                    return (columnYsPx.first() - ((firstCol.xDp - xDp) * verticalScaleRatio * densityPx))
                        .coerceAtLeast(22f * densityPx)
                }
                val lastIdx = timeColumns.lastIndex
                val lastCol = timeColumns[lastIdx]
                if (xDp >= lastCol.xDp) {
                    return columnYsPx[lastIdx] + ((xDp - lastCol.xDp) * verticalScaleRatio * densityPx)
                }
                for (i in 0 until lastIdx) {
                    val c0 = timeColumns[i]
                    val c1 = timeColumns[i + 1]
                    if (xDp in c0.xDp..c1.xDp) {
                        val span = (c1.xDp - c0.xDp).coerceAtLeast(0.5f)
                        val frac = ((xDp - c0.xDp) / span).coerceIn(0f, 1f)
                        return columnYsPx[i] + frac * (columnYsPx[i + 1] - columnYsPx[i])
                    }
                }
                return columnYsPx.first()
            }

            fun evalWaveX(y: Float): Float {
                val u = WaveLayoutEngine.wavePhaseU(
                    pos = y,
                    nodePositions = columnYsPx,
                    startOffset = startOffsetPx,
                    halfWaveLength = halfWavePx
                )
                return WaveLayoutEngine.morphedWaveYForPhase(
                    u = u,
                    centerY = spineCenterXPx,
                    amplitude = waveAmplitudeXPx,
                    fromStyle = previousStyle,
                    toStyle = curveStyle,
                    progress = morphProgress
                )
            }

            val columnXsPx = timeColumns.indices.map { i ->
                WaveLayoutEngine.morphedWaveYForPhase(
                    u = i.toDouble(),
                    centerY = spineCenterXPx,
                    amplitude = waveAmplitudeXPx,
                    fromStyle = previousStyle,
                    toStyle = curveStyle,
                    progress = morphProgress
                )
            }
            val nowYPx = mapResolvedY(layout.nowXDp)
            val nowXPx = evalWaveX(nowYPx)
            val totalHeightPx = maxOf(
                viewportHeightPx + 40f * densityPx,
                max(flowResolution.contentBottomY, nowYPx) + bottomPaddingPx
            )

            val colYByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to columnYsPx[idx] }
            val colXByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to columnXsPx[idx] }
            val regularStartPts = HashMap<Long, GeoPoint>(regularVSpans.size)
            val regularEndPts = HashMap<Long, GeoPoint>(regularVSpans.size)
            for (arc in regularVSpans) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                val sx = sn?.let { colXByIndex[it.columnIndex] } ?: evalWaveX(sy)
                val ex = dn?.let { colXByIndex[it.columnIndex] } ?: evalWaveX(ey)
                regularStartPts[arc.taskId] = GeoPoint(sx, sy)
                regularEndPts[arc.taskId] = GeoPoint(ex, ey)
            }

            val spineMaxExcursionPx = waveAmplitudeXPx * (0.16f * horizonArchFactor + 1f * (1f - horizonArchFactor))
            val safeLeftSkyPx = 10f * densityPx
            val maxLeftStarArchPx = (spineCenterXPx - spineMaxExcursionPx - safeLeftSkyPx)
                .coerceIn(28f * densityPx, 86f * densityPx)

            val vNodeObstacles = timeColumns.mapIndexed { idx, col ->
                val ny = columnYsPx[idx]
                val nx = columnXsPx[idx]
                when {
                    col.nodes.size >= 3 -> NodeObstacle(nx, ny, 12.5f * densityPx, 19.5f * densityPx)
                    col.nodes.size == 2 -> NodeObstacle(nx, ny, 12f * densityPx, 15.5f * densityPx)
                    else -> NodeObstacle(nx, ny, 9.5f * densityPx, 9.5f * densityPx)
                }
            }
            val vFilaments = if (isZoomInteracting) emptyList() else timeColumns.indices.map { idx ->
                HorizontalFilamentObstacle(columnYsPx[idx], columnXsPx[idx], cardLeftEdgePx)
            }

            val resolvedVBridges = StarBridgeGeometry.resolveVerticalRegularBridges(
                regularArcs = regularVSpans,
                startPoints = regularStartPts,
                endPoints = regularEndPts,
                spineCenterXPx = spineCenterXPx,
                spineMaxExcursionPx = spineMaxExcursionPx,
                minArchWidthPx = (24f * densityPx).coerceAtMost(maxLeftStarArchPx * 0.65f),
                maxArchWidthPx = maxLeftStarArchPx,
                minTierGapPx = 14f * densityPx,
                baseShoulderPx = 38f * densityPx,
                minShoulderPx = 14f * densityPx,
                intermediateNodes = vNodeObstacles,
                densityScale = densityPx,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )

            val longStartPts = HashMap<Long, GeoPoint>(longVSpans.size)
            val longEndPts = HashMap<Long, GeoPoint>(longVSpans.size)
            for (arc in longVSpans) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                val sx = sn?.let { colXByIndex[it.columnIndex] } ?: evalWaveX(sy)
                val ex = dn?.let { colXByIndex[it.columnIndex] } ?: evalWaveX(ey)
                longStartPts[arc.taskId] = GeoPoint(sx, sy)
                longEndPts[arc.taskId] = GeoPoint(ex, ey)
            }

            val vBaseTailPx = (44f * zoomScale.coerceIn(0.90f, 1.05f)) * densityPx
            val vMinTailPx = 28f * densityPx
            val vFadeTipPx = 10f * densityPx

            val resolvedVLongPortals = if (isZoomInteracting && settledVPortalLaneDeltaCache.isNotEmpty()) {
                longVSpans.mapNotNull { arc ->
                    val sp = longStartPts[arc.taskId] ?: return@mapNotNull null
                    val ep = longEndPts[arc.taskId] ?: return@mapNotNull null
                    val sy = min(sp.y, ep.y)
                    val ey = max(sp.y, ep.y)
                    val sx = if (sp.y <= ep.y) sp.x else ep.x
                    val ex = if (sp.y <= ep.y) ep.x else sp.x
                    val spanH = ey - sy
                    if (spanH < 24f * densityPx) return@mapNotNull null
                    val cached = settledVPortalLaneDeltaCache[arc.taskId]
                    val sDelta = cached?.first ?: (-22f * densityPx)
                    val eDelta = cached?.second ?: (-22f * densityPx)
                    val sTail = vBaseTailPx.coerceAtMost(spanH * 0.24f).coerceAtLeast(vMinTailPx.coerceAtMost(spanH * 0.28f))
                    val eTail = vBaseTailPx.coerceAtMost(spanH * 0.24f).coerceAtLeast(vMinTailPx.coerceAtMost(spanH * 0.28f))
                    ResolvedVerticalPortal(
                        arc, sy, sx, ey, ex,
                        startLaneX = (sx + sDelta).coerceAtLeast(safeLeftSkyPx),
                        startTailLen = sTail,
                        endLaneX = (ex + eDelta).coerceAtLeast(safeLeftSkyPx),
                        endTailLen = eTail,
                        fadeTipPx = vFadeTipPx,
                        focusedLaneX = safeLeftSkyPx
                    )
                }
            } else {
                val solved = StarBridgeGeometry.resolveVerticalLongPortals(
                    longArcs = longVSpans,
                    startPoints = longStartPts,
                    endPoints = longEndPts,
                    sortedColumnYs = columnYsPx,
                    regularBridges = resolvedVBridges,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularVLaneStepPx,
                    safeLeftX = safeLeftSkyPx,
                    waveClearPx = 12f * densityPx,
                    bridgeAvoidPx = 8.5f * densityPx,
                    baseTailLenPx = vBaseTailPx,
                    minTailLenPx = vMinTailPx,
                    fadeTipPx = vFadeTipPx,
                    evalWaveX = ::evalWaveX,
                    nodeObstacles = vNodeObstacles,
                    densityScale = densityPx
                )
                solved.forEach { p ->
                    settledVPortalLaneDeltaCache[p.arc.taskId] = (p.startLaneX - p.sx) to (p.endLaneX - p.ex)
                }
                solved
            }

            val baseWavePath = buildSegmentVerticalWavePath(
                totalHeightPx = totalHeightPx,
                columnYsPx = columnYsPx,
                startOffsetPx = startOffsetPx,
                halfWavePx = halfWavePx,
                spineCenterXPx = spineCenterXPx,
                amplitudeXPx = waveAmplitudeXPx,
                fromStyle = previousStyle,
                toStyle = curveStyle,
                morphProgress = morphProgress
            )

            val orderedVBridges = resolvedVBridges.sortedBy { b ->
                when {
                    focusedTaskId == b.arc.taskId -> 3
                    (if (horizonArchFactor > 0.5f) b.isOverflowFolded else b.arc.isOverflowFolded) -> 0
                    b.isDemotedToTrack -> 1
                    else -> 2
                }
            }
            val bridgeDraws = orderedVBridges.map { bridge ->
                val (startDelta, endDelta) = computeVerticalBridgeTurnoutDeltas(
                    bridge = bridge,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularVLaneStepPx,
                    baseWaveX = ::evalWaveX
                )
                val turnoutLenPx = 18f * densityPx
                fun arcX(y: Float) = evalVisualVerticalBridgeX(
                    bridge = bridge,
                    y = y,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularVLaneStepPx,
                    turnoutLenPx = turnoutLenPx,
                    startDelta = startDelta,
                    endDelta = endDelta,
                    baseWaveX = ::evalWaveX
                )
                val samples = when {
                    (bridge.hasCoupledRibbon || bridge.coupledStarXs != null) && horizonArchFactor > 0.05f ->
                        (bridge.coupledStarXs?.lastIndex ?: 40).coerceIn(40, 88)
                    !bridge.isDemotedToTrack && horizonArchFactor > 0.99f -> 28
                    else -> (bridge.arc.slotDistance * 18).coerceIn(40, 128)
                }
                val fullPath = buildFixedSampleVerticalPath(bridge.sy, bridge.ey, samples, ::arcX)
                val arc = bridge.arc
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedY = StarBridgeGeometry.computeAlignedProgressPos(bridge.sy, bridge.ey, nowYPx)
                val alignedX = arcX(alignedY)
                val elapsedSamples = max(8, ((alignedY - bridge.sy) / (bridge.ey - bridge.sy).coerceAtLeast(1f) * samples).roundToInt())
                val elapsedPath = if (isActiveNow && alignedY > bridge.sy + 1f) {
                    buildFixedSampleVerticalPath(bridge.sy, alignedY, elapsedSamples, ::arcX)
                } else null
                val remainingPath = if (isActiveNow && alignedY < bridge.ey - 1f) {
                    buildFixedSampleVerticalPath(alignedY, bridge.ey, max(8, samples - elapsedSamples), ::arcX)
                } else null
                CachedVerticalBridgeDraw(
                    bridge = bridge,
                    fullPath = fullPath,
                    elapsedPath = elapsedPath,
                    remainingPath = remainingPath,
                    progressEndX = alignedX,
                    progressEndY = alignedY,
                    isNowAlignedActive = isActiveNow,
                    startTurnoutDelta = startDelta,
                    endTurnoutDelta = endDelta
                )
            }

            val portalDraws = resolvedVLongPortals.map { portal ->
                val arc = portal.arc
                val startEndY = portal.sy + portal.startTailLen
                fun launchX(y: Float) = StarBridgeGeometry.evalQuarterArchVerticalPortalX(
                    y, portal.sy, portal.sx, portal.startLaneX, portal.startTailLen, isStart = true
                )
                val launchFull = buildFixedSampleVerticalPath(portal.sy, startEndY, 10, ::launchX)
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val launchInsideNow = isActiveNow && nowYPx > portal.sy + 1f && nowYPx < startEndY - 1f
                val launchLit = if (launchInsideNow) buildFixedSampleVerticalPath(portal.sy, nowYPx, 8, ::launchX) else null
                val launchFuture = if (launchInsideNow) buildFixedSampleVerticalPath(nowYPx, startEndY, 8, ::launchX) else null
                val launchNowPt = if (launchInsideNow) Offset(launchX(nowYPx), nowYPx) else null

                val endStartY = portal.ey - portal.endTailLen
                fun landX(y: Float) = StarBridgeGeometry.evalQuarterArchVerticalPortalX(
                    y, portal.ey, portal.ex, portal.endLaneX, portal.endTailLen, isStart = false
                )
                val landFull = buildFixedSampleVerticalPath(endStartY, portal.ey, 10, ::landX)
                val landFullyBefore = isActiveNow && nowYPx <= endStartY + 1f
                val landInsideNow = isActiveNow && nowYPx > endStartY + 1f && nowYPx < portal.ey - 1f
                val landLit = if (landInsideNow) buildFixedSampleVerticalPath(endStartY, nowYPx, 8, ::landX) else null
                val landFuture = if (landInsideNow) buildFixedSampleVerticalPath(nowYPx, portal.ey, 8, ::landX) else null
                val landNowPt = if (landInsideNow) Offset(landX(nowYPx), nowYPx) else null

                val isFocused = focusedTaskId == arc.taskId
                var focusedFull: Path? = null
                var focusedLit: Path? = null
                var focusedFuture: Path? = null
                var focusedNowPt: Offset? = null
                if (isFocused) {
                    fun fX(y: Float) = StarBridgeGeometry.evalFocusedLongLinkX(
                        y, portal.sy, portal.sx, portal.ey, portal.ex, portal.focusedLaneX
                    )
                    focusedFull = buildFixedSampleVerticalPath(portal.sy, portal.ey, 28, ::fX)
                    if (isActiveNow) {
                        val alignedFY = StarBridgeGeometry.computeAlignedProgressPos(portal.sy, portal.ey, nowYPx)
                        if (alignedFY > portal.sy + 1f) focusedLit = buildFixedSampleVerticalPath(portal.sy, alignedFY, 18, ::fX)
                        if (alignedFY < portal.ey - 1f) focusedFuture = buildFixedSampleVerticalPath(alignedFY, portal.ey, 18, ::fX)
                        focusedNowPt = Offset(fX(alignedFY), alignedFY)
                    }
                }
                CachedVerticalPortalDraw(
                    portal, launchFull, launchLit, launchFuture, launchNowPt,
                    landFull, landLit, landFuture, landNowPt, landFullyBefore,
                    focusedFull, focusedLit, focusedFuture, focusedNowPt
                )
            }

            // NOW pill + micro-pills: skipped during active zoom (0ms!) and solved cleanly ONCE on settle!
            val vPillLodAlpha = ((zoomScale - 0.80f) / 0.14f).coerceIn(0f, 1f)
            val vMinLeftPx = 4f * densityPx
            val vMaxRightPx = cardLeftEdgePx - 5f * densityPx
            var placedNowBadge: PlacedVerticalNowBadge? = null
            val placedPills = mutableListOf<PlacedVerticalMicroPill>()

            if (!isZoomInteracting) {
                val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
                    corridorMinX = vMinLeftPx,
                    corridorMaxX = vMaxRightPx,
                    canvasMinY = 8f * densityPx,
                    canvasMaxY = totalHeightPx - 8f * densityPx,
                    regularBridges = resolvedVBridges,
                    longPortals = resolvedVLongPortals,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularVLaneStepPx,
                    nodeObstacles = vNodeObstacles,
                    filaments = vFilaments,
                    nowXPx = nowXPx,
                    nowYPx = nowYPx,
                    nowDotRadiusPx = 13f * densityPx,
                    bridgePadPx = 6f * densityPx,
                    spinePadPx = 6.5f * densityPx,
                    nodePadPx = 6.5f * densityPx,
                    filamentPadYPx = 5.5f * densityPx,
                    pillGapPx = 4.5f * densityPx,
                    evalWaveX = ::evalWaveX,
                    focusedLongPortalTaskId = focusedTaskId,
                    densityScale = densityPx
                )

                val nowFullW = premeasured.nowFull.widthPx
                val nowFullH = premeasured.nowFull.heightPx
                val nowCompactW = premeasured.nowCompact.widthPx
                val nowCompactH = premeasured.nowCompact.heightPx
                val nowHalfH = nowFullH * 0.5f
                val nowRightGuardPx = 5f * densityPx
                val nowRightLeftPx = (viewportWidthPx - nowFullW - cardRightMarginPx).coerceAtLeast(cardLeftEdgePx)

                val nowHitsAnyCard = timeColumns.indices.any { idx ->
                    val halfH = columnHeightsPx[idx] * 0.5f
                    nowYPx in (columnYsPx[idx] - halfH - nowHalfH - nowRightGuardPx)..(columnYsPx[idx] + halfH + nowHalfH + nowRightGuardPx)
                }
                val nowHitsAnyDayHeader = flowResolution.dayHeaderYs.entries.any { (colIdx, headerCenterY) ->
                    val headerHalfH = 12f * densityPx
                    if (nowYPx !in (headerCenterY - headerHalfH - nowHalfH - nowRightGuardPx)..(headerCenterY + headerHalfH + nowHalfH + nowRightGuardPx)) {
                        false
                    } else {
                        val dayW = premeasured.dayWidthsPx[colIdx] ?: (48f * densityPx)
                        val dayRightX = cardLeftEdgePx + dayW
                        dayRightX + 8f * densityPx > nowRightLeftPx
                    }
                }

                fun tryPlaceNowInLeftSky(widthPx: Float, heightPx: Float): GeoPoint? {
                    val hw = widthPx * 0.5f
                    val minCx = vMinLeftPx + hw + 1f
                    val maxCx = (nowXPx - 14f * densityPx - hw).coerceAtLeast(minCx)
                    val xSteps = listOf(minCx, maxCx, (minCx + maxCx) * 0.5f, minCx + (maxCx - minCx) * 0.25f, minCx + (maxCx - minCx) * 0.75f)
                    val cands = buildList {
                        for (dyDp in listOf(0f, -18f, 18f, -34f, 34f, -52f, 52f, -72f, 72f)) {
                            val cy = nowYPx + dyDp * densityPx
                            for (cx in xSteps) add(GeoPoint(cx, cy))
                        }
                    }
                    return vPlacer.tryPlace(cands, widthPx, heightPx, GeoPoint(minCx, nowYPx), avoidNowLine = false, allowNowLineFallback = true)
                }

                placedNowBadge = if (!nowHitsAnyCard && !nowHitsAnyDayHeader) {
                    PlacedVerticalNowBadge(
                        center = GeoPoint(nowRightLeftPx + nowFullW * 0.5f, nowYPx.coerceAtLeast(nowHalfH + 4f)),
                        label = premeasured.nowFull.text,
                        w = nowFullW,
                        h = nowFullH
                    )
                } else {
                    tryPlaceNowInLeftSky(nowFullW, nowFullH)?.let {
                        PlacedVerticalNowBadge(it, premeasured.nowFull.text, nowFullW, nowFullH)
                    } ?: tryPlaceNowInLeftSky(nowCompactW, nowCompactH)?.let {
                        PlacedVerticalNowBadge(it, premeasured.nowCompact.text, nowCompactW, nowCompactH)
                    }
                }

                if (vPillLodAlpha >= 0.05f || focusedTaskId != null) {
                    resolvedVBridges.forEach { bridge ->
                        val arc = bridge.arc
                        val isTaskFocused = focusedTaskId == arc.taskId
                        val isSuppressed = if (horizonArchFactor >= 0.5f) {
                            bridge.isDemotedToTrack || bridge.isOverflowFolded
                        } else {
                            arc.isOverflowFolded
                        }
                        if (isSuppressed && !isTaskFocused) return@forEach
                        val effectiveLod = if (isTaskFocused) 1f else vPillLodAlpha
                        if (effectiveLod < 0.05f) return@forEach
                        val measured = premeasured.regularDurations[arc.taskId] ?: return@forEach
                        if (bridge.ey - bridge.sy < 58f * densityPx) return@forEach

                        val catColor = Color(arc.categoryColorHex)
                        val pw = measured.widthPx
                        val ph = measured.heightPx
                        val halfW = pw * 0.5f
                        val midY = (bridge.sy + bridge.ey) * 0.5f
                        val midX = StarBridgeGeometry.evalVerticalBridgeX(
                            bridge, midY, horizonArchFactor, regularVLaneStepPx, ::evalWaveX
                        )
                        val candidates = buildList {
                            for (t in listOf(0.50f, 0.44f, 0.56f, 0.36f, 0.64f)) {
                                val cy = bridge.sy + (bridge.ey - bridge.sy) * t
                                var minX = Float.POSITIVE_INFINITY
                                var maxX = Float.NEGATIVE_INFINITY
                                for (k in 0..4) {
                                    val sampleY = (cy - ph * 0.5f + ph * (k / 4f)).coerceIn(bridge.sy, bridge.ey)
                                    val ax = StarBridgeGeometry.evalVerticalBridgeX(
                                        bridge, sampleY, horizonArchFactor, regularVLaneStepPx, ::evalWaveX
                                    )
                                    if (ax < minX) minX = ax
                                    if (ax > maxX) maxX = ax
                                }
                                for (gapDp in listOf(7f, 12f)) {
                                    val gap = gapDp * densityPx
                                    add(GeoPoint(maxX + gap + halfW, cy))
                                    add(GeoPoint(minX - gap - halfW, cy))
                                }
                                add(GeoPoint(vMaxRightPx - halfW - 2f, cy))
                                add(GeoPoint(vMinLeftPx + halfW + 2f, cy))
                            }
                        }
                        vPlacer.tryPlace(candidates, pw, ph, GeoPoint(midX, midY))?.let { chosen ->
                            placedPills.add(
                                PlacedVerticalMicroPill(
                                    key = "vdur_${arc.taskId}",
                                    label = measured.text,
                                    accentColor = catColor,
                                    widthPx = pw,
                                    heightPx = ph,
                                    center = chosen,
                                    alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                    isDimmed = arc.isDimmed,
                                    taskId = arc.taskId,
                                    jumpTargetXDp = null
                                )
                            )
                        }
                    }

                    resolvedVLongPortals.forEach { portal ->
                        val arc = portal.arc
                        val isTaskFocused = focusedTaskId == arc.taskId
                        val effectiveLod = if (isTaskFocused) 1f else vPillLodAlpha
                        if (effectiveLod < 0.05f) return@forEach
                        val sm = premeasured.portalStarts[arc.taskId] ?: return@forEach
                        val em = premeasured.portalEnds[arc.taskId] ?: return@forEach
                        val catColor = Color(arc.categoryColorHex)

                        val sHalfW = sm.widthPx * 0.5f
                        val startTipY = portal.sy + portal.startTailLen + portal.startFadeTipPx
                        val startXs = listOf(
                            portal.startLaneX + 8f * densityPx + sHalfW,
                            vMaxRightPx - sHalfW - 2f,
                            vMinLeftPx + sHalfW + 2f,
                            portal.sx - 14f * densityPx - sHalfW
                        )
                        val startCandidates = buildList {
                            for (dyDp in listOf(20f, 32f, 44f, 56f, -20f)) {
                                val cy = portal.sy + dyDp * densityPx
                                for (cx in startXs) add(GeoPoint(cx, cy))
                            }
                            add(GeoPoint(portal.startLaneX + sHalfW, startTipY + sm.heightPx * 0.5f + 6f * densityPx))
                        }
                        vPlacer.tryPlace(startCandidates, sm.widthPx, sm.heightPx, GeoPoint(portal.sx, portal.sy + 18f * densityPx))?.let { startPos ->
                            placedPills.add(
                                PlacedVerticalMicroPill(
                                    key = "vpstart_${arc.taskId}",
                                    label = sm.text,
                                    accentColor = catColor,
                                    widthPx = sm.widthPx,
                                    heightPx = sm.heightPx,
                                    center = startPos,
                                    alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                    isDimmed = arc.isDimmed,
                                    taskId = arc.taskId,
                                    jumpTargetXDp = arc.endXDp
                                )
                            )
                        }

                        val eHalfW = em.widthPx * 0.5f
                        val endTipY = portal.ey - portal.endTailLen - portal.endFadeTipPx
                        val endXs = listOf(
                            portal.endLaneX + 8f * densityPx + eHalfW,
                            vMaxRightPx - eHalfW - 2f,
                            vMinLeftPx + eHalfW + 2f,
                            portal.ex - 14f * densityPx - eHalfW
                        )
                        val endCandidates = buildList {
                            for (dyDp in listOf(20f, 32f, 44f, 56f, -20f)) {
                                val cy = portal.ey - dyDp * densityPx
                                for (cx in endXs) add(GeoPoint(cx, cy))
                            }
                            add(GeoPoint(portal.endLaneX + eHalfW, endTipY - em.heightPx * 0.5f - 6f * densityPx))
                        }
                        vPlacer.tryPlace(endCandidates, em.widthPx, em.heightPx, GeoPoint(portal.ex, portal.ey - 18f * densityPx))?.let { endPos ->
                            placedPills.add(
                                PlacedVerticalMicroPill(
                                    key = "vpend_${arc.taskId}",
                                    label = em.text,
                                    accentColor = catColor,
                                    widthPx = em.widthPx,
                                    heightPx = em.heightPx,
                                    center = endPos,
                                    alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                    isDimmed = arc.isDimmed,
                                    taskId = arc.taskId,
                                    jumpTargetXDp = arc.startXDp
                                )
                            )
                        }
                    }
                }
            }

            VerticalStageCache(
                flowResolution = flowResolution,
                columnYsPx = columnYsPx,
                columnXsPx = columnXsPx,
                cardTopsPx = cardTopsPx,
                nowXPx = nowXPx,
                nowYPx = nowYPx,
                totalHeightPx = totalHeightPx,
                baseWavePath = baseWavePath,
                resolvedBridges = resolvedVBridges,
                bridgeDraws = bridgeDraws,
                resolvedPortals = resolvedVLongPortals,
                portalDraws = portalDraws,
                placedNowBadge = placedNowBadge,
                placedPills = placedPills
            )
        }

        // Sync fresh columnYsPx & cardTopsPx without recomposing VerticalCardsLayer!
        latestColumnYsRef.value = stage.columnYsPx
        val cardTopsState = remember { mutableStateOf(IntArray(0)) }
        cardTopsState.value = stage.cardTopsPx

        val totalHeightDp = with(density) { stage.totalHeightPx.toDp() }

        fun mapResolvedYForJump(xDp: Float): Float {
            if (timeColumns.isEmpty()) return startOffsetPx + (xDp - layout.startOffsetDp) * verticalScaleRatio * densityPx
            val firstCol = timeColumns.first()
            if (xDp <= firstCol.xDp) {
                return (stage.columnYsPx.first() - ((firstCol.xDp - xDp) * verticalScaleRatio * densityPx))
                    .coerceAtLeast(22f * densityPx)
            }
            val lastIdx = timeColumns.lastIndex
            val lastCol = timeColumns[lastIdx]
            if (xDp >= lastCol.xDp) {
                return stage.columnYsPx[lastIdx] + ((xDp - lastCol.xDp) * verticalScaleRatio * densityPx)
            }
            for (i in 0 until lastIdx) {
                val c0 = timeColumns[i]
                val c1 = timeColumns[i + 1]
                if (xDp in c0.xDp..c1.xDp) {
                    val span = (c1.xDp - c0.xDp).coerceAtLeast(0.5f)
                    val frac = ((xDp - c0.xDp) / span).coerceIn(0f, 1f)
                    return stage.columnYsPx[i] + frac * (stage.columnYsPx[i + 1] - stage.columnYsPx[i])
                }
            }
            return stage.columnYsPx.first()
        }

        fun animateVerticalZoomAnchored(targetZoom: Float) {
            val clamped = targetZoom.coerceIn(V_MIN_ZOOM, V_MAX_ZOOM)
            if (abs(clamped - zoomScale) < 0.002f) return
            zoomAnimJob?.cancel()
            val startZoom = zoomScale
            val focalViewportY = viewportHeightPx * 0.5f
            val anchor = StarBridgeGeometry.captureVerticalZoomAnchor(
                scrollPx = scrollState.value.toFloat(),
                anchorViewportPx = focalViewportY,
                columnYsPx = stage.columnYsPx,
                zoom = startZoom
            )
            zoomAnimJob = coroutineScope.launch {
                isZoomInteracting = true
                try {
                    animate(
                        initialValue = startZoom,
                        targetValue = clamped,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    ) { value, _ ->
                        zoomAnchorHolder.pendingAnchor = anchor
                        zoomAnchorHolder.pendingViewportY = focalViewportY
                        zoomScale = value
                    }
                } finally {
                    isZoomInteracting = false
                }
            }
        }

        val targetNowScrollPx = remember(stage.nowYPx, viewportHeightPx, stage.totalHeightPx) {
            (stage.nowYPx - viewportHeightPx * 0.36f)
                .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                .roundToInt()
        }

        LaunchedEffect(layout.nodes.isNotEmpty(), targetNowScrollPx) {
            if (!hasAutoScrolledInitial && layout.nodes.isNotEmpty()) {
                hasAutoScrolledInitial = true
                scrollState.scrollTo(targetNowScrollPx)
            }
        }
        LaunchedEffect(scrollToNowSignal, targetNowScrollPx) {
            scrollToNowSignal.collect {
                scrollState.animateScrollTo(targetNowScrollPx)
            }
        }
        LaunchedEffect(scrollToXSignal, viewportHeightPx, stage.totalHeightPx, zoomScale, stage.columnYsPx) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (mapResolvedYForJump(targetXDp) - viewportHeightPx * 0.42f)
                    .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        val dotSpacingPx = 28f * densityPx
        val backdropDots = remember(viewportWidthPx, viewportHeightPx, dotSpacingPx) {
            val pts = ArrayList<Offset>()
            var gy = -dotSpacingPx
            val maxY = viewportHeightPx + dotSpacingPx * 2f
            val minX = 14f * densityPx
            val maxX = viewportWidthPx - 10f * densityPx
            while (gy < maxY) {
                var gx = minX
                while (gx < maxX) {
                    pts.add(Offset(gx, gy))
                    gx += dotSpacingPx
                }
                gy += dotSpacingPx
            }
            pts
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val scrollVal = scrollState.value.toFloat()
            val ambientBreath = ambientBreathState.value
            val parallaxY = -scrollVal * 0.14f
            val breathShift = (ambientBreath - 0.5f) * 18.dp.toPx()
            val orb1Y = (size.height * 0.22f + parallaxY % (size.height * 1.4f)) + breathShift
            val orb2Y = (size.height * 0.72f + (parallaxY * 0.65f) % (size.height * 1.4f)) - breathShift

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = 0.11f), Color.Transparent),
                    center = Offset(spineCenterXPx, orb1Y),
                    radius = 180.dp.toPx()
                ),
                radius = 180.dp.toPx(),
                center = Offset(spineCenterXPx, orb1Y)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.76f, orb2Y),
                    radius = 200.dp.toPx()
                ),
                radius = 200.dp.toPx(),
                center = Offset(size.width * 0.76f, orb2Y)
            )

            val dotShiftY = (-(scrollVal * 0.28f)) % dotSpacingPx
            translate(top = dotShiftY) {
                drawPoints(
                    points = backdropDots,
                    pointMode = PointMode.Points,
                    color = waveColors.subtleGuideLine.copy(alpha = 0.20f),
                    strokeWidth = 1.7.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        val haptic = LocalHapticFeedback.current
        val scratchPath = remember { Path() }
        val latestStage by rememberUpdatedState(stage)
        val latestTimeColumns by rememberUpdatedState(timeColumns)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)
        val latestHorizonArchFactor by rememberUpdatedState(horizonArchFactor)
        val latestStartOffsetPx by rememberUpdatedState(startOffsetPx)
        val latestHalfWavePx by rememberUpdatedState(halfWavePx)
        val latestSpineCenterXPx by rememberUpdatedState(spineCenterXPx)
        val latestWaveAmplitudeXPx by rememberUpdatedState(waveAmplitudeXPx)
        val latestPreviousStyle by rememberUpdatedState(previousStyle)
        val latestCurveStyle by rememberUpdatedState(curveStyle)
        val latestMorphProgress by rememberUpdatedState(morphProgress)
        val latestOnNodeClick by rememberUpdatedState(onNodeClick)
        val latestOnNodeFocusToggle by rememberUpdatedState(onNodeFocusToggle)
        val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)

        // Scrollable Vertical Curve Stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeightDp)
                    .layout { measurable, constraints ->
                        @Suppress("UNUSED_VARIABLE")
                        val zoomTick = zoomScale
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                    .onPlaced {
                        val anchor = zoomAnchorHolder.pendingAnchor
                        if (anchor != null) {
                            val desired = StarBridgeGeometry.computeAnchoredVerticalScrollPx(
                                anchor = anchor,
                                anchorViewportPx = zoomAnchorHolder.pendingViewportY,
                                columnYsPx = stage.columnYsPx,
                                newZoom = zoomScale
                            )
                            val clamped = desired.roundToInt().coerceIn(0, scrollState.maxValue)
                            val delta = (clamped - scrollState.value).toFloat()
                            if (abs(delta) >= 0.5f) {
                                scrollState.dispatchRawDelta(delta)
                            }
                            zoomAnchorHolder.pendingAnchor = null
                        }
                    }
            ) {
                // 1. Vertical Curve Vector Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            fun findHitVBridgeTaskId(offset: Offset, hitTol: Float): Long? {
                                val s = latestStage
                                val hitLong = s.resolvedPortals
                                    .mapNotNull { p ->
                                        val startDist = if (offset.y in p.sy..(p.sy + p.startTailLen + p.startFadeTipPx)) {
                                            abs(offset.x - StarBridgeGeometry.evalQuarterArchVerticalPortalX(offset.y, p.sy, p.sx, p.startLaneX, p.startTailLen, isStart = true))
                                        } else Float.POSITIVE_INFINITY
                                        val endDist = if (offset.y in (p.ey - p.endTailLen - p.endFadeTipPx)..p.ey) {
                                            abs(offset.x - StarBridgeGeometry.evalQuarterArchVerticalPortalX(offset.y, p.ey, p.ex, p.endLaneX, p.endTailLen, isStart = false))
                                        } else Float.POSITIVE_INFINITY
                                        val d = min(startDist, endDist)
                                        if (d <= hitTol) p to d else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitLong != null) return hitLong.arc.taskId

                                val evalW: (Float) -> Float = { y ->
                                    val u = WaveLayoutEngine.wavePhaseU(y, s.columnYsPx, latestStartOffsetPx, latestHalfWavePx)
                                    WaveLayoutEngine.morphedWaveYForPhase(
                                        u, latestSpineCenterXPx, latestWaveAmplitudeXPx, latestPreviousStyle, latestCurveStyle, latestMorphProgress
                                    )
                                }
                                return s.resolvedBridges
                                    .mapNotNull { bridge ->
                                        if (offset.y in (bridge.sy - 10f)..(bridge.ey + 10f)) {
                                            val wx = StarBridgeGeometry.evalVerticalBridgeX(
                                                bridge = bridge,
                                                y = offset.y,
                                                horizonArchFactor = latestHorizonArchFactor,
                                                laneStepPx = regularVLaneStepPx,
                                                baseWaveX = evalW
                                            )
                                            val d = abs(offset.x - wx)
                                            if (d <= hitTol) {
                                                val folded = if (latestHorizonArchFactor > 0.5f) bridge.isOverflowFolded else bridge.arc.isOverflowFolded
                                                val score = d + (if (folded) 5.dp.toPx() else if (bridge.isDemotedToTrack && latestHorizonArchFactor > 0.5f) 2.5.dp.toPx() else 0f)
                                                bridge to score
                                            } else null
                                        } else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                    ?.arc
                                    ?.taskId
                            }

                            detectTapGestures(
                                onLongPress = { pressOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val hitRadius = 32.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx.getOrNull(i) ?: continue
                                        val cy = s.columnYsPx.getOrNull(i) ?: continue
                                        val d = hypot(pressOffset.x - cx, pressOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadius) {
                                        val col = cols[bestIdx]
                                        val colY = s.columnYsPx.getOrElse(bestIdx) { pressOffset.y }
                                        val targetNode = if (col.nodes.size >= 2) {
                                            val topNode = col.nodes[0]
                                            val bottomNode = col.nodes[1]
                                            val pressedTop = pressOffset.y <= colY
                                            val primary = if (pressedTop) topNode else bottomNode
                                            val secondary = if (pressedTop) bottomNode else topNode
                                            when {
                                                primary.isPaired -> primary
                                                secondary.isPaired -> secondary
                                                else -> col.nodes.firstOrNull { it.isPaired } ?: primary
                                            }
                                        } else {
                                            col.nodes.first()
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(targetNode.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }

                                    val hitBridgeTask = findHitVBridgeTaskId(pressOffset, 16.dp.toPx())
                                    if (hitBridgeTask != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(hitBridgeTask)
                                    }
                                },
                                onTap = { tapOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val hitRadius = 28.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx.getOrNull(i) ?: continue
                                        val cy = s.columnYsPx.getOrNull(i) ?: continue
                                        val d = hypot(tapOffset.x - cx, tapOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadius) {
                                        val col = cols[bestIdx]
                                        if (col.nodes.size >= 2) {
                                            latestOnOpenCluster(col)
                                        } else {
                                            latestOnNodeClick(col.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }

                                    val hitBridgeTask = findHitVBridgeTaskId(tapOffset, 14.dp.toPx())
                                    if (hitBridgeTask != null) {
                                        latestOnNodeFocusToggle(hitBridgeTask)
                                    } else if (latestFocusedId != null) {
                                        latestOnNodeFocusToggle(latestFocusedId!!)
                                    }
                                }
                            )
                        }
                ) {
                    val pulseProgress = pulseProgressState.value
                    val flowPhase = flowPhaseState.value
                    val visTop = scrollState.value - 160f
                    val visBottom = scrollState.value + viewportHeightPx + 160f

                    drawPath(
                        path = stage.baseWavePath,
                        color = waveColors.waveGlow.copy(alpha = 0.28f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = stage.baseWavePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.56f),
                                waveColors.waveBaseEnd.copy(alpha = 0.66f),
                                waveColors.waveBaseStart.copy(alpha = 0.56f)
                            )
                        ),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    timeColumns.forEachIndexed { idx, col ->
                        val ny = stage.columnYsPx[idx]
                        if (ny < visTop || ny > visBottom) return@forEachIndexed
                        val nx = stage.columnXsPx[idx]
                        val leadNode = col.nodes.first()
                        val accent = if (col.nodes.size >= 2) {
                            waveColors.waveBaseStart
                        } else if (leadNode.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val allDimmed = col.nodes.all { it.isDimmed }
                        val allDone = col.nodes.all { it.taskWithDetails.task.isCompleted }
                        val anyFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
                        val alpha = when {
                            anyFocused -> 1f
                            allDimmed -> 0.14f
                            allDone -> 0.30f
                            else -> 0.86f
                        }
                        val nodeEdgeX = nx + (if (col.nodes.size >= 2) 13.dp.toPx() else 9.dp.toPx())
                        val beakTipX = cardLeftEdgePx
                        if (beakTipX > nodeEdgeX) {
                            if (anyFocused) {
                                drawLine(
                                    color = accent.copy(alpha = 0.26f),
                                    start = Offset(nodeEdgeX, ny),
                                    end = Offset(beakTipX, ny),
                                    strokeWidth = 4.6.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            drawLine(
                                color = accent.copy(alpha = (if (anyFocused) 0.96f else 0.82f) * alpha),
                                start = Offset(nodeEdgeX, ny),
                                end = Offset(beakTipX, ny),
                                strokeWidth = (if (anyFocused) 1.75.dp else 1.35.dp).toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = (if (anyFocused) 2.2.dp else 1.8.dp).toPx(), center = Offset(beakTipX, ny))
                    }

                    val evalWaveForSpark: (Float) -> Float = { y ->
                        val u = WaveLayoutEngine.wavePhaseU(y, stage.columnYsPx, startOffsetPx, halfWavePx)
                        WaveLayoutEngine.morphedWaveYForPhase(u, spineCenterXPx, waveAmplitudeXPx, previousStyle, curveStyle, morphProgress)
                    }
                    stage.bridgeDraws.forEach { bd ->
                        if (bd.bridge.ey < visTop || bd.bridge.sy > visBottom) return@forEach
                        drawLuminousVerticalRainbowBridge(
                            cached = bd,
                            isFocused = focusedTaskId == bd.bridge.arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularVLaneStepPx,
                            flowPhase = flowPhase,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors,
                            baseWaveX = evalWaveForSpark
                        )
                    }

                    stage.portalDraws.forEach { pd ->
                        val p = pd.portal
                        val focused = focusedTaskId == p.arc.taskId
                        if (!focused && p.sy + p.startTailLen + p.startFadeTipPx < visTop && p.ey - p.endTailLen - p.endFadeTipPx > visBottom) {
                            return@forEach
                        }
                        drawLuminousVerticalPortal(
                            cached = pd,
                            isFocused = focused,
                            flowPhase = flowPhase,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors
                        )
                    }

                    if (stage.nowYPx in (visTop - 40f)..(visBottom + 40f)) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    waveColors.nowBeaconColor.copy(alpha = 0.60f),
                                    waveColors.nowBeaconColor.copy(alpha = 0.26f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(8.dp.toPx(), stage.nowYPx),
                            end = Offset(size.width - 12.dp.toPx(), stage.nowYPx),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), flowPhase * 24f)
                        )
                        val r1 = (6.dp + 13.dp * pulseProgress).toPx()
                        val r2 = (6.dp + 13.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.38f),
                            radius = r1,
                            center = Offset(stage.nowXPx, stage.nowYPx),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.22f),
                            radius = r2,
                            center = Offset(stage.nowXPx, stage.nowYPx),
                            style = Stroke(width = 1.1.dp.toPx())
                        )
                        drawCircle(color = waveColors.nowBeaconColor, radius = 5.2.dp.toPx(), center = Offset(stage.nowXPx, stage.nowYPx))
                        drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = Offset(stage.nowXPx, stage.nowYPx))
                    }

                    timeColumns.forEachIndexed { idx, col ->
                        val ny = stage.columnYsPx[idx]
                        if (ny < visTop || ny > visBottom) return@forEachIndexed
                        val nx = stage.columnXsPx[idx]
                        if (col.nodes.size == 1) {
                            val node = col.nodes.first()
                            drawVerticalSculptedNode(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors,
                                scratchPath = scratchPath
                            )
                        } else {
                            drawVerticalSimultaneousCapsule(
                                column = col,
                                center = Offset(nx, ny),
                                focusedTaskId = focusedTaskId,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors,
                                countLayout = premeasured.clusterCountLayouts[col.nodes.size],
                                scratchPath = scratchPath
                            )
                        }
                    }
                }

                // 2. PRE-SOLVED ZERO-OCCLUSION VERTICAL NOW PILL & MICRO-PILLS
                stage.placedNowBadge?.let { badge ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.nowBeaconColor,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (badge.center.x - badge.w * 0.5f).roundToInt(),
                                    y = (badge.center.y - badge.h * 0.5f).roundToInt().coerceAtLeast(4)
                                )
                            }
                            .size(with(density) { badge.w.toDp() }, with(density) { badge.h.toDp() })
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(4.5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Spacer(modifier = Modifier.width(3.5.dp))
                            Text(
                                text = badge.label,
                                style = nowMonoStyle,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                stage.placedPills.forEach { pill ->
                    key(pill.key) {
                        VerticalMicroPill(
                            label = pill.label,
                            accentColor = pill.accentColor,
                            textStyle = microPillTextStyle,
                            widthPx = pill.widthPx,
                            heightPx = pill.heightPx,
                            center = pill.center,
                            alpha = pill.alpha,
                            isDimmed = pill.isDimmed,
                            onClick = {
                                if (pill.jumpTargetXDp != null) {
                                    onJumpToNode(pill.jumpTargetXDp, pill.taskId)
                                } else {
                                    onNodeFocusToggle(pill.taskId)
                                }
                            }
                        )
                    }
                }

                // 3. Dedicated Unobstructed Day Divider Pills
                stage.flowResolution.dayHeaderYs.forEach { (colIdx, headerCenterY) ->
                    val (label, isToday) = dayLabelsByColIdx[colIdx] ?: return@forEach
                    key("vday_${colIdx}_$label") {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isToday) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                waveColors.cardSurface.copy(alpha = 0.86f)
                            },
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = if (isToday) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                } else {
                                    waveColors.cardBorder.copy(alpha = 0.72f)
                                }
                            ),
                            modifier = Modifier.offset {
                                IntOffset(
                                    x = cardLeftEdgePx.roundToInt(),
                                    y = (headerCenterY - with(density) { 10.dp.toPx() }).roundToInt().coerceAtLeast(4)
                                )
                            }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // 4. ISOLATED ZERO-RECOMPOSITION VERTICAL CARDS LAYER!
                val latestCols by rememberUpdatedState(timeColumns)
                val stableOpenCluster = remember {
                    { colIdx: Int ->
                        latestCols.getOrNull(colIdx)?.let { onOpenSimultaneousCluster(it) }
                        Unit
                    }
                }
                VerticalCardsLayer(
                    cardModels = cardModels,
                    cardTopsState = cardTopsState,
                    cardLeftEdgePx = cardLeftEdgePx.roundToInt(),
                    cardTotalWidthDp = cardTotalWidthDp,
                    onNodeClick = onNodeClick,
                    onNodeFocusToggle = onNodeFocusToggle,
                    onToggleComplete = onToggleComplete,
                    onOpenClusterByIndex = stableOpenCluster
                )
            }
        }

        // Floating Zoom Controls Pill — anchored cleanly to current vertical viewport center!
        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = V_MIN_ZOOM,
            maxZoom = V_MAX_ZOOM,
            onZoomOut = { animateVerticalZoomAnchored(zoomScale - 0.18f) },
            onResetZoom = { animateVerticalZoomAnchored(1f) },
            onZoomIn = { animateVerticalZoomAnchored(zoomScale + 0.18f) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun VerticalCardsLayer(
    cardModels: List<VerticalColumnCardModel>,
    cardTopsState: State<IntArray>,
    cardLeftEdgePx: Int,
    cardTotalWidthDp: Dp,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenClusterByIndex: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    cardModels.forEach { item ->
        key(item.key) {
            when (item) {
                is VerticalColumnCardModel.Single -> {
                    val m = item.data
                    val onClick = remember(m.taskId, onNodeClick) { { onNodeClick(m.taskId) } }
                    val onLongClick = remember(m.taskId, onNodeFocusToggle, haptic) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNodeFocusToggle(m.taskId)
                        }
                    }
                    val onToggle = remember(m.taskId, m.isCompleted, onToggleComplete) {
                        { onToggleComplete(m.taskId, m.isCompleted) }
                    }
                    SleekVerticalNodeCard(
                        model = m,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onToggleComplete = onToggle,
                        modifier = Modifier
                            .offset {
                                val tops = cardTopsState.value
                                val y = if (m.columnIndex in tops.indices) tops[m.columnIndex] else 0
                                IntOffset(cardLeftEdgePx, y)
                            }
                            .width(cardTotalWidthDp)
                            .height(m.heightDp)
                    )
                }
                is VerticalColumnCardModel.Group -> {
                    val m = item.data
                    val onOpenAll = remember(m.columnIndex, onOpenClusterByIndex) {
                        { onOpenClusterByIndex(m.columnIndex) }
                    }
                    VerticalSimultaneousGroupCard(
                        model = m,
                        onNodeClick = onNodeClick,
                        onNodeFocusToggle = onNodeFocusToggle,
                        onToggleComplete = onToggleComplete,
                        onOpenAll = onOpenAll,
                        modifier = Modifier
                            .offset {
                                val tops = cardTopsState.value
                                val y = if (m.columnIndex in tops.indices) tops[m.columnIndex] else 0
                                IntOffset(cardLeftEdgePx, y)
                            }
                            .width(cardTotalWidthDp)
                            .height(m.heightDp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalMicroPill(
    label: String,
    accentColor: Color,
    textStyle: TextStyle,
    widthPx: Float,
    heightPx: Float,
    center: GeoPoint,
    alpha: Float,
    isDimmed: Boolean,
    onClick: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val density = LocalDensity.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = waveColors.cardSurface.copy(alpha = if (isDimmed) 0.36f else 0.92f),
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = if (isDimmed) 0.20f else 0.62f)),
        shadowElevation = 1.5.dp,
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha }
            .offset {
                IntOffset(
                    x = (center.x - widthPx * 0.5f).roundToInt(),
                    y = (center.y - heightPx * 0.5f).roundToInt()
                )
            }
            .size(
                width = with(density) { widthPx.toDp() },
                height = with(density) { heightPx.toDp() }
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = textStyle,
                color = accentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun buildSegmentVerticalWavePath(
    totalHeightPx: Float,
    columnYsPx: List<Float>,
    startOffsetPx: Float,
    halfWavePx: Float,
    spineCenterXPx: Float,
    amplitudeXPx: Float,
    fromStyle: WaveCurveStyle,
    toStyle: WaveCurveStyle,
    morphProgress: Float
): Path {
    val path = Path()
    val safeHalf = halfWavePx.coerceAtLeast(1f)
    fun xForU(u: Double) = WaveLayoutEngine.morphedWaveYForPhase(
        u, spineCenterXPx, amplitudeXPx, fromStyle, toStyle, morphProgress
    )
    var hasStarted = false
    var prevX = 0f
    var prevY = 0f
    fun pushPoint(x: Float, y: Float) {
        if (!hasStarted) {
            path.moveTo(x, y)
            hasStarted = true
        } else {
            path.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
        }
        prevX = x
        prevY = y
    }
    fun finish() {
        if (hasStarted) path.lineTo(prevX, prevY)
    }

    if (columnYsPx.size <= 1) {
        val anchor = columnYsPx.firstOrNull() ?: startOffsetPx
        val steps = 64
        for (i in 0..steps) {
            val y = totalHeightPx * (i.toFloat() / steps)
            pushPoint(xForU(((y - anchor) / safeHalf).toDouble()), y)
        }
        finish()
        return path
    }
    val firstY = columnYsPx.first()
    val leadSteps = 14
    for (i in 0..leadSteps) {
        val y = firstY * (i.toFloat() / leadSteps)
        pushPoint(xForU(((y - firstY) / safeHalf).toDouble()), y)
    }
    val segSteps = 20
    for (c in 0 until columnYsPx.lastIndex) {
        val y0 = columnYsPx[c]
        val y1 = columnYsPx[c + 1]
        for (k in 1..segSteps) {
            val frac = k.toFloat() / segSteps
            val y = y0 + (y1 - y0) * frac
            pushPoint(xForU(c.toDouble() + frac.toDouble()), y)
        }
    }
    val lastIdx = columnYsPx.lastIndex
    val lastY = columnYsPx[lastIdx]
    val tailSteps = 14
    for (k in 1..tailSteps) {
        val y = lastY + (totalHeightPx - lastY) * (k.toFloat() / tailSteps)
        val u = lastIdx.toDouble() + ((y - lastY) / safeHalf).toDouble()
        pushPoint(xForU(u), y)
    }
    finish()
    return path
}

private fun buildFixedSampleVerticalPath(
    startY: Float,
    endY: Float,
    samples: Int,
    evalX: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startY, endY)
    val safeEnd = maxOf(startY, endY)
    val n = samples.coerceAtLeast(2)
    var prevX = evalX(safeStart)
    var prevY = safeStart
    path.moveTo(prevX, prevY)
    for (i in 1..n) {
        val y = safeStart + (safeEnd - safeStart) * (i.toFloat() / n)
        val x = evalX(y)
        if (i == 1) {
            path.lineTo((prevX + x) * 0.5f, (prevY + y) * 0.5f)
        } else {
            path.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
        }
        prevX = x
        prevY = y
    }
    path.lineTo(prevX, prevY)
    return path
}

private fun DrawScope.drawLuminousVerticalPortal(
    cached: CachedVerticalPortalDraw,
    isFocused: Boolean,
    flowPhase: Float,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors
) {
    val portal = cached.portal
    val arc = portal.arc
    val categoryColor = Color(arc.categoryColorHex)
    val midPrism = lerp(waveColors.startNodeColor, categoryColor, 0.52f)
    val baseAlpha = when {
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.34f
        else -> 0.98f
    }

    val startEndY = portal.sy + portal.startTailLen
    val launchAura = Brush.verticalGradient(
        colors = listOf(waveColors.startNodeColor.copy(alpha = 0.28f * baseAlpha), categoryColor.copy(alpha = 0.22f * baseAlpha), Color.Transparent),
        startY = portal.sy,
        endY = startEndY
    )
    val launchCore = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            midPrism.copy(alpha = 0.96f * baseAlpha),
            categoryColor.copy(alpha = 0.92f * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = 0.52f * baseAlpha)
        ),
        startY = portal.sy,
        endY = startEndY
    )

    if (cached.launchLitPath != null && cached.launchFuturePath != null) {
        drawPath(
            path = cached.launchFuturePath,
            color = categoryColor.copy(alpha = 0.30f * baseAlpha),
            style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
        )
        drawPath(path = cached.launchLitPath, brush = launchAura, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path = cached.launchLitPath, brush = launchCore, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
        cached.launchNowPt?.let { drawVNowCometHead(it, categoryColor, waveColors.nowBeaconColor, pulseProgress) }
    } else {
        drawPath(path = cached.launchFullPath, brush = launchAura, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path = cached.launchFullPath, brush = launchCore, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
            path = cached.launchFullPath,
            brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f * baseAlpha), Color.Transparent), startY = portal.sy, endY = startEndY),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = if (cached.launchLitPath != null) 0.24f * baseAlpha else 0.48f * baseAlpha), Color.Transparent),
            startY = startEndY,
            endY = startEndY + portal.startFadeTipPx
        ),
        start = Offset(portal.startLaneX, startEndY),
        end = Offset(portal.startLaneX, startEndY + portal.startFadeTipPx),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    val endStartY = portal.ey - portal.endTailLen
    val landAura = Brush.verticalGradient(
        colors = listOf(Color.Transparent, categoryColor.copy(alpha = 0.22f * baseAlpha), waveColors.deadlineNodeColor.copy(alpha = 0.30f * baseAlpha)),
        startY = endStartY,
        endY = portal.ey
    )
    val landCore = Brush.verticalGradient(
        colors = listOf(waveColors.startNodeColor.copy(alpha = 0.52f * baseAlpha), categoryColor.copy(alpha = 0.92f * baseAlpha), waveColors.deadlineNodeColor.copy(alpha = baseAlpha)),
        startY = endStartY,
        endY = portal.ey
    )

    when {
        cached.landLitPath != null && cached.landFuturePath != null -> {
            drawPath(
                path = cached.landFuturePath,
                color = categoryColor.copy(alpha = 0.30f * baseAlpha),
                style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
            )
            drawPath(path = cached.landLitPath, brush = landAura, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path = cached.landLitPath, brush = landCore, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
            cached.landNowPt?.let { drawVNowCometHead(it, categoryColor, waveColors.nowBeaconColor, pulseProgress) }
        }
        cached.landFullyBeforeNow -> {
            drawPath(path = cached.landFullPath, color = categoryColor.copy(alpha = 0.14f * baseAlpha), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path = cached.landFullPath,
                brush = landCore,
                style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f))
            )
        }
        else -> {
            drawPath(path = cached.landFullPath, brush = landAura, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path = cached.landFullPath, brush = landCore, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path = cached.landFullPath,
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.34f * baseAlpha)), startY = endStartY, endY = portal.ey),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = if (cached.landFullyBeforeNow) 0.28f * baseAlpha else 0.48f * baseAlpha)),
            startY = endStartY - portal.endFadeTipPx,
            endY = endStartY
        ),
        start = Offset(portal.endLaneX, endStartY - portal.endFadeTipPx),
        end = Offset(portal.endLaneX, endStartY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    if (arc.isInProgress && !arc.isDimmed) {
        val sparkMaxY = cached.launchNowPt?.y ?: startEndY
        if (sparkMaxY > portal.sy + 4f) {
            val ly = portal.sy + (sparkMaxY - portal.sy) * (flowPhase * 0.92f)
            val lx = StarBridgeGeometry.evalQuarterArchVerticalPortalX(ly, portal.sy, portal.sx, portal.startLaneX, portal.startTailLen, isStart = true)
            drawCircle(color = categoryColor.copy(alpha = 0.50f), radius = 4.2.dp.toPx(), center = Offset(lx, ly))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.9.dp.toPx(), center = Offset(lx, ly))
        }
    }

    if (isFocused && cached.focusedFullPath != null) {
        val fullBrush = Brush.verticalGradient(
            colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
            startY = portal.sy,
            endY = portal.ey
        )
        if (cached.focusedLitPath != null || cached.focusedFuturePath != null) {
            cached.focusedFuturePath?.let { fp ->
                drawPath(
                    path = fp,
                    color = categoryColor.copy(alpha = 0.34f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), -flowPhase * 28f))
                )
            }
            cached.focusedLitPath?.let { lp ->
                drawPath(path = lp, color = categoryColor.copy(alpha = 0.24f), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
                drawPath(path = lp, brush = fullBrush, style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round))
            }
            cached.focusedNowPt?.let { drawVNowCometHead(it, categoryColor, waveColors.nowBeaconColor, pulseProgress) }
        } else {
            drawPath(path = cached.focusedFullPath, color = categoryColor.copy(alpha = 0.20f), style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path = cached.focusedFullPath,
                brush = fullBrush,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), -flowPhase * 28f))
            )
        }
    }
}

/**
 * Precomputes endpoint turnout deltas ONCE per vertical bridge so 40–128 path samples & 120Hz spark draws
 * never repeat redundant endpoint wave evaluations!
 */
private fun computeVerticalBridgeTurnoutDeltas(
    bridge: ResolvedVerticalBridge,
    horizonArchFactor: Float,
    laneStepPx: Float,
    baseWaveX: (Float) -> Float
): Pair<Float, Float> {
    if (bridge.ey - bridge.sy <= 2f) return 0f to 0f
    if (horizonArchFactor >= 0.9995f && !bridge.isDemotedToTrack) return 0f to 0f
    val baseStartX = baseWaveX(bridge.sy)
    val baseEndX = baseWaveX(bridge.ey)
    val anchorStartX = if (!bridge.isDemotedToTrack) {
        baseStartX * (1f - horizonArchFactor) + bridge.sx * horizonArchFactor
    } else {
        baseStartX
    }
    val anchorEndX = if (!bridge.isDemotedToTrack) {
        baseEndX * (1f - horizonArchFactor) + bridge.ex * horizonArchFactor
    } else {
        baseEndX
    }
    val startDelta = StarBridgeGeometry.evalVerticalBridgeX(bridge, bridge.sy, horizonArchFactor, laneStepPx, baseWaveX) - anchorStartX
    val endDelta = StarBridgeGeometry.evalVerticalBridgeX(bridge, bridge.ey, horizonArchFactor, laneStepPx, baseWaveX) - anchorEndX
    return startDelta to endDelta
}

/**
 * Visual vertical bridge X evaluator with silky C2 smootherstep endpoint turnout into exact
 * start/end node jewels for parallel offset wavy & demoted tracks (ZERO floating blunt stumps,
 * ZERO 90-degree sticks, ZERO backwards fishhook loops, and strictly proportional left fan-out!).
 */
private fun evalVisualVerticalBridgeX(
    bridge: ResolvedVerticalBridge,
    y: Float,
    horizonArchFactor: Float,
    laneStepPx: Float,
    turnoutLenPx: Float,
    startDelta: Float,
    endDelta: Float,
    baseWaveX: (Float) -> Float
): Float {
    val rawX = StarBridgeGeometry.evalVerticalBridgeX(bridge, y, horizonArchFactor, laneStepPx, baseWaveX)
    val span = bridge.ey - bridge.sy
    if (span <= 2f || (abs(startDelta) <= 0.5f && abs(endDelta) <= 0.5f)) return rawX

    val joinLen = min(turnoutLenPx, span * 0.22f).coerceAtLeast(1f)
    val dyStart = y - bridge.sy
    if (dyStart < joinLen && abs(startDelta) > 0.5f) {
        val u = (dyStart / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawX - startDelta * (1f - blend)
    }
    val dyEnd = bridge.ey - y
    if (dyEnd < joinLen && abs(endDelta) > 0.5f) {
        val u = (dyEnd / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawX - endDelta * (1f - blend)
    }
    return rawX
}

private fun DrawScope.drawLuminousVerticalRainbowBridge(
    cached: CachedVerticalBridgeDraw,
    isFocused: Boolean,
    horizonArchFactor: Float,
    laneStepPx: Float,
    flowPhase: Float,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    baseWaveX: (Float) -> Float
) {
    val bridge = cached.bridge
    val arc = bridge.arc
    if (bridge.ey - bridge.sy < 2f) return
    val categoryColor = Color(arc.categoryColorHex)
    val rawAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    // Quiet overflow-folded lower-priority tracks (4th+ simultaneous): whisper-soft spine thread until focused!
    val isQuietOverflow = !isFocused && (if (horizonArchFactor > 0.5f) bridge.isOverflowFolded else arc.isOverflowFolded)
    if (isQuietOverflow) {
        val foldedBrush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.20f * rawAlpha),
                categoryColor.copy(alpha = 0.24f * rawAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.20f * rawAlpha)
            ),
            startY = bridge.sy,
            endY = bridge.ey
        )
        drawPath(
            path = cached.fullPath,
            brush = foldedBrush,
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }

    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)
    val isCalmDemotedHorizon = bridge.isDemotedToTrack && horizonArchFactor > 0.5f && !isFocused
    val isCoupledRibbon = bridge.hasCoupledRibbon && !bridge.isDemotedToTrack && !isFocused && horizonArchFactor > 0.45f
    val isOuterWavyLane = horizonArchFactor < 0.5f && arc.laneIndex > 0 && !isFocused
    val baseAlpha = if (isCalmDemotedHorizon) rawAlpha * 0.62f else rawAlpha
    val coreScale = when {
        isCalmDemotedHorizon -> 0.62f
        isCoupledRibbon -> 0.92f
        isOuterWavyLane -> 0.90f
        else -> 1f
    }
    val auraScale = when {
        isCalmDemotedHorizon -> 0.46f
        isCoupledRibbon -> 0.86f
        isOuterWavyLane -> 0.76f
        else -> coreScale
    }

    val outerAuraBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.22f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.38f else 0.25f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.22f) * baseAlpha)
        ),
        startY = bridge.sy,
        endY = bridge.ey
    )
    val midGlowBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.30f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.48f else 0.32f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.30f) * baseAlpha)
        ),
        startY = bridge.sy,
        endY = bridge.ey
    )
    val coreRainbowBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            blendStartCat.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            blendCatEnd.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startY = bridge.sy,
        endY = bridge.ey
    )

    if (cached.isNowAlignedActive) {
        cached.remainingPath?.let { remPath ->
            drawPath(
                path = remPath,
                color = categoryColor.copy(alpha = if (isCalmDemotedHorizon) 0.18f else 0.30f),
                style = Stroke(
                    width = if (isFocused) 5.dp.toPx() else (3.8f * coreScale).dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
                )
            )
        }
        cached.elapsedPath?.let { elapsedPath ->
            drawPath(
                path = elapsedPath,
                brush = outerAuraBrush,
                style = Stroke(width = (if (isFocused) 20f else 14.5f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                brush = midGlowBrush,
                style = Stroke(width = (if (isFocused) 11f else 8.2f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                brush = coreRainbowBrush,
                style = Stroke(width = (if (isFocused) 6f else 4.7f * coreScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                color = Color.White.copy(alpha = 0.44f * baseAlpha),
                style = Stroke(width = (if (isFocused) 1.35f else 1.15f * coreScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val litSpan = cached.progressEndY - bridge.sy
            if (!isCalmDemotedHorizon && litSpan > 16.dp.toPx()) {
                val beadY = bridge.sy + litSpan * flowPhase
                val beadX = evalVisualVerticalBridgeX(
                    bridge = bridge,
                    y = beadY,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = laneStepPx,
                    turnoutLenPx = 18.dp.toPx(),
                    startDelta = cached.startTurnoutDelta,
                    endDelta = cached.endTurnoutDelta,
                    baseWaveX = baseWaveX
                )
                drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 4.6.dp.toPx(), center = Offset(beadX, beadY))
                drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 2.dp.toPx(), center = Offset(beadX, beadY))
            }
        }
        if (isCalmDemotedHorizon) {
            drawCircle(
                color = categoryColor.copy(alpha = 0.65f * baseAlpha),
                radius = 2.4.dp.toPx(),
                center = Offset(cached.progressEndX, cached.progressEndY)
            )
        } else {
            drawVNowCometHead(
                center = Offset(cached.progressEndX, cached.progressEndY),
                categoryColor = categoryColor,
                nowBeaconColor = waveColors.nowBeaconColor,
                pulseProgress = pulseProgress
            )
        }
    } else {
        drawPath(
            path = cached.fullPath,
            brush = outerAuraBrush,
            style = Stroke(width = (if (isFocused) 19f else 14f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            brush = midGlowBrush,
            style = Stroke(width = (if (isFocused) 10.5f else 7.8f * auraScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            brush = coreRainbowBrush,
            style = Stroke(width = (if (isFocused) 5.8f else 4.6f * coreScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            color = Color.White.copy(alpha = 0.40f * baseAlpha),
            style = Stroke(width = (if (isFocused) 1.3f else 1.1f * coreScale).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawVNowCometHead(
    center: Offset,
    categoryColor: Color,
    nowBeaconColor: Color,
    pulseProgress: Float
) {
    val haloRadius = (6.5.dp + 3.dp * pulseProgress).toPx()
    drawCircle(color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.38f), radius = haloRadius, center = center)
    drawCircle(color = categoryColor.copy(alpha = 0.46f), radius = 5.4.dp.toPx(), center = center)
    drawCircle(color = lerp(categoryColor, nowBeaconColor, 0.35f), radius = 3.6.dp.toPx(), center = center)
    drawCircle(color = Color.White, radius = 1.9.dp.toPx(), center = center)
}

private fun DrawScope.drawVerticalSimultaneousCapsule(
    column: TimeColumnLayout,
    center: Offset,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = if (allDimmed) 0.22f else 1f
    val isThreePlus = column.nodes.size >= 3
    val halfW = (if (isThreePlus) 10.5.dp else 10.dp).toPx()
    val halfH = (if (isThreePlus) 19.5.dp else 15.dp).toPx()
    val poleOffset = (if (isThreePlus) 11.5.dp else 7.dp).toPx()

    drawRoundRect(
        color = waveColors.waveBaseStart.copy(alpha = (if (anyFocused) 0.26f else 0.14f) * alpha),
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
        style = Stroke(width = (if (anyFocused) 1.4.dp else 1.1.dp).toPx())
    )
    if (isThreePlus && countLayout != null) {
        drawText(
            textLayoutResult = countLayout,
            topLeft = Offset(
                x = center.x - countLayout.size.width * 0.5f,
                y = center.y - countLayout.size.height * 0.5f
            ),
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

    val topNode = column.nodes.first()
    val bottomNode = column.nodes[1]
    listOf(topNode to (center.y - poleOffset), bottomNode to (center.y + poleOffset)).forEach { (n, py) ->
        val c = Offset(center.x, py)
        val isStart = n.nodeType == TimelineNodeType.START
        val core = when {
            n.taskWithDetails.task.isCompleted -> waveColors.completedMutedColor
            isStart -> waveColors.startNodeColor
            n.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
            else -> waveColors.deadlineNodeColor
        }
        if (isStart) {
            drawCircle(color = core.copy(alpha = alpha), radius = 4.6.dp.toPx(), center = c)
            drawCircle(color = Color.White.copy(alpha = alpha), radius = 1.6.dp.toPx(), center = c)
        } else {
            drawPath(path = fillVDiamondPath(scratchPath, c, 5.dp.toPx()), color = core.copy(alpha = alpha))
            drawPath(path = fillVDiamondPath(scratchPath, c, 1.6.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
        if (!n.taskWithDetails.task.isCompleted && !n.isDimmed &&
            (n.urgency == TaskUrgency.OVERDUE || n.urgency == TaskUrgency.CRITICAL)
        ) {
            drawCircle(
                color = core.copy(alpha = (1f - pulseProgress) * 0.42f),
                radius = (6.dp + 7.dp * pulseProgress).toPx(),
                center = c,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawVerticalSculptedNode(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isCompleted = node.taskWithDetails.task.isCompleted
    val alpha = when {
        node.isDimmed -> 0.18f
        isCompleted -> 0.54f
        else -> 1f
    }
    val isUrgentPulse = !isCompleted && !node.isDimmed &&
        (node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL)

    when (node.nodeType) {
        TimelineNodeType.START -> {
            val coreColor = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor.copy(alpha = 0.28f * alpha), Color.Transparent),
                    center = center,
                    radius = 17.dp.toPx()
                ),
                radius = 17.dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawCircle(
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.48f),
                    radius = (9.dp + 12.dp * pulseProgress).toPx(),
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
            }
            val outerR = if (isFocused) 11.2.dp.toPx() else 9.dp.toPx()
            val innerR = if (isFocused) 8.2.dp.toPx() else 6.6.dp.toPx()
            drawCircle(color = waveColors.cardSurface.copy(alpha = alpha), radius = outerR, center = center)
            drawCircle(color = categoryColor.copy(alpha = 0.90f * alpha), radius = outerR, center = center, style = Stroke(width = 1.8.dp.toPx()))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.40f * alpha), coreColor.copy(alpha = alpha)),
                    center = Offset(center.x - innerR * 0.28f, center.y - innerR * 0.28f),
                    radius = innerR * 1.35f
                ),
                radius = innerR,
                center = center
            )
            val tri = 2.7.dp.toPx()
            scratchPath.reset()
            scratchPath.moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
            scratchPath.lineTo(center.x + tri * 1.02f, center.y)
            scratchPath.lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
            scratchPath.close()
            drawPath(path = scratchPath, color = Color.White.copy(alpha = alpha))
        }
        TimelineNodeType.DEADLINE -> {
            val coreColor = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor.copy(alpha = 0.30f * alpha), Color.Transparent),
                    center = center,
                    radius = 19.dp.toPx()
                ),
                radius = 19.dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawPath(
                    path = fillVDiamondPath(scratchPath, center, (10.dp + 13.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.50f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerHalf = if (isFocused) 12.2.dp.toPx() else 10.2.dp.toPx()
            val innerHalf = if (isFocused) 8.8.dp.toPx() else 7.4.dp.toPx()
            drawPath(path = fillVDiamondPath(scratchPath, center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(path = fillVDiamondPath(scratchPath, center, outerHalf), color = categoryColor.copy(alpha = 0.90f * alpha), style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(
                path = fillVDiamondPath(scratchPath, center, innerHalf),
                brush = Brush.linearGradient(
                    colors = listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerHalf),
                    end = Offset(center.x, center.y + innerHalf)
                )
            )
            drawPath(path = fillVDiamondPath(scratchPath, center, 2.2.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun fillVDiamondPath(target: Path, center: Offset, halfDiagonal: Float): Path {
    target.reset()
    target.moveTo(center.x, center.y - halfDiagonal)
    target.lineTo(center.x + halfDiagonal, center.y)
    target.lineTo(center.x, center.y + halfDiagonal)
    target.lineTo(center.x - halfDiagonal, center.y)
    target.close()
    return target
}

private fun vDiamondPath(center: Offset, halfDiagonal: Float): Path =
    fillVDiamondPath(Path(), center, halfDiagonal)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalSimultaneousGroupCard(
    model: VerticalGroupCardModel,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val surfaceFill = lerp(waveColors.cardSurface, waveColors.waveBaseStart, 0.035f).copy(alpha = 0.95f)
    val borderColor = if (model.anyFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.82f) else waveColors.cardBorder.copy(alpha = 0.82f)
    val topSheenColor = Color.White.copy(alpha = 0.06f)

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (model.allDimmed) 0.28f else 1f }
            .drawWithCache {
                val radius = 22.dp.toPx().coerceAtMost(size.height * 0.34f)
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (model.anyFocused) 1.35.dp.toPx() else 0.9.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.35f)
                val anchorDotR = 2.dp.toPx()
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
                    drawCircle(color = waveColors.waveBaseStart.copy(alpha = 0.78f), radius = anchorDotR, center = Offset(0f, dockY))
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
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp
                        ),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "同时刻 · ${model.totalNodeCount}项",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            model.rows.forEachIndexed { idx, row ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = waveColors.cardBorder.copy(alpha = 0.45f),
                        thickness = 0.6.dp
                    )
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Canvas(modifier = Modifier.size(5.5.dp)) {
                                if (row.isStart) drawCircle(color = typeAccent)
                                else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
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
                                drawCircle(
                                    color = typeAccent.copy(alpha = 0.52f),
                                    radius = 2.dp.toPx(),
                                    center = center
                                )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SleekVerticalNodeCard(
    model: VerticalSingleCardModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val categoryColor = Color(model.categoryColorArgb)
    val typeAccent = if (model.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isFocused = model.isFocused
    val isCompactTier = model.tier == VerticalCardTier.COMPACT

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
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.965f
            isFocused -> 1.02f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "v_pebble_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            model.isDimmed -> 0.24f
            model.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "v_pebble_alpha"
    )

    val surfaceFill = lerp(
        waveColors.cardSurface,
        if (model.urgency == TaskUrgency.OVERDUE && !model.isCompleted) waveColors.overdueColor else categoryColor,
        if (isFocused) 0.08f else 0.035f
    ).copy(alpha = 0.95f)
    val borderColor = when {
        isFocused -> categoryColor.copy(alpha = 0.85f)
        model.urgency == TaskUrgency.OVERDUE && !model.isCompleted -> waveColors.overdueColor.copy(alpha = 0.58f)
        else -> waveColors.cardBorder.copy(alpha = 0.82f)
    }
    val topSheenColor = Color.White.copy(alpha = if (isFocused) 0.12f else 0.06f)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = cardAlpha
            }
            .drawWithCache {
                val radius = (size.height * 0.42f).coerceIn(18.dp.toPx(), 26.dp.toPx())
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (isFocused) 1.35.dp.toPx() else 0.9.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.45f)
                val dockY = size.height * 0.5f
                val anchorDotR = 2.dp.toPx()

                onDrawBehind {
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(
                        brush = innerSheen,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = innerCorner
                    )
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = typeAccent.copy(alpha = 0.78f), radius = anchorDotR, center = Offset(0f, dockY))
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = 14.dp,
                end = 10.dp,
                top = if (isCompactTier) 6.dp else 8.dp,
                bottom = if (isCompactTier) 6.dp else 8.dp
            )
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
                        else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = model.timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompactTier) 10.5.sp else 11.5.sp,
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
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = if (isCompactTier) 12.sp else 13.sp,
                        lineHeight = 16.sp
                    ),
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
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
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
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            VerticalCircularCardMedallion(
                isCompleted = model.isCompleted,
                completedSubtasks = model.completedSubtasks,
                totalSubtasks = model.totalSubtasks,
                categoryColor = categoryColor,
                typeAccent = typeAccent,
                completedColor = waveColors.startNodeColor,
                sizeDp = if (isCompactTier) 26.dp else 29.dp,
                onClick = onToggleComplete
            )
        }
    }
}

@Composable
private fun VerticalCircularCardMedallion(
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
        label = "v_medallion_fill"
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
                    drawCircle(
                        color = typeAccent.copy(alpha = 0.52f),
                        radius = 2.6.dp.toPx(),
                        center = center
                    )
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
