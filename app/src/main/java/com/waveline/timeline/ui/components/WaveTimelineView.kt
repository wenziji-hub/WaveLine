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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.text.TextMeasurer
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
import kotlinx.coroutines.flow.SharedFlow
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
    var hasAutoScrolledInitial by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    val animatedZoom by animateFloatAsState(
        targetValue = zoomScale,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "horizontal_zoom"
    )

    // Smooth animated morphing across all 5 curve styles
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

    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v5_kinetic")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "energy_flow"
    )
    val ambientBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_breath"
    )

    // Exact micro-pill style used for BOTH TextMeasurer and Surface rendering -> 0px size mismatch!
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
            // Two-finger pinch-to-zoom without intercepting single-finger horizontal scroll
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoomChange = event.calculateZoom()
                            if (abs(zoomChange - 1f) > 0.002f) {
                                zoomScale = (zoomScale * zoomChange).coerceIn(H_MIN_ZOOM, H_MAX_ZOOM)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightDp = maxHeight
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }

        // Zoom-scaled horizontal axis mapping
        val startOffsetDp = layout.startOffsetDp
        val startOffsetPx = with(density) { startOffsetDp.dp.toPx() }
        val halfWavePx = with(density) { (layout.halfWaveLengthDp * animatedZoom).dp.toPx() }

        fun mapNodeX(xDp: Float): Float {
            val scaledDp = startOffsetDp + (xDp - startOffsetDp) * animatedZoom
            return with(density) { scaledDp.dp.toPx() }
        }

        // Distinct chronological time columns (simultaneous events share exact columnIndex & xDp)
        val timeColumns = remember(layout.timeColumns, layout.nodes) {
            if (layout.timeColumns.isNotEmpty()) layout.timeColumns
            else layout.nodes.groupBy { it.columnIndex }.toSortedMap().values.mapIndexed { idx, group ->
                TimeColumnLayout(idx, group.first().timestampMillis, group.first().xDp, group)
            }
        }
        val columnXsPx = remember(timeColumns, animatedZoom, density) {
            timeColumns.map { mapNodeX(it.xDp) }
        }
        val columnByIndex = remember(timeColumns) { timeColumns.associateBy { it.columnIndex } }

        val maxMappedX = maxOf(
            columnXsPx.maxOrNull() ?: startOffsetPx,
            mapNodeX(layout.nowXDp)
        )
        val totalWidthPx = maxOf(
            viewportWidthPx + with(density) { 80.dp.toPx() },
            maxMappedX + with(density) { 184.dp.toPx() }
        )
        val totalWidthDp = with(density) { totalWidthPx.toDp() }

        // --- Refined v5.0.1 Proportional Vertical Budget ---
        // Pre-measure Top Ruler NOW pill so topRulerHeightDp NEVER clips even at large fontScale (1.3x)!
        val nowTimeText = remember(nowMillis) {
            Instant.ofEpochMilli(nowMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
        }
        val nowPillText = "此刻 $nowTimeText"
        val nowMeasured = textMeasurer.measure(
            nowPillText,
            rulerPillTextStyle.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        )
        val nowPillW = nowMeasured.size.width + with(density) { 26.dp.toPx() }
        val nowPillH = nowMeasured.size.height + with(density) { 6.dp.toPx() }

        // Slim, crisp precision task cards (64dp portrait / 50-60dp compact landscape) scaled gently with fontScale
        // liberate +52dp for concentric Star Bridges and zero-occlusion micro-tags while staying 100% legible!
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
        val cardWidthDp = ((if (isCompactLandscape) 130f else 140f) * animatedZoom.coerceIn(0.88f, 1.12f)).dp

        val topRulerHeightPx = with(density) { topRulerHeightDp.toPx() }
        val bottomMarginPx = with(density) { bottomMarginDp.toPx() }
        val beakHeightPx = with(density) { beakHeightDp.toPx() }
        val dockNeckPx = with(density) { dockNeckDp.toPx() }
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val cardBodyHeightPx = with(density) { cardBodyHeightDp.toPx() }
        val totalCardBoxHeightPx = cardBodyHeightPx + beakHeightPx

        // Generous yet balanced wave & Star Bridge sky corridor (up to 94dp half-corridor -> 210dp full cathedral!)
        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + with(density) { 28.dp.toPx() })
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(with(density) { 14.dp.toPx() })

        val maxDeckHalfPx = with(density) { (if (isCompactLandscape) 56.dp else 94.dp).toPx() }
        val deckHalfSpanPx = availableHalfCorridor.coerceAtMost(maxDeckHalfPx)

        // Gentle optical upward lift so lower cards sit comfortably clear of bottom dock & Zoom HUD
        val extraSlackPx = ((availableHalfCorridor - deckHalfSpanPx) * 2f).coerceAtLeast(0f)
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f - extraSlackPx * 0.14f

        val amplitudePx = (deckHalfSpanPx * (if (isCompactLandscape) 0.42f else 0.36f) * animatedZoom.coerceIn(0.88f, 1.0f))
            .coerceIn(
                with(density) { (if (isCompactLandscape) 10.dp else 13.dp).toPx() },
                with(density) { (if (isCompactLandscape) 22.dp else 30.dp).toPx() }
            )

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

        // Upper & Lower Deck Beak Tips — strictly symmetrical, steady across ALL 5 curve styles
        val upperDeckBeakY = (centerYPx - deckHalfSpanPx - dockNeckPx)
            .coerceAtLeast(topRulerHeightPx + totalCardBoxHeightPx)
        val lowerDeckBeakY = (centerYPx + deckHalfSpanPx + dockNeckPx)
            .coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)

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

        // Twin/cluster capsule dimensions — 3+ simultaneous items embed their count cleanly inside the capsule waist!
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

        // Exact visual obstacle box for each time column (single jewel vs vertical twin/cluster capsule)
        val nodeObstacles = timeColumns.map { col ->
            val nx = mapNodeX(col.xDp)
            val ny = evalWaveY(nx)
            if (col.nodes.size >= 2) {
                NodeObstacle(nx, ny, capsuleHalfWPx, capsuleHalfHFor(col.nodes.size))
            } else {
                NodeObstacle(nx, ny, singleNodeRadiusPx, singleNodeRadiusPx)
            }
        }

        // Build exact start/end anchor points for bridges (simultaneous columns radiate from upper/lower capsule poles!)
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }
        val regularSpanArcs = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val longSpanArcs = remember(layout.spanArcs) { layout.spanArcs.filter { it.isLongSpan } }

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
        val skyDeckBufferDp = if (isCompactLandscape) 14.dp else 20.dp
        val availableBridgeSkyPx = (min(centerYPx - upperDeckBeakY, lowerDeckBeakY - centerYPx) - spineMaxExcursionPx - with(density) { skyDeckBufferDp.toPx() })
            .coerceAtLeast(with(density) { 22.dp.toPx() })
        val minBridgeArchPx = with(density) { (if (isCompactLandscape) 16.dp else 24.dp).toPx() }
            .coerceAtMost(availableBridgeSkyPx * 0.65f)
        val minTierGapPx = with(density) { (if (isCompactLandscape) 11.dp else 15.dp).toPx() }
        val regularLaneStepPx = with(density) { 7.5.dp.toPx() }

        // Resolve planar concentric non-crossing Star Bridges (density-aware & node-safe)!
        val resolvedRegularBridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = regularSpanArcs,
            startPoints = regularStartPts,
            endPoints = regularEndPts,
            centerYPx = centerYPx,
            spineMaxExcursionPx = spineMaxExcursionPx,
            minArchHeightPx = minBridgeArchPx,
            maxArchHeightPx = availableBridgeSkyPx,
            minTierGapPx = minTierGapPx,
            baseShoulderPx = with(density) { 42.dp.toPx() },
            minShoulderPx = with(density) { 14.dp.toPx() },
            intermediateNodes = nodeObstacles,
            densityScale = density.density
        )

        // Resolve zero-crossing concise quarter-arch Long-Span Portals (32 lanes, density-aware)!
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
            upperSafeTopY = upperDeckBeakY + with(density) { 12.dp.toPx() },
            lowerSafeBottomY = lowerDeckBeakY - with(density) { 12.dp.toPx() },
            waveClearPx = with(density) { (if (isCompactLandscape) 10.dp else 13.dp).toPx() },
            bridgeAvoidPx = with(density) { 9.dp.toPx() },
            baseTailLenPx = with(density) { (52f * animatedZoom.coerceIn(0.88f, 1.06f)).dp.toPx() },
            minTailLenPx = with(density) { 32.dp.toPx() },
            fadeTipPx = with(density) { 11.dp.toPx() },
            nodeObstacles = nodeObstacles,
            evalWaveY = ::evalWaveY,
            densityScale = density.density
        )

        // Separate Upper & Lower Deck front cards (deckRank == 0) + resolve strictly non-overlapping X positions!
        val upperFrontNodes = remember(layout.nodes) {
            layout.nodes.filter { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }
                .sortedBy { it.columnIndex }
        }
        val lowerFrontNodes = remember(layout.nodes) {
            layout.nodes.filter { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
                .sortedBy { it.columnIndex }
        }
        val minCardGapPx = with(density) { 8.dp.toPx() }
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

        // Exact dock tethers (straight OR cubic Bezier S-curve) aligned to exact card beak tips!
        fun evalCardBeakX(nx: Float, cardLeftPx: Float): Float {
            val frac = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
            return cardLeftPx + cardWidthPx * frac
        }

        val tetherObstacles = buildList {
            upperFrontNodes.forEachIndexed { idx, node ->
                val nx = mapNodeX(node.xDp)
                val ny = evalWaveY(nx)
                val beakX = evalCardBeakX(nx, upperCardLefts[idx])
                val poleY = if (node.simultaneousGroupSize >= 2) ny - twinPoleOffsetFor(node.simultaneousGroupSize) else ny
                val beakY = evalCardBeakTipY(ny, isPeak = true)
                add(VerticalTetherObstacle(beakX = beakX, beakY = beakY, nodeX = nx, nodeY = poleY))
            }
            lowerFrontNodes.forEachIndexed { idx, node ->
                val nx = mapNodeX(node.xDp)
                val ny = evalWaveY(nx)
                val beakX = evalCardBeakX(nx, lowerCardLefts[idx])
                val poleY = if (node.simultaneousGroupSize >= 2) ny + twinPoleOffsetFor(node.simultaneousGroupSize) else ny
                val beakY = evalCardBeakTipY(ny, isPeak = false)
                add(VerticalTetherObstacle(beakX = beakX, beakY = beakY, nodeX = nx, nodeY = poleY))
            }
        }

        val nowXPx = mapNodeX(layout.nowXDp)
        val nowYPx = evalWaveY(nowXPx)
        val targetNowScrollPx = remember(nowXPx, viewportWidthPx, totalWidthPx) {
            (nowXPx - viewportWidthPx * 0.42f)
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
        LaunchedEffect(scrollToXSignal, viewportWidthPx, totalWidthPx, animatedZoom) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (mapNodeX(targetXDp) - viewportWidthPx * 0.45f)
                    .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Fixed Parallax Atmospheric Backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val parallaxX = -scrollState.value * 0.14f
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

            val dotSpacing = 28.dp.toPx()
            val dotShiftX = (-(scrollState.value * 0.28f)) % dotSpacing
            val dotColor = waveColors.subtleGuideLine.copy(alpha = 0.17f)
            var gx = dotShiftX
            while (gx < size.width) {
                var gy = topRulerHeightPx + 10.dp.toPx()
                while (gy < size.height - 10.dp.toPx()) {
                    drawCircle(color = dotColor, radius = 0.85.dp.toPx(), center = Offset(gx, gy))
                    gy += dotSpacing
                }
                gx += dotSpacing
            }
        }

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
            ) {
                // 1. Kinetic Vector Layer: Day threads, Wave spine, Dock tethers, Concentric Star Bridges, Portals, NOW Beacon, Jewels/Capsules
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, curveStyle, morphProgress, animatedZoom, centerYPx, amplitudePx) {
                            detectTapGestures { tapOffset ->
                                val hitRadiusPx = 28.dp.toPx()
                                val hitCol = timeColumns.minByOrNull { col ->
                                    val nx = mapNodeX(col.xDp)
                                    val ny = evalWaveY(nx)
                                    hypot(tapOffset.x - nx, tapOffset.y - ny)
                                }
                                if (hitCol != null) {
                                    val nx = mapNodeX(hitCol.xDp)
                                    val ny = evalWaveY(nx)
                                    if (hypot(tapOffset.x - nx, tapOffset.y - ny) <= hitRadiusPx) {
                                        if (hitCol.nodes.size >= 2) {
                                            // Twin / cluster capsule -> open crisp Simultaneous Moment Sheet!
                                            onOpenSimultaneousCluster(hitCol)
                                        } else {
                                            onNodeClick(hitCol.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }
                                }

                                val bridgeHitTolPx = 14.dp.toPx()
                                val hitLong = resolvedLongPortals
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

                                val hitRegular = resolvedRegularBridges
                                    .mapNotNull { bridge ->
                                        if (tapOffset.x in (bridge.sx - 10f)..(bridge.ex + 10f)) {
                                            val wy = StarBridgeGeometry.evalHorizontalBridgeY(
                                                bridge = bridge,
                                                x = tapOffset.x,
                                                horizonArchFactor = horizonArchFactor,
                                                laneStepPx = regularLaneStepPx,
                                                baseWaveY = ::evalWaveY
                                            )
                                            val d = abs(tapOffset.y - wy)
                                            if (d <= bridgeHitTolPx) bridge to d else null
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
                    // Subtle vertical day divider hairlines
                    layout.dayMarkers.forEach { marker ->
                        val mx = mapNodeX(marker.xDp)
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

                    // Base continuous morphed wave curve + whisper aurora wash
                    val baseWavePath = buildMorphedWavePath(0f, size.width, ::evalWaveY)
                    val washPath = Path().apply {
                        addPath(baseWavePath)
                        lineTo(size.width, centerYPx + amplitudePx + 16.dp.toPx())
                        lineTo(0f, centerYPx + amplitudePx + 16.dp.toPx())
                        close()
                    }
                    drawPath(
                        path = washPath,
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
                        path = baseWavePath,
                        color = waveColors.waveGlow.copy(alpha = 0.28f),
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = baseWavePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.56f),
                                waveColors.waveBaseEnd.copy(alpha = 0.66f),
                                waveColors.waveBaseStart.copy(alpha = 0.56f)
                            )
                        ),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Luminous slender dock tethers drawn BEHIND Star Bridges so bridges always read as the hero
                    val drawTetherFor: (WaveNodeLayout, Float, Boolean) -> Unit = { node, cardLeftPx, isPeak ->
                        val nx = mapNodeX(node.xDp)
                        val ny = evalWaveY(nx)
                        val beakX = evalCardBeakX(nx, cardLeftPx)
                        val accent = if (node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val alpha = when {
                            node.isDimmed -> 0.12f
                            node.taskWithDetails.task.isCompleted -> 0.28f
                            else -> 0.78f
                        }
                        val beakTipY = evalCardBeakTipY(ny, isPeak)
                        val poleOffset = if (node.simultaneousGroupSize >= 2) {
                            twinPoleOffsetFor(node.simultaneousGroupSize) + 6.dp.toPx()
                        } else {
                            9.dp.toPx()
                        }
                        val nodeEdgeY = if (isPeak) ny - poleOffset else ny + poleOffset
                        val validDir = (isPeak && beakTipY < nodeEdgeY) || (!isPeak && beakTipY > nodeEdgeY)
                        if (validDir) {
                            val tetherLen = abs(nodeEdgeY - beakTipY)
                            val midY = (beakTipY + nodeEdgeY) * 0.5f
                            val tetherPath = Path().apply {
                                moveTo(beakX, beakTipY)
                                if (abs(beakX - nx) < 1.5f) {
                                    lineTo(nx, nodeEdgeY)
                                } else {
                                    cubicTo(beakX, midY, nx, midY, nx, nodeEdgeY)
                                }
                            }
                            if (horizonArchFactor > 0.35f && tetherLen > 18.dp.toPx()) {
                                drawPath(
                                    path = tetherPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.34f * alpha),
                                            accent.copy(alpha = 0.08f * alpha),
                                            accent.copy(alpha = 0.36f * alpha)
                                        ),
                                        startY = min(beakTipY, nodeEdgeY),
                                        endY = max(beakTipY, nodeEdgeY)
                                    ),
                                    style = Stroke(
                                        width = 1.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5f, 5.5f), 0f)
                                    )
                                )
                            } else {
                                drawPath(
                                    path = tetherPath,
                                    color = accent.copy(alpha = 0.80f * alpha),
                                    style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = 1.8.dp.toPx(), center = Offset(beakX, beakTipY))
                    }
                    upperFrontNodes.forEachIndexed { idx, node -> drawTetherFor(node, upperCardLefts[idx], true) }
                    lowerFrontNodes.forEachIndexed { idx, node -> drawTetherFor(node, lowerCardLefts[idx], false) }

                    // Concentric Planar Regular Star Bridges (with crisp overpass cutout halo if K3 crossing exists!)
                    resolvedRegularBridges.forEach { bridge ->
                        drawConcentricStarBridge(
                            bridge = bridge,
                            isFocused = focusedTaskId == bridge.arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularLaneStepPx,
                            flowPhase = flowPhase,
                            waveColors = waveColors,
                            baseWaveY = ::evalWaveY
                        )
                    }

                    // Concise Zero-Crossing Quarter-Arch Long-Span Portals
                    resolvedLongPortals.forEach { portal ->
                        drawQuarterArchLongPortal(
                            portal = portal,
                            isFocused = focusedTaskId == portal.arc.taskId,
                            flowPhase = flowPhase,
                            waveColors = waveColors
                        )
                    }

                    // NOW Beacon laser hairline + subtle radar ring
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.nowBeaconColor.copy(alpha = 0.68f),
                                waveColors.nowBeaconColor.copy(alpha = 0.36f),
                                Color.Transparent
                            ),
                            startY = topRulerHeightPx - 3.dp.toPx(),
                            endY = size.height - bottomMarginPx
                        ),
                        start = Offset(nowXPx, topRulerHeightPx - 3.dp.toPx()),
                        end = Offset(nowXPx, size.height - bottomMarginPx),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), flowPhase * 24f)
                    )
                    val ripple1 = (6.dp + 13.dp * pulseProgress).toPx()
                    val ripple2 = (6.dp + 13.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.38f),
                        radius = ripple1,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.22f),
                        radius = ripple2,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 5.2.dp.toPx(), center = Offset(nowXPx, nowYPx))
                    drawCircle(color = Color.White, radius = 2.1.dp.toPx(), center = Offset(nowXPx, nowYPx))

                    // Sculpted Single Jewels AND Simultaneous Twin/Cluster Capsules
                    timeColumns.forEach { col ->
                        val nx = mapNodeX(col.xDp)
                        val ny = evalWaveY(nx)
                        if (col.nodes.size == 1) {
                            val node = col.nodes.first()
                            drawSculptedNode(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id,
                                pulseProgress = pulseProgress,
                                waveColors = waveColors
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
                                textMeasurer = textMeasurer,
                                countTextStyle = microPillTextStyle
                            )
                        }
                    }
                }

                // 2. PIXEL-ACCURATE ZERO-OCCLUSION PILL LAYER (TextMeasurer + Dense 4px Curve Sampling!)
                val pillPadHPx = with(density) { 6.dp.toPx() }
                val pillPadVPx = with(density) { 2.dp.toPx() }
                val pillBorderExtraPx = with(density) { 2.dp.toPx() }
                val pillLodAlpha = ((animatedZoom - 0.80f) / 0.14f).coerceIn(0f, 1f)

                val pillPlacer = StarBridgeGeometry.HorizontalPillPlacer(
                    corridorMinY = upperDeckBeakY + with(density) { 5.dp.toPx() },
                    corridorMaxY = lowerDeckBeakY - with(density) { 5.dp.toPx() },
                    canvasMinX = with(density) { 8.dp.toPx() },
                    canvasMaxX = totalWidthPx - with(density) { 8.dp.toPx() },
                    regularBridges = resolvedRegularBridges,
                    longPortals = resolvedLongPortals,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularLaneStepPx,
                    nodeObstacles = nodeObstacles,
                    tethers = tetherObstacles,
                    nowXPx = nowXPx,
                    nowYPx = nowYPx,
                    nowDotRadiusPx = with(density) { 14.dp.toPx() },
                    bridgePadPx = with(density) { 6.5.dp.toPx() },
                    spinePadPx = with(density) { 7.dp.toPx() },
                    nodePadPx = with(density) { 7.dp.toPx() },
                    tetherPadXPx = with(density) { 7.dp.toPx() },
                    tetherPadYPx = with(density) { 4.dp.toPx() },
                    pillGapPx = with(density) { 5.dp.toPx() },
                    evalWaveY = ::evalWaveY,
                    focusedLongPortalTaskId = focusedTaskId,
                    densityScale = density.density
                )

                val upperBayY = upperDeckBeakY + with(density) { 15.dp.toPx() }
                val lowerBayY = lowerDeckBeakY - with(density) { 15.dp.toPx() }

                fun measurePillPx(label: String): Pair<Float, Float> {
                    val m = textMeasurer.measure(label, microPillTextStyle)
                    return (m.size.width + pillPadHPx * 2f + pillBorderExtraPx) to
                        (m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
                }

                // 2A. Regular Rainbow Bridge Duration Micro-Tags — strictly on THAT bridge's own side near its crown!
                resolvedRegularBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    if (bridge.ex - bridge.sx < with(density) { 72.dp.toPx() }) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)
                    val (pillW, pillH) = measurePillPx(durationText)
                    val halfH = pillH * 0.5f
                    val midX = (bridge.sx + bridge.ex) * 0.5f
                    val midY = StarBridgeGeometry.evalHorizontalBridgeY(
                        bridge, midX, horizonArchFactor, regularLaneStepPx, ::evalWaveY
                    )
                    val preferOuterDir = if (bridge.side == BridgeSide.UPPER) -1f else 1f
                    val spineGuardPx = halfH + with(density) { 7.dp.toPx() }

                    val candidates = buildList {
                        for (t in listOf(0.50f, 0.44f, 0.56f, 0.38f, 0.62f, 0.30f, 0.70f)) {
                            val cx = bridge.sx + (bridge.ex - bridge.sx) * t
                            val spineAtCx = evalWaveY(cx)
                            var minY = Float.POSITIVE_INFINITY
                            var maxY = Float.NEGATIVE_INFINITY
                            for (k in 0..6) {
                                val sampleX = (cx - pillW * 0.5f + pillW * (k / 6f)).coerceIn(bridge.sx, bridge.ex)
                                val ay = StarBridgeGeometry.evalHorizontalBridgeY(
                                    bridge, sampleX, horizonArchFactor, regularLaneStepPx, ::evalWaveY
                                )
                                if (ay < minY) minY = ay
                                if (ay > maxY) maxY = ay
                            }
                            for (gapDp in listOf(7.5f, 11.5f, 16f, 21f)) {
                                val gap = halfH + with(density) { gapDp.dp.toPx() }
                                if (preferOuterDir < 0f) {
                                    add(GeoPoint(cx, minY - gap)) // Outside upper crown first!
                                    val innerY = maxY + gap
                                    if (innerY < spineAtCx - spineGuardPx) {
                                        add(GeoPoint(cx, innerY)) // Inside upper arch belly (never cross spine!)
                                    }
                                } else {
                                    add(GeoPoint(cx, maxY + gap)) // Outside lower belly first!
                                    val innerY = minY - gap
                                    if (innerY > spineAtCx + spineGuardPx) {
                                        add(GeoPoint(cx, innerY)) // Inside lower arch belly (never cross spine!)
                                    }
                                }
                            }
                            add(GeoPoint(cx, if (preferOuterDir < 0f) upperBayY else lowerBayY))
                        }
                    }

                    val chosen = pillPlacer.tryPlace(
                        candidates = candidates,
                        widthPx = pillW,
                        heightPx = pillH,
                        anchor = GeoPoint(midX, midY + preferOuterDir * (halfH + with(density) { 8.dp.toPx() })),
                        allowNowLineFallback = true
                    ) ?: return@forEach

                    PrecisionMicroPill(
                        label = durationText,
                        accentColor = catColor,
                        textStyle = microPillTextStyle,
                        widthPx = pillW,
                        heightPx = pillH,
                        center = chosen,
                        alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                        isDimmed = arc.isDimmed,
                        onClick = { onNodeFocusToggle(arc.taskId) }
                    )
                }

                // 2B. Long-Span Portal Jump Micro-Tags ("跨34天 →" & "← 起点") — compact & hugging their own portal side!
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

                    // Start outgoing jump chip ("跨34天 →")
                    val startLabel = "跨${UrgencyCalculator.formatShortPortalDuration(startMillis, deadlineMillis)} →"
                    val (startW, startH) = measurePillPx(startLabel)
                    val startHalfW = startW * 0.5f
                    val startTetherClearX = startHalfW + with(density) { 9.dp.toPx() }
                    val sideGap = startH * 0.5f + with(density) { 9.dp.toPx() }
                    val startTipX = portal.sx + portal.startTailLen + portal.fadeTipPx
                    val startIsUpper = portal.startLaneY < evalWaveY(portal.sx)
                    val startSimultaneous = (startNode?.simultaneousGroupSize ?: 1) >= 2
                    val startSameSideYs = if (startIsUpper) {
                        listOf(
                            portal.startLaneY - sideGap,
                            portal.startLaneY + sideGap,
                            upperBayY,
                            portal.sy - with(density) { 24.dp.toPx() },
                            centerYPx - with(density) { 22.dp.toPx() }
                        )
                    } else {
                        listOf(
                            portal.startLaneY + sideGap,
                            portal.startLaneY - sideGap,
                            lowerBayY,
                            portal.sy + with(density) { 24.dp.toPx() },
                            centerYPx + with(density) { 22.dp.toPx() }
                        )
                    }
                    val startYs = if (startSimultaneous) {
                        startSameSideYs
                    } else {
                        startSameSideYs + listOf(if (startIsUpper) lowerBayY else upperBayY)
                    }
                    val startCandidates = buildList {
                        for (extraDp in listOf(0f, 8f, 18f, 30f)) {
                            val cx = portal.sx + startTetherClearX + with(density) { extraDp.dp.toPx() }
                            for (cy in startYs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(startTipX + with(density) { 7.dp.toPx() } + startHalfW, portal.startLaneY))
                        for (extraDp in listOf(0f, 10f)) {
                            val cx = portal.sx - startTetherClearX - with(density) { extraDp.dp.toPx() }
                            for (cy in startYs) add(GeoPoint(cx, cy))
                        }
                    }
                    val startPos = pillPlacer.tryPlace(
                        candidates = startCandidates,
                        widthPx = startW,
                        heightPx = startH,
                        anchor = GeoPoint(portal.sx + with(density) { 24.dp.toPx() }, portal.startLaneY),
                        allowNowLineFallback = true
                    )
                    if (startPos != null) {
                        PrecisionMicroPill(
                            label = startLabel,
                            accentColor = catColor,
                            textStyle = microPillTextStyle,
                            widthPx = startW,
                            heightPx = startH,
                            center = startPos,
                            alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                            isDimmed = arc.isDimmed,
                            onClick = { onJumpToNode(arc.endXDp, arc.taskId) }
                        )
                    }

                    // Deadline incoming jump chip ("← 起点")
                    val endLabel = "← 起点"
                    val (endW, endH) = measurePillPx(endLabel)
                    val endHalfW = endW * 0.5f
                    val endTetherClearX = endHalfW + with(density) { 9.dp.toPx() }
                    val endSideGap = endH * 0.5f + with(density) { 9.dp.toPx() }
                    val endTipX = portal.ex - portal.endTailLen - portal.fadeTipPx
                    val endIsUpper = portal.endLaneY < evalWaveY(portal.ex)
                    val endSimultaneous = (endNode?.simultaneousGroupSize ?: 1) >= 2
                    val endSameSideYs = if (endIsUpper) {
                        listOf(
                            portal.endLaneY - endSideGap,
                            portal.endLaneY + endSideGap,
                            upperBayY,
                            portal.ey - with(density) { 24.dp.toPx() },
                            centerYPx - with(density) { 22.dp.toPx() }
                        )
                    } else {
                        listOf(
                            portal.endLaneY + endSideGap,
                            portal.endLaneY - endSideGap,
                            lowerBayY,
                            portal.ey + with(density) { 24.dp.toPx() },
                            centerYPx + with(density) { 22.dp.toPx() }
                        )
                    }
                    val endYs = if (endSimultaneous) {
                        endSameSideYs
                    } else {
                        endSameSideYs + listOf(if (endIsUpper) lowerBayY else upperBayY)
                    }
                    val endCandidates = buildList {
                        for (extraDp in listOf(0f, 8f, 18f, 30f)) {
                            val cx = portal.ex - endTetherClearX - with(density) { extraDp.dp.toPx() }
                            for (cy in endYs) add(GeoPoint(cx, cy))
                        }
                        add(GeoPoint(endTipX - with(density) { 7.dp.toPx() } - endHalfW, portal.endLaneY))
                        for (extraDp in listOf(0f, 10f)) {
                            val cx = portal.ex + endTetherClearX + with(density) { extraDp.dp.toPx() }
                            for (cy in endYs) add(GeoPoint(cx, cy))
                        }
                    }
                    val endPos = pillPlacer.tryPlace(
                        candidates = endCandidates,
                        widthPx = endW,
                        heightPx = endH,
                        anchor = GeoPoint(portal.ex - with(density) { 22.dp.toPx() }, portal.endLaneY),
                        allowNowLineFallback = true
                    )
                    if (endPos != null) {
                        PrecisionMicroPill(
                            label = endLabel,
                            accentColor = catColor,
                            textStyle = microPillTextStyle,
                            widthPx = endW,
                            heightPx = endH,
                            center = endPos,
                            alpha = (if (arc.isDimmed) 0.30f else 1f) * effectiveLod,
                            isDimmed = arc.isDimmed,
                            onClick = { onJumpToNode(arc.startXDp, arc.taskId) }
                        )
                    }

                    // Focused long-span checkpoints placed strictly with zero occlusion (never on focusedLaneY!)
                    if (isTaskFocused) {
                        val stepPx = with(density) { 380.dp.toPx() }
                        val minEdgePx = with(density) { 170.dp.toPx() }
                        val checkText = "${arc.taskWithDetails.task.title.take(7)} · ${(arc.progressFraction * 100).toInt()}%"
                        val (chkW, chkH) = measurePillPx(checkText)
                        var cursorX = portal.sx + max(stepPx, minEdgePx)
                        while (cursorX < portal.ex - minEdgePx) {
                            val pos = pillPlacer.tryPlace(
                                candidates = listOf(
                                    GeoPoint(cursorX, portal.focusedLaneY + chkH * 0.5f + with(density) { 8.dp.toPx() }),
                                    GeoPoint(cursorX, portal.focusedLaneY + chkH * 0.5f + with(density) { 16.dp.toPx() }),
                                    GeoPoint(cursorX, lowerBayY)
                                ),
                                widthPx = chkW,
                                heightPx = chkH,
                                anchor = GeoPoint(cursorX, portal.focusedLaneY + chkH * 0.5f + with(density) { 8.dp.toPx() }),
                                allowNowLineFallback = true
                            )
                            if (pos != null) {
                                PrecisionMicroPill(
                                    label = checkText,
                                    accentColor = catColor,
                                    textStyle = microPillTextStyle,
                                    widthPx = chkW,
                                    heightPx = chkH,
                                    center = pos,
                                    alpha = 1f,
                                    isDimmed = false,
                                    onClick = { onNodeClick(arc.taskId) }
                                )
                            }
                            cursorX += stepPx
                        }
                    }
                }

                // 3. Dedicated Top Ruler Rail — Exact Measured Non-Overlapping NOW Pill + Date Pills!
                val placedRulerSpans = mutableListOf<Pair<Float, Float>>()
                val rulerGapPx = with(density) { 8.dp.toPx() }
                val nowLeftPx = (nowXPx - nowPillW * 0.5f).coerceIn(8f, (totalWidthPx - nowPillW - 8f).coerceAtLeast(8f))
                placedRulerSpans.add(nowLeftPx to (nowLeftPx + nowPillW))

                // Date markers placed ONLY if strictly non-overlapping with NOW pill AND previous date pills
                layout.dayMarkers.forEach { marker ->
                    val markerXPx = mapNodeX(marker.xDp)
                    val m = textMeasurer.measure(marker.label, rulerPillTextStyle)
                    val mw = m.size.width + with(density) { 16.dp.toPx() }
                    val mh = m.size.height + with(density) { 5.dp.toPx() }
                    val mLeft = (markerXPx - mw * 0.5f).coerceIn(8f, (totalWidthPx - mw - 8f).coerceAtLeast(8f))
                    val mRight = mLeft + mw
                    val collides = placedRulerSpans.any { (l, r) -> mLeft - rulerGapPx < r && mRight + rulerGapPx > l }
                    if (collides) return@forEach
                    placedRulerSpans.add(mLeft to mRight)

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
                            .offset { IntOffset(mLeft.roundToInt(), with(density) { 2.dp.toPx().roundToInt() }) }
                            .size(with(density) { mw.toDp() }, with(density) { mh.toDp() })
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

                // NOW Pill on Top Ruler
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.nowBeaconColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .offset { IntOffset(nowLeftPx.roundToInt(), with(density) { 2.dp.toPx().roundToInt() }) }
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
                            style = rulerPillTextStyle.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 4. Sleek Refined Editorial Node Cards — Guaranteed Non-Overlapping on Upper & Lower Decks!
                val renderDeckCard: @Composable (WaveNodeLayout, Float, Boolean) -> Unit = { node, cardLeftPx, isPeak ->
                    val nx = mapNodeX(node.xDp)
                    val ny = evalWaveY(nx)
                    val beakFractionX = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
                    val beakTipY = evalCardBeakTipY(ny, isPeak)
                    val cardTopPx = if (isPeak) {
                        (beakTipY - totalCardBoxHeightPx).coerceAtLeast(topRulerHeightPx)
                    } else {
                        beakTipY.coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)
                    }
                    val parentColumn = columnByIndex[node.columnIndex]

                    SleekWaveNodeCard(
                        node = node,
                        nowMillis = nowMillis,
                        isPeak = isPeak,
                        beakHeightDp = beakHeightDp,
                        isCompact = isCompactLandscape || animatedZoom < 0.72f,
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

                upperFrontNodes.forEachIndexed { idx, node ->
                    renderDeckCard(node, upperCardLefts[idx], true)
                }
                lowerFrontNodes.forEachIndexed { idx, node ->
                    renderDeckCard(node, lowerCardLefts[idx], false)
                }
            }
        }

        // Floating Zoom Controls HUD in bottom-right corner
        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = H_MIN_ZOOM,
            maxZoom = H_MAX_ZOOM,
            onZoomOut = { zoomScale = (zoomScale - 0.18f).coerceAtLeast(H_MIN_ZOOM) },
            onResetZoom = { zoomScale = 1f },
            onZoomIn = { zoomScale = (zoomScale + 0.18f).coerceAtMost(H_MAX_ZOOM) },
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

private fun buildMorphedWavePath(
    startX: Float,
    endX: Float,
    evalY: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startX, endX)
    val safeEnd = maxOf(startX, endX)
    val step = 4f
    var x = safeStart
    path.moveTo(x, evalY(x))
    while (x < safeEnd) {
        x = (x + step).coerceAtMost(safeEnd)
        path.lineTo(x, evalY(x))
    }
    return path
}

private fun DrawScope.drawQuarterArchLongPortal(
    portal: ResolvedHorizontalPortal,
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

    // 1. Concise outgoing quarter-arch from Start node
    val startEndX = portal.sx + portal.startTailLen
    val launchPath = buildMorphedWavePath(portal.sx, startEndX) { x ->
        StarBridgeGeometry.evalQuarterArchPortalY(x, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true)
    }
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.24f * baseAlpha),
                categoryColor.copy(alpha = 0.18f * baseAlpha),
                Color.Transparent
            ),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = baseAlpha),
                categoryColor.copy(alpha = 0.92f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.50f * baseAlpha)
            ),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.34f * baseAlpha), Color.Transparent),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = 0.44f * baseAlpha), Color.Transparent),
            startX = startEndX,
            endX = startEndX + portal.fadeTipPx
        ),
        start = Offset(startEndX, portal.startLaneY),
        end = Offset(startEndX + portal.fadeTipPx, portal.startLaneY),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    // 2. Concise incoming quarter-arch arriving at Deadline node
    val endStartX = portal.ex - portal.endTailLen
    val landPath = buildMorphedWavePath(endStartX, portal.ex) { x ->
        StarBridgeGeometry.evalQuarterArchPortalY(x, portal.ex, portal.ey, portal.endLaneY, portal.endTailLen, isStart = false)
    }
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                categoryColor.copy(alpha = 0.18f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.26f * baseAlpha)
            ),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.50f * baseAlpha),
                categoryColor.copy(alpha = 0.92f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
            ),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.34f * baseAlpha)),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = 0.44f * baseAlpha)),
            startX = endStartX - portal.fadeTipPx,
            endX = endStartX
        ),
        start = Offset(endStartX - portal.fadeTipPx, portal.endLaneY),
        end = Offset(endStartX, portal.endLaneY),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    // Gliding sparks when IN PROGRESS
    if (arc.isInProgress && !arc.isDimmed) {
        val launchX = portal.sx + portal.startTailLen * (flowPhase * 0.90f)
        val launchY = StarBridgeGeometry.evalQuarterArchPortalY(launchX, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true)
        drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 3.8.dp.toPx(), center = Offset(launchX, launchY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.7.dp.toPx(), center = Offset(launchX, launchY))

        val landX = portal.ex - portal.endTailLen * ((1f - flowPhase) * 0.90f)
        val landY = StarBridgeGeometry.evalQuarterArchPortalY(landX, portal.ex, portal.ey, portal.endLaneY, portal.endTailLen, isStart = false)
        drawCircle(color = categoryColor.copy(alpha = 0.48f), radius = 3.8.dp.toPx(), center = Offset(landX, landY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.7.dp.toPx(), center = Offset(landX, landY))
    }

    // Focused sky link connecting Start & Deadline cleanly above everything
    if (isFocused) {
        val focusedShoulder = min((portal.ex - portal.sx) * 0.14f, 24.dp.toPx())
        val bridgePath = Path().apply {
            moveTo(portal.sx, portal.sy)
            cubicTo(
                portal.sx, portal.sy + (portal.focusedLaneY - portal.sy) * 0.78f,
                portal.sx + focusedShoulder * 0.25f, portal.focusedLaneY,
                portal.sx + focusedShoulder, portal.focusedLaneY
            )
            lineTo(portal.ex - focusedShoulder, portal.focusedLaneY)
            cubicTo(
                portal.ex - focusedShoulder * 0.25f, portal.focusedLaneY,
                portal.ex, portal.ey + (portal.focusedLaneY - portal.ey) * 0.78f,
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
            brush = Brush.horizontalGradient(
                colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
                startX = portal.sx,
                endX = portal.ex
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

private fun DrawScope.drawConcentricStarBridge(
    bridge: ResolvedHorizontalBridge,
    isFocused: Boolean,
    horizonArchFactor: Float,
    laneStepPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveY: (Float) -> Float
) {
    val arc = bridge.arc
    if (bridge.ex - bridge.sx < 2f) return

    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    fun arcY(x: Float) = StarBridgeGeometry.evalHorizontalBridgeY(
        bridge = bridge,
        x = x,
        horizonArchFactor = horizonArchFactor,
        laneStepPx = laneStepPx,
        baseWaveY = baseWaveY
    )

    val fullArcPath = buildMorphedWavePath(bridge.sx, bridge.ex, ::arcY)

    // Subtle bridge overpass cutout halo ONLY for mathematically unavoidable non-planar odd-cycle crossings
    if (bridge.hasTopologicalCrossing && bridge.tier > 0 && !arc.isDimmed && horizonArchFactor > 0.5f) {
        drawPath(
            path = fullArcPath,
            color = waveColors.canvasBackgroundTop.copy(alpha = 0.78f),
            style = Stroke(width = 7.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    val waveLaneOffset = StarBridgeGeometry.computeWaveLaneOffsetPx(arc.laneIndex, laneStepPx) * (1f - horizonArchFactor)
    if (abs(waveLaneOffset) > 1.5f) {
        val baseSy = baseWaveY(bridge.sx)
        val baseEy = baseWaveY(bridge.ex)
        drawLine(
            color = categoryColor.copy(alpha = 0.44f * baseAlpha),
            start = Offset(bridge.sx, baseSy),
            end = Offset(bridge.sx, baseSy + waveLaneOffset),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = categoryColor.copy(alpha = 0.44f * baseAlpha),
            start = Offset(bridge.ex, baseEy),
            end = Offset(bridge.ex, baseEy + waveLaneOffset),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    val arcBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startX = bridge.sx,
        endX = bridge.ex
    )

    if (arc.isInProgress && !arc.isDimmed) {
        drawPath(
            path = fullArcPath,
            color = categoryColor.copy(alpha = 0.26f),
            style = Stroke(
                width = if (isFocused) 4.4.dp.toPx() else 3.2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f), 0f)
            )
        )

        val progressEndX = bridge.sx + (bridge.ex - bridge.sx) * arc.progressFraction.coerceIn(0.06f, 1f)
        val elapsedPath = buildMorphedWavePath(bridge.sx, progressEndX, ::arcY)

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
            color = Color.White.copy(alpha = 0.28f * baseAlpha),
            style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round)
        )

        listOf(flowPhase, (flowPhase + 0.5f) % 1f).forEach { phase ->
            val beadX = bridge.sx + (progressEndX - bridge.sx) * phase
            val beadY = arcY(beadX)
            drawCircle(color = categoryColor.copy(alpha = 0.45f), radius = 4.4.dp.toPx(), center = Offset(beadX, beadY))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.dp.toPx(), center = Offset(beadX, beadY))
        }
    } else {
        drawPath(
            path = fullArcPath,
            color = categoryColor.copy(alpha = (if (isFocused) 0.34f else 0.16f) * baseAlpha),
            style = Stroke(width = if (isFocused) 13.dp.toPx() else 9.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullArcPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 5.dp.toPx() else 3.7.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullArcPath,
            color = Color.White.copy(alpha = 0.24f * baseAlpha),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Draws a sleek vertical frosted Twin/Cluster Capsule uniting 2+ simultaneous events at the EXACT same X!
 * Upper jewel docks cleanly to Upper Deck & upper Star Bridges; Lower jewel docks to Lower Deck & lower bridges.
 */
private fun DrawScope.drawSimultaneousTwinCapsule(
    column: TimeColumnLayout,
    center: Offset,
    twinPoleOffsetPx: Float,
    capsuleHalfWPx: Float,
    capsuleHalfHPx: Float,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    textMeasurer: TextMeasurer,
    countTextStyle: TextStyle
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = if (allDimmed) 0.22f else 1f

    // Soft vertical halo behind capsule
    drawRoundRect(
        color = waveColors.waveBaseStart.copy(alpha = (if (anyFocused) 0.28f else 0.14f) * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx - 3.dp.toPx(), center.y - capsuleHalfHPx - 3.dp.toPx()),
        size = Size((capsuleHalfWPx + 3.dp.toPx()) * 2f, (capsuleHalfHPx + 3.dp.toPx()) * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx + 3.dp.toPx(), capsuleHalfWPx + 3.dp.toPx())
    )
    // Frosted capsule body
    drawRoundRect(
        color = waveColors.cardSurface.copy(alpha = 0.96f * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx, center.y - capsuleHalfHPx),
        size = Size(capsuleHalfWPx * 2f, capsuleHalfHPx * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx, capsuleHalfWPx)
    )
    // Crisp capsule hairline ring
    drawRoundRect(
        color = (if (anyFocused) waveColors.waveBaseStart else waveColors.cardBorder).copy(alpha = 0.92f * alpha),
        topLeft = Offset(center.x - capsuleHalfWPx, center.y - capsuleHalfHPx),
        size = Size(capsuleHalfWPx * 2f, capsuleHalfHPx * 2f),
        cornerRadius = CornerRadius(capsuleHalfWPx, capsuleHalfWPx),
        style = Stroke(width = (if (anyFocused) 1.5.dp else 1.1.dp).toPx())
    )
    if (column.nodes.size >= 3) {
        // Embed crisp numeric count right inside the capsule waist — ZERO external floating box occlusion!
        val countLabel = "${column.nodes.size}"
        val measured = textMeasurer.measure(
            text = countLabel,
            style = countTextStyle.copy(
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                color = waveColors.waveBaseStart.copy(alpha = alpha)
            )
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                x = center.x - measured.size.width * 0.5f,
                y = center.y - measured.size.height * 0.5f
            )
        )
    } else {
        // Subtle synchronous link line connecting upper & lower poles inside the twin capsule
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
        waveColors = waveColors
    )
    drawMiniNodeJewel(
        node = lowerNode,
        center = Offset(center.x, center.y + twinPoleOffsetPx),
        isFocused = focusedTaskId == lowerNode.taskWithDetails.task.id,
        pulseProgress = pulseProgress,
        waveColors = waveColors
    )
}

private fun DrawScope.drawMiniNodeJewel(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors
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
            drawPath(
                path = Path().apply {
                    moveTo(center.x - tri * 0.55f, center.y - tri * 0.9f)
                    lineTo(center.x + tri * 1.0f, center.y)
                    lineTo(center.x - tri * 0.55f, center.y + tri * 0.9f)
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
            if (isUrgentPulse) {
                drawPath(
                    path = diamondPath(center, (6.5.dp + 8.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.48f),
                    style = Stroke(width = 1.3.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val half = if (isFocused) 6.8.dp.toPx() else 5.8.dp.toPx()
            drawPath(path = diamondPath(center, half), color = coreColor.copy(alpha = alpha))
            drawPath(path = diamondPath(center, half + 1.dp.toPx()), color = categoryColor.copy(alpha = 0.85f * alpha), style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
            drawPath(path = diamondPath(center, 1.8.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawSculptedNode(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors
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
                    path = diamondPath(center, (10.dp + 13.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.50f),
                    style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerHalf = if (isFocused) 12.2.dp.toPx() else 10.2.dp.toPx()
            val innerHalf = if (isFocused) 8.8.dp.toPx() else 7.4.dp.toPx()

            drawPath(path = diamondPath(center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(
                path = diamondPath(center, outerHalf),
                color = categoryColor.copy(alpha = 0.90f * alpha),
                style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = diamondPath(center, innerHalf),
                brush = Brush.linearGradient(
                    colors = listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerHalf),
                    end = Offset(center.x, center.y + innerHalf)
                )
            )
            val facetPath = Path().apply {
                moveTo(center.x, center.y - innerHalf)
                lineTo(center.x + innerHalf * 0.42f, center.y - innerHalf * 0.1f)
                lineTo(center.x, center.y)
                lineTo(center.x - innerHalf, center.y)
                close()
            }
            drawPath(path = facetPath, color = Color.White.copy(alpha = 0.24f * alpha))
            drawPath(path = diamondPath(center, 2.2.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun diamondPath(center: Offset, halfDiagonal: Float): Path {
    return Path().apply {
        moveTo(center.x, center.y - halfDiagonal)
        lineTo(center.x + halfDiagonal, center.y)
        lineTo(center.x, center.y + halfDiagonal)
        lineTo(center.x - halfDiagonal, center.y)
        close()
    }
}

/**
 * Refined v5.0.0 Sleek Editorial Time Card:
 * Compact proportions harmonized with the wave curve & jewels, delicate category edge accent,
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
        animationSpec = tween(200),
        label = "sleek_card_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(200),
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
            .scale(scale)
            .alpha(cardAlpha)
            .drawBehind {
                val beakH = beakHeightDp.toPx()
                val bodyTop = if (isPeak) 0f else beakH
                val bodyBottom = if (isPeak) size.height - beakH else size.height
                val radius = (if (isCompact) 11.dp else 13.dp).toPx()
                val tipX = size.width * beakFractionX
                val beakHalfW = (if (isCompact) 6.5.dp else 8.dp).toPx()

                // Subtle stacked card peek edge when 3+ simultaneous events share this deck
                if (extraStackedCount > 0) {
                    val peekShift = (if (isPeak) -4.dp else 4.dp).toPx()
                    val inset = 7.dp.toPx()
                    drawRoundRect(
                        color = waveColors.cardSurface.copy(alpha = 0.72f),
                        topLeft = Offset(inset, bodyTop + peekShift),
                        size = Size(size.width - inset * 2f, (bodyBottom - bodyTop).coerceAtLeast(8f)),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        color = borderColor.copy(alpha = 0.45f),
                        topLeft = Offset(inset, bodyTop + peekShift),
                        size = Size(size.width - inset * 2f, (bodyBottom - bodyTop).coerceAtLeast(8f)),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                }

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

                drawPath(
                    path = cardPath,
                    color = categoryColor.copy(alpha = if (isFocused) 0.22f else 0.06f),
                    style = Stroke(width = if (isFocused) 5.5.dp.toPx() else 3.dp.toPx())
                )
                drawPath(
                    path = cardPath,
                    brush = Brush.linearGradient(
                        colors = listOf(waveColors.cardSurface.copy(alpha = 0.96f), tintMix),
                        start = Offset(0f, bodyTop),
                        end = Offset(size.width, bodyBottom)
                    )
                )
                drawPath(
                    path = cardPath,
                    color = borderColor,
                    style = Stroke(
                        width = if (isFocused) 1.4.dp.toPx() else 0.85.dp.toPx(),
                        join = StrokeJoin.Round
                    )
                )

                // Sleek left category accent bar inside the card body
                val barPad = 7.dp.toPx()
                val barTop = bodyTop + barPad
                val barBottom = (bodyBottom - barPad).coerceAtLeast(barTop + 4f)
                drawRoundRect(
                    color = categoryColor.copy(alpha = 0.85f),
                    topLeft = Offset(3.5.dp.toPx(), barTop),
                    size = Size(2.2.dp.toPx(), barBottom - barTop),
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
                top = if (isPeak) (if (isCompact) 4.dp else 6.dp) else beakHeightDp + (if (isCompact) 3.dp else 5.dp),
                bottom = if (isPeak) beakHeightDp + (if (isCompact) 3.dp else 5.dp) else (if (isCompact) 4.dp else 6.dp),
                start = if (isCompact) 9.dp else 10.dp,
                end = if (isCompact) 6.dp else 8.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Row 1: Semantic glyph + compact time + link + (+N stack pill) + crisp circle check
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

                    // Sleek circular check button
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

            // Row 2: Crisp Title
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

            // Row 3: Compact live countdown + subtask or category tag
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
