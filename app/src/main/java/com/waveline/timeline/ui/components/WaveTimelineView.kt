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

private val EDITORIAL_CARD_WIDTH_DP = 188.dp
private val DOCK_BEAK_HEIGHT_DP = 9.dp
private val DOCK_NECK_GAP_DP = 14.dp

@Composable
fun WaveTimelineView(
    layout: WaveTimelineLayout,
    curveStyle: WaveCurveStyle,
    nowMillis: Long,
    focusedTaskId: Long?,
    scrollToNowSignal: SharedFlow<Unit>,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var hasAutoScrolledInitial by remember { mutableStateOf(false) }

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

    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v3_kinetic")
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
    ) {
        // Strictly respect exact visible viewport height so NOTHING ever overflows or clips!
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightDp = maxHeight
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }
        val totalWidthDp = maxOf(layout.totalWidthDp.dp, maxWidth + 80.dp)
        val totalWidthPx = with(density) { totalWidthDp.toPx() }

        val startOffsetPx = with(density) { layout.startOffsetDp.dp.toPx() }
        val halfWavePx = with(density) { layout.halfWaveLengthDp.dp.toPx() }

        // Adaptive card height: roomy on tall portrait phones, sleek & compact on shorter screens!
        val cardBodyHeightDp = when {
            viewportHeightDp >= 520.dp -> 96.dp
            viewportHeightDp >= 430.dp -> 88.dp
            else -> 78.dp
        }
        val cardWidthPx = with(density) { EDITORIAL_CARD_WIDTH_DP.toPx() }
        val cardBodyHeightPx = with(density) { cardBodyHeightDp.toPx() }
        val beakHeightPx = with(density) { DOCK_BEAK_HEIGHT_DP.toPx() }
        val totalCardBoxHeightPx = cardBodyHeightPx + beakHeightPx
        val dockNeckPx = with(density) { DOCK_NECK_GAP_DP.toPx() }

        // Dedicated Top Ruler Rail (32dp) holds BOTH date pills & the "此刻 HH:mm" badge -> ZERO overlap with curve!
        val topRulerHeightPx = with(density) { 34.dp.toPx() }
        val bottomMarginPx = with(density) { 10.dp.toPx() }

        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + with(density) { 16.dp.toPx() })
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f

        // Generous real wave amplitude! Up to 78dp on tall phones, never squished flat unnecessarily!
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(0f)
        val amplitudePx = availableHalfCorridor.coerceIn(
            with(density) { 18.dp.toPx() },
            with(density) { 78.dp.toPx() }
        )

        // In HORIZON_ARC mode, Peak cards rest on the Upper Deck (centerY - amplitudePx)
        // and Trough cards rest on the Lower Deck (centerY + amplitudePx), opening a wide-open
        // unobstructed sky corridor for Star Bridges so NO card can ever block a bridge arch!
        val maxSafeHorizonArchPx = (amplitudePx * 0.66f).coerceAtLeast(with(density) { 16.dp.toPx() })

        fun evalWaveY(x: Float): Float = WaveLayoutEngine.morphedWaveY(
            x = x,
            startOffset = startOffsetPx,
            halfWaveLength = halfWavePx,
            centerY = centerYPx,
            amplitude = amplitudePx,
            fromStyle = previousStyle,
            toStyle = curveStyle,
            progress = morphProgress
        )

        // Smoothly anchors card beak position: hugs wave node in wave styles, or opens into Upper/Lower Deck in HORIZON_ARC
        fun evalCardBeakTipY(nodeY: Float, isPeak: Boolean): Float {
            val waveAnchoredTip = if (isPeak) nodeY - dockNeckPx else nodeY + dockNeckPx
            if (horizonArchFactor <= 0.001f) return waveAnchoredTip
            val deckAnchoredTip = if (isPeak) {
                (centerYPx - amplitudePx - dockNeckPx).coerceAtLeast(topRulerHeightPx + totalCardBoxHeightPx)
            } else {
                (centerYPx + amplitudePx + dockNeckPx).coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)
            }
            return waveAnchoredTip + (deckAnchoredTip - waveAnchoredTip) * horizonArchFactor
        }

        val targetNowScrollPx = remember(layout.nowXDp, viewportWidthPx, totalWidthPx) {
            val nowPx = with(density) { layout.nowXDp.dp.toPx() }
            (nowPx - viewportWidthPx * 0.42f)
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

        // Fixed Parallax Atmospheric Backdrop (soft drifting aurora mesh + whisper-fine micro dots)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val parallaxX = -scrollState.value * 0.14f
            val orb1X = (size.width * 0.24f + parallaxX % (size.width * 1.4f))
            val orb2X = (size.width * 0.78f + (parallaxX * 0.65f) % (size.width * 1.4f))
            val breathOffset = (ambientBreath - 0.5f) * 20.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(orb1X, centerYPx - 60.dp.toPx() + breathOffset),
                    radius = 200.dp.toPx()
                ),
                radius = 200.dp.toPx(),
                center = Offset(orb1X, centerYPx - 60.dp.toPx() + breathOffset)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = 0.11f), Color.Transparent),
                    center = Offset(orb2X, centerYPx + 70.dp.toPx() - breathOffset),
                    radius = 210.dp.toPx()
                ),
                radius = 210.dp.toPx(),
                center = Offset(orb2X, centerYPx + 70.dp.toPx() - breathOffset)
            )

            // Whisper-fine coordinate dots
            val dotSpacing = 30.dp.toPx()
            val dotShiftX = (-(scrollState.value * 0.30f)) % dotSpacing
            val dotColor = waveColors.subtleGuideLine.copy(alpha = 0.20f)
            var gx = dotShiftX
            while (gx < size.width) {
                var gy = topRulerHeightPx + 12.dp.toPx()
                while (gy < size.height - 12.dp.toPx()) {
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
                // 1. Custom Canvas Layer
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layout, curveStyle, morphProgress, centerYPx, amplitudePx) {
                            detectTapGestures { tapOffset ->
                                val hitRadiusPx = 30.dp.toPx()
                                val hitNode = layout.nodes.minByOrNull { node ->
                                    val nx = node.xDp.dp.toPx()
                                    val ny = evalWaveY(nx)
                                    hypot(tapOffset.x - nx, tapOffset.y - ny)
                                }
                                if (hitNode != null) {
                                    val nx = hitNode.xDp.dp.toPx()
                                    val ny = evalWaveY(nx)
                                    if (hypot(tapOffset.x - nx, tapOffset.y - ny) <= hitRadiusPx) {
                                        onNodeClick(hitNode.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }
                                }

                                val hitArc = layout.spanArcs.firstOrNull { arc ->
                                    val sx = arc.startXDp.dp.toPx()
                                    val ex = arc.endXDp.dp.toPx()
                                    if (tapOffset.x in (sx - 10f)..(ex + 10f)) {
                                        val wy = evalSpanArcY(
                                            x = tapOffset.x,
                                            sx = sx,
                                            ex = ex,
                                            laneIndex = arc.laneIndex,
                                            horizonArchFactor = horizonArchFactor,
                                            laneStepPx = 8.dp.toPx(),
                                            maxArchPx = maxSafeHorizonArchPx,
                                            baseWaveY = ::evalWaveY
                                        )
                                        abs(tapOffset.y - wy) <= 18.dp.toPx()
                                    } else {
                                        false
                                    }
                                }
                                if (hitArc != null) {
                                    onNodeFocusToggle(hitArc.taskId)
                                } else if (focusedTaskId != null) {
                                    onNodeFocusToggle(focusedTaskId)
                                }
                            }
                        }
                ) {
                    // Subtle vertical day divider threads
                    layout.dayMarkers.forEach { marker ->
                        val mx = marker.xDp.dp.toPx()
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
                        lineTo(size.width, centerYPx + amplitudePx + 22.dp.toPx())
                        lineTo(0f, centerYPx + amplitudePx + 22.dp.toPx())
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
                            endY = centerYPx + amplitudePx + 24.dp.toPx()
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

                    // Luminous dock tethers drawn BEHIND Star Bridges so glowing bridges stay crisp hero elements!
                    layout.nodes.forEach { node ->
                        val nx = node.xDp.dp.toPx()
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
                            if (horizonArchFactor > 0.35f && tetherLength > 26.dp.toPx()) {
                                // Delicate stardust vertical thread in HORIZON_ARC open sky mode
                                drawLine(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.52f * alpha),
                                            accent.copy(alpha = 0.18f * alpha),
                                            accent.copy(alpha = 0.58f * alpha)
                                        ),
                                        startY = minOf(beakTipY, nodeHaloEdgeY),
                                        endY = maxOf(beakTipY, nodeHaloEdgeY)
                                    ),
                                    start = Offset(nx, beakTipY),
                                    end = Offset(nx, nodeHaloEdgeY),
                                    strokeWidth = 1.25.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                                )
                            } else {
                                val flareHalf = 3.2.dp.toPx()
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
                        drawCircle(
                            color = accent.copy(alpha = alpha),
                            radius = 2.2.dp.toPx(),
                            center = Offset(nx, beakTipY)
                        )
                    }

                    // Same-event Start -> Deadline colored span arcs / Star Bridges (rendered prominently above threads!)
                    layout.spanArcs.forEach { arc ->
                        drawSculptedSpanArc(
                            arc = arc,
                            isFocused = focusedTaskId == arc.taskId,
                            horizonArchFactor = horizonArchFactor,
                            maxArchPx = maxSafeHorizonArchPx,
                            flowPhase = flowPhase,
                            waveColors = waveColors,
                            baseWaveY = ::evalWaveY
                        )
                    }

                    // NOW Beacon: sleek vertical laser hairline from top ruler pill down to pulsing jewel on curve
                    val nowXPx = layout.nowXDp.dp.toPx()
                    val nowYPx = evalWaveY(nowXPx)
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                waveColors.nowBeaconColor.copy(alpha = 0.72f),
                                waveColors.nowBeaconColor.copy(alpha = 0.42f),
                                Color.Transparent
                            ),
                            startY = topRulerHeightPx - 6.dp.toPx(),
                            endY = size.height - bottomMarginPx
                        ),
                        start = Offset(nowXPx, topRulerHeightPx - 6.dp.toPx()),
                        end = Offset(nowXPx, size.height - bottomMarginPx),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f), flowPhase * 28f)
                    )

                    val ripple1 = (7.dp + 16.dp * pulseProgress).toPx()
                    val ripple2 = (7.dp + 16.dp * ((pulseProgress + 0.5f) % 1f)).toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.42f),
                        radius = ripple1,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.25f),
                        radius = ripple2,
                        center = Offset(nowXPx, nowYPx),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor, radius = 6.dp.toPx(), center = Offset(nowXPx, nowYPx))
                    drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = Offset(nowXPx, nowYPx))

                    // Sculpted Start Orbs (●) & Faceted Deadline Gems (◆)
                    layout.nodes.forEach { node ->
                        val nx = node.xDp.dp.toPx()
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

                // 2. Smart 2D Node-Dodging Floating Duration Pills on Span Arcs
                // Sits proudly at bridge apex in HORIZON_ARC sky corridor, and dodges intermediate nodes in wave modes!
                val allNodePointsPx = layout.nodes.map { node ->
                    val nx = with(density) { node.xDp.dp.toPx() }
                    nx to evalWaveY(nx)
                }
                val nowXPx = with(density) { layout.nowXDp.dp.toPx() }
                val nowYPx = evalWaveY(nowXPx)
                layout.spanArcs.forEach { arc ->
                    val startMillis = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                    val deadlineMillis = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                    val sx = with(density) { arc.startXDp.dp.toPx() }
                    val ex = with(density) { arc.endXDp.dp.toPx() }
                    if (ex - sx < with(density) { 96.dp.toPx() }) return@forEach

                    val laneStepPx = with(density) { 8.dp.toPx() }
                    val candidateTs = listOf(0.50f, 0.30f, 0.70f, 0.38f, 0.62f)
                    val bestT = candidateTs.maxByOrNull { t ->
                        val cx = sx + (ex - sx) * t
                        val cy = evalSpanArcY(
                            x = cx,
                            sx = sx,
                            ex = ex,
                            laneIndex = arc.laneIndex,
                            horizonArchFactor = horizonArchFactor,
                            laneStepPx = laneStepPx,
                            maxArchPx = maxSafeHorizonArchPx,
                            baseWaveY = ::evalWaveY
                        )
                        val minNodeDist = allNodePointsPx.minOfOrNull { (nx, ny) -> hypot(nx - cx, ny - cy) } ?: 999f
                        val nowDist = hypot(nowXPx - cx, nowYPx - cy)
                        minOf(minNodeDist, nowDist)
                    } ?: 0.50f

                    val badgeX = sx + (ex - sx) * bestT
                    val badgeY = evalSpanArcY(
                        x = badgeX,
                        sx = sx,
                        ex = ex,
                        laneIndex = arc.laneIndex,
                        horizonArchFactor = horizonArchFactor,
                        laneStepPx = laneStepPx,
                        maxArchPx = maxSafeHorizonArchPx,
                        baseWaveY = ::evalWaveY
                    )
                    val closestDist = allNodePointsPx.minOfOrNull { (nx, ny) -> hypot(nx - badgeX, ny - badgeY) } ?: 999f
                    if (closestDist < with(density) { 24.dp.toPx() }) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val durationText = UrgencyCalculator.formatSpanDuration(startMillis, deadlineMillis)

                    Surface(
                        onClick = { onNodeFocusToggle(arc.taskId) },
                        shape = RoundedCornerShape(999.dp),
                        color = waveColors.cardSurface.copy(alpha = if (arc.isDimmed) 0.35f else 0.96f),
                        border = BorderStroke(1.dp, catColor.copy(alpha = if (arc.isDimmed) 0.2f else 0.65f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .alpha(if (arc.isDimmed) 0.32f else 1f)
                            .offset {
                                IntOffset(
                                    x = (badgeX - with(density) { 24.dp.toPx() }).roundToInt(),
                                    y = (badgeY - with(density) { 10.dp.toPx() }).roundToInt()
                                )
                            }
                    ) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                        )
                    }
                }

                // 3. Dedicated Top Ruler Rail: Date Pills (automatically hidden if within 64dp of NOW pill so ZERO overlap!)
                layout.dayMarkers.forEach { marker ->
                    val markerXPx = with(density) { marker.xDp.dp.toPx() }
                    if (abs(markerXPx - nowXPx) < with(density) { 66.dp.toPx() }) return@forEach
                    val pillHalfPx = with(density) { 42.dp.toPx() }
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
                                y = with(density) { 5.dp.toPx().roundToInt() }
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
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                // 4. Dedicated Top Ruler "此刻 HH:mm" Pill — ALWAYS crisp, NEVER collides with nodes/arcs/cards!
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
                            x = (nowXPx - with(density) { 36.dp.toPx() }).roundToInt().coerceAtLeast(10),
                            y = with(density) { 4.dp.toPx().roundToInt() }
                        )
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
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
                                fontFamily = FontFamily.Monospace
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // 5. Sculpted Editorial Node Cards strictly positioned ABOVE peaks & BELOW troughs
                layout.nodes.forEach { node ->
                    val nx = with(density) { node.xDp.dp.toPx() }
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
                            .width(EDITORIAL_CARD_WIDTH_DP)
                            .height(cardBodyHeightDp + DOCK_BEAK_HEIGHT_DP)
                    )
                }
            }
        }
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
    val direction = if (laneIndex % 2 == 0) -1f else 1f
    val laneFactor = when (laneIndex) {
        0, 1 -> 1.0f
        2, 3 -> 0.72f
        else -> 0.50f
    }
    val archLift = direction * sin(PI * t).toFloat() * maxArchPx * laneFactor * horizonArchFactor
    return baseY + laneOffset * (1f - horizonArchFactor) + archLift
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

private fun DrawScope.drawSculptedSpanArc(
    arc: WaveSpanArcLayout,
    isFocused: Boolean,
    horizonArchFactor: Float,
    maxArchPx: Float,
    flowPhase: Float,
    waveColors: WaveLineExtraColors,
    baseWaveY: (Float) -> Float
) {
    val sx = arc.startXDp.dp.toPx()
    val ex = arc.endXDp.dp.toPx()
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
                    radius = 20.dp.toPx()
                ),
                radius = 20.dp.toPx(),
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

            val outerR = if (isFocused) 13.dp.toPx() else 10.5.dp.toPx()
            val innerR = if (isFocused) 9.4.dp.toPx() else 7.8.dp.toPx()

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
            val tri = 3.3.dp.toPx()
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
                    radius = 22.dp.toPx()
                ),
                radius = 22.dp.toPx(),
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

            val outerHalf = if (isFocused) 14.dp.toPx() else 11.8.dp.toPx()
            val innerHalf = if (isFocused) 10.2.dp.toPx() else 8.6.dp.toPx()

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
            drawPath(path = diamondPath(center, 2.5.dp.toPx()), color = Color.White.copy(alpha = alpha))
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
 * Editorial sculpted card with tabular hero timestamp, bespoke animated completion ring,
 * tinted glass surface, and seamlessly integrated docking beak.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialWaveNodeCard(
    node: WaveNodeLayout,
    nowMillis: Long,
    isPeak: Boolean,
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
                val beakH = DOCK_BEAK_HEIGHT_DP.toPx()
                val bodyTop = if (isPeak) 0f else beakH
                val bodyBottom = if (isPeak) size.height - beakH else size.height
                val radius = 16.dp.toPx()
                val tipX = size.width * beakFractionX
                val beakHalfW = 10.dp.toPx()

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

                // Soft atmospheric elevation glow
                drawPath(
                    path = cardPath,
                    color = categoryColor.copy(alpha = if (isFocused) 0.24f else 0.08f),
                    style = Stroke(width = if (isFocused) 7.dp.toPx() else 4.dp.toPx())
                )

                // Diagonal subtle tinted glass fill
                drawPath(
                    path = cardPath,
                    brush = Brush.linearGradient(
                        colors = listOf(waveColors.cardSurface, tintMix),
                        start = Offset(0f, bodyTop),
                        end = Offset(size.width, bodyBottom)
                    )
                )

                // Crisp sculpted hairline outline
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
                top = if (isPeak) 8.dp else DOCK_BEAK_HEIGHT_DP + 7.dp,
                bottom = if (isPeak) DOCK_BEAK_HEIGHT_DP + 7.dp else 8.dp,
                start = 11.dp,
                end = 9.dp
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Hero Tabular Timestamp + Semantic Glyph + Minimal Tactile Completion Ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Canvas(modifier = Modifier.size(7.dp)) {
                        if (isStart) {
                            drawCircle(color = typeAccent)
                        } else {
                            drawPath(
                                path = diamondPath(center, size.minDimension / 2f),
                                color = typeAccent
                            )
                        }
                    }
                    Text(
                        text = timeClockOnly,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = (-0.3).sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    Text(
                        text = node.nodeType.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = typeAccent.copy(alpha = 0.80f),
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
                }

                // Bespoke minimal rounded-square completion button (replaces old Android radio circle!)
                Surface(
                    onClick = onToggleComplete,
                    shape = RoundedCornerShape(7.dp),
                    color = checkFillColor,
                    border = BorderStroke(
                        width = 1.4.dp,
                        color = if (task.isCompleted) {
                            waveColors.startNodeColor
                        } else {
                            categoryColor.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier.size(20.dp)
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

            // Middle: Crisp Editorial Title
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.5.sp,
                    lineHeight = 16.5.sp
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
            )

            // Bottom Row: Compact Countdown + Minimal Category Dot / Subtask Pill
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

                Spacer(modifier = Modifier.width(6.dp))

                if (node.taskWithDetails.totalSubtaskCount > 0) {
                    Text(
                        text = "${node.taskWithDetails.completedSubtaskCount}/${node.taskWithDetails.totalSubtaskCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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
                            style = MaterialTheme.typography.labelSmall,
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
