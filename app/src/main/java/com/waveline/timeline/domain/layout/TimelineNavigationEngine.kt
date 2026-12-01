package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.TimelineJumpRequest
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class TimelineDateAnchor(
    val posPx: Float,
    val timestampMillis: Long
)

enum class OffscreenDirection {
    BEFORE,
    AFTER
}

data class OffscreenPairedEndpoint(
    val taskId: Long,
    val targetNodeType: TimelineNodeType,
    val targetXDp: Float,
    val clockLabel: String,
    val direction: OffscreenDirection
)

data class ResolvedJumpTarget(
    val targetXDp: Float,
    val columnIndex: Int?,
    val taskId: Long?,
    val focusTask: Boolean,
    val popCard: Boolean
)

data class ProximityBloomEntry(
    val columnIndex: Int,
    /** Smooth proximity bloom factor in [0f, 1f]: 1f at focal center, smoothly decaying to 0f at outer radius. */
    val bloom: Float,
    /** Signed offset ratio `(colPos - focalPos) / outerRadius` in [-1f, 1f] (negative = passed, positive = approaching). */
    val signedOffset: Float
)

data class DockedFocalBloom(
    val columnIndex: Int,
    /** Continuous dock visibility bloom in [0f, 1f] with clean Voronoi handoff between adjacent nodes. */
    val bloom: Float,
    /** Signed direction ratio in [-1f, 1f]: negative = leaving/receding, positive = entering/approaching. */
    val signedOffset: Float
)

/**
 * Pure Kotlin squash-and-stretch gravity physics + ground-impact ripple state for the living
 * bouncing `此刻` (NOW) light-orb!
 */
data class NowOrbBounceState(
    /** Normalized bounce altitude above the ribbon/ground in [0f, 1f] (0f = touching ground, 1f = apex). */
    val heightNorm: Float,
    /** Horizontal squash-and-stretch scale factor (>1f squashed wide on impact, <1f stretched slim on launch). */
    val scaleX: Float,
    /** Vertical squash-and-stretch scale factor (<1f squashed flat on impact, >1f stretched tall on launch). */
    val scaleY: Float,
    /** Primary expanding ground-impact shockwave ripple progress in [0f, 1f]. */
    val ripple1Progress: Float,
    /** Primary ripple opacity in [0f, 1f]. */
    val ripple1Alpha: Float,
    /** Delayed secondary ground-impact ripple progress in [0f, 1f]. */
    val ripple2Progress: Float,
    /** Secondary ripple opacity in [0f, 1f]. */
    val ripple2Alpha: Float,
    /** Bright caustic flash alpha right at ground touchdown in [0f, 1f]. */
    val impactFlashAlpha: Float,
    /** Splash spark burst progress after touchdown in [0f, 1f] (0f = impact burst start, 1f = dissolved). */
    val splashProgress: Float,
    /** Splash spark visibility alpha in [0f, 1f]. */
    val splashAlpha: Float
)

/**
 * Pure Kotlin navigation, dynamic scroll-date interpolation, one-hand column stepping,
 * off-screen paired-endpoint tracking, and view-layer focus promotion utilities.
 */
object TimelineNavigationEngine {

    const val BALLISTIC_FLING_SPEED_DP_S = 2400f
    const val BALLISTIC_FLING_DIM_ALPHA = 0.38f

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

    private fun smoothstep01(u: Float): Float {
        val c = u.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /**
     * Gentle opacity attenuation ONLY during extreme ballistic fling (`> 2400 dp/s`).
     * Normal dragging & scrolling (`<= 2400 dp/s`) ALWAYS return `1.0f` so cards NEVER vanish on scroll!
     */
    fun computeBallisticFlingCardAlpha(velocityDpPerSec: Float): Float {
        val v = abs(velocityDpPerSec)
        if (v <= BALLISTIC_FLING_SPEED_DP_S) return 1f
        val ramp = smoothstep01((v - BALLISTIC_FLING_SPEED_DP_S) / 1000f)
        return 1f - (1f - BALLISTIC_FLING_DIM_ALPHA) * ramp
    }

    /**
     * Continuous proximity-driven bloom wave for up to [maxActiveCards] adjacent columns around [focalPosPx].
     * - Smoothly blooms UP (`0f -> 1f`) as a node enters the focal reading band and sinks DOWN (`1f -> 0f`)
     *   as the user scrolls past it ("滑到谁谁冒出来，滑过谁谁冒下去").
     * - Returned list is ordered by descending [ProximityBloomEntry.bloom] (index 0 = dominant focal column).
     */
    fun computeProximityBloomWave(
        focalPosPx: Float,
        columnPositionsPx: List<Float>,
        outerRadiusPx: Float,
        innerPlateauPx: Float = outerRadiusPx * 0.22f,
        pinnedColumnIndex: Int? = null,
        maxActiveCards: Int = 2
    ): List<ProximityBloomEntry> {
        if (columnPositionsPx.isEmpty() || outerRadiusPx <= 1f || maxActiveCards <= 0) return emptyList()
        val safeInner = innerPlateauPx.coerceIn(0f, outerRadiusPx * 0.65f)
        val falloffSpan = (outerRadiusPx - safeInner).coerceAtLeast(1f)
        val pinnedRadius = outerRadiusPx * 1.45f

        val entries = ArrayList<ProximityBloomEntry>(4)
        for (i in columnPositionsPx.indices) {
            val delta = columnPositionsPx[i] - focalPosPx
            val dist = abs(delta)
            val isPinned = pinnedColumnIndex != null && i == pinnedColumnIndex
            if (dist >= outerRadiusPx && (!isPinned || dist >= pinnedRadius)) continue

            var bloom = if (dist <= safeInner) {
                1f
            } else if (dist < outerRadiusPx) {
                smoothstep01(1f - (dist - safeInner) / falloffSpan)
            } else {
                0f
            }

            if (isPinned && dist < pinnedRadius) {
                val pinBloom = smoothstep01(1f - dist / pinnedRadius)
                if (pinBloom > bloom) bloom = pinBloom
            }

            if (bloom > 0.01f) {
                val signedOffset = (delta / outerRadiusPx).coerceIn(-1f, 1f)
                entries.add(ProximityBloomEntry(columnIndex = i, bloom = bloom, signedOffset = signedOffset))
            }
        }
        if (entries.size <= 1) return entries
        entries.sortWith(
            compareByDescending<ProximityBloomEntry> { it.bloom }
                .thenBy { abs(it.signedOffset) }
                .thenBy { it.columnIndex }
        )
        return if (entries.size <= maxActiveCards) entries else entries.subList(0, maxActiveCards)
    }

    /**
     * Continuous single-dock scroll-wave bloom for the 3D lower thumb pebble card:
     * - Never vanishes on normal scroll; smoothly rises (`0 -> 1`) as you reach a node and sinks (`1 -> 0`)
     *   across the Voronoi midpoint as you glide to the next node so adjacent cards cross-bloom cleanly
     *   without ever overlapping double text in the shared 3D dock!
     */
    fun computeDockedFocalBloom(
        focalPosPx: Float,
        columnPositionsPx: List<Float>,
        outerRadiusPx: Float,
        innerPlateauPx: Float = outerRadiusPx * 0.22f,
        pinnedColumnIndex: Int? = null
    ): DockedFocalBloom? {
        if (columnPositionsPx.isEmpty() || outerRadiusPx <= 1f) return null
        val wave = computeProximityBloomWave(
            focalPosPx = focalPosPx,
            columnPositionsPx = columnPositionsPx,
            outerRadiusPx = outerRadiusPx,
            innerPlateauPx = innerPlateauPx,
            pinnedColumnIndex = pinnedColumnIndex,
            maxActiveCards = 2
        )
        val primary = wave.firstOrNull() ?: return null
        val idx = primary.columnIndex
        var bloom = primary.bloom

        // Smooth Voronoi seam attenuation against immediate neighbor so scrolling between close nodes
        // cleanly sinks the leaving card down to 0 at midpoint and rises the next card up from 0!
        if (pinnedColumnIndex == null || idx != pinnedColumnIndex) {
            val curPos = columnPositionsPx[idx]
            val neighborIdx = if (focalPosPx > curPos) idx + 1 else idx - 1
            if (neighborIdx in columnPositionsPx.indices) {
                val neighborPos = columnPositionsPx[neighborIdx]
                val gap = abs(neighborPos - curPos)
                if (gap > 1f && gap < outerRadiusPx * 2f) {
                    val mid = (curPos + neighborPos) * 0.5f
                    val distToMid = abs(focalPosPx - mid)
                    val handoffBand = (gap * 0.30f).coerceAtMost(outerRadiusPx * 0.36f).coerceAtLeast(1f)
                    if (distToMid < handoffBand) {
                        bloom *= smoothstep01(distToMid / handoffBand)
                    }
                }
            }
        }

        return if (bloom > 0.01f) {
            DockedFocalBloom(columnIndex = idx, bloom = bloom, signedOffset = primary.signedOffset)
        } else {
            null
        }
    }

    /**
     * Merges all chronological column anchors with `(nowPosPx, nowMillis)` sorted monotonically
     * by `posPx`. Guarantees that scrolling to `nowPosPx` ALWAYS yields exact `nowMillis` — even
     * when `NOW` lies before the first task or after the last task.
     */
    fun buildMergedDateAnchors(
        columnPositionsPx: List<Float>,
        columnTimestampsMillis: List<Long>,
        nowPosPx: Float,
        nowMillis: Long
    ): List<TimelineDateAnchor> {
        val count = minOf(columnPositionsPx.size, columnTimestampsMillis.size)
        val raw = ArrayList<TimelineDateAnchor>(count + 1)
        for (i in 0 until count) {
            raw.add(TimelineDateAnchor(columnPositionsPx[i], columnTimestampsMillis[i]))
        }
        raw.add(TimelineDateAnchor(nowPosPx, nowMillis))
        raw.sortWith(compareBy<TimelineDateAnchor>({ it.posPx }, { it.timestampMillis }))

        // Deduplicate nearly identical positions while preserving NOW anchor precedence
        val merged = ArrayList<TimelineDateAnchor>(raw.size)
        for (anchor in raw) {
            val prev = merged.lastOrNull()
            if (prev != null && abs(anchor.posPx - prev.posPx) < 0.25f) {
                if (anchor.timestampMillis == nowMillis) {
                    merged[merged.lastIndex] = anchor
                }
            } else {
                merged.add(anchor)
            }
        }
        return merged
    }

    /**
     * Piecewise-linear timestamp interpolation along merged anchors with strict endpoint clamping
     * so overscroll near the start/end of the timeline never extrapolates bogus dates.
     */
    fun interpolateTimestampAtPos(
        focalPosPx: Float,
        anchors: List<TimelineDateAnchor>,
        fallbackMillis: Long
    ): Long {
        if (anchors.isEmpty()) return fallbackMillis
        if (anchors.size == 1) return anchors[0].timestampMillis
        if (focalPosPx <= anchors.first().posPx) return anchors.first().timestampMillis
        if (focalPosPx >= anchors.last().posPx) return anchors.last().timestampMillis

        var lo = 0
        var hi = anchors.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (anchors[mid].posPx <= focalPosPx) lo = mid else hi = mid
        }
        val a0 = anchors[lo]
        val a1 = anchors[hi]
        val span = (a1.posPx - a0.posPx).coerceAtLeast(0.001f)
        val frac = ((focalPosPx - a0.posPx) / span).coerceIn(0f, 1f)
        return a0.timestampMillis + ((a1.timestampMillis - a0.timestampMillis) * frac.toDouble()).toLong()
    }

    fun resolveFocalEpochDay(
        focalPosPx: Float,
        anchors: List<TimelineDateAnchor>,
        fallbackMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val ts = interpolateTimestampAtPos(focalPosPx, anchors, fallbackMillis)
        return Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate().toEpochDay()
    }

    /**
     * Inverse of [interpolateTimestampAtPos]: maps a live real-time [timestampMillis] continuously
     * onto timeline position space (`worldY` in 3D, `yPx`/`xPx` in 2D) so the living `此刻` orb
     * glides forward smoothly every second without rebuilding layout geometry!
     */
    fun interpolatePosAtTimestamp(
        timestampMillis: Long,
        anchors: List<TimelineDateAnchor>,
        fallbackPosPx: Float
    ): Float {
        if (anchors.isEmpty()) return fallbackPosPx
        if (anchors.size == 1) return anchors[0].posPx
        if (timestampMillis <= anchors.first().timestampMillis) return anchors.first().posPx
        if (timestampMillis >= anchors.last().timestampMillis) return anchors.last().posPx

        var lo = 0
        var hi = anchors.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (anchors[mid].timestampMillis <= timestampMillis) lo = mid else hi = mid
        }
        val a0 = anchors[lo]
        val a1 = anchors[hi]
        val dt = (a1.timestampMillis - a0.timestampMillis).coerceAtLeast(1L)
        val frac = ((timestampMillis - a0.timestampMillis).toDouble() / dt.toDouble()).toFloat().coerceIn(0f, 1f)
        return a0.posPx + (a1.posPx - a0.posPx) * frac
    }

    /**
     * Computes nimble, playful gravity-parabola bounce + squash-and-stretch + ground-impact ripples &
     * splash sparks from normalized [cyclePhase] in `[0f, 1f)`.
     * - `[0.00, 0.13)`: Ground contact cushion (impact squash -> springy liftoff rebound, triggers ripples & sparks!)
     * - `[0.13, 1.00)`: Parabolic gravity flight (`4 * u * (1 - u)` -> light, hang-time apex, brisk fall!)
     */
    fun computeBouncingNowOrbPhysics(cyclePhase: Float): NowOrbBounceState {
        val p = ((cyclePhase % 1f) + 1f) % 1f
        val contactEnd = 0.13f

        val heightNorm: Float
        val scaleX: Float
        val scaleY: Float
        if (p < contactEnd) {
            // Smooth elastic ground compression peaking around p = 0.045, then snapping tall into launch
            val c = p / contactEnd // 0..1
            heightNorm = 0f
            val squashEnv = kotlin.math.sin(kotlin.math.PI * c).toFloat()
            val squash = squashEnv * 0.30f
            scaleX = 1f + squash
            scaleY = (1f - squash * 0.92f).coerceAtLeast(0.68f)
        } else {
            val u = ((p - contactEnd) / (1f - contactEnd)).coerceIn(0f, 1f)
            // Pure parabolic gravity trajectory -> crisp hang-time at apex u = 0.5!
            heightNorm = (4f * u * (1f - u)).coerceIn(0f, 1f)
            // Vertical stretch near launch (u ~ 0.08) and just before touchdown (u ~ 0.92), round at apex
            val speedMag = abs(1f - 2f * u) // 1 at launch/landing, 0 at apex
            val stretch = speedMag * speedMag * 0.18f
            scaleX = (1f - stretch * 0.65f).coerceAtLeast(0.84f)
            scaleY = 1f + stretch
        }

        // Primary ground-impact ripple radiates immediately on touchdown (p: 0.0 -> 0.72)
        val r1Raw = (p / 0.72f).coerceIn(0f, 1f)
        val r1Ease = 1f - (1f - r1Raw) * (1f - r1Raw)
        val r1Alpha = if (p < 0.72f) (1f - r1Raw) * (1f - r1Raw) * 0.85f else 0f

        // Secondary softer harmonic water-ripple trails 0.12 phase behind (p: 0.12 -> 0.96)
        val r2Raw = ((p - 0.12f) / 0.84f).coerceIn(0f, 1f)
        val r2Ease = 1f - (1f - r2Raw) * (1f - r2Raw)
        val r2Alpha = if (p in 0.12f..0.96f) (1f - r2Raw) * (1f - r2Raw) * 0.58f else 0f

        // Crisp touchdown caustic flash peaks right at ground contact & decays smoothly over 0.24 phase
        val flashRaw = (p / 0.24f).coerceIn(0f, 1f)
        val flashAlpha = if (p < 0.24f) (1f - flashRaw) * (1f - flashRaw) else 0f

        // Splash droplets burst upward & outward right after touchdown (p: 0.02 -> 0.54)
        val spRaw = ((p - 0.02f) / 0.52f).coerceIn(0f, 1f)
        val spAlpha = if (p in 0.02f..0.54f) (1f - spRaw) * (1f - spRaw) * 0.92f else 0f

        return NowOrbBounceState(
            heightNorm = heightNorm,
            scaleX = scaleX,
            scaleY = scaleY,
            ripple1Progress = r1Ease,
            ripple1Alpha = r1Alpha,
            ripple2Progress = r2Ease,
            ripple2Alpha = r2Alpha,
            impactFlashAlpha = flashAlpha,
            splashProgress = spRaw,
            splashAlpha = spAlpha
        )
    }

    /**
     * Compact dynamic top-left header date label beside「曲流」:
     * - Today: `11/28 今天`
     * - Tomorrow: `11/29 明天`
     * - Yesterday: `11/27 昨天`
     * - Same year: `12/4 周五`
     * - Cross year: `2027/1/5`
     */
    fun formatHeaderDateLabel(
        focalDate: LocalDate,
        today: LocalDate
    ): String {
        if (focalDate.year != today.year) {
            return "${focalDate.year}/${focalDate.monthValue}/${focalDate.dayOfMonth}"
        }
        return when (focalDate) {
            today -> "${focalDate.monthValue}/${focalDate.dayOfMonth} 今天"
            today.plusDays(1) -> "${focalDate.monthValue}/${focalDate.dayOfMonth} 明天"
            today.minusDays(1) -> "${focalDate.monthValue}/${focalDate.dayOfMonth} 昨天"
            else -> {
                val weekday = when (focalDate.dayOfWeek.value) {
                    1 -> "周一"
                    2 -> "周二"
                    3 -> "周三"
                    4 -> "周四"
                    5 -> "周五"
                    6 -> "周六"
                    else -> "周日"
                }
                "${focalDate.monthValue}/${focalDate.dayOfMonth} $weekday"
            }
        }
    }

    fun findNearestFocalColumnIndex(
        focalPosPx: Float,
        columnPositionsPx: List<Float>,
        maxRadiusPx: Float
    ): Int? {
        if (columnPositionsPx.isEmpty()) return null
        var bestIdx = -1
        var bestDist = Float.POSITIVE_INFINITY
        for (i in columnPositionsPx.indices) {
            val d = abs(columnPositionsPx[i] - focalPosPx)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestIdx >= 0 && bestDist <= maxRadiusPx) bestIdx else null
    }

    fun findPrevColumnIndex(
        focalPosPx: Float,
        columnPositionsPx: List<Float>,
        deadzonePx: Float = 14f
    ): Int? {
        for (i in columnPositionsPx.lastIndex downTo 0) {
            if (columnPositionsPx[i] < focalPosPx - deadzonePx) return i
        }
        return null
    }

    fun findNextColumnIndex(
        focalPosPx: Float,
        columnPositionsPx: List<Float>,
        deadzonePx: Float = 14f
    ): Int? {
        for (i in columnPositionsPx.indices) {
            if (columnPositionsPx[i] > focalPosPx + deadzonePx) return i
        }
        return null
    }

    /**
     * Checks whether the opposite endpoint of a focused/popped paired task is currently off-screen,
     * returning a compact directional jump target if so.
     */
    fun findOffscreenPairedEndpoint(
        activeTaskId: Long?,
        spanArcs: List<WaveSpanArcLayout>,
        nodes: List<WaveNodeLayout>,
        mapPosPx: (Float) -> Float,
        viewportStartPx: Float,
        viewportEndPx: Float,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): OffscreenPairedEndpoint? {
        if (activeTaskId == null) return null
        val arc = spanArcs.firstOrNull { it.taskId == activeTaskId } ?: return null
        val startNode = nodes.firstOrNull {
            it.taskWithDetails.task.id == activeTaskId && it.nodeType == TimelineNodeType.START
        } ?: return null
        val endNode = nodes.firstOrNull {
            it.taskWithDetails.task.id == activeTaskId && it.nodeType == TimelineNodeType.DEADLINE
        } ?: return null

        val startPos = mapPosPx(startNode.xDp)
        val endPos = mapPosPx(endNode.xDp)
        val startVisible = startPos in viewportStartPx..viewportEndPx
        val endVisible = endPos in viewportStartPx..viewportEndPx

        if (startVisible && endVisible) return null
        if (!startVisible && endVisible) {
            val dir = if (startPos < viewportStartPx) OffscreenDirection.BEFORE else OffscreenDirection.AFTER
            val clock = Instant.ofEpochMilli(startNode.timestampMillis).atZone(zoneId).format(clockFormatter)
            return OffscreenPairedEndpoint(
                taskId = arc.taskId,
                targetNodeType = TimelineNodeType.START,
                targetXDp = startNode.xDp,
                clockLabel = clock,
                direction = dir
            )
        }
        if (startVisible && !endVisible) {
            val dir = if (endPos < viewportStartPx) OffscreenDirection.BEFORE else OffscreenDirection.AFTER
            val clock = Instant.ofEpochMilli(endNode.timestampMillis).atZone(zoneId).format(clockFormatter)
            return OffscreenPairedEndpoint(
                taskId = arc.taskId,
                targetNodeType = TimelineNodeType.DEADLINE,
                targetXDp = endNode.xDp,
                clockLabel = clock,
                direction = dir
            )
        }
        // Neither endpoint is visible: point toward whichever is closer to viewport center
        val mid = (viewportStartPx + viewportEndPx) * 0.5f
        val pickStart = abs(startPos - mid) <= abs(endPos - mid)
        val targetNode = if (pickStart) startNode else endNode
        val targetPos = if (pickStart) startPos else endPos
        val dir = if (targetPos < viewportStartPx) OffscreenDirection.BEFORE else OffscreenDirection.AFTER
        val clock = Instant.ofEpochMilli(targetNode.timestampMillis).atZone(zoneId).format(clockFormatter)
        return OffscreenPairedEndpoint(
            taskId = arc.taskId,
            targetNodeType = targetNode.nodeType,
            targetXDp = targetNode.xDp,
            clockLabel = clock,
            direction = dir
        )
    }

    /**
     * Resolves a structured [TimelineJumpRequest] against the current [WaveTimelineLayout].
     * Returns null if a task-targeted jump is waiting for layout filter/data update.
     */
    fun resolveJumpTarget(
        request: TimelineJumpRequest,
        layout: WaveTimelineLayout,
        nowMillis: Long
    ): ResolvedJumpTarget? {
        val taskId = request.targetTaskId
        if (taskId != null) {
            val taskNodes = layout.nodes.filter { it.taskWithDetails.task.id == taskId }
            if (taskNodes.isEmpty()) {
                return request.targetXDp?.let { xDp ->
                    ResolvedJumpTarget(
                        targetXDp = xDp,
                        columnIndex = null,
                        taskId = taskId,
                        focusTask = request.focusTask,
                        popCard = request.popCard
                    )
                }
            }
            val preferred = when {
                request.targetNodeType != null ->
                    taskNodes.firstOrNull { it.nodeType == request.targetNodeType } ?: taskNodes.first()
                request.targetXDp != null ->
                    taskNodes.minByOrNull { abs(it.xDp - request.targetXDp) } ?: taskNodes.first()
                taskNodes.size == 1 -> taskNodes.first()
                else -> {
                    val startNode = taskNodes.firstOrNull { it.nodeType == TimelineNodeType.START }
                    val deadlineNode = taskNodes.firstOrNull { it.nodeType == TimelineNodeType.DEADLINE }
                    when {
                        startNode != null && nowMillis < startNode.timestampMillis -> startNode
                        deadlineNode != null -> deadlineNode
                        else -> taskNodes.first()
                    }
                }
            }
            val colIdx = layout.timeColumns.indexOfFirst { it.columnIndex == preferred.columnIndex }
                .takeIf { it >= 0 }
            return ResolvedJumpTarget(
                targetXDp = preferred.xDp,
                columnIndex = colIdx,
                taskId = taskId,
                focusTask = request.focusTask,
                popCard = request.popCard
            )
        }

        val xDp = request.targetXDp ?: return null
        val colIdx = layout.timeColumns.indices.minByOrNull { abs(layout.timeColumns[it].xDp - xDp) }
            ?.takeIf { abs(layout.timeColumns[it].xDp - xDp) < 2f }
        return ResolvedJumpTarget(
            targetXDp = xDp,
            columnIndex = colIdx,
            taskId = null,
            focusTask = request.focusTask,
            popCard = request.popCard
        )
    }

    /**
     * View-layer simultaneous-cluster focus promotion: promotes any node belonging to [focusedTaskId]
     * to index 0 without triggering a full `WaveLayoutEngine.buildLayout` recomputation!
     */
    fun promoteFocusedInColumn(
        nodes: List<WaveNodeLayout>,
        focusedTaskId: Long?
    ): List<WaveNodeLayout> {
        if (focusedTaskId == null || nodes.size <= 1) return nodes
        val idx = nodes.indexOfFirst { it.taskWithDetails.task.id == focusedTaskId }
        if (idx <= 0) return nodes
        val result = ArrayList<WaveNodeLayout>(nodes.size)
        result.add(nodes[idx])
        for (i in nodes.indices) {
            if (i != idx) result.add(nodes[i])
        }
        return result
    }
}
