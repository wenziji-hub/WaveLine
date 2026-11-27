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

            // Test card horizontal non-overlap at 58% min zoom, 100%, and 185% max zoom!
            for (zoom in listOf(0.58f, 1.0f, 1.85f)) {
                val cardW = 142f * zoom.coerceIn(0.78f, 1.12f)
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

        // 1. Assert unimodal single peak for EVERY bridge!
        for (b in resolved) {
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

        // 2. Assert ZERO crossings between outer bridge 5 ([100, 640]) and EVERY inner bridge (1, 2, 3, 4)!
        val outer5 = resolved.first { it.arc.taskId == 5L }
        for (innerId in listOf(1L, 2L, 3L, 4L)) {
            val inner = resolved.first { it.arc.taskId == innerId }
            var x = inner.sx + 3f
            while (x <= inner.ex - 3f) {
                val yOuter = StarBridgeGeometry.evalHorizontalBridgeY(outer5, x, 1f, 7f, evalWave)
                val yInner = StarBridgeGeometry.evalHorizontalBridgeY(inner, x, 1f, 7f, evalWave)
                assertTrue(
                    "Outer bridge 5 crossed/touched inner bridge $innerId at x=$x: yOuter=$yOuter, yInner=$yInner",
                    yOuter < yInner - 0.5f
                )
                x += 2f
            }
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
    }
}
