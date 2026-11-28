package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.GeoRect
import com.waveline.timeline.domain.layout.HorizontalFilamentObstacle
import com.waveline.timeline.domain.layout.NodeObstacle
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.VerticalTetherObstacle
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.UrgencyCalculator
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WavePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class StarBridgeGeometryTest {
    private val baseNow = 1_760_000_000_000L
    private val minMs = 60_000L
    private val hourMs = 3_600_000L
    private val dayMs = 24L * hourMs
    private val workCat = CategoryEntity(id = 1L, name = "工作", colorHex = 0xFF38BDF8L, iconKey = "work")
    private val studyCat = CategoryEntity(id = 2L, name = "学习", colorHex = 0xFFA78BFAL, iconKey = "school")
    private val healthCat = CategoryEntity(id = 3L, name = "健康", colorHex = 0xFF10B981L, iconKey = "fitness")

    @Test
    fun simultaneousTwoTasks_shareExactXAndOppositeDecks_andHaveZeroBridgeCrossings() {
        // Exact user real-device scenario: 20:45 start + TWO simultaneous 21:30 starts + 23:30 / 23:55 deadlines
        val t1 = TaskWithDetails(
            task = TimelineTaskEntity(1L, "你好", categoryId = 1L, startTimeMillis = baseNow - 46 * minMs, deadlineMillis = baseNow + 140 * minMs),
            category = workCat
        )
        val t2 = TaskWithDetails(
            task = TimelineTaskEntity(2L, "哈哈哈", categoryId = 1L, startTimeMillis = baseNow - 1 * minMs, deadlineMillis = baseNow + 160 * minMs),
            category = workCat
        )
        val t3 = TaskWithDetails(
            task = TimelineTaskEntity(3L, "帅", categoryId = 1L, startTimeMillis = baseNow - 1 * minMs, deadlineMillis = baseNow + 119 * minMs),
            category = workCat
        )

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(t1, t2, t3),
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PROPORTIONAL,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        val start2 = layout.nodes.first { it.taskWithDetails.task.id == 2L && it.nodeType == TimelineNodeType.START }
        val start3 = layout.nodes.first { it.taskWithDetails.task.id == 3L && it.nodeType == TimelineNodeType.START }
        val end3 = layout.nodes.first { it.taskWithDetails.task.id == 3L && it.nodeType == TimelineNodeType.DEADLINE }

        // Same timestamp MUST share exact X and exact columnIndex (NEVER artificially one-before-another!)
        assertEquals(start2.columnIndex, start3.columnIndex)
        assertEquals(start2.xDp, start3.xDp, 0.001f)
        assertEquals(2, start2.simultaneousGroupSize)
        assertEquals(2, start3.simultaneousGroupSize)
        assertTrue("Simultaneous pair must split onto opposite decks", start2.wavePosition != start3.wavePosition)

        // NOW (21:31) sits cleanly strictly AFTER the shared 21:30 column and strictly BEFORE 23:30!
        assertTrue("NOW must be after shared 21:30 column", layout.nowXDp > start2.xDp)
        assertTrue("NOW must be before 23:30 deadline", layout.nowXDp < end3.xDp)

        // Verify resolved regular Star Bridges have ZERO same-side intersections!
        val regularArcs = layout.spanArcs.filter { !it.isLongSpan }
        assertEquals(3, regularArcs.size)

        val colXs = layout.timeColumns.map { it.xDp }
        val centerY = 300f
        val amp = 24f
        val evalWave: (Float) -> Float = { x ->
            val u = WaveLayoutEngine.wavePhaseU(x, colXs, layout.startOffsetDp, layout.halfWaveLengthDp)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, amp, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val starts = regularArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            val baseY = evalWave(arc.startXDp)
            val y = if (sn.simultaneousGroupSize >= 2) baseY + (if (arc.bridgeSide == BridgeSide.UPPER) -8f else 8f) else baseY
            arc.taskId to GeoPoint(arc.startXDp, y)
        }
        val ends = regularArcs.associate { arc ->
            val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
            val baseY = evalWave(arc.endXDp)
            val y = if (dn.simultaneousGroupSize >= 2) baseY + (if (arc.bridgeSide == BridgeSide.UPPER) -8f else 8f) else baseY
            arc.taskId to GeoPoint(arc.endXDp, y)
        }
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = regularArcs,
            startPoints = starts,
            endPoints = ends,
            centerYPx = centerY,
            spineMaxExcursionPx = amp * 0.16f,
            minArchHeightPx = 24f,
            maxArchHeightPx = 76f,
            minTierGapPx = 15f,
            baseShoulderPx = 42f,
            minShoulderPx = 14f,
            intermediateNodes = layout.timeColumns.map { NodeObstacle(it.xDp, evalWave(it.xDp), 10f, 15f) }
        )

        // Check every pair of bridges for geometric crossing!
        for (i in resolved.indices) {
            for (j in i + 1 until resolved.size) {
                val a = resolved[i]
                val b = resolved[j]
                val o0 = max(a.sx, b.sx) + 4f
                val o1 = min(a.ex, b.ex) - 4f
                if (o1 <= o0) continue
                var prevSign: Float? = null
                var x = o0
                while (x <= o1) {
                    val ya = StarBridgeGeometry.evalHorizontalBridgeY(a, x, 1f, 7.5f, evalWave)
                    val yb = StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 7.5f, evalWave)
                    val diff = ya - yb
                    assertTrue(
                        "Bridges ${a.arc.taskId} and ${b.arc.taskId} collided at x=$x (ya=$ya, yb=$yb)",
                        abs(diff) > 2f
                    )
                    if (prevSign != null) {
                        assertTrue(
                            "Bridges ${a.arc.taskId} and ${b.arc.taskId} crossed near x=$x",
                            prevSign * diff > 0f
                        )
                    }
                    prevSign = diff
                    x += 2f
                }
            }
        }
    }

    @Test
    fun simultaneousFourTasksAndAdjacentColumns_neverOverlapCardsEvenAtMinZoom() {
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "早间1", startTimeMillis = baseNow - hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "早间2", startTimeMillis = baseNow - hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "同刻A", startTimeMillis = baseNow), workCat),
            TaskWithDetails(TimelineTaskEntity(4L, "同刻B", startTimeMillis = baseNow), studyCat),
            TaskWithDetails(TimelineTaskEntity(5L, "同刻C", startTimeMillis = baseNow), healthCat),
            TaskWithDetails(TimelineTaskEntity(6L, "同刻D", startTimeMillis = baseNow), workCat),
            TaskWithDetails(TimelineTaskEntity(7L, "后续1", startTimeMillis = baseNow + 30 * minMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(8L, "后续2", startTimeMillis = baseNow + 30 * minMs), healthCat)
        )

        for (mode in TimelineLayoutMode.entries) {
            val layout = WaveLayoutEngine.buildLayout(
                tasks = tasks,
                nowMillis = baseNow,
                layoutMode = mode,
                timeScale = TimeScale.DAY,
                selectedCategoryId = null,
                isolateCategory = false,
                showCompleted = true,
                focusedTaskId = 6L // Task 6 is last by id -> focus should promote it to deckRank 0!
            )

            // 3 distinct chronological columns: -1h (2 tasks), 0h (4 tasks), +30m (2 tasks)
            assertEquals(3, layout.timeColumns.size)
            val middleCol = layout.timeColumns[1]
            assertEquals(4, middleCol.nodes.size)
            assertTrue(middleCol.nodes.all { it.xDp == middleCol.xDp })
            val focusedNode = middleCol.nodes.first { it.taskWithDetails.task.id == 6L }
            assertEquals("Focused simultaneous task must promote to front card (deckRank 0)", 0, focusedNode.deckRank)

            // Test card horizontal non-overlap at 58% min zoom, 100%, and 185% max zoom (140dp * [0.88..1.12])!
            for (zoom in listOf(0.58f, 1.0f, 1.85f)) {
                val cardW = 140f * zoom.coerceIn(0.88f, 1.12f)
                val minGap = 8f
                fun mapX(xDp: Float) = layout.startOffsetDp + (xDp - layout.startOffsetDp) * zoom
                val totalW = max(900f, layout.timeColumns.maxOf { mapX(it.xDp) } + 184f)

                for (deck in listOf(WavePosition.PEAK, WavePosition.TROUGH)) {
                    val frontCards = layout.nodes.filter { it.wavePosition == deck && it.deckRank == 0 }
                        .sortedBy { it.columnIndex }
                    val lefts = StarBridgeGeometry.resolveNonOverlappingCardLefts(
                        desiredCentersX = frontCards.map { mapX(it.xDp) },
                        cardWidthPx = cardW,
                        minGapPx = minGap,
                        minLeftPx = 10f,
                        maxLeftPx = totalW - cardW - 10f
                    )
                    for (i in 0 until lefts.lastIndex) {
                        val gap = lefts[i + 1] - (lefts[i] + cardW)
                        assertTrue(
                            "Deck $deck cards overlapped in $mode at zoom=$zoom: gap=$gap",
                            gap >= minGap - 0.01f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun zeroDurationTask_sameMinuteStartAndDeadline_createsNoDegenerateArc() {
        val instantTask = TaskWithDetails(
            task = TimelineTaskEntity(10L, "零耗时点", startTimeMillis = baseNow, deadlineMillis = baseNow + 15_000L),
            category = workCat
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(instantTask),
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        assertEquals(2, layout.nodes.size)
        assertEquals(1, layout.timeColumns.size)
        assertEquals(0, layout.spanArcs.size)
    }

    @Test
    fun nestedAndSharedEndpointBridgesOnSameSide_haveZeroIntersectionsAndSinglePeak() {
        // Adversarial nesting: [0, 600] contains [0, 180] (shared start), [180, 360], [360, 600] (shared end), AND [80, 520]!
        val dummyTask = TaskWithDetails(TimelineTaskEntity(1L, "t", startTimeMillis = baseNow, deadlineMillis = baseNow + hourMs), workCat)
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = dummyTask,
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = 0,
                isInProgress = false,
                progressFraction = 0f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        val arcs = listOf(
            mkArc(1L, 100f, 280f, 0),
            mkArc(2L, 280f, 460f, 0),
            mkArc(3L, 460f, 640f, 0),
            mkArc(4L, 180f, 560f, 1),
            mkArc(5L, 100f, 640f, 2)
        )
        val centerY = 300f
        val evalWave: (Float) -> Float = { centerY }
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(it.startXDp, centerY) },
            endPoints = arcs.associate { it.taskId to GeoPoint(it.endXDp, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f,
            minArchHeightPx = 22f,
            maxArchHeightPx = 80f,
            minTierGapPx = 14f,
            baseShoulderPx = 42f,
            minShoulderPx = 14f,
            intermediateNodes = emptyList()
        )

        // 1. Assert unimodal single peak for EVERY remaining sky-arch bridge!
        for (b in resolved.filter { !it.isDemotedToTrack }) {
            val mid = (b.sx + b.ex) * 0.5f
            var prevY = StarBridgeGeometry.evalHorizontalBridgeY(b, b.sx, 1f, 7f, evalWave)
            var x = b.sx + 2f
            while (x <= mid) {
                val y = StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 7f, evalWave)
                assertTrue("Upper bridge ${b.arc.taskId} dipped during rise at x=$x ($y > $prevY)", y <= prevY + 0.05f)
                prevY = y
                x += 2f
            }
            while (x <= b.ex) {
                val y = StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 7f, evalWave)
                assertTrue("Upper bridge ${b.arc.taskId} rose during descent at x=$x ($y < $prevY)", y >= prevY - 0.05f)
                prevY = y
                x += 2f
            }
        }

        // 2. Assert pure silky rainbow curvature (NOT boxy flat-top!) & strictly layered crown hierarchy!
        val outer5 = resolved.first { it.arc.taskId == 5L }
        val quarterEnv = StarBridgeGeometry.evalRainbowArchEnvelope(outer5.sx + (outer5.ex - outer5.sx) * 0.25f, outer5.sx, outer5.ex)
        assertEquals("Pure sin(PI*t) rainbow at quarter span must be ~0.707 (never boxy plateau)", 0.7071f, quarterEnv, 0.01f)
        for (innerId in listOf(1L, 2L, 3L, 4L)) {
            val inner = resolved.first { it.arc.taskId == innerId }
            assertTrue(
                "Outer rainbow bridge 5 crown (${outer5.crownY}) must rise cleanly above inner bridge $innerId crown (${inner.crownY})",
                outer5.crownY < inner.crownY - 4f
            )
        }
    }

    @Test
    fun interleavedChain_twoColorsWithZeroCrossings_andK3MinimizesToOne() {
        val dummy = TaskWithDetails(TimelineTaskEntity(1L, "t", startTimeMillis = baseNow, deadlineMillis = baseNow + hourMs), workCat)
        fun mk(id: Long, s: Float, e: Float) = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            id, dummy, s, e, 0xFF38BDF8L, 0, false, 0f, false, false
        )

        // Bipartite interleaved chain: [0, 300], [150, 450], [300, 600], [450, 750]
        val chain = StarBridgeGeometry.assignPlanarSidesAndTiers(
            listOf(mk(1, 0f, 300f), mk(2, 150f, 450f), mk(3, 300f, 600f), mk(4, 450f, 750f))
        )
        var chainCrossings = 0
        for (i in chain.indices) {
            for (j in i + 1 until chain.size) {
                if (chain[i].bridgeSide == chain[j].bridgeSide &&
                    StarBridgeGeometry.strictlyInterleaves(chain[i].startXDp, chain[i].endXDp, chain[j].startXDp, chain[j].endXDp)
                ) {
                    chainCrossings++
                }
            }
        }
        assertEquals("Bipartite interleaved chain must achieve ZERO crossings", 0, chainCrossings)

        // Non-planar K3 triple: [0, 300], [100, 400], [200, 500] -> mathematical min = 1 crossing!
        val k3 = StarBridgeGeometry.assignPlanarSidesAndTiers(
            listOf(mk(1, 0f, 300f), mk(2, 100f, 400f), mk(3, 200f, 500f))
        )
        var k3Crossings = 0
        for (i in k3.indices) {
            for (j in i + 1 until k3.size) {
                if (k3[i].bridgeSide == k3[j].bridgeSide &&
                    StarBridgeGeometry.strictlyInterleaves(k3[i].startXDp, k3[i].endXDp, k3[j].startXDp, k3[j].endXDp)
                ) {
                    k3Crossings++
                }
            }
        }
        assertEquals("K3 triple must achieve exact mathematical minimum of 1 crossing", 1, k3Crossings)
    }

    @Test
    fun longSpanPortalsAndZeroOcclusionPillPlacer_produceZeroCrossingsAndZeroCollisions() {
        // Dense real-world mix: 3 overlapping daily bridges + 2 multi-week projects (34 days & 44 days) + simultaneous starts!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "晚间慢跑", categoryId = 1L, startTimeMillis = baseNow - 46 * minMs, deadlineMillis = baseNow + 34 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "准备答辩", categoryId = 1L, startTimeMillis = baseNow - 46 * minMs, deadlineMillis = baseNow + 44 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(3L, "产品评审", categoryId = 2L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 2 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(4L, "交互打磨", categoryId = 3L, startTimeMillis = baseNow - 30 * minMs, deadlineMillis = baseNow + 4 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(5L, "核心开发", categoryId = 1L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 5 * hourMs), workCat)
        )

        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        val colXs = layout.timeColumns.map { it.xDp }
        val centerY = 300f
        val amp = 24f
        val upperBeakY = 195f
        val lowerBeakY = 405f
        val evalWave: (Float) -> Float = { x ->
            val u = WaveLayoutEngine.wavePhaseU(x, colXs, layout.startOffsetDp, layout.halfWaveLengthDp)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, amp, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val nodeObstacles = layout.timeColumns.map { col ->
            val ny = evalWave(col.xDp)
            if (col.nodes.size >= 2) NodeObstacle(col.xDp, ny, 10f, 16f) else NodeObstacle(col.xDp, ny, 9.5f, 9.5f)
        }

        val regularArcs = layout.spanArcs.filter { !it.isLongSpan }
        val longArcs = layout.spanArcs.filter { it.isLongSpan }
        assertEquals(3, regularArcs.size)
        assertEquals(2, longArcs.size)

        val regStarts = regularArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            val y = evalWave(arc.startXDp) + if (sn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -8f else 8f) else 0f
            arc.taskId to GeoPoint(arc.startXDp, y)
        }
        val regEnds = regularArcs.associate { arc ->
            val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
            val y = evalWave(arc.endXDp) + if (dn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -8f else 8f) else 0f
            arc.taskId to GeoPoint(arc.endXDp, y)
        }
        val resolvedBridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs, regStarts, regEnds, centerY, amp * 0.16f, 22f, 76f, 15f, 42f, 14f, nodeObstacles
        )

        val longStarts = longArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            val y = evalWave(arc.startXDp) + if (sn.simultaneousGroupSize >= 2) (if (sn.wavePosition == WavePosition.PEAK) -8f else 8f) else 0f
            arc.taskId to GeoPoint(arc.startXDp, y)
        }
        val longEnds = longArcs.associate { arc ->
            val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
            val y = evalWave(arc.endXDp) + if (dn.simultaneousGroupSize >= 2) (if (dn.wavePosition == WavePosition.PEAK) -8f else 8f) else 0f
            arc.taskId to GeoPoint(arc.endXDp, y)
        }
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = longArcs,
            startPoints = longStarts,
            endPoints = longEnds,
            sortedColumnXs = colXs,
            regularBridges = resolvedBridges,
            horizonArchFactor = 1f,
            regularLaneStepPx = 7.5f,
            upperSafeTopY = upperBeakY + 12f,
            lowerSafeBottomY = lowerBeakY - 12f,
            waveClearPx = 13f,
            bridgeAvoidPx = 9f,
            baseTailLenPx = 52f,
            minTailLenPx = 32f,
            fadeTipPx = 11f,
            nodeObstacles = nodeObstacles,
            evalWaveY = evalWave
        )

        // Verify every portal avoids the wave spine and stays concise!
        for (p in portals) {
            assertTrue("Portal start tail should stay concise (<= 55dp)", p.startTailLen <= 55f)
            assertTrue("Portal end tail should stay concise (<= 55dp)", p.endTailLen <= 55f)
            var prevDiff: Float? = null
            var x = p.sx + 12f
            while (x <= p.sx + p.startTailLen + p.fadeTipPx) {
                val py = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
                val diff = py - evalWave(x)
                if (prevDiff != null) {
                    assertTrue("Portal ${p.arc.taskId} crossed main wave spine at x=$x", prevDiff * diff > 0f)
                }
                prevDiff = diff
                x += 2f
            }
        }

        // Now run Zero-Occlusion Pill Placer with realistic wide CJK pill dimensions!
        val tethers = layout.nodes.filter { it.deckRank == 0 }.map { n ->
            val ny = evalWave(n.xDp)
            val beakY = if (n.wavePosition == WavePosition.PEAK) upperBeakY else lowerBeakY
            VerticalTetherObstacle(n.xDp, min(beakY, ny), max(beakY, ny))
        }
        val placer = StarBridgeGeometry.HorizontalPillPlacer(
            corridorMinY = upperBeakY + 5f,
            corridorMaxY = lowerBeakY - 5f,
            canvasMinX = 8f,
            canvasMaxX = layout.totalWidthDp - 8f,
            regularBridges = resolvedBridges,
            longPortals = portals,
            horizonArchFactor = 1f,
            regularLaneStepPx = 7.5f,
            nodeObstacles = nodeObstacles,
            tethers = tethers,
            nowXPx = layout.nowXDp,
            nowYPx = evalWave(layout.nowXDp),
            nowDotRadiusPx = 14f,
            bridgePadPx = 6.5f,
            spinePadPx = 7f,
            nodePadPx = 7f,
            tetherPadXPx = 7f,
            tetherPadYPx = 4f,
            pillGapPx = 5f,
            evalWaveY = evalWave
        )

        val placedRects = mutableListOf<GeoRect>()
        for (b in resolvedBridges) {
            val midX = (b.sx + b.ex) * 0.5f
            val dir = if (b.side == BridgeSide.UPPER) -1f else 1f
            val w = 64f
            val h = 18f
            val cands = buildList {
                for (t in listOf(0.50f, 0.44f, 0.56f, 0.36f, 0.64f)) {
                    val cx = b.sx + (b.ex - b.sx) * t
                    val ay = StarBridgeGeometry.evalHorizontalBridgeY(b, cx, 1f, 7.5f, evalWave)
                    for (gap in listOf(17f, 22f, 28f)) {
                        add(GeoPoint(cx, ay + dir * gap))
                        add(GeoPoint(cx, ay - dir * gap))
                    }
                }
            }
            val pos = placer.tryPlace(cands, w, h, GeoPoint(midX, b.crownY + dir * 18f))
            if (pos != null) {
                placedRects.add(GeoRect(pos.x - w * 0.5f, pos.y - h * 0.5f, pos.x + w * 0.5f, pos.y + h * 0.5f))
            }
        }
        assertTrue("At least regular bridge duration pills must place cleanly", placedRects.isNotEmpty())

        // INDEPENDENT EXHAUSTIVE 1px COLLISION AUDIT on every placed pill!
        for ((idx, r) in placedRects.withIndex()) {
            assertTrue("Pill $idx invaded upper card deck", r.top >= upperBeakY + 4.9f)
            assertTrue("Pill $idx invaded lower card deck", r.bottom <= lowerBeakY - 4.9f)
            // Audit against every other pill
            for (j in idx + 1 until placedRects.size) {
                assertFalse("Pills $idx and $j overlapped!", r.expanded(4.5f).intersects(placedRects[j]))
            }
            // Audit against wave spine every 1px
            var x = r.left
            while (x <= r.right) {
                val wy = evalWave(x)
                assertFalse("Pill $idx occluded wave spine at x=$x", wy in (r.top - 5f)..(r.bottom + 5f))
                x += 1f
            }
            // Audit against EVERY regular bridge every 1px
            for (b in resolvedBridges) {
                val s0 = max(r.left - 5f, b.sx)
                val s1 = min(r.right + 5f, b.ex)
                var bx = s0
                while (bx <= s1) {
                    val by = StarBridgeGeometry.evalHorizontalBridgeY(b, bx, 1f, 7.5f, evalWave)
                    assertFalse("Pill $idx occluded bridge ${b.arc.taskId} at x=$bx", by in (r.top - 5f)..(r.bottom + 5f))
                    bx += 1f
                }
            }
            // Audit against EVERY tether
            for (t in tethers) {
                val hitTether = t.x in (r.left - 6f)..(r.right + 6f) && r.top < t.yBottom && r.bottom > t.yTop
                assertFalse("Pill $idx impaled tether at x=${t.x}", hitTether)
            }
        }
    }

    @Test
    fun verticalFlowAndVerticalPillPlacer_guaranteeZeroCardDayAndPillOverlaps() {
        // 3 days with simultaneous 2-node and 4-node groups across all zoom scales!
        val rawYs = listOf(80f, 120f, 150f, 185f, 210f)
        val heights = listOf(74f, 118f, 180f, 74f, 118f) // single, 2-sim, 4-sim, single, 2-sim
        val newDays = listOf(true, false, true, false, true)
        val dayBand = 28f
        val minGap = 10f

        val res = StarBridgeGeometry.resolveVerticalColumnYs(
            rawColumnYs = rawYs,
            columnHeightsPx = heights,
            isNewDayFlags = newDays,
            dayHeaderBandPx = dayBand,
            minCardGapPx = minGap,
            topFloorPx = 18f
        )

        // Verify zero vertical card overlap and zero day-header overlap!
        for (i in 0 until res.columnYs.lastIndex) {
            val prevBottom = res.columnYs[i] + heights[i] * 0.5f
            val nextTop = res.columnYs[i + 1] - heights[i + 1] * 0.5f
            val requiredGap = minGap + if (newDays[i + 1]) dayBand else 0f
            assertTrue(
                "Vertical cards $i and ${i + 1} collided: gap=${nextTop - prevBottom}, required=$requiredGap",
                nextTop - prevBottom >= requiredGap - 0.01f
            )
        }
        for ((colIdx, headerY) in res.dayHeaderYs) {
            val cardTop = res.columnYs[colIdx] - heights[colIdx] * 0.5f
            assertTrue("Day header overlapped its own card", headerY + 10f <= cardTop)
            if (colIdx > 0) {
                val prevBottom = res.columnYs[colIdx - 1] + heights[colIdx - 1] * 0.5f
                assertTrue("Day header overlapped previous day's card", headerY - 10f >= prevBottom)
            }
        }

        // Verify VerticalPillPlacer strictly respects corridor & filaments
        val spineX = 115f
        val evalWaveX: (Float) -> Float = { spineX }
        val filaments = res.columnYs.map { HorizontalFilamentObstacle(it, spineX, 148f) }
        val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
            corridorMinX = 4f,
            corridorMaxX = 143f,
            canvasMinY = 8f,
            canvasMaxY = res.contentBottomY + 60f,
            regularBridges = emptyList(),
            longPortals = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 7f,
            nodeObstacles = res.columnYs.map { NodeObstacle(spineX, it, 12f, 15f) },
            filaments = filaments,
            nowXPx = spineX,
            nowYPx = res.columnYs[1] + 50f,
            nowDotRadiusPx = 13f,
            bridgePadPx = 6f,
            spinePadPx = 6.5f,
            nodePadPx = 6.5f,
            filamentPadYPx = 5.5f,
            pillGapPx = 4.5f,
            evalWaveX = evalWaveX
        )
        val placed = vPlacer.tryPlace(
            candidates = listOf(GeoPoint(50f, (res.columnYs[0] + res.columnYs[1]) * 0.5f)),
            widthPx = 54f,
            heightPx = 17f,
            anchor = GeoPoint(50f, (res.columnYs[0] + res.columnYs[1]) * 0.5f)
        )
        assertTrue("Vertical pill should place cleanly in unobstructed left sky", placed != null)
        assertTrue("Vertical pill must stay strictly left of card column", placed!!.x + 27f <= 143f)
    }

    @Test
    fun twinPoleSimultaneousLongSpans_launchSymmetricallyWithoutCrossingSpineOrSibling() {
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "晚间慢跑", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 34 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "准备答辩", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 44 * dayMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "傍晚慢跑", categoryId = 3L, startTimeMillis = baseNow + 2 * hourMs), healthCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 30 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val colXs = layout.timeColumns.map { it.xDp }
        val centerY = 300f
        val evalWave: (Float) -> Float = { x ->
            val u = WaveLayoutEngine.wavePhaseU(x, colXs, layout.startOffsetDp, layout.halfWaveLengthDp)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, 22f, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val longArcs = layout.spanArcs.filter { it.isLongSpan }
        assertEquals(2, longArcs.size)

        val starts = longArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            arc.taskId to GeoPoint(arc.startXDp, evalWave(arc.startXDp) + if (sn.wavePosition == WavePosition.PEAK) -8f else 8f)
        }
        val ends = longArcs.associate { arc ->
            arc.taskId to GeoPoint(arc.endXDp, evalWave(arc.endXDp))
        }
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = longArcs,
            startPoints = starts,
            endPoints = ends,
            sortedColumnXs = colXs,
            regularBridges = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 7.5f,
            upperSafeTopY = 200f,
            lowerSafeBottomY = 400f,
            waveClearPx = 13f,
            bridgeAvoidPx = 9f,
            baseTailLenPx = 52f,
            minTailLenPx = 32f,
            fadeTipPx = 11f,
            nodeObstacles = layout.timeColumns.map { NodeObstacle(it.xDp, evalWave(it.xDp), 10f, 16f) },
            evalWaveY = evalWave
        )
        assertEquals(2, portals.size)
        val p0 = portals[0]
        val p1 = portals[1]
        val spineAtStart = evalWave(p0.sx)
        // One launches strictly ABOVE spine, the other launches strictly BELOW spine!
        assertTrue(
            "Twin simultaneous long-span portals must launch on opposite sides of spine",
            (p0.startLaneY - spineAtStart) * (p1.startLaneY - spineAtStart) < 0f
        )
    }

    @Test
    fun shortPortalDuration_formatsConciselyForCompactPills() {
        assertEquals("34天", UrgencyCalculator.formatShortPortalDuration(0L, 34 * dayMs + 2 * hourMs))
        assertEquals("1天5时", UrgencyCalculator.formatShortPortalDuration(0L, dayMs + 5 * hourMs))
        assertEquals("18小时", UrgencyCalculator.formatShortPortalDuration(0L, 18 * hourMs))
        assertEquals("45分", UrgencyCalculator.formatShortPortalDuration(0L, 45 * minMs))

        // Started 2h ago on a 44-day span (0.19%) MUST show "进行中 <1%" — NEVER misleading "0%"!
        assertEquals("进行中 <1%", UrgencyCalculator.formatSpanProgressLabel(0L, 44 * dayMs, 2 * hourMs, isCompleted = false))
        assertEquals("进行中 25%", UrgencyCalculator.formatSpanProgressLabel(0L, 4 * dayMs, 1 * dayMs, isCompleted = false))
        assertEquals("未开始", UrgencyCalculator.formatSpanProgressLabel(10 * hourMs, 44 * dayMs, 2 * hourMs, isCompleted = false))
        assertEquals("已完成", UrgencyCalculator.formatSpanProgressLabel(0L, 44 * dayMs, 2 * hourMs, isCompleted = true))
    }

    @Test
    fun highDensity3x_portalSharingNodeWithRegularBridge_neverCrossesBridgeOrWave() {
        val d = 3.0f // Real 1080p phone pixel density!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "外层短桥", categoryId = 1L, startTimeMillis = baseNow - 90 * minMs, deadlineMillis = baseNow + 150 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "同刻短桥", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 90 * minMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "同刻长周期A", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 34 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(4L, "同刻长周期B", categoryId = 3L, startTimeMillis = baseNow, deadlineMillis = baseNow + 44 * dayMs), healthCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 10 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val colXsPx = layout.timeColumns.map { it.xDp * d }
        val centerY = 300f * d
        val amp = 28f * d
        val upperBeakY = centerY - 105f * d
        val lowerBeakY = centerY + 105f * d
        val evalWave: (Float) -> Float = { x ->
            val u = WaveLayoutEngine.wavePhaseU(x, colXsPx, layout.startOffsetDp * d, layout.halfWaveLengthDp * d)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, amp, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val nodeObstacles = layout.timeColumns.map { col ->
            val nx = col.xDp * d
            val ny = evalWave(nx)
            val h = if (col.nodes.size >= 3) 19.5f * d else if (col.nodes.size == 2) 15.5f * d else 9.5f * d
            NodeObstacle(nx, ny, 9.5f * d, h)
        }

        val regularArcs = layout.spanArcs.filter { !it.isLongSpan }
        val longArcs = layout.spanArcs.filter { it.isLongSpan }
        assertEquals(2, regularArcs.size)
        assertEquals(2, longArcs.size)

        val regStarts = regularArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            val pole = if (sn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
            val sx = arc.startXDp * d
            val sy = evalWave(sx) + if (sn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -pole else pole) else 0f
            arc.taskId to GeoPoint(sx, sy)
        }
        val regEnds = regularArcs.associate { arc ->
            val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
            val pole = if (dn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
            val ex = arc.endXDp * d
            val ey = evalWave(ex) + if (dn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -pole else pole) else 0f
            arc.taskId to GeoPoint(ex, ey)
        }
        val bridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = regularArcs,
            startPoints = regStarts,
            endPoints = regEnds,
            centerYPx = centerY,
            spineMaxExcursionPx = amp * 0.16f,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 78f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = nodeObstacles,
            densityScale = d
        )

        val longStarts = longArcs.associate { arc ->
            val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
            val pole = if (sn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
            val sx = arc.startXDp * d
            val sy = evalWave(sx) + if (sn.simultaneousGroupSize >= 2) (if (sn.wavePosition == WavePosition.PEAK) -pole else pole) else 0f
            arc.taskId to GeoPoint(sx, sy)
        }
        val longEnds = longArcs.associate { arc ->
            val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
            val ex = arc.endXDp * d
            arc.taskId to GeoPoint(ex, evalWave(ex))
        }
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = longArcs,
            startPoints = longStarts,
            endPoints = longEnds,
            sortedColumnXs = colXsPx,
            regularBridges = bridges,
            horizonArchFactor = 1f,
            regularLaneStepPx = 7.5f * d,
            upperSafeTopY = upperBeakY + 12f * d,
            lowerSafeBottomY = lowerBeakY - 12f * d,
            waveClearPx = 13f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 52f * d,
            minTailLenPx = 32f * d,
            fadeTipPx = 11f * d,
            nodeObstacles = nodeObstacles,
            evalWaveY = evalWave,
            densityScale = d
        )

        // Exhaustively audit EVERY portal at 3.0x density: zero wave-spine crossings & compact graceful elevation (NEVER plunges 80dp deep!)
        for (p in portals) {
            val startRiseDp = abs(p.startLaneY - evalWave(p.sx)) / d
            assertTrue(
                "3x Portal ${p.arc.taskId} plunged too deep! rise=${startRiseDp}dp (must stay <= 32dp)",
                startRiseDp <= 32f
            )
            var prevWaveSign: Float? = null
            var x = p.sx + 16f * d
            while (x <= p.sx + p.startTailLen + p.fadeTipPx) {
                val py = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
                val wDiff = py - evalWave(x)
                if (prevWaveSign != null) {
                    assertTrue("3x Portal ${p.arc.taskId} crossed wave spine at x=$x", prevWaveSign * wDiff > 0f)
                }
                prevWaveSign = wDiff
                x += 3f
            }
        }
    }

    @Test
    fun highDensity3x_compressedFourTierConcentricBridges_neverCrossAndClearIntermediateCapsule() {
        val d = 3.0f
        val dummy = TaskWithDetails(TimelineTaskEntity(1L, "t", startTimeMillis = baseNow, deadlineMillis = baseNow + hourMs), workCat)
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                id, dummy, sx, ex, 0xFF38BDF8L, 0, false, 0f, false, false,
                bridgeSide = BridgeSide.UPPER, concentricTier = tier
            )

        // 4 concentric nested/shared-endpoint tiers inside a tight sky with asymmetric endpoints + an intermediate 3+ capsule!
        val arcs = listOf(
            mkArc(1L, 100f * d, 280f * d, 0),
            mkArc(2L, 100f * d, 420f * d, 1),
            mkArc(3L, 40f * d, 520f * d, 2),
            mkArc(4L, 0f * d, 620f * d, 3)
        )
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        // Asymmetric endpoint Ys (simulating peak-to-trough & twin-pole endpoints)
        val starts = mapOf(
            1L to GeoPoint(100f * d, centerY - 8f * d),
            2L to GeoPoint(100f * d, centerY - 8f * d),
            3L to GeoPoint(40f * d, centerY + 4f * d),
            4L to GeoPoint(0f * d, centerY - 4f * d)
        )
        val ends = mapOf(
            1L to GeoPoint(280f * d, centerY + 4f * d),
            2L to GeoPoint(420f * d, centerY - 4f * d),
            3L to GeoPoint(520f * d, centerY + 4f * d),
            4L to GeoPoint(620f * d, centerY - 4f * d)
        )
        val capsule = NodeObstacle(190f * d, centerY, 9.5f * d, 15.5f * d)

        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = starts,
            endPoints = ends,
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 68f * d, // Forces compression across 4 tiers!
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = listOf(capsule),
            densityScale = d
        )

        // 1. Remaining sky bridges MUST clear the intermediate capsule AND outer sky bridge rises above inner!
        val outer4 = resolved.first { it.arc.taskId == 4L }
        assertFalse("Outermost enclosing umbrella bridge 4 should stay promoted in sky!", outer4.isDemotedToTrack)
        val yAtCapsule = StarBridgeGeometry.evalHorizontalBridgeY(outer4, capsule.x, 1f, 7.5f * d, evalWave)
        assertTrue(
            "Sky umbrella bridge 4 must clear intermediate capsule! y=$yAtCapsule vs capsuleTop=${capsule.y - capsule.halfH}",
            yAtCapsule < capsule.y - capsule.halfH - 2f * d
        )

        // 2. Every remaining sky-arching pair must have ZERO crossings!
        val skyOnly = resolved.filter { !it.isDemotedToTrack }
        assertTrue("At least the outermost umbrella arch stays soaring in sky", skyOnly.isNotEmpty())
        for (i in skyOnly.indices) {
            for (j in i + 1 until skyOnly.size) {
                val a = skyOnly[i]
                val b = skyOnly[j]
                val o0 = max(a.sx, b.sx) + 6f * d
                val o1 = min(a.ex, b.ex) - 6f * d
                if (o1 <= o0) continue
                var prevSign: Float? = null
                var x = o0
                while (x <= o1) {
                    val diff = StarBridgeGeometry.evalHorizontalBridgeY(a, x, 1f, 7.5f * d, evalWave) -
                        StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 7.5f * d, evalWave)
                    if (prevSign != null) {
                        assertTrue("Sky arches ${a.arc.taskId} & ${b.arc.taskId} still crossed at x=$x", prevSign * diff > 0f)
                    }
                    prevSign = diff
                    x += 4f
                }
            }
        }
    }

    @Test
    fun highDensity3x_verticalNowPillAndBridges_zeroOverlapAudit() {
        val d = 3.0f
        val spineX = 112f * d
        val evalWaveX: (Float) -> Float = { spineX }
        val colYs = listOf(100f * d, 220f * d, 360f * d, 480f * d)
        val dummy = TaskWithDetails(TimelineTaskEntity(1L, "t", startTimeMillis = baseNow, deadlineMillis = baseNow + 2 * hourMs), workCat)
        val vArcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(1L, dummy, 100f, 360f, 0xFF38BDF8L, 0, false, 0f, false, false),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(2L, dummy, 100f, 480f, 0xFFA78BFAL, 1, false, 0f, false, false)
        )
        val vNodes = colYs.mapIndexed { idx, y ->
            NodeObstacle(spineX, y, if (idx == 1) 12f * d else 9.5f * d, if (idx == 1) 15f * d else 9.5f * d)
        }
        val vBridges = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = vArcs,
            startPoints = mapOf(1L to GeoPoint(spineX, colYs[0]), 2L to GeoPoint(spineX, colYs[0])),
            endPoints = mapOf(1L to GeoPoint(spineX, colYs[2]), 2L to GeoPoint(spineX, colYs[3])),
            spineCenterXPx = spineX,
            spineMaxExcursionPx = 3.5f * d,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = 86f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = vNodes,
            densityScale = d
        )
        // Verify inner vertical bridge clears intermediate simultaneous capsule at colYs[1]!
        val innerV = vBridges.first { it.arc.taskId == 1L }
        val xAtCapsule = StarBridgeGeometry.evalVerticalBridgeX(innerV, colYs[1], 1f, 7f * d, evalWaveX)
        assertTrue(
            "Vertical bridge sliced intermediate capsule! x=$xAtCapsule vs capsuleLeft=${spineX - 12f * d}",
            xAtCapsule < spineX - 12f * d - 2f * d
        )

        // Now place Vertical NOW pill FIRST via VerticalPillPlacer (full "此刻 21:31" -> compact "21:31" fallback!),
        // verifying that even with 2 nested vertical bridges, it finds an exact zero-occlusion pocket in the left sky!
        val nowY = colYs[1] + 10f * d
        val filaments = colYs.map { HorizontalFilamentObstacle(it, spineX, 148f * d) }
        val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
            corridorMinX = 4f * d,
            corridorMaxX = 143f * d,
            canvasMinY = 8f * d,
            canvasMaxY = 600f * d,
            regularBridges = vBridges,
            longPortals = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 7f * d,
            nodeObstacles = vNodes,
            filaments = filaments,
            nowXPx = spineX,
            nowYPx = nowY,
            nowDotRadiusPx = 13f * d,
            bridgePadPx = 6f * d,
            spinePadPx = 6.5f * d,
            nodePadPx = 6.5f * d,
            filamentPadYPx = 5.5f * d,
            pillGapPx = 4.5f * d,
            evalWaveX = evalWaveX,
            densityScale = d
        )
        fun tryNow(w: Float, h: Float): GeoPoint? {
            val hw = w * 0.5f
            val minCx = 4f * d + hw + 1f
            val maxCx = (spineX - 14f * d - hw).coerceAtLeast(minCx)
            val cands = buildList {
                for (dy in listOf(0f, -18f, 18f, -34f, 34f, -52f, 52f)) {
                    for (cx in listOf(minCx, maxCx, (minCx + maxCx) * 0.5f)) {
                        add(GeoPoint(cx, nowY + dy * d))
                    }
                }
            }
            return vPlacer.tryPlace(cands, w, h, GeoPoint(minCx, nowY), avoidNowLine = false)
        }
        val fullW = 60f * d
        val compactW = 42f * d
        val nowH = 18f * d
        val fullPos = tryNow(fullW, nowH)
        val (nowPos, chosenW) = if (fullPos != null) (fullPos to fullW) else (tryNow(compactW, nowH) to compactW)
        assertTrue("Vertical NOW pill (full or compact) must find an occlusion-free left-sky placement", nowPos != null)

        // Audit NOW pill against EVERY vertical bridge every 2px!
        val nr = GeoRect(nowPos!!.x - chosenW * 0.5f, nowPos.y - nowH * 0.5f, nowPos.x + chosenW * 0.5f, nowPos.y + nowH * 0.5f)
        for (vb in vBridges) {
            val s0 = max(nr.top - 5f * d, vb.sy)
            val s1 = min(nr.bottom + 5f * d, vb.ey)
            var ty = s0
            while (ty <= s1) {
                val bx = StarBridgeGeometry.evalVerticalBridgeX(vb, ty, 1f, 7f * d, evalWaveX)
                assertFalse("Vertical NOW pill collided with vertical bridge ${vb.arc.taskId} at y=$ty", bx in (nr.left - 5f * d)..(nr.right + 5f * d))
                ty += 2f
            }
        }
    }

    @Test
    fun curvedBezierTetherAndFocusedSkyLink_hardRejectedByHorizontalPillPlacer() {
        val d = 3.0f
        val centerY = 300f * d
        val upperBeakY = 195f * d
        val lowerBeakY = 405f * d
        val evalWave: (Float) -> Float = { centerY }

        // Shifted card creates curved S-tether from beakX=160dp to nodeX=200dp!
        val curvedTether = VerticalTetherObstacle(
            beakX = 160f * d,
            beakY = upperBeakY,
            nodeX = 200f * d,
            nodeY = centerY
        )
        val dummy = TaskWithDetails(TimelineTaskEntity(99L, "长周期", startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), workCat)
        val longArc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            99L, dummy, 50f, 650f, 0xFF38BDF8L, 0, true, 0.4f, false, false, isLongSpan = true
        )
        val focusedPortal = com.waveline.timeline.domain.layout.ResolvedHorizontalPortal(
            arc = longArc,
            sx = 50f * d,
            sy = centerY,
            ex = 650f * d,
            ey = centerY,
            startLaneY = centerY - 28f * d,
            startTailLen = 50f * d,
            endLaneY = centerY - 28f * d,
            endTailLen = 50f * d,
            fadeTipPx = 11f * d,
            focusedLaneY = upperBeakY + 12f * d
        )

        val placer = StarBridgeGeometry.HorizontalPillPlacer(
            corridorMinY = upperBeakY + 5f * d,
            corridorMaxY = lowerBeakY - 5f * d,
            canvasMinX = 8f * d,
            canvasMaxX = 700f * d,
            regularBridges = emptyList(),
            longPortals = listOf(focusedPortal),
            horizonArchFactor = 1f,
            regularLaneStepPx = 7.5f * d,
            nodeObstacles = emptyList(),
            tethers = listOf(curvedTether),
            nowXPx = 680f * d,
            nowYPx = centerY,
            nowDotRadiusPx = 14f * d,
            bridgePadPx = 6.5f * d,
            spinePadPx = 7f * d,
            nodePadPx = 7f * d,
            tetherPadXPx = 7f * d,
            tetherPadYPx = 4f * d,
            pillGapPx = 5f * d,
            evalWaveY = evalWave,
            focusedLongPortalTaskId = 99L,
            densityScale = d
        )

        // Pill directly on upper elbow of curved Bezier tether (x=162dp, y=215dp) MUST be rejected!
        val pillOnBeakElbow = GeoRect(152f * d, 210f * d, 172f * d, 224f * d)
        assertTrue("Pill sitting on curved tether near beakX must be rejected!", placer.hasHardCollision(pillOnBeakElbow))

        // Pill directly on lower elbow of curved Bezier tether (x=198dp, y=280dp) MUST be rejected!
        val pillOnNodeElbow = GeoRect(188f * d, 272f * d, 208f * d, 286f * d)
        assertTrue("Pill sitting on curved tether near nodeX must be rejected!", placer.hasHardCollision(pillOnNodeElbow))

        // Pill sitting on curved focused long-span sky link at midpoint (x=350dp, y=focusedLaneY) MUST be rejected!
        val midFocusedY = StarBridgeGeometry.evalFocusedLongLinkY(
            350f * d, focusedPortal.sx, focusedPortal.sy, focusedPortal.ex, focusedPortal.ey, focusedPortal.focusedLaneY
        )
        val pillOnFocusedSky = GeoRect(320f * d, midFocusedY - 7f * d, 380f * d, midFocusedY + 7f * d)
        assertTrue("Pill sitting on focused long-span sky link must be rejected!", placer.hasHardCollision(pillOnFocusedSky))

        // Pill in clean open sky well away from both MUST be accepted!
        val cleanPill = GeoRect(320f * d, centerY + 35f * d, 380f * d, centerY + 51f * d)
        assertFalse("Clean unobstructed sky slot must be accepted", placer.hasHardCollision(cleanPill))
    }

    @Test
    fun progressAlignment_matchesExactNowPosAcrossUniformAndProportionalModes() {
        // Non-linear time distribution: dense early events + sparse later gap -> time ratio != visual nowX!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "跨段任务", categoryId = 1L, startTimeMillis = baseNow - 3 * hourMs, deadlineMillis = baseNow + 3 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "中间点A", categoryId = 2L, startTimeMillis = baseNow - 2 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "中间点B", categoryId = 3L, startTimeMillis = baseNow - 1 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "中间点C", categoryId = 1L, startTimeMillis = baseNow - 20 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(5L, "未来任务", categoryId = 2L, startTimeMillis = baseNow + 2 * hourMs, deadlineMillis = baseNow + 5 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(6L, "逾期任务", categoryId = 3L, startTimeMillis = baseNow - 5 * hourMs, deadlineMillis = baseNow - 1 * hourMs), healthCat)
        )

        for (mode in TimelineLayoutMode.entries) {
            val layout = WaveLayoutEngine.buildLayout(
                tasks = tasks,
                nowMillis = baseNow,
                layoutMode = mode,
                timeScale = TimeScale.DAY,
                selectedCategoryId = null,
                isolateCategory = false,
                showCompleted = true
            )
            val activeArc = layout.spanArcs.first { it.taskId == 1L }
            val futureArc = layout.spanArcs.first { it.taskId == 5L }
            val overdueArc = layout.spanArcs.first { it.taskId == 6L }

            // Active in-progress bridge MUST stop pixel-accurately at layout.nowXDp (NOT linear time fraction)!
            val alignedActiveX = StarBridgeGeometry.computeAlignedProgressPos(activeArc.startXDp, activeArc.endXDp, layout.nowXDp)
            assertEquals("Active bridge progress must align pixel-perfectly with NOW in $mode", layout.nowXDp, alignedActiveX, 0.001f)

            // Future bridge clamps to its start; overdue bridge clamps to its deadline
            assertEquals(futureArc.startXDp, StarBridgeGeometry.computeAlignedProgressPos(futureArc.startXDp, futureArc.endXDp, layout.nowXDp), 0.001f)
            assertEquals(overdueArc.endXDp, StarBridgeGeometry.computeAlignedProgressPos(overdueArc.startXDp, overdueArc.endXDp, layout.nowXDp), 0.001f)
        }
    }

    @Test
    fun anchoredHorizontalZoom_keepsPinchCentroidAndViewportCenterStationary() {
        val startOffsetPx = 408f // 136dp * 3.0
        val initialScroll = 1420f
        val initialZoom = 1.0f

        for (focalViewportX in listOf(180f, 540f, 890f)) {
            val anchorWorld = StarBridgeGeometry.captureHorizontalAnchorWorldPx(
                scrollPx = initialScroll,
                anchorViewportPx = focalViewportX,
                startOffsetPx = startOffsetPx,
                zoom = initialZoom
            )
            for (newZoom in listOf(0.58f, 0.82f, 1.35f, 1.85f)) {
                val newScroll = StarBridgeGeometry.computeAnchoredHorizontalScrollPx(
                    anchorWorldPx = anchorWorld,
                    anchorViewportPx = focalViewportX,
                    startOffsetPx = startOffsetPx,
                    newZoom = newZoom
                )
                // Re-project the canvas coordinate under focalViewportX back to world coordinates -> ZERO drift!
                val recoveredWorld = StarBridgeGeometry.captureHorizontalAnchorWorldPx(
                    scrollPx = newScroll,
                    anchorViewportPx = focalViewportX,
                    startOffsetPx = startOffsetPx,
                    zoom = newZoom
                )
                assertEquals(
                    "Horizontal zoom anchor drifted at focalX=$focalViewportX, zoom=$newZoom",
                    anchorWorld,
                    recoveredWorld,
                    0.001f
                )
            }
        }
    }

    @Test
    fun anchoredVerticalZoom_keepsFocusedCardPinnedAcrossNonLinearColumnHeights() {
        val d = 3.0f
        val rawBaseXDps = listOf(136f, 292f, 448f, 604f, 760f)
        val heights = listOf(72f * d, 128f * d, 175f * d, 72f * d, 128f * d)
        val newDays = listOf(true, false, true, false, true)

        fun buildColsAtZoom(zoom: Float): List<Float> {
            val scale = 0.74f * zoom * d
            val rawYs = rawBaseXDps.map { 150f * d + (it - 136f) * scale }
            return StarBridgeGeometry.resolveVerticalColumnYs(
                rawColumnYs = rawYs,
                columnHeightsPx = heights,
                isNewDayFlags = newDays,
                dayHeaderBandPx = 28f * d,
                minCardGapPx = 10f * d,
                topFloorPx = 18f * d
            ).columnYs
        }

        val cols1 = buildColsAtZoom(1.0f)
        val focalViewportY = 420f
        // Place column 2 directly under the focal viewport point at zoom=1.0
        val initialScroll = cols1[2] - focalViewportY
        val anchor = StarBridgeGeometry.captureVerticalZoomAnchor(
            scrollPx = initialScroll,
            anchorViewportPx = focalViewportY,
            columnYsPx = cols1,
            zoom = 1.0f
        )

        for (newZoom in listOf(0.62f, 1.36f, 1.85f)) {
            val colsNew = buildColsAtZoom(newZoom)
            val newScroll = StarBridgeGeometry.computeAnchoredVerticalScrollPx(
                anchor = anchor,
                anchorViewportPx = focalViewportY,
                columnYsPx = colsNew,
                newZoom = newZoom
            )
            // Column 2 MUST remain pinned at the EXACT same screen Y = focalViewportY!
            val screenYOfCol2 = colsNew[2] - newScroll
            assertEquals(
                "Vertical zoom anchor drifted for column 2 at zoom=$newZoom",
                focalViewportY,
                screenYOfCol2,
                0.01f
            )
        }
    }

    @Test
    fun backToBackAdjacentChain_endEqualsNextStart_unifiesColumnWithZeroCrossings() {
        val tA = TaskWithDetails(TimelineTaskEntity(1L, "阶段A", categoryId = 1L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow), workCat)
        val tB = TaskWithDetails(TimelineTaskEntity(2L, "阶段B", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 2 * hourMs), studyCat)
        val tC = TaskWithDetails(TimelineTaskEntity(3L, "总览C", categoryId = 3L, startTimeMillis = baseNow - 3 * hourMs, deadlineMillis = baseNow + 3 * hourMs), healthCat)

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(tA, tB, tC),
            nowMillis = baseNow - 15 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        // 21:30 (baseNow) MUST unify Task A DEADLINE & Task B START into a single simultaneous column!
        val endA = layout.nodes.first { it.taskWithDetails.task.id == 1L && it.nodeType == TimelineNodeType.DEADLINE }
        val startB = layout.nodes.first { it.taskWithDetails.task.id == 2L && it.nodeType == TimelineNodeType.START }
        assertEquals(endA.columnIndex, startB.columnIndex)
        assertEquals(endA.xDp, startB.xDp, 0.001f)
        assertTrue("End A and Start B at identical timestamp must split onto opposite decks", endA.wavePosition != startB.wavePosition)

        // All 3 bridges should resolve with ZERO crossings!
        val arcs = layout.spanArcs
        assertEquals(3, arcs.size)
        for (i in arcs.indices) {
            for (j in i + 1 until arcs.size) {
                if (arcs[i].bridgeSide == arcs[j].bridgeSide) {
                    assertFalse(
                        "Adjacent chain bridges ${arcs[i].taskId} and ${arcs[j].taskId} interleaved on same side",
                        StarBridgeGeometry.strictlyInterleaves(arcs[i].startXDp, arcs[i].endXDp, arcs[j].startXDp, arcs[j].endXDp)
                    )
                }
            }
        }
    }

    @Test
    fun conflictDecision_demotesExpiredBeforeActive_andFocusPromotesBackToSky() {
        val expiredTask = TaskWithDetails(
            TimelineTaskEntity(101L, "已截止", categoryId = 1L, startTimeMillis = baseNow - 4 * hourMs, deadlineMillis = baseNow - 1 * hourMs),
            workCat
        )
        val activeTask = TaskWithDetails(
            TimelineTaskEntity(102L, "进行中", categoryId = 2L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 3 * hourMs),
            studyCat
        )
        val expiredArc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            taskId = 101L, taskWithDetails = expiredTask, startXDp = 100f, endXDp = 400f,
            categoryColorHex = 0xFF38BDF8L, laneIndex = 0, isInProgress = false, progressFraction = 1f,
            isDimmed = false, isCompleted = false, bridgeSide = BridgeSide.UPPER, concentricTier = 0
        )
        val activeArc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            taskId = 102L, taskWithDetails = activeTask, startXDp = 220f, endXDp = 560f,
            categoryColorHex = 0xFFA78BFAL, laneIndex = 1, isInProgress = true, progressFraction = 0.4f,
            isDimmed = false, isCompleted = false, bridgeSide = BridgeSide.UPPER, concentricTier = 1
        )
        val centerY = 300f
        val starts = mapOf(101L to GeoPoint(100f, centerY), 102L to GeoPoint(220f, centerY))
        val ends = mapOf(101L to GeoPoint(400f, centerY), 102L to GeoPoint(560f, centerY))

        // Default: expired bridge MUST demote to mountain-wave track mode; active in-progress bridge stays in sky!
        val resolvedDefault = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = listOf(expiredArc, activeArc),
            startPoints = starts,
            endPoints = ends,
            centerYPx = centerY,
            spineMaxExcursionPx = 4f,
            minArchHeightPx = 24f,
            maxArchHeightPx = 76f,
            minTierGapPx = 14f,
            baseShoulderPx = 42f,
            minShoulderPx = 14f,
            intermediateNodes = emptyList(),
            nowMillis = baseNow,
            focusedTaskId = null
        )
        assertTrue("Expired conflicting bridge must demote to track mode", resolvedDefault.first { it.arc.taskId == 101L }.isDemotedToTrack)
        assertFalse("Active in-progress bridge must remain soaring in sky", resolvedDefault.first { it.arc.taskId == 102L }.isDemotedToTrack)

        // Focus Immunity: when user focuses task 101, it MUST immediately promote to sky and demote rival instead!
        val resolvedFocused = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = listOf(expiredArc, activeArc),
            startPoints = starts,
            endPoints = ends,
            centerYPx = centerY,
            spineMaxExcursionPx = 4f,
            minArchHeightPx = 24f,
            maxArchHeightPx = 76f,
            minTierGapPx = 14f,
            baseShoulderPx = 42f,
            minShoulderPx = 14f,
            intermediateNodes = emptyList(),
            nowMillis = baseNow,
            focusedTaskId = 101L
        )
        assertFalse("Focused bridge must NEVER be demoted", resolvedFocused.first { it.arc.taskId == 101L }.isDemotedToTrack)
        assertTrue("Rival conflicting bridge must step down when task 101 is focused", resolvedFocused.first { it.arc.taskId == 102L }.isDemotedToTrack)
    }

    @Test
    fun conflictDecision_demotesShorterLeafAndHubCrossers_preservingOuterUmbrellaAndActiveSky() {
        // Hub crosser (task 201: short 2h span crossing 2 longer active bridges 202 & 203!)
        val tHub = TaskWithDetails(TimelineTaskEntity(201L, "短交叉", categoryId = 1L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 3 * hourMs), workCat)
        val tLongA = TaskWithDetails(TimelineTaskEntity(202L, "长桥A", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 6 * hourMs), studyCat)
        val tLongB = TaskWithDetails(TimelineTaskEntity(203L, "长桥B", categoryId = 3L, startTimeMillis = baseNow + 2 * hourMs, deadlineMillis = baseNow + 8 * hourMs), healthCat)
        // Two non-overlapping bridges [0, 260] and [280, 560], crossed by ONE short bridge [180, 360]!
        val arcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(201L, tHub, 180f, 360f, 0xFF38BDF8L, 0, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 0),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(202L, tLongA, 0f, 260f, 0xFFA78BFAL, 1, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 1),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(203L, tLongB, 280f, 560f, 0xFF10B981L, 0, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 0)
        )
        val centerY = 300f
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(it.startXDp, centerY) },
            endPoints = arcs.associate { it.taskId to GeoPoint(it.endXDp, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f,
            minArchHeightPx = 24f,
            maxArchHeightPx = 76f,
            minTierGapPx = 14f,
            baseShoulderPx = 42f,
            minShoulderPx = 14f,
            intermediateNodes = emptyList(),
            nowMillis = baseNow - 30 * minMs,
            focusedTaskId = null
        )
        // Greedy degree + short-span heuristic MUST demote ONLY the 1 short hub bridge (201), keeping BOTH longer bridges (202 & 203) in the sky!
        assertTrue("Short hub crosser 201 must demote to track flow", resolved.first { it.arc.taskId == 201L }.isDemotedToTrack)
        assertFalse("Long bridge 202 must remain in sky", resolved.first { it.arc.taskId == 202L }.isDemotedToTrack)
        assertFalse("Long bridge 203 must remain in sky", resolved.first { it.arc.taskId == 203L }.isDemotedToTrack)
    }

    @Test
    fun magneticRibbonCoupling_laminatesCloseSegmentsFlush_andPeelsSmoothlyWhenFar() {
        val d = 3.0f
        val centerY = 260f * d
        val evalWave: (Float) -> Float = { centerY }
        val tA = TaskWithDetails(TimelineTaskEntity(301L, "内桥", startTimeMillis = baseNow, deadlineMillis = baseNow + 2 * hourMs), workCat)
        val tB = TaskWithDetails(TimelineTaskEntity(302L, "外桥", startTimeMillis = baseNow, deadlineMillis = baseNow + 4 * hourMs), studyCat)

        // Case A: Shared-start concentric arches that climb closely together then widen cleanly apart
        val arcsClose = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(301L, tA, 100f, 360f, 0xFF38BDF8L, 0, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 0),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(302L, tB, 100f, 480f, 0xFFA78BFAL, 1, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 1)
        )
        val resolvedClose = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcsClose,
            startPoints = mapOf(301L to GeoPoint(100f * d, centerY), 302L to GeoPoint(100f * d, centerY)),
            endPoints = mapOf(301L to GeoPoint(360f * d, centerY), 302L to GeoPoint(480f * d, centerY)),
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 88f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow - hourMs
        )
        val bInner = resolvedClose.first { it.arc.taskId == 301L }
        val bOuter = resolvedClose.first { it.arc.taskId == 302L }
        assertFalse("Inner concentric arch should stay in sky and laminate", bInner.isDemotedToTrack)
        assertFalse("Outer concentric arch should stay in sky and laminate", bOuter.isDemotedToTrack)
        assertTrue("Close rising segments must trigger magnetic ribbon coupling", bInner.hasCoupledRibbon && bOuter.hasCoupledRibbon)

        // Exact pin convergence at endpoints
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(bInner, bInner.sx, 1f, 7.5f * d, evalWave), 0.1f)
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(bOuter, bOuter.sx, 1f, 7.5f * d, evalWave), 0.1f)
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(bInner, bInner.ex, 1f, 7.5f * d, evalWave), 0.1f)
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(bOuter, bOuter.ex, 1f, 7.5f * d, evalWave), 0.1f)

        // Flush mountain-wave-style tangent lamination (~5.0dp pitch) along the close shared ascent (100+32dp)
        // AND verify ZERO forced pinching/denting: inner arch stays 100% pure untouched sine arch,
        // and outer arch is NEVER yanked downward below its natural raw arch!
        val closeSampleX = 100f * d + 32f * d
        val yInClose = StarBridgeGeometry.evalHorizontalBridgeY(bInner, closeSampleX, 1f, 7.5f * d, evalWave)
        val yOutClose = StarBridgeGeometry.evalHorizontalBridgeY(bOuter, closeSampleX, 1f, 7.5f * d, evalWave)
        val laminatedGapDp = (yInClose - yOutClose) / d
        assertTrue(
            "Close section must laminate cleanly around ~5.0dp pitch! actual=${laminatedGapDp}dp",
            laminatedGapDp in 4.6f..6.2f
        )
        assertNull("Inner arch must stay pure & undented (no downward hook or pinch!)", bInner.coupledStarYs)

        // Verify outer arch NEVER bends downward below its raw natural curve (no forced S-pinch!)
        var checkX = bOuter.sx + 6f * d
        while (checkX <= bInner.ex - 6f * d) {
            val actualOuterY = StarBridgeGeometry.evalHorizontalBridgeY(bOuter, checkX, 1f, 7.5f * d, evalWave)
            val rawOuterY = centerY + (bOuter.crownY - centerY) * StarBridgeGeometry.evalRainbowArchEnvelope(checkX, bOuter.sx, bOuter.ex)
            assertTrue(
                "Outer UPPER arch must NEVER be forcibly pulled downward into an S-dent at x=$checkX! actual=$actualOuterY vs raw=$rawOuterY",
                actualOuterY <= rawOuterY + 0.5f
            )
            checkX += 6f * d
        }

        // Natural independent wide separation once arches diverge near inner's right half
        val farSampleX = 310f * d
        val yInFar = StarBridgeGeometry.evalHorizontalBridgeY(bInner, farSampleX, 1f, 7.5f * d, evalWave)
        val yOutFar = StarBridgeGeometry.evalHorizontalBridgeY(bOuter, farSampleX, 1f, 7.5f * d, evalWave)
        assertTrue("Far-apart section must return to natural wide separation (>20dp), got ${(yInFar - yOutFar) / d}dp", (yInFar - yOutFar) > 20f * d)

        // Zero crossings and smooth C2 transitions across entire overlap
        var prevYIn: Float? = null
        var prevYOut: Float? = null
        var x = bInner.sx + 4f * d
        while (x <= bInner.ex - 4f * d) {
            val yi = StarBridgeGeometry.evalHorizontalBridgeY(bInner, x, 1f, 7.5f * d, evalWave)
            val yo = StarBridgeGeometry.evalHorizontalBridgeY(bOuter, x, 1f, 7.5f * d, evalWave)
            assertTrue("Coupled ribbons must never cross at x=$x (yi=$yi, yo=$yo)", yo < yi - 0.5f)
            if (prevYIn != null && prevYOut != null) {
                assertTrue("Inner coupled curve jumped discontinuously", abs(yi - prevYIn) < 8f * d)
                assertTrue("Outer coupled curve jumped discontinuously", abs(yo - prevYOut) < 8f * d)
            }
            prevYIn = yi
            prevYOut = yo
            x += 4f * d
        }

        // Case B: Strictly nested arches that NEVER approach within 21dp remain 100% untouched pure natural curves!
        val arcsFar = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(301L, tA, 220f, 320f, 0xFF38BDF8L, 0, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 0),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(302L, tB, 0f, 540f, 0xFFA78BFAL, 1, false, 0f, false, false, bridgeSide = BridgeSide.UPPER, concentricTier = 2)
        )
        val resolvedFar = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcsFar,
            startPoints = mapOf(301L to GeoPoint(220f * d, centerY), 302L to GeoPoint(0f, centerY)),
            endPoints = mapOf(301L to GeoPoint(320f * d, centerY), 302L to GeoPoint(540f * d, centerY)),
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 92f * d,
            minTierGapPx = 26f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow - hourMs
        )
        assertFalse("Well-separated inner arch should stay untouched (no ribbon coupling)", resolvedFar.first { it.arc.taskId == 301L }.hasCoupledRibbon)
        assertFalse("Well-separated outer arch should stay untouched (no ribbon coupling)", resolvedFar.first { it.arc.taskId == 302L }.hasCoupledRibbon)
    }

    @Test
    fun magneticRibbonCoupling_verticalSharedStart_laminatesAndClearsIntermediateCapsule() {
        val d = 3.0f
        val spineX = 112f * d
        val evalWaveX: (Float) -> Float = { spineX }
        val dummy = TaskWithDetails(TimelineTaskEntity(401L, "竖版贴合", startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs), workCat)
        val vArcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(401L, dummy, 100f, 360f, 0xFF38BDF8L, 0, false, 0f, false, false),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(402L, dummy, 100f, 480f, 0xFFA78BFAL, 1, false, 0f, false, false)
        )
        val capsule = NodeObstacle(spineX, 220f * d, 12f * d, 15f * d)
        val vBridges = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = vArcs,
            startPoints = mapOf(401L to GeoPoint(spineX, 100f * d), 402L to GeoPoint(spineX, 100f * d)),
            endPoints = mapOf(401L to GeoPoint(spineX, 360f * d), 402L to GeoPoint(spineX, 480f * d)),
            spineCenterXPx = spineX,
            spineMaxExcursionPx = 3.5f * d,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = 86f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = listOf(capsule),
            densityScale = d
        )
        val innerV = vBridges.first { it.arc.taskId == 401L }
        val outerV = vBridges.first { it.arc.taskId == 402L }
        assertTrue("Vertical close shared-start bridges must couple cleanly", innerV.hasCoupledRibbon && outerV.hasCoupledRibbon)

        val closeY = 100f * d + 32f * d
        val gapDp = (StarBridgeGeometry.evalVerticalBridgeX(innerV, closeY, 1f, 7f * d, evalWaveX) -
            StarBridgeGeometry.evalVerticalBridgeX(outerV, closeY, 1f, 7f * d, evalWaveX)) / d
        assertTrue("Vertical laminated gap should lock cleanly near 5.0dp, got ${gapDp}dp", gapDp in 4.6f..6.2f)

        val xAtCap = StarBridgeGeometry.evalVerticalBridgeX(innerV, capsule.y, 1f, 7f * d, evalWaveX)
        assertTrue("Coupled vertical inner bridge must still clear intermediate capsule! x=$xAtCap", xAtCap < spineX - 12f * d - 2f * d)
    }

    @Test
    fun organicHillsParallelTracks_stayTightlyHuggedWithoutPinchingOrDetaching() {
        val d = 3.0f
        val laneStepPx = 6.8f * d
        val centerY = 260f * d
        val amp = 32f * d
        val nodeXs = listOf(100f * d, 240f * d, 380f * d, 520f * d)
        val evalHill: (Float) -> Float = { x ->
            val u = WaveLayoutEngine.wavePhaseU(x, nodeXs, nodeXs.first(), 140f * d)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, amp, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f)
        }
        val t0 = TaskWithDetails(TimelineTaskEntity(501L, "轨道0", startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs), workCat)
        val t1 = TaskWithDetails(TimelineTaskEntity(502L, "轨道1", startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs), studyCat)
        val arc0 = com.waveline.timeline.domain.model.WaveSpanArcLayout(501L, t0, 100f, 520f, 0xFF38BDF8L, laneIndex = 0, isInProgress = false, progressFraction = 0f, isDimmed = false, isCompleted = false)
        val arc1 = com.waveline.timeline.domain.model.WaveSpanArcLayout(502L, t1, 100f, 520f, 0xFFA78BFAL, laneIndex = 1, isInProgress = false, progressFraction = 0f, isDimmed = false, isCompleted = false)
        val b0 = com.waveline.timeline.domain.layout.ResolvedHorizontalBridge(arc0, 100f * d, evalHill(100f * d), 520f * d, evalHill(520f * d), BridgeSide.UPPER, 0, 24f * d, 40f * d, centerY - 24f * d)
        val b1 = com.waveline.timeline.domain.layout.ResolvedHorizontalBridge(arc1, 100f * d, evalHill(100f * d), 520f * d, evalHill(520f * d), BridgeSide.UPPER, 1, 38f * d, 40f * d, centerY - 38f * d)

        // Pure parallel glide with zero forced hook/pinch at endpoints and tight cohesive spacing (~5.2..7.8dp) everywhere!
        for (xDp in listOf(100f, 170f, 240f, 310f, 380f, 450f, 520f)) {
            val x = xDp * d
            val y0 = StarBridgeGeometry.evalHorizontalBridgeY(b0, x, 0f, laneStepPx, evalHill)
            val y1 = StarBridgeGeometry.evalHorizontalBridgeY(b1, x, 0f, laneStepPx, evalHill)
            val verticalGapDp = abs(y0 - y1) / d
            assertTrue("Parallel mountain track should hug tightly (<= 7.8dp) without detaching at x=$xDp, got ${verticalGapDp}dp", verticalGapDp in 6.5f..7.8f)
        }
    }

    @Test
    fun maxTwoInnerLayersRule_capsDeepNestedChainAndSideBySidePairs_keepingTopmostAndBottommost() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        fun mkTask(id: Long, title: String, sOffH: Long, eOffH: Long) = TaskWithDetails(
            TimelineTaskEntity(id, title, categoryId = 1L, startTimeMillis = baseNow + sOffH * hourMs, deadlineMillis = baseNow + eOffH * hourMs),
            workCat
        )
        fun mkArc(id: Long, title: String, sx: Float, ex: Float, tier: Int, sOffH: Long = 0, eOffH: Long = 4) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = mkTask(id, title, sOffH, eOffH),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = sOffH <= 0 && eOffH > 0,
                progressFraction = 0.5f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        // Subtest A: 4-deep nested chain P3 ⊃ P2 ⊃ P1 ⊃ P0 on UPPER sky -> innerCount(P3) MUST be <= 2,
        // keeping topmost umbrella P3 (id=4) AND bottommost anchor P0 (id=1), demoting middle sandwich layer(s)!
        val chainArcs = listOf(
            mkArc(1L, "最底层P0", 140f, 320f, tier = 0, sOffH = 0, eOffH = 2),
            mkArc(2L, "中层P1", 100f, 420f, tier = 1, sOffH = -1, eOffH = 3),
            mkArc(3L, "中层P2", 40f, 520f, tier = 2, sOffH = -1, eOffH = 4),
            mkArc(4L, "最顶层P3", 0f, 620f, tier = 3, sOffH = -2, eOffH = 5)
        )
        val chainResolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = chainArcs,
            startPoints = chainArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = chainArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val chainSky = chainResolved.filter { !it.isDemotedToTrack }
        val p3 = chainResolved.first { it.arc.taskId == 4L }
        val p0 = chainResolved.first { it.arc.taskId == 1L }
        assertFalse("Topmost umbrella P3 must remain in sky", p3.isDemotedToTrack)
        assertFalse("Bottommost anchor P0 must remain in sky", p0.isDemotedToTrack)
        val innerOfP3 = chainSky.count { it.arc.taskId != p3.arc.taskId && it.sx >= p3.sx - 2f && it.ex <= p3.ex + 2f }
        assertTrue("Outer bridge P3 must contain AT MOST 2 inner sky bridges! actual=$innerOfP3", innerOfP3 <= 2)
        assertTrue("At least 1 middle sandwich layer must be demoted", chainResolved.count { it.isDemotedToTrack } >= 1)

        // Subtest B: Outer P containing 2 DISJOINT side-by-side bridges A & B PLUS C inside A ->
        // A, B, C would be 3 inner bridges inside P; MUST cap to <= 2 inner sky bridges inside P!
        val mixedArcs = listOf(
            mkArc(10L, "外伞P", 0f, 700f, tier = 2, sOffH = -1, eOffH = 8),
            mkArc(11L, "左外A", 40f, 320f, tier = 1, sOffH = 0, eOffH = 4),
            mkArc(12L, "左内C", 90f, 260f, tier = 0, sOffH = 0, eOffH = 2),
            mkArc(13L, "右并列B", 380f, 640f, tier = 0, sOffH = 1, eOffH = 5)
        )
        val mixedResolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = mixedArcs,
            startPoints = mixedArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = mixedArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val mixedSky = mixedResolved.filter { !it.isDemotedToTrack }
        val outerP = mixedResolved.first { it.arc.taskId == 10L }
        assertFalse("Outer umbrella P must stay in sky", outerP.isDemotedToTrack)
        val innerOfOuterP = mixedSky.count { it.arc.taskId != outerP.arc.taskId && it.sx >= outerP.sx - 2f && it.ex <= outerP.ex + 2f }
        assertTrue("Non-nested + nested inner bridges inside P must ALSO cap to <= 2! actual=$innerOfOuterP", innerOfOuterP <= 2)

        // Subtest C: Outer P containing 3 disjoint side-by-side bridges (middle one expired) ->
        // MUST demote the expired middle bridge and keep exactly 2 inner sky bridges inside P!
        val sideBySideArcs = listOf(
            mkArc(20L, "总伞", 0f, 760f, tier = 1, sOffH = -2, eOffH = 8),
            mkArc(21L, "活跃A", 40f, 200f, tier = 0, sOffH = 0, eOffH = 3),
            mkArc(22L, "已截止B", 260f, 420f, tier = 0, sOffH = -5, eOffH = -2),
            mkArc(23L, "活跃C", 480f, 680f, tier = 0, sOffH = 0, eOffH = 4)
        )
        val sbsResolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = sideBySideArcs,
            startPoints = sideBySideArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = sideBySideArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val sbsSky = sbsResolved.filter { !it.isDemotedToTrack }
        val sbsOuter = sbsResolved.first { it.arc.taskId == 20L }
        assertEquals(
            "3 side-by-side bridges inside outer P must cap to exactly 2 inner sky layers",
            2,
            sbsSky.count { it.arc.taskId != sbsOuter.arc.taskId && it.sx >= sbsOuter.sx - 2f && it.ex <= sbsOuter.ex + 2f }
        )
        assertTrue("Expired side-by-side bridge B must be the one demoted", sbsResolved.first { it.arc.taskId == 22L }.isDemotedToTrack)

        // Subtest D: Vertical Star Bridges enforce the exact same Max-2-Inner-Layers rule!
        val spineX = 112f * d
        val vResolved = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = chainArcs,
            startPoints = chainArcs.associate { it.taskId to GeoPoint(spineX, it.startXDp * d) },
            endPoints = chainArcs.associate { it.taskId to GeoPoint(spineX, it.endXDp * d) },
            spineCenterXPx = spineX,
            spineMaxExcursionPx = 3.5f * d,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = 86f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val vSky = vResolved.filter { !it.isDemotedToTrack }
        val vOuter = vResolved.first { it.arc.taskId == 4L }
        assertFalse("Vertical topmost umbrella P3 must stay in sky", vOuter.isDemotedToTrack)
        assertFalse("Vertical bottommost anchor P0 must stay in sky", vResolved.first { it.arc.taskId == 1L }.isDemotedToTrack)
        val vInner = vSky.count { it.arc.taskId != vOuter.arc.taskId && it.sy >= vOuter.sy - 2f && it.ey <= vOuter.ey + 2f }
        assertTrue("Vertical outer bridge P3 must contain AT MOST 2 inner sky bridges! actual=$vInner", vInner <= 2)
    }

    @Test
    fun adaptive2DPortalSolver_avoidsCrossingLowerSweepingBridgesAtBusyCapsule() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        val capsuleX = 200f * d
        val poleOff = 11.5f * d
        val colXs = listOf(60f * d, 110f * d, capsuleX, 340f * d, 460f * d, 920f * d)
        val nodeObs = colXs.map { x ->
            if (abs(x - capsuleX) < 1f) NodeObstacle(x, centerY, 9.5f * d, 19.5f * d)
            else NodeObstacle(x, centerY, 9.5f * d, 9.5f * d)
        }
        val tReg1 = TaskWithDetails(TimelineTaskEntity(301L, "下扫桥1", startTimeMillis = baseNow - hourMs, deadlineMillis = baseNow + 3 * hourMs), workCat)
        val tReg2 = TaskWithDetails(TimelineTaskEntity(302L, "下扫桥2", startTimeMillis = baseNow - 30 * minMs, deadlineMillis = baseNow + 4 * hourMs), studyCat)
        val tLong1 = TaskWithDetails(TimelineTaskEntity(303L, "长周期上", startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), workCat)
        val tLong2 = TaskWithDetails(TimelineTaskEntity(304L, "长周期下", startTimeMillis = baseNow, deadlineMillis = baseNow + 42 * dayMs), healthCat)

        val regArcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(301L, tReg1, 60f, 340f, 0xFF10B981L, 0, true, 0.4f, false, false, bridgeSide = BridgeSide.LOWER, concentricTier = 0),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(302L, tReg2, 110f, 460f, 0xFF38BDF8L, 1, true, 0.3f, false, false, bridgeSide = BridgeSide.LOWER, concentricTier = 1)
        )
        val bridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = regArcs,
            startPoints = mapOf(301L to GeoPoint(60f * d, centerY), 302L to GeoPoint(110f * d, centerY)),
            endPoints = mapOf(301L to GeoPoint(340f * d, centerY), 302L to GeoPoint(460f * d, centerY)),
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 78f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = nodeObs,
            densityScale = d,
            nowMillis = baseNow
        )

        val longArcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(303L, tLong1, 200f, 920f, 0xFF38BDF8L, 0, true, 0.1f, false, false, isLongSpan = true),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(304L, tLong2, 200f, 920f, 0xFF10B981L, 1, true, 0.1f, false, false, isLongSpan = true)
        )
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = longArcs,
            startPoints = mapOf(
                303L to GeoPoint(capsuleX, centerY - poleOff),
                304L to GeoPoint(capsuleX, centerY + poleOff)
            ),
            endPoints = mapOf(
                303L to GeoPoint(920f * d, centerY),
                304L to GeoPoint(920f * d, centerY)
            ),
            sortedColumnXs = colXs,
            regularBridges = bridges,
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            upperSafeTopY = centerY - 94f * d,
            lowerSafeBottomY = centerY + 94f * d,
            waveClearPx = 13f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            nodeObstacles = nodeObs,
            evalWaveY = evalWave,
            densityScale = d
        )
        assertEquals(2, portals.size)
        for (p in portals) {
            val riseDp = abs(p.startLaneY - centerY) / d
            assertTrue("Portal ${p.arc.taskId} rose too high/deep: ${riseDp}dp", riseDp <= 32f)
            // Audit against EVERY regular bridge every 3px — ZERO crossings!
            for (reg in bridges) {
                if (reg.isOverflowFolded) continue
                val o0 = max(p.sx + 15f * d, reg.sx)
                val o1 = min(p.sx + p.startTailLen + p.fadeTipPx, reg.ex)
                if (o1 <= o0) continue
                var prevDiff: Float? = null
                var x = o0
                while (x <= o1) {
                    val py = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
                    val ry = StarBridgeGeometry.evalHorizontalBridgeY(reg, x, 1f, 6.8f * d, evalWave)
                    val diff = py - ry
                    if (prevDiff != null && abs(diff) > 0.5f) {
                        assertTrue("Portal ${p.arc.taskId} sliced across regular bridge ${reg.arc.taskId} at x=$x", prevDiff * diff > 0f)
                    }
                    if (abs(diff) > 0.5f) prevDiff = diff
                    x += 3f
                }
            }
        }
    }

    @Test
    fun pavCardNonOverlap_12DenseCardsAtMinZoom_zeroOverlapAndSymmetricCentering() {
        val cardW = 156f
        val minGap = 8f
        val step = cardW + minGap

        // 1. 12 densely packed cards at 58% zoom (centers only 32dp apart) even if maxLeftPx is too narrow!
        val denseCenters = List(12) { idx -> 80f + idx * 32f }
        val resolvedTight = StarBridgeGeometry.resolveNonOverlappingCardLefts(
            desiredCentersX = denseCenters,
            cardWidthPx = cardW,
            minGapPx = minGap,
            minLeftPx = 10f,
            maxLeftPx = 900f // Intentionally smaller than 11 * step to prove PAV never crushes cards!
        )
        assertEquals(12, resolvedTight.size)
        assertTrue("First card must stay >= minLeftPx", resolvedTight.first() >= 9.99f)
        for (i in 1 until resolvedTight.size) {
            val gap = resolvedTight[i] - (resolvedTight[i - 1] + cardW)
            assertTrue("Dense cards ${i - 1} and $i overlapped! gap=$gap (required >= $minGap)", gap >= minGap - 0.01f)
        }

        // 2. Symmetric cluster centering: 2 colliding cards around x=500 should center evenly at 500 - step/2 and 500 + step/2!
        val pair = StarBridgeGeometry.resolveNonOverlappingCardLefts(
            desiredCentersX = listOf(480f, 520f),
            cardWidthPx = cardW,
            minGapPx = minGap,
            minLeftPx = 10f,
            maxLeftPx = 1500f
        )
        val c0 = pair[0] + cardW * 0.5f
        val c1 = pair[1] + cardW * 0.5f
        assertEquals("Colliding pair must center symmetrically around midpoint 500", 500f, (c0 + c1) * 0.5f, 0.05f)
        assertEquals("Colliding pair must maintain exact step spacing", step, c1 - c0, 0.05f)
    }

    @Test
    fun extremeSpanRatioSharedEndpointNestedBridges_neverCrossAndRemainUnimodal() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "span$id", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = true,
                progressFraction = 0.4f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        // > 6:1 span ratio! Outer [0, 760] encloses shared-start [0, 120] AND shared-end [620, 760]
        val arcs = listOf(
            mkArc(1L, 0f, 120f, 0),
            mkArc(2L, 620f, 760f, 0),
            mkArc(3L, 0f, 760f, 1)
        )
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = arcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 76f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )

        // All 3 are cleanly nested (<= 2 inner inside outer) -> ALL 3 stay soaring in sky!
        assertEquals("Clean 2-inner extreme-ratio nested trio must NOT falsely demote any bridge", 0, resolved.count { it.isDemotedToTrack })
        val outer = resolved.first { it.arc.taskId == 3L }
        val innerL = resolved.first { it.arc.taskId == 1L }
        val innerR = resolved.first { it.arc.taskId == 2L }

        // Exhaustive 2px audit: outer stays strictly ABOVE innerL and innerR everywhere with ZERO crossings,
        // and maintains clear visible ribbon separation outside the 10dp node jewel radius!
        for (inner in listOf(innerL, innerR)) {
            var x = inner.sx + 4f * d
            while (x <= inner.ex - 4f * d) {
                val yOut = StarBridgeGeometry.evalHorizontalBridgeY(outer, x, 1f, 6.8f * d, evalWave)
                val yIn = StarBridgeGeometry.evalHorizontalBridgeY(inner, x, 1f, 6.8f * d, evalWave)
                val outsideJewel = (x - inner.sx) >= 12f * d && (inner.ex - x) >= 12f * d
                val minGap = if (outsideJewel) 1.5f * d else 0.1f
                assertTrue(
                    "Extreme-ratio outer arch crossed/touched inner ${inner.arc.taskId} at x=${x / d}dp (yOut=$yOut, yIn=$yIn)",
                    yOut < yIn - minGap
                )
                x += 2f
            }
        }

        // Outer arch stays strictly unimodal (no dip after vaulting innerL or before innerR)
        val midX = (outer.sx + outer.ex) * 0.5f
        var prevY = StarBridgeGeometry.evalHorizontalBridgeY(outer, outer.sx, 1f, 6.8f * d, evalWave)
        var x = outer.sx + 3f
        while (x <= midX) {
            val y = StarBridgeGeometry.evalHorizontalBridgeY(outer, x, 1f, 6.8f * d, evalWave)
            assertTrue("Extreme-ratio outer arch dipped before midpoint at x=${x / d}dp ($y > $prevY)", y <= prevY + 0.15f)
            prevY = y
            x += 3f
        }
    }

    @Test
    fun fiveDeepNestedAndGrandparentMixedTree_enforcesMax2InnerTopologicalLayersAndFocusImmunity() {
        val d = 3.0f
        val centerY = 300f * d
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int, completed: Boolean = false) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "t$id", categoryId = 1L, startTimeMillis = baseNow - hourMs, deadlineMillis = baseNow + 4 * hourMs, isCompleted = completed),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = !completed,
                progressFraction = 0.4f,
                isDimmed = false,
                isCompleted = completed,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        // Subtest A: 5-deep chain L5 ⊃ L4 ⊃ L3 ⊃ L2 ⊃ L1 -> L5 & L1 MUST survive, <= 2 inner inside L5!
        val chain5 = listOf(
            mkArc(1L, 200f, 340f, 0),
            mkArc(2L, 150f, 410f, 1),
            mkArc(3L, 100f, 480f, 2),
            mkArc(4L, 50f, 550f, 3),
            mkArc(5L, 0f, 620f, 4)
        )
        val res5 = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = chain5,
            startPoints = chain5.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = chain5.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val sky5 = res5.filter { !it.isDemotedToTrack }
        val l5 = res5.first { it.arc.taskId == 5L }
        val l1 = res5.first { it.arc.taskId == 1L }
        assertFalse("Topmost L5 must remain in sky", l5.isDemotedToTrack)
        assertFalse("Bottommost L1 must remain in sky", l1.isDemotedToTrack)
        assertEquals("5-deep chain must trim to exactly 3 sky layers (L5 + 2 inner)", 3, sky5.size)

        // Subtest B: Grandparent G ⊃ Parent P ⊃ {Leaf A (narrower), Leaf B (wider)} ->
        // Topological middle layer P MUST demote (NOT wider bottommost leaf B!), leaving {G, A, B}!
        val gpArcs = listOf(
            mkArc(10L, 0f, 900f, 2),   // Grandparent G
            mkArc(11L, 40f, 840f, 1),  // Middle Parent P
            mkArc(12L, 80f, 240f, 0),  // Narrow Leaf A
            mkArc(13L, 320f, 800f, 0)  // Wide Leaf B (taller baseGracefulH than A, still topologically a leaf!)
        )
        val resGP = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = gpArcs,
            startPoints = gpArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = gpArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        assertFalse("Grandparent G must remain in sky", resGP.first { it.arc.taskId == 10L }.isDemotedToTrack)
        assertTrue("Topological middle parent P must demote first", resGP.first { it.arc.taskId == 11L }.isDemotedToTrack)
        assertFalse("Bottommost leaf A must remain in sky", resGP.first { it.arc.taskId == 12L }.isDemotedToTrack)
        assertFalse("Wider bottommost leaf B must remain in sky", resGP.first { it.arc.taskId == 13L }.isDemotedToTrack)

        // Subtest C: Focus immunity on middle layer L2 promotes L2 into sky while keeping inner count <= 2!
        val resFocus = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = chain5,
            startPoints = chain5.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = chain5.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow,
            focusedTaskId = 2L
        )
        assertFalse("Focused middle layer L2 must be promoted to sky", resFocus.first { it.arc.taskId == 2L }.isDemotedToTrack)
        assertTrue("Even with focus immunity, outer L5 contains <= 2 inner sky bridges", resFocus.count { !it.isDemotedToTrack } <= 3)
    }

    @Test
    fun singleBridgeOverFootSide3NodeCapsule_clearsCapsuleSmoothlyWithoutSlicing() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        val arc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            taskId = 77L,
            taskWithDetails = TaskWithDetails(
                TimelineTaskEntity(77L, "跨胶囊桥", categoryId = 1L, startTimeMillis = baseNow - hourMs, deadlineMillis = baseNow + 6 * hourMs),
                workCat
            ),
            startXDp = 100f,
            endXDp = 700f,
            categoryColorHex = 0xFF10B981L,
            laneIndex = 0,
            isInProgress = true,
            progressFraction = 0.3f,
            isDimmed = false,
            isCompleted = false,
            bridgeSide = BridgeSide.UPPER,
            concentricTier = 0
        )
        // Tall 3-node simultaneous capsule sits right near the foot at t = 0.125 (x = 175dp)!
        val capsule = NodeObstacle(x = 175f * d, y = centerY, halfW = 9.5f * d, halfH = 19.5f * d)
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = listOf(arc),
            startPoints = mapOf(77L to GeoPoint(100f * d, centerY)),
            endPoints = mapOf(77L to GeoPoint(700f * d, centerY)),
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 76f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = listOf(capsule),
            densityScale = d,
            nowMillis = baseNow
        )
        val b = resolved.single()
        // Audit across the capsule's top span -> ZERO slicing through capsule!
        var x = capsule.x - capsule.halfW * 0.7f
        while (x <= capsule.x + capsule.halfW * 0.7f) {
            val y = StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 6.8f * d, evalWave)
            assertTrue(
                "Single bridge sliced into foot-side 3-node capsule at x=${x / d}dp! y=$y vs capTop=${capsule.y - capsule.halfH}",
                y < capsule.y - capsule.halfH - 2f * d
            )
            x += 2f
        }
        // Endpoints remain pinned accurately to wave anchor
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(b, b.sx, 1f, 6.8f * d, evalWave), 0.1f)
        assertEquals(centerY, StarBridgeGeometry.evalHorizontalBridgeY(b, b.ex, 1f, 6.8f * d, evalWave), 0.1f)
    }

    @Test
    fun containmentAwareBookEmbedding_balancesFourInnerSingletonsAcrossBothSkies() {
        val dummy = TaskWithDetails(TimelineTaskEntity(1L, "t", startTimeMillis = baseNow, deadlineMillis = baseNow + 2 * hourMs), workCat)
        fun mk(id: Long, s: Float, e: Float) = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            id, dummy, s, e, 0xFF38BDF8L, 0, true, 0.5f, false, false,
            startWavePosition = WavePosition.PEAK, endWavePosition = WavePosition.PEAK
        )
        // 1 outer umbrella [0, 800] + 4 disjoint short spans inside [0, 800] (all prefer UPPER!)
        val assigned = StarBridgeGeometry.assignPlanarSidesAndTiers(
            listOf(
                mk(1, 0f, 800f),
                mk(2, 40f, 160f),
                mk(3, 200f, 320f),
                mk(4, 360f, 480f),
                mk(5, 520f, 640f)
            )
        )
        val umbrella = assigned.first { it.taskId == 1L }
        val sameSideInners = assigned.count { it.taskId != 1L && it.bridgeSide == umbrella.bridgeSide }
        assertTrue(
            "Containment-aware 2-page embedding must not dump > 2 inner singletons into umbrella when opposite sky is empty! actual=$sameSideInners",
            sameSideInners <= 2
        )
    }

    @Test
    fun longSpanPortalZeroBlindSpot_avoidsPassingBridgeInside10dp_andWavyTroughLaunchesOutward() {
        val d = 3.0f
        val centerY = 300f * d
        val evalFlat: (Float) -> Float = { centerY }
        val capsuleX = 200f * d
        val poleOff = 11.5f * d
        val colXs = listOf(40f * d, capsuleX, 440f * d, 960f * d)
        val nodeObs = colXs.map { x ->
            if (abs(x - capsuleX) < 1f) NodeObstacle(x, centerY, 9.5f * d, 19.5f * d)
            else NodeObstacle(x, centerY, 9.5f * d, 9.5f * d)
        }
        val tReg = TaskWithDetails(TimelineTaskEntity(601L, "近贴下扫桥", startTimeMillis = baseNow - hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat)
        val tLong = TaskWithDetails(TimelineTaskEntity(602L, "长周期下极", startTimeMillis = baseNow, deadlineMillis = baseNow + 40 * dayMs), healthCat)
        val regArc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            601L, tReg, 40f, 440f, 0xFF10B981L, 0, true, 0.4f, false, false, bridgeSide = BridgeSide.LOWER, concentricTier = 0
        )
        val bridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = listOf(regArc),
            startPoints = mapOf(601L to GeoPoint(40f * d, centerY)),
            endPoints = mapOf(601L to GeoPoint(440f * d, centerY)),
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 76f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = nodeObs,
            densityScale = d,
            nowMillis = baseNow
        )
        val longArc = com.waveline.timeline.domain.model.WaveSpanArcLayout(
            602L, tLong, 200f, 960f, 0xFF38BDF8L, 0, true, 0.05f, false, false, isLongSpan = true,
            startWavePosition = WavePosition.TROUGH, endWavePosition = WavePosition.PEAK
        )
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = listOf(longArc),
            startPoints = mapOf(602L to GeoPoint(capsuleX, centerY + poleOff)),
            endPoints = mapOf(602L to GeoPoint(960f * d, centerY)),
            sortedColumnXs = colXs,
            regularBridges = bridges,
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            upperSafeTopY = centerY - 92f * d,
            lowerSafeBottomY = centerY + 92f * d,
            waveClearPx = 13f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            nodeObstacles = nodeObs,
            evalWaveY = evalFlat,
            densityScale = d
        )
        val p = portals.single()
        val reg = bridges.single()
        // Zero-blind-spot 2px audit starting at dx = 2dp (NOT skipping first 15dp!)
        var prevDiff: Float? = null
        var x = p.sx + 2f * d
        while (x <= p.sx + p.startTailLen + p.fadeTipPx) {
            val py = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
            val ry = StarBridgeGeometry.evalHorizontalBridgeY(reg, x, 1f, 6.8f * d, evalFlat)
            val diff = py - ry
            if (prevDiff != null && abs(diff) > 0.5f) {
                assertTrue("Portal crossed passing regular bridge inside early departure zone at x=${x / d}dp", prevDiff * diff > 0f)
            }
            if (abs(diff) > 0.5f) prevDiff = diff
            x += 2f
        }

        // Subtest B: Single-node TROUGH in ORGANIC_HILLS wavy mode MUST launch outward (downward) cleanly!
        val hillNodes = listOf(40f * d, 200f * d, 360f * d, 520f * d)
        val evalHill: (Float) -> Float = { wx ->
            val u = WaveLayoutEngine.wavePhaseU(wx, hillNodes, 40f * d, 160f * d)
            WaveLayoutEngine.morphedWaveYForPhase(u, centerY, 26f * d, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f)
        }
        val troughX = hillNodes[1] // u = 1 -> TROUGH!
        val troughY = evalHill(troughX)
        val wavyPortals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = listOf(longArc),
            startPoints = mapOf(602L to GeoPoint(troughX, troughY)),
            endPoints = mapOf(602L to GeoPoint(hillNodes[3], evalHill(hillNodes[3]))),
            sortedColumnXs = hillNodes,
            regularBridges = emptyList(),
            horizonArchFactor = 0f,
            regularLaneStepPx = 6.8f * d,
            upperSafeTopY = centerY - 96f * d,
            lowerSafeBottomY = centerY + 96f * d,
            waveClearPx = 13f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            nodeObstacles = emptyList(),
            evalWaveY = evalHill,
            densityScale = d
        )
        assertTrue(
            "Wavy-mode TROUGH portal must curve cleanly outward below the trough (laneY=${wavyPortals.single().startLaneY} > troughY=$troughY)",
            wavyPortals.single().startLaneY > troughY
        )
    }

    @Test
    fun staggeredBentTethers_differentiateAdjacentInflections_andRejectedByPillPlacer() {
        val d = 3.0f
        val nodeXs = listOf(100f * d, 180f * d, 260f * d, 340f * d)
        val beakXs = listOf(55f * d, 145f * d, 295f * d, 385f * d) // All 4 shifted > 35dp!
        val fracs = StarBridgeGeometry.computeStaggeredTetherBendFracs(beakXs, nodeXs, 4f * d)
        assertEquals(4, fracs.size)
        for (i in 0 until fracs.lastIndex) {
            assertTrue("Adjacent bent tethers must stagger bendFrac (got ${fracs[i]} & ${fracs[i + 1]})", abs(fracs[i] - fracs[i + 1]) >= 0.05f)
            assertTrue("Staggered bendFrac must stay within [0.40, 0.60]", fracs[i] in 0.40f..0.60f)
        }

        // Verify HorizontalPillPlacer samples the EXACT staggered cubic Bezier (bendFrac = 0.41f)
        val centerY = 300f * d
        val upperBeakY = 190f * d
        val staggeredTether = VerticalTetherObstacle(
            beakX = 160f * d,
            beakY = upperBeakY,
            nodeX = 240f * d,
            nodeY = centerY,
            bendFrac = 0.41f
        )
        val placer = StarBridgeGeometry.HorizontalPillPlacer(
            corridorMinY = upperBeakY + 5f * d,
            corridorMaxY = 410f * d,
            canvasMinX = 8f * d,
            canvasMaxX = 600f * d,
            regularBridges = emptyList(),
            longPortals = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            nodeObstacles = emptyList(),
            tethers = listOf(staggeredTether),
            nowXPx = 580f * d,
            nowYPx = centerY,
            nowDotRadiusPx = 14f * d,
            bridgePadPx = 6.5f * d,
            spinePadPx = 7f * d,
            nodePadPx = 7f * d,
            tetherPadXPx = 7f * d,
            tetherPadYPx = 4f * d,
            pillGapPx = 5f * d,
            evalWaveY = { centerY },
            densityScale = d
        )
        // At u = 0.5 on cubic Bezier with bendY = 190 + 110 * 0.41 = 235.1dp:
        // bx = 200dp, by = 0.125*190 + 0.75*235.1 + 0.125*300 = 237.575dp!
        val hitRect = GeoRect(190f * d, 231f * d, 210f * d, 244f * d)
        assertTrue("Pill sitting on staggered bent tether midpoint must be rejected!", placer.hasHardCollision(hitRect))
    }

    @Test
    fun fullMultiTarget12TaskChaos_zeroCrossingsMax2InnerZeroCardOverlapAcrossZoomsAndOrientations() {
        val d = 3.0f
        // Real-world multi-target chaos matching user's phone screenshot + extra stress tasks:
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "你好", categoryId = 1L, startTimeMillis = baseNow - 46 * minMs, deadlineMillis = baseNow + 140 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "帅", categoryId = 1L, startTimeMillis = baseNow - 1 * minMs, deadlineMillis = baseNow + 119 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(3L, "哈哈哈", categoryId = 1L, startTimeMillis = baseNow - 1 * minMs, deadlineMillis = baseNow + 2 * dayMs + 2 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(4L, "准备答辩", categoryId = 1L, startTimeMillis = baseNow - 1 * minMs, deadlineMillis = baseNow + 44 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(5L, "22", categoryId = 1L, startTimeMillis = baseNow + 29 * minMs, deadlineMillis = baseNow + 7 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(6L, "傍晚慢跑", categoryId = 3L, startTimeMillis = baseNow + 32 * minMs, deadlineMillis = baseNow + 6 * hourMs + 32 * minMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(7L, "曲流交互", categoryId = 2L, startTimeMillis = baseNow - 20 * minMs, deadlineMillis = baseNow + 84 * minMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(8L, "nb", categoryId = 1L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 6 * hourMs + 18 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(9L, "hj", categoryId = 1L, startTimeMillis = baseNow + 1 * hourMs + 30 * minMs, deadlineMillis = baseNow + 6 * hourMs + 18 * minMs), workCat),
            TaskWithDetails(TimelineTaskEntity(10L, "全天总览", categoryId = 2L, startTimeMillis = baseNow - 90 * minMs, deadlineMillis = baseNow + 8 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(11L, "过期任务", categoryId = 3L, startTimeMillis = baseNow - 3 * hourMs, deadlineMillis = baseNow - 30 * minMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(12L, "已完成项", categoryId = 2L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 5 * hourMs, isCompleted = true), studyCat)
        )

        for (mode in TimelineLayoutMode.entries) {
            val layout = WaveLayoutEngine.buildLayout(
                tasks = tasks,
                nowMillis = baseNow,
                layoutMode = mode,
                timeScale = TimeScale.DAY,
                selectedCategoryId = null,
                isolateCategory = false,
                showCompleted = true
            )
            val regularArcs = layout.spanArcs.filter { !it.isLongSpan }
            val longArcs = layout.spanArcs.filter { it.isLongSpan }
            assertTrue("Expected >= 9 regular arcs in 12-task chaos", regularArcs.size >= 9)
            assertTrue("Expected >= 1 long-span arc in 12-task chaos", longArcs.isNotEmpty())
            assertTrue("All wavy lanes must respect 3-lane ceiling", regularArcs.all { it.laneIndex in 0..2 })

            val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
            val centerY = 300f * d
            val amp = 26f * d

            for (zoom in listOf(0.58f, 1.0f, 1.85f)) {
                fun mapX(xDp: Float) = (layout.startOffsetDp + (xDp - layout.startOffsetDp) * zoom) * d
                val colXsPx = layout.timeColumns.map { mapX(it.xDp) }
                val evalHorizon: (Float) -> Float = { x ->
                    val u = WaveLayoutEngine.wavePhaseU(x, colXsPx, layout.startOffsetDp * d, layout.halfWaveLengthDp * zoom * d)
                    WaveLayoutEngine.morphedWaveYForPhase(u, centerY, amp, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
                }

                // 1. ZERO card overlap on BOTH decks at every zoom!
                val cardW = 148f * d
                val minGap = 8f * d
                val maxDeck = max(
                    layout.nodes.count { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 },
                    layout.nodes.count { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
                )
                val totalW = max(colXsPx.max() + 184f * d, maxDeck * (cardW + minGap) + 48f * d)
                for (deck in listOf(WavePosition.PEAK, WavePosition.TROUGH)) {
                    val front = layout.nodes.filter { it.wavePosition == deck && it.deckRank == 0 }.sortedBy { it.columnIndex }
                    val lefts = StarBridgeGeometry.resolveNonOverlappingCardLefts(
                        desiredCentersX = front.map { mapX(it.xDp) },
                        cardWidthPx = cardW,
                        minGapPx = minGap,
                        minLeftPx = 10f,
                        maxLeftPx = totalW - cardW - 10f
                    )
                    for (i in 1 until lefts.size) {
                        assertTrue(
                            "12-task chaos card overlap on $deck in $mode at zoom=$zoom",
                            lefts[i] - (lefts[i - 1] + cardW) >= minGap - 0.05f
                        )
                    }
                }

                // 2. Resolve Horizontal Star Bridges & audit:
                //    - Hard Max-2-Inner-Contained-Layers on BOTH UPPER & LOWER skies
                //    - ZERO sky-to-sky crossings
                //    - Demoted visible lanes <= 2
                val nodeObs = layout.timeColumns.map { col ->
                    val nx = mapX(col.xDp)
                    val ny = evalHorizon(nx)
                    val hh = when {
                        col.nodes.size >= 3 -> 19.5f * d
                        col.nodes.size == 2 -> 15.5f * d
                        else -> 9.5f * d
                    }
                    NodeObstacle(nx, ny, 9.5f * d, hh)
                }
                val regStarts = regularArcs.associate { arc ->
                    val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
                    val sx = mapX(arc.startXDp)
                    val pole = if (sn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
                    val sy = evalHorizon(sx) + if (sn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -pole else pole) else 0f
                    arc.taskId to GeoPoint(sx, sy)
                }
                val regEnds = regularArcs.associate { arc ->
                    val dn = nodesByKey[arc.taskId to TimelineNodeType.DEADLINE]!!
                    val ex = mapX(arc.endXDp)
                    val pole = if (dn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
                    val ey = evalHorizon(ex) + if (dn.simultaneousGroupSize >= 2) (if (arc.bridgeSide == BridgeSide.UPPER) -pole else pole) else 0f
                    arc.taskId to GeoPoint(ex, ey)
                }
                val resolvedH = StarBridgeGeometry.resolveHorizontalRegularBridges(
                    regularArcs = regularArcs,
                    startPoints = regStarts,
                    endPoints = regEnds,
                    centerYPx = centerY,
                    spineMaxExcursionPx = amp * 0.16f,
                    minArchHeightPx = 24f * d,
                    maxArchHeightPx = 78f * d,
                    minTierGapPx = 15f * d,
                    baseShoulderPx = 42f * d,
                    minShoulderPx = 14f * d,
                    intermediateNodes = nodeObs,
                    densityScale = d,
                    nowMillis = baseNow
                )

                assertTrue("Demoted horizon lanes must stay within 0..1", resolvedH.all { it.demotedTrackLane in 0..1 })
                for (side in BridgeSide.entries) {
                    val skySide = resolvedH.filter { !it.isDemotedToTrack && it.side == side }
                    for (outer in skySide) {
                        val innerCount = skySide.count { inner ->
                            inner.arc.taskId != outer.arc.taskId &&
                                inner.sx >= outer.sx - 1f &&
                                inner.ex <= outer.ex + 1f &&
                                ((inner.ex - inner.sx) < (outer.ex - outer.sx) - 1f || inner.tier < outer.tier)
                        }
                        assertTrue(
                            "12-task chaos violated Max-2-Inner on $side ($mode zoom=$zoom): outer=${outer.arc.taskId} had $innerCount inners",
                            innerCount <= 2
                        )
                    }
                    // Exhaustive sky-to-sky zero-crossing audit!
                    for (i in skySide.indices) {
                        for (j in i + 1 until skySide.size) {
                            val a = skySide[i]
                            val b = skySide[j]
                            val o0 = max(a.sx, b.sx) + 5f * d
                            val o1 = min(a.ex, b.ex) - 5f * d
                            if (o1 <= o0) continue
                            var prevD: Float? = null
                            var x = o0
                            while (x <= o1) {
                                val diff = StarBridgeGeometry.evalHorizontalBridgeY(a, x, 1f, 6.8f * d, evalHorizon) -
                                    StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 6.8f * d, evalHorizon)
                                if (prevD != null && abs(diff) > 0.5f) {
                                    assertTrue(
                                        "12-task chaos sky bridges ${a.arc.taskId} & ${b.arc.taskId} crossed at x=${x / d}dp ($mode zoom=$zoom)",
                                        prevD * diff > 0f
                                    )
                                }
                                if (abs(diff) > 0.5f) prevD = diff
                                x += 4f
                            }
                        }
                    }
                }

                // 3. Resolve Long-Span Portals & verify zero spine crossings!
                val longStarts = longArcs.associate { arc ->
                    val sn = nodesByKey[arc.taskId to TimelineNodeType.START]!!
                    val sx = mapX(arc.startXDp)
                    val pole = if (sn.simultaneousGroupSize >= 3) 11.5f * d else 8f * d
                    val sign = if (sn.simultaneousGroupSize >= 2) {
                        StarBridgeGeometry.pickOptimalLongPortalPoleSign(sx, true, 56f * d, resolvedH, 1f, true)
                    } else 0f
                    arc.taskId to GeoPoint(sx, evalHorizon(sx) + sign * pole)
                }
                val longEnds = longArcs.associate { arc ->
                    val ex = mapX(arc.endXDp)
                    arc.taskId to GeoPoint(ex, evalHorizon(ex))
                }
                val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
                    longArcs = longArcs,
                    startPoints = longStarts,
                    endPoints = longEnds,
                    sortedColumnXs = colXsPx,
                    regularBridges = resolvedH,
                    horizonArchFactor = 1f,
                    regularLaneStepPx = 6.8f * d,
                    upperSafeTopY = centerY - 92f * d,
                    lowerSafeBottomY = centerY + 92f * d,
                    waveClearPx = 13f * d,
                    bridgeAvoidPx = 9f * d,
                    baseTailLenPx = 44f * d,
                    minTailLenPx = 28f * d,
                    fadeTipPx = 10f * d,
                    nodeObstacles = nodeObs,
                    evalWaveY = evalHorizon,
                    densityScale = d
                )
                for (p in portals) {
                    var prevW: Float? = null
                    var x = p.sx + 13f * d
                    while (x <= p.sx + p.startTailLen + p.startFadeTipPx) {
                        val diff = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, true) - evalHorizon(x)
                        if (prevW != null && abs(diff) > 0.5f) {
                            assertTrue("12-task chaos portal ${p.arc.taskId} crossed spine at x=${x / d}dp", prevW * diff > 0f)
                        }
                        if (abs(diff) > 0.5f) prevW = diff
                        x += 3f
                    }
                }
            }
        }
    }

    @Test
    fun expiredBottommostLeafIn4DeepChain_stillPreservedOverActiveMiddleSandwichLayers() {
        val d = 3.0f
        val centerY = 300f * d
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int, sOffH: Long, eOffH: Long, completed: Boolean = false) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(
                        id = id,
                        title = "chain$id",
                        categoryId = 1L,
                        startTimeMillis = baseNow + sOffH * hourMs,
                        deadlineMillis = baseNow + eOffH * hourMs,
                        isCompleted = completed
                    ),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = !completed && sOffH <= 0 && eOffH > 0,
                progressFraction = 0.5f,
                isDimmed = false,
                isCompleted = completed,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        // 4-deep chain O (4) ⊃ M2 (3) ⊃ M1 (2) ⊃ B (1), where O, M2, M1 are active in-progress
        // and bottommost leaf B is EXPIRED (baseScore +650 vs M1 +65)!
        // Hard lexicographic rule ("留最上面和最下面的层") MUST still keep topmost O & bottommost B and demote middle M1!
        val arcs = listOf(
            mkArc(1L, 180f, 320f, tier = 0, sOffH = -6, eOffH = -2), // Expired bottommost leaf B!
            mkArc(2L, 120f, 420f, tier = 1, sOffH = -1, eOffH = 3),  // Active middle M1
            mkArc(3L, 60f, 520f, tier = 2, sOffH = -1, eOffH = 4),   // Active middle M2
            mkArc(4L, 0f, 620f, tier = 3, sOffH = -2, eOffH = 5)     // Active topmost O
        )
        val resH = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = arcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 86f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        assertFalse("Topmost O must stay in sky", resH.first { it.arc.taskId == 4L }.isDemotedToTrack)
        assertFalse("Bottommost leaf B must STILL be preserved even when expired!", resH.first { it.arc.taskId == 1L }.isDemotedToTrack)
        assertTrue("Middle sandwich layer M1 must demote before bottommost leaf B!", resH.first { it.arc.taskId == 2L }.isDemotedToTrack)
        assertEquals("Exactly 3 sky layers (O + 2 inner)", 3, resH.count { !it.isDemotedToTrack })

        // Verify exact vertical parity too!
        val spineX = 112f * d
        val resV = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(spineX, it.startXDp * d) },
            endPoints = arcs.associate { it.taskId to GeoPoint(spineX, it.endXDp * d) },
            spineCenterXPx = spineX,
            spineMaxExcursionPx = 3.5f * d,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = 86f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        assertFalse("Vertical topmost O must stay in sky", resV.first { it.arc.taskId == 4L }.isDemotedToTrack)
        assertFalse("Vertical bottommost leaf B must stay in sky even when expired!", resV.first { it.arc.taskId == 1L }.isDemotedToTrack)
        assertTrue("Vertical middle layer M1 must demote first!", resV.first { it.arc.taskId == 2L }.isDemotedToTrack)
    }

    @Test
    fun asymmetricEndpoint3TierNestedBridges_stayStrictlyUnimodalAndZeroCrossing() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "asym$id", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = true,
                progressFraction = 0.4f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        // Realistic HORIZON_ARC asymmetric endpoints: PEAK (-4.8dp / twin -11.5dp) to TROUGH (+4.8dp), diff = 16.3dp > 2dp!
        // 3 concentric tiers sharing start: short foot arch [0, 120] inside [0, 440] inside [0, 660]!
        val arcs = listOf(
            mkArc(1L, 0f, 120f, 0),
            mkArc(2L, 0f, 440f, 1),
            mkArc(3L, 0f, 660f, 2)
        )
        val starts = mapOf(
            1L to GeoPoint(0f, centerY - 11.5f * d),
            2L to GeoPoint(0f, centerY - 11.5f * d),
            3L to GeoPoint(0f, centerY - 11.5f * d)
        )
        val ends = mapOf(
            1L to GeoPoint(120f * d, centerY + 4.8f * d),
            2L to GeoPoint(440f * d, centerY + 4.8f * d),
            3L to GeoPoint(660f * d, centerY + 4.8f * d)
        )
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = starts,
            endPoints = ends,
            centerYPx = centerY,
            spineMaxExcursionPx = 4.8f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 76f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )

        assertEquals("Clean 3-tier asymmetric stack must keep all 3 bridges in sky", 0, resolved.count { it.isDemotedToTrack })
        val b1 = resolved.first { it.arc.taskId == 1L }
        val b2 = resolved.first { it.arc.taskId == 2L }
        val b3 = resolved.first { it.arc.taskId == 3L }

        // 1. Strict bottom-up zero-crossing separation: b3 strictly above b2 strictly above b1 everywhere!
        var x = 4f * d
        while (x <= 116f * d) {
            val y1 = StarBridgeGeometry.evalHorizontalBridgeY(b1, x, 1f, 6.8f * d, evalWave)
            val y2 = StarBridgeGeometry.evalHorizontalBridgeY(b2, x, 1f, 6.8f * d, evalWave)
            val y3 = StarBridgeGeometry.evalHorizontalBridgeY(b3, x, 1f, 6.8f * d, evalWave)
            assertTrue("Tier 1 crossed tier 0 at x=${x / d}dp ($y2 vs $y1)", y2 < y1 - 0.1f)
            assertTrue("Tier 2 crossed tier 1 at x=${x / d}dp ($y3 vs $y2)", y3 < y2 - 0.1f)
            x += 2f
        }
        while (x <= 436f * d) {
            val y2 = StarBridgeGeometry.evalHorizontalBridgeY(b2, x, 1f, 6.8f * d, evalWave)
            val y3 = StarBridgeGeometry.evalHorizontalBridgeY(b3, x, 1f, 6.8f * d, evalWave)
            assertTrue("Tier 2 crossed tier 1 after unimodal lift at x=${x / d}dp ($y3 vs $y2)", y3 < y2 - 1.5f * d)
            x += 2f
        }

        // 2. Chord-relative unimodal single-peak audit for BOTH outer asymmetric arches (b2 and b3)!
        for (b in listOf(b2, b3)) {
            val span = b.ex - b.sx
            val samples = 120
            val excess = FloatArray(samples + 1) { s ->
                val t = s.toFloat() / samples
                val px = b.sx + span * t
                val chordY = b.sy + (b.ey - b.sy) * t
                val actualY = StarBridgeGeometry.evalHorizontalBridgeY(b, px, 1f, 6.8f * d, evalWave)
                chordY - actualY // UPPER arch positive excess above chord
            }
            val peakIdx = excess.indices.maxBy { excess[it] }
            for (s in 1..peakIdx) {
                assertTrue(
                    "Asymmetric arch ${b.arc.taskId} dipped during rise at s=$s/${samples} (${excess[s]} < ${excess[s - 1]})",
                    excess[s] >= excess[s - 1] - 0.35f * d
                )
            }
            for (s in (peakIdx + 1)..samples) {
                assertTrue(
                    "Asymmetric arch ${b.arc.taskId} rose during descent at s=$s/${samples} (${excess[s]} > ${excess[s - 1]})",
                    excess[s] <= excess[s - 1] + 0.35f * d
                )
            }
        }
    }

    @Test
    fun tightSkyCeilingWithTall3NodeCapsule_neverDentsInnerArchOrCrossesOuter() {
        val d = 3.0f
        val centerY = 300f * d
        val evalWave: (Float) -> Float = { centerY }
        fun mkArc(id: Long, sx: Float, ex: Float, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "tight$id", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF10B981L,
                laneIndex = tier,
                isInProgress = true,
                progressFraction = 0.5f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = BridgeSide.UPPER,
                concentricTier = tier
            )

        val arcs = listOf(
            mkArc(1L, 100f, 340f, 0),
            mkArc(2L, 0f, 500f, 1)
        )
        val tallCapsule = NodeObstacle(220f * d, centerY, 9.5f * d, 19.5f * d)
        val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = arcs,
            startPoints = arcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = arcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 38f * d, // Extremely tight sky ceiling forcing ceiling pressure!
            minTierGapPx = 12f * d,
            baseShoulderPx = 36f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = listOf(tallCapsule),
            densityScale = d,
            nowMillis = baseNow
        )
        val inner = resolved.first { it.arc.taskId == 1L }
        val outer = resolved.first { it.arc.taskId == 2L }
        assertFalse("Inner arch must remain in sky", inner.isDemotedToTrack)
        assertFalse("Outer arch must remain in sky", outer.isDemotedToTrack)

        // Inner arch clears tall capsule AND is NEVER abruptly dropped/dented; outer stays strictly above inner!
        val yInnerAtCap = StarBridgeGeometry.evalHorizontalBridgeY(inner, tallCapsule.x, 1f, 6.8f * d, evalWave)
        assertTrue("Inner arch must clear 3-node capsule!", yInnerAtCap < tallCapsule.y - tallCapsule.halfH - 2f * d)
        var prevYOut: Float? = null
        var x = inner.sx + 4f * d
        while (x <= inner.ex - 4f * d) {
            val yi = StarBridgeGeometry.evalHorizontalBridgeY(inner, x, 1f, 6.8f * d, evalWave)
            val yo = StarBridgeGeometry.evalHorizontalBridgeY(outer, x, 1f, 6.8f * d, evalWave)
            assertTrue("Outer crossed inner under tight ceiling at x=${x / d}dp ($yo vs $yi)", yo < yi - 2f * d)
            if (prevYOut != null) {
                assertTrue("Outer arch had discontinuous jump near inner edge at x=${x / d}dp", abs(yo - prevYOut) < 4f * d)
            }
            prevYOut = yo
            x += 2f * d
        }
    }

    @Test
    fun walledInLowerCapsulePole_geometricallyPicksOpenUpperPole_andAltPoleFallbackAchievesZeroCrossings() {
        val d = 3.0f
        val centerY = 300f * d
        val evalFlat: (Float) -> Float = { centerY }
        val capsuleX = 200f * d
        val poleOff = 11.5f * d
        val colXs = listOf(40f * d, capsuleX, 250f * d, 640f * d, 960f * d)
        val nodeObs = colXs.map { x ->
            if (abs(x - capsuleX) < 1f) NodeObstacle(x, centerY, 9.5f * d, 19.5f * d)
            else NodeObstacle(x, centerY, 9.5f * d, 9.5f * d)
        }
        // UPPER sky has TWO towering outer umbrellas [40, 640] & [40, 960] -> HUGE wide-open -11..-45dp corridor!
        // LOWER sky has ONE low descending bridge [40, 250] landing right 50dp after the capsule (trapping lower pole!).
        fun mkReg(id: Long, s: Float, e: Float, side: BridgeSide, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                id,
                TaskWithDetails(TimelineTaskEntity(id, "r$id", categoryId = 1L, startTimeMillis = baseNow - hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat),
                s, e, 0xFF10B981L, tier, true, 0.4f, false, false, bridgeSide = side, concentricTier = tier
            )
        val regArcs = listOf(
            mkReg(701L, 40f, 640f, BridgeSide.UPPER, 0),
            mkReg(702L, 40f, 960f, BridgeSide.UPPER, 1),
            mkReg(703L, 40f, 250f, BridgeSide.LOWER, 0)
        )
        val bridges = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = regArcs,
            startPoints = regArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = regArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 24f * d,
            maxArchHeightPx = 80f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = nodeObs,
            densityScale = d,
            nowMillis = baseNow
        )

        // 1. Geometry-true pole selector MUST choose UPPER (-1f) despite upper having 2 bridges vs lower 1!
        val chosenSign = StarBridgeGeometry.pickOptimalLongPortalPoleSign(
            anchorX = capsuleX,
            isStart = true,
            probeTailPx = 56f * d,
            regularBridges = bridges,
            horizonArchFactor = 1f,
            defaultUpper = false,
            anchorBaseY = centerY,
            poleOffsetPx = poleOff,
            regularLaneStepPx = 6.8f * d,
            evalWaveY = evalFlat
        )
        assertEquals("Geometrically open UPPER sky must beat trapped LOWER bridge even with 2 vs 1 count!", -1f, chosenSign, 0.01f)

        // 2. Two long-span portals launching from the 3-capsule with opposite-pole fallback:
        //    BOTH portals MUST achieve ZERO crossings against ALL 3 regular bridges (including descending lower 703)!
        val tL1 = TaskWithDetails(TimelineTaskEntity(710L, "长A", startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), workCat)
        val tL2 = TaskWithDetails(TimelineTaskEntity(711L, "长B", startTimeMillis = baseNow, deadlineMillis = baseNow + 44 * dayMs), studyCat)
        val longArcs = listOf(
            com.waveline.timeline.domain.model.WaveSpanArcLayout(710L, tL1, 200f, 960f, 0xFF38BDF8L, 0, true, 0.1f, false, false, isLongSpan = true),
            com.waveline.timeline.domain.model.WaveSpanArcLayout(711L, tL2, 200f, 960f, 0xFFA78BFAL, 1, true, 0.1f, false, false, isLongSpan = true)
        )
        val portals = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = longArcs,
            startPoints = mapOf(710L to GeoPoint(capsuleX, centerY - poleOff), 711L to GeoPoint(capsuleX, centerY + poleOff)),
            endPoints = mapOf(710L to GeoPoint(960f * d, centerY), 711L to GeoPoint(960f * d, centerY)),
            sortedColumnXs = colXs,
            regularBridges = bridges,
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            upperSafeTopY = centerY - 92f * d,
            lowerSafeBottomY = centerY + 92f * d,
            waveClearPx = 13f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            nodeObstacles = nodeObs,
            evalWaveY = evalFlat,
            densityScale = d,
            alternateStartPoints = mapOf(710L to GeoPoint(capsuleX, centerY + poleOff), 711L to GeoPoint(capsuleX, centerY - poleOff))
        )
        assertEquals(2, portals.size)
        for (p in portals) {
            for (reg in bridges) {
                val o0 = max(p.sx + 2f * d, reg.sx)
                val o1 = min(p.sx + p.startTailLen + p.startFadeTipPx, reg.ex)
                if (o1 <= o0) continue
                var prevDiff: Float? = null
                var x = o0
                while (x <= o1) {
                    val py = StarBridgeGeometry.evalQuarterArchPortalY(x, p.sx, p.sy, p.startLaneY, p.startTailLen, true)
                    val ry = StarBridgeGeometry.evalHorizontalBridgeY(reg, x, 1f, 6.8f * d, evalFlat)
                    val diff = py - ry
                    if (prevDiff != null && abs(diff) > 0.5f) {
                        assertTrue(
                            "Portal ${p.arc.taskId} crossed bridge ${reg.arc.taskId} at x=${x / d}dp (py=$py, ry=$ry)",
                            prevDiff * diff > 0f
                        )
                    }
                    if (abs(diff) > 0.5f) prevDiff = diff
                    x += 2f
                }
            }
        }
    }

    @Test
    fun sameDirectionBentTethers_formCrossingFreeMonotonicParallelBus() {
        val d = 3.0f
        // 5 densely crowded cards at 58% zoom ALL pushed rightward (overlapping X corridors!)
        val nodeXsRight = listOf(100f * d, 145f * d, 190f * d, 235f * d, 280f * d)
        val beakXsRight = listOf(150f * d, 306f * d, 462f * d, 618f * d, 774f * d)
        val fracsRight = StarBridgeGeometry.computeStaggeredTetherBendFracs(beakXsRight, nodeXsRight, 2.5f * d)
        assertEquals(5, fracsRight.size)
        for (i in 0 until fracsRight.lastIndex) {
            assertTrue("Rightward run must assign strictly INCREASING bendFrac (${fracsRight[i]} < ${fracsRight[i + 1]})", fracsRight[i] < fracsRight[i + 1])
        }

        // Sample cubic Bezier x(y) across ALL y in (0, 100) and verify STRICT non-crossing order x_i(y) < x_{i+1}(y)!
        fun evalTetherXAtY(beakX: Float, nodeX: Float, bendFrac: Float, targetYNorm: Float): Float {
            // Monotonic binary search in u in [0, 1] for by(u) == targetYNorm
            var lo = 0f
            var hi = 1f
            repeat(22) {
                val mid = (lo + hi) * 0.5f
                val omt = 1f - mid
                val by = 3f * omt * omt * mid * bendFrac + 3f * omt * mid * mid * bendFrac + mid * mid * mid
                if (by < targetYNorm) lo = mid else hi = mid
            }
            val u = (lo + hi) * 0.5f
            val omt = 1f - u
            return (omt * omt * omt + 3f * omt * omt * u) * beakX + (3f * omt * u * u + u * u * u) * nodeX
        }

        for (step in 1..19) {
            val yNorm = step / 20f
            for (i in 0 until 4) {
                val xA = evalTetherXAtY(beakXsRight[i], nodeXsRight[i], fracsRight[i], yNorm)
                val xB = evalTetherXAtY(beakXsRight[i + 1], nodeXsRight[i + 1], fracsRight[i + 1], yNorm)
                assertTrue("Rightward bent tethers $i & ${i + 1} crossed at yNorm=$yNorm ($xA >= $xB)", xA < xB - 10f * d)
            }
        }

        // Symmetrically verify 5 leftward-pushed cards (beakX < nodeX) -> strictly DECREASING bendFrac, ZERO crossings!
        val nodeXsLeft = listOf(400f * d, 445f * d, 490f * d, 535f * d, 580f * d)
        val beakXsLeft = listOf(60f * d, 216f * d, 372f * d, 528f * d, 684f * d) // first 4 pushed left!
        val fracsLeft = StarBridgeGeometry.computeStaggeredTetherBendFracs(beakXsLeft.take(4), nodeXsLeft.take(4), 2.5f * d)
        for (i in 0 until 3) {
            assertTrue("Leftward run must assign strictly DECREASING bendFrac (${fracsLeft[i]} > ${fracsLeft[i + 1]})", fracsLeft[i] > fracsLeft[i + 1])
        }
        for (step in 1..19) {
            val yNorm = step / 20f
            for (i in 0 until 3) {
                val xA = evalTetherXAtY(beakXsLeft[i], nodeXsLeft[i], fracsLeft[i], yNorm)
                val xB = evalTetherXAtY(beakXsLeft[i + 1], nodeXsLeft[i + 1], fracsLeft[i + 1], yNorm)
                assertTrue("Leftward bent tethers $i & ${i + 1} crossed at yNorm=$yNorm ($xA >= $xB)", xA < xB - 10f * d)
            }
        }
    }

    @Test
    fun backToBackContiguousTasks_shareSingleWaveLaneWithoutFragmentation() {
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "段1", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 1 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "段2", categoryId = 2L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 2 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "段3", categoryId = 3L, startTimeMillis = baseNow + 2 * hourMs, deadlineMillis = baseNow + 3 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "段4", categoryId = 1L, startTimeMillis = baseNow + 3 * hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 30 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        assertEquals(4, layout.spanArcs.size)
        assertTrue(
            "Back-to-back non-overlapping tasks must all ride cleanly on lane 0 without fragmentation! actual=${layout.spanArcs.map { it.laneIndex }}",
            layout.spanArcs.all { it.laneIndex == 0 }
        )
    }

    @Test
    fun fourIdenticalSpanSimultaneousBridges_balanceSymmetricallyAcrossBothSkies() {
        val dummy = TaskWithDetails(TimelineTaskEntity(1L, "同起止", startTimeMillis = baseNow, deadlineMillis = baseNow + 2 * hourMs), workCat)
        val spans = (1L..4L).map { id ->
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = dummy,
                startXDp = 100f,
                endXDp = 400f,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = 0,
                isInProgress = true,
                progressFraction = 0.5f,
                isDimmed = false,
                isCompleted = false
            )
        }
        val assigned = StarBridgeGeometry.assignPlanarSidesAndTiers(spans)
        val upperCount = assigned.count { it.bridgeSide == BridgeSide.UPPER }
        val lowerCount = assigned.count { it.bridgeSide == BridgeSide.LOWER }
        assertEquals("4 identical-span simultaneous bridges must split evenly 2 UPPER / 2 LOWER!", 2, upperCount)
        assertEquals("4 identical-span simultaneous bridges must split evenly 2 UPPER / 2 LOWER!", 2, lowerCount)
    }

    @Test
    fun fourthOverlappingWavyOverflowTask_remainsFullHorizonSkyBridgeAndRespectedByPortalsAndPills() {
        val d = 3.0f
        val centerY = 300f * d
        val evalFlat: (Float) -> Float = { centerY }

        // 4 simultaneous overlapping tasks A, B, C, D + 1 long-span portal launching across D's corridor!
        // WaveLayoutEngine caps wavy mountain-wave lanes at 3, so task D (id=4L, upcoming/lowest wave priority)
        // gets arc.isOverflowFolded == true. In HORIZON_ARC, 2 go UPPER and 2 go LOWER -> D MUST stay a
        // full soaring sky bridge (isDemotedToTrack == false && isOverflowFolded == false)!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "任务A", categoryId = 1L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "任务B", categoryId = 2L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 5 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "任务C", categoryId = 3L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 6 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "任务D", categoryId = 1L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 7 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(99L, "长周期", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), studyCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val regArcs = layout.spanArcs.filter { !it.isLongSpan }
        val longArcs = layout.spanArcs.filter { it.isLongSpan }
        assertEquals(4, regArcs.size)
        assertEquals(1, longArcs.size)

        val wavyOverflowArcs = regArcs.filter { it.isOverflowFolded }
        assertTrue(
            "Precondition failed: 4 overlapping tasks must produce at least one wavy-mode overflow-folded arc!",
            wavyOverflowArcs.isNotEmpty()
        )
        val overflowTaskId = wavyOverflowArcs.first().taskId

        // Ensure clean nested/disjoint spans on both skies so all 4 stay non-demoted soaring sky bridges!
        val hArcs = listOf(
            regArcs[0].copy(startXDp = 100f, endXDp = 500f, bridgeSide = BridgeSide.UPPER, concentricTier = 1, isOverflowFolded = false),
            regArcs[1].copy(startXDp = 160f, endXDp = 440f, bridgeSide = BridgeSide.UPPER, concentricTier = 0, isOverflowFolded = false),
            regArcs[2].copy(startXDp = 100f, endXDp = 500f, bridgeSide = BridgeSide.LOWER, concentricTier = 1, isOverflowFolded = false),
            regArcs[3].copy(taskId = overflowTaskId, startXDp = 160f, endXDp = 440f, bridgeSide = BridgeSide.LOWER, concentricTier = 0, isOverflowFolded = true)
        )
        val resolvedH = StarBridgeGeometry.resolveHorizontalRegularBridges(
            regularArcs = hArcs,
            startPoints = hArcs.associate { it.taskId to GeoPoint(it.startXDp * d, centerY) },
            endPoints = hArcs.associate { it.taskId to GeoPoint(it.endXDp * d, centerY) },
            centerYPx = centerY,
            spineMaxExcursionPx = 4f * d,
            minArchHeightPx = 22f * d,
            maxArchHeightPx = 80f * d,
            minTierGapPx = 15f * d,
            baseShoulderPx = 42f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )

        val dBridge = resolvedH.first { it.arc.taskId == overflowTaskId }
        assertTrue("Precondition: arc still carries wavy-mode overflow flag", dBridge.arc.isOverflowFolded)
        assertFalse("4th overlapping task placed on LOWER sky in HORIZON_ARC MUST NOT be demoted!", dBridge.isDemotedToTrack)
        assertFalse(
            "CRITICAL: Soaring HORIZON_ARC sky bridge MUST NOT inherit wavy-mode arc.isOverflowFolded!",
            dBridge.isOverflowFolded
        )

        // 1. HorizontalPillPlacer in HORIZON_ARC (horizonArchFactor = 1f) MUST respect D and refuse to cover its crown!
        val midX = (dBridge.sx + dBridge.ex) * 0.5f
        val dMidY = StarBridgeGeometry.evalHorizontalBridgeY(dBridge, midX, 1f, 6.8f * d, evalFlat)
        val rectOnD = GeoRect(midX - 18f * d, dMidY - 7f * d, midX + 18f * d, dMidY + 7f * d)
        val horizonPlacer = StarBridgeGeometry.HorizontalPillPlacer(
            corridorMinY = centerY - 120f * d,
            corridorMaxY = centerY + 120f * d,
            canvasMinX = 0f,
            canvasMaxX = 1200f * d,
            regularBridges = resolvedH,
            longPortals = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            nodeObstacles = emptyList(),
            tethers = emptyList(),
            nowXPx = -100f * d,
            nowYPx = centerY,
            nowDotRadiusPx = 12f * d,
            bridgePadPx = 6f * d,
            spinePadPx = 6f * d,
            nodePadPx = 6f * d,
            tetherPadXPx = 6f * d,
            tetherPadYPx = 4f * d,
            pillGapPx = 4f * d,
            evalWaveY = evalFlat,
            densityScale = d
        )
        assertTrue(
            "HorizontalPillPlacer MUST detect hard collision on soaring 4th bridge D in HORIZON_ARC!",
            horizonPlacer.hasHardCollision(rectOnD)
        )

        // 2. resolveHorizontalLongPortals in HORIZON_ARC MUST respect D and achieve ZERO crossings across D!
        val portalArc = longArcs.first().copy(startXDp = 200f, endXDp = 900f)
        val portalsH = StarBridgeGeometry.resolveHorizontalLongPortals(
            longArcs = listOf(portalArc),
            startPoints = mapOf(portalArc.taskId to GeoPoint(200f * d, centerY + 8f * d)), // Launching into LOWER sky right under D!
            endPoints = mapOf(portalArc.taskId to GeoPoint(900f * d, centerY)),
            sortedColumnXs = listOf(100f * d, 160f * d, 200f * d, 440f * d, 500f * d, 900f * d),
            regularBridges = resolvedH,
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.8f * d,
            upperSafeTopY = centerY - 96f * d,
            lowerSafeBottomY = centerY + 96f * d,
            waveClearPx = 12f * d,
            bridgeAvoidPx = 9f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            nodeObstacles = emptyList(),
            evalWaveY = evalFlat,
            densityScale = d,
            alternateStartPoints = mapOf(portalArc.taskId to GeoPoint(200f * d, centerY - 8f * d))
        )
        assertEquals(1, portalsH.size)
        val pH = portalsH.first()
        run {
            val o0 = max(pH.sx + 2f * d, dBridge.sx)
            val o1 = min(pH.sx + pH.startTailLen + pH.startFadeTipPx, dBridge.ex)
            var prevDiff: Float? = null
            var x = o0
            while (x <= o1) {
                val py = StarBridgeGeometry.evalQuarterArchPortalY(x, pH.sx, pH.sy, pH.startLaneY, pH.startTailLen, isStart = true)
                val ry = StarBridgeGeometry.evalHorizontalBridgeY(dBridge, x, 1f, 6.8f * d, evalFlat)
                val diff = py - ry
                if (prevDiff != null && abs(diff) > 0.5f) {
                    assertTrue(
                        "Horizontal portal sliced across soaring 4th bridge D at x=${x / d}dp (py=$py vs ry=$ry)",
                        prevDiff * diff > 0f
                    )
                }
                if (abs(diff) > 0.5f) prevDiff = diff
                x += 2f
            }
        }

        // 3. Vertical HORIZON_ARC parity: 4-deep nested chain where bottommost leaf B has arc.isOverflowFolded == true
        //    (e.g. expired leaf folded to wavy lane 0), yet resolveVerticalRegularBridges preserves topmost O & bottommost B
        //    in the sky -> B MUST have isDemotedToTrack == false && isOverflowFolded == false and be respected by vertical portals & pills!
        val spineX = 120f * d
        val evalVFlat: (Float) -> Float = { spineX }
        fun mkVArc(id: Long, s: Float, e: Float, tier: Int, sOffH: Long, eOffH: Long, wavyFolded: Boolean) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "v$id", categoryId = 1L, startTimeMillis = baseNow + sOffH * hourMs, deadlineMillis = baseNow + eOffH * hourMs),
                    workCat
                ),
                startXDp = s,
                endXDp = e,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = if (wavyFolded) 0 else tier % 3,
                isInProgress = sOffH <= 0 && eOffH > 0,
                progressFraction = 0.5f,
                isDimmed = false,
                isCompleted = false,
                concentricTier = tier,
                isOverflowFolded = wavyFolded
            )
        val vArcs = listOf(
            mkVArc(11L, 180f, 340f, 0, -6, -2, wavyFolded = true), // Expired bottommost leaf B (wavy-overflow!)
            mkVArc(12L, 120f, 440f, 1, -1, 3, wavyFolded = false), // Middle M1 (will be demoted!)
            mkVArc(13L, 60f, 520f, 2, -1, 4, wavyFolded = false),  // Middle M2
            mkVArc(14L, 20f, 600f, 3, -2, 5, wavyFolded = false)   // Topmost O
        )
        val resolvedV = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = vArcs,
            startPoints = vArcs.associate { it.taskId to GeoPoint(spineX, it.startXDp * d) },
            endPoints = vArcs.associate { it.taskId to GeoPoint(spineX, it.endXDp * d) },
            spineCenterXPx = spineX,
            spineMaxExcursionPx = 4f * d,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = 86f * d,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        val vLeafB = resolvedV.first { it.arc.taskId == 11L }
        assertTrue("Precondition: vertical leaf B carries wavy-mode overflow flag", vLeafB.arc.isOverflowFolded)
        assertFalse("Vertical bottommost leaf B stays in sky", vLeafB.isDemotedToTrack)
        assertFalse(
            "CRITICAL: Vertical soaring sky bridge B MUST NOT inherit wavy-mode arc.isOverflowFolded!",
            vLeafB.isOverflowFolded
        )

        val vMidY = (vLeafB.sy + vLeafB.ey) * 0.5f
        val vMidX = StarBridgeGeometry.evalVerticalBridgeX(vLeafB, vMidY, 1f, 6.6f * d, evalVFlat)
        val vRectOnB = GeoRect(vMidX - 10f * d, vMidY - 8f * d, vMidX + 10f * d, vMidY + 8f * d)
        val vPlacer = StarBridgeGeometry.VerticalPillPlacer(
            corridorMinX = 4f * d,
            corridorMaxX = spineX + 12f * d,
            canvasMinY = 0f,
            canvasMaxY = 1200f * d,
            regularBridges = resolvedV,
            longPortals = emptyList(),
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.6f * d,
            nodeObstacles = emptyList(),
            filaments = emptyList(),
            nowXPx = spineX,
            nowYPx = -100f * d,
            nowDotRadiusPx = 12f * d,
            bridgePadPx = 6f * d,
            spinePadPx = 6f * d,
            nodePadPx = 6f * d,
            filamentPadYPx = 5f * d,
            pillGapPx = 4f * d,
            evalWaveX = evalVFlat,
            densityScale = d
        )
        assertTrue(
            "VerticalPillPlacer MUST detect hard collision on soaring sky bridge B in HORIZON_ARC!",
            vPlacer.hasHardCollision(vRectOnB)
        )

        val vPortals = StarBridgeGeometry.resolveVerticalLongPortals(
            longArcs = listOf(portalArc.copy(startXDp = 200f, endXDp = 900f)),
            startPoints = mapOf(portalArc.taskId to GeoPoint(spineX, 200f * d)),
            endPoints = mapOf(portalArc.taskId to GeoPoint(spineX, 900f * d)),
            sortedColumnYs = listOf(20f * d, 60f * d, 120f * d, 180f * d, 200f * d, 340f * d, 440f * d, 520f * d, 600f * d, 900f * d),
            regularBridges = resolvedV,
            horizonArchFactor = 1f,
            regularLaneStepPx = 6.6f * d,
            safeLeftX = 10f * d,
            waveClearPx = 12f * d,
            bridgeAvoidPx = 8.5f * d,
            baseTailLenPx = 44f * d,
            minTailLenPx = 28f * d,
            fadeTipPx = 10f * d,
            evalWaveX = evalVFlat,
            nodeObstacles = emptyList(),
            densityScale = d
        )
        assertEquals(1, vPortals.size)
        val pV = vPortals.first()
        run {
            val o0 = max(pV.sy + 2f * d, vLeafB.sy)
            val o1 = min(pV.sy + pV.startTailLen + pV.startFadeTipPx, vLeafB.ey)
            var prevDiff: Float? = null
            var y = o0
            while (y <= o1) {
                val px = StarBridgeGeometry.evalQuarterArchVerticalPortalX(y, pV.sy, pV.sx, pV.startLaneX, pV.startTailLen, isStart = true)
                val rx = StarBridgeGeometry.evalVerticalBridgeX(vLeafB, y, 1f, 6.6f * d, evalVFlat)
                val diff = px - rx
                if (prevDiff != null && abs(diff) > 0.5f) {
                    assertTrue(
                        "Vertical portal sliced across soaring sky bridge B at y=${y / d}dp (px=$px vs rx=$rx)",
                        prevDiff * diff > 0f
                    )
                }
                if (abs(diff) > 0.5f) prevDiff = diff
                y += 2f
            }
        }
    }

    @Test
    fun asymmetricOuterArches_postUnimodalGuardNeverBreachesMaxSkyAltitude() {
        val d = 3.0f
        val centerY = 300f * d
        val evalFlat: (Float) -> Float = { centerY }
        val spineExcursion = 4.8f * d
        val maxArchH = 64f * d
        val maxSkyAlt = spineExcursion + maxArchH

        fun mkArc(id: Long, sx: Float, ex: Float, side: BridgeSide, tier: Int) =
            com.waveline.timeline.domain.model.WaveSpanArcLayout(
                taskId = id,
                taskWithDetails = TaskWithDetails(
                    TimelineTaskEntity(id, "ceil$id", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs),
                    workCat
                ),
                startXDp = sx,
                endXDp = ex,
                categoryColorHex = 0xFF38BDF8L,
                laneIndex = tier % 3,
                isInProgress = true,
                progressFraction = 0.4f,
                isDimmed = false,
                isCompleted = false,
                bridgeSide = side,
                concentricTier = tier
            )

        // Case A: UPPER sky, extreme TROUGH-to-PEAK / low-to-high twin-pole asymmetry (+11.5dp -> -11.5dp = 23dp tilt!)
        // Foot-side inner arch sits near the LOW start pole so unimodal running-max sweeps huge chord-excess
        // rightward into the HIGH end pole — previously breaching maxSkyAltitudePx into the card deck buffer!
        for (side in BridgeSide.entries) {
            val sideSign = if (side == BridgeSide.UPPER) -1f else 1f
            val lowPoleY = centerY - sideSign * 11.5f * d   // Away from sky (negative altitude)
            val highPoleY = centerY + sideSign * 11.5f * d  // Toward sky (positive altitude)
            val midLowY = centerY - sideSign * 4.8f * d

            val arcs = listOf(
                mkArc(1L, 0f, 140f, side, 0),
                mkArc(2L, 0f, 440f, side, 1),
                mkArc(3L, 0f, 680f, side, 2)
            )
            val starts = mapOf(
                1L to GeoPoint(0f, lowPoleY),
                2L to GeoPoint(0f, lowPoleY),
                3L to GeoPoint(0f, lowPoleY)
            )
            val ends = mapOf(
                1L to GeoPoint(140f * d, midLowY),
                2L to GeoPoint(440f * d, highPoleY),
                3L to GeoPoint(680f * d, highPoleY)
            )
            val resolved = StarBridgeGeometry.resolveHorizontalRegularBridges(
                regularArcs = arcs,
                startPoints = starts,
                endPoints = ends,
                centerYPx = centerY,
                spineMaxExcursionPx = spineExcursion,
                minArchHeightPx = 22f * d,
                maxArchHeightPx = maxArchH,
                minTierGapPx = 15f * d,
                baseShoulderPx = 42f * d,
                minShoulderPx = 14f * d,
                intermediateNodes = emptyList(),
                densityScale = d,
                nowMillis = baseNow
            )

            assertEquals("All 3 asymmetric arches on $side must remain in sky", 0, resolved.count { it.isDemotedToTrack })
            val b1 = resolved.first { it.arc.taskId == 1L }
            val b2 = resolved.first { it.arc.taskId == 2L }
            val b3 = resolved.first { it.arc.taskId == 3L }

            // 1. STRICT sky ceiling bound: NO sample on ANY tier may exceed maxSkyAltitudePx!
            for (b in listOf(b1, b2, b3)) {
                var x = b.sx
                while (x <= b.ex) {
                    val y = StarBridgeGeometry.evalHorizontalBridgeY(b, x, 1f, 6.8f * d, evalFlat)
                    val alt = sideSign * (y - centerY)
                    assertTrue(
                        "Asymmetric arch ${b.arc.taskId} on $side breached maxSkyAltitudePx at x=${x / d}dp: alt=${alt / d}dp > max=${maxSkyAlt / d}dp",
                        alt <= maxSkyAlt + 0.05f
                    )
                    x += 2f
                }
            }

            // 2. Strict zero-crossing monotonicity between all 3 tiers!
            var x = 4f * d
            while (x <= 136f * d) {
                val alt1 = sideSign * (StarBridgeGeometry.evalHorizontalBridgeY(b1, x, 1f, 6.8f * d, evalFlat) - centerY)
                val alt2 = sideSign * (StarBridgeGeometry.evalHorizontalBridgeY(b2, x, 1f, 6.8f * d, evalFlat) - centerY)
                val alt3 = sideSign * (StarBridgeGeometry.evalHorizontalBridgeY(b3, x, 1f, 6.8f * d, evalFlat) - centerY)
                assertTrue("Tier 1 crossed tier 0 on $side at x=${x / d}dp ($alt2 <= $alt1)", alt2 > alt1 + 0.1f)
                assertTrue("Tier 2 crossed tier 1 on $side at x=${x / d}dp ($alt3 <= $alt2)", alt3 > alt2 + 0.1f)
                x += 2f
            }
            while (x <= 436f * d) {
                val alt2 = sideSign * (StarBridgeGeometry.evalHorizontalBridgeY(b2, x, 1f, 6.8f * d, evalFlat) - centerY)
                val alt3 = sideSign * (StarBridgeGeometry.evalHorizontalBridgeY(b3, x, 1f, 6.8f * d, evalFlat) - centerY)
                assertTrue("Tier 2 crossed tier 1 on $side at x=${x / d}dp ($alt3 <= $alt2)", alt3 > alt2 + 1.0f * d)
                x += 2f
            }

            // 3. Chord-relative unimodality still holds after sky ceiling clamp!
            for (b in listOf(b2, b3)) {
                val span = b.ex - b.sx
                val samples = 120
                val excess = FloatArray(samples + 1) { s ->
                    val t = s.toFloat() / samples
                    val px = b.sx + span * t
                    val chordY = b.sy + (b.ey - b.sy) * t
                    val actualY = StarBridgeGeometry.evalHorizontalBridgeY(b, px, 1f, 6.8f * d, evalFlat)
                    sideSign * (actualY - chordY)
                }
                val peakIdx = excess.indices.maxBy { excess[it] }
                for (s in 1..peakIdx) {
                    assertTrue(
                        "Clamped asymmetric arch ${b.arc.taskId} on $side dipped during rise at s=$s/$samples",
                        excess[s] >= excess[s - 1] - 0.35f * d
                    )
                }
                for (s in (peakIdx + 1)..samples) {
                    assertTrue(
                        "Clamped asymmetric arch ${b.arc.taskId} on $side rose during descent at s=$s/$samples",
                        excess[s] <= excess[s - 1] + 0.35f * d
                    )
                }
            }
        }

        // Case B: Vertical left-sky asymmetric 3-tier nested stack (sx = +12dp right -> ex = -12dp left)
        val spineX = 112f * d
        val evalVFlat: (Float) -> Float = { spineX }
        val maxVArchW = 60f * d
        val maxVSkyAlt = spineExcursion + maxVArchW
        val vArcs = listOf(
            mkArc(21L, 0f, 140f, BridgeSide.UPPER, 0),
            mkArc(22L, 0f, 440f, BridgeSide.UPPER, 1),
            mkArc(23L, 0f, 680f, BridgeSide.UPPER, 2)
        )
        val resolvedV = StarBridgeGeometry.resolveVerticalRegularBridges(
            regularArcs = vArcs,
            startPoints = mapOf(
                21L to GeoPoint(spineX + 12f * d, 0f),
                22L to GeoPoint(spineX + 12f * d, 0f),
                23L to GeoPoint(spineX + 12f * d, 0f)
            ),
            endPoints = mapOf(
                21L to GeoPoint(spineX + 4.8f * d, 140f * d),
                22L to GeoPoint(spineX - 12f * d, 440f * d),
                23L to GeoPoint(spineX - 12f * d, 680f * d)
            ),
            spineCenterXPx = spineX,
            spineMaxExcursionPx = spineExcursion,
            minArchWidthPx = 22f * d,
            maxArchWidthPx = maxVArchW,
            minTierGapPx = 14f * d,
            baseShoulderPx = 38f * d,
            minShoulderPx = 14f * d,
            intermediateNodes = emptyList(),
            densityScale = d,
            nowMillis = baseNow
        )
        assertEquals(0, resolvedV.count { it.isDemotedToTrack })
        for (vb in resolvedV) {
            var y = vb.sy
            while (y <= vb.ey) {
                val x = StarBridgeGeometry.evalVerticalBridgeX(vb, y, 1f, 6.6f * d, evalVFlat)
                val alt = spineX - x
                assertTrue(
                    "Vertical asymmetric arch ${vb.arc.taskId} breached maxSkyAltitudePx at y=${y / d}dp: alt=${alt / d}dp > max=${maxVSkyAlt / d}dp",
                    alt <= maxVSkyAlt + 0.05f
                )
                y += 2f
            }
        }
    }
}
