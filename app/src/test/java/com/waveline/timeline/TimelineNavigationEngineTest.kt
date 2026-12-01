package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.CurveMorphSampler
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineJumpRequest
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.WaveCurveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TimelineNavigationEngineTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 11, 28)
    private val todayNoonMs = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val dayMs = 24L * 3_600_000L
    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")

    @Test
    fun mergedDateAnchors_returnsExactTodayWhenNowIsBeforeFirstTask() {
        // All tasks are 3 to 5 days in the future; NOW sits earlier at pos 80f!
        val colPositions = listOf(200f, 400f, 600f)
        val colTimestamps = listOf(todayNoonMs + 3 * dayMs, todayNoonMs + 4 * dayMs, todayNoonMs + 5 * dayMs)
        val anchors = TimelineNavigationEngine.buildMergedDateAnchors(colPositions, colTimestamps, nowPosPx = 80f, nowMillis = todayNoonMs)

        // Scrolling to NOW (80f) MUST resolve to today!
        val epochAtNow = TimelineNavigationEngine.resolveFocalEpochDay(80f, anchors, todayNoonMs, zone)
        assertEquals(today.toEpochDay(), epochAtNow)

        // Overscrolling BEFORE NOW (e.g. -50f) MUST clamp to today (never extrapolate into the past!)
        val epochOverscrollBefore = TimelineNavigationEngine.resolveFocalEpochDay(-50f, anchors, todayNoonMs, zone)
        assertEquals(today.toEpochDay(), epochOverscrollBefore)

        // Scrolling onto column 1 (400f) resolves to today + 4 days
        val epochAtCol1 = TimelineNavigationEngine.resolveFocalEpochDay(400f, anchors, todayNoonMs, zone)
        assertEquals(today.plusDays(4).toEpochDay(), epochAtCol1)

        // Overscrolling AFTER last column (9999f) clamps cleanly to last day (+5d)
        val epochOverscrollAfter = TimelineNavigationEngine.resolveFocalEpochDay(9999f, anchors, todayNoonMs, zone)
        assertEquals(today.plusDays(5).toEpochDay(), epochOverscrollAfter)
    }

    @Test
    fun mergedDateAnchors_returnsExactTodayWhenNowIsAfterLastTask() {
        val colPositions = listOf(120f, 300f)
        val colTimestamps = listOf(todayNoonMs - 4 * dayMs, todayNoonMs - 2 * dayMs)
        val anchors = TimelineNavigationEngine.buildMergedDateAnchors(colPositions, colTimestamps, nowPosPx = 460f, nowMillis = todayNoonMs)

        assertEquals(today.toEpochDay(), TimelineNavigationEngine.resolveFocalEpochDay(460f, anchors, todayNoonMs, zone))
        assertEquals(today.minusDays(4).toEpochDay(), TimelineNavigationEngine.resolveFocalEpochDay(120f, anchors, todayNoonMs, zone))
        assertEquals(today.toEpochDay(), TimelineNavigationEngine.resolveFocalEpochDay(800f, anchors, todayNoonMs, zone))
    }

    @Test
    fun formatHeaderDateLabel_handlesRelativeDaysWeekdaysAndCrossYear() {
        assertEquals("11/28 今天", TimelineNavigationEngine.formatHeaderDateLabel(LocalDate.of(2026, 11, 28), today))
        assertEquals("11/29 明天", TimelineNavigationEngine.formatHeaderDateLabel(LocalDate.of(2026, 11, 29), today))
        assertEquals("11/27 昨天", TimelineNavigationEngine.formatHeaderDateLabel(LocalDate.of(2026, 11, 27), today))
        assertEquals("12/4 周五", TimelineNavigationEngine.formatHeaderDateLabel(LocalDate.of(2026, 12, 4), today))
        assertEquals("2027/1/5", TimelineNavigationEngine.formatHeaderDateLabel(LocalDate.of(2027, 1, 5), today))
    }

    @Test
    fun emptyAnchors_fallBackGracefullyToNowMillis() {
        val ts = TimelineNavigationEngine.interpolateTimestampAtPos(300f, emptyList(), todayNoonMs)
        assertEquals(todayNoonMs, ts)
    }

    @Test
    fun columnSteppersAndFocusPromotion_workAtBoundaries() {
        val cols = listOf(100f, 250f, 420f)
        assertNull(TimelineNavigationEngine.findPrevColumnIndex(100f, cols))
        assertEquals(0, TimelineNavigationEngine.findPrevColumnIndex(250f, cols))
        assertEquals(1, TimelineNavigationEngine.findPrevColumnIndex(420f, cols))

        assertEquals(1, TimelineNavigationEngine.findNextColumnIndex(100f, cols))
        assertEquals(2, TimelineNavigationEngine.findNextColumnIndex(250f, cols))
        assertNull(TimelineNavigationEngine.findNextColumnIndex(420f, cols))

        // Simultaneous cluster focus promotion in view layer
        val t1 = TaskWithDetails(TimelineTaskEntity(1L, "A", startTimeMillis = todayNoonMs), workCat)
        val t2 = TaskWithDetails(TimelineTaskEntity(2L, "B", startTimeMillis = todayNoonMs), workCat)
        val t3 = TaskWithDetails(TimelineTaskEntity(3L, "C", startTimeMillis = todayNoonMs), workCat)
        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(t1, t2, t3),
            nowMillis = todayNoonMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val colNodes = layout.timeColumns.first().nodes
        val promoted = TimelineNavigationEngine.promoteFocusedInColumn(colNodes, focusedTaskId = 3L)
        assertEquals(3L, promoted.first().taskWithDetails.task.id)
        assertEquals(3, promoted.size)
    }

    @Test
    fun resolveJumpTarget_respectsExplicitNodeTypeAndSmartDefault() {
        val paired = TaskWithDetails(
            TimelineTaskEntity(10L, "配对任务", startTimeMillis = todayNoonMs - 3_600_000L, deadlineMillis = todayNoonMs + 3_600_000L),
            workCat
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(paired),
            nowMillis = todayNoonMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val jumpStart = TimelineNavigationEngine.resolveJumpTarget(
            TimelineJumpRequest(1L, targetTaskId = 10L, targetNodeType = TimelineNodeType.START),
            layout,
            todayNoonMs
        )
        val jumpEnd = TimelineNavigationEngine.resolveJumpTarget(
            TimelineJumpRequest(2L, targetTaskId = 10L, targetNodeType = TimelineNodeType.DEADLINE),
            layout,
            todayNoonMs
        )
        assertNotNull(jumpStart)
        assertNotNull(jumpEnd)
        assertTrue(jumpEnd!!.targetXDp > jumpStart!!.targetXDp)

        // Regression test: explicit targetXDp (e.g. "← 起点" pill / LongSpanHorizonStrip) with targetNodeType=null
        // MUST jump to START even when task is already in-progress (must NOT snap back to DEADLINE!)
        val jumpByStartXDp = TimelineNavigationEngine.resolveJumpTarget(
            TimelineJumpRequest(3L, targetXDp = jumpStart.targetXDp, targetTaskId = 10L, targetNodeType = null),
            layout,
            todayNoonMs
        )
        assertNotNull(jumpByStartXDp)
        assertEquals(jumpStart.targetXDp, jumpByStartXDp!!.targetXDp, 0.5f)
        assertEquals(jumpStart.columnIndex, jumpByStartXDp.columnIndex)
    }

    @Test
    fun curveMorphSampler_interpolatesEndpointsAndClipsViewportAccurately() {
        val cols = listOf(100f, 260f, 420f, 580f, 740f)
        val sampled = CurveMorphSampler.sampleBaseWave(
            totalAxisPx = 900f,
            columnAxisPx = cols,
            startOffsetPx = 100f,
            halfWavePx = 160f,
            centerCrossPx = 300f,
            amplitudePx = 40f,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.HORIZON_ARC
        )
        assertTrue(sampled.size > 40)
        // Progress 0 matches fromStyle; progress 1 matches toStyle; midpoint is exact linear blend
        val midIdx = sampled.size / 2
        val y0 = sampled.evalCrossAtIndex(midIdx, 0f)
        val y1 = sampled.evalCrossAtIndex(midIdx, 1f)
        val yMid = sampled.evalCrossAtIndex(midIdx, 0.5f)
        assertEquals((y0 + y1) * 0.5f, yMid, 0.01f)

        // Viewport clipping skips points outside [250, 450]
        val range = sampled.visibleIndexRange(250f, 450f)
        assertTrue(range.first > 0)
        assertTrue(range.last < sampled.size - 1)
        assertTrue(sampled.axisCoords[range.first] <= 250f)
        assertTrue(sampled.axisCoords[range.last] >= 450f)
    }

    @Test
    fun continuousScrollWaveBloomAndBallisticAlpha_neverDropCardsDuringNormalScroll() {
        val cols = listOf(100f, 260f, 520f)

        // 1. Normal drag & scroll speed (<= 2400 dp/s) ALWAYS keeps 1.0f card alpha; ballistic (> 2400 dp/s) gently dims to 0.38f!
        assertEquals(1f, TimelineNavigationEngine.computeBallisticFlingCardAlpha(0f), 0.001f)
        assertEquals(1f, TimelineNavigationEngine.computeBallisticFlingCardAlpha(950f), 0.001f)
        assertEquals(1f, TimelineNavigationEngine.computeBallisticFlingCardAlpha(2400f), 0.001f)
        val midBallistic = TimelineNavigationEngine.computeBallisticFlingCardAlpha(2900f)
        assertTrue("Mid ballistic fling should smoothly attenuate between 0.38 and 1.0", midBallistic in 0.40f..0.95f)
        assertEquals(
            TimelineNavigationEngine.BALLISTIC_FLING_DIM_ALPHA,
            TimelineNavigationEngine.computeBallisticFlingCardAlpha(5000f),
            0.001f
        )

        // 2. Continuous scroll-wave bloom smoothly peaks at 1.0f on node center and cross-blooms 2 adjacent cards near midpoint!
        val atCol0 = TimelineNavigationEngine.computeProximityBloomWave(100f, cols, outerRadiusPx = 120f)
        assertEquals(1, atCol0.size)
        assertEquals(0, atCol0[0].columnIndex)
        assertEquals(1f, atCol0[0].bloom, 0.001f)

        val atMid01 = TimelineNavigationEngine.computeProximityBloomWave(180f, cols, outerRadiusPx = 120f)
        assertEquals("Midpoint between col 0 and col 1 within outerRadius should smoothly cross-bloom both!", 2, atMid01.size)
        assertTrue(atMid01[0].bloom in 0.15f..0.85f && atMid01[1].bloom in 0.15f..0.85f)

        // 3. Single-dock 3D Voronoi handoff: peaks cleanly on col0 & col1 and sinks smoothly to ~0 at exact midpoint!
        val dockAt0 = TimelineNavigationEngine.computeDockedFocalBloom(100f, cols, outerRadiusPx = 120f)
        assertNotNull(dockAt0)
        assertEquals(0, dockAt0!!.columnIndex)
        assertEquals(1f, dockAt0.bloom, 0.001f)

        val dockAtExactMid = TimelineNavigationEngine.computeDockedFocalBloom(180f, cols, outerRadiusPx = 120f)
        assertNull("Shared 3D dock should cleanly hand off (bloom -> 0) right across the Voronoi midpoint!", dockAtExactMid)

        val dockPastMid = TimelineNavigationEngine.computeDockedFocalBloom(210f, cols, outerRadiusPx = 120f)
        assertNotNull(dockPastMid)
        assertEquals(1, dockPastMid!!.columnIndex)
        assertTrue(dockPastMid.bloom > 0.35f)
    }

    @Test
    fun livingNowOrbBouncePhysicsAndRealTimePosInterpolation_behaveAccurately() {
        val anchors = TimelineNavigationEngine.buildMergedDateAnchors(
            columnPositionsPx = listOf(100f, 300f, 500f),
            columnTimestampsMillis = listOf(todayNoonMs - 3_600_000L, todayNoonMs, todayNoonMs + 3_600_000L),
            nowPosPx = 300f,
            nowMillis = todayNoonMs
        )
        // Exact midpoint timestamp (noon + 30 min) maps smoothly to pos 400f!
        val midPos = TimelineNavigationEngine.interpolatePosAtTimestamp(todayNoonMs + 1_800_000L, anchors, 300f)
        assertEquals(400f, midPos, 0.5f)
        // Endpoint clamping
        assertEquals(100f, TimelineNavigationEngine.interpolatePosAtTimestamp(todayNoonMs - 99_000_000L, anchors, 300f), 0.1f)
        assertEquals(500f, TimelineNavigationEngine.interpolatePosAtTimestamp(todayNoonMs + 99_000_000L, anchors, 300f), 0.1f)

        // Touchdown impact phase (p = 0.05): on ground, squashed wide, bright caustic flash + splash sparks!
        val impact = TimelineNavigationEngine.computeBouncingNowOrbPhysics(0.05f)
        assertEquals("At touchdown orb must contact ground", 0f, impact.heightNorm, 0.001f)
        assertTrue("Touchdown must squash horizontally wide", impact.scaleX > 1.15f)
        assertTrue("Touchdown must compress vertically flat", impact.scaleY < 0.85f)
        assertTrue("Touchdown must emit bright caustic flash", impact.impactFlashAlpha > 0.5f)
        assertTrue("Touchdown must emit expanding ripple 1", impact.ripple1Alpha > 0.5f)
        assertTrue("Touchdown must emit splash sparks", impact.splashAlpha > 0.5f)

        // Flight apex (p = 0.565): maximum altitude ~1.0, ripples still softly expanding!
        val apex = TimelineNavigationEngine.computeBouncingNowOrbPhysics(0.565f)
        assertTrue("Apex height must peak near 1.0", apex.heightNorm > 0.96f)
        assertEquals("Flash fades out by apex", 0f, apex.impactFlashAlpha, 0.001f)
        assertTrue("Secondary water ripple still visible during flight", apex.ripple2Alpha > 0.1f)
    }
}
