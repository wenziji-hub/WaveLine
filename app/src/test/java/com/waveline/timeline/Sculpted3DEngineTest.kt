package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.Camera3DConfig
import com.waveline.timeline.domain.layout.ProjectedPoint3D
import com.waveline.timeline.domain.layout.Scene3DSnapshot
import com.waveline.timeline.domain.layout.Sculpted3DEngine
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.TimelineNavigationEngine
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

        // 1. Settled reading state: Scheme C single zero-crossing primary arch pool ("遇到交叉旁边开路")!
        //    Strictly ZERO mid-air crossings across ALL elevated arches & strictly <= 2 inner-contained layers!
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
        assertTrue("Expected visible 3D cylindrical arches when settled", settledScene.elevatedArches.size >= 2)
        val allElevated = settledScene.elevatedArches
        for (i in allElevated.indices) {
            for (j in i + 1 until allElevated.size) {
                val a = allElevated[i]
                val b = allElevated[j]
                assertFalse(
                    "Elevated 3D arches must NEVER strictly interleave in mid-air!",
                    StarBridgeGeometry.strictlyInterleaves(a.startWorldY, a.endWorldY, b.startWorldY, b.endWorldY)
                )
            }
        }
        for (outer in allElevated) {
            val innerCount = allElevated.count { inn ->
                inn !== outer &&
                    inn.startWorldY >= outer.startWorldY - 0.75f && inn.endWorldY <= outer.endWorldY + 0.75f &&
                    (inn.endWorldY - inn.startWorldY) < (outer.endWorldY - outer.startWorldY) - 0.75f
            }
            assertTrue("Inner-contained layers must be <= 2 (had $innerCount)", innerCount <= 2)
        }
        assertNotNull("NOW anchor must render when camera is at NOW", settledScene.nowBlade)
        assertTrue(
            "Stepped matte stone day terraces must be generated with ZERO wireframe grid lines",
            settledScene.terraces.size >= 2 && settledScene.terraces.all { it.gridLines.isEmpty() }
        )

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
    fun v83SchemeCZeroCrossingBypassGalleryModeAndMaxZoomSurvival_holdIn3D() {
        fun at(hour: Int, min: Int): Long =
            baseDay.atTime(hour, min).atZone(zone).toInstant().toEpochMilli()

        // K3 mutually crossing spans: A [09:00, 14:00], B [11:00, 16:00], C [13:00, 18:00]!
        // Scheme C guarantees ZERO mid-air crossings: highest-priority span stands upright, crossing spans open
        // sleek parallel cylindrical side-channel bypass rods ("侧翼清渠 · 遇到交叉旁边开路")!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(21L, "跨桥A", categoryId = 1L, startTimeMillis = at(9, 0), deadlineMillis = at(14, 0)), workCat),
            TaskWithDetails(TimelineTaskEntity(22L, "跨桥B", categoryId = 3L, startTimeMillis = at(11, 0), deadlineMillis = at(16, 0)), studyCat),
            TaskWithDetails(TimelineTaskEntity(23L, "跨桥C", categoryId = 2L, startTimeMillis = at(13, 0), deadlineMillis = at(18, 0)), healthCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = at(13, 30),
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1.0f, zone)
        val cam = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = world.nowWorldY, zoomScale = 1.0f)
        val scene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = cam,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = at(13, 30),
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertEquals("Highest-priority non-crossing span should stand cleanly in primary sky", 1, scene.elevatedArches.size)
        assertEquals(
            "Both crossing spans must open parallel side-channel bypass rods (ZERO mid-air crossings!)",
            2,
            scene.recessedRails.count { it.isBypassDetour }
        )

        // Scheme B (`HORIZON_ARC`「星桥轨」): spine shifts right (+32dp), left cylindrical gallery bows cleanly left,
        // and ALL frameless typography aligns cleanly into the open right-hand reading column!
        val galleryCam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY,
            baseYawDeg = Sculpted3DEngine.recommendedBaseYawDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        )
        val galleryScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = galleryCam,
            fromStyle = WaveCurveStyle.HORIZON_ARC,
            toStyle = WaveCurveStyle.HORIZON_ARC,
            morphProgress = 1f,
            nowMillis = at(13, 30),
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        val avgSpineX = galleryScene.ribbonSamples.map { it.worldX }.average()
        assertTrue("HORIZON_ARC spine must shift cleanly right-center (+16dp), got $avgSpineX", avgSpineX > 12.0)
        assertTrue(
            "HORIZON_ARC must keep ALL frameless labels in the right reading column (never colliding with left bridge gallery!)",
            galleryScene.beacons.all { !it.labelAlignRight }
        )
        val gArch = galleryScene.elevatedArches.first()
        val gMid = gArch.centerCurve[gArch.centerCurve.size / 2]
        assertTrue(
            "HORIZON_ARC gallery arch must bow clearly LEFT of the straight spine",
            gMid.x < gArch.startFoot!!.x - 100f
        )

        // Max zoom 2.20x survival check: must NEVER drop to 0 elevated arches when local bridges intersect viewport!
        val worldMax = Sculpted3DEngine.computeWorldGeometry(layout, 2.20f, zone)
        val camMax = Camera3DConfig(1080f, 2160f, 3f, scrollWorldY = worldMax.nowWorldY, zoomScale = 2.20f)
        val sceneMax = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = camMax,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = at(13, 30),
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertTrue("Max zoom 2.20x must keep local 3D cylindrical bridges visible!", sceneMax.elevatedArches.isNotEmpty())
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
        fun at(dayOffset: Long, hour: Int, min: Int): Long =
            baseDay.plusDays(dayOffset).atTime(hour, min).atZone(zone).toInstant().toEpochMilli()

        // Rich realistic showcase: concentric nested opal arches (outer Jade + inner Iris) + crossing Coral side-channel bypass!
        val showcaseTasks = listOf(
            TaskWithDetails(
                TimelineTaskEntity(1L, "晨会同步", categoryId = 2L, startTimeMillis = at(0, 9, 30), deadlineMillis = at(0, 16, 0)),
                healthCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(2L, "产品评审", categoryId = 3L, startTimeMillis = at(0, 11, 30), deadlineMillis = at(0, 14, 30)),
                studyCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(3L, "算法压测", categoryId = 4L, startTimeMillis = at(0, 13, 30), deadlineMillis = at(0, 18, 30)),
                lifeCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(4L, "晚间慢跑", categoryId = 2L, startTimeMillis = at(0, 20, 0), deadlineMillis = at(0, 21, 0)),
                healthCat
            ),
            TaskWithDetails(
                TimelineTaskEntity(5L, "设计稿终审", categoryId = 1L, startTimeMillis = at(1, 10, 0), deadlineMillis = at(1, 14, 30)),
                workCat
            )
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = showcaseTasks,
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)

        val schemeACam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY,
            baseYawDeg = Sculpted3DEngine.recommendedBaseYawDeg(WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f)
        )
        val schemeBCam = Camera3DConfig(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldY = world.nowWorldY,
            baseYawDeg = Sculpted3DEngine.recommendedBaseYawDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        )
        val peekCam = schemeACam.copy(dragYawDeg = 18f)

        val schemeAScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = schemeACam,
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
        val schemeBScene = Sculpted3DEngine.buildScene(
            layout = layout,
            camera = schemeBCam,
            fromStyle = WaveCurveStyle.HORIZON_ARC,
            toStyle = WaveCurveStyle.HORIZON_ARC,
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
            focusedTaskId = null,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = schemeAScene.elevatedArchTaskIds,
            zoneId = zone
        )

        // Verify ALL on-screen beacons stay cleanly framed inside the 1080px horizontal viewport
        val onScreenBeacons = schemeAScene.beacons.filter { it.headCenter.y in 80f..2080f }
        assertTrue("Expected visible on-screen beacons in Scheme A 3D stage", onScreenBeacons.size >= 4)
        for (b in onScreenBeacons) {
            assertTrue("Beacon '${b.shortTitle}' drifted outside safe horizontal framing: x=${b.headCenter.x}", b.headCenter.x in 90f..980f)
        }

        File(outDir, "preview_3d_scheme_a_dark.svg").writeText(renderSceneToSvg(schemeAScene, darkTheme = true, bouncePhase = 0.44f))
        File(outDir, "preview_3d_scheme_b_dark.svg").writeText(renderSceneToSvg(schemeBScene, darkTheme = true, bouncePhase = 0.14f))
        File(outDir, "preview_3d_scheme_a_light.svg").writeText(renderSceneToSvg(schemeAScene, darkTheme = false, bouncePhase = 0.14f))
        File(outDir, "preview_3d_scheme_a_peek.svg").writeText(renderSceneToSvg(peekScene, darkTheme = true, bouncePhase = 0.16f))
        File(outDir, "preview_3d_scene_dump.json").writeText(exportSceneToJson(schemeAScene))

        assertTrue(File(outDir, "preview_3d_scheme_a_dark.svg").length() > 1000L)
        assertTrue(File(outDir, "preview_3d_scheme_b_dark.svg").length() > 1000L)
        assertTrue(File(outDir, "preview_3d_scheme_a_light.svg").length() > 1000L)
        assertTrue(File(outDir, "preview_3d_scheme_a_peek.svg").length() > 1000L)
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

    private fun mixHex(hexA: Long, hexB: Long, t: Float): String {
        val u = t.coerceIn(0f, 1f)
        val rA = ((hexA shr 16) and 0xFF).toInt()
        val gA = ((hexA shr 8) and 0xFF).toInt()
        val bA = (hexA and 0xFF).toInt()
        val rB = ((hexB shr 16) and 0xFF).toInt()
        val gB = ((hexB shr 8) and 0xFF).toInt()
        val bB = (hexB and 0xFF).toInt()
        val r = (rA + (rB - rA) * u).toInt().coerceIn(0, 255)
        val g = (gA + (gB - gA) * u).toInt().coerceIn(0, 255)
        val b = (bA + (bB - bA) * u).toInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    }

    private fun renderSceneToSvg(scene: Scene3DSnapshot, darkTheme: Boolean, bouncePhase: Float = 0.06f): String {
        val w = scene.camera.viewportWidthPx.toInt()
        val h = scene.camera.viewportHeightPx.toInt()
        val bgTop = if (darkTheme) "#0E141F" else "#EAEFF6"
        val bgMid = if (darkTheme) "#151E2C" else "#F6F9FC"
        val bgBot = if (darkTheme) "#090D15" else "#E0E7F1"
        val sb = StringBuilder(32_768)
        sb.append("""<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h">""").append('\n')
        sb.append("  <defs>\n")
        sb.append("""    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="$bgTop"/><stop offset="52%" stop-color="$bgMid"/><stop offset="100%" stop-color="$bgBot"/></linearGradient>""").append('\n')
        sb.append("""    <radialGradient id="skyHalo" cx="20%" cy="12%" r="78%"><stop offset="0%" stop-color="${if (darkTheme) "#8AA2C4" else "#FFFFFF"}" stop-opacity="${if (darkTheme) "0.09" else "0.35"}"/><stop offset="100%" stop-color="#8AA2C4" stop-opacity="0"/></radialGradient>""").append('\n')
        sb.append("""    <linearGradient id="terraceTopToday" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#354052" else "#FFFFFF"}" stop-opacity="0.96"/><stop offset="52%" stop-color="${if (darkTheme) "#262F3E" else "#F1F5FA"}" stop-opacity="0.96"/><stop offset="100%" stop-color="${if (darkTheme) "#1C2431" else "#E5EDF6"}" stop-opacity="0.97"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="terraceTopOther" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#2D3746" else "#F6F9FD"}" stop-opacity="0.96"/><stop offset="52%" stop-color="${if (darkTheme) "#202835" else "#ECF1F8"}" stop-opacity="0.96"/><stop offset="100%" stop-color="${if (darkTheme) "#171E2A" else "#E0E8F3"}" stop-opacity="0.97"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="terraceWall" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#202836" else "#DCE4EF"}"/><stop offset="100%" stop-color="${if (darkTheme) "#0E131C" else "#C2CFE0"}"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="ribbon" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="${if (darkTheme) "#A0EBF8" else "#7AD6EB"}" stop-opacity="0.74"/><stop offset="52%" stop-color="${if (darkTheme) "#ADC9FF" else "#8CB4F8"}" stop-opacity="0.72"/><stop offset="100%" stop-color="${if (darkTheme) "#C4B9FF" else "#A59CF2"}" stop-opacity="0.70"/></linearGradient>""").append('\n')
        sb.append("""    <linearGradient id="ribbonWall" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stop-color="#224163" stop-opacity="0.62"/><stop offset="100%" stop-color="#2D2A5C" stop-opacity="0.58"/></linearGradient>""").append('\n')
        sb.append("""    <radialGradient id="nowOrbGrad" cx="35%" cy="32%" r="68%"><stop offset="0%" stop-color="#FFFFFF"/><stop offset="32%" stop-color="#D2F8FC"/><stop offset="68%" stop-color="#67D7E8"/><stop offset="100%" stop-color="#134E6F"/></radialGradient>""").append('\n')
        sb.append("""    <filter id="softBlur" x="-25%" y="-25%" width="150%" height="150%"><feGaussianBlur stdDeviation="14"/></filter>""").append('\n')
        sb.append("""    <filter id="textShadow" x="-15%" y="-15%" width="130%" height="130%"><feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="${if (darkTheme) "#060A12" else "#FFFFFF"}" flood-opacity="0.68"/></filter>""").append('\n')
        sb.append("  </defs>\n")
        sb.append("""  <rect width="$w" height="$h" fill="url(#bg)"/>""").append('\n')
        sb.append("""  <rect width="$w" height="$h" fill="url(#skyHalo)"/>""").append('\n')

        // 1. Sculpted Matte-Satin Architectural Stepped Stone-Slate Terraces (ZERO wireframe grid, engraved frameless date!)
        val tRim = if (darkTheme) "rgba(255,255,255,0.20)" else "rgba(255,255,255,0.94)"
        val tLabelCol = if (darkTheme) "rgba(144,160,184,0.86)" else "rgba(100,116,139,0.88)"
        val showLeftWall = scene.camera.effectiveYawDeg > 0f

        scene.terraces.forEach { t ->
            val cornerPx = 48f * t.topFL.scale.coerceIn(0.8f, 1.15f)
            val shPath = svgRoundedQuad(t.shadowBL, t.shadowBR, t.shadowFR, t.shadowFL, cornerPx)
            sb.append("""  <path d="$shPath" fill="${if (darkTheme) "rgba(3,6,12,0.52)" else "rgba(30,41,59,0.14)"}" filter="url(#softBlur)"/>""").append('\n')
            val frontWall = svgRoundedQuad(t.topFL, t.topFR, t.botFR, t.botFL, 16f)
            sb.append("""  <path d="$frontWall" fill="url(#terraceWall)"/>""").append('\n')
            if (showLeftWall) {
                sb.append("""  <polygon points="${f(t.topBL.x)},${f(t.topBL.y)} ${f(t.topFL.x)},${f(t.topFL.y)} ${f(t.botFL.x)},${f(t.botFL.y)} ${f(t.botBL.x)},${f(t.botBL.y)}" fill="url(#terraceWall)" fill-opacity="0.92"/>""").append('\n')
            } else {
                sb.append("""  <polygon points="${f(t.topBR.x)},${f(t.topBR.y)} ${f(t.topFR.x)},${f(t.topFR.y)} ${f(t.botFR.x)},${f(t.botFR.y)} ${f(t.botBR.x)},${f(t.botBR.y)}" fill="url(#terraceWall)" fill-opacity="0.92"/>""").append('\n')
            }
            val topPath = svgRoundedQuad(t.topBL, t.topBR, t.topFR, t.topFL, cornerPx)
            val topGrad = if (t.isToday) "url(#terraceTopToday)" else "url(#terraceTopOther)"
            sb.append("""  <path d="$topPath" fill="$topGrad" stroke="$tRim" stroke-width="${if (t.isToday) "3.2" else "2.4"}"/>""").append('\n')
            // Quiet engraved frameless stone date text along left step bevel (NO blue pill box!)
            sb.append("""  <g transform="rotate(${f(t.labelAngleDeg)} ${f(t.labelPos.x)} ${f(t.labelPos.y)})">""").append('\n')
            if (t.isToday) {
                sb.append("""    <circle cx="${f(t.labelPos.x - 86f)}" cy="${f(t.labelPos.y)}" r="6" fill="#7EDBC8" fill-opacity="0.80"/>""").append('\n')
            }
            sb.append("""    <text x="${f(t.labelPos.x)}" y="${f(t.labelPos.y + 10f)}" fill="$tLabelCol" font-size="28" font-family="sans-serif" font-weight="500" text-anchor="middle">${escXml(t.label)}</text>""").append('\n')
            sb.append("  </g>\n")
        }

        // 2. Scheme C Parallel Cylindrical Side-Channel Bypass Rods ("侧翼清渠 · 遇到交叉旁边开路")
        val mistHex = if (darkTheme) 0xDCEBF5L else 0xEAF2FAL
        val shadeHex = if (darkTheme) 0x0A1220L else 0x334155L
        scene.recessedRails.forEach { r ->
            if (r.points.size >= 2) {
                val pathD = svgSmoothCurve(r.points)
                val opalHex = mixHex(r.arc.categoryColorHex, mistHex, if (darkTheme) 0.24f else 0.16f)
                val deepHex = mixHex(r.arc.categoryColorHex, shadeHex, if (darkTheme) 0.42f else 0.26f)
                val sheenHex = mixHex(r.arc.categoryColorHex, 0xFFFFFFL, 0.56f)
                when {
                    r.isFoldedShort -> sb.append("""  <path d="$pathD" fill="none" stroke="$opalHex" stroke-opacity="0.28" stroke-width="5.5" stroke-linecap="round"/>""").append('\n')
                    r.isBypassDetour -> {
                        val rodD = 25f
                        sb.append("""  <path d="$pathD" fill="none" stroke="${if (darkTheme) "rgba(3,6,12,0.44)" else "rgba(30,41,59,0.16)"}" stroke-width="${f(rodD * 1.48f)}" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
                        sb.append("""  <path d="$pathD" fill="none" stroke="$deepHex" stroke-opacity="0.90" stroke-width="${f(rodD)}" stroke-linecap="round"/>""").append('\n')
                        sb.append("""  <path d="$pathD" fill="none" stroke="$opalHex" stroke-opacity="0.86" stroke-width="${f(rodD * 0.84f)}" stroke-linecap="round"/>""").append('\n')
                        sb.append("""  <path d="$pathD" fill="none" stroke="$sheenHex" stroke-opacity="0.54" stroke-width="${f(rodD * 0.40f)}" stroke-linecap="round"/>""").append('\n')
                    }
                    else -> sb.append("""  <path d="$pathD" fill="none" stroke="$opalHex" stroke-opacity="0.30" stroke-width="7" stroke-linecap="round"/>""").append('\n')
                }
            }
        }

        // 3. Milky Translucent Frosted Ice-Glass 3D Time-Ribbon
        if (scene.ribbonSamples.size >= 2) {
            val s = scene.ribbonSamples
            val shadowCenters = s.map {
                ProjectedPoint3D((it.shadowLeft.x + it.shadowRight.x) * 0.5f, (it.shadowLeft.y + it.shadowRight.y) * 0.5f, it.centerTop.scale, it.centerTop.depth)
            }
            sb.append("""  <path d="${svgSmoothCurve(shadowCenters)}" fill="none" stroke="${if (darkTheme) "rgba(4,8,16,0.48)" else "rgba(30,41,59,0.14)"}" stroke-width="56" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
            val leftFront = scene.camera.effectiveYawDeg > 0f
            val wallTop = if (leftFront) s.map { it.leftTop } else s.map { it.rightTop }
            val wallBot = if (leftFront) s.map { it.leftBase } else s.map { it.rightBase }
            val wallD = svgSmoothCurve(wallTop, moveToFirst = true, reversed = false) +
                svgSmoothCurve(wallBot, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$wallD" fill="url(#ribbonWall)"/>""").append('\n')
            val centerD = svgSmoothCurve(s.map { it.centerTop })
            val topD = svgSmoothCurve(s.map { it.leftTop }, moveToFirst = true, reversed = false) +
                svgSmoothCurve(s.map { it.rightTop }, moveToFirst = false, reversed = true) + " Z"
            sb.append("""  <path d="$topD" fill="url(#ribbon)"/>""").append('\n')
            sb.append("""  <path d="$centerD" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.12" else "0.20"})" stroke-width="48" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(s.map { it.leftTop })}" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.62" else "0.90"})" stroke-width="3.6" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(s.map { it.rightTop })}" fill="none" stroke="rgba(255,255,255,${if (darkTheme) "0.32" else "0.58"})" stroke-width="2.4" stroke-linecap="round"/>""").append('\n')
        }

        // 4. Museum-Grade Category-Anchored FROSTED OPAL / GLAZED CERAMIC 3D CYLINDRICAL ARCHES!
        fun offsetCurve(pts: List<ProjectedPoint3D>, offsetPx: Float): List<ProjectedPoint3D> =
            pts.map { c ->
                ProjectedPoint3D(c.x - 0.58f * offsetPx, c.y - 0.81f * offsetPx, c.scale, c.depth)
            }

        scene.elevatedArches.forEach { arch ->
            val cCurve = if (arch.centerCurve.size >= 2) arch.centerCurve else arch.outerCurve
            val r = arch.tubeRadiusPx.coerceIn(16f, 26f)
            val d = r * 2f
            val opalHex = mixHex(arch.arc.categoryColorHex, mistHex, if (darkTheme) 0.24f else 0.16f)
            val bellyHex = mixHex(arch.arc.categoryColorHex, shadeHex, if (darkTheme) 0.40f else 0.26f)
            val litHex = mixHex(arch.arc.categoryColorHex, 0xFFFFFFL, 0.56f)

            val shD = svgSmoothCurve(arch.shadowCurve)
            sb.append("""  <path d="$shD" fill="none" stroke="${if (darkTheme) "rgba(4,7,14,0.36)" else "rgba(30,41,59,0.14)"}" stroke-width="${f(d * 1.50f)}" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')
            sb.append("""  <path d="$shD" fill="none" stroke="$opalHex" stroke-opacity="0.08" stroke-width="${f(d * 0.76f)}" stroke-linecap="round" filter="url(#softBlur)"/>""").append('\n')

            val cD = svgSmoothCurve(cCurve)
            // Serene frosted-opal cylinder shading (ZERO neon glow, ZERO razor-white paint stripe!)
            sb.append("""  <path d="${svgSmoothCurve(offsetCurve(cCurve, -r * 0.18f))}" fill="none" stroke="$bellyHex" stroke-opacity="0.90" stroke-width="${f(d * 1.02f)}" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="$cD" fill="none" stroke="$opalHex" stroke-opacity="0.86" stroke-width="${f(d * 0.90f)}" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(offsetCurve(cCurve, r * 0.25f))}" fill="none" stroke="$litHex" stroke-opacity="0.58" stroke-width="${f(d * 0.48f)}" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(offsetCurve(cCurve, r * 0.42f))}" fill="none" stroke="rgba(255,255,255,0.48)" stroke-width="${f(d * 0.14f)}" stroke-linecap="round"/>""").append('\n')
            sb.append("""  <path d="${svgSmoothCurve(offsetCurve(cCurve, -r * 0.58f))}" fill="none" stroke="$litHex" stroke-opacity="0.24" stroke-width="${f(d * 0.08f)}" stroke-linecap="round"/>""").append('\n')

            // Sculpted frosted pier contact collars
            listOfNotNull(arch.startFoot, arch.endFoot).forEach { ft ->
                sb.append("""  <circle cx="${f(ft.x + 4f)}" cy="${f(ft.y + 5f)}" r="${f(r * 1.15f)}" fill="${if (darkTheme) "rgba(4,7,14,0.36)" else "rgba(30,41,59,0.14)"}"/>""").append('\n')
                sb.append("""  <circle cx="${f(ft.x)}" cy="${f(ft.y)}" r="${f(r * 0.88f)}" fill="$opalHex" fill-opacity="0.88" stroke="$litHex" stroke-opacity="0.55" stroke-width="2.2"/>""").append('\n')
            }
        }

        // 5. Glossy Aqua-Pearl Bouncing `此刻 HH:mm` Droplet + Silky Water Ripples + Whisper-Clean Tag!
        scene.nowBlade?.let { b ->
            val bounce = TimelineNavigationEngine.computeBouncingNowOrbPhysics(bouncePhase)
            val baseZ = Sculpted3DEngine.RIBBON_TOP_Z_DP + 0.4f
            val pGround = Sculpted3DEngine.project(b.worldX, b.worldY, baseZ, scene.camera)
            val pOrb = Sculpted3DEngine.project(b.worldX, b.worldY, baseZ + 4.5f + 28f * bounce.heightNorm, scene.camera)
            val sc = pOrb.scale
            val shRx = 31f * sc * (1.12f - 0.36f * bounce.heightNorm)
            sb.append("""  <ellipse cx="${f(pGround.x)}" cy="${f(pGround.y)}" rx="${f(shRx)}" ry="${f(shRx * 0.44f)}" fill="${if (darkTheme) "rgba(3,7,16,0.42)" else "rgba(30,41,59,0.16)"}"/>""").append('\n')
            fun emitRipple(prog: Float, alpha: Float, sw: Float, col: String) {
                if (alpha <= 0.015f) return
                val radDp = 6f + 36f * prog
                val pts = (0 until 28).map { k ->
                    val ang = 2.0 * Math.PI * k / 28.0
                    Sculpted3DEngine.project(b.worldX + radDp * kotlin.math.cos(ang).toFloat(), b.worldY + radDp * kotlin.math.sin(ang).toFloat(), baseZ, scene.camera)
                }.joinToString(" ") { "${f(it.x)},${f(it.y)}" }
                sb.append("""  <polygon points="$pts" fill="none" stroke="$col" stroke-opacity="${f(alpha * 0.80f)}" stroke-width="${f(sw * sc)}"/>""").append('\n')
            }
            emitRipple(bounce.ripple1Progress, bounce.ripple1Alpha, 4.6f, if (darkTheme) "#FFFFFF" else "#0EA5E9")
            emitRipple(bounce.ripple2Progress, bounce.ripple2Alpha, 3.2f, if (darkTheme) "#D2F8FC" else "#38BDF8")
            if (bounce.splashAlpha > 0.02f) {
                val sp = bounce.splashProgress
                val arcZ = 4f * sp * (1f - sp) * 14f
                val radOut = 5f + 21f * sp
                for (k in 0 until 6) {
                    val ang = k * (Math.PI / 3.0) + 0.35
                    val ps = Sculpted3DEngine.project(b.worldX + radOut * kotlin.math.cos(ang).toFloat(), b.worldY + radOut * kotlin.math.sin(ang).toFloat(), baseZ + arcZ, scene.camera)
                    val sr = (6.2f - 3.2f * sp).coerceAtLeast(2.0f) * ps.scale
                    sb.append("""  <circle cx="${f(ps.x)}" cy="${f(ps.y)}" r="${f(sr)}" fill="#FFFFFF" fill-opacity="${f(0.90f * bounce.splashAlpha)}"/>""").append('\n')
                }
            }
            val orbR = 28f * sc
            val orx = orbR * bounce.scaleX
            val ory = orbR * bounce.scaleY
            sb.append("""  <ellipse cx="${f(pOrb.x)}" cy="${f(pOrb.y)}" rx="${f(orx)}" ry="${f(ory)}" fill="url(#nowOrbGrad)"/>""").append('\n')
            sb.append("""  <circle cx="${f(pOrb.x - orx * 0.30f)}" cy="${f(pOrb.y - ory * 0.32f)}" r="${f(orbR * 0.26f)}" fill="#FFFFFF" fill-opacity="0.94"/>""").append('\n')
            // Whisper-clean smoked-glass `此刻 HH:mm` tag (matching Concept B!)
            val capW = 200f
            val capH = 54f
            val placeRight = pGround.x < w * 0.68f
            val capX = (if (placeRight) pGround.x + 54f * sc else pGround.x - 54f * sc - capW).coerceIn(36f, w - 108f - capW)
            val capY = pGround.y - capH * 0.5f - 12f * bounce.heightNorm
            sb.append("""  <rect x="${f(capX)}" y="${f(capY)}" width="$capW" height="$capH" rx="27" fill="${if (darkTheme) "rgba(31,43,60,0.70)" else "rgba(255,255,255,0.84)"}" stroke="${if (darkTheme) "rgba(255,255,255,0.22)" else "rgba(148,163,184,0.32)"}" stroke-width="1.8"/>""").append('\n')
            sb.append("""  <text x="${f(capX + capW * 0.5f)}" y="${f(capY + 36f)}" fill="${if (darkTheme) "#E6F4FA" else "#0F3B57"}" font-size="28" font-family="monospace" font-weight="600" text-anchor="middle">${escXml(b.label)}</text>""").append('\n')
        }

        // 6. Floating 3D Emerald Orbs & 4-Facet Coral Diamonds + PURE FRAMELESS UPRIGHT TYPOGRAPHY (ZERO boxes!)
        scene.beacons.forEach { b ->
            val r = (if (b.isFocalBand || b.isFocused) 30f else 25f) * b.headCenter.scale
            val col = if (b.isStart) "#14B88A" else "#EE6C6C"
            sb.append("""  <ellipse cx="${f(b.groundShadow.x)}" cy="${f(b.groundShadow.y)}" rx="${f(r * 0.95f)}" ry="${f(r * 0.42f)}" fill="${if (darkTheme) "rgba(3,6,12,0.42)" else "rgba(30,41,59,0.16)"}"/>""").append('\n')
            sb.append("""  <line x1="${f(b.stemBase.x)}" y1="${f(b.stemBase.y)}" x2="${f(b.headCenter.x)}" y2="${f(b.headCenter.y)}" stroke="$col" stroke-opacity="0.68" stroke-width="4" stroke-linecap="round"/>""").append('\n')
            if (b.isStart) {
                sb.append("""  <circle cx="${f(b.headCenter.x)}" cy="${f(b.headCenter.y)}" r="${f(r)}" fill="$col" stroke="rgba(255,255,255,0.45)" stroke-width="2"/>""").append('\n')
                sb.append("""  <circle cx="${f(b.headCenter.x - r * 0.30f)}" cy="${f(b.headCenter.y - r * 0.32f)}" r="${f(r * 0.28f)}" fill="rgba(255,255,255,0.75)"/>""").append('\n')
            } else {
                val d = r * 1.12f
                sb.append("""  <polygon points="${f(b.headCenter.x)},${f(b.headCenter.y - d)} ${f(b.headCenter.x + d * 0.9f)},${f(b.headCenter.y)} ${f(b.headCenter.x)},${f(b.headCenter.y + d)} ${f(b.headCenter.x - d * 0.9f)},${f(b.headCenter.y)}" fill="$col" stroke="rgba(255,255,255,0.45)" stroke-width="2"/>""").append('\n')
            }
            val anchor = if (b.labelAlignRight) "end" else "start"
            val textCol = if (darkTheme) "#F1F5F9" else "#1E293B"
            val clockCol = if (darkTheme) "#A0AEC0" else "#64748B"
            sb.append("""  <text x="${f(b.labelPos.x)}" y="${f(b.labelPos.y)}" fill="$clockCol" font-size="29" font-family="monospace" font-weight="600" text-anchor="$anchor" filter="url(#textShadow)">${escXml(b.clockLabel)}</text>""").append('\n')
            sb.append("""  <text x="${f(b.labelPos.x)}" y="${f(b.labelPos.y + 38f)}" fill="$textCol" font-size="33" font-family="sans-serif" font-weight="600" text-anchor="$anchor" filter="url(#textShadow)">${escXml(b.shortTitle)}</text>""").append('\n')
        }

        // 7. Right-edge Mini-Map Scrubber Track
        val mmX = w - 38f
        val mmTop = h * 0.25f
        val mmH = h * 0.50f
        sb.append("""  <rect x="${f(mmX - 14f)}" y="${f(mmTop)}" width="28" height="${f(mmH)}" rx="14" fill="${if (darkTheme) "rgba(255,255,255,0.08)" else "rgba(30,41,59,0.06)"}" stroke="${if (darkTheme) "rgba(255,255,255,0.16)" else "rgba(30,41,59,0.14)"}" stroke-width="1.8"/>""").append('\n')
        scene.miniMapDots.forEach { d ->
            val dy = mmTop + 24f + d.normalizedPos * (mmH - 48f)
            sb.append("""  <circle cx="${f(mmX)}" cy="${f(dy)}" r="${if (d.isUrgent) 7.5 else 5.5}" fill="#${(d.colorHex and 0xFFFFFFL).toString(16).padStart(6, '0')}"/>""").append('\n')
        }
        val nowMmY = mmTop + 24f + scene.nowNormalizedPos * (mmH - 48f)
        sb.append("""  <circle cx="${f(mmX)}" cy="${f(nowMmY)}" r="10" fill="#67D7E8" stroke="#FFFFFF" stroke-width="2.5"/>""").append('\n')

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
