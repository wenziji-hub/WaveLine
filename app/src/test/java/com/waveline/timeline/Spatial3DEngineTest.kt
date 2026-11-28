package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.Camera3DPreset
import com.waveline.timeline.domain.layout.Camera3DProjection
import com.waveline.timeline.domain.layout.Camera3DState
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.GeoRect
import com.waveline.timeline.domain.layout.Spatial3DEngine
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.Vec3
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.WaveCurveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class Spatial3DEngineTest {

    private val baseNow = 1_760_000_000_000L
    private val minMs = 60_000L
    private val hourMs = 3_600_000L
    private val dayMs = 24L * hourMs

    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")
    private val studyCat = CategoryEntity(2L, "学习", 0xFFA78BFAL, "school")
    private val healthCat = CategoryEntity(3L, "健康", 0xFF10B981L, "fitness")
    private val createCat = CategoryEntity(4L, "创作", 0xFFF472B6L, "palette")

    @Test
    fun camera3DProjection_separatesZDepthLayersUnderYawAndClipsNearPlane() {
        val cam = Camera3DProjection(
            state = Camera3DState(scrollYPx = 500f, yawDeg = 24f, pitchDeg = 6f),
            viewportWidthPx = 1080f,
            viewportHeightPx = 2340f,
            spineAnchorScreenX = 420f
        )

        val front = cam.project(Vec3(0f, 500f, -138f))
        val mid = cam.project(Vec3(0f, 500f, 0f))
        val back = cam.project(Vec3(0f, 500f, 102f))

        assertTrue(front.visible && mid.visible && back.visible)
        // Positive yaw pops foreground (-Z) boldly LEFTWARD into the unobstructed 3D stage AND scales larger!
        assertTrue("Foreground -Z layer must pop left of mid under yaw=+24", front.screenX < mid.screenX - 35f)
        assertTrue("Foreground -Z layer must pop larger than deep +Z layer", front.perspScale > mid.perspScale && mid.perspScale > back.perspScale)
        assertTrue("Front cameraZ must be strictly smaller than back cameraZ", front.cameraZ < mid.cameraZ && mid.cameraZ < back.cameraZ)
    }

    @Test
    fun wavyModes3D_extrudeStrictlyAlongZDepthWithoutSpawningSkyHoops() {
        val d = 3.0f
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "任务A", categoryId = 1L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 3 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "任务B", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 4 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "任务C", categoryId = 3L, startTimeMillis = baseNow + 30 * minMs, deadlineMillis = baseNow + 5 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "任务D", categoryId = 4L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 6 * hourMs), createCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 45 * minMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val colYs = layout.timeColumns.indices.map { idx -> 200f * d + idx * 110f * d }
        val colYByIdx = layout.timeColumns.indices.associate { i -> layout.timeColumns[i].columnIndex to colYs[i] }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        fun evalSpine(y: Float) = Spatial3DEngine.evalSpineOffsetX(
            y, colYs, colYs.first(), 110f * d, 20f * d,
            WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f
        )
        val starts = layout.spanArcs.associate { a ->
            val sy = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.START]!!.columnIndex]!!
            a.taskId to GeoPoint(evalSpine(sy), sy)
        }
        val ends = layout.spanArcs.associate { a ->
            val ey = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.DEADLINE]!!.columnIndex]!!
            a.taskId to GeoPoint(evalSpine(ey), ey)
        }
        val specs = Spatial3DEngine.buildSpatial3DSpans(
            spanArcs = layout.spanArcs,
            startPoints = starts,
            endPoints = ends,
            maxArchWidthPx = 92f * d,
            densityPx = d,
            nowMillis = baseNow + 45 * minMs
        )

        // In wavy mode (horizonArchFactor = 0f), NO regular span may bow out into sky hoops (> 8dp laterally from spine)!
        // Instead, overlapping spans separate cleanly in Z-depth (0dp, 22dp, 44dp) and turn out to Z=0 at endpoints!
        val distinctWaveZs = specs.filter { !it.isWaveOverflow }.map { it.waveDepthLayer }.distinct()
        assertTrue("Overlapping wavy tasks should occupy distinct 3D Z-depth layers (0..2)", distinctWaveZs.size >= 3)
        for (spec in specs) {
            val midPt = Spatial3DEngine.evalSpanWorldPoint(spec, 0.5f, horizonArchFactor = 0f, densityPx = d, evalSpineX = ::evalSpine)
            val spineX = evalSpine(midPt.y)
            assertTrue(
                "Wavy mode MUST hug the mountain wave laterally (<= 7dp), NOT spawn sky hoops! diff=${abs(midPt.x - spineX) / d}dp",
                abs(midPt.x - spineX) <= 7f * d
            )
            val startPt = Spatial3DEngine.evalSpanWorldPoint(spec, 0f, horizonArchFactor = 0f, densityPx = d, evalSpineX = ::evalSpine)
            val endPt = Spatial3DEngine.evalSpanWorldPoint(spec, 1f, horizonArchFactor = 0f, densityPx = d, evalSpineX = ::evalSpine)
            assertEquals("Wavy turnout must meet exact start node Z=0", 0f, startPt.z, 0.05f)
            assertEquals("Wavy turnout must meet exact end node Z=0", 0f, endPt.z, 0.05f)
        }
    }

    @Test
    fun starBridgeMode3D_distributesMultiTargetsAcross3DepthPlanes_zeroSamePlaneCrossingsAndMaxTwoInner() {
        val d = 3.0f
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "聚焦主桥", categoryId = 1L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 4 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "交叉桥A", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 5 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "交叉桥B", categoryId = 3L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 6 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "外伞桥", categoryId = 4L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 8 * hourMs), createCat),
            TaskWithDetails(TimelineTaskEntity(5L, "内桥1", categoryId = 1L, startTimeMillis = baseNow - 1 * hourMs, deadlineMillis = baseNow + 7 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(6L, "内桥2", categoryId = 2L, startTimeMillis = baseNow, deadlineMillis = baseNow + 3 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(90L, "长周期答辩", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 43 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(91L, "长周期慢跑", categoryId = 3L, startTimeMillis = baseNow, deadlineMillis = baseNow + 30 * dayMs), healthCat)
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
        val colYs = layout.timeColumns.indices.map { idx -> 180f * d + idx * 100f * d }
        val colYByIdx = layout.timeColumns.indices.associate { i -> layout.timeColumns[i].columnIndex to colYs[i] }
        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val starts = layout.spanArcs.associate { a ->
            val sy = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.START]!!.columnIndex]!!
            a.taskId to GeoPoint(0f, sy)
        }
        val ends = layout.spanArcs.associate { a ->
            val ey = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.DEADLINE]!!.columnIndex]!!
            a.taskId to GeoPoint(0f, ey)
        }
        val specs = Spatial3DEngine.buildSpatial3DSpans(
            spanArcs = layout.spanArcs,
            startPoints = starts,
            endPoints = ends,
            maxArchWidthPx = 92f * d,
            densityPx = d,
            nowMillis = baseNow + 15 * minMs,
            focusedTaskId = 1L
        )

        // 1. Long-spans isolated on foreground outer 3D Z-rail (z <= -34dp)
        val longs = specs.filter { it.isLongOuterRail }
        assertEquals(2, longs.size)
        assertTrue(longs.all { it.longRailZPx <= -34f * d })

        // 2. Focused task pops to foreground Z-plane (z = -26dp) & never demoted!
        val foc = specs.first { it.arc.taskId == 1L }
        assertFalse(foc.isDemotedInHorizon)
        assertTrue(foc.bridgeZDepthPx < -20f * d)

        // 3. Regular non-demoted bridges spread across >= 2 distinct 3D Z-planes with ZERO same-plane crossing & <= 2 inner layers
        val skyReg = specs.filter { !it.isLongOuterRail && !it.isDemotedInHorizon }
        assertTrue("Crowded regular targets must utilize multiple 3D Z-depth planes", skyReg.map { it.depthPlane }.distinct().size >= 2)
        for (plane in skyReg.map { it.depthPlane }.distinct()) {
            val inPlane = skyReg.filter { it.depthPlane == plane }
            for (i in inPlane.indices) {
                for (j in i + 1 until inPlane.size) {
                    if (inPlane[i].arc.taskId == 1L || inPlane[j].arc.taskId == 1L) continue
                    assertFalse(
                        "Same 3D Z-plane $plane had crossing bridges",
                        StarBridgeGeometry.strictlyInterleaves(inPlane[i].sy, inPlane[i].ey, inPlane[j].sy, inPlane[j].ey)
                    )
                }
                val innerCnt = inPlane.count { o ->
                    o.arc.taskId != inPlane[i].arc.taskId &&
                        o.sy >= inPlane[i].sy - 1f && o.ey <= inPlane[i].ey + 1f &&
                        (o.ey - o.sy) < (inPlane[i].ey - inPlane[i].sy) - 1f
                }
                assertTrue("3D Z-plane $plane exceeded Max-2-Inner-Layers: $innerCnt", innerCnt <= 2)
            }
        }
        // 4. Verify 3D Star Bridge depth planes (Deep=2, Mid=0, Foreground=1) occupy STRICTLY DISJOINT
        //    screen-X corridors under SCULPTED (+24°) and WING (+36°) so bridges NEVER tangle visually!
        for (preset in listOf(Camera3DPreset.SCULPTED, Camera3DPreset.WING)) {
            val cam = Camera3DProjection(
                state = Camera3DState(scrollYPx = (colYs.first() + colYs.last()) * 0.5f, yawDeg = preset.yawDeg, pitchDeg = preset.pitchDeg, focalFactor = preset.focalFactor),
                viewportWidthPx = 1080f,
                viewportHeightPx = 2160f,
                spineAnchorScreenX = 421f
            )
            val peaksByPlane = skyReg.groupBy { it.depthPlane }.mapValues { (_, list) ->
                list.map { sp -> cam.project(Spatial3DEngine.evalSpanWorldPoint(sp, 0.5f, 1f, d) { 0f }).screenX }
            }
            val fgMax = peaksByPlane[1]?.maxOrNull()
            val midMin = peaksByPlane[0]?.minOrNull()
            val midMax = peaksByPlane[0]?.maxOrNull()
            val deepMin = peaksByPlane[2]?.minOrNull()
            if (fgMax != null && midMin != null) {
                assertTrue("Foreground plane must stay strictly left of Mid plane in $preset ($fgMax vs $midMin)", fgMax < midMin - 18f)
            }
            if (midMax != null && deepMin != null) {
                assertTrue("Mid plane must stay strictly left of Deep plane in $preset ($midMax vs $deepMin)", midMax < deepMin - 12f)
            }
        }
    }

    @Test
    fun rightColumnCards3D_strictlyZeroOverlapAcrossAllPresetsAndRendersVisualPreviews() {
        val d = 3.0f
        val W = 1080
        val H = 2160
        val spineAnchorX = (W * 0.39f)
        val waveAmpX = 20f * d
        val cardLeftX = spineAnchorX + waveAmpX + 18f * d
        val cardW = W - cardLeftX - 11f * d

        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "准备答辩", categoryId = 1L, startTimeMillis = baseNow - 2 * hourMs, deadlineMillis = baseNow + 43 * dayMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "曲流时间线交互优化", categoryId = 4L, startTimeMillis = baseNow - 90 * minMs, deadlineMillis = baseNow + 3 * hourMs), createCat),
            TaskWithDetails(TimelineTaskEntity(3L, "傍晚 5 公里慢跑", categoryId = 3L, startTimeMillis = baseNow - 45 * minMs, deadlineMillis = baseNow + 2 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "深度阅读与笔记", categoryId = 2L, startTimeMillis = baseNow - 45 * minMs, deadlineMillis = baseNow + 4 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(5L, "核心算法压测", categoryId = 1L, startTimeMillis = baseNow + 15 * minMs, deadlineMillis = baseNow + 5 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(6L, "项目代码评审", categoryId = 4L, startTimeMillis = baseNow + 15 * minMs, deadlineMillis = baseNow + 3 * hourMs), createCat),
            TaskWithDetails(TimelineTaskEntity(7L, "周报整理归档", categoryId = 2L, startTimeMillis = baseNow + 90 * minMs, deadlineMillis = baseNow + 6 * hourMs), studyCat)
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
        val cols = layout.timeColumns
        val colHeights = cols.map { c -> (if (c.nodes.size == 1) 72f else (22f + min(c.nodes.size, 3) * 40f + 12f)) * d }
        val newDays = cols.indices.map { it == 0 }
        val flow = StarBridgeGeometry.resolveVerticalColumnYs(
            rawColumnYs = cols.mapIndexed { idx, _ -> 100f * d + idx * 105f * d },
            columnHeightsPx = colHeights,
            isNewDayFlags = newDays,
            dayHeaderBandPx = 28f * d,
            minCardGapPx = 10f * d,
            topFloorPx = 30f * d
        )
        val colYs = flow.columnYs
        val scrollCenter = (colYs.first() + colYs.last()) * 0.45f

        for (preset in Camera3DPreset.entries) {
            val cam = Camera3DProjection(
                state = Camera3DState(scrollYPx = scrollCenter, yawDeg = preset.yawDeg, pitchDeg = preset.pitchDeg, focalFactor = preset.focalFactor),
                viewportWidthPx = W.toFloat(),
                viewportHeightPx = H.toFloat(),
                spineAnchorScreenX = spineAnchorX
            )
            fun evalHill(y: Float) = Spatial3DEngine.evalSpineOffsetX(
                y, colYs, colYs.first(), 105f * d, waveAmpX,
                WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f
            )
            val cards = Spatial3DEngine.resolveRightColumnCards3D(
                timeColumns = cols,
                columnYs = colYs,
                columnHeightsPx = colHeights,
                cardLeftScreenX = cardLeftX,
                cardWidthPx = cardW,
                camera = cam,
                densityPx = d,
                evalSpineX = ::evalHill
            )
            assertTrue("Preset $preset must render visible cards", cards.isNotEmpty())
            for (i in 0 until cards.lastIndex) {
                val a = cards[i]
                val b = cards[i + 1]
                val rA = GeoRect(a.screenLeft, a.screenTop, a.screenLeft + a.widthPx, a.screenTop + a.heightPx)
                val rB = GeoRect(b.screenLeft, b.screenTop, b.screenLeft + b.widthPx, b.screenTop + b.heightPx)
                assertFalse("3D Right-column cards overlapped in $preset!", rA.intersects(rB))
                assertTrue("Card gap must stay >= 6dp in $preset", b.screenTop - (a.screenTop + a.heightPx) >= 6f * d)
            }
        }

        // Optional local diagnostic scene exporter (only when WAVELINE_RENDER_PREVIEW_DIR env var is set)
        val previewDir = System.getenv("WAVELINE_RENDER_PREVIEW_DIR")
        if (!previewDir.isNullOrBlank()) {
            File(previewDir).mkdirs()
            exportDiagnosticScene(
                outFile = File(previewDir, "preview_3d_hills.scene"),
                style = WaveCurveStyle.ORGANIC_HILLS,
                horizonFactor = 0f,
                preset = Camera3DPreset.SCULPTED,
                W = W, H = H, d = d, spineAnchorX = spineAnchorX, waveAmpX = waveAmpX,
                cardLeftX = cardLeftX, cardW = cardW, cols = cols, colYs = colYs, colHeights = colHeights,
                layout = layout, scrollCenter = scrollCenter
            )
            exportDiagnosticScene(
                outFile = File(previewDir, "preview_3d_starbridge.scene"),
                style = WaveCurveStyle.HORIZON_ARC,
                horizonFactor = 1f,
                preset = Camera3DPreset.SCULPTED,
                W = W, H = H, d = d, spineAnchorX = spineAnchorX, waveAmpX = waveAmpX,
                cardLeftX = cardLeftX, cardW = cardW, cols = cols, colYs = colYs, colHeights = colHeights,
                layout = layout, scrollCenter = scrollCenter
            )
            exportDiagnosticScene(
                outFile = File(previewDir, "preview_3d_starbridge_wing.scene"),
                style = WaveCurveStyle.HORIZON_ARC,
                horizonFactor = 1f,
                preset = Camera3DPreset.WING,
                W = W, H = H, d = d, spineAnchorX = spineAnchorX, waveAmpX = waveAmpX,
                cardLeftX = cardLeftX, cardW = cardW, cols = cols, colYs = colYs, colHeights = colHeights,
                layout = layout, scrollCenter = scrollCenter
            )
        }
    }

    private fun exportDiagnosticScene(
        outFile: File,
        style: WaveCurveStyle,
        horizonFactor: Float,
        preset: Camera3DPreset,
        W: Int,
        H: Int,
        d: Float,
        spineAnchorX: Float,
        waveAmpX: Float,
        cardLeftX: Float,
        cardW: Float,
        cols: List<com.waveline.timeline.domain.model.TimeColumnLayout>,
        colYs: List<Float>,
        colHeights: List<Float>,
        layout: com.waveline.timeline.domain.model.WaveTimelineLayout,
        scrollCenter: Float
    ) {
        val sb = StringBuilder()
        sb.appendLine("META|$W|$H|WaveLine v7.1.0 3D Preview: ${style.displayName} · ${preset.label} (yaw=${preset.yawDeg})")

        val cam = Camera3DProjection(
            state = Camera3DState(scrollYPx = scrollCenter, yawDeg = preset.yawDeg, pitchDeg = preset.pitchDeg, focalFactor = preset.focalFactor),
            viewportWidthPx = W.toFloat(),
            viewportHeightPx = H.toFloat(),
            spineAnchorScreenX = spineAnchorX
        )
        fun evalSpine(y: Float) = Spatial3DEngine.evalSpineOffsetX(
            y, colYs, colYs.first(), 105f * d, waveAmpX, style, style, 1f
        )

        val nodesByKey = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val colYByIdx = cols.indices.associate { i -> cols[i].columnIndex to colYs[i] }
        val starts = layout.spanArcs.associate { a ->
            val sy = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.START]!!.columnIndex]!!
            a.taskId to GeoPoint(evalSpine(sy), sy)
        }
        val ends = layout.spanArcs.associate { a ->
            val ey = colYByIdx[nodesByKey[a.taskId to TimelineNodeType.DEADLINE]!!.columnIndex]!!
            a.taskId to GeoPoint(evalSpine(ey), ey)
        }
        val maxArchW = (spineAnchorX - waveAmpX - 14f * d).coerceIn(58f * d, 112f * d)
        val spans = Spatial3DEngine.buildSpatial3DSpans(layout.spanArcs, starts, ends, maxArchW, d, baseNow)

        // VisionOS Frosted 3D Glass Backplane + Per-Node Z-Depth Optical Ticks
        val backZ = Spatial3DEngine.DEEP_BACKPLANE_Z_DP * d
        val frontZ = Spatial3DEngine.FOREGROUND_PLANE_Z_DP * d
        val stageTopY = colYs.first() - 180f
        val stageBotY = colYs.last() + 200f
        val gtl = cam.project(Vec3(-maxArchW * 1.04f, stageTopY, backZ))
        val gtr = cam.project(Vec3(10f * d, stageTopY, backZ))
        val gbr = cam.project(Vec3(10f * d, stageBotY, backZ))
        val gbl = cam.project(Vec3(-maxArchW * 1.04f, stageBotY, backZ))
        sb.appendLine("GLASS|${gtl.screenX},${gtl.screenY};${gtr.screenX},${gtr.screenY};${gbr.screenX},${gbr.screenY};${gbl.screenX},${gbl.screenY}")

        for (gz in floatArrayOf(frontZ, 0f, backZ)) {
            val seg = cam.projectClippedSegment(Vec3(0f, stageTopY, gz), Vec3(0f, stageBotY, gz))
            if (seg != null) {
                val (a, b) = seg
                sb.appendLine("GUIDE|${a.screenX}|${a.screenY}|${b.screenX}|${b.screenY}")
            }
        }
        for (i in cols.indices) {
            val nx = evalSpine(colYs[i])
            cam.projectClippedSegment(Vec3(nx, colYs[i], backZ), Vec3(nx, colYs[i], frontZ))?.let { (a, b) ->
                sb.appendLine("ZTICK|${a.screenX}|${a.screenY}|${b.screenX}|${b.screenY}")
            }
        }

        // Main spine polyline
        val spinePts = (0..80).map { k ->
            val y = (colYs.first() - 120f) + (colYs.last() - colYs.first() + 240f) * (k / 80f)
            cam.project(Vec3(evalSpine(y), y, 0f))
        }.joinToString(";") { "${it.screenX},${it.screenY}" }
        sb.appendLine("SPINE|$spinePts")

        // Spans sorted Far-to-Near
        val sorted = spans.sortedByDescending { sp ->
            val mw = if (sp.isLongOuterRail) Spatial3DEngine.evalLongRailWingPoint(sp, true, 0.7f, 110f, ::evalSpine)
            else Spatial3DEngine.evalSpanWorldPoint(sp, 0.5f, horizonFactor, d, ::evalSpine)
            cam.project(mw).cameraZ
        }
        for (sp in sorted) {
            val hex = (sp.arc.categoryColorHex and 0xFFFFFFL).toString(16).padStart(6, '0')
            if (sp.isLongOuterRail) {
                for (isStart in listOf(true, false)) {
                    val pts = (0..12).map { k ->
                        cam.project(Spatial3DEngine.evalLongRailWingPoint(sp, isStart, k / 12f, 115f, ::evalSpine))
                    }.joinToString(";") { "${it.screenX},${it.screenY}" }
                    sb.appendLine("LONG|$hex|$pts")
                }
            } else {
                // Wavy mode: 3D extruded glass ribbon side-wall (+16dp Z thickness + rear bevel rim)
                if (horizonFactor < 0.5f && !sp.isWaveOverflow) {
                    val extrudeZ = 16f * d
                    val frontPts = (0..32).map { k ->
                        cam.project(Spatial3DEngine.evalSpanWorldPoint(sp, k / 32f, horizonFactor, d, ::evalSpine))
                    }
                    val rearPts = (32 downTo 0).map { k ->
                        val wp = Spatial3DEngine.evalSpanWorldPoint(sp, k / 32f, horizonFactor, d, ::evalSpine)
                        cam.project(Vec3(wp.x, wp.y, wp.z + extrudeZ))
                    }
                    val poly = (frontPts + rearPts).joinToString(";") { "${it.screenX},${it.screenY}" }
                    val rim = rearPts.reversed().joinToString(";") { "${it.screenX},${it.screenY}" }
                    sb.appendLine("RIBBON|$hex|0.16|$poly|$rim")
                }
                // Star Bridge mode: soft diffuse reflection onto z=+34dp frosted glass backplane
                if (horizonFactor >= 0.5f && !sp.isDemotedInHorizon && sp.depthPlane != 2) {
                    val shPts = (0..32).map { k ->
                        val wp = Spatial3DEngine.evalSpanWorldPoint(sp, k / 32f, horizonFactor, d, ::evalSpine)
                        cam.project(Vec3(wp.x, wp.y, backZ))
                    }.joinToString(";") { "${it.screenX},${it.screenY}" }
                    sb.appendLine("SHADOW|$hex|${if (sp.depthPlane == 1) 0.085f else 0.055f}|$shPts")
                }
                val pts = (0..36).map { k ->
                    cam.project(Spatial3DEngine.evalSpanWorldPoint(sp, k / 36f, horizonFactor, d, ::evalSpine))
                }.joinToString(";") { "${it.screenX},${it.screenY}" }
                val aFactor = if (horizonFactor > 0.5f) {
                    when {
                        sp.isDemotedInHorizon -> 0.52f
                        sp.depthPlane == 2 -> 0.72f
                        sp.depthPlane == 0 -> 0.92f
                        else -> 1f
                    }
                } else {
                    when {
                        sp.isWaveOverflow -> 0.24f
                        sp.waveDepthLayer == 2 -> 0.88f
                        sp.waveDepthLayer == 1 -> 0.94f
                        else -> 1f
                    }
                }
                val widthFactor = if (horizonFactor > 0.5f) {
                    when (sp.depthPlane) {
                        1 -> 1.14f
                        0 -> 1.0f
                        else -> 0.86f
                    }
                } else 1.0f
                sb.appendLine("SPAN|$hex|$aFactor|$widthFactor|$pts")
            }
        }

        // Cards + beams
        val cards = Spatial3DEngine.resolveRightColumnCards3D(cols, colYs, colHeights, cardLeftX, cardW, cam, d, ::evalSpine)
        for (c in cards) {
            val firstNode = c.column.nodes.first()
            val isStart = firstNode.nodeType == TimelineNodeType.START
            val catHex = ((firstNode.taskWithDetails.category?.colorHex ?: 0xFF38BDF8L) and 0xFFFFFFL).toString(16).padStart(6, '0')
            val title = if (c.column.nodes.size == 1) firstNode.taskWithDetails.task.title
            else "同时刻 · ${c.column.nodes.size}项 (${firstNode.taskWithDetails.task.title})"
            sb.appendLine(
                "CARD|${c.nodeScreenX}|${c.nodeScreenY}|${c.tetherDockX}|${c.tetherDockY}|" +
                    "${c.screenLeft}|${c.screenTop}|${c.widthPx}|${c.heightPx}|${c.rotationYDeg}|" +
                    "${if (isStart) 1 else 0}|${c.column.nodes.size}|$catHex|${title.replace("|", "/")}"
            )
        }

        // Nodes
        for (i in cols.indices) {
            val pt = cam.project(Vec3(evalSpine(colYs[i]), colYs[i], 0f))
            val isStart = cols[i].nodes.first().nodeType == TimelineNodeType.START
            sb.appendLine("NODE|${pt.screenX}|${pt.screenY}|${if (isStart) 1 else 0}|${cols[i].nodes.size}")
        }

        outFile.writeText(sb.toString(), Charsets.UTF_8)
    }
}
