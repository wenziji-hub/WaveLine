package com.waveline.timeline.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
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
import com.waveline.timeline.domain.layout.Camera3DPreset
import com.waveline.timeline.domain.layout.Camera3DProjection
import com.waveline.timeline.domain.layout.Camera3DState
import com.waveline.timeline.domain.layout.ProjectedPoint
import com.waveline.timeline.domain.layout.ResolvedScreenCard3D
import com.waveline.timeline.domain.layout.Spatial3DBridgeSpec
import com.waveline.timeline.domain.layout.Spatial3DEngine
import com.waveline.timeline.domain.layout.Vec3
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val S3D_MIN_ZOOM = 0.58f
private const val S3D_MAX_ZOOM = 1.85f
private const val S3D_MIN_PITCH = 13f
private const val S3D_MAX_PITCH = 68f
private const val S3D_MAX_YAW = 44f

@Immutable
private data class Spatial3DCardUiModel(
    val nodeKey: String,
    val taskId: Long,
    val columnIndex: Int,
    val title: String,
    val timeClockOnly: String,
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
    val isFocused: Boolean
)

private data class StarDustParticle(
    val nx: Float,
    val ny: Float,
    val depth: Float,
    val radiusDp: Float,
    val alpha: Float
)

private data class ProjectedBridgeSample(
    val spec: Spatial3DBridgeSpec,
    val centerCamZ: Float,
    val pts: List<ProjectedPoint>
)

/**
 * WaveLine v7.0.0 — 120fps True 3D Perspective Galaxy Runway Timeline.
 *
 * - Real right-handed 3D camera projection with exact near-plane clipping & depth-sorted rendering.
 * - Multi-target Star Bridges fan across 5 3D azimuthal sky planes (-55, -31, 0, +31, +55 deg)
 *   with glossy floor reflections and <= 2 inner layers per fan plane.
 * - Long-span tasks glide along elevated outer 3D orbital rails (ZERO crossing with regular Star Bridges).
 * - Floating holographic pebble-capsule cards dock on left/right 3D wings with strict zero-overlap resolution.
 * - 1-finger vertical = inertial time flight along +Z; 1-finger horizontal = free 3D yaw orbit;
 *   2-finger pinch = zoom; 2-finger vertical = pitch tilt; 3 one-tap camera presets (斜视 / 穿越 / 俯视).
 */
@Composable
fun Spatial3DTimelineView(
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
    val densityPx = density.density
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    // Smooth curve-style morphing in 3D space (supports all 5 styles!)
    var previousStyle by remember { mutableStateOf(curveStyle) }
    var activeStyle by remember { mutableStateOf(curveStyle) }
    val styleMorphAnim = remember { Animatable(1f) }
    LaunchedEffect(curveStyle) {
        if (curveStyle != activeStyle) {
            previousStyle = activeStyle
            activeStyle = curveStyle
            styleMorphAnim.snapTo(0f)
            styleMorphAnim.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
    }
    val morphProgress = styleMorphAnim.value

    // Ambient luminous animations (60–120fps GPU-friendly infinite clock)
    val infiniteTransition = rememberInfiniteTransition(label = "spatial3d_ambient")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "s3d_pulse"
    )
    val flowPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "s3d_flow"
    )

    // Precompute world-space Z geometry whenever layout changes (ZERO allocation on camera pan/orbit!)
    val timeColumns = remember(layout) {
        layout.timeColumns.ifEmpty {
            layout.nodes.mapIndexed { idx, n -> TimeColumnLayout(idx, n.timestampMillis, n.xDp, listOf(n)) }
        }
    }
    val columnZs = remember(timeColumns, layout.startOffsetDp) {
        timeColumns.map { Spatial3DEngine.mapLayoutXToWorldZ(it.xDp, layout.startOffsetDp) }
    }
    val nowZ = remember(layout.nowXDp, layout.startOffsetDp) {
        Spatial3DEngine.mapLayoutXToWorldZ(layout.nowXDp, layout.startOffsetDp)
    }
    val startZ = 0f
    val halfWaveZ = layout.halfWaveLengthDp * Spatial3DEngine.WORLD_Z_PER_LAYOUT_DP
    val minWorldZ = remember(columnZs, nowZ) {
        min(columnZs.firstOrNull() ?: 0f, nowZ) - 180f
    }
    val maxWorldZ = remember(columnZs, nowZ) {
        max(columnZs.lastOrNull() ?: 0f, nowZ) + 220f
    }

    val spatialBridges = remember(layout.spanArcs, layout.startOffsetDp, nowMillis / 60_000L, focusedTaskId) {
        Spatial3DEngine.buildSpatial3DBridges(
            spanArcs = layout.spanArcs,
            startOffsetDp = layout.startOffsetDp,
            nowMillis = nowMillis,
            focusedTaskId = focusedTaskId
        )
    }

    // 3D Camera State (Animatable-backed for butter-smooth inertial fling & preset swoops!)
    var activePreset by remember { mutableStateOf(Camera3DPreset.GOLDEN) }
    val focusZAnim = remember { Animatable(nowZ) }
    val yawAnim = remember { Animatable(Camera3DPreset.GOLDEN.yawDeg) }
    val pitchAnim = remember { Animatable(Camera3DPreset.GOLDEN.pitchDeg) }
    val distanceAnim = remember { Animatable(Camera3DPreset.GOLDEN.distance) }
    val lookAheadAnim = remember { Animatable(Camera3DPreset.GOLDEN.lookAheadZ) }
    val fovAnim = remember { Animatable(Camera3DPreset.GOLDEN.fovFactor) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var cameraFlyJob by remember { mutableStateOf<Job?>(null) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    fun flyToPreset(preset: Camera3DPreset) {
        activePreset = preset
        cameraFlyJob?.cancel()
        cameraFlyJob = coroutineScope.launch {
            val spec = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            launch { yawAnim.animateTo(preset.yawDeg, spec) }
            launch { pitchAnim.animateTo(preset.pitchDeg, spec) }
            launch { distanceAnim.animateTo(preset.distance, spec) }
            launch { lookAheadAnim.animateTo(preset.lookAheadZ, spec) }
            launch { fovAnim.animateTo(preset.fovFactor, spec) }
        }
    }

    fun flyToWorldZ(targetZ: Float) {
        val clamped = targetZ.coerceIn(minWorldZ, maxWorldZ)
        flingJob?.cancel()
        flingJob = coroutineScope.launch {
            focusZAnim.animateTo(
                targetValue = clamped,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    // Initial snap to NOW
    LaunchedEffect(layout.nodes.isNotEmpty(), nowZ) {
        if (!hasInitializedCamera && layout.nodes.isNotEmpty()) {
            hasInitializedCamera = true
            focusZAnim.snapTo(nowZ.coerceIn(minWorldZ, maxWorldZ))
        }
    }
    LaunchedEffect(scrollToNowSignal, nowZ) {
        scrollToNowSignal.collect { flyToWorldZ(nowZ) }
    }
    LaunchedEffect(scrollToXSignal, layout.startOffsetDp) {
        scrollToXSignal.collect { targetXDp ->
            flyToWorldZ(Spatial3DEngine.mapLayoutXToWorldZ(targetXDp, layout.startOffsetDp))
        }
    }
    // Auto-frame focused task smoothly when user focuses a Star Bridge or node!
    LaunchedEffect(focusedTaskId) {
        val fid = focusedTaskId ?: return@LaunchedEffect
        val bridge = spatialBridges.firstOrNull { it.arc.taskId == fid }
        if (bridge != null) {
            val target = if (bridge.isLongOuterRail) bridge.zStart else (bridge.zStart + bridge.zEnd) * 0.5f - 60f
            flyToWorldZ(target)
        } else {
            val node = layout.nodes.firstOrNull { it.taskWithDetails.task.id == fid }
            if (node != null) {
                flyToWorldZ(Spatial3DEngine.mapLayoutXToWorldZ(node.xDp, layout.startOffsetDp) - 40f)
            }
        }
    }

    // Deterministic cosmic starfield particles
    val starField = remember {
        List(58) { i ->
            val seed1 = sin(i * 12.9898 + 4.1414) * 43758.5453
            val seed2 = sin(i * 78.233 + 1.618) * 19283.719
            val seed3 = sin(i * 39.425 + 9.21) * 8491.32
            val fx = (seed1 - kotlin.math.floor(seed1)).toFloat()
            val fy = (seed2 - kotlin.math.floor(seed2)).toFloat() * 0.72f
            val fz = (seed3 - kotlin.math.floor(seed3)).toFloat()
            StarDustParticle(
                nx = fx,
                ny = fy,
                depth = 0.25f + fz * 0.75f,
                radiusDp = 0.8f + fz * 1.4f,
                alpha = 0.16f + fz * 0.42f
            )
        }
    }

    val nowMinuteBucket = nowMillis / 60_000L
    val zoneId = remember { ZoneId.systemDefault() }
    val clockFormatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
    val nowClockText = remember(nowMinuteBucket) {
        Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFormatter)
    }

    // Premeasured tiny text labels (cluster counts, day gates, NOW badge)
    val countTextStyle = remember(waveColors.waveBaseStart) {
        TextStyle(
            fontSize = 8.5.sp,
            lineHeight = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            color = waveColors.waveBaseStart
        )
    }
    val dayTextStyle = remember {
        TextStyle(fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold)
    }
    val nowTextStyle = remember {
        TextStyle(fontSize = 9.5.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
    val clusterCountLayouts = remember(timeColumns, countTextStyle, textMeasurer) {
        val map = HashMap<Int, TextLayoutResult>()
        timeColumns.forEach { col ->
            if (col.nodes.size >= 3 && !map.containsKey(col.nodes.size)) {
                map[col.nodes.size] = textMeasurer.measure("${col.nodes.size}", countTextStyle)
            }
        }
        map
    }
    val dayLayouts = remember(layout.dayMarkers, dayTextStyle, textMeasurer) {
        layout.dayMarkers.map { m -> m to textMeasurer.measure(m.label, dayTextStyle) }
    }
    val nowBadgeLayout = remember(nowClockText, nowTextStyle, textMeasurer) {
        textMeasurer.measure("此刻 $nowClockText", nowTextStyle)
    }

    // Build @Immutable card UI models (NO camera dependency -> 0 recomposition waste!)
    val cardUiModels = remember(layout.nodes, nowMinuteBucket, focusedTaskId) {
        layout.nodes.associate { node ->
            val task = node.taskWithDetails.task
            val cat = node.taskWithDetails.category
            val clock = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).format(clockFormatter)
            val countdown = UrgencyCalculator.formatCountdown(
                targetMillis = node.timestampMillis,
                nowMillis = nowMillis,
                nodeType = node.nodeType,
                isCompleted = task.isCompleted
            )
            node.nodeKey to Spatial3DCardUiModel(
                nodeKey = node.nodeKey,
                taskId = task.id,
                columnIndex = node.columnIndex,
                title = task.title,
                timeClockOnly = clock,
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
                isFocused = focusedTaskId == task.id
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(320f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(320f)
        val isCompactLandscape = maxHeight < 360.dp

        val baseCardWidthDp = if (isCompactLandscape) 142.dp else 154.dp
        val baseCardHeightDp = if (isCompactLandscape) 56.dp else 64.dp
        val baseCardWidthPx = with(density) { baseCardWidthDp.toPx() }
        val baseCardHeightPx = with(density) { baseCardHeightDp.toPx() }

        val cameraState = Camera3DState(
            focusZ = focusZAnim.value,
            yawDeg = yawAnim.value,
            pitchDeg = pitchAnim.value,
            distance = distanceAnim.value,
            lookAheadZ = lookAheadAnim.value,
            fovFactor = fovAnim.value,
            zoomScale = zoomScale
        )
        val camera = Camera3DProjection(
            state = cameraState,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx
        )

        fun evalSpine(z: Float): Vec3 = Spatial3DEngine.evalWorldSpine(
            z = z,
            columnZs = columnZs,
            startZ = startZ,
            halfWaveZ = halfWaveZ,
            fromStyle = previousStyle,
            toStyle = activeStyle,
            morphProgress = morphProgress
        )

        // Precompute column 3D world positions & card anchors for current style morph
        val cardAnchors = remember(timeColumns, columnZs, previousStyle, activeStyle, morphProgress) {
            Spatial3DEngine.buildCardAnchors3D(
                timeColumns = timeColumns,
                columnZs = columnZs,
                evalSpine = ::evalSpine
            )
        }

        // Resolve strictly non-overlapping 3D floating screen cards for current camera view
        val topCardBoundPx = (if (isCompactLandscape) 8f else 14f) * densityPx
        val bottomCardBoundPx = viewportHeightPx - (if (isCompactLandscape) 48f else 66f) * densityPx
        val resolvedCards = Spatial3DEngine.resolveScreenCardPositions3D(
            anchors = cardAnchors,
            camera = camera,
            baseCardWidthPx = baseCardWidthPx,
            baseCardHeightPx = baseCardHeightPx,
            topBoundPx = topCardBoundPx,
            bottomBoundPx = bottomCardBoundPx,
            sidePadPx = 10f * densityPx,
            minGapPx = 7f * densityPx,
            focusedTaskId = focusedTaskId,
            maxVisibleCards = if (isCompactLandscape) 10 else 13
        )

        // Project 3D nodes & bridges once per frame for both Canvas drawing and accurate tap/long-press hit-testing!
        val projectedColNodes = timeColumns.indices.map { idx ->
            val z = columnZs[idx]
            val sp = evalSpine(z)
            Triple(timeColumns[idx], sp, camera.project(sp))
        }

        val projectedBridgesForHit = remember(
            spatialBridges, cameraState, viewportWidthPx, viewportHeightPx, previousStyle, activeStyle, morphProgress
        ) {
            val zVisibleMin = cameraState.focusZ - 520f
            val zVisibleMax = cameraState.focusZ + 2250f
            spatialBridges.mapNotNull { spec ->
                if (spec.zEnd < zVisibleMin || spec.zStart > zVisibleMax) return@mapNotNull null
                val midZ = if (spec.isLongOuterRail) spec.zStart + 50f else (spec.zStart + spec.zEnd) * 0.5f
                val midWorld = if (spec.isLongOuterRail) {
                    Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, isStart = true, frac = 0.7f, tailLenZ = 110f, evalSpine = ::evalSpine)
                } else {
                    Spatial3DEngine.evalSpatial3DBridgePoint(spec, 0.5f, ::evalSpine)
                }
                val midCamZ = camera.toCameraSpace(midWorld).z
                val pts = if (spec.isLongOuterRail) {
                    val tailZ = min(115f, (spec.zEnd - spec.zStart) * 0.28f).coerceAtLeast(42f)
                    val launchPts = (0..10).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, true, k / 10f, tailZ, ::evalSpine))
                        if (p.visible) p else null
                    }
                    val landPts = (0..10).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, false, k / 10f, tailZ, ::evalSpine))
                        if (p.visible) p else null
                    }
                    launchPts + landPts
                } else {
                    (0..22).mapNotNull { k ->
                        val p = camera.project(Spatial3DEngine.evalSpatial3DBridgePoint(spec, k / 22f, ::evalSpine))
                        if (p.visible) p else null
                    }
                }
                ProjectedBridgeSample(spec, midCamZ, pts)
            }.sortedWith(
                compareByDescending<ProjectedBridgeSample> {
                    if (focusedTaskId == it.spec.arc.taskId) -999_999f else it.centerCamZ
                }
            )
        }

        val latestProjectedCols by rememberUpdatedState(projectedColNodes)
        val latestProjectedBridges by rememberUpdatedState(projectedBridgesForHit)
        val latestFocusedId by rememberUpdatedState(focusedTaskId)
        val latestOnNodeClick by rememberUpdatedState(onNodeClick)
        val latestOnFocusToggle by rememberUpdatedState(onNodeFocusToggle)
        val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)
        val latestMinZ by rememberUpdatedState(minWorldZ)
        val latestMaxZ by rememberUpdatedState(maxWorldZ)
        val latestZoom by rememberUpdatedState(zoomScale)
        val scratchPath = remember { Path() }
        val isDarkCanvas = waveColors.canvasBackgroundTop.luminance() < 0.45f

        // 1. 3D GALAXY RUNWAY VECTOR CANVAS + UNIFIED 3D TOUCH GESTURES
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Multi-touch 3D navigation: 1-finger vertical = inertial +Z flight, 1-finger horizontal = 3D yaw orbit,
                // 2-finger pinch = zoom, 2-finger vertical = 3D pitch tilt!
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        cameraFlyJob?.cancel()
                        var lastTimeMs = System.nanoTime() / 1_000_000L
                        var velZ = 0f
                        var movedVertically = false
                        var wasMultiTouch = false
                        var dragStarted = false
                        var accumX = 0f
                        var accumY = 0f
                        val touchSlop = viewConfiguration.touchSlop

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount == 0) break

                            val nowMs = System.nanoTime() / 1_000_000L
                            val dtSec = ((nowMs - lastTimeMs).coerceAtLeast(1L)) / 1000f
                            lastTimeMs = nowMs

                            if (pressedCount >= 2) {
                                wasMultiTouch = true
                                dragStarted = true
                                val zoomChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (abs(zoomChange - 1f) > 0.002f) {
                                    zoomScale = (latestZoom * zoomChange).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM)
                                }
                                if (abs(pan.y) > 0.4f) {
                                    val nextPitch = (pitchAnim.value + pan.y * 0.14f).coerceIn(S3D_MIN_PITCH, S3D_MAX_PITCH)
                                    coroutineScope.launch { pitchAnim.snapTo(nextPitch) }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!wasMultiTouch) {
                                val pan = event.calculatePan()
                                if (!dragStarted) {
                                    accumX += pan.x
                                    accumY += pan.y
                                    if (hypot(accumX, accumY) > touchSlop) {
                                        dragStarted = true
                                    }
                                }
                                if (dragStarted && (abs(pan.x) > 0.3f || abs(pan.y) > 0.3f)) {
                                    val travelFactor = (1.35f / latestZoom.coerceAtLeast(0.6f))
                                    // Swipe UP (-pan.y) advances forward into the future (+Z)!
                                    val dz = -pan.y * travelFactor
                                    if (abs(pan.y) >= abs(pan.x) * 0.45f) {
                                        movedVertically = true
                                        val nextZ = (focusZAnim.value + dz).coerceIn(latestMinZ, latestMaxZ)
                                        coroutineScope.launch { focusZAnim.snapTo(nextZ) }
                                        val instVel = (dz / dtSec).coerceIn(-3800f, 3800f)
                                        velZ = velZ * 0.45f + instVel * 0.55f
                                    }
                                    if (abs(pan.x) >= abs(pan.y) * 0.35f) {
                                        val nextYaw = (yawAnim.value + pan.x * 0.14f).coerceIn(-S3D_MAX_YAW, S3D_MAX_YAW)
                                        coroutineScope.launch { yawAnim.snapTo(nextYaw) }
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Inertial momentum glide along the 3D galaxy highway on finger release!
                        if (movedVertically && !wasMultiTouch && abs(velZ) > 90f) {
                            flingJob?.cancel()
                            flingJob = coroutineScope.launch {
                                focusZAnim.updateBounds(lowerBound = latestMinZ, upperBound = latestMaxZ)
                                focusZAnim.animateDecay(
                                    initialVelocity = velZ,
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.6f)
                                )
                                focusZAnim.updateBounds(lowerBound = null, upperBound = null)
                            }
                        }
                    }
                }
                // Tap & Long-Press hit-testing on 3D nodes & 3D Star Bridges
                .pointerInput(Unit) {
                    fun findHitBridgeTaskId(pt: Offset, tolPx: Float): Long? {
                        var bestId: Long? = null
                        var bestDist = tolPx
                        // Search foreground-first (reverse of painter's order)
                        for (entry in latestProjectedBridges.asReversed()) {
                            val list = entry.pts
                            for (k in 0 until list.lastIndex) {
                                val a = list[k]
                                val b = list[k + 1]
                                val d = pointToSegmentDist(pt.x, pt.y, a.screenX, a.screenY, b.screenX, b.screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestId = entry.spec.arc.taskId
                                }
                            }
                        }
                        return bestId
                    }

                    detectTapGestures(
                        onLongPress = { pressOffset ->
                            val hitR = 30.dp.toPx()
                            var bestCol: TimeColumnLayout? = null
                            var bestDist = hitR
                            for ((col, _, proj) in latestProjectedCols) {
                                if (!proj.visible) continue
                                val d = hypot(pressOffset.x - proj.screenX, pressOffset.y - proj.screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestCol = col
                                }
                            }
                            if (bestCol != null) {
                                val target = bestCol.nodes.firstOrNull { it.isPaired } ?: bestCol.nodes.first()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnFocusToggle(target.taskWithDetails.task.id)
                                return@detectTapGestures
                            }
                            val hitBridge = findHitBridgeTaskId(pressOffset, 18.dp.toPx())
                            if (hitBridge != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnFocusToggle(hitBridge)
                            }
                        },
                        onTap = { tapOffset ->
                            val hitR = 26.dp.toPx()
                            var bestCol: TimeColumnLayout? = null
                            var bestDist = hitR
                            for ((col, _, proj) in latestProjectedCols) {
                                if (!proj.visible) continue
                                val d = hypot(tapOffset.x - proj.screenX, tapOffset.y - proj.screenY)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestCol = col
                                }
                            }
                            if (bestCol != null) {
                                if (bestCol.nodes.size >= 2) {
                                    latestOnOpenCluster(bestCol)
                                } else {
                                    latestOnNodeClick(bestCol.nodes.first().taskWithDetails.task.id)
                                }
                                return@detectTapGestures
                            }
                            val hitBridge = findHitBridgeTaskId(tapOffset, 16.dp.toPx())
                            if (hitBridge != null) {
                                latestOnFocusToggle(hitBridge)
                            } else if (latestFocusedId != null) {
                                latestOnFocusToggle(latestFocusedId!!)
                            }
                        }
                    )
                }
        ) {
            val pulseProgress = pulseProgressState.value
            val flowPhase = flowPhaseState.value

            // --- A. Atmospheric 3D Horizon Sky & Parallax Starfield ---
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        waveColors.canvasBackgroundTop,
                        lerp(waveColors.canvasBackgroundTop, waveColors.waveBaseStart, if (isDarkCanvas) 0.08f else 0.05f),
                        waveColors.canvasBackgroundBottom
                    )
                )
            )
            val orbShiftX = -cameraState.yawDeg * 2.2f
            val orbShiftY = (cameraState.pitchDeg - 27f) * 1.4f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseStart.copy(alpha = if (isDarkCanvas) 0.14f else 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.34f + orbShiftX, size.height * 0.26f + orbShiftY),
                    radius = size.minDimension * 0.56f
                ),
                radius = size.minDimension * 0.56f,
                center = Offset(size.width * 0.34f + orbShiftX, size.height * 0.26f + orbShiftY)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(waveColors.waveBaseEnd.copy(alpha = if (isDarkCanvas) 0.11f else 0.07f), Color.Transparent),
                    center = Offset(size.width * 0.72f + orbShiftX * 0.7f, size.height * 0.38f + orbShiftY * 0.8f),
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.52f,
                center = Offset(size.width * 0.72f + orbShiftX * 0.7f, size.height * 0.38f + orbShiftY * 0.8f)
            )

            // Cosmic starfield dust particles with smooth 3D yaw/pitch parallax
            starField.forEach { star ->
                val sx = ((star.nx * size.width + orbShiftX * star.depth * 0.55f) % size.width + size.width) % size.width
                val sy = (star.ny * size.height + orbShiftY * star.depth * 0.35f).coerceIn(0f, size.height * 0.78f)
                val twinkle = 0.72f + 0.28f * sin((flowPhase * 2f * PI + star.nx * 19f).toDouble()).toFloat()
                val starColor = if (isDarkCanvas) Color.White else waveColors.waveBaseStart
                drawCircle(
                    color = starColor.copy(alpha = star.alpha * twinkle * (if (isDarkCanvas) 0.85f else 0.38f)),
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(sx, sy)
                )
            }

            // --- B. 3D Perspective Cosmic Runway Deck & Horizon Grid (Y = 0) ---
            val gridZMin = max(minWorldZ - 260f, cameraState.focusZ - 420f)
            val gridZMax = min(maxWorldZ + 900f, cameraState.focusZ + 2250f)
            val gridStepZ = 120f

            // Glowing semi-transparent runway roadbed strip
            val bedSteps = 22
            for (k in 0 until bedSteps) {
                val z0 = gridZMin + (gridZMax - gridZMin) * (k.toFloat() / bedSteps)
                val z1 = gridZMin + (gridZMax - gridZMin) * ((k + 1).toFloat() / bedSteps)
                val l0 = camera.projectClippedSegment(
                    Vec3(-Spatial3DEngine.RUNWAY_HALF_WIDTH, 0f, z0),
                    Vec3(-Spatial3DEngine.RUNWAY_HALF_WIDTH, 0f, z1)
                )
                val r0 = camera.projectClippedSegment(
                    Vec3(Spatial3DEngine.RUNWAY_HALF_WIDTH, 0f, z0),
                    Vec3(Spatial3DEngine.RUNWAY_HALF_WIDTH, 0f, z1)
                )
                if (l0 != null && r0 != null) {
                    val avgCamZ = (l0.first.cameraZ + l0.second.cameraZ) * 0.5f
                    val fog = depthFogFactor(avgCamZ)
                    if (fog > 0.02f) {
                        scratchPath.reset()
                        scratchPath.moveTo(l0.first.screenX, l0.first.screenY)
                        scratchPath.lineTo(l0.second.screenX, l0.second.screenY)
                        scratchPath.lineTo(r0.second.screenX, r0.second.screenY)
                        scratchPath.lineTo(r0.first.screenX, r0.first.screenY)
                        scratchPath.close()
                        drawPath(
                            path = scratchPath,
                            color = waveColors.waveBaseStart.copy(alpha = (if (isDarkCanvas) 0.055f else 0.045f) * fog)
                        )
                    }
                }
            }

            // Longitudinal perspective rails
            val railXs = floatArrayOf(-172f, -Spatial3DEngine.RUNWAY_HALF_WIDTH, 0f, Spatial3DEngine.RUNWAY_HALF_WIDTH, 172f)
            for (rx in railXs) {
                val isEdge = abs(abs(rx) - Spatial3DEngine.RUNWAY_HALF_WIDTH) < 1f
                val isCenter = abs(rx) < 1f
                val railSteps = 18
                for (k in 0 until railSteps) {
                    val z0 = gridZMin + (gridZMax - gridZMin) * (k.toFloat() / railSteps)
                    val z1 = gridZMin + (gridZMax - gridZMin) * ((k + 1).toFloat() / railSteps)
                    val seg = camera.projectClippedSegment(Vec3(rx, 0f, z0), Vec3(rx, 0f, z1)) ?: continue
                    val fog = depthFogFactor((seg.first.cameraZ + seg.second.cameraZ) * 0.5f)
                    if (fog <= 0.02f) continue
                    val railColor = if (isEdge) waveColors.waveBaseStart else waveColors.subtleGuideLine
                    val baseA = when {
                        isEdge -> if (isDarkCanvas) 0.30f else 0.24f
                        isCenter -> if (isDarkCanvas) 0.14f else 0.12f
                        else -> if (isDarkCanvas) 0.12f else 0.10f
                    }
                    val strokeW = (if (isEdge) 1.25f else 0.85f) * seg.first.perspScale.coerceIn(0.45f, 1.35f)
                    drawLine(
                        color = railColor.copy(alpha = baseA * fog),
                        start = Offset(seg.first.screenX, seg.first.screenY),
                        end = Offset(seg.second.screenX, seg.second.screenY),
                        strokeWidth = strokeW.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Transverse depth ribs across the runway
            var rz = kotlin.math.floor(gridZMin / gridStepZ) * gridStepZ
            while (rz <= gridZMax) {
                val seg = camera.projectClippedSegment(Vec3(-172f, 0f, rz), Vec3(172f, 0f, rz))
                if (seg != null) {
                    val fog = depthFogFactor((seg.first.cameraZ + seg.second.cameraZ) * 0.5f)
                    if (fog > 0.03f) {
                        drawLine(
                            color = waveColors.subtleGuideLine.copy(alpha = (if (isDarkCanvas) 0.14f else 0.13f) * fog),
                            start = Offset(seg.first.screenX, seg.first.screenY),
                            end = Offset(seg.second.screenX, seg.second.screenY),
                            strokeWidth = (0.85f * seg.first.perspScale.coerceIn(0.45f, 1.2f)).dp.toPx()
                        )
                    }
                }
                rz += gridStepZ
            }

            // 3D Day Gate Ribs + Floating Luminous Day Pill Badges
            dayLayouts.forEach { (marker, layoutRes) ->
                val dz = Spatial3DEngine.mapLayoutXToWorldZ(marker.xDp, layout.startOffsetDp)
                if (dz < gridZMin || dz > gridZMax) return@forEach
                val seg = camera.projectClippedSegment(Vec3(-156f, 0f, dz), Vec3(156f, 0f, dz)) ?: return@forEach
                val fog = depthFogFactor((seg.first.cameraZ + seg.second.cameraZ) * 0.5f)
                if (fog <= 0.08f) return@forEach
                val gateColor = if (marker.isToday) waveColors.nowBeaconColor else waveColors.waveBaseEnd
                drawLine(
                    color = gateColor.copy(alpha = (if (marker.isToday) 0.48f else 0.24f) * fog),
                    start = Offset(seg.first.screenX, seg.first.screenY),
                    end = Offset(seg.second.screenX, seg.second.screenY),
                    strokeWidth = (if (marker.isToday) 1.6f else 1.0f).dp.toPx() * seg.first.perspScale.coerceIn(0.5f, 1.2f)
                )
                // Draw clean compact Day Gate Pill on left edge of rib when comfortably visible
                val pillProj = camera.project(Vec3(-Spatial3DEngine.RUNWAY_HALF_WIDTH - 24f, 6f, dz))
                if (pillProj.visible && fog > 0.28f && pillProj.screenX in 24f..(size.width - 24f) && pillProj.screenY in 18f..(size.height - 40f)) {
                    val pw = layoutRes.size.width + 12.dp.toPx()
                    val ph = layoutRes.size.height + 5.dp.toPx()
                    val tl = Offset(pillProj.screenX - pw * 0.5f, pillProj.screenY - ph * 0.5f)
                    drawRoundRect(
                        color = (if (marker.isToday) waveColors.nowBeaconColor.copy(alpha = 0.20f) else waveColors.cardSurface.copy(alpha = 0.82f))
                            .copy(alpha = (if (marker.isToday) 0.24f else 0.82f) * fog),
                        topLeft = tl,
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(ph * 0.5f, ph * 0.5f)
                    )
                    drawRoundRect(
                        color = gateColor.copy(alpha = 0.52f * fog),
                        topLeft = tl,
                        size = Size(pw, ph),
                        cornerRadius = CornerRadius(ph * 0.5f, ph * 0.5f),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = layoutRes,
                        color = if (marker.isToday) waveColors.nowBeaconColor else waveColors.waveBaseStart,
                        topLeft = Offset(tl.x + 6.dp.toPx(), tl.y + 2.5.dp.toPx()),
                        alpha = fog
                    )
                }
            }

            // --- C. 3D Sculpted Central Timeline Spine + Ground Shadow ---
            val spineSamples = 72
            val spineStartZ = max(minWorldZ, cameraState.focusZ - 380f)
            val spineEndZ = min(maxWorldZ, cameraState.focusZ + 2150f)
            if (spineEndZ > spineStartZ + 2f) {
                var prevSpine = evalSpine(spineStartZ)
                var prevFloor = Vec3(prevSpine.x, 0f, prevSpine.z)
                for (k in 1..spineSamples) {
                    val f = k.toFloat() / spineSamples
                    val z = spineStartZ + (spineEndZ - spineStartZ) * f
                    val curSpine = evalSpine(z)
                    val curFloor = Vec3(curSpine.x, 0f, curSpine.z)

                    // Ground shadow reflection on runway deck
                    camera.projectClippedSegment(prevFloor, curFloor)?.let { (a, b) ->
                        val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                        if (fog > 0.03f) {
                            drawLine(
                                color = waveColors.waveGlow.copy(alpha = 0.22f * fog),
                                start = Offset(a.screenX, a.screenY),
                                end = Offset(b.screenX, b.screenY),
                                strokeWidth = (10f * ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.35f, 1.4f)).dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Elevated 3D luminous spine ribbon
                    camera.projectClippedSegment(prevSpine, curSpine)?.let { (a, b) ->
                        val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                        if (fog > 0.03f) {
                            val avgScale = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.35f, 1.45f)
                            val cBlend = lerp(waveColors.waveBaseStart, waveColors.waveBaseEnd, f)
                            drawLine(
                                color = waveColors.waveGlow.copy(alpha = 0.34f * fog),
                                start = Offset(a.screenX, a.screenY),
                                end = Offset(b.screenX, b.screenY),
                                strokeWidth = (10.5f * avgScale).dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = cBlend.copy(alpha = 0.72f * fog),
                                start = Offset(a.screenX, a.screenY),
                                end = Offset(b.screenX, b.screenY),
                                strokeWidth = (2.8f * avgScale).dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    prevSpine = curSpine
                    prevFloor = curFloor
                }
            }

            // --- D. 3D NOW Radar Gate across the Runway ---
            if (nowZ in gridZMin..gridZMax) {
                val nowSpine = evalSpine(nowZ)
                camera.projectClippedSegment(
                    Vec3(-Spatial3DEngine.RUNWAY_HALF_WIDTH - 24f, 0.5f, nowZ),
                    Vec3(Spatial3DEngine.RUNWAY_HALF_WIDTH + 24f, 0.5f, nowZ)
                )?.let { (a, b) ->
                    val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                    if (fog > 0.05f) {
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, waveColors.nowBeaconColor.copy(alpha = 0.78f * fog), Color.Transparent),
                                start = Offset(a.screenX, a.screenY),
                                end = Offset(b.screenX, b.screenY)
                            ),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (2.2f * a.perspScale.coerceIn(0.5f, 1.3f)).dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), flowPhase * 28f)
                        )
                    }
                }
                val nowProj = camera.project(nowSpine)
                if (nowProj.visible) {
                    val fog = depthFogFactor(nowProj.cameraZ)
                    val ns = nowProj.perspScale.coerceIn(0.45f, 1.35f)
                    val c = Offset(nowProj.screenX, nowProj.screenY)
                    val r1 = ((7f + 14f * pulseProgress) * ns).dp.toPx()
                    val r2 = ((7f + 14f * ((pulseProgress + 0.5f) % 1f)) * ns).dp.toPx()
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - pulseProgress) * 0.44f * fog),
                        radius = r1,
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = waveColors.nowBeaconColor.copy(alpha = (1f - ((pulseProgress + 0.5f) % 1f)) * 0.26f * fog),
                        radius = r2,
                        center = c,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(color = waveColors.nowBeaconColor.copy(alpha = fog), radius = (5.4f * ns).dp.toPx(), center = c)
                    drawCircle(color = Color.White.copy(alpha = fog), radius = (2.2f * ns).dp.toPx(), center = c)

                    // Crisp floating "此刻 HH:mm" pill hovering cleanly above NOW beacon
                    if (fog > 0.25f && c.y > 28.dp.toPx() && c.y < size.height - 32.dp.toPx()) {
                        val bw = nowBadgeLayout.size.width + 18.dp.toPx()
                        val bh = nowBadgeLayout.size.height + 6.dp.toPx()
                        val tl = Offset(
                            x = (c.x - bw * 0.5f).coerceIn(8.dp.toPx(), size.width - bw - 8.dp.toPx()),
                            y = (c.y - bh - 12.dp.toPx() * ns).coerceAtLeast(6.dp.toPx())
                        )
                        drawRoundRect(
                            color = waveColors.nowBeaconColor.copy(alpha = 0.94f * fog),
                            topLeft = tl,
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(bh * 0.5f, bh * 0.5f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = fog),
                            radius = 2.2.dp.toPx(),
                            center = Offset(tl.x + 7.5.dp.toPx(), tl.y + bh * 0.5f)
                        )
                        drawText(
                            textLayoutResult = nowBadgeLayout,
                            color = Color.White,
                            topLeft = Offset(tl.x + 12.5.dp.toPx(), tl.y + 3.dp.toPx()),
                            alpha = fog
                        )
                    }
                }
            }

            // --- E. 3D Painter's-Order Star Bridges + Floor Reflections + Long-Span Outer Orbital Rails ---
            for (entry in projectedBridgesForHit) {
                val spec = entry.spec
                val arc = spec.arc
                val isFocused = focusedTaskId == arc.taskId
                if (spec.isLongOuterRail) {
                    drawSpatial3DLongRail(
                        spec = spec,
                        camera = camera,
                        nowZ = nowZ,
                        isFocused = isFocused,
                        flowPhase = flowPhase,
                        pulseProgress = pulseProgress,
                        waveColors = waveColors,
                        evalSpine = ::evalSpine
                    )
                } else {
                    drawSpatial3DStarBridge(
                        spec = spec,
                        camera = camera,
                        nowZ = nowZ,
                        isFocused = isFocused,
                        flowPhase = flowPhase,
                        pulseProgress = pulseProgress,
                        waveColors = waveColors,
                        evalSpine = ::evalSpine
                    )
                }
            }

            // --- F. 3D Sculpted Node Jewels & Simultaneous Star-Discs (Sorted Far-to-Near!) ---
            projectedColNodes
                .filter { it.third.visible && it.third.cameraZ < 2150f }
                .sortedByDescending { it.third.cameraZ }
                .forEach { (col, worldPos, proj) ->
                    val fog = depthFogFactor(proj.cameraZ)
                    if (fog <= 0.04f) return@forEach
                    val ns = proj.perspScale.coerceIn(0.40f, 1.32f)

                    // Ground light disc & energy stem anchoring elevated 3D node onto runway floor!
                    val floorProj = camera.project(Vec3(worldPos.x, 0f, worldPos.z))
                    if (floorProj.visible && abs(worldPos.y) > 2f) {
                        val leadAccent = if (col.nodes.first().nodeType == TimelineNodeType.START) {
                            waveColors.startNodeColor
                        } else {
                            waveColors.deadlineNodeColor
                        }
                        drawLine(
                            color = leadAccent.copy(alpha = 0.28f * fog),
                            start = Offset(floorProj.screenX, floorProj.screenY),
                            end = Offset(proj.screenX, proj.screenY),
                            strokeWidth = (1.2f * ns).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = leadAccent.copy(alpha = 0.20f * fog),
                            radius = (6.5f * ns).dp.toPx(),
                            center = Offset(floorProj.screenX, floorProj.screenY)
                        )
                    }

                    val center = Offset(proj.screenX, proj.screenY)
                    if (col.nodes.size == 1) {
                        val node = col.nodes.first()
                        drawSpatial3DNodeJewel(
                            node = node,
                            center = center,
                            scale = ns,
                            depthAlpha = fog,
                            isFocused = focusedTaskId == node.taskWithDetails.task.id,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors,
                            scratchPath = scratchPath
                        )
                    } else {
                        drawSpatial3DSimultaneousPod(
                            column = col,
                            center = center,
                            scale = ns,
                            depthAlpha = fog,
                            focusedTaskId = focusedTaskId,
                            pulseProgress = pulseProgress,
                            waveColors = waveColors,
                            countLayout = clusterCountLayouts[col.nodes.size],
                            scratchPath = scratchPath
                        )
                    }
                }

            // --- G. Crisp Glowing 3D Laser Guide Tethers Connecting Floating Cards to Runway Nodes ---
            resolvedCards.forEach { card ->
                val node = card.node
                val accent = if (node.nodeType == TimelineNodeType.START) {
                    waveColors.startNodeColor
                } else {
                    waveColors.deadlineNodeColor
                }
                val isFocused = focusedTaskId == node.taskWithDetails.task.id
                val alpha = card.alpha * when {
                    isFocused -> 1f
                    node.isDimmed -> 0.22f
                    node.taskWithDetails.task.isCompleted -> 0.45f
                    else -> 0.92f
                }
                val start = Offset(card.dockScreenX, card.dockScreenY)
                val end = Offset(card.nodeScreenX, card.nodeScreenY)
                val midX = start.x + (end.x - start.x) * 0.48f
                scratchPath.reset()
                scratchPath.moveTo(start.x, start.y)
                scratchPath.cubicTo(midX, start.y, midX, end.y, end.x, end.y)

                // Soft luminous halo + crisp core filament
                drawPath(
                    path = scratchPath,
                    color = accent.copy(alpha = (if (isFocused) 0.28f else 0.16f) * alpha),
                    style = Stroke(width = (if (isFocused) 5.2f else 3.8f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = scratchPath,
                    brush = Brush.linearGradient(
                        colors = listOf(accent.copy(alpha = 0.90f * alpha), accent.copy(alpha = 0.62f * alpha), accent.copy(alpha = 0.95f * alpha)),
                        start = start,
                        end = end
                    ),
                    style = Stroke(width = (if (isFocused) 1.85f else 1.35f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                if (isDarkCanvas) {
                    drawPath(
                        path = scratchPath,
                        color = Color.White.copy(alpha = (if (isFocused) 0.52f else 0.34f) * alpha),
                        style = Stroke(width = 0.55.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                // Luminous anchor pins at card rim & node entry
                drawCircle(color = accent.copy(alpha = 0.32f * alpha), radius = 3.8.dp.toPx(), center = start)
                drawCircle(color = accent.copy(alpha = alpha), radius = 2.1.dp.toPx(), center = start)
                drawCircle(color = accent.copy(alpha = 0.85f * alpha), radius = 1.8.dp.toPx(), center = end)
            }
        }

        // 2. FLOATING 3D PERSPECTIVE HOLOGRAPHIC PEBBLE-CAPSULE CARDS (Far-to-Near Painter's Order, ZERO Overlap!)
        val columnByIndex = remember(timeColumns) { timeColumns.associateBy { it.columnIndex } }
        resolvedCards.forEach { card ->
            val model = cardUiModels[card.node.nodeKey] ?: return@forEach
            key(model.nodeKey) {
                val centerX = card.screenLeft + card.widthPx * 0.5f
                val centerY = card.screenTop + card.heightPx * 0.5f
                Spatial3DNodeCard(
                    model = model,
                    isCompact = isCompactLandscape,
                    sideSign = card.sideSign,
                    scale = card.scale,
                    depthAlpha = card.alpha,
                    rotationYDeg = card.rotationYDeg,
                    onClick = { onNodeClick(model.taskId) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onNodeFocusToggle(model.taskId)
                    },
                    onOpenCluster = {
                        columnByIndex[card.columnIndex]?.let(onOpenSimultaneousCluster)
                    },
                    onToggleComplete = {
                        onToggleComplete(model.taskId, model.isCompleted)
                    },
                    modifier = Modifier
                        .zIndex(if (model.isFocused) 10_000f else (5_000f - card.cameraZ))
                        .offset {
                            IntOffset(
                                x = (centerX - baseCardWidthPx * 0.5f).roundToInt(),
                                y = (centerY - baseCardHeightPx * 0.5f).roundToInt()
                            )
                        }
                        .width(baseCardWidthDp)
                        .height(baseCardHeightDp)
                )
            }
        }

        // 2B. CLICKABLE 3D LONG-SPAN OUTER ORBITAL JUMP PILLS (one-tap warp to start/deadline in 3D!)
        spatialBridges.forEach { spec ->
            if (!spec.isLongOuterRail) return@forEach
            val arc = spec.arc
            val task = arc.taskWithDetails.task
            val sMs = task.startTimeMillis ?: return@forEach
            val eMs = task.deadlineMillis ?: return@forEach
            val spanZ = spec.zEnd - spec.zStart
            if (spanZ <= 1f) return@forEach
            val tailLenZ = min(125f, spanZ * 0.28f).coerceAtLeast(44f)
            val catColor = Color(arc.categoryColorHex)
            val isTaskFocused = focusedTaskId == arc.taskId

            val startTipWorld = Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, true, 1f, tailLenZ, ::evalSpine)
            val startTipProj = camera.project(startTipWorld)
            val startFog = depthFogFactor(startTipProj.cameraZ)
            if (startTipProj.visible && startFog > 0.35f &&
                startTipProj.screenX in 44f..(viewportWidthPx - 44f) &&
                startTipProj.screenY in (topCardBoundPx + 12f)..(bottomCardBoundPx - 12f)
            ) {
                key("s3d_lp_s_${arc.taskId}") {
                    val label = "跨${UrgencyCalculator.formatShortPortalDuration(sMs, eMs)} →"
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isTaskFocused) 9_500f else (4_800f - startTipProj.cameraZ))
                            .offset {
                                IntOffset(
                                    x = (startTipProj.screenX - 34.dp.toPx()).roundToInt(),
                                    y = (startTipProj.screenY - 10.dp.toPx()).roundToInt()
                                )
                            }
                            .graphicsLayer { alpha = startFog * (if (arc.isDimmed && !isTaskFocused) 0.32f else 0.94f) }
                            .clip(RoundedCornerShape(999.dp))
                            .background(waveColors.cardSurface.copy(alpha = 0.92f))
                            .clickable { onJumpToNode(arc.endXDp, arc.taskId) }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            val endTipWorld = Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, false, 1f, tailLenZ, ::evalSpine)
            val endTipProj = camera.project(endTipWorld)
            val endFog = depthFogFactor(endTipProj.cameraZ)
            if (endTipProj.visible && endFog > 0.35f &&
                endTipProj.screenX in 44f..(viewportWidthPx - 44f) &&
                endTipProj.screenY in (topCardBoundPx + 12f)..(bottomCardBoundPx - 12f)
            ) {
                key("s3d_lp_e_${arc.taskId}") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .zIndex(if (isTaskFocused) 9_500f else (4_800f - endTipProj.cameraZ))
                            .offset {
                                IntOffset(
                                    x = (endTipProj.screenX - 24.dp.toPx()).roundToInt(),
                                    y = (endTipProj.screenY - 10.dp.toPx()).roundToInt()
                                )
                            }
                            .graphicsLayer { alpha = endFog * (if (arc.isDimmed && !isTaskFocused) 0.32f else 0.94f) }
                            .clip(RoundedCornerShape(999.dp))
                            .background(waveColors.cardSurface.copy(alpha = 0.92f))
                            .clickable { onJumpToNode(arc.startXDp, arc.taskId) }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = "← 起点",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                            fontWeight = FontWeight.Bold,
                            color = catColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. FLOATING 3D CAMERA PRESETS HUD (Bottom-Left: 斜视 / 穿越 / 俯视 + Orbit Reset)
        val isAngleOffPreset = abs(yawAnim.value - activePreset.yawDeg) > 3f ||
            abs(pitchAnim.value - activePreset.pitchDeg) > 3f
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 8.dp)
                .zIndex(20_000f)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = waveColors.cardSurface.copy(alpha = 0.90f),
                border = BorderStroke(0.9.dp, waveColors.cardBorder.copy(alpha = 0.85f)),
                shadowElevation = 4.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    Camera3DPreset.entries.forEach { preset ->
                        val selected = activePreset == preset && !isAngleOffPreset
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                    else Color.Transparent
                                )
                                .clickable { flyToPreset(preset) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isAngleOffPreset,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150))
            ) {
                Surface(
                    onClick = { flyToPreset(activePreset) },
                    shape = CircleShape,
                    color = waveColors.cardSurface.copy(alpha = 0.92f),
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = "回正3D视角",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // 4. FLOATING 3D ZOOM HUD (Bottom-Right)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = waveColors.cardSurface.copy(alpha = 0.90f),
            border = BorderStroke(0.9.dp, waveColors.cardBorder.copy(alpha = 0.85f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 8.dp)
                .zIndex(20_000f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { zoomScale = (zoomScale - 0.18f).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM) }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "缩小视野",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "${(zoomScale * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { zoomScale = 1f }
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { zoomScale = (zoomScale + 0.18f).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM) }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "放大视野",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun depthFogFactor(cameraZ: Float): Float {
    val near = ((cameraZ - 48f) / 95f).coerceIn(0f, 1f)
    val far = (1f - (cameraZ - 1150f) / 1050f).coerceIn(0f, 1f)
    return min(near, far)
}

private fun pointToSegmentDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 0.001f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
}

private fun DrawScope.drawSpatial3DStarBridge(
    spec: Spatial3DBridgeSpec,
    camera: Camera3DProjection,
    nowZ: Float,
    isFocused: Boolean,
    flowPhase: Float,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    evalSpine: (Float) -> Vec3
) {
    val arc = spec.arc
    val spanZ = spec.zEnd - spec.zStart
    if (spanZ <= 1f) return
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        isFocused -> 1f
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.36f
        spec.isDeckTrack -> 0.62f
        else -> 0.98f
    }
    val blendStartCat = lerp(waveColors.startNodeColor, categoryColor, 0.50f)
    val blendCatEnd = lerp(categoryColor, waveColors.deadlineNodeColor, 0.48f)

    fun rainbowColorAt(t: Float): Color = when {
        t < 0.25f -> lerp(waveColors.startNodeColor, blendStartCat, t / 0.25f)
        t < 0.50f -> lerp(blendStartCat, categoryColor, (t - 0.25f) / 0.25f)
        t < 0.75f -> lerp(categoryColor, blendCatEnd, (t - 0.50f) / 0.25f)
        else -> lerp(blendCatEnd, waveColors.deadlineNodeColor, (t - 0.75f) / 0.25f)
    }

    val isActiveNow = arc.isInProgress && !arc.isDimmed && !arc.isCompleted
    val progressT = if (isActiveNow) {
        ((nowZ - spec.zStart) / spanZ).coerceIn(0f, 1f)
    } else 1f

    val segments = if (spec.isDeckTrack) 24 else 36
    var prevWorld = Spatial3DEngine.evalSpatial3DBridgePoint(spec, 0f, evalSpine)
    var prevFloor = Vec3(prevWorld.x, 0f, prevWorld.z)

    // Pass 1: Glossy 3D floor reflection directly beneath soaring Star Bridges (instant 3D depth cue!)
    if (!spec.isDeckTrack) {
        for (k in 1..segments) {
            val t = k.toFloat() / segments
            val curWorld = Spatial3DEngine.evalSpatial3DBridgePoint(spec, t, evalSpine)
            val curFloor = Vec3(curWorld.x, 0f, curWorld.z)
            camera.projectClippedSegment(prevFloor, curFloor)?.let { (a, b) ->
                val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                if (fog > 0.04f) {
                    val scale = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.35f, 1.4f)
                    val col = rainbowColorAt(t)
                    drawLine(
                        color = col.copy(alpha = (if (isFocused) 0.22f else 0.11f) * baseAlpha * fog),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = (if (isFocused) 7.5f else 5.2f).dp.toPx() * scale,
                        cap = StrokeCap.Round
                    )
                }
            }
            prevFloor = curFloor
        }
    }

    // Pass 2: Radiant 4-Layer 3D Luminous Aurora Tube with True Perspective Width Attenuation!
    prevWorld = Spatial3DEngine.evalSpatial3DBridgePoint(spec, 0f, evalSpine)
    for (k in 1..segments) {
        val t0 = (k - 1).toFloat() / segments
        val t1 = k.toFloat() / segments
        val tMid = (t0 + t1) * 0.5f
        val curWorld = Spatial3DEngine.evalSpatial3DBridgePoint(spec, t1, evalSpine)
        camera.projectClippedSegment(prevWorld, curWorld)?.let { (a, b) ->
            val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
            if (fog > 0.03f) {
                val scale = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.35f, 1.48f)
                val segColor = rainbowColorAt(tMid)
                val pStart = Offset(a.screenX, a.screenY)
                val pEnd = Offset(b.screenX, b.screenY)

                if (isActiveNow && tMid > progressT) {
                    // Future unelapsed segment: crisp glowing translucent dash
                    drawLine(
                        color = segColor.copy(alpha = (if (isFocused) 0.44f else 0.28f) * baseAlpha * fog),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = ((if (isFocused) 4.4f else 3.2f) * scale).dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * scale, 6f * scale), 0f)
                    )
                } else {
                    val widthMult = when {
                        isFocused -> 1.25f
                        spec.isDeckTrack -> 0.72f
                        else -> 1.0f
                    }
                    // Outer aurora halo
                    drawLine(
                        color = segColor.copy(alpha = (if (isFocused) 0.32f else 0.20f) * baseAlpha * fog),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = (15.5f * widthMult * scale).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Mid neon glow
                    drawLine(
                        color = segColor.copy(alpha = (if (isFocused) 0.46f else 0.30f) * baseAlpha * fog),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = (8.6f * widthMult * scale).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Rainbow prism core
                    drawLine(
                        color = segColor.copy(alpha = baseAlpha * fog),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = (4.6f * widthMult * scale).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    // Crisp specular silk highlight
                    drawLine(
                        color = Color.White.copy(alpha = 0.42f * baseAlpha * fog),
                        start = pStart,
                        end = pEnd,
                        strokeWidth = (1.15f * widthMult * scale).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        prevWorld = curWorld
    }

    // Pass 3: Live Flowing Spark Bead + NOW-Aligned 3D Comet Head on Active In-Progress Bridges
    if (isActiveNow && !spec.isDeckTrack) {
        if (progressT > 0.06f) {
            val beadT = progressT * flowPhase
            val beadProj = camera.project(Spatial3DEngine.evalSpatial3DBridgePoint(spec, beadT, evalSpine))
            if (beadProj.visible) {
                val fog = depthFogFactor(beadProj.cameraZ)
                val bs = beadProj.perspScale.coerceIn(0.45f, 1.4f)
                val bc = Offset(beadProj.screenX, beadProj.screenY)
                drawCircle(color = categoryColor.copy(alpha = 0.50f * fog), radius = (4.8f * bs).dp.toPx(), center = bc)
                drawCircle(color = Color.White.copy(alpha = 0.94f * fog), radius = (2.1f * bs).dp.toPx(), center = bc)
            }
        }
        val cometProj = camera.project(Spatial3DEngine.evalSpatial3DBridgePoint(spec, progressT, evalSpine))
        if (cometProj.visible) {
            val fog = depthFogFactor(cometProj.cameraZ)
            val cs = cometProj.perspScale.coerceIn(0.45f, 1.45f)
            val cc = Offset(cometProj.screenX, cometProj.screenY)
            drawCircle(
                color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.40f * fog),
                radius = ((6.5f + 3.5f * pulseProgress) * cs).dp.toPx(),
                center = cc
            )
            drawCircle(color = categoryColor.copy(alpha = 0.48f * fog), radius = (5.4f * cs).dp.toPx(), center = cc)
            drawCircle(color = lerp(categoryColor, waveColors.nowBeaconColor, 0.35f).copy(alpha = fog), radius = (3.6f * cs).dp.toPx(), center = cc)
            drawCircle(color = Color.White.copy(alpha = fog), radius = (1.9f * cs).dp.toPx(), center = cc)
        }
    }
}

private fun DrawScope.drawSpatial3DLongRail(
    spec: Spatial3DBridgeSpec,
    camera: Camera3DProjection,
    nowZ: Float,
    isFocused: Boolean,
    flowPhase: Float,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    evalSpine: (Float) -> Vec3
) {
    val arc = spec.arc
    val spanZ = spec.zEnd - spec.zStart
    if (spanZ <= 1f) return
    val categoryColor = Color(arc.categoryColorHex)
    val baseAlpha = when {
        isFocused -> 1f
        arc.isDimmed -> 0.14f
        arc.isCompleted -> 0.34f
        else -> 0.94f
    }
    val tailLenZ = min(125f, spanZ * 0.28f).coerceAtLeast(44f)
    val fadeLenZ = 36f

    // Draw launch wing & landing wing onto the outer elevated 3D orbital rail (ZERO crossing with Star Bridges!)
    listOf(true, false).forEach { isStart ->
        val wingSteps = 14
        var prevPt = Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, isStart, 0f, tailLenZ, evalSpine)
        for (k in 1..wingSteps) {
            val f = k.toFloat() / wingSteps
            val curPt = Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, isStart, f, tailLenZ, evalSpine)
            camera.projectClippedSegment(prevPt, curPt)?.let { (a, b) ->
                val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                if (fog > 0.03f) {
                    val s = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.38f, 1.4f)
                    val col = if (isStart) {
                        lerp(waveColors.startNodeColor, categoryColor, f)
                    } else {
                        lerp(waveColors.deadlineNodeColor, categoryColor, f)
                    }
                    drawLine(
                        color = col.copy(alpha = 0.24f * baseAlpha * fog),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = (12.5f * s).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = col.copy(alpha = baseAlpha * fog),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = (4.2f * s).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.36f * baseAlpha * fog),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY),
                        strokeWidth = (1.0f * s).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            prevPt = curPt
        }

        // Animated dashed cosmic fade tail extending along the outer orbital rail
        val tipZ = if (isStart) spec.zStart + tailLenZ + fadeLenZ else spec.zEnd - tailLenZ - fadeLenZ
        val tipSpine = evalSpine(tipZ)
        val tipWorld = Vec3(
            x = tipSpine.x + spec.outerSideSign * spec.outerRailOffsetX,
            y = tipSpine.y + spec.outerRailLiftY,
            z = tipZ
        )
        camera.projectClippedSegment(prevPt, tipWorld)?.let { (a, b) ->
            val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
            if (fog > 0.04f) {
                val s = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.4f, 1.3f)
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(categoryColor.copy(alpha = 0.62f * baseAlpha * fog), Color.Transparent),
                        start = Offset(a.screenX, a.screenY),
                        end = Offset(b.screenX, b.screenY)
                    ),
                    start = Offset(a.screenX, a.screenY),
                    end = Offset(b.screenX, b.screenY),
                    strokeWidth = (2.6f * s).dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), -flowPhase * 22f)
                )
            }
        }
    }

    // Animated energy spark along active launch wing
    if (arc.isInProgress && !arc.isDimmed && !arc.isCompleted) {
        val sparkProj = camera.project(
            Spatial3DEngine.evalSpatial3DLongPortalPoint(spec, isStart = true, frac = flowPhase * 0.92f, tailLenZ = tailLenZ, evalSpine = evalSpine)
        )
        if (sparkProj.visible) {
            val fog = depthFogFactor(sparkProj.cameraZ)
            val ss = sparkProj.perspScale.coerceIn(0.45f, 1.35f)
            val c = Offset(sparkProj.screenX, sparkProj.screenY)
            drawCircle(color = categoryColor.copy(alpha = 0.52f * fog), radius = (4.2f * ss).dp.toPx(), center = c)
            drawCircle(color = Color.White.copy(alpha = 0.95f * fog), radius = (1.9f * ss).dp.toPx(), center = c)
        }
    }

    // When FOCUSED: illuminate the sweeping high-altitude 3D cosmic rainbow across the entire horizon!
    if (isFocused) {
        val sweepSteps = 44
        var prev = Spatial3DEngine.evalSpatial3DFocusedLongArcPoint(spec, 0f, evalSpine)
        val progT = ((nowZ - spec.zStart) / spanZ).coerceIn(0f, 1f)
        for (k in 1..sweepSteps) {
            val t = k.toFloat() / sweepSteps
            val cur = Spatial3DEngine.evalSpatial3DFocusedLongArcPoint(spec, t, evalSpine)
            camera.projectClippedSegment(prev, cur)?.let { (a, b) ->
                val fog = depthFogFactor((a.cameraZ + b.cameraZ) * 0.5f)
                if (fog > 0.03f) {
                    val s = ((a.perspScale + b.perspScale) * 0.5f).coerceIn(0.4f, 1.4f)
                    val col = if (t < 0.5f) lerp(waveColors.startNodeColor, categoryColor, t * 2f)
                    else lerp(categoryColor, waveColors.deadlineNodeColor, (t - 0.5f) * 2f)
                    if (arc.isInProgress && t > progT) {
                        drawLine(
                            color = col.copy(alpha = 0.36f * fog),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (2.8f * s).dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), -flowPhase * 28f)
                        )
                    } else {
                        drawLine(
                            color = col.copy(alpha = 0.28f * fog),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (10f * s).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = col.copy(alpha = 0.96f * fog),
                            start = Offset(a.screenX, a.screenY),
                            end = Offset(b.screenX, b.screenY),
                            strokeWidth = (3.4f * s).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            prev = cur
        }
        if (arc.isInProgress) {
            val np = camera.project(Spatial3DEngine.evalSpatial3DFocusedLongArcPoint(spec, progT, evalSpine))
            if (np.visible) {
                val ns = np.perspScale.coerceIn(0.45f, 1.4f)
                val cc = Offset(np.screenX, np.screenY)
                drawCircle(color = categoryColor.copy(alpha = (1f - pulseProgress) * 0.42f), radius = ((7f + 4f * pulseProgress) * ns).dp.toPx(), center = cc)
                drawCircle(color = Color.White, radius = (2.2f * ns).dp.toPx(), center = cc)
            }
        }
    }
}

private fun DrawScope.drawSpatial3DNodeJewel(
    node: WaveNodeLayout,
    center: Offset,
    scale: Float,
    depthAlpha: Float,
    isFocused: Boolean,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val categoryColor = node.taskWithDetails.category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isCompleted = node.taskWithDetails.task.isCompleted
    val alpha = depthAlpha * when {
        isFocused -> 1f
        node.isDimmed -> 0.20f
        isCompleted -> 0.56f
        else -> 1f
    }
    val isUrgentPulse = !isCompleted && !node.isDimmed &&
        (node.urgency == TaskUrgency.OVERDUE || node.urgency == TaskUrgency.CRITICAL)

    when (node.nodeType) {
        TimelineNodeType.START -> {
            val core = if (isCompleted) waveColors.completedMutedColor else waveColors.startNodeColor
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(core.copy(alpha = 0.34f * alpha), Color.Transparent),
                    center = center,
                    radius = (18f * scale).dp.toPx()
                ),
                radius = (18f * scale).dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawCircle(
                    color = core.copy(alpha = (1f - pulseProgress) * 0.50f * alpha),
                    radius = ((9f + 12f * pulseProgress) * scale).dp.toPx(),
                    center = center,
                    style = Stroke(width = (1.5f * scale).dp.toPx())
                )
            }
            val outerR = ((if (isFocused) 11.5f else 9.2f) * scale).dp.toPx()
            val innerR = ((if (isFocused) 8.4f else 6.8f) * scale).dp.toPx()
            drawCircle(color = waveColors.cardSurface.copy(alpha = alpha), radius = outerR, center = center)
            drawCircle(color = categoryColor.copy(alpha = 0.92f * alpha), radius = outerR, center = center, style = Stroke(width = (1.8f * scale).dp.toPx()))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.44f * alpha), core.copy(alpha = alpha)),
                    center = Offset(center.x - innerR * 0.28f, center.y - innerR * 0.28f),
                    radius = innerR * 1.35f
                ),
                radius = innerR,
                center = center
            )
            val tri = (2.8f * scale).dp.toPx()
            scratchPath.reset()
            scratchPath.moveTo(center.x - tri * 0.55f, center.y - tri * 0.92f)
            scratchPath.lineTo(center.x + tri * 1.02f, center.y)
            scratchPath.lineTo(center.x - tri * 0.55f, center.y + tri * 0.92f)
            scratchPath.close()
            drawPath(path = scratchPath, color = Color.White.copy(alpha = alpha))
        }

        TimelineNodeType.DEADLINE -> {
            val core = when {
                isCompleted -> waveColors.completedMutedColor
                node.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
                else -> waveColors.deadlineNodeColor
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(core.copy(alpha = 0.36f * alpha), Color.Transparent),
                    center = center,
                    radius = (20f * scale).dp.toPx()
                ),
                radius = (20f * scale).dp.toPx(),
                center = center
            )
            if (isUrgentPulse) {
                drawPath(
                    path = fill3DDiamondPath(scratchPath, center, ((10f + 13f * pulseProgress) * scale).dp.toPx()),
                    color = core.copy(alpha = (1f - pulseProgress) * 0.52f * alpha),
                    style = Stroke(width = (1.5f * scale).dp.toPx(), join = StrokeJoin.Round)
                )
            }
            val outerH = ((if (isFocused) 12.4f else 10.2f) * scale).dp.toPx()
            val innerH = ((if (isFocused) 8.8f else 7.4f) * scale).dp.toPx()
            drawPath(path = fill3DDiamondPath(scratchPath, center, outerH), color = waveColors.cardSurface.copy(alpha = alpha))
            drawPath(
                path = fill3DDiamondPath(scratchPath, center, outerH),
                color = categoryColor.copy(alpha = 0.92f * alpha),
                style = Stroke(width = (1.8f * scale).dp.toPx(), join = StrokeJoin.Round)
            )
            drawPath(
                path = fill3DDiamondPath(scratchPath, center, innerH),
                brush = Brush.linearGradient(
                    colors = listOf(core.copy(alpha = alpha), core.copy(alpha = 0.78f * alpha)),
                    start = Offset(center.x, center.y - innerH),
                    end = Offset(center.x, center.y + innerH)
                )
            )
            drawPath(path = fill3DDiamondPath(scratchPath, center, (2.2f * scale).dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
    }
}

private fun DrawScope.drawSpatial3DSimultaneousPod(
    column: TimeColumnLayout,
    center: Offset,
    scale: Float,
    depthAlpha: Float,
    focusedTaskId: Long?,
    pulseProgress: Float,
    waveColors: WaveLineExtraColors,
    countLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val allDimmed = column.nodes.all { it.isDimmed }
    val anyFocused = focusedTaskId != null && column.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
    val alpha = depthAlpha * (if (allDimmed && !anyFocused) 0.24f else 1f)
    val isThreePlus = column.nodes.size >= 3
    val halfW = ((if (isThreePlus) 20f else 15.5f) * scale).dp.toPx()
    val halfH = (10.5f * scale).dp.toPx()
    val poleOffset = ((if (isThreePlus) 12f else 7.5f) * scale).dp.toPx()

    // Horizontal 3D star-pod disc straddling left & right poles on the runway cross-section!
    drawRoundRect(
        color = waveColors.waveBaseStart.copy(alpha = (if (anyFocused) 0.30f else 0.16f) * alpha),
        topLeft = Offset(center.x - halfW - 3.dp.toPx(), center.y - halfH - 3.dp.toPx()),
        size = Size((halfW + 3.dp.toPx()) * 2f, (halfH + 3.dp.toPx()) * 2f),
        cornerRadius = CornerRadius(halfH + 3.dp.toPx(), halfH + 3.dp.toPx())
    )
    drawRoundRect(
        color = waveColors.cardSurface.copy(alpha = 0.96f * alpha),
        topLeft = Offset(center.x - halfW, center.y - halfH),
        size = Size(halfW * 2f, halfH * 2f),
        cornerRadius = CornerRadius(halfH, halfH)
    )
    drawRoundRect(
        color = (if (anyFocused) waveColors.waveBaseStart else waveColors.cardBorder).copy(alpha = 0.92f * alpha),
        topLeft = Offset(center.x - halfW, center.y - halfH),
        size = Size(halfW * 2f, halfH * 2f),
        cornerRadius = CornerRadius(halfH, halfH),
        style = Stroke(width = (if (anyFocused) 1.5f else 1.1f).dp.toPx())
    )

    if (isThreePlus && countLayout != null) {
        drawText(
            textLayoutResult = countLayout,
            topLeft = Offset(center.x - countLayout.size.width * 0.5f, center.y - countLayout.size.height * 0.5f),
            alpha = alpha
        )
    }

    val leftNode = column.nodes.first()
    val rightNode = column.nodes[1]
    listOf(leftNode to (center.x - poleOffset), rightNode to (center.x + poleOffset)).forEach { (n, px) ->
        val c = Offset(px, center.y)
        val isStart = n.nodeType == TimelineNodeType.START
        val core = when {
            n.taskWithDetails.task.isCompleted -> waveColors.completedMutedColor
            isStart -> waveColors.startNodeColor
            n.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
            else -> waveColors.deadlineNodeColor
        }
        if (isStart) {
            drawCircle(color = core.copy(alpha = alpha), radius = (4.8f * scale).dp.toPx(), center = c)
            drawCircle(color = Color.White.copy(alpha = alpha), radius = (1.7f * scale).dp.toPx(), center = c)
        } else {
            drawPath(path = fill3DDiamondPath(scratchPath, c, (5.2f * scale).dp.toPx()), color = core.copy(alpha = alpha))
            drawPath(path = fill3DDiamondPath(scratchPath, c, (1.7f * scale).dp.toPx()), color = Color.White.copy(alpha = alpha))
        }
        if (!n.taskWithDetails.task.isCompleted && !n.isDimmed &&
            (n.urgency == TaskUrgency.OVERDUE || n.urgency == TaskUrgency.CRITICAL)
        ) {
            drawCircle(
                color = core.copy(alpha = (1f - pulseProgress) * 0.44f * alpha),
                radius = ((6f + 7f * pulseProgress) * scale).dp.toPx(),
                center = c,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

private fun fill3DDiamondPath(target: Path, center: Offset, halfDiagonal: Float): Path {
    target.reset()
    target.moveTo(center.x, center.y - halfDiagonal)
    target.lineTo(center.x + halfDiagonal, center.y)
    target.lineTo(center.x, center.y + halfDiagonal)
    target.lineTo(center.x - halfDiagonal, center.y)
    target.close()
    return target
}

/**
 * Floating 3D Perspective Holographic Pebble-Capsule Time Card with Concentric Circular Ring Medallion.
 * Inherits the calm matte-silk capsule aesthetic while floating in true 3D perspective depth with subtle cockpit tilt!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Spatial3DNodeCard(
    model: Spatial3DCardUiModel,
    isCompact: Boolean,
    sideSign: Float,
    scale: Float,
    depthAlpha: Float,
    rotationYDeg: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenCluster: () -> Unit,
    onToggleComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val waveColors = LocalWaveLineColors.current
    val categoryColor = Color(model.categoryColorArgb)
    val typeAccent = if (model.isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isFocused = model.isFocused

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
    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.95f
            isFocused -> 1.04f
            else -> 1f
        },
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "s3d_card_press"
    )
    val stateAlpha = when {
        isFocused -> 1f
        model.isDimmed -> 0.26f
        model.isCompleted -> 0.64f
        else -> 1f
    }

    val surfaceFill = lerp(
        waveColors.cardSurface,
        if (model.urgency == TaskUrgency.OVERDUE && !model.isCompleted) waveColors.overdueColor else categoryColor,
        if (isFocused) 0.11f else 0.045f
    ).copy(alpha = 0.94f)

    val borderColor = when {
        isFocused -> categoryColor.copy(alpha = 0.92f)
        model.urgency == TaskUrgency.OVERDUE && !model.isCompleted -> waveColors.overdueColor.copy(alpha = 0.62f)
        else -> waveColors.cardBorder.copy(alpha = 0.86f)
    }
    val topSheenColor = Color.White.copy(alpha = if (isFocused) 0.16f else 0.08f)

    Box(
        modifier = modifier
            .graphicsLayer {
                val finalScale = scale * pressScale
                scaleX = finalScale
                scaleY = finalScale
                rotationY = rotationYDeg
                cameraDistance = 16f * density
                alpha = (depthAlpha * stateAlpha).coerceIn(0f, 1f)
            }
            .drawWithCache {
                val radius = (size.height * 0.40f).coerceIn(18.dp.toPx(), 25.dp.toPx())
                val corner = CornerRadius(radius, radius)
                val borderStroke = Stroke(width = if (isFocused) 1.45.dp.toPx() else 0.95.dp.toPx())
                val innerInset = 0.75.dp.toPx()
                val innerCorner = CornerRadius((radius - innerInset).coerceAtLeast(1f), (radius - innerInset).coerceAtLeast(1f))
                val innerSheen = Brush.verticalGradient(listOf(topSheenColor, Color.Transparent), 0f, size.height * 0.46f)
                val peekShift = (-4.dp).toPx()
                val peekInset = 12.dp.toPx()
                val peekStroke = Stroke(width = 0.8.dp.toPx())
                val dockX = if (sideSign < 0f) size.width else 0f
                val dockY = size.height * 0.58f
                val anchorR = 2.1.dp.toPx()

                onDrawBehind {
                    if (model.extraStackedCount > 0) {
                        drawRoundRect(
                            color = waveColors.cardSurface.copy(alpha = 0.72f),
                            topLeft = Offset(peekInset, peekShift),
                            size = Size(size.width - peekInset * 2f, size.height),
                            cornerRadius = corner
                        )
                        drawRoundRect(
                            color = borderColor.copy(alpha = 0.42f),
                            topLeft = Offset(peekInset, peekShift),
                            size = Size(size.width - peekInset * 2f, size.height),
                            cornerRadius = corner,
                            style = peekStroke
                        )
                    }
                    if (isFocused) {
                        drawRoundRect(
                            color = categoryColor.copy(alpha = 0.22f),
                            topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()),
                            size = Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()),
                            cornerRadius = CornerRadius(radius + 3.dp.toPx(), radius + 3.dp.toPx())
                        )
                    }
                    drawRoundRect(color = surfaceFill, cornerRadius = corner)
                    drawRoundRect(
                        brush = innerSheen,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                        cornerRadius = innerCorner
                    )
                    drawRoundRect(color = borderColor, cornerRadius = corner, style = borderStroke)
                    drawCircle(color = typeAccent.copy(alpha = 0.88f), radius = anchorR, center = Offset(dockX, dockY))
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
                top = if (isCompact) 5.dp else 6.5.dp,
                bottom = if (isCompact) 5.dp else 6.5.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Canvas(modifier = Modifier.size(5.dp)) {
                        if (model.isStart) drawCircle(color = typeAccent)
                        else drawPath(path = fill3DDiamondPath(Path(), center, size.minDimension / 2f), color = typeAccent)
                    }
                    Text(
                        text = model.timeClockOnly,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCompact) 10.sp else 11.sp,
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
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                        lineHeight = 15.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (model.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = model.countdownText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isCompact) 8.5.sp else 9.sp,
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
                                fontSize = if (isCompact) 8.5.sp else 9.sp,
                                lineHeight = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spatial3DCircularMedallion(
                isCompleted = model.isCompleted,
                completedSubtasks = model.completedSubtasks,
                totalSubtasks = model.totalSubtasks,
                categoryColor = categoryColor,
                typeAccent = typeAccent,
                completedColor = waveColors.startNodeColor,
                sizeDp = if (isCompact) 22.dp else 24.dp,
                onClick = onToggleComplete
            )
        }
    }
}

@Composable
private fun Spatial3DCircularMedallion(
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
        label = "s3d_medallion_fill"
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
                    drawCircle(color = typeAccent.copy(alpha = 0.52f), radius = 2.4.dp.toPx(), center = center)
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
