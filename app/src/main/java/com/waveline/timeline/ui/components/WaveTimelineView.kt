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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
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
import com.waveline.timeline.domain.layout.NodeObstacle
import com.waveline.timeline.domain.layout.ResolvedHorizontalBridge
import com.waveline.timeline.domain.layout.ResolvedHorizontalPortal
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.VerticalTetherObstacle
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.WaveLineExtraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val H_MIN_ZOOM = 0.58f
private const val H_MAX_ZOOM = 1.85f

private class HorizontalZoomAnchorHolder {
    var pendingScrollPx: Float? = null
}

private data class CachedHorizontalBridgeDraw(
    val bridge: ResolvedHorizontalBridge,
    val fullPath: Path,
    val elapsedPath: Path?,
    val remainingPath: Path?,
    val progressEndX: Float,
    val progressEndY: Float,
    val isNowAlignedActive: Boolean
)

private data class CachedHorizontalPortalDraw(
    val portal: ResolvedHorizontalPortal,
    val launchFullPath: Path,
    val launchLitPath: Path?,
    val launchFuturePath: Path?,
    val launchNowPt: Offset?,
    val launchFullyPastNow: Boolean,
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

private data class CachedHorizontalTetherDraw(
    val node: WaveNodeLayout,
    val isPeak: Boolean,
    val nx: Float,
    val beakX: Float,
    val beakTipY: Float,
    val nodeEdgeY: Float,
    val validDir: Boolean,
    val tetherLen: Float,
    val path: Path
)

private data class PlacedHorizontalMicroPill(
    val key: String,
    val label: String,
    val accentColor: Color,
    val widthPx: Float,
    val heightPx: Float,
    val center: GeoPoint,
    val alpha: Float,
    val isDimmed: Boolean,
    val taskId: Long,
    val jumpTargetXDp: Float?, // null -> focus toggle or detail
    val openDetailOnClick: Boolean
)

private data class PlacedRulerDayMarker(
    val label: String,
    val isToday: Boolean,
    val leftPx: Float,
    val widthPx: Float,
    val heightPx: Float
)

private data class HorizontalStageCache(
    val columnXsPx: List<Float>,
    val columnYsPx: List<Float>,
    val baseWavePath: Path,
    val washPath: Path,
    val resolvedBridges: List<ResolvedHorizontalBridge>,
    val bridgeDraws: List<CachedHorizontalBridgeDraw>,
    val resolvedPortals: List<ResolvedHorizontalPortal>,
    val portalDraws: List<CachedHorizontalPortalDraw>,
    val upperCardLefts: List<Float>,
    val lowerCardLefts: List<Float>,
    val tetherDraws: List<CachedHorizontalTetherDraw>,
    val placedPills: List<PlacedHorizontalMicroPill>,
    val placedDayMarkers: List<PlacedRulerDayMarker>,
    val nowLeftPx: Float,
    val nowXPx: Float,
    val nowYPx: Float,
    val clusterCountLayouts: Map<Int, TextLayoutResult>
)

@Composable
fun WaveTimelineView(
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

    // Direct zoom state (instant 1:1 response during pinch; anchored smooth animation for +/- buttons)
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val zoomAnchorHolder = remember { HorizontalZoomAnchorHolder() }

    // Smooth animated morphing across all 5 curve styles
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

    // PERFORMANCE CRITICAL: Keep infinite animations as State<Float> — NEVER read .value in Composition!
    // Reading them ONLY inside Canvas draw blocks guarantees 0 recompositions/sec during idle & scrolling!
    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v51_kinetic")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )
    val flowPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "energy_flow"
    )
    val ambientBreathState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_breath"
    )

    val microPillTextStyle = remember {
        TextStyle(
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.1).sp
        )
    }
    val rulerPillTextStyle = remember {
        TextStyle(
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
    val nowRulerTextStyle = remember {
        rulerPillTextStyle.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
    val clusterCountBaseStyle = remember(waveColors.waveBaseStart) {
        microPillTextStyle.copy(
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            color = waveColors.waveBaseStart
        )
    }

    val startOffsetDp = layout.startOffsetDp
    val startOffsetPx = with(density) { startOffsetDp.dp.toPx() }
    val latestStartOffsetPx by rememberUpdatedState(startOffsetPx)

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
            // Two-finger anchored pinch-to-zoom on Initial pass (only consumes when >= 2 fingers pressed,
            // so 1-finger scroll & fling stay 100% native while 2-finger pinch NEVER fights horizontalScroll!)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var isPinching = false
                    var anchorWorldPx = 0f
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val focalX = if (centroid != Offset.Unspecified) centroid.x else size.width * 0.5f
                            val zoomChange = event.calculateZoom()
                            if (!isPinching) {
                                isPinching = true
                                zoomAnimJob?.cancel()
                                anchorWorldPx = StarBridgeGeometry.captureHorizontalAnchorWorldPx(
                                    scrollPx = scrollState.value.toFloat(),
                                    anchorViewportPx = focalX,
                                    startOffsetPx = latestStartOffsetPx,
                                    zoom = zoomScale
                                )
                            }
                            if (abs(zoomChange - 1f) > 0.001f) {
                                val newZoom = (zoomScale * zoomChange).coerceIn(H_MIN_ZOOM, H_MAX_ZOOM)
                                if (abs(newZoom - zoomScale) > 0.0004f) {
                                    zoomAnchorHolder.pendingScrollPx = StarBridgeGeometry.computeAnchoredHorizontalScrollPx(
                                        anchorWorldPx = anchorWorldPx,
                                        anchorViewportPx = focalX,
                                        startOffsetPx = latestStartOffsetPx,
                                        newZoom = newZoom
                                    )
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
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightDp = maxHeight
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }

        val halfWavePx = with(density) { (layout.halfWaveLengthDp * zoomScale).dp.toPx() }
        val densityPx = density.density
        val curveStepPx = max(6f, 2.5f * densityPx)

        fun mapNodeX(xDp: Float): Float =
            startOffsetPx + (xDp - startOffsetDp) * zoomScale * densityPx

        // Distinct chronological time columns
        val timeColumns = remember(layout.timeColumns, layout.nodes) {
            if (layout.timeColumns.isNotEmpty()) layout.timeColumns
            else layout.nodes.groupBy { it.columnIndex }.toSortedMap().values.mapIndexed { idx, group ->
                TimeColumnLayout(idx, group.first().timestampMillis, group.first().xDp, group)
            }
        }
        val columnByIndex = remember(timeColumns) { timeColumns.associateBy { it.columnIndex } }
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }
        val regularSpanArcs = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val longSpanArcs = remember(layout.spanArcs) { layout.spanArcs.filter { it.isLongSpan } }
        val upperFrontNodes = remember(layout.nodes) {
            layout.nodes.filter { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }
                .sortedBy { it.columnIndex }
        }
        val lowerFrontNodes = remember(layout.nodes) {
            layout.nodes.filter { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
                .sortedBy { it.columnIndex }
        }

        // Minute-bucketed NOW ruler text & measurement (only recomputes once per minute!)
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val nowPillText = remember(nowMinuteBucket) {
            val t = Instant.ofEpochMilli(nowMinuteBucket * 60_000L)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
            "此刻 $t"
        }
        val nowPillSpec = remember(nowPillText, density, textMeasurer) {
            val m = textMeasurer.measure(nowPillText, nowRulerTextStyle)
            (m.size.width + with(density) { 26.dp.toPx() }) to (m.size.height + with(density) { 6.dp.toPx() })
        }
        val nowPillW = nowPillSpec.first
        val nowPillH = nowPillSpec.second

        val isCompactLandscape = viewportHeightDp < 360.dp
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val measuredRulerMinDp = with(density) { (nowPillH + 6.dp.toPx()).toDp() }
        val topRulerHeightDp = maxOf(if (isCompactLandscape) 24.dp else 28.dp, measuredRulerMinDp)
        val bottomMarginDp = if (isCompactLandscape) 6.dp else 8.dp
        val beakHeightDp = if (isCompactLandscape) 5.dp else 6.5.dp
        val dockNeckDp = if (isCompactLandscape) 8.dp else 11.dp

        val usableForCardsAndWave = (viewportHeightDp - topRulerHeightDp - bottomMarginDp - dockNeckDp * 2 - beakHeightDp * 2)
            .coerceAtLeast(140.dp)
        val cardBodyHeightDp = when {
            isCompactLandscape -> (usableForCardsAndWave * 0.28f).coerceIn(
                (50f * fontScaleFactor).dp,
                (62f * fontScaleFactor).dp
            )
            viewportHeightDp >= 480.dp -> (64f * fontScaleFactor).dp
            else -> (usableForCardsAndWave * 0.29f).coerceIn(
                (56f * fontScaleFactor).dp,
                (66f * fontScaleFactor).dp
            )
        }
        val cardWidthDp = ((if (isCompactLandscape) 130f else 140f) * zoomScale.coerceIn(0.88f, 1.12f)).dp

        val topRulerHeightPx = with(density) { topRulerHeightDp.toPx() }
        val bottomMarginPx = with(density) { bottomMarginDp.toPx() }
        val beakHeightPx = with(density) { beakHeightDp.toPx() }
        val dockNeckPx = with(density) { dockNeckDp.toPx() }
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val cardBodyHeightPx = with(density) { cardBodyHeightDp.toPx() }
        val totalCardBoxHeightPx = cardBodyHeightPx + beakHeightPx

        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + with(density) { 28.dp.toPx() })
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(with(density) { 14.dp.toPx() })

        val maxDeckHalfPx = with(density) { (if (isCompactLandscape) 56.dp else 94.dp).toPx() }
        val deckHalfSpanPx = availableHalfCorridor.coerceAtMost(maxDeckHalfPx)

        val extraSlackPx = ((availableHalfCorridor - deckHalfSpanPx) * 2f).coerceAtLeast(0f)
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f - extraSlackPx * 0.14f

        val amplitudePx = (deckHalfSpanPx * (if (isCompactLandscape) 0.42f else 0.36f) * zoomScale.coerceIn(0.88f, 1.0f))
            .coerceIn(
                with(density) { (if (isCompactLandscape) 10.dp else 13.dp).toPx() },
                with(density) { (if (isCompactLandscape) 22.dp else 30.dp).toPx() }
            )

        val upperDeckBeakY = (centerYPx - deckHalfSpanPx - dockNeckPx)
            .coerceAtLeast(topRulerHeightPx + totalCardBoxHeightPx)
        val lowerDeckBeakY = (centerYPx + deckHalfSpanPx + dockNeckPx)
            .coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)

        val twinPoleOffset2Px = with(density) { 8.dp.toPx() }
        val twinPoleOffset3PlusPx = with(density) { 11.5.dp.toPx() }
        val singleNodeRadiusPx = with(density) { 9.5.dp.toPx() }
        val capsuleHalfWPx = with(density) { 9.5.dp.toPx() }
        val capsuleHalfH2Px = with(density) { 15.5.dp.toPx() }
        val capsuleHalfH3PlusPx = with(density) { 19.5.dp.toPx() }

        fun twinPoleOffsetFor(groupSize: Int): Float =
            if (groupSize >= 3) twinPoleOffset3PlusPx else twinPoleOffset2Px

        fun capsuleHalfHFor(groupSize: Int): Float =
            if (groupSize >= 3) capsuleHalfH3PlusPx else capsuleHalfH2Px

        fun evalCardBeakTipY(nodeY: Float, isPeak: Boolean): Float {
            val waveAnchoredTip = if (isPeak) {
                minOf(nodeY - dockNeckPx, upperDeckBeakY)
            } else {
                maxOf(nodeY + dockNeckPx, lowerDeckBeakY)
            }
            if (horizonArchFactor <= 0.001f) return waveAnchoredTip
            val deckAnchoredTip = if (isPeak) upperDeckBeakY else lowerDeckBeakY
            return waveAnchoredTip + (deckAnchoredTip - waveAnchoredTip) * horizonArchFactor
        }

        val maxMappedX = remember(timeColumns, layout.nowXDp, zoomScale, startOffsetPx, densityPx) {
            val lastColX = timeColumns.maxOfOrNull { mapNodeX(it.xDp) } ?: startOffsetPx
            maxOf(lastColX, mapNodeX(layout.nowXDp))
        }
        val totalWidthPx = maxOf(
            viewportWidthPx + with(density) { 80.dp.toPx() },
            maxMappedX + with(density) { 184.dp.toPx() }
        )
        val totalWidthDp = with(density) { totalWidthPx.toDp() }
        val regularLaneStepPx = with(density) { 7.5.dp.toPx() }

        // =========================================================================================
        // MEMOIZED FULL GEOMETRY + PATH + ZERO-OCCLUSION PILL CACHE
        // Recomputes ONLY when layout / zoom / curve morph / focus / viewport changes —
        // ZERO recalculations during 120fps animations or horizontal scrolling!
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
            nowPillW,
            nowPillH,
            clusterCountBaseStyle
        ) {
            val columnXsPx = timeColumns.map { mapNodeX(it.xDp) }

            fun evalWaveY(x: Float): Float {
                val u = WaveLayoutEngine.wavePhaseU(
                    pos = x,
                    nodePositions = columnXsPx,
                    startOffset = startOffsetPx,
                    halfWaveLength = halfWavePx
                )
                return WaveLayoutEngine.morphedWaveYForPhase(
                    u = u,
                    centerY = centerYPx,
                    amplitude = amplitudePx,
                    fromStyle = previousStyle,
                    toStyle = curveStyle,
                    progress = morphProgress
                )
            }

            val columnYsPx = columnXsPx.map { evalWaveY(it) }
            val nowXPx = mapNodeX(layout.nowXDp)
            val nowYPx = evalWaveY(nowXPx)

            val nodeObstacles = timeColumns.mapIndexed { idx, col ->
                val nx = columnXsPx[idx]
                val ny = columnYsPx[idx]
                if (col.nodes.size >= 2) {
                    NodeObstacle(nx, ny, capsuleHalfWPx, capsuleHalfHFor(col.nodes.size))
                } else {
                    NodeObstacle(nx, ny, singleNodeRadiusPx, singleNodeRadiusPx)
                }
            }

            val regularStartPts = HashMap<Long, GeoPoint>(regularSpanArcs.size)
            val regularEndPts = HashMap<Long, GeoPoint>(regularSpanArcs.size)
            for (arc in regularSpanArcs) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sx = mapNodeX(arc.startXDp)
                val ex = mapNodeX(arc.endXDp)
                val baseSy = evalWaveY(sx)
                val baseEy = evalWaveY(ex)
                val sideSign = if (arc.bridgeSide == BridgeSide.UPPER) -1f else 1f
                val snSize = sn?.simultaneousGroupSize ?: 1
                val dnSize = dn?.simultaneousGroupSize ?: 1
                val sy = if (snSize >= 2) baseSy + sideSign * twinPoleOffsetFor(snSize) else baseSy
                val ey = if (dnSize >= 2) baseEy + sideSign * twinPoleOffsetFor(dnSize) else baseEy
                regularStartPts[arc.taskId] = GeoPoint(sx, sy)
                regularEndPts[arc.taskId] = GeoPoint(ex, ey)
            }

            val spineMaxExcursionPx = amplitudePx * (0.16f * horizonArchFactor + 1f * (1f - horizonArchFactor))
            val skyDeckBufferPx = (if (isCompactLandscape) 12f else 18f) * densityPx
            val availableBridgeSkyPx = (min(centerYPx - upperDeckBeakY, lowerDeckBeakY - centerYPx) - spineMaxExcursionPx - skyDeckBufferPx)
                .coerceAtLeast(24f * densityPx)
            val minBridgeArchPx = ((if (isCompactLandscape) 18f else 26f) * densityPx)
                .coerceAtMost(availableBridgeSkyPx * 0.65f)
            val minTierGapPx = (if (isCompactLandscape) 11f else 15f) * densityPx

            val resolvedRegularBridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
                regularArcs = regularSpanArcs,
                startPoints = regularStartPts,
                endPoints = regularEndPts,
                centerYPx = centerYPx,
                spineMaxExcursionPx = spineMaxExcursionPx,
                minArchHeightPx = minBridgeArchPx,
                maxArchHeightPx = availableBridgeSkyPx,
                minTierGapPx = minTierGapPx,
                baseShoulderPx = 42f * densityPx,
                minShoulderPx = 14f * densityPx,
                intermediateNodes = nodeObstacles,
                densityScale = densityPx
            )

            val longStartPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            val longEndPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            for (arc in longSpanArcs) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sx = mapNodeX(arc.startXDp)
                val ex = mapNodeX(arc.endXDp)
                val baseSy = evalWaveY(sx)
                val baseEy = evalWaveY(ex)
                val snSize = sn?.simultaneousGroupSize ?: 1
                val dnSize = dn?.simultaneousGroupSize ?: 1
                val sy = if (snSize >= 2) {
                    baseSy + (if (sn?.wavePosition == WavePosition.PEAK) -1f else 1f) * twinPoleOffsetFor(snSize)
                } else baseSy
                val ey = if (dnSize >= 2) {
                    baseEy + (if (dn?.wavePosition == WavePosition.PEAK) -1f else 1f) * twinPoleOffsetFor(dnSize)
                } else baseEy
                longStartPts[arc.taskId] = GeoPoint(sx, sy)
                longEndPts[arc.taskId] = GeoPoint(ex, ey)
            }

            val resolvedLongPortals = StarBridgeGeometry.resolveHorizontalLongPortals(
                longArcs = longSpanArcs,
                startPoints = longStartPts,
                endPoints = longEndPts,
                sortedColumnXs = columnXsPx,
                regularBridges = resolvedRegularBridges,
                horizonArchFactor = horizonArchFactor,
                regularLaneStepPx = regularLaneStepPx,
                upperSafeTopY = upperDeckBeakY + 12f * densityPx,
                lowerSafeBottomY = lowerDeckBeakY - 12f * densityPx,
                waveClearPx = (if (isCompactLandscape) 10f else 13f) * densityPx,
                bridgeAvoidPx = 9f * densityPx,
                baseTailLenPx = (52f * zoomScale.coerceIn(0.88f, 1.06f)) * densityPx,
                minTailLenPx = 32f * densityPx,
                fadeTipPx = 11f * densityPx,
                nodeObstacles = nodeObstacles,
                evalWaveY = ::evalWaveY,
                densityScale = densityPx
            )

            // Non-overlapping Upper & Lower deck card X positions
            val minCardGapPx = 8f * densityPx
            val maxCardLeftPx = (totalWidthPx - cardWidthPx - 10f).coerceAtLeast(10f)
            val upperCardLefts = StarBridgeGeometry.resolveNonOverlappingCardLefts(
                desiredCentersX = upperFrontNodes.map { mapNodeX(it.xDp) },
                cardWidthPx = cardWidthPx,
                minGapPx = minCardGapPx,
                minLeftPx = 10f,
                maxLeftPx = maxCardLeftPx
            )
            val lowerCardLefts = StarBridgeGeometry.resolveNonOverlappingCardLefts(
                desiredCentersX = lowerFrontNodes.map { mapNodeX(it.xDp) },
                cardWidthPx = cardWidthPx,
                minGapPx = minCardGapPx,
                minLeftPx = 10f,
                maxLeftPx = maxCardLeftPx
            )

            fun evalCardBeakX(nx: Float, cardLeftPx: Float): Float {
                val frac = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
                return cardLeftPx + cardWidthPx * frac
            }

            // Pre-build dock tether paths & obstacle specs
            val tetherObstacles = ArrayList<VerticalTetherObstacle>(upperFrontNodes.size + lowerFrontNodes.size)
            val tetherDraws = ArrayList<CachedHorizontalTetherDraw>(upperFrontNodes.size + lowerFrontNodes.size)
            fun addTether(node: WaveNodeLayout, cardLeftPx: Float, isPeak: Boolean) {
                val nx = mapNodeX(node.xDp)
                val ny = evalWaveY(nx)
                val beakX = evalCardBeakX(nx, cardLeftPx)
                val poleY = if (node.simultaneousGroupSize >= 2) {
                    ny + (if (isPeak) -1f else 1f) * twinPoleOffsetFor(node.simultaneousGroupSize)
                } else ny
                val beakTipY = evalCardBeakTipY(ny, isPeak)
                tetherObstacles.add(VerticalTetherObstacle(beakX = beakX, beakY = beakTipY, nodeX = nx, nodeY = poleY))

                val poleEdgeOffset = if (node.simultaneousGroupSize >= 2) {
                    twinPoleOffsetFor(node.simultaneousGroupSize) + 6f * densityPx
                } else {
                    9f * densityPx
                }
                val nodeEdgeY = if (isPeak) ny - poleEdgeOffset else ny + poleEdgeOffset
                val validDir = (isPeak && beakTipY < nodeEdgeY) || (!isPeak && beakTipY > nodeEdgeY)
                val tetherLen = abs(nodeEdgeY - beakTipY)
                val path = Path().apply {
                    if (validDir) {
                        moveTo(beakX, beakTipY)
                        if (abs(beakX - nx) < 1.5f) {
                            lineTo(nx, nodeEdgeY)
                        } else {
                            val midY = (beakTipY + nodeEdgeY) * 0.5f
                            cubicTo(beakX, midY, nx, midY, nx, nodeEdgeY)
                        }
                    }
                }
                tetherDraws.add(
                    CachedHorizontalTetherDraw(node, isPeak, nx, beakX, beakTipY, nodeEdgeY, validDir, tetherLen, path)
                )
            }
            upperFrontNodes.forEachIndexed { idx, node -> addTether(node, upperCardLefts[idx], true) }
            lowerFrontNodes.forEachIndexed { idx, node -> addTether(node, lowerCardLefts[idx], false) }

            // Pre-build base wave spine & aurora wash paths
            val baseWavePath = buildHorizontalCurvePath(0f, totalWidthPx, curveStepPx, ::evalWaveY)
            val washPath = Path().apply {
                addPath(baseWavePath)
                lineTo(totalWidthPx, centerYPx + amplitudePx + 16f * densityPx)
                lineTo(0f, centerYPx + amplitudePx + 16f * densityPx)
                close()
            }

            // Pre-build silky Rainbow Bridge paths WITH EXACT NOW-ALIGNED PROGRESS!
            val bridgeDraws = resolvedRegularBridges.map { bridge ->
                fun arcY(x: Float) = StarBridgeGeometry.evalHorizontalBridgeY(
                    bridge = bridge,
                    x = x,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularLaneStepPx,
                    baseWaveY = ::evalWaveY
                )
                val fullPath = buildHorizontalCurvePath(bridge.sx, bridge.ex, curveStepPx, ::arcY)
                val arc = bridge.arc
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedX = StarBridgeGeometry.computeAlignedProgressPos(bridge.sx, bridge.ex, nowXPx)
                val alignedY = arcY(alignedX)
                val elapsedPath = if (isActiveNow && alignedX > bridge.sx + 1f) {
                    buildHorizontalCurvePath(bridge.sx, alignedX, curveStepPx, ::arcY)
                } else null
                val remainingPath = if (isActiveNow && alignedX < bridge.ex - 1f) {
                    buildHorizontalCurvePath(alignedX, bridge.ex, curveStepPx, ::arcY)
                } else null

                CachedHorizontalBridgeDraw(
                    bridge = bridge,
                    fullPath = fullPath,
                    elapsedPath = elapsedPath,
                    remainingPath = remainingPath,
                    progressEndX = alignedX,
                    progressEndY = alignedY,
                    isNowAlignedActive = isActiveNow
                )
            }

            // Pre-build Long-Span Portal paths WITH EXACT NOW-ALIGNED PROGRESS!
            val portalDraws = resolvedLongPortals.map { portal ->
                val arc = portal.arc
                val startEndX = portal.sx + portal.startTailLen
                fun launchY(x: Float) = StarBridgeGeometry.evalQuarterArchPortalY(
                    x, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true
                )
                val launchFull = buildHorizontalCurvePath(portal.sx, startEndX, curveStepPx, ::launchY)
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val launchFullyPast = isActiveNow && nowXPx >= startEndX - 1f
                val launchInsideNow = isActiveNow && nowXPx > portal.sx + 1f && nowXPx < startEndX - 1f
                val launchLit = if (launchInsideNow) {
                    buildHorizontalCurvePath(portal.sx, nowXPx, curveStepPx, ::launchY)
                } else null
                val launchFuture = if (launchInsideNow) {
                    buildHorizontalCurvePath(nowXPx, startEndX, curveStepPx, ::launchY)
                } else null
                val launchNowPt = if (launchInsideNow) Offset(nowXPx, launchY(nowXPx)) else null

                val endStartX = portal.ex - portal.endTailLen
                fun landY(x: Float) = StarBridgeGeometry.evalQuarterArchPortalY(
                    x, portal.ex, portal.ey, portal.endLaneY, portal.endTailLen, isStart = false
                )
                val landFull = buildHorizontalCurvePath(endStartX, portal.ex, curveStepPx, ::landY)
                val landFullyBefore = isActiveNow && nowXPx <= endStartX + 1f
                val landInsideNow = isActiveNow && nowXPx > endStartX + 1f && nowXPx < portal.ex - 1f
                val landLit = if (landInsideNow) {
                    buildHorizontalCurvePath(endStartX, nowXPx, curveStepPx, ::landY)
                } else null
                val landFuture = if (landInsideNow) {
                    buildHorizontalCurvePath(nowXPx, portal.ex, curveStepPx, ::landY)
                } else null
                val landNowPt = if (landInsideNow) Offset(nowXPx, landY(nowXPx)) else null

                val isFocused = focusedTaskId == arc.taskId
                var focusedFull: Path? = null
                var focusedLit: Path? = null
                var focusedFuture: Path? = null
                var focusedNowPt: Offset? = null
                if (isFocused) {
                    fun fY(x: Float) = StarBridgeGeometry.evalFocusedLongLinkY(
                        x, portal.sx, portal.sy, portal.ex, portal.ey, portal.focusedLaneY
                    )
                    val fStep = max(curveStepPx, 10f)
                    focusedFull = buildHorizontalCurvePath(portal.sx, portal.ex, fStep, ::fY)
                    if (isActiveNow) {
                        val alignedFX = StarBridgeGeometry.computeAlignedProgressPos(portal.sx, portal.ex, nowXPx)
                        if (alignedFX > portal.sx + 1f) {
                            focusedLit = buildHorizontalCurvePath(portal.sx, alignedFX, fStep, ::fY)
                        }
                        if (alignedFX < portal.ex - 1f) {
                            focusedFuture = buildHorizontalCurvePath(alignedFX, portal.ex, fStep, ::fY)
                        }
                        focusedNowPt = Offset(alignedFX, fY(alignedFX))
                    }
                }

                CachedHorizontalPortalDraw(
                    portal = portal,
                    launchFullPath = launchFull,
                    launchLitPath = launchLit,
                    launchFuturePath = launchFuture,
                    launchNowPt = launchNowPt,
                    launchFullyPastNow = launchFullyPast,
                    landFullPath = landFull,
                    landLitPath = landLit,
                    landFuturePath = landFuture,
                    landNowPt = landNowPt,
                    landFullyBeforeNow = landFullyBefore,
                    focusedFullPath = focusedFull,
                    focusedLitPath = focusedLit,
                    focusedFuturePath = focusedFuture,
                    focusedNowPt = focusedNowPt
                )
            }

            // Pre-solve Zero-Occlusion Micro-Pills (runs ONLY when geometry/zoom/focus changes!)
            val pillPadHPx = 6f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val pillLodAlpha = ((zoomScale - 0.80f) / 0.14f).coerceIn(0f, 1f)
            val pillSizeCache = HashMap<String, Pair<Float, Float>>()

            fun measurePillPx(label: String): Pair<Float, Float> =
                pillSizeCache.getOrPut(label) {
                    val m = textMeasurer.measure(label, microPillTextStyle)
                    (m.size.width + pillPadHPx * 2f + pillBorderExtraPx) to
                        (m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
                }

            val placedPills = mutableListOf<PlacedHorizontalMicroPill>()
            if (pillLodAlpha >= 0.05f || focusedTaskId != null) {
                val pillPlacer = StarBridgeGeometry.HorizontalPillPlacer(
                    corridorMinY = upperDeckBeakY + 5f * densityPx,
                    corridorMaxY = lowerDeckBeakY - 5f * densityPx,
                    canvasMinX = 8f * densityPx,
                    canvasMaxX = totalWidthPx - 8f * densityPx,
                    regularBridges = resolvedRegularBridges,
                    longPortals = resolvedLongPortals,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularLaneStepPx,
                    nodeObstacles = nodeObstacles,
                    tethers = tetherObstacles,
                    nowXPx = nowXPx,
                    nowYPx = nowYPx,
                    nowDotRadiusPx = 14f * densityPx,
                    bridgePadPx = 6.5f * densityPx,
                    spinePadPx = 7f * densityPx,
                    nodePadPx = 7f * densityPx,
                    tetherPadXPx = 7f * densityPx,
                    tetherPadYPx = 4f * densityPx,
                    pillGapPx = 5f * densityPx,
                    evalWaveY = ::evalWaveY,
                    focusedLongPortalTaskId = focusedTaskId,
                    densityScale = densityPx
                )
                val upperBayY = upperDeckBeakY + 15f * densityPx
                val lowerBayY = lowerDeckBeakY - 15f * densityPx

                // Regular bridge duration pills
                resolvedRegularBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    if (bridge.ex - bridge.sx < 72f * densityPx) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)
                    val (pillW, pillH) = measurePillPx(durationText)
                    val halfH = pillH * 0.5f
                    val midX = (bridge.sx + bridge.ex) * 0.5f
                    val midY = StarBridgeGeometry.evalHorizontalBridgeY(
                        bridge, midX, horizonArchFactor, regularLaneStepPx, ::evalWaveY
                    )
                    val preferOuterDir = if (bridge.side == BridgeSide.UPPER) -1f else 1f
                    val spineGuardPx = halfH + 7f * densityPx

                    val candidates = buildList {
                        for (t in listOf(0.50f, 0.44f, 0.56f, 0.36f, 0.64f, 0.28f, 0.72f)) {
                            val cx = bridge.sx + (bridge.ex - bridge.sx) * t
                            val spineAtCx = evalWaveY(cx)
                            var minY = Float.POSITIVE_INFINITY
                            var maxY = Float.NEGATIVE_INFINITY
                            for (k in 0..4) {
                                val sampleX = (cx - pillW * 0.5f + pillW * (k / 4f)).coerceIn(bridge.sx, bridge.ex)
                                val ay = StarBridgeGeometry.evalHorizontalBridgeY(
                                    bridge, sampleX, horizonArchFactor, regularLaneStepPx, ::evalWaveY
                                )
                                if (ay < minY) minY = ay
                                if (ay > maxY) maxY = ay
                            }
                            for (gapDp in listOf(7.5f, 12f, 17f, 22f)) {
                                val gap = halfH + gapDp * densityPx
                                if (preferOuterDir < 0f) {
                                    add(GeoPoint(cx, minY - gap))
                                    val innerY = maxY + gap
                                    if (innerY < spineAtCx - spineGuardPx) add(GeoPoint(cx, innerY))
                                } else {
                                    add(GeoPoint(cx, maxY + gap))
                                    val innerY = minY - gap
                                    if (innerY > spineAtCx + spineGuardPx) add(GeoPoint(cx, innerY))
                                }
                            }
                            add(GeoPoint(cx, if (preferOuterDir < 0f) upperBayY else lowerBayY))
                        }
                    }

                    val chosen = pillPlacer.tryPlace(
                        candidates = candidates,
                        widthPx = pillW,
                        heightPx = pillH,
                        anchor = GeoPoint(midX, midY + preferOuterDir * (halfH + 8f * densityPx)),
                        allowNowLineFallback = true
                    ) ?: return@forEach

                    placedPills.add(
                        PlacedHorizontalMicroPill(
                            key = "dur_${arc.taskId}",
                            label = durationText,
                            accentColor = catColor,
                            widthPx = pillW,
                            heightPx = pillH,
                            center = chosen,
                            alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                            isDimmed = arc.isDimmed,
                            taskId = arc.taskId,
                            jumpTargetXDp = null,
                            openDetailOnClick = false
                        )
                    )
                }

                // Long-span portal jump pills
                resolvedLongPortals.forEach { portal ->
                    val arc = portal.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val catColor = Color(arc.categoryColorHex)
                    val startNode = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                    val endNode = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]

                    val startLabel = "跨${UrgencyCalculator.formatShortPortalDuration(startMillis, deadlineMillis)} →"
                    val (startW, startH) = measurePillPx(startLabel)
                    val startHalfW = startW * 0.5f
                    val startTetherClearX = startHalfW + 9f * densityPx
                    val sideGap = startH * 0.5f + 9f * densityPx
                    val startTipX = portal.sx + portal.startTailLen + portal.fadeTipPx
                    val startIsUpper = portal.startLaneY < evalWaveY(portal.sx)
                    val startSimultaneous = (startNode?.simultaneousGroupSize ?: 1) >= 2
                    val startSameSideYs = if (startIsUpper) {
                        listOf(
                            portal.startLaneY - sideGap,
                            portal.startLaneY + sideGap,
                            upperBayY,
                            portal.sy - 24f * densityPx,
                            centerYPx - 22f * densityPx
                        )
                    } else {
                        listOf(
                            portal.startLaneY + sideGap,
                            portal.startLaneY - sideGap,
                            lowerBayY,
                            portal.sy + 24f * densityPx,
                            centerYPx + 22f * densityPx
                        )
                    }
                    val startYs = if (startSimultaneous) startSameSideYs else startSameSideYs + listOf(if (startIsUpper) lowerBayY else upperBayY)
                    val startCandidates = buildList {
                        for (extraDp in listOf(0f, 8f, 18f, 30f)) {
                            val cx = portal.sx + startTetherClearX + extraDp * densityPx
                            for (cy in startYs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(startTipX + 7f * densityPx + startHalfW, portal.startLaneY))
                        for (extraDp in listOf(0f, 10f)) {
                            val cx = portal.sx - startTetherClearX - extraDp * densityPx
                            for (cy in startYs) add(GeoPoint(cx, cy))
                        }
                    }
                    pillPlacer.tryPlace(
                        candidates = startCandidates,
                        widthPx = startW,
                        heightPx = startH,
                        anchor = GeoPoint(portal.sx + 24f * densityPx, portal.startLaneY),
                        allowNowLineFallback = true
                    )?.let { startPos ->
                        placedPills.add(
                            PlacedHorizontalMicroPill(
                                key = "pstart_${arc.taskId}",
                                label = startLabel,
                                accentColor = catColor,
                                widthPx = startW,
                                heightPx = startH,
                                center = startPos,
                                alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                isDimmed = arc.isDimmed,
                                taskId = arc.taskId,
                                jumpTargetXDp = arc.endXDp,
                                openDetailOnClick = false
                            )
                        )
                    }

                    val endLabel = "← 起点"
                    val (endW, endH) = measurePillPx(endLabel)
                    val endHalfW = endW * 0.5f
                    val endTetherClearX = endHalfW + 9f * densityPx
                    val endSideGap = endH * 0.5f + 9f * densityPx
                    val endTipX = portal.ex - portal.endTailLen - portal.fadeTipPx
                    val endIsUpper = portal.endLaneY < evalWaveY(portal.ex)
                    val endSimultaneous = (endNode?.simultaneousGroupSize ?: 1) >= 2
                    val endSameSideYs = if (endIsUpper) {
                        listOf(
                            portal.endLaneY - endSideGap,
                            portal.endLaneY + endSideGap,
                            upperBayY,
                            portal.ey - 24f * densityPx,
                            centerYPx - 22f * densityPx
                        )
                    } else {
                        listOf(
                            portal.endLaneY + endSideGap,
                            portal.endLaneY - endSideGap,
                            lowerBayY,
                            portal.ey + 24f * densityPx,
                            centerYPx + 22f * densityPx
                        )
                    }
                    val endYs = if (endSimultaneous) endSameSideYs else endSameSideYs + listOf(if (endIsUpper) lowerBayY else upperBayY)
                    val endCandidates = buildList {
                        for (extraDp in listOf(0f, 8f, 18f, 30f)) {
                            val cx = portal.ex - endTetherClearX - extraDp * densityPx
                            for (cy in endYs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(endTipX - 7f * densityPx - endHalfW, portal.endLaneY))
                        for (extraDp in listOf(0f, 10f)) {
                            val cx = portal.ex + endTetherClearX + extraDp * densityPx
                            for (cy in endYs) add(GeoPoint(cx, cy))
                        }
                    }
                    pillPlacer.tryPlace(
                        candidates = endCandidates,
                        widthPx = endW,
                        heightPx = endH,
                        anchor = GeoPoint(portal.ex - 22f * densityPx, portal.endLaneY),
                        allowNowLineFallback = true
                    )?.let { endPos ->
                        placedPills.add(
                            PlacedHorizontalMicroPill(
                                key = "pend_${arc.taskId}",
                                label = endLabel,
                                accentColor = catColor,
                                widthPx = endW,
                                heightPx = endH,
                                center = endPos,
                                alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                                isDimmed = arc.isDimmed,
                                taskId = arc.taskId,
                                jumpTargetXDp = arc.startXDp,
                                openDetailOnClick = false
                            )
                        )
                    }

                    if (isTaskFocused) {
                        val stepPx = 380f * densityPx
                        val minEdgePx = 170f * densityPx
                        val checkText = "${arc.taskWithDetails.task.title.take(7)} · ${(arc.progressFraction * 100).toInt()}%"
                        val (chkW, chkH) = measurePillPx(checkText)
                        var cursorX = portal.sx + max(stepPx, minEdgePx)
                        var chkIdx = 0
                        while (cursorX < portal.ex - minEdgePx) {
                            val linkY = StarBridgeGeometry.evalFocusedLongLinkY(
                                cursorX, portal.sx, portal.sy, portal.ex, portal.ey, portal.focusedLaneY
                            )
                            val pos = pillPlacer.tryPlace(
                                candidates = listOf(
                                    GeoPoint(cursorX, linkY + chkH * 0.5f + 8f * densityPx),
                                    GeoPoint(cursorX, linkY + chkH * 0.5f + 16f * densityPx),
                                    GeoPoint(cursorX, lowerBayY)
                                ),
                                widthPx = chkW,
                                heightPx = chkH,
                                anchor = GeoPoint(cursorX, linkY + chkH * 0.5f + 8f * densityPx),
                                allowNowLineFallback = true
                            )
                            if (pos != null) {
                                placedPills.add(
                                    PlacedHorizontalMicroPill(
                                        key = "pchk_${arc.taskId}_${chkIdx++}",
                                        label = checkText,
                                        accentColor = catColor,
                                        widthPx = chkW,
                                        heightPx = chkH,
                                        center = pos,
                                        alpha = 1f,
                                        isDimmed = false,
                                        taskId = arc.taskId,
                                        jumpTargetXDp = null,
                                        openDetailOnClick = true
                                    )
                                )
                            }
                            cursorX += stepPx
                        }
                    }
                }
            }

            // Pre-solve Top Ruler non-overlapping Date Markers
            val placedRulerSpans = mutableListOf<Pair<Float, Float>>()
            val rulerGapPx = 8f * densityPx
            val nowLeftPx = (nowXPx - nowPillW * 0.5f).coerceIn(8f, (totalWidthPx - nowPillW - 8f).coerceAtLeast(8f))
            placedRulerSpans.add(nowLeftPx to (nowLeftPx + nowPillW))
            val placedDayMarkers = mutableListOf<PlacedRulerDayMarker>()
            layout.dayMarkers.forEach { marker ->
                val markerXPx = mapNodeX(marker.xDp)
                val m = textMeasurer.measure(marker.label, rulerPillTextStyle)
                val mw = m.size.width + 16f * densityPx
                val mh = m.size.height + 5f * densityPx
                val mLeft = (markerXPx - mw * 0.5f).coerceIn(8f, (totalWidthPx - mw - 8f).coerceAtLeast(8f))
                val mRight = mLeft + mw
                val collides = placedRulerSpans.any { (l, r) -> mLeft - rulerGapPx < r && mRight + rulerGapPx > l }
                if (!collides) {
                    placedRulerSpans.add(mLeft to mRight)
                    placedDayMarkers.add(PlacedRulerDayMarker(marker.label, marker.isToday, mLeft, mw, mh))
                }
            }

            // Pre-measure simultaneous cluster count labels (ZERO textMeasurer calls inside Canvas draw!)
            val clusterCountLayouts = HashMap<Int, TextLayoutResult>()
            timeColumns.forEach { col ->
                if (col.nodes.size >= 3 && !clusterCountLayouts.containsKey(col.nodes.size)) {
                    clusterCountLayouts[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", clusterCountBaseStyle)
                }
            }

            HorizontalStageCache(
                columnXsPx = columnXsPx,
                columnYsPx = columnYsPx,
                baseWavePath = baseWavePath,
                washPath = washPath,
                resolvedBridges = resolvedRegularBridges,
                bridgeDraws = bridgeDraws,
                resolvedPortals = resolvedLongPortals,
                portalDraws = portalDraws,
                upperCardLefts = upperCardLefts,
                lowerCardLefts = lowerCardLefts,
                tetherDraws = tetherDraws,
                placedPills = placedPills,
                placedDayMarkers = placedDayMarkers,
                nowLeftPx = nowLeftPx,
                nowXPx = nowXPx,
                nowYPx = nowYPx,
                clusterCountLayouts = clusterCountLayouts
            )
        }

        // Smooth anchored button zoom (+/- / 100%) keeping current viewport center strictly stationary!
        fun animateZoomAnchored(targetZoom: Float) {
            val clamped = targetZoom.coerceIn(H_MIN_ZOOM, H_MAX_ZOOM)
            if (abs(clamped - zoomScale) < 0.002f) return
            zoomAnimJob?.cancel()
            val startZoom = zoomScale
            val focalViewportX = viewportWidthPx * 0.5f
            val anchorWorldPx = StarBridgeGeometry.captureHorizontalAnchorWorldPx(
                scrollPx = scrollState.value.toFloat(),
                anchorViewportPx = focalViewportX,
                startOffsetPx = startOffsetPx,
                zoom = startZoom
            )
            zoomAnimJob = coroutineScope.launch {
                animate(
                    initialValue = startZoom,
                    targetValue = clamped,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                ) { value, _ ->
                    zoomAnchorHolder.pendingScrollPx = StarBridgeGeometry.computeAnchoredHorizontalScrollPx(
                        anchorWorldPx = anchorWorldPx,
                        anchorViewportPx = focalViewportX,
                        startOffsetPx = startOffsetPx,
                        newZoom = value
                    )
                    zoomScale = value
                }
            }
        }

        val targetNowScrollPx = remember(stage.nowXPx, viewportWidthPx, totalWidthPx) {
            (stage.nowXPx - viewportWidthPx * 0.42f)
                .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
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
        LaunchedEffect(scrollToXSignal, viewportWidthPx, totalWidthPx, zoomScale) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (mapNodeX(targetXDp) - viewportWidthPx * 0.45f)
                    .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Cached dot grid points for single-call GPU drawPoints backdrop!
        val dotSpacingPx = with(density) { 28.dp.toPx() }
        val backdropDots = remember(viewportWidthPx, viewportHeightPx, topRulerHeightPx, dotSpacingPx) {
            val pts = ArrayList<Offset>()
            var gx = -dotSpacingPx
            val maxX = viewportWidthPx + dotSpacingPx * 2f
            val minY = topRulerHeightPx + 10f * densityPx
            val maxY = viewportHeightPx - 10f * densityPx
            while (gx < maxX) {
                var gy = minY
                while (gy < maxY) {
                    pts.add(Offset(gx, gy))
                    gy += dotSpacingPx
                }
                gx += dotSpacingPx
            }
            pts
        }

        // Fixed Parallax Atmospheric Backdrop (ZERO composition reads of scroll/breath; 1 GPU drawPoints call!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scrollVal = scrollState.value.toFloat()
            val ambientBreath = ambientBreathState.value
            val parallaxX = -scrollVal * 0.14f
            val orb1X = (size.width * 0.24f + parallaxX % (size.width * 1.4f))
            val orb2X = (size.width * 0.78f + (parallaxX * 0.65f) % (size.width * 1.4f))
            val breathOffset = (ambientBreath - 0.5f) * 16.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = 0.11f), Color.Transparent),
                    center = Offset(orb1X, centerYPx - 44.dp.toPx() + breathOffset),
                    radius = 180.dp.toPx()
                ),
                radius = 180.dp.toPx(),
                center = Offset(orb1X, centerYPx - 44.dp.toPx() + breathOffset)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = 0.09f), Color.Transparent),
                    center = Offset(orb2X, centerYPx + 52.dp.toPx() - breathOffset),
                    radius = 190.dp.toPx()
                ),
                radius = 190.dp.toPx(),
                center = Offset(orb2X, centerYPx + 52.dp.toPx() - breathOffset)
            )

            val dotShiftX = (-(scrollVal * 0.28f)) % dotSpacingPx
            translate(left = dotShiftX) {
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

        // Scrollable Horizontal Kinetic Wave Canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(scrollState)
        ) {
            Box(
                modifier = Modifier
                    .width(totalWidthDp)
                    .height(viewportHeightDp)
                    // Reading zoomScale inside layout ensures onPlaced runs on EVERY zoom tick even if width clamps,
                    // applying the exact anchored scroll synchronously AFTER horizontalScroll updates maxValue!
                    .layout { measurable, constraints ->
                        @Suppress("UNUSED_VARIABLE")
                        val zoomTick = zoomScale
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                    .onPlaced {
                        val desired = zoomAnchorHolder.pendingScrollPx
                        if (desired != null) {
                            val clamped = desired.roundToInt().coerceIn(0, scrollState.maxValue)
                            val delta = (clamped - scrollState.value).toFloat()
                            if (abs(delta) >= 0.5f) {
                                scrollState.dispatchRawDelta(delta)
                            }
                            zoomAnchorHolder.pendingScrollPx = null
                        }
                    }
            ) {
                // 1. Kinetic Vector Layer — Viewport-Culled + Pre-Built Cached Paths -> Locked 120fps!
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { tapOffset ->
                                val s = latestStage
                                val hitRadiusPx = 28.dp.toPx()
                                var bestColIdx = -1
                                var bestColDist = Float.POSITIVE_INFINITY
                                for (i in timeColumns.indices) {
                                    val d = hypot(tapOffset.x - s.columnXsPx[i], tapOffset.y - s.columnYsPx[i])
                                    if (d < bestColDist) {
                                        bestColDist = d
                                        bestColIdx = i
                                    }
                                }
                                if (bestColIdx >= 0 && bestColDist <= hitRadiusPx) {
                                    val hitCol = timeColumns[bestColIdx]
                                    if (hitCol.nodes.size >= 2) {
                                        onOpenSimultaneousCluster(hitCol)
                                    } else {
                                        onNodeClick(hitCol.nodes.first().taskWithDetails.task.id)
                                    }
                                    return@detectTapGestures
                                }

                                val bridgeHitTolPx = 14.dp.toPx()
                                val hitLong = s.resolvedPortals
                                    .mapNotNull { p ->
                                        val startDist = if (tapOffset.x in p.sx..(p.sx + p.startTailLen + p.fadeTipPx)) {
                                            abs(tapOffset.y - StarBridgeGeometry.evalQuarterArchPortalY(tapOffset.x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true))
                                        } else Float.POSITIVE_INFINITY
                                        val endDist = if (tapOffset.x in (p.ex - p.endTailLen - p.fadeTipPx)..p.ex) {
                                            abs(tapOffset.y - StarBridgeGeometry.evalQuarterArchPortalY(tapOffset.x, p.ex, p.ey, p.endLaneY, p.endTailLen, isStart = false))
                                        } else Float.POSITIVE_INFINITY
                                        val d = min(startDist, endDist)
                                        if (d <= bridgeHitTolPx) p to d else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitLong != null) {
                                    onNodeFocusToggle(hitLong.arc.taskId)
                                    return@detectTapGestures
                                }

                                val evalW: (Float) -> Float = { x ->
                                    val u = WaveLayoutEngine.wavePhaseU(x, s.columnXsPx, startOffsetPx, halfWavePx)
                                    WaveLayoutEngine.morphedWaveYForPhase(u, centerYPx, amplitudePx, previousStyle, curveStyle, morphProgress)
                                }
                                val hitRegular = s.resolvedBridges
                                    .mapNotNull { bridge ->
                                        if (tapOffset.x in (bridge.sx - 10f)..(bridge.ex + 10f)) {
                                            val wy = StarBridgeGeometry.evalHorizontalBridgeY(
                                                bridge = bridge,
                                                x = tapOffset.x,
                                                horizonArchFactor = horizonArchFactor,
                                                laneStepPx = regularLaneStepPx,
                                                baseWaveY = evalW
                                            )
                                            val d = abs(tapOffset.y - wy)
                                            if (d <= bridgeHitTolPx) bridge to d else null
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
                    val visLeft = scrollState.value - 140f
                    val visRight = scrollState.value + viewportWidthPx + 140f

                    // Subtle vertical day divider hairlines (viewport culled)
                    layout.dayMarkers.forEach { marker ->
                        val mx = mapNodeX(marker.xDp)
                        if (mx < visLeft || mx > visRight) return@forEach
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (marker.isToday) waveColors.nowBeaconColor.copy(alpha = 0.18f)
                                    else waveColors.subtleGuideLine.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(mx, topRulerHeightPx),
                            end = Offset(mx, size.height - bottomMarginPx),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Cached base continuous wave curve + whisper aurora wash (ZERO Path allocation per frame!)
                    drawPath(
                        path = stage.washPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.08f),
                                waveColors.waveBaseEnd.copy(alpha = 0.02f),
                                Color.Transparent
                            ),
                            startY = centerYPx - amplitudePx,
                            endY = centerYPx + amplitudePx + 18.dp.toPx()
                        )
                    )
                    drawPath(
                        path = stage.baseWavePath,
                        color = waveColors.waveGlow.copy(alpha = 0.28f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = stage.baseWavePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.56f),
                                waveColors.waveBaseEnd.copy(alpha = 0.66f),
                                waveColors.waveBaseStart.copy(alpha = 0.56f)
                            )
                        ),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Cached slender dock tethers (viewport culled)
                    stage.tetherDraws.forEach { t ->
                        if (max(t.nx, t.beakX) < visLeft || min(t.nx, t.beakX) > visRight) return@forEach
                        val accent = if (t.node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val alpha = when {
                            t.node.isDimmed -> 0.12f
                            t.node.taskWithDetails.task.isCompleted -> 0.28f
                            else -> 0.78f
                        }
                        if (t.validDir) {
                            if (horizonArchFactor > 0.35f && t.tetherLen > 18.dp.toPx()) {
                                drawPath(
                                    path = t.path,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.34f * alpha),
                                            accent.copy(alpha = 0.08f * alpha),
                                            accent.copy(alpha = 0.36f * alpha)
                                        ),
                                        startY = min(t.beakTipY, t.nodeEdgeY),
                                        endY = max(t.beakTipY, t.nodeEdgeY)
                                    ),
                                    style = Stroke(
                                        width = 1.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5f, 5.5f), 0f)
                                    )
                                )
                            } else {
                                drawPath(
                                    path = t.path,
                                    color = accent.copy(alpha = 0.80f * alpha),
                                    style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = 1.8.dp.toPx(), center = Offset(t.beakX, t.beakTipY))
                    }

                    // Silky Luminous Celestial Rainbow Bridges (cached paths + viewport culled + exact NOW progress!)
                    val evalWaveForSpark: (Float) -> Float = { x ->
                        val u = WaveLayoutEngine.wavePhaseU(x, stage.columnXsPx, startOffsetPx, halfWavePx)
                        WaveLayoutEngine.morphedWaveYForPhase(u, centerYPx, amplitudePx, previousStyle, curveStyle, morphProgress)
                    }
                    stage.bridgeDraws.forEach { bd ->
                        if (bd.bridge.ex < visLeft || bd.bridge.sx > visRight) return@forEach
                        drawLuminousRainbowBridge(
                            cached = bd,
                            isFocused = focusedTaskId == bd.bridge.arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularLaneStepPx,
                            flowPhase = flowPhase,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors,
                            baseWaveY = evalWaveForSpark
                        )
                    }

                    // Graceful Luminous Quarter-Arch Long-Span Portals (cached paths + NOW aligned!)
                    stage.portalDraws.forEach { pd ->
                        val p = pd.portal
                        val focused = focusedTaskId == p.arc.taskId
                        if (!focused && p.sx + p.startTailLen + p.fadeTipPx < visLeft && p.ex - p.endTailLen - p.fadeTipPx > visRight) {
                            return@forEach
                        }
                        drawLuminousHorizontalPortal(
                            cached = pd,
                            isFocused = focused,
                            flowPhase = flowPhase,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors
                        )
                    }

                    // NOW Beacon laser hairline + subtle radar ring
                    if (stage.nowXPx in (visLeft - 40f)..(visRight + 40f)) {
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    waveColors.nowBeaconColor.copy(alpha = 0.72f),
                                    waveColors.nowBeaconColor.copy(alpha = 0.38f),
                                    Color.Transparent
                                ),
                                startY = topRulerHeightPx - 3.dp.toPx(),
                                endY = size.height - bottomMarginPx
                            ),
                            start = Offset(stage.nowXPx, topRulerHeightPx - 3.dp.toPx()),
                            end = Offset(stage.nowXPx, size.height - bottomMarginPx),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), flowPhase * 24f)
                        )
                        val ripple1 = (6.dp + 13.dp * pulseProgress).toPx()
                        val ripple2 = (6.dp + 13.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.38f),
                            radius = ripple1,
                            center = Offset(stage.nowXPx, stage.nowYPx),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                        drawCircle(
                            color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.22f),
                            radius = ripple2,
                            center = Offset(stage.nowXPx, stage.nowYPx),
                            style = Stroke(width = 1.1.dp.toPx())
                        )
                        drawCircle(color = waveColors.nowBeaconColor, radius = 5.2.dp.toPx(), center = Offset(stage.nowXPx, stage.nowYPx))
                        drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = Offset(stage.nowXPx, stage.nowYPx))
                    }

                    // Sculpted Single Jewels & Simultaneous Twin/Cluster Capsules (viewport culled + reusable Path!)
                    timeColumns.forEachIndexed { idx, col ->
                        val nx = stage.columnXsPx[idx]
                        if (nx < visLeft || nx > visRight) return@forEachIndexed
                        val ny = stage.columnYsPx[idx]
                        if (col.nodes.size == 1) {
                            val node = col.nodes.first()
                            drawSculptedNode(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors,
                                scratchPath = scratchPath
                            )
                        } else {
                            val colSize = col.nodes.size
                            drawSimultaneousTwinCapsule(
                                column = col,
                                center = Offset(nx, ny),
                                twinPoleOffsetPx = twinPoleOffsetFor(colSize),
                                capsuleHalfWPx = capsuleHalfWPx,
                                capsuleHalfHPx = capsuleHalfHFor(colSize),
                                focusedTaskId = focusedTaskId,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors,
                                countLayout = stage.clusterCountLayouts[colSize],
                                scratchPath = scratchPath
                            )
                        }
                    }
                }

                // 2. PRE-SOLVED ZERO-OCCLUSION PILL LAYER
                stage.placedPills.forEach { pill ->
                    key(pill.key) {
                        PrecisionMicroPill(
                            label = pill.label,
                            accentColor = pill.accentColor,
                            textStyle = microPillTextStyle,
                            widthPx = pill.widthPx,
                            heightPx = pill.heightPx,
                            center = pill.center,
                            alpha = pill.alpha,
                            isDimmed = pill.isDimmed,
                            onClick = {
                                when {
                                    pill.openDetailOnClick -> onNodeClick(pill.taskId)
                                    pill.jumpTargetXDp != null -> onJumpToNode(pill.jumpTargetXDp, pill.taskId)
                                    else -> onNodeFocusToggle(pill.taskId)
                                }
                            }
                        )
                    }
                }

                // 3. Dedicated Top Ruler Rail — Pre-Measured Non-Overlapping Date Pills + NOW Pill
                val rulerTopPx = with(density) { 2.dp.toPx().roundToInt() }
                stage.placedDayMarkers.forEach { marker ->
                    key("day_${marker.label}_${marker.leftPx.roundToInt()}") {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (marker.isToday) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                waveColors.cardSurface.copy(alpha = 0.84f)
                            },
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = if (marker.isToday) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
                                } else {
                                    waveColors.cardBorder.copy(alpha = 0.72f)
                                }
                            ),
                            modifier = Modifier
                                .offset { IntOffset(marker.leftPx.roundToInt(), rulerTopPx) }
                                .size(with(density) { marker.widthPx.toDp() }, with(density) { marker.heightPx.toDp() })
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = marker.label,
                                    style = rulerPillTextStyle,
                                    fontWeight = if (marker.isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = if (marker.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // NOW Pill on Top Ruler
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.nowBeaconColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .offset { IntOffset(stage.nowLeftPx.roundToInt(), rulerTopPx) }
                        .size(with(density) { nowPillW.toDp() }, with(density) { nowPillH.toDp() })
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
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = nowPillText,
                            style = nowRulerTextStyle,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 4. Sleek Editorial Node Cards (clean border-framed silhouette, NO left vertical bar!)
                val renderDeckCard: @Composable (WaveNodeLayout, Float, Boolean) -> Unit = { node, cardLeftPx, isPeak ->
                    val colIdx = node.columnIndex.coerceIn(0, stage.columnXsPx.lastIndex.coerceAtLeast(0))
                    val nx = if (stage.columnXsPx.isNotEmpty()) stage.columnXsPx[colIdx] else mapNodeX(node.xDp)
                    val ny = if (stage.columnYsPx.isNotEmpty()) stage.columnYsPx[colIdx] else centerYPx
                    val beakFractionX = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
                    val beakTipY = evalCardBeakTipY(ny, isPeak)
                    val cardTopPx = if (isPeak) {
                        (beakTipY - totalCardBoxHeightPx).coerceAtLeast(topRulerHeightPx)
                    } else {
                        beakTipY.coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)
                    }
                    val parentColumn = columnByIndex[node.columnIndex]

                    key(node.nodeKey) {
                        SleekWaveNodeCard(
                            node = node,
                            nowMillis = nowMillis,
                            isPeak = isPeak,
                            beakHeightDp = beakHeightDp,
                            isCompact = isCompactLandscape || zoomScale < 0.72f,
                            beakFractionX = beakFractionX,
                            isFocused = focusedTaskId == node.taskWithDetails.task.id,
                            extraStackedCount = (node.sameDeckSimultaneousCount - 1).coerceAtLeast(0),
                            onClick = { onNodeClick(node.taskWithDetails.task.id) },
                            onLongClick = { onNodeFocusToggle(node.taskWithDetails.task.id) },
                            onOpenCluster = {
                                if (parentColumn != null) onOpenSimultaneousCluster(parentColumn)
                            },
                            onToggleComplete = {
                                onToggleComplete(
                                    node.taskWithDetails.task.id,
                                    node.taskWithDetails.task.isCompleted
                                )
                            },
                            modifier = Modifier
                                .offset { IntOffset(cardLeftPx.roundToInt(), cardTopPx.roundToInt()) }
                                .width(cardWidthDp)
                                .height(cardBodyHeightDp + beakHeightDp)
                        )
                    }
                }

                upperFrontNodes.forEachIndexed { idx, node ->
                    renderDeckCard(node, stage.upperCardLefts[idx], true)
                }
                lowerFrontNodes.forEachIndexed { idx, node ->
                    renderDeckCard(node, stage.lowerCardLefts[idx], false)
                }
            }
        }

        // Floating Zoom Controls HUD — anchored cleanly to current viewport center!
        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = H_MIN_ZOOM,
            maxZoom = H_MAX_ZOOM,
            onZoomOut = { animateZoomAnchored(zoomScale - 0.18f) },
            onResetZoom = { animateZoomAnchored(1f) },
            onZoomIn = { animateZoomAnchored(zoomScale + 0.18f) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun PrecisionMicroPill(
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

private fun buildHorizontalCurvePath(
    startX: Float,
    endX: Float,
    stepPx: Float,
    evalY: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startX, endX)
    val safeEnd = maxOf(startX, endX)
    val safeStep = stepPx.coerceAtLeast(3f)
    var x = safeStart
    path.moveTo(x, evalY(x))
    while (x < safeEnd) {
        x = (x + safeStep).coerceAtMost(safeEnd)
        path.lineTo(x, evalY(x))
    }
    return path
}

private fun DrawScope.drawLuminousHorizontalPortal(
    cached: CachedHorizontalPortalDraw,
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

    val startEndX = portal.sx + portal.startTailLen
    val launchAuraBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = 0.28f * baseAlpha),
            categoryColor.copy(alpha = 0.22f * baseAlpha),
            Color.Transparent
        ),
        startX = portal.sx,
        endX = startEndX
    )
    val launchCoreBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            midPrism.copy(alpha = 0.96f * baseAlpha),
            categoryColor.copy(alpha = 0.92f * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = 0.52f * baseAlpha)
        ),
        startX = portal.sx,
        endX = startEndX
    )

    // 1. Outgoing quarter-arch from Start node (aligned with NOW if NOW lies inside!)
    if (cached.launchLitPath != null && cached.launchFuturePath != null) {
        drawPath(
            path = cached.launchFuturePath,
            color = categoryColor.copy(alpha = 0.30f * baseAlpha),
            style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
        )
        drawPath(path = cached.launchLitPath, brush = launchAuraBrush, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path = cached.launchLitPath, brush = launchCoreBrush, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
            path = cached.launchLitPath,
            color = Color.White.copy(alpha = 0.34f * baseAlpha),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )
        cached.launchNowPt?.let { pt ->
            drawNowAlignedCometHead(pt, categoryColor, waveColors.nowBeaconColor, pulseProgress)
        }
    } else {
        drawPath(path = cached.launchFullPath, brush = launchAuraBrush, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path = cached.launchFullPath, brush = launchCoreBrush, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
            path = cached.launchFullPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color.White.copy(alpha = 0.36f * baseAlpha), Color.Transparent),
                startX = portal.sx,
                endX = startEndX
            ),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = if (cached.launchLitPath != null) 0.24f * baseAlpha else 0.48f * baseAlpha), Color.Transparent),
            startX = startEndX,
            endX = startEndX + portal.fadeTipPx
        ),
        start = Offset(startEndX, portal.startLaneY),
        end = Offset(startEndX + portal.fadeTipPx, portal.startLaneY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    // 2. Incoming quarter-arch arriving at Deadline node (aligned with NOW!)
    val endStartX = portal.ex - portal.endTailLen
    val landAuraBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            categoryColor.copy(alpha = 0.22f * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = 0.30f * baseAlpha)
        ),
        startX = endStartX,
        endX = portal.ex
    )
    val landCoreBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = 0.52f * baseAlpha),
            categoryColor.copy(alpha = 0.92f * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startX = endStartX,
        endX = portal.ex
    )

    when {
        cached.landLitPath != null && cached.landFuturePath != null -> {
            drawPath(
                path = cached.landFuturePath,
                color = categoryColor.copy(alpha = 0.30f * baseAlpha),
                style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
            )
            drawPath(path = cached.landLitPath, brush = landAuraBrush, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path = cached.landLitPath, brush = landCoreBrush, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
            cached.landNowPt?.let { pt ->
                drawNowAlignedCometHead(pt, categoryColor, waveColors.nowBeaconColor, pulseProgress)
            }
        }
        cached.landFullyBeforeNow -> {
            // NOW hasn't reached the deadline portal yet -> graceful upcoming translucent dashed arrival
            drawPath(
                path = cached.landFullPath,
                color = categoryColor.copy(alpha = 0.14f * baseAlpha),
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = cached.landFullPath,
                brush = landCoreBrush,
                style = Stroke(
                    width = 3.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
                )
            )
        }
        else -> {
            drawPath(path = cached.landFullPath, brush = landAuraBrush, style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path = cached.landFullPath, brush = landCoreBrush, style = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path = cached.landFullPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.36f * baseAlpha)),
                    startX = endStartX,
                    endX = portal.ex
                ),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = if (cached.landFullyBeforeNow) 0.28f * baseAlpha else 0.48f * baseAlpha)),
            startX = endStartX - portal.fadeTipPx,
            endX = endStartX
        ),
        start = Offset(endStartX - portal.fadeTipPx, portal.endLaneY),
        end = Offset(endStartX, portal.endLaneY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    // Gliding starlight spark ONLY along the lit (elapsed) segment of the start portal
    if (arc.isInProgress && !arc.isDimmed) {
        val sparkMaxX = cached.launchNowPt?.x ?: startEndX
        if (sparkMaxX > portal.sx + 4f) {
            val lx = portal.sx + (sparkMaxX - portal.sx) * (flowPhase * 0.92f)
            val ly = StarBridgeGeometry.evalQuarterArchPortalY(lx, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true)
            drawCircle(color = categoryColor.copy(alpha = 0.50f), radius = 4.2.dp.toPx(), center = Offset(lx, ly))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.9.dp.toPx(), center = Offset(lx, ly))
        }
    }

    // Focused sweeping curved rainbow link (NO boxy horizontal-vertical rails, aligned to NOW!)
    if (isFocused && cached.focusedFullPath != null) {
        val fullBrush = Brush.horizontalGradient(
            colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
            startX = portal.sx,
            endX = portal.ex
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
            cached.focusedNowPt?.let { pt ->
                drawNowAlignedCometHead(pt, categoryColor, waveColors.nowBeaconColor, pulseProgress)
            }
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

private fun DrawScope.drawLuminousRainbowBridge(
    cached: CachedHorizontalBridgeDraw,
    isFocused: Boolean,
    horizonArchFactor: Float,
    laneStepPx: Float,
    flowPhase: Float,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    baseWaveY: (Float) -> Float
) {
    val bridge = cached.bridge
    val arc = bridge.arc
    if (bridge.ex - bridge.sx < 2f) return

    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    val waveLaneOffset = StarBridgeGeometry.computeWaveLaneOffsetPx(arc.laneIndex, laneStepPx) * (1f - horizonArchFactor)
    if (abs(waveLaneOffset) > 1.5f) {
        val baseSy = baseWaveY(bridge.sx)
        val baseEy = baseWaveY(bridge.ex)
        drawLine(
            color = categoryColor.copy(alpha = 0.44f * baseAlpha),
            start = Offset(bridge.sx, baseSy),
            end = Offset(bridge.sx, baseSy + waveLaneOffset),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = categoryColor.copy(alpha = 0.44f * baseAlpha),
            start = Offset(bridge.ex, baseEy),
            end = Offset(bridge.ex, baseEy + waveLaneOffset),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Rich 4-stop luminous celestial rainbow gradient
    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)

    val outerAuraBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.38f else 0.24f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.21f) * baseAlpha)
        ),
        startX = bridge.sx,
        endX = bridge.ex
    )
    val midGlowBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.28f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.48f else 0.30f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.28f) * baseAlpha)
        ),
        startX = bridge.sx,
        endX = bridge.ex
    )
    val coreRainbowBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            blendStartCat.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            blendCatEnd.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startX = bridge.sx,
        endX = bridge.ex
    )

    if (cached.isNowAlignedActive) {
        // Remaining future track (strictly from NOW to Deadline!)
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

        // Elapsed luminous rainbow ribbon (strictly from Start to exact NOW!)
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

            // Gliding starlight spark flowing toward the NOW head
            val litSpan = cached.progressEndX - bridge.sx
            if (litSpan > 16.dp.toPx()) {
                val beadX = bridge.sx + litSpan * flowPhase
                val beadY = StarBridgeGeometry.evalHorizontalBridgeY(
                    bridge, beadX, horizonArchFactor, laneStepPx, baseWaveY
                )
                drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 4.8.dp.toPx(), center = Offset(beadX, beadY))
                drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 2.1.dp.toPx(), center = Offset(beadX, beadY))
            }
        }

        // Radiant NOW-aligned progress comet head directly on the vertical NOW line!
        drawNowAlignedCometHead(
            center = Offset(cached.progressEndX, cached.progressEndY),
            categoryColor = categoryColor,
            nowBeaconColor = waveColors.nowBeaconColor,
            pulseProgress = pulseProgress
        )
    } else {
        // Full celestial silky rainbow arch (upcoming or overdue/completed)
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

private fun DrawScope.drawNowAlignedCometHead(
    center: Offset,
    categoryColor: Color,
    nowBeaconColor: Color,
    pulseProgress: Float
) {
    val haloRadius = (6.5.dp + 3.dp * pulseProgress).toPx()
    drawCircle(
        color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.38f),
        radius = haloRadius,
        center = center
    )
    drawCircle(
        color = categoryColor.copy(alpha = 0.46f),
        radius = 5.4.dp.toPx(),
        center = center
    )
    drawCircle(
        color = lerp(categoryColor, nowBeaconColor, 0.35f),
        radius = 3.6.dp.toPx(),
        center = center
    )
    drawCircle(
        color = Color.White,
        radius = 1.9.dp.toPx(),
        center = center
    )
}

private fun DrawScope.drawSimultaneousTwinCapsule(
    column: TimeColumnLayout,
    center: Offset,
    twinPoleOffsetPx: Float,
    capsuleHalfWPx: Float,
    capsuleHalfHPx: Float,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = if (allDimmed) 0.22f else 1f

    drawRoundRect(
        color = waveColors.waveBaseStart.copy(alpha = (if (anyFocused) 0.28f else 0.14f) * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx - 3.dp.toPx(), center.y - capsuleHalfHPx - 3.dp.toPx()),
        size = Size((capsuleHalfWPx + 3.dp.toPx()) * 2f, (capsuleHalfHPx + 3.dp.toPx()) * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx + 3.dp.toPx(), capsuleHalfWPx + 3.dp.toPx())
    )
    drawRoundRect(
        color = waveColors.cardSurface.copy(alpha = 0.96f * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx, center.y - capsuleHalfHPx),
        size = Size(capsuleHalfWPx * 2f, capsuleHalfHPx * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx, capsuleHalfWPx)
    )
    drawRoundRect(
        color = (if (anyFocused) waveColors.waveBaseStart else waveColors.cardBorder).copy(alpha = 0.92f * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx, center.y - capsuleHalfHPx),
        size = Size(capsuleHalfWPx * 2f, capsuleHalfHPx * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx, capsuleHalfWPx),
        style = Stroke(width = (if (anyFocused) 1.5.dp else 1.1.dp).toPx())
    )
    if (column.nodes.size >= 3 && countLayout != null) {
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
            start = Offset(center.x, center.y - twinPoleOffsetPx),
            end = Offset(center.x, center.y + twinPoleOffsetPx),
            strokeWidth = 1.1.dp.toPx()
        )
    }

    val upperNode = column.nodes.firstOrNull { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }
        ?: column.nodes.first()
    val lowerNode = column.nodes.firstOrNull { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
        ?: column.nodes.last()

    drawMiniNodeJewel(
        node = upperNode,
        center = Offset(center.x, center.y - twinPoleOffsetPx),
        isFocused = focusedTaskId == upperNode.taskWithDetails.task.id,
        pulseProgress = pulseProgress,
        waveColors = waveColors,
        scratchPath = scratchPath
    )
    drawMiniNodeJewel(
        node = lowerNode,
        center = Offset(center.x, center.y + twinPoleOffsetPx),
        isFocused = focusedTaskId == lowerNode.taskWithDetails.task.id,
        pulseProgress = pulseProgress,
        waveColors = waveColors,
        scratchPath = scratchPath
    )
}

private fun DrawScope.drawMiniNodeJewel(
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
        node.isDimmed -> 0.22f
        isCompleted -> 0.54f
        else -> 1f
    }
    val isUrgentPulse = !isCompleted && !node.isDimmed &&
        (node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL)

    when (node.nodeType) {
        TimelineNodeType.START -> {
            val coreColor = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            if (isUrgentPulse) {
                drawCircle(
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.45f),
                    radius = (6.dp + 8.dp * pulseProgress).toPx(),
                    center = center,
                    style = Stroke(width = 1.3.dp.toPx())
                )
            }
            val r = if (isFocused) 6.4.dp.toPx() else 5.4.dp.toPx()
            drawCircle(color = coreColor.copy(alpha = alpha), radius = r, center = center)
            drawCircle(color = categoryColor.copy(alpha = 0.85f * alpha), radius = r + 1.dp.toPx(), center = center, style = Stroke(width = 1.2.dp.toPx()))
            val tri = 2.1.dp.toPx()
            scratchPath.reset()
            scratchPath.moveTo(center.x - tri * 0.55f, center.y - tri * 0.9f)
            scratchPath.lineTo(center.x + tri * 1.0f, center.y)
            scratchPath.lineTo(center.x - tri * 0.55f, center.y + tri * 0.9f)
            scratchPath.close()
            drawPath(path = scratchPath, color = Color.White.copy(alpha = alpha))
        }
        TimelineNodeType.DEADLINE -> {
            val coreColor = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            if (isUrgentPulse) {
                drawPath(
                    path = fillDiamondPath(scratchPath, center, (6.5.dp + 8.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.48f),
                    style = Stroke(width = 1.3.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val half = if (isFocused) 6.8.dp.toPx() else 5.8.dp.toPx()
            drawPath(path = fillDiamondPath(scratchPath, center, half), color = coreColor.copy(alpha = alpha))
            drawPath(path = fillDiamondPath(scratchPath, center, half + 1.dp.toPx()), color = categoryColor.copy(alpha = 0.85f * alpha), style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
            drawPath(path = fillDiamondPath(scratchPath, center, 1.8.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawSculptedNode(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) }
        ?: waveColors.waveBaseStart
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
            drawCircle(
                color = categoryColor.copy(alpha = 0.90f * alpha),
                radius = outerR,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )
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
                    path = fillDiamondPath(scratchPath, center, (10.dp + 13.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.50f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerHalf = if (isFocused) 12.2.dp.toPx() else 10.2.dp.toPx()
            val innerHalf = if (isFocused) 8.8.dp.toPx() else 7.4.dp.toPx()

            drawPath(path = fillDiamondPath(scratchPath, center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(
                path = fillDiamondPath(scratchPath, center, outerHalf),
                color = categoryColor.copy(alpha = 0.90f * alpha),
                style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = fillDiamondPath(scratchPath, center, innerHalf),
                brush = Brush.linearGradient(
                    colors = listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerHalf),
                    end = Offset(center.x, center.y + innerHalf)
                )
            )
            scratchPath.reset()
            scratchPath.moveTo(center.x, center.y - innerHalf)
            scratchPath.lineTo(center.x + innerHalf * 0.42f, center.y - innerHalf * 0.1f)
            scratchPath.lineTo(center.x, center.y)
            scratchPath.lineTo(center.x - innerHalf, center.y)
            scratchPath.close()
            drawPath(path = scratchPath, color = Color.White.copy(alpha = 0.24f * alpha))
            drawPath(path = fillDiamondPath(scratchPath, center, 2.2.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun fillDiamondPath(target: Path, center: Offset, halfDiagonal: Float): Path {
    target.reset()
    target.moveTo(center.x, center.y - halfDiagonal)
    target.lineTo(center.x + halfDiagonal, center.y)
    target.lineTo(center.x, center.y + halfDiagonal)
    target.lineTo(center.x - halfDiagonal, center.y)
    target.close()
    return target
}

private fun diamondPath(center: Offset, halfDiagonal: Float): Path =
    fillDiamondPath(Path(), center, halfDiagonal)

/**
 * Refined v5.1.0 Sleek Editorial Time Card:
 * Clean sculpted speech-bubble silhouette (NO internal vertical bar!), cached GPU path via drawWithCache,
 * crisp circular check toggle, and subtle layered stack indicator for 3+ simultaneous timestamps.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SleekWaveNodeCard(
    node: WaveNodeLayout,
    nowMillis: Long,
    isPeak: Boolean,
    beakHeightDp: Dp,
    isCompact: Boolean,
    beakFractionX: Float,
    isFocused: Boolean,
    extraStackedCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenCluster: () -> Unit,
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
            isFocused -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "sleek_card_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            node.isDimmed -> 0.24f
            task.isCompleted -> 0.62f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "sleek_card_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(180),
        label = "check_fill"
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
                val beakH = beakHeightDp.toPx()
                val bodyTop = if (isPeak) 0f else beakH
                val bodyBottom = if (isPeak) size.height - beakH else size.height
                val radius = (if (isCompact) 11.dp else 13.dp).toPx()
                val tipX = size.width * beakFractionX
                val beakHalfW = (if (isCompact) 6.5.dp else 8.dp).toPx()
                val cardPath = buildSculptedSpeechPath(
                    width = size.width,
                    bodyTop = bodyTop,
                    bodyBottom = bodyBottom,
                    cornerRadius = radius,
                    beakTipX = tipX,
                    beakHalfWidth = beakHalfW,
                    beakHeight = beakH,
                    pointDown = isPeak
                )
                val fillBrush = Brush.linearGradient(
                    colors = listOf(waveColors.cardSurface.copy(alpha = 0.96f), tintMix),
                    start = Offset(0f, bodyTop),
                    end = Offset(size.width, bodyBottom)
                )
                val glowStroke = Stroke(width = if (isFocused) 5.5.dp.toPx() else 3.dp.toPx())
                val borderStroke = Stroke(
                    width = if (isFocused) 1.4.dp.toPx() else 0.85.dp.toPx(),
                    join = StrokeJoin.Round
                )
                val peekShift = (if (isPeak) -4.dp else 4.dp).toPx()
                val peekInset = 7.dp.toPx()
                val peekStroke = Stroke(width = 0.85.dp.toPx())

                onDrawBehind {
                    if (extraStackedCount > 0) {
                        drawRoundRect(
                            color = waveColors.cardSurface.copy(alpha = 0.72f),
                            topLeft = Offset(peekInset, bodyTop + peekShift),
                            size = Size(size.width - peekInset * 2f, (bodyBottom - bodyTop).coerceAtLeast(8f)),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                        drawRoundRect(
                            color = borderColor.copy(alpha = 0.45f),
                            topLeft = Offset(peekInset, bodyTop + peekShift),
                            size = Size(size.width - peekInset * 2f, (bodyBottom - bodyTop).coerceAtLeast(8f)),
                            cornerRadius = CornerRadius(radius, radius),
                            style = peekStroke
                        )
                    }
                    drawPath(
                        path = cardPath,
                        color = categoryColor.copy(alpha = if (isFocused) 0.22f else 0.06f),
                        style = glowStroke
                    )
                    drawPath(path = cardPath, brush = fillBrush)
                    drawPath(path = cardPath, color = borderColor, style = borderStroke)
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                top = if (isPeak) (if (isCompact) 4.dp else 6.dp) else beakHeightDp + (if (isCompact) 3.dp else 5.dp),
                bottom = if (isPeak) beakHeightDp + (if (isCompact) 3.dp else 5.dp) else (if (isCompact) 4.dp else 6.dp),
                start = if (isCompact) 7.dp else 9.dp,
                end = if (isCompact) 7.dp else 9.dp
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
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Canvas(modifier = Modifier.size(5.5.dp)) {
                        if (isStart) drawCircle(color = typeAccent)
                        else drawPath(path = diamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact) 10.5.sp else 11.5.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = node.nodeType.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isCompact) 8.5.sp else 9.sp
                        ),
                        color = typeAccent.copy(alpha = 0.78f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                    if (node.isPaired && !(isCompact && extraStackedCount > 0)) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = categoryColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (extraStackedCount > 0) {
                        Surface(
                            onClick = onOpenCluster,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "+$extraStackedCount",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleComplete,
                        shape = CircleShape,
                        color = checkFillColor,
                        border = BorderStroke(
                            width = 1.2.dp,
                            color = if (task.isCompleted) waveColors.startNodeColor else categoryColor.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.size(if (isCompact) 15.dp else 16.5.dp)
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

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                    lineHeight = if (isCompact) 13.5.sp else 14.5.sp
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
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (isCompact) 8.5.sp else 9.sp
                    ),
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

                Spacer(modifier = Modifier.width(4.dp))

                if (node.taskWithDetails.totalSubtaskCount > 0) {
                    Text(
                        text = "${node.taskWithDetails.completedSubtaskCount}/${node.taskWithDetails.totalSubtaskCount}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact) 8.5.sp else 9.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = categoryColor
                    )
                } else if (category != null) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isCompact) 8.5.sp else 9.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun buildSculptedSpeechPath(
    width: Float,
    bodyTop: Float,
    bodyBottom: Float,
    cornerRadius: Float,
    beakTipX: Float,
    beakHalfWidth: Float,
    beakHeight: Float,
    pointDown: Boolean
): Path {
    val r = cornerRadius.coerceAtMost((bodyBottom - bodyTop) * 0.45f)
    val clampedTipX = beakTipX.coerceIn(r + beakHalfWidth + 4f, width - r - beakHalfWidth - 4f)

    return Path().apply {
        moveTo(r, bodyTop)

        if (!pointDown) {
            lineTo(clampedTipX - beakHalfWidth, bodyTop)
            cubicTo(
                clampedTipX - beakHalfWidth * 0.42f, bodyTop,
                clampedTipX - beakHalfWidth * 0.22f, bodyTop - beakHeight,
                clampedTipX, bodyTop - beakHeight
            )
            cubicTo(
                clampedTipX + beakHalfWidth * 0.22f, bodyTop - beakHeight,
                clampedTipX + beakHalfWidth * 0.42f, bodyTop,
                clampedTipX + beakHalfWidth, bodyTop
            )
        }

        lineTo(width - r, bodyTop)
        arcTo(
            rect = Rect(width - 2 * r, bodyTop, width, bodyTop + 2 * r),
            startAngleDegrees = -90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        lineTo(width, bodyBottom - r)
        arcTo(
            rect = Rect(width - 2 * r, bodyBottom - 2 * r, width, bodyBottom),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        if (pointDown) {
            lineTo(clampedTipX + beakHalfWidth, bodyBottom)
            cubicTo(
                clampedTipX + beakHalfWidth * 0.42f, bodyBottom,
                clampedTipX + beakHalfWidth * 0.22f, bodyBottom + beakHeight,
                clampedTipX, bodyBottom + beakHeight
            )
            cubicTo(
                clampedTipX - beakHalfWidth * 0.22f, bodyBottom + beakHeight,
                clampedTipX - beakHalfWidth * 0.42f, bodyBottom,
                clampedTipX - beakHalfWidth, bodyBottom
            )
        }

        lineTo(r, bodyBottom)
        arcTo(
            rect = Rect(0f, bodyBottom - 2 * r, 2 * r, bodyBottom),
            startAngleDegrees = 90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )

        lineTo(0f, bodyTop + r)
        arcTo(
            rect = Rect(0f, bodyTop, 2 * r, bodyTop + 2 * r),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        close()
    }
}
