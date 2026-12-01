package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class Camera3DConfig(
    val viewportWidthPx: Float,
    val viewportHeightPx: Float,
    val density: Float,
    val scrollWorldY: Float,
    val zoomScale: Float = 1f,
    val basePitchDeg: Float = 32f,
    val baseYawDeg: Float = -6.0f,
    val dragYawDeg: Float = 0f,
    val gyroYawDeg: Float = 0f,
    val gyroPitchDeg: Float = 0f,
    val focalDistanceDp: Float = 1580f
) {
    val effectivePitchDeg: Float get() = (basePitchDeg + gyroPitchDeg).coerceIn(22f, 44f)
    val effectiveYawDeg: Float get() = (baseYawDeg + dragYawDeg + gyroYawDeg).coerceIn(-34f, 22f)
    val screenOriginX: Float get() = viewportWidthPx * 0.48f
    val screenOriginY: Float get() = viewportHeightPx * 0.46f
}

data class ProjectedPoint3D(
    val x: Float,
    val y: Float,
    val scale: Float,
    val depth: Float
)

enum class ArchSide3D {
    LEFT,
    RIGHT
}

data class DayTerrace3D(
    val dayIndex: Int,
    val date: LocalDate,
    val label: String,
    val isToday: Boolean,
    val startWorldY: Float,
    val endWorldY: Float,
    val topZ: Float,
    val topBL: ProjectedPoint3D,
    val topBR: ProjectedPoint3D,
    val topFR: ProjectedPoint3D,
    val topFL: ProjectedPoint3D,
    val botFL: ProjectedPoint3D,
    val botFR: ProjectedPoint3D,
    val botBR: ProjectedPoint3D,
    val botBL: ProjectedPoint3D,
    val shadowFL: ProjectedPoint3D,
    val shadowFR: ProjectedPoint3D,
    val shadowBR: ProjectedPoint3D,
    val shadowBL: ProjectedPoint3D,
    val labelPos: ProjectedPoint3D,
    val labelAngleDeg: Float,
    val gridLines: List<Pair<ProjectedPoint3D, ProjectedPoint3D>> = emptyList()
)

data class RibbonSample3D(
    val worldY: Float,
    val worldX: Float,
    val centerTop: ProjectedPoint3D,
    val leftTop: ProjectedPoint3D,
    val rightTop: ProjectedPoint3D,
    val leftBase: ProjectedPoint3D,
    val rightBase: ProjectedPoint3D,
    val shadowLeft: ProjectedPoint3D,
    val shadowRight: ProjectedPoint3D,
    val progressT: Float
)

data class NowBlade3D(
    val worldY: Float,
    val worldX: Float,
    val label: String,
    val bottomLeft: ProjectedPoint3D,
    val bottomRight: ProjectedPoint3D,
    val topRight: ProjectedPoint3D,
    val topLeft: ProjectedPoint3D,
    val seamLeft: ProjectedPoint3D,
    val seamRight: ProjectedPoint3D,
    val centerAnchor: ProjectedPoint3D,
    val bladeAngleDeg: Float,
    val ribbonContactPoint: ProjectedPoint3D = centerAnchor
)

data class Arch3D(
    val arc: WaveSpanArcLayout,
    val startWorldY: Float,
    val endWorldY: Float,
    val peakHeightDp: Float,
    val nestTier: Int,
    val isFocused: Boolean,
    val outerCurve: List<ProjectedPoint3D>,
    val innerCurve: List<ProjectedPoint3D>,
    val sideWallOuter: List<ProjectedPoint3D>,
    val shadowCurve: List<ProjectedPoint3D>,
    val progressPoint: ProjectedPoint3D?,
    val centerCurve: List<ProjectedPoint3D> = emptyList(),
    val groundBaseCurve: List<ProjectedPoint3D> = emptyList(),
    val startFoot: ProjectedPoint3D? = outerCurve.firstOrNull(),
    val endFoot: ProjectedPoint3D? = outerCurve.lastOrNull(),
    val side: ArchSide3D = ArchSide3D.LEFT,
    val tubeRadiusPx: Float = 16f
)

data class RecessedRail3D(
    val arc: WaveSpanArcLayout,
    val isFocused: Boolean,
    val points: List<ProjectedPoint3D>,
    val progressPoint: ProjectedPoint3D?,
    val isFoldedShort: Boolean = false,
    val isBypassDetour: Boolean = false
)

data class Beacon3D(
    val columnIndex: Int,
    val column: TimeColumnLayout,
    val worldY: Float,
    val worldX: Float,
    val hoverHeightDp: Float,
    val isElevatedPriority: Boolean,
    val isFocused: Boolean,
    val isFocalBand: Boolean,
    val isStart: Boolean,
    val isSimultaneousCluster: Boolean,
    val isCompleted: Boolean,
    val isDimmed: Boolean,
    val urgency: TaskUrgency,
    val categoryColorHex: Long,
    val clockLabel: String,
    val shortTitle: String,
    val groundShadow: ProjectedPoint3D,
    val stemBase: ProjectedPoint3D,
    val headCenter: ProjectedPoint3D,
    val labelPos: GeoPoint,
    val labelAlignRight: Boolean,
    val labelAlpha: Float,
    val focalBloom: Float = 0f
)

data class MiniMapDot3D(
    val columnIndex: Int,
    val normalizedPos: Float,
    val colorHex: Long,
    val isUrgent: Boolean,
    val isCompleted: Boolean
)

data class Adaptive3DArchSelection(
    val elevatedArcs: List<WaveSpanArcLayout>,
    val recessedArcs: List<WaveSpanArcLayout>,
    val elevatedTaskIds: Set<Long>,
    val hiddenWideArcs: List<WaveSpanArcLayout> = emptyList(),
    val foldedShortArcs: List<WaveSpanArcLayout> = emptyList(),
    val spanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap(),
    val archSides: Map<Long, ArchSide3D> = emptyMap(),
    val bypassDetourTaskIds: Set<Long> = emptySet()
)

data class StageWorldGeometry3D(
    val columnWorldYs: List<Float>,
    val nowWorldY: Float,
    val minWorldY: Float,
    val maxWorldY: Float,
    val halfWaveWorldDp: Float
)

data class Scene3DSnapshot(
    val camera: Camera3DConfig,
    val world: StageWorldGeometry3D,
    val terraces: List<DayTerrace3D>,
    val recessedRails: List<RecessedRail3D>,
    val ribbonSamples: List<RibbonSample3D>,
    val nowBlade: NowBlade3D?,
    val elevatedArches: List<Arch3D>,
    val beacons: List<Beacon3D>,
    val focalColumnIndex: Int?,
    val elevatedArchTaskIds: Set<Long>,
    val miniMapDots: List<MiniMapDot3D>,
    val nowNormalizedPos: Float,
    val dateAnchors: List<TimelineDateAnchor>,
    val exitingArches: List<Arch3D> = emptyList(),
    val spanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap(),
    val hiddenWideTaskIds: Set<Long> = emptySet()
)

/**
 * Pure Kotlin 3D architectural stage engine for WaveLine v8.1「浮光时台 · 立体浮雕时间舞台」:
 * - Zero Android / Compose / AWT dependencies -> 100% JVM unit-testable and reusable for
 *   offline preview export AND 120fps Android DrawScope rendering!
 * - Telephoto gentle oblique projection (`pitch ~32°`, `yaw ~-8.5°`, `0.84x..1.09x` scale)
 *   for effortless eye comfort & zero text distortion.
 * - 3D-specialized Zoom-Adaptive + Contextual Lonely Protection + Viewport-Enclosure Wall Rule
 *   + Crossing-Free + Strict `<= 2` Inner-Layers + Focus-Override arch selector.
 */
object Sculpted3DEngine {

    const val RIBBON_HALF_WIDTH_DP = 12.5f
    const val RIBBON_TOP_Z_DP = 7.5f
    const val TERRACE_HALF_WIDTH_DP = 164f
    const val TERRACE_THICKNESS_DP = 13.5f
    const val BASE_RIBBON_AMPLITUDE_DP = 52f
    const val NORMAL_BEACON_HOVER_DP = 25f
    const val PRIORITY_BEACON_HOVER_DP = 38f
    const val FOCAL_BAND_RADIUS_DP = 112f
    const val FLING_DAMPEN_VELOCITY_DP_S = 750f
    const val MAX_AMBIENT_3D_ARCHES = 2

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

    /**
     * Projects 3D stage coordinates `(worldX, worldY, worldZ)` in dp units into 2D screen pixels.
     * - `+worldX`: right across terrace
     * - `+worldY`: forward in time (down-screen)
     * - `+worldZ`: physical elevation upward off terrace surface
     */
    fun project(
        worldX: Float,
        worldY: Float,
        worldZ: Float,
        camera: Camera3DConfig
    ): ProjectedPoint3D {
        val yawRad = camera.effectiveYawDeg * (PI / 180.0)
        val pitchRad = camera.effectivePitchDeg * (PI / 180.0)
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()

        val relY = worldY - camera.scrollWorldY
        val rx = worldX * cosY - relY * sinY
        val ry = worldX * sinY + relY * cosY
        val rz = worldZ

        // Telephoto perspective depth: earlier times (ry < 0) gently recede, closer times (ry > 0) gently grow
        val depth = (camera.focalDistanceDp - ry * cosP - rz * sinP)
            .coerceAtLeast(camera.focalDistanceDp * 0.42f)
        val scale = (camera.focalDistanceDp / depth).coerceIn(0.68f, 1.32f)

        val camX = rx
        val camY = ry * sinP - rz * cosP

        return ProjectedPoint3D(
            x = camera.screenOriginX + camX * scale * camera.density,
            y = camera.screenOriginY + camY * scale * camera.density,
            scale = scale,
            depth = depth
        )
    }

    /**
     * Computes clean chronological world-Y positions for every time column, guaranteeing crisp spacing
     * and generous day terrace margins at any zoom level (`0.38x ~ 2.20x`).
     */
    fun computeWorldGeometry(
        layout: WaveTimelineLayout,
        zoomScale: Float,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StageWorldGeometry3D {
        val cols = layout.timeColumns
        val safeZoom = zoomScale.coerceIn(0.32f, 2.50f)
        val worldScale = 0.92f * safeZoom
        val halfWaveDp = (layout.halfWaveLengthDp * worldScale).coerceAtLeast(48f)

        if (cols.isEmpty()) {
            return StageWorldGeometry3D(
                columnWorldYs = emptyList(),
                nowWorldY = 0f,
                minWorldY = -120f,
                maxWorldY = 120f,
                halfWaveWorldDp = halfWaveDp
            )
        }

        val minStepDp = (58f * safeZoom.coerceIn(0.62f, 1.45f)).coerceAtLeast(36f)
        val dayBoundaryGapDp = 42f * safeZoom.coerceIn(0.75f, 1.25f)
        val colYs = FloatArray(cols.size)
        var prevDate: LocalDate? = null
        var cursorY = 0f

        for (i in cols.indices) {
            val col = cols[i]
            val date = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).toLocalDate()
            if (i == 0) {
                colYs[0] = 0f
                cursorY = 0f
            } else {
                val rawDelta = (col.xDp - cols[i - 1].xDp) * worldScale
                val extraDay = if (date != prevDate) dayBoundaryGapDp else 0f
                val step = max(rawDelta, minStepDp) + extraDay
                cursorY += step
                colYs[i] = cursorY
            }
            prevDate = date
        }

        val colYList = colYs.toList()
        val nowWorldY = mapXDpToWorldY(layout.nowXDp, cols, colYList, worldScale)
        val minY = min(colYList.first(), nowWorldY) - 96f
        val maxY = max(colYList.last(), nowWorldY) + 120f

        return StageWorldGeometry3D(
            columnWorldYs = colYList,
            nowWorldY = nowWorldY,
            minWorldY = minY,
            maxWorldY = maxY,
            halfWaveWorldDp = halfWaveDp
        )
    }

    fun mapXDpToWorldY(
        xDp: Float,
        columns: List<TimeColumnLayout>,
        columnWorldYs: List<Float>,
        worldScale: Float
    ): Float {
        if (columns.isEmpty() || columnWorldYs.isEmpty()) return 0f
        val first = columns.first()
        if (xDp <= first.xDp) {
            return columnWorldYs.first() - (first.xDp - xDp) * worldScale
        }
        val lastIdx = columns.lastIndex
        val last = columns[lastIdx]
        if (xDp >= last.xDp) {
            return columnWorldYs[lastIdx] + (xDp - last.xDp) * worldScale
        }
        for (i in 0 until lastIdx) {
            val c0 = columns[i]
            val c1 = columns[i + 1]
            if (xDp in c0.xDp..c1.xDp) {
                val span = (c1.xDp - c0.xDp).coerceAtLeast(0.5f)
                val frac = ((xDp - c0.xDp) / span).coerceIn(0f, 1f)
                return columnWorldYs[i] + frac * (columnWorldYs[i + 1] - columnWorldYs[i])
            }
        }
        return columnWorldYs.first()
    }

    /**
     * Remaps `oldScrollWorldY` seamlessly from [oldWorld] into [newWorld] during pinch/button zoom
     * so the exact focal timestamp/column stays anchored under the user's gaze without jumping!
     */
    fun remapScrollWorldYForZoom(
        oldScrollWorldY: Float,
        oldWorld: StageWorldGeometry3D,
        newWorld: StageWorldGeometry3D
    ): Float {
        val oldCols = oldWorld.columnWorldYs
        val newCols = newWorld.columnWorldYs
        if (oldCols.isEmpty() || newCols.size != oldCols.size) {
            return oldScrollWorldY.coerceIn(newWorld.minWorldY, newWorld.maxWorldY)
        }
        val mapped = when {
            oldCols.size == 1 -> newCols[0] + (oldScrollWorldY - oldCols[0])
            oldScrollWorldY <= oldCols.first() -> {
                val ratio = (newWorld.halfWaveWorldDp / oldWorld.halfWaveWorldDp.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                newCols.first() + (oldScrollWorldY - oldCols.first()) * ratio
            }
            oldScrollWorldY >= oldCols.last() -> {
                val ratio = (newWorld.halfWaveWorldDp / oldWorld.halfWaveWorldDp.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                newCols.last() + (oldScrollWorldY - oldCols.last()) * ratio
            }
            else -> {
                var lo = 0
                var hi = oldCols.lastIndex
                while (lo + 1 < hi) {
                    val mid = (lo + hi) ushr 1
                    if (oldCols[mid] <= oldScrollWorldY) lo = mid else hi = mid
                }
                val span = (oldCols[hi] - oldCols[lo]).coerceAtLeast(0.001f)
                val frac = ((oldScrollWorldY - oldCols[lo]) / span).coerceIn(0f, 1f)
                newCols[lo] + frac * (newCols[hi] - newCols[lo])
            }
        }
        return mapped.coerceIn(newWorld.minWorldY, newWorld.maxWorldY)
    }

    /**
     * Evaluates lateral 3D ribbon curve `worldX` at `worldY`, adapting gracefully to all 5 curve styles
     * and smoothly morphing between [fromStyle] and [toStyle].
     */
    fun evalRibbonWorldX(
        worldY: Float,
        columnWorldYs: List<Float>,
        halfWaveWorldDp: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float
    ): Float {
        val u = WaveLayoutEngine.wavePhaseU(
            pos = worldY,
            nodePositions = columnWorldYs,
            startOffset = columnWorldYs.firstOrNull() ?: 0f,
            halfWaveLength = halfWaveWorldDp
        )
        // Slight visual breathing reduction in HORIZON_ARC so translucent 3D arches own the silhouette
        val fromAmp = if (fromStyle == WaveCurveStyle.HORIZON_ARC) BASE_RIBBON_AMPLITUDE_DP * 0.42f else BASE_RIBBON_AMPLITUDE_DP
        val toAmp = if (toStyle == WaveCurveStyle.HORIZON_ARC) BASE_RIBBON_AMPLITUDE_DP * 0.42f else BASE_RIBBON_AMPLITUDE_DP
        val xFrom = fromAmp * WaveLayoutEngine.normalizedWaveFactor(u, fromStyle)
        if (fromStyle == toStyle || morphProgress >= 0.999f) {
            return toAmp * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
        }
        if (morphProgress <= 0.001f) return xFrom
        val xTo = toAmp * WaveLayoutEngine.normalizedWaveFactor(u, toStyle)
        return xFrom + (xTo - xFrom) * morphProgress.coerceIn(0f, 1f)
    }

    /**
     * Unified 2D-Matching Zoom-Adaptive 3D Arch Selection + Opposite-Flank Side-Bypass ("遇到交叉旁边开路") (v8.2.0):
     * 1. Exact same zoom-adaptive rules as 2D:
     *    - Calibrated dynamic golden window (`maxRatio: 1.06 -> 0.88 × visibleWorldSpan` so max zoom hides macro spans
     *      WITHOUT erasing local bridges!; rising lower floor on shrink to fold crowded short spans).
     *    - Viewport-Enclosure Wall Rule (`0.95f` ratio + `24dp` pad) + ±10% Hysteresis + Contextual Lonely Protection (`42dp`)
     *      + Viewport Local-Shortest Survival Guarantee (NEVER leaves 0 bridges at max zoom!).
     *    - Focus Override: focused task ALWAYS stays `ACTIVE_BRIDGE` & elevates at top priority.
     * 2. Opposite-Flank Side-Bypass ("遇到交叉旁边开路"):
     *    - Uses 2-Page Book Embedding (`StarBridgeGeometry.assignPlanarSidesAndTiers`) to place crossing bridges on
     *      OPPOSITE 3D flanks (`ArchSide3D.LEFT` vs `ArchSide3D.RIGHT`), keeping BOTH cylindrical arches visible with
     *      ZERO intersection!
     *    - Enforces strict `<= 2` inner-contained-layers independently per flank (matching 2D!) — no artificial 2-arch total cap.
     *    - Any rare `K3` 3-way mutual crossing that cannot fit either flank opens a sleek lateral bypass detour tube
     *      (`bypassDetourTaskIds`) alongside the terrace edge!
     */
    fun selectAdaptive3DArches(
        allSpanArcs: List<WaveSpanArcLayout>,
        spanWorldBounds: Map<Long, Pair<Float, Float>>,
        scrollWorldY: Float,
        viewportVisibleWorldSpan: Float,
        scrollVelocityDpPerSec: Float,
        focusedTaskId: Long?,
        focalColumnTaskIds: Set<Long>,
        showFloatingArches: Boolean,
        previousElevatedTaskIds: Set<Long>,
        nowMillis: Long,
        zoomScale: Float = 1f,
        previousSpanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap()
    ): Adaptive3DArchSelection {
        if (allSpanArcs.isEmpty()) {
            return Adaptive3DArchSelection(emptyList(), emptyList(), emptySet())
        }

        val isFastFling = abs(scrollVelocityDpPerSec) >= FLING_DAMPEN_VELOCITY_DP_S
        val safeZoom = zoomScale.coerceIn(0.32f, 2.50f)
        val safeVisibleSpan = viewportVisibleWorldSpan.coerceAtLeast(320f)
        val hysteresis = 0.10f

        val baseMinDp = max(76f, safeVisibleSpan * 0.095f)
        val shrinkBoost = if (safeZoom < 1f) 1f + (1f - safeZoom) * 0.60f else 1f
        val minEnterDp = baseMinDp * shrinkBoost
        val lonelyMinDp = 42f

        val stretchT = ((safeZoom - 1f) / 1.2f).coerceIn(0f, 1f)
        val maxRatio = 1.06f - 0.18f * stretchT // 1.06 at <=1.0x -> 0.88 at 2.2x (hides macro, keeps local!)
        val maxEnterDp = max(safeVisibleSpan * maxRatio, minEnterDp * 1.45f)

        val visStart = scrollWorldY - safeVisibleSpan * 0.50f
        val visEnd = scrollWorldY + safeVisibleSpan * 0.50f
        val filterConfig = ZoomAdaptiveBridgeFilterConfig(
            minBridgeSpanPx = minEnterDp,
            maxBridgeSpanPx = maxEnterDp,
            hysteresisRatio = hysteresis,
            lonelyMinSpanPx = lonelyMinDp,
            viewportStartPx = visStart,
            viewportEndPx = visEnd,
            viewportEnclosurePadPx = 24f,
            viewportEnclosureSpanRatio = 0.95f
        )

        val focalHalfWindow = safeVisibleSpan * 0.64f
        val focalLo = scrollWorldY - focalHalfWindow
        val focalHi = scrollWorldY + focalHalfWindow

        data class SpanItem(
            val arc: WaveSpanArcLayout,
            val sy: Float,
            val ey: Float,
            val spanDp: Float
        )

        val items = ArrayList<SpanItem>(allSpanArcs.size)
        val updatedStates = LinkedHashMap<Long, ZoomAdaptiveSpanState>(allSpanArcs.size)
        val enclosureMinSpan = (visEnd - visStart) * filterConfig.viewportEnclosureSpanRatio

        // Pass 1: Classify every 3D span with Focus Override + Viewport-Enclosure Wall Rule + ±10% hysteresis
        for (arc in allSpanArcs) {
            val bounds = spanWorldBounds[arc.taskId] ?: continue
            val sy = min(bounds.first, bounds.second)
            val ey = max(bounds.first, bounds.second)
            val spanDp = (ey - sy).coerceAtLeast(0f)
            items.add(SpanItem(arc, sy, ey, spanDp))

            val isFocused = focusedTaskId != null && arc.taskId == focusedTaskId
            val prevState = previousSpanStates[arc.taskId]
                ?: if (arc.taskId in previousElevatedTaskIds) ZoomAdaptiveSpanState.ACTIVE_BRIDGE else null
            val state = when {
                isFocused && spanDp > 2f -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                sy < visStart - filterConfig.viewportEnclosurePadPx &&
                    ey > visEnd + filterConfig.viewportEnclosurePadPx &&
                    spanDp > enclosureMinSpan -> ZoomAdaptiveSpanState.HIDDEN_WIDE
                else -> StarBridgeGeometry.classifySpanWithHysteresis(
                    spanPx = spanDp,
                    previousState = prevState,
                    config = filterConfig
                )
            }
            updatedStates[arc.taskId] = state
        }

        // Pass 2: Contextual Lonely-Arch Protection (keep uncrowded short arches [42dp, minEnterDp) eligible!)
        val activePool = items.filterTo(ArrayList()) {
            updatedStates[it.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE
        }
        val lonelyCandidates = items.filter { item ->
            if (updatedStates[item.arc.taskId] != ZoomAdaptiveSpanState.FOLDED_SHORT) return@filter false
            val wasActive = item.arc.taskId in previousElevatedTaskIds ||
                previousSpanStates[item.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE
            val floor = if (wasActive) lonelyMinDp * (1f - hysteresis) else lonelyMinDp
            item.spanDp >= floor
        }.sortedWith(compareByDescending<SpanItem> { it.spanDp }.thenBy { it.sy }.thenBy { it.arc.taskId })

        for (cand in lonelyCandidates) {
            val blockedByLargerOverlap = activePool.any { other ->
                other.ey > cand.sy + 0.75f && cand.ey > other.sy + 0.75f &&
                    other.spanDp >= cand.spanDp - 0.75f
            }
            val blockedByCrossing = activePool.any { other ->
                StarBridgeGeometry.strictlyInterleaves(other.sy, other.ey, cand.sy, cand.ey)
            }
            if (!blockedByLargerOverlap && !blockedByCrossing) {
                updatedStates[cand.arc.taskId] = ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                activePool.add(cand)
            }
        }

        // Pass 2b: Viewport Local-Shortest Survival Guarantee (NEVER leaves 0 bridges at max zoom!)
        val hasVisibleActive = items.any { item ->
            updatedStates[item.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE &&
                item.ey >= visStart && item.sy <= visEnd
        }
        if (!hasVisibleActive) {
            val maxRescueSpan = safeVisibleSpan * 2.35f
            val localHidden = items.filter { item ->
                updatedStates[item.arc.taskId] == ZoomAdaptiveSpanState.HIDDEN_WIDE &&
                    item.spanDp <= maxRescueSpan &&
                    (item.sy in visStart..visEnd || item.ey in visStart..visEnd)
            }.sortedWith(
                compareBy<SpanItem> { it.spanDp }
                    .thenBy { abs((it.sy + it.ey) * 0.5f - scrollWorldY) }
                    .thenBy { it.arc.taskId }
            )
            for (cand in localHidden.take(2)) {
                updatedStates[cand.arc.taskId] = ZoomAdaptiveSpanState.ACTIVE_BRIDGE
            }
        }

        // Collect all visible active candidates (matching 2D active pool, respecting ambient toggle & fling dampening)
        val visibleActiveItems = items.filter { item ->
            if (updatedStates[item.arc.taskId] != ZoomAdaptiveSpanState.ACTIVE_BRIDGE) return@filter false
            val isFocused = focusedTaskId != null && item.arc.taskId == focusedTaskId
            val wasElevated = item.arc.taskId in previousElevatedTaskIds
            if (!showFloatingArches && !isFocused) return@filter false
            if (isFastFling && !isFocused && !wasElevated) return@filter false
            val intersectsStage = item.ey >= focalLo && item.sy <= focalHi
            intersectsStage || isFocused
        }

        if (visibleActiveItems.isEmpty()) {
            val hiddenWideArcs = allSpanArcs.filter { updatedStates[it.taskId] == ZoomAdaptiveSpanState.HIDDEN_WIDE }
            val foldedShortArcs = allSpanArcs.filter { updatedStates[it.taskId] == ZoomAdaptiveSpanState.FOLDED_SHORT }
            val recessedArcs = allSpanArcs.filter { updatedStates[it.taskId] != ZoomAdaptiveSpanState.HIDDEN_WIDE }
            return Adaptive3DArchSelection(
                elevatedArcs = emptyList(),
                recessedArcs = recessedArcs,
                elevatedTaskIds = emptySet(),
                hiddenWideArcs = hiddenWideArcs,
                foldedShortArcs = foldedShortArcs,
                spanStates = updatedStates
            )
        }

        // 2-Page Book Embedding on exact 3D world-Y intervals -> crossing arches automatically open opposite flanks,
        // while non-crossing spans prefer their naturally open flank (avoiding folded hairpin projections)!
        val worldIntervalsForPlanar = visibleActiveItems.map { item ->
            item.arc.copy(startXDp = item.sy, endXDp = item.ey)
        }
        val preferredPlanarSides = HashMap<Long, BridgeSide>(visibleActiveItems.size)
        for (item in visibleActiveItems) {
            val arc = item.arc
            // Prefer LEFT (UPPER) when both endpoints sit on left wave peaks, RIGHT (LOWER) when rightward/trough
            val pref = when {
                arc.startWavePosition == com.waveline.timeline.domain.model.WavePosition.PEAK &&
                    arc.endWavePosition == com.waveline.timeline.domain.model.WavePosition.PEAK -> BridgeSide.UPPER
                arc.startWavePosition == com.waveline.timeline.domain.model.WavePosition.TROUGH &&
                    arc.endWavePosition == com.waveline.timeline.domain.model.WavePosition.TROUGH -> BridgeSide.LOWER
                arc.endWavePosition == com.waveline.timeline.domain.model.WavePosition.TROUGH -> BridgeSide.LOWER
                else -> BridgeSide.UPPER
            }
            preferredPlanarSides[arc.taskId] = pref
        }
        val planarAssigned = StarBridgeGeometry.assignPlanarSidesAndTiers(
            regularSpans = worldIntervalsForPlanar,
            preferredSides = preferredPlanarSides
        )
        val initialFlankById = HashMap<Long, ArchSide3D>(planarAssigned.size)
        for (pa in planarAssigned) {
            initialFlankById[pa.taskId] = if (pa.bridgeSide == BridgeSide.UPPER) ArchSide3D.LEFT else ArchSide3D.RIGHT
        }

        data class Candidate(
            val arc: WaveSpanArcLayout,
            val sy: Float,
            val ey: Float,
            val spanDp: Float,
            val priorityTier: Int,
            val centerDist: Float,
            val preferredFlank: ArchSide3D
        )

        val candidates = visibleActiveItems.map { item ->
            val arc = item.arc
            val isFocused = focusedTaskId != null && arc.taskId == focusedTaskId
            val wasElevated = arc.taskId in previousElevatedTaskIds
            val midY = (item.sy + item.ey) * 0.5f
            val dist = abs(midY - scrollWorldY)
            val task = arc.taskWithDetails.task
            val deadline = task.deadlineMillis
            val isCritical = !arc.isCompleted && deadline != null && nowMillis > 0L &&
                deadline in nowMillis..(nowMillis + 6L * 3_600_000L)
            val tier = when {
                isFocused -> 0
                arc.taskId in focalColumnTaskIds && !arc.isCompleted -> 1
                (arc.isInProgress || isCritical) && !arc.isCompleted && !arc.isDimmed -> 2
                !arc.isCompleted && !arc.isDimmed -> 3
                else -> 4
            }
            val stickyDist = if (wasElevated) dist * 0.80f else dist
            Candidate(
                arc = arc,
                sy = item.sy,
                ey = item.ey,
                spanDp = item.spanDp,
                priorityTier = tier,
                centerDist = stickyDist,
                preferredFlank = initialFlankById[arc.taskId] ?: ArchSide3D.LEFT
            )
        }.sortedWith(
            compareBy<Candidate>(
                { it.priorityTier },
                { it.centerDist },
                { it.arc.taskId }
            )
        )

        val leftChosen = ArrayList<Candidate>()
        val rightChosen = ArrayList<Candidate>()
        val chosenSides = LinkedHashMap<Long, ArchSide3D>()
        val bypassDetourIds = HashSet<Long>()

        fun canFitOnFlank(cand: Candidate, flankList: List<Candidate>): Boolean {
            // 1. Strictly zero crossings on the same 3D flank!
            if (flankList.any { StarBridgeGeometry.strictlyInterleaves(it.sy, it.ey, cand.sy, cand.ey) }) {
                return false
            }
            // 2. Strictly <= 2 inner-contained layers inside any outer arch on this flank (matching 2D!)
            val simulated = flankList + cand
            for (outer in simulated) {
                val innerCount = simulated.count { inn ->
                    inn !== outer &&
                        inn.sy >= outer.sy - 0.75f && inn.ey <= outer.ey + 0.75f &&
                        inn.spanDp < outer.spanDp - 0.75f
                }
                if (innerCount > 2) return false
            }
            return true
        }

        for (cand in candidates) {
            val primaryList = if (cand.preferredFlank == ArchSide3D.LEFT) leftChosen else rightChosen
            val altFlank = if (cand.preferredFlank == ArchSide3D.LEFT) ArchSide3D.RIGHT else ArchSide3D.LEFT
            val altList = if (altFlank == ArchSide3D.LEFT) leftChosen else rightChosen

            when {
                canFitOnFlank(cand, primaryList) -> {
                    primaryList.add(cand)
                    chosenSides[cand.arc.taskId] = cand.preferredFlank
                }
                // Crossing or nesting-full on primary flank -> automatically OPEN A ROAD ON THE OPPOSITE FLANK!
                canFitOnFlank(cand, altList) -> {
                    altList.add(cand)
                    chosenSides[cand.arc.taskId] = altFlank
                }
                else -> {
                    // Rare K3 3-way mutual crossing or >2 inner layer overflow -> open a sleek lateral bypass detour tube!
                    bypassDetourIds.add(cand.arc.taskId)
                }
            }
        }

        val allChosen = (leftChosen + rightChosen)
        val chosenIds = allChosen.map { it.arc.taskId }.toSet()
        val elevatedArcs = allChosen.map { it.arc }
        val hiddenWideArcs = allSpanArcs.filter { updatedStates[it.taskId] == ZoomAdaptiveSpanState.HIDDEN_WIDE }
        val foldedShortArcs = allSpanArcs.filter { updatedStates[it.taskId] == ZoomAdaptiveSpanState.FOLDED_SHORT }
        val recessedArcs = allSpanArcs.filter { arc ->
            arc.taskId !in chosenIds && updatedStates[arc.taskId] != ZoomAdaptiveSpanState.HIDDEN_WIDE
        }
        return Adaptive3DArchSelection(
            elevatedArcs = elevatedArcs,
            recessedArcs = recessedArcs,
            elevatedTaskIds = chosenIds,
            hiddenWideArcs = hiddenWideArcs,
            foldedShortArcs = foldedShortArcs,
            spanStates = updatedStates,
            archSides = chosenSides,
            bypassDetourTaskIds = bypassDetourIds
        )
    }

    /**
     * Builds the complete projected 3D scene snapshot for a single frame.
     */
    fun buildScene(
        layout: WaveTimelineLayout,
        camera: Camera3DConfig,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float,
        nowMillis: Long,
        focusedTaskId: Long?,
        pinnedFocalColumnIndex: Int?,
        scrollVelocityDpPerSec: Float,
        showFloatingArches: Boolean,
        previousElevatedArchTaskIds: Set<Long>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        previousSpanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap(),
        exitingArchTaskIds: Set<Long> = emptySet()
    ): Scene3DSnapshot {
        val world = computeWorldGeometry(layout, camera.zoomScale, zoneId)
        val cols = layout.timeColumns
        val colYs = world.columnWorldYs

        val viewportWorldHeight = (camera.viewportHeightPx / camera.density.coerceAtLeast(0.75f)) /
            sin(camera.effectivePitchDeg * PI / 180.0).toFloat().coerceAtLeast(0.42f)
        val visWorldMinY = camera.scrollWorldY - viewportWorldHeight * 0.58f
        val visWorldMaxY = camera.scrollWorldY + viewportWorldHeight * 0.62f

        val colXs = colYs.map { wy ->
            evalRibbonWorldX(wy, colYs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
        }

        // Continuous proximity-driven focal bloom wave (NEVER vanishes during normal scrolling!)
        val proximityWave = TimelineNavigationEngine.computeProximityBloomWave(
            focalPosPx = camera.scrollWorldY,
            columnPositionsPx = colYs,
            outerRadiusPx = FOCAL_BAND_RADIUS_DP,
            innerPlateauPx = FOCAL_BAND_RADIUS_DP * 0.24f,
            pinnedColumnIndex = pinnedFocalColumnIndex?.takeIf {
                it in colYs.indices && abs(colYs[it] - camera.scrollWorldY) <= 150f
            },
            maxActiveCards = 2
        )
        val bloomByColIdx = HashMap<Int, Float>(proximityWave.size)
        proximityWave.forEach { bloomByColIdx[it.columnIndex] = it.bloom }
        val focalColumnIndex = proximityWave.firstOrNull()?.columnIndex
        val focalColumnTaskIds = focalColumnIndex?.let { idx ->
            cols.getOrNull(idx)?.nodes?.map { it.taskWithDetails.task.id }?.toSet()
        } ?: emptySet()

        // 1. Stepped Frosted-Glass Day Terraces (grouped chronologically by LocalDate)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val terraces = buildDayTerraces(
            cols = cols,
            colYs = colYs,
            nowWorldY = world.nowWorldY,
            today = today,
            visMinY = visWorldMinY,
            visMaxY = visWorldMaxY,
            camera = camera,
            zoneId = zoneId
        )

        // 2. Sculpted Liquid-Glass 3D Luminous Time-Ribbon (viewport-clipped!)
        val ribbonSamples = buildRibbonSamples(
            colYs = colYs,
            halfWaveWorldDp = world.halfWaveWorldDp,
            visMinY = max(world.minWorldY, visWorldMinY),
            visMaxY = min(world.maxWorldY, visWorldMaxY),
            fromStyle = fromStyle,
            toStyle = toStyle,
            morphProgress = morphProgress,
            camera = camera
        )

        // 3. 3D-Specialized Zoom-Adaptive Arches & Whisper-Thin Recessed Terrace Threads
        val nodesByTaskAndType = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val colIndexToPos = cols.indices.associate { idx -> cols[idx].columnIndex to idx }
        val worldScale = 0.92f * camera.zoomScale.coerceIn(0.32f, 2.50f)

        val spanWorldBounds = HashMap<Long, Pair<Float, Float>>(layout.spanArcs.size)
        for (arc in layout.spanArcs) {
            val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
            val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
            val sy = sn?.let { colIndexToPos[it.columnIndex]?.let(colYs::get) }
                ?: mapXDpToWorldY(arc.startXDp, cols, colYs, worldScale)
            val ey = dn?.let { colIndexToPos[it.columnIndex]?.let(colYs::get) }
                ?: mapXDpToWorldY(arc.endXDp, cols, colYs, worldScale)
            spanWorldBounds[arc.taskId] = min(sy, ey) to max(sy, ey)
        }

        val archSelection = selectAdaptive3DArches(
            allSpanArcs = layout.spanArcs,
            spanWorldBounds = spanWorldBounds,
            scrollWorldY = camera.scrollWorldY,
            viewportVisibleWorldSpan = viewportWorldHeight,
            scrollVelocityDpPerSec = scrollVelocityDpPerSec,
            focusedTaskId = focusedTaskId,
            focalColumnTaskIds = focalColumnTaskIds,
            showFloatingArches = showFloatingArches,
            previousElevatedTaskIds = previousElevatedArchTaskIds,
            nowMillis = nowMillis,
            zoomScale = camera.zoomScale,
            previousSpanStates = previousSpanStates
        )

        val elevatedArches = buildElevated3DArches(
            arcs = archSelection.elevatedArcs,
            archSides = archSelection.archSides,
            spanWorldBounds = spanWorldBounds,
            colYs = colYs,
            halfWaveWorldDp = world.halfWaveWorldDp,
            nowWorldY = world.nowWorldY,
            fromStyle = fromStyle,
            toStyle = toStyle,
            morphProgress = morphProgress,
            focusedTaskId = focusedTaskId,
            camera = camera
        )

        // Live-project any currently dissolving arches so exit animations stay 100% glued to moving 3D camera!
        val exitingArcs = if (exitingArchTaskIds.isEmpty()) {
            emptyList()
        } else {
            val activeIds = archSelection.elevatedTaskIds
            layout.spanArcs.filter { it.taskId in exitingArchTaskIds && it.taskId !in activeIds }
        }
        val exitingArches = if (exitingArcs.isEmpty()) {
            emptyList()
        } else {
            buildElevated3DArches(
                arcs = exitingArcs,
                archSides = archSelection.archSides,
                spanWorldBounds = spanWorldBounds,
                colYs = colYs,
                halfWaveWorldDp = world.halfWaveWorldDp,
                nowWorldY = world.nowWorldY,
                fromStyle = fromStyle,
                toStyle = toStyle,
                morphProgress = morphProgress,
                focusedTaskId = focusedTaskId,
                camera = camera
            )
        }

        val foldedShortIds = archSelection.foldedShortArcs.mapTo(HashSet()) { it.taskId }
        val recessedRails = buildRecessedRails(
            arcs = archSelection.recessedArcs,
            foldedShortIds = foldedShortIds,
            bypassDetourIds = archSelection.bypassDetourTaskIds,
            spanWorldBounds = spanWorldBounds,
            colYs = colYs,
            halfWaveWorldDp = world.halfWaveWorldDp,
            nowWorldY = world.nowWorldY,
            visMinY = visWorldMinY,
            visMaxY = visWorldMaxY,
            fromStyle = fromStyle,
            toStyle = toStyle,
            morphProgress = morphProgress,
            focusedTaskId = focusedTaskId,
            camera = camera
        )

        // 4. Translucent `此刻 HH:mm` Vertical Glass Blade
        val nowBlade = if (world.nowWorldY in visWorldMinY..visWorldMaxY) {
            buildNowBlade(
                nowWorldY = world.nowWorldY,
                nowWorldX = evalRibbonWorldX(
                    worldY = world.nowWorldY,
                    columnWorldYs = colYs,
                    halfWaveWorldDp = world.halfWaveWorldDp,
                    fromStyle = fromStyle,
                    toStyle = toStyle,
                    morphProgress = morphProgress
                ),
                nowMillis = nowMillis,
                camera = camera,
                zoneId = zoneId
            )
        } else null

        // 5. Floating 3D Beacons (Emerald Orbs & Faceted Coral Diamonds) + Crisp Upright Billboard Labels
        val beacons = buildBeacons(
            cols = cols,
            colYs = colYs,
            colXs = colXs,
            visMinY = visWorldMinY,
            visMaxY = visWorldMaxY,
            focusedTaskId = focusedTaskId,
            focalColumnIndex = focalColumnIndex,
            bloomByColIdx = bloomByColIdx,
            nowBlade = nowBlade,
            camera = camera,
            zoneId = zoneId
        )

        // 6. Mini-Map Scrubber dots & merged date anchors
        val totalWorldSpan = (world.maxWorldY - world.minWorldY).coerceAtLeast(1f)
        val miniMapDots = cols.mapIndexed { idx, col ->
            val lead = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId).first()
            val task = lead.taskWithDetails.task
            val colorHex = lead.taskWithDetails.category?.colorHex
                ?: if (lead.nodeType == TimelineNodeType.START) 0xFF10B981L else 0xFFF43F5EL
            MiniMapDot3D(
                columnIndex = idx,
                normalizedPos = ((colYs[idx] - world.minWorldY) / totalWorldSpan).coerceIn(0f, 1f),
                colorHex = colorHex,
                isUrgent = !task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL),
                isCompleted = task.isCompleted
            )
        }
        val nowNorm = ((world.nowWorldY - world.minWorldY) / totalWorldSpan).coerceIn(0f, 1f)
        val dateAnchors = TimelineNavigationEngine.buildMergedDateAnchors(
            columnPositionsPx = colYs,
            columnTimestampsMillis = cols.map { it.timestampMillis },
            nowPosPx = world.nowWorldY,
            nowMillis = nowMillis
        )

        return Scene3DSnapshot(
            camera = camera,
            world = world,
            terraces = terraces,
            recessedRails = recessedRails,
            ribbonSamples = ribbonSamples,
            nowBlade = nowBlade,
            elevatedArches = elevatedArches,
            beacons = beacons,
            focalColumnIndex = focalColumnIndex,
            elevatedArchTaskIds = archSelection.elevatedTaskIds,
            miniMapDots = miniMapDots,
            nowNormalizedPos = nowNorm,
            dateAnchors = dateAnchors,
            exitingArches = exitingArches,
            spanStates = archSelection.spanStates,
            hiddenWideTaskIds = archSelection.hiddenWideArcs.mapTo(HashSet()) { it.taskId }
        )
    }

    private fun buildDayTerraces(
        cols: List<TimeColumnLayout>,
        colYs: List<Float>,
        nowWorldY: Float,
        today: LocalDate,
        visMinY: Float,
        visMaxY: Float,
        camera: Camera3DConfig,
        zoneId: ZoneId
    ): List<DayTerrace3D> {
        data class DaySpan(val date: LocalDate, var minY: Float, var maxY: Float)

        val grouped = LinkedHashMap<LocalDate, DaySpan>()
        for (i in cols.indices) {
            val d = Instant.ofEpochMilli(cols[i].timestampMillis).atZone(zoneId).toLocalDate()
            val wy = colYs[i]
            val existing = grouped[d]
            if (existing == null) {
                grouped[d] = DaySpan(d, wy, wy)
            } else {
                if (wy < existing.minY) existing.minY = wy
                if (wy > existing.maxY) existing.maxY = wy
            }
        }
        if (!grouped.containsKey(today)) {
            grouped[today] = DaySpan(today, nowWorldY, nowWorldY)
        } else {
            val td = grouped[today]!!
            if (nowWorldY < td.minY) td.minY = nowWorldY
            if (nowWorldY > td.maxY) td.maxY = nowWorldY
        }

        val sortedDays = grouped.values.sortedBy { it.date }
        val results = ArrayList<DayTerrace3D>(sortedDays.size)
        val stepGapDp = 7f
        val hw = TERRACE_HALF_WIDTH_DP

        for (i in sortedDays.indices) {
            val ds = sortedDays[i]
            val startY = if (i == 0) {
                ds.minY - 104f
            } else {
                val prevEnd = sortedDays[i - 1].maxY
                (prevEnd + ds.minY) * 0.5f + stepGapDp * 0.5f
            }
            val rawEndY = if (i == sortedDays.lastIndex) {
                ds.maxY + 110f
            } else {
                val nextStart = sortedDays[i + 1].minY
                (ds.maxY + nextStart) * 0.5f - stepGapDp * 0.5f
            }
            // Guarantee positive slab depth even on tightly adjacent day boundaries (prevents empty-range coerceIn crash!)
            val endY = max(rawEndY, startY + 24f)
            if (endY < visMinY - 120f || startY > visMaxY + 120f) continue

            // Subtle architectural pedestal relief: Today rises +2.2dp proud above adjacent floating glass slabs
            val topZ = if (ds.date == today) 2.2f else 0f
            val botZ = topZ - TERRACE_THICKNESS_DP
            val shadowShiftX = 8.5f
            val shadowShiftY = 7.5f

            val topBL = project(-hw, startY, topZ, camera)
            val topBR = project(hw, startY, topZ, camera)
            val topFR = project(hw, endY, topZ, camera)
            val topFL = project(-hw, endY, topZ, camera)

            val botFL = project(-hw, endY, botZ, camera)
            val botFR = project(hw, endY, botZ, camera)
            val botBR = project(hw, startY, botZ, camera)
            val botBL = project(-hw, startY, botZ, camera)

            val shadowFL = project(-hw + shadowShiftX, endY + shadowShiftY, botZ - 3f, camera)
            val shadowFR = project(hw + shadowShiftX, endY + shadowShiftY, botZ - 3f, camera)
            val shadowBR = project(hw + shadowShiftX, startY + shadowShiftY, botZ - 3f, camera)
            val shadowBL = project(-hw + shadowShiftX, startY + shadowShiftY, botZ - 3f, camera)

            // Etched date plate tucked cleanly inside the open upper-right frosted glass terrace corner
            // (zero collision with ribbon turns, start beacons, or right Mini-Map Scrubber!)
            val slabSpan = endY - startY
            val padY = min(18f, slabSpan * 0.35f)
            val minLabelY = startY + padY
            val maxLabelY = max(minLabelY, endY - padY)
            val naturalLabelY = (startY + 28f).coerceIn(minLabelY, maxLabelY)
            val labelWorldY = if (startY < visMinY + 54f && endY > visMinY + 120f) {
                max(naturalLabelY, visMinY + 80f).coerceIn(minLabelY, maxLabelY)
            } else {
                naturalLabelY
            }
            val labelWorldX = hw - 64f
            val rawLabelPos = project(labelWorldX, labelWorldY, topZ + 0.5f, camera)
            val minSafeLabelX = 56f * camera.density
            val maxSafeLabelX = (camera.viewportWidthPx - 86f * camera.density).coerceAtLeast(minSafeLabelX)
            val labelPos = rawLabelPos.copy(x = rawLabelPos.x.coerceIn(minSafeLabelX, maxSafeLabelX))
            val edgeP0 = project(labelWorldX - 24f, labelWorldY, topZ, camera)
            val edgeP1 = project(labelWorldX + 24f, labelWorldY, topZ, camera)
            val angleDeg = (atan2((edgeP1.y - edgeP0.y).toDouble(), (edgeP1.x - edgeP0.x).toDouble()) * 180.0 / PI).toFloat()

            // Delicate architectural perspective contour grid lines etched onto the frosted glass deck!
            val gridLines = ArrayList<Pair<ProjectedPoint3D, ProjectedPoint3D>>()
            val gridInsetX = hw - 18f
            val gridStepY = 76f
            var gy = max(startY + 42f, visMinY - 40f)
            val gyLimit = min(endY - 26f, visMaxY + 40f)
            while (gy <= gyLimit && gridLines.size < 18) {
                gridLines.add(
                    project(-gridInsetX, gy, topZ + 0.15f, camera) to
                        project(gridInsetX, gy, topZ + 0.15f, camera)
                )
                gy += gridStepY
            }
            // Subtle dual longitudinal architectural glass inlay lines framing the central time-river
            val railGuideX = hw - 30f
            val guideStartY = max(startY + 20f, visMinY - 60f)
            val guideEndY = min(endY - 20f, visMaxY + 60f)
            if (guideEndY > guideStartY + 12f) {
                gridLines.add(
                    project(-railGuideX, guideStartY, topZ + 0.15f, camera) to
                        project(-railGuideX, guideEndY, topZ + 0.15f, camera)
                )
                gridLines.add(
                    project(railGuideX, guideStartY, topZ + 0.15f, camera) to
                        project(railGuideX, guideEndY, topZ + 0.15f, camera)
                )
            }

            results.add(
                DayTerrace3D(
                    dayIndex = i,
                    date = ds.date,
                    label = TimelineNavigationEngine.formatHeaderDateLabel(ds.date, today),
                    isToday = ds.date == today,
                    startWorldY = startY,
                    endWorldY = endY,
                    topZ = topZ,
                    topBL = topBL,
                    topBR = topBR,
                    topFR = topFR,
                    topFL = topFL,
                    botFL = botFL,
                    botFR = botFR,
                    botBR = botBR,
                    botBL = botBL,
                    shadowFL = shadowFL,
                    shadowFR = shadowFR,
                    shadowBR = shadowBR,
                    shadowBL = shadowBL,
                    labelPos = labelPos,
                    labelAngleDeg = angleDeg,
                    gridLines = gridLines
                )
            )
        }
        return results
    }

    private fun buildRibbonSamples(
        colYs: List<Float>,
        halfWaveWorldDp: Float,
        visMinY: Float,
        visMaxY: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float,
        camera: Camera3DConfig
    ): List<RibbonSample3D> {
        if (visMaxY <= visMinY + 2f) return emptyList()
        val span = visMaxY - visMinY
        val sampleCount = (span / 9f).toInt().coerceIn(36, 92)
        val out = ArrayList<RibbonSample3D>(sampleCount + 1)
        val hw = RIBBON_HALF_WIDTH_DP
        val topZ = RIBBON_TOP_Z_DP
        val shadowDx = 6.5f
        val shadowDy = 5.0f

        for (i in 0..sampleCount) {
            val t = i.toFloat() / sampleCount
            val wy = visMinY + span * t
            val wx = evalRibbonWorldX(wy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val dStep = 3f
            val wxPrev = evalRibbonWorldX(wy - dStep, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val wxNext = evalRibbonWorldX(wy + dStep, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val tx = (wxNext - wxPrev) / (2f * dStep)
            val ty = 1f
            val len = hypot(tx, ty).coerceAtLeast(0.001f)
            // Perpendicular right-hand normal in XY plane
            val nx = ty / len
            val ny = -tx / len

            val lx = wx - nx * hw
            val ly = wy - ny * hw
            val rx = wx + nx * hw
            val ry = wy + ny * hw

            out.add(
                RibbonSample3D(
                    worldY = wy,
                    worldX = wx,
                    centerTop = project(wx, wy, topZ, camera),
                    leftTop = project(lx, ly, topZ, camera),
                    rightTop = project(rx, ry, topZ, camera),
                    leftBase = project(lx, ly, 0f, camera),
                    rightBase = project(rx, ry, 0f, camera),
                    shadowLeft = project(lx + shadowDx, ly + shadowDy, 0.1f, camera),
                    shadowRight = project(rx + shadowDx, ry + shadowDy, 0.1f, camera),
                    progressT = t
                )
            )
        }
        return out
    }

    private fun buildElevated3DArches(
        arcs: List<WaveSpanArcLayout>,
        archSides: Map<Long, ArchSide3D>,
        spanWorldBounds: Map<Long, Pair<Float, Float>>,
        colYs: List<Float>,
        halfWaveWorldDp: Float,
        nowWorldY: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float,
        focusedTaskId: Long?,
        camera: Camera3DConfig
    ): List<Arch3D> {
        if (arcs.isEmpty()) return emptyList()

        // Sort shorter spans first so outer enclosing arches automatically tier higher cleanly PER FLANK!
        val sorted = arcs.sortedBy {
            val b = spanWorldBounds[it.taskId]
            if (b != null) b.second - b.first else 0f
        }
        val tiers = HashMap<Long, Int>(sorted.size)
        for (i in sorted.indices) {
            val a = sorted[i]
            val ba = spanWorldBounds[a.taskId] ?: continue
            val sideA = archSides[a.taskId] ?: ArchSide3D.LEFT
            var maxInner = -1
            for (j in 0 until i) {
                val b = sorted[j]
                val bb = spanWorldBounds[b.taskId] ?: continue
                val sideB = archSides[b.taskId] ?: ArchSide3D.LEFT
                if (sideA == sideB && bb.first < ba.second - 0.5f && ba.first < bb.second - 0.5f) {
                    maxInner = max(maxInner, tiers[b.taskId] ?: 0)
                }
            }
            tiers[a.taskId] = maxInner + 1
        }

        val results = ArrayList<Arch3D>(sorted.size)
        val samples = 36
        val archHalfBandPxBase = 5.4f * camera.density
        val archSideDepthDp = 5.5f

        for (arc in sorted) {
            val bounds = spanWorldBounds[arc.taskId] ?: continue
            val sy = bounds.first
            val ey = bounds.second
            val span = ey - sy
            if (span < 4f) continue
            val sx = evalRibbonWorldX(sy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val ex = evalRibbonWorldX(ey, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val tier = tiers[arc.taskId] ?: 0
            val side = archSides[arc.taskId] ?: ArchSide3D.LEFT
            val isFocused = focusedTaskId == arc.taskId

            // Pure smooth circular-dome cylindrical rainbow arch profile: balanced height vs wide lateral sweep
            // eliminates oblique-projection sharp corners at 0° AND ±18° peek!
            val peakH = (32f + span * 0.13f + tier * 18f).coerceIn(36f, 78f)
            val flankClearDp = (40f + span * 0.06f + tier * 18f).coerceIn(42f, 76f)
            val pStart = project(sx, sy, RIBBON_TOP_Z_DP, camera)
            val pEnd = project(ex, ey, RIBBON_TOP_Z_DP, camera)
            val maxFlankX = TERRACE_HALF_WIDTH_DP - 8f
            val targetFlankX = if (side == ArchSide3D.LEFT) {
                (min(sx, ex) - flankClearDp).coerceAtLeast(-maxFlankX)
            } else {
                (max(sx, ex) + flankClearDp).coerceAtMost(maxFlankX)
            }
            val midChordX = (sx + ex) * 0.5f
            val lateralBowDp = targetFlankX - midChordX

            val centerPts = ArrayList<ProjectedPoint3D>(samples + 1)
            val groundBasePts = ArrayList<ProjectedPoint3D>(samples + 1)
            val sidePts = ArrayList<ProjectedPoint3D>(samples + 1)
            val shadowPts = ArrayList<ProjectedPoint3D>(samples + 1)
            val sideExtrudeSign = if (side == ArchSide3D.LEFT) 1f else -1f

            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val wy = sy + span * t
                val chordX = sx + (ex - sx) * t
                val ribbonX = evalRibbonWorldX(wy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                val env = sin(PI * t).toFloat().coerceIn(0f, 1f)
                val bowEnv = (0.76f * env + 0.24f * env * env).coerceIn(0f, 1f)
                val heightEnv = env
                val wx = chordX + lateralBowDp * bowEnv
                val wz = RIBBON_TOP_Z_DP + peakH * heightEnv

                centerPts.add(project(wx, wy, wz, camera))
                groundBasePts.add(project(ribbonX, wy, RIBBON_TOP_Z_DP, camera))
                sidePts.add(
                    project(
                        wx + sideExtrudeSign * archSideDepthDp * (0.45f + 0.55f * heightEnv),
                        wy + archSideDepthDp * 0.35f,
                        (wz - 2.0f).coerceAtLeast(RIBBON_TOP_Z_DP),
                        camera
                    )
                )
                // Soft curved shadow & rainbow caustic cast onto terrace surface Z = 0 from top-left key light!
                shadowPts.add(project(wx + wz * 0.26f, wy + wz * 0.16f, 0.25f, camera))
            }

            // Compute TRUE 2D perpendicular normal along projected arch centerline for uniform lush tube silhouette
            val outerPts = ArrayList<ProjectedPoint3D>(samples + 1)
            val innerPts = ArrayList<ProjectedPoint3D>(samples + 1)
            for (i in 0..samples) {
                val c = centerPts[i]
                val pPrev = centerPts[(i - 1).coerceAtLeast(0)]
                val pNext = centerPts[(i + 1).coerceAtMost(samples)]
                val tx = pNext.x - pPrev.x
                val ty = pNext.y - pPrev.y
                val tLen = hypot(tx, ty).coerceAtLeast(0.001f)
                var nx = -ty / tLen
                var ny = tx / tLen
                val refDx = c.x - (pStart.x + pEnd.x) * 0.5f
                val refDy = c.y - (pStart.y + pEnd.y) * 0.5f
                if (nx * refDx + ny * refDy < 0f) {
                    nx = -nx
                    ny = -ny
                }
                val t = i.toFloat() / samples
                val footTaper = 0.62f + 0.38f * sin(PI * t).toFloat()
                val halfBand = archHalfBandPxBase * c.scale * footTaper
                outerPts.add(ProjectedPoint3D(c.x + nx * halfBand, c.y + ny * halfBand, c.scale, c.depth))
                innerPts.add(ProjectedPoint3D(c.x - nx * halfBand, c.y - ny * halfBand, c.scale, c.depth))
            }

            val progPt = if (arc.isInProgress && !arc.isCompleted && nowWorldY in sy..ey) {
                val tNow = ((nowWorldY - sy) / span).coerceIn(0f, 1f)
                val envNow = sin(PI * tNow).toFloat().coerceIn(0f, 1f)
                val bowEnvNow = (0.76f * envNow + 0.24f * envNow * envNow).coerceIn(0f, 1f)
                val wxNow = sx + (ex - sx) * tNow + lateralBowDp * bowEnvNow
                val wzNow = RIBBON_TOP_Z_DP + peakH * envNow
                project(wxNow, nowWorldY, wzNow, camera)
            } else null

            results.add(
                Arch3D(
                    arc = arc,
                    startWorldY = sy,
                    endWorldY = ey,
                    peakHeightDp = peakH,
                    nestTier = tier,
                    isFocused = isFocused,
                    outerCurve = outerPts,
                    innerCurve = innerPts,
                    sideWallOuter = sidePts,
                    shadowCurve = shadowPts,
                    progressPoint = progPt,
                    centerCurve = centerPts,
                    groundBaseCurve = groundBasePts,
                    startFoot = pStart,
                    endFoot = pEnd,
                    side = side,
                    tubeRadiusPx = (if (isFocused) 6.2f else 5.2f) * camera.density
                )
            )
        }
        return results
    }

    private fun buildRecessedRails(
        arcs: List<WaveSpanArcLayout>,
        foldedShortIds: Set<Long>,
        bypassDetourIds: Set<Long>,
        spanWorldBounds: Map<Long, Pair<Float, Float>>,
        colYs: List<Float>,
        halfWaveWorldDp: Float,
        nowWorldY: Float,
        visMinY: Float,
        visMaxY: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float,
        focusedTaskId: Long?,
        camera: Camera3DConfig
    ): List<RecessedRail3D> {
        if (arcs.isEmpty()) return emptyList()
        val results = ArrayList<RecessedRail3D>(arcs.size)
        val maxRailX = TERRACE_HALF_WIDTH_DP - 16f

        for (arc in arcs) {
            val b = spanWorldBounds[arc.taskId] ?: continue
            if (b.second < visMinY || b.first > visMaxY) continue
            val sy = max(b.first, visMinY - 24f)
            val ey = min(b.second, visMaxY + 24f)
            if (ey - sy < 8f) continue

            val isFoldedShort = arc.taskId in foldedShortIds
            val isBypassDetour = arc.taskId in bypassDetourIds
            val stableSlot = ((arc.laneIndex.coerceAtLeast(0) + (arc.taskId % 3L).toInt()) and 0x7FFFFFFF)
            val sideSign = if (stableSlot % 2 == 0) 1f else -1f
            val tierSlot = (stableSlot / 2) % 3
            val lateralLaneOffset = when {
                isBypassDetour -> (42f + tierSlot * 12f) * sideSign // Opens clean side-bypass lane beside ribbon!
                isFoldedShort -> (16.5f + tierSlot * 4.5f) * sideSign
                else -> (26f + tierSlot * 10f) * sideSign
            }
            val microElevationZ = when {
                isBypassDetour -> 4.2f + tierSlot * 2.2f
                isFoldedShort -> 0.5f
                else -> 0.8f + tierSlot * 1.6f
            }

            val samples = 28
            val pts = ArrayList<ProjectedPoint3D>(samples + 1)
            val fullSpan = (b.second - b.first).coerceAtLeast(1f)
            for (s in 0..samples) {
                val t = s.toFloat() / samples
                val wy = sy + (ey - sy) * t
                val fullT = ((wy - b.first) / fullSpan).coerceIn(0f, 1f)
                val env = sin(PI * fullT).toFloat().coerceIn(0f, 1f)
                val taper = (0.62f * env + 0.38f * sin(PI * 0.5 * env).toFloat()).coerceIn(0f, 1f)
                val ribbonX = evalRibbonWorldX(wy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                val rx = (ribbonX + lateralLaneOffset * taper).coerceIn(-maxRailX, maxRailX)
                val rz = RIBBON_TOP_Z_DP * (1f - taper) + microElevationZ * taper
                pts.add(project(rx, wy, rz, camera))
            }
            val progPt = if (arc.isInProgress && !arc.isCompleted && nowWorldY in sy..ey) {
                val fullTNow = ((nowWorldY - b.first) / fullSpan).coerceIn(0f, 1f)
                val envNow = sin(PI * fullTNow).toFloat().coerceIn(0f, 1f)
                val taperNow = (0.62f * envNow + 0.38f * sin(PI * 0.5 * envNow).toFloat()).coerceIn(0f, 1f)
                val ribbonX = evalRibbonWorldX(nowWorldY, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                val rx = (ribbonX + lateralLaneOffset * taperNow).coerceIn(-maxRailX, maxRailX)
                val rz = RIBBON_TOP_Z_DP * (1f - taperNow) + (microElevationZ + 0.5f) * taperNow
                project(rx, nowWorldY, rz, camera)
            } else null

            results.add(
                RecessedRail3D(
                    arc = arc,
                    isFocused = focusedTaskId == arc.taskId,
                    points = pts,
                    progressPoint = progPt,
                    isFoldedShort = isFoldedShort,
                    isBypassDetour = isBypassDetour
                )
            )
        }
        return results
    }

    private fun buildNowBlade(
        nowWorldY: Float,
        nowWorldX: Float,
        nowMillis: Long,
        camera: Camera3DConfig,
        zoneId: ZoneId
    ): NowBlade3D {
        val halfW = 54f
        val bladeH = 40f
        val clock = Instant.ofEpochMilli(nowMillis).atZone(zoneId).format(clockFormatter)

        val bl = project(nowWorldX - halfW, nowWorldY, 0f, camera)
        val br = project(nowWorldX + halfW, nowWorldY, 0f, camera)
        val tr = project(nowWorldX + halfW, nowWorldY, bladeH, camera)
        val tl = project(nowWorldX - halfW, nowWorldY, bladeH, camera)
        val sl = project(nowWorldX - RIBBON_HALF_WIDTH_DP - 2f, nowWorldY, RIBBON_TOP_Z_DP + 0.3f, camera)
        val sr = project(nowWorldX + RIBBON_HALF_WIDTH_DP + 2f, nowWorldY, RIBBON_TOP_Z_DP + 0.3f, camera)
        val contact = project(nowWorldX, nowWorldY, RIBBON_TOP_Z_DP + 0.4f, camera)
        val center = project(nowWorldX, nowWorldY, bladeH * 0.62f, camera)
        val angleDeg = (atan2((tr.y - tl.y).toDouble(), (tr.x - tl.x).toDouble()) * 180.0 / PI).toFloat()

        return NowBlade3D(
            worldY = nowWorldY,
            worldX = nowWorldX,
            label = "此刻 $clock",
            bottomLeft = bl,
            bottomRight = br,
            topRight = tr,
            topLeft = tl,
            seamLeft = sl,
            seamRight = sr,
            centerAnchor = center,
            bladeAngleDeg = angleDeg,
            ribbonContactPoint = contact
        )
    }

    private fun buildBeacons(
        cols: List<TimeColumnLayout>,
        colYs: List<Float>,
        colXs: List<Float>,
        visMinY: Float,
        visMaxY: Float,
        focusedTaskId: Long?,
        focalColumnIndex: Int?,
        bloomByColIdx: Map<Int, Float>,
        nowBlade: NowBlade3D?,
        camera: Camera3DConfig,
        zoneId: ZoneId
    ): List<Beacon3D> {
        val raw = ArrayList<Beacon3D>()
        val estLabelWidthPx = 56f * camera.density
        val safeMinLabelLeftPx = 12f * camera.density
        val safeMaxLabelRightPx = camera.viewportWidthPx - 36f * camera.density

        for (idx in cols.indices) {
            val wy = colYs[idx]
            if (wy < visMinY - 40f || wy > visMaxY + 40f) continue
            val wx = colXs[idx]
            val col = cols[idx]
            val promotedNodes = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
            val lead = promotedNodes.first()
            val task = lead.taskWithDetails.task
            val isFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
            val focalBloom = bloomByColIdx[idx] ?: 0f
            val isFocalBand = focalColumnIndex == idx
            val isPriority = isFocused ||
                (!task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE ||
                    lead.urgency == TaskUrgency.CRITICAL ||
                    lead.urgency == TaskUrgency.IN_PROGRESS))
            val baseHoverDp = if (isPriority) PRIORITY_BEACON_HOVER_DP else NORMAL_BEACON_HOVER_DP
            val hoverDp = baseHoverDp + 8.5f * focalBloom + if (isFocused) 5f else 0f

            val groundShadow = project(wx + 3.5f, wy + 2.5f, RIBBON_TOP_Z_DP + 0.2f, camera)
            val stemBase = project(wx, wy, RIBBON_TOP_Z_DP, camera)
            val headCenter = project(wx, wy, RIBBON_TOP_Z_DP + hoverDp, camera)

            val clock = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter)
            val title = if (col.nodes.size >= 2) {
                "${task.title.take(5)} 等${col.nodes.size}项"
            } else {
                task.title.take(8)
            }

            // Place crisp upright billboard micro-label OUTWARD onto the clean terrace margin away from the ribbon bend,
            // only flipping inward if genuinely too close to the left screen edge or right Mini-Map Scrubber!
            val labelOffsetPx = 18f * camera.density * headCenter.scale
            val fitsLeft = (headCenter.x - labelOffsetPx - estLabelWidthPx) >= safeMinLabelLeftPx
            val fitsRight = (headCenter.x + labelOffsetPx + estLabelWidthPx) <= safeMaxLabelRightPx
            val preferRightSide = when {
                wx >= 0f && fitsRight -> true
                wx < 0f && fitsLeft -> false
                fitsRight -> true
                fitsLeft -> false
                else -> headCenter.x < camera.viewportWidthPx * 0.5f
            }
            val lx = if (preferRightSide) {
                (headCenter.x + labelOffsetPx).coerceAtMost((safeMaxLabelRightPx - estLabelWidthPx).coerceAtLeast(safeMinLabelLeftPx))
            } else {
                (headCenter.x - labelOffsetPx).coerceAtLeast(safeMinLabelLeftPx + estLabelWidthPx)
            }
            var ly = headCenter.y - 4f * camera.density

            // Nudge label away if it would overlap the `此刻 HH:mm` glass blade!
            if (nowBlade != null &&
                abs(lx - nowBlade.centerAnchor.x) < 72f * camera.density &&
                abs(ly - nowBlade.centerAnchor.y) < 30f * camera.density
            ) {
                ly = if (ly <= nowBlade.centerAnchor.y) {
                    nowBlade.centerAnchor.y - 34f * camera.density
                } else {
                    nowBlade.centerAnchor.y + 30f * camera.density
                }
            }

            // Soft depth-based alpha softening (farther up slightly softer, focal crystal clear)
            val depthAlpha = (0.76f + (headCenter.scale - 0.85f) * 1.1f).coerceIn(0.70f, 1f)
            val labelAlpha = when {
                isFocused -> 1f
                focalBloom > 0.01f -> depthAlpha + (1f - depthAlpha) * focalBloom
                lead.isDimmed -> 0.24f
                task.isCompleted -> 0.56f
                else -> depthAlpha
            }

            val colorHex = lead.taskWithDetails.category?.colorHex
                ?: if (lead.nodeType == TimelineNodeType.START) 0xFF10B981L else 0xFFF43F5EL

            raw.add(
                Beacon3D(
                    columnIndex = idx,
                    column = col,
                    worldY = wy,
                    worldX = wx,
                    hoverHeightDp = hoverDp,
                    isElevatedPriority = isPriority,
                    isFocused = isFocused,
                    isFocalBand = isFocalBand,
                    isStart = lead.nodeType == TimelineNodeType.START,
                    isSimultaneousCluster = col.nodes.size >= 2,
                    isCompleted = task.isCompleted,
                    isDimmed = col.nodes.all { it.isDimmed },
                    urgency = lead.urgency,
                    categoryColorHex = colorHex,
                    clockLabel = clock,
                    shortTitle = title,
                    groundShadow = groundShadow,
                    stemBase = stemBase,
                    headCenter = headCenter,
                    labelPos = GeoPoint(lx, ly),
                    labelAlignRight = !preferRightSide,
                    labelAlpha = labelAlpha,
                    focalBloom = focalBloom
                )
            )
        }

        // Gentle vertical de-overlap pass on upright billboard micro-labels so nearby tasks stay readable
        val minLabelVertGapPx = 26f * camera.density
        val adjusted = raw.sortedBy { it.labelPos.y }.toMutableList()
        for (i in 1 until adjusted.size) {
            val prev = adjusted[i - 1]
            val cur = adjusted[i]
            if (abs(cur.labelPos.x - prev.labelPos.x) < 68f * camera.density) {
                val gap = cur.labelPos.y - prev.labelPos.y
                if (gap < minLabelVertGapPx) {
                    adjusted[i] = cur.copy(
                        labelPos = GeoPoint(cur.labelPos.x, prev.labelPos.y + minLabelVertGapPx)
                    )
                }
            }
        }

        // Return strictly in back-to-front painter's depth order (farthest depth first!)
        return adjusted.sortedByDescending { it.headCenter.depth }
    }

    /**
     * Hit-tests a screen tap `(tapX, tapY)` against projected 3D beacons (front-to-back).
     */
    fun hitTestBeacon(
        tapX: Float,
        tapY: Float,
        beacons: List<Beacon3D>,
        hitRadiusPx: Float
    ): Beacon3D? {
        // Iterate front-to-back (reversed depth order)
        for (i in beacons.lastIndex downTo 0) {
            val b = beacons[i]
            val distHead = hypot(tapX - b.headCenter.x, tapY - b.headCenter.y)
            val distLabel = hypot(tapX - b.labelPos.x, tapY - b.labelPos.y)
            if (distHead <= hitRadiusPx || distLabel <= hitRadiusPx * 1.15f) {
                return b
            }
        }
        return null
    }
}
