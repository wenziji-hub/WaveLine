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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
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

private const val V_MIN_ZOOM = 0.62f
private const val V_MAX_ZOOM = 1.85f
private val V_BEAK_WIDTH_DP = 10.dp

/**
 * Purpose-built Portrait Vertical Curve Timeline:
 * - Left cosmic corridor (0..28%): Flowing 5-style vertical curve + unobstructed left-arching Star Bridges
 * - Right editorial column (34..96%): Spacious sculpted cards with left-pointing curved beaks,
 *   multi-line titles, notes snippets, and live subtask progress bars!
 * - Native 1-finger vertical fling scroll + 2-finger pinch-to-zoom + floating Zoom HUD!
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
        label = "vertical_zoom"
    )

    // Smooth morph animation when switching curve styles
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

    val infiniteTransition = rememberInfiniteTransition(label = "vertical_waveline_kinetic")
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
            // Two-finger pinch-to-zoom that NEVER intercepts 1-finger vertical scroll!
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

        // Map horizontal layout axis -> vertical Y axis smoothly with zoomScale
        val verticalScaleRatio = 0.80f * animatedZoom
        val topPaddingDp = 74.dp
        val bottomPaddingDp = 120.dp
        val startOffsetPx = with(density) { topPaddingDp.toPx() }
        val halfWavePx = with(density) { (layout.halfWaveLengthDp * verticalScaleRatio).dp.toPx() }

        fun mapNodeY(xDp: Float): Float {
            val deltaDp = (xDp - layout.startOffsetDp) * verticalScaleRatio
            return startOffsetPx + with(density) { deltaDp.dp.toPx() }
        }

        val lastItemY = layout.nodes.maxOfOrNull { mapNodeY(it.xDp) } ?: startOffsetPx
        val nowYPx = mapNodeY(layout.nowXDp)
        val totalHeightPx = maxOf(
            viewportHeightPx + with(density) { 40.dp.toPx() },
            maxOf(lastItemY, nowYPx) + with(density) { bottomPaddingDp.toPx() }
        )
        val totalHeightDp = with(density) { totalHeightPx.toDp() }

        // Left cosmic curve track & right wide editorial card stage
        val spineCenterXPx = (viewportWidthPx * 0.25f).coerceIn(
            with(density) { 78.dp.toPx() },
            with(density) { 126.dp.toPx() }
        )
        val waveAmplitudeXPx = (spineCenterXPx * 0.28f).coerceIn(
            with(density) { 14.dp.toPx() },
            with(density) { 28.dp.toPx() }
        )
        val maxLeftStarArchPx = (spineCenterXPx - with(density) { 18.dp.toPx() }).coerceIn(
            with(density) { 28.dp.toPx() },
            with(density) { 74.dp.toPx() }
        )

        val cardLeftEdgePx = spineCenterXPx + waveAmplitudeXPx + with(density) { 18.dp.toPx() }
        val cardRightMarginPx = with(density) { 14.dp.toPx() }
        val cardTotalWidthDp = with(density) {
            (viewportWidthPx - cardLeftEdgePx - cardRightMarginPx).coerceAtLeast(168.dp.toPx()).toDp()
        }
        val cardHeightDp = when {
            animatedZoom < 0.78f -> 80.dp
            animatedZoom > 1.25f -> 114.dp
            else -> 98.dp
        }
        val cardHeightPx = with(density) { cardHeightDp.toPx() }

        val nodeYsPx = remember(layout.nodes, animatedZoom, density) {
            layout.nodes.map { mapNodeY(it.xDp) }
        }
        val sortedNodeYs = remember(nodeYsPx) { nodeYsPx.sorted() }

        fun evalWaveX(y: Float): Float {
            val u = WaveLayoutEngine.wavePhaseU(
                pos = y,
                nodePositions = nodeYsPx,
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

        // Precompute flat, moderate-length, non-undulating & non-crossing vertical Long-Span unclosed portals!
        // Regular vertical curved Star Bridges stay untouched as v4.2.0!
        val regularVSpans = remember(layout.spanArcs) { layout.spanArcs.filter { !it.isLongSpan } }
        val regularVLaneStepPx = with(density) { 8.dp.toPx() }
        // Concise, graceful quarter-arch vertical unclosed extension (~56dp + 10dp fade tip)
        val vPortalFadeTipPx = with(density) { 10.dp.toPx() }
        val vBasePortalTailPx = with(density) { (56f * animatedZoom.coerceIn(0.88f, 1.08f)).dp.toPx() }
        val vMinPortalTailPx = with(density) { 34.dp.toPx() }
        val placedVPortals = mutableListOf<Triple<Float, Float, Float>>() // (y0, y1, laneX)

        fun nextYGapAfter(y: Float): Float {
            val nextY = sortedNodeYs.firstOrNull { it > y + 4f } ?: return 9999f
            return (nextY - y).coerceAtLeast(36f)
        }

        fun prevYGapBefore(y: Float): Float {
            val prevY = sortedNodeYs.lastOrNull { it < y - 4f } ?: return 9999f
            return (y - prevY).coerceAtLeast(36f)
        }

        fun pickFlatVPortalLaneX(
            anchorY: Float,
            y0: Float,
            y1: Float,
            anchorX: Float,
            shoulder: Float,
            isStart: Boolean
        ): Float {
            var waveMinX = anchorX
            for (s in 0..10) {
                val ty = y0 + (y1 - y0) * (s / 10f)
                val wx = evalWaveX(ty)
                if (wx < waveMinX) waveMinX = wx
            }
            val safeLeft = with(density) { 10.dp.toPx() }
            val safeRight = (waveMinX - with(density) { 12.dp.toPx() }).coerceAtLeast(safeLeft)
            val candidates = listOf(
                safeRight,
                ((safeRight + safeLeft) * 0.5f).coerceAtLeast(safeLeft),
                safeLeft
            )
            val bridgeAvoidPx = with(density) { 9.dp.toPx() }
            val waveAvoidPx = with(density) { 6.dp.toPx() }
            val nodeClearStartPx = with(density) { 8.dp.toPx() }
            var bestX = candidates.first()
            var bestPenalty = Float.POSITIVE_INFINITY
            for ((idx, candX) in candidates.withIndex()) {
                var waveCrossings = 0
                var prevWaveDiff: Float? = null
                for (s in 1..12) {
                    val ty = y0 + (y1 - y0) * (s / 12f)
                    if (abs(ty - anchorY) < nodeClearStartPx) continue
                    val px = evalFlatVPortalX(ty, anchorY, anchorX, candX, shoulder, isStart)
                    val diff = px - evalWaveX(ty)
                    if (abs(diff) < waveAvoidPx || (prevWaveDiff != null && prevWaveDiff * diff < 0f)) {
                        waveCrossings++
                    }
                    prevWaveDiff = diff
                }
                var bridgeCrossings = 0
                for (reg in regularVSpans) {
                    val rsy = mapNodeY(reg.startXDp)
                    val rey = mapNodeY(reg.endXDp)
                    if (y1 < rsy || y0 > rey) continue
                    val o0 = maxOf(y0, rsy)
                    val o1 = minOf(y1, rey)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..12) {
                        val ty = o0 + (o1 - o0) * (s / 12f)
                        val px = evalFlatVPortalX(ty, anchorY, anchorX, candX, shoulder, isStart)
                        val rx = evalVerticalSpanArcX(
                            y = ty,
                            sy = rsy,
                            ey = rey,
                            laneIndex = reg.laneIndex,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = regularVLaneStepPx,
                            maxArchPx = maxLeftStarArchPx,
                            baseWaveX = ::evalWaveX
                        )
                        val diff = px - rx
                        val nearOwnNode = abs(ty - anchorY) < with(density) { 6.dp.toPx() } && abs(rx - anchorX) < with(density) { 6.dp.toPx() }
                        if (!nearOwnNode) {
                            if (abs(diff) < bridgeAvoidPx || (prevDiff != null && prevDiff * diff < 0f)) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) bridgeCrossings++
                }
                val portalHits = placedVPortals.count { (py0, py1, px) ->
                    y0 < py1 + with(density) { 8.dp.toPx() } &&
                        py0 < y1 + with(density) { 8.dp.toPx() } &&
                        abs(px - candX) < bridgeAvoidPx
                }
                val penalty = waveCrossings * 50000f + bridgeCrossings * 50000f + portalHits * 12000f + idx * 10f
                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestX = candX
                }
            }
            return bestX
        }

        val resolvedVLongPortals = layout.spanArcs.filter { it.isLongSpan }.mapNotNull { arc ->
            val sy = mapNodeY(arc.startXDp)
            val ey = mapNodeY(arc.endXDp)
            val spanH = ey - sy
            if (spanH < 24f) return@mapNotNull null

            val sx = evalWaveX(sy)
            val ex = evalWaveX(ey)
            val startTailLen = vBasePortalTailPx
                .coerceAtMost(minOf(spanH * 0.25f, nextYGapAfter(sy) * 0.52f))
                .coerceAtLeast(vMinPortalTailPx.coerceAtMost(spanH * 0.30f))
            val endTailLen = vBasePortalTailPx
                .coerceAtMost(minOf(spanH * 0.25f, prevYGapBefore(ey) * 0.52f))
                .coerceAtLeast(vMinPortalTailPx.coerceAtMost(spanH * 0.30f))

            val startShoulder = startTailLen
            val endShoulder = endTailLen

            val startLaneX = pickFlatVPortalLaneX(sy, sy, sy + startTailLen + vPortalFadeTipPx, sx, startShoulder, isStart = true)
            placedVPortals.add(Triple(sy, sy + startTailLen + vPortalFadeTipPx, startLaneX))
            val endLaneX = pickFlatVPortalLaneX(ey, ey - endTailLen - vPortalFadeTipPx, ey, ex, endShoulder, isStart = false)
            placedVPortals.add(Triple(ey - endTailLen - vPortalFadeTipPx, ey, endLaneX))

            ResolvedFlatVLongPortal(
                arc = arc,
                sy = sy,
                sx = sx,
                ey = ey,
                ex = ex,
                startLaneX = startLaneX,
                startTailLen = startTailLen,
                startShoulder = startShoulder,
                endLaneX = endLaneX,
                endTailLen = endTailLen,
                endShoulder = endShoulder,
                fadeTipPx = vPortalFadeTipPx,
                focusedLaneX = with(density) { 10.dp.toPx() }
            )
        }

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

        LaunchedEffect(scrollToXSignal, viewportHeightPx, totalHeightPx, animatedZoom) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (mapNodeY(targetXDp) - viewportHeightPx * 0.42f)
                    .coerceIn(0f, (totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Atmospheric Parallax Backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val parallaxY = -scrollState.value * 0.14f
            val breathShift = (ambientBreath - 0.5f) * 20.dp.toPx()
            val orb1Y = (size.height * 0.22f + parallaxY % (size.height * 1.4f)) + breathShift
            val orb2Y = (size.height * 0.72f + (parallaxY * 0.65f) % (size.height * 1.4f)) - breathShift

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(spineCenterXPx, orb1Y),
                    radius = 190.dp.toPx()
                ),
                radius = 190.dp.toPx(),
                center = Offset(spineCenterXPx, orb1Y)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.76f, orb2Y),
                    radius = 210.dp.toPx()
                ),
                radius = 210.dp.toPx(),
                center = Offset(size.width * 0.76f, orb2Y)
            )

            // Whisper-fine coordinate dot grid
            val dotSpacing = 28.dp.toPx()
            val dotShiftY = (-(scrollState.value * 0.28f)) % dotSpacing
            val dotColor = waveColors.subtleGuideLine.copy(alpha = 0.18f)
            var gy = dotShiftY
            while (gy < size.height) {
                var gx = 16.dp.toPx()
                while (gx < size.width - 12.dp.toPx()) {
                    drawCircle(color = dotColor, radius = 0.9.dp.toPx(), center = Offset(gx, gy))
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
                // 1. Vertical Curve Canvas: Spine Wave, Left-Sky Star Bridges, Dock Filaments, NOW Laser, Sculpted Nodes
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, curveStyle, morphProgress, animatedZoom) {
                            detectTapGestures { tapOffset ->
                                val hitRadius = 30.dp.toPx()
                                val hitNode = layout.nodes.minByOrNull { node ->
                                    val ny = mapNodeY(node.xDp)
                                    val nx = evalWaveX(ny)
                                    hypot(tapOffset.x - nx, tapOffset.y - ny)
                                }
                                if (hitNode != null) {
                                    val ny = mapNodeY(hitNode.xDp)
                                    val nx = evalWaveX(ny)
                                    if (hypot(tapOffset.x - nx, tapOffset.y - ny) <= hitRadius) {
                                        onNodeClick(hitNode.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }
                                }
                                val hitLong = resolvedVLongPortals.firstOrNull { p ->
                                    val hitStart = tapOffset.y in p.sy..(p.sy + p.startTailLen + p.fadeTipPx) &&
                                        abs(tapOffset.x - evalFlatVPortalX(tapOffset.y, p.sy, p.sx, p.startLaneX, p.startShoulder, isStart = true)) <= 16.dp.toPx()
                                    val hitEnd = tapOffset.y in (p.ey - p.endTailLen - p.fadeTipPx)..p.ey &&
                                        abs(tapOffset.x - evalFlatVPortalX(tapOffset.y, p.ey, p.ex, p.endLaneX, p.endShoulder, isStart = false)) <= 16.dp.toPx()
                                    hitStart || hitEnd
                                }
                                if (hitLong != null) {
                                    onNodeFocusToggle(hitLong.arc.taskId)
                                    return@detectTapGestures
                                }
                                val hitRegular = regularVSpans.firstOrNull { arc ->
                                    val sy = mapNodeY(arc.startXDp)
                                    val ey = mapNodeY(arc.endXDp)
                                    if (tapOffset.y in (sy - 10f)..(ey + 10f)) {
                                        val wx = evalVerticalSpanArcX(
                                            y = tapOffset.y,
                                            sy = sy,
                                            ey = ey,
                                            laneIndex = arc.laneIndex,
                                            horizonArchFactor = horizonArchFactor,
                                            laneStepPx = regularVLaneStepPx,
                                            maxArchPx = maxLeftStarArchPx,
                                            baseWaveX = ::evalWaveX
                                        )
                                        abs(tapOffset.x - wx) <= 18.dp.toPx()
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
                    // Base continuous vertical wave curve
                    val basePath = buildVerticalWavePath(0f, size.height, ::evalWaveX)
                    drawPath(
                        path = basePath,
                        color = waveColors.waveGlow.copy(alpha = 0.34f),
                        style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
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
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Horizontal magnetic filaments uniting each vertical wave node cleanly with its right-hand card beak
                    layout.nodes.forEach { node ->
                        val ny = mapNodeY(node.xDp)
                        val nx = evalWaveX(ny)
                        val accent = if (node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val alpha = when {
                            node.isDimmed -> 0.14f
                            node.taskWithDetails.task.isCompleted -> 0.30f
                            else -> 0.88f
                        }
                        val nodeEdgeX = nx + 10.dp.toPx()
                        val beakTipX = cardLeftEdgePx
                        if (beakTipX > nodeEdgeX) {
                            val flareHalf = 3.dp.toPx()
                            val flare = Path().apply {
                                moveTo(beakTipX, ny - flareHalf)
                                lineTo(beakTipX, ny + flareHalf)
                                lineTo(nodeEdgeX, ny + 1.dp.toPx())
                                lineTo(nodeEdgeX, ny - 1.dp.toPx())
                                close()
                            }
                            drawPath(
                                path = flare,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(accent.copy(alpha = 0.62f * alpha), accent.copy(alpha = 0.22f * alpha)),
                                    startX = nodeEdgeX,
                                    endX = beakTipX
                                )
                            )
                            drawLine(
                                color = accent.copy(alpha = 0.88f * alpha),
                                start = Offset(nodeEdgeX, ny),
                                end = Offset(beakTipX, ny),
                                strokeWidth = 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        drawCircle(color = accent.copy(alpha = alpha), radius = 2.2.dp.toPx(), center = Offset(beakTipX, ny))
                    }

                    // Same-event Start -> Deadline curved vertical Star Bridges (regular spans) + flat Long-Span portals!
                    regularVSpans.forEach { arc ->
                        val sy = mapNodeY(arc.startXDp)
                        val ey = mapNodeY(arc.endXDp)
                        drawVerticalSpanArc(
                            arc = arc,
                            sy = sy,
                            ey = ey,
                            isFocused = focusedTaskId == arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            maxArchPx = maxLeftStarArchPx,
                            flowPhase = flowPhase,
                            waveColors = waveColors,
                            baseWaveX = ::evalWaveX
                        )
                    }
                    resolvedVLongPortals.forEach { portal ->
                        drawFlatVerticalLongPortal(
                            portal = portal,
                            isFocused = focusedTaskId == portal.arc.taskId,
                            flowPhase = flowPhase,
                            waveColors = waveColors
                        )
                    }

                    // Horizontal NOW Laser Line + Radar Jewel on the vertical curve
                    val nowX = evalWaveX(nowYPx)
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                waveColors.nowBeaconColor.copy(alpha = 0.60f),
                                waveColors.nowBeaconColor.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(12.dp.toPx(), nowYPx),
                        end = Offset(size.width - 14.dp.toPx(), nowYPx),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f), flowPhase * 28f)
                    )
                    val r1 = (7.dp + 16.dp * pulseProgress).toPx()
                    val r2 = (7.dp + 16.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.42f),
                        radius = r1,
                        center = Offset(nowX, nowYPx),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.24f),
                        radius = r2,
                        center = Offset(nowX, nowYPx),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 6.dp.toPx(), center = Offset(nowX, nowYPx))
                    drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = Offset(nowX, nowYPx))

                    // Sculpted Start Orbs (●) & Faceted Deadline Gems (◆)
                    layout.nodes.forEach { node ->
                        val ny = mapNodeY(node.xDp)
                        val nx = evalWaveX(ny)
                        drawVerticalSculptedNode(
                            node = node,
                            center = Offset(nx, ny),
                            isFocused = focusedTaskId == node.taskWithDetails.task.id,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors
                        )
                    }
                }

                // 2. STRICT Global Zero-Occlusion Vertical Pill Placer:
                //    NEVER overlaps ANY rainbow bridge, wave spine, time node, horizontal dock filament, card, or other pill!
                val allNodePointsPx = layout.nodes.map { node ->
                    val ny = mapNodeY(node.xDp)
                    evalWaveX(ny) to ny
                }
                val allHFilamentsPx = layout.nodes.map { node ->
                    val ny = mapNodeY(node.xDp)
                    val nx = evalWaveX(ny)
                    Triple(ny, nx, cardLeftEdgePx)
                }
                val placedVPillRects = mutableListOf<Rect>()
                val vPillHalfHPx = with(density) { 9.dp.toPx() }
                val vBridgePadPx = with(density) { 6.5.dp.toPx() }
                val vWavePadPx = with(density) { 6.5.dp.toPx() }
                val vNodeAvoidPx = with(density) { 17.dp.toPx() }
                val vFilamentPadYPx = with(density) { 6.dp.toPx() }
                val vMaxRightPx = cardLeftEdgePx - with(density) { 5.dp.toPx() }
                val vMinLeftPx = with(density) { 5.dp.toPx() }
                // Progressive Zoom LOD: fade secondary pills cleanly when zoomed out for overview!
                val vPillLodAlpha = ((animatedZoom - 0.82f) / 0.14f).coerceIn(0f, 1f)

                fun vRectHitsAnyBridge(rect: Rect): Boolean {
                    val x0 = rect.left - vBridgePadPx
                    val x1 = rect.right + vBridgePadPx
                    val y0 = rect.top - vBridgePadPx
                    val y1 = rect.bottom + vBridgePadPx
                    for (reg in regularVSpans) {
                        val rsy = mapNodeY(reg.startXDp)
                        val rey = mapNodeY(reg.endXDp)
                        if (y1 < rsy || y0 > rey) continue
                        val s0 = maxOf(y0, rsy)
                        val s1 = minOf(y1, rey)
                        for (s in 0..8) {
                            val ty = s0 + (s1 - s0) * (s / 8f)
                            val rx = evalVerticalSpanArcX(
                                y = ty,
                                sy = rsy,
                                ey = rey,
                                laneIndex = reg.laneIndex,
                                horizonArchFactor = horizonArchFactor,
                                laneStepPx = regularVLaneStepPx,
                                maxArchPx = maxLeftStarArchPx,
                                baseWaveX = ::evalWaveX
                            )
                            if (rx in x0..x1) return true
                        }
                    }
                    for (p in resolvedVLongPortals) {
                        val sEnd = p.sy + p.startTailLen + p.fadeTipPx
                        if (y1 >= p.sy && y0 <= sEnd) {
                            val s0 = maxOf(y0, p.sy)
                            val s1 = minOf(y1, sEnd)
                            for (s in 0..6) {
                                val ty = s0 + (s1 - s0) * (s / 6f)
                                val px = evalFlatVPortalX(ty, p.sy, p.sx, p.startLaneX, p.startShoulder, isStart = true)
                                if (px in x0..x1) return true
                            }
                        }
                        val eStart = p.ey - p.endTailLen - p.fadeTipPx
                        if (y1 >= eStart && y0 <= p.ey) {
                            val s0 = maxOf(y0, eStart)
                            val s1 = minOf(y1, p.ey)
                            for (s in 0..6) {
                                val ty = s0 + (s1 - s0) * (s / 6f)
                                val px = evalFlatVPortalX(ty, p.ey, p.ex, p.endLaneX, p.endShoulder, isStart = false)
                                if (px in x0..x1) return true
                            }
                        }
                    }
                    return false
                }

                fun vRectHitsWave(rect: Rect): Boolean {
                    val x0 = rect.left - vWavePadPx
                    val x1 = rect.right + vWavePadPx
                    for (s in 0..6) {
                        val wy = rect.top + (rect.bottom - rect.top) * (s / 6f)
                        if (evalWaveX(wy) in x0..x1) return true
                    }
                    return false
                }

                fun vRectHitsNodes(rect: Rect): Boolean {
                    val x0 = rect.left - vNodeAvoidPx
                    val x1 = rect.right + vNodeAvoidPx
                    val y0 = rect.top - vNodeAvoidPx
                    val y1 = rect.bottom + vNodeAvoidPx
                    return allNodePointsPx.any { (nx, ny) -> nx in x0..x1 && ny in y0..y1 }
                }

                fun vRectHitsFilament(rect: Rect): Boolean {
                    val y0 = rect.top - vFilamentPadYPx
                    val y1 = rect.bottom + vFilamentPadYPx
                    return allHFilamentsPx.any { (fy, fx0, fx1) ->
                        fy in y0..y1 && rect.right > fx0 && rect.left < fx1
                    }
                }

                fun vRectHitsPills(rect: Rect): Boolean {
                    val pad = with(density) { 4.dp.toPx() }
                    return placedVPillRects.any { r ->
                        rect.left - pad < r.right && rect.right + pad > r.left &&
                            rect.top - pad < r.bottom && rect.bottom + pad > r.top
                    }
                }

                fun pickZeroOcclusionVPill(
                    candidates: List<Offset>,
                    halfWidthPx: Float,
                    anchorPoint: Offset
                ): Offset? {
                    var bestPos: Offset? = null
                    var bestDist = Float.POSITIVE_INFINITY
                    val minCx = vMinLeftPx + halfWidthPx
                    val maxCx = vMaxRightPx - halfWidthPx
                    if (minCx >= maxCx) return null
                    for (pt in candidates) {
                        if (pt.x < minCx - 2f || pt.x > maxCx + 2f) continue
                        val cx = pt.x.coerceIn(minCx, maxCx)
                        val cy = pt.y.coerceIn(vPillHalfHPx + 6f, totalHeightPx - vPillHalfHPx - 6f)
                        val rect = Rect(cx - halfWidthPx, cy - vPillHalfHPx, cx + halfWidthPx, cy + vPillHalfHPx)
                        if (vRectHitsAnyBridge(rect)) continue
                        if (vRectHitsNodes(rect)) continue
                        if (vRectHitsWave(rect)) continue
                        if (vRectHitsFilament(rect)) continue
                        if (vRectHitsPills(rect)) continue
                        val dist = hypot(cx - anchorPoint.x, cy - anchorPoint.y)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestPos = Offset(cx, cy)
                        }
                    }
                    if (bestPos != null) {
                        placedVPillRects.add(
                            Rect(
                                bestPos.x - halfWidthPx,
                                bestPos.y - vPillHalfHPx,
                                bestPos.x + halfWidthPx,
                                bestPos.y + vPillHalfHPx
                            )
                        )
                    }
                    return bestPos
                }

                // 2A. Vertical Long-Span Portal Chips — hug CLOSE to Start / Deadline time nodes with STRICT zero occlusion!
                resolvedVLongPortals.forEach { portal ->
                    val arc = portal.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLodAlpha = if (isTaskFocused) 1f else vPillLodAlpha
                    if (effectiveLodAlpha < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)

                    val startLabel = "跨$durationText ↓"
                    val startHalfW = with(density) { ((startLabel.length * 6.2f + 12f) * 0.5f).coerceIn(24f, 44f).dp.toPx() }
                    val startTipY = portal.sy + portal.startTailLen + portal.fadeTipPx
                    val startXs = listOf(
                        portal.startLaneX + with(density) { 10.dp.toPx() } + startHalfW,
                        vMaxRightPx - startHalfW - with(density) { 2.dp.toPx() },
                        vMinLeftPx + startHalfW + with(density) { 2.dp.toPx() },
                        portal.sx - with(density) { 14.dp.toPx() } - startHalfW
                    )
                    val startCandidates = buildList {
                        for (dyDp in listOf(22f, 34f, 46f, 60f, -22f)) {
                            val cy = portal.sy + with(density) { dyDp.dp.toPx() }
                            for (cx in startXs) add(Offset(cx, cy))
                        }
                        add(Offset(portal.startLaneX + startHalfW, startTipY + with(density) { 14.dp.toPx() }))
                    }
                    val startPos = pickZeroOcclusionVPill(
                        candidates = startCandidates,
                        halfWidthPx = startHalfW,
                        anchorPoint = Offset(portal.sx, portal.sy + with(density) { 18.dp.toPx() })
                    )

                    if (startPos != null) {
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
                                        x = (startPos.x - startHalfW).roundToInt(),
                                        y = (startPos.y - vPillHalfHPx).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = startLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    val endLabel = "↑ 跳起点"
                    val endHalfW = with(density) { 26.dp.toPx() }
                    val endTipY = portal.ey - portal.endTailLen - portal.fadeTipPx
                    val endXs = listOf(
                        portal.endLaneX + with(density) { 10.dp.toPx() } + endHalfW,
                        vMaxRightPx - endHalfW - with(density) { 2.dp.toPx() },
                        vMinLeftPx + endHalfW + with(density) { 2.dp.toPx() },
                        portal.ex - with(density) { 14.dp.toPx() } - endHalfW
                    )
                    val endCandidates = buildList {
                        for (dyDp in listOf(22f, 34f, 46f, 60f, -22f)) {
                            val cy = portal.ey - with(density) { dyDp.dp.toPx() }
                            for (cx in endXs) add(Offset(cx, cy))
                        }
                        add(Offset(portal.endLaneX + endHalfW, endTipY - with(density) { 14.dp.toPx() }))
                    }
                    val endPos = pickZeroOcclusionVPill(
                        candidates = endCandidates,
                        halfWidthPx = endHalfW,
                        anchorPoint = Offset(portal.ex, portal.ey - with(density) { 18.dp.toPx() })
                    )

                    if (endPos != null) {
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
                                        x = (endPos.x - endHalfW).roundToInt(),
                                        y = (endPos.y - vPillHalfHPx).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = endLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    if (focusedTaskId == arc.taskId) {
                        val stepPx = with(density) { 360.dp.toPx() }
                        val minEdgeClearPx = with(density) { 170.dp.toPx() }
                        val checkText = "${arc.taskWithDetails.task.title.take(5)} · ${(arc.progressFraction * 100).toInt()}%"
                        val checkHalfW = with(density) { 34.dp.toPx() }
                        val checkpoints = buildList {
                            var cursorY = portal.sy + maxOf(stepPx, minEdgeClearPx)
                            while (cursorY < portal.ey - minEdgeClearPx) {
                                val pos = pickZeroOcclusionVPill(
                                    candidates = listOf(
                                        Offset(portal.focusedLaneX + with(density) { 12.dp.toPx() } + checkHalfW, cursorY),
                                        Offset(vMaxRightPx - checkHalfW - with(density) { 2.dp.toPx() }, cursorY)
                                    ),
                                    halfWidthPx = checkHalfW,
                                    anchorPoint = Offset(portal.focusedLaneX, cursorY)
                                )
                                if (pos != null) add(pos)
                                cursorY += stepPx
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
                                        y = (fixedY - vPillHalfHPx).roundToInt()
                                    )
                                }
                            ) {
                                Text(
                                    text = checkText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = catColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                }

                // 2B. Regular Vertical Duration Badges — cleanly beside MIDDLE of its curved bridge with STRICT zero occlusion!
                regularVSpans.forEach { arc ->
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLodAlpha = if (isTaskFocused) 1f else vPillLodAlpha
                    if (effectiveLodAlpha < 0.05f) return@forEach
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val sy = mapNodeY(arc.startXDp)
                    val ey = mapNodeY(arc.endXDp)
                    if (ey - sy < with(density) { 64.dp.toPx() }) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)
                    val halfW = with(density) { ((durationText.length * 6.2f + 12f) * 0.5f).coerceIn(18f, 36f).dp.toPx() }
                    val midY = (sy + ey) * 0.5f
                    val midArcX = evalVerticalSpanArcX(
                        y = midY,
                        sy = sy,
                        ey = ey,
                        laneIndex = arc.laneIndex,
                        horizonArchFactor = horizonArchFactor,
                        laneStepPx = regularVLaneStepPx,
                        maxArchPx = maxLeftStarArchPx,
                        baseWaveX = ::evalWaveX
                    )
                    val candidates = buildList {
                        for (t in listOf(0.50f, 0.44f, 0.56f, 0.38f, 0.62f, 0.32f, 0.68f)) {
                            val cy = sy + (ey - sy) * t
                            var minX = Float.POSITIVE_INFINITY
                            var maxX = Float.NEGATIVE_INFINITY
                            for (k in 0..4) {
                                val sampleY = (cy - vPillHalfHPx + (2f * vPillHalfHPx) * (k / 4f)).coerceIn(sy, ey)
                                val ax = evalVerticalSpanArcX(
                                    y = sampleY,
                                    sy = sy,
                                    ey = ey,
                                    laneIndex = arc.laneIndex,
                                    horizonArchFactor = horizonArchFactor,
                                    laneStepPx = regularVLaneStepPx,
                                    maxArchPx = maxLeftStarArchPx,
                                    baseWaveX = ::evalWaveX
                                )
                                if (ax < minX) minX = ax
                                if (ax > maxX) maxX = ax
                            }
                            for (gapDp in listOf(8f, 14f)) {
                                val gap = with(density) { gapDp.dp.toPx() }
                                add(Offset(maxX + gap + halfW, cy))
                                add(Offset(minX - gap - halfW, cy))
                            }
                            add(Offset(vMaxRightPx - halfW - with(density) { 2.dp.toPx() }, cy))
                        }
                    }
                    val badgePos = pickZeroOcclusionVPill(
                        candidates = candidates,
                        halfWidthPx = halfW,
                        anchorPoint = Offset(midArcX, midY)
                    ) ?: return@forEach

                    Surface(
                        onClick = { onNodeFocusToggle(arc.taskId) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                        border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.68f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .alpha((if (arc.isDimmed) 0.32f else 1f) * effectiveLodAlpha)
                            .offset {
                                IntOffset(
                                    x = (badgePos.x - halfW).roundToInt(),
                                    y = (badgePos.y - vPillHalfHPx).roundToInt()
                                )
                            }
                    ) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }

                // 3. Day Divider Pills tucked cleanly above each day's first card
                layout.dayMarkers.forEach { marker ->
                    val markerYPx = mapNodeY(marker.xDp) - cardHeightPx * 0.5f - with(density) { 24.dp.toPx() }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (marker.isToday) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            waveColors.cardSurface.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(
                            width = 0.8.dp,
                            color = if (marker.isToday) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                waveColors.cardBorder.copy(alpha = 0.75f)
                            }
                        ),
                        modifier = Modifier.offset {
                            IntOffset(
                                x = (cardLeftEdgePx + with(density) { V_BEAK_WIDTH_DP.toPx() }).roundToInt(),
                                y = markerYPx.roundToInt().coerceAtLeast(6)
                            )
                        }
                    ) {
                        Text(
                            text = marker.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (marker.isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (marker.isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.5.dp)
                        )
                    }
                }

                // 4. Compact NOW Pill cleanly anchored at the right edge of the horizontal NOW beam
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
                            x = (viewportWidthPx - with(density) { 86.dp.toPx() }).roundToInt().coerceAtLeast(10),
                            y = (nowYPx - with(density) { 10.dp.toPx() }).roundToInt().coerceAtLeast(4)
                        )
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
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
                                fontSize = 9.5.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // 5. Spacious Portrait Editorial Cards on the right column (with left-pointing docking beaks!)
                layout.nodes.forEach { node ->
                    val ny = mapNodeY(node.xDp)
                    val cardTopPx = (ny - cardHeightPx * 0.5f).coerceAtLeast(with(density) { 28.dp.toPx() })

                    VerticalEditorialNodeCard(
                        node = node,
                        nowMillis = nowMillis,
                        isCompact = animatedZoom < 0.78f,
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
                            .height(cardHeightDp)
                    )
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
                .padding(end = 14.dp, bottom = 10.dp)
        )
    }
}

private fun evalVerticalSpanArcX(
    y: Float,
    sy: Float,
    ey: Float,
    laneIndex: Int,
    horizonArchFactor: Float,
    laneStepPx: Float,
    maxArchPx: Float,
    baseWaveX: (Float) -> Float
): Float {
    val baseX = baseWaveX(y)
    val laneOffset = if (laneIndex <= 0) 0f else -laneIndex * laneStepPx
    if (horizonArchFactor <= 0.001f || ey - sy <= 1f) {
        return baseX + laneOffset
    }
    val t = ((y - sy) / (ey - sy)).coerceIn(0f, 1f)
    val sx = baseWaveX(sy)
    val ex = baseWaveX(ey)
    val straightX = sx + (ex - sx) * t
    val laneFactor = when (laneIndex) {
        0 -> 1.0f
        1 -> 0.74f
        else -> 0.52f
    }
    // ONE single pure smooth left-sky rainbow arch peak in 星桥轨 (zero wave ripples!)
    val singlePeakX = straightX - sin(PI * t).toFloat() * maxArchPx * laneFactor
    return (baseX + laneOffset) * (1f - horizonArchFactor) + singlePeakX * horizonArchFactor
}

private fun buildVerticalWavePath(
    startY: Float,
    endY: Float,
    evalX: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startY, endY)
    val safeEnd = maxOf(startY, endY)
    val step = 5f
    var y = safeStart
    path.moveTo(evalX(y), y)
    while (y < safeEnd) {
        y = (y + step).coerceAtMost(safeEnd)
        path.lineTo(evalX(y), y)
    }
    return path
}

private data class ResolvedFlatVLongPortal(
    val arc: WaveSpanArcLayout,
    val sy: Float,
    val sx: Float,
    val ey: Float,
    val ex: Float,
    val startLaneX: Float,
    val startTailLen: Float,
    val startShoulder: Float,
    val endLaneX: Float,
    val endTailLen: Float,
    val endShoulder: Float,
    val fadeTipPx: Float,
    val focusedLaneX: Float
)

private fun evalFlatVShoulderX(dyNorm: Float, anchorX: Float, laneX: Float): Float {
    val t = dyNorm.coerceIn(0f, 1f)
    val arch = sin(PI * 0.5 * t).toFloat()
    return anchorX + (laneX - anchorX) * arch
}

private fun evalFlatVPortalX(
    y: Float,
    anchorY: Float,
    anchorX: Float,
    laneX: Float,
    shoulder: Float,
    isStart: Boolean
): Float {
    val dy = if (isStart) (y - anchorY) else (anchorY - y)
    if (dy <= 0f) return anchorX
    val safeShoulder = shoulder.coerceAtLeast(1f)
    return if (dy < safeShoulder) {
        evalFlatVShoulderX(dy / safeShoulder, anchorX, laneX)
    } else {
        laneX
    }
}

private fun DrawScope.drawFlatVerticalLongPortal(
    portal: ResolvedFlatVLongPortal,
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

    // 1. Outgoing concise quarter-arch vertical rainbow bridge from Start node (smooth natural arch, zero sharp bend!)
    val startEndY = portal.sy + portal.startTailLen
    val launchPath = buildVerticalWavePath(portal.sy, startEndY) { y ->
        evalFlatVPortalX(y, portal.sy, portal.sx, portal.startLaneX, portal.startShoulder, isStart = true)
    }
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.28f * baseAlpha),
                categoryColor.copy(alpha = 0.22f * baseAlpha),
                Color.Transparent
            ),
            startY = portal.sy,
            endY = startEndY
        ),
        style = Stroke(width = 11.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = baseAlpha),
                categoryColor.copy(alpha = 0.94f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.52f * baseAlpha)
            ),
            startY = portal.sy,
            endY = startEndY
        ),
        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.36f * baseAlpha), Color.Transparent),
            startY = portal.sy,
            endY = startEndY
        ),
        style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(waveColors.deadlineNodeColor.copy(alpha = 0.46f * baseAlpha), Color.Transparent),
            startY = startEndY,
            endY = startEndY + portal.fadeTipPx
        ),
        start = Offset(portal.startLaneX, startEndY),
        end = Offset(portal.startLaneX, startEndY + portal.fadeTipPx),
        strokeWidth = 2.8.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), -flowPhase * 24f)
    )

    // 2. Incoming concise quarter-arch vertical rainbow bridge arriving at Deadline node (smooth natural arch, zero sharp bend!)
    val endStartY = portal.ey - portal.endTailLen
    val landPath = buildVerticalWavePath(endStartY, portal.ey) { y ->
        evalFlatVPortalX(y, portal.ey, portal.ex, portal.endLaneX, portal.endShoulder, isStart = false)
    }
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                categoryColor.copy(alpha = 0.22f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.30f * baseAlpha)
            ),
            startY = endStartY,
            endY = portal.ey
        ),
        style = Stroke(width = 11.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.52f * baseAlpha),
                categoryColor.copy(alpha = 0.94f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
            ),
            startY = endStartY,
            endY = portal.ey
        ),
        style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.36f * baseAlpha)),
            startY = endStartY,
            endY = portal.ey
        ),
        style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, waveColors.startNodeColor.copy(alpha = 0.46f * baseAlpha)),
            startY = endStartY - portal.fadeTipPx,
            endY = endStartY
        ),
        start = Offset(portal.endLaneX, endStartY - portal.fadeTipPx),
        end = Offset(portal.endLaneX, endStartY),
        strokeWidth = 2.8.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), -flowPhase * 24f)
    )

    if (arc.isInProgress && !arc.isDimmed) {
        val launchY = portal.sy + portal.startTailLen * (flowPhase * 0.90f)
        val launchX = evalFlatVPortalX(launchY, portal.sy, portal.sx, portal.startLaneX, portal.startShoulder, isStart = true)
        drawCircle(color = categoryColor.copy(alpha = 0.52f), radius = 4.5.dp.toPx(), center = Offset(launchX, launchY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.1.dp.toPx(), center = Offset(launchX, launchY))

        val landY = portal.ey - portal.endTailLen * ((1f - flowPhase) * 0.90f)
        val landX = evalFlatVPortalX(landY, portal.ey, portal.ex, portal.endLaneX, portal.endShoulder, isStart = false)
        drawCircle(color = categoryColor.copy(alpha = 0.52f), radius = 4.5.dp.toPx(), center = Offset(landX, landY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.1.dp.toPx(), center = Offset(landX, landY))
    }

    if (isFocused) {
        val focusedShoulder = minOf((portal.ey - portal.sy) * 0.14f, 24.dp.toPx())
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
            color = categoryColor.copy(alpha = 0.20f),
            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bridgePath,
            brush = Brush.verticalGradient(
                colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
                startY = portal.sy,
                endY = portal.ey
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

private fun DrawScope.drawVerticalSpanArc(
    arc: WaveSpanArcLayout,
    sy: Float,
    ey: Float,
    isFocused: Boolean,
    horizonArchFactor: Float,
    maxArchPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveX: (Float) -> Float
) {
    if (ey - sy < 2f) return
    val laneStepPx = 8.dp.toPx()
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.38f
        else -> 1f
    }

    fun arcX(y: Float) = evalVerticalSpanArcX(
        y = y,
        sy = sy,
        ey = ey,
        laneIndex = arc.laneIndex,
        horizonArchFactor = horizonArchFactor,
        laneStepPx = laneStepPx,
        maxArchPx = maxArchPx,
        baseWaveX = baseWaveX
    )

    val fullPath = buildVerticalWavePath(sy, ey, ::arcX)
    val arcBrush = Brush.verticalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = baseAlpha),
            categoryColor.copy(alpha = baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
        ),
        startY = sy,
        endY = ey
    )

    if (arc.isInProgress && !arc.isDimmed) {
        drawPath(
            path = fullPath,
            color = categoryColor.copy(alpha = 0.28f),
            style = Stroke(
                width = if (isFocused) 5.5.dp.toPx() else 4.2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        )
        val progressEndY = sy + (ey - sy) * arc.progressFraction.coerceIn(0.06f, 1f)
        val elapsedPath = buildVerticalWavePath(sy, progressEndY, ::arcX)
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
            val beadY = sy + (progressEndY - sy) * phase
            val beadX = arcX(beadY)
            drawCircle(color = categoryColor.copy(alpha = 0.52f), radius = 5.5.dp.toPx(), center = Offset(beadX, beadY))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.5.dp.toPx(), center = Offset(beadX, beadY))
        }
    } else {
        drawPath(
            path = fullPath,
            color = categoryColor.copy(alpha = (if (isFocused) 0.40f else 0.20f) * baseAlpha),
            style = Stroke(width = if (isFocused) 17.dp.toPx() else 12.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = fullPath,
            brush = arcBrush,
            style = Stroke(width = if (isFocused) 6.dp.toPx() else 4.8.dp.toPx(), cap = StrokeCap.Round)
        )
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
                    colors = listOf(coreColor.copy(alpha = 0.32f * alpha), Color.Transparent),
                    center = center,
                    radius = 20.dp.toPx()
                ),
                radius = 20.dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawCircle(
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.52f),
                    radius = (10.dp + 14.dp * pulseProgress).toPx(),
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
            val outerR = if (isFocused) 13.dp.toPx() else 10.5.dp.toPx()
            val innerR = if (isFocused) 9.4.dp.toPx() else 7.8.dp.toPx()
            drawCircle(color = waveColors.cardSurface.copy(alpha = alpha), radius = outerR, center = center)
            drawCircle(color = categoryColor.copy(alpha = 0.92f * alpha), radius = outerR, center = center, style = Stroke(width = 2.dp.toPx()))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.42f * alpha), coreColor.copy(alpha = alpha)),
                    center = Offset(center.x - innerR * 0.3f, center.y - innerR * 0.3f),
                    radius = innerR * 1.35f
                ),
                radius = innerR,
                center = center
            )
            val tri = 3.3.dp.toPx()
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
                    colors = listOf(coreColor.copy(alpha = 0.34f * alpha), Color.Transparent),
                    center = center,
                    radius = 22.dp.toPx()
                ),
                radius = 22.dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawPath(
                    path = vDiamondPath(center, (11.dp + 15.dp * pulseProgress).toPx()),
                    color = coreColor.copy(alpha = (1f - pulseProgress) * 0.55f),
                    style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerHalf = if (isFocused) 14.dp.toPx() else 11.8.dp.toPx()
            val innerHalf = if (isFocused) 10.2.dp.toPx() else 8.6.dp.toPx()
            drawPath(path = vDiamondPath(center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(
                path = vDiamondPath(center, outerHalf),
                color = categoryColor.copy(alpha = 0.92f * alpha),
                style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = vDiamondPath(center, innerHalf),
                brush = Brush.linearGradient(
                    colors = listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerHalf),
                    end = Offset(center.x, center.y + innerHalf)
                )
            )
            drawPath(path = vDiamondPath(center, 2.5.dp.toPx()), color = Color.White.copy(alpha = alpha))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalEditorialNodeCard(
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
        label = "v_card_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            node.isDimmed -> 0.24f
            task.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(220),
        label = "v_card_alpha"
    )
    val checkFillColor by animateColorAsState(
        targetValue = if (task.isCompleted) waveColors.startNodeColor else Color.Transparent,
        animationSpec = tween(220),
        label = "v_check_fill"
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
                val beakW = V_BEAK_WIDTH_DP.toPx()
                val bodyLeft = beakW
                val radius = 16.dp.toPx()
                val path = buildLeftBeakSpeechPath(
                    bodyLeft = bodyLeft,
                    width = size.width,
                    height = size.height,
                    cornerRadius = radius,
                    beakTipY = size.height * 0.5f,
                    beakHalfHeight = 10.dp.toPx()
                )
                drawPath(
                    path = path,
                    color = categoryColor.copy(alpha = if (isFocused) 0.24f else 0.08f),
                    style = Stroke(width = if (isFocused) 7.dp.toPx() else 4.dp.toPx())
                )
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(waveColors.cardSurface, tintMix),
                        start = Offset(bodyLeft, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
                drawPath(
                    path = path,
                    color = borderColor,
                    style = Stroke(width = if (isFocused) 1.6.dp.toPx() else 1.dp.toPx(), join = StrokeJoin.Round)
                )
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = V_BEAK_WIDTH_DP + 12.dp,
                end = 11.dp,
                top = if (isCompact) 7.dp else 10.dp,
                bottom = if (isCompact) 7.dp else 10.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Clock + semantic glyph + category + check box
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Canvas(modifier = Modifier.size(7.dp)) {
                        if (isStart) drawCircle(color = typeAccent)
                        else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = timeClockOnly,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    Text(
                        text = node.nodeType.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = typeAccent.copy(alpha = 0.82f),
                        fontWeight = FontWeight.SemiBold
                    )
                    if (node.isPaired) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = categoryColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (category != null) {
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
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    onClick = onToggleComplete,
                    shape = RoundedCornerShape(7.dp),
                    color = checkFillColor,
                    border = BorderStroke(
                        width = 1.4.dp,
                        color = if (task.isCompleted) waveColors.startNodeColor else categoryColor.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.size(21.dp)
                ) {
                    if (task.isCompleted) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已完成",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            // Middle: Full Portrait Title + optional brief note preview
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp, lineHeight = 18.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (isCompact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                if (!isCompact && task.notes.isNotBlank() && node.taskWithDetails.totalSubtaskCount == 0) {
                    Text(
                        text = task.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Bottom Row: Live Countdown + inline subtask mini-bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelSmall,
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = {
                                node.taskWithDetails.completedSubtaskCount.toFloat() /
                                    node.taskWithDetails.totalSubtaskCount.coerceAtLeast(1).toFloat()
                            },
                            color = categoryColor,
                            trackColor = categoryColor.copy(alpha = 0.18f),
                            modifier = Modifier
                                .width(34.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Text(
                            text = "${node.taskWithDetails.completedSubtaskCount}/${node.taskWithDetails.totalSubtaskCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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
        // Left edge going UP with smooth outward left-pointing curved beak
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
