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
import androidx.compose.ui.graphics.luminance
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

private data class MeasuredLabel(
    val text: String,
    val widthPx: Float,
    val heightPx: Float
)

/**
 * Pre-measured text cache keyed WITHOUT zoomScale -> 0 TextMeasurer calls during pinch/button zoom!
 */
private data class PremeasuredHorizontalTexts(
    val regularDurations: Map<Long, MeasuredLabel>,
    val portalStarts: Map<Long, MeasuredLabel>,
    val portalEnds: Map<Long, MeasuredLabel>,
    val portalCheckpoints: Map<Long, MeasuredLabel>,
    val dayMarkers: List<MeasuredLabel>,
    val nowPill: MeasuredLabel,
    val clusterCountLayouts: Map<Int, TextLayoutResult>
)

private enum class HorizontalCardTier {
    COMPACT,
    STANDARD,
    HERO
}

@Immutable
private data class HorizontalCardModel(
    val nodeKey: String,
    val taskId: Long,
    val columnIndex: Int,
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
    val extraStackedCount: Int,
    val isFocused: Boolean,
    val isPeak: Boolean,
    val tier: HorizontalCardTier,
    val cardHeightDp: Dp
)

@Immutable
private data class HorizontalCardPlacement(
    val leftPx: Int,
    val topPx: Int,
    val beakFractionX: Float
)

private data class CachedHorizontalBridgeDraw(
    val bridge: ResolvedHorizontalBridge,
    val fullPath: Path,
    val elapsedPath: Path?,
    val remainingPath: Path?,
    val progressEndX: Float,
    val progressEndY: Float,
    val isNowAlignedActive: Boolean,
    val startTurnoutDelta: Float,
    val endTurnoutDelta: Float
)

private data class CachedHorizontalPortalDraw(
    val portal: ResolvedHorizontalPortal,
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

@Immutable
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
    val jumpTargetXDp: Float?,
    val openDetailOnClick: Boolean
)

@Immutable
private data class PlacedRulerDayMarker(
    val key: String,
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
    val tetherDraws: List<CachedHorizontalTetherDraw>,
    val cardPlacements: Map<String, HorizontalCardPlacement>,
    val placedPills: List<PlacedHorizontalMicroPill>,
    val placedDayMarkers: List<PlacedRulerDayMarker>,
    val nowLeftPx: Float,
    val nowXPx: Float,
    val nowYPx: Float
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

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var isZoomInteracting by remember { mutableStateOf(false) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val zoomAnchorHolder = remember { HorizontalZoomAnchorHolder() }

    // Remember last settled portal lane offsets so active zoom stays O(1) without 24-lane collision solving!
    val settledPortalLaneDeltaCache = remember { HashMap<Long, Pair<Float, Float>>() }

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

    // Keep infinite animations as State<Float> — ONLY read inside Canvas draw lambdas (0 recompositions/sec!)
    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v52_kinetic")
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

    // Helper applying anchored horizontal scroll in ONE layout pass whenever within current scroll bounds
    fun applyAnchoredHorizontalZoom(newZoom: Float, targetScrollPx: Float) {
        val clampedNow = targetScrollPx.roundToInt()
        if (clampedNow in 0..scrollState.maxValue) {
            val delta = (clampedNow - scrollState.value).toFloat()
            if (abs(delta) >= 0.5f) {
                scrollState.dispatchRawDelta(delta)
            }
            zoomAnchorHolder.pendingScrollPx = null
        } else {
            // Expanding past current maxValue (zooming in near far-right edge) -> let onPlaced finish right after measure!
            zoomAnchorHolder.pendingScrollPx = targetScrollPx
        }
        zoomScale = newZoom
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
            // Two-finger anchored pinch-to-zoom on Initial pass (never fights 1-finger scroll!)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var isPinching = false
                    var anchorWorldPx = 0f
                    try {
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val focalX = if (centroid != Offset.Unspecified) centroid.x else size.width * 0.5f
                                val zoomChange = event.calculateZoom()
                                if (!isPinching) {
                                    isPinching = true
                                    isZoomInteracting = true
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
                                        val targetScroll = StarBridgeGeometry.computeAnchoredHorizontalScrollPx(
                                            anchorWorldPx = anchorWorldPx,
                                            anchorViewportPx = focalX,
                                            startOffsetPx = latestStartOffsetPx,
                                            newZoom = newZoom
                                        )
                                        applyAnchoredHorizontalZoom(newZoom, targetScroll)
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
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightDp = maxHeight
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }
        val densityPx = density.density
        val halfWavePx = layout.halfWaveLengthDp * zoomScale * densityPx

        fun mapNodeX(xDp: Float): Float =
            startOffsetPx + (xDp - startOffsetDp) * zoomScale * densityPx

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

        // =========================================================================================
        // TIER 1: PRE-MEASURED TEXT CACHE (NO zoomScale dependency -> 0 TextMeasurer calls on zoom!)
        // =========================================================================================
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val premeasured = remember(layout, nowMinuteBucket, density, textMeasurer, clusterCountBaseStyle) {
            val pillPadHPx = 6f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val sizeCache = HashMap<String, MeasuredLabel>()
            fun mPill(text: String): MeasuredLabel = sizeCache.getOrPut(text) {
                val m = textMeasurer.measure(text, microPillTextStyle)
                MeasuredLabel(
                    text = text,
                    widthPx = m.size.width + pillPadHPx * 2f + pillBorderExtraPx,
                    heightPx = m.size.height + pillPadVPx * 2f + pillBorderExtraPx
                )
            }

            val regDurs = HashMap<Long, MeasuredLabel>(regularSpanArcs.size)
            regularSpanArcs.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                regDurs[arc.taskId] = mPill(UrgencyCalculator.formatSpanDuration(s, e))
            }
            val pStarts = HashMap<Long, MeasuredLabel>(longSpanArcs.size)
            val pEnds = HashMap<Long, MeasuredLabel>(longSpanArcs.size)
            val pChks = HashMap<Long, MeasuredLabel>(longSpanArcs.size)
            val endChipMeasured = mPill("← 起点")
            val effectiveNowMs = nowMinuteBucket * 60_000L
            longSpanArcs.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                pStarts[arc.taskId] = mPill("跨${UrgencyCalculator.formatShortPortalDuration(s, e)} →")
                pEnds[arc.taskId] = endChipMeasured
                val progLabel = UrgencyCalculator.formatSpanProgressLabel(s, e, max(nowMillis, effectiveNowMs), arc.isCompleted)
                pChks[arc.taskId] = mPill("${arc.taskWithDetails.task.title.take(7)} · $progLabel")
            }

            val dayLabels = layout.dayMarkers.map { marker ->
                val m = textMeasurer.measure(marker.label, rulerPillTextStyle)
                MeasuredLabel(marker.label, m.size.width + 16f * densityPx, m.size.height + 5f * densityPx)
            }

            val nowClock = Instant.ofEpochMilli(effectiveNowMs)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
            val nowText = "此刻 $nowClock"
            val nm = textMeasurer.measure(nowText, nowRulerTextStyle)
            val nowMeasured = MeasuredLabel(nowText, nm.size.width + 26f * densityPx, nm.size.height + 6f * densityPx)

            val clusterLayouts = HashMap<Int, TextLayoutResult>()
            timeColumns.forEach { col ->
                if (col.nodes.size >= 3 && !clusterLayouts.containsKey(col.nodes.size)) {
                    clusterLayouts[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", clusterCountBaseStyle)
                }
            }

            PremeasuredHorizontalTexts(regDurs, pStarts, pEnds, pChks, dayLabels, nowMeasured, clusterLayouts)
        }

        // Fixed card & vertical proportions (NO zoomScale dependency -> ZERO card re-measures during zoom!)
        val isCompactLandscape = viewportHeightDp < 360.dp
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val measuredRulerMinDp = with(density) { (premeasured.nowPill.heightPx + 6.dp.toPx()).toDp() }
        val topRulerHeightDp = maxOf(if (isCompactLandscape) 24.dp else 28.dp, measuredRulerMinDp)
        val bottomMarginDp = if (isCompactLandscape) 6.dp else 8.dp
        val skyBufferDp = if (isCompactLandscape) 5.dp else 6.5.dp
        val dockNeckDp = if (isCompactLandscape) 8.dp else 11.dp

        val usableForCardsAndWave = (viewportHeightDp - topRulerHeightDp - bottomMarginDp - dockNeckDp * 2 - skyBufferDp * 2)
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
        val cardWidthDp = if (isCompactLandscape) 144.dp else 156.dp
        val heroCardHeightDp = (cardBodyHeightDp + (if (isCompactLandscape) 2.dp else 4.dp))
        val standardCardHeightDp = cardBodyHeightDp
        val compactCardHeightDp = (cardBodyHeightDp - (if (isCompactLandscape) 3.dp else 4.dp)).coerceAtLeast(
            if (isCompactLandscape) (48f * fontScaleFactor).dp else (54f * fontScaleFactor).dp
        )
        // Reserve vertical layout budget using Hero card height + 5dp stacked-peek clearance!
        val peekClearanceDp = 5.dp
        val totalCardBoxHeightDp = heroCardHeightDp + peekClearanceDp

        val topRulerHeightPx = with(density) { topRulerHeightDp.toPx() }
        val bottomMarginPx = with(density) { bottomMarginDp.toPx() }
        val dockNeckPx = with(density) { dockNeckDp.toPx() }
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val totalCardBoxHeightPx = with(density) { totalCardBoxHeightDp.toPx() }

        fun cardTierFor(node: WaveNodeLayout): HorizontalCardTier {
            val task = node.taskWithDetails.task
            val isFocused = focusedTaskId == task.id
            return when {
                task.isCompleted || node.isDimmed -> HorizontalCardTier.COMPACT
                isFocused ||
                    node.urgency == TaskUrgency.OVERDUE ||
                    node.urgency == TaskUrgency.CRITICAL -> HorizontalCardTier.HERO
                else -> HorizontalCardTier.STANDARD
            }
        }

        fun cardHeightDpFor(tier: HorizontalCardTier): Dp = when (tier) {
            HorizontalCardTier.HERO -> heroCardHeightDp
            HorizontalCardTier.STANDARD -> standardCardHeightDp
            HorizontalCardTier.COMPACT -> compactCardHeightDp
        }

        fun organicOutwardLiftPx(node: WaveNodeLayout, tier: HorizontalCardTier): Float {
            // Serene, steady deck alignment — only completed/quiet cards step gently outward by 3dp
            val liftDp = if (tier == HorizontalCardTier.COMPACT) 3f else 0f
            return liftDp * densityPx
        }

        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + 28f * densityPx)
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(14f * densityPx)
        val maxDeckHalfPx = (if (isCompactLandscape) 56f else 94f) * densityPx
        val deckHalfSpanPx = availableHalfCorridor.coerceAtMost(maxDeckHalfPx)
        val extraSlackPx = ((availableHalfCorridor - deckHalfSpanPx) * 2f).coerceAtLeast(0f)
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f - extraSlackPx * 0.14f

        // Steady vertical wave amplitude (never shrinks/jumps vertically during horizontal zoom!)
        val amplitudePx = (deckHalfSpanPx * (if (isCompactLandscape) 0.42f else 0.36f))
            .coerceIn(
                (if (isCompactLandscape) 10f else 13f) * densityPx,
                (if (isCompactLandscape) 22f else 30f) * densityPx
            )

        val upperDeckBeakY = (centerYPx - deckHalfSpanPx - dockNeckPx)
            .coerceAtLeast(topRulerHeightPx + totalCardBoxHeightPx)
        val lowerDeckBeakY = (centerYPx + deckHalfSpanPx + dockNeckPx)
            .coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)

        val twinPoleOffset2Px = 8f * densityPx
        val twinPoleOffset3PlusPx = 11.5f * densityPx
        val singleNodeRadiusPx = 9.5f * densityPx
        val capsuleHalfWPx = 9.5f * densityPx
        val capsuleHalfH2Px = 15.5f * densityPx
        val capsuleHalfH3PlusPx = 19.5f * densityPx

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

        // =========================================================================================
        // TIER 2: @Immutable CARD MODELS (NO zoomScale key -> 0 Card Recompositions during zoom!!)
        // =========================================================================================
        val primaryColorArgb = MaterialTheme.colorScheme.primary.value.toLong()
        val zoneId = remember { ZoneId.systemDefault() }
        val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
        val cardModels = remember(upperFrontNodes, lowerFrontNodes, nowMinuteBucket, focusedTaskId, primaryColorArgb, cardBodyHeightDp, isCompactLandscape) {
            fun toModel(node: WaveNodeLayout, isPeak: Boolean): HorizontalCardModel {
                val task = node.taskWithDetails.task
                val cat = node.taskWithDetails.category
                val clock = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).format(clockFormatter)
                val countdown = UrgencyCalculator.formatCountdown(
                    targetMillis = node.timestampMillis,
                    nowMillis = nowMillis,
                    nodeType = node.nodeType,
                    isCompleted = task.isCompleted
                )
                val tier = cardTierFor(node)
                return HorizontalCardModel(
                    nodeKey = node.nodeKey,
                    taskId = task.id,
                    columnIndex = node.columnIndex,
                    title = task.title,
                    timeClockOnly = clock,
                    shortTypeLabel = node.nodeType.shortLabel,
                    countdownText = countdown,
                    categoryName = cat?.name,
                    categoryColorArgb = cat?.colorHex ?: 0xFF38BDF8L,
                    isStart = node.nodeType == TimelineNodeType.START,
                    isPaired = node.isPaired,
                    isCompleted = task.isCompleted,
                    isDimmed = node.isDimmed,
                    urgency = node.urgency,
                    completedSubtasks = node.taskWithDetails.completedSubtaskCount,
                    totalSubtasks = node.taskWithDetails.totalSubtaskCount,
                    extraStackedCount = (node.sameDeckSimultaneousCount - 1).coerceAtLeast(0),
                    isFocused = focusedTaskId == task.id,
                    isPeak = isPeak,
                    tier = tier,
                    cardHeightDp = cardHeightDpFor(tier)
                )
            }
            buildList(upperFrontNodes.size + lowerFrontNodes.size) {
                upperFrontNodes.forEach { add(toModel(it, isPeak = true)) }
                lowerFrontNodes.forEach { add(toModel(it, isPeak = false)) }
            }
        }

        val maxMappedX = remember(timeColumns, layout.nowXDp, zoomScale, startOffsetPx, densityPx) {
            val lastColX = timeColumns.maxOfOrNull { mapNodeX(it.xDp) } ?: startOffsetPx
            maxOf(lastColX, mapNodeX(layout.nowXDp))
        }
        val minCardGapPx = 8f * densityPx
        val maxDeckCards = maxOf(upperFrontNodes.size, lowerFrontNodes.size)
        val requiredDeckWidthPx = if (maxDeckCards > 0) {
            maxDeckCards * cardWidthPx + (maxDeckCards - 1) * minCardGapPx + 48f * densityPx
        } else {
            0f
        }
        val totalWidthPx = maxOf(
            viewportWidthPx + 80f * densityPx,
            maxMappedX + 184f * densityPx,
            requiredDeckWidthPx
        )
        val totalWidthDp = with(density) { totalWidthPx.toDp() }
        val regularLaneStepPx = 6.8f * densityPx

        // =========================================================================================
        // TIER 3: ULTRA-FAST STAGE GEOMETRY CACHE
        // - O(N) zero-binary-search wave path & 20-pt silky rainbow arches (< 0.2ms!)
        // - Skips PillPlacer & 24-lane portal re-solving during active pinch/zoom -> LOCKED 120fps!
        // - Solves zero-occlusion pills & exact portal lanes ONCE on settle!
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

            // Column i sits at EXACT integer phase u = i -> 0 binary searches for column Ys!
            val columnYsPx = timeColumns.indices.map { i ->
                WaveLayoutEngine.morphedWaveYForPhase(
                    u = i.toDouble(),
                    centerY = centerYPx,
                    amplitude = amplitudePx,
                    fromStyle = previousStyle,
                    toStyle = curveStyle,
                    progress = morphProgress
                )
            }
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
                val baseSy = sn?.let { columnYsPx.getOrNull(it.columnIndex) } ?: evalWaveY(sx)
                val baseEy = dn?.let { columnYsPx.getOrNull(it.columnIndex) } ?: evalWaveY(ex)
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
                densityScale = densityPx,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )

            // Long-span anchors: evaluate ACTUAL geometric clearance to pick optimal capsule pole;
            // 2+ long-span portals launching in the same direction alternate poles cleanly (never stacking
            // both onto PEAK in a 3-node simultaneous group!), with opposite-pole fallback if walled in!
            val portalBaseTailPx = (44f * zoomScale.coerceIn(0.90f, 1.05f)) * densityPx
            val longStartPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            val longEndPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            val altLongStartPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            val altLongEndPts = HashMap<Long, GeoPoint>(longSpanArcs.size)
            val startColSlotSeen = HashMap<Int, Int>()
            val endColSlotSeen = HashMap<Int, Int>()
            val startColFirstPole = HashMap<Int, Float>()
            val endColFirstPole = HashMap<Int, Float>()
            for (arc in longSpanArcs) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sx = mapNodeX(arc.startXDp)
                val ex = mapNodeX(arc.endXDp)
                val baseSy = sn?.let { columnYsPx.getOrNull(it.columnIndex) } ?: evalWaveY(sx)
                val baseEy = dn?.let { columnYsPx.getOrNull(it.columnIndex) } ?: evalWaveY(ex)
                val snSize = sn?.simultaneousGroupSize ?: 1
                val dnSize = dn?.simultaneousGroupSize ?: 1
                val sy = if (snSize >= 2 && sn != null) {
                    val poleOff = twinPoleOffsetFor(snSize)
                    val colIdx = sn.columnIndex
                    val slotInCol = startColSlotSeen[colIdx] ?: 0
                    startColSlotSeen[colIdx] = slotInCol + 1
                    val firstSign = startColFirstPole.getOrPut(colIdx) {
                        StarBridgeGeometry.pickOptimalLongPortalPoleSign(
                            anchorX = sx,
                            isStart = true,
                            probeTailPx = portalBaseTailPx + 12f * densityPx,
                            regularBridges = resolvedRegularBridges,
                            horizonArchFactor = horizonArchFactor,
                            defaultUpper = true,
                            anchorBaseY = baseSy,
                            poleOffsetPx = poleOff,
                            regularLaneStepPx = regularLaneStepPx,
                            evalWaveY = ::evalWaveY
                        )
                    }
                    val sign = if (slotInCol % 2 == 0) firstSign else -firstSign
                    altLongStartPts[arc.taskId] = GeoPoint(sx, baseSy - sign * poleOff)
                    baseSy + sign * poleOff
                } else baseSy
                val ey = if (dnSize >= 2 && dn != null) {
                    val poleOff = twinPoleOffsetFor(dnSize)
                    val colIdx = dn.columnIndex
                    val slotInCol = endColSlotSeen[colIdx] ?: 0
                    endColSlotSeen[colIdx] = slotInCol + 1
                    val firstSign = endColFirstPole.getOrPut(colIdx) {
                        StarBridgeGeometry.pickOptimalLongPortalPoleSign(
                            anchorX = ex,
                            isStart = false,
                            probeTailPx = portalBaseTailPx + 12f * densityPx,
                            regularBridges = resolvedRegularBridges,
                            horizonArchFactor = horizonArchFactor,
                            defaultUpper = true,
                            anchorBaseY = baseEy,
                            poleOffsetPx = poleOff,
                            regularLaneStepPx = regularLaneStepPx,
                            evalWaveY = ::evalWaveY
                        )
                    }
                    val sign = if (slotInCol % 2 == 0) firstSign else -firstSign
                    altLongEndPts[arc.taskId] = GeoPoint(ex, baseEy - sign * poleOff)
                    baseEy + sign * poleOff
                } else baseEy
                longStartPts[arc.taskId] = GeoPoint(sx, sy)
                longEndPts[arc.taskId] = GeoPoint(ex, ey)
            }

            val portalMinTailPx = 28f * densityPx
            val portalFadeTipPx = 10f * densityPx
            val upperSafeTopY = upperDeckBeakY + 12f * densityPx
            val lowerSafeBottomY = lowerDeckBeakY - 12f * densityPx

            val resolvedLongPortals = if (isZoomInteracting && settledPortalLaneDeltaCache.isNotEmpty()) {
                // O(1) ultra-fast portal projection during active pinch/zoom!
                longSpanArcs.mapNotNull { arc ->
                    val sp = longStartPts[arc.taskId] ?: return@mapNotNull null
                    val ep = longEndPts[arc.taskId] ?: return@mapNotNull null
                    val sx = min(sp.x, ep.x)
                    val ex = max(sp.x, ep.x)
                    val sy = if (sp.x <= ep.x) sp.y else ep.y
                    val ey = if (sp.x <= ep.x) ep.y else sp.y
                    val spanW = ex - sx
                    if (spanW < 24f * densityPx) return@mapNotNull null
                    val cachedDelta = settledPortalLaneDeltaCache[arc.taskId]
                    val startDelta = cachedDelta?.first ?: (-22f * densityPx)
                    val endDelta = cachedDelta?.second ?: (-22f * densityPx)
                    val startTail = portalBaseTailPx.coerceAtMost(spanW * 0.24f).coerceAtLeast(portalMinTailPx.coerceAtMost(spanW * 0.28f))
                    val endTail = portalBaseTailPx.coerceAtMost(spanW * 0.24f).coerceAtLeast(portalMinTailPx.coerceAtMost(spanW * 0.28f))
                    ResolvedHorizontalPortal(
                        arc = arc,
                        sx = sx,
                        sy = sy,
                        ex = ex,
                        ey = ey,
                        startLaneY = (sy + startDelta).coerceIn(upperSafeTopY, lowerSafeBottomY),
                        startTailLen = startTail,
                        endLaneY = (ey + endDelta).coerceIn(upperSafeTopY, lowerSafeBottomY),
                        endTailLen = endTail,
                        fadeTipPx = portalFadeTipPx,
                        focusedLaneY = upperSafeTopY
                    )
                }
            } else {
                val solved = StarBridgeGeometry.resolveHorizontalLongPortals(
                    longArcs = longSpanArcs,
                    startPoints = longStartPts,
                    endPoints = longEndPts,
                    sortedColumnXs = columnXsPx,
                    regularBridges = resolvedRegularBridges,
                    horizonArchFactor = horizonArchFactor,
                    regularLaneStepPx = regularLaneStepPx,
                    upperSafeTopY = upperSafeTopY,
                    lowerSafeBottomY = lowerSafeBottomY,
                    waveClearPx = (if (isCompactLandscape) 10f else 13f) * densityPx,
                    bridgeAvoidPx = 9f * densityPx,
                    baseTailLenPx = portalBaseTailPx,
                    minTailLenPx = portalMinTailPx,
                    fadeTipPx = portalFadeTipPx,
                    nodeObstacles = nodeObstacles,
                    evalWaveY = ::evalWaveY,
                    densityScale = densityPx,
                    alternateStartPoints = altLongStartPts,
                    alternateEndPoints = altLongEndPts
                )
                solved.forEach { p ->
                    settledPortalLaneDeltaCache[p.arc.taskId] = (p.startLaneY - p.sy) to (p.endLaneY - p.ey)
                }
                solved
            }

            // Resolve non-overlapping deck card X positions + placement map (0 card recompositions!)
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

            val cardPlacements = HashMap<String, HorizontalCardPlacement>(upperFrontNodes.size + lowerFrontNodes.size)
            val tetherObstacles = ArrayList<VerticalTetherObstacle>(upperFrontNodes.size + lowerFrontNodes.size)
            val tetherDraws = ArrayList<CachedHorizontalTetherDraw>(upperFrontNodes.size + lowerFrontNodes.size)
            val peekClearPx = with(density) { peekClearanceDp.toPx() }
            val bentThresholdPx = 2.5f * densityPx

            val upperNodeXs = upperFrontNodes.map { node -> columnXsPx.getOrElse(node.columnIndex) { mapNodeX(node.xDp) } }
            val upperBeakXs = upperFrontNodes.indices.map { i ->
                val frac = ((upperNodeXs[i] - upperCardLefts[i]) / cardWidthPx).coerceIn(0.18f, 0.82f)
                upperCardLefts[i] + cardWidthPx * frac
            }
            val upperBendFracs = StarBridgeGeometry.computeStaggeredTetherBendFracs(upperBeakXs, upperNodeXs, bentThresholdPx)

            val lowerNodeXs = lowerFrontNodes.map { node -> columnXsPx.getOrElse(node.columnIndex) { mapNodeX(node.xDp) } }
            val lowerBeakXs = lowerFrontNodes.indices.map { i ->
                val frac = ((lowerNodeXs[i] - lowerCardLefts[i]) / cardWidthPx).coerceIn(0.18f, 0.82f)
                lowerCardLefts[i] + cardWidthPx * frac
            }
            val lowerBendFracs = StarBridgeGeometry.computeStaggeredTetherBendFracs(lowerBeakXs, lowerNodeXs, bentThresholdPx)

            fun addCardAndTether(node: WaveNodeLayout, cardLeftPx: Float, isPeak: Boolean, bendFrac: Float) {
                val nx = columnXsPx.getOrElse(node.columnIndex) { mapNodeX(node.xDp) }
                val ny = columnYsPx.getOrElse(node.columnIndex) { evalWaveY(nx) }
                val beakFrac = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
                val beakX = cardLeftPx + cardWidthPx * beakFrac
                val tier = cardTierFor(node)
                val thisCardHeightPx = with(density) { cardHeightDpFor(tier).toPx() }
                val baseDockY = evalCardBeakTipY(ny, isPeak)
                val liftPx = organicOutwardLiftPx(node, tier)
                val cardTopPx = if (isPeak) {
                    (baseDockY - liftPx - thisCardHeightPx).coerceAtLeast(topRulerHeightPx + peekClearPx)
                } else {
                    (baseDockY + liftPx).coerceAtMost(viewportHeightPx - bottomMarginPx - peekClearPx - thisCardHeightPx)
                }
                val actualDockY = if (isPeak) cardTopPx + thisCardHeightPx else cardTopPx
                cardPlacements[node.nodeKey] = HorizontalCardPlacement(
                    leftPx = cardLeftPx.roundToInt(),
                    topPx = cardTopPx.roundToInt(),
                    beakFractionX = beakFrac
                )

                val poleEdgeOffset = if (node.simultaneousGroupSize >= 2) {
                    twinPoleOffsetFor(node.simultaneousGroupSize) + 6f * densityPx
                } else {
                    9f * densityPx
                }
                val nodeEdgeY = if (isPeak) ny - poleEdgeOffset else ny + poleEdgeOffset
                if (!isZoomInteracting) {
                    tetherObstacles.add(
                        VerticalTetherObstacle(
                            beakX = beakX,
                            beakY = actualDockY,
                            nodeX = nx,
                            nodeY = nodeEdgeY,
                            bendFrac = bendFrac
                        )
                    )
                }
                val validDir = (isPeak && actualDockY < nodeEdgeY) || (!isPeak && actualDockY > nodeEdgeY)
                val tetherLen = abs(nodeEdgeY - actualDockY)
                val path = Path().apply {
                    if (validDir) {
                        moveTo(beakX, actualDockY)
                        if (abs(beakX - nx) < 1.5f) {
                            lineTo(nx, nodeEdgeY)
                        } else {
                            val bendY = actualDockY + (nodeEdgeY - actualDockY) * bendFrac
                            cubicTo(beakX, bendY, nx, bendY, nx, nodeEdgeY)
                        }
                    }
                }
                tetherDraws.add(
                    CachedHorizontalTetherDraw(node, isPeak, nx, beakX, actualDockY, nodeEdgeY, validDir, tetherLen, path)
                )
            }
            upperFrontNodes.forEachIndexed { idx, node -> addCardAndTether(node, upperCardLefts[idx], true, upperBendFracs[idx]) }
            lowerFrontNodes.forEachIndexed { idx, node -> addCardAndTether(node, lowerCardLefts[idx], false, lowerBendFracs[idx]) }

            // Ultra-fast O(N) zero-binary-search base wave path (10 pts/segment!)
            val baseWavePath = buildSegmentHorizontalWavePath(
                totalWidthPx = totalWidthPx,
                columnXsPx = columnXsPx,
                startOffsetPx = startOffsetPx,
                halfWavePx = halfWavePx,
                centerYPx = centerYPx,
                amplitudePx = amplitudePx,
                fromStyle = previousStyle,
                toStyle = curveStyle,
                morphProgress = morphProgress
            )
            val washPath = Path().apply {
                addPath(baseWavePath)
                lineTo(totalWidthPx, centerYPx + amplitudePx + 16f * densityPx)
                lineTo(0f, centerYPx + amplitudePx + 16f * densityPx)
                close()
            }

            // Ultra-fast silky Rainbow Bridge paths with seamless C2 endpoint turnouts for offset wavy/demoted lanes!
            // Layered draw order: quiet folded overflow -> demoted wave tracks -> sky arches -> focused Hero on top!
            val orderedBridges = resolvedRegularBridges.sortedBy { b ->
                when {
                    focusedTaskId == b.arc.taskId -> 3
                    (if (horizonArchFactor > 0.5f) b.isOverflowFolded else b.arc.isOverflowFolded) -> 0
                    b.isDemotedToTrack -> 1
                    else -> 2
                }
            }
            val bridgeDraws = orderedBridges.map { bridge ->
                val (startDelta, endDelta) = computeHorizontalBridgeTurnoutDeltas(
                    bridge = bridge,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularLaneStepPx,
                    baseWaveY = ::evalWaveY
                )
                val turnoutLenPx = 18f * densityPx
                fun arcY(x: Float) = evalVisualHorizontalBridgeY(
                    bridge = bridge,
                    x = x,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = regularLaneStepPx,
                    turnoutLenPx = turnoutLenPx,
                    startDelta = startDelta,
                    endDelta = endDelta,
                    baseWaveY = ::evalWaveY
                )
                val samples = when {
                    (bridge.hasCoupledRibbon || bridge.coupledStarYs != null) && horizonArchFactor > 0.05f ->
                        (bridge.coupledStarYs?.lastIndex ?: 40).coerceIn(40, 88)
                    !bridge.isDemotedToTrack && horizonArchFactor > 0.99f -> 28
                    else -> (bridge.arc.slotDistance * 18).coerceIn(40, 128)
                }
                val fullPath = buildFixedSampleHorizontalPath(bridge.sx, bridge.ex, samples, ::arcY)
                val arc = bridge.arc
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedX = StarBridgeGeometry.computeAlignedProgressPos(bridge.sx, bridge.ex, nowXPx)
                val alignedY = arcY(alignedX)
                val elapsedSamples = max(8, ((alignedX - bridge.sx) / (bridge.ex - bridge.sx).coerceAtLeast(1f) * samples).roundToInt())
                val elapsedPath = if (isActiveNow && alignedX > bridge.sx + 1f) {
                    buildFixedSampleHorizontalPath(bridge.sx, alignedX, elapsedSamples, ::arcY)
                } else null
                val remSamples = max(8, samples - elapsedSamples)
                val remainingPath = if (isActiveNow && alignedX < bridge.ex - 1f) {
                    buildFixedSampleHorizontalPath(alignedX, bridge.ex, remSamples, ::arcY)
                } else null

                CachedHorizontalBridgeDraw(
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

            // Ultra-fast Long-Span Portal paths (10 pts/quarter-arch, exact NOW alignment!)
            val portalDraws = resolvedLongPortals.map { portal ->
                val arc = portal.arc
                val startEndX = portal.sx + portal.startTailLen
                fun launchY(x: Float) = StarBridgeGeometry.evalQuarterArchPortalY(
                    x, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true
                )
                val launchFull = buildFixedSampleHorizontalPath(portal.sx, startEndX, 10, ::launchY)
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val launchInsideNow = isActiveNow && nowXPx > portal.sx + 1f && nowXPx < startEndX - 1f
                val launchLit = if (launchInsideNow) buildFixedSampleHorizontalPath(portal.sx, nowXPx, 8, ::launchY) else null
                val launchFuture = if (launchInsideNow) buildFixedSampleHorizontalPath(nowXPx, startEndX, 8, ::launchY) else null
                val launchNowPt = if (launchInsideNow) Offset(nowXPx, launchY(nowXPx)) else null

                val endStartX = portal.ex - portal.endTailLen
                fun landY(x: Float) = StarBridgeGeometry.evalQuarterArchPortalY(
                    x, portal.ex, portal.ey, portal.endLaneY, portal.endTailLen, isStart = false
                )
                val landFull = buildFixedSampleHorizontalPath(endStartX, portal.ex, 10, ::landY)
                val landFullyBefore = isActiveNow && nowXPx <= endStartX + 1f
                val landInsideNow = isActiveNow && nowXPx > endStartX + 1f && nowXPx < portal.ex - 1f
                val landLit = if (landInsideNow) buildFixedSampleHorizontalPath(endStartX, nowXPx, 8, ::landY) else null
                val landFuture = if (landInsideNow) buildFixedSampleHorizontalPath(nowXPx, portal.ex, 8, ::landY) else null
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
                    focusedFull = buildFixedSampleHorizontalPath(portal.sx, portal.ex, 28, ::fY)
                    if (isActiveNow) {
                        val alignedFX = StarBridgeGeometry.computeAlignedProgressPos(portal.sx, portal.ex, nowXPx)
                        if (alignedFX > portal.sx + 1f) focusedLit = buildFixedSampleHorizontalPath(portal.sx, alignedFX, 18, ::fY)
                        if (alignedFX < portal.ex - 1f) focusedFuture = buildFixedSampleHorizontalPath(alignedFX, portal.ex, 18, ::fY)
                        focusedNowPt = Offset(alignedFX, fY(alignedFX))
                    }
                }

                CachedHorizontalPortalDraw(
                    portal = portal,
                    launchFullPath = launchFull,
                    launchLitPath = launchLit,
                    launchFuturePath = launchFuture,
                    launchNowPt = launchNowPt,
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

            // Zero-Occlusion Micro-Pills: SKIPPED during active pinch/zoom (0ms!), solved ONCE on settle!
            val pillLodAlpha = ((zoomScale - 0.80f) / 0.14f).coerceIn(0f, 1f)
            val placedPills = mutableListOf<PlacedHorizontalMicroPill>()
            if (!isZoomInteracting && (pillLodAlpha >= 0.05f || focusedTaskId != null)) {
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

                resolvedRegularBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val isSuppressed = if (horizonArchFactor >= 0.5f) {
                        bridge.isDemotedToTrack || bridge.isOverflowFolded
                    } else {
                        arc.isOverflowFolded
                    }
                    if (isSuppressed && !isTaskFocused) return@forEach
                    val effectiveLod = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val measured = premeasured.regularDurations[arc.taskId] ?: return@forEach
                    if (bridge.ex - bridge.sx < 72f * densityPx) return@forEach

                    val catColor = Color(arc.categoryColorHex)
                    val pillW = measured.widthPx
                    val pillH = measured.heightPx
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

                    pillPlacer.tryPlace(
                        candidates = candidates,
                        widthPx = pillW,
                        heightPx = pillH,
                        anchor = GeoPoint(midX, midY + preferOuterDir * (halfH + 8f * densityPx)),
                        allowNowLineFallback = true
                    )?.let { chosen ->
                        placedPills.add(
                            PlacedHorizontalMicroPill(
                                key = "dur_${arc.taskId}",
                                label = measured.text,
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
                }

                resolvedLongPortals.forEach { portal ->
                    val arc = portal.arc
                    val isTaskFocused = focusedTaskId == arc.taskId
                    val effectiveLod = if (isTaskFocused) 1f else pillLodAlpha
                    if (effectiveLod < 0.05f) return@forEach
                    val startMeasured = premeasured.portalStarts[arc.taskId] ?: return@forEach
                    val endMeasured = premeasured.portalEnds[arc.taskId] ?: return@forEach
                    val catColor = Color(arc.categoryColorHex)
                    val startNode = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                    val endNode = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]

                    val startW = startMeasured.widthPx
                    val startH = startMeasured.heightPx
                    val startHalfW = startW * 0.5f
                    val startTetherClearX = startHalfW + 9f * densityPx
                    val sideGap = startH * 0.5f + 9f * densityPx
                    val startTipX = portal.sx + portal.startTailLen + portal.startFadeTipPx
                    val startIsUpper = portal.startLaneY < evalWaveY(portal.sx + portal.startTailLen * 0.5f)
                    val startSimultaneous = (startNode?.simultaneousGroupSize ?: 1) >= 2
                    val startSameSideYs = if (startIsUpper) {
                        listOf(portal.startLaneY - sideGap, portal.startLaneY + sideGap, upperBayY, portal.sy - 24f * densityPx, centerYPx - 22f * densityPx)
                    } else {
                        listOf(portal.startLaneY + sideGap, portal.startLaneY - sideGap, lowerBayY, portal.sy + 24f * densityPx, centerYPx + 22f * densityPx)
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
                                label = startMeasured.text,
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

                    val endW = endMeasured.widthPx
                    val endH = endMeasured.heightPx
                    val endHalfW = endW * 0.5f
                    val endTetherClearX = endHalfW + 9f * densityPx
                    val endSideGap = endH * 0.5f + 9f * densityPx
                    val endTipX = portal.ex - portal.endTailLen - portal.endFadeTipPx
                    val endIsUpper = portal.endLaneY < evalWaveY(portal.ex - portal.endTailLen * 0.5f)
                    val endSimultaneous = (endNode?.simultaneousGroupSize ?: 1) >= 2
                    val endSameSideYs = if (endIsUpper) {
                        listOf(portal.endLaneY - endSideGap, portal.endLaneY + endSideGap, upperBayY, portal.ey - 24f * densityPx, centerYPx - 22f * densityPx)
                    } else {
                        listOf(portal.endLaneY + endSideGap, portal.endLaneY - endSideGap, lowerBayY, portal.ey + 24f * densityPx, centerYPx + 22f * densityPx)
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
                                label = endMeasured.text,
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
                        val chkMeasured = premeasured.portalCheckpoints[arc.taskId]
                        if (chkMeasured != null) {
                            val stepPx = 380f * densityPx
                            val minEdgePx = 170f * densityPx
                            var cursorX = portal.sx + max(stepPx, minEdgePx)
                            var chkIdx = 0
                            while (cursorX < portal.ex - minEdgePx) {
                                val linkY = StarBridgeGeometry.evalFocusedLongLinkY(
                                    cursorX, portal.sx, portal.sy, portal.ex, portal.ey, portal.focusedLaneY
                                )
                                pillPlacer.tryPlace(
                                    candidates = listOf(
                                        GeoPoint(cursorX, linkY + chkMeasured.heightPx * 0.5f + 8f * densityPx),
                                        GeoPoint(cursorX, linkY + chkMeasured.heightPx * 0.5f + 16f * densityPx),
                                        GeoPoint(cursorX, lowerBayY)
                                    ),
                                    widthPx = chkMeasured.widthPx,
                                    heightPx = chkMeasured.heightPx,
                                    anchor = GeoPoint(cursorX, linkY + chkMeasured.heightPx * 0.5f + 8f * densityPx),
                                    allowNowLineFallback = true
                                )?.let { pos ->
                                    placedPills.add(
                                        PlacedHorizontalMicroPill(
                                            key = "pchk_${arc.taskId}_${chkIdx++}",
                                            label = chkMeasured.text,
                                            accentColor = catColor,
                                            widthPx = chkMeasured.widthPx,
                                            heightPx = chkMeasured.heightPx,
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
            }

            // Non-overlapping Top Ruler Day Markers using pre-measured widths (0 TextMeasurer calls!)
            val nowW = premeasured.nowPill.widthPx
            val placedRulerSpans = ArrayList<Pair<Float, Float>>(layout.dayMarkers.size + 1)
            val rulerGapPx = 8f * densityPx
            val nowLeftPx = (nowXPx - nowW * 0.5f).coerceIn(8f, (totalWidthPx - nowW - 8f).coerceAtLeast(8f))
            placedRulerSpans.add(nowLeftPx to (nowLeftPx + nowW))
            val placedDayMarkers = ArrayList<PlacedRulerDayMarker>(layout.dayMarkers.size)
            layout.dayMarkers.forEachIndexed { idx, marker ->
                val dm = premeasured.dayMarkers.getOrNull(idx) ?: return@forEachIndexed
                val markerXPx = mapNodeX(marker.xDp)
                val mLeft = (markerXPx - dm.widthPx * 0.5f).coerceIn(8f, (totalWidthPx - dm.widthPx - 8f).coerceAtLeast(8f))
                val mRight = mLeft + dm.widthPx
                val collides = placedRulerSpans.any { (l, r) -> mLeft - rulerGapPx < r && mRight + rulerGapPx > l }
                if (!collides) {
                    placedRulerSpans.add(mLeft to mRight)
                    placedDayMarkers.add(PlacedRulerDayMarker("day_${idx}_${marker.label}", marker.label, marker.isToday, mLeft, dm.widthPx, dm.heightPx))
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
                tetherDraws = tetherDraws,
                cardPlacements = cardPlacements,
                placedPills = placedPills,
                placedDayMarkers = placedDayMarkers,
                nowLeftPx = nowLeftPx,
                nowXPx = nowXPx,
                nowYPx = nowYPx
            )
        }

        // Update placement state without triggering HorizontalCardsLayer recomposition!
        val cardPlacementsState = remember { mutableStateOf<Map<String, HorizontalCardPlacement>>(emptyMap()) }
        cardPlacementsState.value = stage.cardPlacements

        // Smooth anchored button zoom (+/- / 100%)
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
                isZoomInteracting = true
                try {
                    animate(
                        initialValue = startZoom,
                        targetValue = clamped,
                        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                    ) { value, _ ->
                        val targetScroll = StarBridgeGeometry.computeAnchoredHorizontalScrollPx(
                            anchorWorldPx = anchorWorldPx,
                            anchorViewportPx = focalViewportX,
                            startOffsetPx = startOffsetPx,
                            newZoom = value
                        )
                        applyAnchoredHorizontalZoom(value, targetScroll)
                    }
                } finally {
                    isZoomInteracting = false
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

        val dotSpacingPx = 28f * densityPx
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

        // Fixed Parallax Atmospheric Backdrop (1 GPU drawPoints call!)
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

        val haptic = LocalHapticFeedback.current
        val scratchPath = remember { Path() }
        val latestStage by rememberUpdatedState(stage)
        val latestTimeColumns by rememberUpdatedState(timeColumns)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)
        val latestHorizonArchFactor by rememberUpdatedState(horizonArchFactor)
        val latestHalfWavePx by rememberUpdatedState(halfWavePx)
        val latestCenterYPx by rememberUpdatedState(centerYPx)
        val latestAmplitudePx by rememberUpdatedState(amplitudePx)
        val latestPreviousStyle by rememberUpdatedState(previousStyle)
        val latestCurveStyle by rememberUpdatedState(curveStyle)
        val latestMorphProgress by rememberUpdatedState(morphProgress)
        val latestOnNodeClick by rememberUpdatedState(onNodeClick)
        val latestOnNodeFocusToggle by rememberUpdatedState(onNodeFocusToggle)
        val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)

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
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                    .onPlaced {
                        // Safety catch-up ONLY when zooming in past previous maxValue near right edge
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
                // 1. Kinetic Vector Layer — Viewport-Culled + Pre-Built Cached Paths!
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            fun findHitBridgeTaskId(offset: Offset, hitTolPx: Float): Long? {
                                val s = latestStage
                                val hitLong = s.resolvedPortals
                                    .mapNotNull { p ->
                                        val startDist = if (offset.x in p.sx..(p.sx + p.startTailLen + p.startFadeTipPx)) {
                                            abs(offset.y - StarBridgeGeometry.evalQuarterArchPortalY(offset.x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true))
                                        } else Float.POSITIVE_INFINITY
                                        val endDist = if (offset.x in (p.ex - p.endTailLen - p.endFadeTipPx)..p.ex) {
                                            abs(offset.y - StarBridgeGeometry.evalQuarterArchPortalY(offset.x, p.ex, p.ey, p.endLaneY, p.endTailLen, isStart = false))
                                        } else Float.POSITIVE_INFINITY
                                        val d = min(startDist, endDist)
                                        if (d <= hitTolPx) p to d else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                                if (hitLong != null) return hitLong.arc.taskId

                                val evalW: (Float) -> Float = { x ->
                                    val u = WaveLayoutEngine.wavePhaseU(x, s.columnXsPx, latestStartOffsetPx, latestHalfWavePx)
                                    WaveLayoutEngine.morphedWaveYForPhase(
                                        u, latestCenterYPx, latestAmplitudePx, latestPreviousStyle, latestCurveStyle, latestMorphProgress
                                    )
                                }
                                return s.resolvedBridges
                                    .mapNotNull { bridge ->
                                        if (offset.x in (bridge.sx - 10f)..(bridge.ex + 10f)) {
                                            val wy = StarBridgeGeometry.evalHorizontalBridgeY(
                                                bridge = bridge,
                                                x = offset.x,
                                                horizonArchFactor = latestHorizonArchFactor,
                                                laneStepPx = regularLaneStepPx,
                                                baseWaveY = evalW
                                            )
                                            val d = abs(offset.y - wy)
                                            if (d <= hitTolPx) {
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
                                    val hitRadiusPx = 32.dp.toPx()
                                    var bestColIdx = -1
                                    var bestColDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx.getOrNull(i) ?: continue
                                        val cy = s.columnYsPx.getOrNull(i) ?: continue
                                        val d = hypot(pressOffset.x - cx, pressOffset.y - cy)
                                        if (d < bestColDist) {
                                            bestColDist = d
                                            bestColIdx = i
                                        }
                                    }
                                    if (bestColIdx >= 0 && bestColDist <= hitRadiusPx) {
                                        val hitCol = cols[bestColIdx]
                                        val colY = s.columnYsPx.getOrElse(bestColIdx) { latestCenterYPx }
                                        val targetNode = if (hitCol.nodes.size >= 2) {
                                            val upper = hitCol.nodes.firstOrNull { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }
                                                ?: hitCol.nodes.first()
                                            val lower = hitCol.nodes.firstOrNull { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
                                                ?: hitCol.nodes.last()
                                            val pressedUpper = pressOffset.y <= colY
                                            val primary = if (pressedUpper) upper else lower
                                            val secondary = if (pressedUpper) lower else upper
                                            when {
                                                primary.isPaired -> primary
                                                secondary.isPaired -> secondary
                                                else -> hitCol.nodes.firstOrNull { it.isPaired } ?: primary
                                            }
                                        } else {
                                            hitCol.nodes.first()
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(targetNode.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }

                                    val hitBridgeTask = findHitBridgeTaskId(pressOffset, 16.dp.toPx())
                                    if (hitBridgeTask != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(hitBridgeTask)
                                    }
                                },
                                onTap = { tapOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val hitRadiusPx = 28.dp.toPx()
                                    var bestColIdx = -1
                                    var bestColDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx.getOrNull(i) ?: continue
                                        val cy = s.columnYsPx.getOrNull(i) ?: continue
                                        val d = hypot(tapOffset.x - cx, tapOffset.y - cy)
                                        if (d < bestColDist) {
                                            bestColDist = d
                                            bestColIdx = i
                                        }
                                    }
                                    if (bestColIdx >= 0 && bestColDist <= hitRadiusPx) {
                                        val hitCol = cols[bestColIdx]
                                        if (hitCol.nodes.size >= 2) {
                                            latestOnOpenCluster(hitCol)
                                        } else {
                                            latestOnNodeClick(hitCol.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }

                                    val hitBridgeTask = findHitBridgeTaskId(tapOffset, 14.dp.toPx())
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
                    val visLeft = scrollState.value - 140f
                    val visRight = scrollState.value + viewportWidthPx + 140f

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

                    stage.tetherDraws.forEach { t ->
                        if (max(t.nx, t.beakX) < visLeft || min(t.nx, t.beakX) > visRight) return@forEach
                        val accent = if (t.node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val isTaskFocused = focusedTaskId == t.node.taskWithDetails.task.id
                        val alpha = when {
                            isTaskFocused -> 1f
                            t.node.isDimmed -> 0.16f
                            t.node.taskWithDetails.task.isCompleted -> 0.36f
                            else -> 0.90f
                        }
                        val isBent = abs(t.beakX - t.nx) > 2.5.dp.toPx()
                        if (t.validDir) {
                            val topY = min(t.beakTipY, t.nodeEdgeY)
                            val bottomY = max(t.beakTipY, t.nodeEdgeY)
                            when {
                                isBent || isTaskFocused -> {
                                    // Base luminous halo behind bridges (foreground crystal pass renders crisp core on top!)
                                    drawPath(
                                        path = t.path,
                                        color = accent.copy(alpha = (if (isTaskFocused) 0.30f else 0.22f) * alpha),
                                        style = Stroke(width = (if (isTaskFocused) 6.dp else 5.2.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                    drawPath(
                                        path = t.path,
                                        color = accent.copy(alpha = 0.94f * alpha),
                                        style = Stroke(width = (if (isTaskFocused) 2.dp else 1.8.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                                horizonArchFactor > 0.35f && t.tetherLen > 18.dp.toPx() -> {
                                    // Straight tether in Star Bridge sky: clear refined continuous gradient filament
                                    drawPath(
                                        path = t.path,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                accent.copy(alpha = 0.78f * alpha),
                                                accent.copy(alpha = 0.56f * alpha),
                                                accent.copy(alpha = 0.80f * alpha)
                                            ),
                                            startY = topY,
                                            endY = bottomY
                                        ),
                                        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                else -> {
                                    drawPath(
                                        path = t.path,
                                        color = accent.copy(alpha = 0.86f * alpha),
                                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                        }
                        if (!isBent && !isTaskFocused) {
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = 1.9.dp.toPx(),
                                center = Offset(t.beakX, t.beakTipY)
                            )
                        }
                    }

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

                    stage.portalDraws.forEach { pd ->
                        val p = pd.portal
                        val focused = focusedTaskId == p.arc.taskId
                        if (!focused && p.sx + p.startTailLen + p.startFadeTipPx < visLeft && p.ex - p.endTailLen - p.endFadeTipPx > visRight) {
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

                    // Foreground clarity pass for bent & focused card guide tethers: renders unmistakably
                    // crisp theme-aware luminous fiber + dual anchor pins ABOVE bridges (below nodes)!
                    val isDarkCanvas = waveColors.canvasBackgroundTop.luminance() < 0.45f
                    stage.tetherDraws.forEach { t ->
                        if (max(t.nx, t.beakX) < visLeft || min(t.nx, t.beakX) > visRight) return@forEach
                        val isTaskFocused = focusedTaskId == t.node.taskWithDetails.task.id
                        val isBent = abs(t.beakX - t.nx) > 2.5.dp.toPx()
                        if (!isBent && !isTaskFocused) return@forEach
                        val accent = if (t.node.nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        val alpha = when {
                            isTaskFocused -> 1f
                            t.node.isDimmed -> 0.16f
                            t.node.taskWithDetails.task.isCompleted -> 0.38f
                            else -> 0.96f
                        }
                        if (t.validDir) {
                            // Whisper-thin background contrast sheath (non-dimmed only) so bent tethers stay
                            // 100% readable even when sweeping directly over bright matching-color Star Bridges!
                            if (!t.node.isDimmed) {
                                val sheathWidth = if (isDarkCanvas) {
                                    if (isTaskFocused) 3.1.dp else 2.7.dp
                                } else {
                                    if (isTaskFocused) 3.4.dp else 3.0.dp
                                }
                                drawPath(
                                    path = t.path,
                                    color = waveColors.canvasBackgroundBottom.copy(
                                        alpha = (if (isDarkCanvas) 0.36f else 0.68f) * alpha
                                    ),
                                    style = Stroke(width = sheathWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            drawPath(
                                path = t.path,
                                color = accent.copy(alpha = (if (isDarkCanvas) 0.92f else 0.98f) * alpha),
                                style = Stroke(width = (if (isTaskFocused) 1.95.dp else 1.7.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            if (isDarkCanvas) {
                                drawPath(
                                    path = t.path,
                                    color = Color.White.copy(alpha = (if (isTaskFocused) 0.58f else 0.46f) * alpha),
                                    style = Stroke(width = 0.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            // Matching luminous collar pin at node entry so bent curve target is instantly obvious
                            drawCircle(
                                color = accent.copy(alpha = 0.34f * alpha),
                                radius = 3.8.dp.toPx(),
                                center = Offset(t.nx, t.nodeEdgeY)
                            )
                            drawCircle(
                                color = accent.copy(alpha = alpha),
                                radius = 1.9.dp.toPx(),
                                center = Offset(t.nx, t.nodeEdgeY)
                            )
                        }
                        drawCircle(
                            color = accent.copy(alpha = 0.32f * alpha),
                            radius = 4.6.dp.toPx(),
                            center = Offset(t.beakX, t.beakTipY)
                        )
                        drawCircle(
                            color = accent.copy(alpha = alpha),
                            radius = 2.4.dp.toPx(),
                            center = Offset(t.beakX, t.beakTipY)
                        )
                        if (isDarkCanvas) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.72f * alpha),
                                radius = 1.dp.toPx(),
                                center = Offset(t.beakX, t.beakTipY)
                            )
                        }
                    }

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
                                countLayout = premeasured.clusterCountLayouts[colSize],
                                scratchPath = scratchPath
                            )
                        }
                    }
                }

                // 2. ZERO-OCCLUSION MICRO-PILL LAYER (paused during active zoom for locked 120fps!)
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

                // 3. Dedicated Top Ruler Rail
                val rulerTopPx = with(density) { 2.dp.toPx().roundToInt() }
                stage.placedDayMarkers.forEach { marker ->
                    key(marker.key) {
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
                        .size(with(density) { premeasured.nowPill.widthPx.toDp() }, with(density) { premeasured.nowPill.heightPx.toDp() })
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
                            text = premeasured.nowPill.text,
                            style = nowRulerTextStyle,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 4. ISOLATED ZERO-RECOMPOSITION CARDS LAYER (SKIPS 100% of recomposition & measure during zoom!)
                val latestColumnByIndex by rememberUpdatedState(columnByIndex)
                val stableOpenCluster = remember {
                    { colIdx: Int ->
                        latestColumnByIndex[colIdx]?.let { onOpenSimultaneousCluster(it) }
                        Unit
                    }
                }
                HorizontalCardsLayer(
                    cardModels = cardModels,
                    placementsState = cardPlacementsState,
                    cardWidthDp = cardWidthDp,
                    isCompact = isCompactLandscape,
                    onNodeClick = onNodeClick,
                    onNodeFocusToggle = onNodeFocusToggle,
                    onOpenClusterByColIndex = stableOpenCluster,
                    onToggleComplete = onToggleComplete
                )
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
private fun HorizontalCardsLayer(
    cardModels: List<HorizontalCardModel>,
    placementsState: State<Map<String, HorizontalCardPlacement>>,
    cardWidthDp: Dp,
    isCompact: Boolean,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onOpenClusterByColIndex: (Int) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    cardModels.forEach { model ->
        key(model.nodeKey) {
            val beakFractionProvider = remember(model.nodeKey, placementsState) {
                { placementsState.value[model.nodeKey]?.beakFractionX ?: 0.5f }
            }
            val onClick = remember(model.taskId, onNodeClick) { { onNodeClick(model.taskId) } }
            val onLongClick = remember(model.taskId, onNodeFocusToggle, haptic) {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onNodeFocusToggle(model.taskId)
                }
            }
            val onOpenCluster = remember(model.columnIndex, onOpenClusterByColIndex) {
                { onOpenClusterByColIndex(model.columnIndex) }
            }
            val onToggle = remember(model.taskId, model.isCompleted, onToggleComplete) {
                { onToggleComplete(model.taskId, model.isCompleted) }
            }

            SleekWaveNodeCard(
                model = model,
                isCompact = isCompact,
                beakFractionProvider = beakFractionProvider,
                onClick = onClick,
                onLongClick = onLongClick,
                onOpenCluster = onOpenCluster,
                onToggleComplete = onToggle,
                modifier = Modifier
                    .offset {
                        val p = placementsState.value[model.nodeKey]
                        if (p != null) IntOffset(p.leftPx, p.topPx) else IntOffset.Zero
                    }
                    .width(cardWidthDp)
                    .height(model.cardHeightDp)
            )
        }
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

/**
 * Zero-allocation O(N) smooth quadratic-Bezier wave path builder across column segments (20 pts/half-wave).
 * Vector-silky at every zoom level (58%-185%) across Organic Hills, Tide, Ribbon & Pulse!
 */
private fun buildSegmentHorizontalWavePath(
    totalWidthPx: Float,
    columnXsPx: List<Float>,
    startOffsetPx: Float,
    halfWavePx: Float,
    centerYPx: Float,
    amplitudePx: Float,
    fromStyle: WaveCurveStyle,
    toStyle: WaveCurveStyle,
    morphProgress: Float
): Path {
    val path = Path()
    val safeHalf = halfWavePx.coerceAtLeast(1f)
    fun yForU(u: Double) = WaveLayoutEngine.morphedWaveYForPhase(
        u, centerYPx, amplitudePx, fromStyle, toStyle, morphProgress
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

    if (columnXsPx.size <= 1) {
        val anchor = columnXsPx.firstOrNull() ?: startOffsetPx
        val steps = 64
        for (i in 0..steps) {
            val x = totalWidthPx * (i.toFloat() / steps)
            pushPoint(x, yForU(((x - anchor) / safeHalf).toDouble()))
        }
        finish()
        return path
    }
    val firstX = columnXsPx.first()
    val leadSteps = 14
    for (i in 0..leadSteps) {
        val x = firstX * (i.toFloat() / leadSteps)
        pushPoint(x, yForU(((x - firstX) / safeHalf).toDouble()))
    }
    val segSteps = 20
    for (c in 0 until columnXsPx.lastIndex) {
        val x0 = columnXsPx[c]
        val x1 = columnXsPx[c + 1]
        for (k in 1..segSteps) {
            val frac = k.toFloat() / segSteps
            val x = x0 + (x1 - x0) * frac
            pushPoint(x, yForU(c.toDouble() + frac.toDouble()))
        }
    }
    val lastIdx = columnXsPx.lastIndex
    val lastX = columnXsPx[lastIdx]
    val tailSteps = 14
    for (k in 1..tailSteps) {
        val x = lastX + (totalWidthPx - lastX) * (k.toFloat() / tailSteps)
        val u = lastIdx.toDouble() + ((x - lastX) / safeHalf).toDouble()
        pushPoint(x, yForU(u))
    }
    finish()
    return path
}

private fun buildFixedSampleHorizontalPath(
    startX: Float,
    endX: Float,
    samples: Int,
    evalY: (Float) -> Float
): Path {
    val path = Path()
    val safeStart = minOf(startX, endX)
    val safeEnd = maxOf(startX, endX)
    val n = samples.coerceAtLeast(2)
    var prevX = safeStart
    var prevY = evalY(safeStart)
    path.moveTo(prevX, prevY)
    for (i in 1..n) {
        val x = safeStart + (safeEnd - safeStart) * (i.toFloat() / n)
        val y = evalY(x)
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
            endX = startEndX + portal.startFadeTipPx
        ),
        start = Offset(startEndX, portal.startLaneY),
        end = Offset(startEndX + portal.startFadeTipPx, portal.startLaneY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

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
            drawPath(path = cached.landFullPath, color = categoryColor.copy(alpha = 0.14f * baseAlpha), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
            drawPath(
                path = cached.landFullPath,
                brush = landCoreBrush,
                style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f))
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
            startX = endStartX - portal.endFadeTipPx,
            endX = endStartX
        ),
        start = Offset(endStartX - portal.endFadeTipPx, portal.endLaneY),
        end = Offset(endStartX, portal.endLaneY),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), -flowPhase * 22f)
    )

    if (arc.isInProgress && !arc.isDimmed) {
        val sparkMaxX = cached.launchNowPt?.x ?: startEndX
        if (sparkMaxX > portal.sx + 4f) {
            val lx = portal.sx + (sparkMaxX - portal.sx) * (flowPhase * 0.92f)
            val ly = StarBridgeGeometry.evalQuarterArchPortalY(lx, portal.sx, portal.sy, portal.startLaneY, portal.startTailLen, isStart = true)
            drawCircle(color = categoryColor.copy(alpha = 0.50f), radius = 4.2.dp.toPx(), center = Offset(lx, ly))
            drawCircle(color = Color.White.copy(alpha = 0.95f), radius = 1.9.dp.toPx(), center = Offset(lx, ly))
        }
    }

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

/**
 * Precomputes endpoint turnout deltas ONCE per bridge so 40–128 path samples & 120Hz spark draws
 * never repeat redundant endpoint wave evaluations!
 */
private fun computeHorizontalBridgeTurnoutDeltas(
    bridge: ResolvedHorizontalBridge,
    horizonArchFactor: Float,
    laneStepPx: Float,
    baseWaveY: (Float) -> Float
): Pair<Float, Float> {
    if (bridge.ex - bridge.sx <= 2f) return 0f to 0f
    if (horizonArchFactor >= 0.9995f && !bridge.isDemotedToTrack) return 0f to 0f
    val baseStartY = baseWaveY(bridge.sx)
    val baseEndY = baseWaveY(bridge.ex)
    val anchorStartY = if (!bridge.isDemotedToTrack) {
        baseStartY * (1f - horizonArchFactor) + bridge.sy * horizonArchFactor
    } else {
        baseStartY
    }
    val anchorEndY = if (!bridge.isDemotedToTrack) {
        baseEndY * (1f - horizonArchFactor) + bridge.ey * horizonArchFactor
    } else {
        baseEndY
    }
    val startDelta = StarBridgeGeometry.evalHorizontalBridgeY(bridge, bridge.sx, horizonArchFactor, laneStepPx, baseWaveY) - anchorStartY
    val endDelta = StarBridgeGeometry.evalHorizontalBridgeY(bridge, bridge.ex, horizonArchFactor, laneStepPx, baseWaveY) - anchorEndY
    return startDelta to endDelta
}

/**
 * Visual horizontal bridge Y evaluator with silky C2 smootherstep endpoint turnout into exact
 * start/end node jewels for parallel offset wavy & demoted tracks (ZERO floating blunt stumps,
 * ZERO 90-degree sticks, ZERO backwards fishhook loops, and strictly proportional lane fan-out!).
 */
private fun evalVisualHorizontalBridgeY(
    bridge: ResolvedHorizontalBridge,
    x: Float,
    horizonArchFactor: Float,
    laneStepPx: Float,
    turnoutLenPx: Float,
    startDelta: Float,
    endDelta: Float,
    baseWaveY: (Float) -> Float
): Float {
    val rawY = StarBridgeGeometry.evalHorizontalBridgeY(bridge, x, horizonArchFactor, laneStepPx, baseWaveY)
    val span = bridge.ex - bridge.sx
    if (span <= 2f || (abs(startDelta) <= 0.5f && abs(endDelta) <= 0.5f)) return rawY

    val joinLen = min(turnoutLenPx, span * 0.22f).coerceAtLeast(1f)
    val dxStart = x - bridge.sx
    if (dxStart < joinLen && abs(startDelta) > 0.5f) {
        val u = (dxStart / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawY - startDelta * (1f - blend)
    }
    val dxEnd = bridge.ex - x
    if (dxEnd < joinLen && abs(endDelta) > 0.5f) {
        val u = (dxEnd / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawY - endDelta * (1f - blend)
    }
    return rawY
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
    val rawAlpha = when {
        arc.isDimmed -> 0.12f
        arc.isCompleted -> 0.36f
        else -> 1f
    }

    // Quiet overflow-folded lower-priority tracks (4th+ simultaneous): whisper-soft spine thread until focused!
    val isQuietOverflow = !isFocused && (if (horizonArchFactor > 0.5f) bridge.isOverflowFolded else arc.isOverflowFolded)
    if (isQuietOverflow) {
        val foldedBrush = Brush.horizontalGradient(
            colors = listOf(
                waveColors.startNodeColor.copy(alpha = 0.20f * rawAlpha),
                categoryColor.copy(alpha = 0.24f * rawAlpha),
                waveColors.deadlineNodeColor.copy(alpha = 0.20f * rawAlpha)
            ),
            startX = bridge.sx,
            endX = bridge.ex
        )
        drawPath(
            path = cached.fullPath,
            brush = foldedBrush,
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }

    // Full-beauty radiant Star Bridge rendering (NO dark casing trenches, lush luminous aurora glow!)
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

    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)

    val outerAuraBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.22f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.38f else 0.25f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.34f else 0.22f) * baseAlpha)
        ),
        startX = bridge.sx,
        endX = bridge.ex
    )
    val midGlowBrush = Brush.horizontalGradient(
        colors = listOf(
            waveColors.startNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.30f) * baseAlpha),
            categoryColor.copy(alpha = (if (isFocused) 0.48f else 0.32f) * baseAlpha),
            waveColors.deadlineNodeColor.copy(alpha = (if (isFocused) 0.44f else 0.30f) * baseAlpha)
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

            val litSpan = cached.progressEndX - bridge.sx
            if (!isCalmDemotedHorizon && litSpan > 16.dp.toPx()) {
                val beadX = bridge.sx + litSpan * flowPhase
                val beadY = evalVisualHorizontalBridgeY(
                    bridge = bridge,
                    x = beadX,
                    horizonArchFactor = horizonArchFactor,
                    laneStepPx = laneStepPx,
                    turnoutLenPx = 18.dp.toPx(),
                    startDelta = cached.startTurnoutDelta,
                    endDelta = cached.endTurnoutDelta,
                    baseWaveY = baseWaveY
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
            drawNowAlignedCometHead(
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

private fun DrawScope.drawNowAlignedCometHead(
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
 * v5.6.0 Calm Pebble Capsule Time Card with Concentric Circular Ring Medallion:
 * - Soft, organic full-rounded pebble capsule silhouette (22–26dp radius), ZERO visual clutter
 * - Calm matte-silk surface + subtle hairline border (no neon halos, no spotlight washes, no vertical bar)
 * - Concentric circular completion / live subtask-progress ring medallion nestled inside the rounded right end
 * - 100% Compose-skippable @Immutable model -> locked 120fps during zoom!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SleekWaveNodeCard(
    model: HorizontalCardModel,
    isCompact: Boolean,
    beakFractionProvider: () -> Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenCluster: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val categoryColor = Color(model.categoryColorArgb)
    val typeAccent = if (model.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isPeak = model.isPeak
    val isFocused = model.isFocused
    val isCompactTier = model.tier == HorizontalCardTier.COMPACT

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
            isFocused -> 1.025f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "pebble_card_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            model.isDimmed -> 0.24f
            model.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "pebble_card_alpha"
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
                val innerSheenBrush = Brush.verticalGradient(
                    colors = listOf(topSheenColor, Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.45f
                )
                val peekShift = (if (isPeak) -4.dp else 4.dp).toPx()
                val peekInset = 12.dp.toPx()
                val peekStroke = Stroke(width = 0.8.dp.toPx())
                val dockY = if (isPeak) size.height else 0f
                val anchorDotR = 2.dp.toPx()

                onDrawBehind {
                    // Subtle stacked pebble card peek when 3+ simultaneous events share this deck
                    if (model.extraStackedCount > 0) {
                        drawRoundRect(
                            color = waveColors.cardSurface.copy(alpha = 0.70f),
                            topLeft = Offset(peekInset, peekShift),
                            size = Size(size.width - peekInset * 2f, size.height),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = borderColor.copy(alpha = 0.40f),
                            topLeft = Offset(peekInset, peekShift),
                            size = Size(size.width - peekInset * 2f, size.height),
                            cornerRadius = corner,
                            style = peekStroke
                        )
                    }

                    // Calm matte-silk pebble capsule surface
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    // Whisper-quiet top sheen for tactile depth
                    drawRoundRect(
                        brush = innerSheenBrush,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = innerCorner
                    )
                    // Refined crisp hairline rim
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    // Dynamic synced rim anchor dot (evaluated INSIDE onDrawBehind so it NEVER lags/doubles on zoom!)
                    val dockX = size.width * beakFractionProvider().coerceIn(0.18f, 0.82f)
                    drawCircle(color = typeAccent.copy(alpha = 0.85f), radius = anchorDotR, center = Offset(dockX, dockY))
                }
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(
                start = if (isCompact) 10.dp else 11.dp,
                end = if (isCompact) 7.dp else 8.dp,
                top = if (isCompact || isCompactTier) 5.dp else 6.5.dp,
                bottom = if (isCompact || isCompactTier) 5.dp else 6.5.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Left content column: clean 3-tier breathable typography (zero noisy inner pill boxes!)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Row 1: Semantic micro-dot + crisp monospace clock + subtle type char + optional link / +N
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Canvas(modifier = Modifier.size(5.dp)) {
                        if (model.isStart) drawCircle(color = typeAccent)
                        else drawPath(path = diamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = model.timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact || isCompactTier) 10.sp else 11.sp,
                            lineHeight = 12.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = typeAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (model.isStart) "始" else "止",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                        color = typeAccent.copy(alpha = 0.72f),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (model.isPaired && model.extraStackedCount == 0) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(9.5.dp)
                        )
                    }
                    if (model.extraStackedCount > 0) {
                        // Lightweight clickable pill (avoids M3 Surface(onClick) 48dp min-touch-target bloat that clipped Row 2/3!)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                .clickable(onClick = onOpenCluster)
                                .padding(horizontal = 4.5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "+${model.extraStackedCount}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    lineHeight = 10.sp
                                ),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Row 2: Crisp readable title
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = if (isCompact || isCompactTier) 11.5.sp else 12.5.sp,
                        lineHeight = 15.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (model.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                // Row 3: Calm countdown + quiet category tag
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = model.countdownText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isCompact || isCompactTier) 8.5.sp else 9.sp,
                            lineHeight = 11.sp
                        ),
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
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(categoryColor.copy(alpha = 0.78f))
                        )
                        Text(
                            text = model.categoryName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isCompact || isCompactTier) 8.5.sp else 9.sp,
                                lineHeight = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Right concentric circular medallion: interactive completion ring + live circular subtask progress!
            CircularCardMedallion(
                isCompleted = model.isCompleted,
                completedSubtasks = model.completedSubtasks,
                totalSubtasks = model.totalSubtasks,
                categoryColor = categoryColor,
                typeAccent = typeAccent,
                completedColor = waveColors.startNodeColor,
                sizeDp = if (isCompact || isCompactTier) 22.dp else 24.dp,
                onClick = onToggleComplete
            )
        }
    }
}

/**
 * Refined concentric circular completion & subtask-progress ring medallion
 * nestled harmoniously inside the rounded end of a pebble capsule card.
 */
@Composable
private fun CircularCardMedallion(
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
        label = "medallion_fill"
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
                val strokeW = 1.6.dp.toPx()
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
                        style = Stroke(width = 1.3.dp.toPx())
                    )
                    drawCircle(
                        color = typeAccent.copy(alpha = 0.52f),
                        radius = 2.4.dp.toPx(),
                        center = center
                    )
                }
            }
            if (hasSubtasks) {
                Text(
                    text = "$completedSubtasks/$totalSubtasks",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 7.5.sp,
                        lineHeight = 8.sp,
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
