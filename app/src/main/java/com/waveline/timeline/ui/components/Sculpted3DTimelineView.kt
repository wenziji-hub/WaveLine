package com.waveline.timeline.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waveline.timeline.domain.layout.Arch3D
import com.waveline.timeline.domain.layout.Beacon3D
import com.waveline.timeline.domain.layout.Camera3DConfig
import com.waveline.timeline.domain.layout.DayTerrace3D
import com.waveline.timeline.domain.layout.OffscreenDirection
import com.waveline.timeline.domain.layout.ProjectedPoint3D
import com.waveline.timeline.domain.layout.RecessedRail3D
import com.waveline.timeline.domain.layout.RibbonSample3D
import com.waveline.timeline.domain.layout.Scene3DSnapshot
import com.waveline.timeline.domain.layout.Sculpted3DEngine
import com.waveline.timeline.domain.layout.StyleMorphPair
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
import com.waveline.timeline.domain.layout.ZoomAdaptiveSpanState
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineJumpRequest
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveTimelineLayout
import com.waveline.timeline.ui.theme.LocalWaveLineColors
import com.waveline.timeline.ui.theme.WaveLineExtraColors
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val S3D_MIN_ZOOM = 0.38f
private const val S3D_MAX_ZOOM = 2.20f
private const val S3D_MAX_DRAG_YAW_DEG = 22f
private const val S3D_MAX_GYRO_YAW_DEG = 3.5f
private const val S3D_MAX_GYRO_PITCH_DEG = 2.5f
private const val S3D_ARCH_ENTER_MS = 320f
private const val S3D_ARCH_EXIT_MS = 230f

/** Non-snapshot mutable holder so DrawScope NEVER writes to Compose MutableState! */
private class Stage3DMutableRef {
    var lastScene: Scene3DSnapshot? = null
    var previousElevatedArchIds: Set<Long> = emptySet()
    var previousSpanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap()
    var scrollVelocityDpPerSec: Float = 0f
}

private data class Arch3DAnimEntry(
    var progress: Float,
    var target: Float,
    var lastNanos: Long
)

/**
 * Smooth 320ms lift / 230ms dissolve animation tracker for 3D frosted-crystal arches.
 * Runs a frame-synced `withFrameNanos` loop ONLY while arches are transitioning (0 idle redraws!).
 */
private class Arch3DLiftTracker {
    private var initialized: Boolean = false
    private val entries = LinkedHashMap<Long, Arch3DAnimEntry>()
    val exitingTaskIds = HashSet<Long>()
    var hasActiveTransitions: Boolean = false
        private set

    fun syncActiveIds(activeIds: Set<Long>, nowNanos: Long): Boolean {
        if (!initialized) {
            initialized = true
            entries.clear()
            exitingTaskIds.clear()
            for (id in activeIds) {
                entries[id] = Arch3DAnimEntry(progress = 1f, target = 1f, lastNanos = nowNanos)
            }
            hasActiveTransitions = false
            return false
        }
        for (id in activeIds) {
            val e = entries[id]
            if (e == null) {
                entries[id] = Arch3DAnimEntry(progress = 0.01f, target = 1f, lastNanos = nowNanos)
            } else {
                e.target = 1f
            }
        }
        for ((id, e) in entries) {
            if (id !in activeIds) {
                e.target = 0f
            }
        }
        recomputeFlags()
        return hasActiveTransitions
    }

    fun advance(nowNanos: Long): Boolean {
        if (entries.isEmpty()) {
            exitingTaskIds.clear()
            hasActiveTransitions = false
            return false
        }
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val (_, e) = iter.next()
            val dtMs = ((nowNanos - e.lastNanos).coerceIn(0L, 48_000_000L)) / 1_000_000f
            e.lastNanos = nowNanos
            if (e.target > e.progress) {
                e.progress = (e.progress + dtMs / S3D_ARCH_ENTER_MS).coerceAtMost(1f)
            } else if (e.target < e.progress) {
                e.progress = (e.progress - dtMs / S3D_ARCH_EXIT_MS).coerceAtLeast(0f)
            }
            if (e.target <= 0f && e.progress <= 0.005f) {
                iter.remove()
            }
        }
        recomputeFlags()
        return hasActiveTransitions
    }

    fun easedLift(taskId: Long): Float {
        val e = entries[taskId] ?: return 1f
        val p = e.progress.coerceIn(0f, 1f)
        return if (e.target >= 0.5f) {
            val inv = 1f - p
            1f - inv * inv * inv // Silky cubic ease-out lift
        } else {
            p * p * (3f - 2f * p) // Smoothstep crystal dissolve
        }
    }

    private fun recomputeFlags() {
        exitingTaskIds.clear()
        var animating = false
        for ((id, e) in entries) {
            if (e.target <= 0f && e.progress > 0.005f) {
                exitingTaskIds.add(id)
                animating = true
            } else if (abs(e.target - e.progress) > 0.002f) {
                animating = true
            }
        }
        hasActiveTransitions = animating
    }
}

/** Pre-allocated scratch buffers for zero-allocation smooth 3D Bezier curve drawing. */
private class Scratch3DBuffers(maxPts: Int = 128) {
    val ax = FloatArray(maxPts)
    val ay = FloatArray(maxPts)
    val bx = FloatArray(maxPts)
    val by = FloatArray(maxPts)
    val cx = FloatArray(maxPts)
    val cy = FloatArray(maxPts)
    val dx = FloatArray(maxPts)
    val dy = FloatArray(maxPts)
}

/**
 * Brand-new v8.0.0 3D「浮光时台 · 立体浮雕时间舞台」:
 * - Telephoto gentle oblique 3D architectural glass stage (eye-comfortable, zero text skew)
 * - Stepped frosted-glass day terraces + sculpted thick luminous 3D time-ribbon across all 5 curve styles
 * - Translucent `此刻 HH:mm` vertical glass blade with glowing cyan seam
 * - Floating 3D emerald orbs & faceted coral diamonds on slender stems with soft ground shadows + upright billboard micro-labels
 * - Human-attention / viewport / zoom-adaptive 3D frosted-glass rainbow arches (strictly <= 2 non-crossing arches,
 *   never dumping all arches at once; inactive spans rest cleanly as recessed glass rails on the terrace!)
 * - Single-hand vertical inertial scroll + gentle node snap + ±22° horizontal drag spring-back peek (with angle lock)
 *   + lifecycle-safe optional ±3.5° gyroscope micro-parallax + two-finger pinch zoom
 * - Focal Z-levitated flattened pebble card + right-edge Mini-Map Scrubber + one-hand steppers
 */
@Composable
fun Sculpted3DTimelineView(
    layout: WaveTimelineLayout,
    curveStyle: WaveCurveStyle,
    nowMillis: Long,
    focusedTaskId: Long?,
    enableGyroParallax: Boolean,
    showFloatingArches: Boolean,
    scrollToNowSignal: SharedFlow<Unit>,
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
    val isDark = waveColors.canvasBackgroundTop.luminance() < 0.45f
    val density = LocalDensity.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val coroutineScope = rememberCoroutineScope()
    val zoneId = remember { ZoneId.systemDefault() }
    val clockFmt = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }

    // Camera & motion state (Animatables read in Canvas DrawScope -> 0 recompositions during scroll/peek/morph!)
    val scrollWorldY = remember { Animatable(0f) }
    val dragYawDeg = remember { Animatable(0f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var isAngleLocked by remember { mutableStateOf(false) }
    var isScrubbingMiniMap by remember { mutableStateOf(false) }
    var isBallisticFling by remember { mutableStateOf(false) }
    val scrollVelocityState = remember { mutableFloatStateOf(0f) }
    var pinnedFocalColIndex by remember { mutableStateOf<Int?>(null) }
    var hasInitializedScroll by remember { mutableStateOf(false) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    var yawJob by remember { mutableStateOf<Job?>(null) }

    // Non-snapshot mutable ref for DrawScope scene + arch hysteresis + instantaneous velocity (ZERO per-frame recomposition!)
    val stageRef = remember { Stage3DMutableRef() }
    val archLiftTracker = remember { Arch3DLiftTracker() }
    val archAnimWake = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val archAnimFrameNs = remember { mutableLongStateOf(0L) }
    val scratchBuffers = remember { Scratch3DBuffers(128) }

    // Smooth animated focus spotlight dimming (0f = normal, 1f = focused task active -> silky 220ms transition!)
    val focusDimAnim by animateFloatAsState(
        targetValue = if (focusedTaskId != null) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "s3d_focus_dim"
    )

    // Frame-synced 3D arch lift/dissolve animation pump (ONLY runs during transitions -> 0 idle GPU frames!)
    LaunchedEffect(Unit) {
        archAnimWake.collect {
            while (archLiftTracker.hasActiveTransitions) {
                withFrameNanos { frameNs ->
                    archLiftTracker.advance(frameNs)
                    archAnimFrameNs.longValue = frameNs
                }
            }
        }
    }

    fun updateScrollVelocity(velDpPerSec: Float) {
        val absV = abs(velDpPerSec)
        stageRef.scrollVelocityDpPerSec = absV
        if (abs(scrollVelocityState.floatValue - absV) > 40f || absV == 0f) {
            scrollVelocityState.floatValue = absV
        }
        val ballisticNow = absV >= TimelineNavigationEngine.BALLISTIC_FLING_SPEED_DP_S
        if (isBallisticFling != ballisticNow) {
            isBallisticFling = ballisticNow
        }
    }

    // Gyroscope micro-parallax (±3.5° yaw, ±2.5° pitch), lifecycle-safe & zero recomposition!
    val gyroYawDegState = remember { mutableFloatStateOf(0f) }
    val gyroPitchDegState = remember { mutableFloatStateOf(0f) }

    DisposableEffect(enableGyroParallax, lifecycleOwner) {
        if (!enableGyroParallax) {
            gyroYawDegState.floatValue = 0f
            gyroPitchDegState.floatValue = 0f
            onDispose {}
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (sensorManager == null || rotationSensor == null) {
                gyroYawDegState.floatValue = 0f
                gyroPitchDegState.floatValue = 0f
                onDispose {}
            } else {
                val rotMatrix = FloatArray(9)
                val orientation = FloatArray(3)
                var baseRoll: Float? = null
                var basePitch: Float? = null
                var registered = false

                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientation)
                        val pitch = orientation[1]
                        val roll = orientation[2]
                        if (baseRoll == null || basePitch == null) {
                            baseRoll = roll
                            basePitch = pitch
                            return
                        }
                        fun wrapPi(rad: Float): Float {
                            var a = rad
                            val twoPi = (2.0 * PI).toFloat()
                            val pi = PI.toFloat()
                            while (a > pi) a -= twoPi
                            while (a < -pi) a += twoPi
                            return a
                        }
                        val dRoll = wrapPi(roll - baseRoll!!)
                        val dPitch = wrapPi(pitch - basePitch!!)
                        val dRollDeg = (dRoll * (180.0 / PI)).toFloat()
                        val dPitchDeg = (dPitch * (180.0 / PI)).toFloat()
                        val targetYaw = (dRollDeg * 0.22f).coerceIn(-S3D_MAX_GYRO_YAW_DEG, S3D_MAX_GYRO_YAW_DEG)
                        val targetPitch = (dPitchDeg * 0.16f).coerceIn(-S3D_MAX_GYRO_PITCH_DEG, S3D_MAX_GYRO_PITCH_DEG)
                        // Gentle low-pass smoothing + idle deadband (avoids 50Hz GPU wakeups when phone rests still!)
                        val nextYaw = gyroYawDegState.floatValue + (targetYaw - gyroYawDegState.floatValue) * 0.14f
                        val nextPitch = gyroPitchDegState.floatValue + (targetPitch - gyroPitchDegState.floatValue) * 0.14f
                        if (abs(nextYaw - gyroYawDegState.floatValue) > 0.015f) {
                            gyroYawDegState.floatValue = nextYaw
                        }
                        if (abs(nextPitch - gyroPitchDegState.floatValue) > 0.015f) {
                            gyroPitchDegState.floatValue = nextPitch
                        }
                        baseRoll = wrapPi(baseRoll!! + dRoll * 0.004f)
                        basePitch = wrapPi(basePitch!! + dPitch * 0.004f)
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                fun registerSensor() {
                    if (!registered) {
                        runCatching {
                            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
                            registered = true
                        }
                    }
                }

                fun unregisterSensor() {
                    if (registered) {
                        runCatching { sensorManager.unregisterListener(listener) }
                        registered = false
                    }
                }

                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> registerSensor()
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregisterSensor()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    registerSensor()
                }
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    unregisterSensor()
                }
            }
        }
    }

    // Atomic MorphPair state machine (zero frame-0 flash, zero recompositions during curve style morph!)
    var morphPair by remember { mutableStateOf(StyleMorphPair(curveStyle, curveStyle)) }
    val morphAnim = remember { Animatable(1f) }
    val pendingStyleSwitch = curveStyle != morphPair.toStyle
    val effectiveFromStyle = if (pendingStyleSwitch) morphPair.toStyle else morphPair.fromStyle
    val effectiveToStyle = curveStyle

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

    // Lightweight dynamic kinetic animations (ONLY read in Dynamic Overlay Canvas!)
    val infiniteTransition = rememberInfiniteTransition(label = "sculpted_3d_kinetic")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "s3d_pulse"
    )
    val flowPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "s3d_flow"
    )
    // Nimble living bounce cycle (~1.15s) for the flowing `此刻` light-orb & ground-impact ripples (ONLY read in Layer B!)
    val bouncePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "s3d_now_bounce"
    )

    // Precomputed world geometry (recomputes ONLY when layout or zoom changes — NEVER on scroll/focus!)
    val world = remember(layout, zoomScale, zoneId) {
        Sculpted3DEngine.computeWorldGeometry(layout, zoomScale, zoneId)
    }

    // Initialize camera at NOW once
    LaunchedEffect(layout.nodes.isNotEmpty(), world.nowWorldY) {
        if (!hasInitializedScroll && layout.nodes.isNotEmpty()) {
            hasInitializedScroll = true
            scrollWorldY.snapTo(world.nowWorldY)
        }
    }

    // Latest refs for decoupled LaunchedEffect(Unit) & pointerInput(Unit) coroutines (NEVER stale, NEVER cancel in-flight scrolls!)
    val latestWorld by rememberUpdatedState(world)
    val latestLayout by rememberUpdatedState(layout)
    val latestNowMillis by rememberUpdatedState(nowMillis)
    val latestFocusedTaskId by rememberUpdatedState(focusedTaskId)
    val latestOnFocalDay by rememberUpdatedState(onFocalEpochDayChanged)
    val latestIsAngleLocked by rememberUpdatedState(isAngleLocked)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestOnNodeClick by rememberUpdatedState(onNodeClick)
    val latestOnNodeFocusToggle by rememberUpdatedState(onNodeFocusToggle)
    val latestOnOpenCluster by rememberUpdatedState(onOpenSimultaneousCluster)

    fun applyAnchoredZoom3D(targetZoom: Float) {
        val clamped = targetZoom.coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM)
        if (abs(clamped - latestZoom) < 0.0005f) return
        val oldWorld = latestWorld
        val newWorld = Sculpted3DEngine.computeWorldGeometry(latestLayout, clamped, zoneId)
        val remappedY = Sculpted3DEngine.remapScrollWorldYForZoom(
            oldScrollWorldY = scrollWorldY.value,
            oldWorld = oldWorld,
            newWorld = newWorld
        )
        scrollJob?.cancel()
        zoomScale = clamped
        coroutineScope.launch { scrollWorldY.snapTo(remappedY) }
    }

    fun animateScrollToWorldY(targetY: Float, pinColIdx: Int? = null) {
        val w = latestWorld
        val clamped = targetY.coerceIn(w.minWorldY, w.maxWorldY)
        scrollJob?.cancel()
        updateScrollVelocity(0f)
        if (pinColIdx != null) pinnedFocalColIndex = pinColIdx
        scrollJob = coroutineScope.launch {
            scrollWorldY.animateTo(
                targetValue = clamped,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    // Decoupled scroll-to-NOW collector
    LaunchedEffect(Unit) {
        scrollToNowSignal.collect {
            pinnedFocalColIndex = null
            animateScrollToWorldY(latestWorld.nowWorldY)
        }
    }

    // Unified structured Jump Request handler (Target Locator, Detail focus, Deep links!)
    LaunchedEffect(pendingJumpRequest, layout, world) {
        val req = pendingJumpRequest ?: return@LaunchedEffect
        val resolved = TimelineNavigationEngine.resolveJumpTarget(req, layout, nowMillis) ?: return@LaunchedEffect
        val targetWorldY = if (resolved.columnIndex != null && resolved.columnIndex in world.columnWorldYs.indices) {
            world.columnWorldYs[resolved.columnIndex]
        } else {
            Sculpted3DEngine.mapXDpToWorldY(
                xDp = resolved.targetXDp,
                columns = layout.timeColumns,
                columnWorldYs = world.columnWorldYs,
                worldScale = 0.92f * zoomScale.coerceIn(0.32f, 2.50f)
            )
        }
        animateScrollToWorldY(targetWorldY, pinColIdx = if (resolved.popCard) resolved.columnIndex else null)
        onConsumeJumpRequest(req.requestId)
    }

    // Zero-recomposition scroll-synced dynamic top-left header date!
    val dateAnchors = remember(world, layout.timeColumns, nowMillis) {
        TimelineNavigationEngine.buildMergedDateAnchors(
            columnPositionsPx = world.columnWorldYs,
            columnTimestampsMillis = layout.timeColumns.map { it.timestampMillis },
            nowPosPx = world.nowWorldY,
            nowMillis = nowMillis
        )
    }
    val latestDateAnchors by rememberUpdatedState(dateAnchors)
    LaunchedEffect(Unit) {
        snapshotFlow {
            TimelineNavigationEngine.resolveFocalEpochDay(
                focalPosPx = scrollWorldY.value,
                anchors = latestDateAnchors,
                fallbackMillis = latestNowMillis,
                zoneId = zoneId
            )
        }.distinctUntilChanged().collect { epochDay ->
            latestOnFocalDay(epochDay)
        }
    }

    // Pre-measured text layouts (NO scroll/zoom dependency -> 0 TextMeasurer calls during 120fps scroll!)
    val terraceLabelStyle = remember(isDark) {
        TextStyle(
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            color = if (isDark) Color(0x99CBD5E1) else Color(0x99475569)
        )
    }
    val nowBladeTextStyle = remember(isDark) {
        TextStyle(
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            color = if (isDark) Color(0xFFF0F9FF) else Color(0xFF0C4A6E)
        )
    }
    val billboardClockStyle = remember(isDark) {
        TextStyle(
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
        )
    }
    val billboardTitleStyle = remember(isDark) {
        TextStyle(
            fontSize = 11.sp,
            lineHeight = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDark) Color(0xFFE2E8F0) else Color(0xFF0F172A)
        )
    }
    val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
    val nowBladeLabelText = remember(nowMinuteBucket, zoneId) {
        val clock = Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFmt)
        "此刻 $clock"
    }
    val nowBladeTextLayout = remember(nowBladeLabelText, nowBladeTextStyle, textMeasurer) {
        textMeasurer.measure(nowBladeLabelText, nowBladeTextStyle)
    }
    val billboardLayouts = remember(layout.timeColumns, focusedTaskId, isDark, textMeasurer) {
        layout.timeColumns.mapIndexed { idx, col ->
            val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
            val clock = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFmt)
            val title = if (col.nodes.size >= 2) {
                "${lead.taskWithDetails.task.title.take(5)} +${col.nodes.size - 1}"
            } else {
                lead.taskWithDetails.task.title.take(7)
            }
            idx to (
                textMeasurer.measure(clock, billboardClockStyle) to
                    textMeasurer.measure(title, billboardTitleStyle)
                )
        }.toMap()
    }
    val terraceLabelCache = remember(isDark, textMeasurer) { HashMap<String, TextLayoutResult>() }

    // Pre-allocated scratch paths for ZERO allocation inside 120fps DrawScope!
    val scratchPath1 = remember { Path() }
    val scratchPath2 = remember { Path() }

    // Mini-map markers (rebuilt only when layout/focus changes, NEVER on scroll!)
    val miniMapMarkers = remember(world, layout.timeColumns, focusedTaskId, nowMinuteBucket) {
        val totalSpan = (world.maxWorldY - world.minWorldY).coerceAtLeast(1f)
        val today = Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
        layout.timeColumns.mapIndexed { idx, col ->
            val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
            val task = lead.taskWithDetails.task
            val colorArgb = lead.taskWithDetails.category?.colorHex
                ?: if (lead.nodeType == TimelineNodeType.START) 0xFF10B981L else 0xFFF43F5EL
            val dt = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId)
            val dayTxt = TimelineNavigationEngine.formatHeaderDateLabel(dt.toLocalDate(), today)
            MiniMapMarkerDot(
                normalizedPos = ((world.columnWorldYs[idx] - world.minWorldY) / totalSpan).coerceIn(0f, 1f),
                colorArgb = colorArgb,
                isUrgent = !task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL),
                isCompleted = task.isCompleted,
                previewTitle = task.title,
                previewTime = "$dayTxt ${dt.format(clockFmt)}"
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            lerp(waveColors.canvasBackgroundTop, Color(0xFF060E1F), 0.62f),
                            lerp(waveColors.canvasBackgroundBottom, Color(0xFF0E1E3C), 0.52f),
                            Color(0xFF0A162D),
                            Color(0xFF040914)
                        )
                    } else {
                        listOf(
                            lerp(waveColors.canvasBackgroundTop, Color(0xFFE3EEF9), 0.52f),
                            lerp(waveColors.canvasBackgroundBottom, Color(0xFFF4F9FF), 0.56f),
                            Color(0xFFEBF3FC),
                            Color(0xFFDCE9F7)
                        )
                    }
                )
            )
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val densityPx = density.density

        // Unified mobile gesture handler:
        // - 1-finger vertical scroll + inertial fling + gentle node snap
        // - 1-finger horizontal drag ±22° spring-back 3D peek (respects angle lock)
        // - 2-finger pinch zoom (0.38x ~ 2.20x)
        // - Tap beacon to levitate focal card (or open detail if already focused/levitated); long-press to toggle focus spotlight
        val gestureModifier = Modifier.pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val downPos = firstDown.position
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(firstDown.uptimeMillis, downPos)

                var gestureMode = 0 // 0=undecided, 1=verticalScroll, 2=horizontalPeek, 3=pinch
                var longPressTriggered = false
                var prevMoveUptimeMs = firstDown.uptimeMillis
                val longPressJob = coroutineScope.launch {
                    kotlinx.coroutines.delay(longPressTimeoutMs)
                    if (gestureMode == 0) {
                        val hit = stageRef.lastScene?.let { scene ->
                            Sculpted3DEngine.hitTestBeacon(downPos.x, downPos.y, scene.beacons, 36.dp.toPx())
                        }
                        if (hit != null) {
                            longPressTriggered = true
                            val lead = TimelineNavigationEngine.promoteFocusedInColumn(hit.column.nodes, latestFocusedTaskId).first()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnNodeFocusToggle(lead.taskWithDetails.task.id)
                        }
                    }
                }

                var totalDx = 0f
                var totalDy = 0f

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            longPressJob.cancel()
                            gestureMode = 3
                            val zChange = event.calculateZoom()
                            if (abs(zChange - 1f) > 0.001f) {
                                val targetZoom = (latestZoom * zChange).coerceIn(S3D_MIN_ZOOM, S3D_MAX_ZOOM)
                                if (abs(targetZoom - latestZoom) > 0.0005f) {
                                    val oldW = latestWorld
                                    val newW = Sculpted3DEngine.computeWorldGeometry(latestLayout, targetZoom, zoneId)
                                    val remappedY = Sculpted3DEngine.remapScrollWorldYForZoom(scrollWorldY.value, oldW, newW)
                                    scrollJob?.cancel()
                                    zoomScale = targetZoom
                                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        scrollWorldY.snapTo(remappedY)
                                    }
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        val change = pressed.first()
                        val pan = event.calculatePan()
                        totalDx += pan.x
                        totalDy += pan.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        if (gestureMode == 0 && hypot(totalDx, totalDy) > touchSlop) {
                            longPressJob.cancel()
                            if (abs(totalDx) > abs(totalDy) * 1.25f) {
                                gestureMode = 2
                                yawJob?.cancel()
                            } else {
                                gestureMode = 1
                                scrollJob?.cancel()
                                pinnedFocalColIndex = null
                            }
                        }

                        when (gestureMode) {
                            1 -> {
                                // Vertical scroll along 3D time axis (natural drag-up = move forward in time)
                                val worldDelta = -pan.y / (densityPx * 0.58f)
                                val w = latestWorld
                                val target = (scrollWorldY.value + worldDelta).coerceIn(w.minWorldY, w.maxWorldY)
                                val dtSec = ((change.uptimeMillis - prevMoveUptimeMs).coerceIn(4L, 64L)) / 1000f
                                prevMoveUptimeMs = change.uptimeMillis
                                updateScrollVelocity(abs(worldDelta) / dtSec)
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    scrollWorldY.snapTo(target)
                                }
                                change.consume()
                            }
                            2 -> {
                                // Horizontal 3D peek ±22°
                                val yawDelta = (pan.x / (viewportWidthPx * 0.42f)) * S3D_MAX_DRAG_YAW_DEG
                                val nextYaw = (dragYawDeg.value + yawDelta).coerceIn(-S3D_MAX_DRAG_YAW_DEG, S3D_MAX_DRAG_YAW_DEG)
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    dragYawDeg.snapTo(nextYaw)
                                }
                                change.consume()
                            }
                        }
                    }
                } finally {
                    longPressJob.cancel()
                }

                when (gestureMode) {
                    0 -> {
                        if (!longPressTriggered) {
                            val hit = stageRef.lastScene?.let { scene ->
                                Sculpted3DEngine.hitTestBeacon(downPos.x, downPos.y, scene.beacons, 36.dp.toPx())
                            }
                            if (hit != null) {
                                if (hit.isFocalBand) {
                                    if (hit.isSimultaneousCluster) {
                                        latestOnOpenCluster(hit.column)
                                    } else {
                                        latestOnNodeClick(hit.column.nodes.first().taskWithDetails.task.id)
                                    }
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    animateScrollToWorldY(hit.worldY, pinColIdx = hit.columnIndex)
                                }
                            } else {
                                val currentFocused = latestFocusedTaskId
                                if (currentFocused != null) {
                                    latestOnNodeFocusToggle(currentFocused)
                                }
                            }
                        }
                    }
                    1 -> {
                        // Inertial fling + gentle node snap when decelerating slowly!
                        val velPxPerSec = velocityTracker.calculateVelocity().y
                        val velWorldDpPerSec = -velPxPerSec / (densityPx * 0.58f)
                        updateScrollVelocity(velWorldDpPerSec)
                        val w = latestWorld
                        scrollJob?.cancel()
                        scrollJob = coroutineScope.launch {
                            try {
                                if (abs(velWorldDpPerSec) > 120f) {
                                    scrollWorldY.updateBounds(w.minWorldY, w.maxWorldY)
                                    scrollWorldY.animateDecay(
                                        initialVelocity = velWorldDpPerSec,
                                        animationSpec = exponentialDecay(frictionMultiplier = 1.45f)
                                    ) {
                                        updateScrollVelocity(velocity)
                                    }
                                }
                            } finally {
                                updateScrollVelocity(0f)
                            }
                            // Gentle magnetic dock onto nearby beacon if within 46dp!
                            val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(
                                focalPosPx = scrollWorldY.value,
                                columnPositionsPx = w.columnWorldYs,
                                maxRadiusPx = 46f
                            )
                            if (nearIdx != null) {
                                val snapTarget = w.columnWorldYs[nearIdx]
                                if (abs(snapTarget - scrollWorldY.value) > 1.5f) {
                                    scrollWorldY.animateTo(
                                        targetValue = snapTarget,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        }
                    }
                    2 -> {
                        // Spring back to 0° comfortable reading angle unless user locked angle!
                        if (!latestIsAngleLocked) {
                            yawJob?.cancel()
                            yawJob = coroutineScope.launch {
                                dragYawDeg.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessLow
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // LAYER A: 3D Architectural Stage Canvas (ZERO infinite animation reads -> 0 idle GPU redraws!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            // Read transition frame tick ONLY inside DrawScope (0 parent recompositions!)
            @Suppress("UNUSED_VARIABLE")
            val animTick = archAnimFrameNs.longValue
            val currentMorph = if (pendingStyleSwitch) 0f else morphAnim.value
            val camera = Camera3DConfig(
                viewportWidthPx = size.width,
                viewportHeightPx = size.height,
                density = densityPx,
                scrollWorldY = scrollWorldY.value,
                zoomScale = zoomScale,
                dragYawDeg = dragYawDeg.value,
                gyroYawDeg = gyroYawDegState.floatValue,
                gyroPitchDeg = gyroPitchDegState.floatValue
            )

            val nowNs = System.nanoTime()
            archLiftTracker.advance(nowNs)
            val scene = Sculpted3DEngine.buildScene(
                layout = layout,
                camera = camera,
                fromStyle = effectiveFromStyle,
                toStyle = effectiveToStyle,
                morphProgress = currentMorph,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId,
                pinnedFocalColumnIndex = pinnedFocalColIndex,
                scrollVelocityDpPerSec = if (isScrubbingMiniMap) Sculpted3DEngine.FLING_DAMPEN_VELOCITY_DP_S + 100f else stageRef.scrollVelocityDpPerSec,
                showFloatingArches = showFloatingArches,
                previousElevatedArchTaskIds = stageRef.previousElevatedArchIds,
                zoneId = zoneId,
                previousSpanStates = stageRef.previousSpanStates,
                exitingArchTaskIds = archLiftTracker.exitingTaskIds
            )
            stageRef.lastScene = scene
            stageRef.previousElevatedArchIds = scene.elevatedArchTaskIds
            stageRef.previousSpanStates = scene.spanStates
            if (archLiftTracker.syncActiveIds(scene.elevatedArchTaskIds, nowNs)) {
                archAnimWake.tryEmit(Unit)
            }

            // Dual-lobe soft architectural skylight & misty horizon bloom so translucent glass slabs breathe depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        waveColors.waveBaseStart.copy(alpha = if (isDark) 0.16f else 0.11f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.22f, size.height * 0.14f),
                    radius = size.width * 0.84f
                ),
                radius = size.width * 0.84f,
                center = Offset(size.width * 0.22f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        waveColors.waveBaseEnd.copy(alpha = if (isDark) 0.11f else 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.72f),
                    radius = size.width * 0.76f
                ),
                radius = size.width * 0.76f,
                center = Offset(size.width * 0.84f, size.height * 0.72f)
            )

            // 1. Chamfered Translucent Frosted-Glass Day Terraces (back-to-front; adaptive side wall on yaw peek!)
            val showLeftTerraceWall = camera.effectiveYawDeg > 0f
            scene.terraces.forEach { terrace ->
                val labelLayout = terraceLabelCache.getOrPut(terrace.label) {
                    textMeasurer.measure(terrace.label, terraceLabelStyle)
                }
                drawDayTerrace3D(
                    terrace = terrace,
                    showLeftSideWall = showLeftTerraceWall,
                    isDark = isDark,
                    waveColors = waveColors,
                    labelLayout = labelLayout,
                    scratchPath = scratchPath1
                )
            }

            // 2. Whisper-Thin Frosted Terrace Threads (folded short & non-elevated spans — ZERO muddy grooves!)
            scene.recessedRails.forEach { rail ->
                val dimAlpha = if (focusedTaskId != null && !rail.isFocused) (1f - 0.68f * focusDimAnim) else 1f
                drawRecessedRail3D(
                    rail = rail,
                    isDark = isDark,
                    focusDimAlpha = dimAlpha,
                    scratchPath = scratchPath1
                )
            }

            // 3. Seamless Liquid-Glass 3D Luminous Time-Ribbon (continuous smooth Bezier — ZERO blocky quad seams!)
            drawSculptedRibbon3D(
                samples = scene.ribbonSamples,
                effectiveYawDeg = camera.effectiveYawDeg,
                isDark = isDark,
                waveColors = waveColors,
                scratchPath1 = scratchPath1,
                scratchPath2 = scratchPath2,
                buf = scratchBuffers
            )

            // 4. Radiant Translucent Frosted-Crystal 3D Rainbow Arches (both exiting & active, with silky lift/dissolve!)
            scene.exitingArches.forEach { arch ->
                val lift = archLiftTracker.easedLift(arch.arc.taskId)
                if (lift > 0.01f) {
                    val dimAlpha = if (focusedTaskId != null && !arch.isFocused) (1f - 0.72f * focusDimAnim) else 1f
                    drawFrostedArch3D(
                        arch = arch,
                        liftProgress = lift,
                        focusDimAlpha = dimAlpha,
                        isDark = isDark,
                        waveColors = waveColors,
                        scratchPath1 = scratchPath1,
                        scratchPath2 = scratchPath2,
                        buf = scratchBuffers
                    )
                }
            }
            scene.elevatedArches.forEach { arch ->
                val lift = archLiftTracker.easedLift(arch.arc.taskId)
                val dimAlpha = if (focusedTaskId != null && !arch.isFocused) (1f - 0.72f * focusDimAnim) else 1f
                drawFrostedArch3D(
                    arch = arch,
                    liftProgress = lift,
                    focusDimAlpha = dimAlpha,
                    isDark = isDark,
                    waveColors = waveColors,
                    scratchPath1 = scratchPath1,
                    scratchPath2 = scratchPath2,
                    buf = scratchBuffers
                )
            }

            // 5. Subtle glowing cyan cross-seam on ribbon marking the flowing `此刻` anchor (living orb bounces in Layer B!)
            scene.nowBlade?.let { blade ->
                drawLine(
                    color = waveColors.nowBeaconColor.copy(alpha = if (isDark) 0.24f else 0.16f),
                    start = Offset(blade.seamLeft.x, blade.seamLeft.y),
                    end = Offset(blade.seamRight.x, blade.seamRight.y),
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = waveColors.nowBeaconColor.copy(alpha = 0.65f),
                    start = Offset(blade.seamLeft.x, blade.seamLeft.y),
                    end = Offset(blade.seamRight.x, blade.seamRight.y),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 6. Floating 3D Emerald Orbs & Faceted Coral Diamonds + Slender Stems + Upright Billboard Micro-Labels
            scene.beacons.forEach { beacon ->
                val layouts = billboardLayouts[beacon.columnIndex]
                drawFloatingBeacon3D(
                    beacon = beacon,
                    focusDimAnim = focusDimAnim,
                    isDark = isDark,
                    waveColors = waveColors,
                    clockLayout = layouts?.first,
                    titleLayout = layouts?.second,
                    scratchPath = scratchPath1
                )
            }
        }

        // LAYER B: Lightweight Dynamic Kinetic Overlay Canvas
        // - Living bouncing `此刻` light-orb flowing smoothly in real time + 3D perspective ground-impact ripples & sparks!
        // - Urgent beacon radar rings & flowing progress pearls along cylindrical 3D arches!
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pulse = pulseProgressState.value
            val flow = flowPhaseState.value
            val bouncePhase = bouncePhaseState.value
            // Read camera/morph/gyro/arch tick states so overlay stays locked to Layer A
            @Suppress("UNUSED_VARIABLE")
            val syncTick = scrollWorldY.value + dragYawDeg.value + morphAnim.value + zoomScale +
                gyroYawDegState.floatValue + gyroPitchDegState.floatValue + (archAnimFrameNs.longValue and 0xFFL)
            val scene = stageRef.lastScene ?: return@Canvas
            val cam = scene.camera
            val curMorph = if (pendingStyleSwitch) 0f else morphAnim.value

            // Urgent beacon subtle radar ring pulse
            scene.beacons.forEach { b ->
                if (!b.isCompleted && !b.isDimmed &&
                    (b.urgency == TaskUrgency.OVERDUE || b.urgency == TaskUrgency.CRITICAL)
                ) {
                    val accent = if (b.urgency == TaskUrgency.OVERDUE) waveColors.overdueColor else waveColors.deadlineNodeColor
                    val r = (9f + 13f * pulse) * densityPx * b.headCenter.scale
                    drawCircle(
                        color = accent.copy(alpha = (1f - pulse) * 0.42f),
                        radius = r,
                        center = Offset(b.headCenter.x, b.headCenter.y),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
            }

            // Moving luminous pearl along in-progress cylindrical 3D arches (respects liftProgress!)
            scene.elevatedArches.forEach { arch ->
                val lift = archLiftTracker.easedLift(arch.arc.taskId)
                val curve = if (arch.centerCurve.size >= 2) arch.centerCurve else arch.outerCurve
                if (lift > 0.35f && arch.arc.isInProgress && !arch.arc.isCompleted && curve.size >= 2) {
                    val fIdx = (flow * curve.lastIndex).toInt().coerceIn(0, curve.lastIndex)
                    val pt = curve[fIdx]
                    val basePt = arch.groundBaseCurve.getOrNull(fIdx) ?: pt
                    val px = basePt.x + (pt.x - basePt.x) * lift
                    val py = basePt.y + (pt.y - basePt.y) * lift
                    val catColor = Color(arch.arc.categoryColorHex)
                    drawCircle(color = catColor.copy(alpha = 0.48f * lift), radius = 6.2.dp.toPx(), center = Offset(px, py))
                    drawCircle(color = Color.White.copy(alpha = 0.96f * lift), radius = 2.4.dp.toPx(), center = Offset(px, py))
                }
            }

            // LIVING BOUNCING `此刻` (NOW) LIGHT-ORB: continuously glides with real-time flowing clock + gravity hop
            // + elastic squash-and-stretch + 3D perspective ground-impact ripples, caustic flash & starlight sparks!
            val liveNowMs = System.currentTimeMillis()
            val liveNowWorldY = TimelineNavigationEngine.interpolatePosAtTimestamp(
                timestampMillis = liveNowMs,
                anchors = scene.dateAnchors,
                fallbackPosPx = scene.world.nowWorldY
            )
            val visSpan = (size.height / densityPx.coerceAtLeast(0.75f)) / 0.48f
            if (abs(liveNowWorldY - cam.scrollWorldY) <= visSpan * 0.62f) {
                val liveNowWorldX = Sculpted3DEngine.evalRibbonWorldX(
                    worldY = liveNowWorldY,
                    columnWorldYs = scene.world.columnWorldYs,
                    halfWaveWorldDp = scene.world.halfWaveWorldDp,
                    fromStyle = effectiveFromStyle,
                    toStyle = effectiveToStyle,
                    morphProgress = curMorph
                )
                val bounce = TimelineNavigationEngine.computeBouncingNowOrbPhysics(bouncePhase)
                drawBouncingNowOrb3D(
                    nowWorldX = liveNowWorldX,
                    nowWorldY = liveNowWorldY,
                    camera = cam,
                    bounce = bounce,
                    isDark = isDark,
                    waveColors = waveColors,
                    textLayout = nowBladeTextLayout,
                    scratchPath = scratchPath2
                )
            }
        }

        // LAYER C: Continuous Scroll-Wave Focal Pebble Card ("滑到谁谁冒出来，滑过谁谁冒下去"，永不在普通滑动时突兀消失!)
        val dockedFocalBloom by remember(world, layout.timeColumns, pinnedFocalColIndex, isScrubbingMiniMap) {
            derivedStateOf {
                if (isScrubbingMiniMap) {
                    null
                } else {
                    val validPinned = pinnedFocalColIndex?.takeIf {
                        it in world.columnWorldYs.indices &&
                            abs(world.columnWorldYs[it] - scrollWorldY.value) <= 145f
                    }
                    TimelineNavigationEngine.computeDockedFocalBloom(
                        focalPosPx = scrollWorldY.value,
                        columnPositionsPx = world.columnWorldYs,
                        outerRadiusPx = Sculpted3DEngine.FOCAL_BAND_RADIUS_DP,
                        innerPlateauPx = Sculpted3DEngine.FOCAL_BAND_RADIUS_DP * 0.24f,
                        pinnedColumnIndex = validPinned
                    )
                }
            }
        }
        val focalColumn = dockedFocalBloom?.let { layout.timeColumns.getOrNull(it.columnIndex) }
        val showFocalCard = focalColumn != null

        // Velocity glide banner ONLY during extreme ballistic fling (> 2400 dp/s)
        val showFlingGlide = isBallisticFling && !isScrubbingMiniMap
        val glidePreview by remember(showFlingGlide, layout.timeColumns, world, dateAnchors, nowMinuteBucket) {
            derivedStateOf {
                if (!showFlingGlide || layout.timeColumns.isEmpty()) null
                else {
                    val ts = TimelineNavigationEngine.interpolateTimestampAtPos(scrollWorldY.value, dateAnchors, nowMillis)
                    val d = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
                    val today = Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
                    val dateTxt = TimelineNavigationEngine.formatHeaderDateLabel(d, today)
                    val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(scrollWorldY.value, world.columnWorldYs, 180f)
                    val title = nearIdx?.let { layout.timeColumns[it].nodes.firstOrNull()?.taskWithDetails?.task?.title }
                    dateTxt to title
                }
            }
        }
        val topHudClearanceDp = if (focusedTaskId != null) 46.dp else 10.dp
        VelocityGlidePreviewPill(
            visible = glidePreview != null,
            dateText = glidePreview?.first.orEmpty(),
            taskTitle = glidePreview?.second,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topHudClearanceDp)
        )

        // Off-screen paired endpoint jump shortcut pill (clears BOTH top Focus Pill AND bottom Levitation Pebble Card!)
        val activeTaskIdForPair = focusedTaskId ?: focalColumn?.let {
            TimelineNavigationEngine.promoteFocusedInColumn(it.nodes, focusedTaskId).firstOrNull()?.taskWithDetails?.task?.id
        }
        val viewportWorldSpan = (viewportHeightPx / densityPx.coerceAtLeast(0.75f)) / 0.52f
        val offscreenEndpoint by remember(activeTaskIdForPair, layout.spanArcs, world, viewportWorldSpan, zoomScale) {
            derivedStateOf {
                TimelineNavigationEngine.findOffscreenPairedEndpoint(
                    activeTaskId = activeTaskIdForPair,
                    spanArcs = layout.spanArcs,
                    nodes = layout.nodes,
                    mapPosPx = { xDp ->
                        Sculpted3DEngine.mapXDpToWorldY(
                            xDp = xDp,
                            columns = layout.timeColumns,
                            columnWorldYs = world.columnWorldYs,
                            worldScale = 0.92f * zoomScale.coerceIn(0.32f, 2.50f)
                        )
                    },
                    viewportStartPx = scrollWorldY.value - viewportWorldSpan * 0.44f,
                    viewportEndPx = scrollWorldY.value + viewportWorldSpan * 0.44f,
                    zoneId = zoneId
                )
            }
        }
        AnimatedVisibility(
            visible = offscreenEndpoint != null && !isScrubbingMiniMap && glidePreview == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(
                    if (offscreenEndpoint?.direction == OffscreenDirection.BEFORE) Alignment.TopCenter
                    else Alignment.BottomCenter
                )
                .padding(
                    top = if (offscreenEndpoint?.direction == OffscreenDirection.BEFORE) topHudClearanceDp else 0.dp,
                    bottom = if (offscreenEndpoint?.direction == OffscreenDirection.AFTER) {
                        if (showFocalCard) 152.dp else 56.dp
                    } else 0.dp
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

        // Continuous Scroll-Wave Levitated 0° Flat Frosted Pebble Card in lower thumb zone (GPU graphicsLayer bloom!)
        dockedFocalBloom?.let { dock ->
            val col = layout.timeColumns.getOrNull(dock.columnIndex)
            if (col != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 18.dp, end = 42.dp, bottom = 54.dp)
                        .graphicsLayer {
                            val b = dock.bloom.coerceIn(0f, 1f)
                            val flingAlpha = TimelineNavigationEngine.computeBallisticFlingCardAlpha(scrollVelocityState.floatValue)
                            val scale = 0.88f + 0.12f * b
                            scaleX = scale
                            scaleY = scale
                            alpha = b * flingAlpha
                            translationY = (1f - b) * 26.dp.toPx() + dock.signedOffset * 5.dp.toPx()
                        }
                ) {
                    FocalLevitationPebbleCard3D(
                        column = col,
                        nowMillis = nowMillis,
                        focusedTaskId = focusedTaskId,
                        isDark = isDark,
                        onOpenDetail = onNodeClick,
                        onToggleFocus = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onNodeFocusToggle(id)
                        },
                        onToggleComplete = onToggleComplete,
                        onOpenCluster = { onOpenSimultaneousCluster(col) }
                    )
                }
            }
        }

        // Right-edge Panoramic Mini-Map Scrubber (reads scrollWorldY inside DrawScope -> 0 parent recompositions!)
        val totalSpan = (world.maxWorldY - world.minWorldY).coerceAtLeast(1f)
        val nowNorm = ((world.nowWorldY - world.minWorldY) / totalSpan).coerceIn(0f, 1f)

        TimelineMiniMapScrubber(
            isVertical = true,
            markers = miniMapMarkers,
            nowNormalizedPos = nowNorm,
            viewportStartNormProvider = {
                ((scrollWorldY.value - viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(0f, 1f)
            },
            viewportEndNormProvider = {
                val s = ((scrollWorldY.value - viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(0f, 1f)
                ((scrollWorldY.value + viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(s, 1f)
            },
            onScrubToNormalized = { norm ->
                val targetY = world.minWorldY + totalSpan * norm.coerceIn(0f, 1f)
                pinnedFocalColIndex = null
                scrollJob?.cancel()
                coroutineScope.launch { scrollWorldY.snapTo(targetY) }
            },
            onScrubStateChanged = { scrubbing ->
                isScrubbingMiniMap = scrubbing
                if (!scrubbing) {
                    updateScrollVelocity(0f)
                    val near = TimelineNavigationEngine.findNearestFocalColumnIndex(
                        scrollWorldY.value,
                        world.columnWorldYs,
                        90f
                    )
                    if (near != null) {
                        animateScrollToWorldY(world.columnWorldYs[near], pinColIdx = near)
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.56f)
                .padding(end = 6.dp)
        )

        // Bottom One-Hand HUD: `[‹ 上一要点 | 锁角 | 下一要点 ›]` + compact Zoom pill (derivedStateOf -> 0 per-pixel recomposition!)
        val prevColIdx by remember(world) {
            derivedStateOf {
                TimelineNavigationEngine.findPrevColumnIndex(scrollWorldY.value, world.columnWorldYs, deadzonePx = 12f)
            }
        }
        val nextColIdx by remember(world) {
            derivedStateOf {
                TimelineNavigationEngine.findNextColumnIndex(scrollWorldY.value, world.columnWorldYs, deadzonePx = 12f)
            }
        }

        TimelineQuickStepperHud(
            canStepPrev = prevColIdx != null,
            canStepNext = nextColIdx != null,
            onStepPrev = {
                prevColIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    animateScrollToWorldY(world.columnWorldYs[idx], pinColIdx = idx)
                }
            },
            onStepNext = {
                nextColIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    animateScrollToWorldY(world.columnWorldYs[idx], pinColIdx = idx)
                }
            },
            showAngleLock = true,
            isAngleLocked = isAngleLocked,
            onToggleAngleLock = {
                isAngleLocked = !isAngleLocked
                if (!isAngleLocked && abs(dragYawDeg.value) > 0.5f) {
                    yawJob?.cancel()
                    yawJob = coroutineScope.launch {
                        dragYawDeg.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                        )
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 8.dp)
        )

        ZoomControlsPill(
            zoomScale = zoomScale,
            minZoom = S3D_MIN_ZOOM,
            maxZoom = S3D_MAX_ZOOM,
            onZoomOut = { applyAnchoredZoom3D(zoomScale - 0.18f) },
            onResetZoom = { applyAnchoredZoom3D(1f) },
            onZoomIn = { applyAnchoredZoom3D(zoomScale + 0.18f) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 8.dp)
        )
    }
}

private fun fillQuadPath(
    path: Path,
    p0: ProjectedPoint3D,
    p1: ProjectedPoint3D,
    p2: ProjectedPoint3D,
    p3: ProjectedPoint3D
): Path {
    path.reset()
    path.moveTo(p0.x, p0.y)
    path.lineTo(p1.x, p1.y)
    path.lineTo(p2.x, p2.y)
    path.lineTo(p3.x, p3.y)
    path.close()
    return path
}

/**
 * Builds a sleek chamfered / rounded-corner projected quad using smooth quadratic corner fillets
 * so 3D architectural glass terraces & blades NEVER look like harsh jagged grey polygons!
 */
private fun fillRoundedQuadPath(
    path: Path,
    x0: Float, y0: Float,
    x1: Float, y1: Float,
    x2: Float, y2: Float,
    x3: Float, y3: Float,
    maxCornerPx: Float
): Path {
    val xs = floatArrayOf(x0, x1, x2, x3)
    val ys = floatArrayOf(y0, y1, y2, y3)
    path.reset()
    for (i in 0 until 4) {
        val prev = (i + 3) and 3
        val next = (i + 1) and 3
        val vx = xs[i]
        val vy = ys[i]

        val dPrevX = xs[prev] - vx
        val dPrevY = ys[prev] - vy
        val lenPrev = hypot(dPrevX, dPrevY).coerceAtLeast(1f)
        val rPrev = min(maxCornerPx, lenPrev * 0.32f)

        val dNextX = xs[next] - vx
        val dNextY = ys[next] - vy
        val lenNext = hypot(dNextX, dNextY).coerceAtLeast(1f)
        val rNext = min(maxCornerPx, lenNext * 0.32f)

        val inX = vx + dPrevX * (rPrev / lenPrev)
        val inY = vy + dPrevY * (rPrev / lenPrev)
        val outX = vx + dNextX * (rNext / lenNext)
        val outY = vy + dNextY * (rNext / lenNext)

        if (i == 0) path.moveTo(inX, inY) else path.lineTo(inX, inY)
        path.quadraticTo(vx, vy, outX, outY)
    }
    path.close()
    return path
}

private fun fillExpandedRoundedQuadPath(
    path: Path,
    p0: ProjectedPoint3D,
    p1: ProjectedPoint3D,
    p2: ProjectedPoint3D,
    p3: ProjectedPoint3D,
    expandPx: Float,
    maxCornerPx: Float
): Path {
    val cx = (p0.x + p1.x + p2.x + p3.x) * 0.25f
    val cy = (p0.y + p1.y + p2.y + p3.y) * 0.25f
    fun push(p: ProjectedPoint3D): Pair<Float, Float> {
        val dx = p.x - cx
        val dy = p.y - cy
        val len = hypot(dx, dy).coerceAtLeast(1f)
        return (p.x + dx / len * expandPx) to (p.y + dy / len * expandPx)
    }
    val (x0, y0) = push(p0)
    val (x1, y1) = push(p1)
    val (x2, y2) = push(p2)
    val (x3, y3) = push(p3)
    return fillRoundedQuadPath(path, x0, y0, x1, y1, x2, y2, x3, y3, maxCornerPx + expandPx * 0.45f)
}

/** Appends a silky quadratic-Bezier midpoint spline to [path] with ZERO intermediate allocations. */
private fun appendSmoothMidpointCurve(
    path: Path,
    xs: FloatArray,
    ys: FloatArray,
    count: Int,
    moveToFirst: Boolean,
    reversed: Boolean = false
) {
    if (count < 2) return
    val startIdx = if (reversed) count - 1 else 0
    val step = if (reversed) -1 else 1
    var prevX = xs[startIdx]
    var prevY = ys[startIdx]
    if (moveToFirst) path.moveTo(prevX, prevY) else path.lineTo(prevX, prevY)
    var idx = startIdx + step
    var stepped = 1
    while (stepped < count) {
        val x = xs[idx]
        val y = ys[idx]
        val mx = (prevX + x) * 0.5f
        val my = (prevY + y) * 0.5f
        if (stepped == 1) {
            path.lineTo(mx, my)
        } else {
            path.quadraticTo(prevX, prevY, mx, my)
        }
        prevX = x
        prevY = y
        idx += step
        stepped++
    }
    path.lineTo(prevX, prevY)
}

private fun DrawScope.drawDayTerrace3D(
    terrace: DayTerrace3D,
    showLeftSideWall: Boolean,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    labelLayout: TextLayoutResult,
    scratchPath: Path
) {
    val cornerRadiusPx = 18.dp.toPx() * terrace.topFL.scale.coerceIn(0.8f, 1.15f)

    // 1. Radiant under-slab levitation glow (Today deck emits a subtle atmospheric sky-cyan underlight!)
    if (terrace.isToday) {
        drawPath(
            path = fillExpandedRoundedQuadPath(
                scratchPath, terrace.shadowBL, terrace.shadowBR, terrace.shadowFR, terrace.shadowFL,
                expandPx = 22.dp.toPx(), maxCornerPx = cornerRadiusPx + 8.dp.toPx()
            ),
            brush = Brush.verticalGradient(
                colors = listOf(
                    waveColors.waveBaseStart.copy(alpha = if (isDark) 0.16f else 0.10f),
                    waveColors.waveBaseEnd.copy(alpha = if (isDark) 0.10f else 0.06f)
                ),
                startY = min(terrace.shadowBL.y, terrace.shadowBR.y),
                endY = maxOf(terrace.shadowFL.y, terrace.shadowFR.y)
            )
        )
    }

    // 1b. 3-pass feathered ambient drop shadow so frosted glass terraces FLOAT effortlessly above backdrop!
    val sBase = if (isDark) Color(0xFF010510) else Color(0xFF0F172A)
    drawPath(
        path = fillExpandedRoundedQuadPath(
            scratchPath, terrace.shadowBL, terrace.shadowBR, terrace.shadowFR, terrace.shadowFL,
            expandPx = 12.dp.toPx(), maxCornerPx = cornerRadiusPx
        ),
        color = sBase.copy(alpha = if (isDark) 0.16f else 0.035f)
    )
    drawPath(
        path = fillExpandedRoundedQuadPath(
            scratchPath, terrace.shadowBL, terrace.shadowBR, terrace.shadowFR, terrace.shadowFL,
            expandPx = 5.5.dp.toPx(), maxCornerPx = cornerRadiusPx
        ),
        color = sBase.copy(alpha = if (isDark) 0.24f else 0.065f)
    )
    drawPath(
        path = fillExpandedRoundedQuadPath(
            scratchPath, terrace.shadowBL, terrace.shadowBR, terrace.shadowFR, terrace.shadowFL,
            expandPx = 0.5.dp.toPx(), maxCornerPx = cornerRadiusPx
        ),
        color = sBase.copy(alpha = if (isDark) 0.30f else 0.09f)
    )

    // 2. Translucent refractive front glass bevel thickness (multi-stop polished architectural crystal edge!)
    val frontWallTop = if (isDark) {
        lerp(Color(0xFF335588), waveColors.waveBaseStart, if (terrace.isToday) 0.42f else 0.22f).copy(alpha = 0.62f)
    } else {
        lerp(Color(0xFFE0EEFD), waveColors.waveBaseStart, if (terrace.isToday) 0.22f else 0.10f).copy(alpha = 0.84f)
    }
    val frontWallBot = if (isDark) {
        Color(0xFF0B1830).copy(alpha = 0.72f)
    } else {
        Color(0xFFC3D7EF).copy(alpha = 0.76f)
    }
    drawPath(
        path = fillRoundedQuadPath(
            scratchPath,
            terrace.topFL.x, terrace.topFL.y,
            terrace.topFR.x, terrace.topFR.y,
            terrace.botFR.x, terrace.botFR.y,
            terrace.botFL.x, terrace.botFL.y,
            maxCornerPx = 6.dp.toPx()
        ),
        brush = Brush.verticalGradient(
            colors = listOf(frontWallTop, frontWallBot),
            startY = min(terrace.topFL.y, terrace.topFR.y),
            endY = maxOf(terrace.botFL.y, terrace.botFR.y)
        )
    )
    // Crisp refractive catch-light along bottom glass lip
    drawLine(
        color = if (isDark) waveColors.waveBaseStart.copy(alpha = if (terrace.isToday) 0.46f else 0.22f)
        else Color.White.copy(alpha = 0.84f),
        start = Offset(terrace.botFL.x + 10.dp.toPx(), terrace.botFL.y),
        end = Offset(terrace.botFR.x - 10.dp.toPx(), terrace.botFR.y),
        strokeWidth = 1.05.dp.toPx(),
        cap = StrokeCap.Round
    )

    // 3. Adaptive extruded translucent glass side wall matching live camera yaw peek
    val sideWallTop = if (isDark) Color(0xFF233E68).copy(alpha = 0.56f) else Color(0xFFD2E4F8).copy(alpha = 0.78f)
    val sideWallBot = if (isDark) Color(0xFF091429).copy(alpha = 0.66f) else Color(0xFFBDD3EC).copy(alpha = 0.72f)
    if (showLeftSideWall) {
        drawPath(
            path = fillQuadPath(scratchPath, terrace.topBL, terrace.topFL, terrace.botFL, terrace.botBL),
            brush = Brush.verticalGradient(
                colors = listOf(sideWallTop, sideWallBot),
                startY = min(terrace.topBL.y, terrace.topFL.y),
                endY = maxOf(terrace.botBL.y, terrace.botFL.y)
            )
        )
    } else {
        drawPath(
            path = fillQuadPath(scratchPath, terrace.topBR, terrace.topFR, terrace.botFR, terrace.botBR),
            brush = Brush.verticalGradient(
                colors = listOf(sideWallTop, sideWallBot),
                startY = min(terrace.topBR.y, terrace.topFR.y),
                endY = maxOf(terrace.botBR.y, terrace.botFR.y)
            )
        )
    }

    // 4. Sculpted architectural frosted-glass top deck with subtle diagonal skylight reflection wash
    val topStart = if (isDark) {
        lerp(Color(0xFF2E4D7B), waveColors.waveBaseStart, if (terrace.isToday) 0.28f else 0.12f).copy(alpha = if (terrace.isToday) 0.64f else 0.50f)
    } else {
        lerp(Color(0xFFFFFFFF), waveColors.waveBaseStart, if (terrace.isToday) 0.10f else 0.04f).copy(alpha = if (terrace.isToday) 0.90f else 0.80f)
    }
    val topMid = if (isDark) {
        Color(0xFF152645).copy(alpha = if (terrace.isToday) 0.52f else 0.42f)
    } else {
        Color(0xFFF3F8FF).copy(alpha = 0.76f)
    }
    val topEnd = if (isDark) {
        lerp(Color(0xFF101E38), waveColors.waveBaseEnd, if (terrace.isToday) 0.18f else 0.08f).copy(alpha = 0.58f)
    } else {
        Color(0xFFE1EEFC).copy(alpha = 0.82f)
    }
    val topPath = fillRoundedQuadPath(
        scratchPath,
        terrace.topBL.x, terrace.topBL.y,
        terrace.topBR.x, terrace.topBR.y,
        terrace.topFR.x, terrace.topFR.y,
        terrace.topFL.x, terrace.topFL.y,
        maxCornerPx = cornerRadiusPx
    )
    drawPath(
        path = topPath,
        brush = Brush.linearGradient(
            colors = listOf(topStart, topMid, topEnd),
            start = Offset(terrace.topBL.x, terrace.topBL.y),
            end = Offset(terrace.topFR.x, terrace.topFR.y)
        )
    )

    // 4b. Delicate etched perspective architectural contour grid lines engraved onto the glass sanctuary floor!
    if (terrace.gridLines.isNotEmpty()) {
        val gridCol = if (isDark) Color(0xFF93C5FD).copy(alpha = if (terrace.isToday) 0.11f else 0.07f)
        else Color(0xFF3B82F6).copy(alpha = if (terrace.isToday) 0.10f else 0.065f)
        val strokeW = 0.75.dp.toPx()
        terrace.gridLines.forEach { (pA, pB) ->
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, gridCol, gridCol, Color.Transparent),
                    start = Offset(pA.x, pA.y),
                    end = Offset(pB.x, pB.y)
                ),
                start = Offset(pA.x, pA.y),
                end = Offset(pB.x, pB.y),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }

    // 5. Continuous silky crystal rim bevel stroke around the rounded glass deck
    drawPath(
        path = topPath,
        brush = Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = if (terrace.isToday) 0.44f else 0.24f),
                    waveColors.waveBaseStart.copy(alpha = if (terrace.isToday) 0.34f else 0.14f),
                    Color.White.copy(alpha = if (terrace.isToday) 0.32f else 0.16f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.98f),
                    waveColors.waveBaseStart.copy(alpha = if (terrace.isToday) 0.40f else 0.20f),
                    Color.White.copy(alpha = 0.92f)
                )
            },
            start = Offset(terrace.topBL.x, terrace.topBL.y),
            end = Offset(terrace.topFR.x, terrace.topFR.y)
        ),
        style = Stroke(width = (if (terrace.isToday) 1.5.dp else 1.1.dp).toPx(), join = StrokeJoin.Round)
    )

    // 6. Refined frosted glass Date Emblem Pill tucked cleanly in the upper-right terrace corner!
    rotate(
        degrees = terrace.labelAngleDeg,
        pivot = Offset(terrace.labelPos.x, terrace.labelPos.y)
    ) {
        val padH = 9.dp.toPx()
        val padV = 4.dp.toPx()
        val dotExtra = if (terrace.isToday) 8.dp.toPx() else 0f
        val pillW = labelLayout.size.width + padH * 2f + dotExtra
        val pillH = labelLayout.size.height + padV * 2f
        val pillLeft = terrace.labelPos.x - pillW * 0.5f
        val pillTop = terrace.labelPos.y - pillH * 0.5f
        val cr = CornerRadius(pillH * 0.5f, pillH * 0.5f)
        drawRoundRect(
            color = (if (isDark) Color(0xFF0D1E3B) else Color(0xFFFFFFFF))
                .copy(alpha = if (terrace.isToday) 0.70f else 0.46f),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = cr
        )
        drawRoundRect(
            color = (if (terrace.isToday) waveColors.waveBaseStart else Color.White)
                .copy(alpha = if (terrace.isToday) 0.42f else 0.22f),
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = cr,
            style = Stroke(width = 0.85.dp.toPx())
        )
        if (terrace.isToday) {
            drawCircle(
                color = waveColors.nowBeaconColor,
                radius = 2.6.dp.toPx(),
                center = Offset(pillLeft + padH + 2.dp.toPx(), terrace.labelPos.y)
            )
        }
        drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(
                pillLeft + padH + dotExtra,
                terrace.labelPos.y - labelLayout.size.height * 0.5f
            ),
            alpha = if (terrace.isToday) 0.96f else 0.76f
        )
    }
}

private fun DrawScope.drawRecessedRail3D(
    rail: RecessedRail3D,
    isDark: Boolean,
    focusDimAlpha: Float,
    scratchPath: Path
) {
    val pts = rail.points
    if (pts.size < 2) return
    val catColor = Color(rail.arc.categoryColorHex)
    scratchPath.reset()
    var prevX = pts[0].x
    var prevY = pts[0].y
    scratchPath.moveTo(prevX, prevY)
    for (i in 1 until pts.size) {
        val x = pts[i].x
        val y = pts[i].y
        if (i == 1) {
            scratchPath.lineTo((prevX + x) * 0.5f, (prevY + y) * 0.5f)
        } else {
            scratchPath.quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
        }
        prevX = x
        prevY = y
    }
    scratchPath.lineTo(prevX, prevY)

    if (rail.isFoldedShort) {
        // Folded short span -> ONLY ONE whisper-thin translucent tinted glass thread (ZERO muddy groove!)
        drawPath(
            path = scratchPath,
            color = catColor.copy(alpha = (if (rail.arc.isCompleted) 0.14f else 0.30f) * focusDimAlpha),
            style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        return
    }

    if (rail.isBypassDetour) {
        // 3-way crossing lateral bypass lane ("遇到交叉旁边开路") -> sleek mini 3D cylindrical glass tube!
        val alpha = (if (rail.arc.isCompleted) 0.32f else if (rail.isFocused) 0.96f else 0.78f) * focusDimAlpha
        val deepCol = lerp(catColor, if (isDark) Color(0xFF061026) else Color(0xFF1E293B), 0.38f)
        drawPath(
            path = scratchPath,
            color = (if (isDark) Color(0xFF020612) else Color(0xFF0F172A)).copy(alpha = (if (isDark) 0.34f else 0.14f) * alpha),
            style = Stroke(width = 9.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = scratchPath,
            color = deepCol.copy(alpha = alpha),
            style = Stroke(width = 6.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = scratchPath,
            color = catColor.copy(alpha = alpha),
            style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = scratchPath,
            color = Color.White.copy(alpha = (if (isDark) 0.68f else 0.88f) * alpha),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        rail.progressPoint?.let { pt ->
            drawCircle(color = catColor.copy(alpha = 0.88f * focusDimAlpha), radius = 3.2.dp.toPx(), center = Offset(pt.x, pt.y))
            drawCircle(color = Color.White.copy(alpha = focusDimAlpha), radius = 1.3.dp.toPx(), center = Offset(pt.x, pt.y))
        }
        return
    }

    // Sleek luminous etched glass filament on terrace (NO heavy opaque trench!)
    val baseAlpha = (if (rail.arc.isCompleted) 0.16f else if (rail.isFocused) 0.64f else 0.34f) * focusDimAlpha
    drawPath(
        path = scratchPath,
        color = catColor.copy(alpha = baseAlpha * 0.40f),
        style = Stroke(width = 6.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = scratchPath,
        color = catColor.copy(alpha = baseAlpha),
        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = scratchPath,
        color = Color.White.copy(alpha = (if (isDark) 0.28f else 0.60f) * focusDimAlpha),
        style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    rail.progressPoint?.let { pt ->
        drawCircle(color = catColor.copy(alpha = 0.85f * focusDimAlpha), radius = 2.6.dp.toPx(), center = Offset(pt.x, pt.y))
        drawCircle(color = Color.White.copy(alpha = focusDimAlpha), radius = 1.05.dp.toPx(), center = Offset(pt.x, pt.y))
    }
}

private fun DrawScope.drawSculptedRibbon3D(
    samples: List<RibbonSample3D>,
    effectiveYawDeg: Float,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath1: Path,
    scratchPath2: Path,
    buf: Scratch3DBuffers
) {
    val n = min(samples.size, buf.ax.size)
    if (n < 2) return

    val startBase = lerp(waveColors.waveBaseStart, Color(0xFF67E8F9), if (isDark) 0.42f else 0.18f)
    val midBase = lerp(waveColors.waveBaseStart, waveColors.waveBaseEnd, 0.52f)
    val endBase = lerp(waveColors.waveBaseEnd, Color(0xFFA78BFA), if (isDark) 0.34f else 0.16f)
    val startY = samples.first().centerTop.y
    val endY = samples[n - 1].centerTop.y

    // 1. 2-pass soft feathered curved drop shadow along terrace surface (ZERO polygonal silhouette!)
    for (i in 0 until n) {
        val s = samples[i]
        buf.ax[i] = (s.shadowLeft.x + s.shadowRight.x) * 0.5f
        buf.ay[i] = (s.shadowLeft.y + s.shadowRight.y) * 0.5f
    }
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true)
    val shadowTone = if (isDark) Color(0xFF020714) else Color(0xFF0F172A)
    drawPath(
        path = scratchPath1,
        color = shadowTone.copy(alpha = if (isDark) 0.18f else 0.06f),
        style = Stroke(width = 28.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = scratchPath1,
        color = shadowTone.copy(alpha = if (isDark) 0.28f else 0.10f),
        style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 2. Single continuous smooth translucent extruded lower glass body (ELIMINATES blocky per-segment quad seams!)
    val leftFront = effectiveYawDeg > 0f
    for (i in 0 until n) {
        val s = samples[i]
        if (leftFront) {
            buf.ax[i] = s.leftTop.x
            buf.ay[i] = s.leftTop.y
            buf.bx[i] = s.leftBase.x
            buf.by[i] = s.leftBase.y
        } else {
            buf.ax[i] = s.rightTop.x
            buf.ay[i] = s.rightTop.y
            buf.bx[i] = s.rightBase.x
            buf.by[i] = s.rightBase.y
        }
    }
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true, reversed = false)
    appendSmoothMidpointCurve(scratchPath1, buf.bx, buf.by, n, moveToFirst = false, reversed = true)
    scratchPath1.close()
    drawPath(
        path = scratchPath1,
        brush = Brush.verticalGradient(
            colors = listOf(
                lerp(startBase, if (isDark) Color(0xFF0C2242) else Color(0xFF3B6796), 0.44f).copy(alpha = if (isDark) 0.66f else 0.56f),
                lerp(midBase, if (isDark) Color(0xFF102044) else Color(0xFF475569), 0.46f).copy(alpha = if (isDark) 0.64f else 0.54f),
                lerp(endBase, if (isDark) Color(0xFF1A163E) else Color(0xFF4C3E7A), 0.46f).copy(alpha = if (isDark) 0.64f else 0.52f)
            ),
            startY = startY,
            endY = endY
        )
    )

    // 3. Soft luminous aurora bloom halo radiating from ribbon onto frosted terrace!
    for (i in 0 until n) {
        buf.cx[i] = samples[i].centerTop.x
        buf.cy[i] = samples[i].centerTop.y
    }
    scratchPath2.reset()
    appendSmoothMidpointCurve(scratchPath2, buf.cx, buf.cy, n, moveToFirst = true)
    drawPath(
        path = scratchPath2,
        brush = Brush.verticalGradient(
            colors = listOf(
                startBase.copy(alpha = if (isDark) 0.18f else 0.12f),
                midBase.copy(alpha = if (isDark) 0.16f else 0.10f),
                endBase.copy(alpha = if (isDark) 0.18f else 0.12f)
            ),
            startY = startY,
            endY = endY
        ),
        style = Stroke(width = 32.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 4. Single continuous smooth liquid-glass top ribbon surface (leftTop -> rightTop reversed via smooth Beziers!)
    for (i in 0 until n) {
        val s = samples[i]
        buf.ax[i] = s.leftTop.x
        buf.ay[i] = s.leftTop.y
        buf.bx[i] = s.rightTop.x
        buf.by[i] = s.rightTop.y
    }
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true, reversed = false)
    appendSmoothMidpointCurve(scratchPath1, buf.bx, buf.by, n, moveToFirst = false, reversed = true)
    scratchPath1.close()
    drawPath(
        path = scratchPath1,
        brush = Brush.verticalGradient(
            colors = listOf(
                startBase.copy(alpha = if (isDark) 0.84f else 0.80f),
                midBase.copy(alpha = if (isDark) 0.82f else 0.78f),
                endBase.copy(alpha = if (isDark) 0.82f else 0.76f)
            ),
            startY = startY,
            endY = endY
        )
    )

    // Soft internal crystal translucency wash (NO hard highway stripe — smooth wide gossamer sheen!)
    drawPath(
        path = scratchPath2,
        color = Color.White.copy(alpha = if (isDark) 0.11f else 0.24f),
        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 5. Dual glossy pearlescent glass rim specular highlights
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true)
    drawPath(
        path = scratchPath1,
        color = Color.White.copy(alpha = if (isDark) 0.72f else 0.94f),
        style = Stroke(width = 1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    scratchPath2.reset()
    appendSmoothMidpointCurve(scratchPath2, buf.bx, buf.by, n, moveToFirst = true)
    drawPath(
        path = scratchPath2,
        color = Color.White.copy(alpha = if (isDark) 0.34f else 0.60f),
        style = Stroke(width = 0.95.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Renders a TRUE 3D CYLINDRICAL GLOSSY CRYSTAL RAINBOW ARCH ("圆柱感") with 5-layer perpendicular
 * cylindrical volume shading, rainbow ground caustics, sculpted crystal end sockets, and silky
 * 320ms lift / 230ms dissolve animation!
 */
private fun DrawScope.drawFrostedArch3D(
    arch: Arch3D,
    liftProgress: Float,
    focusDimAlpha: Float,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath1: Path,
    scratchPath2: Path,
    buf: Scratch3DBuffers
) {
    val center = if (arch.centerCurve.size >= 2) arch.centerCurve else arch.outerCurve
    val shadow = arch.shadowCurve
    val base = arch.groundBaseCurve
    val n = min(center.size, buf.ax.size)
    if (n < 2 || liftProgress <= 0.01f) return

    val lift = liftProgress.coerceIn(0f, 1f)
    val visAlpha = lift * focusDimAlpha
    val catColor = Color(arch.arc.categoryColorHex)
    val startTint = lerp(waveColors.startNodeColor, Color(0xFF10B981), 0.35f)
    val skyTint = lerp(waveColors.waveBaseStart, Color(0xFF38BDF8), 0.40f)
    val midTint = lerp(catColor, Color(0xFFA78BFA), 0.28f)
    val endTint = lerp(waveColors.deadlineNodeColor, Color(0xFFFB7185), 0.35f)

    val tubeR = arch.tubeRadiusPx.coerceIn(3.6f * density, 9.0f * density) * (0.72f + 0.28f * lift)
    val tubeDiam = tubeR * 2f

    // Compute smoothly lifted cylinder centerline (cx, cy) and terrace shadow (dx, dy)
    val hasBase = base.size >= n
    for (i in 0 until n) {
        val bx = if (hasBase) base[i].x else center[i].x
        val by = if (hasBase) base[i].y else center[i].y
        buf.cx[i] = bx + (center[i].x - bx) * lift
        buf.cy[i] = by + (center[i].y - by) * lift
        buf.dx[i] = bx + (shadow[i].x - bx) * lift
        buf.dy[i] = by + (shadow[i].y - by) * lift
    }
    val gradStart = Offset(buf.cx[0], buf.cy[0])
    val gradEnd = Offset(buf.cx[n - 1], buf.cy[n - 1])

    // 1. Diffused terrace drop-shadow + delicate tinted rainbow caustic light pool cast onto the glass floor!
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.dx, buf.dy, n, moveToFirst = true)
    val shBase = if (isDark) Color(0xFF010510) else Color(0xFF0F172A)
    drawPath(
        path = scratchPath1,
        color = shBase.copy(alpha = (if (isDark) 0.16f else 0.06f) * visAlpha),
        style = Stroke(width = tubeDiam * 1.95f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = scratchPath1,
        color = shBase.copy(alpha = (if (isDark) 0.26f else 0.11f) * visAlpha),
        style = Stroke(width = tubeDiam * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Tinted rainbow caustic shimmer right on the frosted glass floor beneath the arch!
    val causticAlpha = (if (isDark) 0.18f else 0.11f) * visAlpha
    drawPath(
        path = scratchPath1,
        brush = Brush.linearGradient(
            colors = listOf(startTint.copy(alpha = causticAlpha), midTint.copy(alpha = causticAlpha), endTint.copy(alpha = causticAlpha)),
            start = Offset(buf.dx[0], buf.dy[0]),
            end = Offset(buf.dx[n - 1], buf.dy[n - 1])
        ),
        style = Stroke(width = tubeDiam * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 2. Soft airy atmospheric rainbow aura halo surrounding the glossy crystal cylinder
    scratchPath2.reset()
    appendSmoothMidpointCurve(scratchPath2, buf.cx, buf.cy, n, moveToFirst = true)
    val auraAlpha = (if (arch.isFocused) 0.30f else 0.20f) * (if (isDark) 1f else 0.72f) * visAlpha
    drawPath(
        path = scratchPath2,
        brush = Brush.linearGradient(
            colors = listOf(startTint.copy(alpha = auraAlpha), midTint.copy(alpha = auraAlpha * 1.15f), endTint.copy(alpha = auraAlpha)),
            start = gradStart,
            end = gradEnd
        ),
        style = Stroke(width = tubeDiam * 2.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Helper: fill offset curve displaced perpendicular to the cylinder spine along top-left key light direction
    // (`lightDir = (-0.60, -0.80)` projected onto local perpendicular normal so highlight ALWAYS stays on the lit side!)
    fun buildOffsetTubeCurve(offsetPx: Float, outX: FloatArray, outY: FloatArray) {
        for (i in 0 until n) {
            val prev = (i - 1).coerceAtLeast(0)
            val next = (i + 1).coerceAtMost(n - 1)
            val tx = buf.cx[next] - buf.cx[prev]
            val ty = buf.cy[next] - buf.cy[prev]
            val len = hypot(tx, ty).coerceAtLeast(0.001f)
            var nx = -ty / len
            var ny = tx / len
            // Orient normal toward top-left key light `(-0.62, -0.78)`
            if (nx * -0.62f + ny * -0.78f < 0f) {
                nx = -nx
                ny = -ny
            }
            outX[i] = buf.cx[i] + nx * offsetPx
            outY[i] = buf.cy[i] + ny * offsetPx
        }
    }

    // 3a. Deep ambient-occluded shaded underside belly of the 3D cylinder (gives unmistakable round tubular volume!)
    val shadeTarget = if (isDark) Color(0xFF060E22) else Color(0xFF1E293B)
    val shadeMix = if (isDark) 0.48f else 0.30f
    val bellyAlpha = (if (arch.isFocused) 0.96f else 0.88f) * visAlpha
    buildOffsetTubeCurve(-tubeR * 0.16f, buf.ax, buf.ay)
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true)
    drawPath(
        path = scratchPath1,
        brush = Brush.linearGradient(
            colors = listOf(
                lerp(startTint, shadeTarget, shadeMix).copy(alpha = bellyAlpha),
                lerp(skyTint, shadeTarget, shadeMix).copy(alpha = bellyAlpha),
                lerp(midTint, shadeTarget, shadeMix).copy(alpha = bellyAlpha),
                lerp(endTint, shadeTarget, shadeMix).copy(alpha = bellyAlpha)
            ),
            start = gradStart,
            end = gradEnd
        ),
        style = Stroke(width = tubeDiam * 1.04f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 3b. Rich luminous crystal rainbow cylinder body (core saturated volume)
    val coreAlpha = (if (arch.isFocused) 0.94f else 0.84f) * visAlpha
    drawPath(
        path = scratchPath2,
        brush = Brush.linearGradient(
            colors = listOf(
                startTint.copy(alpha = coreAlpha),
                skyTint.copy(alpha = coreAlpha),
                midTint.copy(alpha = coreAlpha),
                endTint.copy(alpha = coreAlpha)
            ),
            start = gradStart,
            end = gradEnd
        ),
        style = Stroke(width = tubeDiam * 0.88f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 3c. Upper-lit pearlescent cylinder crown sheen (shifted toward key light)
    buildOffsetTubeCurve(tubeR * 0.24f, buf.ax, buf.ay)
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.ax, buf.ay, n, moveToFirst = true)
    val litAlpha = (if (arch.isFocused) 0.78f else 0.64f) * visAlpha
    drawPath(
        path = scratchPath1,
        brush = Brush.linearGradient(
            colors = listOf(
                lerp(startTint, Color.White, 0.48f).copy(alpha = litAlpha),
                lerp(skyTint, Color.White, 0.56f).copy(alpha = litAlpha),
                lerp(midTint, Color.White, 0.48f).copy(alpha = litAlpha),
                lerp(endTint, Color.White, 0.48f).copy(alpha = litAlpha)
            ),
            start = gradStart,
            end = gradEnd
        ),
        style = Stroke(width = tubeDiam * 0.48f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 3d. Razor-crisp glossy cylindrical specular highlight ridge (optical signature of a 3D polished glass tube!)
    buildOffsetTubeCurve(tubeR * 0.46f, buf.bx, buf.by)
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.bx, buf.by, n, moveToFirst = true)
    drawPath(
        path = scratchPath1,
        color = Color.White.copy(alpha = (if (arch.isFocused) 0.94f else 0.82f) * visAlpha),
        style = Stroke(width = (tubeDiam * 0.17f).coerceAtLeast(1.3.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 3e. Subtle studio bounce rim-light along the opposite underside edge of the cylinder
    buildOffsetTubeCurve(-tubeR * 0.64f, buf.bx, buf.by)
    scratchPath1.reset()
    appendSmoothMidpointCurve(scratchPath1, buf.bx, buf.by, n, moveToFirst = true)
    drawPath(
        path = scratchPath1,
        color = skyTint.copy(alpha = (if (isDark) 0.44f else 0.36f) * visAlpha),
        style = Stroke(width = (tubeDiam * 0.09f).coerceAtLeast(0.85.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 4. 3D Sculpted Crystal Socket Anchors grounding the cylindrical rainbow tube cleanly into the time-river!
    fun drawSocket(foot: ProjectedPoint3D?, tint: Color) {
        foot ?: return
        val r = tubeR * 1.15f
        drawCircle(color = tint.copy(alpha = 0.34f * visAlpha), radius = r * 1.35f, center = Offset(foot.x, foot.y))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.94f * visAlpha), tint.copy(alpha = 0.88f * visAlpha), lerp(tint, shadeTarget, 0.4f).copy(alpha = 0.85f * visAlpha)),
                center = Offset(foot.x - r * 0.28f, foot.y - r * 0.28f),
                radius = r * 1.2f
            ),
            radius = r * 0.78f,
            center = Offset(foot.x, foot.y)
        )
    }
    drawSocket(arch.startFoot, startTint)
    drawSocket(arch.endFoot, endTint)

    arch.progressPoint?.let { pt ->
        val midBase = if (hasBase) base[n / 2] else pt
        val px = midBase.x + (pt.x - midBase.x) * lift
        val py = midBase.y + (pt.y - midBase.y) * lift
        drawCircle(color = waveColors.nowBeaconColor.copy(alpha = 0.50f * visAlpha), radius = 6.5.dp.toPx(), center = Offset(px, py))
        drawCircle(color = Color.White.copy(alpha = visAlpha), radius = 2.6.dp.toPx(), center = Offset(px, py))
    }
}

/**
 * Renders the living, nimble, continuously flowing & bouncing `此刻` (NOW) light-orb on the 3D glass stage:
 * - True gravity parabola hop + volume-preserving squash-and-stretch
 * - Dual perspective-projected 3D water/energy ground-impact ripple rings on every touchdown
 * - Touchdown caustic flash + 6 rising starlight splash droplets
 * - Crisp upright frosted `此刻 HH:mm` floating capsule docked cleanly to the open side (NEVER stabbed by stems!)
 */
private fun DrawScope.drawBouncingNowOrb3D(
    nowWorldX: Float,
    nowWorldY: Float,
    camera: Camera3DConfig,
    bounce: com.waveline.timeline.domain.layout.NowOrbBounceState,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    textLayout: TextLayoutResult,
    scratchPath: Path
) {
    val baseZ = Sculpted3DEngine.RIBBON_TOP_Z_DP + 0.4f
    val maxBounceHeightDp = 28f
    val orbZ = baseZ + 4.5f + maxBounceHeightDp * bounce.heightNorm

    val pGround = Sculpted3DEngine.project(nowWorldX, nowWorldY, baseZ, camera)
    val pOrb = Sculpted3DEngine.project(nowWorldX, nowWorldY, orbZ, camera)
    val scale = pOrb.scale
    val cyan = if (isDark) waveColors.nowBeaconColor else lerp(waveColors.nowBeaconColor, Color(0xFF0284C7), 0.38f)
    val aquaLight = if (isDark) lerp(cyan, Color(0xFFCCFBF1), 0.48f) else lerp(cyan, Color(0xFF38BDF8), 0.32f)

    // 1. Dynamic ground contact shadow (darkens & tightens on impact, softens & shrinks at apex!)
    val shScale = (1.12f - 0.36f * bounce.heightNorm).coerceIn(0.68f, 1.15f)
    val shRx = 11.dp.toPx() * scale * shScale
    val shRy = shRx * 0.44f
    val shAlpha = (0.48f - 0.26f * bounce.heightNorm).coerceIn(0.18f, 0.50f) * (if (isDark) 1f else 0.45f)
    drawOval(
        color = (if (isDark) Color(0xFF020714) else Color(0xFF0F172A)).copy(alpha = shAlpha),
        topLeft = Offset(pGround.x - shRx, pGround.y - shRy),
        size = Size(shRx * 2f, shRy * 2f)
    )

    // 2. Touchdown caustic flash blooming across the glass time-river & floor right on ground impact!
    if (bounce.impactFlashAlpha > 0.02f) {
        val flashR = (16f + 16f * (1f - bounce.impactFlashAlpha)) * density * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f * bounce.impactFlashAlpha),
                    cyan.copy(alpha = 0.52f * bounce.impactFlashAlpha),
                    Color.Transparent
                ),
                center = Offset(pGround.x, pGround.y),
                radius = flashR
            ),
            radius = flashR,
            center = Offset(pGround.x, pGround.y)
        )
    }

    // 3. Dual true 3D perspective-projected ground-impact ripple rings radiating flat across the glass deck!
    fun drawPerspectiveRipple(progress: Float, alpha: Float, strokeDp: Float, color: Color) {
        if (alpha <= 0.015f) return
        val radDp = 6f + 38f * progress
        val segs = 24
        scratchPath.reset()
        for (i in 0..segs) {
            val ang = (2.0 * PI * i / segs)
            val wx = nowWorldX + radDp * cos(ang).toFloat()
            val wy = nowWorldY + radDp * sin(ang).toFloat()
            val pt = Sculpted3DEngine.project(wx, wy, baseZ, camera)
            if (i == 0) scratchPath.moveTo(pt.x, pt.y) else scratchPath.lineTo(pt.x, pt.y)
        }
        scratchPath.close()
        drawPath(
            path = scratchPath,
            color = color.copy(alpha = alpha),
            style = Stroke(width = strokeDp * density * scale)
        )
    }
    drawPerspectiveRipple(bounce.ripple1Progress, bounce.ripple1Alpha, 2.0f, cyan)
    drawPerspectiveRipple(bounce.ripple2Progress, bounce.ripple2Alpha, 1.3f, aquaLight)

    // 4. 6 tiny luminous starlight splash droplets hopping outward from the touchdown spot!
    if (bounce.splashAlpha > 0.02f) {
        val sp = bounce.splashProgress
        val arcZ = 4f * sp * (1f - sp) * 14f
        val radOut = 5f + 22f * sp
        for (k in 0 until 6) {
            val ang = k * (PI / 3.0) + 0.35
            val sx = nowWorldX + radOut * cos(ang).toFloat()
            val sy = nowWorldY + radOut * sin(ang).toFloat()
            val pSpark = Sculpted3DEngine.project(sx, sy, baseZ + arcZ, camera)
            val rSpark = (2.4f - 1.3f * sp).coerceAtLeast(0.8f) * density * pSpark.scale
            drawCircle(color = cyan.copy(alpha = 0.55f * bounce.splashAlpha), radius = rSpark * 1.9f, center = Offset(pSpark.x, pSpark.y))
            drawCircle(color = Color.White.copy(alpha = 0.95f * bounce.splashAlpha), radius = rSpark, center = Offset(pSpark.x, pSpark.y))
        }
    }

    // 5. Soft vertical airy energy trail connecting the hopping orb to its ground contact point
    if (bounce.heightNorm > 0.06f) {
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(aquaLight.copy(alpha = 0.42f), cyan.copy(alpha = 0.14f), Color.Transparent),
                startY = pOrb.y,
                endY = pGround.y
            ),
            start = Offset(pOrb.x, pOrb.y),
            end = Offset(pGround.x, pGround.y),
            strokeWidth = 4.2.dp.toPx() * scale,
            cap = StrokeCap.Round
        )
    }

    // 6. Living 3D Squash-and-Stretch Glossy Crystal Orb!
    val baseR = 9.2.dp.toPx() * scale
    val rx = baseR * bounce.scaleX
    val ry = baseR * bounce.scaleY
    // Ambient neon-cyan halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(cyan.copy(alpha = if (isDark) 0.52f else 0.34f), Color.Transparent),
            center = Offset(pOrb.x, pOrb.y),
            radius = baseR * 2.55f
        ),
        radius = baseR * 2.55f,
        center = Offset(pOrb.x, pOrb.y)
    )
    // Glossy 3D squashed/stretched liquid crystal droplet body
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White,
                aquaLight,
                cyan,
                lerp(cyan, Color(0xFF0C4A6E), 0.58f)
            ),
            center = Offset(pOrb.x - rx * 0.32f, pOrb.y - ry * 0.34f),
            radius = maxOf(rx, ry) * 1.55f
        ),
        topLeft = Offset(pOrb.x - rx, pOrb.y - ry),
        size = Size(rx * 2f, ry * 2f)
    )
    // Crisp specular jewel catch-light dot
    drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = baseR * 0.28f,
        center = Offset(pOrb.x - rx * 0.30f, pOrb.y - ry * 0.32f)
    )

    // 7. Sleek Upright Frosted `此刻 HH:mm` Floating Pill (docked cleanly to open side, NEVER stabbed by stems!)
    val padH = 9.dp.toPx()
    val padV = 4.5.dp.toPx()
    val dotSpace = 10.dp.toPx()
    val pillW = textLayout.size.width + padH * 2f + dotSpace
    val pillH = textLayout.size.height + padV * 2f
    val placeRight = pGround.x < size.width * 0.55f
    val rawLeft = if (placeRight) pGround.x + 22.dp.toPx() * scale else pGround.x - 22.dp.toPx() * scale - pillW
    val pillLeft = rawLeft.coerceIn(12.dp.toPx(), (size.width - 36.dp.toPx() - pillW).coerceAtLeast(12.dp.toPx()))
    val pillTop = (pGround.y - pillH * 0.5f - 6.dp.toPx() * bounce.heightNorm).coerceIn(16.dp.toPx(), size.height - pillH - 16.dp.toPx())
    val cr = CornerRadius(pillH * 0.5f, pillH * 0.5f)

    // Soft floating shadow behind capsule
    drawRoundRect(
        color = (if (isDark) Color(0x55010510) else Color(0x1E0F172A)),
        topLeft = Offset(pillLeft, pillTop + 2.5.dp.toPx()),
        size = Size(pillW, pillH),
        cornerRadius = cr
    )
    // Frosted translucent glass capsule body
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = if (isDark) {
                listOf(Color(0xE0132A4E), Color(0xD80A1934))
            } else {
                listOf(Color(0xF5FFFFFF), Color(0xECEBF5FF))
            },
            startY = pillTop,
            endY = pillTop + pillH
        ),
        topLeft = Offset(pillLeft, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = cr
    )
    drawRoundRect(
        color = cyan.copy(alpha = if (isDark) 0.72f else 0.58f),
        topLeft = Offset(pillLeft, pillTop),
        size = Size(pillW, pillH),
        cornerRadius = cr,
        style = Stroke(width = 1.1.dp.toPx())
    )
    // Live pulsing dot inside capsule
    drawCircle(
        color = cyan.copy(alpha = 0.35f + 0.45f * bounce.impactFlashAlpha),
        radius = 4.6.dp.toPx(),
        center = Offset(pillLeft + padH + 2.5.dp.toPx(), pillTop + pillH * 0.5f)
    )
    drawCircle(
        color = cyan,
        radius = 2.6.dp.toPx(),
        center = Offset(pillLeft + padH + 2.5.dp.toPx(), pillTop + pillH * 0.5f)
    )
    drawText(
        textLayoutResult = textLayout,
        topLeft = Offset(pillLeft + padH + dotSpace, pillTop + (pillH - textLayout.size.height) * 0.5f)
    )
}

private fun DrawScope.drawFloatingBeacon3D(
    beacon: Beacon3D,
    focusDimAnim: Float,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    clockLayout: TextLayoutResult?,
    titleLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val scale = beacon.headCenter.scale
    val bloom = beacon.focalBloom.coerceIn(0f, 1f)
    val alpha = when {
        beacon.isFocused || beacon.isFocalBand -> 1f
        beacon.isDimmed -> 0.96f - (0.96f - 0.24f) * focusDimAnim
        beacon.isCompleted -> 0.55f + 0.30f * bloom
        else -> 0.96f
    }
    val coreColor = when {
        beacon.isCompleted -> waveColors.completedMutedColor
        beacon.isStart -> waveColors.startNodeColor
        beacon.urgency == TaskUrgency.OVERDUE -> waveColors.overdueColor
        else -> waveColors.deadlineNodeColor
    }

    // 1. Soft elliptical ground shadow on ribbon/terrace (wider when node hovers higher!)
    val shadowRx = (if (beacon.isElevatedPriority) 11.5f else 9.0f) * density * scale
    val shadowRy = shadowRx * 0.46f
    drawOval(
        color = (if (isDark) Color(0x66020612) else Color(0x280F172A)).copy(alpha = (if (isDark) 0.44f else 0.18f) * alpha),
        topLeft = Offset(beacon.groundShadow.x - shadowRx, beacon.groundShadow.y - shadowRy),
        size = Size(shadowRx * 2f, shadowRy * 2f)
    )

    // 2. Slender translucent stem connecting ribbon to floating orb/diamond (gently brightens on focalBloom!)
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.72f + 0.20f * bloom) * alpha),
                coreColor.copy(alpha = (0.78f + 0.16f * bloom) * alpha),
                coreColor.copy(alpha = 0.25f * alpha)
            ),
            startY = beacon.headCenter.y,
            endY = beacon.stemBase.y
        ),
        start = Offset(beacon.stemBase.x, beacon.stemBase.y),
        end = Offset(beacon.headCenter.x, beacon.headCenter.y),
        strokeWidth = (1.5f + 0.8f * bloom + if (beacon.isFocused) 0.5f else 0f) * density * scale,
        cap = StrokeCap.Round
    )

    val center = Offset(beacon.headCenter.x, beacon.headCenter.y)
    val baseRadius = (9.6f + 2.4f * bloom + if (beacon.isFocused) 1.2f else 0f) * density * scale

    // 3. Soft ambient aura behind floating 3D jewel
    val auraAlpha = (0.24f + 0.18f * bloom + if (beacon.isFocused) 0.12f else 0f) * alpha
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(coreColor.copy(alpha = auraAlpha.coerceAtMost(0.55f)), Color.Transparent),
            center = center,
            radius = baseRadius * (2.1f + 0.35f * bloom)
        ),
        radius = baseRadius * (2.1f + 0.35f * bloom),
        center = center
    )

    if (beacon.isStart) {
        // 3D Glossy Emerald Orb with top-left specular highlight & soft lower bounce light!
        val deepColor = lerp(coreColor, Color(0xFF022C22), 0.56f)
        val midColor = lerp(coreColor, Color(0xFF34D399), 0.25f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f * alpha),
                    midColor.copy(alpha = alpha),
                    deepColor.copy(alpha = alpha)
                ),
                center = Offset(center.x - baseRadius * 0.34f, center.y - baseRadius * 0.36f),
                radius = baseRadius * 1.48f
            ),
            radius = baseRadius,
            center = center
        )
        // Specular crescent rim bounce at bottom-right
        drawCircle(
            color = Color.White.copy(alpha = 0.30f * alpha),
            radius = baseRadius * 0.88f,
            center = center,
            style = Stroke(width = 0.85.dp.toPx())
        )
    } else {
        // 3D 4-Facet Cut Coral/Rose Crystal Diamond (top-left light shading across 4 crisp facets!)
        val r = baseRadius * 1.15f
        val topPt = Offset(center.x, center.y - r)
        val rightPt = Offset(center.x + r * 0.92f, center.y)
        val botPt = Offset(center.x, center.y + r)
        val leftPt = Offset(center.x - r * 0.92f, center.y)

        val fTopLeft = lerp(coreColor, Color.White, 0.42f).copy(alpha = alpha)
        val fTopRight = lerp(coreColor, Color.White, 0.16f).copy(alpha = alpha)
        val fBotLeft = lerp(coreColor, Color(0xFF4C0519), 0.24f).copy(alpha = alpha)
        val fBotRight = lerp(coreColor, Color(0xFF2E0210), 0.48f).copy(alpha = alpha)

        fun drawTri(a: Offset, b: Offset, c: Offset, col: Color) {
            scratchPath.reset()
            scratchPath.moveTo(a.x, a.y)
            scratchPath.lineTo(b.x, b.y)
            scratchPath.lineTo(c.x, c.y)
            scratchPath.close()
            drawPath(path = scratchPath, color = col)
        }
        drawTri(center, topPt, leftPt, fTopLeft)
        drawTri(center, topPt, rightPt, fTopRight)
        drawTri(center, leftPt, botPt, fBotLeft)
        drawTri(center, rightPt, botPt, fBotRight)

        // Crisp specular ridge across crystal facets
        drawLine(color = Color.White.copy(alpha = 0.65f * alpha), start = topPt, end = center, strokeWidth = 0.9.dp.toPx())
        drawLine(color = Color.White.copy(alpha = 0.45f * alpha), start = leftPt, end = center, strokeWidth = 0.8.dp.toPx())
    }

    if (beacon.isSimultaneousCluster) {
        drawCircle(
            color = Color.White.copy(alpha = 0.92f * alpha),
            radius = baseRadius + 2.6.dp.toPx(),
            center = center,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }

    // 4. Crisp upright frameless billboard micro-label (NEVER tilted or skewed; soft frameless readability halo!)
    if (clockLayout != null && titleLayout != null && beacon.labelAlpha > 0.05f) {
        val maxW = maxOf(clockLayout.size.width, titleLayout.size.width).toFloat()
        val totalH = clockLayout.size.height + titleLayout.size.height + 1.dp.toPx()
        val leftX = if (beacon.labelAlignRight) {
            beacon.labelPos.x - maxW
        } else {
            beacon.labelPos.x
        }
        val topY = beacon.labelPos.y - clockLayout.size.height * 0.6f
        val padH = 7.dp.toPx()
        val padV = 3.5.dp.toPx()
        val pillPos = Offset(leftX - padH, topY - padV)
        val pillSize = Size(maxW + padH * 2f, totalH + padV * 2f)
        val pillCorner = CornerRadius(9.dp.toPx(), 9.dp.toPx())
        drawRoundRect(
            color = (if (isDark) Color(0xFF0A1428) else Color(0xFFF8FBFF))
                .copy(alpha = (if (isDark) 0.62f else 0.80f) * beacon.labelAlpha),
            topLeft = pillPos,
            size = pillSize,
            cornerRadius = pillCorner
        )
        drawRoundRect(
            color = (if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF94A3B8).copy(alpha = 0.20f))
                .copy(alpha = (if (isDark) 0.14f else 0.20f) * beacon.labelAlpha),
            topLeft = pillPos,
            size = pillSize,
            cornerRadius = pillCorner,
            style = Stroke(width = 0.7.dp.toPx())
        )
        drawText(
            textLayoutResult = clockLayout,
            topLeft = Offset(leftX, topY),
            alpha = beacon.labelAlpha
        )
        drawText(
            textLayoutResult = titleLayout,
            topLeft = Offset(leftX, topY + clockLayout.size.height + 1.dp.toPx()),
            alpha = beacon.labelAlpha
        )
    }
}

/**
 * Focal Z-Levitation Flattened Pebble Card (`0°` flat in comfortable thumb zone, matching Concept A!).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocalLevitationPebbleCard3D(
    column: TimeColumnLayout,
    nowMillis: Long,
    focusedTaskId: Long?,
    isDark: Boolean,
    onOpenDetail: (Long) -> Unit,
    onToggleFocus: (Long) -> Unit,
    onToggleComplete: (Long, Boolean) -> Unit,
    onOpenCluster: () -> Unit
) {
    val waveColors = LocalWaveLineColors.current
    val promoted = remember(column, focusedTaskId) {
        TimelineNavigationEngine.promoteFocusedInColumn(column.nodes, focusedTaskId)
    }
    val lead = promoted.first()
    val task = lead.taskWithDetails.task
    val category = lead.taskWithDetails.category
    val catColor = category?.colorHex?.let { Color(it) } ?: waveColors.waveBaseStart
    val isStart = lead.nodeType == TimelineNodeType.START
    val typeAccent = if (isStart) waveColors.startNodeColor else waveColors.deadlineNodeColor
    val isFocused = focusedTaskId == task.id
    val zoneId = remember { ZoneId.systemDefault() }
    val clockFmt = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA) }
    val clockText = remember(lead.timestampMillis) {
        Instant.ofEpochMilli(lead.timestampMillis).atZone(zoneId).format(clockFmt)
    }
    val countdown = remember(lead.timestampMillis, nowMillis, lead.nodeType, task.isCompleted) {
        UrgencyCalculator.formatCountdown(lead.timestampMillis, nowMillis, lead.nodeType, task.isCompleted)
    }

    val surfaceTop = if (isDark) {
        lerp(Color(0xFF1F3252), catColor, if (isFocused) 0.18f else 0.08f).copy(alpha = 0.88f)
    } else {
        lerp(Color(0xFFFFFFFF), catColor, if (isFocused) 0.08f else 0.03f).copy(alpha = 0.94f)
    }
    val surfaceBot = if (isDark) {
        lerp(Color(0xFF111D33), catColor, if (isFocused) 0.10f else 0.04f).copy(alpha = 0.92f)
    } else {
        lerp(Color(0xFFF1F6FD), catColor, if (isFocused) 0.06f else 0.02f).copy(alpha = 0.95f)
    }
    val borderBrush = Brush.verticalGradient(
        colors = if (isFocused) {
            listOf(catColor.copy(alpha = 0.95f), catColor.copy(alpha = 0.45f))
        } else if (isDark) {
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.09f))
        } else {
            listOf(Color.White.copy(alpha = 0.98f), waveColors.cardBorder.copy(alpha = 0.72f))
        }
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(if (isFocused) 1.4.dp else 1.dp, borderBrush),
        shadowElevation = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 336.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(surfaceTop, surfaceBot)))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (column.nodes.size >= 2) onOpenCluster()
                    else onOpenDetail(task.id)
                },
                onLongClick = { onToggleFocus(task.id) }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Canvas(modifier = Modifier.size(7.dp)) {
                        if (isStart) {
                            drawCircle(color = typeAccent)
                        } else {
                            val h = size.minDimension * 0.5f
                            drawPath(
                                path = Path().apply {
                                    moveTo(center.x, center.y - h)
                                    lineTo(center.x + h, center.y)
                                    lineTo(center.x, center.y + h)
                                    lineTo(center.x - h, center.y)
                                    close()
                                },
                                color = typeAccent
                            )
                        }
                    }
                    Text(
                        text = "$clockText ${if (isStart) "起" else "止"}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    if (lead.isPaired) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "起止相连",
                            tint = catColor.copy(alpha = 0.8f),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (column.nodes.size >= 2) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "同时刻 ${column.nodes.size}项 ›",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = countdown,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lead.urgency == TaskUrgency.OVERDUE) waveColors.overdueColor
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (category != null) {
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(catColor)
                        )
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = catColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Concentric circular completion / subtask progress ring medallion (just like Concept A!)
            val totalSubs = lead.taskWithDetails.totalSubtaskCount
            val doneSubs = lead.taskWithDetails.completedSubtaskCount
            val progress = when {
                task.isCompleted -> 1f
                totalSubs > 0 -> (doneSubs.toFloat() / totalSubs.toFloat()).coerceIn(0f, 1f)
                lead.isPaired && task.startTimeMillis != null && task.deadlineMillis != null ->
                    UrgencyCalculator.computeSpanProgress(task.startTimeMillis, task.deadlineMillis, nowMillis, false)
                else -> 0f
            }
            val fillBg by animateColorAsState(
                targetValue = if (task.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.10f),
                animationSpec = tween(180),
                label = "s3d_ring_bg"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(fillBg)
                    .clickable { onToggleComplete(task.id, task.isCompleted) }
            ) {
                if (task.isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "已完成",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 3.dp.toPx()
                        val inset = sw * 0.5f + 2.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        drawArc(
                            color = catColor.copy(alpha = 0.24f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = sw, cap = StrokeCap.Round)
                        )
                        if (progress > 0.02f) {
                            drawArc(
                                color = lerp(waveColors.waveBaseStart, catColor, 0.45f),
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}
