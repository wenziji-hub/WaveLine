package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.Camera3DPreset
import com.waveline.timeline.domain.layout.Camera3DProjection
import com.waveline.timeline.domain.layout.Camera3DState
import com.waveline.timeline.domain.layout.GeoRect
import com.waveline.timeline.domain.layout.Spatial3DEngine
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.Vec3
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.WaveCurveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Spatial3DEngineTest {

    private val baseNow = 1_760_000_000_000L
    private val minMs = 60_000L
    private val hourMs = 3_600_000L
    private val dayMs = 24L * hourMs

    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")
    private val studyCat = CategoryEntity(2L, "学习", 0xFFA78BFAL, "school")
    private val healthCat = CategoryEntity(3L, "健康", 0xFF10B981L, "fitness")

    @Test
    fun camera3DProjection_mapsWorldAxesAccuratelyAndClipsNearPlaneWithoutExplosion() {
        val cam = Camera3DProjection(
            state = Camera3DState(focusZ = 100f, yawDeg = 0f, pitchDeg = 28f, distance = 460f, lookAheadZ = 180f),
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f
        )

        val origin = cam.project(Vec3(0f, 0f, 100f))
        val right = cam.project(Vec3(120f, 0f, 100f))
        val sky = cam.project(Vec3(0f, 120f, 100f))
        val future = cam.project(Vec3(0f, 0f, 520f))
        val behindEye = cam.project(Vec3(0f, 0f, -600f))

        assertTrue("Origin on runway must be visible", origin.visible)
        assertTrue("+X must project to the right of origin", right.screenX > origin.screenX + 20f)
        assertTrue("+Y sky point must project ABOVE origin (smaller screenY)", sky.screenY < origin.screenY - 20f)
        assertTrue("+Z future point must recede into horizon (smaller scale & higher screenY)", future.perspScale < origin.perspScale && future.screenY < origin.screenY)
        assertFalse("Point behind camera eye must not be visible", behindEye.visible)

        // Segment straddling camera near plane must clip cleanly with finite positive cameraZ
        val clipped = cam.projectClippedSegment(Vec3(0f, 0f, -600f), Vec3(0f, 0f, 300f))
        assertNotNull("Segment crossing near plane must return clipped visible segment", clipped)
        assertTrue(clipped!!.first.visible && clipped.second.visible)
        assertTrue(clipped.first.cameraZ >= cam.nearPlane)
        assertTrue(clipped.first.screenX.isFinite() && clipped.first.screenY.isFinite())

        // Segment entirely behind camera must return null
        assertNull(cam.projectClippedSegment(Vec3(0f, 0f, -700f), Vec3(0f, 0f, -500f)))
    }

    @Test
    fun allCameraPresetsAndYawZoomRanges_produceFiniteValidProjections() {
        for (preset in Camera3DPreset.entries) {
            for (yaw in listOf(-40f, 0f, 40f)) {
                for (zoom in listOf(0.58f, 1.0f, 1.85f)) {
                    val cam = Camera3DProjection(
                        state = Camera3DState(
                            focusZ = 200f,
                            yawDeg = yaw,
                            pitchDeg = preset.pitchDeg,
                            distance = preset.distance,
                            lookAheadZ = preset.lookAheadZ,
                            fovFactor = preset.fovFactor,
                            zoomScale = zoom
                        ),
                        viewportWidthPx = 1080f,
                        viewportHeightPx = 2200f
                    )
                    val p = cam.project(Vec3(0f, 12f, 220f))
                    assertTrue("Preset $preset yaw=$yaw zoom=$zoom must see focal runway point", p.visible)
                    assertTrue(p.screenX.isFinite() && p.screenY.isFinite() && p.perspScale > 0f)
                }
            }
        }
    }

    @Test
    fun spatial3DBridges_fansCrowdedMultiTargetsAcrossAzimuthPlanes_zeroSameFanCrossingsAndMaxTwoInner() {
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "聚焦主桥", categoryId = 1L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "交叉桥A", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 5 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "交叉桥B", categoryId = 3L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 6 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "内嵌套1", categoryId = 1L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 8 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(5L, "内嵌套2", categoryId = 2L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 7 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(6L, "内嵌套3", categoryId = 3L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(7L, "已截止", categoryId = 1L, startTimeMillis = baseNow - 4 * hourMs, deadlineMillis = baseNow - 1 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(8L, "内嵌套4", categoryId = 2L, startTimeMillis = baseNow + 30 * minMs, deadlineMillis = baseNow + 2 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(90L, "长周期答辩", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 43 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(91L, "长周期健身", categoryId = 3L, startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), healthCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 15 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            focusedTaskId = 1L
        )
        val specs = Spatial3DEngine.buildSpatial3DBridges(
            spanArcs = layout.spanArcs,
            startOffsetDp = layout.startOffsetDp,
            nowMillis = baseNow + 15 * minMs,
            focusedTaskId = 1L
        )

        // 1. Long-span tasks are physically isolated onto alternating outer 3D orbital rails!
        val outerRails = specs.filter { it.isLongOuterRail }
        assertEquals(2, outerRails.size)
        assertTrue("2 long-spans must split onto opposite outer 3D wings", outerRails[0].outerSideSign * outerRails[1].outerSideSign < 0f)
        assertTrue("Outer orbital rails must sit cleanly outside runway", outerRails.all { it.outerRailOffsetX >= 148f })

        // 2. Focused bridge claims crown zenith (fanSlot 0) and is never demoted!
        val focusedSpec = specs.first { it.arc.taskId == 1L }
        assertFalse(focusedSpec.isDeckTrack)
        assertEquals(0, focusedSpec.fanSlot)

        // 3. Regular sky bridges fan across multiple 3D azimuthal planes with ZERO same-fan interleaving
        //    and AT MOST 2 inner contained bridges per outer bridge in any fan plane!
        val skyRegular = specs.filter { !it.isLongOuterRail && !it.isDeckTrack }
        val distinctFans = skyRegular.map { it.fanSlot }.distinct()
        assertTrue("Crowded regular targets should fan across >= 3 3D azimuth planes, got $distinctFans", distinctFans.size >= 3)

        for (fan in distinctFans) {
            val inFan = skyRegular.filter { it.fanSlot == fan }
            for (i in inFan.indices) {
                for (j in i + 1 until inFan.size) {
                    val a = inFan[i]
                    val b = inFan[j]
                    if (a.arc.taskId == 1L || b.arc.taskId == 1L) continue
                    assertFalse(
                        "Same 3D fan plane $fan had interleaving bridges ${a.arc.taskId} & ${b.arc.taskId}",
                        StarBridgeGeometry.strictlyInterleaves(a.zStart, a.zEnd, b.zStart, b.zEnd)
                    )
                }
                val innerCount = inFan.count { other ->
                    other.arc.taskId != inFan[i].arc.taskId &&
                        other.zStart >= inFan[i].zStart - 1f &&
                        other.zEnd <= inFan[i].zEnd + 1f &&
                        (other.zEnd - other.zStart) < (inFan[i].zEnd - inFan[i].zStart) - 1f
                }
                assertTrue("3D fan plane $fan exceeded Max-2-Inner-Layers rule: $innerCount", innerCount <= 2)
            }
        }
    }

    @Test
    fun spatial3DCardResolution_12DenseTasksAcrossAllPresets_strictlyZeroScreenOverlapAndPaintersOrder() {
        val tasks = (1L..12L).map { idx ->
            val offsetMin = (idx / 2) * 35L // Includes simultaneous pairs & dense adjacent columns!
            TaskWithDetails(
                TimelineTaskEntity(
                    id = idx,
                    title = "三维目标 $idx",
                    categoryId = (idx % 3) + 1L,
                    startTimeMillis = baseNow + offsetMin * minMs,
                    deadlineMillis = baseNow + (offsetMin + 90L) * minMs
                ),
                when (idx % 3) {
                    0L -> healthCat
                    1L -> workCat
                    else -> studyCat
                }
            )
        }
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 45 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val colZs = layout.timeColumns.map { Spatial3DEngine.mapLayoutXToWorldZ(it.xDp, layout.startOffsetDp) }
        val halfWaveZ = layout.halfWaveLengthDp * Spatial3DEngine.WORLD_Z_PER_LAYOUT_DP
        fun evalSpine(z: Float) = Spatial3DEngine.evalWorldSpine(
            z, colZs, 0f, halfWaveZ, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f
        )
        val anchors = Spatial3DEngine.buildCardAnchors3D(layout.timeColumns, colZs, ::evalSpine)
        val nowZ = Spatial3DEngine.mapLayoutXToWorldZ(layout.nowXDp, layout.startOffsetDp)

        for (preset in Camera3DPreset.entries) {
            for (yaw in listOf(preset.yawDeg, -32f, 32f)) {
                val cam = Camera3DProjection(
                    state = Camera3DState(
                        focusZ = nowZ,
                        yawDeg = yaw,
                        pitchDeg = preset.pitchDeg,
                        distance = preset.distance,
                        lookAheadZ = preset.lookAheadZ,
                        fovFactor = preset.fovFactor,
                        zoomScale = 1.0f
                    ),
                    viewportWidthPx = 1080f,
                    viewportHeightPx = 1920f
                )
                val cards = Spatial3DEngine.resolveScreenCardPositions3D(
                    anchors = anchors,
                    camera = cam,
                    baseCardWidthPx = 154f * 3f,
                    baseCardHeightPx = 64f * 3f,
                    topBoundPx = 42f,
                    bottomBoundPx = 1720f,
                    sidePadPx = 30f,
                    minGapPx = 21f
                )
                assertTrue("Preset $preset yaw=$yaw should show foreground cards", cards.isNotEmpty())

                // 1. Strict Far-to-Near Painter's Order
                for (i in 1 until cards.size) {
                    assertTrue(
                        "Cards must be sorted Far-to-Near for Painter's Order",
                        cards[i - 1].cameraZ >= cards[i].cameraZ - 0.01f
                    )
                }

                // 2. STRICT ZERO SCREEN-SPACE OVERLAP across EVERY pair of visible cards!
                for (i in cards.indices) {
                    val a = cards[i]
                    val rA = GeoRect(a.screenLeft, a.screenTop, a.screenLeft + a.widthPx, a.screenTop + a.heightPx)
                    assertTrue("Card $i left out of bounds", rA.left >= 29.5f)
                    assertTrue("Card $i right out of bounds", rA.right <= 1050.5f)
                    for (j in i + 1 until cards.size) {
                        val b = cards[j]
                        val rB = GeoRect(b.screenLeft, b.screenTop, b.screenLeft + b.widthPx, b.screenTop + b.heightPx)
                        assertFalse(
                            "3D Cards ${a.node.nodeKey} & ${b.node.nodeKey} overlapped in $preset yaw=$yaw! rA=$rA rB=$rB",
                            rA.intersects(rB)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun worldSpine3D_allFiveCurveStyles_produceSmoothBoundedCoordinates() {
        val colZs = listOf(0f, 220f, 440f, 660f, 880f)
        for (style in WaveCurveStyle.entries) {
            var prev = Spatial3DEngine.evalWorldSpine(0f, colZs, 0f, 220f, style, style, 1f)
            for (step in 1..88) {
                val z = step * 10f
                val cur = Spatial3DEngine.evalWorldSpine(z, colZs, 0f, 220f, style, style, 1f)
                assertTrue("Style $style produced non-finite 3D point", cur.x.isFinite() && cur.y.isFinite() && cur.z.isFinite())
                assertTrue("Style $style X exceeded runway corridor: ${cur.x}", abs(cur.x) <= 40f)
                assertTrue("Style $style Y exceeded vertical bounds: ${cur.y}", cur.y in -25f..45f)
                assertTrue("Style $style jumped discontinuously between steps", abs(cur.y - prev.y) < 12f && abs(cur.x - prev.x) < 12f)
                prev = cur
            }
        }
    }
}
