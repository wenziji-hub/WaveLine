package com.waveline.timeline.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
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
import kotlinx.coroutines.flow.SharedFlow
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

/**
 * Redesigned v5.0.0 Portrait Vertical Curve Timeline:
 * - Spacious 32% left cosmic sky for concentric non-crossing Star Bridges & exact zero-occlusion pills
 * - Sleek right editorial column with unified Simultaneous Moment Group cards (no fake "one before, one after"!)
 * - Dynamic non-overlapping vertical flow with dedicated day-divider bands & non-blocking NOW indicator
 * - Native 1-finger vertical fling scroll + 2-finger pinch-to-zoom + Zoom HUD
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
    var hasAutoScrolledInitial by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    val animatedZoom by animateFloatAsState(
        targetValue = zoomScale,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "vertical_zoom"
    )

    var previousStyle by remember { mutableStateOf(curveStyle) }
    val morphAnim = remember { Animatable(1f) }
    LaunchedEffect(curveStyle) {
        if (curveStyle != previousStyle) {
            morphAnim.snapTo(0f)
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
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

    val infiniteTransition = rememberInfiniteTransition(label = "vertical_waveline_v5_kinetic")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "v_pulse"
    )
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "v_flow"
    )
    val ambientBreath by infiniteTransition.animateFloat(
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
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoomChange = event.calculateZoom()
                            if (abs(zoomChange - 1f) > 0.002f) {
                                zoomScale = (zoomScale * zoomChange).coerceIn(V_MIN_ZOOM, V_MAX_ZOOM)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val viewportWidthDp = maxWidth
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }

        // Distinct chronological time columns
        val timeColumns = remember(layout.timeColumns, layout.nodes) {
            if (layout.timeColumns.isNotEmpty()) layout.timeColumns
            else layout.nodes.groupBy { it.columnIndex }.toSortedMap().values.mapIndexed { idx, group ->
                TimeColumnLayout(idx, group.first().timestampMillis, group.first().xDp, group)
            }
        }

        // Sleeker, better-proportioned Vertical Cards scaled gently with fontScale + dynamic Simultaneous Group heights!
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val isCompactCard = animatedZoom < 0.78f
        val singleCardHeightDp = when {
            isCompactCard -> (64f * fontScaleFactor).dp
            animatedZoom > 1.25f -> (82f * fontScaleFactor).dp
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
        val today = remember(nowMillis) { Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate() }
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

        // Map raw xDp -> desired vertical Y, then run guaranteed non-overlapping flow layout!
        val verticalScaleRatio = 0.74f * animatedZoom
        val topFloorPx = with(density) { 18.dp.toPx() }
        val dayHeaderBandPx = with(density) { 28.dp.toPx() }
        val minCardGapPx = with(density) { 10.dp.toPx() }
        val bottomPaddingPx = with(density) { 96.dp.toPx() }
        val startOffsetPx = topFloorPx + dayHeaderBandPx + with(density) { singleCardHeightDp.toPx() * 0.5f }
        val halfWavePx = with(density) { (layout.halfWaveLengthDp * verticalScaleRatio).dp.toPx() }

        fun rawMapY(xDp: Float): Float {
            val deltaDp = (xDp - layout.startOffsetDp) * verticalScaleRatio
            return startOffsetPx + with(density) { deltaDp.dp.toPx() }
        }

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

        // Map any xDp (such as layout.nowXDp or jump targets) cleanly into the resolved vertical Y space!
        fun mapResolvedY(xDp: Float): Float {
            if (timeColumns.isEmpty()) return rawMapY(xDp)
            val firstCol = timeColumns.first()
            if (xDp <= firstCol.xDp) {
                return (columnYsPx.first() - with(density) { ((firstCol.xDp - xDp) * verticalScaleRatio).dp.toPx() })
                    .coerceAtLeast(with(density) { 22.dp.toPx() })
            }
            val lastIdx = timeColumns.lastIndex
            val lastCol = timeColumns[lastIdx]
            if (xDp >= lastCol.xDp) {
                return columnYsPx[lastIdx] + with(density) { ((xDp - lastCol.xDp) * verticalScaleRatio).dp.toPx() }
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

        val nowYPx = mapResolvedY(layout.nowXDp)
        val totalHeightPx = maxOf(
            viewportHeightPx + with(density) { 40.dp.toPx() },
            max(flowResolution.contentBottomY, nowYPx) + bottomPaddingPx
        )
        val totalHeightDp = with(density) { totalHeightPx.toDp() }

        // Balanced Left Cosmic Corridor (~32% width) + Sleek Right Card Column!
        val spineCenterXPx = (viewportWidthPx * 0.32f).coerceIn(
            with(density) { 106.dp.toPx() },
            with(density) { 146.dp.toPx() }
        )
        val waveAmplitudeXPx = (spineCenterXPx * 0.20f).coerceIn(
            with(density) { 11.dp.toPx() },
            with(density) { 22.dp.toPx() }
        )
        val cardLeftEdgePx = spineCenterXPx + waveAmplitudeXPx + with(density) { 16.dp.toPx() }
        val cardRightMarginPx = with(density) { 12.dp.toPx() }
        val cardTotalWidthDp = with(density) {
            (viewportWidthPx - cardLeftEdgePx - cardRightMarginPx).coerceAtLeast(168.dp.toPx()).toDp()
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

        val colYByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to columnYsPx[idx] }
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }
        val regularVSpans = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val longVSpans = remember(layout.spanArcs) { layout.spanArcs.filter { it.isLongSpan } }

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
        val safeLeftSkyPx = with(density) { 10.dp.toPx() }
        val maxLeftStarArchPx = (spineCenterXPx - spineMaxExcursionPx - safeLeftSkyPx)
            .coerceIn(with(density) { 28.dp.toPx() }, with(density) { 86.dp.toPx() })
        val regularVLaneStepPx = with(density) { 7.dp.toPx() }

        val vNodeObstacles = timeColumns.mapIndexed { idx, col ->
            val ny = columnYsPx[idx]
            val nx = evalWaveX(ny)
            if (col.nodes.size >= 2) {
                NodeObstacle(nx, ny, with(density) { 12.dp.toPx() }, with(density) { 15.dp.toPx() })
            } else {
                NodeObstacle(nx, ny, with(density) { 9.5.dp.toPx() }, with(density) { 9.5.dp.toPx() })
            }
        }
        val vFilaments = timeColumns.mapIndexed { idx, _ ->
            val ny = columnYsPx[idx]
            HorizontalFilamentObstacle(ny, evalWaveX(ny), cardLeftEdgePx)
        }

        val resolvedVBridges = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = regularVSpans,
            startPoints = regularStartPts,
            endPoints = regularEndPts,
            spineCenterXPx = spineCenterXPx,
            spineMaxExcursionPx = spineMaxExcursionPx,
            minArchWidthPx = with(density) { 22.dp.toPx() }.coerceAtMost(maxLeftStarArchPx * 0.65f),
            maxArchWidthPx = maxLeftStarArchPx,
            minTierGapPx = with(density) { 14.dp.toPx() },
            baseShoulderPx = with(density) { 38.dp.toPx() },
            minShoulderPx = with(density) { 14.dp.toPx() },
            intermediateNodes = vNodeObstacles,
            densityScale = density.density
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
            waveClearPx = with(density) { 12.dp.toPx() },
            bridgeAvoidPx = with(density) { 8.5.dp.toPx() },
            baseTailLenPx = with(density) { (48f * animatedZoom.coerceIn(0.88f, 1.06f)).dp.toPx() },
            minTailLenPx = with(density) { 30.dp.toPx() },
            fadeTipPx = with(density) { 10.dp.toPx() },
            evalWaveX = ::evalWaveX,
            nodeObstacles = vNodeObstacles,
            densityScale = density.density
        )

        val targetNowScrollPx = remember(nowYPx, viewportHeightPx, totalHeightPx) {
            (nowYPx - viewportHeightPx * 0.36f)
                .coerceIn(0f, (totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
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
        LaunchedEffect(scrollToXSignal, viewportHeightPx, totalHeightPx, animatedZoom, columnYsPx) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (mapResolvedY(targetXDp) - viewportHeightPx * 0.42f)
                    .coerceIn(0f, (totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Atmospheric Parallax Backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val parallaxY = -scrollState.value * 0.14f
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

            val dotSpacing = 28.dp.toPx()
            val dotShiftY = (-(scrollState.value * 0.28f)) % dotSpacing
            val dotColor = waveColors.subtleGuideLine.copy(alpha = 0.17f)
            var gy = dotShiftY
            while (gy < size.height) {
                var gx = 14.dp.toPx()
                while (gx < size.width - 10.dp.toPx()) {
                    drawCircle(color = dotColor, radius = 0.85.dp.toPx(), center = Offset(gx, gy))
                    gx += dotSpacing
                }
                gy += dotSpacing
            }
        }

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
            ) {
                val nowX = evalWaveX(nowYPx)

                // 1. Vertical Curve Vector Canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, curveStyle, morphProgress, animatedZoom, columnYsPx) {
                            detectTapGestures { tapOffset ->
                                val hitRadius = 28.dp.toPx()
                                val hitIdx = timeColumns.indices.minByOrNull { idx ->
                                    val ny = columnYsPx[idx]
                                    val nx = evalWaveX(ny)
                                    hypot(tapOffset.x - nx, tapOffset.y - ny)
                                }
                                if (hitIdx != null) {
                                    val ny = columnYsPx[hitIdx]
                                    val nx = evalWaveX(ny)
                                    if (hypot(tapOffset.x - nx, tapOffset.y - ny) <= hitRadius) {
                                        val col = timeColumns[hitIdx]
                                        if (col.nodes.size >= 2) {
                                            onOpenSimultaneousCluster(col)
                                        } else {
                                            onNodeClick(col.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }
                                }

                                val bridgeHitTol = 14.dp.toPx()
                                val hitLong = resolvedVLongPortals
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

                                val hitRegular = resolvedVBridges
                                    .mapNotNull { bridge ->
                                        if (tapOffset.y in (bridge.sy - 10f)..(bridge.ey + 10f)) {
                                            val wx = StarBridgeGeometry.evalVerticalBridgeX(
                                                bridge = bridge,
                                                y = tapOffset.y,
                                                horizonArchFactor = horizonArchFactor,
                                                laneStepPx = regularVLaneStepPx,
                                                baseWaveX = ::evalWaveX
                                            )
                                            val d = abs(tapOffset.x - wx)
                                            if (d <= bridgeHitTol) bridge to d else null
                                        } else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitRegular != null) {
                                    onNodeFocusToggle(hitRegular.arc.taskId)
                                } else if (focusedTaskId != null) {
                                    onNodeFocusToggle(focusedTaskId)
                                }
                            }
                        }
                ) {
                    // Base continuous vertical wave spine
                    val basePath = buildVerticalWavePath(0f, size.height, ::evalWaveX)
                    drawPath(
                        path = basePath,
                        color = waveColors.waveGlow.copy(alpha = 0.28f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = basePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.56f),
                                waveColors.waveBaseEnd.copy(alpha = 0.66f),
                                waveColors.waveBaseStart.copy(alpha = 0.56f)
                            )
                        ),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Horizontal magnetic filaments connecting each column jewel cleanly to its right-hand card beak
                    timeColumns.forEachIndexed { idx, col ->
                        val ny = columnYsPx[idx]
                        val nx = evalWaveX(ny)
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

                    // Concentric Left-Sky Star Bridges
                    resolvedVBridges.forEach { bridge ->
                        drawConcentricVerticalStarBridge(
                            bridge = bridge,
                            isFocused = focusedTaskId == bridge.arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularVLaneStepPx,
                            flowPhase = flowPhase,
                            waveColors = waveColors,
                            baseWaveX = ::evalWaveX
                        )
                    }

                    // Concise Zero-Crossing Vertical Long-Span Portals
                    resolvedVLongPortals.forEach { portal ->
                        drawVerticalQuarterArchPortal(
                            portal = portal,
                            isFocused = focusedTaskId == portal.arc.taskId,
                            flowPhase = flowPhase,
                            waveColors = waveColors
                        )
                    }

                    // Horizontal NOW Laser Line + Radar Jewel
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                waveColors.nowBeaconColor.copy(alpha = 0.56f),
                                waveColors.nowBeaconColor.copy(alpha = 0.24f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(8.dp.toPx(), nowYPx),
                        end = Offset(size.width - 12.dp.toPx(), nowYPx),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), flowPhase * 24f)
                    )
                    val r1 = (6.dp + 13.dp * pulseProgress).toPx()
                    val r2 = (6.dp + 13.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.38f),
                        radius = r1,
                        center = Offset(nowX, nowYPx),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.22f),
                        radius = r2,
                        center = Offset(nowX, nowYPx),
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 5.2.dp.toPx(), center = Offset(nowX, nowYPx))
                    drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = Offset(nowX, nowYPx))

                    // Sculpted Single Jewels & Simultaneous Twin/Cluster Capsules
                    timeColumns.forEachIndexed { idx, col ->
                        val ny = columnYsPx[idx]
                        val nx = evalWaveX(ny)
                        if (col.nodes.size == 1) {
                            val node = col.nodes.first()
                            drawVerticalSculptedNode(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors
                            )
                        } else {
                            drawVerticalSimultaneousCapsule(
                                column = col,
                                center = Offset(nx, ny),
                                focusedTaskId = focusedTaskId,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors
                            )
                        }
                    }
                }

                // 2. PIXEL-ACCURATE ZERO-OCCLUSION VERTICAL PILL LAYER
                val pillPadHPx = with(density) { 5.5.dp.toPx() }
                val pillPadVPx = with(density) { 2.dp.toPx() }
                val pillBorderExtraPx = with(density) { 2.dp.toPx() }
                val vPillLodAlpha = ((animatedZoom - 0.80f) / 0.14f).coerceIn(0f, 1f)
                val vMinLeftPx = with(density) { 4.dp.toPx() }
                val vMaxRightPx = cardLeftEdgePx - with(density) { 5.dp.toPx() }

                val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
                    corridorMinX = vMinLeftPx,
                    corridorMaxX = vMaxRightPx,
                    canvasMinY = with(density) { 8.dp.toPx() },
                    canvasMaxY = totalHeightPx - with(density) { 8.dp.toPx() },
                    regularBridges = resolvedVBridges,
                    longPortals = resolvedVLongPortals,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularVLaneStepPx,
                    nodeObstacles = vNodeObstacles,
                    filaments = vFilaments,
                    nowXPx = nowX,
                    nowYPx = nowYPx,
                    nowDotRadiusPx = with(density) { 13.dp.toPx() },
                    bridgePadPx = with(density) { 6.dp.toPx() },
                    spinePadPx = with(density) { 6.5.dp.toPx() },
                    nodePadPx = with(density) { 6.5.dp.toPx() },
                    filamentPadYPx = with(density) { 5.5.dp.toPx() },
                    pillGapPx = with(density) { 4.5.dp.toPx() },
                    evalWaveX = ::evalWaveX,
                    focusedLongPortalTaskId = focusedTaskId,
                    densityScale = density.density
                )

                fun measureVPillPx(label: String): Pair<Float, Float> {
                    val m = textMeasurer.measure(label, microPillTextStyle)
                    return (m.size.width + pillPadHPx * 2f + pillBorderExtraPx) to
                        (m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
                }

                // 2.0 PRIORITY ZERO-OCCLUSION NOW PILL — reserved FIRST so NO bridge, portal, card, day header, or micro-pill collides with it!
                val nowTimeText = remember(nowMillis) {
                    Instant.ofEpochMilli(nowMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
                }
                val nowFullLabel = "此刻 $nowTimeText"
                val nowCompactLabel = nowTimeText
                val nowMonoStyle = microPillTextStyle.copy(fontFamily = FontFamily.Monospace)
                val nowFullMeasured = textMeasurer.measure(nowFullLabel, nowMonoStyle)
                val nowFullW = nowFullMeasured.size.width + with(density) { 18.dp.toPx() }
                val nowFullH = nowFullMeasured.size.height + with(density) { 6.dp.toPx() }
                val nowCompactMeasured = textMeasurer.measure(nowCompactLabel, nowMonoStyle)
                val nowCompactW = nowCompactMeasured.size.width + with(density) { 18.dp.toPx() }
                val nowCompactH = nowCompactMeasured.size.height + with(density) { 6.dp.toPx() }
                val nowHalfH = nowFullH * 0.5f
                val nowRightGuardPx = with(density) { 5.dp.toPx() }
                val nowRightLeftPx = (viewportWidthPx - nowFullW - cardRightMarginPx).coerceAtLeast(cardLeftEdgePx)

                val nowHitsAnyCard = timeColumns.indices.any { idx ->
                    val halfH = columnHeightsPx[idx] * 0.5f
                    val top = columnYsPx[idx] - halfH - nowHalfH - nowRightGuardPx
                    val bot = columnYsPx[idx] + halfH + nowHalfH + nowRightGuardPx
                    nowYPx in top..bot
                }
                val nowHitsAnyDayHeader = flowResolution.dayHeaderYs.entries.any { (colIdx, headerCenterY) ->
                    val headerHalfH = with(density) { 12.dp.toPx() }
                    if (nowYPx !in (headerCenterY - headerHalfH - nowHalfH - nowRightGuardPx)..(headerCenterY + headerHalfH + nowHalfH + nowRightGuardPx)) {
                        false
                    } else {
                        // Day headers sit at cardLeftEdgePx + beakWidth on the LEFT; only collide if horizontally overlapping right-aligned NOW pill!
                        val dayText = dayLabelsByColIdx[colIdx]?.first ?: ""
                        val dayW = textMeasurer.measure(dayText, microPillTextStyle).size.width + with(density) { 20.dp.toPx() }
                        val dayRightX = cardLeftEdgePx + with(density) { V_BEAK_WIDTH_DP.toPx() } + dayW
                        dayRightX + with(density) { 8.dp.toPx() } > nowRightLeftPx
                    }
                }

                fun tryPlaceNowInLeftSky(widthPx: Float, heightPx: Float): GeoPoint? {
                    val hw = widthPx * 0.5f
                    val minCx = vMinLeftPx + hw + 1f
                    val maxCx = (nowX - with(density) { 14.dp.toPx() } - hw).coerceAtLeast(minCx)
                    val xSteps = listOf(
                        minCx,
                        maxCx,
                        (minCx + maxCx) * 0.5f,
                        minCx + (maxCx - minCx) * 0.25f,
                        minCx + (maxCx - minCx) * 0.75f
                    )
                    val cands = buildList {
                        for (dyDp in listOf(0f, -18f, 18f, -34f, 34f, -52f, 52f, -72f, 72f)) {
                            val cy = nowYPx + with(density) { dyDp.dp.toPx() }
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

                data class PlacedNowBadge(val center: GeoPoint, val label: String, val w: Float, val h: Float)

                val placedNowBadge: PlacedNowBadge? = if (!nowHitsAnyCard && !nowHitsAnyDayHeader) {
                    PlacedNowBadge(
                        center = GeoPoint(nowRightLeftPx + nowFullW * 0.5f, nowYPx.coerceAtLeast(nowHalfH + 4f)),
                        label = nowFullLabel,
                        w = nowFullW,
                        h = nowFullH
                    )
                } else {
                    tryPlaceNowInLeftSky(nowFullW, nowFullH)?.let {
                        PlacedNowBadge(it, nowFullLabel, nowFullW, nowFullH)
                    } ?: tryPlaceNowInLeftSky(nowCompactW, nowCompactH)?.let {
                        PlacedNowBadge(it, nowCompactLabel, nowCompactW, nowCompactH)
                    }
                }

                if (placedNowBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.nowBeaconColor,
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (placedNowBadge.center.x - placedNowBadge.w * 0.5f).roundToInt(),
                                    y = (placedNowBadge.center.y - placedNowBadge.h * 0.5f).roundToInt().coerceAtLeast(4)
                                )
                            }
                            .size(with(density) { placedNowBadge.w.toDp() }, with(density) { placedNowBadge.h.toDp() })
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
                                text = placedNowBadge.label,
                                style = nowMonoStyle,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // 2A. Regular Vertical Bridge Duration Micro-Tags
                resolvedVBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else vPillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    if (bridge.ey - bridge.sy < with(density) { 58.dp.toPx() }) return@forEach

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
                            for (k in 0..5) {
                                val sampleY = (cy - ph * 0.5f + ph * (k / 5f)).coerceIn(bridge.sy, bridge.ey)
                                val ax = StarBridgeGeometry.evalVerticalBridgeX(
                                    bridge, sampleY, horizonArchFactor, regularVLaneStepPx, ::evalWaveX
                                )
                                if (ax < minX) minX = ax
                                if (ax > maxX) maxX = ax
                            }
                            for (gapDp in listOf(7f, 12f)) {
                                val gap = with(density) { gapDp.dp.toPx() }
                                add(GeoPoint(maxX + gap + halfW, cy))
                                add(GeoPoint(minX - gap - halfW, cy))
                            }
                            add(GeoPoint(vMaxRightPx - halfW - 2f, cy))
                            add(GeoPoint(vMinLeftPx + halfW + 2f, cy))
                        }
                    }
                    val chosen = vPlacer.tryPlace(candidates, pw, ph, GeoPoint(midX, midY)) ?: return@forEach
                    VerticalMicroPill(
                        label = durationText,
                        accentColor = catColor,
                        textStyle = microPillTextStyle,
                        widthPx = pw,
                        heightPx = ph,
                        center = chosen,
                        alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                        isDimmed = arc.isDimmed,
                        onClick = { onNodeFocusToggle(arc.taskId) }
                    )
                }

                // 2B. Vertical Long-Span Portal Jump Micro-Tags ("跨34天 ↓" / "↑ 起点")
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
                        portal.startLaneX + with(density) { 8.dp.toPx() } + sHalfW,
                        vMaxRightPx - sHalfW - 2f,
                        vMinLeftPx + sHalfW + 2f,
                        portal.sx - with(density) { 14.dp.toPx() } - sHalfW
                    )
                    val startCandidates = buildList {
                        for (dyDp in listOf(20f, 32f, 44f, 56f, -20f)) {
                            val cy = portal.sy + with(density) { dyDp.dp.toPx() }
                            for (cx in startXs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(portal.startLaneX + sHalfW, startTipY + sh * 0.5f + with(density) { 6.dp.toPx() }))
                    }
                    val startPos = vPlacer.tryPlace(startCandidates, sw, sh, GeoPoint(portal.sx, portal.sy + with(density) { 18.dp.toPx() }))
                    if (startPos != null) {
                        VerticalMicroPill(
                            label = startLabel,
                            accentColor = catColor,
                            textStyle = microPillTextStyle,
                            widthPx = sw,
                            heightPx = sh,
                            center = startPos,
                            alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                            isDimmed = arc.isDimmed,
                            onClick = { onJumpToNode(arc.endXDp, arc.taskId) }
                        )
                    }

                    val endLabel = "↑ 起点"
                    val (ew, eh) = measureVPillPx(endLabel)
                    val eHalfW = ew * 0.5f
                    val endTipY = portal.ey - portal.endTailLen - portal.fadeTipPx
                    val endXs = listOf(
                        portal.endLaneX + with(density) { 8.dp.toPx() } + eHalfW,
                        vMaxRightPx - eHalfW - 2f,
                        vMinLeftPx + eHalfW + 2f,
                        portal.ex - with(density) { 14.dp.toPx() } - eHalfW
                    )
                    val endCandidates = buildList {
                        for (dyDp in listOf(20f, 32f, 44f, 56f, -20f)) {
                            val cy = portal.ey - with(density) { dyDp.dp.toPx() }
                            for (cx in endXs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(portal.endLaneX + eHalfW, endTipY - eh * 0.5f - with(density) { 6.dp.toPx() }))
                    }
                    val endPos = vPlacer.tryPlace(endCandidates, ew, eh, GeoPoint(portal.ex, portal.ey - with(density) { 18.dp.toPx() }))
                    if (endPos != null) {
                        VerticalMicroPill(
                            label = endLabel,
                            accentColor = catColor,
                            textStyle = microPillTextStyle,
                            widthPx = ew,
                            heightPx = eh,
                            center = endPos,
                            alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                            isDimmed = arc.isDimmed,
                            onClick = { onJumpToNode(arc.startXDp, arc.taskId) }
                        )
                    }
                }

                // 3. Dedicated Unobstructed Day Divider Pills (guaranteed NEVER to touch any card!)
                flowResolution.dayHeaderYs.forEach { (colIdx, headerCenterY) ->
                    val (label, isToday) = dayLabelsByColIdx[colIdx] ?: return@forEach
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

                // 4. Sleek Right-Column Cards: Single Cards AND Unified Simultaneous Moment Group Cards!
                timeColumns.forEachIndexed { idx, col ->
                    val cy = columnYsPx[idx]
                    val chDp = columnCardHeightDp(col)
                    val chPx = columnHeightsPx[idx]
                    val cardTopPx = (cy - chPx * 0.5f).coerceAtLeast(4f)

                    if (col.nodes.size == 1) {
                        val node = col.nodes.first()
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
                    } else {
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

        // Floating Zoom Controls Pill in bottom-right corner
        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = V_MIN_ZOOM,
            maxZoom = V_MAX_ZOOM,
            onZoomOut = { zoomScale = (zoomScale - 0.18f).coerceAtLeast(V_MIN_ZOOM) },
            onResetZoom = { zoomScale = 1f },
            onZoomIn = { zoomScale = (zoomScale + 0.18f).coerceAtMost(V_MAX_ZOOM) },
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
            .alpha(alpha)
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

private fun buildVerticalWavePath(
    startY: Float,
    endY: Float,
    evalX: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startY, endY)
    val safeEnd = maxOf(startY, endY)
    val step = 4f
    var y = safeStart
    path.moveTo(evalX(y), y)
    while (y < safeEnd) {
        y = (y + step).coerceAtMost(safeEnd)
        path.lineTo(evalX(y), y)
    }
    return path
}

private fun DrawScope.drawVerticalQuarterArchPortal(
    portal: ResolvedVerticalPortal,
    isFocused: Boolean,
    flowPhase: Float,
    waveColors: WaveLineExtraColors
) {
    val arc = portal.arc
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.34f
        else -> 0.96f
    }

    val startEndY = portal.sy + portal.startTailLen
    val launchPath = buildVerticalWavePath(portal.sy, startEndY) { y ->
        StarBridgeGeometry.evalQuarterArchVerticalPortalX(y, portal.sy, portal.sx, portal.startLaneX, portal.startTailLen, isStart = true)
    }
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.startNodeColor.copy(alpha = 0.24f * baseAlpha), categoryColor.copy(alpha = 0.18f * baseAlpha), Color.Transparent),
            startY = portal.sy,
            endY = startEndY
        ),
        style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.startNodeColor.copy(alpha = baseAlpha), categoryColor.copy(alpha = 0.92f * baseAlpha), waveColors.deadlineNodeColor.copy(alpha = 0.50f * baseAlpha)),
            startY = portal.sy,
            endY = startEndY
        ),
        style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = 0.44f * baseAlpha), Color.Transparent),
            startY = startEndY,
            endY = startEndY + portal.fadeTipPx
        ),
        start = Offset(portal.startLaneX, startEndY),
        end = Offset(portal.startLaneX, startEndY + portal.fadeTipPx),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    val endStartY = portal.ey - portal.endTailLen
    val landPath = buildVerticalWavePath(endStartY, portal.ey) { y ->
        StarBridgeGeometry.evalQuarterArchVerticalPortalX(y, portal.ey, portal.ex, portal.endLaneX, portal.endTailLen, isStart = false)
    }
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, categoryColor.copy(alpha = 0.18f * baseAlpha), waveColors.deadlineNodeColor.copy(alpha = 0.26f * baseAlpha)),
            startY = endStartY,
            endY = portal.ey
        ),
        style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.startNodeColor.copy(alpha = 0.50f * baseAlpha), categoryColor.copy(alpha = 0.92f * baseAlpha), waveColors.deadlineNodeColor.copy(alpha = baseAlpha)),
            startY = endStartY,
            endY = portal.ey
        ),
        style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = 0.44f * baseAlpha)),
            startY = endStartY - portal.fadeTipPx,
            endY = endStartY
        ),
        start = Offset(portal.endLaneX, endStartY - portal.fadeTipPx),
        end = Offset(portal.endLaneX, endStartY),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    if (arc.isInProgress && !arc.isDimmed) {
        val ly = portal.sy + portal.startTailLen * (flowPhase * 0.90f)
        val lx = StarBridgeGeometry.evalQuarterArchVerticalPortalX(ly, portal.sy, portal.sx, portal.startLaneX, portal.startTailLen, isStart = true)
        drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 3.8.dp.toPx(), center = Offset(lx, ly))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.7.dp.toPx(), center = Offset(lx, ly))

        val ey = portal.ey - portal.endTailLen * ((1f - flowPhase) * 0.90f)
        val ex = StarBridgeGeometry.evalQuarterArchVerticalPortalX(ey, portal.ey, portal.ex, portal.endLaneX, portal.endTailLen, isStart = false)
        drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 3.8.dp.toPx(), center = Offset(ex, ey))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.7.dp.toPx(), center = Offset(ex, ey))
    }

    if (isFocused) {
        val focusedShoulder = min((portal.ey - portal.sy) * 0.14f, 22.dp.toPx())
        val bridgePath = Path().apply {
            moveTo(portal.sx, portal.sy)
            cubicTo(
                portal.sx + (portal.focusedLaneX - portal.sx) * 0.78f, portal.sy,
                portal.focusedLaneX, portal.sy + focusedShoulder * 0.25f,
                portal.focusedLaneX, portal.sy + focusedShoulder
            )
            lineTo(portal.focusedLaneX, portal.ey - focusedShoulder)
            cubicTo(
                portal.focusedLaneX, portal.ey - focusedShoulder * 0.25f,
                portal.ex + (portal.focusedLaneX - portal.ex) * 0.78f, portal.ey,
                portal.ex, portal.ey
            )
        }
        drawPath(
            path = bridgePath,
            color = categoryColor.copy(alpha = 0.18f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bridgePath,
            brush = Brush.verticalGradient(
                colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
                startY = portal.sy,
                endY = portal.ey
            ),
            style = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), -flowPhase * 32f)
            )
        )
    }
}

private fun DrawScope.drawConcentricVerticalStarBridge(
    bridge: ResolvedVerticalBridge,
    isFocused: Boolean,
    horizonArchFactor: Float,
    laneStepPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveX: (Float) -> Float
) {
    val arc = bridge.arc
    if (bridge.ey - bridge.sy < 2f) return
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    fun arcX(y: Float) = StarBridgeGeometry.evalVerticalBridgeX(
        bridge = bridge,
        y = y,
        horizonArchFactor = horizonArchFactor,
        laneStepPx = laneStepPx,
        baseWaveX = baseWaveX
    )

    val fullPath = buildVerticalWavePath(bridge.sy, bridge.ey, ::arcX)

    // Subtle overpass cutout halo for interleaved vertical bridges so crossings stay crisp & readable
    if (bridge.hasTopologicalCrossing && bridge.tier > 0 && !arc.isDimmed && horizonArchFactor > 0.5f) {
        drawPath(
            path = fullPath,
            color = waveColors.canvasBackgroundTop.copy(alpha = 0.78f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    val arcBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startY = bridge.sy,
        endY = bridge.ey
    )

    if (arc.isInProgress && !arc.isDimmed) {
        drawPath(
            path = fullPath,
            color = categoryColor.copy(alpha = 0.26f),
            style = Stroke(
                width = if (isFocused) 4.4.dp.toPx() else 3.2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f), 0f)
            )
        )
        val progressEndY = bridge.sy + (bridge.ey - bridge.sy) * arc.progressFraction.coerceIn(0.06f, 1f)
        val elapsedPath = buildVerticalWavePath(bridge.sy, progressEndY, ::arcX)
        drawPath(
            path = elapsedPath,
            color = categoryColor.copy(alpha = if (isFocused) 0.34f else 0.18f),
            style = Stroke(width = if (isFocused) 14.dp.toPx() else 10.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = elapsedPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 5.dp.toPx() else 3.8.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = elapsedPath,
            color = Color.White.copy(alpha = 0.26f * baseAlpha),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round)
        )
        listOf(flowPhase, (flowPhase + 0.5f) % 1f).forEach { phase ->
            val beadY = bridge.sy + (progressEndY - bridge.sy) * phase
            val beadX = arcX(beadY)
            drawCircle(color = categoryColor.copy(alpha = 0.45f), radius = 4.4.dp.toPx(), center = Offset(beadX, beadY))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.dp.toPx(), center = Offset(beadX, beadY))
        }
    } else {
        drawPath(
            path = fullPath,
            color = categoryColor.copy(alpha = (if (isFocused) 0.34f else 0.16f) * baseAlpha),
            style = Stroke(width = if (isFocused) 13.dp.toPx() else 9.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 5.dp.toPx() else 3.7.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullPath,
            color = Color.White.copy(alpha = 0.24f * baseAlpha),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawVerticalSimultaneousCapsule(
    column: TimeColumnLayout,
    center: Offset,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors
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
            drawPath(path = vDiamondPath(c, 5.dp.toPx()), color = core.copy(alpha = alpha))
            drawPath(path = vDiamondPath(c, 1.6.dp.toPx()), color = Color.White.copy(alpha = alpha))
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
    waveColors: WaveLineExtraColors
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
            drawPath(
                path = Path().apply {
                    moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
                    lineTo(center.x + tri * 1.02f, center.y)
                    lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
                    close()
                },
                color = Color.White.copy(alpha = alpha)
            )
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
                    path = vDiamondPath(center, (10.dp + 13.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.50f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerHalf = if (isFocused) 12.2.dp.toPx() else 10.2.dp.toPx()
            val innerHalf = if (isFocused) 8.8.dp.toPx() else 7.4.dp.toPx()
            drawPath(path = vDiamondPath(center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(path = vDiamondPath(center, outerHalf), color = categoryColor.copy(alpha = 0.90f * alpha), style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(
                path = vDiamondPath(center, innerHalf),
                brush = Brush.linearGradient(
                    colors = listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerHalf),
                    end = Offset(center.x, center.y + innerHalf)
                )
            )
            drawPath(path = vDiamondPath(center, 2.2.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun vDiamondPath(center: Offset, halfDiagonal: Float): Path {
    return Path().apply {
        moveTo(center.x, center.y - halfDiagonal)
        lineTo(center.x + halfDiagonal, center.y)
        lineTo(center.x, center.y + halfDiagonal)
        lineTo(center.x - halfDiagonal, center.y)
        close()
    }
}

/**
 * Unified Simultaneous Moment Group Card in Vertical Mode:
 * Presents 2+ events occurring at the exact same timestamp cleanly inside ONE shared time bracket!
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
            .alpha(if (allDimmed) 0.28f else 1f)
            .drawBehind {
                val beakW = V_BEAK_WIDTH_DP.toPx()
                val path = buildLeftBeakSpeechPath(
                    bodyLeft = beakW,
                    width = size.width,
                    height = size.height,
                    cornerRadius = 13.dp.toPx(),
                    beakTipY = size.height * 0.5f,
                    beakHalfHeight = 8.dp.toPx()
                )
                drawPath(
                    path = path,
                    color = waveColors.waveBaseStart.copy(alpha = if (anyFocused) 0.20f else 0.06f),
                    style = Stroke(width = if (anyFocused) 5.dp.toPx() else 3.dp.toPx())
                )
                drawPath(path = path, color = waveColors.cardSurface.copy(alpha = 0.96f))
                drawPath(
                    path = path,
                    color = borderColor,
                    style = Stroke(width = if (anyFocused) 1.4.dp.toPx() else 0.9.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            .padding(start = V_BEAK_WIDTH_DP + 10.dp, end = 9.dp, top = 5.dp, bottom = 5.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Shared simultaneous timestamp header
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
                val countdown = UrgencyCalculator.formatCountdown(
                    targetMillis = node.timestampMillis,
                    nowMillis = nowMillis,
                    nodeType = node.nodeType,
                    isCompleted = task.isCompleted
                )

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
                    Box(
                        modifier = Modifier
                            .width(2.2.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(catColor)
                    )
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
        animationSpec = tween(200),
        label = "v_sleek_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(200),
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
            .scale(scale)
            .alpha(cardAlpha)
            .drawBehind {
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
                drawPath(
                    path = path,
                    color = categoryColor.copy(alpha = if (isFocused) 0.22f else 0.06f),
                    style = Stroke(width = if (isFocused) 5.5.dp.toPx() else 3.dp.toPx())
                )
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(waveColors.cardSurface.copy(alpha = 0.96f), tintMix),
                        start = Offset(bodyLeft, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
                drawPath(
                    path = path,
                    color = borderColor,
                    style = Stroke(width = if (isFocused) 1.4.dp.toPx() else 0.85.dp.toPx(), join = StrokeJoin.Round)
                )
                // Sleek left category accent bar inside card
                val barPad = 8.dp.toPx()
                drawRoundRect(
                    color = categoryColor.copy(alpha = 0.85f),
                    topLeft = Offset(bodyLeft + 3.5.dp.toPx(), barPad),
                    size = Size(2.2.dp.toPx(), (size.height - barPad * 2f).coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = V_BEAK_WIDTH_DP + 11.dp,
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
