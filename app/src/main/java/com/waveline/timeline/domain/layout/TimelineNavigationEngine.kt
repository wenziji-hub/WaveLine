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

/**
 * Pure Kotlin navigation, dynamic scroll-date interpolation, one-hand column stepping,
 * off-screen paired-endpoint tracking, and view-layer focus promotion utilities.
 */
object TimelineNavigationEngine {

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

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
