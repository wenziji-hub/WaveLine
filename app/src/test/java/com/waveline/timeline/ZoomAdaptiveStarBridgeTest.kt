package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.GeoPoint
import com.waveline.timeline.domain.layout.StarBridgeGeometry
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.domain.layout.ZoomAdaptiveBridgeFilterConfig
import com.waveline.timeline.domain.layout.ZoomAdaptiveSpanState
import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomAdaptiveStarBridgeTest {

    private val baseNow = 1_764_316_800_000L // 2025-11-28 08:00 UTC
    private val hourMs = 3_600_000L
    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")
    private val studyCat = CategoryEntity(2L, "学习", 0xFFA78BFAL, "school")
    private val healthCat = CategoryEntity(3L, "健康", 0xFF10B981L, "fitness")

    private fun mkArc(id: Long, sx: Float, ex: Float, inProgress: Boolean = false, completed: Boolean = false): WaveSpanArcLayout {
        val task = TaskWithDetails(
            task = TimelineTaskEntity(
                id = id,
                title = "Task-$id",
                categoryId = 1L,
                startTimeMillis = baseNow + (sx * 1000L).toLong(),
                deadlineMillis = baseNow + (ex * 1000L).toLong(),
                isCompleted = completed
            ),
            category = workCat
        )
        return WaveSpanArcLayout(
            taskId = id,
            taskWithDetails = task,
            startXDp = sx,
            endXDp = ex,
            categoryColorHex = 0xFF38BDF8L,
            laneIndex = 0,
            isInProgress = inProgress,
            progressFraction = if (inProgress) 0.5f else 0f,
            isDimmed = false,
            isCompleted = completed
        )
    }

    @Test
    fun hysteresisClassifier_preventsFlickerInsideTenPercentDeadband() {
        val cfg = ZoomAdaptiveBridgeFilterConfig(
            minBridgeSpanPx = 100f,
            maxBridgeSpanPx = 500f,
            hysteresisRatio = 0.10f
        )
        // Fresh classification
        assertEquals(ZoomAdaptiveSpanState.FOLDED_SHORT, StarBridgeGeometry.classifySpanWithHysteresis(95f, null, cfg))
        assertEquals(ZoomAdaptiveSpanState.ACTIVE_BRIDGE, StarBridgeGeometry.classifySpanWithHysteresis(100f, null, cfg))
        assertEquals(ZoomAdaptiveSpanState.HIDDEN_WIDE, StarBridgeGeometry.classifySpanWithHysteresis(505f, null, cfg))

        // Already ACTIVE: must NOT drop to FOLDED_SHORT until strictly below 90f (10% below 100f)
        assertEquals(
            ZoomAdaptiveSpanState.ACTIVE_BRIDGE,
            StarBridgeGeometry.classifySpanWithHysteresis(92f, ZoomAdaptiveSpanState.ACTIVE_BRIDGE, cfg)
        )
        assertEquals(
            ZoomAdaptiveSpanState.FOLDED_SHORT,
            StarBridgeGeometry.classifySpanWithHysteresis(89f, ZoomAdaptiveSpanState.ACTIVE_BRIDGE, cfg)
        )

        // Already ACTIVE: must NOT jump to HIDDEN_WIDE until strictly above 550f (10% above 500f)
        assertEquals(
            ZoomAdaptiveSpanState.ACTIVE_BRIDGE,
            StarBridgeGeometry.classifySpanWithHysteresis(540f, ZoomAdaptiveSpanState.ACTIVE_BRIDGE, cfg)
        )
        assertEquals(
            ZoomAdaptiveSpanState.HIDDEN_WIDE,
            StarBridgeGeometry.classifySpanWithHysteresis(555f, ZoomAdaptiveSpanState.ACTIVE_BRIDGE, cfg)
        )

        // Already FOLDED_SHORT: stays folded at 95f until >= 100f
        assertEquals(
            ZoomAdaptiveSpanState.FOLDED_SHORT,
            StarBridgeGeometry.classifySpanWithHysteresis(95f, ZoomAdaptiveSpanState.FOLDED_SHORT, cfg)
        )
        assertEquals(
            ZoomAdaptiveSpanState.ACTIVE_BRIDGE,
            StarBridgeGeometry.classifySpanWithHysteresis(101f, ZoomAdaptiveSpanState.FOLDED_SHORT, cfg)
        )
    }

    @Test
    fun verticalZoomOut_automaticallyUncrossesSpanWhenCompetingShortBridgeFolds() {
        // Two strictly interleaving spans in single-side vertical sky:
        // Span A (short, 80dp): [100, 180]
        // Span B (medium, 220dp): [140, 360] -> crosses A!
        val arcA = mkArc(1L, 100f, 180f, inProgress = true) // higher priority when active so B demotes!
        val arcB = mkArc(2L, 140f, 360f, inProgress = false)
        val arcs = listOf(arcA, arcB)
        val cfg = ZoomAdaptiveBridgeFilterConfig(minBridgeSpanPx = 46f, maxBridgeSpanPx = 800f, hysteresisRatio = 0.10f)

        // At 1.0x zoom: A has 80px (>= 46px), B has 220px -> both active -> conflict -> one MUST demote
        val bounds1x = mapOf(1L to (100f to 180f), 2L to (140f to 360f))
        val res1x = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
            allSpanArcs = arcs,
            spanPixelBounds = bounds1x,
            previousStates = emptyMap(),
            filterConfig = cfg,
            startPoints = mapOf(1L to GeoPoint(200f, 100f), 2L to GeoPoint(200f, 140f)),
            endPoints = mapOf(1L to GeoPoint(200f, 180f), 2L to GeoPoint(200f, 360f)),
            spineCenterXPx = 200f,
            spineMaxExcursionPx = 4f,
            minArchWidthPx = 22f,
            maxArchWidthPx = 110f,
            minTierGapPx = 14f,
            baseShoulderPx = 38f,
            minShoulderPx = 14f,
            nowMillis = baseNow
        )
        assertEquals(2, res1x.resolvedBridges.size)
        val bAt1x = res1x.resolvedBridges.first { it.arc.taskId == 2L }
        assertTrue("At 1.0x zoom, crossing span B should be demoted while higher-priority A occupies sky", bAt1x.isDemotedToTrack)

        // Now zoom OUT to 0.45x: A shrinks to 36px (< 41.4px exit threshold -> FOLDED_SHORT!), B is 99px (ACTIVE!)
        val zoom = 0.45f
        val boundsOut = mapOf(1L to (100f * zoom to 180f * zoom), 2L to (140f * zoom to 360f * zoom))
        val resOut = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
            allSpanArcs = arcs,
            spanPixelBounds = boundsOut,
            previousStates = res1x.spanStates,
            filterConfig = cfg,
            startPoints = mapOf(1L to GeoPoint(200f, 100f * zoom), 2L to GeoPoint(200f, 140f * zoom)),
            endPoints = mapOf(1L to GeoPoint(200f, 180f * zoom), 2L to GeoPoint(200f, 360f * zoom)),
            spineCenterXPx = 200f,
            spineMaxExcursionPx = 4f,
            minArchWidthPx = 22f,
            maxArchWidthPx = 110f,
            minTierGapPx = 14f,
            baseShoulderPx = 38f,
            minShoulderPx = 14f,
            nowMillis = baseNow
        )
        assertEquals(ZoomAdaptiveSpanState.FOLDED_SHORT, resOut.spanStates[1L])
        assertEquals(ZoomAdaptiveSpanState.ACTIVE_BRIDGE, resOut.spanStates[2L])
        assertEquals(1, resOut.resolvedBridges.size)
        val bAtOut = resOut.resolvedBridges.first { it.arc.taskId == 2L }
        assertFalse("Once competing short span A folds, span B must AUTOMATICALLY uncross and bloom!", bAtOut.hasTopologicalCrossing)
        assertFalse("Once competing short span A folds, span B must NOT be demoted!", bAtOut.isDemotedToTrack)
    }

    @Test
    fun horizontalZoomIn_automaticallyUncrossesK3CycleWhenWidestBridgeBecomesPortal() {
        // K3 odd cycle in 2-sided horizontal sky: ALL 3 mutually interleave -> at least 1 MUST demote!
        // Span 1 (widest, 360dp): [0, 360]
        // Span 2 (medium, 220dp): [120, 340] -> wait let's make strict K3:
        // [0, 380], [100, 420], [200, 520] -> wait: make Span 1 widest (400dp), Span 2 (260dp), Span 3 (240dp):
        // [0, 400], [180, 440], [240, 480] -> all 3 pairwise strictly interleave! (0<180<240<400<440<480!)
        val s1 = mkArc(1L, 0f, 400f, inProgress = true)
        val s2 = mkArc(2L, 180f, 440f, inProgress = true)
        val s3 = mkArc(3L, 240f, 480f, inProgress = false)
        val all = listOf(s1, s2, s3)
        val cfg = ZoomAdaptiveBridgeFilterConfig(minBridgeSpanPx = 46f, maxBridgeSpanPx = 560f, hysteresisRatio = 0.10f)

        // At 1.0x zoom: widths are 400, 260, 240 -> ALL 3 active -> K3 non-bipartite -> 1 bridge MUST demote!
        fun runAtZoom(zoom: Float, prev: Map<Long, ZoomAdaptiveSpanState>) =
            StarBridgeGeometry.resolveZoomAdaptiveHorizontalSpans(
                allSpanArcs = all,
                spanPixelBounds = all.associate { it.taskId to (it.startXDp * zoom to it.endXDp * zoom) },
                previousStates = prev,
                filterConfig = cfg,
                resolveAnchorPoints = { arc -> GeoPoint(arc.startXDp * zoom, 300f) to GeoPoint(arc.endXDp * zoom, 300f) },
                centerYPx = 300f,
                spineMaxExcursionPx = 4f,
                minArchHeightPx = 22f,
                maxArchHeightPx = 86f,
                minTierGapPx = 14f,
                baseShoulderPx = 42f,
                minShoulderPx = 14f,
                intermediateNodes = emptyList(),
                nowMillis = baseNow
            )

        val res1x = runAtZoom(1.0f, emptyMap())
        assertEquals(3, res1x.resolvedBridges.size)
        assertTrue(
            "K3 active cycle at 1.0x must demote at least 1 bridge to eliminate crossing",
            res1x.resolvedBridges.any { it.isDemotedToTrack }
        )

        // Zoom IN to 1.8x: Span 1 becomes 720px (> 560 * 1.10 = 616px -> HIDDEN_WIDE!),
        // while Span 2 (468px) and Span 3 (432px) stay ACTIVE -> 2 spans are bipartite (UPPER & LOWER) -> ZERO demotions!
        val resIn = runAtZoom(1.8f, res1x.spanStates)
        assertEquals(ZoomAdaptiveSpanState.HIDDEN_WIDE, resIn.spanStates[1L])
        assertEquals(1, resIn.hiddenWideArcs.size)
        assertEquals(ZoomAdaptiveSpanState.ACTIVE_BRIDGE, resIn.spanStates[2L])
        assertEquals(ZoomAdaptiveSpanState.ACTIVE_BRIDGE, resIn.spanStates[3L])
        assertEquals(2, resIn.resolvedBridges.size)
        assertTrue(
            "Once widest K3 bridge exits into HIDDEN_WIDE, remaining 2 crossing bridges split cleanly to opposite skies with ZERO demotion!",
            resIn.resolvedBridges.none { it.isDemotedToTrack }
        )
        assertTrue(
            "Remaining 2 interleaving bridges must occupy opposite skies",
            resIn.resolvedBridges[0].side != resIn.resolvedBridges[1].side
        )
    }

    @Test
    fun v81DynamicZoomWindow_hidesWideOnStretchHidesCrowdedShortOnShrinkProtectsLonelyAndEnforcesViewportWall() {
        val viewportPx = 1000f
        val density = 2f

        // 1. Dynamic Zoom Config moves lower floor UP on shrink and upper ceiling DOWN on stretch!
        val cfgShrink = StarBridgeGeometry.computeDynamicZoomFilterConfig(
            viewportAxisPx = viewportPx,
            zoomScale = 0.45f,
            densityScale = density,
            isVertical = true,
            viewportStartPx = 0f,
            viewportEndPx = viewportPx
        )
        val cfgNormal = StarBridgeGeometry.computeDynamicZoomFilterConfig(
            viewportAxisPx = viewportPx,
            zoomScale = 1.0f,
            densityScale = density,
            isVertical = true,
            viewportStartPx = 0f,
            viewportEndPx = viewportPx
        )
        val cfgStretch = StarBridgeGeometry.computeDynamicZoomFilterConfig(
            viewportAxisPx = viewportPx,
            zoomScale = 2.0f,
            densityScale = density,
            isVertical = true,
            viewportStartPx = 0f,
            viewportEndPx = viewportPx
        )
        assertTrue("Shrink must raise lower floor to hide short spans", cfgShrink.minBridgeSpanPx > cfgNormal.minBridgeSpanPx)
        assertTrue("Stretch must lower upper ceiling to hide overly wide spans", cfgStretch.maxBridgeSpanPx < cfgNormal.maxBridgeSpanPx)

        // 2. Contextual Lonely-Bridge Protection vs Crowded Fold:
        //    - Lonely short span [100, 230] (span=130px >= 50dp=100px, < minBridgeSpanPx=176px) has NO larger overlapping span -> PROTECTED ACTIVE!
        //    - Crowded short span [420, 550] (span=130px) lies inside macro span [380, 760] (span=380px) -> FOLDED_SHORT!
        //    - Viewport-enclosing span [-120, 1120] has both endpoints offscreen -> HIDDEN_WIDE!
        val lonelyShort = mkArc(10L, 100f, 230f)
        val macroSpan = mkArc(11L, 380f, 760f)
        val crowdedShort = mkArc(12L, 420f, 550f)
        val wallSpan = mkArc(13L, -120f, 1120f)
        val arcs = listOf(lonelyShort, macroSpan, crowdedShort, wallSpan)
        val bounds = mapOf(
            10L to (100f to 230f),
            11L to (380f to 760f),
            12L to (420f to 550f),
            13L to (-120f to 1120f)
        )
        val res = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
            allSpanArcs = arcs,
            spanPixelBounds = bounds,
            previousStates = emptyMap(),
            filterConfig = cfgNormal,
            startPoints = bounds.mapValues { GeoPoint(180f, it.value.first) },
            endPoints = bounds.mapValues { GeoPoint(180f, it.value.second) },
            spineCenterXPx = 180f,
            spineMaxExcursionPx = 4f,
            minArchWidthPx = 22f,
            maxArchWidthPx = 120f,
            minTierGapPx = 14f,
            baseShoulderPx = 38f,
            minShoulderPx = 14f,
            nowMillis = baseNow
        )
        assertEquals("Uncrowded lonely short bridge >= 50dp must remain ACTIVE", ZoomAdaptiveSpanState.ACTIVE_BRIDGE, res.spanStates[10L])
        assertEquals("Macro bridge inside golden window must be ACTIVE", ZoomAdaptiveSpanState.ACTIVE_BRIDGE, res.spanStates[11L])
        assertEquals("Crowded short bridge tucked under active macro bridge must FOLD", ZoomAdaptiveSpanState.FOLDED_SHORT, res.spanStates[12L])
        assertEquals("Viewport-enclosing span with both endpoints off-screen must HIDE", ZoomAdaptiveSpanState.HIDDEN_WIDE, res.spanStates[13L])
        assertEquals(listOf(13L), res.hiddenWideArcs.map { it.taskId })
    }

    @Test
    fun v82MaxZoom250Percent_hidesOversizedMacroMonstersWhilePreservingLocalStarBridges() {
        val viewportPx = 1980f // ~660dp @ 3x density phone viewport
        val density = 3f
        val cfgMaxZoom = StarBridgeGeometry.computeDynamicZoomFilterConfig(
            viewportAxisPx = viewportPx,
            zoomScale = 2.50f,
            densityScale = density,
            isVertical = true,
            viewportStartPx = 0f,
            viewportEndPx = viewportPx
        )

        // 1. Typical max-zoom mix: 2-slot local span (1450px <= 0.92*1980=1821px) stays ACTIVE, while macro 3200px hides!
        val localSpan = mkArc(20L, 120f, 1570f)
        val macroSpan = mkArc(21L, -400f, 2800f)
        val resMix = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
            allSpanArcs = listOf(localSpan, macroSpan),
            spanPixelBounds = mapOf(20L to (120f to 1570f), 21L to (-400f to 2800f)),
            previousStates = emptyMap(),
            filterConfig = cfgMaxZoom,
            startPoints = mapOf(20L to GeoPoint(200f, 120f), 21L to GeoPoint(200f, -400f)),
            endPoints = mapOf(20L to GeoPoint(200f, 1570f), 21L to GeoPoint(200f, 2800f)),
            spineCenterXPx = 200f,
            spineMaxExcursionPx = 4f,
            minArchWidthPx = 24f,
            maxArchWidthPx = 120f,
            minTierGapPx = 14f,
            baseShoulderPx = 38f,
            minShoulderPx = 14f,
            nowMillis = baseNow
        )
        assertEquals("Local 2-slot span must STAY VISIBLE at 250% max zoom!", ZoomAdaptiveSpanState.ACTIVE_BRIDGE, resMix.spanStates[20L])
        assertEquals("Oversized macro monster must HIDE at 250% max zoom!", ZoomAdaptiveSpanState.HIDDEN_WIDE, resMix.spanStates[21L])

        // 2. Extreme narrow-viewport max-zoom survival guarantee: even if shortest local span stretches to 1.25x viewport,
        //    Pass 2b MUST rescue the shortest local span touching the viewport so screen NEVER goes 0-bridge empty!
        val stretchedLocal = mkArc(30L, 200f, 2650f) // 2450px (~1.24x viewport), start visible in [0, 1980]
        val hugeMonster = mkArc(31L, -1000f, 5000f)  // 6000px (> 2.35x viewport)
        val resRescue = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
            allSpanArcs = listOf(stretchedLocal, hugeMonster),
            spanPixelBounds = mapOf(30L to (200f to 2650f), 31L to (-1000f to 5000f)),
            previousStates = emptyMap(),
            filterConfig = cfgMaxZoom,
            startPoints = mapOf(30L to GeoPoint(200f, 200f), 31L to GeoPoint(200f, -1000f)),
            endPoints = mapOf(30L to GeoPoint(200f, 2650f), 31L to GeoPoint(200f, 5000f)),
            spineCenterXPx = 200f,
            spineMaxExcursionPx = 4f,
            minArchWidthPx = 24f,
            maxArchWidthPx = 120f,
            minTierGapPx = 14f,
            baseShoulderPx = 38f,
            minShoulderPx = 14f,
            nowMillis = baseNow
        )
        assertEquals("Local shortest span must be rescued at extreme max zoom (never 0 bridges!)", ZoomAdaptiveSpanState.ACTIVE_BRIDGE, resRescue.spanStates[30L])
        assertEquals("Huge monster span must remain HIDDEN_WIDE", ZoomAdaptiveSpanState.HIDDEN_WIDE, resRescue.spanStates[31L])
    }

    @Test
    fun allZoomScales_strictlyEnforceMaxTwoInnerContainedLayersAndZeroSameSideCrossings() {
        // Adversarial 8-span dataset combining deep 5-layer nesting + 3 sibling leaves + crossing edges!
        val tasks = listOf(
            TaskWithDetails(TimelineTaskEntity(1L, "外层巨伞", categoryId = 1L, startTimeMillis = baseNow, deadlineMillis = baseNow + 20 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(2L, "二层中伞", categoryId = 2L, startTimeMillis = baseNow + 1 * hourMs, deadlineMillis = baseNow + 18 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(3L, "三层夹心", categoryId = 3L, startTimeMillis = baseNow + 2 * hourMs, deadlineMillis = baseNow + 16 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(4L, "四层夹心", categoryId = 1L, startTimeMillis = baseNow + 3 * hourMs, deadlineMillis = baseNow + 14 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(5L, "底层叶A", categoryId = 2L, startTimeMillis = baseNow + 4 * hourMs, deadlineMillis = baseNow + 6 * hourMs), studyCat),
            TaskWithDetails(TimelineTaskEntity(6L, "底层叶B", categoryId = 3L, startTimeMillis = baseNow + 7 * hourMs, deadlineMillis = baseNow + 9 * hourMs), healthCat),
            TaskWithDetails(TimelineTaskEntity(7L, "底层叶C", categoryId = 1L, startTimeMillis = baseNow + 10 * hourMs, deadlineMillis = baseNow + 12 * hourMs), workCat),
            TaskWithDetails(TimelineTaskEntity(8L, "斜插交叉", categoryId = 2L, startTimeMillis = baseNow + 5 * hourMs, deadlineMillis = baseNow + 15 * hourMs), studyCat)
        )
        val layout = WaveLayoutEngine.buildLayout(
            tasks = tasks,
            nowMillis = baseNow + 5 * hourMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true
        )
        val zoomLevels = listOf(0.32f, 0.45f, 0.65f, 0.85f, 1.0f, 1.35f, 1.85f, 2.50f)
        var prevVStates = emptyMap<Long, ZoomAdaptiveSpanState>()
        var prevHStates = emptyMap<Long, ZoomAdaptiveSpanState>()

        for (zoom in zoomLevels) {
            val bounds = layout.spanArcs.associate { it.taskId to (it.startXDp * zoom to it.endXDp * zoom) }

            // 1. Vertical check
            val vRes = StarBridgeGeometry.resolveZoomAdaptiveVerticalSpans(
                allSpanArcs = layout.spanArcs,
                spanPixelBounds = bounds,
                previousStates = prevVStates,
                filterConfig = ZoomAdaptiveBridgeFilterConfig(46f, 900f, 0.10f),
                startPoints = layout.spanArcs.associate { it.taskId to GeoPoint(180f, it.startXDp * zoom) },
                endPoints = layout.spanArcs.associate { it.taskId to GeoPoint(180f, it.endXDp * zoom) },
                spineCenterXPx = 180f,
                spineMaxExcursionPx = 4f,
                minArchWidthPx = 22f,
                maxArchWidthPx = 120f,
                minTierGapPx = 14f,
                baseShoulderPx = 38f,
                minShoulderPx = 14f,
                nowMillis = baseNow + 5 * hourMs
            )
            prevVStates = vRes.spanStates
            val vSky = vRes.resolvedBridges.filter { !it.isDemotedToTrack }
            for (outer in vSky) {
                val innerCount = vSky.count { inn ->
                    inn.arc.taskId != outer.arc.taskId &&
                        inn.sy >= outer.sy - 0.75f && inn.ey <= outer.ey + 0.75f &&
                        (inn.ey - inn.sy) < (outer.ey - outer.sy) - 0.75f
                }
                assertTrue(
                    "Vertical outer bridge ${outer.arc.taskId} exceeded max-2 inner layers at zoom=$zoom (had $innerCount)",
                    innerCount <= 2
                )
            }
            for (i in vSky.indices) {
                for (j in i + 1 until vSky.size) {
                    assertFalse(
                        "Vertical sky bridges crossed at zoom=$zoom",
                        StarBridgeGeometry.strictlyInterleaves(vSky[i].sy, vSky[i].ey, vSky[j].sy, vSky[j].ey)
                    )
                }
            }

            // 2. Horizontal check (both UPPER and LOWER skies!)
            val hRes = StarBridgeGeometry.resolveZoomAdaptiveHorizontalSpans(
                allSpanArcs = layout.spanArcs,
                spanPixelBounds = bounds,
                previousStates = prevHStates,
                filterConfig = ZoomAdaptiveBridgeFilterConfig(46f, 900f, 0.10f),
                resolveAnchorPoints = { arc -> GeoPoint(arc.startXDp * zoom, 300f) to GeoPoint(arc.endXDp * zoom, 300f) },
                centerYPx = 300f,
                spineMaxExcursionPx = 4f,
                minArchHeightPx = 22f,
                maxArchHeightPx = 86f,
                minTierGapPx = 14f,
                baseShoulderPx = 42f,
                minShoulderPx = 14f,
                intermediateNodes = emptyList(),
                nowMillis = baseNow + 5 * hourMs
            )
            prevHStates = hRes.spanStates
            for (side in BridgeSide.entries) {
                val hSky = hRes.resolvedBridges.filter { !it.isDemotedToTrack && it.side == side }
                for (outer in hSky) {
                    val innerCount = hSky.count { inn ->
                        inn.arc.taskId != outer.arc.taskId &&
                            inn.sx >= outer.sx - 0.75f && inn.ex <= outer.ex + 0.75f &&
                            (inn.ex - inn.sx) < (outer.ex - outer.sx) - 0.75f
                    }
                    assertTrue(
                        "Horizontal $side outer bridge ${outer.arc.taskId} exceeded max-2 inner layers at zoom=$zoom (had $innerCount)",
                        innerCount <= 2
                    )
                }
                for (i in hSky.indices) {
                    for (j in i + 1 until hSky.size) {
                        assertFalse(
                            "Horizontal $side sky bridges crossed at zoom=$zoom",
                            StarBridgeGeometry.strictlyInterleaves(hSky[i].sx, hSky[i].ex, hSky[j].sx, hSky[j].ex)
                        )
                    }
                }
            }
        }
    }
}
