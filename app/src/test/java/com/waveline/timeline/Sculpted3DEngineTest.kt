package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.Camera3DConfig
import com.waveline.timeline.domain.layout.ProjectedPoint3D
import com.waveline.timeline.domain.layout.Scene3DSnapshot
import com.waveline.timeline.domain.layout.Sculpted3DEngine
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.layout.ZoomAdaptiveSpanState
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.WaveCurveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Pure JVM tests for WaveLine v8.0「浮光时台」3D engine (ZERO java.awt imports!).
 * Also provides an env-gated real-engine scene exporter (`WAVELINE_RENDER_3D_PREVIEW_DIR`)
 * outputting 1080x2160 vector SVG + structured JSON previews directly from [Sculpted3DEngine.buildScene].
 */
class Sculpted3DEngineTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val baseDay = LocalDate.of(2026, 11, 28)
    private val nowMs = baseDay.atTime(16, 20).atZone(zone).toInstant().toEpochMilli()
    private val hourMs = 3_600_000L

    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")
    private val healthCat = CategoryEntity(2L, "健康", 0xFF10B981L, "fitness")
    private val studyCat = CategoryEntity(3L, "学习", 0xFFA78BFAL, "school")
    private val lifeCat = CategoryEntity(4L, "生活", 0xFFF472B6L, "home")

    private fun buildRichSampleTasks(): List<TaskWithDetails> {
        fun at(dayOffset: Long, hour: Int, min: Int): Long =
            baseDay.plusDays(dayOffset).atTime(hour, min).atZone(zone).toInstant().toEpochMilli()

        return listOf(
            TaskWithDetails(
                TimelineTaskEntity(1L, "晨会同步", categoryId = 1L, startTimeMillis = at(0, 9, 30), deadlineMillis = at(0, 14, 0)),
                workCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(2L, "产品评审", categoryId = 3L, startTimeMillis = at(0, 13, 0), deadlineMillis = at(0, 16, 0)),
                studyCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(3L, "核心算法压测", categoryId = 1L, startTimeMillis = at(0, 14, 30), deadlineMillis = at(0, 18, 0)),
                workCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(4L, "晚间慢跑", categoryId = 2L, startTimeMillis = at(0, 20, 0), deadlineMillis = at(0, 21, 0)),
                healthCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(5L, "当日复盘", categoryId = 4L, startTimeMillis = null, deadlineMillis = at(0, 21, 30)),
                lifeCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(6L, "设计稿终审", categoryId = 3L, startTimeMillis = at(1, 10, 0), deadlineMillis = at(1, 15, 0)),
                studyCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(7L, "周末长程规划", categoryId = 2L, startTimeMillis = at(1, 11, 0), deadlineMillis = at(1, 17, 30)),
                healthCat
            )
        )
    }

    @Test
    fun telephotoProjection_preservesDepthOrderingElevationAndGentleScaleRange() {
        val cam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = 200f
        )
        val earlier = Sculpted3DEngine.project(0f, 0f, 0f, cam)
        val focal = Sculpted3DEngine.project(0f, 200f, 0f, cam)
        val later = Sculpted3DEngine.project(0f, 400f, 0f, cam)
        val elevated = Sculpted3DEngine.project(0f, 200f, 36f, cam)

        // Gentle telephoto perspective: earlier < focal < later in scale and screenY
        assertTrue("Earlier time should gently shrink", earlier.scale < focal.scale)
        assertTrue("Later time should gently grow", later.scale > focal.scale)
        assertTrue("Scale must stay in eye-comfortable telephoto range", earlier.scale > 0.78f && later.scale < 1.24f)
        assertTrue("Earlier time projects higher on screen than later time", earlier.y < focal.y && focal.y < later.y)

        // Physical +Z elevation must lift clearly upward on screen
        assertTrue("Elevated Z must project upward (-screenY)", elevated.y < focal.y - 60f)
    }

    @Test
    fun adaptive3DArches_respectStrictBudgetNonCrossingAndFlingDampening() {
        val tasks = buildRichSampleTasks()
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)
        val cam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY
        )

        // 1. Settled reading state: NEVER shows all arches at once; strictly <= 2 non-crossing arches!
        val settledScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = cam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertTrue("At least 1 relevant focal arch should elevate when settled", settledScene.elevatedArches.isNotEmpty())
        assertTrue(
            "3D view must NEVER dump all arches at once (strict budget <= 2)",
            settledScene.elevatedArches.size <= Sculpted3DEngine.MAX_AMBIENT_3D_ARCHES
        )
        for (i in settledScene.elevatedArches.indices) {
            for (j in i + 1 until settledScene.elevatedArches.size) {
                val a = settledScene.elevatedArches[i]
                val b = settledScene.elevatedArches[j]
                assertFalse(
                    "Elevated 3D arches must NEVER strictly interleave!",
                    StarBridgeGeometry.strictlyInterleaves(a.startWorldY, a.endWorldY, b.startWorldY, b.endWorldY)
                )
            }
        }
        assertNotNull("NOW glass blade must render when camera is at NOW", settledScene.nowBlade)
        assertTrue("Stepped day terraces must be generated", settledScene.terraces.size >= 2)

        // 2. Rapid fling (>= 750dp/s): dampens new ambient 3D arches while KEEPING continuous scroll-wave focal bloom alive!
        val flingScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = cam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 1200f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals("Fast fling with empty previous set must not pop new ambient arches", 0, flingScene.elevatedArches.size)
        assertNotNull("Continuous scroll-wave focal bloom must stay alive during normal/medium scroll", flingScene.focalColumnIndex)
        assertTrue("Focal beacon should carry non-zero smooth focalBloom", flingScene.beacons.any { it.focalBloom > 0.1f })

        // 2b. Live exitingArches projection: dissolving arch stays projected even after exiting elevated pool!
        val dissolvingScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = cam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 1200f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone,
            exitingArchTaskIds = settledScene.elevatedArchTaskIds
        )
        assertEquals(settledScene.elevatedArchTaskIds, dissolvingScene.exitingArches.map { it.arc.taskId }.toSet())
        dissolvingScene.exitingArches.forEach { arch ->
            assertEquals("Exiting arch must include groundBaseCurve for smooth dissolve", arch.outerCurve.size, arch.groundBaseCurve.size)
        }

        // 3. Ambient arches OFF + focused task -> elevates ONLY the focused arch!
        val focusedOnlyScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = cam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = 3L,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = false,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals(1, focusedOnlyScene.elevatedArches.size)
        assertEquals(3L, focusedOnlyScene.elevatedArches.first().arc.taskId)

        // 4. Priority beacon elevation: urgent / in-progress beacon floats higher than calm future beacon!
        val priorityBeacons = settledScene.beacons.filter { it.isElevatedPriority }
        val normalBeacons = settledScene.beacons.filter { !it.isElevatedPriority }
        assertTrue(priorityBeacons.isNotEmpty() && normalBeacons.isNotEmpty())
        assertTrue(
            "Urgent/in-progress beacons must physically hover higher than normal beacons",
            priorityBeacons.first().hoverHeightDp > normalBeacons.first().hoverHeightDp
        )
    }

    @Test
    fun v81ZoomAdaptive3DArches_hideWideOnStretchAndFoldCrowdedShortOnShrink() {
        fun at(dayOffset: Long, hour: Int, min: Int): Long =
            baseDay.plusDays(dayOffset).atTime(hour, min).atZone(zone).toInstant().toEpochMilli()

        val tasks = listOf(
            // Macro multi-day span (~very wide when zoomed IN to 2.2x!)
            TaskWithDetails(TimelineTaskEntity(10L, "跨日大项目", categoryId = 1L, startTimeMillis = at(0, 8, 0), deadlineMillis = at(1, 20, 0)), workCat),
            // Medium span inside day 0
            TaskWithDetails(TimelineTaskEntity(11L, "核心方案", categoryId = 3L, startTimeMillis = at(0, 10, 0), deadlineMillis = at(0, 15, 0)), studyCat),
            // Short span inside day 0
            TaskWithDetails(TimelineTaskEntity(12L, "快速站会", categoryId = 2L, startTimeMillis = at(0, 11, 0), deadlineMillis = at(0, 12, 0)), healthCat),
            // Extra anchor columns to spread timeline across 2 days
            TaskWithDetails(TimelineTaskEntity(13L, "午间复盘", categoryId = 4L, startTimeMillis = at(0, 13, 0), deadlineMillis = at(0, 14, 0)), lifeCat),
            TaskWithDetails(TimelineTaskEntity(14L, "次日评审", categoryId = 1L, startTimeMillis = at(1, 9, 0), deadlineMillis = at(1, 16, 0)), workCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = at(0, 12, 30),
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )

        // 1. Zoom IN to 2.2x centered around day 0 noon: macro span 10 encloses viewport / exceeds stretched max -> HIDDEN_WIDE!
        val worldIn = Sculpted3DEngine.computeWorldGeometry(layout, 2.2f, zone)
        val camIn = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = worldIn.nowWorldY, zoomScale = 2.2f)
        val sceneIn = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = camIn,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = at(0, 12, 30),
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals("Macro span 10 should hide cleanly into HIDDEN_WIDE at 2.2x stretch", ZoomAdaptiveSpanState.HIDDEN_WIDE, sceneIn.spanStates[10L])
        assertTrue("HIDDEN_WIDE task must be listed in hiddenWideTaskIds", 10L in sceneIn.hiddenWideTaskIds)
        assertFalse("HIDDEN_WIDE task must NEVER elevate as a 3D arch", 10L in sceneIn.elevatedArchTaskIds)
        assertFalse("HIDDEN_WIDE task must NEVER draw a recessed terrace rail", sceneIn.recessedRails.any { it.arc.taskId == 10L })

        // 2. Zoom OUT to 0.40x: short crowded span 12 folds into FOLDED_SHORT while macro span 10 stays eligible!
        val worldOut = Sculpted3DEngine.computeWorldGeometry(layout, 0.40f, zone)
        val camOut = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = worldOut.nowWorldY, zoomScale = 0.40f)
        val sceneOut = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = camOut,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = at(0, 12, 30),
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals("Short crowded span 12 should fold at 0.40x zoom-out", ZoomAdaptiveSpanState.FOLDED_SHORT, sceneOut.spanStates[12L])
        assertEquals("Macro span 10 should become ACTIVE at 0.40x zoom-out", ZoomAdaptiveSpanState.ACTIVE_BRIDGE, sceneOut.spanStates[10L])
    }

    @Test
    fun allFiveCurveStylesAndHitTest_produceCleanFramed3DGeometry() {
        val tasks = buildRichSampleTasks()
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)
        val cam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY
        )

        for (style in WaveCurveStyle.entries) {
            val scene = Sculpted3DEngine.buildScene(
                layout = layout,
                camera = cam,
                fromStyle = WaveCurveStyle.ORGANIC_HILLS,
                toStyle = style,
                morphProgress = 0.5f,
                nowMillis = nowMs,
                focusedTaskId = null,
                pinnedFocalColumnIndex = null,
                scrollVelocityDpPerSec = 0f,
                showFloatingArches = true,
                previousElevatedArchTaskIds = emptySet(),
                zoneId = zone
            )
            assertTrue("Ribbon must be sampled for $style", scene.ribbonSamples.size >= 30)
            val onScreen = scene.beacons.filter { it.headCenter.y in 80f..2080f }
            assertTrue("Expected visible beacons for $style", onScreen.size >= 4)
            for (b in onScreen) {
                assertTrue("Beacon coords finite for $style", b.headCenter.x.isFinite() && b.headCenter.y.isFinite())
                assertTrue(
                    "Beacon '${b.shortTitle}' drifted outside safe horizontal framing for $style: x=${b.headCenter.x}",
                    b.headCenter.x in 90f..980f
                )
            }
            // Hit-testing exact center of focal beacon must return it cleanly!
            val target = onScreen.first()
            val hit = Sculpted3DEngine.hitTestBeacon(target.headCenter.x, target.headCenter.y, scene.beacons, 90f)
            assertNotNull("Hit test must find beacon at its projected screen center", hit)
            assertEquals(target.columnIndex, hit!!.columnIndex)
        }
    }

    @Test
    fun narrowDayGapZoomRemapAndRecessedRailStability_holdUnderAdversarialEdgeCases() {
        // 1. Regression test for narrow empty-today terrace gap (used to crash with IllegalArgumentException!)
        val yesterdayLate = baseDay.minusDays(1).atTime(23, 55).atZone(zone).toInstant().toEpochMilli()
        val todayEarlyNow = baseDay.atTime(0, 2).atZone(zone).toInstant().toEpochMilli()
        val tomorrowEarly = baseDay.plusDays(1).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
        val narrowTasks = listOf(
            TaskWithDetails(TimelineTaskEntity(101L, "昨夜收尾", categoryId = 1L, startTimeMillis = yesterdayLate), workCat),
            TaskWithDetails(TimelineTaskEntity(102L, "明晨启动", categoryId = 2L, deadlineMillis = tomorrowEarly), healthCat)
        )
        val narrowLayout = WaveLayoutEngine.buildLayout(
            tasks = narrowTasks,
            nowMillis = todayEarlyNow,
            layoutMode = TimelineLayoutMode.PROPORTIONAL,
            timeScale = TimeScale.MONTH,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val narrowWorld = Sculpted3DEngine.computeWorldGeometry(narrowLayout, 0.38f, zone)
        val narrowScene = Sculpted3DEngine.buildScene(
            layout = narrowLayout,
            camera = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = narrowWorld.nowWorldY, zoomScale = 0.38f),
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = todayEarlyNow,
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals("Should cleanly generate all 3 day terraces without throwing", 3, narrowScene.terraces.size)
        narrowScene.terraces.forEach { t ->
            assertTrue("Terrace label coordinates must be finite", t.labelPos.x.isFinite() && t.labelPos.y.isFinite())
        }

        // 2. Regression test for zoom focal remapping (must keep focal column locked across 0.38x <-> 2.20x!)
        val richLayout = WaveLayoutEngine.buildLayout(
            tasks = buildRichSampleTasks(),
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val w1 = Sculpted3DEngine.computeWorldGeometry(richLayout, 1.0f, zone)
        val w2 = Sculpted3DEngine.computeWorldGeometry(richLayout, 2.0f, zone)
        val wSmall = Sculpted3DEngine.computeWorldGeometry(richLayout, 0.40f, zone)
        val targetCol = 5
        val remappedUp = Sculpted3DEngine.remapScrollWorldYForZoom(w1.columnWorldYs[targetCol], w1, w2)
        assertEquals("Zooming 1x->2x must keep focal column locked", w2.columnWorldYs[targetCol], remappedUp, 0.25f)
        val remappedDown = Sculpted3DEngine.remapScrollWorldYForZoom(w2.columnWorldYs[targetCol], w2, wSmall)
        assertEquals("Zooming 2x->0.4x must keep focal column locked", wSmall.columnWorldYs[targetCol], remappedDown, 0.25f)

        // 3. Regression test for 3D arch curvature & thickness (NEVER collapses into a straight stick at 0° or ±18° peek!)
        for (dragYaw in listOf(-18f, 0f, 18f)) {
            val cam = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = w1.nowWorldY, dragYawDeg = dragYaw)
            val scene = Sculpted3DEngine.buildScene(
                layout = richLayout,
                camera = cam,
                fromStyle = WaveCurveStyle.ORGANIC_HILLS,
                toStyle = WaveCurveStyle.ORGANIC_HILLS,
                morphProgress = 1f,
                nowMillis = nowMs,
                focusedTaskId = 3L,
                pinnedFocalColumnIndex = null,
                scrollVelocityDpPerSec = 0f,
                showFloatingArches = true,
                previousElevatedArchTaskIds = emptySet(),
                zoneId = zone
            )
            assertTrue("Expected at least 1 elevated arch at yaw=$dragYaw", scene.elevatedArches.isNotEmpty())
            scene.elevatedArches.forEach { arch ->
                val p0 = arch.outerCurve.first()
                val p1 = arch.outerCurve.last()
                val mid = arch.outerCurve[arch.outerCurve.size / 2]
                val chordLen = kotlin.math.hypot(p1.x - p0.x, p1.y - p0.y).coerceAtLeast(1f)
                val perpDist = kotlin.math.abs((mid.x - p0.x) * (p1.y - p0.y) - (mid.y - p0.y) * (p1.x - p0.x)) / chordLen
                assertTrue(
                    "Arch ${arch.arc.taskId} collapsed too flat at dragYaw=$dragYaw (perpDist=$perpDist px)",
                    perpDist >= 55f
                )
                val midInner = arch.innerCurve[arch.innerCurve.size / 2]
                val bandThick = kotlin.math.hypot(mid.x - midInner.x, mid.y - midInner.y)
                assertTrue(
                    "Arch ${arch.arc.taskId} crown thickness collapsed at dragYaw=$dragYaw (thick=$bandThick px)",
                    bandThick >= 18f
                )
            }
        }

        // 4. Regression test for recessed rail lateral stability across scroll positions (NEVER flips sides on scroll!)
        val earlyCam = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = w1.columnWorldYs[1])
        val earlyScene = Sculpted3DEngine.buildScene(
            layout = richLayout,
            camera = earlyCam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = 3L,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = false,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        val laterCam = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = w1.columnWorldYs[6])
        val laterScene = Sculpted3DEngine.buildScene(
            layout = richLayout,
            camera = laterCam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = 3L,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = false,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        val sharedRailIds = earlyScene.recessedRails.map { it.arc.taskId }.toSet()
            .intersect(laterScene.recessedRails.map { it.arc.taskId }.toSet())
        assertTrue("Expected shared recessed rails across scroll views", sharedRailIds.isNotEmpty())
        for (tid in sharedRailIds) {
            val r1 = earlyScene.recessedRails.first { it.arc.taskId == tid }
            val r2 = laterScene.recessedRails.first { it.arc.taskId == tid }
            val p1 = r1.points[r1.points.size / 2]
            val p2 = r2.points[r2.points.size / 2]
            val rib1 = earlyScene.ribbonSamples.minBy { kotlin.math.abs(it.centerTop.y - p1.y) }.centerTop.x
            val rib2 = laterScene.ribbonSamples.minBy { kotlin.math.abs(it.centerTop.y - p2.y) }.centerTop.x
            val side1 = p1.x - rib1
            val side2 = p2.x - rib2
            assertTrue(
                "Recessed rail $tid teleported across the ribbon on scroll! side1=$side1, side2=$side2",
                side1 * side2 > 0f
            )
        }
    }

    @Test
    fun exportRealEngine3DPreviewIfRequested() {
        val outDirPath = System.getenv("WAVELINE_RENDER_3D_PREVIEW_DIR")
        if (outDirPath.isNullOrBlank()) return

        val outDir = File(outDirPath).apply { mkdirs() }
        val tasks = buildRichSampleTasks()
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)

        val defaultCam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY
        )
        val peekCam = defaultCam.copy(dragYawDeg = 18f)

        val defaultScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = defaultCam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        val peekScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = peekCam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            focusedTaskId = 3L,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = defaultScene.elevatedArchTaskIds,
            zoneId = zone
        )

        // Verify ALL on-screen beacons stay cleanly framed inside the 1080px horizontal viewport (no diagonal drift!)
        val onScreenBeacons = defaultScene.beacons.filter { it.headCenter.y in 80f..2080f }
        assertTrue("Expected visible on-screen beacons in default 3D stage", onScreenBeacons.size >= 4)
        for (b in onScreenBeacons) {
            assertTrue("Beacon x=${b.headCenter.x} must be finite", b.headCenter.x.isFinite())
            assertTrue("Beacon y=${b.headCenter.y} must be finite", b.headCenter.y.isFinite())
            assertTrue(
                "Beacon '${b.shortTitle}' drifted outside safe horizontal framing: x=${b.headCenter.x}",
                b.headCenter.x in 90f..980f
            )
        }

        File(outDir, "preview_3d_dark_default.svg").writeText(renderSceneToSvg(defaultScene, darkTheme = true))
        File(outDir, "preview_3d_light_default.svg").writeText(renderSceneToSvg(defaultScene, darkTheme = false))
        File(outDir, "preview_3d_dark_peek_18deg.svg").writeText(renderSceneToSvg(peekScene, darkTheme = true))
        File(outDir, "preview_3d_scene_dump.json").writeText(exportSceneToJson(defaultScene))

        assertTrue(File(outDir, "preview_3d_dark_default.svg").length() > 1000L)
        assertTrue(File(outDir, "preview_3d_light_default.svg").length() > 1000L)
        assertTrue(File(outDir, "preview_3d_scene_dump.json").length() > 500L)
    }

    private fun f(v: Float): String = String.format(Locale.US, "%.1f", v)

    private fun escXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun svgRoundedQuad(
        p0: ProjectedPoint3D,
        p1: ProjectedPoint3D,
        p2: ProjectedPoint3D,
        p3: ProjectedPoint3D,
        maxCornerPx: Float
    ): String {
        val xs = floatArrayOf(p0.x, p1.x, p2.x, p3.x)
        val ys = floatArrayOf(p0.y, p1.y, p2.y, p3.y)
        val sb = StringBuilder(160)
        for (i in 0 until 4) {
            val prev = (i + 3) and 3
            val next = (i + 1) and 3
            val vx = xs[i]
            val vy = ys[i]
            val dpx = xs[prev] - vx
            val dpy = ys[prev] - vy
            val lp = kotlin.math.hypot(dpx, dpy).coerceAtLeast(1f)
            val rp = kotlin.math.min(maxCornerPx, lp * 0.32f)
            val dnx = xs[next] - vx
            val dny = ys[next] - vy
            val ln = kotlin.math.hypot(dnx, dny).coerceAtLeast(1f)
            val rn = kotlin.math.min(maxCornerPx, ln * 0.32f)
            val ix = vx + dpx * (rp / lp)
            val iy = vy + dpy * (rp / lp)
            val ox = vx + dnx * (rn / ln)
            val oy = vy + dny * (rn / ln)
            sb.append(if (i == 0) "M " else " L ").append(f(ix)).append(',').append(f(iy))
            sb.append(" Q ").append(f(vx)).append(',').append(f(vy)).append(' ').append(f(ox)).append(',').append(f(oy))
        }
        sb.append(" Z")
        return sb.toString()
    }

    private fun svgSmoothCurve(pts: List<ProjectedPoint3D>, moveToFirst: Boolean = true, reversed: Boolean = false): String {
        if (pts.size < 2) return ""
        val sb = StringBuilder(pts.size * 22)
        val startIdx = if (reversed) pts.lastIndex else 0
        val step = if (reversed) -1 else 1
        var prevX = pts[startIdx].x
        var prevY = pts[startIdx].y
        sb.append(if (moveToFirst) "M " else " L ").append(f(prevX)).append(',').append(f(prevY))
        var idx = startIdx + step
        var stepped = 1
        while (stepped < pts.size) {
            val x = pts[idx].x
            val y = pts[idx].y
            val mx = (prevX + x) * 0.5f
            val my = (prevY + y) * 0.5f
            if (stepped == 1) {
                sb.append(" L ").append(f(mx)).append(',').append(f(my))
            } else {
                sb.append(" Q ").append(f(prevX)).append(',').append(f(prevY)).append(' ').append(f(mx)).append(',').append(f(my))
            }
            prevX = x
            prevY = y
            idx += step
            stepped++
        }
        sb.append(" L ").append(f(prevX)).append(',').append(f(prevY))
        return sb.toString()
    }

    private fun renderSceneToSvg(scene: Scene3DSnapshot, darkTheme: Boolean): String {
        val w = scene.camera.viewportWidthPx.toInt()
        val h = scene.camera.viewportHeightPx.toInt()
        val bgTop = if (darkTheme) "#071022" else "#EAF2FC"
        val bgMid = if (darkTheme) "#0D1B36" else "#F5F9FF"
        val bgBot = if (darkTheme) "#060B18" else "#E2EDF9"
        val sb = StringBuilder(24_576)
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h">""").append('\n')
        sb.append("  <defs>\n")
        sb.append("""    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="$bgTop"/><stop offset="55%" stop-color="$bgMid"/><stop offset="100%" stop-color="$bgBot"/></linearGradient>""").append('\n')
        sb.append("""    <radialGradient id="skyHalo1" cx="22%" cy="14%" r="72%"><stop offset="0%" stop-color="#38BDF8" stop-opacity="${if (darkTheme) "0.18" else "0.12"}"/><stop offset="100%" stop-color="#38BDF8" stop-opacity="0"/></radialGradient>""").append('\n')
        sb.append("""    <radialGradient id="skyHalo2" cx="84%" cy="72%" r="65%"><stop offset="0%" stop-color="#A78BFA" stop-opacity="${if (darkTheme) "0.12" else "0.08"}"/><stop offset="100%" stop-color="#A78BFA" stop-opacity="0"/></radialGradient>""").append('\n')
        sb.append("""    <linearGradient id="terraceTop" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#2B466E" else "#FFFFFF"}" stop-opacity="${if (darkTheme) "0.56" else "0.86"}"/><stop offset="52%" stop-color="${if (darkTheme) "#162744" else "#F1F7FE"}" stop-opacity="${if (darkTheme) "0.44" else "0.74"}"/><stop offset="100%" stop-color="${if (darkTheme) "#111F39" else "#E4EFFB"}" stop-opacity="${if (darkTheme) "0.54" else "0.78"}"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="terraceWall" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#28436B" else "#E4F0FC"}" stop-opacity="${if (darkTheme) "0.58" else "0.82"}"/><stop offset="100%" stop-color="${if (darkTheme) "#0D1B35" else "#CBDDF1"}" stop-opacity="${if (darkTheme) "0.64" else "0.72"}"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="ribbon" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#67E8F9" stop-opacity="0.86"/><stop offset="52%" stop-color="#60A5FA" stop-opacity="0.84"/><stop offset="100%" stop-color="#A78BFA" stop-opacity="0.82"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="ribbonWall" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#1E4B78" stop-opacity="0.62"/><stop offset="100%" stop-color="#2E2364" stop-opacity="0.60"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="archGlass" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#34D399" stop-opacity="0.70"/><stop offset="35%" stop-color="#38BDF8" stop-opacity="0.64"/><stop offset="70%" stop-color="#A78BFA" stop-opacity="0.68"/><stop offset="100%" stop-color="#FB7185" stop-opacity="0.72"/></linearGradient>""").append('\n')
        sb.append("""    <filter id="softBlur" x="-25%" y="-25%" width="150%" height="150%"><feGaussianBlur stdDeviation="14"/></filter>""").append('\n')
        sb.append("""    <filter id="glowBlur" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="18"/></filter>""").append('\n')
        sb.append("  </defs>\n")
        sb.append("""  <rect width="$w" height="$h" fill="url(#bg)"/>""").append('\n')
        sb.append("""  <rect width="$w" height="$h" fill="url(#skyHalo1)"/>""").append('\n')
        sb.append("""  <rect width="$w" height="$h" fill="url(#skyHalo2)"/>""").append('\n')

        // 1. Chamfered Translucent Frosted-Glass Day Terraces (rounded corners + feathered shadows!)
        val tRim = if (darkTheme) "rgba(255,255,255,0.28)" else "rgba(255,255,255,0.95)"
        val tLabelCol = if (darkTheme) "rgba(203,213,225,0.78)" else "rgba(71,85,105,0.82)"
        val showLeftWall = scene.camera.effectiveYawDeg > 0f

        scene.terraces.forEach { t ->
            val cornerPx = 54f * t.topFL.scale.coerceIn(0.8f, 1.15f)
            val shPath = svgRoundedQuad(t.shadowBL, t.shadowBR, t.shadowFR, t.shadowFL, cornerPx)
            sb.append("""  <path d="$shPath" fill="${if (darkTheme) "rgba(2,7,20,0.42)" else "rgba(15,23,42,0.12)"}" filter="url(#softBlur)"/>""").append('\n')
            val frontWall = svgRoundedQuad(t.topFL, t.topFR, t.botFR, t.botFL, 16f)
            sb.append("""  <path d="$frontWall" fill="url(#terraceWall)"/>""").append('\n')
            if (showLeftWall) {
                sb.append("""  <polygon points="${f(t.topBL.x)},${f(t.topBL.y)} ${f(t.topFL.x)},${f(t.topFL.y)} ${f(t.botFL.x)},${f(t.botFL.y)} ${f(t.botBL.x)},${f(t.botBL.y)}" fill="url(#terraceWall)" fill-opacity="0.86"/>""").append('\n')
            } else {
                sb.append("""  <polygon points="${f(t.topBR.x)},${f(t.topBR.y)} ${f(t.topFR.x)},${f(t.topFR.y)} ${f(t.botFR.x)},${f(t.botFR.y)} ${f(t.botBR.x)},${f(t.botBR.y)}" fill="url(#terraceWall)" fill-opacity="0.86"/>""").append('\n')
            }
            val topPath = svgRoundedQuad(t.topBL, t.topBR, t.topFR, t.topFL, cornerPx)
            sb.append("""  <path d="$topPath" fill="url(#terraceTop)" stroke="$tRim" stroke-width="${if (t.isToday) "3.8" else "2.6"}"/>""").append('\n')
            sb.append("""  <text x="${f(t.labelPos.x)}" y="${f(t.labelPos.y)}" fill="$tLabelCol" font-size="30" font-family="sans-serif" font-weight="600" text-anchor="middle" transform="rotate(${f(t.labelAngleDeg)} ${f(t.labelPos.x)} ${f(t.labelPos.y)})">${escXml(t.label)}</text>""").append('\n')
        }

        // 2. Whisper-Thin Recessed Terrace Glass Threads (NO heavy dark trenches!)
        scene.recessedRails.forEach { r ->
            if (r.points.size >= 2) {
                val pathD = svgSmoothCurve(r.points)
                val colHex = "#${(r.arc.categoryColorHex and 0xFFFFFFL).toString(16).padStart(6, '0')}"
                if (r.isFoldedShort) {
                    sb.append("""  <path d="$pathD" fill="none" stroke="$colHex" stroke-opacity="0.32" stroke-width="6" stroke-linecap="round"/>""").append('\n')
                } else {
                    sb.append("""  <path d="$pathD" fill="none" stroke="$colHex" stroke-opacity="0.16" stroke-width="18" stroke-linecap="round"/>""").append('\n')
                    sb.append("""  <path d="$pathD" fill="none" stroke="$colHex" stroke-opacity="0.38" stroke-width="8.5" stroke-linecap="round"/>""").append('\n')
                    sb.append("""  <path d="$pathD" fill="none" stroke="rgba(255,255,255,0.36)" stroke-width="2.4" stroke-linecap="round"/>""").append('\n')
                }
            }
        }

        // 3. Seamless Liquid-Glass 3D Time-Ribbon (continuous smooth Bezier — ZERO per-segment quad seams!)
        if (scene.ribbonSamples.size >= 2) {
            val s = scene.ribbonSamples
            val shadowCenters = s.map {
                ProjectedPoint3D((it.shadowLeft.x + it.shadowRight.x) * 0.5f, (it.shadowLeft.y + it.shadowRight.y) * 0.5f, it.centerTop.scale, it.centerTop.depth)
            }
            sb.append("""  <path d="${svgSmoothCurve(shadowCenters)}" fill="none" stroke="${if (darkTheme) "rgba(2,7,20,0.44)" else "rgba(15,23,42,0.14)"}" stroke-width="58" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
            val leftFront = scene.camera.effectiveYawDeg > 0f
            val wallTop = if (leftFront) s.map { it.leftTop } else s.map { it.rightTop }
            val wallBot = if (leftFront) s.map { it.leftBase } else s.map { it.rightBase }
            val wallD = svgSmoothCurve(wallTop, moveToFirst = true, reversed = false) +
                svgSmoothCurve(wallBot, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$wallD" fill="url(#ribbonWall)"/>""").append('\n')
            val centerD = svgSmoothCurve(s.map { it.centerTop })
            sb.append("""  <path d="$centerD" fill="none" stroke="url(#ribbon)" stroke-opacity="${if (darkTheme) "0.26" else "0.18"}" stroke-width="86" stroke-linecap="round" filter="url(#glowBlur)"/>""").append('\n')
            val topD = svgSmoothCurve(s.map { it.leftTop }, moveToFirst = true, reversed = false) +
                svgSmoothCurve(s.map { it.rightTop }, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$topD" fill="url(#ribbon)"/>""").append('\n')
            sb.append("""  <path d="$centerD" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.11" else "0.24"})" stroke-width="32" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(s.map { it.leftTop })}" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.74" else "0.94"})" stroke-width="4.2" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(s.map { it.rightTop })}" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.34" else "0.60"})" stroke-width="2.6" stroke-linecap="round"/>""").append('\n')
        }

        // 4. Radiant Translucent Frosted-Crystal 3D Rainbow Arches + Aurora Glow + Anchor Foot Rings!
        scene.elevatedArches.forEach { arch ->
            val shD = svgSmoothCurve(arch.shadowCurve)
            sb.append("""  <path d="$shD" fill="none" stroke="${if (darkTheme) "rgba(2,6,18,0.40)" else "rgba(15,23,42,0.16)"}" stroke-width="34" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
            val cCurve = if (arch.centerCurve.size >= 2) arch.centerCurve else arch.outerCurve
            sb.append("""  <path d="${svgSmoothCurve(cCurve)}" fill="none" stroke="url(#archGlass)" stroke-opacity="${if (darkTheme) "0.42" else "0.26"}" stroke-width="50" stroke-linecap="round" filter="url(#glowBlur)"/>""").append('\n')
            val sideD = svgSmoothCurve(arch.outerCurve, moveToFirst = true, reversed = false) +
                svgSmoothCurve(arch.sideWallOuter, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$sideD" fill="url(#archGlass)" fill-opacity="0.46"/>""").append('\n')
            val archD = svgSmoothCurve(arch.outerCurve, moveToFirst = true, reversed = false) +
                svgSmoothCurve(arch.innerCurve, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$archD" fill="url(#archGlass)"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(arch.outerCurve)}" fill="none" stroke="rgba(255,255,255,0.86)" stroke-width="4.5" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(arch.innerCurve)}" fill="none" stroke="rgba(196,181,253,0.62)" stroke-width="2.8" stroke-linecap="round"/>""").append('\n')
            arch.startFoot?.let { sf ->
                sb.append("""  <circle cx="${f(sf.x)}" cy="${f(sf.y)}" r="14" fill="rgba(110,231,183,0.45)"/><circle cx="${f(sf.x)}" cy="${f(sf.y)}" r="6" fill="#FFFFFF"/>""").append('\n')
            }
            arch.endFoot?.let { ef ->
                sb.append("""  <circle cx="${f(ef.x)}" cy="${f(ef.y)}" r="14" fill="rgba(253,164,175,0.45)"/><circle cx="${f(ef.x)}" cy="${f(ef.y)}" r="6" fill="#FFFFFF"/>""").append('\n')
            }
        }

        // 5. Rounded Frosted Crystal `此刻 HH:mm` Glass Blade
        scene.nowBlade?.let { b ->
            sb.append("""  <line x1="${f(b.bottomLeft.x)}" y1="${f(b.bottomLeft.y)}" x2="${f(b.bottomRight.x)}" y2="${f(b.bottomRight.y)}" stroke="#38BDF8" stroke-opacity="0.30" stroke-width="32" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
            sb.append("""  <line x1="${f(b.seamLeft.x)}" y1="${f(b.seamLeft.y)}" x2="${f(b.seamRight.x)}" y2="${f(b.seamRight.y)}" stroke="#38BDF8" stroke-width="9" stroke-linecap="round"/>""").append('\n')
            val bladeD = svgRoundedQuad(b.bottomLeft, b.bottomRight, b.topRight, b.topLeft, 30f)
            sb.append("""  <path d="$bladeD" fill="${if (darkTheme) "rgba(186,230,253,0.34)" else "rgba(255,255,255,0.78)"}" stroke="rgba(255,255,255,0.78)" stroke-width="3.2"/>""").append('\n')
            sb.append("""  <text x="${f(b.centerAnchor.x)}" y="${f(b.centerAnchor.y)}" fill="${if (darkTheme) "#F0F9FF" else "#0C4A6E"}" font-size="34" font-family="monospace" font-weight="800" text-anchor="middle" transform="rotate(${f(b.bladeAngleDeg)} ${f(b.centerAnchor.x)} ${f(b.centerAnchor.y)})">${escXml(b.label)}</text>""").append('\n')
        }

        // 6. Floating 3D Emerald Orbs & Faceted Coral Diamonds + Upright Billboard Micro-Labels
        scene.beacons.forEach { b ->
            val r = (if (b.isFocalBand || b.isFocused) 34f else 27f) * b.headCenter.scale
            val col = if (b.isStart) "#10B981" else "#F43F5E"
            sb.append("""  <ellipse cx="${f(b.groundShadow.x)}" cy="${f(b.groundShadow.y)}" rx="${f(r)}" ry="${f(r * 0.45f)}" fill="${if (darkTheme) "rgba(2,6,18,0.42)" else "rgba(15,23,42,0.16)"}"/>""").append('\n')
            sb.append("""  <line x1="${f(b.stemBase.x)}" y1="${f(b.stemBase.y)}" x2="${f(b.headCenter.x)}" y2="${f(b.headCenter.y)}" stroke="$col" stroke-opacity="0.72" stroke-width="4.5" stroke-linecap="round"/>""").append('\n')
            if (b.isStart) {
                sb.append("""  <circle cx="${f(b.headCenter.x)}" cy="${f(b.headCenter.y)}" r="${f(r)}" fill="$col" stroke="rgba(255,255,255,0.65)" stroke-width="2.5"/>""").append('\n')
            } else {
                val d = r * 1.15f
                sb.append("""  <polygon points="${f(b.headCenter.x)},${f(b.headCenter.y - d)} ${f(b.headCenter.x + d * 0.9f)},${f(b.headCenter.y)} ${f(b.headCenter.x)},${f(b.headCenter.y + d)} ${f(b.headCenter.x - d * 0.9f)},${f(b.headCenter.y)}" fill="$col" stroke="rgba(255,255,255,0.65)" stroke-width="2.5"/>""").append('\n')
            }
            val anchor = if (b.labelAlignRight) "end" else "start"
            val textCol = if (darkTheme) "#E2E8F0" else "#0F172A"
            val clockCol = if (darkTheme) "#94A3B8" else "#475569"
            val estW = (b.shortTitle.length * 32f).coerceAtLeast(108f) + 34f
            val pillX = if (b.labelAlignRight) b.labelPos.x - estW + 16f else b.labelPos.x - 18f
            val pillFill = if (darkTheme) "rgba(10,20,40,0.62)" else "rgba(248,251,255,0.80)"
            val pillStroke = if (darkTheme) "rgba(255,255,255,0.14)" else "rgba(148,163,184,0.22)"
            sb.append("""  <rect x="${f(pillX)}" y="${f(b.labelPos.y - 30f)}" width="${f(estW)}" height="80" rx="24" fill="$pillFill" stroke="$pillStroke" stroke-width="2"/>""").append('\n')
            sb.append("""  <text x="${f(b.labelPos.x)}" y="${f(b.labelPos.y)}" fill="$clockCol" font-size="28" font-family="monospace" font-weight="700" text-anchor="$anchor">${escXml(b.clockLabel)}</text>""").append('\n')
            sb.append("""  <text x="${f(b.labelPos.x)}" y="${f(b.labelPos.y + 34f)}" fill="$textCol" font-size="31" font-family="sans-serif" font-weight="700" text-anchor="$anchor">${escXml(b.shortTitle)}</text>""").append('\n')
        }

        // 7. Right-edge Mini-Map Scrubber Track
        val mmX = w - 42f
        val mmTop = h * 0.24f
        val mmH = h * 0.52f
        sb.append("""  <rect x="${f(mmX - 16f)}" y="${f(mmTop)}" width="32" height="${f(mmH)}" rx="16" fill="${if (darkTheme) "rgba(255,255,255,0.10)" else "rgba(15,23,42,0.08)"}" stroke="${if (darkTheme) "rgba(255,255,255,0.22)" else "rgba(15,23,42,0.16)"}" stroke-width="2"/>""").append('\n')
        scene.miniMapDots.forEach { d ->
            val dy = mmTop + 24f + d.normalizedPos * (mmH - 48f)
            sb.append("""  <circle cx="${f(mmX)}" cy="${f(dy)}" r="${if (d.isUrgent) 8 else 6}" fill="#${(d.colorHex and 0xFFFFFFL).toString(16).padStart(6, '0')}"/>""").append('\n')
        }
        val nowMmY = mmTop + 24f + scene.nowNormalizedPos * (mmH - 48f)
        sb.append("""  <circle cx="${f(mmX)}" cy="${f(nowMmY)}" r="11" fill="#38BDF8" stroke="#FFFFFF" stroke-width="3"/>""").append('\n')

        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun exportSceneToJson(scene: Scene3DSnapshot): String {
        val sb = StringBuilder(4096)
        sb.append("{\n")
        sb.append("  \"viewport\": { \"width\": ${scene.camera.viewportWidthPx.toInt()}, \"height\": ${scene.camera.viewportHeightPx.toInt()}, \"density\": ${f(scene.camera.density)} },\n")
        sb.append("  \"camera\": { \"pitchDeg\": ${f(scene.camera.effectivePitchDeg)}, \"yawDeg\": ${f(scene.camera.effectiveYawDeg)}, \"scrollWorldY\": ${f(scene.camera.scrollWorldY)} },\n")
        sb.append("  \"terraceCount\": ${scene.terraces.size},\n")
        sb.append("  \"ribbonSampleCount\": ${scene.ribbonSamples.size},\n")
        sb.append("  \"elevatedArchCount\": ${scene.elevatedArches.size},\n")
        sb.append("  \"recessedRailCount\": ${scene.recessedRails.size},\n")
        sb.append("  \"beaconCount\": ${scene.beacons.size},\n")
        sb.append("  \"focalColumnIndex\": ${scene.focalColumnIndex},\n")
        sb.append("  \"hasNowBlade\": ${scene.nowBlade != null},\n")
        sb.append("  \"elevatedArchTaskIds\": [${scene.elevatedArchTaskIds.joinToString(", ")}],\n")
        sb.append("  \"beacons\": [\n")
        scene.beacons.forEachIndexed { idx, b ->
            val comma = if (idx < scene.beacons.lastIndex) "," else ""
            sb.append("    { \"col\": ${b.columnIndex}, \"clock\": \"${b.clockLabel}\", \"title\": \"${b.shortTitle}\", \"x\": ${f(b.headCenter.x)}, \"y\": ${f(b.headCenter.y)}, \"scale\": ${f(b.headCenter.scale)}, \"isStart\": ${b.isStart}, \"isPriority\": ${b.isElevatedPriority} }$comma\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")
        return sb.toString()
    }
}
