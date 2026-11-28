package com.waveline.timeline.domain.layout

import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.DayMarkerLayout
import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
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
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

object WaveLayoutEngine {
    const val DEFAULT_START_OFFSET_DP = 136f
    const val DEFAULT_END_PADDING_DP = 176f
    const val PEAK_TROUGH_HALF_WAVE_DP = 156f
    const val SIMULTANEOUS_PEAK_TROUGH_GAP_DP = 228f
    const val PROPORTIONAL_HALF_WAVE_DP = 152f
    private const val MIN_PROPORTIONAL_ADJACENT_GAP_DP = 120f
    private const val MIN_SIMULTANEOUS_PROPORTIONAL_GAP_DP = 224f
    private const val MAX_PROPORTIONAL_ADJACENT_GAP_DP = 380f
    private const val LONG_SPAN_DURATION_MS = 72L * 3_600_000L // 3 days+
    private const val LONG_SPAN_SECONDARY_DURATION_MS = 24L * 3_600_000L // 1 day+ if spanning 6+ columns
    private const val LONG_SPAN_MIN_SLOT_DISTANCE = 6
    private const val MINUTE_BUCKET_MS = 60_000L
    private const val DEFAULT_FALLBACK_CATEGORY_COLOR = 0xFF38BDF8L

    private data class RawNode(
        val taskWithDetails: TaskWithDetails,
        val nodeType: TimelineNodeType,
        val timestampMillis: Long,
        val isPaired: Boolean,
        val isDimmed: Boolean
    )

    private data class PositionedResult(
        val nodes: List<WaveNodeLayout>,
        val columns: List<TimeColumnLayout>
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
                // C1-smooth rolling organic hills: exact horizontal tangent (dy/du == 0) at EVERY
                // integer column u = k so unequal proportional/simultaneous gaps join with ZERO kinks!
                val k = floor(u).toInt()
                val tau = (u - k).coerceIn(0.0, 1.0)
                val h0 = (if (k % 2 == 0) -1.0 else 1.0) * (0.80 + 0.20 * cos(PI * k * 0.5 + 0.55))
                val h1 = (if ((k + 1) % 2 == 0) -1.0 else 1.0) * (0.80 + 0.20 * cos(PI * (k + 1) * 0.5 + 0.55))
                val ease = 0.5 - 0.5 * cos(PI * tau)
                (h0 + (h1 - h0) * ease).toFloat().coerceIn(-1f, 1f)
            }
            WaveCurveStyle.RIBBON_STEPS -> {
                // Silky flowing ribbon terrace with zero endpoint slope and gentle fluid inflection
                val s = (-cos(PI * u)).toFloat()
                val g1 = 1.5f * s - 0.5f * s * s * s
                val g2 = 1.5f * g1 - 0.5f * g1 * g1 * g1
                (0.62f * g1 + 0.38f * g2).coerceIn(-1f, 1f)
            }
            WaveCurveStyle.PULSE_BEAT -> {
                val s = (-cos(PI * u)).toFloat()
                val shaped = sign(s) * abs(s).pow(1.48f)
                val sinPi = sin(PI * u).toFloat()
                // Modulated by sin^2(PI*u) so derivative is strictly 0 at every node column (zero kinks!)
                val harmonic = -0.15f * sin(2.0 * PI * u).toFloat() * sinPi * sinPi
                (shaped * 0.94f + harmonic).coerceIn(-1f, 1f)
            }
            WaveCurveStyle.HORIZON_ARC -> {
                // Serene ultra-minimal horizon curve so concentric Star Bridges command the stage
                (-0.16 * cos(PI * u)).toFloat()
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
     * Computes a smooth monotonic wave phase `u` so that every distinct TimeColumn `i`
     * lands squarely at exact integer `u = i` (even = peak, odd = trough) in BOTH Peak-Trough
     * AND Proportional layouts. Adjacent uneven intervals join C1-smoothly because
     * d/du(-cos(PI * u)) == 0 at every integer `i`.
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
                layoutMode = layoutMode,
                timeColumns = emptyList()
            )
        }

        val positioned = positionColumns(
            rawNodes = rawNodes,
            nowMillis = nowMillis,
            layoutMode = layoutMode,
            halfWaveLength = halfWaveLength,
            timeScale = timeScale,
            focusedTaskId = focusedTaskId
        )

        val nowXDp = computeNowX(
            columns = positioned.columns,
            nowMillis = nowMillis,
            halfWaveLength = halfWaveLength,
            layoutMode = layoutMode,
            timeScale = timeScale
        )

        val spanArcs = buildSpanArcs(positioned.nodes, nowMillis, focusedTaskId)
        val dayMarkers = buildDayMarkers(positioned.columns, nowMillis, zoneId)
        val lastNodeX = positioned.columns.maxOf { it.xDp }
        val totalWidthDp = max(lastNodeX, nowXDp) + DEFAULT_END_PADDING_DP

        return WaveTimelineLayout(
            nodes = positioned.nodes,
            spanArcs = spanArcs,
            dayMarkers = dayMarkers,
            nowXDp = nowXDp,
            totalWidthDp = max(totalWidthDp, 720f),
            startOffsetDp = DEFAULT_START_OFFSET_DP,
            halfWaveLengthDp = halfWaveLength,
            layoutMode = layoutMode,
            timeColumns = positioned.columns
        )
    }

    /**
     * Groups events sharing the exact same minute into unified simultaneous [TimeColumnLayout]s
     * so simultaneous timestamps sit at the EXACT same `xDp` instead of artificially one-before-another!
     * Automatically widens spacing beside multi-node columns so Upper & Lower deck cards never collide.
     */
    private fun positionColumns(
        rawNodes: List<RawNode>,
        nowMillis: Long,
        layoutMode: TimelineLayoutMode,
        halfWaveLength: Float,
        timeScale: TimeScale,
        focusedTaskId: Long?
    ): PositionedResult {
        // Group chronologically by minute bucket (UI displays HH:mm)
        val groupedBuckets = LinkedHashMap<Long, MutableList<RawNode>>()
        for (raw in rawNodes) {
            val bucket = Math.floorDiv(raw.timestampMillis, MINUTE_BUCKET_MS)
            groupedBuckets.getOrPut(bucket) { mutableListOf() }.add(raw)
        }

        val bucketList = groupedBuckets.values.toList()
        val allNodes = ArrayList<WaveNodeLayout>(rawNodes.size)
        val columns = ArrayList<TimeColumnLayout>(bucketList.size)

        var currentX = DEFAULT_START_OFFSET_DP
        var prevTimestamp = bucketList.first().first().timestampMillis
        var runningSlot = 0

        bucketList.forEachIndexed { colIdx, rawGroup ->
            if (colIdx > 0) {
                val currTimestamp = rawGroup.first().timestampMillis
                val eitherMulti = bucketList[colIdx - 1].size >= 2 || rawGroup.size >= 2
                val deltaX = when (layoutMode) {
                    TimelineLayoutMode.PEAK_TROUGH -> {
                        if (eitherMulti) SIMULTANEOUS_PEAK_TROUGH_GAP_DP else halfWaveLength
                    }
                    TimelineLayoutMode.PROPORTIONAL -> {
                        val deltaHours = (currTimestamp - prevTimestamp).toDouble() / 3_600_000.0
                        val rawDelta = (deltaHours * timeScale.pixelsPerHourDp).toFloat()
                        val minGap = if (eitherMulti) {
                            MIN_SIMULTANEOUS_PROPORTIONAL_GAP_DP
                        } else {
                            MIN_PROPORTIONAL_ADJACENT_GAP_DP
                        }
                        rawDelta.coerceIn(minGap, MAX_PROPORTIONAL_ADJACENT_GAP_DP)
                    }
                }
                currentX += deltaX
                prevTimestamp = currTimestamp
            }

            val groupSize = rawGroup.size
            // Inside a simultaneous group, prioritize focused -> non-dimmed -> active -> urgent -> START -> id
            val orderedGroup = if (groupSize == 1) {
                rawGroup
            } else {
                rawGroup.sortedWith(
                    compareBy<RawNode>(
                        { if (it.taskWithDetails.task.id == focusedTaskId) 0 else 1 },
                        { if (!it.isDimmed) 0 else 1 },
                        { if (!it.taskWithDetails.task.isCompleted) 0 else 1 },
                        {
                            urgencyPriority(
                                UrgencyCalculator.evaluateNodeUrgency(
                                    it.taskWithDetails.task,
                                    it.nodeType,
                                    nowMillis
                                )
                            )
                        },
                        { if (it.nodeType == TimelineNodeType.START) 0 else 1 },
                        { it.taskWithDetails.task.id }
                    )
                )
            }

            val peakCount = if (groupSize == 1) {
                if (colIdx % 2 == 0) 1 else 0
            } else {
                (groupSize + 1) / 2
            }
            val troughCount = if (groupSize == 1) {
                if (colIdx % 2 == 0) 0 else 1
            } else {
                groupSize / 2
            }

            val colNodes = ArrayList<WaveNodeLayout>(groupSize)
            orderedGroup.forEachIndexed { simIdx, raw ->
                val wavePos = if (groupSize == 1) {
                    if (colIdx % 2 == 0) WavePosition.PEAK else WavePosition.TROUGH
                } else {
                    if (simIdx % 2 == 0) WavePosition.PEAK else WavePosition.TROUGH
                }
                val deckRank = if (groupSize == 1) 0 else simIdx / 2
                val sameDeckCount = if (wavePos == WavePosition.PEAK) peakCount else troughCount

                val node = WaveNodeLayout(
                    nodeKey = "${raw.taskWithDetails.task.id}_${raw.nodeType.name}",
                    taskWithDetails = raw.taskWithDetails,
                    nodeType = raw.nodeType,
                    timestampMillis = raw.timestampMillis,
                    xDp = currentX,
                    wavePosition = wavePos,
                    isPaired = raw.isPaired,
                    isDimmed = raw.isDimmed,
                    slotIndex = runningSlot++,
                    urgency = UrgencyCalculator.evaluateNodeUrgency(
                        task = raw.taskWithDetails.task,
                        nodeType = raw.nodeType,
                        nowMillis = nowMillis
                    ),
                    columnIndex = colIdx,
                    simultaneousGroupSize = groupSize,
                    simultaneousIndex = simIdx,
                    deckRank = deckRank,
                    sameDeckSimultaneousCount = sameDeckCount
                )
                colNodes.add(node)
                allNodes.add(node)
            }

            columns.add(
                TimeColumnLayout(
                    columnIndex = colIdx,
                    timestampMillis = orderedGroup.first().timestampMillis,
                    xDp = currentX,
                    nodes = colNodes
                )
            )
        }

        return PositionedResult(nodes = allNodes, columns = columns)
    }

    private fun urgencyPriority(urgency: TaskUrgency): Int = when (urgency) {
        TaskUrgency.OVERDUE -> 0
        TaskUrgency.CRITICAL -> 1
        TaskUrgency.IN_PROGRESS -> 2
        TaskUrgency.SOON -> 3
        TaskUrgency.UPCOMING -> 4
        TaskUrgency.COMPLETED -> 5
    }

    private fun computeNowX(
        columns: List<TimeColumnLayout>,
        nowMillis: Long,
        halfWaveLength: Float,
        layoutMode: TimelineLayoutMode,
        timeScale: TimeScale
    ): Float {
        if (columns.isEmpty()) return DEFAULT_START_OFFSET_DP

        val first = columns.first()
        val last = columns.last()
        val nowBucket = Math.floorDiv(nowMillis, MINUTE_BUCKET_MS)
        val firstBucket = Math.floorDiv(first.timestampMillis, MINUTE_BUCKET_MS)
        val lastBucket = Math.floorDiv(last.timestampMillis, MINUTE_BUCKET_MS)

        if (nowBucket < firstBucket) {
            return when (layoutMode) {
                TimelineLayoutMode.PEAK_TROUGH ->
                    (first.xDp - halfWaveLength * 0.52f).coerceAtLeast(52f)
                TimelineLayoutMode.PROPORTIONAL -> {
                    val deltaHours = (first.timestampMillis - nowMillis).toDouble() / 3_600_000.0
                    (first.xDp - (deltaHours * timeScale.pixelsPerHourDp).toFloat())
                        .coerceAtLeast(52f)
                }
            }
        }

        if (nowBucket > lastBucket) {
            return when (layoutMode) {
                TimelineLayoutMode.PEAK_TROUGH -> last.xDp + halfWaveLength * 0.52f
                TimelineLayoutMode.PROPORTIONAL -> {
                    val deltaHours = (nowMillis - last.timestampMillis).toDouble() / 3_600_000.0
                    val extra = (deltaHours * timeScale.pixelsPerHourDp).toFloat()
                        .coerceIn(38f, halfWaveLength * 1.35f)
                    last.xDp + extra
                }
            }
        }

        // Exact minute match with a column (including simultaneous columns!) -> tuck cleanly just past the node jewel
        for (i in columns.indices) {
            val col = columns[i]
            if (Math.floorDiv(col.timestampMillis, MINUTE_BUCKET_MS) == nowBucket) {
                val nextX = columns.getOrNull(i + 1)?.xDp
                val maxStep = if (nextX != null) (nextX - col.xDp) * 0.24f else halfWaveLength * 0.26f
                return col.xDp + maxStep.coerceIn(18f, 34f)
            }
        }

        for (i in 0 until columns.lastIndex) {
            val left = columns[i]
            val right = columns[i + 1]
            if (nowMillis in left.timestampMillis..right.timestampMillis) {
                val span = (right.timestampMillis - left.timestampMillis).coerceAtLeast(1L)
                val fraction = ((nowMillis - left.timestampMillis).toFloat() / span.toFloat())
                    .coerceIn(0.18f, 0.82f)
                return left.xDp + fraction * (right.xDp - left.xDp)
            }
        }

        return first.xDp
    }

    private fun buildSpanArcs(
        positionedNodes: List<WaveNodeLayout>,
        nowMillis: Long,
        focusedTaskId: Long? = null
    ): List<WaveSpanArcLayout> {
        val grouped = positionedNodes.groupBy { it.taskWithDetails.task.id }
        val unsortedSpans = mutableListOf<WaveSpanArcLayout>()
        val preferredSides = HashMap<Long, BridgeSide>()

        for ((taskId, nodes) in grouped) {
            val startNode = nodes.firstOrNull { it.nodeType == TimelineNodeType.START }
            val deadlineNode = nodes.firstOrNull { it.nodeType == TimelineNodeType.DEADLINE }
            if (startNode != null && deadlineNode != null) {
                // Degenerate zero-span (same minute start & deadline) -> no connecting bridge needed
                if (abs(deadlineNode.xDp - startNode.xDp) < 1f) continue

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
                val colDist = abs(deadlineNode.columnIndex - startNode.columnIndex)
                val isLongSpan = durationMs >= LONG_SPAN_DURATION_MS ||
                    (durationMs >= LONG_SPAN_SECONDARY_DURATION_MS && colDist >= LONG_SPAN_MIN_SLOT_DISTANCE)

                // If start or deadline sits inside a simultaneous twin/cluster column, prefer its own deck side
                // so twin simultaneous tasks launch cleanly in opposite directions (upper vs lower) without crossing!
                when {
                    startNode.simultaneousGroupSize >= 2 -> {
                        preferredSides[taskId] = if (startNode.wavePosition == WavePosition.PEAK) {
                            BridgeSide.UPPER
                        } else {
                            BridgeSide.LOWER
                        }
                    }
                    deadlineNode.simultaneousGroupSize >= 2 -> {
                        preferredSides[taskId] = if (deadlineNode.wavePosition == WavePosition.PEAK) {
                            BridgeSide.UPPER
                        } else {
                            BridgeSide.LOWER
                        }
                    }
                }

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
                        slotDistance = colDist,
                        startWavePosition = startNode.wavePosition,
                        endWavePosition = deadlineNode.wavePosition
                    )
                )
            }
        }

        // Prime mountain-wave lanes ONLY for short/medium spans, capped at 3 crisp visible parallel lanes (0, 1, 2)
        // assigned by task priority (focused -> in-progress -> imminent/upcoming -> expired -> completed) so 4th+
        // overlapping lower-priority tasks fold cleanly into the base spine instead of creating a 6-lane noodle wall!
        fun waveLanePriority(span: WaveSpanArcLayout): Int {
            val task = span.taskWithDetails.task
            val deadline = task.deadlineMillis
            val isExpired = !task.isCompleted && deadline != null && nowMillis > deadline
            return when {
                focusedTaskId != null && span.taskId == focusedTaskId -> 0
                span.isInProgress && !span.isCompleted -> 1
                !span.isCompleted && !isExpired -> 2
                !span.isCompleted && isExpired -> 3
                span.isCompleted -> 4
                else -> 5
            }
        }

        val regularSpans = unsortedSpans.filter { !it.isLongSpan }
            .sortedWith(
                compareBy<WaveSpanArcLayout>(
                    { waveLanePriority(it) },
                    { it.startXDp },
                    { it.endXDp },
                    { it.taskId }
                )
            )
        val longSpans = unsortedSpans.filter { it.isLongSpan }
            .sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))

        val maxVisibleWaveLanes = 3
        val laneIntervals = Array(maxVisibleWaveLanes) { mutableListOf<Pair<Float, Float>>() }
        val lanedRegular = regularSpans.map { span ->
            var assignedLane = -1
            for (lane in 0 until maxVisibleWaveLanes) {
                val collides = laneIntervals[lane].any { (s, e) ->
                    s < span.endXDp + 12f && span.startXDp < e + 12f
                }
                if (!collides) {
                    assignedLane = lane
                    laneIntervals[lane].add(span.startXDp to span.endXDp)
                    break
                }
            }
            if (assignedLane >= 0) {
                span.copy(laneIndex = assignedLane, isOverflowFolded = false)
            } else {
                // 4th+ overlapping lower-priority track folds softly onto center base spine
                span.copy(laneIndex = 0, isOverflowFolded = true)
            }
        }.sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))

        // Planar 2-Page Book Embedding + Bottom-Up Concentric Tiering -> eliminates Star Bridge crossings!
        val planarRegular = StarBridgeGeometry.assignPlanarSidesAndTiers(
            regularSpans = lanedRegular,
            preferredSides = preferredSides
        )

        val assignedLong = longSpans.mapIndexed { idx, span ->
            val prefSide = preferredSides[span.taskId]
                ?: if (span.startWavePosition == WavePosition.PEAK) BridgeSide.UPPER else BridgeSide.LOWER
            span.copy(laneIndex = idx, bridgeSide = prefSide)
        }

        return planarRegular + assignedLong
    }

    private fun buildDayMarkers(
        columns: List<TimeColumnLayout>,
        nowMillis: Long,
        zoneId: ZoneId
    ): List<DayMarkerLayout> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val markers = mutableListOf<DayMarkerLayout>()
        var lastDate: LocalDate? = null

        for (col in columns) {
            val colDate = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).toLocalDate()
            if (colDate != lastDate) {
                markers.add(
                    DayMarkerLayout(
                        xDp = col.xDp,
                        label = UrgencyCalculator.formatDayBadge(colDate, today),
                        isToday = colDate == today
                    )
                )
                lastDate = colDate
            }
        }
        return markers
    }
}
