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
import androidx.compose.animation.core.exponentialDecay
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
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.waveline.timeline.domain.layout.NowBlade3D
import com.waveline.timeline.domain.layout.OffscreenDirection
import com.waveline.timeline.domain.layout.ProjectedPoint3D
import com.waveline.timeline.domain.layout.RecessedRail3D
import com.waveline.timeline.domain.layout.RibbonSample3D
import com.waveline.timeline.domain.layout.Scene3DSnapshot
import com.waveline.timeline.domain.layout.Sculpted3DEngine
import com.waveline.timeline.domain.layout.StyleMorphPair
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val S3D_MIN_ZOOM = 0.38f
private const val S3D_MAX_ZOOM = 2.20f
private const val S3D_MAX_DRAG_YAW_DEG = 22f
private const val S3D_MAX_GYRO_YAW_DEG = 3.5f
private const val S3D_MAX_GYRO_PITCH_DEG = 2.5f

/** Non-snapshot mutable holder so DrawScope NEVER writes to Compose MutableState! */
private class Stage3DMutableRef {
    var lastScene: Scene3DSnapshot? = null
    var previousElevatedArchIds: Set<Long> = emptySet()
    var scrollVelocityDpPerSec: Float = 0f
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
    var isHighSpeedFling by remember { mutableStateOf(false) }
    var pinnedFocalColIndex by remember { mutableStateOf<Int?>(null) }
    var hasInitializedScroll by remember { mutableStateOf(false) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    var yawJob by remember { mutableStateOf<Job?>(null) }

    // Non-snapshot mutable ref for DrawScope scene + arch hysteresis + instantaneous velocity (ZERO per-frame recomposition!)
    val stageRef = remember { Stage3DMutableRef() }

    fun updateScrollVelocity(velDpPerSec: Float) {
        val absV = abs(velDpPerSec)
        stageRef.scrollVelocityDpPerSec = absV
        val flingingNow = absV >= Sculpted3DEngine.FLING_DAMPEN_VELOCITY_DP_S
        if (isHighSpeedFling != flingingNow) {
            isHighSpeedFling = flingingNow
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
                            lerp(waveColors.canvasBackgroundTop, Color(0xFF0A1326), 0.55f),
                            lerp(waveColors.canvasBackgroundBottom, Color(0xFF11203B), 0.45f),
                            Color(0xFF070D1B)
                        )
                    } else {
                        listOf(
                            lerp(waveColors.canvasBackgroundTop, Color(0xFFEAF1FA), 0.55f),
                            lerp(waveColors.canvasBackgroundBottom, Color(0xFFF6F9FD), 0.50f),
                            Color(0xFFE6EEF8)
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
                zoneId = zoneId
            )
            stageRef.lastScene = scene
            stageRef.previousElevatedArchIds = scene.elevatedArchTaskIds

            // Soft top-left architectural skylight bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        waveColors.waveBaseStart.copy(alpha = if (isDark) 0.14f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.24f, size.height * 0.16f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.24f, size.height * 0.16f)
            )

            // 1. Stepped Frosted-Glass Day Terraces (back-to-front; side wall adapts to live yaw peek!)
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

            // 2. Recessed Frosted-Glass Rails on terrace surface (inactive spans — smooth & stable!)
            scene.recessedRails.forEach { rail ->
                drawRecessedRail3D(
                    rail = rail,
                    isDark = isDark,
                    waveColors = waveColors,
                    scratchPath = scratchPath1
                )
            }

            // 3. Sculpted Thick Luminous 3D Time-Ribbon (shadow -> backface-ordered side walls -> top face -> specular ridge)
            drawSculptedRibbon3D(
                samples = scene.ribbonSamples,
                effectiveYawDeg = camera.effectiveYawDeg,
                isDark = isDark,
                waveColors = waveColors,
                scratchPath1 = scratchPath1,
                scratchPath2 = scratchPath2
            )

            // 4. Adaptive 3D Frosted-Glass Rainbow Arches + Curved Terrace Shadows (at most 1-2!)
            scene.elevatedArches.forEach { arch ->
                drawFrostedArch3D(
                    arch = arch,
                    isDark = isDark,
                    waveColors = waveColors,
                    scratchPath1 = scratchPath1,
                    scratchPath2 = scratchPath2
                )
            }

            // 5. Translucent `此刻 HH:mm` Vertical Frosted-Glass Blade
            scene.nowBlade?.let { blade ->
                drawNowGlassBlade3D(
                    blade = blade,
                    isDark = isDark,
                    waveColors = waveColors,
                    textLayout = nowBladeTextLayout,
                    scratchPath = scratchPath1
                )
            }

            // 6. Floating 3D Emerald Orbs & Faceted Coral Diamonds + Slender Stems + Upright Billboard Micro-Labels
            scene.beacons.forEach { beacon ->
                val layouts = billboardLayouts[beacon.columnIndex]
                drawFloatingBeacon3D(
                    beacon = beacon,
                    isDark = isDark,
                    waveColors = waveColors,
                    clockLayout = layouts?.first,
                    titleLayout = layouts?.second,
                    scratchPath = scratchPath1
                )
            }
        }

        // LAYER B: Lightweight Dynamic Kinetic Overlay Canvas (ONLY pulses/glows in viewport!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pulse = pulseProgressState.value
            val flow = flowPhaseState.value
            // Read camera/morph/gyro states so overlay stays locked to Layer A even when system animations are disabled
            @Suppress("UNUSED_VARIABLE")
            val syncTick = scrollWorldY.value + dragYawDeg.value + morphAnim.value + zoomScale +
                gyroYawDegState.floatValue + gyroPitchDegState.floatValue
            val scene = stageRef.lastScene ?: return@Canvas

            // Gentle breathing cyan light-seam on `此刻` glass blade
            scene.nowBlade?.let { blade ->
                val glowAlpha = 0.24f + 0.26f * sin(PI * pulse).toFloat()
                drawLine(
                    color = waveColors.nowBeaconColor.copy(alpha = glowAlpha),
                    start = Offset(blade.seamLeft.x, blade.seamLeft.y),
                    end = Offset(blade.seamRight.x, blade.seamRight.y),
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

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

            // Moving luminous pearl along in-progress elevated 3D arches
            scene.elevatedArches.forEach { arch ->
                if (arch.arc.isInProgress && !arch.arc.isCompleted && arch.outerCurve.size >= 2) {
                    val fIdx = (flow * (arch.outerCurve.lastIndex)).toInt().coerceIn(0, arch.outerCurve.lastIndex)
                    val pt = arch.outerCurve[fIdx]
                    val catColor = Color(arch.arc.categoryColorHex)
                    drawCircle(color = catColor.copy(alpha = 0.44f), radius = 5.5.dp.toPx(), center = Offset(pt.x, pt.y))
                    drawCircle(color = Color.White.copy(alpha = 0.94f), radius = 2.2.dp.toPx(), center = Offset(pt.x, pt.y))
                }
            }
        }

        // LAYER C: Velocity-Gated Focal Z-Levitation Flattened Pebble Card (strictly synced with Sculpted3DEngine.FOCAL_BAND_RADIUS_DP!)
        val focalColIdx by remember(world, layout.timeColumns, pinnedFocalColIndex, isScrubbingMiniMap, isHighSpeedFling) {
            derivedStateOf {
                if (isScrubbingMiniMap || isHighSpeedFling) {
                    null
                } else {
                    val pinned = pinnedFocalColIndex?.takeIf {
                        it in world.columnWorldYs.indices &&
                            abs(world.columnWorldYs[it] - scrollWorldY.value) <= 130f
                    }
                    pinned ?: TimelineNavigationEngine.findNearestFocalColumnIndex(
                        focalPosPx = scrollWorldY.value,
                        columnPositionsPx = world.columnWorldYs,
                        maxRadiusPx = Sculpted3DEngine.FOCAL_BAND_RADIUS_DP
                    )
                }
            }
        }
        val focalColumn = focalColIdx?.let { layout.timeColumns.getOrNull(it) }
        val showFocalCard = focalColumn != null

        // Velocity glide banner during rapid fling (derivedStateOf -> 0 recompositions during normal scrolling!)
        val showFlingGlide = isHighSpeedFling && !isScrubbingMiniMap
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

        // Levitated 0° Flat Frosted Pebble Card in lower thumb zone (just like Concept A!)
        AnimatedVisibility(
            visible = showFocalCard,
            enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.93f, animationSpec = tween(190)),
            exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.95f, animationSpec = tween(130)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 18.dp, end = 42.dp, bottom = 54.dp)
        ) {
            focalColumn?.let { col ->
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

private fun DrawScope.drawDayTerrace3D(
    terrace: DayTerrace3D,
    showLeftSideWall: Boolean,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    labelLayout: TextLayoutResult,
    scratchPath: Path
) {
    // 1. Soft architectural drop shadow beneath slab
    val shadowColor = if (isDark) Color(0x52020610) else Color(0x1C1E293B)
    drawPath(
        path = fillQuadPath(scratchPath, terrace.shadowBL, terrace.shadowBR, terrace.shadowFR, terrace.shadowFL),
        color = shadowColor
    )

    // 2. Front extruded glass thickness wall
    val frontWallColor = if (isDark) {
        if (terrace.isToday) Color(0xFF1A2944).copy(alpha = 0.90f) else Color(0xFF132036).copy(alpha = 0.86f)
    } else {
        if (terrace.isToday) Color(0xFFDCE7F5).copy(alpha = 0.92f) else Color(0xFFE4ECF6).copy(alpha = 0.88f)
    }
    drawPath(
        path = fillQuadPath(scratchPath, terrace.topFL, terrace.topFR, terrace.botFR, terrace.botFL),
        color = frontWallColor
    )

    // 3. Adaptive extruded side wall: LEFT wall visible when peeking right (yaw > 0), RIGHT wall when yaw <= 0!
    val sideWallColor = if (showLeftSideWall) {
        if (isDark) Color(0xFF16243D).copy(alpha = 0.88f) else Color(0xFFD7E3F1).copy(alpha = 0.90f)
    } else {
        if (isDark) Color(0xFF0E182B).copy(alpha = 0.88f) else Color(0xFFD0DEEE).copy(alpha = 0.88f)
    }
    if (showLeftSideWall) {
        drawPath(
            path = fillQuadPath(scratchPath, terrace.topBL, terrace.topFL, terrace.botFL, terrace.botBL),
            color = sideWallColor
        )
    } else {
        drawPath(
            path = fillQuadPath(scratchPath, terrace.topBR, terrace.topFR, terrace.botFR, terrace.botBR),
            color = sideWallColor
        )
    }

    // 4. Translucent frosted-glass top terrace surface with gentle top-left specular wash
    val topBaseStart = if (isDark) {
        lerp(Color(0xFF283A57), waveColors.waveBaseStart, if (terrace.isToday) 0.14f else 0.06f).copy(alpha = 0.72f)
    } else {
        lerp(Color(0xFFFFFFFF), waveColors.waveBaseStart, if (terrace.isToday) 0.08f else 0.03f).copy(alpha = 0.88f)
    }
    val topBaseEnd = if (isDark) {
        Color(0xFF162238).copy(alpha = 0.78f)
    } else {
        Color(0xFFEBF2FA).copy(alpha = 0.86f)
    }
    drawPath(
        path = fillQuadPath(scratchPath, terrace.topBL, terrace.topBR, terrace.topFR, terrace.topFL),
        brush = Brush.linearGradient(
            colors = listOf(topBaseStart, topBaseEnd),
            start = Offset(terrace.topBL.x, terrace.topBL.y),
            end = Offset(terrace.topFR.x, terrace.topFR.y)
        )
    )

    // 5. Crisp specular glass bevel rim highlights (top-left & front-top lip)
    val rimColor = if (isDark) Color.White.copy(alpha = if (terrace.isToday) 0.24f else 0.14f)
    else Color.White.copy(alpha = 0.88f)
    val subtleEdge = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0x3064748B)
    drawLine(
        color = rimColor,
        start = Offset(terrace.topBL.x, terrace.topBL.y),
        end = Offset(terrace.topBR.x, terrace.topBR.y),
        strokeWidth = 1.2.dp.toPx()
    )
    drawLine(
        color = rimColor,
        start = Offset(terrace.topFL.x, terrace.topFL.y),
        end = Offset(terrace.topFR.x, terrace.topFR.y),
        strokeWidth = 1.1.dp.toPx()
    )
    drawLine(
        color = subtleEdge,
        start = Offset(terrace.topBL.x, terrace.topBL.y),
        end = Offset(terrace.topFL.x, terrace.topFL.y),
        strokeWidth = 0.9.dp.toPx()
    )

    // 6. Subtle etched date plate along terrace bevel edge (`11/28 今天`)
    rotate(
        degrees = terrace.labelAngleDeg,
        pivot = Offset(terrace.labelPos.x, terrace.labelPos.y)
    ) {
        drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(
                terrace.labelPos.x - labelLayout.size.width * 0.5f,
                terrace.labelPos.y - labelLayout.size.height * 0.5f
            ),
            alpha = if (terrace.isToday) 0.92f else 0.70f
        )
    }
}

private fun DrawScope.drawRecessedRail3D(
    rail: RecessedRail3D,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath: Path
) {
    val pts = rail.points
    if (pts.size < 2) return
    val catColor = Color(rail.arc.categoryColorHex)
    // Smooth quadratic Bezier curve so recessed terrace rails look machined and silky (zero polygonal kinks!)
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

    // Recessed frosted glass groove shadow
    drawPath(
        path = scratchPath,
        color = if (isDark) Color(0x5A040915) else Color(0x1E334155),
        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Inner subtle frosted channel tint
    drawPath(
        path = scratchPath,
        color = catColor.copy(alpha = if (rail.arc.isCompleted) 0.14f else if (rail.isFocused) 0.58f else 0.30f),
        style = Stroke(width = 4.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Specular lip highlight
    drawPath(
        path = scratchPath,
        color = Color.White.copy(alpha = if (isDark) 0.24f else 0.58f),
        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    rail.progressPoint?.let { pt ->
        drawCircle(color = catColor.copy(alpha = 0.85f), radius = 2.8.dp.toPx(), center = Offset(pt.x, pt.y))
        drawCircle(color = Color.White, radius = 1.1.dp.toPx(), center = Offset(pt.x, pt.y))
    }
}

private fun DrawScope.drawSculptedRibbon3D(
    samples: List<RibbonSample3D>,
    effectiveYawDeg: Float,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath1: Path,
    scratchPath2: Path
) {
    if (samples.size < 2) return

    // 1. Soft cast shadow on terrace surface
    scratchPath1.reset()
    scratchPath1.moveTo(samples[0].shadowLeft.x, samples[0].shadowLeft.y)
    for (i in 1 until samples.size) {
        scratchPath1.lineTo(samples[i].shadowLeft.x, samples[i].shadowLeft.y)
    }
    for (i in samples.lastIndex downTo 0) {
        scratchPath1.lineTo(samples[i].shadowRight.x, samples[i].shadowRight.y)
    }
    scratchPath1.close()
    drawPath(
        path = scratchPath1,
        color = if (isDark) Color(0x46020814) else Color(0x201E293B)
    )

    // 2. Backface-ordered extruded 3D side wall thickness (back wall first, front wall second -> crisp depth at ANY yaw!)
    val startBase = lerp(waveColors.waveBaseStart, Color(0xFF7DD3FC), if (isDark) 0.35f else 0.12f)
    val endBase = lerp(waveColors.waveBaseEnd, Color(0xFFA78BFA), if (isDark) 0.28f else 0.12f)
    val leftFront = effectiveYawDeg > 0f

    for (i in 0 until samples.lastIndex) {
        val a = samples[i]
        val b = samples[i + 1]
        val segColor = lerp(startBase, endBase, (a.progressT + b.progressT) * 0.5f)
        val frontShade = lerp(segColor, if (isDark) Color(0xFF0A1428) else Color(0xFF334155), 0.42f)
            .copy(alpha = if (isDark) 0.88f else 0.76f)
        val backShade = lerp(segColor, if (isDark) Color(0xFF060C1A) else Color(0xFF475569), 0.56f)
            .copy(alpha = if (isDark) 0.65f else 0.54f)

        if (leftFront) {
            drawPath(fillQuadPath(scratchPath1, a.rightTop, b.rightTop, b.rightBase, a.rightBase), color = backShade)
            drawPath(fillQuadPath(scratchPath2, a.leftTop, b.leftTop, b.leftBase, a.leftBase), color = frontShade)
        } else {
            drawPath(fillQuadPath(scratchPath1, a.leftTop, b.leftTop, b.leftBase, a.leftBase), color = backShade)
            drawPath(fillQuadPath(scratchPath2, a.rightTop, b.rightTop, b.rightBase, a.rightBase), color = frontShade)
        }
    }

    // 3. Luminous sculpted top ribbon surface
    scratchPath1.reset()
    scratchPath1.moveTo(samples[0].leftTop.x, samples[0].leftTop.y)
    for (i in 1 until samples.size) {
        scratchPath1.lineTo(samples[i].leftTop.x, samples[i].leftTop.y)
    }
    for (i in samples.lastIndex downTo 0) {
        scratchPath1.lineTo(samples[i].rightTop.x, samples[i].rightTop.y)
    }
    scratchPath1.close()

    drawPath(
        path = scratchPath1,
        brush = Brush.verticalGradient(
            colors = listOf(
                startBase.copy(alpha = if (isDark) 0.90f else 0.84f),
                lerp(startBase, endBase, 0.52f).copy(alpha = if (isDark) 0.88f else 0.82f),
                endBase.copy(alpha = if (isDark) 0.88f else 0.80f)
            ),
            startY = samples.first().centerTop.y,
            endY = samples.last().centerTop.y
        )
    )

    // 4. Glossy specular rim highlights along both ribbon edges
    scratchPath1.reset()
    scratchPath1.moveTo(samples[0].leftTop.x, samples[0].leftTop.y)
    for (i in 1 until samples.size) {
        scratchPath1.lineTo(samples[i].leftTop.x, samples[i].leftTop.y)
    }
    drawPath(
        path = scratchPath1,
        color = Color.White.copy(alpha = if (isDark) 0.62f else 0.88f),
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    scratchPath2.reset()
    scratchPath2.moveTo(samples[0].rightTop.x, samples[0].rightTop.y)
    for (i in 1 until samples.size) {
        scratchPath2.lineTo(samples[i].rightTop.x, samples[i].rightTop.y)
    }
    drawPath(
        path = scratchPath2,
        color = Color.White.copy(alpha = if (isDark) 0.28f else 0.56f),
        style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawFrostedArch3D(
    arch: Arch3D,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    scratchPath1: Path,
    scratchPath2: Path
) {
    val outer = arch.outerCurve
    val inner = arch.innerCurve
    val side = arch.sideWallOuter
    val shadow = arch.shadowCurve
    if (outer.size < 2) return

    val catColor = Color(arch.arc.categoryColorHex)
    val startTint = lerp(waveColors.startNodeColor, Color(0xFF99F6E4), 0.35f)
    val midTint = lerp(catColor, Color(0xFFDDD6FE), 0.40f)
    val endTint = lerp(waveColors.deadlineNodeColor, Color(0xFFFBCFE8), 0.35f)

    // 1. Curved soft shadow projected onto the terrace surface below the arch!
    scratchPath1.reset()
    scratchPath1.moveTo(shadow[0].x, shadow[0].y)
    for (i in 1 until shadow.size) {
        scratchPath1.lineTo(shadow[i].x, shadow[i].y)
    }
    drawPath(
        path = scratchPath1,
        color = if (isDark) Color(0x3C030712) else Color(0x1E0F172A),
        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = scratchPath1,
        color = if (isDark) Color(0x28030712) else Color(0x120F172A),
        style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // 2. 3D Extruded glass side thickness ribbon
    scratchPath1.reset()
    scratchPath1.moveTo(outer[0].x, outer[0].y)
    for (i in 1 until outer.size) scratchPath1.lineTo(outer[i].x, outer[i].y)
    for (i in side.lastIndex downTo 0) scratchPath1.lineTo(side[i].x, side[i].y)
    scratchPath1.close()
    drawPath(
        path = scratchPath1,
        brush = Brush.linearGradient(
            colors = listOf(
                startTint.copy(alpha = if (isDark) 0.42f else 0.38f),
                midTint.copy(alpha = if (isDark) 0.48f else 0.42f),
                endTint.copy(alpha = if (isDark) 0.42f else 0.38f)
            ),
            start = Offset(outer.first().x, outer.first().y),
            end = Offset(outer.last().x, outer.last().y)
        )
    )

    // 3. Main translucent frosted-glass rainbow arch front face (outer -> inner closed silhouette)
    scratchPath2.reset()
    scratchPath2.moveTo(outer[0].x, outer[0].y)
    for (i in 1 until outer.size) scratchPath2.lineTo(outer[i].x, outer[i].y)
    for (i in inner.lastIndex downTo 0) scratchPath2.lineTo(inner[i].x, inner[i].y)
    scratchPath2.close()

    val glassAlpha = if (arch.isFocused) 0.78f else 0.64f
    drawPath(
        path = scratchPath2,
        brush = Brush.linearGradient(
            colors = listOf(
                startTint.copy(alpha = glassAlpha),
                Color.White.copy(alpha = if (isDark) 0.46f else 0.72f),
                midTint.copy(alpha = glassAlpha),
                endTint.copy(alpha = glassAlpha)
            ),
            start = Offset(outer.first().x, outer.first().y),
            end = Offset(outer.last().x, outer.last().y)
        )
    )

    // 4. Crisp luminous prismatic crest & underside glass rim
    scratchPath1.reset()
    scratchPath1.moveTo(outer[0].x, outer[0].y)
    for (i in 1 until outer.size) scratchPath1.lineTo(outer[i].x, outer[i].y)
    drawPath(
        path = scratchPath1,
        color = Color.White.copy(alpha = if (arch.isFocused) 0.88f else 0.68f),
        style = Stroke(width = (if (arch.isFocused) 2.dp else 1.5.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    scratchPath2.reset()
    scratchPath2.moveTo(inner[0].x, inner[0].y)
    for (i in 1 until inner.size) scratchPath2.lineTo(inner[i].x, inner[i].y)
    drawPath(
        path = scratchPath2,
        color = midTint.copy(alpha = if (arch.isFocused) 0.72f else 0.46f),
        style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    arch.progressPoint?.let { pt ->
        drawCircle(color = waveColors.nowBeaconColor.copy(alpha = 0.48f), radius = 6.dp.toPx(), center = Offset(pt.x, pt.y))
        drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = Offset(pt.x, pt.y))
    }
}

private fun DrawScope.drawNowGlassBlade3D(
    blade: NowBlade3D,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    textLayout: TextLayoutResult,
    scratchPath: Path
) {
    // 1. Glowing cyan light-seam where glass blade intersects ribbon & terrace
    drawLine(
        color = waveColors.nowBeaconColor.copy(alpha = if (isDark) 0.34f else 0.24f),
        start = Offset(blade.bottomLeft.x, blade.bottomLeft.y),
        end = Offset(blade.bottomRight.x, blade.bottomRight.y),
        strokeWidth = 9.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = waveColors.nowBeaconColor.copy(alpha = 0.86f),
        start = Offset(blade.seamLeft.x, blade.seamLeft.y),
        end = Offset(blade.seamRight.x, blade.seamRight.y),
        strokeWidth = 2.4.dp.toPx(),
        cap = StrokeCap.Round
    )

    // 2. Translucent frosted glass vertical blade body
    fillQuadPath(scratchPath, blade.bottomLeft, blade.bottomRight, blade.topRight, blade.topLeft)
    drawPath(
        path = scratchPath,
        brush = Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    Color(0xB8E0F2FE),
                    waveColors.nowBeaconColor.copy(alpha = 0.46f),
                    waveColors.nowBeaconColor.copy(alpha = 0.28f)
                )
            } else {
                listOf(
                    Color(0xD6FFFFFF),
                    waveColors.nowBeaconColor.copy(alpha = 0.28f),
                    waveColors.nowBeaconColor.copy(alpha = 0.16f)
                )
            },
            startY = min(blade.topLeft.y, blade.topRight.y),
            endY = maxOf(blade.bottomLeft.y, blade.bottomRight.y)
        )
    )
    // Crisp frosted glass rim
    drawPath(
        path = scratchPath,
        color = Color.White.copy(alpha = if (isDark) 0.65f else 0.90f),
        style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
    )

    // 3. Crisp `此刻 HH:mm` typography tilted cleanly along blade top edge
    rotate(
        degrees = blade.bladeAngleDeg.coerceIn(-22f, 22f),
        pivot = Offset(blade.centerAnchor.x, blade.centerAnchor.y)
    ) {
        drawText(
            textLayoutResult = textLayout,
            topLeft = Offset(
                blade.centerAnchor.x - textLayout.size.width * 0.5f,
                blade.centerAnchor.y - textLayout.size.height * 0.5f
            )
        )
    }
}

private fun DrawScope.drawFloatingBeacon3D(
    beacon: Beacon3D,
    isDark: Boolean,
    waveColors: WaveLineExtraColors,
    clockLayout: TextLayoutResult?,
    titleLayout: TextLayoutResult?,
    scratchPath: Path
) {
    val scale = beacon.headCenter.scale
    val alpha = when {
        beacon.isFocused || beacon.isFocalBand -> 1f
        beacon.isDimmed -> 0.24f
        beacon.isCompleted -> 0.55f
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

    // 2. Slender translucent stem connecting ribbon to floating orb/diamond
    drawLine(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.72f * alpha),
                coreColor.copy(alpha = 0.78f * alpha),
                coreColor.copy(alpha = 0.25f * alpha)
            ),
            startY = beacon.headCenter.y,
            endY = beacon.stemBase.y
        ),
        start = Offset(beacon.stemBase.x, beacon.stemBase.y),
        end = Offset(beacon.headCenter.x, beacon.headCenter.y),
        strokeWidth = (if (beacon.isFocused || beacon.isFocalBand) 2.2f else 1.5f) * density * scale,
        cap = StrokeCap.Round
    )

    val center = Offset(beacon.headCenter.x, beacon.headCenter.y)
    val baseRadius = (if (beacon.isFocused || beacon.isFocalBand) 12.0f else 9.6f) * density * scale

    // 3. Soft ambient aura behind floating 3D jewel
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(coreColor.copy(alpha = (if (beacon.isFocused) 0.42f else 0.24f) * alpha), Color.Transparent),
            center = center,
            radius = baseRadius * 2.1f
        ),
        radius = baseRadius * 2.1f,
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
        val padH = 6.dp.toPx()
        val padV = 3.dp.toPx()
        drawRoundRect(
            color = (if (isDark) Color(0xFF0A1426) else Color(0xFFF8FAFC))
                .copy(alpha = (if (isDark) 0.42f else 0.56f) * beacon.labelAlpha),
            topLeft = Offset(leftX - padH, topY - padV),
            size = Size(maxW + padH * 2f, totalH + padV * 2f),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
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

    val surfaceFill = if (isDark) {
        lerp(Color(0xFF1A253A), catColor, if (isFocused) 0.14f else 0.06f).copy(alpha = 0.94f)
    } else {
        lerp(Color(0xFFFFFFFF), catColor, if (isFocused) 0.08f else 0.03f).copy(alpha = 0.96f)
    }
    val borderColor = if (isFocused) {
        catColor.copy(alpha = 0.85f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.18f)
    } else {
        waveColors.cardBorder.copy(alpha = 0.88f)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = surfaceFill,
        border = BorderStroke(if (isFocused) 1.4.dp else 1.dp, borderColor),
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 336.dp)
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
