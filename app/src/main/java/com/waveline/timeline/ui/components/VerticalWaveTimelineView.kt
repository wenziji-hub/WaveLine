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
                                val hitArc = layout.spanArcs.firstOrNull { arc ->
                                    val sy = mapNodeY(arc.startXDp)
                                    val ey = mapNodeY(arc.endXDp)
                                    if (arc.isLongSpan) {
                                        val tailLen = (156f * animatedZoom.coerceIn(0.85f, 1.35f)).dp.toPx()
                                            .coerceAtMost((ey - sy) * 0.44f)
                                        val hitStart = tapOffset.y in sy..(sy + tailLen) && abs(
                                            tapOffset.x - evalVerticalLongSpanPortalX(
                                                t = (tapOffset.y - sy) / tailLen.coerceAtLeast(1f),
                                                anchorX = evalWaveX(sy),
                                                spineCenterX = spineCenterXPx,
                                                maxArchPx = maxLeftStarArchPx,
                                                laneIndex = arc.laneIndex,
                                                densityPx = density.density
                                            )
                                        ) <= 20.dp.toPx()
                                        val hitEnd = tapOffset.y in (ey - tailLen)..ey && abs(
                                            tapOffset.x - evalVerticalLongSpanPortalX(
                                                t = (ey - tapOffset.y) / tailLen.coerceAtLeast(1f),
                                                anchorX = evalWaveX(ey),
                                                spineCenterX = spineCenterXPx,
                                                maxArchPx = maxLeftStarArchPx,
                                                laneIndex = arc.laneIndex,
                                                densityPx = density.density
                                            )
                                        ) <= 20.dp.toPx()
                                        hitStart || hitEnd
                                    } else if (tapOffset.y in (sy - 10f)..(ey + 10f)) {
                                        val wx = evalVerticalSpanArcX(
                                            y = tapOffset.y,
                                            sy = sy,
                                            ey = ey,
                                            laneIndex = arc.laneIndex,
                                            horizonArchFactor = horizonArchFactor,
                                            laneStepPx = 8.dp.toPx(),
                                            maxArchPx = maxLeftStarArchPx,
                                            baseWaveX = ::evalWaveX
                                        )
                                        abs(tapOffset.x - wx) <= 18.dp.toPx()
                                    } else false
                                }
                                if (hitArc != null) {
                                    onNodeFocusToggle(hitArc.taskId)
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

                    // Same-event Start -> Deadline glowing vertical span arcs, Left-Sky Star Bridges, & Long-Span Portals!
                    layout.spanArcs.forEach { arc ->
                        val sy = mapNodeY(arc.startXDp)
                        val ey = mapNodeY(arc.endXDp)
                        val isFocused = focusedTaskId == arc.taskId
                        if (arc.isLongSpan) {
                            drawVerticalLongSpanPortal(
                                arc = arc,
                                sy = sy,
                                ey = ey,
                                spineCenterX = spineCenterXPx,
                                zoomScale = animatedZoom,
                                isFocused = isFocused,
                                maxArchPx = maxLeftStarArchPx,
                                flowPhase = flowPhase,
                                waveColors = waveColors,
                                baseWaveX = ::evalWaveX
                            )
                        } else {
                            drawVerticalSpanArc(
                                arc = arc,
                                sy = sy,
                                ey = ey,
                                isFocused = isFocused,
                                horizonArchFactor = horizonArchFactor,
                                maxArchPx = maxLeftStarArchPx,
                                flowPhase = flowPhase,
                                waveColors = waveColors,
                                baseWaveX = ::evalWaveX
                            )
                        }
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

                // 2. Floating Duration Badges on Left-Sky Star Bridges / Vertical Span Arcs
                val allNodePointsPx = layout.nodes.map { node ->
                    val ny = mapNodeY(node.xDp)
                    evalWaveX(ny) to ny
                }
                layout.spanArcs.forEach { arc ->
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val sy = mapNodeY(arc.startXDp)
                    val ey = mapNodeY(arc.endXDp)
                    if (ey - sy < with(density) { 64.dp.toPx() }) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)

                    if (arc.isLongSpan) {
                        val tailLenPx = with(density) { (156f * animatedZoom.coerceIn(0.85f, 1.35f)).dp.toPx() }
                            .coerceAtMost((ey - sy) * 0.44f)
                        val startAnchorX = evalWaveX(sy)
                        val endAnchorX = evalWaveX(ey)
                        val chipClearRightPx = with(density) { 12.dp.toPx() }
                        val maxStartChipLeftPx = (cardLeftEdgePx - with(density) { 78.dp.toPx() })
                            .coerceAtLeast(with(density) { 8.dp.toPx() })
                        val maxEndChipLeftPx = (cardLeftEdgePx - with(density) { 64.dp.toPx() })
                            .coerceAtLeast(with(density) { 8.dp.toPx() })

                        fun pickVerticalPortalOffset(
                            anchorY: Float,
                            dirSign: Float,
                            anchorX: Float,
                            maxChipLeftPx: Float
                        ): Offset {
                            val candidates = listOf(0.54f, 0.68f, 0.40f, 0.80f)
                            var best = Offset(with(density) { 18.dp.toPx() }, anchorY + dirSign * tailLenPx * 0.54f)
                            var bestScore = Float.NEGATIVE_INFINITY
                            for (t in candidates) {
                                val py = anchorY + dirSign * tailLenPx * t
                                val arcX = evalVerticalLongSpanPortalX(
                                    t = t,
                                    anchorX = anchorX,
                                    spineCenterX = spineCenterXPx,
                                    maxArchPx = maxLeftStarArchPx,
                                    laneIndex = arc.laneIndex,
                                    densityPx = density.density
                                )
                                // Place chip strictly to the RIGHT of the left-sky rainbow curve, clear of both curve and cards!
                                val chipLeftX = (arcX + chipClearRightPx)
                                    .coerceIn(with(density) { 8.dp.toPx() }, maxChipLeftPx)
                                val minNodeDist = allNodePointsPx.minOfOrNull { (nx, ny) ->
                                    hypot(nx - (chipLeftX + with(density) { 26.dp.toPx() }), ny - py)
                                } ?: 999f
                                val arcGap = (chipLeftX - arcX).coerceAtLeast(0f)
                                val score = minNodeDist + arcGap * 2.2f
                                if (score > bestScore) {
                                    bestScore = score
                                    best = Offset(chipLeftX, py)
                                }
                            }
                            return best
                        }

                        val startPortalPos = pickVerticalPortalOffset(
                            anchorY = sy,
                            dirSign = 1f,
                            anchorX = startAnchorX,
                            maxChipLeftPx = maxStartChipLeftPx
                        )

                        Surface(
                            onClick = { onJumpToNode(arc.endXDp, arc.taskId) },
                            shape = RoundedCornerShape(999.dp),
                            color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.72f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .alpha(if (arc.isDimmed) 0.30f else 1f)
                                .offset {
                                    IntOffset(
                                        x = startPortalPos.x.roundToInt(),
                                        y = (startPortalPos.y - with(density) { 9.dp.toPx() }).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = "跨$durationText ↓",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }

                        val endPortalPos = pickVerticalPortalOffset(
                            anchorY = ey,
                            dirSign = -1f,
                            anchorX = endAnchorX,
                            maxChipLeftPx = maxEndChipLeftPx
                        )

                        Surface(
                            onClick = { onJumpToNode(arc.startXDp, arc.taskId) },
                            shape = RoundedCornerShape(999.dp),
                            color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                            border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.72f)),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .alpha(if (arc.isDimmed) 0.30f else 1f)
                                .offset {
                                    IntOffset(
                                        x = endPortalPos.x.roundToInt(),
                                        y = (endPortalPos.y - with(density) { 9.dp.toPx() }).roundToInt()
                                    )
                                }
                        ) {
                            Text(
                                text = "↑ 跳起点",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                            )
                        }

                        // Immutable focused checkpoint badges (zero closure-capture stacking, clear of bridge & cards!)
                        if (focusedTaskId == arc.taskId) {
                            val stepPx = with(density) { 360.dp.toPx() }
                            val minEdgeClearPx = (tailLenPx + with(density) { 48.dp.toPx() })
                                .coerceAtLeast(with(density) { 190.dp.toPx() })
                            val minNodeAvoidPx = with(density) { 54.dp.toPx() }
                            val checkpoints = buildList {
                                var cursorY = sy + maxOf(stepPx, minEdgeClearPx)
                                while (cursorY < ey - minEdgeClearPx) {
                                    val t = ((cursorY - sy) / (ey - sy)).coerceIn(0f, 1f)
                                    val bridgeX = (evalWaveX(cursorY) - sin(PI * t).toFloat() * maxLeftStarArchPx * 0.85f)
                                        .coerceAtLeast(with(density) { 8.dp.toPx() })
                                    val chipLeftX = (bridgeX + with(density) { 12.dp.toPx() })
                                        .coerceIn(with(density) { 8.dp.toPx() }, maxStartChipLeftPx)
                                    val tooClose = allNodePointsPx.any { (nx, ny) ->
                                        hypot(nx - (chipLeftX + with(density) { 28.dp.toPx() }), ny - cursorY) < minNodeAvoidPx
                                    }
                                    if (!tooClose) {
                                        add(Offset(chipLeftX, cursorY))
                                    }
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
                                            x = fixedX.roundToInt(),
                                            y = (fixedY - with(density) { 9.dp.toPx() }).roundToInt()
                                        )
                                    }
                                ) {
                                    Text(
                                        text = "${arc.taskWithDetails.task.title.take(5)} · ${(arc.progressFraction * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = catColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                        return@forEach
                    }

                    val laneStepPx = with(density) { 8.dp.toPx() }
                    val candidateTs = listOf(0.50f, 0.30f, 0.70f, 0.38f, 0.62f)
                    val bestT = candidateTs.maxByOrNull { t ->
                        val cy = sy + (ey - sy) * t
                        val cx = evalVerticalSpanArcX(
                            y = cy,
                            sy = sy,
                            ey = ey,
                            laneIndex = arc.laneIndex,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = laneStepPx,
                            maxArchPx = maxLeftStarArchPx,
                            baseWaveX = ::evalWaveX
                        )
                        allNodePointsPx.minOfOrNull { (nx, ny) -> hypot(nx - cx, ny - cy) } ?: 999f
                    } ?: 0.50f

                    val badgeY = sy + (ey - sy) * bestT
                    val badgeX = evalVerticalSpanArcX(
                        y = badgeY,
                        sy = sy,
                        ey = ey,
                        laneIndex = arc.laneIndex,
                        horizonArchFactor = horizonArchFactor,
                        laneStepPx = laneStepPx,
                        maxArchPx = maxLeftStarArchPx,
                        baseWaveX = ::evalWaveX
                    )

                    Surface(
                        onClick = { onNodeFocusToggle(arc.taskId) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                        border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.68f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .alpha(if (arc.isDimmed) 0.32f else 1f)
                            .offset {
                                IntOffset(
                                    x = (badgeX - with(density) { 22.dp.toPx() }).roundToInt().coerceAtLeast(6),
                                    y = (badgeY - with(density) { 10.dp.toPx() }).roundToInt()
                                )
                            }
                    ) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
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
    val laneFactor = when (laneIndex) {
        0 -> 1.0f
        1 -> 0.74f
        else -> 0.52f
    }
    // Always arches cleanly to the LEFT sky corridor so ZERO right-hand card ever blocks it!
    val archLeft = -sin(PI * t).toFloat() * maxArchPx * laneFactor * horizonArchFactor
    return baseX + laneOffset * (1f - horizonArchFactor) + archLeft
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

private fun evalVerticalLongSpanPortalX(
    t: Float,
    anchorX: Float,
    spineCenterX: Float,
    maxArchPx: Float,
    laneIndex: Int,
    densityPx: Float
): Float {
    val clampedT = t.coerceIn(0f, 1f)
    val laneInset = (laneIndex % 3) * 6f * densityPx
    val targetX = (spineCenterX - maxArchPx * 0.72f + laneInset).coerceAtLeast(12f * densityPx)
    val smoothT = clampedT * clampedT * (3f - 2f * clampedT)
    val baseX = anchorX + (targetX - anchorX) * smoothT
    val bowLeft = sin(PI * clampedT).toFloat() * (maxArchPx * 0.30f)
    return (baseX - bowLeft).coerceAtLeast(10f * densityPx)
}

private fun DrawScope.drawVerticalLongSpanPortal(
    arc: WaveSpanArcLayout,
    sy: Float,
    ey: Float,
    spineCenterX: Float,
    zoomScale: Float,
    isFocused: Boolean,
    maxArchPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveX: (Float) -> Float
) {
    if (ey - sy < 20f) return
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.36f
        else -> 1f
    }
    // Lush sweeping left-sky rainbow tails (156dp * zoom + 48dp stardust continuation)
    val tailLen = (156f * zoomScale.coerceIn(0.85f, 1.35f)).dp.toPx().coerceAtMost((ey - sy) * 0.44f)
    val extraStarLen = 48.dp.toPx().coerceAtMost(((ey - sy) * 0.50f - tailLen).coerceAtLeast(0f))
    val startAnchorX = baseWaveX(sy)
    val endAnchorX = baseWaveX(ey)
    val densityPx = density

    // 1. Outgoing sweeping rainbow launch arch from Start node
    val launchPath = buildVerticalWavePath(sy, sy + tailLen) { y ->
        val t = ((y - sy) / tailLen).coerceIn(0f, 1f)
        evalVerticalLongSpanPortalX(
            t = t,
            anchorX = startAnchorX,
            spineCenterX = spineCenterX,
            maxArchPx = maxArchPx,
            laneIndex = arc.laneIndex,
            densityPx = densityPx
        )
    }
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.32f * baseAlpha),
                categoryColor.copy(alpha = 0.28f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.14f * baseAlpha),
                Color.Transparent
            ),
            startY = sy,
            endY = sy + tailLen
        ),
        style = Stroke(width = 13.5.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = baseAlpha),
                categoryColor.copy(alpha = 0.95f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.52f * baseAlpha),
                Color.Transparent
            ),
            startY = sy,
            endY = sy + tailLen
        ),
        style = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = launchPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f * baseAlpha),
                Color.White.copy(alpha = 0.15f * baseAlpha),
                Color.Transparent
            ),
            startY = sy,
            endY = sy + tailLen * 0.72f
        ),
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
    )
    if (extraStarLen > 6f) {
        val starStart = sy + tailLen
        val tailEndX = evalVerticalLongSpanPortalX(1f, startAnchorX, spineCenterX, maxArchPx, arc.laneIndex, densityPx)
        val starPath = buildVerticalWavePath(starStart, starStart + extraStarLen) { y ->
            val u = ((y - starStart) / extraStarLen).coerceIn(0f, 1f)
            tailEndX + (spineCenterX - tailEndX) * (u * 0.16f)
        }
        drawPath(
            path = starPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    categoryColor.copy(alpha = 0.52f * baseAlpha),
                    waveColors.deadlineNodeColor.copy(alpha = 0.26f * baseAlpha),
                    Color.Transparent
                ),
                startY = starStart,
                endY = starStart + extraStarLen
            ),
            style = Stroke(
                width = 3.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), -flowPhase * 32f)
            )
        )
    }

    // 2. Incoming sweeping rainbow landing arch arriving at Deadline node
    val landPath = buildVerticalWavePath(ey - tailLen, ey) { y ->
        val t = ((ey - y) / tailLen).coerceIn(0f, 1f)
        evalVerticalLongSpanPortalX(
            t = t,
            anchorX = endAnchorX,
            spineCenterX = spineCenterX,
            maxArchPx = maxArchPx,
            laneIndex = arc.laneIndex,
            densityPx = densityPx
        )
    }
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                waveColors.startNodeColor.copy(alpha = 0.14f * baseAlpha),
                categoryColor.copy(alpha = 0.28f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.34f * baseAlpha)
            ),
            startY = ey - tailLen,
            endY = ey
        ),
        style = Stroke(width = 13.5.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                waveColors.startNodeColor.copy(alpha = 0.52f * baseAlpha),
                categoryColor.copy(alpha = 0.95f * baseAlpha),
                waveColors.deadlineNodeColor.copy(alpha = baseAlpha)
            ),
            startY = ey - tailLen,
            endY = ey
        ),
        style = Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = landPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.15f * baseAlpha),
                Color.White.copy(alpha = 0.42f * baseAlpha)
            ),
            startY = ey - tailLen * 0.72f,
            endY = ey
        ),
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
    )
    if (extraStarLen > 6f) {
        val starEnd = ey - tailLen
        val tailStartX = evalVerticalLongSpanPortalX(1f, endAnchorX, spineCenterX, maxArchPx, arc.laneIndex, densityPx)
        val starLeadPath = buildVerticalWavePath(starEnd - extraStarLen, starEnd) { y ->
            val u = ((starEnd - y) / extraStarLen).coerceIn(0f, 1f)
            tailStartX + (spineCenterX - tailStartX) * (u * 0.16f)
        }
        drawPath(
            path = starLeadPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    waveColors.startNodeColor.copy(alpha = 0.26f * baseAlpha),
                    categoryColor.copy(alpha = 0.52f * baseAlpha)
                ),
                startY = starEnd - extraStarLen,
                endY = starEnd
            ),
            style = Stroke(
                width = 3.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), -flowPhase * 32f)
            )
        )
    }

    // Live gliding comet sparks along BOTH outgoing & incoming rainbow arcs when IN PROGRESS
    if (arc.isInProgress && !arc.isDimmed) {
        val sparkT = flowPhase * 0.86f
        val launchSparkY = sy + tailLen * sparkT
        val launchSparkX = evalVerticalLongSpanPortalX(sparkT, startAnchorX, spineCenterX, maxArchPx, arc.laneIndex, densityPx)
        drawCircle(color = categoryColor.copy(alpha = 0.55f), radius = 5.2.dp.toPx(), center = Offset(launchSparkX, launchSparkY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.4.dp.toPx(), center = Offset(launchSparkX, launchSparkY))

        val landT = (1f - flowPhase) * 0.86f
        val landSparkY = ey - tailLen * landT
        val landSparkX = evalVerticalLongSpanPortalX(landT, endAnchorX, spineCenterX, maxArchPx, arc.laneIndex, densityPx)
        drawCircle(color = categoryColor.copy(alpha = 0.55f), radius = 5.2.dp.toPx(), center = Offset(landSparkX, landSparkY))
        drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 2.4.dp.toPx(), center = Offset(landSparkX, landSparkY))
    }

    if (isFocused) {
        val bridgePath = buildVerticalWavePath(sy, ey) { y ->
            val t = ((y - sy) / (ey - sy)).coerceIn(0f, 1f)
            (baseWaveX(y) - sin(PI * t).toFloat() * maxArchPx * 0.85f).coerceAtLeast(8.dp.toPx())
        }
        drawPath(
            path = bridgePath,
            color = categoryColor.copy(alpha = 0.24f),
            style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = bridgePath,
            brush = Brush.verticalGradient(
                colors = listOf(waveColors.startNodeColor, categoryColor, waveColors.deadlineNodeColor),
                startY = sy,
                endY = ey
            ),
            style = Stroke(
                width = 3.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), -flowPhase * 40f)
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
