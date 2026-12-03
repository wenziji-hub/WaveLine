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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waveline.timeline.domain.layout.Gl3DCameraSpec
import com.waveline.timeline.domain.layout.Gl3DFramePacket
import com.waveline.timeline.domain.layout.Gl3DSceneCore
import com.waveline.timeline.domain.layout.OffscreenDirection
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
import com.waveline.timeline.ui.gl3d.Gl3DCrystalTextureView
import com.waveline.timeline.ui.theme.LocalWaveLineColors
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
import kotlin.math.hypot
import kotlin.math.max

private const val GL3D_MIN_ZOOM = 0.38f
private const val GL3D_MAX_ZOOM = 2.20f
private const val GL3D_MAX_DRAG_YAW_DEG = 28f
private const val GL3D_MAX_GYRO_YAW_DEG = 4.5f
private const val GL3D_MAX_GYRO_PITCH_DEG = 3.0f
private const val GL3D_ARCH_ENTER_MS = 320f
private const val GL3D_ARCH_EXIT_MS = 230f

private class Gl3DStageMutableRef {
    var lastPacket: Gl3DFramePacket? = null
    var previousElevatedArchIds: Set<Long> = emptySet()
    var previousSpanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap()
    var scrollVelocityDpPerSec: Float = 0f
    var glTextureView: Gl3DCrystalTextureView? = null
}

private data class GlArchAnimEntry(
    var progress: Float,
    var target: Float,
    var lastNanos: Long
)

private class GlArchLiftTracker {
    private var initialized = false
    private val entries = LinkedHashMap<Long, GlArchAnimEntry>()
    var hasActiveTransitions: Boolean = false
        private set

    fun syncActiveIds(activeIds: Set<Long>, nowNanos: Long): Boolean {
        if (!initialized) {
            initialized = true
            entries.clear()
            for (id in activeIds) entries[id] = GlArchAnimEntry(1f, 1f, nowNanos)
            hasActiveTransitions = false
            return false
        }
        for (id in activeIds) {
            val e = entries[id]
            if (e == null) entries[id] = GlArchAnimEntry(0.02f, 1f, nowNanos)
            else e.target = 1f
        }
        for ((id, e) in entries) {
            if (id !in activeIds) e.target = 0f
        }
        recompute()
        return hasActiveTransitions
    }

    fun advance(nowNanos: Long): Boolean {
        if (entries.isEmpty()) {
            hasActiveTransitions = false
            return false
        }
        val it = entries.entries.iterator()
        while (it.hasNext()) {
            val (_, e) = it.next()
            val dtMs = ((nowNanos - e.lastNanos).coerceIn(0L, 48_000_000L)) / 1_000_000f
            e.lastNanos = nowNanos
            if (e.target > e.progress) {
                e.progress = (e.progress + dtMs / GL3D_ARCH_ENTER_MS).coerceAtMost(1f)
            } else if (e.target < e.progress) {
                e.progress = (e.progress - dtMs / GL3D_ARCH_EXIT_MS).coerceAtLeast(0f)
            }
            if (e.target <= 0f && e.progress <= 0.005f) it.remove()
        }
        recompute()
        return hasActiveTransitions
    }

    fun easedLift(taskId: Long): Float {
        val e = entries[taskId] ?: return 1f
        val p = e.progress.coerceIn(0f, 1f)
        return if (e.target >= 0.5f) {
            val inv = 1f - p
            1f - inv * inv * inv
        } else {
            p * p * (3f - 2f * p)
        }
    }

    private fun recompute() {
        var anim = false
        for ((_, e) in entries) {
            if (abs(e.target - e.progress) > 0.002f) {
                anim = true
                break
            }
        }
        hasActiveTransitions = anim
    }
}

/**
 * WaveLine v9.0.0 Native OpenGL ES 3.0 True 3D VisionOS Optical Crystal Stage:
 * - Layer 1: Native `GLES30` `TextureView` with 4x MSAA FBO, 1024x1024 PCF soft shadow map,
 *   VisionOS optical Fresnel/GGX frosted crystal cylindrical upright arches, smooth flank bypass arcs,
 *   beveled glass day terraces, faceted cut ruby diamonds, emerald crystal pearls, and real GPU shader water ripples!
 * - Layer 2: Sub-pixel locked native Android frameless typography overlay with whisper-soft feathered scrim halos!
 * - Layer 3: One-hand focal levitation card, right-edge Mini-Map Scrubber, quick steppers & anchored zoom controls!
 */
@Composable
fun Gl3DTimelineView(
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

    val scrollWorldZ = remember { Animatable(0f) }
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

    val stageRef = remember { Gl3DStageMutableRef() }
    val archLiftTracker = remember { GlArchLiftTracker() }
    val archAnimWake = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val archAnimFrameNs = remember { mutableLongStateOf(0L) }
    val startNanos = remember { System.nanoTime() }

    val focusDimAnim by animateFloatAsState(
        targetValue = if (focusedTaskId != null) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "gl3d_focus_dim"
    )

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

    // Lifecycle-safe pause/resume for GL thread + optional gyroscope micro-parallax!
    val gyroYawDegState = remember { mutableFloatStateOf(0f) }
    val gyroPitchDegState = remember { mutableFloatStateOf(0f) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> stageRef.glTextureView?.setHostResumed(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> stageRef.glTextureView?.setHostResumed(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            stageRef.glTextureView?.shutdown()
            stageRef.glTextureView = null
        }
    }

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
                        val targetYaw = ((dRoll * (180.0 / PI)).toFloat() * 0.24f).coerceIn(-GL3D_MAX_GYRO_YAW_DEG, GL3D_MAX_GYRO_YAW_DEG)
                        val targetPitch = ((dPitch * (180.0 / PI)).toFloat() * 0.18f).coerceIn(-GL3D_MAX_GYRO_PITCH_DEG, GL3D_MAX_GYRO_PITCH_DEG)
                        val nextYaw = gyroYawDegState.floatValue + (targetYaw - gyroYawDegState.floatValue) * 0.14f
                        val nextPitch = gyroPitchDegState.floatValue + (targetPitch - gyroPitchDegState.floatValue) * 0.14f
                        if (abs(nextYaw - gyroYawDegState.floatValue) > 0.015f) gyroYawDegState.floatValue = nextYaw
                        if (abs(nextPitch - gyroPitchDegState.floatValue) > 0.015f) gyroPitchDegState.floatValue = nextPitch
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
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) registerSensor()
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    unregisterSensor()
                }
            }
        }
    }

    // Atomic 420ms curve-style morph state machine (smoothly morphs upright crystal arches <-> left crystal gallery!)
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

    // Living kinetic animations (ONLY read in Canvas DrawScope -> 0 parent recompositions!)
    val infiniteTransition = rememberInfiniteTransition(label = "gl3d_kinetic")
    val pulseProgressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "gl3d_pulse"
    )
    val bouncePhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "gl3d_now_bounce"
    )

    val world = remember(layout, zoomScale, zoneId) {
        Sculpted3DEngine.computeWorldGeometry(layout, zoomScale, zoneId)
    }

    LaunchedEffect(layout.nodes.isNotEmpty(), world.nowWorldY) {
        if (!hasInitializedScroll && layout.nodes.isNotEmpty()) {
            hasInitializedScroll = true
            scrollWorldZ.snapTo(world.nowWorldY)
        }
    }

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
        val clamped = targetZoom.coerceIn(GL3D_MIN_ZOOM, GL3D_MAX_ZOOM)
        if (abs(clamped - latestZoom) < 0.0005f) return
        val oldWorld = latestWorld
        val newWorld = Sculpted3DEngine.computeWorldGeometry(latestLayout, clamped, zoneId)
        val remappedZ = Sculpted3DEngine.remapScrollWorldYForZoom(scrollWorldZ.value, oldWorld, newWorld)
        scrollJob?.cancel()
        zoomScale = clamped
        coroutineScope.launch { scrollWorldZ.snapTo(remappedZ) }
    }

    fun animateScrollToWorldZ(targetZ: Float, pinColIdx: Int? = null) {
        val w = latestWorld
        val clamped = targetZ.coerceIn(w.minWorldY, w.maxWorldY)
        scrollJob?.cancel()
        updateScrollVelocity(0f)
        if (pinColIdx != null) pinnedFocalColIndex = pinColIdx
        scrollJob = coroutineScope.launch {
            scrollWorldZ.animateTo(
                targetValue = clamped,
                animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
            )
        }
    }

    LaunchedEffect(Unit) {
        scrollToNowSignal.collect {
            pinnedFocalColIndex = null
            animateScrollToWorldZ(latestWorld.nowWorldY)
        }
    }

    LaunchedEffect(pendingJumpRequest, layout, world) {
        val req = pendingJumpRequest ?: return@LaunchedEffect
        val resolved = TimelineNavigationEngine.resolveJumpTarget(req, layout, nowMillis) ?: return@LaunchedEffect
        val targetWorldZ = if (resolved.columnIndex != null && resolved.columnIndex in world.columnWorldYs.indices) {
            world.columnWorldYs[resolved.columnIndex]
        } else {
            Sculpted3DEngine.mapXDpToWorldY(
                xDp = resolved.targetXDp,
                columns = layout.timeColumns,
                columnWorldYs = world.columnWorldYs,
                worldScale = 0.92f * zoomScale.coerceIn(0.32f, 2.50f)
            )
        }
        animateScrollToWorldZ(targetWorldZ, pinColIdx = if (resolved.popCard) resolved.columnIndex else null)
        onConsumeJumpRequest(req.requestId)
    }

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
                focalPosPx = scrollWorldZ.value,
                anchors = latestDateAnchors,
                fallbackMillis = latestNowMillis,
                zoneId = zoneId
            )
        }.distinctUntilChanged().collect { epochDay ->
            latestOnFocalDay(epochDay)
        }
    }

    // Pre-measured native typography (A2: frameless crisp text + whisper-soft feathered scrim halo!)
    val terraceLabelStyle = remember(isDark) {
        TextStyle(
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            color = if (isDark) Color(0xB8A6C2E2) else Color(0xB8475569)
        )
    }
    val nowTagStyle = remember(isDark) {
        TextStyle(
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            color = if (isDark) Color(0xFFF0FBFF) else Color(0xFF0C4A6E)
        )
    }
    val textShadow = remember(isDark) {
        Shadow(
            color = if (isDark) Color(0xCC040914) else Color(0x99FFFFFF),
            offset = Offset(0f, 1.2f),
            blurRadius = 5f
        )
    }
    val clockStyle = remember(isDark, textShadow) {
        TextStyle(
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = if (isDark) Color(0xFFB4CBE6) else Color(0xFF475569),
            shadow = textShadow
        )
    }
    val titleStyle = remember(isDark, textShadow) {
        TextStyle(
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
            shadow = textShadow
        )
    }
    val nowMinuteBucket = Math.floorDiv(nowMillis, 60_000L)
    val nowTagText = remember(nowMinuteBucket, zoneId) {
        val clock = Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).format(clockFmt)
        "此刻 $clock"
    }
    val nowTagLayout = remember(nowTagText, nowTagStyle, textMeasurer) {
        textMeasurer.measure(nowTagText, nowTagStyle)
    }
    val beaconLayouts = remember(layout.timeColumns, focusedTaskId, isDark, textMeasurer) {
        layout.timeColumns.mapIndexed { idx, col ->
            val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
            val clock = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFmt)
            val title = if (col.nodes.size >= 2) "${lead.taskWithDetails.task.title.take(5)} +${col.nodes.size - 1}"
            else lead.taskWithDetails.task.title.take(7)
            idx to (textMeasurer.measure(clock, clockStyle) to textMeasurer.measure(title, titleStyle))
        }.toMap()
    }
    val terraceLabelCache = remember(isDark, textMeasurer) { HashMap<String, TextLayoutResult>() }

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
            .background(if (isDark) Color(0xFF091122) else Color(0xFFEAF2FA))
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val densityPx = density.density

        // Unified mobile gesture controller: vertical scroll+fling+snap, horizontal ±32° true 3D orbital peek, 2-finger pinch zoom!
        val gestureModifier = Modifier.pointerInput(Unit) {
            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val downPos = firstDown.position
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(firstDown.uptimeMillis, downPos)

                var gestureMode = 0 // 0=undecided, 1=verticalScroll, 2=orbitalPeek, 3=pinch
                var longPressTriggered = false
                var prevMoveUptimeMs = firstDown.uptimeMillis
                val longPressJob = coroutineScope.launch {
                    kotlinx.coroutines.delay(longPressTimeoutMs)
                    if (gestureMode == 0) {
                        val hit = stageRef.lastPacket?.let { pkt ->
                            Gl3DSceneCore.hitTestBeacon(downPos.x, downPos.y, pkt.projectedBeacons, 36.dp.toPx())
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
                                val targetZoom = (latestZoom * zChange).coerceIn(GL3D_MIN_ZOOM, GL3D_MAX_ZOOM)
                                if (abs(targetZoom - latestZoom) > 0.0005f) {
                                    val oldW = latestWorld
                                    val newW = Sculpted3DEngine.computeWorldGeometry(latestLayout, targetZoom, zoneId)
                                    val remappedZ = Sculpted3DEngine.remapScrollWorldYForZoom(scrollWorldZ.value, oldW, newW)
                                    scrollJob?.cancel()
                                    zoomScale = targetZoom
                                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        scrollWorldZ.snapTo(remappedZ)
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
                                val worldDelta = -pan.y / (densityPx * 0.58f)
                                val w = latestWorld
                                val target = (scrollWorldZ.value + worldDelta).coerceIn(w.minWorldY, w.maxWorldY)
                                val dtSec = ((change.uptimeMillis - prevMoveUptimeMs).coerceIn(4L, 64L)) / 1000f
                                prevMoveUptimeMs = change.uptimeMillis
                                updateScrollVelocity(abs(worldDelta) / dtSec)
                                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    scrollWorldZ.snapTo(target)
                                }
                                change.consume()
                            }
                            2 -> {
                                // Smooth ±32° true 3D orbital rotation around the upright crystal arches!
                                val yawDelta = (pan.x / (viewportWidthPx * 0.42f)) * GL3D_MAX_DRAG_YAW_DEG
                                val nextYaw = (dragYawDeg.value + yawDelta).coerceIn(-GL3D_MAX_DRAG_YAW_DEG, GL3D_MAX_DRAG_YAW_DEG)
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
                            val hit = stageRef.lastPacket?.let { pkt ->
                                Gl3DSceneCore.hitTestBeacon(downPos.x, downPos.y, pkt.projectedBeacons, 36.dp.toPx())
                            }
                            if (hit != null) {
                                if (hit.isFocalBand) {
                                    if (hit.isSimultaneousCluster) latestOnOpenCluster(hit.column)
                                    else latestOnNodeClick(hit.column.nodes.first().taskWithDetails.task.id)
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    animateScrollToWorldZ(hit.worldZ, pinColIdx = hit.columnIndex)
                                }
                            } else {
                                val currentFocused = latestFocusedTaskId
                                if (currentFocused != null) latestOnNodeFocusToggle(currentFocused)
                            }
                        }
                    }
                    1 -> {
                        val velPxPerSec = velocityTracker.calculateVelocity().y
                        val velWorldDpPerSec = -velPxPerSec / (densityPx * 0.58f)
                        updateScrollVelocity(velWorldDpPerSec)
                        val w = latestWorld
                        scrollJob?.cancel()
                        scrollJob = coroutineScope.launch {
                            try {
                                if (abs(velWorldDpPerSec) > 120f) {
                                    scrollWorldZ.updateBounds(w.minWorldY, w.maxWorldY)
                                    scrollWorldZ.animateDecay(
                                        initialVelocity = velWorldDpPerSec,
                                        animationSpec = exponentialDecay(frictionMultiplier = 1.45f)
                                    ) {
                                        updateScrollVelocity(velocity)
                                    }
                                }
                            } finally {
                                updateScrollVelocity(0f)
                            }
                            val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(
                                focalPosPx = scrollWorldZ.value,
                                columnPositionsPx = w.columnWorldYs,
                                maxRadiusPx = 46f
                            )
                            if (nearIdx != null) {
                                val snapTarget = w.columnWorldYs[nearIdx]
                                if (abs(snapTarget - scrollWorldZ.value) > 1.5f) {
                                    scrollWorldZ.animateTo(
                                        targetValue = snapTarget,
                                        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        }
                    }
                    2 -> {
                        if (!latestIsAngleLocked) {
                            yawJob?.cancel()
                            yawJob = coroutineScope.launch {
                                dragYawDeg.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
                                )
                            }
                        }
                    }
                }
            }
        }

        // LAYER 1: Native OpenGL ES 3.0 4x MSAA True 3D VisionOS Optical Crystal Surface!
        AndroidView(
            factory = { ctx ->
                Gl3DCrystalTextureView(ctx).also { view ->
                    stageRef.glTextureView = view
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // LAYER 2: Sub-Pixel Locked Native Typography Overlay + Frame Pump into OpenGL ES 3.0!
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            @Suppress("UNUSED_VARIABLE")
            val animTick = archAnimFrameNs.longValue
            val bouncePhase = bouncePhaseState.value
            val pulse = pulseProgressState.value
            val currentMorph = if (pendingStyleSwitch) 0f else morphAnim.value
            val nowNs = System.nanoTime()
            archLiftTracker.advance(nowNs)

            val cameraSpec = Gl3DCameraSpec(
                viewportWidthPx = size.width,
                viewportHeightPx = size.height,
                density = densityPx,
                scrollWorldZ = scrollWorldZ.value,
                zoomScale = zoomScale,
                basePitchDeg = Gl3DSceneCore.recommendedBasePitchDeg(effectiveFromStyle, effectiveToStyle, currentMorph),
                baseYawDeg = Gl3DSceneCore.recommendedBaseYawDeg(effectiveFromStyle, effectiveToStyle, currentMorph),
                dragYawDeg = dragYawDeg.value,
                gyroYawDeg = gyroYawDegState.floatValue,
                gyroPitchDeg = gyroPitchDegState.floatValue
            )

            val packet = Gl3DSceneCore.buildFrame(
                layout = layout,
                cameraSpec = cameraSpec,
                fromStyle = effectiveFromStyle,
                toStyle = effectiveToStyle,
                morphProgress = currentMorph,
                nowMillis = nowMillis,
                liveNowMillis = System.currentTimeMillis(),
                bouncePhase = bouncePhase,
                timeSec = ((nowNs - startNanos) / 1_000_000_000.0).toFloat(),
                isDark = isDark,
                focusedTaskId = focusedTaskId,
                focusDimFactor = focusDimAnim,
                pinnedFocalColumnIndex = pinnedFocalColIndex,
                scrollVelocityDpPerSec = if (isScrubbingMiniMap) Sculpted3DEngine.FLING_DAMPEN_VELOCITY_DP_S + 100f else stageRef.scrollVelocityDpPerSec,
                showFloatingArches = showFloatingArches,
                previousElevatedArchTaskIds = stageRef.previousElevatedArchIds,
                previousSpanStates = stageRef.previousSpanStates,
                archLiftProvider = { id -> archLiftTracker.easedLift(id) },
                zoneId = zoneId
            )

            stageRef.lastPacket = packet
            stageRef.previousElevatedArchIds = packet.elevatedArchTaskIds
            stageRef.previousSpanStates = packet.spanStates
            if (archLiftTracker.syncActiveIds(packet.elevatedArchTaskIds, nowNs)) {
                archAnimWake.tryEmit(Unit)
            }
            // Push exact 3D mesh + camera packet straight to the OpenGL ES 3.0 render thread!
            stageRef.glTextureView?.submitFrame(packet)

            // 2a. Engraved Frameless Day Dates aligned along projected glass slab bevel
            packet.projectedDays.forEach { d ->
                if (d.screenY in -40f..(size.height + 40f)) {
                    val lblLayout = terraceLabelCache.getOrPut(d.label) {
                        textMeasurer.measure(d.label, terraceLabelStyle)
                    }
                    rotate(degrees = d.angleDeg, pivot = Offset(d.screenX, d.screenY)) {
                        val dotGap = if (d.isToday) 8.dp.toPx() else 0f
                        val totalW = lblLayout.size.width + dotGap
                        val startX = d.screenX - totalW * 0.5f
                        if (d.isToday) {
                            drawCircle(
                                color = Color(0xFF56CCF2).copy(alpha = 0.85f),
                                radius = 2.4.dp.toPx(),
                                center = Offset(startX + 2.dp.toPx(), d.screenY)
                            )
                        }
                        drawText(
                            textLayoutResult = lblLayout,
                            topLeft = Offset(startX + dotGap, d.screenY - lblLayout.size.height * 0.5f),
                            alpha = if (d.isToday) 0.90f else 0.62f
                        )
                    }
                }
            }

            // 2b. Urgent radar pulse rings & simultaneous cluster rings + A2 Frameless Text with Whisper-Soft Feathered Scrim!
            val scrimColor = if (isDark) Color(0xFF0A1426) else Color(0xFFDCE9F7)
            packet.projectedBeacons.forEach { b ->
                if (b.headScreenY < -80f || b.headScreenY > size.height + 80f) return@forEach

                if (!b.isCompleted && !b.isDimmed &&
                    (b.urgency == TaskUrgency.OVERDUE || b.urgency == TaskUrgency.CRITICAL)
                ) {
                    val accent = if (b.urgency == TaskUrgency.OVERDUE) waveColors.overdueColor else waveColors.deadlineNodeColor
                    val r = (10f + 13f * pulse) * densityPx * b.headScale
                    drawCircle(
                        color = accent.copy(alpha = (1f - pulse) * 0.48f),
                        radius = r,
                        center = Offset(b.headScreenX, b.headScreenY),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }

                if (b.isSimultaneousCluster) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.86f * b.labelAlpha),
                        radius = (11.5f * b.headScale).dp.toPx(),
                        center = Offset(b.headScreenX, b.headScreenY),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                val layouts = beaconLayouts[b.columnIndex] ?: return@forEach
                val clkLayout = layouts.first
                val ttlLayout = layouts.second
                val maxW = max(clkLayout.size.width, ttlLayout.size.width).toFloat()
                val totalH = clkLayout.size.height + ttlLayout.size.height + 1.5.dp.toPx()
                val leftX = if (b.labelAlignRight) b.labelX - maxW else b.labelX
                val topY = b.labelY - clkLayout.size.height * 0.62f

                // Whisper-soft feathered radial mist scrim (invisible over clean slab, gently lifts text over bright crystal!)
                val cx = leftX + maxW * 0.5f
                val cy = topY + totalH * 0.5f
                val scrimR = max(maxW * 0.58f, totalH * 0.88f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            scrimColor.copy(alpha = (if (isDark) 0.36f else 0.40f) * b.labelAlpha),
                            scrimColor.copy(alpha = (if (isDark) 0.14f else 0.16f) * b.labelAlpha),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = scrimR
                    ),
                    radius = scrimR,
                    center = Offset(cx, cy)
                )

                drawText(
                    textLayoutResult = clkLayout,
                    topLeft = Offset(leftX, topY),
                    alpha = b.labelAlpha * 0.90f
                )
                drawText(
                    textLayoutResult = ttlLayout,
                    topLeft = Offset(leftX, topY + clkLayout.size.height + 1.5.dp.toPx()),
                    alpha = b.labelAlpha
                )
            }

            // 2c. Whisper-Clean VisionOS Frosted Glass `此刻 HH:mm` Floating Micro-Tag beside the 3D Aqua Droplet!
            packet.projectedNow?.let { nowInfo ->
                if (nowInfo.groundScreenY in 20f..(size.height - 20f)) {
                    val padH = 9.dp.toPx()
                    val padV = 4.dp.toPx()
                    val pillW = nowTagLayout.size.width + padH * 2f
                    val pillH = nowTagLayout.size.height + padV * 2f
                    val placeRight = nowInfo.groundScreenX < size.width * 0.66f
                    val rawLeft = if (placeRight) {
                        nowInfo.groundScreenX + 20.dp.toPx() * nowInfo.scale
                    } else {
                        nowInfo.groundScreenX - 20.dp.toPx() * nowInfo.scale - pillW
                    }
                    val pillLeft = rawLeft.coerceIn(12.dp.toPx(), (size.width - 36.dp.toPx() - pillW).coerceAtLeast(12.dp.toPx()))
                    val pillTop = (nowInfo.groundScreenY - pillH * 0.5f - 4.dp.toPx() * nowInfo.bounce.heightNorm)
                        .coerceIn(16.dp.toPx(), size.height - pillH - 16.dp.toPx())
                    val cr = CornerRadius(pillH * 0.5f, pillH * 0.5f)

                    drawRoundRect(
                        color = (if (isDark) Color(0xFF14243B) else Color(0xFFFFFFFF)).copy(alpha = if (isDark) 0.64f else 0.84f),
                        topLeft = Offset(pillLeft, pillTop),
                        size = Size(pillW, pillH),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = (if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7)).copy(alpha = if (isDark) 0.42f else 0.36f),
                        topLeft = Offset(pillLeft, pillTop),
                        size = Size(pillW, pillH),
                        cornerRadius = cr,
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = nowTagLayout,
                        topLeft = Offset(pillLeft + padH, pillTop + (pillH - nowTagLayout.size.height) * 0.5f)
                    )
                }
            }
        }

        // LAYER 3: VisionOS Interactive HUD (Continuous Focal Pebble Card, Mini-Map Scrubber, Quick Steppers & Zoom!)
        val dockedFocalBloom by remember(world, layout.timeColumns, pinnedFocalColIndex, isScrubbingMiniMap) {
            derivedStateOf {
                if (isScrubbingMiniMap) null
                else {
                    val validPinned = pinnedFocalColIndex?.takeIf {
                        it in world.columnWorldYs.indices && abs(world.columnWorldYs[it] - scrollWorldZ.value) <= 145f
                    }
                    TimelineNavigationEngine.computeDockedFocalBloom(
                        focalPosPx = scrollWorldZ.value,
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

        val showFlingGlide = isBallisticFling && !isScrubbingMiniMap
        val glidePreview by remember(showFlingGlide, layout.timeColumns, world, dateAnchors, nowMinuteBucket) {
            derivedStateOf {
                if (!showFlingGlide || layout.timeColumns.isEmpty()) null
                else {
                    val ts = TimelineNavigationEngine.interpolateTimestampAtPos(scrollWorldZ.value, dateAnchors, nowMillis)
                    val d = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
                    val today = Instant.ofEpochMilli(nowMinuteBucket * 60_000L).atZone(zoneId).toLocalDate()
                    val dateTxt = TimelineNavigationEngine.formatHeaderDateLabel(d, today)
                    val nearIdx = TimelineNavigationEngine.findNearestFocalColumnIndex(scrollWorldZ.value, world.columnWorldYs, 180f)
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
                    viewportStartPx = scrollWorldZ.value - viewportWorldSpan * 0.44f,
                    viewportEndPx = scrollWorldZ.value + viewportWorldSpan * 0.44f,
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
                    Gl3DFocalCrystalCard(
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

        val totalSpan = (world.maxWorldY - world.minWorldY).coerceAtLeast(1f)
        val nowNorm = ((world.nowWorldY - world.minWorldY) / totalSpan).coerceIn(0f, 1f)
        TimelineMiniMapScrubber(
            isVertical = true,
            markers = miniMapMarkers,
            nowNormalizedPos = nowNorm,
            viewportStartNormProvider = {
                ((scrollWorldZ.value - viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(0f, 1f)
            },
            viewportEndNormProvider = {
                val s = ((scrollWorldZ.value - viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(0f, 1f)
                ((scrollWorldZ.value + viewportWorldSpan * 0.36f - world.minWorldY) / totalSpan).coerceIn(s, 1f)
            },
            onScrubToNormalized = { norm ->
                val targetZ = world.minWorldY + totalSpan * norm.coerceIn(0f, 1f)
                pinnedFocalColIndex = null
                scrollJob?.cancel()
                coroutineScope.launch { scrollWorldZ.snapTo(targetZ) }
            },
            onScrubStateChanged = { scrubbing ->
                isScrubbingMiniMap = scrubbing
                if (!scrubbing) {
                    updateScrollVelocity(0f)
                    val near = TimelineNavigationEngine.findNearestFocalColumnIndex(scrollWorldZ.value, world.columnWorldYs, 90f)
                    if (near != null) animateScrollToWorldZ(world.columnWorldYs[near], pinColIdx = near)
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.56f)
                .padding(end = 6.dp)
        )

        val prevColIdx by remember(world) {
            derivedStateOf {
                TimelineNavigationEngine.findPrevColumnIndex(scrollWorldZ.value, world.columnWorldYs, deadzonePx = 12f)
            }
        }
        val nextColIdx by remember(world) {
            derivedStateOf {
                TimelineNavigationEngine.findNextColumnIndex(scrollWorldZ.value, world.columnWorldYs, deadzonePx = 12f)
            }
        }
        TimelineQuickStepperHud(
            canStepPrev = prevColIdx != null,
            canStepNext = nextColIdx != null,
            onStepPrev = {
                prevColIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    animateScrollToWorldZ(world.columnWorldYs[idx], pinColIdx = idx)
                }
            },
            onStepNext = {
                nextColIdx?.let { idx ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    animateScrollToWorldZ(world.columnWorldYs[idx], pinColIdx = idx)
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
                            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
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
            minZoom = GL3D_MIN_ZOOM,
            maxZoom = GL3D_MAX_ZOOM,
            onZoomOut = { applyAnchoredZoom3D(zoomScale - 0.18f) },
            onResetZoom = { applyAnchoredZoom3D(1f) },
            onZoomIn = { applyAnchoredZoom3D(zoomScale + 0.18f) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 8.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Gl3DFocalCrystalCard(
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

    // VisionOS optical crystal smoked-glass pebble card
    val surfaceTop = if (isDark) {
        lerp(Color(0xFF1F324D), catColor, if (isFocused) 0.16f else 0.06f).copy(alpha = 0.72f)
    } else {
        lerp(Color(0xFFFFFFFF), catColor, if (isFocused) 0.06f else 0.02f).copy(alpha = 0.88f)
    }
    val surfaceBot = if (isDark) {
        lerp(Color(0xFF101C2F), catColor, if (isFocused) 0.09f else 0.03f).copy(alpha = 0.82f)
    } else {
        lerp(Color(0xFFEDF4FC), catColor, if (isFocused) 0.04f else 0.01f).copy(alpha = 0.92f)
    }
    val borderBrush = Brush.verticalGradient(
        colors = if (isFocused) {
            listOf(catColor.copy(alpha = 0.90f), catColor.copy(alpha = 0.35f))
        } else if (isDark) {
            listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.10f))
        } else {
            listOf(Color.White.copy(alpha = 0.98f), Color(0xFFCBD5E1).copy(alpha = 0.60f))
        }
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(if (isFocused) 1.25.dp else 0.9.dp, borderBrush),
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 336.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(surfaceTop, surfaceBot)))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (column.nodes.size >= 2) onOpenCluster() else onOpenDetail(task.id)
                },
                onLongClick = { onToggleFocus(task.id) }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            tint = catColor.copy(alpha = 0.85f),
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
                        Box(modifier = Modifier.size(4.5.dp).clip(CircleShape).background(catColor))
                        Text(text = category.name, style = MaterialTheme.typography.labelSmall, color = catColor, maxLines = 1)
                    }
                }
            }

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
                targetValue = if (task.isCompleted) waveColors.startNodeColor else catColor.copy(alpha = 0.12f),
                animationSpec = tween(180),
                label = "gl3d_ring_bg"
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
                    Icon(Icons.Rounded.Check, contentDescription = "已完成", tint = Color.White, modifier = Modifier.size(20.dp))
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 3.dp.toPx()
                        val inset = sw * 0.5f + 2.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        drawArc(
                            color = catColor.copy(alpha = 0.25f),
                            startAngle = 0f, sweepAngle = 360f, useCenter = false,
                            topLeft = Offset(inset, inset), size = arcSize,
                            style = Stroke(width = sw, cap = StrokeCap.Round)
                        )
                        if (progress > 0.02f) {
                            drawArc(
                                color = lerp(waveColors.waveBaseStart, catColor, 0.45f),
                                startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                                topLeft = Offset(inset, inset), size = arcSize,
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}
