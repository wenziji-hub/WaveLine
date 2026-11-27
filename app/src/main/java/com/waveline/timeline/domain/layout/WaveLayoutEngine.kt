package com.waveline.timeline.domain.layout

import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.domain.model.DayMarkerLayout
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

object WaveLayoutEngine {
    const val DEFAULT_START_OFFSET_DP = 148f
    const val DEFAULT_END_PADDING_DP = 196f
    const val PEAK_TROUGH_HALF_WAVE_DP = 176f
    const val PROPORTIONAL_HALF_WAVE_DP = 166f
    private const val MIN_PROPORTIONAL_ADJACENT_GAP_DP = 124f
    private const val MAX_PROPORTIONAL_ADJACENT_GAP_DP = 440f
    private const val LONG_SPAN_DURATION_MS = 72L * 3_600_000L // 3 days+
    private const val LONG_SPAN_SECONDARY_DURATION_MS = 24L * 3_600_000L // 1 day+ if spanning 6+ slots
    private const val LONG_SPAN_MIN_SLOT_DISTANCE = 6
    private const val DEFAULT_FALLBACK_CATEGORY_COLOR = 0xFF38BDF8L

    private data class RawNode(
        val taskWithDetails: TaskWithDetails,
        val nodeType: TimelineNodeType,
        val timestampMillis: Long,
        val isPaired: Boolean,
        val isDimmed: Boolean
    )

    /**
     * Normalized wave shape factor in [-1.0, +1.0], where:
     *   -1.0 = highest upper crest (PEAK / 波峰)
     *   +1.0 = deepest lower valley (TROUGH / 波谷)
     */
    fun normalizedWaveFactor(
        u: Double,
        style: WaveCurveStyle = WaveCurveStyle.SINE_TIDE
    ): Float {
        return when (style) {
            WaveCurveStyle.SINE_TIDE -> {
                (-cos(PI * u)).toFloat()
            }
            WaveCurveStyle.ORGANIC_HILLS -> {
                // Multi-harmonic organic topography: every peak/trough stays expressive (0.64..1.0) without flattening
                val base = -cos(PI * u)
                val heightMod = 0.80 + 0.20 * cos(PI * u * 0.5 + 0.55)
                (base * heightMod).toFloat().coerceIn(-1f, 1f)
            }
            WaveCurveStyle.RIBBON_STEPS -> {
                // Double cubic-Hermite plateau shaping -> calm level shelves at nodes joined by silky S-curves
                val s = (-cos(PI * u)).toFloat()
                val g1 = 1.5f * s - 0.5f * s * s * s
                val g2 = 1.5f * g1 - 0.5f * g1 * g1 * g1
                g2.coerceIn(-1f, 1f)
            }
            WaveCurveStyle.PULSE_BEAT -> {
                // Sculpted rhythmic crests with lively zero crossings
                val s = (-cos(PI * u)).toFloat()
                val shaped = sign(s) * abs(s).pow(1.68f)
                val harmonic = -0.14f * sin(2.0 * PI * u).toFloat()
                (shaped * 0.92f + harmonic).coerceIn(-1f, 1f)
            }
            WaveCurveStyle.HORIZON_ARC -> {
                // Serene ultra-minimal horizon curve (paired events rise into arched celestial bridges)
                (-0.20 * cos(PI * u)).toFloat()
            }
        }
    }

    fun waveY(
        x: Float,
        startOffset: Float,
        halfWaveLength: Float,
        centerY: Float,
        amplitude: Float,
        style: WaveCurveStyle = WaveCurveStyle.SINE_TIDE
    ): Float {
        if (halfWaveLength <= 0.001f) return centerY
        val u = ((x - startOffset) / halfWaveLength).toDouble()
        return centerY + amplitude * normalizedWaveFactor(u, style)
    }

    /**
     * Computes a smooth monotonic wave phase `u` so that in BOTH Peak-Trough AND Proportional
     * layouts, node `i` lands squarely at exact integer `u = i` (even = peak, odd = trough).
     * Because d/du(-cos(PI * u)) == 0 at every integer `i`, adjacent uneven intervals join C1-smoothly!
     */
    fun wavePhaseU(
        pos: Float,
        nodePositions: List<Float>,
        startOffset: Float,
        halfWaveLength: Float
    ): Double {
        if (halfWaveLength <= 0.001f) return 0.0
        if (nodePositions.size <= 1) {
            val anchor = nodePositions.firstOrNull() ?: startOffset
            return ((pos - anchor) / halfWaveLength).toDouble()
        }
        val first = nodePositions.first()
        if (pos <= first) {
            return ((pos - first) / halfWaveLength).toDouble()
        }
        val lastIdx = nodePositions.lastIndex
        val last = nodePositions[lastIdx]
        if (pos >= last) {
            return lastIdx.toDouble() + ((pos - last) / halfWaveLength).toDouble()
        }
        // Binary search interval nodePositions[lo] <= pos <= nodePositions[lo + 1]
        var lo = 0
        var hi = lastIdx
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (nodePositions[mid] <= pos) lo = mid else hi = mid
        }
        val span = (nodePositions[hi] - nodePositions[lo]).coerceAtLeast(1f)
        val frac = ((pos - nodePositions[lo]) / span).coerceIn(0f, 1f)
        return lo.toDouble() + frac.toDouble()
    }

    /**
     * Smoothly morphs between [fromStyle] and [toStyle] for a precomputed phase [u].
     */
    fun morphedWaveYForPhase(
        u: Double,
        centerY: Float,
        amplitude: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        progress: Float
    ): Float {
        if (fromStyle == toStyle || progress >= 0.999f) {
            return centerY + amplitude * normalizedWaveFactor(u, toStyle)
        }
        val yFrom = centerY + amplitude * normalizedWaveFactor(u, fromStyle)
        val yTo = centerY + amplitude * normalizedWaveFactor(u, toStyle)
        return yFrom + (yTo - yFrom) * progress.coerceIn(0f, 1f)
    }

    /**
     * Smoothly morphs between [fromStyle] and [toStyle] for live animated style transitions.
     */
    fun morphedWaveY(
        x: Float,
        startOffset: Float,
        halfWaveLength: Float,
        centerY: Float,
        amplitude: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        progress: Float
    ): Float {
        if (halfWaveLength <= 0.001f) return centerY
        val u = ((x - startOffset) / halfWaveLength).toDouble()
        return morphedWaveYForPhase(u, centerY, amplitude, fromStyle, toStyle, progress)
    }

    fun buildLayout(
        tasks: List<TaskWithDetails>,
        nowMillis: Long,
        layoutMode: TimelineLayoutMode,
        timeScale: TimeScale,
        selectedCategoryId: Long?,
        isolateCategory: Boolean,
        showCompleted: Boolean,
        focusedTaskId: Long? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WaveTimelineLayout {
        val visibleTasks = tasks.filter { item ->
            val passCompleted = showCompleted || !item.task.isCompleted
            val passCategory = !isolateCategory ||
                selectedCategoryId == null ||
                item.task.categoryId == selectedCategoryId
            passCompleted && passCategory
        }

        val rawNodes = buildList {
            for (item in visibleTasks) {
                val start = item.task.startTimeMillis
                val deadline = item.task.deadlineMillis
                val isPaired = start != null && deadline != null
                val matchesCategory = selectedCategoryId == null || item.task.categoryId == selectedCategoryId
                val matchesFocus = focusedTaskId == null || item.task.id == focusedTaskId
                val isDimmed = !matchesCategory || !matchesFocus

                if (start != null) {
                    add(
                        RawNode(
                            taskWithDetails = item,
                            nodeType = TimelineNodeType.START,
                            timestampMillis = start,
                            isPaired = isPaired,
                            isDimmed = isDimmed
                        )
                    )
                }
                if (deadline != null) {
                    add(
                        RawNode(
                            taskWithDetails = item,
                            nodeType = TimelineNodeType.DEADLINE,
                            timestampMillis = deadline,
                            isPaired = isPaired,
                            isDimmed = isDimmed
                        )
                    )
                }
            }
        }.sortedWith(
            compareBy<RawNode>(
                { it.timestampMillis },
                { if (it.nodeType == TimelineNodeType.START) 0 else 1 },
                { it.taskWithDetails.task.id }
            )
        )

        val halfWaveLength = when (layoutMode) {
            TimelineLayoutMode.PEAK_TROUGH -> PEAK_TROUGH_HALF_WAVE_DP
            TimelineLayoutMode.PROPORTIONAL -> PROPORTIONAL_HALF_WAVE_DP
        }

        if (rawNodes.isEmpty()) {
            return WaveTimelineLayout(
                nodes = emptyList(),
                spanArcs = emptyList(),
                dayMarkers = listOf(
                    DayMarkerLayout(
                        xDp = DEFAULT_START_OFFSET_DP,
                        label = UrgencyCalculator.formatDayBadge(
                            Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate(),
                            Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
                        ),
                        isToday = true
                    )
                ),
                nowXDp = DEFAULT_START_OFFSET_DP,
                totalWidthDp = DEFAULT_START_OFFSET_DP + halfWaveLength * 3f + DEFAULT_END_PADDING_DP,
                startOffsetDp = DEFAULT_START_OFFSET_DP,
                halfWaveLengthDp = halfWaveLength,
                layoutMode = layoutMode
            )
        }

        val positionedNodes = when (layoutMode) {
            TimelineLayoutMode.PEAK_TROUGH -> positionPeakTrough(rawNodes, nowMillis, halfWaveLength)
            TimelineLayoutMode.PROPORTIONAL -> positionProportional(rawNodes, nowMillis, timeScale)
        }

        val nowXDp = computeNowX(
            positionedNodes = positionedNodes,
            nowMillis = nowMillis,
            halfWaveLength = halfWaveLength,
            layoutMode = layoutMode,
            timeScale = timeScale
        )

        val spanArcs = buildSpanArcs(positionedNodes, nowMillis)
        val dayMarkers = buildDayMarkers(positionedNodes, nowMillis, zoneId)
        val lastNodeX = positionedNodes.maxOf { it.xDp }
        val totalWidthDp = max(lastNodeX, nowXDp) + DEFAULT_END_PADDING_DP

        return WaveTimelineLayout(
            nodes = positionedNodes,
            spanArcs = spanArcs,
            dayMarkers = dayMarkers,
            nowXDp = nowXDp,
            totalWidthDp = max(totalWidthDp, 720f),
            startOffsetDp = DEFAULT_START_OFFSET_DP,
            halfWaveLengthDp = halfWaveLength,
            layoutMode = layoutMode
        )
    }

    private fun positionPeakTrough(
        rawNodes: List<RawNode>,
        nowMillis: Long,
        halfWaveLength: Float
    ): List<WaveNodeLayout> {
        return rawNodes.mapIndexed { index, raw ->
            val xDp = DEFAULT_START_OFFSET_DP + index * halfWaveLength
            val wavePos = if (index % 2 == 0) WavePosition.PEAK else WavePosition.TROUGH
            WaveNodeLayout(
                nodeKey = "${raw.taskWithDetails.task.id}_${raw.nodeType.name}",
                taskWithDetails = raw.taskWithDetails,
                nodeType = raw.nodeType,
                timestampMillis = raw.timestampMillis,
                xDp = xDp,
                wavePosition = wavePos,
                isPaired = raw.isPaired,
                isDimmed = raw.isDimmed,
                slotIndex = index,
                urgency = UrgencyCalculator.evaluateNodeUrgency(
                    task = raw.taskWithDetails.task,
                    nodeType = raw.nodeType,
                    nowMillis = nowMillis
                )
            )
        }
    }

    private fun positionProportional(
        rawNodes: List<RawNode>,
        nowMillis: Long,
        timeScale: TimeScale
    ): List<WaveNodeLayout> {
        val result = ArrayList<WaveNodeLayout>(rawNodes.size)
        var previousX = DEFAULT_START_OFFSET_DP
        var previousTime = rawNodes.first().timestampMillis

        rawNodes.forEachIndexed { index, raw ->
            val adjustedX = if (index == 0) {
                DEFAULT_START_OFFSET_DP
            } else {
                val deltaHours = (raw.timestampMillis - previousTime).toDouble() / 3_600_000.0
                val rawDeltaX = (deltaHours * timeScale.pixelsPerHourDp).toFloat()
                // Clamp huge multi-week empty gaps so users never swipe across thousands of blank pixels
                val clampedDelta = rawDeltaX.coerceIn(
                    MIN_PROPORTIONAL_ADJACENT_GAP_DP,
                    MAX_PROPORTIONAL_ADJACENT_GAP_DP
                )
                previousX + clampedDelta
            }
            previousX = adjustedX
            previousTime = raw.timestampMillis

            val wavePos = if (index % 2 == 0) WavePosition.PEAK else WavePosition.TROUGH
            result.add(
                WaveNodeLayout(
                    nodeKey = "${raw.taskWithDetails.task.id}_${raw.nodeType.name}",
                    taskWithDetails = raw.taskWithDetails,
                    nodeType = raw.nodeType,
                    timestampMillis = raw.timestampMillis,
                    xDp = adjustedX,
                    wavePosition = wavePos,
                    isPaired = raw.isPaired,
                    isDimmed = raw.isDimmed,
                    slotIndex = index,
                    urgency = UrgencyCalculator.evaluateNodeUrgency(
                        task = raw.taskWithDetails.task,
                        nodeType = raw.nodeType,
                        nowMillis = nowMillis
                    )
                )
            )
        }
        return result
    }

    private fun computeNowX(
        positionedNodes: List<WaveNodeLayout>,
        nowMillis: Long,
        halfWaveLength: Float,
        layoutMode: TimelineLayoutMode,
        timeScale: TimeScale
    ): Float {
        if (positionedNodes.isEmpty()) return DEFAULT_START_OFFSET_DP

        val first = positionedNodes.first()
        val last = positionedNodes.last()

        if (nowMillis <= first.timestampMillis) {
            return when (layoutMode) {
                TimelineLayoutMode.PEAK_TROUGH ->
                    (first.xDp - halfWaveLength * 0.55f).coerceAtLeast(52f)
                TimelineLayoutMode.PROPORTIONAL -> {
                    val deltaHours = (first.timestampMillis - nowMillis).toDouble() / 3_600_000.0
                    (first.xDp - (deltaHours * timeScale.pixelsPerHourDp).toFloat())
                        .coerceAtLeast(52f)
                }
            }
        }

        if (nowMillis >= last.timestampMillis) {
            return when (layoutMode) {
                TimelineLayoutMode.PEAK_TROUGH -> last.xDp + halfWaveLength * 0.55f
                TimelineLayoutMode.PROPORTIONAL -> {
                    val deltaHours = (nowMillis - last.timestampMillis).toDouble() / 3_600_000.0
                    val extra = (deltaHours * timeScale.pixelsPerHourDp).toFloat()
                        .coerceIn(40f, halfWaveLength * 1.4f)
                    last.xDp + extra
                }
            }
        }

        for (i in 0 until positionedNodes.lastIndex) {
            val left = positionedNodes[i]
            val right = positionedNodes[i + 1]
            if (nowMillis in left.timestampMillis..right.timestampMillis) {
                val span = (right.timestampMillis - left.timestampMillis).coerceAtLeast(1L)
                val fraction = ((nowMillis - left.timestampMillis).toFloat() / span.toFloat())
                    .coerceIn(0.20f, 0.80f)
                return left.xDp + fraction * (right.xDp - left.xDp)
            }
        }

        return first.xDp
    }

    private fun buildSpanArcs(
        positionedNodes: List<WaveNodeLayout>,
        nowMillis: Long
    ): List<WaveSpanArcLayout> {
        val grouped = positionedNodes.groupBy { it.taskWithDetails.task.id }
        val unsortedSpans = mutableListOf<WaveSpanArcLayout>()

        for ((taskId, nodes) in grouped) {
            val startNode = nodes.firstOrNull { it.nodeType == TimelineNodeType.START }
            val deadlineNode = nodes.firstOrNull { it.nodeType == TimelineNodeType.DEADLINE }
            if (startNode != null && deadlineNode != null) {
                val task = startNode.taskWithDetails.task
                val startMillis = task.startTimeMillis ?: continue
                val deadlineMillis = task.deadlineMillis ?: continue
                val inProgress = !task.isCompleted && nowMillis in startMillis..deadlineMillis
                val progress = UrgencyCalculator.computeSpanProgress(
                    startMillis = startMillis,
                    deadlineMillis = deadlineMillis,
                    nowMillis = nowMillis,
                    isCompleted = task.isCompleted
                )

                val durationMs = (deadlineMillis - startMillis).coerceAtLeast(0L)
                val slotDist = kotlin.math.abs(deadlineNode.slotIndex - startNode.slotIndex)
                val isLongSpan = durationMs >= LONG_SPAN_DURATION_MS ||
                    (durationMs >= LONG_SPAN_SECONDARY_DURATION_MS && slotDist >= LONG_SPAN_MIN_SLOT_DISTANCE)

                unsortedSpans.add(
                    WaveSpanArcLayout(
                        taskId = taskId,
                        taskWithDetails = startNode.taskWithDetails,
                        startXDp = minOf(startNode.xDp, deadlineNode.xDp),
                        endXDp = maxOf(startNode.xDp, deadlineNode.xDp),
                        categoryColorHex = startNode.taskWithDetails.category?.colorHex
                            ?: DEFAULT_FALLBACK_CATEGORY_COLOR,
                        laneIndex = 0,
                        isInProgress = inProgress,
                        progressFraction = progress,
                        isDimmed = startNode.isDimmed && deadlineNode.isDimmed,
                        isCompleted = task.isCompleted,
                        isLongSpan = isLongSpan,
                        slotDistance = slotDist
                    )
                )
            }
        }

        // Assign 2-sided non-crossing nesting tracks to regular spans:
        //   - Even laneIndex (0, 2, 4...) = UPPER SKY, track = laneIndex / 2
        //   - Odd  laneIndex (1, 3, 5...) = LOWER SKY, track = laneIndex / 2
        // Sorting shortest spans first guarantees enclosing outer spans ALWAYS fly above inner spans (ZERO nested crossings),
        // while routing interleaving spans to opposite skies eliminates crossing intersections!
        val regularSpans = unsortedSpans.filter { !it.isLongSpan }
            .sortedWith(compareBy<WaveSpanArcLayout>({ it.endXDp - it.startXDp }, { it.startXDp }, { it.taskId }))
        val longSpans = unsortedSpans.filter { it.isLongSpan }
            .sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))

        fun interleaves(a: WaveSpanArcLayout, b: WaveSpanArcLayout): Boolean {
            return (a.startXDp < b.startXDp && b.startXDp < a.endXDp && a.endXDp < b.endXDp) ||
                (b.startXDp < a.startXDp && a.startXDp < b.endXDp && b.endXDp < a.endXDp)
        }

        fun overlapsHorizontally(a: WaveSpanArcLayout, b: WaveSpanArcLayout): Boolean {
            return a.startXDp < b.endXDp + 14f && b.startXDp < a.endXDp + 14f
        }

        val upperPlaced = mutableListOf<WaveSpanArcLayout>()
        val lowerPlaced = mutableListOf<WaveSpanArcLayout>()
        val assignedRegular = regularSpans.map { span ->
            val upperCrossings = upperPlaced.count { interleaves(it, span) }
            val lowerCrossings = lowerPlaced.count { interleaves(it, span) }
            val upperTrack = (upperPlaced.filter { overlapsHorizontally(it, span) }
                .maxOfOrNull { it.laneIndex / 2 } ?: -1) + 1
            val lowerTrack = (lowerPlaced.filter { overlapsHorizontally(it, span) }
                .maxOfOrNull { it.laneIndex / 2 } ?: -1) + 1

            val chooseUpper = when {
                upperCrossings != lowerCrossings -> upperCrossings < lowerCrossings
                upperTrack != lowerTrack -> upperTrack < lowerTrack
                else -> upperPlaced.size <= lowerPlaced.size
            }

            val laneIndex = if (chooseUpper) upperTrack * 2 else lowerTrack * 2 + 1
            val placed = span.copy(laneIndex = laneIndex)
            if (chooseUpper) upperPlaced.add(placed) else lowerPlaced.add(placed)
            placed
        }.sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))

        val assignedLong = longSpans.mapIndexed { idx, span ->
            span.copy(laneIndex = idx)
        }

        return assignedRegular + assignedLong
    }

    private fun buildDayMarkers(
        positionedNodes: List<WaveNodeLayout>,
        nowMillis: Long,
        zoneId: ZoneId
    ): List<DayMarkerLayout> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val markers = mutableListOf<DayMarkerLayout>()
        var lastDate: LocalDate? = null

        for (node in positionedNodes) {
            val nodeDate = Instant.ofEpochMilli(node.timestampMillis).atZone(zoneId).toLocalDate()
            if (nodeDate != lastDate) {
                markers.add(
                    DayMarkerLayout(
                        xDp = node.xDp,
                        label = UrgencyCalculator.formatDayBadge(nodeDate, today),
                        isToday = nodeDate == today
                    )
                )
                lastDate = nodeDate
            }
        }
        return markers
    }
}
