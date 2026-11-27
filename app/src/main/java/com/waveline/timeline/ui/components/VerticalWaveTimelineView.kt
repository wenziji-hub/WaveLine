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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
private val V_BEAK_WIDTH_DP = 7.dp

private class VerticalZoomAnchorHolder {
    var pendingAnchor: VerticalZoomAnchor? = null
    var pendingViewportY: Float = 0f
}

private data class CachedVerticalBridgeDraw(
    val bridge: ResolvedVerticalBridge,
    val fullPath: Path,
    val elapsedPath: Path?,
    val remainingPath: Path?,
    val progressEndX: Float,
    val progressEndY: Float,
    val isNowAlignedActive: Boolean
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

private data class PlacedVerticalNowBadge(
    val center: GeoPoint,
    val label: String,
    val w: Float,
    val h: Float
)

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
    val columnHeightsPx: List<Float>,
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
 * Refined v5.1.0 Portrait Vertical Curve Timeline:
 * - Zero-recomposition draw-phase animations, cached GPU paths & viewport culling (locked 120fps)
 * - Exact focal-anchored pinch & button zoom (pinned card/gap stays stationary while stretching up & down)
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
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val zoomAnchorHolder = remember { VerticalZoomAnchorHolder() }

    var previousStyle by remember { mutableStateOf(curveStyle) }
    val morphAnim = remember { Animatable(1f) }
    LaunchedEffect(curveStyle) {
        if (curveStyle != previousStyle) {
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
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

    // PERFORMANCE CRITICAL: Keep animations as State<Float>, read ONLY inside Canvas draw blocks!
    val infiniteTransition = rememberInfiniteTransition(label = "vertical_waveline_v51_kinetic")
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

    // Reference updated on each geometry rebuild so pointerInput(Unit) always captures fresh columnYsPx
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
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val focalY = if (centroid != Offset.Unspecified) centroid.y else size.height * 0.5f
                            val zoomChange = event.calculateZoom()
                            if (!isPinching) {
                                isPinching = true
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
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val viewportWidthDp = maxWidth
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val densityPx = density.density
        val curveStepPx = max(6f, 2.5f * densityPx)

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

        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val isCompactCard = zoomScale < 0.78f
        val singleCardHeightDp = when {
            isCompactCard -> (64f * fontScaleFactor).dp
            zoomScale > 1.25f -> (82f * fontScaleFactor).dp
            else -> (72f * fontScaleFactor).dp
        }
        val groupHeaderHeightDp = (24f * fontScaleFactor).dp
        val groupRowHeightDp = ((if (isCompactCard) 38f else 43f) * fontScaleFactor).dp
        val groupFooterHeightDp = (22f * fontScaleFactor).dp

        fun columnCardHeightDp(col: TimeColumnLayout) = if (col.nodes.size <= 1) {
            singleCardHeightDp
        } else {
            val visibleRows = min(col.nodes.size, 3)
            val extraFooter = if (col.nodes.size > 3) groupFooterHeightDp else 0.dp
            groupHeaderHeightDp + groupRowHeightDp * visibleRows + extraFooter + 8.dp
        }

        val zoneId = remember { ZoneId.systemDefault() }
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val today = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
        }
        val nowTimeText = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L)
                .atZone(zoneId)
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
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

        val verticalScaleRatio = 0.74f * zoomScale
        val topFloorPx = 18f * densityPx
        val dayHeaderBandPx = 28f * densityPx
        val minCardGapPx = 10f * densityPx
        val bottomPaddingPx = 96f * densityPx
        val startOffsetPx = topFloorPx + dayHeaderBandPx + with(density) { singleCardHeightDp.toPx() * 0.5f }
        val halfWavePx = layout.halfWaveLengthDp * verticalScaleRatio * densityPx

        val spineCenterXPx = (viewportWidthPx * 0.32f).coerceIn(106f * densityPx, 146f * densityPx)
        val waveAmplitudeXPx = (spineCenterXPx * 0.20f).coerceIn(11f * densityPx, 22f * densityPx)
        val cardLeftEdgePx = spineCenterXPx + waveAmplitudeXPx + 16f * densityPx
        val cardRightMarginPx = 12f * densityPx
        val cardTotalWidthDp = with(density) {
            (viewportWidthPx - cardLeftEdgePx - cardRightMarginPx).coerceAtLeast(168.dp.toPx()).toDp()
        }
        val regularVLaneStepPx = 7f * densityPx

        // =========================================================================================
        // MEMOIZED FULL VERTICAL STAGE CACHE (Zero work during scroll or 120fps animations!)
        // =========================================================================================
        val stage = remember(
            layout,
            curveStyle,
            previousStyle,
            morphProgress,
            zoomScale,
            viewportWidthPx,
            viewportHeightPx,
            density,
            focusedTaskId,
            nowTimeText,
            dayLabelsByColIdx
        ) {
            fun rawMapY(xDp: Float): Float =
                startOffsetPx + (xDp - layout.startOffsetDp) * verticalScaleRatio * densityPx

            val columnHeightsPx = timeColumns.map { with(density) { columnCardHeightDp(it).toPx() } }
            val flowResolution = StarBridgeGeometry.resolveVerticalColumnYs(
                rawColumnYs = timeColumns.map { rawMapY(it.xDp) },
                columnHeightsPx = columnHeightsPx,
                isNewDayFlags = isNewDayFlags,
                dayHeaderBandPx = dayHeaderBandPx,
                minCardGapPx = minCardGapPx,
                topFloorPx = topFloorPx
            )
            val columnYsPx = flowResolution.columnYs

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

            val columnXsPx = columnYsPx.map { evalWaveX(it) }
            val nowYPx = mapResolvedY(layout.nowXDp)
            val nowXPx = evalWaveX(nowYPx)
            val totalHeightPx = maxOf(
                viewportHeightPx + 40f * densityPx,
                max(flowResolution.contentBottomY, nowYPx) + bottomPaddingPx
            )

            val colYByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to columnYsPx[idx] }
            val regularStartPts = HashMap<Long, GeoPoint>(regularVSpans.size)
            val regularEndPts = HashMap<Long, GeoPoint>(regularVSpans.size)
            for (arc in regularVSpans) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                regularStartPts[arc.taskId] = GeoPoint(evalWaveX(sy), sy)
                regularEndPts[arc.taskId] = GeoPoint(evalWaveX(ey), ey)
            }

            val spineMaxExcursionPx = waveAmplitudeXPx * (0.16f * horizonArchFactor + 1f * (1f - horizonArchFactor))
            val safeLeftSkyPx = 10f * densityPx
            val maxLeftStarArchPx = (spineCenterXPx - spineMaxExcursionPx - safeLeftSkyPx)
                .coerceIn(28f * densityPx, 86f * densityPx)

            val vNodeObstacles = timeColumns.mapIndexed { idx, col ->
                val ny = columnYsPx[idx]
                val nx = columnXsPx[idx]
                if (col.nodes.size >= 2) {
                    NodeObstacle(nx, ny, 12f * densityPx, 15f * densityPx)
                } else {
                    NodeObstacle(nx, ny, 9.5f * densityPx, 9.5f * densityPx)
                }
            }
            val vFilaments = timeColumns.indices.map { idx ->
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
                densityScale = densityPx
            )

            val longStartPts = HashMap<Long, GeoPoint>(longVSpans.size)
            val longEndPts = HashMap<Long, GeoPoint>(longVSpans.size)
            for (arc in longVSpans) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                longStartPts[arc.taskId] = GeoPoint(evalWaveX(sy), sy)
                longEndPts[arc.taskId] = GeoPoint(evalWaveX(ey), ey)
            }

            val resolvedVLongPortals = StarBridgeGeometry.resolveVerticalLongPortals(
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
                baseTailLenPx = (48f * zoomScale.coerceIn(0.88f, 1.06f)) * densityPx,
                minTailLenPx = 30f * densityPx,
                fadeTipPx = 10f * densityPx,
                evalWaveX = ::evalWaveX,
                nodeObstacles = vNodeObstacles,
                densityScale = densityPx
            )

            val baseWavePath = buildVerticalCurvePath(0f, totalHeightPx, curveStepPx, ::evalWaveX)

            // Pre-build silky Vertical Rainbow Bridge paths aligned pixel-accurately to nowYPx!
            val bridgeDraws = resolvedVBridges.map { bridge ->
                fun arcX(y: Float) = StarBridgeGeometry.evalVerticalBridgeX(
                    bridge = bridge,
                    y = y,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularVLaneStepPx,
                    baseWaveX = ::evalWaveX
                )
                val fullPath = buildVerticalCurvePath(bridge.sy, bridge.ey, curveStepPx, ::arcX)
                val arc = bridge.arc
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedY = StarBridgeGeometry.computeAlignedProgressPos(bridge.sy, bridge.ey, nowYPx)
                val alignedX = arcX(alignedY)
                val elapsedPath = if (isActiveNow && alignedY > bridge.sy + 1f) {
                    buildVerticalCurvePath(bridge.sy, alignedY, curveStepPx, ::arcX)
                } else null
                val remainingPath = if (isActiveNow && alignedY < bridge.ey - 1f) {
                    buildVerticalCurvePath(alignedY, bridge.ey, curveStepPx, ::arcX)
                } else null
                CachedVerticalBridgeDraw(bridge, fullPath, elapsedPath, remainingPath, alignedX, alignedY, isActiveNow)
            }

            // Pre-build Vertical Long-Span Portal paths aligned to nowYPx!
            val portalDraws = resolvedVLongPortals.map { portal ->
                val arc = portal.arc
                val startEndY = portal.sy + portal.startTailLen
                fun launchX(y: Float) = StarBridgeGeometry.evalQuarterArchVerticalPortalX(
                    y, portal.sy, portal.sx, portal.startLaneX, portal.startTailLen, isStart = true
                )
                val launchFull = buildVerticalCurvePath(portal.sy, startEndY, curveStepPx, ::launchX)
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val launchInsideNow = isActiveNow && nowYPx > portal.sy + 1f && nowYPx < startEndY - 1f
                val launchLit = if (launchInsideNow) buildVerticalCurvePath(portal.sy, nowYPx, curveStepPx, ::launchX) else null
                val launchFuture = if (launchInsideNow) buildVerticalCurvePath(nowYPx, startEndY, curveStepPx, ::launchX) else null
                val launchNowPt = if (launchInsideNow) Offset(launchX(nowYPx), nowYPx) else null

                val endStartY = portal.ey - portal.endTailLen
                fun landX(y: Float) = StarBridgeGeometry.evalQuarterArchVerticalPortalX(
                    y, portal.ey, portal.ex, portal.endLaneX, portal.endTailLen, isStart = false
                )
                val landFull = buildVerticalCurvePath(endStartY, portal.ey, curveStepPx, ::landX)
                val landFullyBefore = isActiveNow && nowYPx <= endStartY + 1f
                val landInsideNow = isActiveNow && nowYPx > endStartY + 1f && nowYPx < portal.ey - 1f
                val landLit = if (landInsideNow) buildVerticalCurvePath(endStartY, nowYPx, curveStepPx, ::landX) else null
                val landFuture = if (landInsideNow) buildVerticalCurvePath(nowYPx, portal.ey, curveStepPx, ::landX) else null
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
                    val fStep = max(curveStepPx, 10f)
                    focusedFull = buildVerticalCurvePath(portal.sy, portal.ey, fStep, ::fX)
                    if (isActiveNow) {
                        val alignedFY = StarBridgeGeometry.computeAlignedProgressPos(portal.sy, portal.ey, nowYPx)
                        if (alignedFY > portal.sy + 1f) focusedLit = buildVerticalCurvePath(portal.sy, alignedFY, fStep, ::fX)
                        if (alignedFY < portal.ey - 1f) focusedFuture = buildVerticalCurvePath(alignedFY, portal.ey, fStep, ::fX)
                        focusedNowPt = Offset(fX(alignedFY), alignedFY)
                    }
                }
                CachedVerticalPortalDraw(
                    portal, launchFull, launchLit, launchFuture, launchNowPt,
                    landFull, landLit, landFuture, landNowPt, landFullyBefore,
                    focusedFull, focusedLit, focusedFuture, focusedNowPt
                )
            }

            // Pre-solve Zero-Occlusion Vertical NOW Pill + Micro-Pills
            val pillPadHPx = 5.5f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val vPillLodAlpha = ((zoomScale - 0.80f) / 0.14f).coerceIn(0f, 1f)
            val vMinLeftPx = 4f * densityPx
            val vMaxRightPx = cardLeftEdgePx - 5f * densityPx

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

            val pillSizeCache = HashMap<String, Pair<Float, Float>>()
            fun measureVPillPx(label: String): Pair<Float, Float> =
                pillSizeCache.getOrPut(label) {
                    val m = textMeasurer.measure(label, microPillTextStyle)
                    (m.size.width + pillPadHPx * 2f + pillBorderExtraPx) to
                        (m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
                }

            val nowFullLabel = "此刻 $nowTimeText"
            val nowCompactLabel = nowTimeText
            val nowFullMeasured = textMeasurer.measure(nowFullLabel, nowMonoStyle)
            val nowFullW = nowFullMeasured.size.width + 18f * densityPx
            val nowFullH = nowFullMeasured.size.height + 6f * densityPx
            val nowCompactMeasured = textMeasurer.measure(nowCompactLabel, nowMonoStyle)
            val nowCompactW = nowCompactMeasured.size.width + 18f * densityPx
            val nowCompactH = nowCompactMeasured.size.height + 6f * densityPx
            val nowHalfH = nowFullH * 0.5f
            val nowRightGuardPx = 5f * densityPx
            val nowRightLeftPx = (viewportWidthPx - nowFullW - cardRightMarginPx).coerceAtLeast(cardLeftEdgePx)

            val nowHitsAnyCard = timeColumns.indices.any { idx ->
                val halfH = columnHeightsPx[idx] * 0.5f
                val top = columnYsPx[idx] - halfH - nowHalfH - nowRightGuardPx
                val bot = columnYsPx[idx] + halfH + nowHalfH + nowRightGuardPx
                nowYPx in top..bot
            }
            val nowHitsAnyDayHeader = flowResolution.dayHeaderYs.entries.any { (colIdx, headerCenterY) ->
                val headerHalfH = 12f * densityPx
                if (nowYPx !in (headerCenterY - headerHalfH - nowHalfH - nowRightGuardPx)..(headerCenterY + headerHalfH + nowHalfH + nowRightGuardPx)) {
                    false
                } else {
                    val dayText = dayLabelsByColIdx[colIdx]?.first ?: ""
                    val dayW = textMeasurer.measure(dayText, microPillTextStyle).size.width + 20f * densityPx
                    val dayRightX = cardLeftEdgePx + V_BEAK_WIDTH_DP.value * densityPx + dayW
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
                return vPlacer.tryPlace(
                    candidates = cands,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    anchor = GeoPoint(minCx, nowYPx),
                    avoidNowLine = false,
                    allowNowLineFallback = true
                )
            }

            val placedNowBadge = if (!nowHitsAnyCard && !nowHitsAnyDayHeader) {
                PlacedVerticalNowBadge(
                    center = GeoPoint(nowRightLeftPx + nowFullW * 0.5f, nowYPx.coerceAtLeast(nowHalfH + 4f)),
                    label = nowFullLabel,
                    w = nowFullW,
                    h = nowFullH
                )
            } else {
                tryPlaceNowInLeftSky(nowFullW, nowFullH)?.let {
                    PlacedVerticalNowBadge(it, nowFullLabel, nowFullW, nowFullH)
                } ?: tryPlaceNowInLeftSky(nowCompactW, nowCompactH)?.let {
                    PlacedVerticalNowBadge(it, nowCompactLabel, nowCompactW, nowCompactH)
                }
            }

            val placedPills = mutableListOf<PlacedVerticalMicroPill>()
            if (vPillLodAlpha >= 0.05f || focusedTaskId != null) {
                resolvedVBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else vPillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    if (bridge.ey - bridge.sy < 58f * densityPx) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)
                    val (pw, ph) = measureVPillPx(durationText)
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
                                label = durationText,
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
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val catColor = Color(arc.categoryColorHex)

                    val startLabel = "跨${UrgencyCalculator.formatShortPortalDuration(startMillis, deadlineMillis)} ↓"
                    val (sw, sh) = measureVPillPx(startLabel)
                    val sHalfW = sw * 0.5f
                    val startTipY = portal.sy + portal.startTailLen + portal.fadeTipPx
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
                        add(GeoPoint(portal.startLaneX + sHalfW, startTipY + sh * 0.5f + 6f * densityPx))
                    }
                    vPlacer.tryPlace(startCandidates, sw, sh, GeoPoint(portal.sx, portal.sy + 18f * densityPx))?.let { startPos ->
                        placedPills.add(
                            PlacedVerticalMicroPill(
                                key = "vpstart_${arc.taskId}",
                                label = startLabel,
                                accentColor = catColor,
                                widthPx = sw,
                                heightPx = sh,
                                center = startPos,
                                alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                isDimmed = arc.isDimmed,
                                taskId = arc.taskId,
                                jumpTargetXDp = arc.endXDp
                            )
                        )
                    }

                    val endLabel = "↑ 起点"
                    val (ew, eh) = measureVPillPx(endLabel)
                    val eHalfW = ew * 0.5f
                    val endTipY = portal.ey - portal.endTailLen - portal.fadeTipPx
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
                        add(GeoPoint(portal.endLaneX + eHalfW, endTipY - eh * 0.5f - 6f * densityPx))
                    }
                    vPlacer.tryPlace(endCandidates, ew, eh, GeoPoint(portal.ex, portal.ey - 18f * densityPx))?.let { endPos ->
                        placedPills.add(
                            PlacedVerticalMicroPill(
                                key = "vpend_${arc.taskId}",
                                label = endLabel,
                                accentColor = catColor,
                                widthPx = ew,
                                heightPx = eh,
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

            VerticalStageCache(
                flowResolution = flowResolution,
                columnYsPx = columnYsPx,
                columnXsPx = columnXsPx,
                columnHeightsPx = columnHeightsPx,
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

        // Keep fresh columnYsPx synced for anchored pinch & button zoom
        latestColumnYsRef.value = stage.columnYsPx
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
                animate(
                    initialValue = startZoom,
                    targetValue = clamped,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                ) { value, _ ->
                    zoomAnchorHolder.pendingAnchor = anchor
                    zoomAnchorHolder.pendingViewportY = focalViewportY
                    zoomScale = value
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

        // Cached backdrop dot grid points -> 1 single GPU drawPoints call!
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

        // Atmospheric Parallax Backdrop (ZERO composition reads; 1 GPU drawPoints call!)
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

        val scratchPath = remember { Path() }
        val latestStage by rememberUpdatedState(stage)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)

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
                // 1. Vertical Curve Vector Canvas — Cached Paths + Viewport Culled -> Locked 120fps!
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { tapOffset ->
                                val s = latestStage
                                val hitRadius = 28.dp.toPx()
                                var bestIdx = -1
                                var bestDist = Float.POSITIVE_INFINITY
                                for (i in timeColumns.indices) {
                                    val d = hypot(tapOffset.x - s.columnXsPx[i], tapOffset.y - s.columnYsPx[i])
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = i
                                    }
                                }
                                if (bestIdx >= 0 && bestDist <= hitRadius) {
                                    val col = timeColumns[bestIdx]
                                    if (col.nodes.size >= 2) {
                                        onOpenSimultaneousCluster(col)
                                    } else {
                                        onNodeClick(col.nodes.first().taskWithDetails.task.id)
                                    }
                                    return@detectTapGestures
                                }

                                val bridgeHitTol = 14.dp.toPx()
                                val hitLong = s.resolvedPortals
                                    .mapNotNull { p ->
                                        val startDist = if (tapOffset.y in p.sy..(p.sy + p.startTailLen + p.fadeTipPx)) {
                                            abs(tapOffset.x - StarBridgeGeometry.evalQuarterArchVerticalPortalX(tapOffset.y, p.sy, p.sx, p.startLaneX, p.startTailLen, isStart = true))
                                        } else Float.POSITIVE_INFINITY
                                        val endDist = if (tapOffset.y in (p.ey - p.endTailLen - p.fadeTipPx)..p.ey) {
                                            abs(tapOffset.x - StarBridgeGeometry.evalQuarterArchVerticalPortalX(tapOffset.y, p.ey, p.ex, p.endLaneX, p.endTailLen, isStart = false))
                                        } else Float.POSITIVE_INFINITY
                                        val d = min(startDist, endDist)
                                        if (d <= bridgeHitTol) p to d else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitLong != null) {
                                    onNodeFocusToggle(hitLong.arc.taskId)
                                    return@detectTapGestures
                                }

                                val evalW: (Float) -> Float = { y ->
                                    val u = WaveLayoutEngine.wavePhaseU(y, s.columnYsPx, startOffsetPx, halfWavePx)
                                    WaveLayoutEngine.morphedWaveYForPhase(u, spineCenterXPx, waveAmplitudeXPx, previousStyle, curveStyle, morphProgress)
                                }
                                val hitRegular = s.resolvedBridges
                                    .mapNotNull { bridge ->
                                        if (tapOffset.y in (bridge.sy - 10f)..(bridge.ey + 10f)) {
                                            val wx = StarBridgeGeometry.evalVerticalBridgeX(
                                                bridge = bridge,
                                                y = tapOffset.y,
                                                horizonArchFactor = horizonArchFactor,
                                                laneStepPx = regularVLaneStepPx,
                                                baseWaveX = evalW
                                            )
                                            val d = abs(tapOffset.x - wx)
                                            if (d <= bridgeHitTol) bridge to d else null
                                        } else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitRegular != null) {
                                    onNodeFocusToggle(hitRegular.arc.taskId)
                                } else if (latestFocusedId != null) {
                                    onNodeFocusToggle(latestFocusedId!!)
                                }
                            }
                        }
                ) {
                    val pulseProgress = pulseProgressState.value
                    val flowPhase = flowPhaseState.value
                    val visTop = scrollState.value - 160f
                    val visBottom = scrollState.value + viewportHeightPx + 160f

                    // Cached base vertical wave spine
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

                    // Horizontal magnetic filaments (viewport culled)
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
                        val alpha = when {
                            allDimmed -> 0.14f
                            allDone -> 0.30f
                            else -> 0.82f
                        }
                        val nodeEdgeX = nx + (if (col.nodes.size >= 2) 13.dp.toPx() else 9.dp.toPx())
                        val beakTipX = cardLeftEdgePx
                        if (beakTipX > nodeEdgeX) {
                            drawLine(
                                color = accent.copy(alpha = 0.78f * alpha),
                                start = Offset(nodeEdgeX, ny),
                                end = Offset(beakTipX, ny),
                                strokeWidth = 1.3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = 1.8.dp.toPx(), center = Offset(beakTipX, ny))
                    }

                    // Silky Luminous Left-Sky Rainbow Bridges (cached paths + viewport culled + exact NOW progress!)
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

                    // Graceful Luminous Vertical Long-Span Portals (cached paths + NOW aligned!)
                    stage.portalDraws.forEach { pd ->
                        val p = pd.portal
                        val focused = focusedTaskId == p.arc.taskId
                        if (!focused && p.sy + p.startTailLen + p.fadeTipPx < visTop && p.ey - p.endTailLen - p.fadeTipPx > visBottom) {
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

                    // Horizontal NOW Laser Line + Radar Jewel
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

                    // Sculpted Single Jewels & Simultaneous Capsules (viewport culled + reusable Path!)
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
                                    x = (cardLeftEdgePx + with(density) { V_BEAK_WIDTH_DP.toPx() }).roundToInt(),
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

                // 4. Sleek Right-Column Cards (NO left vertical accent bars!)
                timeColumns.forEachIndexed { idx, col ->
                    val cy = stage.columnYsPx[idx]
                    val chDp = columnCardHeightDp(col)
                    val chPx = stage.columnHeightsPx[idx]
                    val cardTopPx = (cy - chPx * 0.5f).coerceAtLeast(4f)

                    if (col.nodes.size == 1) {
                        val node = col.nodes.first()
                        key(node.nodeKey) {
                            SleekVerticalNodeCard(
                                node = node,
                                nowMillis = nowMillis,
                                isCompact = isCompactCard,
                                isFocused = focusedTaskId == node.taskWithDetails.task.id,
                                onClick = { onNodeClick(node.taskWithDetails.task.id) },
                                onLongClick = { onNodeFocusToggle(node.taskWithDetails.task.id) },
                                onToggleComplete = {
                                    onToggleComplete(
                                        node.taskWithDetails.task.id,
                                        node.taskWithDetails.task.isCompleted
                                    )
                                },
                                modifier = Modifier
                                    .offset { IntOffset(cardLeftEdgePx.roundToInt(), cardTopPx.roundToInt()) }
                                    .width(cardTotalWidthDp)
                                    .height(chDp)
                            )
                        }
                    } else {
                        key("vgrp_${col.columnIndex}_${col.timestampMillis}") {
                            VerticalSimultaneousGroupCard(
                                column = col,
                                nowMillis = nowMillis,
                                focusedTaskId = focusedTaskId,
                                isCompact = isCompactCard,
                                onNodeClick = onNodeClick,
                                onNodeFocusToggle = onNodeFocusToggle,
                                onToggleComplete = onToggleComplete,
                                onOpenAll = { onOpenSimultaneousCluster(col) },
                                modifier = Modifier
                                    .offset { IntOffset(cardLeftEdgePx.roundToInt(), cardTopPx.roundToInt()) }
                                    .width(cardTotalWidthDp)
                                    .height(chDp)
                            )
                        }
                    }
                }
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

private fun buildVerticalCurvePath(
    startY: Float,
    endY: Float,
    stepPx: Float,
    evalX: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startY, endY)
    val safeEnd = maxOf(startY, endY)
    val safeStep = stepPx.coerceAtLeast(3f)
    var y = safeStart
    path.moveTo(evalX(y), y)
    while (y < safeEnd) {
        y = (y + safeStep).coerceAtMost(safeEnd)
        path.lineTo(evalX(y), y)
    }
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
            endY = startEndY + portal.fadeTipPx
        ),
        start = Offset(portal.startLaneX, startEndY),
        end = Offset(portal.startLaneX, startEndY + portal.fadeTipPx),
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
            startY = endStartY - portal.fadeTipPx,
            endY = endStartY
        ),
        start = Offset(portal.endLaneX, endStartY - portal.fadeTipPx),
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
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)

    val outerAuraBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.38f else 0.24f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * baseAlpha)
        ),
        startY = bridge.sy,
        endY = bridge.ey
    )
    val midGlowBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.28f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.48f else 0.30f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.28f) * baseAlpha)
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
                color = categoryColor.copy(alpha = 0.28f),
                style = Stroke(
                    width = if (isFocused) 5.dp.toPx() else 3.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
                )
            )
        }
        cached.elapsedPath?.let { elapsedPath ->
            drawPath(
                path = elapsedPath,
                brush = outerAuraBrush,
                style = Stroke(width = if (isFocused) 20.dp.toPx() else 14.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                brush = midGlowBrush,
                style = Stroke(width = if (isFocused) 11.dp.toPx() else 8.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                brush = coreRainbowBrush,
                style = Stroke(width = if (isFocused) 6.dp.toPx() else 4.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = elapsedPath,
                color = Color.White.copy(alpha = 0.36f * baseAlpha),
                style = Stroke(width = if (isFocused) 1.3.dp.toPx() else 1.05.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val litSpan = cached.progressEndY - bridge.sy
            if (litSpan > 16.dp.toPx()) {
                val beadY = bridge.sy + litSpan * flowPhase
                val beadX = StarBridgeGeometry.evalVerticalBridgeX(
                    bridge, beadY, horizonArchFactor, laneStepPx, baseWaveX
                )
                drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 4.8.dp.toPx(), center = Offset(beadX, beadY))
                drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 2.1.dp.toPx(), center = Offset(beadX, beadY))
            }
        }
        drawVNowCometHead(
            center = Offset(cached.progressEndX, cached.progressEndY),
            categoryColor = categoryColor,
            nowBeaconColor = waveColors.nowBeaconColor,
            pulseProgress = pulseProgress
        )
    } else {
        drawPath(
            path = cached.fullPath,
            brush = outerAuraBrush,
            style = Stroke(width = if (isFocused) 19.dp.toPx() else 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            brush = midGlowBrush,
            style = Stroke(width = if (isFocused) 10.5.dp.toPx() else 7.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            brush = coreRainbowBrush,
            style = Stroke(width = if (isFocused) 5.8.dp.toPx() else 4.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = cached.fullPath,
            color = Color.White.copy(alpha = 0.32f * baseAlpha),
            style = Stroke(width = if (isFocused) 1.25.dp.toPx() else 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
    scratchPath: Path
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = if (allDimmed) 0.22f else 1f
    val halfW = 10.dp.toPx()
    val halfH = 14.dp.toPx()
    val poleOffset = 6.5.dp.toPx()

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

/**
 * Unified Simultaneous Moment Group Card in Vertical Mode (NO internal vertical bars!).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalSimultaneousGroupCard(
    column: TimeColumnLayout,
    nowMillis: Long,
    focusedTaskId: Long?,
    isCompact: Boolean,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val clockOnly = remember(column.timestampMillis) {
        Instant.ofEpochMilli(column.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
    }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val allDimmed = column.nodes.all { it.isDimmed }
    val borderColor = if (anyFocused) MaterialTheme.colorScheme.primary else waveColors.cardBorder.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (allDimmed) 0.28f else 1f }
            .drawWithCache {
                val beakW = V_BEAK_WIDTH_DP.toPx()
                val path = buildLeftBeakSpeechPath(
                    bodyLeft = beakW,
                    width = size.width,
                    height = size.height,
                    cornerRadius = 13.dp.toPx(),
                    beakTipY = size.height * 0.5f,
                    beakHalfHeight = 8.dp.toPx()
                )
                val glowStroke = Stroke(width = if (anyFocused) 5.dp.toPx() else 3.dp.toPx())
                val borderStroke = Stroke(width = if (anyFocused) 1.4.dp.toPx() else 0.9.dp.toPx(), join = StrokeJoin.Round)
                onDrawBehind {
                    drawPath(
                        path = path,
                        color = waveColors.waveBaseStart.copy(alpha = if (anyFocused) 0.20f else 0.06f),
                        style = glowStroke
                    )
                    drawPath(path = path, color = waveColors.cardSurface.copy(alpha = 0.96f))
                    drawPath(path = path, color = borderColor, style = borderStroke)
                }
            }
            .padding(start = V_BEAK_WIDTH_DP + 9.dp, end = 9.dp, top = 5.dp, bottom = 5.dp)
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
                        text = clockOnly,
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
                            text = "同时刻 · ${column.nodes.size}项",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                if (column.nodes.size > 3) {
                    Surface(
                        onClick = onOpenAll,
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "展开全部",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            val visibleNodes = column.nodes.take(3)
            visibleNodes.forEachIndexed { idx, node ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = waveColors.cardBorder.copy(alpha = 0.45f),
                        thickness = 0.6.dp
                    )
                }
                val task = node.taskWithDetails.task
                val category = node.taskWithDetails.category
                val catColor = category?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                val isStart = node.nodeType == TimelineNodeType.START
                val typeAccent = if (isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
                val countdown = remember(node.timestampMillis, nowMillis, node.nodeType, task.isCompleted) {
                    UrgencyCalculator.formatCountdown(
                        targetMillis = node.timestampMillis,
                        nowMillis = nowMillis,
                        nodeType = node.nodeType,
                        isCompleted = task.isCompleted
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .alpha(if (node.isDimmed) 0.35f else if (task.isCompleted) 0.62f else 1f)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onNodeClick(task.id) },
                            onLongClick = { onNodeFocusToggle(task.id) }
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
                                if (isStart) drawCircle(color = typeAccent)
                                else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                            }
                            Text(
                                text = node.nodeType.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = typeAccent
                            )
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = if (isCompact) 11.5.sp else 12.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = countdown,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (category != null) {
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    color = catColor.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { onToggleComplete(task.id, task.isCompleted) },
                        shape = CircleShape,
                        color = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
                        border = BorderStroke(
                            1.2.dp,
                            if (task.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.size(17.dp)
                    ) {
                        if (task.isCompleted) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "已完成",
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (column.nodes.size > 3) {
                Surface(
                    onClick = onOpenAll,
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "还有 ${column.nodes.size - 3} 个同时刻节点 · 点击查看全部",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SleekVerticalNodeCard(
    node: WaveNodeLayout,
    nowMillis: Long,
    isCompact: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val task = node.taskWithDetails.task
    val category = node.taskWithDetails.category
    val categoryColor = category?.colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val isStart = node.nodeType == TimelineNodeType.START
    val typeAccent = if (isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor

    val urgencyColor = when (node.urgency) {
        TaskUrgency.COMPLETED -> waveColors.completedMutedColor
        TaskUrgency.OVERDUE -> waveColors.overdueColor
        TaskUrgency.CRITICAL -> waveColors.deadlineNodeColor
        TaskUrgency.IN_PROGRESS -> waveColors.inProgressColor
        TaskUrgency.SOON -> waveColors.soonColor
        TaskUrgency.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val countdownText = remember(node.timestampMillis, nowMillis, node.nodeType, task.isCompleted) {
        UrgencyCalculator.formatCountdown(
            targetMillis = node.timestampMillis,
            nowMillis = nowMillis,
            nodeType = node.nodeType,
            isCompleted = task.isCompleted
        )
    }
    val timeClockOnly = remember(node.timestampMillis) {
        Instant.ofEpochMilli(node.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> 1.02f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "v_sleek_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            node.isDimmed -> 0.24f
            task.isCompleted -> 0.62f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "v_sleek_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(180),
        label = "v_check_fill"
    )

    val borderColor = when {
        isFocused -> categoryColor
        node.urgency == TaskUrgency.OVERDUE && !task.isCompleted -> waveColors.overdueColor.copy(alpha = 0.68f)
        node.urgency == TaskUrgency.CRITICAL && !task.isCompleted -> typeAccent.copy(alpha = 0.50f)
        else -> waveColors.cardBorder.copy(alpha = 0.78f)
    }

    val tintMix = Color(
        red = (waveColors.cardSurface.red * 0.91f + categoryColor.red * 0.09f).coerceIn(0f, 1f),
        green = (waveColors.cardSurface.green * 0.91f + categoryColor.green * 0.09f).coerceIn(0f, 1f),
        blue = (waveColors.cardSurface.blue * 0.91f + categoryColor.blue * 0.09f).coerceIn(0f, 1f),
        alpha = 0.96f
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = cardAlpha
            }
            .drawWithCache {
                val beakW = V_BEAK_WIDTH_DP.toPx()
                val bodyLeft = beakW
                val path = buildLeftBeakSpeechPath(
                    bodyLeft = bodyLeft,
                    width = size.width,
                    height = size.height,
                    cornerRadius = 13.dp.toPx(),
                    beakTipY = size.height * 0.5f,
                    beakHalfHeight = 8.dp.toPx()
                )
                val fillBrush = Brush.linearGradient(
                    colors = listOf(waveColors.cardSurface.copy(alpha = 0.96f), tintMix),
                    start = Offset(bodyLeft, 0f),
                    end = Offset(size.width, size.height)
                )
                val glowStroke = Stroke(width = if (isFocused) 5.5.dp.toPx() else 3.dp.toPx())
                val borderStroke = Stroke(width = if (isFocused) 1.4.dp.toPx() else 0.85.dp.toPx(), join = StrokeJoin.Round)

                onDrawBehind {
                    drawPath(
                        path = path,
                        color = categoryColor.copy(alpha = if (isFocused) 0.22f else 0.06f),
                        style = glowStroke
                    )
                    drawPath(path = path, brush = fillBrush)
                    drawPath(path = path, color = borderColor, style = borderStroke)
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = V_BEAK_WIDTH_DP + 9.dp,
                end = 9.dp,
                top = if (isCompact) 5.dp else 7.dp,
                bottom = if (isCompact) 5.dp else 7.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Canvas(modifier = Modifier.size(6.dp)) {
                        if (isStart) drawCircle(color = typeAccent)
                        else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact) 11.sp else 12.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    Text(
                        text = node.nodeType.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = typeAccent.copy(alpha = 0.80f),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (node.isPaired) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = categoryColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    if (category != null) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onToggleComplete,
                    shape = CircleShape,
                    color = checkFillColor,
                    border = BorderStroke(
                        width = 1.25.dp,
                        color = if (task.isCompleted) waveColors.startNodeColor else categoryColor.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.size(18.dp)
                ) {
                    if (task.isCompleted) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (isCompact) 12.5.sp else 13.5.sp,
                    lineHeight = if (isCompact) 15.sp else 16.5.sp
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    fontWeight = if (node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                    color = urgencyColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (node.taskWithDetails.totalSubtaskCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = {
                                node.taskWithDetails.completedSubtaskCount.toFloat() /
                                    node.taskWithDetails.totalSubtaskCount.coerceAtLeast(1).toFloat()
                            },
                            color = categoryColor,
                            trackColor = categoryColor.copy(alpha = 0.18f),
                            modifier = Modifier
                                .width(28.dp)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Text(
                            text = "${node.taskWithDetails.completedSubtaskCount}/${node.taskWithDetails.totalSubtaskCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 9.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = categoryColor
                        )
                    }
                }
            }
        }
    }
}

private fun buildLeftBeakSpeechPath(
    bodyLeft: Float,
    width: Float,
    height: Float,
    cornerRadius: Float,
    beakTipY: Float,
    beakHalfHeight: Float
): Path {
    val r = cornerRadius.coerceAtMost(height * 0.42f)
    val clampedTipY = beakTipY.coerceIn(r + beakHalfHeight + 3f, height - r - beakHalfHeight - 3f)

    return Path().apply {
        moveTo(bodyLeft + r, 0f)
        lineTo(width - r, 0f)
        arcTo(
            rect = Rect(width - 2 * r, 0f, width, 2 * r),
            startAngleDegrees = -90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(width, height - r)
        arcTo(
            rect = Rect(width - 2 * r, height - 2 * r, width, height),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bodyLeft + r, height)
        arcTo(
            rect = Rect(bodyLeft, height - 2 * r, bodyLeft + 2 * r, height),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(bodyLeft, clampedTipY + beakHalfHeight)
        cubicTo(
            bodyLeft, clampedTipY + beakHalfHeight * 0.42f,
            0f, clampedTipY + beakHalfHeight * 0.22f,
            0f, clampedTipY
        )
        cubicTo(
            0f, clampedTipY - beakHalfHeight * 0.22f,
            bodyLeft, clampedTipY - beakHalfHeight * 0.42f,
            bodyLeft, clampedTipY - beakHalfHeight
        )
        lineTo(bodyLeft, r)
        arcTo(
            rect = Rect(bodyLeft, 0f, bodyLeft + 2 * r, 2 * r),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        close()
    }
}
