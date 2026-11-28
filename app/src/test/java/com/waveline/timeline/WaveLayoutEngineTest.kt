package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WavePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveLayoutEngineTest {
    private val baseNow = 1_760_000_000_000L
    private val hour = 3_600_000L
    private val workCat = CategoryEntity(id = 1L, name = "工作", colorHex = 0xFF38BDF8L, iconKey = "work")
    private val studyCat = CategoryEntity(id = 2L, name = "学习", colorHex = 0xFFA78BFAL, iconKey = "school")

    @Test
    fun waveY_hitsExactPeakAndTroughAtHalfWaveMultiples() {
        val center = 300f
        val amp = 50f
        val startOffset = 140f
        val halfWave = 166f

        val peak0 = WaveLayoutEngine.waveY(startOffset, startOffset, halfWave, center, amp)
        val trough1 = WaveLayoutEngine.waveY(startOffset + halfWave, startOffset, halfWave, center, amp)
        val peak2 = WaveLayoutEngine.waveY(startOffset + 2 * halfWave, startOffset, halfWave, center, amp)

        assertEquals(center - amp, peak0, 0.01f)
        assertEquals(center + amp, trough1, 0.01f)
        assertEquals(center - amp, peak2, 0.01f)
    }

    @Test
    fun peakTroughLayout_createsSingleNodesAndPairedSpanArc() {
        val startOnly = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 10L,
                title = "仅开始事件",
                categoryId = 1L,
                startTimeMillis = baseNow + 1 * hour,
                deadlineMillis = null
            ),
            category = workCat
        )
        val deadlineOnly = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 20L,
                title = "仅截止事件",
                categoryId = 2L,
                startTimeMillis = null,
                deadlineMillis = baseNow + 2 * hour
            ),
            category = studyCat
        )
        val bothSpan = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 30L,
                title = "起止弧线事件",
                categoryId = 1L,
                startTimeMillis = baseNow - 1 * hour,
                deadlineMillis = baseNow + 3 * hour
            ),
            category = workCat
        )

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(startOnly, deadlineOnly, bothSpan),
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        // 1 (startOnly) + 1 (deadlineOnly) + 2 (bothSpan) = 4 chronological nodes
        assertEquals(4, layout.nodes.size)
        assertEquals(WavePosition.PEAK, layout.nodes[0].wavePosition)
        assertEquals(WavePosition.TROUGH, layout.nodes[1].wavePosition)
        assertEquals(WavePosition.PEAK, layout.nodes[2].wavePosition)
        assertEquals(WavePosition.TROUGH, layout.nodes[3].wavePosition)

        // Exact chronological ordering: -1h (30 START), +1h (10 START), +2h (20 DDL), +3h (30 DDL)
        assertEquals(30L, layout.nodes[0].taskWithDetails.task.id)
        assertEquals(TimelineNodeType.START, layout.nodes[0].nodeType)
        assertTrue(layout.nodes[0].isPaired)

        assertEquals(10L, layout.nodes[1].taskWithDetails.task.id)
        assertFalse(layout.nodes[1].isPaired)

        assertEquals(20L, layout.nodes[2].taskWithDetails.task.id)
        assertEquals(TimelineNodeType.DEADLINE, layout.nodes[2].nodeType)
        assertFalse(layout.nodes[2].isPaired)

        assertEquals(30L, layout.nodes[3].taskWithDetails.task.id)
        assertEquals(TimelineNodeType.DEADLINE, layout.nodes[3].nodeType)
        assertTrue(layout.nodes[3].isPaired)

        // Only the paired event creates a connecting span arc
        assertEquals(1, layout.spanArcs.size)
        val arc = layout.spanArcs.first()
        assertEquals(30L, arc.taskId)
        assertEquals(layout.nodes[0].xDp, arc.startXDp, 0.01f)
        assertEquals(layout.nodes[3].xDp, arc.endXDp, 0.01f)
        assertTrue(arc.isInProgress)
        assertEquals(0.25f, arc.progressFraction, 0.01f)
    }

    @Test
    fun overlappingSpans_assignDistinctLanes() {
        val spanA = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 1L,
                title = "A",
                startTimeMillis = baseNow,
                deadlineMillis = baseNow + 4 * hour
            ),
            category = workCat
        )
        val spanB = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 2L,
                title = "B",
                startTimeMillis = baseNow + 1 * hour,
                deadlineMillis = baseNow + 5 * hour
            ),
            category = studyCat
        )

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(spanA, spanB),
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        assertEquals(2, layout.spanArcs.size)
        assertEquals(0, layout.spanArcs[0].laneIndex)
        assertEquals(1, layout.spanArcs[1].laneIndex)
    }

    @Test
    fun allCurveStyles_stayStrictlyWithinAmplitudeBounds() {
        val center = 250f
        val amp = 50f
        val startOffset = 148f
        val halfWave = 176f

        for (style in WaveCurveStyle.entries) {
            for (step in 0..40) {
                val x = startOffset + step * 22f
                val y = WaveLayoutEngine.waveY(x, startOffset, halfWave, center, amp, style)
                assertTrue("Style $style exceeded upper bound: $y", y >= center - amp - 0.01f)
                assertTrue("Style $style exceeded lower bound: $y", y <= center + amp + 0.01f)
            }
        }
    }

    @Test
    fun longSpanTasks_areClassifiedAsLongSpanWithoutCrowdingShortLanes() {
        val longProject = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 100L,
                title = "两周长期项目",
                startTimeMillis = baseNow - 1 * hour,
                deadlineMillis = baseNow + 14 * 24 * hour
            ),
            category = workCat
        )
        val shortDaily = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 101L,
                title = "短时段任务",
                startTimeMillis = baseNow + 2 * hour,
                deadlineMillis = baseNow + 5 * hour
            ),
            category = studyCat
        )

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(longProject, shortDaily),
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        val longArc = layout.spanArcs.first { it.taskId == 100L }
        val shortArc = layout.spanArcs.first { it.taskId == 101L }

        assertTrue(longArc.isLongSpan)
        assertFalse(shortArc.isLongSpan)
        // Short daily task keeps prime lane 0 even though longProject overlaps it!
        assertEquals(0, shortArc.laneIndex)
    }

    @Test
    fun fiveHourTaskSpanningSeveralSlots_isNotMisclassifiedAsLongSpan() {
        val fiveHourTask = TaskWithDetails(
            task = TimelineTaskEntity(
                id = 200L,
                title = "5小时工作流",
                startTimeMillis = baseNow,
                deadlineMillis = baseNow + 5 * hour
            ),
            category = workCat
        )
        // Insert 4 single-point milestones inside the 5-hour span so slot distance = 5
        val intermediates = (1..4).map { idx ->
            TaskWithDetails(
                task = TimelineTaskEntity(
                    id = 200L + idx,
                    title = "中途节点$idx",
                    startTimeMillis = baseNow + idx * hour,
                    deadlineMillis = null
                ),
                category = studyCat
            )
        }

        val layout = WaveLayoutEngine.buildLayout(
            tasks = listOf(fiveHourTask) + intermediates,
            nowMillis = baseNow + 2 * hour,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )

        val arc = layout.spanArcs.first { it.taskId == 200L }
        assertFalse("5-hour task must stay a regular bridge, not a long-horizon project", arc.isLongSpan)
    }

    @Test
    fun wavePhaseU_alignsUnevenProportionalNodesToExactPeaksAndTroughs() {
        val nodeXs = listOf(148f, 272f, 520f, 660f)
        val center = 300f
        val amp = 50f

        for (i in nodeXs.indices) {
            val u = WaveLayoutEngine.wavePhaseU(nodeXs[i], nodeXs, 148f, 166f)
            assertEquals(i.toDouble(), u, 0.0001)
            val y = WaveLayoutEngine.morphedWaveYForPhase(
                u = u,
                centerY = center,
                amplitude = amp,
                fromStyle = WaveCurveStyle.SINE_TIDE,
                toStyle = WaveCurveStyle.SINE_TIDE,
                progress = 1f
            )
            val expectedY = if (i % 2 == 0) center - amp else center + amp
            assertEquals(expectedY, y, 0.01f)
        }
    }

    @Test
    fun allCurveStyles_joinC1SmoothlyWithZeroKinkAcrossUnevenNodeGaps() {
        val nodeXs = listOf(120f, 240f, 560f, 690f, 990f) // Highly uneven 120dp vs 320dp gaps!
        val center = 300f
        val amp = 48f
        val eps = 0.25f

        for (style in WaveCurveStyle.entries) {
            fun evalY(x: Float): Float {
                val u = WaveLayoutEngine.wavePhaseU(x, nodeXs, 120f, 156f)
                return WaveLayoutEngine.morphedWaveYForPhase(u, center, amp, style, style, 1f)
            }
            for (i in 1 until nodeXs.lastIndex) {
                val x = nodeXs[i]
                val yMid = evalY(x)
                val leftSlope = (yMid - evalY(x - eps)) / eps
                val rightSlope = (evalY(x + eps) - yMid) / eps
                assertTrue(
                    "Style $style had C0 kink at uneven node $i (leftSlope=$leftSlope, rightSlope=$rightSlope)",
                    kotlin.math.abs(leftSlope - rightSlope) < 0.05f
                )
            }
        }
    }

    @Test
    fun multiTargetMountainLanes_capsVisibleLanesAtThreeAndFoldsLowPriorityOverflow() {
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "聚焦任务", startTimeMillis = baseNow - 1 * hour, deadlineMillis = baseNow + 4 * hour), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "进行中A", startTimeMillis = baseNow - 1 * hour, deadlineMillis = baseNow + 3 * hour), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "进行中B", startTimeMillis = baseNow - 1 * hour, deadlineMillis = baseNow + 5 * hour), workCat),
            TaskWithDetails(TimelineTaskEntity(4L, "未开始C", startTimeMillis = baseNow - 1 * hour, deadlineMillis = baseNow + 4 * hour), studyCat),
            TaskWithDetails(TimelineTaskEntity(5L, "已截止D", startTimeMillis = baseNow - 3 * hour, deadlineMillis = baseNow - 1 * hour + 30 * 60_000L), workCat),
            TaskWithDetails(TimelineTaskEntity(6L, "已完成E", startTimeMillis = baseNow - 1 * hour, deadlineMillis = baseNow + 4 * hour, isCompleted = true), studyCat)
        )
        // Use nowMillis = baseNow so tasks 1, 2, 3 are in-progress, 5 is expired (overlapping at -1h), 6 is completed!
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            focusedTaskId = 1L
        )
        val regularArcs = layout.spanArcs.filter { !it.isLongSpan }
        assertEquals(6, regularArcs.size)

        // Strict 3-lane ceiling: EVERY regular arc MUST stay within lanes 0..2 (never 3, 4, 5!)
        for (arc in regularArcs) {
            assertTrue("Lane exceeded 3-lane cap! taskId=${arc.taskId}, lane=${arc.laneIndex}", arc.laneIndex in 0..2)
        }
        // Focused + prime in-progress tasks occupy visible lanes 0..2 without folding
        val focused = regularArcs.first { it.taskId == 1L }
        assertFalse("Focused task must never be overflow-folded", focused.isOverflowFolded)
        assertEquals("Focused task should claim prime lane 0", 0, focused.laneIndex)

        // Completed lower-priority overlapping task MUST fold quietly onto base spine (lane 0, isOverflowFolded = true)
        val completed = regularArcs.first { it.taskId == 6L }
        assertTrue("Excess low-priority completed overlapping task must fold cleanly", completed.isOverflowFolded)
        assertEquals(0, completed.laneIndex)
    }
}
