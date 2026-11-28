package com.waveline.timeline.domain.layout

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
    val baseYawDeg: Float = -8.5f,
    val dragYawDeg: Float = 0f,
    val gyroYawDeg: Float = 0f,
    val gyroPitchDeg: Float = 0f,
    val focalDistanceDp: Float = 1580f
) {
    val effectivePitchDeg: Float get() = (basePitchDeg + gyroPitchDeg).coerceIn(22f, 44f)
    val effectiveYawDeg: Float get() = (baseYawDeg + dragYawDeg + gyroYawDeg).coerceIn(-34f, 22f)
    val screenOriginX: Float get() = viewportWidthPx * 0.46f
    val screenOriginY: Float get() = viewportHeightPx * 0.46f
}

data class ProjectedPoint3D(
    val x: Float,
    val y: Float,
    val scale: Float,
    val depth: Float
)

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
    val labelAngleDeg: Float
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
    val bladeAngleDeg: Float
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
    val progressPoint: ProjectedPoint3D?
)

data class RecessedRail3D(
    val arc: WaveSpanArcLayout,
    val isFocused: Boolean,
    val points: List<ProjectedPoint3D>,
    val progressPoint: ProjectedPoint3D?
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
    val labelAlpha: Float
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
    val elevatedTaskIds: Set<Long>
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
    val dateAnchors: List<TimelineDateAnchor>
)

/**
 * Pure Kotlin 3D architectural stage engine for WaveLine v8.0「浮光时台 · 立体浮雕时间舞台」:
 * - Zero Android / Compose / AWT dependencies -> 100% JVM unit-testable and reusable for
 *   offline preview export AND 120fps Android DrawScope rendering!
 * - Telephoto gentle oblique projection (`pitch ~32°`, `yaw ~-15°`, `0.84x..1.09x` scale)
 *   for effortless eye comfort & zero text distortion.
 * - Human-attention, viewport & zoom-adaptive 3D arch selector (strictly <= 2 non-crossing
 *   arches at a time, velocity-dampened, hysteresis-stabilized, automatic uncrossing!).
 */
object Sculpted3DEngine {

    const val RIBBON_HALF_WIDTH_DP = 15.5f
    const val RIBBON_TOP_Z_DP = 8.5f
    const val TERRACE_HALF_WIDTH_DP = 164f
    const val TERRACE_THICKNESS_DP = 22f
    const val BASE_RIBBON_AMPLITUDE_DP = 52f
    const val NORMAL_BEACON_HOVER_DP = 26f
    const val PRIORITY_BEACON_HOVER_DP = 39f
    const val FOCAL_BAND_RADIUS_DP = 82f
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
     * Human-attention, viewport & zoom-adaptive 3D Arch Selection Algorithm.
     * - NEVER shows all arches at once!
     * - Dampens ambient elevation during fast fling (`>= 750dp/s`) to prevent flicker.
     * - Applies ±10% zoom/span window hysteresis so arches never strobe near edges.
     * - Enforces strict max budget (`<= 2` ambient arches; `<= 1` focused-only when toggle is off).
     * - Strictly non-crossing & `<= 2` inner-contained-layers invariant; automatically elevates
     *   formerly blocked crossing spans once competing arches leave the focal window!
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
        nowMillis: Long
    ): Adaptive3DArchSelection {
        if (allSpanArcs.isEmpty()) {
            return Adaptive3DArchSelection(emptyList(), emptyList(), emptySet())
        }

        val isFastFling = abs(scrollVelocityDpPerSec) >= FLING_DAMPEN_VELOCITY_DP_S
        val minEnterDp = 48f
        val minExitDp = minEnterDp * 0.90f
        val maxEnterDp = max(viewportVisibleWorldSpan * 0.95f, 340f)
        val maxExitDp = maxEnterDp * 1.10f
        val focalHalfWindow = viewportVisibleWorldSpan * 0.46f
        val focalLo = scrollWorldY - focalHalfWindow
        val focalHi = scrollWorldY + focalHalfWindow

        data class Candidate(
            val arc: WaveSpanArcLayout,
            val sy: Float,
            val ey: Float,
            val priorityTier: Int,
            val centerDist: Float
        )

        val candidates = ArrayList<Candidate>()
        for (arc in allSpanArcs) {
            val bounds = spanWorldBounds[arc.taskId] ?: continue
            val sy = min(bounds.first, bounds.second)
            val ey = max(bounds.first, bounds.second)
            val spanDp = ey - sy
            val wasElevated = arc.taskId in previousElevatedTaskIds
            val isFocused = focusedTaskId != null && arc.taskId == focusedTaskId

            // If user disabled ambient 3D arches, ONLY the explicitly focused task may elevate
            if (!showFloatingArches && !isFocused) continue

            // During rapid fling, suppress new ambient arches (keep focused + already-elevated if still centered)
            if (isFastFling && !isFocused && !wasElevated) continue

            // Span window check with ±10% hysteresis (focused span has slightly looser max ceiling)
            val minOk = if (wasElevated) spanDp >= minExitDp else spanDp >= minEnterDp
            val maxBound = if (isFocused) maxExitDp * 1.35f else if (wasElevated) maxExitDp else maxEnterDp
            if (!minOk || spanDp > maxBound) continue

            // Must intersect human focal reading zone
            val intersectsFocal = ey >= focalLo && sy <= focalHi
            if (!intersectsFocal && !isFocused) continue

            val midY = (sy + ey) * 0.5f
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
            // Hysteresis bonus keeps currently-elevated span sticky unless a higher-tier span takes priority
            val stickyDist = if (wasElevated) dist * 0.78f else dist
            candidates.add(Candidate(arc, sy, ey, tier, stickyDist))
        }

        candidates.sortWith(
            compareBy<Candidate>(
                { it.priorityTier },
                { it.centerDist },
                { it.arc.taskId }
            )
        )

        val maxBudget = if (showFloatingArches) MAX_AMBIENT_3D_ARCHES else 1
        val chosen = ArrayList<Candidate>(maxBudget)

        for (cand in candidates) {
            if (chosen.size >= maxBudget) break
            // Strictly non-crossing check against already-elevated higher-priority arches!
            val crossesExisting = chosen.any { existing ->
                StarBridgeGeometry.strictlyInterleaves(existing.sy, existing.ey, cand.sy, cand.ey)
            }
            if (crossesExisting) continue

            // Strictly obey <= 2 inner-contained layers inside any outer arch!
            val violatesInnerCap = chosen.any { outer ->
                val candInsideOuter = cand.sy >= outer.sy - 0.75f && cand.ey <= outer.ey + 0.75f &&
                    (cand.ey - cand.sy) < (outer.ey - outer.sy) - 0.75f
                if (!candInsideOuter) false
                else {
                    val existingInners = chosen.count { other ->
                        other !== outer &&
                            other.sy >= outer.sy - 0.75f && other.ey <= outer.ey + 0.75f &&
                            (other.ey - other.sy) < (outer.ey - outer.sy) - 0.75f
                    }
                    existingInners >= 2
                }
            }
            if (violatesInnerCap) continue

            chosen.add(cand)
        }

        val chosenIds = chosen.map { it.arc.taskId }.toSet()
        val elevatedArcs = chosen.map { it.arc }
        val recessedArcs = allSpanArcs.filter { it.taskId !in chosenIds }
        return Adaptive3DArchSelection(
            elevatedArcs = elevatedArcs,
            recessedArcs = recessedArcs,
            elevatedTaskIds = chosenIds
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
        zoneId: ZoneId = ZoneId.systemDefault()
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

        // Determine focal levitation column (velocity-gated to prevent fling strobe!)
        val isFastFling = abs(scrollVelocityDpPerSec) >= FLING_DAMPEN_VELOCITY_DP_S
        val focalColumnIndex = when {
            isFastFling -> null
            pinnedFocalColumnIndex != null && pinnedFocalColumnIndex in colYs.indices &&
                abs(colYs[pinnedFocalColumnIndex] - camera.scrollWorldY) <= 130f -> pinnedFocalColumnIndex
            else -> TimelineNavigationEngine.findNearestFocalColumnIndex(
                focalPosPx = camera.scrollWorldY,
                columnPositionsPx = colYs,
                maxRadiusPx = FOCAL_BAND_RADIUS_DP
            )
        }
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

        // 2. Sculpted Thick 3D Luminous Time-Ribbon (viewport-clipped!)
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

        // 3. Adaptive 3D Arches & Recessed Terrace Glass Rails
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
            nowMillis = nowMillis
        )

        val elevatedArches = buildElevated3DArches(
            arcs = archSelection.elevatedArcs,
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

        val recessedRails = buildRecessedRails(
            arcs = archSelection.recessedArcs,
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
            dateAnchors = dateAnchors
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
                ds.minY - 84f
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

            // Subtle architectural pedestal relief: Today rises +1.8dp proud above adjacent glass slabs
            val topZ = if (ds.date == today) 1.8f else 0f
            val botZ = topZ - TERRACE_THICKNESS_DP
            val shadowShiftX = 11f
            val shadowShiftY = 9f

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

            // Etched date label along the outer-left glass terrace margin (well clear of ribbon max left reach!)
            val slabSpan = endY - startY
            val padY = min(18f, slabSpan * 0.35f)
            val minLabelY = startY + padY
            val maxLabelY = max(minLabelY, endY - padY)
            val naturalLabelY = (startY + 34f).coerceIn(minLabelY, maxLabelY)
            val labelWorldY = if (startY < visMinY + 60f && endY > visMinY + 120f) {
                max(naturalLabelY, visMinY + 86f).coerceIn(minLabelY, maxLabelY)
            } else {
                naturalLabelY
            }
            // Keep etched date plate cleanly inside the visible outer-left terrace margin (never clipped off left edge!)
            val labelWorldX = -hw + 44f
            val rawLabelPos = project(labelWorldX, labelWorldY, topZ + 0.5f, camera)
            val minSafeLabelX = 56f * camera.density
            val maxSafeLabelX = (camera.viewportWidthPx - 76f * camera.density).coerceAtLeast(minSafeLabelX)
            val labelPos = rawLabelPos.copy(x = rawLabelPos.x.coerceIn(minSafeLabelX, maxSafeLabelX))
            val edgeP0 = project(labelWorldX - 24f, labelWorldY, topZ, camera)
            val edgeP1 = project(labelWorldX + 24f, labelWorldY, topZ, camera)
            val angleDeg = (atan2((edgeP1.y - edgeP0.y).toDouble(), (edgeP1.x - edgeP0.x).toDouble()) * 180.0 / PI).toFloat()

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
                    labelAngleDeg = angleDeg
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

        // Sort shorter spans first so outer enclosing arches automatically tier higher cleanly
        val sorted = arcs.sortedBy {
            val b = spanWorldBounds[it.taskId]
            if (b != null) b.second - b.first else 0f
        }
        val tiers = HashMap<Long, Int>(sorted.size)
        for (i in sorted.indices) {
            val a = sorted[i]
            val ba = spanWorldBounds[a.taskId] ?: continue
            var maxInner = -1
            for (j in 0 until i) {
                val b = sorted[j]
                val bb = spanWorldBounds[b.taskId] ?: continue
                if (bb.first < ba.second - 0.5f && ba.first < bb.second - 0.5f) {
                    maxInner = max(maxInner, tiers[b.taskId] ?: 0)
                }
            }
            tiers[a.taskId] = maxInner + 1
        }

        val results = ArrayList<Arch3D>(sorted.size)
        val samples = 32
        val archHalfBandPxBase = 6.2f * camera.density
        val archSideDepthDp = 9.5f

        for (arc in sorted) {
            val bounds = spanWorldBounds[arc.taskId] ?: continue
            val sy = bounds.first
            val ey = bounds.second
            val span = ey - sy
            if (span < 4f) continue
            val sx = evalRibbonWorldX(sy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val ex = evalRibbonWorldX(ey, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val tier = tiers[arc.taskId] ?: 0
            val peakH = (74f + span * 0.19f + tier * 24f).coerceIn(68f, 138f)

            // Guarantee lush 3/4 oblique arch opening from EVERY yaw angle (NEVER collapses into a straight stick!):
            // Test both left & right lateral bows and choose the side that maximizes projected 2D perpendicular opening!
            val bowMag = (46f + tier * 14f).coerceAtMost(72f)
            val pStart = project(sx, sy, RIBBON_TOP_Z_DP, camera)
            val pEnd = project(ex, ey, RIBBON_TOP_Z_DP, camera)
            val chordScreenDx = pEnd.x - pStart.x
            val chordScreenDy = pEnd.y - pStart.y
            val chordScreenLen = hypot(chordScreenDx, chordScreenDy).coerceAtLeast(1f)
            val midWorldX = (sx + ex) * 0.5f
            val midWorldY = (sy + ey) * 0.5f
            val peakLeft = project(midWorldX - bowMag, midWorldY, RIBBON_TOP_Z_DP + peakH, camera)
            val peakRight = project(midWorldX + bowMag, midWorldY, RIBBON_TOP_Z_DP + peakH, camera)
            fun perpOpening(pt: ProjectedPoint3D): Float =
                abs((pt.x - pStart.x) * chordScreenDy - (pt.y - pStart.y) * chordScreenDx) / chordScreenLen

            // Also keep the arch apex cleanly inside terrace/viewport width
            val leftOpen = perpOpening(peakLeft) + if (peakLeft.x in (camera.viewportWidthPx * 0.16f)..(camera.viewportWidthPx * 0.80f)) 18f * camera.density else 0f
            val rightOpen = perpOpening(peakRight) + if (peakRight.x in (camera.viewportWidthPx * 0.16f)..(camera.viewportWidthPx * 0.80f)) 18f * camera.density else 0f
            val lateralBowDp = if (leftOpen >= rightOpen) -bowMag else bowMag

            val centerPts = ArrayList<ProjectedPoint3D>(samples + 1)
            val sidePts = ArrayList<ProjectedPoint3D>(samples + 1)
            val shadowPts = ArrayList<ProjectedPoint3D>(samples + 1)
            val sideExtrudeSign = if (lateralBowDp < 0f) 1f else -1f

            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val wy = sy + span * t
                val chordX = sx + (ex - sx) * t
                val env = sin(PI * t).toFloat()
                // Slightly fuller architectural rainbow shoulder (`0.55*sin + 0.45*sin(PI/2*sin)`)
                val archEnv = (0.55f * env + 0.45f * sin(PI * 0.5 * env).toFloat()).coerceIn(0f, 1f)
                val wx = chordX + lateralBowDp * archEnv
                val wz = RIBBON_TOP_Z_DP + peakH * archEnv

                centerPts.add(project(wx, wy, wz, camera))
                sidePts.add(
                    project(
                        wx + sideExtrudeSign * archSideDepthDp * (0.45f + 0.55f * archEnv),
                        wy + archSideDepthDp * 0.42f,
                        (wz - 2.4f).coerceAtLeast(RIBBON_TOP_Z_DP),
                        camera
                    )
                )
                // Soft curved shadow cast onto terrace surface Z = 0 from top-left key light!
                shadowPts.add(project(wx + wz * 0.30f, wy + wz * 0.20f, 0.25f, camera))
            }

            // Compute TRUE 2D perpendicular normal along projected arch centerline so arch band thickness
            // stays lush and uniform along both legs AND crown (zero pinch-to-needle distortion!)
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
                // Orient normal consistently outward from chord midpoint
                val refDx = c.x - (pStart.x + pEnd.x) * 0.5f
                val refDy = c.y - (pStart.y + pEnd.y) * 0.5f
                if (nx * refDx + ny * refDy < 0f) {
                    nx = -nx
                    ny = -ny
                }
                val t = i.toFloat() / samples
                val footTaper = 0.52f + 0.48f * sin(PI * t).toFloat()
                val halfBand = archHalfBandPxBase * c.scale * footTaper
                outerPts.add(ProjectedPoint3D(c.x + nx * halfBand, c.y + ny * halfBand, c.scale, c.depth))
                innerPts.add(ProjectedPoint3D(c.x - nx * halfBand, c.y - ny * halfBand, c.scale, c.depth))
            }

            val progPt = if (arc.isInProgress && !arc.isCompleted && nowWorldY in sy..ey) {
                val tNow = ((nowWorldY - sy) / span).coerceIn(0f, 1f)
                val envNow = sin(PI * tNow).toFloat()
                val archEnvNow = (0.55f * envNow + 0.45f * sin(PI * 0.5 * envNow).toFloat()).coerceIn(0f, 1f)
                val wxNow = sx + (ex - sx) * tNow + lateralBowDp * archEnvNow
                val wzNow = RIBBON_TOP_Z_DP + peakH * archEnvNow
                project(wxNow, nowWorldY, wzNow, camera)
            } else null

            results.add(
                Arch3D(
                    arc = arc,
                    startWorldY = sy,
                    endWorldY = ey,
                    peakHeightDp = peakH,
                    nestTier = tier,
                    isFocused = focusedTaskId == arc.taskId,
                    outerCurve = outerPts,
                    innerCurve = innerPts,
                    sideWallOuter = sidePts,
                    shadowCurve = shadowPts,
                    progressPoint = progPt
                )
            )
        }
        return results
    }

    private fun buildRecessedRails(
        arcs: List<WaveSpanArcLayout>,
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
        val maxRailX = TERRACE_HALF_WIDTH_DP - 20f

        for (arc in arcs) {
            val b = spanWorldBounds[arc.taskId] ?: continue
            if (b.second < visMinY || b.first > visMaxY) continue
            val sy = max(b.first, visMinY - 24f)
            val ey = min(b.second, visMaxY + 24f)
            if (ey - sy < 8f) continue

            // Stable deterministic side & micro-elevation slot from arc.taskId + laneIndex
            // (NEVER uses viewport-filtered list index -> zero side-flipping teleport during scroll!)
            val stableSlot = ((arc.laneIndex.coerceAtLeast(0) + (arc.taskId % 3L).toInt()) and 0x7FFFFFFF)
            val sideSign = if (stableSlot % 2 == 0) 1f else -1f
            val tierSlot = (stableSlot / 2) % 3
            val lateralLaneOffset = (28f + tierSlot * 12f) * sideSign
            val microElevationZ = 0.6f + tierSlot * 2.4f

            val samples = 28
            val pts = ArrayList<ProjectedPoint3D>(samples + 1)
            for (s in 0..samples) {
                val t = s.toFloat() / samples
                val wy = sy + (ey - sy) * t
                val ribbonX = evalRibbonWorldX(wy, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                val rx = (ribbonX + lateralLaneOffset).coerceIn(-maxRailX, maxRailX)
                pts.add(project(rx, wy, microElevationZ, camera))
            }
            val progPt = if (arc.isInProgress && !arc.isCompleted && nowWorldY in sy..ey) {
                val ribbonX = evalRibbonWorldX(nowWorldY, colYs, halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                val rx = (ribbonX + lateralLaneOffset).coerceIn(-maxRailX, maxRailX)
                project(rx, nowWorldY, microElevationZ + 0.5f, camera)
            } else null

            results.add(
                RecessedRail3D(
                    arc = arc,
                    isFocused = focusedTaskId == arc.taskId,
                    points = pts,
                    progressPoint = progPt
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
        val sl = project(nowWorldX - halfW, nowWorldY, RIBBON_TOP_Z_DP, camera)
        val sr = project(nowWorldX + halfW, nowWorldY, RIBBON_TOP_Z_DP, camera)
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
            bladeAngleDeg = angleDeg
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
            val isFocalBand = focalColumnIndex == idx
            val isPriority = isFocused ||
                (!task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE ||
                    lead.urgency == TaskUrgency.CRITICAL ||
                    lead.urgency == TaskUrgency.IN_PROGRESS))
            val hoverDp = if (isPriority) PRIORITY_BEACON_HOVER_DP else NORMAL_BEACON_HOVER_DP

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
            val depthAlpha = (0.74f + (headCenter.scale - 0.85f) * 1.1f).coerceIn(0.68f, 1f)
            val labelAlpha = when {
                isFocused || isFocalBand -> 1f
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
                    labelAlpha = labelAlpha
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
