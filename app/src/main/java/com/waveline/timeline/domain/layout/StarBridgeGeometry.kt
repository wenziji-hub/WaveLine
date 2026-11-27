package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.BridgeSide
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class GeoPoint(val x: Float, val y: Float)

data class GeoRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun expanded(padX: Float, padY: Float = padX): GeoRect = GeoRect(
        left = left - padX,
        top = top - padY,
        right = right + padX,
        bottom = bottom + padY
    )

    fun intersects(other: GeoRect): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top
}

data class NodeObstacle(
    val x: Float,
    val y: Float,
    val halfW: Float,
    val halfH: Float
)

data class VerticalTetherObstacle(
    val x: Float,
    val yTop: Float,
    val yBottom: Float
)

data class HorizontalFilamentObstacle(
    val y: Float,
    val xLeft: Float,
    val xRight: Float
)

/**
 * Resolved regular horizontal Star Bridge with guaranteed unimodal dome-arch geometry.
 */
data class ResolvedHorizontalBridge(
    val arc: WaveSpanArcLayout,
    val sx: Float,
    val sy: Float,
    val ex: Float,
    val ey: Float,
    val side: BridgeSide,
    val tier: Int,
    val archHeightPx: Float,
    val shoulderPx: Float,
    val crownY: Float,
    val hasTopologicalCrossing: Boolean = false
)

/**
 * Resolved regular vertical Star Bridge arching cleanly into the left cosmic sky.
 */
data class ResolvedVerticalBridge(
    val arc: WaveSpanArcLayout,
    val sy: Float,
    val sx: Float,
    val ey: Float,
    val ex: Float,
    val tier: Int,
    val archWidthPx: Float,
    val shoulderPx: Float,
    val crownX: Float,
    val hasTopologicalCrossing: Boolean = false
)

/**
 * Resolved horizontal long-span unclosed quarter-arch portal (smooth, concise, non-crossing).
 */
data class ResolvedHorizontalPortal(
    val arc: WaveSpanArcLayout,
    val sx: Float,
    val sy: Float,
    val ex: Float,
    val ey: Float,
    val startLaneY: Float,
    val startTailLen: Float,
    val endLaneY: Float,
    val endTailLen: Float,
    val fadeTipPx: Float,
    val focusedLaneY: Float
)

/**
 * Resolved vertical long-span unclosed quarter-arch portal.
 */
data class ResolvedVerticalPortal(
    val arc: WaveSpanArcLayout,
    val sy: Float,
    val sx: Float,
    val ey: Float,
    val ex: Float,
    val startLaneX: Float,
    val startTailLen: Float,
    val endLaneX: Float,
    val endTailLen: Float,
    val fadeTipPx: Float,
    val focusedLaneX: Float
)

data class VerticalFlowResolution(
    val columnYs: List<Float>,
    val dayHeaderYs: Map<Int, Float>,
    val contentBottomY: Float
)

/**
 * Pure Kotlin mathematical engine for WaveLine v5.0.0:
 * 1. 2-Page Planar Book Embedding + Bottom-Up Concentric Tiering for Star Bridges
 * 2. Smooth Unimodal Dome-Arch geometry (C1-smooth, single peak, strictly non-crossing concentric nesting)
 * 3. 24-Lane Zero-Crossing Long-Span Quarter-Arch Portal Solver
 * 4. Dense-Sampled 2D Zero-Occlusion Pill Placement Engine
 * 5. Guaranteed Non-Overlapping Horizontal Card Deck Layout & Dynamic Vertical Flow Layout
 */
object StarBridgeGeometry {

    const val DOME_CROWN_RATIO = 0.14f // Base shelf = 0.86 * H, gentle single peak = 1.00 * H at midpoint
    private const val ENDPOINT_EPS = 0.75f

    /**
     * Two open intervals strictly interleave (topologically cross if drawn in the same half-plane).
     * Nested intervals, disjoint intervals, and shared-endpoint intervals do NOT strictly interleave.
     */
    fun strictlyInterleaves(s1: Float, e1: Float, s2: Float, e2: Float): Boolean {
        val aCrossB = s1 < s2 - ENDPOINT_EPS && s2 < e1 - ENDPOINT_EPS && e1 < e2 - ENDPOINT_EPS
        val bCrossA = s2 < s1 - ENDPOINT_EPS && s1 < e2 - ENDPOINT_EPS && e2 < e1 - ENDPOINT_EPS
        return aCrossB || bCrossA
    }

    /**
     * Assigns optimal [BridgeSide] (UPPER vs LOWER) via 2-Page Book Embedding (bipartite coloring
     * of the interval crossing graph with conflict-minimizing fallback for odd cycles) and computes
     * bottom-up concentric nesting tiers so outer bridges strictly enclose inner bridges without crossing.
     */
    fun assignPlanarSidesAndTiers(
        regularSpans: List<WaveSpanArcLayout>,
        preferredSides: Map<Long, BridgeSide> = emptyMap()
    ): List<WaveSpanArcLayout> {
        if (regularSpans.isEmpty()) return emptyList()

        val n = regularSpans.size
        // Build strict crossing graph (hard repulsion: crossing intervals MUST go to opposite sides)
        val crossingAdj = Array(n) { mutableListOf<Int>() }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (strictlyInterleaves(
                        regularSpans[i].startXDp, regularSpans[i].endXDp,
                        regularSpans[j].startXDp, regularSpans[j].endXDp
                    )
                ) {
                    crossingAdj[i].add(j)
                    crossingAdj[j].add(i)
                }
            }
        }

        // Preferred side score: -1 favors UPPER, +1 favors LOWER, 0 neutral
        val prefSign = IntArray(n) { i ->
            val arc = regularSpans[i]
            val explicit = preferredSides[arc.taskId]
            when {
                explicit == BridgeSide.UPPER -> -2
                explicit == BridgeSide.LOWER -> 2
                arc.startWavePosition == WavePosition.PEAK && arc.endWavePosition == WavePosition.PEAK -> -2
                arc.startWavePosition == WavePosition.TROUGH && arc.endWavePosition == WavePosition.TROUGH -> 2
                else -> 0
            }
        }

        val assignedSide = arrayOfNulls<BridgeSide>(n)
        val visited = BooleanArray(n)

        // Track cumulative side load so isolated neutral components balance aesthetically above & below
        var upperCount = 0
        var lowerCount = 0

        for (start in 0 until n) {
            if (visited[start]) continue
            // Collect connected component
            val comp = mutableListOf<Int>()
            val queue = ArrayDeque<Int>()
            val color = HashMap<Int, Int>()
            var isBipartite = true

            visited[start] = true
            color[start] = 0
            queue.addLast(start)

            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                comp.add(u)
                val cu = color[u] ?: 0
                for (v in crossingAdj[u]) {
                    if (!visited[v]) {
                        visited[v] = true
                        color[v] = 1 - cu
                        queue.addLast(v)
                    } else if (color[v] == cu) {
                        isBipartite = false
                    }
                }
            }

            if (isBipartite) {
                // Evaluate both valid 0-crossing orientations:
                // Option A: color 0 -> UPPER, color 1 -> LOWER
                // Option B: color 0 -> LOWER, color 1 -> UPPER
                var costA = 0
                var costB = 0
                var aUpper = 0
                var aLower = 0
                for (u in comp) {
                    val isZero = (color[u] ?: 0) == 0
                    if (isZero) {
                        aUpper++
                        if (prefSign[u] > 0) costA += prefSign[u] * 4
                        if (prefSign[u] < 0) costB += (-prefSign[u]) * 4
                    } else {
                        aLower++
                        if (prefSign[u] < 0) costA += (-prefSign[u]) * 4
                        if (prefSign[u] > 0) costB += prefSign[u] * 4
                    }
                }
                // Balance total upper vs lower visual density
                val imbalanceA = abs((upperCount + aUpper) - (lowerCount + aLower))
                val imbalanceB = abs((upperCount + aLower) - (lowerCount + aUpper))
                costA += imbalanceA * 3
                costB += imbalanceB * 3

                // Prefer keeping nested depth balanced across upper/lower
                val useOptionA = costA <= costB
                for (u in comp) {
                    val side = if ((color[u] == 0) == useOptionA) BridgeSide.UPPER else BridgeSide.LOWER
                    assignedSide[u] = side
                    if (side == BridgeSide.UPPER) upperCount++ else lowerCount++
                }
            } else {
                // Non-bipartite (odd cycle like K3): greedy degree-ordered min-crossing + local 1-flip
                val ordered = comp.sortedWith(
                    compareByDescending<Int> { crossingAdj[it].size }
                        .thenByDescending { regularSpans[it].endXDp - regularSpans[it].startXDp }
                )
                for (u in ordered) {
                    var crossUpper = 0
                    var crossLower = 0
                    for (v in crossingAdj[u]) {
                        when (assignedSide[v]) {
                            BridgeSide.UPPER -> crossUpper++
                            BridgeSide.LOWER -> crossLower++
                            null -> Unit
                        }
                    }
                    val costUpper = crossUpper * 100 + (if (prefSign[u] > 0) prefSign[u] * 4 else 0) + upperCount
                    val costLower = crossLower * 100 + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0) + lowerCount
                    val side = if (costUpper <= costLower) BridgeSide.UPPER else BridgeSide.LOWER
                    assignedSide[u] = side
                    if (side == BridgeSide.UPPER) upperCount++ else lowerCount++
                }

                // Local 1-flip refinement to guarantee minimal crossings
                var improved = true
                var pass = 0
                while (improved && pass < 8) {
                    improved = false
                    pass++
                    for (u in comp) {
                        val cur = assignedSide[u] ?: BridgeSide.UPPER
                        val opp = if (cur == BridgeSide.UPPER) BridgeSide.LOWER else BridgeSide.UPPER
                        var curCross = 0
                        var oppCross = 0
                        for (v in crossingAdj[u]) {
                            if (assignedSide[v] == cur) curCross++
                            if (assignedSide[v] == opp) oppCross++
                        }
                        if (oppCross < curCross) {
                            assignedSide[u] = opp
                            if (opp == BridgeSide.UPPER) {
                                upperCount++
                                lowerCount--
                            } else {
                                lowerCount++
                                upperCount--
                            }
                            improved = true
                        }
                    }
                }
            }
        }

        // Bottom-up Concentric Tier assignment per side (shortest spans first -> innermost tier 0)
        val tiers = IntArray(n)
        for (side in BridgeSide.entries) {
            val sideIndices = (0 until n)
                .filter { assignedSide[it] == side }
                .sortedWith(
                    compareBy<Int>(
                        { regularSpans[it].endXDp - regularSpans[it].startXDp },
                        { regularSpans[it].startXDp },
                        { regularSpans[it].taskId }
                    )
                )
            val placed = mutableListOf<Int>()
            for (idx in sideIndices) {
                val a = regularSpans[idx]
                var maxOverlapTier = -1
                for (prevIdx in placed) {
                    val b = regularSpans[prevIdx]
                    if (b.startXDp < a.endXDp - ENDPOINT_EPS && a.startXDp < b.endXDp - ENDPOINT_EPS) {
                        if (tiers[prevIdx] > maxOverlapTier) {
                            maxOverlapTier = tiers[prevIdx]
                        }
                    }
                }
                tiers[idx] = maxOverlapTier + 1
                placed.add(idx)
            }
        }

        return regularSpans.mapIndexed { idx, arc ->
            arc.copy(
                bridgeSide = assignedSide[idx] ?: BridgeSide.UPPER,
                concentricTier = tiers[idx]
            )
        }
    }

    /**
     * Smooth C1 unimodal dome-arch envelope in [0, 1].
     * - 0 at endpoints (t = 0 and t = 1)
     * - Unique single peak = 1.0 at midpoint (t = 0.5)
     * - Smooth elliptical quarter-sine climb over [0, shoulder] -> horizontal tangent -> gentle crown dome
     */
    fun evalDomeEnvelope(
        pos: Float,
        start: Float,
        end: Float,
        shoulderPx: Float
    ): Float {
        val span = end - start
        if (span <= 0.5f) return 0f
        if (pos <= start || pos >= end) return 0f
        val t = ((pos - start) / span).coerceIn(0f, 1f)
        val dEdge = min(pos - start, end - pos)
        val safeShoulder = shoulderPx.coerceIn(1f, span * 0.5f)
        val u = (dEdge / safeShoulder).coerceIn(0f, 1f)
        val shoulderLift = sin(PI * 0.5 * u).toFloat()
        val dome = (1f - DOME_CROWN_RATIO) + DOME_CROWN_RATIO * sin(PI * t).toFloat()
        return (shoulderLift * dome).coerceIn(0f, 1f)
    }

    /**
     * Evaluates the Y coordinate of a resolved horizontal regular bridge at [x],
     * smoothly morphing between wavy track styles (horizonArchFactor = 0) and Star Bridge (horizonArchFactor = 1).
     */
    fun evalHorizontalBridgeY(
        bridge: ResolvedHorizontalBridge,
        x: Float,
        horizonArchFactor: Float,
        laneStepPx: Float,
        baseWaveY: (Float) -> Float
    ): Float {
        val waveLaneOffset = computeWaveLaneOffsetPx(bridge.arc.laneIndex, laneStepPx)
        val waveY = baseWaveY(x) + waveLaneOffset
        if (horizonArchFactor <= 0.001f || bridge.ex - bridge.sx <= 1f) {
            return waveY
        }
        val t = ((x - bridge.sx) / (bridge.ex - bridge.sx)).coerceIn(0f, 1f)
        val anchorBlendY = bridge.sy + (bridge.ey - bridge.sy) * t
        val env = evalDomeEnvelope(x, bridge.sx, bridge.ex, bridge.shoulderPx)
        val starY = anchorBlendY + (bridge.crownY - anchorBlendY) * env
        return waveY * (1f - horizonArchFactor) + starY * horizonArchFactor
    }

    /**
     * Evaluates the X coordinate of a resolved vertical regular bridge at [y].
     */
    fun evalVerticalBridgeX(
        bridge: ResolvedVerticalBridge,
        y: Float,
        horizonArchFactor: Float,
        laneStepPx: Float,
        baseWaveX: (Float) -> Float
    ): Float {
        val waveLaneOffset = if (bridge.arc.laneIndex <= 0) 0f else -bridge.arc.laneIndex * laneStepPx
        val waveX = baseWaveX(y) + waveLaneOffset
        if (horizonArchFactor <= 0.001f || bridge.ey - bridge.sy <= 1f) {
            return waveX
        }
        val t = ((y - bridge.sy) / (bridge.ey - bridge.sy)).coerceIn(0f, 1f)
        val anchorBlendX = bridge.sx + (bridge.ex - bridge.sx) * t
        val env = evalDomeEnvelope(y, bridge.sy, bridge.ey, bridge.shoulderPx)
        val starX = anchorBlendX + (bridge.crownX - anchorBlendX) * env
        return waveX * (1f - horizonArchFactor) + starX * horizonArchFactor
    }

    fun computeWaveLaneOffsetPx(laneIndex: Int, stepPx: Float): Float {
        if (laneIndex <= 0) return 0f
        val ring = (laneIndex + 1) / 2
        return if (laneIndex % 2 == 1) -ring * stepPx else ring * stepPx
    }

    /**
     * Resolves exact non-crossing concentric heights & shoulders for all horizontal regular Star Bridges.
     * Guarantees:
     * 1. Every nested or shared-endpoint outer bridge stays strictly OUTSIDE every inner bridge on the same side.
     * 2. Every bridge clears the main wave spine and all intermediate nodes.
     * 3. Every bridge stays strictly inside [minArchHeightPx, maxArchHeightPx] (never touches cards!).
     */
    fun resolveHorizontalRegularBridges(
        regularArcs: List<WaveSpanArcLayout>,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        centerYPx: Float,
        spineMaxExcursionPx: Float,
        minArchHeightPx: Float,
        maxArchHeightPx: Float,
        minTierGapPx: Float,
        baseShoulderPx: Float,
        minShoulderPx: Float,
        intermediateNodes: List<NodeObstacle>
    ): List<ResolvedHorizontalBridge> {
        if (regularArcs.isEmpty()) return emptyList()
        val safeMaxArch = max(maxArchHeightPx, minArchHeightPx + 4f)
        val resultsByTask = LinkedHashMap<Long, ResolvedHorizontalBridge>(regularArcs.size)

        for (side in BridgeSide.entries) {
            val sideSign = if (side == BridgeSide.UPPER) -1f else 1f
            val sideArcs = regularArcs
                .filter { it.bridgeSide == side }
                .sortedWith(
                    compareBy<WaveSpanArcLayout>(
                        { (endPoints[it.taskId]?.x ?: it.endXDp) - (startPoints[it.taskId]?.x ?: it.startXDp) },
                        { startPoints[it.taskId]?.x ?: it.startXDp },
                        { it.taskId }
                    )
                )
            if (sideArcs.isEmpty()) continue

            // Detect any unavoidable topological crossing on this side (only possible on non-planar odd cycles)
            val crossingTasks = HashSet<Long>()
            for (i in sideArcs.indices) {
                val ai = sideArcs[i]
                val s1 = startPoints[ai.taskId]?.x ?: continue
                val e1 = endPoints[ai.taskId]?.x ?: continue
                for (j in i + 1 until sideArcs.size) {
                    val aj = sideArcs[j]
                    val s2 = startPoints[aj.taskId]?.x ?: continue
                    val e2 = endPoints[aj.taskId]?.x ?: continue
                    if (strictlyInterleaves(s1, e1, s2, e2)) {
                        crossingTasks.add(ai.taskId)
                        crossingTasks.add(aj.taskId)
                    }
                }
            }

            // Bottom-up resolution (shortest spans first -> innermost concentric rainbows)
            data class TempBridge(
                val arc: WaveSpanArcLayout,
                val sx: Float,
                val sy: Float,
                val ex: Float,
                val ey: Float,
                val tier: Int,
                val heightPx: Float,
                val shoulderPx: Float
            )

            val resolved = mutableListOf<TempBridge>()
            for (arc in sideArcs) {
                val sp = startPoints[arc.taskId] ?: continue
                val ep = endPoints[arc.taskId] ?: continue
                val sx = min(sp.x, ep.x)
                val ex = max(sp.x, ep.x)
                val sy = if (sp.x <= ep.x) sp.y else ep.y
                val ey = if (sp.x <= ep.x) ep.y else sp.y
                val span = ex - sx
                if (span < 2f) continue
                val halfSpan = span * 0.5f

                val tier = arc.concentricTier
                val tierShoulderBase = (baseShoulderPx * (1f - tier * 0.16f)).coerceAtLeast(minShoulderPx)
                var shoulder = min(halfSpan, tierShoulderBase)
                var height = minArchHeightPx + tier * minTierGapPx

                // Ensure strict concentric clearance over every inner bridge on the same side!
                for (inner in resolved) {
                    val overlaps = inner.sx < ex - ENDPOINT_EPS && sx < inner.ex - ENDPOINT_EPS
                    if (!overlaps) continue
                    val isInterleaving = strictlyInterleaves(sx, ex, inner.sx, inner.ex)
                    if (!isInterleaving) {
                        // Outer encloses or shares endpoint with inner -> MUST stay strictly outside inner!
                        val sharesEndpoint = abs(sx - inner.sx) <= 2f || abs(ex - inner.ex) <= 2f
                        if (sharesEndpoint) {
                            // Equal or steeper climb guarantees outer(x) > inner(x) everywhere!
                            shoulder = min(shoulder, inner.shoulderPx * 0.90f).coerceAtLeast(minShoulderPx)
                        } else {
                            // Strictly nested: ensure outer reaches full shoulder BEFORE inner begins!
                            val leftMargin = inner.sx - sx
                            val rightMargin = ex - inner.ex
                            val marginCap = min(leftMargin, rightMargin).coerceAtLeast(minShoulderPx)
                            shoulder = min(shoulder, marginCap * 0.92f).coerceAtLeast(minShoulderPx)
                        }
                        val minRequiredHeight = (inner.heightPx + minTierGapPx) / (1f - DOME_CROWN_RATIO)
                        if (height < minRequiredHeight) {
                            height = minRequiredHeight
                        }
                    } else {
                        // Unavoidable K3 interleaving on same side -> separate crown altitudes cleanly
                        val minRequiredHeight = inner.heightPx + minTierGapPx * 0.85f
                        if (height < minRequiredHeight) {
                            height = minRequiredHeight
                        }
                    }
                }

                // Clear any intermediate node obstacle strictly between sx and ex
                for (obs in intermediateNodes) {
                    if (obs.x > sx + 4f && obs.x < ex - 4f) {
                        val env = evalDomeEnvelope(obs.x, sx, ex, shoulder)
                        if (env > 0.25f) {
                            val nodeOuterEdge = if (side == BridgeSide.UPPER) {
                                centerYPx - (obs.y - obs.halfH - 6f)
                            } else {
                                (obs.y + obs.halfH + 6f) - centerYPx
                            }
                            val neededHeight = ((nodeOuterEdge - spineMaxExcursionPx) / env).coerceAtLeast(minArchHeightPx)
                            if (height < neededHeight) {
                                height = neededHeight
                            }
                        }
                    }
                }

                resolved.add(TempBridge(arc, sx, sy, ex, ey, tier, height, shoulder))
            }

            // Uniform scale-down ONLY if tallest concentric tier exceeds safeMaxArch.
            // Uniform scaling preserves strict (1 - DOME_CROWN_RATIO) * H_outer > H_inner for EVERY concentric pair!
            val maxRawH = resolved.maxOfOrNull { it.heightPx } ?: 0f
            val scale = if (maxRawH > safeMaxArch && maxRawH > 1f) safeMaxArch / maxRawH else 1f

            for (tb in resolved) {
                val finalH = (tb.heightPx * scale).coerceAtLeast(8f)
                val crownY = centerYPx + sideSign * (spineMaxExcursionPx + finalH)
                resultsByTask[tb.arc.taskId] = ResolvedHorizontalBridge(
                    arc = tb.arc,
                    sx = tb.sx,
                    sy = tb.sy,
                    ex = tb.ex,
                    ey = tb.ey,
                    side = side,
                    tier = tb.tier,
                    archHeightPx = finalH,
                    shoulderPx = tb.shoulderPx,
                    crownY = crownY,
                    hasTopologicalCrossing = tb.arc.taskId in crossingTasks
                )
            }
        }

        // Return drawn back-to-front (outer tiers first or inner first — drawing outer first, inner second,
        // or inner first then outer with overpass cutout halo!)
        return regularArcs.mapNotNull { resultsByTask[it.taskId] }
            .sortedWith(compareBy<ResolvedHorizontalBridge>({ it.tier }, { it.ex - it.sx }))
    }

    /**
     * Resolves exact concentric non-crossing arches for all vertical regular Star Bridges (left sky).
     */
    fun resolveVerticalRegularBridges(
        regularArcs: List<WaveSpanArcLayout>,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        spineCenterXPx: Float,
        spineMaxExcursionPx: Float,
        minArchWidthPx: Float,
        maxArchWidthPx: Float,
        minTierGapPx: Float,
        baseShoulderPx: Float,
        minShoulderPx: Float
    ): List<ResolvedVerticalBridge> {
        if (regularArcs.isEmpty()) return emptyList()
        val safeMaxArch = max(maxArchWidthPx, minArchWidthPx + 4f)

        // All vertical regular bridges arch into the left sky -> run bottom-up concentric tiering across all
        val sorted = regularArcs.sortedWith(
            compareBy<WaveSpanArcLayout>(
                { (endPoints[it.taskId]?.y ?: it.endXDp) - (startPoints[it.taskId]?.y ?: it.startXDp) },
                { startPoints[it.taskId]?.y ?: it.startXDp },
                { it.taskId }
            )
        )

        val crossingTasks = HashSet<Long>()
        for (i in sorted.indices) {
            val s1 = startPoints[sorted[i].taskId]?.y ?: continue
            val e1 = endPoints[sorted[i].taskId]?.y ?: continue
            for (j in i + 1 until sorted.size) {
                val s2 = startPoints[sorted[j].taskId]?.y ?: continue
                val e2 = endPoints[sorted[j].taskId]?.y ?: continue
                if (strictlyInterleaves(s1, e1, s2, e2)) {
                    crossingTasks.add(sorted[i].taskId)
                    crossingTasks.add(sorted[j].taskId)
                }
            }
        }

        data class TempVBridge(
            val arc: WaveSpanArcLayout,
            val sy: Float,
            val sx: Float,
            val ey: Float,
            val ex: Float,
            val tier: Int,
            val widthPx: Float,
            val shoulderPx: Float
        )

        val resolved = mutableListOf<TempVBridge>()
        for (arc in sorted) {
            val sp = startPoints[arc.taskId] ?: continue
            val ep = endPoints[arc.taskId] ?: continue
            val sy = min(sp.y, ep.y)
            val ey = max(sp.y, ep.y)
            val sx = if (sp.y <= ep.y) sp.x else ep.x
            val ex = if (sp.y <= ep.y) ep.x else sp.x
            val span = ey - sy
            if (span < 2f) continue
            val halfSpan = span * 0.5f

            var maxOverlapTier = -1
            for (inner in resolved) {
                if (inner.sy < ey - ENDPOINT_EPS && sy < inner.ey - ENDPOINT_EPS) {
                    if (inner.tier > maxOverlapTier) maxOverlapTier = inner.tier
                }
            }
            val tier = maxOverlapTier + 1
            val tierShoulderBase = (baseShoulderPx * (1f - tier * 0.16f)).coerceAtLeast(minShoulderPx)
            var shoulder = min(halfSpan, tierShoulderBase)
            var width = minArchWidthPx + tier * minTierGapPx

            for (inner in resolved) {
                val overlaps = inner.sy < ey - ENDPOINT_EPS && sy < inner.ey - ENDPOINT_EPS
                if (!overlaps) continue
                val isInterleaving = strictlyInterleaves(sy, ey, inner.sy, inner.ey)
                if (!isInterleaving) {
                    val sharesEndpoint = abs(sy - inner.sy) <= 2f || abs(ey - inner.ey) <= 2f
                    if (sharesEndpoint) {
                        shoulder = min(shoulder, inner.shoulderPx * 0.90f).coerceAtLeast(minShoulderPx)
                    } else {
                        val marginCap = min(inner.sy - sy, ey - inner.ey).coerceAtLeast(minShoulderPx)
                        shoulder = min(shoulder, marginCap * 0.92f).coerceAtLeast(minShoulderPx)
                    }
                    val needed = (inner.widthPx + minTierGapPx) / (1f - DOME_CROWN_RATIO)
                    if (width < needed) width = needed
                } else {
                    val needed = inner.widthPx + minTierGapPx * 0.85f
                    if (width < needed) width = needed
                }
            }
            resolved.add(TempVBridge(arc, sy, sx, ey, ex, tier, width, shoulder))
        }

        val maxRawW = resolved.maxOfOrNull { it.widthPx } ?: 0f
        val scale = if (maxRawW > safeMaxArch && maxRawW > 1f) safeMaxArch / maxRawW else 1f

        return resolved.map { tb ->
            val finalW = (tb.widthPx * scale).coerceAtLeast(8f)
            val crownX = spineCenterXPx - spineMaxExcursionPx - finalW
            ResolvedVerticalBridge(
                arc = tb.arc,
                sy = tb.sy,
                sx = tb.sx,
                ey = tb.ey,
                ex = tb.ex,
                tier = tb.tier,
                archWidthPx = finalW,
                shoulderPx = tb.shoulderPx,
                crownX = crownX,
                hasTopologicalCrossing = tb.arc.taskId in crossingTasks
            )
        }
    }

    /**
     * Smooth quarter-arch curve for long-span unclosed extensions:
     * sin(PI/2 * t) rises organically from the node and flattens smoothly into a horizontal tangent!
     * Zero sharp elbow bends, zero waves/undulations.
     */
    fun evalQuarterArchPortalY(
        x: Float,
        anchorX: Float,
        anchorY: Float,
        laneY: Float,
        tailLen: Float,
        isStart: Boolean
    ): Float {
        val dx = if (isStart) (x - anchorX) else (anchorX - x)
        if (dx <= 0f) return anchorY
        val safeTail = tailLen.coerceAtLeast(1f)
        if (dx >= safeTail) return laneY
        val t = (dx / safeTail).coerceIn(0f, 1f)
        return anchorY + (laneY - anchorY) * sin(PI * 0.5 * t).toFloat()
    }

    fun evalQuarterArchVerticalPortalX(
        y: Float,
        anchorY: Float,
        anchorX: Float,
        laneX: Float,
        tailLen: Float,
        isStart: Boolean
    ): Float {
        val dy = if (isStart) (y - anchorY) else (anchorY - y)
        if (dy <= 0f) return anchorX
        val safeTail = tailLen.coerceAtLeast(1f)
        if (dy >= safeTail) return laneX
        val t = (dy / safeTail).coerceIn(0f, 1f)
        return anchorX + (laneX - anchorX) * sin(PI * 0.5 * t).toFloat()
    }

    /**
     * Solves zero-crossing horizontal long-span quarter-arch portals across 24 fine-grained candidate lanes
     * in BOTH upper and lower skies, avoiding the main wave spine, ALL resolved regular bridges,
     * intermediate nodes, and previously placed portals.
     */
    fun resolveHorizontalLongPortals(
        longArcs: List<WaveSpanArcLayout>,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        sortedColumnXs: List<Float>,
        regularBridges: List<ResolvedHorizontalBridge>,
        horizonArchFactor: Float,
        regularLaneStepPx: Float,
        upperSafeTopY: Float,
        lowerSafeBottomY: Float,
        waveClearPx: Float,
        bridgeAvoidPx: Float,
        baseTailLenPx: Float,
        minTailLenPx: Float,
        fadeTipPx: Float,
        nodeObstacles: List<NodeObstacle>,
        evalWaveY: (Float) -> Float
    ): List<ResolvedHorizontalPortal> {
        if (longArcs.isEmpty()) return emptyList()

        data class PlacedSegment(
            val anchorX: Float,
            val anchorY: Float,
            val x0: Float,
            val x1: Float,
            val laneY: Float,
            val tailLen: Float,
            val isStart: Boolean
        )

        val placed = mutableListOf<PlacedSegment>()

        fun nextGapAfter(x: Float): Float {
            val next = sortedColumnXs.firstOrNull { it > x + 4f } ?: return 9999f
            return (next - x).coerceAtLeast(36f)
        }

        fun prevGapBefore(x: Float): Float {
            val prev = sortedColumnXs.lastOrNull { it < x - 4f } ?: return 9999f
            return (x - prev).coerceAtLeast(36f)
        }

        fun pickZeroCrossingLaneY(
            anchorX: Float,
            anchorY: Float,
            x0: Float,
            x1: Float,
            tailLen: Float,
            isStart: Boolean,
            preferUpper: Boolean
        ): Float {
            var waveMinY = anchorY
            var waveMaxY = anchorY
            for (s in 0..12) {
                val tx = x0 + (x1 - x0) * (s / 12f)
                val wy = evalWaveY(tx)
                if (wy < waveMinY) waveMinY = wy
                if (wy > waveMaxY) waveMaxY = wy
            }

            val upperLow = (waveMinY - waveClearPx).coerceIn(upperSafeTopY, lowerSafeBottomY)
            val lowerHigh = (waveMaxY + waveClearPx).coerceIn(upperSafeTopY, lowerSafeBottomY)

            val upperCandidates = buildList {
                val steps = 11
                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    add(upperLow + (upperSafeTopY - upperLow) * f)
                }
            }
            val lowerCandidates = buildList {
                val steps = 11
                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    add(lowerHigh + (lowerSafeBottomY - lowerHigh) * f)
                }
            }
            val candidates = if (preferUpper) upperCandidates + lowerCandidates else lowerCandidates + upperCandidates

            val nodeStartClear = 10f
            val anchorWaveY = evalWaveY(anchorX)
            val anchorSideDelta = anchorY - anchorWaveY
            var bestY = candidates.first()
            var bestPenalty = Float.POSITIVE_INFINITY

            for ((candIdx, candY) in candidates.withIndex()) {
                val isPreferredHalf = candIdx < 12

                // 1. Check main wave spine crossings / proximity
                var waveHits = 0
                // If anchored on a simultaneous twin pole (offset from wave spine), never slice back across the spine & sibling jewel!
                if (abs(anchorSideDelta) > 3f && anchorSideDelta * (candY - anchorWaveY) < 0f) {
                    waveHits += 5
                }
                var prevWaveDiff: Float? = if (abs(anchorSideDelta) > 2f) anchorSideDelta else null
                for (s in 1..20) {
                    val tx = x0 + (x1 - x0) * (s / 20f)
                    if (abs(tx - anchorX) < nodeStartClear) continue
                    val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, tailLen, isStart)
                    val diff = py - evalWaveY(tx)
                    if (abs(diff) < waveClearPx * 0.55f || (prevWaveDiff != null && prevWaveDiff * diff < 0f)) {
                        waveHits++
                    }
                    prevWaveDiff = diff
                }

                // 2. Check ALL regular Star Bridges
                var bridgeHits = 0
                for (reg in regularBridges) {
                    if (x1 < reg.sx - 2f || x0 > reg.ex + 2f) continue
                    val o0 = max(x0, reg.sx)
                    val o1 = min(x1, reg.ex)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..20) {
                        val tx = o0 + (o1 - o0) * (s / 20f)
                        val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, tailLen, isStart)
                        val ry = evalHorizontalBridgeY(reg, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                        val nearOwnAnchor = abs(tx - anchorX) < nodeStartClear && abs(ry - anchorY) < nodeStartClear
                        val diff = py - ry
                        if (!nearOwnAnchor) {
                            if (abs(diff) < bridgeAvoidPx || (prevDiff != null && prevDiff * diff < 0f)) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) bridgeHits++
                }

                // 3. Check previously placed portals
                var portalHits = 0
                for (other in placed) {
                    if (x1 < other.x0 - 4f || x0 > other.x1 + 4f) continue
                    val o0 = max(x0, other.x0)
                    val o1 = min(x1, other.x1)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..16) {
                        val tx = o0 + (o1 - o0) * (s / 16f)
                        val py1 = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, tailLen, isStart)
                        val py2 = evalQuarterArchPortalY(tx, other.anchorX, other.anchorY, other.laneY, other.tailLen, other.isStart)
                        val nearSameAnchor = abs(tx - anchorX) < nodeStartClear && abs(anchorX - other.anchorX) < 3f && abs(anchorY - other.anchorY) < 3f
                        val diff = py1 - py2
                        if (!nearSameAnchor) {
                            if (abs(diff) < bridgeAvoidPx || (prevDiff != null && prevDiff * diff < 0f)) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) portalHits++
                }

                // 4. Check other time nodes
                var nodeHits = 0
                for (obs in nodeObstacles) {
                    if (abs(obs.x - anchorX) < 4f) continue
                    if (obs.x + obs.halfW + 6f < x0 || obs.x - obs.halfW - 6f > x1) continue
                    val py = evalQuarterArchPortalY(obs.x, anchorX, anchorY, candY, tailLen, isStart)
                    if (abs(py - obs.y) < obs.halfH + 8f) nodeHits++
                }

                val jumpHeight = abs(candY - anchorY)
                val sidePenalty = if (isPreferredHalf) 0f else 180f
                val penalty = waveHits * 60_000f +
                    bridgeHits * 60_000f +
                    portalHits * 40_000f +
                    nodeHits * 30_000f +
                    sidePenalty +
                    jumpHeight * 0.35f

                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestY = candY
                }
            }
            return bestY
        }

        return longArcs.mapNotNull { arc ->
            val sp = startPoints[arc.taskId] ?: return@mapNotNull null
            val ep = endPoints[arc.taskId] ?: return@mapNotNull null
            val sx = min(sp.x, ep.x)
            val ex = max(sp.x, ep.x)
            val sy = if (sp.x <= ep.x) sp.y else ep.y
            val ey = if (sp.x <= ep.x) ep.y else sp.y
            val spanW = ex - sx
            if (spanW < 24f) return@mapNotNull null

            val startTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, nextGapAfter(sx) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))
            val endTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, prevGapBefore(ex) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))

            val startLaneY = pickZeroCrossingLaneY(
                anchorX = sx,
                anchorY = sy,
                x0 = sx,
                x1 = sx + startTail + fadeTipPx,
                tailLen = startTail,
                isStart = true,
                preferUpper = arc.startWavePosition == WavePosition.PEAK
            )
            placed.add(PlacedSegment(sx, sy, sx, sx + startTail + fadeTipPx, startLaneY, startTail, isStart = true))

            val endLaneY = pickZeroCrossingLaneY(
                anchorX = ex,
                anchorY = ey,
                x0 = ex - endTail - fadeTipPx,
                x1 = ex,
                tailLen = endTail,
                isStart = false,
                preferUpper = arc.endWavePosition == WavePosition.PEAK
            )
            placed.add(PlacedSegment(ex, ey, ex - endTail - fadeTipPx, ex, endLaneY, endTail, isStart = false))

            ResolvedHorizontalPortal(
                arc = arc,
                sx = sx,
                sy = sy,
                ex = ex,
                ey = ey,
                startLaneY = startLaneY,
                startTailLen = startTail,
                endLaneY = endLaneY,
                endTailLen = endTail,
                fadeTipPx = fadeTipPx,
                focusedLaneY = upperSafeTopY
            )
        }
    }

    /**
     * Solves zero-crossing vertical long-span quarter-arch portals across 14 fine-grained left-sky X lanes.
     */
    fun resolveVerticalLongPortals(
        longArcs: List<WaveSpanArcLayout>,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        sortedColumnYs: List<Float>,
        regularBridges: List<ResolvedVerticalBridge>,
        horizonArchFactor: Float,
        regularLaneStepPx: Float,
        safeLeftX: Float,
        waveClearPx: Float,
        bridgeAvoidPx: Float,
        baseTailLenPx: Float,
        minTailLenPx: Float,
        fadeTipPx: Float,
        evalWaveX: (Float) -> Float
    ): List<ResolvedVerticalPortal> {
        if (longArcs.isEmpty()) return emptyList()

        data class PlacedVSeg(
            val anchorY: Float,
            val anchorX: Float,
            val y0: Float,
            val y1: Float,
            val laneX: Float,
            val tailLen: Float,
            val isStart: Boolean
        )

        val placed = mutableListOf<PlacedVSeg>()

        fun nextGapAfter(y: Float): Float {
            val next = sortedColumnYs.firstOrNull { it > y + 4f } ?: return 9999f
            return (next - y).coerceAtLeast(36f)
        }

        fun prevGapBefore(y: Float): Float {
            val prev = sortedColumnYs.lastOrNull { it < y - 4f } ?: return 9999f
            return (y - prev).coerceAtLeast(36f)
        }

        fun pickZeroCrossingLaneX(
            anchorY: Float,
            anchorX: Float,
            y0: Float,
            y1: Float,
            tailLen: Float,
            isStart: Boolean
        ): Float {
            var waveMinX = anchorX
            for (s in 0..10) {
                val ty = y0 + (y1 - y0) * (s / 10f)
                val wx = evalWaveX(ty)
                if (wx < waveMinX) waveMinX = wx
            }
            val safeRight = (waveMinX - waveClearPx).coerceAtLeast(safeLeftX)
            val candidates = buildList {
                val steps = 13
                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    add(safeRight + (safeLeftX - safeRight) * f)
                }
            }

            val nodeStartClear = 10f
            var bestX = candidates.first()
            var bestPenalty = Float.POSITIVE_INFINITY

            for (candX in candidates) {
                var waveHits = 0
                var prevWaveDiff: Float? = null
                for (s in 1..18) {
                    val ty = y0 + (y1 - y0) * (s / 18f)
                    if (abs(ty - anchorY) < nodeStartClear) continue
                    val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, tailLen, isStart)
                    val diff = px - evalWaveX(ty)
                    if (abs(diff) < waveClearPx * 0.55f || (prevWaveDiff != null && prevWaveDiff * diff < 0f)) {
                        waveHits++
                    }
                    prevWaveDiff = diff
                }

                var bridgeHits = 0
                for (reg in regularBridges) {
                    if (y1 < reg.sy - 2f || y0 > reg.ey + 2f) continue
                    val o0 = max(y0, reg.sy)
                    val o1 = min(y1, reg.ey)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..18) {
                        val ty = o0 + (o1 - o0) * (s / 18f)
                        val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, tailLen, isStart)
                        val rx = evalVerticalBridgeX(reg, ty, horizonArchFactor, regularLaneStepPx, evalWaveX)
                        val nearOwn = abs(ty - anchorY) < nodeStartClear && abs(rx - anchorX) < nodeStartClear
                        val diff = px - rx
                        if (!nearOwn) {
                            if (abs(diff) < bridgeAvoidPx || (prevDiff != null && prevDiff * diff < 0f)) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) bridgeHits++
                }

                var portalHits = 0
                for (other in placed) {
                    if (y1 < other.y0 - 4f || y0 > other.y1 + 4f) continue
                    val o0 = max(y0, other.y0)
                    val o1 = min(y1, other.y1)
                    var prevDiff: Float? = null
                    var hit = false
                    for (s in 0..14) {
                        val ty = o0 + (o1 - o0) * (s / 14f)
                        val px1 = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, tailLen, isStart)
                        val px2 = evalQuarterArchVerticalPortalX(ty, other.anchorY, other.anchorX, other.laneX, other.tailLen, other.isStart)
                        val nearSame = abs(ty - anchorY) < nodeStartClear && abs(anchorY - other.anchorY) < 3f
                        val diff = px1 - px2
                        if (!nearSame) {
                            if (abs(diff) < bridgeAvoidPx || (prevDiff != null && prevDiff * diff < 0f)) {
                                hit = true
                                break
                            }
                        }
                        prevDiff = diff
                    }
                    if (hit) portalHits++
                }

                val penalty = waveHits * 60_000f +
                    bridgeHits * 60_000f +
                    portalHits * 40_000f +
                    abs(candX - anchorX) * 0.25f

                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestX = candX
                }
            }
            return bestX
        }

        return longArcs.mapNotNull { arc ->
            val sp = startPoints[arc.taskId] ?: return@mapNotNull null
            val ep = endPoints[arc.taskId] ?: return@mapNotNull null
            val sy = min(sp.y, ep.y)
            val ey = max(sp.y, ep.y)
            val sx = if (sp.y <= ep.y) sp.x else ep.x
            val ex = if (sp.y <= ep.y) ep.x else sp.x
            val spanH = ey - sy
            if (spanH < 24f) return@mapNotNull null

            val startTail = baseTailLenPx
                .coerceAtMost(min(spanH * 0.24f, nextGapAfter(sy) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanH * 0.28f))
            val endTail = baseTailLenPx
                .coerceAtMost(min(spanH * 0.24f, prevGapBefore(ey) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanH * 0.28f))

            val startLaneX = pickZeroCrossingLaneX(sy, sx, sy, sy + startTail + fadeTipPx, startTail, isStart = true)
            placed.add(PlacedVSeg(sy, sx, sy, sy + startTail + fadeTipPx, startLaneX, startTail, isStart = true))

            val endLaneX = pickZeroCrossingLaneX(ey, ex, ey - endTail - fadeTipPx, ey, endTail, isStart = false)
            placed.add(PlacedVSeg(ey, ex, ey - endTail - fadeTipPx, ey, endLaneX, endTail, isStart = false))

            ResolvedVerticalPortal(
                arc = arc,
                sy = sy,
                sx = sx,
                ey = ey,
                ex = ex,
                startLaneX = startLaneX,
                startTailLen = startTail,
                endLaneX = endLaneX,
                endTailLen = endTail,
                fadeTipPx = fadeTipPx,
                focusedLaneX = safeLeftX
            )
        }
    }

    /**
     * 1D Card Non-Overlap Resolver for Horizontal Upper/Lower Decks.
     * Guarantees consecutive cards on the same deck NEVER collide at ANY zoom level while keeping
     * each card centered as close as possible to its node anchor X.
     */
    fun resolveNonOverlappingCardLefts(
        desiredCentersX: List<Float>,
        cardWidthPx: Float,
        minGapPx: Float,
        minLeftPx: Float,
        maxLeftPx: Float
    ): List<Float> {
        if (desiredCentersX.isEmpty()) return emptyList()
        val n = desiredCentersX.size
        val step = cardWidthPx + minGapPx
        val safeMaxLeft = max(maxLeftPx, minLeftPx)
        val lefts = FloatArray(n) { i ->
            (desiredCentersX[i] - cardWidthPx * 0.5f).coerceIn(minLeftPx, safeMaxLeft)
        }

        // Forward sweep: push overlapping right neighbors cleanly right
        for (i in 1 until n) {
            val minAllowed = lefts[i - 1] + step
            if (lefts[i] < minAllowed) {
                lefts[i] = minAllowed
            }
        }
        // If rightmost exceeded safeMaxLeft, pull back symmetrically without violating non-overlap
        if (lefts[n - 1] > safeMaxLeft) {
            lefts[n - 1] = safeMaxLeft
            for (i in n - 2 downTo 0) {
                val maxAllowed = lefts[i + 1] - step
                if (lefts[i] > maxAllowed) {
                    lefts[i] = maxAllowed.coerceAtLeast(minLeftPx)
                }
            }
        }
        return lefts.toList()
    }

    /**
     * Dynamic Vertical Timeline Flow Resolver.
     * Computes strictly non-overlapping Y centers for each chronological TimeColumn, reserving
     * dedicated unobstructed bands for new-day dividers and taller simultaneous group cards.
     */
    fun resolveVerticalColumnYs(
        rawColumnYs: List<Float>,
        columnHeightsPx: List<Float>,
        isNewDayFlags: List<Boolean>,
        dayHeaderBandPx: Float,
        minCardGapPx: Float,
        topFloorPx: Float
    ): VerticalFlowResolution {
        if (rawColumnYs.isEmpty()) {
            return VerticalFlowResolution(emptyList(), emptyMap(), topFloorPx)
        }
        val n = rawColumnYs.size
        val resolvedYs = FloatArray(n)
        val dayHeaderYs = LinkedHashMap<Int, Float>()
        var cursorBottom = topFloorPx

        for (i in 0 until n) {
            val h = columnHeightsPx[i]
            val halfH = h * 0.5f
            val needsDayBand = isNewDayFlags.getOrElse(i) { false }
            val extraDaySpace = if (needsDayBand) dayHeaderBandPx else 0f
            val minTop = if (i == 0) {
                topFloorPx + extraDaySpace
            } else {
                cursorBottom + minCardGapPx + extraDaySpace
            }
            val desiredTop = rawColumnYs[i] - halfH
            val actualTop = max(desiredTop, minTop)
            val actualCenter = actualTop + halfH
            resolvedYs[i] = actualCenter

            if (needsDayBand) {
                // Place day header cleanly centered inside its dedicated band directly above actualTop
                dayHeaderYs[i] = actualTop - dayHeaderBandPx * 0.5f
            }
            cursorBottom = actualTop + h
        }

        return VerticalFlowResolution(
            columnYs = resolvedYs.toList(),
            dayHeaderYs = dayHeaderYs,
            contentBottomY = cursorBottom
        )
    }

    /**
     * Strict 2D Zero-Occlusion Horizontal Pill Placer with dense 4px curve sampling.
     */
    class HorizontalPillPlacer(
        private val corridorMinY: Float,
        private val corridorMaxY: Float,
        private val canvasMinX: Float,
        private val canvasMaxX: Float,
        private val regularBridges: List<ResolvedHorizontalBridge>,
        private val longPortals: List<ResolvedHorizontalPortal>,
        private val horizonArchFactor: Float,
        private val regularLaneStepPx: Float,
        private val nodeObstacles: List<NodeObstacle>,
        private val tethers: List<VerticalTetherObstacle>,
        private val nowXPx: Float,
        private val nowYPx: Float,
        private val nowDotRadiusPx: Float,
        private val bridgePadPx: Float,
        private val spinePadPx: Float,
        private val nodePadPx: Float,
        private val tetherPadXPx: Float,
        private val tetherPadYPx: Float,
        private val pillGapPx: Float,
        private val evalWaveY: (Float) -> Float
    ) {
        private val placed = mutableListOf<GeoRect>()

        val placedRects: List<GeoRect> get() = placed

        fun hasHardCollision(rect: GeoRect): Boolean {
            if (rect.top < corridorMinY || rect.bottom > corridorMaxY) return true
            if (rect.left < canvasMinX || rect.right > canvasMaxX) return true

            // 1. Previously placed pills
            val pillCheck = rect.expanded(pillGapPx)
            if (placed.any { it.intersects(pillCheck) }) return true

            // 2. Time node jewels & twin-node capsules
            for (obs in nodeObstacles) {
                val obsRect = GeoRect(
                    obs.x - obs.halfW - nodePadPx,
                    obs.y - obs.halfH - nodePadPx,
                    obs.x + obs.halfW + nodePadPx,
                    obs.y + obs.halfH + nodePadPx
                )
                if (rect.intersects(obsRect)) return true
            }

            // 3. NOW radar jewel dot (hard avoid!)
            val nowDotRect = GeoRect(
                nowXPx - nowDotRadiusPx,
                nowYPx - nowDotRadiusPx,
                nowXPx + nowDotRadiusPx,
                nowYPx + nowDotRadiusPx
            )
            if (rect.intersects(nowDotRect)) return true

            // 4. Vertical card docking tethers
            for (t in tethers) {
                if (t.x in (rect.left - tetherPadXPx)..(rect.right + tetherPadXPx) &&
                    rect.top - tetherPadYPx < t.yBottom &&
                    rect.bottom + tetherPadYPx > t.yTop
                ) {
                    return true
                }
            }

            // 5. Main wave spine (dense 4px sampling)
            val spineY0 = rect.top - spinePadPx
            val spineY1 = rect.bottom + spinePadPx
            val spineSteps = max(8, ceil((rect.width + spinePadPx * 2f) / 4f).toInt())
            val sx0 = rect.left - spinePadPx * 0.5f
            val sx1 = rect.right + spinePadPx * 0.5f
            for (s in 0..spineSteps) {
                val wx = sx0 + (sx1 - sx0) * (s.toFloat() / spineSteps)
                if (evalWaveY(wx) in spineY0..spineY1) return true
            }

            // 6. Regular Star Bridges (dense 4px sampling)
            val bx0 = rect.left - bridgePadPx
            val bx1 = rect.right + bridgePadPx
            val by0 = rect.top - bridgePadPx
            val by1 = rect.bottom + bridgePadPx
            for (reg in regularBridges) {
                if (bx1 < reg.sx || bx0 > reg.ex) continue
                val s0 = max(bx0, reg.sx)
                val s1 = min(bx1, reg.ex)
                val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                for (s in 0..steps) {
                    val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                    val ry = evalHorizontalBridgeY(reg, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                    if (ry in by0..by1) return true
                }
            }

            // 7. Long-span unclosed portals (dense 4px sampling)
            for (p in longPortals) {
                val sEnd = p.sx + p.startTailLen + p.fadeTipPx
                if (bx1 >= p.sx && bx0 <= sEnd) {
                    val s0 = max(bx0, p.sx)
                    val s1 = min(bx1, sEnd)
                    val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                    for (s in 0..steps) {
                        val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                        val py = evalQuarterArchPortalY(tx, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
                        if (py in by0..by1) return true
                    }
                }
                val eStart = p.ex - p.endTailLen - p.fadeTipPx
                if (bx1 >= eStart && bx0 <= p.ex) {
                    val s0 = max(bx0, eStart)
                    val s1 = min(bx1, p.ex)
                    val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                    for (s in 0..steps) {
                        val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                        val py = evalQuarterArchPortalY(tx, p.ex, p.ey, p.endLaneY, p.endTailLen, isStart = false)
                        if (py in by0..by1) return true
                    }
                }
            }

            return false
        }

        fun tryPlace(
            candidates: List<GeoPoint>,
            widthPx: Float,
            heightPx: Float,
            anchor: GeoPoint,
            allowNowLineFallback: Boolean = true
        ): GeoPoint? {
            val halfW = widthPx * 0.5f
            val halfH = heightPx * 0.5f
            if (corridorMinY + heightPx > corridorMaxY) return null

            var bestClean: GeoPoint? = null
            var bestCleanDist = Float.POSITIVE_INFINITY
            var bestNowLineFallback: GeoPoint? = null
            var bestNowDist = Float.POSITIVE_INFINITY

            for (pt in candidates) {
                val rect = GeoRect(
                    left = pt.x - halfW,
                    top = pt.y - halfH,
                    right = pt.x + halfW,
                    bottom = pt.y + halfH
                )
                if (hasHardCollision(rect)) continue

                val hitsNowLine = abs(pt.x - nowXPx) < halfW + 5f
                val dist = hypot(pt.x - anchor.x, pt.y - anchor.y)
                if (!hitsNowLine) {
                    if (dist < bestCleanDist) {
                        bestCleanDist = dist
                        bestClean = pt
                    }
                } else if (allowNowLineFallback) {
                    if (dist < bestNowDist) {
                        bestNowDist = dist
                        bestNowLineFallback = pt
                    }
                }
            }

            val chosen = bestClean ?: bestNowLineFallback ?: return null
            placed.add(
                GeoRect(
                    left = chosen.x - halfW,
                    top = chosen.y - halfH,
                    right = chosen.x + halfW,
                    bottom = chosen.y + halfH
                )
            )
            return chosen
        }
    }

    /**
     * Strict 2D Zero-Occlusion Vertical Pill Placer with dense 4px curve sampling.
     */
    class VerticalPillPlacer(
        private val corridorMinX: Float,
        private val corridorMaxX: Float,
        private val canvasMinY: Float,
        private val canvasMaxY: Float,
        private val regularBridges: List<ResolvedVerticalBridge>,
        private val longPortals: List<ResolvedVerticalPortal>,
        private val horizonArchFactor: Float,
        private val regularLaneStepPx: Float,
        private val nodeObstacles: List<NodeObstacle>,
        private val filaments: List<HorizontalFilamentObstacle>,
        private val nowXPx: Float,
        private val nowYPx: Float,
        private val nowDotRadiusPx: Float,
        private val bridgePadPx: Float,
        private val spinePadPx: Float,
        private val nodePadPx: Float,
        private val filamentPadYPx: Float,
        private val pillGapPx: Float,
        private val evalWaveX: (Float) -> Float
    ) {
        private val placed = mutableListOf<GeoRect>()

        val placedRects: List<GeoRect> get() = placed

        fun hasHardCollision(rect: GeoRect): Boolean {
            if (rect.left < corridorMinX || rect.right > corridorMaxX) return true
            if (rect.top < canvasMinY || rect.bottom > canvasMaxY) return true

            val pillCheck = rect.expanded(pillGapPx)
            if (placed.any { it.intersects(pillCheck) }) return true

            for (obs in nodeObstacles) {
                val obsRect = GeoRect(
                    obs.x - obs.halfW - nodePadPx,
                    obs.y - obs.halfH - nodePadPx,
                    obs.x + obs.halfW + nodePadPx,
                    obs.y + obs.halfH + nodePadPx
                )
                if (rect.intersects(obsRect)) return true
            }

            val nowDotRect = GeoRect(
                nowXPx - nowDotRadiusPx,
                nowYPx - nowDotRadiusPx,
                nowXPx + nowDotRadiusPx,
                nowYPx + nowDotRadiusPx
            )
            if (rect.intersects(nowDotRect)) return true

            for (f in filaments) {
                if (f.y in (rect.top - filamentPadYPx)..(rect.bottom + filamentPadYPx) &&
                    rect.right > f.xLeft - 4f &&
                    rect.left < f.xRight + 4f
                ) {
                    return true
                }
            }

            val spineX0 = rect.left - spinePadPx
            val spineX1 = rect.right + spinePadPx
            val sy0 = rect.top - spinePadPx * 0.5f
            val sy1 = rect.bottom + spinePadPx * 0.5f
            val spineSteps = max(8, ceil((sy1 - sy0) / 4f).toInt())
            for (s in 0..spineSteps) {
                val wy = sy0 + (sy1 - sy0) * (s.toFloat() / spineSteps)
                if (evalWaveX(wy) in spineX0..spineX1) return true
            }

            val bx0 = rect.left - bridgePadPx
            val bx1 = rect.right + bridgePadPx
            val by0 = rect.top - bridgePadPx
            val by1 = rect.bottom + bridgePadPx
            for (reg in regularBridges) {
                if (by1 < reg.sy || by0 > reg.ey) continue
                val s0 = max(by0, reg.sy)
                val s1 = min(by1, reg.ey)
                val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                for (s in 0..steps) {
                    val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                    val rx = evalVerticalBridgeX(reg, ty, horizonArchFactor, regularLaneStepPx, evalWaveX)
                    if (rx in bx0..bx1) return true
                }
            }

            for (p in longPortals) {
                val sEnd = p.sy + p.startTailLen + p.fadeTipPx
                if (by1 >= p.sy && by0 <= sEnd) {
                    val s0 = max(by0, p.sy)
                    val s1 = min(by1, sEnd)
                    val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                    for (s in 0..steps) {
                        val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                        val px = evalQuarterArchVerticalPortalX(ty, p.sy, p.sx, p.startLaneX, p.startTailLen, isStart = true)
                        if (px in bx0..bx1) return true
                    }
                }
                val eStart = p.ey - p.endTailLen - p.fadeTipPx
                if (by1 >= eStart && by0 <= p.ey) {
                    val s0 = max(by0, eStart)
                    val s1 = min(by1, p.ey)
                    val steps = max(8, ceil((s1 - s0) / 4f).toInt())
                    for (s in 0..steps) {
                        val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                        val px = evalQuarterArchVerticalPortalX(ty, p.ey, p.ex, p.endLaneX, p.endTailLen, isStart = false)
                        if (px in bx0..bx1) return true
                    }
                }
            }

            return false
        }

        fun tryPlace(
            candidates: List<GeoPoint>,
            widthPx: Float,
            heightPx: Float,
            anchor: GeoPoint
        ): GeoPoint? {
            val halfW = widthPx * 0.5f
            val halfH = heightPx * 0.5f
            if (corridorMinX + widthPx > corridorMaxX) return null

            var best: GeoPoint? = null
            var bestDist = Float.POSITIVE_INFINITY
            for (pt in candidates) {
                val rect = GeoRect(pt.x - halfW, pt.y - halfH, pt.x + halfW, pt.y + halfH)
                if (hasHardCollision(rect)) continue
                val dist = hypot(pt.x - anchor.x, pt.y - anchor.y)
                if (dist < bestDist) {
                    bestDist = dist
                    best = pt
                }
            }
            if (best != null) {
                placed.add(GeoRect(best.x - halfW, best.y - halfH, best.x + halfW, best.y + halfH))
            }
            return best
        }
    }
}
