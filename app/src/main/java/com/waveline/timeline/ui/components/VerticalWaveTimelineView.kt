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
import androidx.compose.ui.draw.alpha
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
import com.waveline.timeline.domain.layout.HorizontalFilamentObstacle
import com.waveline.timeline.domain.layout.NodeObstacle
import com.waveline.timeline.domain.layout.OffscreenDirection
import com.waveline.timeline.domain.layout.ProximityBloomEntry
import com.waveline.timeline.domain.layout.ResolvedVerticalBridge
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.StyleMorphPair
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
import com.waveline.timeline.domain.layout.VerticalFlowResolution
import com.waveline.timeline.domain.layout.VerticalZoomAnchor
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.layout.ZoomAdaptiveSpanState
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineJumpRequest
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val V_MIN_ZOOM = 0.32f
private const val V_MAX_ZOOM = 2.50f
private const val V_BRIDGE_TRANSITION_NS = 220_000_000L
private const val V_POP_OUTER_RADIUS_DP = 128f
private const val V_POP_INNER_PLATEAU_DP = 24f

private class VerticalZoomAnchorHolder {
    var pendingAnchor: VerticalZoomAnchor? = null
    var pendingViewportY: Float = 0f
}

private class VerticalAdaptiveSpanStateHolder {
    var states: Map<Long, ZoomAdaptiveSpanState> = emptyMap()
}

private data class VerticalBridgeAnimEntry(
    val arc: WaveSpanArcLayout,
    var startLift: Float,
    var targetLift: Float,
    var startNanos: Long,
    var currentLift: Float,
    var lastArchWidthPx: Float,
    var lastIsDemoted: Boolean
)

private class VerticalBridgeTransitionTracker {
    var initialized: Boolean = false
    val entries = LinkedHashMap<Long, VerticalBridgeAnimEntry>()

    fun syncActive(activeBridges: List<DualSampledVerticalBridge>, nowNanos: Long): Boolean {
        val activeMap = HashMap<Long, DualSampledVerticalBridge>(activeBridges.size)
        for (bd in activeBridges) activeMap[bd.bridge.arc.taskId] = bd

        if (!initialized) {
            initialized = true
            entries.clear()
            for (bd in activeBridges) {
                val b = bd.bridge
                entries[b.arc.taskId] = VerticalBridgeAnimEntry(
                    arc = b.arc,
                    startLift = 1f,
                    targetLift = 1f,
                    startNanos = nowNanos,
                    currentLift = 1f,
                    lastArchWidthPx = b.archWidthPx,
                    lastIsDemoted = b.isDemotedToTrack
                )
            }
            return false
        }

        // Entering or persisting active bridges -> smoothly lift to 1f
        for (bd in activeBridges) {
            val b = bd.bridge
            val id = b.arc.taskId
            val existing = entries[id]
            if (existing == null) {
                entries[id] = VerticalBridgeAnimEntry(
                    arc = b.arc,
                    startLift = 0f,
                    targetLift = 1f,
                    startNanos = nowNanos,
                    currentLift = 0f,
                    lastArchWidthPx = b.archWidthPx,
                    lastIsDemoted = b.isDemotedToTrack
                )
            } else {
                existing.lastArchWidthPx = b.archWidthPx
                existing.lastIsDemoted = b.isDemotedToTrack
                if (existing.targetLift < 0.99f) {
                    existing.startLift = existing.currentLift
                    existing.targetLift = 1f
                    existing.startNanos = nowNanos
                }
            }
        }

        // Exiting bridges -> smoothly dissolve to 0f
        for ((id, entry) in entries) {
            if (id !in activeMap && entry.targetLift > 0.01f) {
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
                if (e.targetLift <= 0.001f) {
                    iter.remove()
                }
                continue
            }
            val rawT = ((nowNanos - e.startNanos).coerceAtLeast(0L).toFloat() / V_BRIDGE_TRANSITION_NS).coerceIn(0f, 1f)
            // Smooth cubic ease-out
            val inv = 1f - rawT
            val eased = 1f - inv * inv * inv
            e.currentLift = e.startLift + (e.targetLift - e.startLift) * eased
            if (rawT >= 1f) {
                e.currentLift = e.targetLift
                if (e.targetLift <= 0.001f) {
                    iter.remove()
                }
            } else {
                anyRunning = true
            }
        }
        return anyRunning
    }

    fun hasActiveTransitions(): Boolean = entries.values.any { abs(it.currentLift - it.targetLift) > 0.001f }

    fun liftFor(taskId: Long): Float = entries[taskId]?.currentLift ?: 1f
}

private data class VMeasuredLabel(
    val text: String,
    val widthPx: Float,
    val heightPx: Float
)

private data class PremeasuredVerticalTexts(
    val regularDurations: Map<Long, VMeasuredLabel>,
    val dayWidthsPx: Map<Int, Float>,
    val nowFull: VMeasuredLabel,
    val nowCompact: VMeasuredLabel,
    val clusterCountLayouts: Map<Int, TextLayoutResult>,
    val microClockLayouts: Map<Int, TextLayoutResult>,
    val microTitleLayouts: Map<Int, TextLayoutResult>
)

private enum class VerticalCardTier {
    COMPACT,
    STANDARD,
    HERO
}

@Immutable
private data class VerticalSingleCardModel(
    val key: String,
    val columnIndex: Int,
    val taskId: Long,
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
    val isFocused: Boolean,
    val tier: VerticalCardTier,
    val heightDp: Dp
)

@Immutable
private data class VerticalGroupRowModel(
    val taskId: Long,
    val title: String,
    val shortTypeLabel: String,
    val countdownText: String,
    val categoryName: String?,
    val categoryColorArgb: Long,
    val isStart: Boolean,
    val isCompleted: Boolean,
    val isDimmed: Boolean
)

@Immutable
private data class VerticalGroupCardModel(
    val key: String,
    val columnIndex: Int,
    val clockOnly: String,
    val totalNodeCount: Int,
    val allDimmed: Boolean,
    val anyFocused: Boolean,
    val rows: List<VerticalGroupRowModel>,
    val heightDp: Dp
)

@Immutable
private sealed interface VerticalColumnCardModel {
    val key: String
    val columnIndex: Int
    val heightDp: Dp

    @Immutable
    data class Single(val data: VerticalSingleCardModel) : VerticalColumnCardModel {
        override val key: String get() = data.key
        override val columnIndex: Int get() = data.columnIndex
        override val heightDp: Dp get() = data.heightDp
    }

    @Immutable
    data class Group(val data: VerticalGroupCardModel) : VerticalColumnCardModel {
        override val key: String get() = data.key
        override val columnIndex: Int get() = data.columnIndex
        override val heightDp: Dp get() = data.heightDp
    }
}

private data class DualSampledVerticalBridge(
    val bridge: ResolvedVerticalBridge,
    val sampledCurve: DualSampledCurve,
    val isNowAlignedActive: Boolean,
    val progressEndY: Float,
    val coreBrush: Brush,
    val glowBrush: Brush
)

private data class FoldedShortVerticalSpan(
    val arc: WaveSpanArcLayout,
    val startPt: GeoPoint,
    val endPt: GeoPoint,
    val sy: Float,
    val ey: Float
)

private data class HiddenWideVerticalSpan(
    val arc: WaveSpanArcLayout,
    val startPt: GeoPoint,
    val endPt: GeoPoint,
    val sy: Float,
    val ey: Float
)

@Immutable
private data class PlacedVerticalNowBadge(
    val center: GeoPoint,
    val label: String,
    val w: Float,
    val h: Float
)

@Immutable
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
    val fromColumnXsPx: FloatArray,
    val toColumnXsPx: FloatArray,
    val cardTopsPx: IntArray,
    val nowYPx: Float,
    val totalHeightPx: Float,
    val sampledBaseWave: DualSampledCurve,
    val resolvedBridges: List<ResolvedVerticalBridge>,
    val dualBridgeDraws: List<DualSampledVerticalBridge>,
    val foldedShortSpans: List<FoldedShortVerticalSpan>,
    val hiddenWideSpans: List<HiddenWideVerticalSpan>,
    val allSpanEndpoints: Map<Long, Pair<GeoPoint, GeoPoint>>,
    val focusHeroLaneX: Float,
    val placedNowBadge: PlacedVerticalNowBadge?,
    val placedPills: List<PlacedVerticalMicroPill>,
    val toIsHorizonArc: Boolean,
    val fromIsHorizonArc: Boolean
)

/**
 * WaveLine v8.0.0 120fps Portrait Vertical Curve Timeline:
 * - Zero-recomposition dual-endpoint DrawScope morphing across all 5 curve styles (0 frame-0 flash, 0 sky-bridge work on non-star-bridge modes!)
 * - Static / Dynamic dual-layer Canvas split (0 idle static redraws!)
 * - True wide `0.32x ~ 2.50x` zoom + zoom-adaptive Star Bridges with ±10% hysteresis, automatic uncrossing & strict `<= 2` inner-layers invariant!
 * - Centered `~42%` wave with spacious left sky for Star Bridges + right frameless micro-labels + velocity-gated Proximity Pop-Out pebble cards (plus Always-Shown toggle!)
 * - Right-edge panoramic Mini-Map Scrubber + one-hand steppers + off-screen paired-endpoint jump pills + scroll-synced top-left date!
 */
@Composable
fun VerticalWaveTimelineView(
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
    val zoomAnchorHolder = remember { VerticalZoomAnchorHolder() }
    val adaptiveSpanStatesHolder = remember { VerticalAdaptiveSpanStateHolder() }
    val bridgeTransitionTracker = remember { VerticalBridgeTransitionTracker() }
    val bridgeAnimTick = remember { mutableLongStateOf(0L) }
    val focusHeroLift = remember { Animatable(0f) }

    // Continuous scroll-wave pop-out state: NEVER vanishes on normal scroll; ONLY dims gently > 2400dp/s!
    var isBallisticFling by remember { mutableStateOf(false) }
    var ballisticTargetAlpha by remember { mutableFloatStateOf(1f) }
    val ballisticCardAlphaState = animateFloatAsState(
        targetValue = ballisticTargetAlpha,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f),
        label = "v_ballistic_card_alpha"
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

    // Atomic MorphPair state machine: ZERO frame-0 flash, ZERO recompositions during 420ms morph, ZERO tail rebuild!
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
    val infiniteTransition = rememberInfiniteTransition(label = "vertical_waveline_v8_kinetic")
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
    val bouncePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "v_now_bounce"
    )

    val microPillTextStyle = remember {
        TextStyle(
            fontSize = 8.5.sp,
            lineHeight = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.1).sp
        )
    }
    val nowMonoStyle = remember { microPillTextStyle.copy(fontFamily = FontFamily.Monospace) }
    val vClusterCountStyle = remember(waveColors.waveBaseStart) {
        microPillTextStyle.copy(
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            color = waveColors.waveBaseStart
        )
    }
    val microLabelClockStyle = remember(MaterialTheme.colorScheme.onSurfaceVariant) {
        TextStyle(
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color.Unspecified
        )
    }
    val microLabelTitleStyle = remember(MaterialTheme.colorScheme.onSurface) {
        TextStyle(
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.Unspecified
        )
    }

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
            // Two-finger anchored vertical pinch-to-zoom (`0.32x ~ 2.50x`) on Initial pass
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var isPinching = false
                    var anchor: VerticalZoomAnchor? = null
                    try {
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val focalY = if (centroid != Offset.Unspecified) centroid.y else size.height * 0.5f
                                val zoomChange = event.calculateZoom()
                                if (!isPinching) {
                                    isPinching = true
                                    isZoomInteracting = true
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
        val viewportWidthDp = maxWidth
        val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val densityPx = density.density
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

        val timeColumns = remember(layout.timeColumns, layout.nodes) {
            if (layout.timeColumns.isNotEmpty()) layout.timeColumns
            else layout.nodes.groupBy { it.columnIndex }.toSortedMap().values.mapIndexed { idx, group ->
                TimeColumnLayout(idx, group.first().timestampMillis, group.first().xDp, group)
            }
        }
        val nodesByTaskAndType = remember(layout.nodes) {
            layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        }

        // Fixed card heights (STRICTLY independent of focusedTaskId -> ZERO layout jump on focus!)
        val fontScaleFactor = density.fontScale.coerceIn(1f, 1.28f)
        val heroCardHeightDp = (74f * fontScaleFactor).dp
        val standardCardHeightDp = (68f * fontScaleFactor).dp
        val compactCardHeightDp = (60f * fontScaleFactor).dp
        val microRowHeightDp = (32f * fontScaleFactor).dp
        val groupHeaderHeightDp = (26f * fontScaleFactor).dp
        val groupRowHeightDp = (40f * fontScaleFactor).dp
        val groupFooterHeightDp = (22f * fontScaleFactor).dp

        fun verticalCardTierFor(node: WaveNodeLayout): VerticalCardTier {
            val t = node.taskWithDetails.task
            return when {
                t.isCompleted -> VerticalCardTier.COMPACT
                node.urgency == TaskUrgency.OVERDUE ||
                    node.urgency == TaskUrgency.CRITICAL ||
                    node.urgency == TaskUrgency.IN_PROGRESS ||
                    node.taskWithDetails.totalSubtaskCount > 0 -> VerticalCardTier.HERO
                else -> VerticalCardTier.STANDARD
            }
        }

        fun fullCardHeightDp(col: TimeColumnLayout, maxRows: Int = 3): Dp = if (col.nodes.size <= 1) {
            val node = col.nodes.firstOrNull()
            when (if (node != null) verticalCardTierFor(node) else VerticalCardTier.STANDARD) {
                VerticalCardTier.HERO -> heroCardHeightDp
                VerticalCardTier.STANDARD -> standardCardHeightDp
                VerticalCardTier.COMPACT -> compactCardHeightDp
            }
        } else {
            val visibleRows = min(col.nodes.size, maxRows)
            val extraFooter = if (col.nodes.size > maxRows) groupFooterHeightDp else 0.dp
            groupHeaderHeightDp + groupRowHeightDp * visibleRows + extraFooter + 12.dp
        }

        // In Proximity Pop-Out mode, compact rows scale gently down at macro zoom (< 0.72x) -> guarantees 0.32x Star Bridge folding even at large fontScale!
        val effectiveMicroRowDp = if (zoomScale < 0.72f) {
            (25f + (zoomScale / 0.72f) * 6f).dp
        } else {
            microRowHeightDp
        }
        val columnHeightsPx = remember(timeColumns, fontScaleFactor, density, proximityPopOutCards, effectiveMicroRowDp) {
            timeColumns.map { col ->
                val hDp = if (proximityPopOutCards) {
                    if (col.nodes.size >= 2) effectiveMicroRowDp + 4.dp else effectiveMicroRowDp
                } else {
                    fullCardHeightDp(col)
                }
                with(density) { hDp.toPx() }
            }
        }

        val zoneId = remember { ZoneId.systemDefault() }
        val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
        val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
        val today = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
        }
        val nowTimeText = remember(nowMinuteBucket, zoneId) {
            Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFormatter)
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

        // =========================================================================================
        // TIER 1: PRE-MEASURED TEXT CACHE (NO zoomScale / morph / scroll keys -> 0 TextMeasurer on zoom!)
        // =========================================================================================
        val premeasured = remember(
            layout, nowTimeText, dayLabelsByColIdx, density, textMeasurer,
            vClusterCountStyle, onSurfaceColor, onSurfaceVariantColor
        ) {
            val pillPadHPx = 5.5f * densityPx
            val pillPadVPx = 2f * densityPx
            val pillBorderExtraPx = 2f * densityPx
            val cache = HashMap<String, VMeasuredLabel>()
            fun mPill(text: String): VMeasuredLabel = cache.getOrPut(text) {
                val m = textMeasurer.measure(text, microPillTextStyle)
                VMeasuredLabel(text, m.size.width + pillPadHPx * 2f + pillBorderExtraPx, m.size.height + pillPadVPx * 2f + pillBorderExtraPx)
            }
            val regDurs = HashMap<Long, VMeasuredLabel>(layout.spanArcs.size)
            layout.spanArcs.forEach { arc ->
                val s = arc.taskWithDetails.task.startTimeMillis ?: return@forEach
                val e = arc.taskWithDetails.task.deadlineMillis ?: return@forEach
                regDurs[arc.taskId] = mPill(UrgencyCalculator.formatSpanDuration(s, e))
            }
            val dayWs = HashMap<Int, Float>(dayLabelsByColIdx.size)
            dayLabelsByColIdx.forEach { (colIdx, pair) ->
                dayWs[colIdx] = textMeasurer.measure(pair.first, microPillTextStyle).size.width + 20f * densityPx
            }
            val nowFullLabel = "此刻 $nowTimeText"
            val fm = textMeasurer.measure(nowFullLabel, nowMonoStyle)
            val cm = textMeasurer.measure(nowTimeText, nowMonoStyle)
            val clusterLayouts = HashMap<Int, TextLayoutResult>()
            val microClocks = HashMap<Int, TextLayoutResult>(timeColumns.size)
            val microTitles = HashMap<Int, TextLayoutResult>(timeColumns.size)
            timeColumns.forEachIndexed { idx, col ->
                if (col.nodes.size >= 3 && !clusterLayouts.containsKey(col.nodes.size)) {
                    clusterLayouts[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", vClusterCountStyle)
                }
                val lead = col.nodes.first()
                val clk = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter)
                val accent = if (lead.nodeType == TimelineNodeType.START) waveColors.startNodeColor else waveColors.deadlineNodeColor
                microClocks[idx] = textMeasurer.measure(
                    clk,
                    microLabelClockStyle.copy(color = if (lead.taskWithDetails.task.isCompleted) waveColors.completedMutedColor else accent)
                )
                val titleStr = if (col.nodes.size >= 2) {
                    "${lead.taskWithDetails.task.title.take(8)} 等${col.nodes.size}项"
                } else {
                    lead.taskWithDetails.task.title.take(11)
                }
                microTitles[idx] = textMeasurer.measure(
                    titleStr,
                    microLabelTitleStyle.copy(color = if (lead.taskWithDetails.task.isCompleted) onSurfaceVariantColor else onSurfaceColor)
                )
            }
            PremeasuredVerticalTexts(
                regularDurations = regDurs,
                dayWidthsPx = dayWs,
                nowFull = VMeasuredLabel(nowFullLabel, fm.size.width + 18f * densityPx, fm.size.height + 6f * densityPx),
                nowCompact = VMeasuredLabel(nowTimeText, cm.size.width + 18f * densityPx, cm.size.height + 6f * densityPx),
                clusterCountLayouts = clusterLayouts,
                microClockLayouts = microClocks,
                microTitleLayouts = microTitles
            )
        }

        // =========================================================================================
        // TIER 2: @Immutable CARD MODELS (with view-layer simultaneous-cluster focus promotion!)
        // =========================================================================================
        val cardModels = remember(timeColumns, nowMinuteBucket, focusedTaskId, fontScaleFactor, proximityPopOutCards) {
            val maxGroupRows = if (proximityPopOutCards) 2 else 3
            timeColumns.mapIndexed { idx, col ->
                val orderedNodes = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
                val hDp = fullCardHeightDp(col, maxRows = maxGroupRows)
                if (orderedNodes.size == 1) {
                    val node = orderedNodes.first()
                    val task = node.taskWithDetails.task
                    val cat = node.taskWithDetails.category
                    val tier = verticalCardTierFor(node)
                    val isDim = node.isDimmed || (focusedTaskId != null && focusedTaskId != task.id)
                    VerticalColumnCardModel.Single(
                        VerticalSingleCardModel(
                            key = node.nodeKey,
                            columnIndex = idx,
                            taskId = task.id,
                            title = task.title,
                            timeClockOnly = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).format(clockFormatter),
                            shortTypeLabel = node.nodeType.shortLabel,
                            countdownText = UrgencyCalculator.formatCountdown(node.timestampMillis, nowMillis, node.nodeType, task.isCompleted),
                            categoryName = cat?.name,
                            categoryColorArgb = cat?.colorHex ?: 0xFF38BDF8L,
                            isStart = node.nodeType == TimelineNodeType.START,
                            isPaired = node.isPaired,
                            isCompleted = task.isCompleted,
                            isDimmed = isDim,
                            urgency = node.urgency,
                            completedSubtasks = node.taskWithDetails.completedSubtaskCount,
                            totalSubtasks = node.taskWithDetails.totalSubtaskCount,
                            isFocused = focusedTaskId == task.id,
                            tier = tier,
                            heightDp = hDp
                        )
                    )
                } else {
                    val anyFocused = focusedTaskId != null && orderedNodes.any { it.taskWithDetails.task.id == focusedTaskId }
                    VerticalColumnCardModel.Group(
                        VerticalGroupCardModel(
                            key = "vgrp_${col.columnIndex}_${col.timestampMillis}",
                            columnIndex = idx,
                            clockOnly = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter),
                            totalNodeCount = orderedNodes.size,
                            allDimmed = orderedNodes.all { it.isDimmed } || (focusedTaskId != null && !anyFocused),
                            anyFocused = anyFocused,
                            rows = orderedNodes.take(maxGroupRows).map { node ->
                                val t = node.taskWithDetails.task
                                val c = node.taskWithDetails.category
                                VerticalGroupRowModel(
                                    taskId = t.id,
                                    title = t.title,
                                    shortTypeLabel = node.nodeType.shortLabel,
                                    countdownText = UrgencyCalculator.formatCountdown(node.timestampMillis, nowMillis, node.nodeType, t.isCompleted),
                                    categoryName = c?.name,
                                    categoryColorArgb = c?.colorHex ?: 0xFF38BDF8L,
                                    isStart = node.nodeType == TimelineNodeType.START,
                                    isCompleted = t.isCompleted,
                                    isDimmed = node.isDimmed || (focusedTaskId != null && focusedTaskId != t.id)
                                )
                            },
                            heightDp = hDp
                        )
                    )
                }
            }
        }

        // Approved v8.0 2D Vertical Layout: ~42% centered wave in Proximity Pop-Out mode for lush left sky!
        val verticalScaleRatio = (if (proximityPopOutCards) 0.72f else 0.74f) * zoomScale
        val topFloorPx = 22f * densityPx
        val dayHeaderBandPx = (26f * fontScaleFactor) * densityPx
        val minCardGapPx = if (proximityPopOutCards) {
            (6f * zoomScale.coerceIn(0.42f, 1f)) * densityPx
        } else {
            10f * densityPx
        }
        val bottomPaddingPx = 112f * densityPx
        val startOffsetPx = topFloorPx + dayHeaderBandPx + 36f * densityPx
        val halfWavePx = (layout.halfWaveLengthDp * verticalScaleRatio * densityPx).coerceAtLeast(24f * densityPx)

        val spineCenterXPx = if (proximityPopOutCards) {
            (viewportWidthPx * 0.42f).coerceIn(136f * densityPx, 206f * densityPx)
        } else {
            (viewportWidthPx * 0.32f).coerceIn(106f * densityPx, 146f * densityPx)
        }
        val waveAmplitudeXPx = (spineCenterXPx * (if (proximityPopOutCards) 0.17f else 0.20f))
            .coerceIn(11f * densityPx, 22f * densityPx)
        val miniMapReservePx = 30f * densityPx
        val cardLeftEdgePx = spineCenterXPx + waveAmplitudeXPx + (if (proximityPopOutCards) 16f else 18f) * densityPx
        val cardRightMarginPx = miniMapReservePx + 6f * densityPx
        val cardTotalWidthDp = with(density) {
            (viewportWidthPx - cardLeftEdgePx - cardRightMarginPx).coerceAtLeast(156.dp.toPx()).toDp()
        }
        val regularVLaneStepPx = 7.4f * densityPx

        // Coarse viewport bucket (~35% screen height) so Viewport-Enclosure Wall Rule dynamically
        // hides screen-wall wide bridges & liberates crossing/middle bridges without per-pixel stage rebuilds!
        val visWallBucket by remember(viewportHeightPx) {
            derivedStateOf {
                val step = (viewportHeightPx * 0.35f).coerceAtLeast(120f)
                (scrollState.value / step).toInt()
            }
        }

        // =========================================================================================
        // TIER 3: 120FPS DUAL-ENDPOINT STAGE GEOMETRY CACHE
        // - NO morphProgress key -> 0 recompositions during 420ms curve-style morph!
        // - NO focusedTaskId key -> 0 recomputations when tapping focus!
        // - Skips sky-bridge solver completely when neither style is HORIZON_ARC!
        // - Subdivided v8.1.0 Zoom-Adaptive Star Bridges: dynamic golden window + viewport-enclosure wall
        //   + contextual lonely protection + automatic uncrossing + strict <= 2 inner layers!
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

            fun rawMapY(xDp: Float): Float =
                startOffsetPx + (xDp - layout.startOffsetDp) * verticalScaleRatio * densityPx

            val flowResolution = StarBridgeGeometry.resolveVerticalColumnYs(
                rawColumnYs = timeColumns.map { rawMapY(it.xDp) },
                columnHeightsPx = columnHeightsPx,
                isNewDayFlags = isNewDayFlags,
                dayHeaderBandPx = dayHeaderBandPx,
                minCardGapPx = minCardGapPx,
                topFloorPx = topFloorPx
            )
            val columnYsPx = flowResolution.columnYs
            val cardTopsPx = IntArray(timeColumns.size) { idx ->
                val fullH = with(density) { fullCardHeightDp(timeColumns[idx], if (proximityPopOutCards) 2 else 3).toPx() }
                (columnYsPx[idx] - fullH * 0.5f).coerceAtLeast(4f).roundToInt()
            }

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

            val fromColXs = FloatArray(timeColumns.size) { i ->
                spineCenterXPx + waveAmplitudeXPx * WaveLayoutEngine.normalizedWaveFactor(i.toDouble(), effectiveFromStyle)
            }
            val toColXs = if (effectiveFromStyle == effectiveToStyle) {
                fromColXs
            } else {
                FloatArray(timeColumns.size) { i ->
                    spineCenterXPx + waveAmplitudeXPx * WaveLayoutEngine.normalizedWaveFactor(i.toDouble(), effectiveToStyle)
                }
            }

            fun evalStyleWaveX(y: Float, style: WaveCurveStyle): Float {
                val u = WaveLayoutEngine.wavePhaseU(y, columnYsPx, startOffsetPx, halfWavePx)
                return spineCenterXPx + waveAmplitudeXPx * WaveLayoutEngine.normalizedWaveFactor(u, style)
            }

            val nowYPx = mapResolvedY(layout.nowXDp)
            val totalHeightPx = maxOf(
                viewportHeightPx + 40f * densityPx,
                max(flowResolution.contentBottomY, nowYPx) + bottomPaddingPx
            )

            // Pre-sample base wave ONCE for BOTH endpoints!
            val sampledBaseWave = CurveMorphSampler.sampleBaseWave(
                totalAxisPx = totalHeightPx,
                columnAxisPx = columnYsPx,
                startOffsetPx = startOffsetPx,
                halfWavePx = halfWavePx,
                centerCrossPx = spineCenterXPx,
                amplitudePx = waveAmplitudeXPx,
                fromStyle = effectiveFromStyle,
                toStyle = effectiveToStyle
            )

            val colYByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to columnYsPx[idx] }
            val colToXByIndex = timeColumns.indices.associate { idx -> timeColumns[idx].columnIndex to toColXs[idx] }
            val allStartPts = HashMap<Long, GeoPoint>(layout.spanArcs.size)
            val allEndPts = HashMap<Long, GeoPoint>(layout.spanArcs.size)
            val spanPixelBounds = HashMap<Long, Pair<Float, Float>>(layout.spanArcs.size)

            for (arc in layout.spanArcs) {
                val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
                val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
                val sy = sn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.startXDp)
                val ey = dn?.let { colYByIndex[it.columnIndex] } ?: mapResolvedY(arc.endXDp)
                val sx = sn?.let { colToXByIndex[it.columnIndex] } ?: evalStyleWaveX(sy, effectiveToStyle)
                val ex = dn?.let { colToXByIndex[it.columnIndex] } ?: evalStyleWaveX(ey, effectiveToStyle)
                allStartPts[arc.taskId] = GeoPoint(sx, sy)
                allEndPts[arc.taskId] = GeoPoint(ex, ey)
                spanPixelBounds[arc.taskId] = min(sy, ey) to max(sy, ey)
            }

            val targetHorizonFactor = if (toIsHorizon) 1f else 0f
            val spineMaxExcursionPx = waveAmplitudeXPx * (if (involvesHorizon) 0.16f else 1f)
            val safeLeftSkyPx = 10f * densityPx
            val maxLeftStarArchPx = (spineCenterXPx - spineMaxExcursionPx - safeLeftSkyPx)
                .coerceIn(28f * densityPx, 134f * densityPx)

            val vNodeObstacles = timeColumns.mapIndexed { idx, col ->
                val ny = columnYsPx[idx]
                val nx = toColXs[idx]
                when {
                    col.nodes.size >= 3 -> NodeObstacle(nx, ny, 12.5f * densityPx, 19.5f * densityPx)
                    col.nodes.size == 2 -> NodeObstacle(nx, ny, 12f * densityPx, 15.5f * densityPx)
                    else -> NodeObstacle(nx, ny, 9.5f * densityPx, 9.5f * densityPx)
                }
            }

            // Subdivided v8.1.0 Zoom-Adaptive Star Bridges:
            // - Dynamic zoom-coupled golden window (0.78 -> 0.62×viewport upper; rising lower floor on shrink)
            // - Viewport-Enclosure Wall Rule (hides disembodied offscreen-to-offscreen wall bridges!)
            // - Contextual Lonely-Bridge Protection (keeps uncrowded short spans >= 50dp visible)
            // - Automatic crossing liberation + strict <= 2 inner-contained-layers invariant!
            val wallStepPx = (viewportHeightPx * 0.35f).coerceAtLeast(120f)
            val approxVisStart = visWallBucket * wallStepPx
            val approxVisEnd = approxVisStart + viewportHeightPx
            val adaptiveResult = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
                allSpanArcs = layout.spanArcs,
                spanPixelBounds = spanPixelBounds,
                previousStates = adaptiveSpanStatesHolder.states,
                filterConfig = StarBridgeGeometry.computeDynamicZoomFilterConfig(
                    viewportAxisPx = viewportHeightPx,
                    zoomScale = zoomScale,
                    densityScale = densityPx,
                    isVertical = true,
                    viewportStartPx = approxVisStart,
                    viewportEndPx = approxVisEnd
                ),
                startPoints = allStartPts,
                endPoints = allEndPts,
                spineCenterXPx = spineCenterXPx,
                spineMaxExcursionPx = spineMaxExcursionPx,
                minArchWidthPx = (24f * densityPx).coerceAtMost(maxLeftStarArchPx * 0.65f),
                maxArchWidthPx = maxLeftStarArchPx,
                minTierGapPx = 14f * densityPx,
                baseShoulderPx = 38f * densityPx,
                minShoulderPx = 14f * densityPx,
                intermediateNodes = vNodeObstacles,
                densityScale = densityPx,
                nowMillis = nowMillis,
                focusedTaskId = null,
                solveSkyBridges = involvesHorizon
            )
            adaptiveSpanStatesHolder.states = adaptiveResult.spanStates

            val resolvedVBridges = adaptiveResult.resolvedBridges
            val allSpanEndpoints = HashMap<Long, Pair<GeoPoint, GeoPoint>>(layout.spanArcs.size)
            for (arc in layout.spanArcs) {
                val sp = allStartPts[arc.taskId]
                val ep = allEndPts[arc.taskId]
                if (sp != null && ep != null) {
                    allSpanEndpoints[arc.taskId] = if (sp.y <= ep.y) (sp to ep) else (ep to sp)
                }
            }
            val foldedShortSpans = adaptiveResult.foldedShortArcs.mapNotNull { arc ->
                val pts = allSpanEndpoints[arc.taskId] ?: return@mapNotNull null
                FoldedShortVerticalSpan(arc, pts.first, pts.second, pts.first.y, pts.second.y)
            }
            val hiddenWideSpans = adaptiveResult.hiddenWideArcs.mapNotNull { arc ->
                val pts = allSpanEndpoints[arc.taskId] ?: return@mapNotNull null
                HiddenWideVerticalSpan(arc, pts.first, pts.second, pts.first.y, pts.second.y)
            }

            // Pre-sample EVERY active bridge ONCE for both fromStyle and toStyle (0 trig during 420ms morph!)
            val evalFromWave: (Float) -> Float = { y -> evalStyleWaveX(y, effectiveFromStyle) }
            val evalToWave: (Float) -> Float = { y -> evalStyleWaveX(y, effectiveToStyle) }
            val turnoutLenPx = 18f * densityPx
            val sameEndpointGeo = effectiveFromStyle == effectiveToStyle

            val dualBridgeDraws = resolvedVBridges.map { bridge ->
                val fromH = if (fromIsHorizon) 1f else 0f
                val toH = if (toIsHorizon) 1f else 0f
                val (fromStartD, fromEndD) = computeVerticalBridgeTurnoutDeltas(bridge, fromH, regularVLaneStepPx, evalFromWave)
                val (toStartD, toEndD) = if (sameEndpointGeo) {
                    fromStartD to fromEndD
                } else {
                    computeVerticalBridgeTurnoutDeltas(bridge, toH, regularVLaneStepPx, evalToWave)
                }

                val samples = when {
                    (bridge.hasCoupledRibbon || bridge.coupledStarXs != null) && involvesHorizon ->
                        (bridge.coupledStarXs?.lastIndex ?: 40).coerceIn(36, 72)
                    !bridge.isDemotedToTrack && fromIsHorizon && toIsHorizon -> 28
                    else -> (bridge.arc.slotDistance * 14).coerceIn(32, 96)
                }

                val sampledCurve = CurveMorphSampler.sampleDualSpanCurve(
                    startAxis = bridge.sy,
                    endAxis = bridge.ey,
                    samples = samples,
                    sameEndpointGeometry = sameEndpointGeo,
                    evalFrom = { y ->
                        evalVisualVerticalBridgeX(
                            bridge, y, fromH, regularVLaneStepPx, turnoutLenPx, fromStartD, fromEndD, evalFromWave
                        )
                    },
                    evalTo = { y ->
                        evalVisualVerticalBridgeX(
                            bridge, y, toH, regularVLaneStepPx, turnoutLenPx, toStartD, toEndD, evalToWave
                        )
                    }
                )

                val arc = bridge.arc
                val catColor = Color(arc.categoryColorHex)
                val silkCat = lerp(catColor, Color(0xFFE6F0FA), 0.14f)
                val startKiss = lerp(silkCat, waveColors.startNodeColor, 0.42f)
                val endKiss = lerp(silkCat, waveColors.deadlineNodeColor, 0.42f)
                val coreBrush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.00f to startKiss,
                        0.14f to silkCat,
                        0.86f to silkCat,
                        1.00f to endKiss
                    ),
                    startY = bridge.sy,
                    endY = bridge.ey
                )
                val glowBrush = Brush.verticalGradient(
                    colors = listOf(
                        startKiss.copy(alpha = 0.13f),
                        silkCat.copy(alpha = 0.16f),
                        endKiss.copy(alpha = 0.13f)
                    ),
                    startY = bridge.sy,
                    endY = bridge.ey
                )
                val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
                val alignedY = StarBridgeGeometry.computeAlignedProgressPos(bridge.sy, bridge.ey, nowYPx)

                DualSampledVerticalBridge(
                    bridge = bridge,
                    sampledCurve = sampledCurve,
                    isNowAlignedActive = isActiveNow,
                    progressEndY = alignedY,
                    coreBrush = coreBrush,
                    glowBrush = glowBrush
                )
            }

            // v8.1.0: HIDDEN_WIDE spans draw ZERO portal hooks & ZERO portal pills (cleanly hidden until zoomed out or focused!)
            val focusHeroLaneX = (safeLeftSkyPx + 8f * densityPx).coerceAtMost(spineCenterXPx - 28f * densityPx)

            // NOW badge & Zero-Occlusion Micro-Pills (solved ONCE on settle, skipped during pinch!)
            val vPillLodAlpha = ((zoomScale - 0.72f) / 0.16f).coerceIn(0f, 1f)
            val vMinLeftPx = 4f * densityPx
            val vMaxRightPx = cardLeftEdgePx - 5f * densityPx
            var placedNowBadge: PlacedVerticalNowBadge? = null
            val placedPills = mutableListOf<PlacedVerticalMicroPill>()

            if (!isZoomInteracting) {
                val vFilaments = timeColumns.indices.map { idx ->
                    HorizontalFilamentObstacle(columnYsPx[idx], toColXs[idx], cardLeftEdgePx)
                }
                val nowToX = evalToWave(nowYPx)
                val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
                    corridorMinX = vMinLeftPx,
                    corridorMaxX = vMaxRightPx,
                    canvasMinY = 8f * densityPx,
                    canvasMaxY = totalHeightPx - 8f * densityPx,
                    regularBridges = resolvedVBridges,
                    longPortals = emptyList(),
                    horizonArchFactor = targetHorizonFactor,
                    regularLaneStepPx = regularVLaneStepPx,
                    nodeObstacles = vNodeObstacles,
                    filaments = vFilaments,
                    nowXPx = nowToX,
                    nowYPx = nowYPx,
                    nowDotRadiusPx = 13f * densityPx,
                    bridgePadPx = 6f * densityPx,
                    spinePadPx = 6.5f * densityPx,
                    nodePadPx = 6.5f * densityPx,
                    filamentPadYPx = 5.5f * densityPx,
                    pillGapPx = 4.5f * densityPx,
                    evalWaveX = evalToWave,
                    focusedLongPortalTaskId = null,
                    densityScale = densityPx
                )

                val nowFullW = premeasured.nowFull.widthPx
                val nowFullH = premeasured.nowFull.heightPx
                val nowCompactW = premeasured.nowCompact.widthPx
                val nowCompactH = premeasured.nowCompact.heightPx
                val nowHalfH = nowFullH * 0.5f
                val nowRightLeftPx = (viewportWidthPx - nowFullW - cardRightMarginPx).coerceAtLeast(cardLeftEdgePx)

                val nowHitsAnyRow = timeColumns.indices.any { idx ->
                    val halfH = columnHeightsPx[idx] * 0.5f
                    nowYPx in (columnYsPx[idx] - halfH - nowHalfH - 4f * densityPx)..(columnYsPx[idx] + halfH + nowHalfH + 4f * densityPx)
                }
                fun tryPlaceNowLeft(w: Float, h: Float): GeoPoint? {
                    val hw = w * 0.5f
                    val minCx = vMinLeftPx + hw + 1f
                    val maxCx = (nowToX - 14f * densityPx - hw).coerceAtLeast(minCx)
                    val xs = listOf(minCx, maxCx, (minCx + maxCx) * 0.5f)
                    val cands = buildList {
                        for (dyDp in listOf(0f, -18f, 18f, -34f, 34f)) {
                            val cy = nowYPx + dyDp * densityPx
                            for (cx in xs) add(GeoPoint(cx, cy))
                        }
                    }
                    return vPlacer.tryPlace(cands, w, h, GeoPoint(minCx, nowYPx), avoidNowLine = false, allowNowLineFallback = true)
                }
                placedNowBadge = if (!nowHitsAnyRow) {
                    PlacedVerticalNowBadge(
                        center = GeoPoint(nowRightLeftPx + nowFullW * 0.5f, nowYPx.coerceAtLeast(nowHalfH + 4f)),
                        label = premeasured.nowFull.text,
                        w = nowFullW,
                        h = nowFullH
                    )
                } else {
                    tryPlaceNowLeft(nowFullW, nowFullH)?.let { PlacedVerticalNowBadge(it, premeasured.nowFull.text, nowFullW, nowFullH) }
                        ?: tryPlaceNowLeft(nowCompactW, nowCompactH)?.let { PlacedVerticalNowBadge(it, premeasured.nowCompact.text, nowCompactW, nowCompactH) }
                }

                if (vPillLodAlpha >= 0.05f) {
                    resolvedVBridges.forEach { bridge ->
                        val arc = bridge.arc
                        val suppressed = if (toIsHorizon) bridge.isDemotedToTrack || bridge.isOverflowFolded else arc.isOverflowFolded
                        if (suppressed) return@forEach
                        val measured = premeasured.regularDurations[arc.taskId] ?: return@forEach
                        if (bridge.ey - bridge.sy < 58f * densityPx) return@forEach
                        val catColor = Color(arc.categoryColorHex)
                        val pw = measured.widthPx
                        val ph = measured.heightPx
                        val halfW = pw * 0.5f
                        val midY = (bridge.sy + bridge.ey) * 0.5f
                        val midX = StarBridgeGeometry.evalVerticalBridgeX(bridge, midY, targetHorizonFactor, regularVLaneStepPx, evalToWave)
                        val cands = buildList {
                            for (t in listOf(0.50f, 0.44f, 0.56f, 0.36f, 0.64f)) {
                                val cy = bridge.sy + (bridge.ey - bridge.sy) * t
                                val ax = StarBridgeGeometry.evalVerticalBridgeX(bridge, cy, targetHorizonFactor, regularVLaneStepPx, evalToWave)
                                add(GeoPoint(ax - 8f * densityPx - halfW, cy))
                                add(GeoPoint(ax + 8f * densityPx + halfW, cy))
                                add(GeoPoint(vMinLeftPx + halfW + 2f, cy))
                            }
                        }
                        vPlacer.tryPlace(cands, pw, ph, GeoPoint(midX, midY))?.let { chosen ->
                            placedPills.add(
                                PlacedVerticalMicroPill(
                                    key = "vdur_${arc.taskId}",
                                    label = measured.text,
                                    accentColor = catColor,
                                    widthPx = pw,
                                    heightPx = ph,
                                    center = chosen,
                                    alpha = (if (arc.isDimmed) 0.30f else 1f) * vPillLodAlpha,
                                    isDimmed = arc.isDimmed,
                                    taskId = arc.taskId,
                                    jumpTargetXDp = null
                                )
                            )
                        }
                    }
                }
            }

            VerticalStageCache(
                flowResolution = flowResolution,
                columnYsPx = columnYsPx,
                fromColumnXsPx = fromColXs,
                toColumnXsPx = toColXs,
                cardTopsPx = cardTopsPx,
                nowYPx = nowYPx,
                totalHeightPx = totalHeightPx,
                sampledBaseWave = sampledBaseWave,
                resolvedBridges = resolvedVBridges,
                dualBridgeDraws = dualBridgeDraws,
                foldedShortSpans = foldedShortSpans,
                hiddenWideSpans = hiddenWideSpans,
                allSpanEndpoints = allSpanEndpoints,
                focusHeroLaneX = focusHeroLaneX,
                placedNowBadge = placedNowBadge,
                placedPills = placedPills,
                toIsHorizonArc = toIsHorizon,
                fromIsHorizonArc = fromIsHorizon
            )
        }

        // Sync fresh columnYsPx & cardTopsPx without recomposing VerticalCardsLayer!
        latestColumnYsRef.value = stage.columnYsPx
        val cardTopsState = remember { mutableStateOf(IntArray(0)) }
        cardTopsState.value = stage.cardTopsPx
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
            val focalViewportY = viewportHeightPx * 0.44f
            val anchor = StarBridgeGeometry.captureVerticalZoomAnchor(
                scrollPx = scrollState.value.toFloat(),
                anchorViewportPx = focalViewportY,
                columnYsPx = stage.columnYsPx,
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
                        zoomAnchorHolder.pendingAnchor = anchor
                        zoomAnchorHolder.pendingViewportY = focalViewportY
                        zoomScale = value
                    }
                } finally {
                    isZoomInteracting = false
                }
            }
        }

        val targetNowScrollPx = remember(stage.nowYPx, viewportHeightPx, stage.totalHeightPx) {
            (stage.nowYPx - viewportHeightPx * 0.38f)
                .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                .roundToInt()
        }

        // Latest refs for decoupled LaunchedEffect(Unit) -> NEVER cancels in-flight scroll animations!
        val latestTargetNowScrollPx by rememberUpdatedState(targetNowScrollPx)
        val latestViewportHeightPx by rememberUpdatedState(viewportHeightPx)
        val latestTotalHeightPx by rememberUpdatedState(stage.totalHeightPx)
        val latestMapJumpY by rememberUpdatedState(::mapResolvedYForJump)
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
                val targetPx = (latestMapJumpY(targetXDp) - latestViewportHeightPx * 0.40f)
                    .coerceIn(0f, (latestTotalHeightPx - latestViewportHeightPx).coerceAtLeast(0f))
                    .roundToInt()
                scrollState.animateScrollTo(targetPx)
            }
        }

        // Unified structured Jump Request handler (Target Locator, Detail focus, Notification deep-links!)
        // Launches scroll in coroutineScope so consuming pendingJumpRequest NEVER cancels the in-flight animation!
        LaunchedEffect(pendingJumpRequest, layout, stage.columnYsPx) {
            val req = pendingJumpRequest ?: return@LaunchedEffect
            val resolved = TimelineNavigationEngine.resolveJumpTarget(req, layout, nowMillis) ?: return@LaunchedEffect
            val targetY = if (resolved.columnIndex != null && resolved.columnIndex in stage.columnYsPx.indices) {
                stage.columnYsPx[resolved.columnIndex]
            } else {
                mapResolvedYForJump(resolved.targetXDp)
            }
            val targetPx = (targetY - viewportHeightPx * 0.40f)
                .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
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

        // Scroll velocity tracker: NEVER vanishes cards during normal drag/scroll!
        // ONLY gently dims card opacity during extreme ballistic fling (> 2400 dp/s).
        LaunchedEffect(Unit) {
            var lastVal = scrollState.value
            var lastNs = System.nanoTime()
            var settleJob: Job? = null
            snapshotFlow { scrollState.value }.collect { curVal ->
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs).coerceAtLeast(4_000_000L)) / 1_000_000_000f
                val deltaPx = abs(curVal - lastVal)
                val velDpPerSec = (deltaPx / densityPx) / dtSec
                lastVal = curVal
                lastNs = nowNs

                if (pinnedPopColumnIndex != null && abs(curVal - pinnedPopAnchorScrollPx) > 76f * densityPx) {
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
        val dateAnchors = remember(stage.columnYsPx, timeColumns, stage.nowYPx, nowMillis) {
            TimelineNavigationEngine.buildMergedDateAnchors(
                columnPositionsPx = stage.columnYsPx,
                columnTimestampsMillis = timeColumns.map { it.timestampMillis },
                nowPosPx = stage.nowYPx,
                nowMillis = nowMillis
            )
        }
        val latestDateAnchors by rememberUpdatedState(dateAnchors)
        LaunchedEffect(Unit) {
            snapshotFlow {
                val focalY = scrollState.value.toFloat() + latestViewportHeightPx * 0.40f
                TimelineNavigationEngine.resolveFocalEpochDay(
                    focalPosPx = focalY,
                    anchors = latestDateAnchors,
                    fallbackMillis = latestNowMillis,
                    zoneId = zoneId
                )
            }.distinctUntilChanged().collect { epochDay ->
                latestOnFocalDay(epochDay)
            }
        }

        // Static subtle dot-grid backdrop (no infinite ambient redraw!)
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
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scrollVal = scrollState.value.toFloat()
            val dotShiftY = (-(scrollVal * 0.24f)) % dotSpacingPx
            translate(top = dotShiftY) {
                drawPoints(
                    points = backdropDots,
                    pointMode = PointMode.Points,
                    color = waveColors.subtleGuideLine.copy(alpha = 0.18f),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Continuous proximity-driven bloom wave (up to 2 adjacent cards cross-blooming smoothly as you scroll!)
        // "滑到谁谁冒出来，滑过谁谁冒下去" — NEVER vanishes on normal drag!
        val poppedBloomEntries by remember(
            proximityPopOutCards,
            isScrubbingMiniMap,
            isZoomInteracting,
            pinnedPopColumnIndex,
            stage.columnYsPx,
            viewportHeightPx,
            densityPx
        ) {
            derivedStateOf {
                if (proximityPopOutCards && !isScrubbingMiniMap && !isZoomInteracting) {
                    val fy = scrollState.value.toFloat() + viewportHeightPx * 0.40f
                    TimelineNavigationEngine.computeProximityBloomWave(
                        focalPosPx = fy,
                        columnPositionsPx = stage.columnYsPx,
                        outerRadiusPx = 128f * densityPx,
                        innerPlateauPx = 28f * densityPx,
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
                // =========================================================================
                // LAYER A: STATIC / MORPH VECTOR CANVAS
                // - Reads ONLY scrollState & morphAnim (NEVER pulseProgress / flowPhase!)
                // - Viewport-clipped dual-endpoint interpolation -> < 1.5ms/frame morph!
                // =========================================================================
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            fun findHitVBridgeTaskId(offset: Offset, hitTol: Float): Long? {
                                val s = latestStage
                                val pNow = if (latestPendingStyleSwitch) 0f else morphAnim.value
                                return s.dualBridgeDraws
                                    .mapNotNull { bd ->
                                        if (offset.y in (bd.bridge.sy - 10f)..(bd.bridge.ey + 10f)) {
                                            val wx = bd.sampledCurve.evalCrossAtAxis(offset.y, pNow)
                                            val d = abs(offset.x - wx)
                                            if (d <= hitTol) bd.bridge.arc.taskId to d else null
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
                                    val hitRadius = 32.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.fromColumnXsPx[i] + (s.toColumnXsPx[i] - s.fromColumnXsPx[i]) * pNow
                                        val cy = s.columnYsPx[i]
                                        val d = hypot(pressOffset.x - cx, pressOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadius) {
                                        val col = cols[bestIdx]
                                        val ordered = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, latestFocusedId)
                                        val target = ordered.firstOrNull { it.isPaired } ?: ordered.first()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(target.taskWithDetails.task.id)
                                        return@detectTapGestures
                                    }
                                    val hitBridge = findHitVBridgeTaskId(pressOffset, 16.dp.toPx())
                                    if (hitBridge != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        latestOnNodeFocusToggle(hitBridge)
                                    }
                                },
                                onTap = { tapOffset ->
                                    val s = latestStage
                                    val cols = latestTimeColumns
                                    val pNow = if (latestPendingStyleSwitch) 0f else morphAnim.value
                                    val hitRadius = 28.dp.toPx()
                                    var bestIdx = -1
                                    var bestDist = Float.POSITIVE_INFINITY
                                    for (i in cols.indices) {
                                        val cx = s.fromColumnXsPx[i] + (s.toColumnXsPx[i] - s.fromColumnXsPx[i]) * pNow
                                        val cy = s.columnYsPx[i]
                                        // Also allow tapping the right-side frameless micro-label row in Pop-Out mode!
                                        val hitMicroRow = latestProximityMode &&
                                            abs(tapOffset.y - cy) <= 18.dp.toPx() &&
                                            tapOffset.x >= cx - 12.dp.toPx() &&
                                            tapOffset.x <= size.width - 28.dp.toPx()
                                        val d = if (hitMicroRow) abs(tapOffset.y - cy) else hypot(tapOffset.x - cx, tapOffset.y - cy)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = i
                                        }
                                    }
                                    if (bestIdx >= 0 && bestDist <= hitRadius) {
                                        val col = cols[bestIdx]
                                        if (latestProximityMode && pinnedPopColumnIndex != bestIdx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val targetScroll = (s.columnYsPx[bestIdx] - latestViewportHeightPx * 0.40f)
                                                .coerceIn(0f, (s.totalHeightPx - latestViewportHeightPx).coerceAtLeast(0f))
                                                .roundToInt()
                                            pinnedPopColumnIndex = bestIdx
                                            pinnedPopAnchorScrollPx = targetScroll.toFloat()
                                            jumpScrollJob?.cancel()
                                            jumpScrollJob = coroutineScope.launch { scrollState.animateScrollTo(targetScroll) }
                                        } else {
                                            if (col.nodes.size >= 2) latestOnOpenCluster(col)
                                            else latestOnNodeClick(col.nodes.first().taskWithDetails.task.id)
                                        }
                                        return@detectTapGestures
                                    }
                                    val hitBridge = findHitVBridgeTaskId(tapOffset, 14.dp.toPx())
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
                    val visTop = scrollState.value - 160f
                    val visBottom = scrollState.value + viewportHeightPx + 160f

                    // 1. Viewport-clipped Sculpted Main Spine (v8.1.0: confident 3.8dp core + 14dp halo + 1.0dp specular sheen!)
                    if (fillMorphedVerticalPath(scratchPath, stage.sampledBaseWave, morphP, visTop, visBottom)) {
                        drawPath(
                            path = scratchPath,
                            color = waveColors.waveGlow.copy(alpha = 0.28f),
                            style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = scratchPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    waveColors.waveBaseStart.copy(alpha = 0.72f),
                                    waveColors.waveBaseEnd.copy(alpha = 0.80f),
                                    waveColors.waveBaseStart.copy(alpha = 0.72f)
                                ),
                                startY = max(0f, visTop),
                                endY = max(visTop + 100f, visBottom)
                            ),
                            style = Stroke(width = 3.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = scratchPath,
                            color = Color.White.copy(alpha = 0.26f),
                            style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // 2. Folded short spans (v8.1.0 User A1: whisper-thin 2.0dp tinted micro-ribbon hugging main spine!)
                    stage.foldedShortSpans.forEach { folded ->
                        if (folded.ey < visTop || folded.sy > visBottom) return@forEach
                        val isFoc = focusedTaskId == folded.arc.taskId
                        if (isFoc) return@forEach // Focused short task gets dedicated Hero Arch below!
                        val isDim = focusedTaskId != null || folded.arc.isDimmed
                        val catColor = Color(folded.arc.categoryColorHex)
                        if (fillMorphedVerticalPath(scratchPath, stage.sampledBaseWave, morphP, max(folded.sy, visTop), min(folded.ey, visBottom))) {
                            drawPath(
                                path = scratchPath,
                                color = catColor.copy(alpha = if (isDim) 0.14f else if (folded.arc.isCompleted) 0.24f else 0.46f),
                                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // 3. Zoom-Adaptive Star Bridges / Parallel Wave Tracks (CONSTANT LUSH STROKE WIDTH at ALL zooms!)
                    val drawBridgeItem: (DualSampledVerticalBridge) -> Unit = { bd ->
                        val bridge = bd.bridge
                        val arc = bridge.arc
                        if (bridge.ey >= visTop && bridge.sy <= visBottom) {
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
                                    if (fillMorphedVerticalPath(scratchPath, bd.sampledCurve, morphP, visTop, visBottom)) {
                                        drawPath(
                                            path = scratchPath,
                                            color = catColor.copy(alpha = 0.24f * rawAlpha),
                                            style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                } else if (bd.isNowAlignedActive) {
                                    if (bd.progressEndY < bridge.ey - 1f &&
                                        fillMorphedVerticalPath(scratchPath, bd.sampledCurve, morphP, max(bd.progressEndY, visTop), min(bridge.ey, visBottom))
                                    ) {
                                        drawPath(
                                            path = scratchPath,
                                            color = catColor.copy(alpha = (if (isCalmDemoted) 0.20f else 0.32f) * baseAlpha),
                                            style = Stroke(
                                                width = (if (isFoc) 5.2f else 3.8f).dp.toPx(),
                                                cap = StrokeCap.Round,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
                                            )
                                        )
                                    }
                                    if (bd.progressEndY > bridge.sy + 1f &&
                                        fillMorphedVerticalPath(scratchPath, bd.sampledCurve, morphP, max(bridge.sy, visTop), min(bd.progressEndY, visBottom))
                                    ) {
                                        val coreW = (if (isFoc) 5.6f else if (isCalmDemoted) 3.2f else 4.6f).dp.toPx()
                                        val glowW = (if (isFoc) 11.5f else if (isCalmDemoted) 6.0f else 9.2f).dp.toPx()
                                        drawPath(path = scratchPath, brush = bd.glowBrush, alpha = baseAlpha, style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(path = scratchPath, brush = bd.coreBrush, alpha = baseAlpha, style = Stroke(width = coreW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(path = scratchPath, color = Color.White.copy(alpha = 0.34f * baseAlpha), style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                } else {
                                    if (fillMorphedVerticalPath(scratchPath, bd.sampledCurve, morphP, visTop, visBottom)) {
                                        val coreW = (if (isFoc) 5.6f else if (isCalmDemoted) 3.2f else 4.6f).dp.toPx()
                                        val glowW = (if (isFoc) 11.5f else if (isCalmDemoted) 6.0f else 9.2f).dp.toPx()
                                        drawPath(path = scratchPath, brush = bd.glowBrush, alpha = baseAlpha, style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(path = scratchPath, brush = bd.coreBrush, alpha = baseAlpha, style = Stroke(width = coreW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        drawPath(path = scratchPath, color = Color.White.copy(alpha = 0.30f * baseAlpha), style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                            }
                        }
                    }

                    // Draw non-focused bridges first, then focused Hero bridge on top (zero recomposition!)
                    stage.dualBridgeDraws.forEach { if (focusedTaskId != it.bridge.arc.taskId) drawBridgeItem(it) }
                    stage.dualBridgeDraws.forEach { if (focusedTaskId == it.bridge.arc.taskId) drawBridgeItem(it) }

                    // 4. Focused Override Hero Arch for any focused HIDDEN_WIDE or FOLDED_SHORT task
                    //    (HIDDEN_WIDE non-focused tasks draw ZERO hooks & ZERO pills -> spotless zoomed-in sky!)
                    if (focusedTaskId != null && stage.dualBridgeDraws.none { it.bridge.arc.taskId == focusedTaskId }) {
                        val heroArc = layout.spanArcs.firstOrNull { it.taskId == focusedTaskId }
                        val endpoints = stage.allSpanEndpoints[focusedTaskId]
                        val heroLift = focusHeroLift.value.coerceIn(0.05f, 1f)
                        if (heroArc != null && endpoints != null) {
                            val sp = endpoints.first
                            val ep = endpoints.second
                            val catColor = Color(heroArc.categoryColorHex)
                            val targetLaneX = sp.x + (stage.focusHeroLaneX - sp.x) * heroLift
                            scratchPath2.reset()
                            val steps = 32
                            for (i in 0..steps) {
                                val y = sp.y + (ep.y - sp.y) * (i.toFloat() / steps)
                                val x = StarBridgeGeometry.evalFocusedLongLinkX(y, sp.y, sp.x, ep.y, ep.x, targetLaneX)
                                if (i == 0) scratchPath2.moveTo(x, y) else scratchPath2.lineTo(x, y)
                            }
                            val heroBrush = Brush.verticalGradient(
                                colors = listOf(waveColors.startNodeColor, catColor, waveColors.deadlineNodeColor),
                                startY = sp.y,
                                endY = ep.y
                            )
                            drawPath(scratchPath2, catColor.copy(alpha = 0.28f * heroLift), style = Stroke(15.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(scratchPath2, heroBrush, alpha = heroLift, style = Stroke(5.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                            drawPath(scratchPath2, Color.White.copy(alpha = 0.42f * heroLift), style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }

                    // 5. Card Guide Filaments (smoothly synced with continuous proximity bloom wave!)
                    val vPopTopPadPx = (if (focusedTaskId != null) 48f else 12f) * densityPx
                    val vPopBottomPadPx = 62f * densityPx
                    val ballisticAlpha = ballisticCardAlphaState.value
                    timeColumns.forEachIndexed { idx, col ->
                        val ny = stage.columnYsPx[idx]
                        if (ny < visTop || ny > visBottom) return@forEachIndexed
                        val colBloom = if (proximityPopOutCards) bloomForColumn(idx) else 1f
                        if (proximityPopOutCards && colBloom <= 0.02f) return@forEachIndexed
                        val nx = stage.fromColumnXsPx[idx] + (stage.toColumnXsPx[idx] - stage.fromColumnXsPx[idx]) * morphP
                        val leadNode = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
                        val accent = if (col.nodes.size >= 2) waveColors.waveBaseStart
                        else if (leadNode.nodeType == TimelineNodeType.START) waveColors.startNodeColor
                        else waveColors.deadlineNodeColor
                        val anyFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
                        val allDimmed = col.nodes.all { it.isDimmed } || (focusedTaskId != null && !anyFocused)
                        val baseAlpha = when {
                            anyFocused || activePopColumnIndex == idx -> 1f
                            allDimmed -> 0.14f
                            col.nodes.all { it.taskWithDetails.task.isCompleted } -> 0.30f
                            else -> 0.86f
                        }
                        val alpha = if (proximityPopOutCards) baseAlpha * colBloom * ballisticAlpha else baseAlpha
                        val dockY = if (proximityPopOutCards) {
                            val poppedModel = cardModels.getOrNull(idx)
                            val cardH = if (poppedModel != null) poppedModel.heightDp.toPx() else 68f * densityPx
                            val baseTop = stage.cardTopsPx.getOrElse(idx) { (ny - cardH * 0.5f).roundToInt() }.toFloat()
                            val minTop = (scrollState.value + vPopTopPadPx).coerceAtLeast(4f)
                            val maxTop = (scrollState.value + viewportHeightPx - cardH - vPopBottomPadPx).coerceAtLeast(minTop)
                            baseTop.coerceIn(minTop, maxTop) + cardH * 0.5f
                        } else {
                            ny
                        }
                        val nodeEdgeX = nx + (if (col.nodes.size >= 2) 13.dp.toPx() else 9.dp.toPx())
                        if (cardLeftEdgePx > nodeEdgeX) {
                            val sw = (if (anyFocused || activePopColumnIndex == idx) 1.75.dp else 1.3.dp).toPx()
                            val tipX = nodeEdgeX + (cardLeftEdgePx - nodeEdgeX) * (if (proximityPopOutCards) (0.35f + 0.65f * colBloom) else 1f)
                            if (abs(dockY - ny) < 1.5f) {
                                drawLine(
                                    color = accent.copy(alpha = 0.85f * alpha),
                                    start = Offset(nodeEdgeX, ny),
                                    end = Offset(tipX, dockY),
                                    strokeWidth = sw,
                                    cap = StrokeCap.Round
                                )
                            } else {
                                val midX = (nodeEdgeX + tipX) * 0.5f
                                scratchPath.reset()
                                scratchPath.moveTo(nodeEdgeX, ny)
                                scratchPath.cubicTo(midX, ny, midX, dockY, tipX, dockY)
                                drawPath(
                                    path = scratchPath,
                                    color = accent.copy(alpha = 0.85f * alpha),
                                    style = Stroke(width = sw, cap = StrokeCap.Round)
                                )
                            }
                            drawCircle(color = accent.copy(alpha = alpha), radius = 2.dp.toPx(), center = Offset(tipX, dockY))
                        }
                    }

                    // 6. Static NOW horizontal hairline (living bouncing orb renders in Layer B!)
                    if (stage.nowYPx in (visTop - 40f)..(visBottom + 40f)) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    waveColors.nowBeaconColor.copy(alpha = 0.50f),
                                    waveColors.nowBeaconColor.copy(alpha = 0.20f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(8.dp.toPx(), stage.nowYPx),
                            end = Offset(size.width - miniMapReservePx, stage.nowYPx),
                            strokeWidth = 1.3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                    }

                    // 7. Static Sculpted Nodes + Frameless Right Micro-Labels (in Proximity Pop-Out mode!)
                    timeColumns.forEachIndexed { idx, col ->
                        val ny = stage.columnYsPx[idx]
                        if (ny < visTop || ny > visBottom) return@forEachIndexed
                        val nx = stage.fromColumnXsPx[idx] + (stage.toColumnXsPx[idx] - stage.fromColumnXsPx[idx]) * morphP
                        val promoted = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
                        if (col.nodes.size == 1) {
                            val node = promoted.first()
                            drawVerticalSculptedNodeStatic(
                                node = node,
                                center = Offset(nx, ny),
                                isFocused = focusedTaskId == node.taskWithDetails.task.id || activePopColumnIndex == idx,
                                isDimmedByFocus = focusedTaskId != null && focusedTaskId != node.taskWithDetails.task.id,
                                waveColors = waveColors,
                                scratchPath = scratchPath
                            )
                        } else {
                            drawVerticalSimultaneousCapsuleStatic(
                                column = col.copy(nodes = promoted),
                                center = Offset(nx, ny),
                                focusedTaskId = focusedTaskId,
                                isHighlighted = activePopColumnIndex == idx,
                                waveColors = waveColors,
                                countLayout = premeasured.clusterCountLayouts[col.nodes.size],
                                scratchPath = scratchPath
                            )
                        }

                        // Frameless minimal micro-label smoothly fades out as card blooms in ("滑到谁谁冒出来，滑过谁谁冒下去")!
                        val microReveal = if (proximityPopOutCards) (1f - bloomForColumn(idx) * 1.15f).coerceIn(0f, 1f) else 0f
                        if (proximityPopOutCards && microReveal > 0.03f) {
                            val clkLayout = premeasured.microClockLayouts[idx]
                            val titleLayout = premeasured.microTitleLayouts[idx]
                            if (clkLayout != null && titleLayout != null) {
                                val anyFoc = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
                                val lblAlpha = when {
                                    anyFoc -> 1f
                                    focusedTaskId != null -> 0.24f
                                    col.nodes.all { it.isDimmed } -> 0.24f
                                    col.nodes.all { it.taskWithDetails.task.isCompleted } -> 0.50f
                                    else -> 0.88f
                                } * microReveal
                                val startX = cardLeftEdgePx + 2.dp.toPx()
                                drawText(
                                    textLayoutResult = clkLayout,
                                    topLeft = Offset(startX, ny - clkLayout.size.height * 0.5f),
                                    alpha = lblAlpha
                                )
                                drawText(
                                    textLayoutResult = titleLayout,
                                    topLeft = Offset(startX + clkLayout.size.width + 7.dp.toPx(), ny - titleLayout.size.height * 0.5f),
                                    alpha = lblAlpha
                                )
                            }
                        }
                    }
                }

                // =========================================================================
                // LAYER B: LIGHTWEIGHT DYNAMIC KINETIC OVERLAY CANVAS
                // Only draws viewport-visible NOW ripples, urgent node pulses & active beads!
                // =========================================================================
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pulseProgress = pulseProgressState.value
                    val flowPhase = flowPhaseState.value
                    val bouncePhase = bouncePhaseState.value
                    val morphP = if (latestPendingStyleSwitch) 0f else morphAnim.value
                    val visTop = scrollState.value - 80f
                    val visBottom = scrollState.value + viewportHeightPx + 80f

                    // 1. Living flowing & bouncing NOW light-orb + curve-touchdown ripples & splash sparks!
                    val liveNowY = TimelineNavigationEngine.interpolatePosAtTimestamp(
                        timestampMillis = System.currentTimeMillis(),
                        anchors = dateAnchors,
                        fallbackPosPx = stage.nowYPx
                    )
                    if (liveNowY in visTop..visBottom) {
                        val groundX = stage.sampledBaseWave.evalCrossAtAxis(liveNowY, morphP)
                        val bounce = TimelineNavigationEngine.computeBouncingNowOrbPhysics(bouncePhase)
                        val cyan = waveColors.nowBeaconColor
                        val aquaLight = lerp(cyan, Color(0xFFCCFBF1), 0.45f)

                        // Ground-contact caustic flash on spine
                        if (bounce.impactFlashAlpha > 0.02f) {
                            val flashR = (10f + 10f * (1f - bounce.impactFlashAlpha)) * densityPx
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.65f * bounce.impactFlashAlpha),
                                        cyan.copy(alpha = 0.45f * bounce.impactFlashAlpha),
                                        Color.Transparent
                                    ),
                                    center = Offset(groundX, liveNowY),
                                    radius = flashR
                                ),
                                radius = flashR,
                                center = Offset(groundX, liveNowY)
                            )
                        }
                        // Dual elliptical touchdown ripples radiating across the spine
                        if (bounce.ripple1Alpha > 0.015f) {
                            val r1 = (4.5f + 16f * bounce.ripple1Progress) * densityPx
                            drawOval(
                                color = cyan.copy(alpha = bounce.ripple1Alpha * 0.72f),
                                topLeft = Offset(groundX - r1 * 0.55f, liveNowY - r1),
                                size = Size(r1 * 1.10f, r1 * 2f),
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }
                        if (bounce.ripple2Alpha > 0.015f) {
                            val r2 = (4.5f + 18f * bounce.ripple2Progress) * densityPx
                            drawOval(
                                color = aquaLight.copy(alpha = bounce.ripple2Alpha * 0.56f),
                                topLeft = Offset(groundX - r2 * 0.55f, liveNowY - r2),
                                size = Size(r2 * 1.10f, r2 * 2f),
                                style = Stroke(width = 1.15.dp.toPx())
                            )
                        }
                        // 5 tiny luminous touchdown splash sparks
                        if (bounce.splashAlpha > 0.02f) {
                            val sp = bounce.splashProgress
                            for (k in 0 until 5) {
                                val angle = -1.15 + k * 0.575
                                val dist = (4f + 14f * sp) * densityPx
                                val sx = groundX - kotlin.math.cos(angle).toFloat() * dist
                                val sy = liveNowY + kotlin.math.sin(angle).toFloat() * dist
                                val sr = (1.9f - 1.0f * sp).coerceAtLeast(0.6f) * densityPx
                                drawCircle(color = Color.White.copy(alpha = bounce.splashAlpha * 0.90f), radius = sr, center = Offset(sx, sy))
                            }
                        }
                        // Hopping orb bounces playfully off the vertical spine with squash-and-stretch!
                        val hopPx = 11.dp.toPx() * bounce.heightNorm
                        val orbX = groundX - hopPx
                        val orbY = liveNowY
                        val baseR = 5.8.dp.toPx()
                        val rx = baseR * bounce.scaleY // vertical-axis bounce -> squash along X, stretch along Y!
                        val ry = baseR * bounce.scaleX
                        if (bounce.heightNorm > 0.08f) {
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(aquaLight.copy(alpha = 0.40f), Color.Transparent),
                                    startX = orbX,
                                    endX = groundX
                                ),
                                start = Offset(orbX, orbY),
                                end = Offset(groundX, liveNowY),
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

                    // 2. Active in-progress comet heads & flowing light pearls (viewport-culled!)
                    stage.dualBridgeDraws.forEach { bd ->
                        if (!bd.isNowAlignedActive) return@forEach
                        val b = bd.bridge
                        if (b.ey < visTop || b.sy > visBottom) return@forEach
                        if (focusedTaskId != null && focusedTaskId != b.arc.taskId) return@forEach
                        val catColor = Color(b.arc.categoryColorHex)
                        val litSpan = bd.progressEndY - b.sy
                        if (litSpan > 16.dp.toPx()) {
                            val beadY = b.sy + litSpan * flowPhase
                            if (beadY in visTop..visBottom) {
                                val beadX = bd.sampledCurve.evalCrossAtAxis(beadY, morphP)
                                drawCircle(color = catColor.copy(alpha = 0.45f), radius = 4.4.dp.toPx(), center = Offset(beadX, beadY))
                                drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 1.9.dp.toPx(), center = Offset(beadX, beadY))
                            }
                        }
                        if (bd.progressEndY in visTop..visBottom) {
                            val headX = bd.sampledCurve.evalCrossAtAxis(bd.progressEndY, morphP)
                            drawVNowCometHead(Offset(headX, bd.progressEndY), catColor, waveColors.nowBeaconColor, pulseProgress)
                        }
                    }

                    // 3. Urgent node pulse rings (viewport-culled!)
                    timeColumns.forEachIndexed { idx, col ->
                        val ny = stage.columnYsPx[idx]
                        if (ny < visTop || ny > visBottom) return@forEachIndexed
                        val lead = col.nodes.first()
                        val task = lead.taskWithDetails.task
                        if (!task.isCompleted && !lead.isDimmed &&
                            (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL)
                        ) {
                            val nx = stage.fromColumnXsPx[idx] + (stage.toColumnXsPx[idx] - stage.fromColumnXsPx[idx]) * morphP
                            val core = if (lead.nodeType == TimelineNodeType.START) waveColors.startNodeColor
                            else if (lead.urgency == TaskUrgency.OVERDUE) waveColors.overdueColor
                            else waveColors.deadlineNodeColor
                            drawCircle(
                                color = core.copy(alpha = (1f - pulseProgress) * 0.44f),
                                radius = (9.dp + 11.dp * pulseProgress).toPx(),
                                center = Offset(nx, ny),
                                style = Stroke(width = 1.5.dp.toPx())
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
                            Box(modifier = Modifier.size(4.5.dp).clip(CircleShape).background(Color.White))
                            Spacer(modifier = Modifier.width(3.5.dp))
                            Text(text = badge.label, style = nowMonoStyle, color = Color.White, maxLines = 1, softWrap = false)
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
                                if (pill.jumpTargetXDp != null) onJumpToNode(pill.jumpTargetXDp, pill.taskId)
                                else onNodeFocusToggle(pill.taskId)
                            }
                        )
                    }
                }

                // 3. Dedicated Day Divider Pills
                stage.flowResolution.dayHeaderYs.forEach { (colIdx, headerCenterY) ->
                    val (label, isToday) = dayLabelsByColIdx[colIdx] ?: return@forEach
                    key("vday_${colIdx}_$label") {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else waveColors.cardSurface.copy(alpha = 0.86f),
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                else waveColors.cardBorder.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier.offset {
                                IntOffset(
                                    x = cardLeftEdgePx.roundToInt(),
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

                // 4. CARDS LAYER: Liquid Continuous Scroll-Wave Cross-Blooming Pop-Out (up to 2 adjacent cards!) OR Always-Shown!
                val latestCols by rememberUpdatedState(timeColumns)
                val stableOpenCluster = remember {
                    { colIdx: Int ->
                        latestCols.getOrNull(colIdx)?.let { onOpenSimultaneousCluster(it) }
                        Unit
                    }
                }
                if (proximityPopOutCards) {
                    val viewportHPxInt = viewportHeightPx.roundToInt()
                    val topSafePadPx = with(density) { (if (focusedTaskId != null) 48.dp else 12.dp).roundToPx() }
                    val bottomSafePadPx = with(density) { 62.dp.roundToPx() }
                    val minGapPx = with(density) { 6.dp.roundToPx() }
                    // Sort chronologically (top-to-bottom) to guarantee 2 cross-blooming adjacent cards NEVER overlap!
                    val orderedPopped = poppedBloomEntries.sortedBy { it.columnIndex }
                    val resolvedTopByCol = HashMap<Int, Int>(orderedPopped.size)
                    var prevBottom = Int.MIN_VALUE / 4
                    for (entry in orderedPopped) {
                        val m = cardModels.getOrNull(entry.columnIndex) ?: continue
                        val cardH = with(density) { m.heightDp.roundToPx() }
                        val baseTop = stage.cardTopsPx.getOrElse(m.columnIndex) { 0 }
                        val minTop = (scrollState.value + topSafePadPx).coerceAtLeast(4)
                        val maxTop = (scrollState.value + viewportHPxInt - cardH - bottomSafePadPx).coerceAtLeast(minTop)
                        val clamped = maxOf(baseTop.coerceIn(minTop, maxTop), prevBottom + minGapPx)
                        resolvedTopByCol[entry.columnIndex] = clamped
                        prevBottom = clamped + cardH
                    }
                    poppedBloomEntries.forEach { entry ->
                        val poppedModel = cardModels.getOrNull(entry.columnIndex) ?: return@forEach
                        val resolvedTop = resolvedTopByCol[entry.columnIndex] ?: 0
                        key("vpop_${poppedModel.key}") {
                            VerticalSingleOrGroupCardBox(
                                item = poppedModel,
                                cardLeftEdgePx = cardLeftEdgePx.roundToInt(),
                                topPxProvider = { resolvedTop },
                                cardTotalWidthDp = cardTotalWidthDp,
                                bloom = entry.bloom,
                                signedOffset = entry.signedOffset,
                                ballisticAlphaProvider = { ballisticCardAlphaState.value },
                                onNodeClick = onNodeClick,
                                onNodeFocusToggle = onNodeFocusToggle,
                                onToggleComplete = onToggleComplete,
                                onOpenClusterByIndex = stableOpenCluster
                            )
                        }
                    }
                } else {
                    VerticalCardsLayer(
                        cardModels = cardModels,
                        cardTopsState = cardTopsState,
                        cardLeftEdgePx = cardLeftEdgePx.roundToInt(),
                        cardTotalWidthDp = cardTotalWidthDp,
                        onNodeClick = onNodeClick,
                        onNodeFocusToggle = onNodeFocusToggle,
                        onToggleComplete = onToggleComplete,
                        onOpenClusterByIndex = stableOpenCluster
                    )
                }
            }
        }

        // Velocity glide preview pill ONLY during extreme ballistic fling (> 2400dp/s)
        val flingPreview by remember(isBallisticFling, proximityPopOutCards, isScrubbingMiniMap, dateAnchors, timeColumns, stage.columnYsPx, today) {
            derivedStateOf {
                if (!isBallisticFling || !proximityPopOutCards || isScrubbingMiniMap) null
                else {
                    val fy = scrollState.value + viewportHeightPx * 0.40f
                    val ts = TimelineNavigationEngine.interpolateTimestampAtPos(fy, dateAnchors, nowMillis)
                    val d = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
                    val dateTxt = TimelineNavigationEngine.formatHeaderDateLabel(d, today)
                    val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(fy, stage.columnYsPx, 160f * densityPx)
                    val title = nearIdx?.let { timeColumns[it].nodes.firstOrNull()?.taskWithDetails?.task?.title }
                    dateTxt to title
                }
            }
        }
        val vTopHudClearanceDp = if (focusedTaskId != null) 46.dp else 8.dp
        VelocityGlidePreviewPill(
            visible = flingPreview != null,
            dateText = flingPreview?.first.orEmpty(),
            taskTitle = flingPreview?.second,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = vTopHudClearanceDp)
        )

        // Off-screen paired endpoint jump shortcut pill (clears floating Focus Pill & fling pill!)
        val activeTaskId = focusedTaskId ?: activePopColumnIndex?.let { idx ->
            timeColumns.getOrNull(idx)?.let {
                TimelineNavigationEngine.promoteFocusedInColumn(it.nodes, focusedTaskId).firstOrNull()?.taskWithDetails?.task?.id
            }
        }
        val offscreenEndpoint by remember(activeTaskId, viewportHeightPx, layout.spanArcs, stage.columnYsPx) {
            derivedStateOf {
                TimelineNavigationEngine.findOffscreenPairedEndpoint(
                    activeTaskId = activeTaskId,
                    spanArcs = layout.spanArcs,
                    nodes = layout.nodes,
                    mapPosPx = ::mapResolvedYForJump,
                    viewportStartPx = scrollState.value.toFloat(),
                    viewportEndPx = scrollState.value.toFloat() + viewportHeightPx,
                    zoneId = zoneId
                )
            }
        }
        AnimatedVisibility(
            visible = offscreenEndpoint != null && !isScrubbingMiniMap && flingPreview == null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(
                    if (offscreenEndpoint?.direction == OffscreenDirection.BEFORE) Alignment.TopCenter
                    else Alignment.BottomCenter
                )
                .padding(
                    top = if (offscreenEndpoint?.direction == OffscreenDirection.BEFORE) vTopHudClearanceDp else 0.dp,
                    bottom = if (offscreenEndpoint?.direction == OffscreenDirection.AFTER) 52.dp else 0.dp
                )
        ) {
            offscreenEndpoint?.let { ep ->
                OffscreenPairedEndpointPill(
                    endpoint = ep,
                    isVertical = true,
                    onJump = { onJumpToNode(ep.targetXDp, ep.taskId) }
                )
            }
        }

        // Right-edge Panoramic Mini-Map Scrubber (reads scrollState.value inside Canvas DrawScope -> 0 parent recompositions!)
        val miniMapMarkers = remember(timeColumns, stage.columnYsPx, stage.totalHeightPx, focusedTaskId, today) {
            val maxH = stage.totalHeightPx.coerceAtLeast(1f)
            timeColumns.mapIndexed { idx, col ->
                val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
                val task = lead.taskWithDetails.task
                val colorArgb = lead.taskWithDetails.category?.colorHex
                    ?: if (lead.nodeType == TimelineNodeType.START) 0xFF10B981L else 0xFFF43F5EL
                val dt = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId)
                MiniMapMarkerDot(
                    normalizedPos = (stage.columnYsPx[idx] / maxH).coerceIn(0f, 1f),
                    colorArgb = colorArgb,
                    isUrgent = !task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL),
                    isCompleted = task.isCompleted,
                    previewTitle = task.title,
                    previewTime = "${TimelineNavigationEngine.formatHeaderDateLabel(dt.toLocalDate(), today)} ${dt.format(clockFormatter)}"
                )
            }
        }
        val maxH = stage.totalHeightPx.coerceAtLeast(1f)
        TimelineMiniMapScrubber(
            isVertical = true,
            markers = miniMapMarkers,
            nowNormalizedPos = (stage.nowYPx / maxH).coerceIn(0f, 1f),
            viewportStartNormProvider = { (scrollState.value / maxH).coerceIn(0f, 1f) },
            viewportEndNormProvider = { ((scrollState.value + viewportHeightPx) / maxH).coerceIn(0f, 1f) },
            onScrubToNormalized = { norm ->
                val targetPx = (norm * maxH - viewportHeightPx * 0.40f)
                    .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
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
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.56f)
                .padding(end = 5.dp)
        )

        // Bottom One-Hand Prev/Next Steppers + Zoom Controls HUD (derivedStateOf -> 0 per-pixel outer recompositions!)
        val prevIdx by remember(stage.columnYsPx, viewportHeightPx, densityPx) {
            derivedStateOf {
                val fy = scrollState.value.toFloat() + viewportHeightPx * 0.40f
                TimelineNavigationEngine.findPrevColumnIndex(fy, stage.columnYsPx, deadzonePx = 18f * densityPx)
            }
        }
        val nextIdx by remember(stage.columnYsPx, viewportHeightPx, densityPx) {
            derivedStateOf {
                val fy = scrollState.value.toFloat() + viewportHeightPx * 0.40f
                TimelineNavigationEngine.findNextColumnIndex(fy, stage.columnYsPx, deadzonePx = 18f * densityPx)
            }
        }

        TimelineQuickStepperHud(
            canStepPrev = prevIdx != null,
            canStepNext = nextIdx != null,
            onStepPrev = {
                prevIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val targetPx = (stage.columnYsPx[idx] - viewportHeightPx * 0.40f)
                        .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                        .roundToInt()
                    pinnedPopColumnIndex = idx
                    pinnedPopAnchorScrollPx = targetPx.toFloat()
                    coroutineScope.launch { scrollState.animateScrollTo(targetPx) }
                }
            },
            onStepNext = {
                nextIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val targetPx = (stage.columnYsPx[idx] - viewportHeightPx * 0.40f)
                        .coerceIn(0f, (stage.totalHeightPx - viewportHeightPx).coerceAtLeast(0f))
                        .roundToInt()
                    pinnedPopColumnIndex = idx
                    pinnedPopAnchorScrollPx = targetPx.toFloat()
                    coroutineScope.launch { scrollState.animateScrollTo(targetPx) }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 8.dp)
        )

        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = V_MIN_ZOOM,
            maxZoom = V_MAX_ZOOM,
            onZoomOut = { animateVerticalZoomAnchored(zoomScale - 0.22f) },
            onResetZoom = { animateVerticalZoomAnchored(1f) },
            onZoomIn = { animateVerticalZoomAnchored(zoomScale + 0.22f) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 8.dp)
        )
    }
}

/**
 * Viewport-clipped linear interpolation from [DualSampledCurve] into reusable [targetPath]
 * with smooth midpoint quadratic Beziers (0 allocations, 0 trig per frame!).
 */
private fun fillMorphedVerticalPath(
    targetPath: Path,
    curve: DualSampledCurve,
    progress: Float,
    visStartY: Float,
    visEndY: Float
): Boolean {
    val range = curve.visibleIndexRange(visStartY, visEndY)
    if (range.isEmpty()) return false
    targetPath.reset()
    val first = range.first
    val last = range.last
    var prevY = curve.axisCoords[first]
    var prevX = curve.evalCrossAtIndex(first, progress)
    targetPath.moveTo(prevX, prevY)
    for (i in (first + 1)..last) {
        val y = curve.axisCoords[i]
        val x = curve.evalCrossAtIndex(i, progress)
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
private fun VerticalSingleOrGroupCardBox(
    item: VerticalColumnCardModel,
    cardLeftEdgePx: Int,
    topPxProvider: () -> Int,
    cardTotalWidthDp: Dp,
    bloom: Float,
    signedOffset: Float,
    ballisticAlphaProvider: () -> Float,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenClusterByIndex: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val smoothBloom by animateFloatAsState(
        targetValue = bloom.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "v_card_bloom"
    )
    val bloomMod = Modifier
        .zIndex(10f + smoothBloom * 10f)
        .offset { IntOffset(cardLeftEdgePx, topPxProvider()) }
        .width(cardTotalWidthDp)
        .graphicsLayer {
            val b = smoothBloom.coerceIn(0f, 1f)
            val s = 0.85f + 0.15f * b
            scaleX = s
            scaleY = s
            alpha = (b * ballisticAlphaProvider()).coerceIn(0f, 1f)
            translationX = (1f - b) * (-14f * density)
            translationY = signedOffset * (1f - b) * 12f * density
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
    when (item) {
        is VerticalColumnCardModel.Single -> {
            val m = item.data
            SleekVerticalNodeCard(
                model = m,
                onClick = { onNodeClick(m.taskId) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onNodeFocusToggle(m.taskId)
                },
                onToggleComplete = { onToggleComplete(m.taskId, m.isCompleted) },
                modifier = bloomMod.height(m.heightDp)
            )
        }
        is VerticalColumnCardModel.Group -> {
            val m = item.data
            VerticalSimultaneousGroupCard(
                model = m,
                onNodeClick = onNodeClick,
                onNodeFocusToggle = onNodeFocusToggle,
                onToggleComplete = onToggleComplete,
                onOpenAll = { onOpenClusterByIndex(m.columnIndex) },
                modifier = bloomMod.height(m.heightDp)
            )
        }
    }
}

@Composable
private fun VerticalCardsLayer(
    cardModels: List<VerticalColumnCardModel>,
    cardTopsState: State<IntArray>,
    cardLeftEdgePx: Int,
    cardTotalWidthDp: Dp,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenClusterByIndex: (Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    cardModels.forEach { item ->
        key(item.key) {
            when (item) {
                is VerticalColumnCardModel.Single -> {
                    val m = item.data
                    val onClick = remember(m.taskId, onNodeClick) { { onNodeClick(m.taskId) } }
                    val onLongClick = remember(m.taskId, onNodeFocusToggle, haptic) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNodeFocusToggle(m.taskId)
                        }
                    }
                    val onToggle = remember(m.taskId, m.isCompleted, onToggleComplete) {
                        { onToggleComplete(m.taskId, m.isCompleted) }
                    }
                    SleekVerticalNodeCard(
                        model = m,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onToggleComplete = onToggle,
                        modifier = Modifier
                            .offset {
                                val tops = cardTopsState.value
                                val y = if (m.columnIndex in tops.indices) tops[m.columnIndex] else 0
                                IntOffset(cardLeftEdgePx, y)
                            }
                            .width(cardTotalWidthDp)
                            .height(m.heightDp)
                    )
                }
                is VerticalColumnCardModel.Group -> {
                    val m = item.data
                    val onOpenAll = remember(m.columnIndex, onOpenClusterByIndex) {
                        { onOpenClusterByIndex(m.columnIndex) }
                    }
                    VerticalSimultaneousGroupCard(
                        model = m,
                        onNodeClick = onNodeClick,
                        onNodeFocusToggle = onNodeFocusToggle,
                        onToggleComplete = onToggleComplete,
                        onOpenAll = onOpenAll,
                        modifier = Modifier
                            .offset {
                                val tops = cardTopsState.value
                                val y = if (m.columnIndex in tops.indices) tops[m.columnIndex] else 0
                                IntOffset(cardLeftEdgePx, y)
                            }
                            .width(cardTotalWidthDp)
                            .height(m.heightDp)
                    )
                }
            }
        }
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
            Text(text = label, style = textStyle, color = accentColor, maxLines = 1, softWrap = false)
        }
    }
}

private fun computeVerticalBridgeTurnoutDeltas(
    bridge: ResolvedVerticalBridge,
    horizonArchFactor: Float,
    laneStepPx: Float,
    baseWaveX: (Float) -> Float
): Pair<Float, Float> {
    if (bridge.ey - bridge.sy <= 2f) return 0f to 0f
    if (horizonArchFactor >= 0.9995f && !bridge.isDemotedToTrack) return 0f to 0f
    val baseStartX = baseWaveX(bridge.sy)
    val baseEndX = baseWaveX(bridge.ey)
    val anchorStartX = if (!bridge.isDemotedToTrack) baseStartX * (1f - horizonArchFactor) + bridge.sx * horizonArchFactor else baseStartX
    val anchorEndX = if (!bridge.isDemotedToTrack) baseEndX * (1f - horizonArchFactor) + bridge.ex * horizonArchFactor else baseEndX
    val startDelta = StarBridgeGeometry.evalVerticalBridgeX(bridge, bridge.sy, horizonArchFactor, laneStepPx, baseWaveX) - anchorStartX
    val endDelta = StarBridgeGeometry.evalVerticalBridgeX(bridge, bridge.ey, horizonArchFactor, laneStepPx, baseWaveX) - anchorEndX
    return startDelta to endDelta
}

private fun evalVisualVerticalBridgeX(
    bridge: ResolvedVerticalBridge,
    y: Float,
    horizonArchFactor: Float,
    laneStepPx: Float,
    turnoutLenPx: Float,
    startDelta: Float,
    endDelta: Float,
    baseWaveX: (Float) -> Float
): Float {
    val rawX = StarBridgeGeometry.evalVerticalBridgeX(bridge, y, horizonArchFactor, laneStepPx, baseWaveX)
    val span = bridge.ey - bridge.sy
    if (span <= 2f || (abs(startDelta) <= 0.5f && abs(endDelta) <= 0.5f)) return rawX
    val joinLen = min(turnoutLenPx, span * 0.22f).coerceAtLeast(1f)
    val dyStart = y - bridge.sy
    if (dyStart < joinLen && abs(startDelta) > 0.5f) {
        val u = (dyStart / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawX - startDelta * (1f - blend)
    }
    val dyEnd = bridge.ey - y
    if (dyEnd < joinLen && abs(endDelta) > 0.5f) {
        val u = (dyEnd / joinLen).coerceIn(0f, 1f)
        val blend = u * u * u * (u * (u * 6f - 15f) + 10f)
        return rawX - endDelta * (1f - blend)
    }
    return rawX
}

private fun DrawScope.drawVNowCometHead(
    center: Offset,
    categoryColor: Color,
    nowBeaconColor: Color,
    pulseProgress: Float
) {
    val haloRadius = (6.5.dp + 3.dp * pulseProgress).toPx()
    drawCircle(color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.36f), radius = haloRadius, center = center)
    drawCircle(color = categoryColor.copy(alpha = 0.44f), radius = 5.2.dp.toPx(), center = center)
    drawCircle(color = lerp(categoryColor, nowBeaconColor, 0.35f), radius = 3.5.dp.toPx(), center = center)
    drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = center)
}

private fun DrawScope.drawVerticalSimultaneousCapsuleStatic(
    column: TimeColumnLayout,
    center: Offset,
    focusedTaskId: Long?,
    isHighlighted: Boolean,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val anyFocused = isHighlighted || (focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId })
    val allDimmed = column.nodes.all { it.isDimmed } || (focusedTaskId != null && !anyFocused)
    val alpha = if (allDimmed) 0.22f else 1f
    val isThreePlus = column.nodes.size >= 3
    val halfW = (if (isThreePlus) 10.5.dp else 10.dp).toPx()
    val halfH = (if (isThreePlus) 19.5.dp else 15.dp).toPx()
    val poleOffset = (if (isThreePlus) 11.5.dp else 7.dp).toPx()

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
    if (isThreePlus && countLayout != null) {
        drawText(countLayout, topLeft = Offset(center.x - countLayout.size.width * 0.5f, center.y - countLayout.size.height * 0.5f), alpha = alpha)
    } else {
        drawLine(waveColors.subtleGuideLine.copy(alpha = 0.55f * alpha), Offset(center.x, center.y - poleOffset), Offset(center.x, center.y + poleOffset), strokeWidth = 1.1.dp.toPx())
    }
    listOf(column.nodes[0] to (center.y - poleOffset), column.nodes[1] to (center.y + poleOffset)).forEach { (n, py) ->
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
            drawPath(fillVDiamondPath(scratchPath, c, 5.dp.toPx()), color = core.copy(alpha = alpha))
            drawPath(fillVDiamondPath(scratchPath, c, 1.6.dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawVerticalSculptedNodeStatic(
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
            drawCircle(
                brush = Brush.radialGradient(listOf(coreColor.copy(alpha = 0.26f * alpha), Color.Transparent), center = center, radius = 16.dp.toPx()),
                radius = 16.dp.toPx(),
                center = center
            )
            val outerR = if (isFocused) 11.dp.toPx() else 8.8.dp.toPx()
            val innerR = if (isFocused) 8.dp.toPx() else 6.4.dp.toPx()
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
            val tri = 2.6.dp.toPx()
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
                brush = Brush.radialGradient(listOf(coreColor.copy(alpha = 0.28f * alpha), Color.Transparent), center = center, radius = 18.dp.toPx()),
                radius = 18.dp.toPx(),
                center = center
            )
            val outerHalf = if (isFocused) 12.dp.toPx() else 10.dp.toPx()
            val innerHalf = if (isFocused) 8.6.dp.toPx() else 7.2.dp.toPx()
            drawPath(fillVDiamondPath(scratchPath, center, outerHalf), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(fillVDiamondPath(scratchPath, center, outerHalf), color = categoryColor.copy(alpha = 0.90f * alpha), style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))
            drawPath(
                fillVDiamondPath(scratchPath, center, innerHalf),
                brush = Brush.linearGradient(listOf(coreColor.copy(alpha = alpha), coreColor.copy(alpha = 0.78f * alpha)), start = Offset(center.x, center.y - innerHalf), end = Offset(center.x, center.y + innerHalf))
            )
            drawPath(fillVDiamondPath(scratchPath, center, 2.2.dp.toPx()), color = Color.White.copy(alpha = alpha))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VerticalSimultaneousGroupCard(
    model: VerticalGroupCardModel,
    onNodeClick: (Long) -> Unit,
    onNodeFocusToggle: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val surfaceFill = lerp(waveColors.cardSurface, waveColors.waveBaseStart, 0.035f).copy(alpha = 0.96f)
    val borderColor = if (model.anyFocused) MaterialTheme.colorScheme.primary.copy(alpha = 0.82f) else waveColors.cardBorder.copy(alpha = 0.82f)
    val topSheenColor = Color.White.copy(alpha = 0.06f)

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (model.allDimmed) 0.28f else 1f }
            .drawWithCache {
                val radius = 22.dp.toPx().coerceAtMost(size.height * 0.34f)
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (model.anyFocused) 1.35.dp.toPx() else 0.9.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.35f)
                val anchorDotR = 2.dp.toPx()
                val dockY = size.height * 0.5f
                onDrawBehind {
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(brush = innerSheen, topLeft = Offset(innerInset, innerInset), size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f), cornerRadius = innerCorner)
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = waveColors.waveBaseStart.copy(alpha = 0.78f), radius = anchorDotR, center = Offset(0f, dockY))
                }
            }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(model.clockOnly, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp), fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)) {
                        Text("同时刻 · ${model.totalNodeCount}项", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
                if (model.totalNodeCount > model.rows.size) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable(onClick = onOpenAll)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    ) {
                        Text("全部 ${model.totalNodeCount} 项 ›", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1, softWrap = false)
                    }
                }
            }

            model.rows.forEachIndexed { idx, row ->
                if (idx > 0) HorizontalDivider(color = waveColors.cardBorder.copy(alpha = 0.45f), thickness = 0.6.dp)
                val catColor = Color(row.categoryColorArgb)
                val typeAccent = if (row.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .alpha(if (row.isDimmed) 0.35f else if (row.isCompleted) 0.62f else 1f)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onNodeClick(row.taskId) },
                            onLongClick = { onNodeFocusToggle(row.taskId) }
                        )
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Canvas(modifier = Modifier.size(5.5.dp)) {
                                if (row.isStart) drawCircle(color = typeAccent)
                                else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                            }
                            Text(row.shortTypeLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), fontWeight = FontWeight.Bold, color = typeAccent)
                            Text(row.title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (row.isCompleted) TextDecoration.LineThrough else TextDecoration.None, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(row.countdownText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (row.categoryName != null) Text(row.categoryName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), color = catColor.copy(alpha = 0.85f), maxLines = 1)
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(if (row.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.08f))
                            .clickable { onToggleComplete(row.taskId, row.isCompleted) }
                    ) {
                        if (row.isCompleted) {
                            Icon(Icons.Rounded.Check, contentDescription = "已完成", tint = Color.White, modifier = Modifier.size(11.dp))
                        } else {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val sw = 1.3.dp.toPx()
                                val inset = sw * 0.5f + 0.5.dp.toPx()
                                drawArc(catColor.copy(alpha = 0.50f), 0f, 360f, false, Offset(inset, inset), Size(size.width - inset * 2f, size.height - inset * 2f), style = Stroke(width = sw))
                                drawCircle(typeAccent.copy(alpha = 0.52f), 2.dp.toPx(), center)
                            }
                        }
                    }
                }
            }

            if (model.totalNodeCount > model.rows.size) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable(onClick = onOpenAll)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "还有 ${model.totalNodeCount - model.rows.size} 个同时刻节点 · 点击查看全部",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SleekVerticalNodeCard(
    model: VerticalSingleCardModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val categoryColor = Color(model.categoryColorArgb)
    val typeAccent = if (model.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isFocused = model.isFocused
    val isCompactTier = model.tier == VerticalCardTier.COMPACT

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
            isFocused -> 1.02f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "v_pebble_scale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = when {
            model.isDimmed -> 0.24f
            model.isCompleted -> 0.64f
            else -> 1f
        },
        animationSpec = tween(180),
        label = "v_pebble_alpha"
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
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.45f)
                val dockY = size.height * 0.5f
                val anchorDotR = 2.dp.toPx()
                onDrawBehind {
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(brush = innerSheen, topLeft = Offset(innerInset, innerInset), size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f), cornerRadius = innerCorner)
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = typeAccent.copy(alpha = 0.78f), radius = anchorDotR, center = Offset(0f, dockY))
                }
            }
            .combinedClickable(interactionSource = interactionSource, indication = null, onClick = onClick, onLongClick = onLongClick)
            .padding(start = 14.dp, end = 10.dp, top = if (isCompactTier) 6.dp else 8.dp, bottom = if (isCompactTier) 6.dp else 8.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Canvas(modifier = Modifier.size(5.5.dp)) {
                        if (model.isStart) drawCircle(color = typeAccent)
                        else drawPath(path = vDiamondPath(center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(model.timeClockOnly, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontSize = if (isCompactTier) 10.5.sp else 11.5.sp, lineHeight = 13.sp), fontWeight = FontWeight.SemiBold, color = typeAccent)
                    Text(model.shortTypeLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp), color = typeAccent.copy(alpha = 0.72f), fontWeight = FontWeight.Medium)
                    if (model.isPaired) {
                        Icon(Icons.Rounded.Link, contentDescription = "起止相连", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(10.5.dp))
                    }
                }
                Text(model.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = if (isCompactTier) 12.sp else 13.sp, lineHeight = 16.sp), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textDecoration = if (model.isCompleted) TextDecoration.LineThrough else TextDecoration.None)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(model.countdownText, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), fontWeight = if (model.urgency == TaskUrgency.OVERDUE || model.urgency == TaskUrgency.CRITICAL) FontWeight.SemiBold else FontWeight.Normal, color = urgencyColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (model.categoryName != null) {
                        Box(modifier = Modifier.size(3.8.dp).clip(CircleShape).background(categoryColor.copy(alpha = 0.78f)))
                        Text(model.categoryName, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f), maxLines = 1, softWrap = false)
                    }
                }
            }
            VerticalCircularCardMedallion(
                isCompleted = model.isCompleted,
                completedSubtasks = model.completedSubtasks,
                totalSubtasks = model.totalSubtasks,
                categoryColor = categoryColor,
                typeAccent = typeAccent,
                completedColor = waveColors.startNodeColor,
                sizeDp = if (isCompactTier) 26.dp else 29.dp,
                onClick = onToggleComplete
            )
        }
    }
}

@Composable
private fun VerticalCircularCardMedallion(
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
        label = "v_medallion_fill"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(sizeDp).clip(CircleShape).background(fillColor).clickable(onClick = onClick)
    ) {
        if (isCompleted) {
            Icon(Icons.Rounded.Check, contentDescription = "已完成", tint = Color.White, modifier = Modifier.size(sizeDp * 0.54f))
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 1.7.dp.toPx()
                val inset = strokeW * 0.5f + 0.5.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                if (hasSubtasks) {
                    drawArc(categoryColor.copy(alpha = 0.22f), 0f, 360f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                    if (progress > 0f) {
                        drawArc(categoryColor.copy(alpha = 0.90f), -90f, 360f * progress, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                } else {
                    drawArc(categoryColor.copy(alpha = 0.44f), 0f, 360f, false, topLeft, arcSize, style = Stroke(1.35.dp.toPx()))
                    drawCircle(typeAccent.copy(alpha = 0.55f), 2.3.dp.toPx(), center)
                }
            }
        }
    }
}
