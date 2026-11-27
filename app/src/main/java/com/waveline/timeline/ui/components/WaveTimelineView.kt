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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.WaveLineExtraColors
import kotlinx.coroutines.flow.SharedFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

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
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val density = LocalDensity.current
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
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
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

    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v4_kinetic")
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
            // Two-finger pinch-to-zoom without intercepting single-finger horizontal scroll!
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

        val maxMappedX = maxOf(
            layout.nodes.maxOfOrNull { mapNodeX(it.xDp) } ?: startOffsetPx,
            mapNodeX(layout.nowXDp)
        )
        val totalWidthPx = maxOf(
            viewportWidthPx + with(density) { 80.dp.toPx() },
            maxMappedX + with(density) { 196.dp.toPx() }
        )
        val totalWidthDp = with(density) { totalWidthPx.toDp() }

        // Responsive Landscape & Portrait Vertical Budget — GUARANTEED ZERO OVERLAP ON ANY HEIGHT!
        val isCompactLandscape = viewportHeightDp < 360.dp
        val topRulerHeightDp = if (isCompactLandscape) 24.dp else 32.dp
        val bottomMarginDp = if (isCompactLandscape) 6.dp else 10.dp
        val beakHeightDp = if (isCompactLandscape) 7.dp else 9.dp
        val dockNeckDp = if (isCompactLandscape) 9.dp else 14.dp

        val usableForCardsAndWave = (viewportHeightDp - topRulerHeightDp - bottomMarginDp - dockNeckDp * 2 - beakHeightDp * 2)
            .coerceAtLeast(150.dp)
        // Reserve at least 30% of usable height for the open wave & Star Bridge corridor even on tiny landscape phones!
        val cardBodyHeightDp = when {
            isCompactLandscape -> (usableForCardsAndWave * 0.31f).coerceIn(58.dp, 72.dp)
            viewportHeightDp >= 520.dp -> 96.dp
            else -> (usableForCardsAndWave * 0.34f).coerceIn(72.dp, 88.dp)
        }
        val cardWidthDp = ((if (isCompactLandscape) 168f else 188f) * animatedZoom.coerceIn(0.76f, 1.12f)).dp

        val topRulerHeightPx = with(density) { topRulerHeightDp.toPx() }
        val bottomMarginPx = with(density) { bottomMarginDp.toPx() }
        val beakHeightPx = with(density) { beakHeightDp.toPx() }
        val dockNeckPx = with(density) { dockNeckDp.toPx() }
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val cardBodyHeightPx = with(density) { cardBodyHeightDp.toPx() }
        val totalCardBoxHeightPx = cardBodyHeightPx + beakHeightPx

        // Strict vertical corridor + ergonomic deck cap so bottom cards NEVER sink too low on tall screens!
        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + with(density) { 24.dp.toPx() })
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(with(density) { 12.dp.toPx() })

        // Goldilocks deck spacing (74dp portrait / 48dp landscape): gently lifts top cards & lowers bottom cards
        // for generous rainbow bridge & pill sky clearance without pushing cards too close to top bar or bottom dock!
        val maxDeckHalfPx = with(density) { (if (isCompactLandscape) 48.dp else 74.dp).toPx() }
        val deckHalfSpanPx = availableHalfCorridor.coerceAtMost(maxDeckHalfPx)

        // Slight optical upward lift when extra height exists -> bottom cards sit comfortably clear of dock & Zoom HUD!
        val extraSlackPx = ((availableHalfCorridor - deckHalfSpanPx) * 2f).coerceAtLeast(0f)
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f - extraSlackPx * 0.14f

        val amplitudePx = (deckHalfSpanPx * (if (isCompactLandscape) 0.52f else 0.48f) * animatedZoom.coerceIn(0.88f, 1.0f))
            .coerceIn(
                with(density) { (if (isCompactLandscape) 11.dp else 14.dp).toPx() },
                with(density) { (if (isCompactLandscape) 25.dp else 36.dp).toPx() }
            )
        val maxSafeHorizonArchPx = (deckHalfSpanPx * 0.56f).coerceAtLeast(with(density) { 14.dp.toPx() })

        // Mapped node X coordinates so PROPORTIONAL mode aligns every node cleanly to its exact Peak/Trough crest!
        val nodeXsPx = remember(layout.nodes, animatedZoom, density) {
            layout.nodes.map { mapNodeX(it.xDp) }
        }
        val sortedNodeXs = remember(nodeXsPx) { nodeXsPx.sorted() }

        fun evalWaveY(x: Float): Float {
            val u = WaveLayoutEngine.wavePhaseU(
                pos = x,
                nodePositions = nodeXsPx,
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

        // Serene Upper & Lower Decks enforced across ALL 5 curve styles AND both layout modes:
        // Peak cards ALWAYS stay cleanly on the Upper Deck, Trough cards ALWAYS stay cleanly on the Lower Deck!
        // Switching from 星桥轨 to 山峦峰 / 潮汐波 / 丝带阶 / 节拍脉 NEVER crowds or collides cards!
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

        // Precompute flat, moderate-length, wave-free & non-crossing Long-Span unclosed rainbow bridges!
        // Regular Star Bridges keep their exact v4.2.0 curved celestial arches untouched!
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }
        val regularSpanArcs = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val regularLaneStepPx = with(density) { 8.dp.toPx() }
        // Concise, graceful quarter-arch unclosed extension (~62dp + 12dp fade tip, capped before neighboring node)
        val portalFadeTipPx = with(density) { 12.dp.toPx() }
        val basePortalTailPx = with(density) { (62f * animatedZoom.coerceIn(0.88f, 1.08f)).dp.toPx() }
        val minPortalTailPx = with(density) { 38.dp.toPx() }

        fun nextGapAfterX(x: Float): Float {
            val nextX = sortedNodeXs.firstOrNull { it > x + 4f } ?: return 9999f
            return (nextX - x).coerceAtLeast(40f)
        }

        fun prevGapBeforeX(x: Float): Float {
            val prevX = sortedNodeXs.lastOrNull { it < x - 4f } ?: return 9999f
            return (x - prevX).coerceAtLeast(40f)
        }

        val placedPortalSegments = mutableListOf<Triple<Float, Float, Float>>() // (x0, x1, laneY)

        fun pickFlatPortalLaneY(
            anchorX: Float,
            x0: Float,
            x1: Float,
            anchorY: Float,
            shoulder: Float,
            isStart: Boolean,
            preferUpper: Boolean
        ): Float {
            var waveMinY = anchorY
            var waveMaxY = anchorY
            for (s in 0..10) {
                val tx = x0 + (x1 - x0) * (s / 10f)
                val wy = evalWaveY(tx)
                if (wy < waveMinY) waveMinY = wy
                if (wy > waveMaxY) waveMaxY = wy
            }
            val safeTop = upperDeckBeakY + with(density) { 11.dp.toPx() }
            val safeBottom = lowerDeckBeakY - with(density) { 11.dp.toPx() }
            val waveClear = with(density) { (if (isCompactLandscape) 10.dp else 13.dp).toPx() }

            val upperInner = (waveMinY - waveClear).coerceIn(safeTop, safeBottom)
            val upperOuter = safeTop
            val upperMid = ((upperInner + upperOuter) * 0.5f).coerceIn(safeTop, safeBottom)
            val lowerInner = (waveMaxY + waveClear).coerceIn(safeTop, safeBottom)
            val lowerOuter = safeBottom
            val lowerMid = ((lowerInner + lowerOuter) * 0.5f).coerceIn(safeTop, safeBottom)

            val orderedCandidates = if (preferUpper) {
                listOf(upperInner, upperMid, upperOuter, lowerInner, lowerMid, lowerOuter)
            } else {
                listOf(lowerInner, lowerMid, lowerOuter, upperInner, upperMid, upperOuter)
            }

            val bridgeAvoidPx = with(density) { 9.dp.toPx() }
            val waveAvoidPx = with(density) { 6.dp.toPx() }
            val nodeClearStartPx = with(density) { 8.dp.toPx() }
            var bestY = orderedCandidates.first()
            var bestPenalty = Float.POSITIVE_INFINITY

            for ((idx, candY) in orderedCandidates.withIndex()) {
                // Full-path check (smooth takeoff ramp + flat beam + fade tip) against the Main Wave Spine!
                var waveCrossings = 0
                var prevWaveDiff: Float? = null
                for (s in 1..12) {
                    val tx = x0 + (x1 - x0) * (s / 12f)
                    if (abs(tx - anchorX) < nodeClearStartPx) continue
                    val py = evalFlatPortalY(tx, anchorX, anchorY, candY, shoulder, isStart)
                    val diff = py - evalWaveY(tx)
                    if (abs(diff) < waveAvoidPx) {
                        waveCrossings++
                    } else if (prevWaveDiff != null && prevWaveDiff * diff < 0f) {
                        waveCrossings++
                    }
                    prevWaveDiff = diff
                }

                // Full-path check (BOTH vertical/diagonal takeoff ramp AND flat beam!) against ALL regular Star Bridges!
                var bridgeCrossings = 0
                for (reg in regularSpanArcs) {
                    val rsx = mapNodeX(reg.startXDp)
                    val rex = mapNodeX(reg.endXDp)
                    if (x1 < rsx || x0 > rex) continue
                    val o0 = maxOf(x0, rsx)
                    val o1 = minOf(x1, rex)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..12) {
                        val tx = o0 + (o1 - o0) * (s / 12f)
                        val py = evalFlatPortalY(tx, anchorX, anchorY, candY, shoulder, isStart)
                        val ry = evalSpanArcY(
                            x = tx,
                            sx = rsx,
                            ex = rex,
                            laneIndex = reg.laneIndex,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularLaneStepPx,
                            maxArchPx = maxSafeHorizonArchPx,
                            baseWaveY = ::evalWaveY
                        )
                        val diff = py - ry
                        // Ignore exact shared endpoint at anchorX if same node; detect any crossing or proximity!
                        val nearOwnNode = abs(tx - anchorX) < with(density) { 6.dp.toPx() } && abs(ry - anchorY) < with(density) { 6.dp.toPx() }
                        if (!nearOwnNode) {
                            if (abs(diff) < bridgeAvoidPx) {
                                hit = true
                                break
                            }
                            if (prevDiff != null && prevDiff * diff < 0f) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) bridgeCrossings++
                }

                // Check against previously placed long-span portals
                val portalHits = placedPortalSegments.count { (px0, px1, py) ->
                    x0 < px1 + with(density) { 8.dp.toPx() } &&
                        px0 < x1 + with(density) { 8.dp.toPx() } &&
                        abs(py - candY) < bridgeAvoidPx
                }

                val jumpHeight = abs(candY - anchorY)
                val penalty = waveCrossings * 50000f +
                    bridgeCrossings * 50000f +
                    portalHits * 12000f +
                    idx * 10f +
                    jumpHeight * 0.25f
                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestY = candY
                }
            }
            return bestY
        }

        val resolvedLongPortals = layout.spanArcs.filter { it.isLongSpan }.mapNotNull { arc ->
            val sx = mapNodeX(arc.startXDp)
            val ex = mapNodeX(arc.endXDp)
            val spanW = ex - sx
            if (spanW < 24f) return@mapNotNull null

            val sy = evalWaveY(sx)
            val ey = evalWaveY(ex)
            val startIsPeak = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]?.wavePosition == WavePosition.PEAK
            val endIsPeak = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]?.wavePosition == WavePosition.PEAK

            val startTailLen = basePortalTailPx
                .coerceAtMost(minOf(spanW * 0.25f, nextGapAfterX(sx) * 0.52f))
                .coerceAtLeast(minPortalTailPx.coerceAtMost(spanW * 0.30f))
            val endTailLen = basePortalTailPx
                .coerceAtMost(minOf(spanW * 0.25f, prevGapBeforeX(ex) * 0.52f))
                .coerceAtLeast(minPortalTailPx.coerceAtMost(spanW * 0.30f))

            // Quarter-arch spans the entire tailLen smoothly -> graceful natural rainbow curve with zero sharp bend!
            val startShoulder = startTailLen
            val endShoulder = endTailLen

            val startLaneY = pickFlatPortalLaneY(
                anchorX = sx,
                x0 = sx,
                x1 = sx + startTailLen + portalFadeTipPx,
                anchorY = sy,
                shoulder = startShoulder,
                isStart = true,
                preferUpper = startIsPeak
            )
            placedPortalSegments.add(Triple(sx, sx + startTailLen + portalFadeTipPx, startLaneY))

            val endLaneY = pickFlatPortalLaneY(
                anchorX = ex,
                x0 = ex - endTailLen - portalFadeTipPx,
                x1 = ex,
                anchorY = ey,
                shoulder = endShoulder,
                isStart = false,
                preferUpper = endIsPeak
            )
            placedPortalSegments.add(Triple(ex - endTailLen - portalFadeTipPx, ex, endLaneY))

            ResolvedFlatLongPortal(
                arc = arc,
                sx = sx,
                sy = sy,
                ex = ex,
                ey = ey,
                startLaneY = startLaneY,
                startTailLen = startTailLen,
                startShoulder = startShoulder,
                endLaneY = endLaneY,
                endTailLen = endTailLen,
                endShoulder = endShoulder,
                fadeTipPx = portalFadeTipPx,
                focusedLaneY = upperDeckBeakY + with(density) { 9.dp.toPx() }
            )
        }

        val nowXPx = mapNodeX(layout.nowXDp)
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
            val breathOffset = (ambientBreath - 0.5f) * 18.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(orb1X, centerYPx - 50.dp.toPx() + breathOffset),
                    radius = 190.dp.toPx()
                ),
                radius = 190.dp.toPx(),
                center = Offset(orb1X, centerYPx - 50.dp.toPx() + breathOffset)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = 0.11f), Color.Transparent),
                    center = Offset(orb2X, centerYPx + 60.dp.toPx() - breathOffset),
                    radius = 200.dp.toPx()
                ),
                radius = 200.dp.toPx(),
                center = Offset(orb2X, centerYPx + 60.dp.toPx() - breathOffset)
            )

            val dotSpacing = 28.dp.toPx()
            val dotShiftX = (-(scrollState.value * 0.30f)) % dotSpacing
            val dotColor = waveColors.subtleGuideLine.copy(alpha = 0.19f)
            var gx = dotShiftX
            while (gx < size.width) {
                var gy = topRulerHeightPx + 10.dp.toPx()
                while (gy < size.height - 10.dp.toPx()) {
                    drawCircle(color = dotColor, radius = 0.9.dp.toPx(), center = Offset(gx, gy))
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
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, curveStyle, morphProgress, animatedZoom, centerYPx, amplitudePx) {
                            detectTapGestures { tapOffset ->
                                val hitRadiusPx = 28.dp.toPx()
                                val hitNode = layout.nodes.minByOrNull { node ->
                                    val nx = mapNodeX(node.xDp)
                                    val ny = evalWaveY(nx)
                                    hypot(tapOffset.x - nx, tapOffset.y - ny)
                                }
                                if (hitNode != null) {
                                    val nx = mapNodeX(hitNode.xDp)
                                    val ny = evalWaveY(nx)
                                    if (hypot(tapOffset.x - nx, tapOffset.y - ny) <= hitRadiusPx) {
                                        onNodeClick(hitNode.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }
                                }

                                val hitLong = resolvedLongPortals.firstOrNull { p ->
                                    val hitStart = tapOffset.x in p.sx..(p.sx + p.startTailLen + p.fadeTipPx) &&
                                        abs(tapOffset.y - evalFlatPortalY(tapOffset.x, p.sx, p.sy, p.startLaneY, p.startShoulder, isStart = true)) <= 16.dp.toPx()
                                    val hitEnd = tapOffset.x in (p.ex - p.endTailLen - p.fadeTipPx)..p.ex &&
                                        abs(tapOffset.y - evalFlatPortalY(tapOffset.x, p.ex, p.ey, p.endLaneY, p.endShoulder, isStart = false)) <= 16.dp.toPx()
                                    hitStart || hitEnd
                                }
                                if (hitLong != null) {
                                    onNodeFocusToggle(hitLong.arc.taskId)
                                    return@detectTapGestures
                                }
                                val hitRegular = regularSpanArcs.firstOrNull { arc ->
                                    val sx = mapNodeX(arc.startXDp)
                                    val ex = mapNodeX(arc.endXDp)
                                    if (tapOffset.x in (sx - 10f)..(ex + 10f)) {
                                        val wy = evalSpanArcY(
                                            x = tapOffset.x,
                                            sx = sx,
                                            ex = ex,
                                            laneIndex = arc.laneIndex,
                                            horizonArchFactor = horizonArchFactor,
                                            laneStepPx = regularLaneStepPx,
                                            maxArchPx = maxSafeHorizonArchPx,
                                            baseWaveY = ::evalWaveY
                                        )
                                        abs(tapOffset.y - wy) <= 18.dp.toPx()
                                    } else false
                                }
                                if (hitRegular != null) {
                                    onNodeFocusToggle(hitRegular.taskId)
                                } else if (focusedTaskId != null) {
                                    onNodeFocusToggle(focusedTaskId)
                                }
                            }
                        }
                ) {
                    // Subtle vertical day divider threads
                    layout.dayMarkers.forEach { marker ->
                        val mx = mapNodeX(marker.xDp)
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (marker.isToday) waveColors.nowBeaconColor.copy(alpha = 0.20f)
                                    else waveColors.subtleGuideLine.copy(alpha = 0.22f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(mx, topRulerHeightPx),
                            end = Offset(mx, size.height - bottomMarginPx),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Base continuous morphed wave curve + soft aurora wash
                    val baseWavePath = buildMorphedWavePath(0f, size.width, ::evalWaveY)
                    val washPath = Path().apply {
                        addPath(baseWavePath)
                        lineTo(size.width, centerYPx + amplitudePx + 18.dp.toPx())
                        lineTo(0f, centerYPx + amplitudePx + 18.dp.toPx())
                        close()
                    }
                    drawPath(
                        path = washPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.10f),
                                waveColors.waveBaseEnd.copy(alpha = 0.02f),
                                Color.Transparent
                            ),
                            startY = centerYPx - amplitudePx,
                            endY = centerYPx + amplitudePx + 20.dp.toPx()
                        )
                    )
                    drawPath(
                        path = baseWavePath,
                        color = waveColors.waveGlow.copy(alpha = 0.34f),
                        style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = baseWavePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                waveColors.waveBaseStart.copy(alpha = 0.54f),
                                waveColors.waveBaseEnd.copy(alpha = 0.64f),
                                waveColors.waveBaseStart.copy(alpha = 0.54f)
                            )
                        ),
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Luminous dock tethers drawn BEHIND Star Bridges
                    layout.nodes.forEach { node ->
                        val nx = mapNodeX(node.xDp)
                        val ny = evalWaveY(nx)
                        val isPeak = node.wavePosition == WavePosition.PEAK
                        val accent = if (node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val alpha = when {
                            node.isDimmed -> 0.14f
                            node.taskWithDetails.task.isCompleted -> 0.30f
                            else -> 0.86f
                        }
                        val beakTipY = evalCardBeakTipY(ny, isPeak)
                        val nodeHaloEdgeY = if (isPeak) ny - 9.dp.toPx() else ny + 9.dp.toPx()
                        val validDir = (isPeak && beakTipY < nodeHaloEdgeY) || (!isPeak && beakTipY > nodeHaloEdgeY)

                        if (validDir) {
                            val tetherLength = abs(nodeHaloEdgeY - beakTipY)
                            if (horizonArchFactor > 0.35f && tetherLength > 22.dp.toPx()) {
                                drawLine(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.34f * alpha),
                                            accent.copy(alpha = 0.10f * alpha),
                                            accent.copy(alpha = 0.36f * alpha)
                                        ),
                                        startY = minOf(beakTipY, nodeHaloEdgeY),
                                        endY = maxOf(beakTipY, nodeHaloEdgeY)
                                    ),
                                    start = Offset(nx, beakTipY),
                                    end = Offset(nx, nodeHaloEdgeY),
                                    strokeWidth = 1.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
                                )
                            } else {
                                val flareHalf = 3.dp.toPx()
                                val flare = Path().apply {
                                    moveTo(nx - flareHalf, beakTipY)
                                    lineTo(nx + flareHalf, beakTipY)
                                    lineTo(nx + 1.dp.toPx(), nodeHaloEdgeY)
                                    lineTo(nx - 1.dp.toPx(), nodeHaloEdgeY)
                                    close()
                                }
                                drawPath(
                                    path = flare,
                                    brush = Brush.verticalGradient(
                                        colors = if (isPeak) {
                                            listOf(accent.copy(alpha = 0.20f * alpha), accent.copy(alpha = 0.62f * alpha))
                                        } else {
                                            listOf(accent.copy(alpha = 0.62f * alpha), accent.copy(alpha = 0.20f * alpha))
                                        },
                                        startY = minOf(beakTipY, nodeHaloEdgeY),
                                        endY = maxOf(beakTipY, nodeHaloEdgeY)
                                    )
                                )
                                drawLine(
                                    color = accent.copy(alpha = 0.90f * alpha),
                                    start = Offset(nx, beakTipY),
                                    end = Offset(nx, nodeHaloEdgeY),
                                    strokeWidth = 1.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = 2.dp.toPx(), center = Offset(nx, beakTipY))
                    }

                    // Same-event Start -> Deadline curved Star Bridges (regular spans) + flat non-undulating Long-Span portals!
                    regularSpanArcs.forEach { arc ->
                        val sx = mapNodeX(arc.startXDp)
                        val ex = mapNodeX(arc.endXDp)
                        drawSculptedSpanArc(
                            arc = arc,
                            sx = sx,
                            ex = ex,
                            isFocused = focusedTaskId == arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            maxArchPx = maxSafeHorizonArchPx,
                            flowPhase = flowPhase,
                            waveColors = waveColors,
                            baseWaveY = ::evalWaveY
                        )
                    }
                    resolvedLongPortals.forEach { portal ->
                        drawFlatLongSpanPortalArc(
                            portal = portal,
                            isFocused = focusedTaskId == portal.arc.taskId,
                            flowPhase = flowPhase,
                            waveColors = waveColors
                        )
                    }

                    // NOW Beacon laser hairline + breathing double radar ring
                    val nowYPx = evalWaveY(nowXPx)
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.nowBeaconColor.copy(alpha = 0.72f),
                                waveColors.nowBeaconColor.copy(alpha = 0.42f),
                                Color.Transparent
                            ),
                            startY = topRulerHeightPx - 4.dp.toPx(),
                            endY = size.height - bottomMarginPx
                        ),
                        start = Offset(nowXPx, topRulerHeightPx - 4.dp.toPx()),
                        end = Offset(nowXPx, size.height - bottomMarginPx),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f), flowPhase * 28f)
                    )
                    val ripple1 = (7.dp + 15.dp * pulseProgress).toPx()
                    val ripple2 = (7.dp + 15.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.42f),
                        radius = ripple1,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.24f),
                        radius = ripple2,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 5.8.dp.toPx(), center = Offset(nowXPx, nowYPx))
                    drawCircle(color = Color.White, radius = 2.3.dp.toPx(), center = Offset(nowXPx, nowYPx))

                    // Sculpted Start Orbs (●) & Faceted Deadline Gems (◆)
                    layout.nodes.forEach { node ->
                        val nx = mapNodeX(node.xDp)
                        val ny = evalWaveY(nx)
                        drawSculptedNode(
                            node = node,
                            center = Offset(nx, ny),
                            isFocused = focusedTaskId == node.taskWithDetails.task.id,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors
                        )
                    }
                }

                // 2. STRICT Global Zero-Occlusion Pill Placer:
                //    NEVER overlaps ANY rainbow bridge, main wave spine, time node, vertical card tether, card, NOW line, or other pill!
                //    - Jump chips ("← 跳起点" / "跨X天 →") sit strictly clear of their node's tether & close to the time node!
                //    - Duration pills ("5小时") sit cleanly ABOVE or BELOW the MIDDLE of their curved rainbow bridge!
                val allNodePointsPx = layout.nodes.map { node ->
                    val nx = mapNodeX(node.xDp)
                    nx to evalWaveY(nx)
                }
                // Exact vertical dock tether segments (x, yTop, yBottom) so NO pill ever impales a dotted tether line!
                val allNodeTethersPx = layout.nodes.map { node ->
                    val nx = mapNodeX(node.xDp)
                    val ny = evalWaveY(nx)
                    val isPeak = node.wavePosition == WavePosition.PEAK
                    val beakTipY = evalCardBeakTipY(ny, isPeak)
                    Triple(nx, minOf(ny, beakTipY), maxOf(ny, beakTipY))
                }
                val placedPillRects = mutableListOf<Rect>()
                val pillHalfHeightPx = with(density) { 9.5.dp.toPx() }
                val corridorMinY = upperDeckBeakY + with(density) { 4.dp.toPx() }
                val corridorMaxY = lowerDeckBeakY - with(density) { 4.dp.toPx() }
                val bridgePadPx = with(density) { 7.dp.toPx() }
                val wavePadPx = with(density) { 7.dp.toPx() }
                val nodeAvoidRadiusPx = with(density) { 18.dp.toPx() }
                val tetherPadXPx = with(density) { 7.dp.toPx() }
                val tetherPadYPx = with(density) { 4.dp.toPx() }
                // Progressive Zoom Level-of-Detail (LOD): cleanly fade out secondary pills during zoomed-out overview!
                val pillLodAlpha = ((animatedZoom - 0.82f) / 0.14f).coerceIn(0f, 1f)

                fun rectIntersectsAnyBridge(rect: Rect): Boolean {
                    val x0 = rect.left - bridgePadPx
                    val x1 = rect.right + bridgePadPx
                    val y0 = rect.top - bridgePadPx
                    val y1 = rect.bottom + bridgePadPx
                    for (reg in regularSpanArcs) {
                        val rsx = mapNodeX(reg.startXDp)
                        val rex = mapNodeX(reg.endXDp)
                        if (x1 < rsx || x0 > rex) continue
                        val s0 = maxOf(x0, rsx)
                        val s1 = minOf(x1, rex)
                        for (s in 0..8) {
                            val tx = s0 + (s1 - s0) * (s / 8f)
                            val ry = evalSpanArcY(
                                x = tx,
                                sx = rsx,
                                ex = rex,
                                laneIndex = reg.laneIndex,
                                horizonArchFactor = horizonArchFactor,
                                laneStepPx = regularLaneStepPx,
                                maxArchPx = maxSafeHorizonArchPx,
                                baseWaveY = ::evalWaveY
                            )
                            if (ry in y0..y1) return true
                        }
                    }
                    for (p in resolvedLongPortals) {
                        val sEnd = p.sx + p.startTailLen + p.fadeTipPx
                        if (x1 >= p.sx && x0 <= sEnd) {
                            val s0 = maxOf(x0, p.sx)
                            val s1 = minOf(x1, sEnd)
                            for (s in 0..6) {
                                val tx = s0 + (s1 - s0) * (s / 6f)
                                val py = evalFlatPortalY(tx, p.sx, p.sy, p.startLaneY, p.startShoulder, isStart = true)
                                if (py in y0..y1) return true
                            }
                        }
                        val eStart = p.ex - p.endTailLen - p.fadeTipPx
                        if (x1 >= eStart && x0 <= p.ex) {
                            val s0 = maxOf(x0, eStart)
                            val s1 = minOf(x1, p.ex)
                            for (s in 0..6) {
                                val tx = s0 + (s1 - s0) * (s / 6f)
                                val py = evalFlatPortalY(tx, p.ex, p.ey, p.endLaneY, p.endShoulder, isStart = false)
                                if (py in y0..y1) return true
                            }
                        }
                    }
                    return false
                }

                fun rectIntersectsWave(rect: Rect): Boolean {
                    val y0 = rect.top - wavePadPx
                    val y1 = rect.bottom + wavePadPx
                    for (s in 0..6) {
                        val wx = rect.left + (rect.right - rect.left) * (s / 6f)
                        if (evalWaveY(wx) in y0..y1) return true
                    }
                    return false
                }

                fun rectIntersectsNodes(rect: Rect): Boolean {
                    val x0 = rect.left - nodeAvoidRadiusPx
                    val x1 = rect.right + nodeAvoidRadiusPx
                    val y0 = rect.top - nodeAvoidRadiusPx
                    val y1 = rect.bottom + nodeAvoidRadiusPx
                    return allNodePointsPx.any { (nx, ny) -> nx in x0..x1 && ny in y0..y1 }
                }

                fun rectIntersectsAnyTether(rect: Rect): Boolean {
                    val x0 = rect.left - tetherPadXPx
                    val x1 = rect.right + tetherPadXPx
                    val y0 = rect.top - tetherPadYPx
                    val y1 = rect.bottom + tetherPadYPx
                    return allNodeTethersPx.any { (tx, tTop, tBottom) ->
                        tx in x0..x1 && y0 < tBottom && y1 > tTop
                    }
                }

                fun rectIntersectsPlacedPills(rect: Rect): Boolean {
                    val pad = with(density) { 5.dp.toPx() }
                    return placedPillRects.any { r ->
                        rect.left - pad < r.right && rect.right + pad > r.left &&
                            rect.top - pad < r.bottom && rect.bottom + pad > r.top
                    }
                }

                fun pickZeroOcclusionPill(
                    candidates: List<Offset>,
                    halfWidthPx: Float,
                    anchorPoint: Offset,
                    allowNowOverlapOnlyFallback: Boolean
                ): Offset? {
                    var bestSpotless: Offset? = null
                    var bestSpotlessDist = Float.POSITIVE_INFINITY
                    var bestNoHardButNow: Offset? = null
                    var bestNoHardButNowDist = Float.POSITIVE_INFINITY

                    val minCy = corridorMinY + pillHalfHeightPx
                    val maxCy = corridorMaxY - pillHalfHeightPx
                    if (minCy >= maxCy) return null

                    for (pt in candidates) {
                        // Reject out-of-corridor points instead of clamping them back onto a card or bridge!
                        if (pt.y < minCy - 2f || pt.y > maxCy + 2f) continue
                        val cy = pt.y.coerceIn(minCy, maxCy)
                        val cx = pt.x.coerceIn(halfWidthPx + 8f, totalWidthPx - halfWidthPx - 8f)
                        val rect = Rect(
                            left = cx - halfWidthPx,
                            top = cy - pillHalfHeightPx,
                            right = cx + halfWidthPx,
                            bottom = cy + pillHalfHeightPx
                        )
                        // HARD ZERO-OCCLUSION: NEVER cover ANY bridge, node, wave spine, vertical tether, or other pill!
                        if (rectIntersectsAnyBridge(rect)) continue
                        if (rectIntersectsNodes(rect)) continue
                        if (rectIntersectsWave(rect)) continue
                        if (rectIntersectsAnyTether(rect)) continue
                        if (rectIntersectsPlacedPills(rect)) continue

                        val hitNow = abs(cx - nowXPx) < halfWidthPx + with(density) { 5.dp.toPx() }
                        val dist = hypot(cx - anchorPoint.x, cy - anchorPoint.y)
                        if (!hitNow) {
                            if (dist < bestSpotlessDist) {
                                bestSpotlessDist = dist
                                bestSpotless = Offset(cx, cy)
                            }
                        } else if (allowNowOverlapOnlyFallback) {
                            if (dist < bestNoHardButNowDist) {
                                bestNoHardButNowDist = dist
                                bestNoHardButNow = Offset(cx, cy)
                            }
                        }
                    }

                    val chosen = bestSpotless ?: bestNoHardButNow ?: return null
                    placedPillRects.add(
                        Rect(
                            left = chosen.x - halfWidthPx,
                            top = chosen.y - pillHalfHeightPx,
                            right = chosen.x + halfWidthPx,
                            bottom = chosen.y + pillHalfHeightPx
                        )
                    )
                    return chosen
                }

                // 2A. Long-Span Portal Jump Chips — hug CLOSE to Start/Deadline time node in open bays clear of tethers & bridges!
                val upperBayY = upperDeckBeakY + pillHalfHeightPx + with(density) { 7.dp.toPx() }
                val lowerBayY = lowerDeckBeakY - pillHalfHeightPx - with(density) { 7.dp.toPx() }

                resolvedLongPortals.forEach { portal ->
                    val arc = portal.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLodAlpha = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLodAlpha < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)

                    val startLabel = "跨$durationText →"
                    val startHalfW = with(density) { ((startLabel.length * 6.8f + 16f) * 0.5f).coerceIn(28f, 52f).dp.toPx() }
                    val sideGapPx = with(density) { 16.dp.toPx() }
                    val tetherClearX = startHalfW + with(density) { 9.dp.toPx() }
                    val startTipX = portal.sx + portal.startTailLen + portal.fadeTipPx
                    val startYs = listOf(
                        portal.startLaneY - sideGapPx,
                        portal.startLaneY + sideGapPx,
                        lowerBayY,
                        upperBayY,
                        portal.sy + with(density) { 24.dp.toPx() },
                        portal.sy - with(density) { 24.dp.toPx() },
                        centerYPx + with(density) { 18.dp.toPx() },
                        centerYPx - with(density) { 18.dp.toPx() }
                    )
                    val startCandidates = buildList {
                        // Start strictly right of sx's vertical tether (left edge = sx + 9dp) so it NEVER touches the tether!
                        for (extraX in listOf(0f, 10f, 22f, 36f)) {
                            val cx = portal.sx + tetherClearX + with(density) { extraX.dp.toPx() }
                            for (cy in startYs) add(Offset(cx, cy))
                        }
                        // Also try strictly left of sx's tether if right bay is occupied
                        for (extraX in listOf(0f, 12f)) {
                            val cx = portal.sx - tetherClearX - with(density) { extraX.dp.toPx() }
                            for (cy in startYs) add(Offset(cx, cy))
                        }
                        // Inline cleanly past rail tip as last candidate
                        add(Offset(startTipX + with(density) { 7.dp.toPx() } + startHalfW, portal.startLaneY))
                    }
                    val startChipPos = pickZeroOcclusionPill(
                        candidates = startCandidates,
                        halfWidthPx = startHalfW,
                        anchorPoint = Offset(portal.sx + with(density) { 22.dp.toPx() }, portal.sy),
                        allowNowOverlapOnlyFallback = true
                    )

                    if (startChipPos != null) {
                        Surface(
                            onClick = { onJumpToNode(arc.endXDp, arc.taskId) },
                            shape = RoundedCornerShape(999.dp),
                            color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.72f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .alpha((if (arc.isDimmed) 0.30f else 1f) * effectiveLodAlpha)
                                .offset {
                                    IntOffset(
                                        x = (startChipPos.x - startHalfW).roundToInt(),
                                        y = (startChipPos.y - pillHalfHeightPx).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = startLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    // "← 跳起点" strictly hugs CLOSE to Deadline node (ex, ey) in an open bay clear of EVERY tether & bridge!
                    val endLabel = "← 跳起点"
                    val endHalfW = with(density) { 29.dp.toPx() }
                    val endTetherClearX = endHalfW + with(density) { 9.dp.toPx() }
                    val endTipX = portal.ex - portal.endTailLen - portal.fadeTipPx
                    val endYs = listOf(
                        portal.endLaneY - sideGapPx,
                        portal.endLaneY + sideGapPx,
                        lowerBayY,
                        upperBayY,
                        portal.ey + with(density) { 24.dp.toPx() },
                        portal.ey - with(density) { 24.dp.toPx() },
                        centerYPx + with(density) { 18.dp.toPx() },
                        centerYPx - with(density) { 18.dp.toPx() }
                    )
                    val endCandidates = buildList {
                        for (extraX in listOf(0f, 10f, 22f, 36f)) {
                            val cx = portal.ex - endTetherClearX - with(density) { extraX.dp.toPx() }
                            for (cy in endYs) add(Offset(cx, cy))
                        }
                        for (extraX in listOf(0f, 12f)) {
                            val cx = portal.ex + endTetherClearX + with(density) { extraX.dp.toPx() }
                            for (cy in endYs) add(Offset(cx, cy))
                        }
                        add(Offset(endTipX - with(density) { 7.dp.toPx() } - endHalfW, portal.endLaneY))
                    }
                    val endChipPos = pickZeroOcclusionPill(
                        candidates = endCandidates,
                        halfWidthPx = endHalfW,
                        anchorPoint = Offset(portal.ex - with(density) { 20.dp.toPx() }, portal.ey),
                        allowNowOverlapOnlyFallback = true
                    )

                    if (endChipPos != null) {
                        Surface(
                            onClick = { onJumpToNode(arc.startXDp, arc.taskId) },
                            shape = RoundedCornerShape(999.dp),
                            color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.72f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .alpha((if (arc.isDimmed) 0.30f else 1f) * effectiveLodAlpha)
                                .offset {
                                    IntOffset(
                                        x = (endChipPos.x - endHalfW).roundToInt(),
                                        y = (endChipPos.y - pillHalfHeightPx).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = endLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    // Immutable focused checkpoints placed strictly with zero occlusion!
                    if (focusedTaskId == arc.taskId) {
                        val stepPx = with(density) { 400.dp.toPx() }
                        val minEdgeClearPx = with(density) { 180.dp.toPx() }
                        val checkText = "${arc.taskWithDetails.task.title.take(7)} · ${(arc.progressFraction * 100).toInt()}%"
                        val checkHalfW = with(density) { 46.dp.toPx() }
                        val checkpoints = buildList {
                            var cursorX = portal.sx + maxOf(stepPx, minEdgeClearPx)
                            while (cursorX < portal.ex - minEdgeClearPx) {
                                val pos = pickZeroOcclusionPill(
                                    candidates = listOf(
                                        Offset(cursorX, portal.focusedLaneY + with(density) { 16.dp.toPx() }),
                                        Offset(cursorX, lowerBayY),
                                        Offset(cursorX, upperBayY)
                                    ),
                                    halfWidthPx = checkHalfW,
                                    anchorPoint = Offset(cursorX, portal.focusedLaneY),
                                    allowNowOverlapOnlyFallback = true
                                )
                                if (pos != null) add(pos)
                                cursorX += stepPx
                            }
                        }
                        checkpoints.forEach { pt ->
                            val fixedX = pt.x
                            val fixedY = pt.y
                            Surface(
                                onClick = { onNodeClick(arc.taskId) },
                                shape = RoundedCornerShape(999.dp),
                                color = waveColors.cardSurface.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, catColor.copy(alpha = 0.72f)),
                                shadowElevation = 2.dp,
                                modifier = Modifier.offset {
                                    IntOffset(
                                        x = (fixedX - checkHalfW).roundToInt(),
                                        y = (fixedY - pillHalfHeightPx).roundToInt()
                                    )
                                }
                            ) {
                                Text(
                                    text = checkText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = catColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                }

                // 2B. Regular Rainbow Bridge Duration Pills ("7小时21分"):
                //     Compute exact [minArcY, maxArcY] across the pill's FULL width and float cleanly ABOVE or BELOW
                //     the middle of the rainbow bridge with 100% STRICT ZERO OCCLUSION!
                regularSpanArcs.forEach { arc ->
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLodAlpha = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLodAlpha < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val sx = mapNodeX(arc.startXDp)
                    val ex = mapNodeX(arc.endXDp)
                    if (ex - sx < with(density) { 80.dp.toPx() }) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)
                    val halfW = with(density) { ((durationText.length * 6.8f + 14f) * 0.5f).coerceIn(20f, 44f).dp.toPx() }
                    val midX = (sx + ex) * 0.5f
                    val midArcY = evalSpanArcY(
                        x = midX,
                        sx = sx,
                        ex = ex,
                        laneIndex = arc.laneIndex,
                        horizonArchFactor = horizonArchFactor,
                        laneStepPx = regularLaneStepPx,
                        maxArchPx = maxSafeHorizonArchPx,
                        baseWaveY = ::evalWaveY
                    )
                    val candidates = buildList {
                        for (t in listOf(0.50f, 0.44f, 0.56f, 0.38f, 0.62f, 0.32f, 0.68f)) {
                            val cx = sx + (ex - sx) * t
                            var minY = Float.POSITIVE_INFINITY
                            var maxY = Float.NEGATIVE_INFINITY
                            for (k in 0..4) {
                                val sampleX = (cx - halfW + (2f * halfW) * (k / 4f)).coerceIn(sx, ex)
                                val ay = evalSpanArcY(
                                    x = sampleX,
                                    sx = sx,
                                    ex = ex,
                                    laneIndex = arc.laneIndex,
                                    horizonArchFactor = horizonArchFactor,
                                    laneStepPx = regularLaneStepPx,
                                    maxArchPx = maxSafeHorizonArchPx,
                                    baseWaveY = ::evalWaveY
                                )
                                if (ay < minY) minY = ay
                                if (ay > maxY) maxY = ay
                            }
                            for (gapDp in listOf(8f, 14f, 20f)) {
                                val gapPx = pillHalfHeightPx + with(density) { gapDp.dp.toPx() }
                                add(Offset(cx, minY - gapPx)) // Strictly ABOVE local arch crest
                                add(Offset(cx, maxY + gapPx)) // Strictly BELOW local arch belly
                            }
                            add(Offset(cx, upperBayY))
                            add(Offset(cx, lowerBayY))
                        }
                    }
                    val badgePos = pickZeroOcclusionPill(
                        candidates = candidates,
                        halfWidthPx = halfW,
                        anchorPoint = Offset(midX, midArcY),
                        allowNowOverlapOnlyFallback = true
                    ) ?: return@forEach

                    Surface(
                        onClick = { onNodeFocusToggle(arc.taskId) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                        border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .alpha((if (arc.isDimmed) 0.32f else 1f) * effectiveLodAlpha)
                            .offset {
                                IntOffset(
                                    x = (badgePos.x - halfW).roundToInt(),
                                    y = (badgePos.y - pillHalfHeightPx).roundToInt()
                                )
                            }
                    ) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }

                // 3. Dedicated Top Ruler Rail: Date Pills (auto-dodge NOW pill)
                layout.dayMarkers.forEach { marker ->
                    val markerXPx = mapNodeX(marker.xDp)
                    if (abs(markerXPx - nowXPx) < with(density) { 64.dp.toPx() }) return@forEach
                    val pillHalfPx = with(density) { 40.dp.toPx() }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (marker.isToday) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            waveColors.cardSurface.copy(alpha = 0.80f)
                        },
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = if (marker.isToday) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
                            } else {
                                waveColors.cardBorder.copy(alpha = 0.75f)
                            }
                        ),
                        modifier = Modifier.offset {
                            IntOffset(
                                x = (markerXPx - pillHalfPx).roundToInt().coerceAtLeast(10),
                                y = with(density) { 2.dp.toPx().roundToInt() }
                            )
                        }
                    ) {
                        Text(
                            text = marker.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isCompactLandscape) 9.sp else 10.sp
                            ),
                            fontWeight = if (marker.isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (marker.isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // 4. Dedicated Top Ruler "此刻 HH:mm" Pill
                val nowTimeText = remember(nowMillis) {
                    Instant.ofEpochMilli(nowMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.nowBeaconColor,
                    shadowElevation = 3.dp,
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (nowXPx - with(density) { 35.dp.toPx() }).roundToInt().coerceAtLeast(10),
                            y = with(density) { 2.dp.toPx().roundToInt() }
                        )
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Text(
                            text = "此刻 $nowTimeText",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = if (isCompactLandscape) 9.sp else 10.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // 5. Sculpted Editorial Node Cards strictly positioned ABOVE peaks & BELOW troughs
                layout.nodes.forEach { node ->
                    val nx = mapNodeX(node.xDp)
                    val ny = evalWaveY(nx)
                    val isPeak = node.wavePosition == WavePosition.PEAK

                    val cardLeftPx = (nx - cardWidthPx * 0.5f)
                        .coerceIn(10f, (totalWidthPx - cardWidthPx - 10f).coerceAtLeast(10f))
                    val beakFractionX = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.22f, 0.78f)

                    val beakTipY = evalCardBeakTipY(ny, isPeak)
                    val cardTopPx = if (isPeak) {
                        (beakTipY - totalCardBoxHeightPx).coerceAtLeast(topRulerHeightPx)
                    } else {
                        beakTipY.coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)
                    }

                    EditorialWaveNodeCard(
                        node = node,
                        nowMillis = nowMillis,
                        isPeak = isPeak,
                        beakHeightDp = beakHeightDp,
                        isCompact = isCompactLandscape,
                        beakFractionX = beakFractionX,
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
                            .offset { IntOffset(cardLeftPx.roundToInt(), cardTopPx.roundToInt()) }
                            .width(cardWidthDp)
                            .height(cardBodyHeightDp + beakHeightDp)
                    )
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

private fun evalSpanArcY(
    x: Float,
    sx: Float,
    ex: Float,
    laneIndex: Int,
    horizonArchFactor: Float,
    laneStepPx: Float,
    maxArchPx: Float,
    baseWaveY: (Float) -> Float
): Float {
    val baseY = baseWaveY(x)
    val laneOffset = computeLaneOffsetPx(laneIndex, laneStepPx)
    if (horizonArchFactor <= 0.001f || ex - sx <= 1f) {
        return baseY + laneOffset
    }
    val t = ((x - sx) / (ex - sx)).coerceIn(0f, 1f)
    val sy = baseWaveY(sx)
    val ey = baseWaveY(ex)
    val straightY = sy + (ey - sy) * t
    val direction = if (laneIndex % 2 == 0) -1f else 1f
    val laneFactor = when (laneIndex) {
        0, 1 -> 1.0f
        2, 3 -> 0.72f
        else -> 0.52f
    }
    // ONE single pure unimodal rainbow arch peak in 星桥轨 (zero multi-bump wave ripples!)
    val singlePeakArchY = straightY + direction * sin(PI * t).toFloat() * maxArchPx * laneFactor
    return (baseY + laneOffset) * (1f - horizonArchFactor) + singlePeakArchY * horizonArchFactor
}

private fun computeLaneOffsetPx(laneIndex: Int, stepPx: Float): Float {
    if (laneIndex <= 0) return 0f
    val ring = (laneIndex + 1) / 2
    return if (laneIndex % 2 == 1) -ring * stepPx else ring * stepPx
}

private fun buildMorphedWavePath(
    startX: Float,
    endX: Float,
    evalY: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startX, endX)
    val safeEnd = maxOf(startX, endX)
    val step = 5f
    var x = safeStart
    path.moveTo(x, evalY(x))
    while (x < safeEnd) {
        x = (x + step).coerceAtMost(safeEnd)
        path.lineTo(x, evalY(x))
    }
    return path
}

private data class ResolvedFlatLongPortal(
    val arc: WaveSpanArcLayout,
    val sx: Float,
    val sy: Float,
    val ex: Float,
    val ey: Float,
    val startLaneY: Float,
    val startTailLen: Float,
    val startShoulder: Float,
    val endLaneY: Float,
    val endTailLen: Float,
    val endShoulder: Float,
    val fadeTipPx: Float,
    val focusedLaneY: Float
)

/**
 * Graceful single quarter-arch rainbow curve (sin(PI/2 * t)):
 * smooth organic arch leaving the node and flattening cleanly to horizontal tangent at the tip!
 * Zero sharp elbow, zero multiple bumps/undulations!
 */
private fun evalFlatShoulderY(dxNorm: Float, anchorY: Float, laneY: Float): Float {
    val t = dxNorm.coerceIn(0f, 1f)
    val arch = sin(PI * 0.5 * t).toFloat()
    return anchorY + (laneY - anchorY) * arch
}

private fun evalFlatPortalY(
    x: Float,
    anchorX: Float,
    anchorY: Float,
    laneY: Float,
    shoulder: Float,
    isStart: Boolean
): Float {
    val dx = if (isStart) (x - anchorX) else (anchorX - x)
    if (dx <= 0f) return anchorY
    val safeShoulder = shoulder.coerceAtLeast(1f)
    return if (dx < safeShoulder) {
        evalFlatShoulderY(dx / safeShoulder, anchorY, laneY)
    } else {
        laneY
    }
}

private fun DrawScope.drawFlatLongSpanPortalArc(
    portal: ResolvedFlatLongPortal,
    isFocused: Boolean,
    flowPhase: Float,
    waveColors: WaveLineExtraColors
) {
    val arc = portal.arc
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    // 1. Outgoing concise quarter-arch rainbow bridge from Start node (smooth natural rainbow curve, zero sharp bend!)
    val startEndX = portal.sx + portal.startTailLen
    val launchPath = buildMorphedWavePath(portal.sx, startEndX) { x ->
        evalFlatPortalY(x, portal.sx, portal.sy, portal.startLaneY, portal.startShoulder, isStart = true)
    }
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.28f * baseAlpha),
                categoryColor.copy(alpha = 0.22f * baseAlpha),
                Color.Transparent
            ),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = baseAlpha),
                categoryColor.copy(alpha = 0.94f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.52f * baseAlpha)
            ),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.White.copy(alpha = 0.36f * baseAlpha), Color.Transparent),
            startX = portal.sx,
            endX = startEndX
        ),
        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = 0.46f * baseAlpha), Color.Transparent),
            startX = startEndX,
            endX = startEndX + portal.fadeTipPx
        ),
        start = Offset(startEndX, portal.startLaneY),
        end = Offset(startEndX + portal.fadeTipPx, portal.startLaneY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), -flowPhase * 24f)
    )

    // 2. Incoming concise quarter-arch rainbow bridge arriving at Deadline node (smooth natural rainbow curve, zero sharp bend!)
    val endStartX = portal.ex - portal.endTailLen
    val landPath = buildMorphedWavePath(endStartX, portal.ex) { x ->
        evalFlatPortalY(x, portal.ex, portal.ey, portal.endLaneY, portal.endShoulder, isStart = false)
    }
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                categoryColor.copy(alpha = 0.22f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.30f * baseAlpha)
            ),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.52f * baseAlpha),
                categoryColor.copy(alpha = 0.94f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
            ),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.36f * baseAlpha)),
            startX = endStartX,
            endX = portal.ex
        ),
        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = 0.46f * baseAlpha)),
            startX = endStartX - portal.fadeTipPx,
            endX = endStartX
        ),
        start = Offset(endStartX - portal.fadeTipPx, portal.endLaneY),
        end = Offset(endStartX, portal.endLaneY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), -flowPhase * 24f)
    )

    // Gliding sparks on both flat unclosed rails when IN PROGRESS
    if (arc.isInProgress && !arc.isDimmed) {
        val launchX = portal.sx + portal.startTailLen * (flowPhase * 0.90f)
        val launchY = evalFlatPortalY(launchX, portal.sx, portal.sy, portal.startLaneY, portal.startShoulder, isStart = true)
        drawCircle(color = categoryColor.copy(alpha = 0.52f), radius = 4.6.dp.toPx(), center = Offset(launchX, launchY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.1.dp.toPx(), center = Offset(launchX, launchY))

        val landX = portal.ex - portal.endTailLen * ((1f - flowPhase) * 0.90f)
        val landY = evalFlatPortalY(landX, portal.ex, portal.ey, portal.endLaneY, portal.endShoulder, isStart = false)
        drawCircle(color = categoryColor.copy(alpha = 0.52f), radius = 4.6.dp.toPx(), center = Offset(landX, landY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.1.dp.toPx(), center = Offset(landX, landY))
    }

    // 3. When FOCUSED, draw a crisp flat horizontal sky guide link connecting Start & Deadline cleanly above everything
    if (isFocused) {
        val focusedShoulder = minOf((portal.ex - portal.sx) * 0.14f, 26.dp.toPx())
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
            color = categoryColor.copy(alpha = 0.20f),
            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bridgePath,
            brush = Brush.horizontalGradient(
                colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
                startX = portal.sx,
                endX = portal.ex
            ),
            style = Stroke(
                width = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(11f, 7f), -flowPhase * 36f)
            )
        )
    }
}

private fun DrawScope.drawSculptedSpanArc(
    arc: WaveSpanArcLayout,
    sx: Float,
    ex: Float,
    isFocused: Boolean,
    horizonArchFactor: Float,
    maxArchPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveY: (Float) -> Float
) {
    if (ex - sx < 2f) return

    val laneStepPx = 8.dp.toPx()
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.38f
        else -> 1f
    }

    fun arcY(x: Float) = evalSpanArcY(
        x = x,
        sx = sx,
        ex = ex,
        laneIndex = arc.laneIndex,
        horizonArchFactor = horizonArchFactor,
        laneStepPx = laneStepPx,
        maxArchPx = maxArchPx,
        baseWaveY = baseWaveY
    )

    val fullArcPath = buildMorphedWavePath(sx, ex, ::arcY)

    val laneOffset = computeLaneOffsetPx(arc.laneIndex, laneStepPx) * (1f - horizonArchFactor)
    if (abs(laneOffset) > 1.5f) {
        val baseSy = baseWaveY(sx)
        val baseEy = baseWaveY(ex)
        drawLine(
            color = categoryColor.copy(alpha = 0.48f * baseAlpha),
            start = Offset(sx, baseSy),
            end = Offset(sx, baseSy + laneOffset),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = categoryColor.copy(alpha = 0.48f * baseAlpha),
            start = Offset(ex, baseEy),
            end = Offset(ex, baseEy + laneOffset),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    val arcBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startX = sx,
        endX = ex
    )

    if (arc.isInProgress && !arc.isDimmed) {
        drawPath(
            path = fullArcPath,
            color = categoryColor.copy(alpha = 0.28f),
            style = Stroke(
                width = if (isFocused) 5.5.dp.toPx() else 4.2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        )

        val progressEndX = sx + (ex - sx) * arc.progressFraction.coerceIn(0.06f, 1f)
        val elapsedPath = buildMorphedWavePath(sx, progressEndX, ::arcY)

        drawPath(
            path = elapsedPath,
            color = categoryColor.copy(alpha = if (isFocused) 0.40f else 0.24f),
            style = Stroke(width = if (isFocused) 18.dp.toPx() else 13.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = elapsedPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 6.dp.toPx() else 5.dp.toPx(), cap = StrokeCap.Round)
        )

        listOf(flowPhase, (flowPhase + 0.5f) % 1f).forEach { phase ->
            val beadX = sx + (progressEndX - sx) * phase
            val beadY = arcY(beadX)
            drawCircle(color = categoryColor.copy(alpha = 0.50f), radius = 5.5.dp.toPx(), center = Offset(beadX, beadY))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.6.dp.toPx(), center = Offset(beadX, beadY))
        }
    } else {
        drawPath(
            path = fullArcPath,
            color = categoryColor.copy(alpha = (if (isFocused) 0.40f else 0.20f) * baseAlpha),
            style = Stroke(width = if (isFocused) 17.dp.toPx() else 12.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullArcPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 6.dp.toPx() else 4.8.dp.toPx(), cap = StrokeCap.Round)
        )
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
                    colors = listOf(coreColor.copy(alpha = 0.32f * alpha), Color.Transparent),
                    center = center,
                    radius = 19.dp.toPx()
                ),
                radius = 19.dp.toPx(),
                center = center
            )

            if (isUrgentPulse) {
                val r = (10.dp + 14.dp * pulseProgress).toPx()
                drawCircle(
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.52f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }

            val outerR = if (isFocused) 12.5.dp.toPx() else 10.dp.toPx()
            val innerR = if (isFocused) 9.dp.toPx() else 7.4.dp.toPx()

            drawCircle(color = waveColors.cardSurface.copy(alpha = alpha), radius = outerR, center = center)
            drawCircle(
                color = categoryColor.copy(alpha = 0.92f * alpha),
                radius = outerR,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.42f * alpha), coreColor.copy(alpha = alpha)),
                    center = Offset(center.x - innerR * 0.30f, center.y - innerR * 0.30f),
                    radius = innerR * 1.35f
                ),
                radius = innerR,
                center = center
            )
            val tri = 3.1.dp.toPx()
            val playPath = Path().apply {
                moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
                lineTo(center.x + tri * 1.02f, center.y)
                lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
                close()
            }
            drawPath(path = playPath, color = Color.White.copy(alpha = alpha))
        }

        TimelineNodeType.DEADLINE -> {
            val coreColor = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor.copy(alpha = 0.34f * alpha), Color.Transparent),
                    center = center,
                    radius = 21.dp.toPx()
                ),
                radius = 21.dp.toPx(),
                center = center
            )

            if (isUrgentPulse) {
                val p1 = (11.dp + 15.dp * pulseProgress).toPx()
                drawPath(
                    path = diamondPath(center, p1),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.55f),
                    style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
                )
            }

            val outerHalf = if (isFocused) 13.5.dp.toPx() else 11.4.dp.toPx()
            val innerHalf = if (isFocused) 9.8.dp.toPx() else 8.2.dp.toPx()

            drawPath(path = diamondPath(center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(
                path = diamondPath(center, outerHalf),
                color = categoryColor.copy(alpha = 0.92f * alpha),
                style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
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
            drawPath(path = diamondPath(center, 2.4.dp.toPx()), color = Color.White.copy(alpha = alpha))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialWaveNodeCard(
    node: WaveNodeLayout,
    nowMillis: Long,
    isPeak: Boolean,
    beakHeightDp: Dp,
    isCompact: Boolean,
    beakFractionX: Float,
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
            isPressed -> 0.95f
            isFocused -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "editorial_card_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            node.isDimmed -> 0.24f
            task.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(220),
        label = "editorial_card_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(220),
        label = "check_fill"
    )

    val borderColor = when {
        isFocused -> categoryColor
        node.urgency == TaskUrgency.OVERDUE && !task.isCompleted -> waveColors.overdueColor.copy(alpha = 0.72f)
        node.urgency == TaskUrgency.CRITICAL && !task.isCompleted -> typeAccent.copy(alpha = 0.58f)
        else -> waveColors.cardBorder.copy(alpha = 0.85f)
    }

    val tintMix = Color(
        red = (waveColors.cardSurface.red * 0.89f + categoryColor.red * 0.11f).coerceIn(0f, 1f),
        green = (waveColors.cardSurface.green * 0.89f + categoryColor.green * 0.11f).coerceIn(0f, 1f),
        blue = (waveColors.cardSurface.blue * 0.89f + categoryColor.blue * 0.11f).coerceIn(0f, 1f),
        alpha = 0.97f
    )

    Box(
        modifier = modifier
            .scale(scale)
            .alpha(cardAlpha)
            .drawBehind {
                val beakH = beakHeightDp.toPx()
                val bodyTop = if (isPeak) 0f else beakH
                val bodyBottom = if (isPeak) size.height - beakH else size.height
                val radius = (if (isCompact) 13.dp else 16.dp).toPx()
                val tipX = size.width * beakFractionX
                val beakHalfW = (if (isCompact) 8.dp else 10.dp).toPx()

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
                    color = categoryColor.copy(alpha = if (isFocused) 0.24f else 0.08f),
                    style = Stroke(width = if (isFocused) 7.dp.toPx() else 4.dp.toPx())
                )
                drawPath(
                    path = cardPath,
                    brush = Brush.linearGradient(
                        colors = listOf(waveColors.cardSurface, tintMix),
                        start = Offset(0f, bodyTop),
                        end = Offset(size.width, bodyBottom)
                    )
                )
                drawPath(
                    path = cardPath,
                    color = borderColor,
                    style = Stroke(
                        width = if (isFocused) 1.6.dp.toPx() else 1.dp.toPx(),
                        join = StrokeJoin.Round
                    )
                )
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                top = if (isPeak) (if (isCompact) 5.dp else 8.dp) else beakHeightDp + (if (isCompact) 4.dp else 7.dp),
                bottom = if (isPeak) beakHeightDp + (if (isCompact) 4.dp else 7.dp) else (if (isCompact) 5.dp else 8.dp),
                start = if (isCompact) 9.dp else 11.dp,
                end = if (isCompact) 8.dp else 9.dp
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
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Canvas(modifier = Modifier.size(if (isCompact) 6.dp else 7.dp)) {
                        if (isStart) drawCircle(color = typeAccent)
                        else drawPath(path = diamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = timeClockOnly,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact) 11.5.sp else 13.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    Text(
                        text = node.nodeType.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isCompact) 9.sp else 10.sp
                        ),
                        color = typeAccent.copy(alpha = 0.80f),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (node.isPaired) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = categoryColor,
                            modifier = Modifier.size(if (isCompact) 10.dp else 12.dp)
                        )
                    }
                }

                Surface(
                    onClick = onToggleComplete,
                    shape = RoundedCornerShape(6.dp),
                    color = checkFillColor,
                    border = BorderStroke(
                        width = 1.3.dp,
                        color = if (task.isCompleted) waveColors.startNodeColor else categoryColor.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.size(if (isCompact) 17.dp else 20.dp)
                ) {
                    if (task.isCompleted) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = Color.White,
                                modifier = Modifier.size(if (isCompact) 11.dp else 13.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (isCompact) 12.sp else 13.5.sp,
                    lineHeight = if (isCompact) 14.sp else 16.5.sp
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
                        fontSize = if (isCompact) 9.sp else 10.sp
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
                            fontSize = if (isCompact) 9.sp else 10.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = categoryColor
                    )
                } else if (category != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(categoryColor)
                        )
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isCompact) 9.sp else 10.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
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
