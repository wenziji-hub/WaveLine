package com.waveline.timeline.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.zIndex
import com.waveline.timeline.domain.layout.CurveMorphSampler
import com.waveline.timeline.domain.layout.DualSampledCurve
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.NodeObstacle
import com.waveline.timeline.domain.layout.OffscreenDirection
import com.waveline.timeline.domain.layout.ProximityBloomEntry
import com.waveline.timeline.domain.layout.ResolvedHorizontalBridge
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.StyleMorphPair
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
import com.waveline.timeline.domain.layout.VerticalTetherObstacle
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.layout.ZoomAdaptiveSpanState
import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineJumpRequest
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.WaveLineExtraColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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

private const val H_MIN_ZOOM = 0.32f
private const val H_MAX_ZOOM = 2.50f
private const val H_BRIDGE_TRANSITION_NS = 220_000_000L

private class HorizontalZoomAnchorHolder {
    var pendingScrollPx: Float? = null
}

private class HorizontalAdaptiveSpanStateHolder {
    var states: Map<Long, ZoomAdaptiveSpanState> = emptyMap()
}

private data class HorizontalBridgeAnimEntry(
    var startLift: Float,
    var targetLift: Float,
    var startNanos: Long,
    var currentLift: Float
)

private class HorizontalBridgeTransitionTracker {
    var initialized: Boolean = false
    val entries = LinkedHashMap<Long, HorizontalBridgeAnimEntry>()

    fun syncActive(activeBridges: List<DualSampledHorizontalBridge>, nowNanos: Long): Boolean {
        val activeIds = HashSet<Long>(activeBridges.size)
        for (bd in activeBridges) activeIds.add(bd.bridge.arc.taskId)

        if (!initialized) {
            initialized = true
            entries.clear()
            for (id in activeIds) {
                entries[id] = HorizontalBridgeAnimEntry(1f, 1f, nowNanos, 1f)
            }
            return false
        }

        for (id in activeIds) {
            val existing = entries[id]
            if (existing == null) {
                entries[id] = HorizontalBridgeAnimEntry(0f, 1f, nowNanos, 0f)
            } else if (existing.targetLift < 0.99f) {
                existing.startLift = existing.currentLift
                existing.targetLift = 1f
                existing.startNanos = nowNanos
            }
        }
        for ((id, entry) in entries) {
            if (id !in activeIds && entry.targetLift > 0.01f) {
                entry.startLift = entry.currentLift
                entry.targetLift = 0f
                entry.startNanos = nowNanos
            }
        }
        return hasActiveTransitions()
    }

    fun step(nowNanos: Long): Boolean {
        var anyRunning = false
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next().value
            if (abs(e.currentLift - e.targetLift) <= 0.001f) {
                e.currentLift = e.targetLift
                if (e.targetLift <= 0.001f) iter.remove()
                continue
            }
            val rawT = ((nowNanos - e.startNanos).coerceAtLeast(0L).toFloat() / H_BRIDGE_TRANSITION_NS).coerceIn(0f, 1f)
            val inv = 1f - rawT
            val eased = 1f - inv * inv * inv
            e.currentLift = e.startLift + (e.targetLift - e.startLift) * eased
            if (rawT >= 1f) {
                e.currentLift = e.targetLift
                if (e.targetLift <= 0.001f) iter.remove()
            } else {
                anyRunning = true
            }
        }
        return anyRunning
    }

    fun hasActiveTransitions(): Boolean = entries.values.any { abs(it.currentLift - it.targetLift) > 0.001f }

    fun liftFor(taskId: Long): Float = entries[taskId]?.currentLift ?: 1f
}

private data class MeasuredLabel(
    val text: String,
    val widthPx: Float,
    val heightPx: Float
)

private data class PremeasuredHorizontalTexts(
    val regularDurations: Map<Long, MeasuredLabel>,
    val dayMarkers: List<MeasuredLabel>,
    val nowPill: MeasuredLabel,
    val clusterCountLayouts: Map<Int, TextLayoutResult>,
    val microClockLayouts: Map<Int, TextLayoutResult>,
    val microTitleLayouts: Map<Int, TextLayoutResult>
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

private data class DualSampledHorizontalBridge(
    val bridge: ResolvedHorizontalBridge,
    val sampledCurve: DualSampledCurve,
    val isNowAlignedActive: Boolean,
    val progressEndX: Float,
    val coreBrush: Brush,
    val glowBrush: Brush
)

private data class FoldedShortHorizontalSpan(
    val arc: WaveSpanArcLayout,
    val sx: Float,
    val ex: Float
)

private fun colDeckKey(columnIndex: Int, isPeak: Boolean): Long =
    (columnIndex.toLong() shl 1) or (if (isPeak) 1L else 0L)

private data class CachedHorizontalTetherDraw(
    val node: WaveNodeLayout,
    val colPos: Int,
    val isPeak: Boolean,
    val nx: Float,
    val beakX: Float,
    val beakTipY: Float,
    val poleOff: Float,
    val bendFrac: Float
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
    val fromColumnYsPx: FloatArray,
    val toColumnYsPx: FloatArray,
    val sampledBaseWave: DualSampledCurve,
    val resolvedBridges: List<ResolvedHorizontalBridge>,
    val dualBridgeDraws: List<DualSampledHorizontalBridge>,
    val foldedShortSpans: List<FoldedShortHorizontalSpan>,
    val allSpanEndpoints: Map<Long, Pair<GeoPoint, GeoPoint>>,
    val focusHeroLaneY: Float,
    val tetherDraws: List<CachedHorizontalTetherDraw>,
    val cardPlacements: Map<Long, HorizontalCardPlacement>,
    val placedPills: List<PlacedHorizontalMicroPill>,
    val placedDayMarkers: List<PlacedRulerDayMarker>,
    val nowLeftPx: Float,
    val nowXPx: Float,
    val fromIsHorizonArc: Boolean,
    val toIsHorizonArc: Boolean
)

/**
 * WaveLine v8.0.0 120fps Horizontal Curve Timeline:
 * - Zero-recomposition dual-endpoint DrawScope morphing (0 frame-0 flash, 0 sky-bridge work when neither style is HORIZON_ARC!)
 * - Static / Dynamic dual-layer Canvas split (0 idle static redraws!)
 * - Wide `0.32x ~ 2.50x` zoom + zoom-adaptive Star Bridges with ±10% hysteresis, automatic uncrossing & strict <= 2 inner layers!
 * - Velocity-gated Proximity Pop-Out cards + frameless micro-labels (plus Always-Shown toggle!)
 * - Bottom-edge panoramic Mini-Map Scrubber + one-hand steppers + off-screen paired-endpoint jump pills + scroll-synced top-left date!
 */
@Composable
fun WaveTimelineView(
    layout: WaveTimelineLayout,
    curveStyle: WaveCurveStyle,
    nowMillis: Long,
    focusedTaskId: Long?,
    proximityPopOutCards: Boolean,
    scrollToNowSignal: SharedFlow<Unit>,
    scrollToXSignal: SharedFlow<Float>,
    pendingJumpRequest: TimelineJumpRequest?,
    onConsumeJumpRequest: (Long) -> Unit,
    onFocalEpochDayChanged: (Long) -> Unit,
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
    val haptic = LocalHapticFeedback.current
    var hasAutoScrolledInitial by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var isZoomInteracting by remember { mutableStateOf(false) }
    var isScrubbingMiniMap by remember { mutableStateOf(false) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    var jumpScrollJob by remember { mutableStateOf<Job?>(null) }
    val zoomAnchorHolder = remember { HorizontalZoomAnchorHolder() }
    val adaptiveSpanStatesHolder = remember { HorizontalAdaptiveSpanStateHolder() }
    val bridgeTransitionTracker = remember { HorizontalBridgeTransitionTracker() }
    val bridgeAnimTick = remember { mutableLongStateOf(0L) }
    val focusHeroLift = remember { Animatable(0f) }

    // Continuous scroll-wave pop-out state: NEVER vanishes on normal scroll; ONLY dims gently > 2400dp/s!
    var isBallisticFling by remember { mutableStateOf(false) }
    var ballisticTargetAlpha by remember { mutableFloatStateOf(1f) }
    val ballisticCardAlphaState = animateFloatAsState(
        targetValue = ballisticTargetAlpha,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f),
        label = "h_ballistic_card_alpha"
    )
    var pinnedPopColumnIndex by remember { mutableStateOf<Int?>(null) }
    var pinnedPopAnchorScrollPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(focusedTaskId) {
        if (focusedTaskId != null) {
            focusHeroLift.snapTo(0f)
            focusHeroLift.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        } else {
            focusHeroLift.snapTo(0f)
        }
    }

    // Atomic MorphPair state machine (ZERO frame-0 flash, ZERO recompositions during 420ms morph!)
    var morphPair by remember { mutableStateOf(StyleMorphPair(curveStyle, curveStyle)) }
    val morphAnim = remember { Animatable(1f) }
    val pendingStyleSwitch = curveStyle != morphPair.toStyle
    val effectiveFromStyle = if (pendingStyleSwitch) morphPair.toStyle else morphPair.fromStyle
    val effectiveToStyle = curveStyle
    val latestPendingStyleSwitch by rememberUpdatedState(pendingStyleSwitch)

    LaunchedEffect(curveStyle) {
        if (curveStyle != morphPair.toStyle) {
            val startStyle = morphPair.toStyle
            morphAnim.snapTo(0f)
            morphPair = StyleMorphPair(startStyle, curveStyle)
            morphAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
    }

    // Dynamic kinetic animations — ONLY read inside lightweight Dynamic Overlay Canvas!
    val infiniteTransition = rememberInfiniteTransition(label = "waveline_v8_kinetic")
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
    val bouncePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "h_now_bounce"
    )

    val microPillTextStyle = remember {
        TextStyle(fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp)
    }
    val rulerPillTextStyle = remember {
        TextStyle(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    val nowRulerTextStyle = remember {
        rulerPillTextStyle.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
    val clusterCountBaseStyle = remember(waveColors.waveBaseStart) {
        microPillTextStyle.copy(fontSize = 8.sp, lineHeight = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = waveColors.waveBaseStart)
    }
    val microLabelClockStyle = remember {
        TextStyle(fontSize = 9.5.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
    val microLabelTitleStyle = remember {
        TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)
    }

    val startOffsetDp = layout.startOffsetDp
    val startOffsetPx = with(density) { startOffsetDp.dp.toPx() }
    val latestStartOffsetPx by rememberUpdatedState(startOffsetPx)

    fun applyAnchoredHorizontalZoom(newZoom: Float, targetScrollPx: Float) {
        val clampedNow = targetScrollPx.roundToInt()
        if (clampedNow in 0..scrollState.maxValue) {
            val delta = (clampedNow - scrollState.value).toFloat()
            if (abs(delta) >= 0.5f) {
                scrollState.dispatchRawDelta(delta)
            }
            zoomAnchorHolder.pendingScrollPx = null
        } else {
            zoomAnchorHolder.pendingScrollPx = targetScrollPx
        }
        zoomScale = newZoom
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(waveColors.canvasBackgroundTop, waveColors.canvasBackgroundBottom)
                )
            )
            // Two-finger anchored pinch-to-zoom (`0.32x ~ 2.50x`) on Initial pass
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
                        if (isPinching) isZoomInteracting = false
                    }
                }
            }
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightDp = maxHeight
        val viewportHeightPx = with(density) { viewportHeightDp.toPx() }
        val densityPx = density.density
        val halfWavePx = (layout.halfWaveLengthDp * zoomScale * densityPx).coerceAtLeast(24f * densityPx)
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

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

        // View-layer focus promotion for upper & lower deck cards (zero WaveLayoutEngine rebuild!)
        val promotedUpperFrontNodes = remember(timeColumns, focusedTaskId) {
            timeColumns.mapNotNull { col ->
                val ordered = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
                if (ordered.size == 1) {
                    ordered.first().takeIf { it.wavePosition == WavePosition.PEAK }
                } else {
                    val focused = ordered.firstOrNull { it.taskWithDetails.task.id == focusedTaskId }
                    if (focused != null && focused.wavePosition == WavePosition.PEAK) focused
                    else ordered.firstOrNull { it.wavePosition == WavePosition.PEAK } ?: ordered.first()
                }
            }
        }
        val promotedLowerFrontNodes = remember(timeColumns, focusedTaskId) {
            timeColumns.mapNotNull { col ->
                val ordered = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
                if (ordered.size == 1) {
                    ordered.first().takeIf { it.wavePosition == WavePosition.TROUGH }
                } else {
                    val focused = ordered.firstOrNull { it.taskWithDetails.task.id == focusedTaskId }
                    if (focused != null && focused.wavePosition == WavePosition.TROUGH) focused
                    else ordered.firstOrNull { it.wavePosition == WavePosition.TROUGH } ?: ordered.last()
                }
            }
        }

        val zoneId = remember { ZoneId.systemDefault() }
        val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val today = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
        }

        // =========================================================================================
        // TIER 1: PRE-MEASURED TEXT CACHE (0 TextMeasurer calls during pinch / morph / scroll!)
        // =========================================================================================
        val premeasured = remember(
            layout, nowMinuteBucket, density, textMeasurer,
            clusterCountBaseStyle, onSurfaceColor, onSurfaceVariantColor
        ) {
            val pillPadHPx = 6f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val sizeCache = HashMap<String, MeasuredLabel>()
            fun mPill(text: String): MeasuredLabel = sizeCache.getOrPut(text) {
                val m = textMeasurer.measure(text, microPillTextStyle)
                MeasuredLabel(text, m.size.width + pillPadHPx * 2f + pillBorderExtraPx, m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
            }
            val regDurs = HashMap<Long, MeasuredLabel>(layout.spanArcs.size)
            layout.spanArcs.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                regDurs[arc.taskId] = mPill(UrgencyCalculator.formatSpanDuration(s, e))
            }
            val dayLabels = layout.dayMarkers.map { marker ->
                val m = textMeasurer.measure(marker.label, rulerPillTextStyle)
                MeasuredLabel(marker.label, m.size.width + 16f * densityPx, m.size.height + 5f * densityPx)
            }
            val effectiveNowMs = nowMinuteBucket * 60_000L
            val nowClock = Instant.ofEpochMilli(effectiveNowMs).atZone(zoneId).format(clockFormatter)
            val nowText = "此刻 $nowClock"
            val nm = textMeasurer.measure(nowText, nowRulerTextStyle)
            val nowMeasured = MeasuredLabel(nowText, nm.size.width + 26f * densityPx, nm.size.height + 6f * densityPx)
            val clusterLayouts = HashMap<Int, TextLayoutResult>()
            val microClocks = HashMap<Int, TextLayoutResult>(timeColumns.size)
            val microTitles = HashMap<Int, TextLayoutResult>(timeColumns.size)
            timeColumns.forEachIndexed { idx, col ->
                if (col.nodes.size >= 3 && !clusterLayouts.containsKey(col.nodes.size)) {
                    clusterLayouts[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", clusterCountBaseStyle)
                }
                val lead = col.nodes.first()
                val clk = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter)
                val accent = if (lead.nodeType == TimelineNodeType.START) waveColors.startNodeColor else waveColors.deadlineNodeColor
                microClocks[idx] = textMeasurer.measure(
                    clk,
                    microLabelClockStyle.copy(color = if (lead.taskWithDetails.task.isCompleted) waveColors.completedMutedColor else accent)
                )
                val titleStr = if (col.nodes.size >= 2) "${lead.taskWithDetails.task.title.take(6)} +${col.nodes.size - 1}"
                else lead.taskWithDetails.task.title.take(8)
                microTitles[idx] = textMeasurer.measure(
                    titleStr,
                    microLabelTitleStyle.copy(color = if (lead.taskWithDetails.task.isCompleted) onSurfaceVariantColor else onSurfaceColor)
                )
            }
            PremeasuredHorizontalTexts(regDurs, dayLabels, nowMeasured, clusterLayouts, microClocks, microTitles)
        }

        // Fixed card & vertical proportions (STRICTLY independent of focusedTaskId -> ZERO jump!)
        val isCompactLandscape = viewportHeightDp < 360.dp
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val measuredRulerMinDp = with(density) { (premeasured.nowPill.heightPx + 6.dp.toPx()).toDp() }
        val topRulerHeightDp = maxOf(if (isCompactLandscape) 24.dp else 28.dp, measuredRulerMinDp)
        val bottomMarginDp = if (isCompactLandscape) 40.dp else 44.dp
        val skyBufferDp = if (isCompactLandscape) 5.dp else 6.5.dp
        val dockNeckDp = if (isCompactLandscape) 8.dp else 11.dp

        val usableForCardsAndWave = (viewportHeightDp - topRulerHeightDp - bottomMarginDp - dockNeckDp * 2 - skyBufferDp * 2)
            .coerceAtLeast(136.dp)
        val cardBodyHeightDp = when {
            isCompactLandscape -> (usableForCardsAndWave * 0.27f).coerceIn((48f * fontScaleFactor).dp, (58f * fontScaleFactor).dp)
            viewportHeightDp >= 480.dp -> (64f * fontScaleFactor).dp
            else -> (usableForCardsAndWave * 0.28f).coerceIn((54f * fontScaleFactor).dp, (64f * fontScaleFactor).dp)
        }
        val cardWidthDp = if (isCompactLandscape) 144.dp else 156.dp
        val heroCardHeightDp = cardBodyHeightDp + (if (isCompactLandscape) 2.dp else 3.dp)
        val standardCardHeightDp = cardBodyHeightDp
        val compactCardHeightDp = (cardBodyHeightDp - 3.dp).coerceAtLeast(
            if (isCompactLandscape) (46f * fontScaleFactor).dp else (52f * fontScaleFactor).dp
        )
        val peekClearanceDp = 5.dp
        val totalCardBoxHeightDp = heroCardHeightDp + peekClearanceDp

        val topRulerHeightPx = with(density) { topRulerHeightDp.toPx() }
        val bottomMarginPx = with(density) { bottomMarginDp.toPx() }
        val dockNeckPx = with(density) { dockNeckDp.toPx() }
        val cardWidthPx = with(density) { cardWidthDp.toPx() }
        val totalCardBoxHeightPx = with(density) { totalCardBoxHeightDp.toPx() }

        fun cardTierFor(node: WaveNodeLayout): HorizontalCardTier {
            val task = node.taskWithDetails.task
            return when {
                task.isCompleted -> HorizontalCardTier.COMPACT
                node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL -> HorizontalCardTier.HERO
                else -> HorizontalCardTier.STANDARD
            }
        }

        fun cardHeightDpFor(tier: HorizontalCardTier): Dp = when (tier) {
            HorizontalCardTier.HERO -> heroCardHeightDp
            HorizontalCardTier.STANDARD -> standardCardHeightDp
            HorizontalCardTier.COMPACT -> compactCardHeightDp
        }

        val minWaveYPx = topRulerHeightPx + totalCardBoxHeightPx + dockNeckPx
        val maxWaveYPx = (viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx - dockNeckPx)
            .coerceAtLeast(minWaveYPx + 28f * densityPx)
        val availableHalfCorridor = ((maxWaveYPx - minWaveYPx) * 0.5f).coerceAtLeast(14f * densityPx)
        val maxDeckHalfPx = (if (isCompactLandscape) 58f else 98f) * densityPx
        val deckHalfSpanPx = availableHalfCorridor.coerceAtMost(maxDeckHalfPx)
        val extraSlackPx = ((availableHalfCorridor - deckHalfSpanPx) * 2f).coerceAtLeast(0f)
        val centerYPx = (minWaveYPx + maxWaveYPx) * 0.5f - extraSlackPx * 0.10f

        val amplitudePx = (deckHalfSpanPx * (if (isCompactLandscape) 0.42f else 0.36f))
            .coerceIn((if (isCompactLandscape) 10f else 13f) * densityPx, (if (isCompactLandscape) 22f else 30f) * densityPx)

        val upperDeckBeakY = (centerYPx - deckHalfSpanPx - dockNeckPx).coerceAtLeast(topRulerHeightPx + totalCardBoxHeightPx)
        val lowerDeckBeakY = (centerYPx + deckHalfSpanPx + dockNeckPx).coerceAtMost(viewportHeightPx - bottomMarginPx - totalCardBoxHeightPx)

        val twinPoleOffset2Px = 8f * densityPx
        val twinPoleOffset3PlusPx = 11.5f * densityPx
        val singleNodeRadiusPx = 9.5f * densityPx
        val capsuleHalfWPx = 9.5f * densityPx
        val capsuleHalfH2Px = 15.5f * densityPx
        val capsuleHalfH3PlusPx = 19.5f * densityPx

        fun twinPoleOffsetFor(groupSize: Int): Float = if (groupSize >= 3) twinPoleOffset3PlusPx else twinPoleOffset2Px
        fun capsuleHalfHFor(groupSize: Int): Float = if (groupSize >= 3) capsuleHalfH3PlusPx else capsuleHalfH2Px

        // =========================================================================================
        // TIER 2: @Immutable HORIZONTAL CARD MODELS (NO zoomScale / morph keys!)
        // =========================================================================================
        val cardModels = remember(
            promotedUpperFrontNodes, promotedLowerFrontNodes, nowMinuteBucket,
            focusedTaskId, cardBodyHeightDp, isCompactLandscape
        ) {
            fun toModel(node: WaveNodeLayout, isPeak: Boolean): HorizontalCardModel {
                val task = node.taskWithDetails.task
                val cat = node.taskWithDetails.category
                val clock = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).format(clockFormatter)
                val countdown = UrgencyCalculator.formatCountdown(node.timestampMillis, nowMillis, node.nodeType, task.isCompleted)
                val tier = cardTierFor(node)
                val isFoc = focusedTaskId == task.id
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
                    isDimmed = node.isDimmed || (focusedTaskId != null && !isFoc),
                    urgency = node.urgency,
                    completedSubtasks = node.taskWithDetails.completedSubtaskCount,
                    totalSubtasks = node.taskWithDetails.totalSubtaskCount,
                    extraStackedCount = (node.sameDeckSimultaneousCount - 1).coerceAtLeast(0),
                    isFocused = isFoc,
                    isPeak = isPeak,
                    tier = tier,
                    cardHeightDp = cardHeightDpFor(tier)
                )
            }
            buildList(promotedUpperFrontNodes.size + promotedLowerFrontNodes.size) {
                promotedUpperFrontNodes.forEach { add(toModel(it, isPeak = true)) }
                promotedLowerFrontNodes.forEach { add(toModel(it, isPeak = false)) }
            }
        }
        val cardModelsByColIdx = remember(cardModels) { cardModels.groupBy { it.columnIndex } }

        val maxMappedX = remember(timeColumns, layout.nowXDp, zoomScale, startOffsetPx, densityPx) {
            val lastColX = timeColumns.maxOfOrNull { mapNodeX(it.xDp) } ?: startOffsetPx
            maxOf(lastColX, mapNodeX(layout.nowXDp))
        }
        val minCardGapPx = 8f * densityPx
        val maxDeckCards = maxOf(promotedUpperFrontNodes.size, promotedLowerFrontNodes.size)
        val requiredDeckWidthPx = if (!proximityPopOutCards && maxDeckCards > 0) {
            maxDeckCards * cardWidthPx + (maxDeckCards - 1) * minCardGapPx + 48f * densityPx
        } else 0f
        val totalWidthPx = maxOf(
            viewportWidthPx + 80f * densityPx,
            maxMappedX + 184f * densityPx,
            requiredDeckWidthPx
        )
        val totalWidthDp = with(density) { totalWidthPx.toDp() }
        val regularLaneStepPx = 7.6f * densityPx

        // Coarse viewport bucket (~35% screen width) so Viewport-Enclosure Wall Rule dynamically
        // hides screen-wall wide bridges & liberates crossing/middle bridges without per-pixel stage rebuilds!
        val visWallBucket by remember(viewportWidthPx) {
            derivedStateOf {
                val step = (viewportWidthPx * 0.35f).coerceAtLeast(120f)
                (scrollState.value / step).toInt()
            }
        }

        // =========================================================================================
        // TIER 3: 120FPS DUAL-ENDPOINT STAGE GEOMETRY CACHE
        // - NO morphProgress key -> 0 recompositions during 420ms curve morph!
        // - NO focusedTaskId key -> 0 recomputations when tapping focus!
        // - Subdivided v8.1.0 Zoom-Adaptive Star Bridges (0.32x ~ 2.50x) with ±10% hysteresis,
        //   Viewport-Enclosure Wall Rule, Contextual Lonely Protection, auto-uncrossing & <= 2 inner layers!
        // =========================================================================================
        val stage = remember(
            layout,
            effectiveFromStyle,
            effectiveToStyle,
            zoomScale,
            isZoomInteracting,
            visWallBucket,
            viewportWidthPx,
            viewportHeightPx,
            density,
            proximityPopOutCards,
            premeasured,
            waveColors
        ) {
            val fromIsHorizon = effectiveFromStyle == WaveCurveStyle.HORIZON_ARC
            val toIsHorizon = effectiveToStyle == WaveCurveStyle.HORIZON_ARC
            val involvesHorizon = fromIsHorizon || toIsHorizon
            val targetHorizonFactor = if (toIsHorizon) 1f else 0f

            val columnXsPx = timeColumns.map { mapNodeX(it.xDp) }
            val fromColYs = FloatArray(timeColumns.size) { i ->
                centerYPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(i.toDouble(), effectiveFromStyle)
            }
            val toColYs = if (effectiveFromStyle == effectiveToStyle) {
                fromColYs
            } else {
                FloatArray(timeColumns.size) { i ->
                    centerYPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(i.toDouble(), effectiveToStyle)
                }
            }

            fun evalStyleWaveY(x: Float, style: WaveCurveStyle): Float {
                val u = WaveLayoutEngine.wavePhaseU(x, columnXsPx, startOffsetPx, halfWavePx)
                return centerYPx + amplitudePx * WaveLayoutEngine.normalizedWaveFactor(u, style)
            }

            val evalFromWave: (Float) -> Float = { x -> evalStyleWaveY(x, effectiveFromStyle) }
            val evalToWave: (Float) -> Float = { x -> evalStyleWaveY(x, effectiveToStyle) }

            val nowXPx = mapNodeX(layout.nowXDp)
            val nowToYPx = evalToWave(nowXPx)

            // Pre-sample base wave ONCE for BOTH endpoints!
            val sampledBaseWave = CurveMorphSampler.sampleBaseWave(
                totalAxisPx = totalWidthPx,
                columnAxisPx = columnXsPx,
                startOffsetPx = startOffsetPx,
                halfWavePx = halfWavePx,
                centerCrossPx = centerYPx,
                amplitudePx = amplitudePx,
                fromStyle = effectiveFromStyle,
                toStyle = effectiveToStyle
            )

            val nodeObstacles = timeColumns.mapIndexed { idx, col ->
                val nx = columnXsPx[idx]
                val ny = toColYs[idx]
                if (col.nodes.size >= 2) NodeObstacle(nx, ny, capsuleHalfWPx, capsuleHalfHFor(col.nodes.size))
                else NodeObstacle(nx, ny, singleNodeRadiusPx, singleNodeRadiusPx)
            }

            val colPosByColIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to idx }
            val spanPixelBounds = HashMap<Long, Pair<Float, Float>>(layout.spanArcs.size)
            val preferredSides = HashMap<Long, BridgeSide>()

            for (arc in layout.spanArcs) {
                val sx = mapNodeX(arc.startXDp)
                val ex = mapNodeX(arc.endXDp)
                spanPixelBounds[arc.taskId] = min(sx, ex) to max(sx, ex)
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                when {
                    sn != null && sn.simultaneousGroupSize >= 2 ->
                        preferredSides[arc.taskId] = if (sn.wavePosition == WavePosition.PEAK) BridgeSide.UPPER else BridgeSide.LOWER
                    dn != null && dn.simultaneousGroupSize >= 2 ->
                        preferredSides[arc.taskId] = if (dn.wavePosition == WavePosition.PEAK) BridgeSide.UPPER else BridgeSide.LOWER
                }
            }

            fun resolveAnchorPair(arc: WaveSpanArcLayout): Pair<GeoPoint, GeoPoint> {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sx = mapNodeX(arc.startXDp)
                val ex = mapNodeX(arc.endXDp)
                val baseSy = sn?.let { colPosByColIndex[it.columnIndex]?.let(toColYs::get) } ?: evalToWave(sx)
                val baseEy = dn?.let { colPosByColIndex[it.columnIndex]?.let(toColYs::get) } ?: evalToWave(ex)
                val sideSign = if (arc.bridgeSide == BridgeSide.UPPER) -1f else 1f
                val snSize = sn?.simultaneousGroupSize ?: 1
                val dnSize = dn?.simultaneousGroupSize ?: 1
                val sy = if (snSize >= 2) baseSy + sideSign * twinPoleOffsetFor(snSize) else baseSy
                val ey = if (dnSize >= 2) baseEy + sideSign * twinPoleOffsetFor(dnSize) else baseEy
                return GeoPoint(sx, sy) to GeoPoint(ex, ey)
            }

            val spineMaxExcursionPx = amplitudePx * (if (involvesHorizon) 0.16f else 1f)
            val skyDeckBufferPx = (if (isCompactLandscape) 10f else 16f) * densityPx
            val availableBridgeSkyPx = (min(centerYPx - upperDeckBeakY, lowerDeckBeakY - centerYPx) - spineMaxExcursionPx - skyDeckBufferPx)
                .coerceAtLeast(24f * densityPx)
            val minBridgeArchPx = ((if (isCompactLandscape) 18f else 24f) * densityPx).coerceAtMost(availableBridgeSkyPx * 0.65f)
            val minTierGapPx = (if (isCompactLandscape) 11f else 15f) * densityPx

            // Subdivided v8.1.0 Zoom-Adaptive Horizontal Star Bridges!
            val wallStepPx = (viewportWidthPx * 0.35f).coerceAtLeast(120f)
            val approxVisStart = visWallBucket * wallStepPx
            val approxVisEnd = approxVisStart + viewportWidthPx
            val adaptiveResult = StarBridgeGeometry.resolveZoomAdaptiveHorizontalSpans(
                allSpanArcs = layout.spanArcs,
                spanPixelBounds = spanPixelBounds,
                previousStates = adaptiveSpanStatesHolder.states,
                filterConfig = StarBridgeGeometry.computeDynamicZoomFilterConfig(
                    viewportAxisPx = viewportWidthPx,
                    zoomScale = zoomScale,
                    densityScale = densityPx,
                    isVertical = false,
                    viewportStartPx = approxVisStart,
                    viewportEndPx = approxVisEnd
                ),
                preferredSides = preferredSides,
                resolveAnchorPoints = ::resolveAnchorPair,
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
                focusedTaskId = null,
                solveSkyBridges = involvesHorizon
            )
            adaptiveSpanStatesHolder.states = adaptiveResult.spanStates

            val resolvedRegularBridges = adaptiveResult.resolvedBridges
            val allSpanEndpoints = HashMap<Long, Pair<GeoPoint, GeoPoint>>(layout.spanArcs.size)
            for (arc in layout.spanArcs) {
                val (sp, ep) = resolveAnchorPair(arc)
                allSpanEndpoints[arc.taskId] = if (sp.x <= ep.x) (sp to ep) else (ep to sp)
            }
            val foldedShortSpans = adaptiveResult.foldedShortArcs.mapNotNull { arc ->
                val b = spanPixelBounds[arc.taskId] ?: return@mapNotNull null
                FoldedShortHorizontalSpan(arc, b.first, b.second)
            }

            // Pre-sample EVERY active bridge ONCE for both fromStyle & toStyle!
            val turnoutLenPx = 18f * densityPx
            val sameEndpointGeo = effectiveFromStyle == effectiveToStyle

            val dualBridgeDraws = resolvedRegularBridges.map { bridge ->
                val fromH = if (fromIsHorizon) 1f else 0f
                val toH = if (toIsHorizon) 1f else 0f
                val (fromStartD, fromEndD) = computeHorizontalBridgeTurnoutDeltas(bridge, fromH, regularLaneStepPx, evalFromWave)
                val (toStartD, toEndD) = if (sameEndpointGeo) {
                    fromStartD to fromEndD
                } else {
                    computeHorizontalBridgeTurnoutDeltas(bridge, toH, regularLaneStepPx, evalToWave)
                }
                val samples = when {
                    (bridge.hasCoupledRibbon || bridge.coupledStarYs != null) && involvesHorizon ->
                        (bridge.coupledStarYs?.lastIndex ?: 40).coerceIn(36, 72)
                    !bridge.isDemotedToTrack && fromIsHorizon && toIsHorizon -> 28
                    else -> (bridge.arc.slotDistance * 14).coerceIn(32, 96)
                }
                val sampledCurve = CurveMorphSampler.sampleDualSpanCurve(
                    startAxis = bridge.sx,
                    endAxis = bridge.ex,
                    samples = samples,
                    sameEndpointGeometry = sameEndpointGeo,
                    evalFrom = { x ->
                        evalVisualHorizontalBridgeY(bridge, x, fromH, regularLaneStepPx, turnoutLenPx, fromStartD, fromEndD, evalFromWave)
                    },
                    evalTo = { x ->
                        evalVisualHorizontalBridgeY(bridge, x, toH, regularLaneStepPx, turnoutLenPx, toStartD, toEndD, evalToWave)
                    }
                )
                val arc = bridge.arc
                val catColor = Color(arc.categoryColorHex)
                val silkCat = lerp(catColor, Color(0xFFE6F0FA), 0.14f)
                val startKiss = lerp(silkCat, waveColors.startNodeColor, 0.42f)
                val endKiss = lerp(silkCat, waveColors.deadlineNodeColor, 0.42f)
                val coreBrush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.00f to startKiss,
                        0.14f to silkCat,
                        0.86f to silkCat,
                        1.00f to endKiss
                    ),
                    startX = bridge.sx,
                    endX = bridge.ex
                )
                val glowBrush = Brush.horizontalGradient(
                    colors = listOf(
                        startKiss.copy(alpha = 0.13f),
                        silkCat.copy(alpha = 0.16f),
                        endKiss.copy(alpha = 0.13f)
                    ),
                    startX = bridge.sx,
                    endX = bridge.ex
                )
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedX = StarBridgeGeometry.computeAlignedProgressPos(bridge.sx, bridge.ex, nowXPx)

                DualSampledHorizontalBridge(bridge, sampledCurve, isActiveNow, alignedX, coreBrush, glowBrush)
            }

            // v8.1.0: HIDDEN_WIDE spans draw ZERO portal hooks & ZERO portal pills (cleanly hidden until zoomed out or focused!)
            val focusHeroLaneY = upperDeckBeakY + 14f * densityPx

            // Card placements & tethers
            val maxCardLeftPx = (totalWidthPx - cardWidthPx - 10f).coerceAtLeast(10f)
            val upperFront = layout.nodes.filter { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }.sortedBy { it.columnIndex }
            val lowerFront = layout.nodes.filter { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }.sortedBy { it.columnIndex }
            val upperCardLefts = if (proximityPopOutCards) {
                upperFront.map { (mapNodeX(it.xDp) - cardWidthPx * 0.5f).coerceIn(10f, maxCardLeftPx) }
            } else {
                StarBridgeGeometry.resolveNonOverlappingCardLefts(upperFront.map { mapNodeX(it.xDp) }, cardWidthPx, minCardGapPx, 10f, maxCardLeftPx)
            }
            val lowerCardLefts = if (proximityPopOutCards) {
                lowerFront.map { (mapNodeX(it.xDp) - cardWidthPx * 0.5f).coerceIn(10f, maxCardLeftPx) }
            } else {
                StarBridgeGeometry.resolveNonOverlappingCardLefts(lowerFront.map { mapNodeX(it.xDp) }, cardWidthPx, minCardGapPx, 10f, maxCardLeftPx)
            }

            val cardPlacements = HashMap<Long, HorizontalCardPlacement>(upperFront.size + lowerFront.size)
            val tetherObstacles = ArrayList<VerticalTetherObstacle>()
            val tetherDraws = ArrayList<CachedHorizontalTetherDraw>()
            val peekClearPx = with(density) { peekClearanceDp.toPx() }
            val bentThresholdPx = 2.5f * densityPx

            val upperNodeXs = upperFront.map { node -> columnXsPx.getOrElse(colPosByColIndex[node.columnIndex] ?: 0) { mapNodeX(node.xDp) } }
            val upperBeakXs = upperFront.indices.map { i ->
                val frac = ((upperNodeXs[i] - upperCardLefts[i]) / cardWidthPx).coerceIn(0.18f, 0.82f)
                upperCardLefts[i] + cardWidthPx * frac
            }
            val upperBendFracs = StarBridgeGeometry.computeStaggeredTetherBendFracs(upperBeakXs, upperNodeXs, bentThresholdPx)

            val lowerNodeXs = lowerFront.map { node -> columnXsPx.getOrElse(colPosByColIndex[node.columnIndex] ?: 0) { mapNodeX(node.xDp) } }
            val lowerBeakXs = lowerFront.indices.map { i ->
                val frac = ((lowerNodeXs[i] - lowerCardLefts[i]) / cardWidthPx).coerceIn(0.18f, 0.82f)
                lowerCardLefts[i] + cardWidthPx * frac
            }
            val lowerBendFracs = StarBridgeGeometry.computeStaggeredTetherBendFracs(lowerBeakXs, lowerNodeXs, bentThresholdPx)

            fun addCardAndTether(node: WaveNodeLayout, cardLeftPx: Float, isPeak: Boolean, bendFrac: Float) {
                val colPos = colPosByColIndex[node.columnIndex] ?: 0
                val nx = columnXsPx.getOrElse(colPos) { mapNodeX(node.xDp) }
                val ny = toColYs.getOrElse(colPos) { evalToWave(nx) }
                val beakFrac = ((nx - cardLeftPx) / cardWidthPx).coerceIn(0.18f, 0.82f)
                val beakX = cardLeftPx + cardWidthPx * beakFrac
                val tier = cardTierFor(node)
                val thisCardH = with(density) { cardHeightDpFor(tier).toPx() }
                val baseDockY = if (isPeak) upperDeckBeakY else lowerDeckBeakY
                val cardTopPx = if (isPeak) {
                    (baseDockY - thisCardH).coerceAtLeast(topRulerHeightPx + peekClearPx)
                } else {
                    baseDockY.coerceAtMost(viewportHeightPx - bottomMarginPx - peekClearPx - thisCardH)
                }
                val actualDockY = if (isPeak) cardTopPx + thisCardH else cardTopPx
                // Key by (columnIndex, isPeak) so promoted focused stacked cards (deckRank > 0) ALWAYS inherit exact coordinates!
                cardPlacements[colDeckKey(node.columnIndex, isPeak)] = HorizontalCardPlacement(cardLeftPx.roundToInt(), cardTopPx.roundToInt(), beakFrac)

                val poleOff = if (node.simultaneousGroupSize >= 2) twinPoleOffsetFor(node.simultaneousGroupSize) + 6f * densityPx else 9f * densityPx
                val nodeEdgeY = if (isPeak) ny - poleOff else ny + poleOff
                if (!isZoomInteracting && !proximityPopOutCards) {
                    tetherObstacles.add(VerticalTetherObstacle(beakX, actualDockY, nx, nodeEdgeY, bendFrac))
                }
                tetherDraws.add(CachedHorizontalTetherDraw(node, colPos, isPeak, nx, beakX, actualDockY, poleOff, bendFrac))
            }
            upperFront.forEachIndexed { i, n -> addCardAndTether(n, upperCardLefts[i], true, upperBendFracs[i]) }
            lowerFront.forEachIndexed { i, n -> addCardAndTether(n, lowerCardLefts[i], false, lowerBendFracs[i]) }

            // Zero-Occlusion Micro-Pills (skipped during active pinch!)
            val pillLodAlpha = ((zoomScale - 0.72f) / 0.16f).coerceIn(0f, 1f)
            val placedPills = mutableListOf<PlacedHorizontalMicroPill>()
            if (!isZoomInteracting && pillLodAlpha >= 0.05f) {
                val pillPlacer = StarBridgeGeometry.HorizontalPillPlacer(
                    corridorMinY = upperDeckBeakY + 5f * densityPx,
                    corridorMaxY = lowerDeckBeakY - 5f * densityPx,
                    canvasMinX = 8f * densityPx,
                    canvasMaxX = totalWidthPx - 8f * densityPx,
                    regularBridges = resolvedRegularBridges,
                    longPortals = emptyList(),
                    horizonArchFactor = targetHorizonFactor,
                    regularLaneStepPx = regularLaneStepPx,
                    nodeObstacles = nodeObstacles,
                    tethers = tetherObstacles,
                    nowXPx = nowXPx,
                    nowYPx = nowToYPx,
                    nowDotRadiusPx = 14f * densityPx,
                    bridgePadPx = 6.5f * densityPx,
                    spinePadPx = 7f * densityPx,
                    nodePadPx = 7f * densityPx,
                    tetherPadXPx = 7f * densityPx,
                    tetherPadYPx = 4f * densityPx,
                    pillGapPx = 5f * densityPx,
                    evalWaveY = evalToWave,
                    focusedLongPortalTaskId = null,
                    densityScale = densityPx
                )
                val upperBayY = upperDeckBeakY + 15f * densityPx
                val lowerBayY = lowerDeckBeakY - 15f * densityPx

                resolvedRegularBridges.forEach { bridge ->
                    val arc = bridge.arc
                    val suppressed = if (toIsHorizon) bridge.isDemotedToTrack || bridge.isOverflowFolded else arc.isOverflowFolded
                    if (suppressed) return@forEach
                    val measured = premeasured.regularDurations[arc.taskId] ?: return@forEach
                    if (bridge.ex - bridge.sx < 72f * densityPx) return@forEach
                    val catColor = Color(arc.categoryColorHex)
                    val pillW = measured.widthPx
                    val pillH = measured.heightPx
                    val halfH = pillH * 0.5f
                    val midX = (bridge.sx + bridge.ex) * 0.5f
                    val midY = StarBridgeGeometry.evalHorizontalBridgeY(bridge, midX, targetHorizonFactor, regularLaneStepPx, evalToWave)
                    val dir = if (bridge.side == BridgeSide.UPPER) -1f else 1f
                    val cands = listOf(
                        GeoPoint(midX, midY + dir * (halfH + 8f * densityPx)),
                        GeoPoint(midX, midY + dir * (halfH + 14f * densityPx)),
                        GeoPoint(midX, if (dir < 0f) upperBayY else lowerBayY)
                    )
                    pillPlacer.tryPlace(cands, pillW, pillH, GeoPoint(midX, midY + dir * (halfH + 8f * densityPx)))?.let { chosen ->
                        placedPills.add(
                            PlacedHorizontalMicroPill("dur_${arc.taskId}", measured.text, catColor, pillW, pillH, chosen, (if (arc.isDimmed) 0.30f else 1f) * pillLodAlpha, arc.isDimmed, arc.taskId, null, false)
                        )
                    }
                }
            }

            // Top Ruler Day Markers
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
                if (placedRulerSpans.none { (l, r) -> mLeft - rulerGapPx < r && mRight + rulerGapPx > l }) {
                    placedRulerSpans.add(mLeft to mRight)
                    placedDayMarkers.add(PlacedRulerDayMarker("day_${idx}_${marker.label}", marker.label, marker.isToday, mLeft, dm.widthPx, dm.heightPx))
                }
            }

            HorizontalStageCache(
                columnXsPx = columnXsPx,
                fromColumnYsPx = fromColYs,
                toColumnYsPx = toColYs,
                sampledBaseWave = sampledBaseWave,
                resolvedBridges = resolvedRegularBridges,
                dualBridgeDraws = dualBridgeDraws,
                foldedShortSpans = foldedShortSpans,
                allSpanEndpoints = allSpanEndpoints,
                focusHeroLaneY = focusHeroLaneY,
                tetherDraws = tetherDraws,
                cardPlacements = cardPlacements,
                placedPills = placedPills,
                placedDayMarkers = placedDayMarkers,
                nowLeftPx = nowLeftPx,
                nowXPx = nowXPx,
                fromIsHorizonArc = fromIsHorizon,
                toIsHorizonArc = toIsHorizon
            )
        }

        val cardPlacementsState = remember { mutableStateOf<Map<Long, HorizontalCardPlacement>>(emptyMap()) }
        cardPlacementsState.value = stage.cardPlacements

        fun animateZoomAnchored(targetZoom: Float) {
            val clamped = targetZoom.coerceIn(H_MIN_ZOOM, H_MAX_ZOOM)
            if (abs(clamped - zoomScale) < 0.002f) return
            zoomAnimJob?.cancel()
            val startZoom = zoomScale
            val focalViewportX = viewportWidthPx * 0.46f
            val anchorWorldPx = StarBridgeGeometry.captureHorizontalAnchorWorldPx(
                scrollPx = scrollState.value.toFloat(),
                anchorViewportPx = focalViewportX,
                startOffsetPx = startOffsetPx,
                zoom = startZoom
            )
            zoomAnimJob = coroutineScope.launch {
                isZoomInteracting = true
                try {
                    animate(startZoom, clamped, animationSpec = tween(180, easing = FastOutSlowInEasing)) { value, _ ->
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
            (stage.nowXPx - viewportWidthPx * 0.44f)
                .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                .roundToInt()
        }

        // Latest refs for decoupled LaunchedEffect(Unit) -> NEVER cancels in-flight scroll animations!
        val latestTargetNowScrollPx by rememberUpdatedState(targetNowScrollPx)
        val latestViewportWidthPx by rememberUpdatedState(viewportWidthPx)
        val latestTotalWidthPx by rememberUpdatedState(totalWidthPx)
        val latestMapNodeX by rememberUpdatedState(::mapNodeX)
        val latestStage by rememberUpdatedState(stage)
        val latestTimeColumns by rememberUpdatedState(timeColumns)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)
        val latestNowMillis by rememberUpdatedState(nowMillis)
        val latestOnFocalDay by rememberUpdatedState(onFocalEpochDayChanged)
        val latestProximityMode by rememberUpdatedState(proximityPopOutCards)
        val latestOnNodeClick by rememberUpdatedState(onNodeClick)
        val latestOnNodeFocusToggle by rememberUpdatedState(onNodeFocusToggle)
        val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)

        LaunchedEffect(layout.nodes.isNotEmpty()) {
            if (!hasAutoScrolledInitial && layout.nodes.isNotEmpty()) {
                hasAutoScrolledInitial = true
                scrollState.scrollTo(latestTargetNowScrollPx)
            }
        }
        LaunchedEffect(Unit) {
            scrollToNowSignal.collect {
                pinnedPopColumnIndex = null
                scrollState.animateScrollTo(latestTargetNowScrollPx)
            }
        }
        LaunchedEffect(Unit) {
            scrollToXSignal.collect { targetXDp ->
                val targetPx = (latestMapNodeX(targetXDp) - latestViewportWidthPx * 0.44f)
                    .coerceIn(0f, (latestTotalWidthPx - latestViewportWidthPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Unified structured Jump Request handler (launches scroll in coroutineScope so consuming NEVER cancels animation!)
        LaunchedEffect(pendingJumpRequest, layout, stage.columnXsPx) {
            val req = pendingJumpRequest ?: return@LaunchedEffect
            val resolved = TimelineNavigationEngine.resolveJumpTarget(req, layout, nowMillis) ?: return@LaunchedEffect
            val targetX = if (resolved.columnIndex != null && resolved.columnIndex in stage.columnXsPx.indices) {
                stage.columnXsPx[resolved.columnIndex]
            } else {
                mapNodeX(resolved.targetXDp)
            }
            val targetPx = (targetX - viewportWidthPx * 0.44f)
                .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                .roundToInt()
            if (resolved.popCard && resolved.columnIndex != null) {
                pinnedPopColumnIndex = resolved.columnIndex
                pinnedPopAnchorScrollPx = targetPx.toFloat()
            }
            onConsumeJumpRequest(req.requestId)
            jumpScrollJob?.cancel()
            jumpScrollJob = coroutineScope.launch {
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Smooth 220ms bridge enter/exit fade & lift animation loop (runs ONLY while bridges transition!)
        LaunchedEffect(stage.dualBridgeDraws) {
            val nowNs = System.nanoTime()
            if (bridgeTransitionTracker.syncActive(stage.dualBridgeDraws, nowNs)) {
                bridgeAnimTick.longValue = nowNs
                while (bridgeTransitionTracker.hasActiveTransitions()) {
                    withFrameNanos { frameNs ->
                        bridgeTransitionTracker.step(frameNs)
                        bridgeAnimTick.longValue = frameNs
                    }
                }
            }
        }

        // Scroll velocity tracker: NEVER vanishes cards on normal drag/scroll! ONLY gently dims > 2400dp/s.
        LaunchedEffect(Unit) {
            var lastVal = scrollState.value
            var lastNs = System.nanoTime()
            var settleJob: Job? = null
            snapshotFlow { scrollState.value }.collect { curVal ->
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs).coerceAtLeast(4_000_000L)) / 1_000_000_000f
                val velDpPerSec = (abs(curVal - lastVal) / densityPx) / dtSec
                lastVal = curVal
                lastNs = nowNs

                if (pinnedPopColumnIndex != null && abs(curVal - pinnedPopAnchorScrollPx) > 84f * densityPx) {
                    pinnedPopColumnIndex = null
                }
                val targetAlpha = TimelineNavigationEngine.computeBallisticFlingCardAlpha(velDpPerSec)
                ballisticTargetAlpha = targetAlpha
                isBallisticFling = velDpPerSec >= TimelineNavigationEngine.BALLISTIC_FLING_SPEED_DP_S
                settleJob?.cancel()
                settleJob = launch {
                    delay(120L)
                    ballisticTargetAlpha = 1f
                    isBallisticFling = false
                }
            }
        }

        // Zero-recomposition scroll-synced dynamic top-left header date!
        val dateAnchors = remember(stage.columnXsPx, timeColumns, stage.nowXPx, nowMillis) {
            TimelineNavigationEngine.buildMergedDateAnchors(
                columnPositionsPx = stage.columnXsPx,
                columnTimestampsMillis = timeColumns.map { it.timestampMillis },
                nowPosPx = stage.nowXPx,
                nowMillis = nowMillis
            )
        }
        val latestDateAnchors by rememberUpdatedState(dateAnchors)
        LaunchedEffect(Unit) {
            snapshotFlow {
                val focalX = scrollState.value.toFloat() + latestViewportWidthPx * 0.44f
                TimelineNavigationEngine.resolveFocalEpochDay(
                    focalPosPx = focalX,
                    anchors = latestDateAnchors,
                    fallbackMillis = latestNowMillis,
                    zoneId = zoneId
                )
            }.distinctUntilChanged().collect { epochDay ->
                latestOnFocalDay(epochDay)
            }
        }

        // Static subtle dot-grid backdrop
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
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dotShiftX = (-(scrollState.value.toFloat() * 0.24f)) % dotSpacingPx
            translate(left = dotShiftX) {
                drawPoints(backdropDots, PointMode.Points, waveColors.subtleGuideLine.copy(alpha = 0.18f), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }

        // Continuous scroll-wave cross-blooming pop-out entries (up to 2 adjacent columns smoothly rising/sinking!)
        val poppedBloomEntries by remember(
            proximityPopOutCards,
            isScrubbingMiniMap,
            isZoomInteracting,
            pinnedPopColumnIndex,
            stage.columnXsPx,
            viewportWidthPx,
            densityPx
        ) {
            derivedStateOf {
                if (proximityPopOutCards && !isScrubbingMiniMap && !isZoomInteracting) {
                    val fx = scrollState.value.toFloat() + viewportWidthPx * 0.44f
                    TimelineNavigationEngine.computeProximityBloomWave(
                        focalPosPx = fx,
                        columnPositionsPx = stage.columnXsPx,
                        outerRadiusPx = 148f * densityPx,
                        innerPlateauPx = 32f * densityPx,
                        pinnedColumnIndex = pinnedPopColumnIndex,
                        maxActiveCards = 2
                    )
                } else emptyList()
            }
        }
        val activePopColumnIndex = poppedBloomEntries.firstOrNull()?.columnIndex
        fun bloomForColumn(colIdx: Int): Float =
            poppedBloomEntries.firstOrNull { it.columnIndex == colIdx }?.bloom ?: 0f

        val scratchPath = remember { Path() }
        val scratchPath2 = remember { Path() }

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
                        val desired = zoomAnchorHolder.pendingScrollPx
                        if (desired != null) {
                            val clamped = desired.roundToInt().coerceIn(0, scrollState.maxValue)
                            val delta = (clamped - scrollState.value).toFloat()
                            if (abs(delta) >= 0.5f) scrollState.dispatchRawDelta(delta)
                            zoomAnchorHolder.pendingScrollPx = null
                        }
                    }
            ) {
                // =========================================================================
                // LAYER A: STATIC / MORPH VECTOR CANVAS (0 idle redraws, 0 morph recompositions!)
                // =========================================================================
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            fun findHitBridgeTaskId(offset: Offset, hitTolPx: Float): Long? {
                                val s = latestStage
                                val pNow = if (latestPendingStyleSwitch) 0f else morphAnim.value
                                return s.dualBridgeDraws
                                    .mapNotNull { bd ->
                                        if (offset.x in (bd.bridge.sx - 10f)..(bd.bridge.ex + 10f)) {
                                            val wy = bd.sampledCurve.evalCrossAtAxis(offset.x, pNow)
                                            val d = abs(offset.y - wy)
                                            if (d <= hitTolPx) bd.bridge.arc.taskId to d else null
                                        } else null
                                    }
                                    .minByOrNull { it.second }
                                    ?.first
                            }

                            detectTapGestures(
                                onLongPress = { pressOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val pNow = if (latestPendingStyleSwitch) 0f else morphAnim.value
                                    val hitRadiusPx = 32.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx[i]
                                        val cy = s.fromColumnYsPx[i] + (s.toColumnYsPx[i] - s.fromColumnYsPx[i]) * pNow
                                        val d = hypot(pressOffset.x - cx, pressOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadiusPx) {
                                        val col = cols[bestIdx]
                                        val ordered = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, latestFocusedId)
                                        val target = ordered.firstOrNull { it.isPaired } ?: ordered.first()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(target.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }
                                    val hitBridge = findHitBridgeTaskId(pressOffset, 16.dp.toPx())
                                    if (hitBridge != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(hitBridge)
                                    }
                                },
                                onTap = { tapOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val pNow = if (latestPendingStyleSwitch) 0f else morphAnim.value
                                    val hitRadiusPx = 30.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.columnXsPx[i]
                                        val cy = s.fromColumnYsPx[i] + (s.toColumnYsPx[i] - s.fromColumnYsPx[i]) * pNow
                                        val isPeak = cols[i].nodes.first().wavePosition == WavePosition.PEAK
                                        val labelCenterY = if (isPeak) upperDeckBeakY - 14.dp.toPx() else lowerDeckBeakY + 18.dp.toPx()
                                        val hitMicro = latestProximityMode &&
                                            abs(tapOffset.x - cx) <= 36.dp.toPx() &&
                                            abs(tapOffset.y - labelCenterY) <= 18.dp.toPx()
                                        val d = if (hitMicro) abs(tapOffset.x - cx) * 0.65f else hypot(tapOffset.x - cx, tapOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadiusPx) {
                                        val col = cols[bestIdx]
                                        if (latestProximityMode && pinnedPopColumnIndex != bestIdx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val targetPx = (s.columnXsPx[bestIdx] - latestViewportWidthPx * 0.44f)
                                                .coerceIn(0f, (latestTotalWidthPx - latestViewportWidthPx).coerceAtLeast(0f))
                                                .roundToInt()
                                            pinnedPopColumnIndex = bestIdx
                                            pinnedPopAnchorScrollPx = targetPx.toFloat()
                                            jumpScrollJob?.cancel()
                                            jumpScrollJob = coroutineScope.launch { scrollState.animateScrollTo(targetPx) }
                                        } else {
                                            if (col.nodes.size >= 2) latestOnOpenCluster(col)
                                            else latestOnNodeClick(col.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }
                                    val hitBridge = findHitBridgeTaskId(tapOffset, 14.dp.toPx())
                                    if (hitBridge != null) {
                                        latestOnNodeFocusToggle(hitBridge)
                                    } else if (latestFocusedId != null) {
                                        latestOnNodeFocusToggle(latestFocusedId!!)
                                    }
                                }
                            )
                        }
                ) {
                    val morphP = if (latestPendingStyleSwitch) 0f else morphAnim.value
                    @Suppress("UNUSED_VARIABLE")
                    val bridgeFrameTick = bridgeAnimTick.longValue
                    val liveHorizonFactor = (if (stage.fromIsHorizonArc) 1f else 0f) * (1f - morphP) +
                        (if (stage.toIsHorizonArc) 1f else 0f) * morphP
                    val visLeft = scrollState.value - 150f
                    val visRight = scrollState.value + viewportWidthPx + 150f

                    // 1. Day divider hairlines
                    layout.dayMarkers.forEach { marker ->
                        val mx = mapNodeX(marker.xDp)
                        if (mx < visLeft || mx > visRight) return@forEach
                        drawLine(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    if (marker.isToday) waveColors.nowBeaconColor.copy(alpha = 0.18f) else waveColors.subtleGuideLine.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(mx, topRulerHeightPx),
                            end = Offset(mx, size.height - bottomMarginPx),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // 2. Viewport-clipped Sculpted Main Spine (v8.1.0: confident 3.8dp core + 14dp halo + 1.0dp specular!)
                    if (fillMorphedHorizontalPath(scratchPath, stage.sampledBaseWave, morphP, visLeft, visRight)) {
                        drawPath(scratchPath, waveColors.waveGlow.copy(alpha = 0.28f), style = Stroke(14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(
                            path = scratchPath,
                            brush = Brush.horizontalGradient(
                                listOf(waveColors.waveBaseStart.copy(alpha = 0.72f), waveColors.waveBaseEnd.copy(alpha = 0.80f), waveColors.waveBaseStart.copy(alpha = 0.72f)),
                                startX = max(0f, visLeft),
                                endX = max(visLeft + 100f, visRight)
                            ),
                            style = Stroke(3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(scratchPath, Color.White.copy(alpha = 0.26f), style = Stroke(1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }

                    // 3. Folded short spans (v8.1.0 User A1: whisper-thin 2.0dp tinted micro-ribbon hugging main spine!)
                    stage.foldedShortSpans.forEach { folded ->
                        if (folded.ex < visLeft || folded.sx > visRight) return@forEach
                        if (focusedTaskId == folded.arc.taskId) return@forEach
                        val isDim = focusedTaskId != null || folded.arc.isDimmed
                        val catColor = Color(folded.arc.categoryColorHex)
                        if (fillMorphedHorizontalPath(scratchPath, stage.sampledBaseWave, morphP, max(folded.sx, visLeft), min(folded.ex, visRight))) {
                            drawPath(
                                path = scratchPath,
                                color = catColor.copy(alpha = if (isDim) 0.14f else if (folded.arc.isCompleted) 0.24f else 0.46f),
                                style = Stroke(2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // 4. Live-morphing Tethers (smoothly synced with continuous proximity bloom wave!)
                    val isDarkCanvas = waveColors.canvasBackgroundTop.luminance() < 0.45f
                    val ballisticAlpha = ballisticCardAlphaState.value
                    stage.tetherDraws.forEach { t ->
                        if (max(t.nx, t.beakX) < visLeft || min(t.nx, t.beakX) > visRight) return@forEach
                        val colPos = t.colPos
                        val colBloom = if (proximityPopOutCards) bloomForColumn(colPos) else 1f
                        if (proximityPopOutCards && colBloom <= 0.02f) return@forEach
                        val ny = if (colPos in stage.fromColumnYsPx.indices) {
                            stage.fromColumnYsPx[colPos] + (stage.toColumnYsPx[colPos] - stage.fromColumnYsPx[colPos]) * morphP
                        } else centerYPx
                        val nodeEdgeY = if (t.isPeak) ny - t.poleOff else ny + t.poleOff
                        val validDir = (t.isPeak && t.beakTipY < nodeEdgeY) || (!t.isPeak && t.beakTipY > nodeEdgeY)
                        val accent = if (t.node.nodeType == TimelineNodeType.START) waveColors.startNodeColor else waveColors.deadlineNodeColor
                        val isFoc = focusedTaskId == t.node.taskWithDetails.task.id || activePopColumnIndex == colPos
                        val isDim = t.node.isDimmed || (focusedTaskId != null && !isFoc)
                        val baseAlpha = when {
                            isFoc -> 1f
                            isDim -> 0.16f
                            t.node.taskWithDetails.task.isCompleted -> 0.36f
                            else -> 0.88f
                        }
                        val alpha = if (proximityPopOutCards) baseAlpha * colBloom * ballisticAlpha else baseAlpha
                        if (validDir) {
                            scratchPath.reset()
                            scratchPath.moveTo(t.beakX, t.beakTipY)
                            if (abs(t.beakX - t.nx) < 1.5f) {
                                scratchPath.lineTo(t.nx, nodeEdgeY)
                            } else {
                                val bendY = t.beakTipY + (nodeEdgeY - t.beakTipY) * t.bendFrac
                                scratchPath.cubicTo(t.beakX, bendY, t.nx, bendY, t.nx, nodeEdgeY)
                            }
                            drawPath(scratchPath, accent.copy(alpha = (if (isDarkCanvas) 0.88f else 0.94f) * alpha), style = Stroke((if (isFoc) 1.8.dp else 1.4.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        drawCircle(accent.copy(alpha = alpha), 2.dp.toPx(), Offset(t.beakX, t.beakTipY))
                    }

                    // 5. Zoom-Adaptive Star Bridges / Parallel Wave Tracks (CONSTANT LUSH STROKE WIDTH at ALL zooms!)
                    val drawHBridge: (DualSampledHorizontalBridge) -> Unit = { bd ->
                        val bridge = bd.bridge
                        val arc = bridge.arc
                        if (bridge.ex >= visLeft && bridge.sx <= visRight) {
                            val isFoc = focusedTaskId == arc.taskId
                            val lift = if (isFoc) 1f else bridgeTransitionTracker.liftFor(arc.taskId).coerceIn(0f, 1f)
                            if (lift > 0.01f) {
                                val isDimByFocus = focusedTaskId != null && !isFoc
                                val rawAlpha = when {
                                    isFoc -> 1f
                                    isDimByFocus || arc.isDimmed -> 0.12f
                                    arc.isCompleted -> 0.36f
                                    else -> 1f
                                } * lift
                                val isQuietOverflow = !isFoc && (if (liveHorizonFactor > 0.5f) bridge.isOverflowFolded else arc.isOverflowFolded)
                                val isCalmDemoted = bridge.isDemotedToTrack && liveHorizonFactor > 0.5f && !isFoc
                                val baseAlpha = if (isCalmDemoted) rawAlpha * 0.62f else rawAlpha
                                val catColor = Color(arc.categoryColorHex)

                                if (isQuietOverflow) {
                                    if (fillMorphedHorizontalPath(scratchPath, bd.sampledCurve, morphP, visLeft, visRight)) {
                                        drawPath(scratchPath, catColor.copy(alpha = 0.24f * rawAlpha), style = Stroke(2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                } else if (bd.isNowAlignedActive) {
                                    if (bd.progressEndX < bridge.ex - 1f &&
                                        fillMorphedHorizontalPath(scratchPath, bd.sampledCurve, morphP, max(bd.progressEndX, visLeft), min(bridge.ex, visRight))
                                    ) {
                                        drawPath(
                                            scratchPath,
                                            catColor.copy(alpha = (if (isCalmDemoted) 0.20f else 0.32f) * baseAlpha),
                                            style = Stroke((if (isFoc) 5.2f else 3.8f).dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f))
                                        )
                                    }
                                    if (bd.progressEndX > bridge.sx + 1f &&
                                        fillMorphedHorizontalPath(scratchPath, bd.sampledCurve, morphP, max(bridge.sx, visLeft), min(bd.progressEndX, visRight))
                                    ) {
                                        val coreW = (if (isFoc) 5.6f else if (isCalmDemoted) 3.2f else 4.6f).dp.toPx()
                                        val glowW = (if (isFoc) 11.5f else if (isCalmDemoted) 6.0f else 9.2f).dp.toPx()
                                        drawPath(scratchPath, bd.glowBrush, alpha = baseAlpha, style = Stroke(glowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(scratchPath, bd.coreBrush, alpha = baseAlpha, style = Stroke(coreW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(scratchPath, Color.White.copy(alpha = 0.34f * baseAlpha), style = Stroke(1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                } else {
                                    if (fillMorphedHorizontalPath(scratchPath, bd.sampledCurve, morphP, visLeft, visRight)) {
                                        val coreW = (if (isFoc) 5.6f else if (isCalmDemoted) 3.2f else 4.6f).dp.toPx()
                                        val glowW = (if (isFoc) 11.5f else if (isCalmDemoted) 6.0f else 9.2f).dp.toPx()
                                        drawPath(scratchPath, bd.glowBrush, alpha = baseAlpha, style = Stroke(glowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(scratchPath, bd.coreBrush, alpha = baseAlpha, style = Stroke(coreW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(scratchPath, Color.White.copy(alpha = 0.30f * baseAlpha), style = Stroke(1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                            }
                        }
                    }
                    stage.dualBridgeDraws.forEach { if (focusedTaskId != it.bridge.arc.taskId) drawHBridge(it) }
                    stage.dualBridgeDraws.forEach { if (focusedTaskId == it.bridge.arc.taskId) drawHBridge(it) }

                    // 6. Focused Override Hero Arch for any focused HIDDEN_WIDE or FOLDED_SHORT task
                    //    (Non-focused HIDDEN_WIDE tasks draw ZERO portal hooks & ZERO portal pills!)
                    if (focusedTaskId != null && stage.dualBridgeDraws.none { it.bridge.arc.taskId == focusedTaskId }) {
                        val heroArc = layout.spanArcs.firstOrNull { it.taskId == focusedTaskId }
                        val endpoints = stage.allSpanEndpoints[focusedTaskId]
                        val heroLift = focusHeroLift.value.coerceIn(0.05f, 1f)
                        if (heroArc != null && endpoints != null) {
                            val sp = endpoints.first
                            val ep = endpoints.second
                            val catColor = Color(heroArc.categoryColorHex)
                            val targetLaneY = sp.y + (stage.focusHeroLaneY - sp.y) * heroLift
                            scratchPath2.reset()
                            val steps = 32
                            for (i in 0..steps) {
                                val x = sp.x + (ep.x - sp.x) * (i.toFloat() / steps)
                                val y = StarBridgeGeometry.evalFocusedLongLinkY(x, sp.x, sp.y, ep.x, ep.y, targetLaneY)
                                if (i == 0) scratchPath2.moveTo(x, y) else scratchPath2.lineTo(x, y)
                            }
                            val heroBrush = Brush.horizontalGradient(
                                listOf(waveColors.startNodeColor, catColor, waveColors.deadlineNodeColor),
                                startX = sp.x,
                                endX = ep.x
                            )
                            drawPath(scratchPath2, catColor.copy(alpha = 0.28f * heroLift), style = Stroke(15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(scratchPath2, heroBrush, alpha = heroLift, style = Stroke(5.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(scratchPath2, Color.White.copy(alpha = 0.42f * heroLift), style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }

                    // 7. Static NOW vertical hairline (living bouncing orb renders in Layer B!)
                    if (stage.nowXPx in (visLeft - 40f)..(visRight + 40f)) {
                        drawLine(
                            brush = Brush.verticalGradient(
                                listOf(waveColors.nowBeaconColor.copy(alpha = 0.62f), waveColors.nowBeaconColor.copy(alpha = 0.28f), Color.Transparent),
                                startY = topRulerHeightPx - 3.dp.toPx(),
                                endY = size.height - bottomMarginPx
                            ),
                            start = Offset(stage.nowXPx, topRulerHeightPx - 3.dp.toPx()),
                            end = Offset(stage.nowXPx, size.height - bottomMarginPx),
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }

                    // 8. Static Sculpted Nodes + Overlap-Culled Frameless Micro-Labels (in Proximity Pop-Out mode!)
                    var lastPeakMicroRightX = Float.NEGATIVE_INFINITY
                    var lastTroughMicroRightX = Float.NEGATIVE_INFINITY
                    val microGapPx = 8f * densityPx
                    timeColumns.forEachIndexed { idx, col ->
                        val nx = stage.columnXsPx[idx]
                        if (nx < visLeft || nx > visRight) return@forEachIndexed
                        val ny = stage.fromColumnYsPx[idx] + (stage.toColumnYsPx[idx] - stage.fromColumnYsPx[idx]) * morphP
                        val promoted = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
                        if (col.nodes.size == 1) {
                            val node = promoted.first()
                            drawSculptedNodeStatic(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id || activePopColumnIndex == idx,
                                isDimmedByFocus = focusedTaskId != null && focusedTaskId != node.taskWithDetails.task.id,
                                waveColors = waveColors,
                                scratchPath = scratchPath
                            )
                        } else {
                            drawSimultaneousTwinCapsuleStatic(
                                column = col.copy(nodes = promoted),
                                center = Offset(nx, ny),
                                twinPoleOffsetPx = twinPoleOffsetFor(col.nodes.size),
                                capsuleHalfWPx = capsuleHalfWPx,
                                capsuleHalfHPx = capsuleHalfHFor(col.nodes.size),
                                focusedTaskId = focusedTaskId,
                                isHighlighted = activePopColumnIndex == idx,
                                waveColors = waveColors,
                                countLayout = premeasured.clusterCountLayouts[col.nodes.size],
                                scratchPath = scratchPath
                            )
                        }

                        val microReveal = if (proximityPopOutCards) (1f - bloomForColumn(idx) * 1.15f).coerceIn(0f, 1f) else 0f
                        if (proximityPopOutCards && microReveal > 0.03f) {
                            val clkLayout = premeasured.microClockLayouts[idx]
                            val titleLayout = premeasured.microTitleLayouts[idx]
                            if (clkLayout != null && titleLayout != null) {
                                val anyFoc = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
                                val labelHalfW = max(clkLayout.size.width, titleLayout.size.width) * 0.5f
                                val labelLeft = nx - labelHalfW
                                val labelRight = nx + labelHalfW
                                val isPeak = col.nodes.first().wavePosition == WavePosition.PEAK
                                val lastRight = if (isPeak) lastPeakMicroRightX else lastTroughMicroRightX
                                if (anyFoc || labelLeft >= lastRight + microGapPx) {
                                    if (isPeak) lastPeakMicroRightX = labelRight else lastTroughMicroRightX = labelRight
                                    val lblAlpha = when {
                                        anyFoc -> 1f
                                        focusedTaskId != null -> 0.24f
                                        col.nodes.all { it.isDimmed } -> 0.24f
                                        col.nodes.all { it.taskWithDetails.task.isCompleted } -> 0.50f
                                        else -> 0.88f
                                    } * microReveal
                                    val labelY = if (isPeak) upperDeckBeakY - 26.dp.toPx() else lowerDeckBeakY + 6.dp.toPx()
                                    drawText(clkLayout, topLeft = Offset(nx - clkLayout.size.width * 0.5f, labelY), alpha = lblAlpha)
                                    drawText(titleLayout, topLeft = Offset(nx - titleLayout.size.width * 0.5f, labelY + clkLayout.size.height + 1.dp.toPx()), alpha = lblAlpha)
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // LAYER B: LIGHTWEIGHT DYNAMIC KINETIC OVERLAY CANVAS
                // =========================================================================
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pulseProgress = pulseProgressState.value
                    val flowPhase = flowPhaseState.value
                    val bouncePhase = bouncePhaseState.value
                    val morphP = if (latestPendingStyleSwitch) 0f else morphAnim.value
                    val visLeft = scrollState.value - 80f
                    val visRight = scrollState.value + viewportWidthPx + 80f

                    // Living flowing & bouncing NOW light-orb + curve-touchdown ripples & splash sparks!
                    val liveNowX = TimelineNavigationEngine.interpolatePosAtTimestamp(
                        timestampMillis = System.currentTimeMillis(),
                        anchors = dateAnchors,
                        fallbackPosPx = stage.nowXPx
                    )
                    if (liveNowX in visLeft..visRight) {
                        val groundY = stage.sampledBaseWave.evalCrossAtAxis(liveNowX, morphP)
                        val bounce = TimelineNavigationEngine.computeBouncingNowOrbPhysics(bouncePhase)
                        val cyan = waveColors.nowBeaconColor
                        val aquaLight = lerp(cyan, Color(0xFFCCFBF1), 0.45f)

                        if (bounce.impactFlashAlpha > 0.02f) {
                            val flashR = (10f + 10f * (1f - bounce.impactFlashAlpha)) * densityPx
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.65f * bounce.impactFlashAlpha),
                                        cyan.copy(alpha = 0.45f * bounce.impactFlashAlpha),
                                        Color.Transparent
                                    ),
                                    center = Offset(liveNowX, groundY),
                                    radius = flashR
                                ),
                                radius = flashR,
                                center = Offset(liveNowX, groundY)
                            )
                        }
                        if (bounce.ripple1Alpha > 0.015f) {
                            val r1 = (4.5f + 16f * bounce.ripple1Progress) * densityPx
                            drawOval(
                                color = cyan.copy(alpha = bounce.ripple1Alpha * 0.72f),
                                topLeft = Offset(liveNowX - r1, groundY - r1 * 0.55f),
                                size = Size(r1 * 2f, r1 * 1.10f),
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                        if (bounce.ripple2Alpha > 0.015f) {
                            val r2 = (4.5f + 18f * bounce.ripple2Progress) * densityPx
                            drawOval(
                                color = aquaLight.copy(alpha = bounce.ripple2Alpha * 0.56f),
                                topLeft = Offset(liveNowX - r2, groundY - r2 * 0.55f),
                                size = Size(r2 * 2f, r2 * 1.10f),
                                style = Stroke(width = 1.15.dp.toPx())
                            )
                        }
                        if (bounce.splashAlpha > 0.02f) {
                            val sp = bounce.splashProgress
                            for (k in 0 until 5) {
                                val angle = -2.55 + k * 0.48
                                val dist = (4f + 14f * sp) * densityPx
                                val sx = liveNowX + kotlin.math.cos(angle).toFloat() * dist
                                val sy = groundY + kotlin.math.sin(angle).toFloat() * dist
                                val sr = (1.9f - 1.0f * sp).coerceAtLeast(0.6f) * densityPx
                                drawCircle(color = Color.White.copy(alpha = bounce.splashAlpha * 0.90f), radius = sr, center = Offset(sx, sy))
                            }
                        }
                        val hopPx = 12.dp.toPx() * bounce.heightNorm
                        val orbX = liveNowX
                        val orbY = groundY - hopPx
                        val baseR = 5.8.dp.toPx()
                        val rx = baseR * bounce.scaleX
                        val ry = baseR * bounce.scaleY
                        if (bounce.heightNorm > 0.08f) {
                            drawLine(
                                brush = Brush.verticalGradient(
                                    colors = listOf(aquaLight.copy(alpha = 0.40f), Color.Transparent),
                                    startY = orbY,
                                    endY = groundY
                                ),
                                start = Offset(orbX, orbY),
                                end = Offset(liveNowX, groundY),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(cyan.copy(alpha = 0.42f), Color.Transparent),
                                center = Offset(orbX, orbY),
                                radius = baseR * 2.2f
                            ),
                            radius = baseR * 2.2f,
                            center = Offset(orbX, orbY)
                        )
                        drawOval(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, aquaLight, cyan),
                                center = Offset(orbX - rx * 0.28f, orbY - ry * 0.28f),
                                radius = maxOf(rx, ry) * 1.55f
                            ),
                            topLeft = Offset(orbX - rx, orbY - ry),
                            size = Size(rx * 2f, ry * 2f)
                        )
                    }

                    stage.dualBridgeDraws.forEach { bd ->
                        if (!bd.isNowAlignedActive) return@forEach
                        val b = bd.bridge
                        if (b.ex < visLeft || b.sx > visRight) return@forEach
                        if (focusedTaskId != null && focusedTaskId != b.arc.taskId) return@forEach
                        val catColor = Color(b.arc.categoryColorHex)
                        val litSpan = bd.progressEndX - b.sx
                        if (litSpan > 16.dp.toPx()) {
                            val beadX = b.sx + litSpan * flowPhase
                            if (beadX in visLeft..visRight) {
                                val beadY = bd.sampledCurve.evalCrossAtAxis(beadX, morphP)
                                drawCircle(catColor.copy(alpha = 0.45f), 4.4.dp.toPx(), Offset(beadX, beadY))
                                drawCircle(Color.White.copy(alpha = 0.94f), 1.9.dp.toPx(), Offset(beadX, beadY))
                            }
                        }
                        if (bd.progressEndX in visLeft..visRight) {
                            val headY = bd.sampledCurve.evalCrossAtAxis(bd.progressEndX, morphP)
                            drawNowAlignedCometHead(Offset(bd.progressEndX, headY), catColor, waveColors.nowBeaconColor, pulseProgress)
                        }
                    }

                    timeColumns.forEachIndexed { idx, col ->
                        val nx = stage.columnXsPx[idx]
                        if (nx < visLeft || nx > visRight) return@forEachIndexed
                        val lead = col.nodes.first()
                        val task = lead.taskWithDetails.task
                        if (!task.isCompleted && !lead.isDimmed &&
                            (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL)
                        ) {
                            val ny = stage.fromColumnYsPx[idx] + (stage.toColumnYsPx[idx] - stage.fromColumnYsPx[idx]) * morphP
                            val core = if (lead.nodeType == TimelineNodeType.START) waveColors.startNodeColor
                            else if (lead.urgency == TaskUrgency.OVERDUE) waveColors.overdueColor
                            else waveColors.deadlineNodeColor
                            drawCircle(core.copy(alpha = (1f - pulseProgress) * 0.44f), (9.dp + 11.dp * pulseProgress).toPx(), Offset(nx, ny), style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }

                // 2. ZERO-OCCLUSION MICRO-PILL LAYER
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
                            color = if (marker.isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else waveColors.cardSurface.copy(alpha = 0.84f),
                            border = BorderStroke(0.75.dp, if (marker.isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.40f) else waveColors.cardBorder.copy(alpha = 0.72f)),
                            modifier = Modifier
                                .offset { IntOffset(marker.leftPx.roundToInt(), rulerTopPx) }
                                .size(with(density) { marker.widthPx.toDp() }, with(density) { marker.heightPx.toDp() })
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(marker.label, style = rulerPillTextStyle, fontWeight = if (marker.isToday) FontWeight.Bold else FontWeight.Medium, color = if (marker.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = waveColors.nowBeaconColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .offset { IntOffset(stage.nowLeftPx.roundToInt(), rulerTopPx) }
                        .size(with(density) { premeasured.nowPill.widthPx.toDp() }, with(density) { premeasured.nowPill.heightPx.toDp() })
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.size(4.5.dp).clip(CircleShape).background(Color.White))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(premeasured.nowPill.text, style = nowRulerTextStyle, color = Color.White, maxLines = 1, softWrap = false)
                    }
                }

                // 4. CARDS LAYER: Liquid Continuous Scroll-Wave Cross-Blooming Pop-Out (up to 2 columns!) OR Always-Shown!
                val latestColumnByIndex by rememberUpdatedState(columnByIndex)
                val stableOpenCluster = remember {
                    { colIdx: Int ->
                        latestColumnByIndex[colIdx]?.let { onOpenSimultaneousCluster(it) }
                        Unit
                    }
                }
                val visibleCardModels = if (proximityPopOutCards) {
                    buildList {
                        poppedBloomEntries.forEach { entry ->
                            val colId = timeColumns.getOrNull(entry.columnIndex)?.columnIndex ?: return@forEach
                            cardModelsByColIdx[colId]?.let { addAll(it) }
                        }
                    }
                } else {
                    cardModels
                }
                val bloomByColumnId = if (proximityPopOutCards) {
                    poppedBloomEntries.mapNotNull { entry ->
                        val colId = timeColumns.getOrNull(entry.columnIndex)?.columnIndex ?: return@mapNotNull null
                        colId to entry
                    }.toMap()
                } else emptyMap()
                HorizontalCardsLayer(
                    cardModels = visibleCardModels,
                    placementsState = cardPlacementsState,
                    cardWidthDp = cardWidthDp,
                    isCompact = isCompactLandscape,
                    proximityPopOutCards = proximityPopOutCards,
                    bloomByColumnId = bloomByColumnId,
                    ballisticAlphaProvider = { ballisticCardAlphaState.value },
                    onNodeClick = onNodeClick,
                    onNodeFocusToggle = onNodeFocusToggle,
                    onOpenClusterByColIndex = stableOpenCluster,
                    onToggleComplete = onToggleComplete
                )
            }
        }

        // Velocity glide preview pill ONLY during extreme ballistic fling (> 2400dp/s)
        val flingPreview by remember(isBallisticFling, proximityPopOutCards, isScrubbingMiniMap, dateAnchors, timeColumns, stage.columnXsPx, today) {
            derivedStateOf {
                if (!isBallisticFling || !proximityPopOutCards || isScrubbingMiniMap) null
                else {
                    val fx = scrollState.value + viewportWidthPx * 0.44f
                    val ts = TimelineNavigationEngine.interpolateTimestampAtPos(fx, dateAnchors, nowMillis)
                    val d = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
                    val dateTxt = TimelineNavigationEngine.formatHeaderDateLabel(d, today)
                    val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(fx, stage.columnXsPx, 180f * densityPx)
                    val title = nearIdx?.let { timeColumns[it].nodes.firstOrNull()?.taskWithDetails?.task?.title }
                    dateTxt to title
                }
            }
        }
        VelocityGlidePreviewPill(
            visible = flingPreview != null,
            dateText = flingPreview?.first.orEmpty(),
            taskTitle = flingPreview?.second,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (focusedTaskId != null) maxOf(topRulerHeightDp + 4.dp, 46.dp) else topRulerHeightDp + 4.dp)
        )

        // Off-screen paired endpoint jump shortcut pill (derivedStateOf -> recomposes ONLY when endpoint flips!)
        val activeTaskId = focusedTaskId ?: activePopColumnIndex?.let { idx ->
            timeColumns.getOrNull(idx)?.let {
                TimelineNavigationEngine.promoteFocusedInColumn(it.nodes, focusedTaskId).firstOrNull()?.taskWithDetails?.task?.id
            }
        }
        val offscreenEndpoint by remember(activeTaskId, viewportWidthPx, layout.spanArcs, zoomScale) {
            derivedStateOf {
                TimelineNavigationEngine.findOffscreenPairedEndpoint(
                    activeTaskId = activeTaskId,
                    spanArcs = layout.spanArcs,
                    nodes = layout.nodes,
                    mapPosPx = ::mapNodeX,
                    viewportStartPx = scrollState.value.toFloat(),
                    viewportEndPx = scrollState.value.toFloat() + viewportWidthPx,
                    zoneId = zoneId
                )
            }
        }
        AnimatedVisibility(
            visible = offscreenEndpoint != null && !isScrubbingMiniMap,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(if (offscreenEndpoint?.direction == OffscreenDirection.BEFORE) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 10.dp)
        ) {
            offscreenEndpoint?.let { ep ->
                OffscreenPairedEndpointPill(
                    endpoint = ep,
                    isVertical = false,
                    onJump = { onJumpToNode(ep.targetXDp, ep.taskId) }
                )
            }
        }

        // Bottom HUD Row: One-hand Steppers + Bottom-Edge Panoramic Mini-Map Scrubber + Zoom Controls
        val miniMapMarkers = remember(timeColumns, stage.columnXsPx, totalWidthPx, focusedTaskId, today) {
            val maxW = totalWidthPx.coerceAtLeast(1f)
            timeColumns.mapIndexed { idx, col ->
                val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
                val task = lead.taskWithDetails.task
                val colorArgb = lead.taskWithDetails.category?.colorHex
                    ?: if (lead.nodeType == TimelineNodeType.START) 0xFF10B981L else 0xFFF43F5EL
                val dt = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId)
                MiniMapMarkerDot(
                    normalizedPos = (stage.columnXsPx[idx] / maxW).coerceIn(0f, 1f),
                    colorArgb = colorArgb,
                    isUrgent = !task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL),
                    isCompleted = task.isCompleted,
                    previewTitle = task.title,
                    previewTime = "${TimelineNavigationEngine.formatHeaderDateLabel(dt.toLocalDate(), today)} ${dt.format(clockFormatter)}"
                )
            }
        }
        val prevIdx by remember(stage.columnXsPx, viewportWidthPx, densityPx) {
            derivedStateOf {
                val fx = scrollState.value.toFloat() + viewportWidthPx * 0.44f
                TimelineNavigationEngine.findPrevColumnIndex(fx, stage.columnXsPx, deadzonePx = 18f * densityPx)
            }
        }
        val nextIdx by remember(stage.columnXsPx, viewportWidthPx, densityPx) {
            derivedStateOf {
                val fx = scrollState.value.toFloat() + viewportWidthPx * 0.44f
                TimelineNavigationEngine.findNextColumnIndex(fx, stage.columnXsPx, deadzonePx = 18f * densityPx)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            TimelineQuickStepperHud(
                canStepPrev = prevIdx != null,
                canStepNext = nextIdx != null,
                onStepPrev = {
                    prevIdx?.let { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val targetPx = (stage.columnXsPx[idx] - viewportWidthPx * 0.44f)
                            .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                            .roundToInt()
                        pinnedPopColumnIndex = idx
                        pinnedPopAnchorScrollPx = targetPx.toFloat()
                        coroutineScope.launch { scrollState.animateScrollTo(targetPx) }
                    }
                },
                onStepNext = {
                    nextIdx?.let { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val targetPx = (stage.columnXsPx[idx] - viewportWidthPx * 0.44f)
                            .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                            .roundToInt()
                        pinnedPopColumnIndex = idx
                        pinnedPopAnchorScrollPx = targetPx.toFloat()
                        coroutineScope.launch { scrollState.animateScrollTo(targetPx) }
                    }
                }
            )

            val maxW = totalWidthPx.coerceAtLeast(1f)
            TimelineMiniMapScrubber(
                isVertical = false,
                markers = miniMapMarkers,
                nowNormalizedPos = (stage.nowXPx / maxW).coerceIn(0f, 1f),
                viewportStartNormProvider = { (scrollState.value / maxW).coerceIn(0f, 1f) },
                viewportEndNormProvider = { ((scrollState.value + viewportWidthPx) / maxW).coerceIn(0f, 1f) },
                onScrubToNormalized = { norm ->
                    val targetPx = (norm * maxW - viewportWidthPx * 0.44f)
                        .coerceIn(0f, (totalWidthPx - viewportWidthPx).coerceAtLeast(0f))
                        .roundToInt()
                    pinnedPopColumnIndex = null
                    coroutineScope.launch { scrollState.scrollTo(targetPx) }
                },
                onScrubStateChanged = { scrubbing ->
                    isScrubbingMiniMap = scrubbing
                    if (!scrubbing) {
                        isBallisticFling = false
                        ballisticTargetAlpha = 1f
                    }
                },
                modifier = Modifier.weight(1f)
            )

            ZoomControlsPill(
                zoomScale = zoomScale,
                minZoom = H_MIN_ZOOM,
                maxZoom = H_MAX_ZOOM,
                onZoomOut = { animateZoomAnchored(zoomScale - 0.22f) },
                onResetZoom = { animateZoomAnchored(1f) },
                onZoomIn = { animateZoomAnchored(zoomScale + 0.22f) }
            )
        }
    }
}

private fun fillMorphedHorizontalPath(
    targetPath: Path,
    curve: DualSampledCurve,
    progress: Float,
    visStartX: Float,
    visEndX: Float
): Boolean {
    val range = curve.visibleIndexRange(visStartX, visEndX)
    if (range.isEmpty()) return false
    targetPath.reset()
    val first = range.first
    val last = range.last
    var prevX = curve.axisCoords[first]
    var prevY = curve.evalCrossAtIndex(first, progress)
    targetPath.moveTo(prevX, prevY)
    for (i in (first + 1)..last) {
        val x = curve.axisCoords[i]
        val y = curve.evalCrossAtIndex(i, progress)
        if (i == first + 1) {
            targetPath.lineTo((prevX + x) * 0.5f, (prevY + y) * 0.5f)
        } else {
            targetPath.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
        }
        prevX = x
        prevY = y
    }
    targetPath.lineTo(prevX, prevY)
    return true
}

@Composable
private fun HorizontalCardsLayer(
    cardModels: List<HorizontalCardModel>,
    placementsState: State<Map<Long, HorizontalCardPlacement>>,
    cardWidthDp: Dp,
    isCompact: Boolean,
    proximityPopOutCards: Boolean,
    bloomByColumnId: Map<Int, ProximityBloomEntry>,
    ballisticAlphaProvider: () -> Float,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onOpenClusterByColIndex: (Int) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    cardModels.forEach { model ->
        key(model.nodeKey) {
            val deckKey = colDeckKey(model.columnIndex, model.isPeak)
            val beakFractionProvider = remember(deckKey, placementsState) {
                { placementsState.value[deckKey]?.beakFractionX ?: 0.5f }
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

            val entry = bloomByColumnId[model.columnIndex]
            val targetBloom = if (proximityPopOutCards) (entry?.bloom ?: 0f) else 1f
            val smoothBloom by animateFloatAsState(
                targetValue = targetBloom.coerceIn(0f, 1f),
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
                label = "h_card_bloom"
            )
            val signedOff = entry?.signedOffset ?: 0f

            SleekWaveNodeCard(
                model = model,
                isCompact = isCompact,
                beakFractionProvider = beakFractionProvider,
                onClick = onClick,
                onLongClick = onLongClick,
                onOpenCluster = onOpenCluster,
                onToggleComplete = onToggle,
                modifier = Modifier
                    .zIndex(if (proximityPopOutCards) (10f + smoothBloom * 10f) else 1f)
                    .offset {
                        val p = placementsState.value[deckKey]
                        if (p != null) IntOffset(p.leftPx, p.topPx) else IntOffset.Zero
                    }
                    .width(cardWidthDp)
                    .height(model.cardHeightDp)
                    .graphicsLayer {
                        if (proximityPopOutCards) {
                            val b = smoothBloom.coerceIn(0f, 1f)
                            val s = 0.84f + 0.16f * b
                            scaleX = s
                            scaleY = s
                            alpha = (b * ballisticAlphaProvider()).coerceIn(0f, 1f)
                            val dirY = if (model.isPeak) 1f else -1f
                            translationY = dirY * (1f - b) * 14f * density
                            translationX = signedOff * (1f - b) * 10f * density
                            transformOrigin = TransformOrigin(0.5f, if (model.isPeak) 1f else 0f)
                        }
                    }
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
                IntOffset((center.x - widthPx * 0.5f).roundToInt(), (center.y - heightPx * 0.5f).roundToInt())
            }
            .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = label, style = textStyle, color = accentColor, maxLines = 1, softWrap = false)
        }
    }
}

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
    val anchorStartY = if (!bridge.isDemotedToTrack) baseStartY * (1f - horizonArchFactor) + bridge.sy * horizonArchFactor else baseStartY
    val anchorEndY = if (!bridge.isDemotedToTrack) baseEndY * (1f - horizonArchFactor) + bridge.ey * horizonArchFactor else baseEndY
    val startDelta = StarBridgeGeometry.evalHorizontalBridgeY(bridge, bridge.sx, horizonArchFactor, laneStepPx, baseWaveY) - anchorStartY
    val endDelta = StarBridgeGeometry.evalHorizontalBridgeY(bridge, bridge.ex, horizonArchFactor, laneStepPx, baseWaveY) - anchorEndY
    return startDelta to endDelta
}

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

private fun DrawScope.drawNowAlignedCometHead(
    center: Offset,
    categoryColor: Color,
    nowBeaconColor: Color,
    pulseProgress: Float
) {
    val haloRadius = (6.5.dp + 3.dp * pulseProgress).toPx()
    drawCircle(categoryColor.copy(alpha = (1f - pulseProgress) * 0.36f), haloRadius, center)
    drawCircle(categoryColor.copy(alpha = 0.44f), 5.2.dp.toPx(), center)
    drawCircle(lerp(categoryColor, nowBeaconColor, 0.35f), 3.5.dp.toPx(), center)
    drawCircle(Color.White, 1.8.dp.toPx(), center)
}

private fun DrawScope.drawSimultaneousTwinCapsuleStatic(
    column: TimeColumnLayout,
    center: Offset,
    twinPoleOffsetPx: Float,
    capsuleHalfWPx: Float,
    capsuleHalfHPx: Float,
    focusedTaskId: Long?,
    isHighlighted: Boolean,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val anyFocused = isHighlighted || (focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId })
    val allDimmed = column.nodes.all { it.isDimmed } || (focusedTaskId != null && !anyFocused)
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
        style = Stroke((if (anyFocused) 1.5.dp else 1.1.dp).toPx())
    )
    if (column.nodes.size >= 3 && countLayout != null) {
        drawText(countLayout, topLeft = Offset(center.x - countLayout.size.width * 0.5f, center.y - countLayout.size.height * 0.5f), alpha = alpha)
    } else {
        drawLine(waveColors.subtleGuideLine.copy(alpha = 0.55f * alpha), Offset(center.x, center.y - twinPoleOffsetPx), Offset(center.x, center.y + twinPoleOffsetPx), strokeWidth = 1.1.dp.toPx())
    }
    val upperNode = column.nodes.firstOrNull { it.wavePosition == WavePosition.PEAK } ?: column.nodes.first()
    val lowerNode = column.nodes.firstOrNull { it.wavePosition == WavePosition.TROUGH } ?: column.nodes.last()
    drawMiniNodeJewelStatic(upperNode, Offset(center.x, center.y - twinPoleOffsetPx), focusedTaskId == upperNode.taskWithDetails.task.id, alpha, waveColors, scratchPath)
    drawMiniNodeJewelStatic(lowerNode, Offset(center.x, center.y + twinPoleOffsetPx), focusedTaskId == lowerNode.taskWithDetails.task.id, alpha, waveColors, scratchPath)
}

private fun DrawScope.drawMiniNodeJewelStatic(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    parentAlpha: Float,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isCompleted = node.taskWithDetails.task.isCompleted
    val alpha = parentAlpha * if (isCompleted) 0.58f else 1f
    when (node.nodeType) {
        TimelineNodeType.START -> {
            val coreColor = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            val r = if (isFocused) 6.2.dp.toPx() else 5.2.dp.toPx()
            drawCircle(coreColor.copy(alpha = alpha), r, center)
            drawCircle(categoryColor.copy(alpha = 0.85f * alpha), r + 1.dp.toPx(), center, style = Stroke(1.2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = alpha), 1.7.dp.toPx(), center)
        }
        TimelineNodeType.DEADLINE -> {
            val coreColor = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            val half = if (isFocused) 6.6.dp.toPx() else 5.6.dp.toPx()
            drawPath(fillDiamondPath(scratchPath, center, half), coreColor.copy(alpha = alpha))
            drawPath(fillDiamondPath(scratchPath, center, half + 1.dp.toPx()), categoryColor.copy(alpha = 0.85f * alpha), style = Stroke(1.2.dp.toPx(), join = StrokeJoin.Round))
            drawPath(fillDiamondPath(scratchPath, center, 1.8.dp.toPx()), Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawSculptedNodeStatic(
    node: WaveNodeLayout,
    center: Offset,
    isFocused: Boolean,
    isDimmedByFocus: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isCompleted = node.taskWithDetails.task.isCompleted
    val alpha = when {
        isFocused -> 1f
        isDimmedByFocus || node.isDimmed -> 0.18f
        isCompleted -> 0.54f
        else -> 1f
    }

    when (node.nodeType) {
        TimelineNodeType.START -> {
            val coreColor = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            drawCircle(Brush.radialGradient(listOf(coreColor.copy(alpha = 0.26f * alpha), Color.Transparent), center = center, radius = 16.dp.toPx()), 16.dp.toPx(), center)
            val outerR = if (isFocused) 11.dp.toPx() else 8.8.dp.toPx()
            val innerR = if (isFocused) 8.dp.toPx() else 6.4.dp.toPx()
            drawCircle(waveColors.cardSurface.copy(alpha = alpha), outerR, center)
            drawCircle(categoryColor.copy(alpha = 0.90f * alpha), outerR, center, style = Stroke(1.8.dp.toPx()))
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.40f * alpha), coreColor.copy(alpha = alpha)), center = Offset(center.x - innerR * 0.28f, center.y - innerR * 0.28f), radius = innerR * 1.35f),
                innerR,
                center
            )
            val tri = 2.6.dp.toPx()
            scratchPath.reset()
            scratchPath.moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
            scratchPath.lineTo(center.x + tri * 1.02f, center.y)
            scratchPath.lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
            scratchPath.close()
            drawPath(scratchPath, Color.White.copy(alpha = alpha))
        }
        TimelineNodeType.DEADLINE -> {
            val coreColor = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            drawCircle(Brush.radialGradient(listOf(coreColor.copy(alpha = 0.28f * alpha), Color.Transparent), center = center, radius = 18.dp.toPx()), 18.dp.toPx(), center)
            val outerHalf = if (isFocused) 12.dp.toPx() else 10.dp.toPx()
            val innerHalf = if (isFocused) 8.6.dp.toPx() else 7.2.dp.toPx()
            drawPath(fillDiamondPath(scratchPath, center, outerHalf), waveColors.cardSurface.copy(alpha = alpha))
            drawPath(fillDiamondPath(scratchPath, center, outerHalf), categoryColor.copy(alpha = 0.90f * alpha), style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(
                fillDiamondPath(scratchPath, center, innerHalf),
                Brush.linearGradient(listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)), start = Offset(center.x, center.y - innerHalf), end = Offset(center.x, center.y + innerHalf))
            )
            drawPath(fillDiamondPath(scratchPath, center, 2.2.dp.toPx()), Color.White.copy(alpha = alpha))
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
    ).copy(alpha = 0.96f)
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
                val innerSheenBrush = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.45f)
                val peekShift = (if (isPeak) -4.dp else 4.dp).toPx()
                val peekInset = 12.dp.toPx()
                val peekStroke = Stroke(width = 0.8.dp.toPx())
                val dockY = if (isPeak) size.height else 0f
                val anchorDotR = 2.dp.toPx()
                onDrawBehind {
                    if (model.extraStackedCount > 0) {
                        drawRoundRect(waveColors.cardSurface.copy(alpha = 0.70f), Offset(peekInset, peekShift), Size(size.width - peekInset * 2f, size.height), corner)
                        drawRoundRect(borderColor.copy(alpha = 0.40f), Offset(peekInset, peekShift), Size(size.width - peekInset * 2f, size.height), corner, style = peekStroke)
                    }
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(innerSheenBrush, Offset(innerInset, innerInset), Size(size.width - innerInset * 2f, size.height - innerInset * 2f), innerCorner)
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    val dockX = size.width * beakFractionProvider().coerceIn(0.18f, 0.82f)
                    drawCircle(typeAccent.copy(alpha = 0.85f), anchorDotR, Offset(dockX, dockY))
                }
            }
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick, onLongClick = onLongClick)
            .padding(start = if (isCompact) 10.dp else 11.dp, end = if (isCompact) 7.dp else 8.dp, top = if (isCompact || isCompactTier) 5.dp else 6.5.dp, bottom = if (isCompact || isCompactTier) 5.dp else 6.5.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Canvas(modifier = Modifier.size(5.dp)) {
                        if (model.isStart) drawCircle(color = typeAccent)
                        else drawPath(path = diamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(model.timeClockOnly, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontSize = if (isCompact || isCompactTier) 10.sp else 11.sp, lineHeight = 12.sp, letterSpacing = (-0.3).sp), fontWeight = FontWeight.SemiBold, color = typeAccent, maxLines = 1, softWrap = false)
                    Text(if (model.isStart) "始" else "止", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp), color = typeAccent.copy(alpha = 0.72f), fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                    if (model.isPaired && model.extraStackedCount == 0) {
                        Icon(Icons.Rounded.Link, contentDescription = "起止相连", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(9.5.dp))
                    }
                    if (model.extraStackedCount > 0) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)).clickable(onClick = onOpenCluster).padding(horizontal = 4.5.dp, vertical = 1.dp)
                        ) {
                            Text("+${model.extraStackedCount}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                        }
                    }
                }
                Text(model.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = if (isCompact || isCompactTier) 11.5.sp else 12.5.sp, lineHeight = 15.sp), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (model.isCompleted) TextDecoration.LineThrough else TextDecoration.None)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(model.countdownText, style = MaterialTheme.typography.labelSmall.copy(fontSize = if (isCompact || isCompactTier) 8.5.sp else 9.sp, lineHeight = 11.sp), fontWeight = if (model.urgency == TaskUrgency.OVERDUE || model.urgency == TaskUrgency.CRITICAL) FontWeight.SemiBold else FontWeight.Normal, color = urgencyColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (model.categoryName != null) {
                        Box(modifier = Modifier.size(3.5.dp).clip(CircleShape).background(categoryColor.copy(alpha = 0.78f)))
                        Text(model.categoryName, style = MaterialTheme.typography.labelSmall.copy(fontSize = if (isCompact || isCompactTier) 8.5.sp else 9.sp, lineHeight = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f), maxLines = 1, softWrap = false)
                    }
                }
            }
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
        modifier = Modifier.size(sizeDp).clip(CircleShape).background(fillColor).clickable(onClick = onClick)
    ) {
        if (isCompleted) {
            Icon(Icons.Rounded.Check, contentDescription = "已完成", tint = Color.White, modifier = Modifier.size(sizeDp * 0.54f))
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 1.6.dp.toPx()
                val inset = strokeW * 0.5f + 0.5.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                if (hasSubtasks) {
                    drawArc(categoryColor.copy(alpha = 0.22f), 0f, 360f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                    if (progress > 0f) {
                        drawArc(categoryColor.copy(alpha = 0.90f), -90f, 360f * progress, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                } else {
                    drawArc(categoryColor.copy(alpha = 0.48f), 0f, 360f, false, topLeft, arcSize, style = Stroke(1.3.dp.toPx()))
                    drawCircle(typeAccent.copy(alpha = 0.52f), 2.4.dp.toPx(), center)
                }
            }
            if (hasSubtasks) {
                Text("$completedSubtasks/$totalSubtasks", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 7.5.sp, lineHeight = 8.sp, letterSpacing = (-0.4).sp), fontWeight = FontWeight.Bold, color = categoryColor, maxLines = 1, softWrap = false)
            }
        }
    }
}
