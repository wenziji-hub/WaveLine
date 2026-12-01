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
    val beakX: Float,
    val beakY: Float,
    val nodeX: Float,
    val nodeY: Float,
    val bendFrac: Float = 0.5f
) {
    constructor(x: Float, yTop: Float, yBottom: Float) : this(
        beakX = x,
        beakY = yTop,
        nodeX = x,
        nodeY = yBottom,
        bendFrac = 0.5f
    )

    val x: Float get() = (beakX + nodeX) * 0.5f
    val yTop: Float get() = min(beakY, nodeY)
    val yBottom: Float get() = max(beakY, nodeY)
}

data class HorizontalFilamentObstacle(
    val y: Float,
    val xLeft: Float,
    val xRight: Float
)

/**
 * Resolved regular horizontal Star Bridge with pure silky celestial rainbow-arch geometry,
 * localized magnetic ribbon-coupling ("上下贴合") where same-side sky arches come too close,
 * OR automatic demotion to smooth mountain-wave track-hugging flow when sky crossings occur.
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
    val hasTopologicalCrossing: Boolean = false,
    val isDemotedToTrack: Boolean = false,
    val demotedTrackLane: Int = 0,
    val demotionScore: Float = 0f,
    val coupledStarYs: FloatArray? = null,
    val hasCoupledRibbon: Boolean = false,
    val isOverflowFolded: Boolean = false
) {
    val minY: Float = run {
        var lo = min(sy, min(ey, crownY))
        coupledStarYs?.forEach { if (it < lo) lo = it }
        lo
    }
    val maxY: Float = run {
        var hi = max(sy, max(ey, crownY))
        coupledStarYs?.forEach { if (it > hi) hi = it }
        hi
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResolvedHorizontalBridge) return false
        return arc == other.arc && sx == other.sx && sy == other.sy && ex == other.ex && ey == other.ey &&
            side == other.side && tier == other.tier && archHeightPx == other.archHeightPx &&
            shoulderPx == other.shoulderPx && crownY == other.crownY &&
            hasTopologicalCrossing == other.hasTopologicalCrossing &&
            isDemotedToTrack == other.isDemotedToTrack &&
            demotedTrackLane == other.demotedTrackLane &&
            demotionScore == other.demotionScore &&
            hasCoupledRibbon == other.hasCoupledRibbon &&
            isOverflowFolded == other.isOverflowFolded &&
            ((coupledStarYs == null && other.coupledStarYs == null) ||
                (coupledStarYs != null && other.coupledStarYs != null && coupledStarYs.contentEquals(other.coupledStarYs)))
    }

    override fun hashCode(): Int {
        var result = arc.hashCode()
        result = 31 * result + sx.hashCode()
        result = 31 * result + ex.hashCode()
        result = 31 * result + crownY.hashCode()
        result = 31 * result + isDemotedToTrack.hashCode()
        result = 31 * result + hasCoupledRibbon.hashCode()
        result = 31 * result + isOverflowFolded.hashCode()
        result = 31 * result + (coupledStarYs?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * Resolved regular vertical Star Bridge arching cleanly into the left cosmic sky,
 * with localized magnetic ribbon-coupling where sky arches approach closely,
 * OR automatic demotion to smooth vertical wave-hugging flow on sky crossing.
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
    val hasTopologicalCrossing: Boolean = false,
    val isDemotedToTrack: Boolean = false,
    val demotedTrackLane: Int = 0,
    val demotionScore: Float = 0f,
    val coupledStarXs: FloatArray? = null,
    val hasCoupledRibbon: Boolean = false,
    val isOverflowFolded: Boolean = false
) {
    val minX: Float = run {
        var lo = min(sx, min(ex, crownX))
        coupledStarXs?.forEach { if (it < lo) lo = it }
        lo
    }
    val maxX: Float = run {
        var hi = max(sx, max(ex, crownX))
        coupledStarXs?.forEach { if (it > hi) hi = it }
        hi
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ResolvedVerticalBridge) return false
        return arc == other.arc && sy == other.sy && sx == other.sx && ey == other.ey && ex == other.ex &&
            tier == other.tier && archWidthPx == other.archWidthPx &&
            shoulderPx == other.shoulderPx && crownX == other.crownX &&
            hasTopologicalCrossing == other.hasTopologicalCrossing &&
            isDemotedToTrack == other.isDemotedToTrack &&
            demotedTrackLane == other.demotedTrackLane &&
            demotionScore == other.demotionScore &&
            hasCoupledRibbon == other.hasCoupledRibbon &&
            isOverflowFolded == other.isOverflowFolded &&
            ((coupledStarXs == null && other.coupledStarXs == null) ||
                (coupledStarXs != null && other.coupledStarXs != null && coupledStarXs.contentEquals(other.coupledStarXs)))
    }

    override fun hashCode(): Int {
        var result = arc.hashCode()
        result = 31 * result + sy.hashCode()
        result = 31 * result + ey.hashCode()
        result = 31 * result + crownX.hashCode()
        result = 31 * result + isDemotedToTrack.hashCode()
        result = 31 * result + hasCoupledRibbon.hashCode()
        result = 31 * result + isOverflowFolded.hashCode()
        result = 31 * result + (coupledStarXs?.contentHashCode() ?: 0)
        return result
    }
}

/**
 * Anchor snapshot for zero-drift vertical zooming across dynamic non-linear column heights.
 */
data class VerticalZoomAnchor(
    val segmentIndex: Int, // -1 = before first column, 0..last-1 = between col[i] & col[i+1], last = after last column
    val fraction: Float,
    val unscaledDeltaPx: Float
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
    val focusedLaneY: Float,
    val startFadeTipPx: Float = fadeTipPx,
    val endFadeTipPx: Float = fadeTipPx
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
    val focusedLaneX: Float,
    val startFadeTipPx: Float = fadeTipPx,
    val endFadeTipPx: Float = fadeTipPx
)

data class VerticalFlowResolution(
    val columnYs: List<Float>,
    val dayHeaderYs: Map<Int, Float>,
    val contentBottomY: Float
)

enum class ZoomAdaptiveSpanState {
    /** Projected span is too short (< minBridgeSpanPx & crowded or < lonelyMinSpanPx) -> whisper-thin micro-band on spine. */
    FOLDED_SHORT,
    /** Projected span is inside the golden display window (or uncrowded lonely bridge) -> active Star Bridge. */
    ACTIVE_BRIDGE,
    /** Projected span is wider than viewport window (> maxBridgeSpanPx) or encloses viewport -> completely hidden (zero portal hooks). */
    HIDDEN_WIDE
}

data class ZoomAdaptiveBridgeFilterConfig(
    val minBridgeSpanPx: Float,
    val maxBridgeSpanPx: Float,
    val hysteresisRatio: Float = 0.10f,
    val lonelyMinSpanPx: Float = 0f,
    val viewportStartPx: Float? = null,
    val viewportEndPx: Float? = null,
    val viewportEnclosurePadPx: Float = 0f,
    val viewportEnclosureSpanRatio: Float = 0.66f
)

data class ZoomAdaptiveHorizontalResult(
    val resolvedBridges: List<ResolvedHorizontalBridge>,
    val foldedShortArcs: List<WaveSpanArcLayout>,
    val hiddenWideArcs: List<WaveSpanArcLayout>,
    val spanStates: Map<Long, ZoomAdaptiveSpanState>
)

data class ZoomAdaptiveVerticalResult(
    val resolvedBridges: List<ResolvedVerticalBridge>,
    val foldedShortArcs: List<WaveSpanArcLayout>,
    val hiddenWideArcs: List<WaveSpanArcLayout>,
    val spanStates: Map<Long, ZoomAdaptiveSpanState>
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

    const val DOME_CROWN_RATIO = 0.12f // Base shelf = 0.88 * H, gentle single peak = 1.00 * H at midpoint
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

        // Track cumulative, local overlap & containment density so bridges balance symmetrically
        // across UPPER & LOWER skies AND respect the Max-2-Inner-Contained-Layers ceiling!
        var upperCount = 0
        var lowerCount = 0
        val upperAssigned = mutableListOf<Int>()
        val lowerAssigned = mutableListOf<Int>()

        fun localOverlapCount(idx: Int, existing: List<Int>): Int {
            val a = regularSpans[idx]
            var count = 0
            for (o in existing) {
                val b = regularSpans[o]
                if (b.startXDp < a.endXDp - ENDPOINT_EPS && a.startXDp < b.endXDp - ENDPOINT_EPS) {
                    count++
                }
            }
            return count
        }

        fun containsInterval(outerIdx: Int, innerIdx: Int): Boolean {
            if (outerIdx == innerIdx) return false
            val o = regularSpans[outerIdx]
            val inn = regularSpans[innerIdx]
            if (inn.startXDp < o.startXDp - ENDPOINT_EPS || inn.endXDp > o.endXDp + ENDPOINT_EPS) return false
            val inSpan = inn.endXDp - inn.startXDp
            val outSpan = o.endXDp - o.startXDp
            return inSpan < outSpan - ENDPOINT_EPS || (inSpan <= outSpan + ENDPOINT_EPS && innerIdx > outerIdx)
        }

        // Estimates containment overflow penalty if [idx] joins [existing] on a sky side:
        // strongly discourages placing a 3rd+ inner bridge inside an already-full outer umbrella!
        fun containmentOverflowPenalty(idx: Int, existing: List<Int>): Int {
            var penalty = 0
            var ownInnerCount = 0
            for (o in existing) {
                if (containsInterval(idx, o)) {
                    ownInnerCount++
                } else if (containsInterval(o, idx)) {
                    // How many bridges are ALREADY inside umbrella `o` on this side?
                    var currentInnersOfO = 0
                    for (other in existing) {
                        if (other != o && containsInterval(o, other)) currentInnersOfO++
                    }
                    if (currentInnersOfO >= 2) {
                        penalty += 150 + (currentInnersOfO - 2) * 90
                    } else if (currentInnersOfO == 1) {
                        penalty += 24
                    }
                }
            }
            if (ownInnerCount > 2) {
                penalty += (ownInnerCount - 2) * 140
            }
            return penalty
        }

        // Process larger components first (and longer spans first) so balanced umbrellas anchor both skies early
        val compStarts = (0 until n).sortedByDescending { regularSpans[it].endXDp - regularSpans[it].startXDp }

        for (start in compStarts) {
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
                // Evaluate both valid 0-crossing orientations balancing containment cap, local congestion & preferences:
                // Option A: color 0 -> UPPER, color 1 -> LOWER
                // Option B: color 0 -> LOWER, color 1 -> UPPER
                var costA = 0
                var costB = 0
                var aUpper = 0
                var aLower = 0
                val simUpperA = upperAssigned.toMutableList()
                val simLowerA = lowerAssigned.toMutableList()
                val simUpperB = upperAssigned.toMutableList()
                val simLowerB = lowerAssigned.toMutableList()
                for (u in comp) {
                    val isZero = (color[u] ?: 0) == 0
                    val ovUA = localOverlapCount(u, simUpperA)
                    val ovLA = localOverlapCount(u, simLowerA)
                    val ovUB = localOverlapCount(u, simUpperB)
                    val ovLB = localOverlapCount(u, simLowerB)
                    val congUA = ovUA * 14 + (ovUA - 1).coerceAtLeast(0) * 32 + containmentOverflowPenalty(u, simUpperA)
                    val congLA = ovLA * 14 + (ovLA - 1).coerceAtLeast(0) * 32 + containmentOverflowPenalty(u, simLowerA)
                    val congUB = ovUB * 14 + (ovUB - 1).coerceAtLeast(0) * 32 + containmentOverflowPenalty(u, simUpperB)
                    val congLB = ovLB * 14 + (ovLB - 1).coerceAtLeast(0) * 32 + containmentOverflowPenalty(u, simLowerB)
                    if (isZero) {
                        aUpper++
                        costA += congUA + (if (prefSign[u] > 0) prefSign[u] * 4 else 0)
                        costB += congLB + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0)
                        simUpperA.add(u)
                        simLowerB.add(u)
                    } else {
                        aLower++
                        costA += congLA + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0)
                        costB += congUB + (if (prefSign[u] > 0) prefSign[u] * 4 else 0)
                        simLowerA.add(u)
                        simUpperB.add(u)
                    }
                }
                // Balance total upper vs lower visual density
                val imbalanceA = abs((upperCount + aUpper) - (lowerCount + aLower))
                val imbalanceB = abs((upperCount + aLower) - (lowerCount + aUpper))
                costA += imbalanceA * 3
                costB += imbalanceB * 3

                val useOptionA = costA <= costB
                for (u in comp) {
                    val side = if ((color[u] == 0) == useOptionA) BridgeSide.UPPER else BridgeSide.LOWER
                    assignedSide[u] = side
                    if (side == BridgeSide.UPPER) {
                        upperCount++
                        upperAssigned.add(u)
                    } else {
                        lowerCount++
                        lowerAssigned.add(u)
                    }
                }
            } else {
                // Non-bipartite (odd cycle like K3): greedy degree-ordered min-crossing + containment-aware balance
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
                    val ovU = localOverlapCount(u, upperAssigned)
                    val ovL = localOverlapCount(u, lowerAssigned)
                    val costUpper = crossUpper * 200 + ovU * 14 + containmentOverflowPenalty(u, upperAssigned) +
                        (if (prefSign[u] > 0) prefSign[u] * 4 else 0) + upperCount
                    val costLower = crossLower * 200 + ovL * 14 + containmentOverflowPenalty(u, lowerAssigned) +
                        (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0) + lowerCount
                    val side = if (costUpper <= costLower) BridgeSide.UPPER else BridgeSide.LOWER
                    assignedSide[u] = side
                    if (side == BridgeSide.UPPER) {
                        upperCount++
                        upperAssigned.add(u)
                    } else {
                        lowerCount++
                        lowerAssigned.add(u)
                    }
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
                                lowerAssigned.remove(u)
                                upperAssigned.add(u)
                            } else {
                                lowerCount++
                                upperCount--
                                upperAssigned.remove(u)
                                lowerAssigned.add(u)
                            }
                            improved = true
                        }
                    }
                }
            }
        }

        // Post-pass singleton balance polish: non-interleaving (degree-0) bridges sitting inside an
        // overcrowded >2-inner umbrella migrate cleanly to the opposite sky if it strictly reduces crowding!
        for (pass in 0..2) {
            var movedAny = false
            for (u in (0 until n).sortedBy { regularSpans[it].endXDp - regularSpans[it].startXDp }) {
                if (crossingAdj[u].isNotEmpty()) continue
                val cur = assignedSide[u] ?: continue
                val curList = if (cur == BridgeSide.UPPER) upperAssigned else lowerAssigned
                val oppList = if (cur == BridgeSide.UPPER) lowerAssigned else upperAssigned
                val curWithout = curList.filter { it != u }
                val curPen = containmentOverflowPenalty(u, curWithout) + localOverlapCount(u, curWithout) * 14
                val oppPen = containmentOverflowPenalty(u, oppList) + localOverlapCount(u, oppList) * 14
                val prefPenaltyCur = if ((cur == BridgeSide.UPPER && prefSign[u] > 0) || (cur == BridgeSide.LOWER && prefSign[u] < 0)) abs(prefSign[u]) * 4 else 0
                val prefPenaltyOpp = if ((cur == BridgeSide.UPPER && prefSign[u] < 0) || (cur == BridgeSide.LOWER && prefSign[u] > 0)) abs(prefSign[u]) * 4 else 0
                if (oppPen + prefPenaltyOpp + 28 < curPen + prefPenaltyCur) {
                    val opp = if (cur == BridgeSide.UPPER) BridgeSide.LOWER else BridgeSide.UPPER
                    assignedSide[u] = opp
                    if (opp == BridgeSide.UPPER) {
                        lowerAssigned.remove(u)
                        upperAssigned.add(u)
                        lowerCount--
                        upperCount++
                    } else {
                        upperAssigned.remove(u)
                        lowerAssigned.add(u)
                        upperCount--
                        lowerCount++
                    }
                    movedAny = true
                }
            }
            if (!movedAny) break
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
     * Pure silky celestial rainbow-arch envelope in [0, 1]:
     * sin(PI * t) rises gracefully from 0 at start, curves continuously through ONE organic summit
     * at midpoint (t = 0.5), and glides symmetrically back to 0 at end — ZERO flat tops or vertical walls!
     */
    fun evalRainbowArchEnvelope(
        pos: Float,
        start: Float,
        end: Float
    ): Float {
        val span = end - start
        if (span <= 0.5f || pos <= start || pos >= end) return 0f
        val t = ((pos - start) / span).coerceIn(0f, 1f)
        return sin(PI * t).toFloat()
    }

    /**
     * Backward-compatible alias delegating to the pure silky rainbow-arch envelope.
     */
    fun evalDomeEnvelope(
        pos: Float,
        start: Float,
        end: Float,
        shoulderPx: Float
    ): Float = evalRainbowArchEnvelope(pos, start, end)

    /**
     * Aligns active Star Bridge lit progress pixel-accurately to the live NOW beacon coordinate
     * (works identically across PEAK_TROUGH uniform spacing and PROPORTIONAL time spacing!).
     */
    fun computeAlignedProgressPos(
        startPos: Float,
        endPos: Float,
        nowPos: Float
    ): Float {
        val lo = min(startPos, endPos)
        val hi = max(startPos, endPos)
        return nowPos.coerceIn(lo, hi)
    }

    /**
     * Captures the unscaled world horizontal offset under viewport pixel [anchorViewportPx]
     * so zooming stretches/compresses symmetrically left & right while keeping that exact spot stationary.
     */
    fun captureHorizontalAnchorWorldPx(
        scrollPx: Float,
        anchorViewportPx: Float,
        startOffsetPx: Float,
        zoom: Float
    ): Float {
        val safeZoom = zoom.coerceAtLeast(0.05f)
        return (scrollPx + anchorViewportPx - startOffsetPx) / safeZoom
    }

    /**
     * Computes the exact new horizontal scroll position that keeps [anchorWorldPx] pinned at [anchorViewportPx].
     */
    fun computeAnchoredHorizontalScrollPx(
        anchorWorldPx: Float,
        anchorViewportPx: Float,
        startOffsetPx: Float,
        newZoom: Float
    ): Float = startOffsetPx + anchorWorldPx * newZoom - anchorViewportPx

    /**
     * Captures a vertical timeline focal anchor relative to resolved [columnYsPx], so even with
     * non-linear card-height collision pushing, zooming keeps the exact focused card/gap pinned in place.
     */
    fun captureVerticalZoomAnchor(
        scrollPx: Float,
        anchorViewportPx: Float,
        columnYsPx: List<Float>,
        zoom: Float
    ): VerticalZoomAnchor {
        val safeZoom = zoom.coerceAtLeast(0.05f)
        val canvasY = scrollPx + anchorViewportPx
        if (columnYsPx.isEmpty()) {
            return VerticalZoomAnchor(-1, 0f, canvasY / safeZoom)
        }
        val first = columnYsPx.first()
        if (canvasY <= first || columnYsPx.size == 1) {
            return VerticalZoomAnchor(-1, 0f, (canvasY - first) / safeZoom)
        }
        val lastIdx = columnYsPx.lastIndex
        val last = columnYsPx[lastIdx]
        if (canvasY >= last) {
            return VerticalZoomAnchor(lastIdx, 0f, (canvasY - last) / safeZoom)
        }
        var lo = 0
        var hi = lastIdx
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (columnYsPx[mid] <= canvasY) lo = mid else hi = mid
        }
        val span = (columnYsPx[lo + 1] - columnYsPx[lo]).coerceAtLeast(1f)
        val frac = ((canvasY - columnYsPx[lo]) / span).coerceIn(0f, 1f)
        return VerticalZoomAnchor(lo, frac, 0f)
    }

    /**
     * Computes the exact new vertical scroll offset keeping [anchor] pinned at [anchorViewportPx].
     */
    fun computeAnchoredVerticalScrollPx(
        anchor: VerticalZoomAnchor,
        anchorViewportPx: Float,
        columnYsPx: List<Float>,
        newZoom: Float
    ): Float {
        if (columnYsPx.isEmpty()) {
            return anchor.unscaledDeltaPx * newZoom - anchorViewportPx
        }
        val canvasY = when {
            anchor.segmentIndex < 0 -> columnYsPx.first() + anchor.unscaledDeltaPx * newZoom
            anchor.segmentIndex >= columnYsPx.lastIndex -> columnYsPx.last() + anchor.unscaledDeltaPx * newZoom
            else -> {
                val y0 = columnYsPx[anchor.segmentIndex]
                val y1 = columnYsPx[anchor.segmentIndex + 1]
                y0 + (y1 - y0) * anchor.fraction
            }
        }
        return canvasY - anchorViewportPx
    }

    private fun smootherstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0 + 1e-4f) return if (x >= edge1) 1f else 0f
        val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return u * u * u * (u * (u * 6f - 15f) + 10f)
    }

    private fun sampleUniformProfile(samples: FloatArray, t: Float): Float {
        val last = samples.lastIndex
        if (last <= 0) return samples.firstOrNull() ?: 0f
        val clamped = t.coerceIn(0f, 1f)
        val scaled = clamped * last
        val idx = scaled.toInt().coerceIn(0, last - 1)
        val frac = scaled - idx
        return samples[idx] + (samples[idx + 1] - samples[idx]) * frac
    }

    private data class RawSkyCurve(
        val start: Float,
        val end: Float,
        val startBase: Float,
        val endBase: Float,
        val crownCoord: Float,
        val tier: Int = 0
    )

    private data class NodeClearanceZone(
        val axisPos: Float,
        val halfAxis: Float,
        val minClearAltitude: Float
    )

    private data class CoupledProfileResult(
        val samples: FloatArray?,
        val hasCoupledRibbon: Boolean
    )

    /**
     * C2-smooth cubic polynomial maximum of [a] and [b] with tangent fillet radius [k].
     * - When |a - b| >= k: returns EXACT max(a, b) with zero distortion.
     * - When |a - b| < k: blends smoothly with continuous 1st & 2nd derivatives (zero kinks, zero S-bend).
     */
    private fun smoothMax(a: Float, b: Float, k: Float): Float {
        if (k <= 0.001f) return max(a, b)
        val h = (k - abs(a - b)).coerceAtLeast(0f) / k
        return max(a, b) + h * h * h * k * (1f / 6f)
    }

    /**
     * Computes crossing-free monotonic inflection fractions in [0.40, 0.60] for bent card guide tethers
     * on one deck so adjacent shifted cards form a clean parallel ribbon bus with ZERO tether crossings!
     *
     * Mathematical property for P0=(beakX,0), P1=(beakX,f), P2=(nodeX,f), P3=(nodeX,1):
     * - When a contiguous run shifts rightward (beakX > nodeX): strictly INCREASING f left-to-right
     *   maximizes horizontal separation and prevents inner/outer cubic S-curves from ever crossing!
     * - When a contiguous run shifts leftward (beakX < nodeX): strictly DECREASING f left-to-right
     *   maximizes horizontal separation symmetrically!
     */
    fun computeStaggeredTetherBendFracs(
        beakXs: List<Float>,
        nodeXs: List<Float>,
        bentThresholdPx: Float
    ): List<Float> {
        val n = min(beakXs.size, nodeXs.size)
        if (n == 0) return emptyList()
        val result = FloatArray(n) { 0.50f }
        var i = 0
        while (i < n) {
            val dx = beakXs[i] - nodeXs[i]
            if (abs(dx) <= bentThresholdPx) {
                i++
                continue
            }
            val dir = if (dx > 0f) 1 else -1
            var j = i + 1
            while (j < n) {
                val dxJ = beakXs[j] - nodeXs[j]
                if (abs(dxJ) > bentThresholdPx && (if (dxJ > 0f) 1 else -1) == dir) {
                    j++
                } else {
                    break
                }
            }
            val runLen = j - i
            val prevWasBent = i > 0 && abs(beakXs[i - 1] - nodeXs[i - 1]) > bentThresholdPx
            val prevFrac = if (prevWasBent) result[i - 1] else Float.NaN
            if (runLen >= 2) {
                var lo = if (runLen == 2) 0.41f else 0.40f
                var hi = if (runLen == 2) 0.59f else 0.60f
                // Differentiate seam between opposite-direction bent runs while preserving strict monotonicity!
                if (prevWasBent) {
                    if (dir > 0 && abs(lo - prevFrac) < 0.06f) {
                        lo = (prevFrac + 0.065f).coerceAtMost(0.48f)
                        hi = 0.60f
                    } else if (dir < 0 && abs(hi - prevFrac) < 0.06f) {
                        hi = (prevFrac - 0.065f).coerceAtLeast(0.52f)
                        lo = 0.40f
                    }
                }
                for (k in 0 until runLen) {
                    val frac = k.toFloat() / (runLen - 1).toFloat()
                    result[i + k] = if (dir > 0) {
                        lo + (hi - lo) * frac
                    } else {
                        hi - (hi - lo) * frac
                    }
                }
            } else {
                val nextWasBent = i + 1 < n && abs(beakXs[i + 1] - nodeXs[i + 1]) > bentThresholdPx
                result[i] = when {
                    prevWasBent && abs(0.50f - prevFrac) < 0.06f -> if (prevFrac <= 0.50f) 0.57f else 0.43f
                    prevWasBent -> 0.50f
                    nextWasBent -> 0.50f
                    else -> 0.50f
                }
            }
            i = j
        }
        return result.toList()
    }

    /**
     * Picks the cleaner pole sign (-1f = upper, +1f = lower) for a long-span portal anchored
     * at a simultaneous capsule, evaluating ACTUAL geometric clearance against regular Star Bridges
     * over the immediate departure corridor [anchorX, anchorX +/- probeTailPx] (never naive bridge count!).
     */
    fun pickOptimalLongPortalPoleSign(
        anchorX: Float,
        isStart: Boolean,
        probeTailPx: Float,
        regularBridges: List<ResolvedHorizontalBridge>,
        horizonArchFactor: Float,
        defaultUpper: Boolean = true,
        anchorBaseY: Float = Float.NaN,
        poleOffsetPx: Float = 0f,
        regularLaneStepPx: Float = 0f,
        evalWaveY: ((Float) -> Float)? = null
    ): Float {
        val x0 = if (isStart) anchorX else anchorX - probeTailPx
        val x1 = if (isStart) anchorX + probeTailPx else anchorX

        // If full geometric wave evaluator is supplied, measure true minimum bridge clearance & trap risk!
        if (evalWaveY != null && !anchorBaseY.isNaN() && poleOffsetPx > 0.5f) {
            fun evaluateSideRisk(sign: Float): Float {
                val targetSide = if (sign < 0f) BridgeSide.UPPER else BridgeSide.LOWER
                val poleY = anchorBaseY + sign * poleOffsetPx
                var risk = 0f
                val samples = 10
                for (b in regularBridges) {
                    val folded = if (horizonArchFactor > 0.5f) b.isOverflowFolded else b.arc.isOverflowFolded
                    if (folded) continue
                    if (b.ex <= x0 + 2f || b.sx >= x1 - 2f) continue
                    if (horizonArchFactor >= 0.5f && !b.isDemotedToTrack && b.side != targetSide) continue
                    val sharesPin = (abs(b.sx - anchorX) < 4f && abs(b.sy - poleY) < 6f) ||
                        (abs(b.ex - anchorX) < 4f && abs(b.ey - poleY) < 6f)
                    if (sharesPin) {
                        risk += 18f
                        continue
                    }
                    val o0 = max(x0, b.sx)
                    val o1 = min(x1, b.ex)
                    if (o1 <= o0) continue
                    var minClear = Float.POSITIVE_INFINITY
                    var trapsPole = false
                    for (s in 0..samples) {
                        val tx = o0 + (o1 - o0) * (s.toFloat() / samples)
                        val ry = evalHorizontalBridgeY(b, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                        val wy = evalWaveY(tx)
                        // Distance from pole outward toward the bridge on this side
                        val bridgeAlt = sign * (ry - wy)
                        val poleAlt = poleOffsetPx
                        val clear = bridgeAlt - poleAlt
                        if (clear < minClear) minClear = clear
                        // Bridge descends across pole altitude (pinching the pocket shut!) -> severe trap risk!
                        if (bridgeAlt in -2f..(poleAlt + 5f)) {
                            trapsPole = true
                        }
                    }
                    risk += when {
                        trapsPole -> 240f
                        minClear < 6f -> 140f
                        minClear < 14f -> 65f
                        minClear < 24f -> 25f
                        else -> 8f
                    }
                }
                // In wavy mode, reward launching outward away from the wave slope
                if (horizonArchFactor < 0.5f) {
                    val probeMidX = if (isStart) anchorX + probeTailPx * 0.5f else anchorX - probeTailPx * 0.5f
                    val waveDelta = evalWaveY(probeMidX) - anchorBaseY
                    if (sign * waveDelta > 2f) {
                        // Wave moves INTO this side -> penalize!
                        risk += 95f
                    }
                }
                return risk
            }
            val upperRisk = evaluateSideRisk(-1f)
            val lowerRisk = evaluateSideRisk(1f)
            return when {
                upperRisk + 1f < lowerRisk -> -1f
                lowerRisk + 1f < upperRisk -> 1f
                else -> if (defaultUpper) -1f else 1f
            }
        }

        if (horizonArchFactor < 0.35f) return if (defaultUpper) -1f else 1f
        var upperLoad = 0f
        var lowerLoad = 0f
        for (b in regularBridges) {
            if (b.isDemotedToTrack || b.isOverflowFolded) continue
            if (b.ex <= x0 + 2f || b.sx >= x1 - 2f) continue
            // Weight low/descending nearby bridges much heavier than towering outer umbrellas!
            val distToEnd = if (isStart) (b.ex - anchorX) else (anchorX - b.sx)
            val weight = when {
                distToEnd in 1f..(probeTailPx * 1.4f) -> 4.0f
                b.tier == 0 -> 2.0f
                else -> 0.8f
            }
            if (b.side == BridgeSide.UPPER) upperLoad += weight else lowerLoad += weight
        }
        return when {
            upperLoad + 0.1f < lowerLoad -> -1f
            lowerLoad + 0.1f < upperLoad -> 1f
            else -> if (defaultUpper) -1f else 1f
        }
    }

    /**
     * Solves organic, non-forced tangent ribbon lamination ("自然顺势上下贴合") AND smooth
     * intermediate node/capsule clearance bottom-up in fixed topological order for all surviving sky bridges.
     *
     * Key mathematical & aesthetic guarantees:
     * 1. Bottom-up fixed topological order (tier -> span -> crown): higher tiers laminate directly onto
     *    ALREADY-FINALIZED lower-tier profiles (including obstacle lift & unimodal smoothing) -> ZERO crossings
     *    across 2-tier and 3-tier stacks even on extreme 10:1 nested or asymmetric endpoints!
     * 2. Inner arch stays 100% pure & undented — NEVER dropped or pulled downward by outer ceiling clamps!
     * 3. Outer arch rides flush along the inner arch's top edge (5.0dp pitch) ONLY where curves crowd,
     *    then lifts off seamlessly along a C2 cubic smoothMax tangent fillet (6.0dp) into its pure rainbow.
     * 4. Universal chord-relative unimodal guard eliminates double-humps for BOTH level AND asymmetric
     *    (PEAK-to-TROUGH / twin-pole) endpoints!
     */
    private fun solveCoupledSkyProfiles(
        curves: List<RawSkyCurve>,
        sideSign: Float,
        centerCoord: Float,
        maxSkyAltitudePx: Float,
        clearanceZones: List<NodeClearanceZone>,
        safeDensity: Float
    ): List<CoupledProfileResult> {
        val n = curves.size
        if (n == 0) return emptyList()

        val ribbonPitchPx = 5.0f * safeDensity
        val minCompressedPitchPx = 3.6f * safeDensity
        val filletRadiusPx = 6.0f * safeDensity
        val obsFilletPx = 7.5f * safeDensity
        val parallelCrownSnapMaxGapPx = 8.0f * safeDensity
        val pinSpreadLenPx = 28.0f * safeDensity
        val detachLenBasePx = 28.0f * safeDensity
        val sharedEps = 3.0f * safeDensity

        val startShared = BooleanArray(n) { i ->
            val s = curves[i].start
            (0 until n).any { j -> j != i && (abs(curves[j].start - s) <= sharedEps || abs(curves[j].end - s) <= sharedEps) }
        }
        val endShared = BooleanArray(n) { i ->
            val e = curves[i].end
            (0 until n).any { j -> j != i && (abs(curves[j].start - e) <= sharedEps || abs(curves[j].end - e) <= sharedEps) }
        }

        // Gentle global crown alignment ONLY when an outer arch stays tightly close (<= 8dp) to an inner
        // arch across their ENTIRE shared overlap -> pure convex parallel twin rainbow, zero S-bend!
        val effectiveCrowns = FloatArray(n) { i -> curves[i].crownCoord }
        fun evalCurveAlt(idx: Int, pos: Float, crown: Float): Float {
            val c = curves[idx]
            val span = (c.end - c.start).coerceAtLeast(1f)
            val t = ((pos - c.start) / span).coerceIn(0f, 1f)
            val anchor = c.startBase + (c.endBase - c.startBase) * t
            val coord = anchor + (crown - anchor) * evalRainbowArchEnvelope(pos, c.start, c.end)
            return sideSign * (coord - centerCoord)
        }

        val topoOrder = (0 until n).sortedWith(
            compareBy<Int>(
                { curves[it].tier },
                { curves[it].end - curves[it].start },
                { sideSign * (curves[it].crownCoord - centerCoord) },
                { it }
            )
        )
        if (n >= 2) {
            for (oi in 1 until n) {
                val outerIdx = topoOrder[oi]
                val cOut = curves[outerIdx]
                var bestInnerIdx = -1
                var bestMinSpanGap = Float.POSITIVE_INFINITY
                for (oj in 0 until oi) {
                    val innerIdx = topoOrder[oj]
                    val cIn = curves[innerIdx]
                    val o0 = max(cIn.start, cOut.start)
                    val o1 = min(cIn.end, cOut.end)
                    if (o1 - o0 <= 12f * safeDensity) continue
                    val overlapCoverage = (o1 - o0) / (cOut.end - cOut.start).coerceAtLeast(1f)
                    if (overlapCoverage < 0.72f) continue
                    var maxOverlapGap = 0f
                    for (s in 1..9) {
                        val tx = o0 + (o1 - o0) * (s / 10f)
                        val gap = evalCurveAlt(outerIdx, tx, effectiveCrowns[outerIdx]) -
                            evalCurveAlt(innerIdx, tx, effectiveCrowns[innerIdx])
                        if (gap > maxOverlapGap) maxOverlapGap = gap
                    }
                    if (maxOverlapGap in (ribbonPitchPx + 0.25f * safeDensity)..parallelCrownSnapMaxGapPx &&
                        maxOverlapGap < bestMinSpanGap
                    ) {
                        bestMinSpanGap = maxOverlapGap
                        bestInnerIdx = innerIdx
                    }
                }
                if (bestInnerIdx >= 0) {
                    val trimAlt = (bestMinSpanGap - ribbonPitchPx).coerceIn(0f, 2.8f * safeDensity)
                    effectiveCrowns[outerIdx] -= sideSign * trimAlt
                }
            }
        }

        // Pre-filter ONLY intermediate node/capsule zones that an individual curve actually intrudes into!
        val intrudingZones = Array(n) { i ->
            val c = curves[i]
            val span = (c.end - c.start).coerceAtLeast(1f)
            val endGuard = min(14f * safeDensity, span * 0.14f)
            clearanceZones.filter { z ->
                z.axisPos > c.start + endGuard && z.axisPos < c.end - endGuard &&
                    evalCurveAlt(i, z.axisPos, effectiveCrowns[i]) < z.minClearAltitude - 0.25f * safeDensity
            }
        }

        fun evalBaseAltWithObstacleClearance(idx: Int, pos: Float, tierCeilingAlt: Float): Float {
            val c = curves[idx]
            val span = (c.end - c.start).coerceAtLeast(1f)
            val t = ((pos - c.start) / span).coerceIn(0f, 1f)
            val anchor = c.startBase + (c.endBase - c.startBase) * t
            val coord = anchor + (effectiveCrowns[idx] - anchor) * evalRainbowArchEnvelope(pos, c.start, c.end)
            var alt = sideSign * (coord - centerCoord)
            val zones = intrudingZones[idx]
            if (zones.isNotEmpty()) {
                val endTaperLen = min(22f * safeDensity, span * 0.20f).coerceAtLeast(4f * safeDensity)
                val endBlend = min(smootherstep(0f, endTaperLen, pos - c.start), smootherstep(0f, endTaperLen, c.end - pos))
                if (endBlend > 0.001f) {
                    var obsReq = Float.NEGATIVE_INFINITY
                    for (z in zones) {
                        val radius = max(z.halfAxis * 3.2f, 34f * safeDensity)
                        val dist = abs(pos - z.axisPos)
                        if (dist < radius) {
                            val u = 1f - dist / radius
                            // C2-smooth raised cosine bell peaking smoothly over the capsule jewel
                            val bell = 0.5f - 0.5f * kotlin.math.cos(PI * u).toFloat()
                            val target = alt + (z.minClearAltitude - alt).coerceAtLeast(0f) * bell * endBlend
                            if (target > obsReq) obsReq = target
                        }
                    }
                    if (obsReq > alt) {
                        val obsCap = max(tierCeilingAlt, alt)
                        alt = smoothMax(alt, min(obsReq, obsCap), obsFilletPx * endBlend)
                            .coerceAtMost(obsCap)
                    }
                }
            }
            return alt
        }

        fun evalAttachAt(idx: Int, pos: Float): Float {
            val c = curves[idx]
            val span = (c.end - c.start).coerceAtLeast(1f)
            val detachLen = min(detachLenBasePx, span * 0.28f).coerceAtLeast(6f * safeDensity)
            val sAtt = if (startShared[idx]) 1f else smootherstep(0f, detachLen, pos - c.start)
            val eAtt = if (endShared[idx]) 1f else smootherstep(0f, detachLen, c.end - pos)
            return min(sAtt, eAtt)
        }

        val solvedSamples = arrayOfNulls<FloatArray>(n)
        val coupledFlags = BooleanArray(n)

        fun evalFinalizedAlt(idx: Int, pos: Float): Float {
            val samples = solvedSamples[idx]
            if (samples != null && samples.size >= 2) {
                val c = curves[idx]
                val t = ((pos - c.start) / (c.end - c.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                return sideSign * (sampleUniformProfile(samples, t) - centerCoord)
            }
            return evalCurveAlt(idx, pos, effectiveCrowns[idx])
        }

        // Bottom-up topological solve: each arch laminates cleanly onto ALREADY-FINALIZED lower-tier curves!
        val tierHeadroomReservePx = 4.0f * safeDensity
        for (rank in 0 until n) {
            val i = topoOrder[rank]
            val c = curves[i]
            val span = c.end - c.start
            if (span <= 1f) continue

            val lowerOverlaps = ArrayList<Int>(rank)
            for (prevRank in 0 until rank) {
                val j = topoOrder[prevRank]
                if (curves[j].start < c.end - 0.5f && c.start < curves[j].end - 0.5f) {
                    lowerOverlaps.add(j)
                }
            }
            val crownTrimmed = abs(effectiveCrowns[i] - c.crownCoord) > 0.20f
            if (lowerOverlaps.isEmpty() && intrudingZones[i].isEmpty() && !crownTrimmed) {
                continue
            }

            // Reserve guaranteed headroom strictly above minCompressedPitchPx for any overlapping higher tiers
            // so even 3-tier asymmetric outer stacks NEVER breach maxSkyAltitudePx!
            var maxOverlappingTier = c.tier
            for (j in 0 until n) {
                if (curves[j].tier > maxOverlappingTier &&
                    curves[j].start < c.end - 0.5f &&
                    c.start < curves[j].end - 0.5f
                ) {
                    maxOverlappingTier = curves[j].tier
                }
            }
            val remAbove = (maxOverlappingTier - c.tier).coerceAtLeast(0)
            val tierCeilingAlt = (maxSkyAltitudePx - remAbove * tierHeadroomReservePx)
                .coerceAtLeast(min(maxSkyAltitudePx, 10f * safeDensity))

            val sampleCount = (span / (12f * safeDensity)).toInt().coerceIn(40, 88)
            val arr = FloatArray(sampleCount + 1)
            val preGuardAlts = FloatArray(sampleCount + 1)
            arr[0] = c.startBase
            arr[sampleCount] = c.endBase
            preGuardAlts[0] = sideSign * (c.startBase - centerCoord)
            preGuardAlts[sampleCount] = sideSign * (c.endBase - centerCoord)
            var maxDelta = 0f

            for (s in 1 until sampleCount) {
                val t = s.toFloat() / sampleCount
                val pos = c.start + span * t
                var alt = evalBaseAltWithObstacleClearance(i, pos, tierCeilingAlt)

                if (lowerOverlaps.isNotEmpty()) {
                    val attSelf = evalAttachAt(i, pos)
                    var maxFloorAlt = Float.NEGATIVE_INFINITY
                    for (j in lowerOverlaps) {
                        val cj = curves[j]
                        if (pos < cj.start - 0.05f || pos > cj.end + 0.05f) continue
                        val lowerAlt = evalFinalizedAlt(j, pos)
                        val pairAttach = min(evalAttachAt(j, pos), attSelf)
                        val distSharedStart = if (abs(cj.start - c.start) <= sharedEps) abs(pos - cj.start) else Float.POSITIVE_INFINITY
                        val distSharedEnd = if (abs(cj.end - c.end) <= sharedEps) abs(cj.end - pos) else Float.POSITIVE_INFINITY
                        val minSharedDist = min(distSharedStart, distSharedEnd)
                        val pinSpread = if (minSharedDist < pinSpreadLenPx) smootherstep(0f, pinSpreadLenPx, minSharedDist) else 1f

                        // Softly adapt pitch ONLY near sky ceiling without EVER denting inner arch!
                        val headroomPitch = (tierCeilingAlt - lowerAlt).coerceIn(minCompressedPitchPx, ribbonPitchPx)
                        val localPitch = headroomPitch * pinSpread * pairAttach
                        val localFillet = filletRadiusPx * pairAttach
                        val floorAlt = lowerAlt + localPitch
                        if (floorAlt > maxFloorAlt) maxFloorAlt = floorAlt
                        val lifted = smoothMax(alt, floorAlt, localFillet)

                        if (pairAttach > 0.25f && (lifted - lowerAlt) < ribbonPitchPx + 2.5f * safeDensity) {
                            coupledFlags[i] = true
                            coupledFlags[j] = true
                        }
                        alt = lifted
                    }
                    val capAlt = max(tierCeilingAlt, maxFloorAlt)
                    if (alt > capAlt) alt = capAlt
                }

                preGuardAlts[s] = alt
                val solved = centerCoord + sideSign * alt
                arr[s] = solved
                val anchor = c.startBase + (c.endBase - c.startBase) * t
                val rawOriginal = anchor + (c.crownCoord - anchor) * evalRainbowArchEnvelope(pos, c.start, c.end)
                val d = abs(solved - rawOriginal)
                if (d > maxDelta) maxDelta = d
            }

            // Universal chord-relative unimodal guard for coupled outer arches (level AND asymmetric endpoints!):
            // Enforces single-peak rise/descent relative to the start-to-end chord so peeling off a foot-side
            // inner arch NEVER creates a double-hump dip (and strictly lifts outward -> zero crossing risk!),
            // while clamping post-unimodal altitude to tierCeilingAlt <= maxSkyAltitudePx (preserving both
            // zero-crossing separation above preGuardAlts and unimodality since min(unimodal, linear) is unimodal!).
            val hasTrimOrShift = maxDelta > 0.20f
            if (hasTrimOrShift && c.tier > 0) {
                val anchors = FloatArray(sampleCount + 1) { s ->
                    c.startBase + (c.endBase - c.startBase) * (s.toFloat() / sampleCount)
                }
                val excess = FloatArray(sampleCount + 1) { s -> sideSign * (arr[s] - anchors[s]) }
                // Locate natural summit of raw chord-excess curve (clamped to middle 50% of span)
                var peakIdx = sampleCount / 2
                var maxRawExcess = Float.NEGATIVE_INFINITY
                val minPeakIdx = (sampleCount / 4).coerceAtLeast(1)
                val maxPeakIdx = ((sampleCount * 3) / 4).coerceAtMost(sampleCount - 1)
                for (s in minPeakIdx..maxPeakIdx) {
                    val t = s.toFloat() / sampleCount
                    val pos = c.start + span * t
                    val rawExc = sideSign * (effectiveCrowns[i] - anchors[s]) * evalRainbowArchEnvelope(pos, c.start, c.end)
                    if (rawExc > maxRawExcess) {
                        maxRawExcess = rawExc
                        peakIdx = s
                    }
                }
                var didClamp = false
                var runMax = excess[0]
                for (s in 1..peakIdx) {
                    if (excess[s] < runMax) {
                        excess[s] = runMax
                        didClamp = true
                    } else {
                        runMax = excess[s]
                    }
                }
                runMax = excess[sampleCount]
                for (s in sampleCount - 1 downTo peakIdx) {
                    if (excess[s] < runMax) {
                        excess[s] = runMax
                        didClamp = true
                    } else {
                        runMax = excess[s]
                    }
                }
                if (didClamp) {
                    val smoothed = excess.copyOf()
                    for (s in 1 until sampleCount) {
                        val blend = 0.22f * excess[s - 1] + 0.56f * excess[s] + 0.22f * excess[s + 1]
                        if (blend > smoothed[s]) smoothed[s] = blend
                    }
                    for (s in 1 until sampleCount) {
                        val candidateCoord = anchors[s] + sideSign * smoothed[s]
                        val ceilingAlt = max(tierCeilingAlt, preGuardAlts[s])
                        val candidateAlt = sideSign * (candidateCoord - centerCoord)
                        arr[s] = if (candidateAlt > ceilingAlt) {
                            centerCoord + sideSign * ceilingAlt
                        } else {
                            candidateCoord
                        }
                    }
                }
            }

            if (hasTrimOrShift) {
                solvedSamples[i] = arr
            }
        }

        return (0 until n).map { i ->
            CoupledProfileResult(samples = solvedSamples[i], hasCoupledRibbon = coupledFlags[i])
        }
    }

    private fun evalGentleParallelTrackOffset(
        pos: Float,
        rawLaneOffset: Float,
        baseWave: (Float) -> Float
    ): Float {
        if (abs(rawLaneOffset) <= 0.05f) return 0f
        // Pure natural parallel wave glide (NO forced pinch/hook bending into nodes!),
        // with ultra-subtle slope guard (capped at 1.12x) so tracks stay tightly hugged without colliding or detaching.
        val dx = 4f
        val slope = (baseWave(pos + dx) - baseWave(pos - dx)) / (2f * dx)
        val gentleComp = hypot(1f, slope).coerceAtMost(1.12f)
        return rawLaneOffset * gentleComp
    }

    /**
     * Evaluates the Y coordinate of a resolved horizontal regular bridge at [x],
     * smoothly morphing between wavy track styles (horizonArchFactor = 0) and silky Star Bridge (horizonArchFactor = 1).
     * Supports organic tangent ribbon lamination when [ResolvedHorizontalBridge.coupledStarYs] is present,
     * and natural tight parallel wave flow in mountain-wave / calm demoted horizon-spine modes.
     */
    fun evalHorizontalBridgeY(
        bridge: ResolvedHorizontalBridge,
        x: Float,
        horizonArchFactor: Float,
        laneStepPx: Float,
        baseWaveY: (Float) -> Float
    ): Float {
        val hasSpan = bridge.ex - bridge.sx > 1f
        if (horizonArchFactor >= 0.9995f && hasSpan) {
            return if (bridge.isDemotedToTrack) {
                val rawDemotedOffset = computeWaveLaneOffsetPx(bridge.demotedTrackLane, laneStepPx * 0.60f)
                baseWaveY(x) + evalGentleParallelTrackOffset(x, rawDemotedOffset, baseWaveY)
            } else {
                val t = ((x - bridge.sx) / (bridge.ex - bridge.sx)).coerceIn(0f, 1f)
                if (bridge.coupledStarYs != null && bridge.coupledStarYs.size >= 2) {
                    sampleUniformProfile(bridge.coupledStarYs, t)
                } else {
                    val anchorBlendY = bridge.sy + (bridge.ey - bridge.sy) * t
                    val env = evalRainbowArchEnvelope(x, bridge.sx, bridge.ex)
                    anchorBlendY + (bridge.crownY - anchorBlendY) * env
                }
            }
        }
        val rawWaveOffset = computeWaveLaneOffsetPx(bridge.arc.laneIndex, laneStepPx)
        val waveY = baseWaveY(x) + evalGentleParallelTrackOffset(x, rawWaveOffset, baseWaveY)
        if (horizonArchFactor <= 0.001f || !hasSpan) {
            return waveY
        }
        val horizonY = if (bridge.isDemotedToTrack) {
            // Sleek micro-offset calm horizon spine rails (never creates bulky parallel walls!)
            val rawDemotedOffset = computeWaveLaneOffsetPx(bridge.demotedTrackLane, laneStepPx * 0.60f)
            baseWaveY(x) + evalGentleParallelTrackOffset(x, rawDemotedOffset, baseWaveY)
        } else {
            val t = ((x - bridge.sx) / (bridge.ex - bridge.sx)).coerceIn(0f, 1f)
            if (bridge.coupledStarYs != null && bridge.coupledStarYs.size >= 2) {
                sampleUniformProfile(bridge.coupledStarYs, t)
            } else {
                val anchorBlendY = bridge.sy + (bridge.ey - bridge.sy) * t
                val env = evalRainbowArchEnvelope(x, bridge.sx, bridge.ex)
                anchorBlendY + (bridge.crownY - anchorBlendY) * env
            }
        }
        return waveY * (1f - horizonArchFactor) + horizonY * horizonArchFactor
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
        val hasSpan = bridge.ey - bridge.sy > 1f
        if (horizonArchFactor >= 0.9995f && hasSpan) {
            return if (bridge.isDemotedToTrack) {
                val rawDemotedOffset = if (bridge.demotedTrackLane <= 0) 0f else -bridge.demotedTrackLane * laneStepPx * 0.60f
                baseWaveX(y) + evalGentleParallelTrackOffset(y, rawDemotedOffset, baseWaveX)
            } else {
                val t = ((y - bridge.sy) / (bridge.ey - bridge.sy)).coerceIn(0f, 1f)
                if (bridge.coupledStarXs != null && bridge.coupledStarXs.size >= 2) {
                    sampleUniformProfile(bridge.coupledStarXs, t)
                } else {
                    val anchorBlendX = bridge.sx + (bridge.ex - bridge.sx) * t
                    val env = evalRainbowArchEnvelope(y, bridge.sy, bridge.ey)
                    anchorBlendX + (bridge.crownX - anchorBlendX) * env
                }
            }
        }
        val rawWaveOffset = if (bridge.arc.laneIndex <= 0) 0f else -bridge.arc.laneIndex * laneStepPx
        val waveX = baseWaveX(y) + evalGentleParallelTrackOffset(y, rawWaveOffset, baseWaveX)
        if (horizonArchFactor <= 0.001f || !hasSpan) {
            return waveX
        }
        val horizonX = if (bridge.isDemotedToTrack) {
            val rawDemotedOffset = if (bridge.demotedTrackLane <= 0) 0f else -bridge.demotedTrackLane * laneStepPx * 0.60f
            baseWaveX(y) + evalGentleParallelTrackOffset(y, rawDemotedOffset, baseWaveX)
        } else {
            val t = ((y - bridge.sy) / (bridge.ey - bridge.sy)).coerceIn(0f, 1f)
            if (bridge.coupledStarXs != null && bridge.coupledStarXs.size >= 2) {
                sampleUniformProfile(bridge.coupledStarXs, t)
            } else {
                val anchorBlendX = bridge.sx + (bridge.ex - bridge.sx) * t
                val env = evalRainbowArchEnvelope(y, bridge.sy, bridge.ey)
                anchorBlendX + (bridge.crownX - anchorBlendX) * env
            }
        }
        return waveX * (1f - horizonArchFactor) + horizonX * horizonArchFactor
    }

    /**
     * Graceful sweeping arch curve for focused long-span sky links (NO harsh vertical wall / horizontal ruler!).
     */
    fun evalFocusedLongLinkY(
        x: Float,
        sx: Float,
        sy: Float,
        ex: Float,
        ey: Float,
        focusedLaneY: Float
    ): Float {
        val span = ex - sx
        if (span <= 1f) return sy
        val t = ((x - sx) / span).coerceIn(0f, 1f)
        val anchorBlendY = sy + (ey - sy) * t
        val env = sin(PI * t).toFloat().let { s ->
            // Gentle broad rainbow sweep: organic curved climb & soft luminous zenith
            val broad = sin(PI * 0.5 * s).toFloat()
            (0.45f * s + 0.55f * broad).coerceIn(0f, 1f)
        }
        return anchorBlendY + (focusedLaneY - anchorBlendY) * env
    }

    fun evalFocusedLongLinkX(
        y: Float,
        sy: Float,
        sx: Float,
        ey: Float,
        ex: Float,
        focusedLaneX: Float
    ): Float {
        val span = ey - sy
        if (span <= 1f) return sx
        val t = ((y - sy) / span).coerceIn(0f, 1f)
        val anchorBlendX = sx + (ex - sx) * t
        val env = sin(PI * t).toFloat().let { s ->
            val broad = sin(PI * 0.5 * s).toFloat()
            (0.45f * s + 0.55f * broad).coerceIn(0f, 1f)
        }
        return anchorBlendX + (focusedLaneX - anchorBlendX) * env
    }

    fun computeWaveLaneOffsetPx(laneIndex: Int, stepPx: Float): Float {
        if (laneIndex <= 0) return 0f
        val ring = (laneIndex + 1) / 2
        return if (laneIndex % 2 == 1) -ring * stepPx else ring * stepPx
    }

    /**
     * Multi-Factor Weighted Demotion Priority Score for Sky-Bridge Conflict Resolution.
     * Higher score = BETTER candidate to demote to smooth mountain-wave track-hugging flow mode,
     * preserving the most important, longer, outer-enclosing, active/focused bridges as soaring sky rainbows!
     *
     * Factors:
     * 1. Focus Immunity (-10,000): user-focused bridge NEVER demotes.
     * 2. Completed / Dimmed (+420 / +260): finished or filtered-out bridges step down first.
     * 3. Past Deadline / Expired (+340): tasks whose deadline already passed demote before active/future ones.
     * 4. In-Progress & Critical Protection (-160 / -70): live ongoing & imminent tasks command the sky.
     * 5. Short Span Preference (0..+180): shorter time & visual spans hug the wave cleanly; grander spans arch high.
     * 6. Few Contained Inner Curves (0..+150): leaf bridges (0 contained) demote before outer umbrella arches!
     * (Dynamic Conflict Degree +110*deg is added during greedy iterative conflict elimination.)
     */
    fun computeBaseDemotionScore(
        arc: WaveSpanArcLayout,
        spanPx: Float,
        maxGroupSpanPx: Float,
        containedInnerCount: Int,
        nowMillis: Long,
        focusedTaskId: Long?
    ): Float {
        if (focusedTaskId != null && arc.taskId == focusedTaskId) return -10_000f

        var score = 0f
        if (arc.isCompleted) score += 420f
        if (arc.isDimmed) score += 260f

        val task = arc.taskWithDetails.task
        val startMs = task.startTimeMillis
        val deadlineMs = task.deadlineMillis
        val isPastDeadline = nowMillis > 0L && deadlineMs != null && nowMillis > deadlineMs
        if (isPastDeadline && !arc.isCompleted) {
            score += 340f
        } else if (arc.isInProgress && !arc.isCompleted) {
            score -= 160f
        }

        // Protect critical imminent deadlines (< 6h remaining)
        if (nowMillis > 0L && deadlineMs != null && !arc.isCompleted && deadlineMs in nowMillis..(nowMillis + 6L * 3_600_000L)) {
            score -= 70f
        }

        // Shorter span -> higher demotion score (0..180)
        val normVisualSpan = if (maxGroupSpanPx > 1f) (spanPx / maxGroupSpanPx).coerceIn(0f, 1f) else 1f
        val durationHours = if (startMs != null && deadlineMs != null) {
            ((deadlineMs - startMs).coerceAtLeast(0L) / 3_600_000.0).toFloat()
        } else {
            4f
        }
        val normDuration = (durationHours / 24f).coerceIn(0f, 1f)
        val combinedSpanRatio = (normVisualSpan * 0.55f + normDuration * 0.45f).coerceIn(0f, 1f)
        score += (1f - combinedSpanRatio) * 180f

        // Fewer strictly/partially contained inner curves -> higher demotion score (0..150)
        score += (150f - containedInnerCount * 55f).coerceIn(0f, 150f)

        return score
    }

    /**
     * Resolves graceful layered heights for all horizontal regular Star Bridges using pure sin(PI * t) arches,
     * AND runs the intelligent Conflict Demotion Decision Algorithm so any crossing/colliding same-side arches
     * automatically demote the optimal candidate(s) into smooth mountain-wave track-hugging flow!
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
        intermediateNodes: List<NodeObstacle>,
        densityScale: Float = 1f,
        nowMillis: Long = 0L,
        focusedTaskId: Long? = null
    ): List<ResolvedHorizontalBridge> {
        if (regularArcs.isEmpty()) return emptyList()
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val safeMaxArch = max(maxArchHeightPx, minArchHeightPx + 4f * safeDensity)
        val nodeClearPad = 6f * safeDensity
        val sampleMargin = 4f * safeDensity
        val minFinalFloor = 10f * safeDensity
        val minSkyCollapsePx = 2.4f * safeDensity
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

            data class TempBridge(
                val arc: WaveSpanArcLayout,
                val sx: Float,
                val sy: Float,
                val ex: Float,
                val ey: Float,
                val tier: Int,
                val heightPx: Float,
                val shoulderPx: Float,
                val minNodeFloorPx: Float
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
                if (span < 2f * safeDensity) continue
                val halfSpan = span * 0.5f

                val tier = arc.concentricTier
                val spanRatio = (span / (300f * safeDensity)).coerceIn(0.45f, 1.15f)
                val baseGracefulH = minArchHeightPx + (safeMaxArch - minArchHeightPx) * 0.24f * spanRatio
                var height = baseGracefulH + tier * minTierGapPx
                var minNodeFloor = minFinalFloor

                for (obs in intermediateNodes) {
                    if (obs.x > sx + sampleMargin && obs.x < ex - sampleMargin) {
                        val env = evalRainbowArchEnvelope(obs.x, sx, ex)
                        if (env > 0.16f) {
                            val tObs = ((obs.x - sx) / span).coerceIn(0f, 1f)
                            val anchorBlendY = sy + (ey - sy) * tObs
                            val targetY = if (side == BridgeSide.UPPER) {
                                obs.y - obs.halfH - nodeClearPad
                            } else {
                                obs.y + obs.halfH + nodeClearPad
                            }
                            val neededCrownY = anchorBlendY + (targetY - anchorBlendY) / env
                            val neededHeight = (sideSign * (neededCrownY - centerYPx) - spineMaxExcursionPx)
                                .coerceAtMost(safeMaxArch)
                            if (neededHeight > minNodeFloor) minNodeFloor = neededHeight
                            if (height < neededHeight) height = neededHeight
                        }
                    }
                }

                for (inner in resolved) {
                    val overlaps = inner.sx < ex - ENDPOINT_EPS && sx < inner.ex - ENDPOINT_EPS
                    if (!overlaps) continue
                    var minRequiredHeight = inner.heightPx + minTierGapPx * 0.85f
                    if (inner.sx >= sx - ENDPOINT_EPS && inner.ex <= ex + ENDPOINT_EPS) {
                        val innerSpan = (inner.ex - inner.sx).coerceAtLeast(1f)
                        val nestedPad = minTierGapPx * 0.42f
                        for (k in 1..5) {
                            val tx = inner.sx + innerSpan * (k * 0.16f + 0.02f)
                            val envIn = evalRainbowArchEnvelope(tx, inner.sx, inner.ex)
                            val envOut = evalRainbowArchEnvelope(tx, sx, ex)
                            if (envOut > 0.08f) {
                                val req = ((spineMaxExcursionPx + inner.heightPx + nestedPad) * (envIn / envOut)) - spineMaxExcursionPx
                                val boundedReq = min(req, safeMaxArch)
                                if (boundedReq > minRequiredHeight) minRequiredHeight = boundedReq
                            }
                        }
                    }
                    if (height < minRequiredHeight) {
                        height = minRequiredHeight
                    }
                }

                resolved.add(TempBridge(arc, sx, sy, ex, ey, tier, height, halfSpan, minNodeFloor))
            }

            val maxRawH = resolved.maxOfOrNull { it.heightPx } ?: 0f
            val scale = if (maxRawH > safeMaxArch && maxRawH > 1f) safeMaxArch / maxRawH else 1f
            val maxTier = resolved.maxOfOrNull { it.tier } ?: 0
            val finalHeights = FloatArray(resolved.size)

            for (i in resolved.indices) {
                val tb = resolved[i]
                val remainingAbove = (maxTier - tb.tier).coerceAtLeast(0)
                val reservedHeadroom = remainingAbove * (5.5f * safeDensity)
                val maxAllowedForTier = (safeMaxArch - reservedHeadroom).coerceAtLeast(minFinalFloor)
                var finalH = (tb.heightPx * scale).coerceAtLeast(min(tb.minNodeFloorPx, maxAllowedForTier))
                val minCompressedCrownGap = max(6f * safeDensity, minTierGapPx * scale * 0.72f)
                for (j in 0 until i) {
                    val inner = resolved[j]
                    val overlaps = inner.sx < tb.ex - ENDPOINT_EPS && tb.sx < inner.ex - ENDPOINT_EPS
                    if (!overlaps) continue
                    val needed = finalHeights[j] + minCompressedCrownGap
                    if (needed > finalH) {
                        finalH = min(needed, maxAllowedForTier)
                    }
                }
                finalHeights[i] = finalH.coerceIn(minFinalFloor, safeMaxArch)
            }
            val initialHeights = finalHeights.copyOf()

            val crowns = FloatArray(resolved.size) { i ->
                centerYPx + sideSign * (spineMaxExcursionPx + finalHeights[i])
            }

            // --- Stage 1: Pure Topological Interleaving Elimination ---
            // Resolve ONLY true strict interleaving conflicts FIRST so cleanly nested concentric
            // bridges are NEVER prematurely demoted due to pre-lamination compression!
            val m = resolved.size
            val conflictAdj = Array(m) { HashSet<Int>() }
            for (i in 0 until m) {
                val a = resolved[i]
                for (j in i + 1 until m) {
                    val b = resolved[j]
                    if (strictlyInterleaves(a.sx, a.ex, b.sx, b.ex)) {
                        conflictAdj[i].add(j)
                        conflictAdj[j].add(i)
                    }
                }
            }

            val maxSideSpan = resolved.maxOfOrNull { it.ex - it.sx } ?: 1f
            val baseScores = FloatArray(m) { i ->
                val a = resolved[i]
                var contained = 0
                for (j in 0 until m) {
                    if (i == j) continue
                    val b = resolved[j]
                    if (b.sx >= a.sx - ENDPOINT_EPS && b.ex <= a.ex + ENDPOINT_EPS && (b.ex - b.sx) < (a.ex - a.sx) - ENDPOINT_EPS) {
                        contained++
                    }
                }
                computeBaseDemotionScore(
                    arc = a.arc,
                    spanPx = a.ex - a.sx,
                    maxGroupSpanPx = maxSideSpan,
                    containedInnerCount = contained,
                    nowMillis = nowMillis,
                    focusedTaskId = focusedTaskId
                )
            }

            val demoted = BooleanArray(m)
            val finalDecisionScore = FloatArray(m) { baseScores[it] }
            while (true) {
                var bestIdx = -1
                var bestScore = Float.NEGATIVE_INFINITY
                for (i in 0 until m) {
                    if (demoted[i]) continue
                    val deg = conflictAdj[i].count { !demoted[it] }
                    if (deg <= 0) continue
                    val totalScore = baseScores[i] + deg * 110f
                    if (totalScore > bestScore + 0.01f ||
                        (abs(totalScore - bestScore) <= 0.01f && bestIdx >= 0 &&
                            (resolved[i].ex - resolved[i].sx) < (resolved[bestIdx].ex - resolved[bestIdx].sx))
                    ) {
                        bestScore = totalScore
                        bestIdx = i
                    }
                }
                if (bestIdx < 0) break
                demoted[bestIdx] = true
                finalDecisionScore[bestIdx] = bestScore
            }

            // --- Stage 2: HARD MAX-2 INNER CONTAINED LAYERS RULE ("一个彩虹桥内最多只能内包含两层，
            // 非包含关系的内部两个桥也算两层，留最上面和最下面的层") on the clean Laminar Forest! ---
            fun isInnerOf(innerIdx: Int, outerIdx: Int): Boolean {
                if (innerIdx == outerIdx) return false
                val inner = resolved[innerIdx]
                val outer = resolved[outerIdx]
                if (inner.sx < outer.sx - ENDPOINT_EPS || inner.ex > outer.ex + ENDPOINT_EPS) return false
                val inSpan = inner.ex - inner.sx
                val outSpan = outer.ex - outer.sx
                if (inSpan < outSpan - ENDPOINT_EPS) return true
                if (inSpan <= outSpan + ENDPOINT_EPS) {
                    // Identical span tie-break: higher-priority (lower baseScore) stays outer umbrella!
                    return baseScores[innerIdx] > baseScores[outerIdx] + 0.01f ||
                        (abs(baseScores[innerIdx] - baseScores[outerIdx]) <= 0.01f && innerIdx < outerIdx)
                }
                return false
            }

            while (true) {
                val skyNow = (0 until m).filter { !demoted[it] }
                var violatingOuter = -1
                var violatingInners: List<Int> = emptyList()
                var maxInnerCount = 2
                for (pIdx in skyNow) {
                    val inners = skyNow.filter { bIdx -> isInnerOf(bIdx, pIdx) }
                    if (inners.size > maxInnerCount) {
                        maxInnerCount = inners.size
                        violatingOuter = pIdx
                        violatingInners = inners
                    }
                }
                if (violatingOuter < 0) break

                // Topological layer classification inside violatingOuter (NOT raw pixel height!):
                // - Bottommost leaves: have 0 surviving sky bridges strictly inside them!
                // - Middle sandwich layers: have at least 1 inner sky bridge AND sit inside violatingOuter!
                val leafInners = violatingInners.filter { cIdx ->
                    violatingInners.none { other -> other != cIdx && isInnerOf(other, cIdx) }
                }
                val nonLeafInners = violatingInners.filter { it !in leafInners }
                val protectedBottomIdx = leafInners.minByOrNull { baseScores[it] } ?: -1
                // In deep 4+ nested chains (P ⊃ M_top ⊃ M_mid ⊃ B), protect the highest non-leaf slightly
                // less than bottommost leaf so middle-of-the-middle sandwich demotes FIRST!
                val highestNonLeafIdx = nonLeafInners.maxByOrNull { cIdx ->
                    violatingInners.count { other -> isInnerOf(other, cIdx) }
                } ?: -1

                // Strict lexicographic structural priority ("留最上面和最下面的层"):
                // Class 3: Deep middle-of-middle sandwich layers (demote FIRST)
                // Class 2: Remaining non-leaf middle sandwich layers (demote BEFORE ANY leaf, even expired leaves!)
                // Class 1: Non-primary leaf siblings (demote ONLY when 3+ bottommost leaves exist inside outer)
                // Class 0: Protected best bottommost leaf anchor (demote LAST)
                // Within each class, higher baseScores (completed/expired/shorter) demotes first!
                var bestDemoteIdx = -1
                var bestDemoteClass = -1
                var bestDemoteScore = Float.NEGATIVE_INFINITY
                for (cIdx in violatingInners) {
                    if (focusedTaskId != null && resolved[cIdx].arc.taskId == focusedTaskId) continue
                    val isLeaf = cIdx in leafInners
                    val demoteClass = when {
                        !isLeaf && nonLeafInners.size >= 2 && cIdx != highestNonLeafIdx -> 3
                        !isLeaf -> 2
                        cIdx == protectedBottomIdx -> 0
                        else -> 1
                    }
                    val score = baseScores[cIdx]
                    val betterClass = demoteClass > bestDemoteClass
                    val sameClassBetterScore = demoteClass == bestDemoteClass && (
                        score > bestDemoteScore + 0.01f ||
                            (abs(score - bestDemoteScore) <= 0.01f && bestDemoteIdx >= 0 &&
                                (resolved[cIdx].ex - resolved[cIdx].sx) < (resolved[bestDemoteIdx].ex - resolved[bestDemoteIdx].sx))
                        )
                    if (betterClass || sameClassBetterScore) {
                        bestDemoteClass = demoteClass
                        bestDemoteScore = score
                        bestDemoteIdx = cIdx
                    }
                }
                if (bestDemoteIdx < 0) break
                demoted[bestDemoteIdx] = true
                finalDecisionScore[bestDemoteIdx] = bestDemoteScore + bestDemoteClass * 1000f
            }

            // Safety vertical slice cap: no single x ever stacks > 3 sky arches (topmost + at most 2 inner)
            while (true) {
                val skyNow = (0 until m).filter { !demoted[it] }
                if (skyNow.size <= 3) break
                var worstIdx = -1
                var worstClass = -1
                var worstScore = Float.NEGATIVE_INFINITY
                for (idx in skyNow) {
                    if (focusedTaskId != null && resolved[idx].arc.taskId == focusedTaskId) continue
                    val tb = resolved[idx]
                    val midX = (tb.sx + tb.ex) * 0.5f
                    val stackAtMid = skyNow.filter { o -> resolved[o].sx < midX && resolved[o].ex > midX }
                    if (stackAtMid.size > 3) {
                        val hasInner = stackAtMid.any { o -> o != idx && isInnerOf(o, idx) }
                        val hasOuter = stackAtMid.any { o -> o != idx && isInnerOf(idx, o) }
                        val sliceClass = if (hasInner && hasOuter) 1 else 0
                        val sc = baseScores[idx]
                        if (sliceClass > worstClass || (sliceClass == worstClass && sc > worstScore)) {
                            worstClass = sliceClass
                            worstScore = sc
                            worstIdx = idx
                        }
                    }
                }
                if (worstIdx < 0) break
                demoted[worstIdx] = true
                finalDecisionScore[worstIdx] = worstScore + worstClass * 1000f
            }

            // --- Stage 3: Spacious Tier Re-Pack (tier 0..2 ONLY) + Stage 4: Fixed-Order C2 Lamination ---
            val skyIndices = (0 until m).filter { !demoted[it] }.toMutableList()
            val finalTiers = IntArray(m) { resolved[it].tier }
            var coupledByIdx = HashMap<Int, CoupledProfileResult>()
            val obsZones = intermediateNodes.map { obs ->
                val targetY = if (side == BridgeSide.UPPER) obs.y - obs.halfH - nodeClearPad else obs.y + obs.halfH + nodeClearPad
                NodeClearanceZone(
                    axisPos = obs.x,
                    halfAxis = obs.halfW,
                    minClearAltitude = sideSign * (targetY - centerYPx)
                )
            }

            for (repackPass in 0..2) {
                if (skyIndices.isEmpty()) {
                    coupledByIdx = HashMap()
                    break
                }
                val packedHeights = HashMap<Int, Float>(skyIndices.size)
                val packedTiers = HashMap<Int, Int>(skyIndices.size)
                val rawRepacked = HashMap<Int, Float>(skyIndices.size)
                for (idx in skyIndices) {
                    val tb = resolved[idx]
                    var maxOvTier = -1
                    for (prevIdx in packedTiers.keys) {
                        val inner = resolved[prevIdx]
                        if (inner.sx < tb.ex - ENDPOINT_EPS && tb.sx < inner.ex - ENDPOINT_EPS) {
                            val pt = packedTiers[prevIdx] ?: 0
                            if (pt > maxOvTier) maxOvTier = pt
                        }
                    }
                    val tNew = maxOvTier + 1
                    packedTiers[idx] = tNew
                    val span = (tb.ex - tb.sx).coerceAtLeast(1f)
                    val spanRatio = (span / (300f * safeDensity)).coerceIn(0.45f, 1.15f)
                    var h = (minArchHeightPx + (safeMaxArch - minArchHeightPx) * 0.24f * spanRatio) + tNew * minTierGapPx
                    if (h < tb.minNodeFloorPx) h = tb.minNodeFloorPx
                    for (prevIdx in rawRepacked.keys) {
                        val inner = resolved[prevIdx]
                        if (!(inner.sx < tb.ex - ENDPOINT_EPS && tb.sx < inner.ex - ENDPOINT_EPS)) continue
                        val prevH = rawRepacked[prevIdx] ?: continue
                        var req = prevH + minTierGapPx * 0.92f
                        if (inner.sx >= tb.sx - ENDPOINT_EPS && inner.ex <= tb.ex + ENDPOINT_EPS) {
                            val innerSpan = (inner.ex - inner.sx).coerceAtLeast(1f)
                            val nestedPad = minTierGapPx * 0.44f
                            for (k in 1..5) {
                                val tx = inner.sx + innerSpan * (k * 0.16f + 0.02f)
                                val envIn = evalRainbowArchEnvelope(tx, inner.sx, inner.ex)
                                val envOut = evalRainbowArchEnvelope(tx, tb.sx, tb.ex)
                                if (envOut > 0.08f) {
                                    val r = ((spineMaxExcursionPx + prevH + nestedPad) * (envIn / envOut)) - spineMaxExcursionPx
                                    val boundedR = min(r, safeMaxArch)
                                    if (boundedR > req) req = boundedR
                                }
                            }
                        }
                        if (h < req) h = req
                    }
                    rawRepacked[idx] = h
                }
                val maxRepRaw = rawRepacked.values.maxOrNull() ?: 0f
                val repScale = if (maxRepRaw > safeMaxArch && maxRepRaw > 1f) safeMaxArch / maxRepRaw else 1f
                val maxRepTier = packedTiers.values.maxOrNull() ?: 0
                for (idx in skyIndices) {
                    val tb = resolved[idx]
                    val tNew = packedTiers[idx] ?: 0
                    val remAbove = (maxRepTier - tNew).coerceAtLeast(0)
                    val maxAllowed = (safeMaxArch - remAbove * (5.5f * safeDensity)).coerceAtLeast(minFinalFloor)
                    var fh = ((rawRepacked[idx] ?: minFinalFloor) * repScale).coerceAtLeast(min(tb.minNodeFloorPx, maxAllowed))
                    val minGap = max(6f * safeDensity, minTierGapPx * repScale * 0.72f)
                    for (prevIdx in packedHeights.keys) {
                        val inner = resolved[prevIdx]
                        if (!(inner.sx < tb.ex - ENDPOINT_EPS && tb.sx < inner.ex - ENDPOINT_EPS)) continue
                        val need = (packedHeights[prevIdx] ?: 0f) + minGap
                        if (need > fh) fh = min(need, maxAllowed)
                    }
                    // Preserve monotonic crown dominance above any demoted strictly-contained inner bridges too
                    for (j in 0 until m) {
                        if (demoted[j] && isInnerOf(j, idx)) {
                            val needDem = initialHeights[j] + 5.5f * safeDensity
                            if (needDem > fh) fh = min(needDem, maxAllowed)
                        }
                    }
                    val clampedH = fh.coerceIn(minFinalFloor, safeMaxArch)
                    packedHeights[idx] = clampedH
                    finalHeights[idx] = clampedH
                    crowns[idx] = centerYPx + sideSign * (spineMaxExcursionPx + clampedH)
                    finalTiers[idx] = tNew
                }

                // Solve fixed-order C2 tangent lamination + smooth intermediate capsule clearance!
                val skyRawCurves = skyIndices.map { idx ->
                    val tb = resolved[idx]
                    RawSkyCurve(tb.sx, tb.ex, tb.sy, tb.ey, crowns[idx], finalTiers[idx])
                }
                val coupledProfiles = solveCoupledSkyProfiles(
                    curves = skyRawCurves,
                    sideSign = sideSign,
                    centerCoord = centerYPx,
                    maxSkyAltitudePx = spineMaxExcursionPx + safeMaxArch,
                    clearanceZones = obsZones,
                    safeDensity = safeDensity
                )
                coupledByIdx = HashMap(skyIndices.size)
                skyIndices.forEachIndexed { posInSky, origIdx ->
                    coupledByIdx[origIdx] = coupledProfiles[posInSky]
                }

                // Final safety audit on ACTUAL post-lamination curves: confirms ZERO crossings!
                fun evalFinalSkyY(idx: Int, x: Float): Float {
                    val b = resolved[idx]
                    val t = ((x - b.sx) / (b.ex - b.sx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val samples = coupledByIdx[idx]?.samples
                    if (samples != null && samples.size >= 2) return sampleUniformProfile(samples, t)
                    val anchorY = b.sy + (b.ey - b.sy) * t
                    return anchorY + (crowns[idx] - anchorY) * evalRainbowArchEnvelope(x, b.sx, b.ex)
                }

                var crossedDemote = -1
                var crossedScore = Float.NEGATIVE_INFINITY
                for (aPos in skyIndices.indices) {
                    val i = skyIndices[aPos]
                    val a = resolved[i]
                    for (bPos in aPos + 1 until skyIndices.size) {
                        val j = skyIndices[bPos]
                        val b = resolved[j]
                        val o0 = max(a.sx, b.sx) + sampleMargin
                        val o1 = min(a.ex, b.ex) - sampleMargin
                        if (o1 <= o0) continue
                        var prevD: Float? = null
                        var hits = false
                        for (s in 0..24) {
                            val tx = o0 + (o1 - o0) * (s / 24f)
                            val diff = evalFinalSkyY(i, tx) - evalFinalSkyY(j, tx)
                            val envA = evalRainbowArchEnvelope(tx, a.sx, a.ex)
                            val envB = evalRainbowArchEnvelope(tx, b.sx, b.ex)
                            val endProx = min(envA, envB).coerceIn(0f, 1f)
                            if (prevD != null && prevD * diff < 0f) {
                                hits = true
                                break
                            }
                            if (endProx > 0.30f && abs(diff) < minSkyCollapsePx * endProx) {
                                hits = true
                                break
                            }
                            if (abs(diff) > 0.35f) prevD = diff
                        }
                        if (hits) {
                            val loser = if (baseScores[i] >= baseScores[j]) i else j
                            if (baseScores[loser] > crossedScore) {
                                crossedScore = baseScores[loser]
                                crossedDemote = loser
                            }
                        }
                    }
                }
                if (crossedDemote < 0) break
                demoted[crossedDemote] = true
                finalDecisionScore[crossedDemote] = crossedScore
                skyIndices.remove(crossedDemote)
            }

            // --- Stage 5: Calm 2-Lane Cap + Quiet Spine Folding for demoted HORIZON_ARC tracks ---
            val demotedIndices = (0 until m).filter { demoted[it] }.sortedWith(
                compareBy<Int>({ baseScores[it] }, { resolved[it].sx }, { resolved[it].arc.taskId })
            )
            val maxDemotedVisibleLanes = 2
            val demotedIntervals = Array(maxDemotedVisibleLanes) { mutableListOf<Pair<Float, Float>>() }
            val demotedLanes = IntArray(m)
            val overflowFolded = BooleanArray(m)
            for (idx in demotedIndices) {
                val tb = resolved[idx]
                var lane = -1
                for (l in 0 until maxDemotedVisibleLanes) {
                    val hits = demotedIntervals[l].any { (s, e) ->
                        s < tb.ex - 1f && tb.sx < e - 1f
                    }
                    if (!hits) {
                        lane = l
                        demotedIntervals[l].add(tb.sx to tb.ex)
                        break
                    }
                }
                if (lane >= 0) {
                    demotedLanes[idx] = lane
                } else {
                    demotedLanes[idx] = 0
                    overflowFolded[idx] = true
                }
            }

            for (i in resolved.indices) {
                val tb = resolved[i]
                val coupled = coupledByIdx[i]
                resultsByTask[tb.arc.taskId] = ResolvedHorizontalBridge(
                    arc = tb.arc,
                    sx = tb.sx,
                    sy = tb.sy,
                    ex = tb.ex,
                    ey = tb.ey,
                    side = side,
                    tier = finalTiers[i],
                    archHeightPx = finalHeights[i],
                    shoulderPx = tb.shoulderPx,
                    crownY = crowns[i],
                    hasTopologicalCrossing = tb.arc.taskId in crossingTasks,
                    isDemotedToTrack = demoted[i],
                    demotedTrackLane = demotedLanes[i],
                    demotionScore = finalDecisionScore[i],
                    coupledStarYs = coupled?.samples,
                    hasCoupledRibbon = coupled?.hasCoupledRibbon == true,
                    isOverflowFolded = overflowFolded[i]
                )
            }
        }

        // Draw folded background tracks -> demoted tracks -> soaring hero sky rainbows!
        return regularArcs.mapNotNull { resultsByTask[it.taskId] }
            .sortedWith(
                compareBy<ResolvedHorizontalBridge>(
                    { if (it.isOverflowFolded) 0 else if (it.isDemotedToTrack) 1 else 2 },
                    { it.tier },
                    { it.ex - it.sx }
                )
            )
    }

    /**
     * Resolves graceful layered pure sin(PI * t) arches for all vertical regular Star Bridges (left sky),
     * with automatic Conflict Demotion to vertical mountain-wave track flow on crossing/collision.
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
        minShoulderPx: Float,
        intermediateNodes: List<NodeObstacle> = emptyList(),
        densityScale: Float = 1f,
        nowMillis: Long = 0L,
        focusedTaskId: Long? = null
    ): List<ResolvedVerticalBridge> {
        if (regularArcs.isEmpty()) return emptyList()
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val safeMaxArch = max(maxArchWidthPx, minArchWidthPx + 4f * safeDensity)
        val nodeClearPad = 5.5f * safeDensity
        val sampleMargin = 4f * safeDensity
        val minFinalFloor = 10f * safeDensity
        val minSkyCollapsePx = 2.4f * safeDensity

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
            val shoulderPx: Float,
            val minNodeFloorPx: Float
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
            if (span < 2f * safeDensity) continue
            val halfSpan = span * 0.5f

            var maxOverlapTier = -1
            for (inner in resolved) {
                if (inner.sy < ey - ENDPOINT_EPS && sy < inner.ey - ENDPOINT_EPS) {
                    if (inner.tier > maxOverlapTier) maxOverlapTier = inner.tier
                }
            }
            val tier = maxOverlapTier + 1
            val spanRatio = (span / (280f * safeDensity)).coerceIn(0.45f, 1.15f)
            val baseGracefulW = minArchWidthPx + (safeMaxArch - minArchWidthPx) * 0.24f * spanRatio
            var width = baseGracefulW + tier * minTierGapPx
            var minNodeFloor = minFinalFloor

            for (obs in intermediateNodes) {
                if (obs.y > sy + sampleMargin && obs.y < ey - sampleMargin) {
                    val env = evalRainbowArchEnvelope(obs.y, sy, ey)
                    if (env > 0.16f) {
                        val tObs = ((obs.y - sy) / span).coerceIn(0f, 1f)
                        val anchorBlendX = sx + (ex - sx) * tObs
                        val targetX = obs.x - obs.halfW - nodeClearPad
                        val neededCrownX = anchorBlendX + (targetX - anchorBlendX) / env
                        val neededW = ((spineCenterXPx - neededCrownX) - spineMaxExcursionPx)
                            .coerceAtMost(safeMaxArch)
                        if (neededW > minNodeFloor) minNodeFloor = neededW
                        if (width < neededW) width = neededW
                    }
                }
            }

            for (inner in resolved) {
                val overlaps = inner.sy < ey - ENDPOINT_EPS && sy < inner.ey - ENDPOINT_EPS
                if (!overlaps) continue
                var needed = inner.widthPx + minTierGapPx * 0.85f
                if (inner.sy >= sy - ENDPOINT_EPS && inner.ey <= ey + ENDPOINT_EPS) {
                    val innerSpan = (inner.ey - inner.sy).coerceAtLeast(1f)
                    val nestedPad = minTierGapPx * 0.42f
                    for (k in 1..5) {
                        val ty = inner.sy + innerSpan * (k * 0.16f + 0.02f)
                        val envIn = evalRainbowArchEnvelope(ty, inner.sy, inner.ey)
                        val envOut = evalRainbowArchEnvelope(ty, sy, ey)
                        if (envOut > 0.08f) {
                            val req = ((spineMaxExcursionPx + inner.widthPx + nestedPad) * (envIn / envOut)) - spineMaxExcursionPx
                            val boundedReq = min(req, safeMaxArch)
                            if (boundedReq > needed) needed = boundedReq
                        }
                    }
                }
                if (width < needed) width = needed
            }
            resolved.add(TempVBridge(arc, sy, sx, ey, ex, tier, width, halfSpan, minNodeFloor))
        }

        val maxRawW = resolved.maxOfOrNull { it.widthPx } ?: 0f
        val scale = if (maxRawW > safeMaxArch && maxRawW > 1f) safeMaxArch / maxRawW else 1f
        val maxTier = resolved.maxOfOrNull { it.tier } ?: 0
        val finalWidths = FloatArray(resolved.size)

        for (i in resolved.indices) {
            val tb = resolved[i]
            val remainingAbove = (maxTier - tb.tier).coerceAtLeast(0)
            val reservedHeadroom = remainingAbove * (5f * safeDensity)
            val maxAllowedForTier = (safeMaxArch - reservedHeadroom).coerceAtLeast(minFinalFloor)
            var finalW = (tb.widthPx * scale).coerceAtLeast(min(tb.minNodeFloorPx, maxAllowedForTier))
            val minCompressedGap = max(5.5f * safeDensity, minTierGapPx * scale * 0.72f)
            for (j in 0 until i) {
                val inner = resolved[j]
                val overlaps = inner.sy < tb.ey - ENDPOINT_EPS && tb.sy < inner.ey - ENDPOINT_EPS
                if (!overlaps) continue
                val needed = finalWidths[j] + minCompressedGap
                if (needed > finalW) {
                    finalW = min(needed, maxAllowedForTier)
                }
            }
            finalWidths[i] = finalW.coerceIn(minFinalFloor, safeMaxArch)
        }
        val initialWidths = finalWidths.copyOf()

        val crowns = FloatArray(resolved.size) { i -> spineCenterXPx - spineMaxExcursionPx - finalWidths[i] }

        // --- Stage 1: Pure Topological Interleaving Elimination ---
        val m = resolved.size
        val conflictAdj = Array(m) { HashSet<Int>() }
        for (i in 0 until m) {
            val a = resolved[i]
            for (j in i + 1 until m) {
                val b = resolved[j]
                if (strictlyInterleaves(a.sy, a.ey, b.sy, b.ey)) {
                    conflictAdj[i].add(j)
                    conflictAdj[j].add(i)
                }
            }
        }

        val maxSpan = resolved.maxOfOrNull { it.ey - it.sy } ?: 1f
        val baseScores = FloatArray(m) { i ->
            val a = resolved[i]
            var contained = 0
            for (j in 0 until m) {
                if (i == j) continue
                val b = resolved[j]
                if (b.sy >= a.sy - ENDPOINT_EPS && b.ey <= a.ey + ENDPOINT_EPS && (b.ey - b.sy) < (a.ey - a.sy) - ENDPOINT_EPS) {
                    contained++
                }
            }
            computeBaseDemotionScore(
                arc = a.arc,
                spanPx = a.ey - a.sy,
                maxGroupSpanPx = maxSpan,
                containedInnerCount = contained,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )
        }

        val demoted = BooleanArray(m)
        val finalDecisionScore = FloatArray(m) { baseScores[it] }
        while (true) {
            var bestIdx = -1
            var bestScore = Float.NEGATIVE_INFINITY
            for (i in 0 until m) {
                if (demoted[i]) continue
                val deg = conflictAdj[i].count { !demoted[it] }
                if (deg <= 0) continue
                val totalScore = baseScores[i] + deg * 110f
                if (totalScore > bestScore + 0.01f ||
                    (abs(totalScore - bestScore) <= 0.01f && bestIdx >= 0 &&
                        (resolved[i].ey - resolved[i].sy) < (resolved[bestIdx].ey - resolved[bestIdx].sy))
                ) {
                    bestScore = totalScore
                    bestIdx = i
                }
            }
            if (bestIdx < 0) break
            demoted[bestIdx] = true
            finalDecisionScore[bestIdx] = bestScore
        }

        // --- Stage 2: HARD MAX-2 INNER CONTAINED LAYERS RULE + Keep Topmost & Bottommost ---
        fun isVInnerOf(innerIdx: Int, outerIdx: Int): Boolean {
            if (innerIdx == outerIdx) return false
            val inner = resolved[innerIdx]
            val outer = resolved[outerIdx]
            if (inner.sy < outer.sy - ENDPOINT_EPS || inner.ey > outer.ey + ENDPOINT_EPS) return false
            val inSpan = inner.ey - inner.sy
            val outSpan = outer.ey - outer.sy
            if (inSpan < outSpan - ENDPOINT_EPS) return true
            if (inSpan <= outSpan + ENDPOINT_EPS) {
                return baseScores[innerIdx] > baseScores[outerIdx] + 0.01f ||
                    (abs(baseScores[innerIdx] - baseScores[outerIdx]) <= 0.01f && innerIdx < outerIdx)
            }
            return false
        }

        while (true) {
            val skyNow = (0 until m).filter { !demoted[it] }
            var violatingOuter = -1
            var violatingInners: List<Int> = emptyList()
            var maxInnerCount = 2
            for (pIdx in skyNow) {
                val inners = skyNow.filter { bIdx -> isVInnerOf(bIdx, pIdx) }
                if (inners.size > maxInnerCount) {
                    maxInnerCount = inners.size
                    violatingOuter = pIdx
                    violatingInners = inners
                }
            }
            if (violatingOuter < 0) break

            val leafInners = violatingInners.filter { cIdx ->
                violatingInners.none { other -> other != cIdx && isVInnerOf(other, cIdx) }
            }
            val nonLeafInners = violatingInners.filter { it !in leafInners }
            val protectedBottomIdx = leafInners.minByOrNull { baseScores[it] } ?: -1
            val highestNonLeafIdx = nonLeafInners.maxByOrNull { cIdx ->
                violatingInners.count { other -> isVInnerOf(other, cIdx) }
            } ?: -1

            var bestDemoteIdx = -1
            var bestDemoteClass = -1
            var bestDemoteScore = Float.NEGATIVE_INFINITY
            for (cIdx in violatingInners) {
                if (focusedTaskId != null && resolved[cIdx].arc.taskId == focusedTaskId) continue
                val isLeaf = cIdx in leafInners
                val demoteClass = when {
                    !isLeaf && nonLeafInners.size >= 2 && cIdx != highestNonLeafIdx -> 3
                    !isLeaf -> 2
                    cIdx == protectedBottomIdx -> 0
                    else -> 1
                }
                val score = baseScores[cIdx]
                val betterClass = demoteClass > bestDemoteClass
                val sameClassBetterScore = demoteClass == bestDemoteClass && (
                    score > bestDemoteScore + 0.01f ||
                        (abs(score - bestDemoteScore) <= 0.01f && bestDemoteIdx >= 0 &&
                            (resolved[cIdx].ey - resolved[cIdx].sy) < (resolved[bestDemoteIdx].ey - resolved[bestDemoteIdx].sy))
                    )
                if (betterClass || sameClassBetterScore) {
                    bestDemoteClass = demoteClass
                    bestDemoteScore = score
                    bestDemoteIdx = cIdx
                }
            }
            if (bestDemoteIdx < 0) break
            demoted[bestDemoteIdx] = true
            finalDecisionScore[bestDemoteIdx] = bestDemoteScore + bestDemoteClass * 1000f
        }

        while (true) {
            val skyNow = (0 until m).filter { !demoted[it] }
            if (skyNow.size <= 3) break
            var worstIdx = -1
            var worstClass = -1
            var worstScore = Float.NEGATIVE_INFINITY
            for (idx in skyNow) {
                if (focusedTaskId != null && resolved[idx].arc.taskId == focusedTaskId) continue
                val tb = resolved[idx]
                val midY = (tb.sy + tb.ey) * 0.5f
                val stackAtMid = skyNow.filter { o -> resolved[o].sy < midY && resolved[o].ey > midY }
                if (stackAtMid.size > 3) {
                    val hasInner = stackAtMid.any { o -> o != idx && isVInnerOf(o, idx) }
                    val hasOuter = stackAtMid.any { o -> o != idx && isVInnerOf(idx, o) }
                    val sliceClass = if (hasInner && hasOuter) 1 else 0
                    val sc = baseScores[idx]
                    if (sliceClass > worstClass || (sliceClass == worstClass && sc > worstScore)) {
                        worstClass = sliceClass
                        worstScore = sc
                        worstIdx = idx
                    }
                }
            }
            if (worstIdx < 0) break
            demoted[worstIdx] = true
            finalDecisionScore[worstIdx] = worstScore + worstClass * 1000f
        }

        // --- Stage 3 & 4: Spacious Tier Re-Pack (0..2) + Fixed-Order C2 Lamination + Capsule Clearance ---
        val vSkyIndices = (0 until m).filter { !demoted[it] }.toMutableList()
        val finalVTiers = IntArray(m) { resolved[it].tier }
        var vCoupledByIdx = HashMap<Int, CoupledProfileResult>()
        val vObsZones = intermediateNodes.map { obs ->
            val targetX = obs.x - obs.halfW - nodeClearPad
            NodeClearanceZone(
                axisPos = obs.y,
                halfAxis = obs.halfH,
                minClearAltitude = spineCenterXPx - targetX
            )
        }

        for (repackPass in 0..2) {
            if (vSkyIndices.isEmpty()) {
                vCoupledByIdx = HashMap()
                break
            }
            val packedWidths = HashMap<Int, Float>(vSkyIndices.size)
            val packedTiers = HashMap<Int, Int>(vSkyIndices.size)
            val rawRepacked = HashMap<Int, Float>(vSkyIndices.size)
            for (idx in vSkyIndices) {
                val tb = resolved[idx]
                var maxOvTier = -1
                for (prevIdx in packedTiers.keys) {
                    val inner = resolved[prevIdx]
                    if (inner.sy < tb.ey - ENDPOINT_EPS && tb.sy < inner.ey - ENDPOINT_EPS) {
                        val pt = packedTiers[prevIdx] ?: 0
                        if (pt > maxOvTier) maxOvTier = pt
                    }
                }
                val tNew = maxOvTier + 1
                packedTiers[idx] = tNew
                val span = (tb.ey - tb.sy).coerceAtLeast(1f)
                val spanRatio = (span / (280f * safeDensity)).coerceIn(0.45f, 1.15f)
                var w = (minArchWidthPx + (safeMaxArch - minArchWidthPx) * 0.24f * spanRatio) + tNew * minTierGapPx
                if (w < tb.minNodeFloorPx) w = tb.minNodeFloorPx
                for (prevIdx in rawRepacked.keys) {
                    val inner = resolved[prevIdx]
                    if (!(inner.sy < tb.ey - ENDPOINT_EPS && tb.sy < inner.ey - ENDPOINT_EPS)) continue
                    val prevW = rawRepacked[prevIdx] ?: continue
                    var req = prevW + minTierGapPx * 0.92f
                    if (inner.sy >= tb.sy - ENDPOINT_EPS && inner.ey <= tb.ey + ENDPOINT_EPS) {
                        val innerSpan = (inner.ey - inner.sy).coerceAtLeast(1f)
                        val nestedPad = minTierGapPx * 0.44f
                        for (k in 1..5) {
                            val ty = inner.sy + innerSpan * (k * 0.16f + 0.02f)
                            val envIn = evalRainbowArchEnvelope(ty, inner.sy, inner.ey)
                            val envOut = evalRainbowArchEnvelope(ty, tb.sy, tb.ey)
                            if (envOut > 0.08f) {
                                val r = ((spineMaxExcursionPx + prevW + nestedPad) * (envIn / envOut)) - spineMaxExcursionPx
                                val boundedR = min(r, safeMaxArch)
                                if (boundedR > req) req = boundedR
                            }
                        }
                    }
                    if (w < req) w = req
                }
                rawRepacked[idx] = w
            }
            val maxRepRaw = rawRepacked.values.maxOrNull() ?: 0f
            val repScale = if (maxRepRaw > safeMaxArch && maxRepRaw > 1f) safeMaxArch / maxRepRaw else 1f
            val maxRepTier = packedTiers.values.maxOrNull() ?: 0
            for (idx in vSkyIndices) {
                val tb = resolved[idx]
                val tNew = packedTiers[idx] ?: 0
                val remAbove = (maxRepTier - tNew).coerceAtLeast(0)
                val maxAllowed = (safeMaxArch - remAbove * (5f * safeDensity)).coerceAtLeast(minFinalFloor)
                var fw = ((rawRepacked[idx] ?: minFinalFloor) * repScale).coerceAtLeast(min(tb.minNodeFloorPx, maxAllowed))
                val minGap = max(5.5f * safeDensity, minTierGapPx * repScale * 0.72f)
                for (prevIdx in packedWidths.keys) {
                    val inner = resolved[prevIdx]
                    if (!(inner.sy < tb.ey - ENDPOINT_EPS && tb.sy < inner.ey - ENDPOINT_EPS)) continue
                    val need = (packedWidths[prevIdx] ?: 0f) + minGap
                    if (need > fw) fw = min(need, maxAllowed)
                }
                for (j in 0 until m) {
                    if (demoted[j] && isVInnerOf(j, idx)) {
                        val needDem = initialWidths[j] + 5f * safeDensity
                        if (needDem > fw) fw = min(needDem, maxAllowed)
                    }
                }
                val clampedW = fw.coerceIn(minFinalFloor, safeMaxArch)
                packedWidths[idx] = clampedW
                finalWidths[idx] = clampedW
                crowns[idx] = spineCenterXPx - spineMaxExcursionPx - clampedW
                finalVTiers[idx] = tNew
            }

            val vSkyRawCurves = vSkyIndices.map { idx ->
                val tb = resolved[idx]
                RawSkyCurve(tb.sy, tb.ey, tb.sx, tb.ex, crowns[idx], finalVTiers[idx])
            }
            val vCoupledProfiles = solveCoupledSkyProfiles(
                curves = vSkyRawCurves,
                sideSign = -1f,
                centerCoord = spineCenterXPx,
                maxSkyAltitudePx = spineMaxExcursionPx + safeMaxArch,
                clearanceZones = vObsZones,
                safeDensity = safeDensity
            )
            vCoupledByIdx = HashMap(vSkyIndices.size)
            vSkyIndices.forEachIndexed { posInSky, origIdx ->
                vCoupledByIdx[origIdx] = vCoupledProfiles[posInSky]
            }

            fun evalFinalVSkyX(idx: Int, y: Float): Float {
                val b = resolved[idx]
                val t = ((y - b.sy) / (b.ey - b.sy).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val samples = vCoupledByIdx[idx]?.samples
                if (samples != null && samples.size >= 2) return sampleUniformProfile(samples, t)
                val anchorX = b.sx + (b.ex - b.sx) * t
                return anchorX + (crowns[idx] - anchorX) * evalRainbowArchEnvelope(y, b.sy, b.ey)
            }

            var crossedDemote = -1
            var crossedScore = Float.NEGATIVE_INFINITY
            for (aPos in vSkyIndices.indices) {
                val i = vSkyIndices[aPos]
                val a = resolved[i]
                for (bPos in aPos + 1 until vSkyIndices.size) {
                    val j = vSkyIndices[bPos]
                    val b = resolved[j]
                    val o0 = max(a.sy, b.sy) + sampleMargin
                    val o1 = min(a.ey, b.ey) - sampleMargin
                    if (o1 <= o0) continue
                    var prevD: Float? = null
                    var hits = false
                    for (s in 0..24) {
                        val ty = o0 + (o1 - o0) * (s / 24f)
                        val diff = evalFinalVSkyX(i, ty) - evalFinalVSkyX(j, ty)
                        val envA = evalRainbowArchEnvelope(ty, a.sy, a.ey)
                        val envB = evalRainbowArchEnvelope(ty, b.sy, b.ey)
                        val endProx = min(envA, envB).coerceIn(0f, 1f)
                        if (prevD != null && prevD * diff < 0f) {
                            hits = true
                            break
                        }
                        if (endProx > 0.30f && abs(diff) < minSkyCollapsePx * endProx) {
                            hits = true
                            break
                        }
                        if (abs(diff) > 0.35f) prevD = diff
                    }
                    if (hits) {
                        val loser = if (baseScores[i] >= baseScores[j]) i else j
                        if (baseScores[loser] > crossedScore) {
                            crossedScore = baseScores[loser]
                            crossedDemote = loser
                        }
                    }
                }
            }
            if (crossedDemote < 0) break
            demoted[crossedDemote] = true
            finalDecisionScore[crossedDemote] = crossedScore
            vSkyIndices.remove(crossedDemote)
        }

        // --- Stage 5: Calm 2-Lane Cap + Quiet Spine Folding for demoted vertical tracks ---
        val demotedIndices = (0 until m).filter { demoted[it] }.sortedWith(
            compareBy<Int>({ baseScores[it] }, { resolved[it].sy }, { resolved[it].arc.taskId })
        )
        val maxDemotedVisibleLanes = 2
        val demotedIntervals = Array(maxDemotedVisibleLanes) { mutableListOf<Pair<Float, Float>>() }
        val demotedLanes = IntArray(m)
        val overflowFolded = BooleanArray(m)
        for (idx in demotedIndices) {
            val tb = resolved[idx]
            var lane = -1
            for (l in 0 until maxDemotedVisibleLanes) {
                val hits = demotedIntervals[l].any { (s, e) ->
                    s < tb.ey - 1f && tb.sy < e - 1f
                }
                if (!hits) {
                    lane = l
                    demotedIntervals[l].add(tb.sy to tb.ey)
                    break
                }
            }
            if (lane >= 0) {
                demotedLanes[idx] = lane
            } else {
                demotedLanes[idx] = 0
                overflowFolded[idx] = true
            }
        }

        return resolved.mapIndexed { idx, tb ->
            val coupled = vCoupledByIdx[idx]
            ResolvedVerticalBridge(
                arc = tb.arc,
                sy = tb.sy,
                sx = tb.sx,
                ey = tb.ey,
                ex = tb.ex,
                tier = finalVTiers[idx],
                archWidthPx = finalWidths[idx],
                shoulderPx = tb.shoulderPx,
                crownX = crowns[idx],
                hasTopologicalCrossing = tb.arc.taskId in crossingTasks,
                isDemotedToTrack = demoted[idx],
                demotedTrackLane = demotedLanes[idx],
                demotionScore = finalDecisionScore[idx],
                coupledStarXs = coupled?.samples,
                hasCoupledRibbon = coupled?.hasCoupledRibbon == true,
                isOverflowFolded = overflowFolded[idx]
            )
        }.sortedWith(
            compareBy<ResolvedVerticalBridge>(
                { if (it.isOverflowFolded) 0 else if (it.isDemotedToTrack) 1 else 2 },
                { it.tier },
                { it.ey - it.sy }
            )
        )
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
     * Solves zero-crossing horizontal long-span quarter-arch portals across 32 fine-grained candidate lanes
     * in BOTH upper and lower skies, avoiding the main wave spine, ALL resolved regular bridges,
     * intermediate nodes, and previously placed portals (with density-aware tolerances & strict crossing priority).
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
        evalWaveY: (Float) -> Float,
        densityScale: Float = 1f,
        alternateStartPoints: Map<Long, GeoPoint> = emptyMap(),
        alternateEndPoints: Map<Long, GeoPoint> = emptyMap()
    ): List<ResolvedHorizontalPortal> {
        if (longArcs.isEmpty()) return emptyList()
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val minGapFloor = 36f * safeDensity
        val minSpanPx = 24f * safeDensity
        val waveStartClear = 12f * safeDensity
        val sharedPinClear = 4f * safeDensity
        val poleDeltaEps = 3f * safeDensity
        val nodePadX = 6f * safeDensity
        val nodePadY = 8f * safeDensity

        data class PlacedSegment(
            val anchorX: Float,
            val anchorY: Float,
            val x0: Float,
            val x1: Float,
            val laneY: Float,
            val tailLen: Float,
            val isStart: Boolean
        )

        data class PortalPick(
            val laneY: Float,
            val tailLen: Float,
            val fadeTip: Float,
            val totalCrossings: Int,
            val penalty: Float
        )

        val placed = mutableListOf<PlacedSegment>()

        fun nextGapAfter(x: Float): Float {
            val next = sortedColumnXs.firstOrNull { it > x + 4f * safeDensity } ?: return 9999f * safeDensity
            return (next - x).coerceAtLeast(minGapFloor)
        }

        fun prevGapBefore(x: Float): Float {
            val prev = sortedColumnXs.lastOrNull { it < x - 4f * safeDensity } ?: return 9999f * safeDensity
            return (x - prev).coerceAtLeast(minGapFloor)
        }

        fun pickZeroCrossingPortal(
            anchorX: Float,
            anchorY: Float,
            maxTailLen: Float,
            minAllowedTail: Float,
            isStart: Boolean,
            preferUpper: Boolean,
            strictSideBias: Boolean
        ): PortalPick {
            val tailFactors = listOf(1.0f, 0.82f, 0.66f, 0.50f, 0.36f)
            val anchorWaveY = evalWaveY(anchorX)
            val anchorSideDelta = anchorY - anchorWaveY
            var bestLaneY = (anchorY + (if (preferUpper) -waveClearPx else waveClearPx)).coerceIn(upperSafeTopY, lowerSafeBottomY)
            var bestTail = maxTailLen
            var bestFade = fadeTipPx
            var bestCrossings = Int.MAX_VALUE
            var bestPenalty = Float.POSITIVE_INFINITY

            for (tFactor in tailFactors) {
                val candTail = (maxTailLen * tFactor).coerceAtLeast(minAllowedTail)
                val candFade = (fadeTipPx * (candTail / maxTailLen.coerceAtLeast(1f)).coerceIn(0.45f, 1.0f))
                    .coerceAtLeast(min(fadeTipPx, 4.5f * safeDensity))
                val x0 = if (isStart) anchorX else anchorX - candTail - candFade
                val x1 = if (isStart) anchorX + candTail + candFade else anchorX

                var waveMinY = anchorWaveY
                var waveMaxY = anchorWaveY
                for (s in 0..12) {
                    val tx = x0 + (x1 - x0) * (s / 12f)
                    val wy = evalWaveY(tx)
                    if (wy < waveMinY) waveMinY = wy
                    if (wy > waveMaxY) waveMaxY = wy
                }

                // Unlock tight inner spine-to-bridge pocket (5.5dp clear of spine!) + sleek compact zone (<= 30dp)
                // + outer bridge-vaulting pocket (30..54dp) so portals NEVER slice across passing bridges!
                val tightSpineClear = max(5.5f * safeDensity, waveClearPx * 0.45f)
                val upperInnerFloor = if (anchorSideDelta < -poleDeltaEps) {
                    min(waveMinY - tightSpineClear, anchorY + 2.5f * safeDensity)
                } else {
                    min(waveMinY - tightSpineClear, anchorY - waveClearPx * 0.42f)
                }.coerceIn(upperSafeTopY, lowerSafeBottomY)

                val lowerInnerFloor = if (anchorSideDelta > poleDeltaEps) {
                    max(waveMaxY + tightSpineClear, anchorY - 2.5f * safeDensity)
                } else {
                    max(waveMaxY + tightSpineClear, anchorY + waveClearPx * 0.42f)
                }.coerceIn(upperSafeTopY, lowerSafeBottomY)

                val compactCap = min(30f * safeDensity, max(waveClearPx * 1.65f, candTail * 0.72f))
                val vaultCap = 54f * safeDensity
                val upperCompactTop = max(upperSafeTopY, min(anchorWaveY - compactCap, upperInnerFloor))
                val upperVaultTop = max(upperSafeTopY, min(anchorWaveY - vaultCap, upperCompactTop))
                val lowerCompactBot = min(lowerSafeBottomY, max(anchorWaveY + compactCap, lowerInnerFloor))
                val lowerVaultBot = min(lowerSafeBottomY, max(anchorWaveY + vaultCap, lowerCompactBot))

                val compactSteps = 12
                val vaultSteps = 5
                val upperCandidates = buildList(compactSteps + vaultSteps + 2) {
                    for (i in 0..compactSteps) {
                        val f = i.toFloat() / compactSteps
                        add(upperInnerFloor + (upperCompactTop - upperInnerFloor) * f)
                    }
                    if (upperVaultTop < upperCompactTop - 1f * safeDensity) {
                        for (i in 1..vaultSteps) {
                            val f = i.toFloat() / vaultSteps
                            add(upperCompactTop + (upperVaultTop - upperCompactTop) * f)
                        }
                    }
                }
                val lowerCandidates = buildList(compactSteps + vaultSteps + 2) {
                    for (i in 0..compactSteps) {
                        val f = i.toFloat() / compactSteps
                        add(lowerInnerFloor + (lowerCompactBot - lowerInnerFloor) * f)
                    }
                    if (lowerVaultBot > lowerCompactBot + 1f * safeDensity) {
                        for (i in 1..vaultSteps) {
                            val f = i.toFloat() / vaultSteps
                            add(lowerCompactBot + (lowerVaultBot - lowerCompactBot) * f)
                        }
                    }
                }
                val candidates = if (preferUpper) upperCandidates + lowerCandidates else lowerCandidates + upperCandidates
                val preferredCount = if (preferUpper) upperCandidates.size else lowerCandidates.size

                for ((candIdx, candY) in candidates.withIndex()) {
                    val isPreferredHalf = candIdx < preferredCount

                    // 1. Main wave spine crossing (FATAL) vs proximity
                    var waveCrossings = 0
                    var waveProxHits = 0
                    if (abs(anchorSideDelta) > poleDeltaEps && anchorSideDelta * (candY - anchorWaveY) < 0f) {
                        waveCrossings += 4
                    }
                    var prevWaveDiff: Float? = if (abs(anchorSideDelta) > 2f * safeDensity) anchorSideDelta else null
                    for (s in 1..18) {
                        val tx = x0 + (x1 - x0) * (s / 18f)
                        if (abs(tx - anchorX) < waveStartClear) continue
                        val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                        val diff = py - evalWaveY(tx)
                        if (prevWaveDiff != null && prevWaveDiff * diff < 0f) {
                            waveCrossings++
                        } else if (abs(diff) < waveClearPx * 0.50f) {
                            waveProxHits++
                        }
                        if (abs(diff) > 0.35f) prevWaveDiff = diff
                    }

                    // 2. STRICT zero-blind-spot anti-crossing check against ALL visible regular Star Bridges!
                    var bridgeCrossings = 0
                    var bridgeProxHits = 0
                    val candMinY = min(anchorY, candY) - bridgeAvoidPx
                    val candMaxY = max(anchorY, candY) + bridgeAvoidPx
                    for (reg in regularBridges) {
                        if (if (horizonArchFactor > 0.5f) reg.isOverflowFolded else reg.arc.isOverflowFolded) continue
                        if (x1 < reg.sx - 2f * safeDensity || x0 > reg.ex + 2f * safeDensity) continue
                        if (!reg.isDemotedToTrack && horizonArchFactor > 0.99f && (candMaxY < reg.minY || candMinY > reg.maxY)) continue
                        val o0 = max(x0, reg.sx)
                        val o1 = min(x1, reg.ex)
                        val sharesAnchorPin = (abs(reg.sx - anchorX) < 3f * safeDensity && abs(reg.sy - anchorY) < 4f * safeDensity) ||
                            (abs(reg.ex - anchorX) < 3f * safeDensity && abs(reg.ey - anchorY) < 4f * safeDensity)
                        val pinSkip = if (sharesAnchorPin) sharedPinClear else 0f
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        val samples = 24
                        for (s in 0..samples) {
                            val tx = o0 + (o1 - o0) * (s.toFloat() / samples)
                            if (pinSkip > 0f && abs(tx - anchorX) < pinSkip) continue
                            val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                            val ry = evalHorizontalBridgeY(reg, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                            val diff = py - ry
                            if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                crossed = true
                                break
                            }
                            if (abs(diff) < bridgeAvoidPx) {
                                if (!sharesAnchorPin || abs(tx - anchorX) >= waveStartClear) {
                                    tooClose = true
                                }
                            }
                            if (abs(diff) > 0.4f) {
                                prevClearDiff = diff
                            }
                        }
                        if (crossed) bridgeCrossings++ else if (tooClose) bridgeProxHits++
                    }

                    // 3. Avoid crossing previously placed long-span portals
                    var portalCrossings = 0
                    var portalProxHits = 0
                    for (other in placed) {
                        if (x1 < other.x0 - 4f * safeDensity || x0 > other.x1 + 4f * safeDensity) continue
                        val o0 = max(x0, other.x0)
                        val o1 = min(x1, other.x1)
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        val sameAnchor = abs(anchorX - other.anchorX) < 3f * safeDensity &&
                            abs(anchorY - other.anchorY) < 3f * safeDensity
                        val pinSkip = if (sameAnchor) sharedPinClear else 0f
                        for (s in 0..16) {
                            val tx = o0 + (o1 - o0) * (s / 16f)
                            if (pinSkip > 0f && abs(tx - anchorX) < pinSkip) continue
                            val py1 = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                            val py2 = evalQuarterArchPortalY(tx, other.anchorX, other.anchorY, other.laneY, other.tailLen, other.isStart)
                            val diff = py1 - py2
                            if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                crossed = true
                                break
                            }
                            if (abs(diff) < bridgeAvoidPx && (!sameAnchor || abs(tx - anchorX) >= waveStartClear)) {
                                tooClose = true
                            }
                            if (abs(diff) > 0.4f) {
                                prevClearDiff = diff
                            }
                        }
                        if (crossed) portalCrossings++ else if (tooClose) portalProxHits++
                    }

                    // 4. Avoid other time nodes / simultaneous capsules
                    var nodeHits = 0
                    for (obs in nodeObstacles) {
                        if (abs(obs.x - anchorX) < 4f * safeDensity) continue
                        if (obs.x + obs.halfW + nodePadX < x0 || obs.x - obs.halfW - nodePadX > x1) continue
                        val py = evalQuarterArchPortalY(obs.x, anchorX, anchorY, candY, candTail, isStart)
                        if (abs(py - obs.y) < obs.halfH + nodePadY) nodeHits++
                    }

                    val riseFromSpineDp = abs(candY - anchorWaveY) / safeDensity
                    val jumpHeightDp = abs(candY - anchorY) / safeDensity
                    val vaultExcessPenalty = if (riseFromSpineDp > 30.5f) {
                        35_000f + (riseFromSpineDp - 30.5f) * 200f
                    } else 0f
                    val sidePenalty = if (isPreferredHalf) 0f else if (strictSideBias) 18_000f else 450f
                    val tailShrinkPenalty = (1f - tFactor) * 42f
                    val totalCrossings = waveCrossings + portalCrossings + bridgeCrossings
                    val penalty = waveCrossings * 600_000f +
                        portalCrossings * 340_000f +
                        bridgeCrossings * 240_000f +
                        nodeHits * 80_000f +
                        waveProxHits * 20_000f +
                        sidePenalty +
                        portalProxHits * 15_000f +
                        bridgeProxHits * 11_000f +
                        vaultExcessPenalty +
                        tailShrinkPenalty +
                        jumpHeightDp * 0.8f

                    if (penalty < bestPenalty) {
                        bestPenalty = penalty
                        bestLaneY = candY
                        bestTail = candTail
                        bestFade = candFade
                        bestCrossings = totalCrossings
                    }
                }
            }
            return PortalPick(bestLaneY, bestTail, bestFade, bestCrossings, bestPenalty)
        }

        return longArcs.mapNotNull { arc ->
            val sp = startPoints[arc.taskId] ?: return@mapNotNull null
            val ep = endPoints[arc.taskId] ?: return@mapNotNull null
            val swapped = sp.x > ep.x
            val sx = min(sp.x, ep.x)
            val ex = max(sp.x, ep.x)
            var sy = if (!swapped) sp.y else ep.y
            var ey = if (!swapped) ep.y else sp.y
            val spanW = ex - sx
            if (spanW < minSpanPx) return@mapNotNull null

            val maxStartTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, nextGapAfter(sx) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))
            val maxEndTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, prevGapBefore(ex) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))
            val minAllowedTail = min(minTailLenPx * 0.48f, spanW * 0.16f).coerceAtLeast(13f * safeDensity)

            fun solveEndWithFallback(
                anchorX: Float,
                primaryY: Float,
                altY: Float?,
                maxTail: Float,
                isStart: Boolean,
                wavePos: WavePosition
            ): Pair<Float, PortalPick> {
                val primaryDelta = primaryY - evalWaveY(anchorX)
                val primaryHasPole = abs(primaryDelta) > poleDeltaEps
                val primaryPreferUpper = when {
                    primaryHasPole -> primaryDelta < 0f
                    horizonArchFactor < 0.5f -> wavePos == WavePosition.PEAK
                    else -> true
                }
                val primaryPick = pickZeroCrossingPortal(
                    anchorX = anchorX,
                    anchorY = primaryY,
                    maxTailLen = maxTail,
                    minAllowedTail = minAllowedTail.coerceAtMost(maxTail),
                    isStart = isStart,
                    preferUpper = primaryPreferUpper,
                    strictSideBias = primaryHasPole || horizonArchFactor < 0.5f
                )
                // If this capsule pole is walled in with unavoidable crossings, test the capsule's opposite pole!
                if (primaryPick.totalCrossings > 0 && altY != null && abs(altY - primaryY) > poleDeltaEps) {
                    val altDelta = altY - evalWaveY(anchorX)
                    val altHasPole = abs(altDelta) > poleDeltaEps
                    val altPreferUpper = if (altHasPole) altDelta < 0f else !primaryPreferUpper
                    val altPick = pickZeroCrossingPortal(
                        anchorX = anchorX,
                        anchorY = altY,
                        maxTailLen = maxTail,
                        minAllowedTail = minAllowedTail.coerceAtMost(maxTail),
                        isStart = isStart,
                        preferUpper = altPreferUpper,
                        strictSideBias = altHasPole || horizonArchFactor < 0.5f
                    )
                    if (altPick.totalCrossings < primaryPick.totalCrossings) {
                        return altY to altPick
                    }
                }
                return primaryY to primaryPick
            }

            val altStartPt = if (!swapped) alternateStartPoints[arc.taskId] else alternateEndPoints[arc.taskId]
            val altEndPt = if (!swapped) alternateEndPoints[arc.taskId] else alternateStartPoints[arc.taskId]

            val (resolvedSy, startPick) = solveEndWithFallback(
                anchorX = sx,
                primaryY = sy,
                altY = altStartPt?.y,
                maxTail = maxStartTail,
                isStart = true,
                wavePos = arc.startWavePosition
            )
            sy = resolvedSy
            placed.add(PlacedSegment(sx, sy, sx, sx + startPick.tailLen + startPick.fadeTip, startPick.laneY, startPick.tailLen, isStart = true))

            val (resolvedEy, endPick) = solveEndWithFallback(
                anchorX = ex,
                primaryY = ey,
                altY = altEndPt?.y,
                maxTail = maxEndTail,
                isStart = false,
                wavePos = arc.endWavePosition
            )
            ey = resolvedEy
            placed.add(PlacedSegment(ex, ey, ex - endPick.tailLen - endPick.fadeTip, ex, endPick.laneY, endPick.tailLen, isStart = false))

            ResolvedHorizontalPortal(
                arc = arc,
                sx = sx,
                sy = sy,
                ex = ex,
                ey = ey,
                startLaneY = startPick.laneY,
                startTailLen = startPick.tailLen,
                endLaneY = endPick.laneY,
                endTailLen = endPick.tailLen,
                fadeTipPx = fadeTipPx,
                focusedLaneY = upperSafeTopY,
                startFadeTipPx = startPick.fadeTip,
                endFadeTipPx = endPick.fadeTip
            )
        }
    }

    /**
     * Solves zero-crossing vertical long-span quarter-arch portals across fine-grained left-sky X lanes.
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
        evalWaveX: (Float) -> Float,
        nodeObstacles: List<NodeObstacle> = emptyList(),
        densityScale: Float = 1f
    ): List<ResolvedVerticalPortal> {
        if (longArcs.isEmpty()) return emptyList()
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val minGapFloor = 36f * safeDensity
        val minSpanPx = 24f * safeDensity
        val waveStartClear = 12f * safeDensity
        val sharedPinClear = 4f * safeDensity
        val nodePad = 6f * safeDensity

        data class PlacedVSeg(
            val anchorY: Float,
            val anchorX: Float,
            val y0: Float,
            val y1: Float,
            val laneX: Float,
            val tailLen: Float,
            val isStart: Boolean
        )

        data class VPortalPick(
            val laneX: Float,
            val tailLen: Float,
            val fadeTip: Float
        )

        val placed = mutableListOf<PlacedVSeg>()

        fun nextGapAfter(y: Float): Float {
            val next = sortedColumnYs.firstOrNull { it > y + 4f * safeDensity } ?: return 9999f * safeDensity
            return (next - y).coerceAtLeast(minGapFloor)
        }

        fun prevGapBefore(y: Float): Float {
            val prev = sortedColumnYs.lastOrNull { it < y - 4f * safeDensity } ?: return 9999f * safeDensity
            return (y - prev).coerceAtLeast(minGapFloor)
        }

        fun pickZeroCrossingVPortal(
            anchorY: Float,
            anchorX: Float,
            maxTailLen: Float,
            minAllowedTail: Float,
            isStart: Boolean
        ): VPortalPick {
            val tailFactors = listOf(1.0f, 0.82f, 0.66f, 0.50f, 0.36f)
            var bestX = (anchorX - waveClearPx).coerceAtLeast(safeLeftX)
            var bestTail = maxTailLen
            var bestFade = fadeTipPx
            var bestPenalty = Float.POSITIVE_INFINITY

            for (tFactor in tailFactors) {
                val candTail = (maxTailLen * tFactor).coerceAtLeast(minAllowedTail)
                val candFade = (fadeTipPx * (candTail / maxTailLen.coerceAtLeast(1f)).coerceIn(0.45f, 1.0f))
                    .coerceAtLeast(min(fadeTipPx, 4.5f * safeDensity))
                val y0 = if (isStart) anchorY else anchorY - candTail - candFade
                val y1 = if (isStart) anchorY + candTail + candFade else anchorY

                val anchorWaveX = evalWaveX(anchorY)
                var waveMinX = anchorWaveX
                for (s in 0..12) {
                    val ty = y0 + (y1 - y0) * (s / 12f)
                    val wx = evalWaveX(ty)
                    if (wx < waveMinX) waveMinX = wx
                }
                val tightSpineClear = max(5.5f * safeDensity, waveClearPx * 0.45f)
                val safeRight = min(waveMinX - tightSpineClear, anchorX - waveClearPx * 0.42f)
                    .coerceAtLeast(safeLeftX)
                val compactCap = min(30f * safeDensity, max(waveClearPx * 1.65f, candTail * 0.72f))
                val vaultCap = 54f * safeDensity
                val leftCompactBound = max(safeLeftX, min(anchorWaveX - compactCap, safeRight))
                val leftVaultBound = max(safeLeftX, min(anchorWaveX - vaultCap, leftCompactBound))
                val compactSteps = 12
                val vaultSteps = 5
                val candXs = buildList(compactSteps + vaultSteps + 2) {
                    for (i in 0..compactSteps) {
                        val f = i.toFloat() / compactSteps
                        add(safeRight + (leftCompactBound - safeRight) * f)
                    }
                    if (leftVaultBound < leftCompactBound - 1f * safeDensity) {
                        for (i in 1..vaultSteps) {
                            val f = i.toFloat() / vaultSteps
                            add(leftCompactBound + (leftVaultBound - leftCompactBound) * f)
                        }
                    }
                }

                for (candX in candXs) {
                    var waveCrossings = 0
                    var waveProxHits = 0
                    var prevWaveDiff: Float? = null
                    for (s in 1..18) {
                        val ty = y0 + (y1 - y0) * (s / 18f)
                        if (abs(ty - anchorY) < waveStartClear) continue
                        val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                        val diff = px - evalWaveX(ty)
                        if (prevWaveDiff != null && prevWaveDiff * diff < 0f) {
                            waveCrossings++
                        } else if (abs(diff) < waveClearPx * 0.50f) {
                            waveProxHits++
                        }
                        if (abs(diff) > 0.35f) prevWaveDiff = diff
                    }

                    var bridgeCrossings = 0
                    var bridgeProxHits = 0
                    val candMinX = min(anchorX, candX) - bridgeAvoidPx
                    val candMaxX = max(anchorX, candX) + bridgeAvoidPx
                    for (reg in regularBridges) {
                        if (if (horizonArchFactor > 0.5f) reg.isOverflowFolded else reg.arc.isOverflowFolded) continue
                        if (y1 < reg.sy - 2f * safeDensity || y0 > reg.ey + 2f * safeDensity) continue
                        if (!reg.isDemotedToTrack && horizonArchFactor > 0.99f && (candMaxX < reg.minX || candMinX > reg.maxX)) continue
                        val o0 = max(y0, reg.sy)
                        val o1 = min(y1, reg.ey)
                        val sharesAnchorPin = (abs(reg.sy - anchorY) < 3f * safeDensity && abs(reg.sx - anchorX) < 4f * safeDensity) ||
                            (abs(reg.ey - anchorY) < 3f * safeDensity && abs(reg.ex - anchorX) < 4f * safeDensity)
                        val pinSkip = if (sharesAnchorPin) sharedPinClear else 0f
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        val samples = 24
                        for (s in 0..samples) {
                            val ty = o0 + (o1 - o0) * (s.toFloat() / samples)
                            if (pinSkip > 0f && abs(ty - anchorY) < pinSkip) continue
                            val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                            val rx = evalVerticalBridgeX(reg, ty, horizonArchFactor, regularLaneStepPx, evalWaveX)
                            val diff = px - rx
                            if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                crossed = true
                                break
                            }
                            if (abs(diff) < bridgeAvoidPx && (!sharesAnchorPin || abs(ty - anchorY) >= waveStartClear)) {
                                tooClose = true
                            }
                            if (abs(diff) > 0.4f) {
                                prevClearDiff = diff
                            }
                        }
                        if (crossed) bridgeCrossings++ else if (tooClose) bridgeProxHits++
                    }

                    var portalCrossings = 0
                    var portalProxHits = 0
                    for (other in placed) {
                        if (y1 < other.y0 - 4f * safeDensity || y0 > other.y1 + 4f * safeDensity) continue
                        val o0 = max(y0, other.y0)
                        val o1 = min(y1, other.y1)
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        val sameAnchor = abs(anchorY - other.anchorY) < 3f * safeDensity
                        val pinSkip = if (sameAnchor) sharedPinClear else 0f
                        for (s in 0..16) {
                            val ty = o0 + (o1 - o0) * (s / 16f)
                            if (pinSkip > 0f && abs(ty - anchorY) < pinSkip) continue
                            val px1 = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                            val px2 = evalQuarterArchVerticalPortalX(ty, other.anchorY, other.anchorX, other.laneX, other.tailLen, other.isStart)
                            val diff = px1 - px2
                            if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                crossed = true
                                break
                            }
                            if (abs(diff) < bridgeAvoidPx && (!sameAnchor || abs(ty - anchorY) >= waveStartClear)) {
                                tooClose = true
                            }
                            if (abs(diff) > 0.4f) {
                                prevClearDiff = diff
                            }
                        }
                        if (crossed) portalCrossings++ else if (tooClose) portalProxHits++
                    }

                    var nodeHits = 0
                    for (obs in nodeObstacles) {
                        if (abs(obs.y - anchorY) < 4f * safeDensity) continue
                        if (obs.y + obs.halfH + nodePad < y0 || obs.y - obs.halfH - nodePad > y1) continue
                        val px = evalQuarterArchVerticalPortalX(obs.y, anchorY, anchorX, candX, candTail, isStart)
                        if (abs(px - obs.x) < obs.halfW + nodePad) nodeHits++
                    }

                    val riseFromSpineDp = abs(candX - anchorWaveX) / safeDensity
                    val vaultExcessPenalty = if (riseFromSpineDp > 30.5f) {
                        35_000f + (riseFromSpineDp - 30.5f) * 200f
                    } else 0f
                    val jumpWidthPx = abs(candX - anchorX)
                    val penalty = waveCrossings * 600_000f +
                        portalCrossings * 340_000f +
                        bridgeCrossings * 240_000f +
                        nodeHits * 80_000f +
                        waveProxHits * 20_000f +
                        portalProxHits * 15_000f +
                        bridgeProxHits * 11_000f +
                        vaultExcessPenalty +
                        (1f - tFactor) * 42f +
                        (jumpWidthPx / safeDensity) * 0.8f

                    if (penalty < bestPenalty) {
                        bestPenalty = penalty
                        bestX = candX
                        bestTail = candTail
                        bestFade = candFade
                    }
                }
            }
            return VPortalPick(bestX, bestTail, bestFade)
        }

        return longArcs.mapNotNull { arc ->
            val sp = startPoints[arc.taskId] ?: return@mapNotNull null
            val ep = endPoints[arc.taskId] ?: return@mapNotNull null
            val sy = min(sp.y, ep.y)
            val ey = max(sp.y, ep.y)
            val sx = if (sp.y <= ep.y) sp.x else ep.x
            val ex = if (sp.y <= ep.y) ep.x else sp.x
            val spanH = ey - sy
            if (spanH < minSpanPx) return@mapNotNull null

            val maxStartTail = baseTailLenPx
                .coerceAtMost(min(spanH * 0.24f, nextGapAfter(sy) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanH * 0.28f))
            val maxEndTail = baseTailLenPx
                .coerceAtMost(min(spanH * 0.24f, prevGapBefore(ey) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanH * 0.28f))
            val minAllowedTail = min(minTailLenPx * 0.48f, spanH * 0.16f).coerceAtLeast(13f * safeDensity)

            val startPick = pickZeroCrossingVPortal(sy, sx, maxStartTail, minAllowedTail.coerceAtMost(maxStartTail), isStart = true)
            placed.add(PlacedVSeg(sy, sx, sy, sy + startPick.tailLen + startPick.fadeTip, startPick.laneX, startPick.tailLen, isStart = true))

            val endPick = pickZeroCrossingVPortal(ey, ex, maxEndTail, minAllowedTail.coerceAtMost(maxEndTail), isStart = false)
            placed.add(PlacedVSeg(ey, ex, ey - endPick.tailLen - endPick.fadeTip, ey, endPick.laneX, endPick.tailLen, isStart = false))

            ResolvedVerticalPortal(
                arc = arc,
                sy = sy,
                sx = sx,
                ey = ey,
                ex = ex,
                startLaneX = startPick.laneX,
                startTailLen = startPick.tailLen,
                endLaneX = endPick.laneX,
                endTailLen = endPick.tailLen,
                fadeTipPx = fadeTipPx,
                focusedLaneX = safeLeftX,
                startFadeTipPx = startPick.fadeTip,
                endFadeTipPx = endPick.fadeTip
            )
        }
    }

    /**
     * Optimal O(N) Pool-Adjacent-Violators (Isotonic Regression) 1D Card Non-Overlap Resolver.
     * - Mathematically minimizes L2 tether displacement (centers every colliding card cluster symmetrically
     *   over its nodes, slashing curved tether bend distances in half!)
     * - STRICTLY guarantees left[i] >= left[i - 1] + cardWidthPx + minGapPx (ZERO overlap at ANY zoom!)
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
        val requiredSpan = (n - 1) * step
        val effectiveMaxLeft = max(maxLeftPx, minLeftPx + requiredSpan)

        // Transform constrained non-overlap into isotonic regression on z_i = desiredLeft_i - i * step
        val blockStart = IntArray(n)
        val blockEnd = IntArray(n)
        val blockMean = FloatArray(n)
        var stackSize = 0

        for (i in 0 until n) {
            val z = (desiredCentersX[i] - cardWidthPx * 0.5f) - i * step
            blockStart[stackSize] = i
            blockEnd[stackSize] = i
            blockMean[stackSize] = z
            stackSize++

            while (stackSize >= 2 && blockMean[stackSize - 2] > blockMean[stackSize - 1]) {
                val a = stackSize - 2
                val b = stackSize - 1
                val countA = blockEnd[a] - blockStart[a] + 1
                val countB = blockEnd[b] - blockStart[b] + 1
                blockMean[a] = (blockMean[a] * countA + blockMean[b] * countB) / (countA + countB)
                blockEnd[a] = blockEnd[b]
                stackSize--
            }
        }

        val lefts = FloatArray(n)
        for (b in 0 until stackSize) {
            val m = blockMean[b]
            for (i in blockStart[b]..blockEnd[b]) {
                lefts[i] = m + i * step
            }
        }

        // Clamp against left boundary while strictly preserving step spacing
        if (lefts[0] < minLeftPx) {
            lefts[0] = minLeftPx
            for (i in 1 until n) {
                val minAllowed = lefts[i - 1] + step
                if (lefts[i] < minAllowed) lefts[i] = minAllowed
            }
        }
        // Clamp against right boundary ONLY without ever violating left boundary / non-overlap!
        if (lefts[n - 1] > effectiveMaxLeft) {
            lefts[n - 1] = effectiveMaxLeft
            for (i in n - 2 downTo 0) {
                val maxAllowed = lefts[i + 1] - step
                if (lefts[i] > maxAllowed) lefts[i] = maxAllowed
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
     * Strict 2D Zero-Occlusion Horizontal Pill Placer with dense 4px curve sampling,
     * exact cubic Bezier tether avoidance, and focused long-span sky-link avoidance.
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
        private val evalWaveY: (Float) -> Float,
        private val focusedLongPortalTaskId: Long? = null,
        private val densityScale: Float = 1f
    ) {
        private val placed = mutableListOf<GeoRect>()
        private val safeDensity = densityScale.coerceAtLeast(0.75f)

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

            // 4. Card docking tethers (exact straight OR cubic Bezier S-curve sampling!)
            val txLeft = rect.left - tetherPadXPx
            val txRight = rect.right + tetherPadXPx
            val tyTop = rect.top - tetherPadYPx
            val tyBottom = rect.bottom + tetherPadYPx
            for (t in tethers) {
                val minTX = min(t.beakX, t.nodeX)
                val maxTX = max(t.beakX, t.nodeX)
                val minTY = min(t.beakY, t.nodeY)
                val maxTY = max(t.beakY, t.nodeY)
                if (txRight < minTX || txLeft > maxTX || tyBottom < minTY || tyTop > maxTY) continue
                if (abs(t.beakX - t.nodeX) < 1.5f) {
                    return true
                }
                // Sample exact cubic Bezier: P0=(beakX, beakY), P1=(beakX, bendY), P2=(nodeX, bendY), P3=(nodeX, nodeY)
                val bendY = t.beakY + (t.nodeY - t.beakY) * t.bendFrac
                val steps = 14
                for (s in 0..steps) {
                    val u = s.toFloat() / steps
                    val omt = 1f - u
                    val omt2 = omt * omt
                    val u2 = u * u
                    val bx = (omt2 * omt + 3f * omt2 * u) * t.beakX + (3f * omt * u2 + u2 * u) * t.nodeX
                    val by = omt2 * omt * t.beakY + 3f * omt2 * u * bendY + 3f * omt * u2 * bendY + u2 * u * t.nodeY
                    if (bx in txLeft..txRight && by in tyTop..tyBottom) {
                        return true
                    }
                }
            }

            // 5. Main wave spine (density-scaled 4dp sampling)
            val sampleStep = max(4f, 4f * safeDensity)
            val spineY0 = rect.top - spinePadPx
            val spineY1 = rect.bottom + spinePadPx
            val spineSteps = max(6, ceil((rect.width + spinePadPx * 2f) / sampleStep).toInt())
            val sx0 = rect.left - spinePadPx * 0.5f
            val sx1 = rect.right + spinePadPx * 0.5f
            for (s in 0..spineSteps) {
                val wx = sx0 + (sx1 - sx0) * (s.toFloat() / spineSteps)
                if (evalWaveY(wx) in spineY0..spineY1) return true
            }

            // 6. Regular Star Bridges (fast Y-AABB rejection + density-scaled sampling)
            val bx0 = rect.left - bridgePadPx
            val bx1 = rect.right + bridgePadPx
            val by0 = rect.top - bridgePadPx
            val by1 = rect.bottom + bridgePadPx
            for (reg in regularBridges) {
                if (if (horizonArchFactor > 0.5f) reg.isOverflowFolded else reg.arc.isOverflowFolded) continue
                if (bx1 < reg.sx || bx0 > reg.ex) continue
                if (!reg.isDemotedToTrack && horizonArchFactor > 0.99f && (by1 < reg.minY || by0 > reg.maxY)) continue
                val s0 = max(bx0, reg.sx)
                val s1 = min(bx1, reg.ex)
                val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                for (s in 0..steps) {
                    val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                    val ry = evalHorizontalBridgeY(reg, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                    if (ry in by0..by1) return true
                }
            }

            // 7. Long-span unclosed portals + focused long-span curved sky link
            for (p in longPortals) {
                val sEnd = p.sx + p.startTailLen + p.startFadeTipPx
                if (bx1 >= p.sx && bx0 <= sEnd) {
                    val pMinY = min(p.sy, p.startLaneY)
                    val pMaxY = max(p.sy, p.startLaneY)
                    if (by1 >= pMinY && by0 <= pMaxY) {
                        val s0 = max(bx0, p.sx)
                        val s1 = min(bx1, sEnd)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val py = evalQuarterArchPortalY(tx, p.sx, p.sy, p.startLaneY, p.startTailLen, isStart = true)
                            if (py in by0..by1) return true
                        }
                    }
                }
                val eStart = p.ex - p.endTailLen - p.endFadeTipPx
                if (bx1 >= eStart && bx0 <= p.ex) {
                    val pMinY = min(p.ey, p.endLaneY)
                    val pMaxY = max(p.ey, p.endLaneY)
                    if (by1 >= pMinY && by0 <= pMaxY) {
                        val s0 = max(bx0, eStart)
                        val s1 = min(bx1, p.ex)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val py = evalQuarterArchPortalY(tx, p.ex, p.ey, p.endLaneY, p.endTailLen, isStart = false)
                            if (py in by0..by1) return true
                        }
                    }
                }
                if (focusedLongPortalTaskId != null && p.arc.taskId == focusedLongPortalTaskId) {
                    if (bx1 >= p.sx && bx0 <= p.ex) {
                        val s0 = max(bx0, p.sx)
                        val s1 = min(bx1, p.ex)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val tx = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val fy = evalFocusedLongLinkY(tx, p.sx, p.sy, p.ex, p.ey, p.focusedLaneY)
                            if (fy in by0..by1) return true
                        }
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

            val nowLinePad = 5f * safeDensity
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

                val hitsNowLine = abs(pt.x - nowXPx) < halfW + nowLinePad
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
     * Strict 2D Zero-Occlusion Vertical Pill Placer with dense 4px curve sampling
     * and focused long-span sky-link avoidance.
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
        private val evalWaveX: (Float) -> Float,
        private val focusedLongPortalTaskId: Long? = null,
        private val densityScale: Float = 1f
    ) {
        private val placed = mutableListOf<GeoRect>()
        private val safeDensity = densityScale.coerceAtLeast(0.75f)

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

            val filamentPadX = 4f * safeDensity
            for (f in filaments) {
                if (f.y in (rect.top - filamentPadYPx)..(rect.bottom + filamentPadYPx) &&
                    rect.right > f.xLeft - filamentPadX &&
                    rect.left < f.xRight + filamentPadX
                ) {
                    return true
                }
            }

            val sampleStep = max(4f, 4f * safeDensity)
            val spineX0 = rect.left - spinePadPx
            val spineX1 = rect.right + spinePadPx
            val sy0 = rect.top - spinePadPx * 0.5f
            val sy1 = rect.bottom + spinePadPx * 0.5f
            val spineSteps = max(6, ceil((sy1 - sy0) / sampleStep).toInt())
            for (s in 0..spineSteps) {
                val wy = sy0 + (sy1 - sy0) * (s.toFloat() / spineSteps)
                if (evalWaveX(wy) in spineX0..spineX1) return true
            }

            val bx0 = rect.left - bridgePadPx
            val bx1 = rect.right + bridgePadPx
            val by0 = rect.top - bridgePadPx
            val by1 = rect.bottom + bridgePadPx
            for (reg in regularBridges) {
                if (if (horizonArchFactor > 0.5f) reg.isOverflowFolded else reg.arc.isOverflowFolded) continue
                if (by1 < reg.sy || by0 > reg.ey) continue
                if (!reg.isDemotedToTrack && horizonArchFactor > 0.99f && (bx1 < reg.minX || bx0 > reg.maxX)) continue
                val s0 = max(by0, reg.sy)
                val s1 = min(by1, reg.ey)
                val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                for (s in 0..steps) {
                    val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                    val rx = evalVerticalBridgeX(reg, ty, horizonArchFactor, regularLaneStepPx, evalWaveX)
                    if (rx in bx0..bx1) return true
                }
            }

            for (p in longPortals) {
                val sEnd = p.sy + p.startTailLen + p.startFadeTipPx
                if (by1 >= p.sy && by0 <= sEnd) {
                    val pMinX = min(p.sx, p.startLaneX)
                    val pMaxX = max(p.sx, p.startLaneX)
                    if (bx1 >= pMinX && bx0 <= pMaxX) {
                        val s0 = max(by0, p.sy)
                        val s1 = min(by1, sEnd)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val px = evalQuarterArchVerticalPortalX(ty, p.sy, p.sx, p.startLaneX, p.startTailLen, isStart = true)
                            if (px in bx0..bx1) return true
                        }
                    }
                }
                val eStart = p.ey - p.endTailLen - p.endFadeTipPx
                if (by1 >= eStart && by0 <= p.ey) {
                    val pMinX = min(p.ex, p.endLaneX)
                    val pMaxX = max(p.ex, p.endLaneX)
                    if (bx1 >= pMinX && bx0 <= pMaxX) {
                        val s0 = max(by0, eStart)
                        val s1 = min(by1, p.ey)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val px = evalQuarterArchVerticalPortalX(ty, p.ey, p.ex, p.endLaneX, p.endTailLen, isStart = false)
                            if (px in bx0..bx1) return true
                        }
                    }
                }
                if (focusedLongPortalTaskId != null && p.arc.taskId == focusedLongPortalTaskId) {
                    if (by1 >= p.sy && by0 <= p.ey) {
                        val s0 = max(by0, p.sy)
                        val s1 = min(by1, p.ey)
                        val steps = max(6, ceil((s1 - s0) / sampleStep).toInt())
                        for (s in 0..steps) {
                            val ty = s0 + (s1 - s0) * (s.toFloat() / steps)
                            val fx = evalFocusedLongLinkX(ty, p.sy, p.sx, p.ey, p.ex, p.focusedLaneX)
                            if (fx in bx0..bx1) return true
                        }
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
            avoidNowLine: Boolean = true,
            allowNowLineFallback: Boolean = true
        ): GeoPoint? {
            val halfW = widthPx * 0.5f
            val halfH = heightPx * 0.5f
            if (corridorMinX + widthPx > corridorMaxX) return null

            val nowLinePad = 5f * safeDensity
            var bestClean: GeoPoint? = null
            var bestCleanDist = Float.POSITIVE_INFINITY
            var bestNowFallback: GeoPoint? = null
            var bestNowDist = Float.POSITIVE_INFINITY

            for (pt in candidates) {
                val rect = GeoRect(pt.x - halfW, pt.y - halfH, pt.x + halfW, pt.y + halfH)
                if (hasHardCollision(rect)) continue
                val hitsNowLine = avoidNowLine && abs(pt.y - nowYPx) < halfH + nowLinePad
                val dist = hypot(pt.x - anchor.x, pt.y - anchor.y)
                if (!hitsNowLine) {
                    if (dist < bestCleanDist) {
                        bestCleanDist = dist
                        bestClean = pt
                    }
                } else if (allowNowLineFallback) {
                    if (dist < bestNowDist) {
                        bestNowDist = dist
                        bestNowFallback = pt
                    }
                }
            }
            val chosen = bestClean ?: bestNowFallback ?: return null
            placed.add(GeoRect(chosen.x - halfW, chosen.y - halfH, chosen.x + halfW, chosen.y + halfH))
            return chosen
        }
    }

    /**
     * Computes the v8.1.0 Dynamic Zoom-Coupled Golden Window with ±10% hysteresis,
     * contextual lonely-bridge floor (`50dp`), and viewport-enclosure wall rule parameters:
     * - Upper bound (`maxBridgeSpanPx`): `~0.78 × viewportAxisPx` at `zoom <= 1.0`, tightening smoothly
     *   to `~0.62 × viewportAxisPx` as user stretches toward `2.5x`.
     * - Lower bound (`minBridgeSpanPx`): `max(88dp, 0.165 × viewportAxisPx)` in vertical 2D or
     *   `max(78dp, 0.195 × viewportAxisPx)` in horizontal 2D, rising smoothly when `zoom < 1.0`
     *   (`× (1 + (1 - zoom) * 0.48)`) so shrinking hides short 1/2/3-slot bridges while macro spans bloom.
     */
    fun computeDynamicZoomFilterConfig(
        viewportAxisPx: Float,
        zoomScale: Float,
        densityScale: Float,
        isVertical: Boolean,
        viewportStartPx: Float? = null,
        viewportEndPx: Float? = null
    ): ZoomAdaptiveBridgeFilterConfig {
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val safeViewport = viewportAxisPx.coerceAtLeast(220f * safeDensity)
        val safeZoom = zoomScale.coerceIn(0.32f, 2.50f)

        val baseMin = if (isVertical) {
            max(84f * safeDensity, 0.155f * safeViewport)
        } else {
            max(74f * safeDensity, 0.185f * safeViewport)
        }
        val shrinkBoost = if (safeZoom < 1f) {
            1f + (1f - safeZoom) * 0.55f
        } else {
            1f
        }
        val minSpan = baseMin * shrinkBoost

        val stretchT = ((safeZoom - 1f) / 1.5f).coerceIn(0f, 1f)
        val maxRatio = 1.08f - 0.16f * stretchT // 1.08 at <=1.0x -> 0.92 at 2.5x (hides macro, keeps local!)
        val maxSpan = max(safeViewport * maxRatio, minSpan * 1.45f)

        return ZoomAdaptiveBridgeFilterConfig(
            minBridgeSpanPx = minSpan,
            maxBridgeSpanPx = maxSpan,
            hysteresisRatio = 0.10f,
            lonelyMinSpanPx = 50f * safeDensity,
            viewportStartPx = viewportStartPx,
            viewportEndPx = viewportEndPx,
            viewportEnclosurePadPx = 24f * safeDensity,
            viewportEnclosureSpanRatio = 0.95f
        )
    }

    /**
     * Hysteresis-stabilized zoom window classifier (±10% deadband by default) so pinching near
     * a threshold never causes bridges to strobe in and out of the active Star Bridge pool.
     */
    fun classifySpanWithHysteresis(
        spanPx: Float,
        previousState: ZoomAdaptiveSpanState?,
        config: ZoomAdaptiveBridgeFilterConfig
    ): ZoomAdaptiveSpanState {
        val h = config.hysteresisRatio.coerceIn(0f, 0.35f)
        val minEnter = config.minBridgeSpanPx.coerceAtLeast(1f)
        val minExit = minEnter * (1f - h)
        val maxEnter = max(config.maxBridgeSpanPx, minEnter * 1.4f)
        val maxExit = maxEnter * (1f + h)

        return when (previousState) {
            ZoomAdaptiveSpanState.ACTIVE_BRIDGE -> when {
                spanPx < minExit -> ZoomAdaptiveSpanState.FOLDED_SHORT
                spanPx > maxExit -> ZoomAdaptiveSpanState.HIDDEN_WIDE
                else -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
            }
            ZoomAdaptiveSpanState.FOLDED_SHORT -> when {
                spanPx > maxExit -> ZoomAdaptiveSpanState.HIDDEN_WIDE
                spanPx >= minEnter -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                else -> ZoomAdaptiveSpanState.FOLDED_SHORT
            }
            ZoomAdaptiveSpanState.HIDDEN_WIDE -> when {
                spanPx < minExit -> ZoomAdaptiveSpanState.FOLDED_SHORT
                spanPx <= maxEnter -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                else -> ZoomAdaptiveSpanState.HIDDEN_WIDE
            }
            null -> when {
                spanPx < minEnter -> ZoomAdaptiveSpanState.FOLDED_SHORT
                spanPx > maxEnter -> ZoomAdaptiveSpanState.HIDDEN_WIDE
                else -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
            }
        }
    }

    private data class SpanClassificationPartition(
        val foldedShort: List<WaveSpanArcLayout>,
        val activeRaw: List<WaveSpanArcLayout>,
        val hiddenWide: List<WaveSpanArcLayout>,
        val updatedStates: Map<Long, ZoomAdaptiveSpanState>
    )

    /**
     * Subdivided v8.1.0 Zoom-Adaptive Span Classifier:
     * 1. Focus override: explicitly focused span stays [ZoomAdaptiveSpanState.ACTIVE_BRIDGE].
     * 2. Viewport-Enclosure Wall Rule: non-focused bridge whose BOTH endpoints lie off-screen
     *    (`startPos < visStart - pad && endPos > visEnd + pad`) AND `spanPx > 0.66 × viewportAxisPx`
     *    is classified as [ZoomAdaptiveSpanState.HIDDEN_WIDE] (no disembodied wall across screen).
     * 3. Dynamic zoom-coupled golden window with ±10% hysteresis (`FOLDED_SHORT` / `ACTIVE_BRIDGE` / `HIDDEN_WIDE`).
     * 4. Contextual Lonely-Bridge Protection: if a short bridge has `spanPx in [lonelyMinSpanPx, minBridgeSpanPx)`
     *    AND is completely uncrowded (no larger surviving active bridge overlaps/encloses it AND no surviving
     *    active bridge crosses it), keep it visible as [ZoomAdaptiveSpanState.ACTIVE_BRIDGE]!
     */
    private fun partitionZoomAdaptiveSpans(
        allSpanArcs: List<WaveSpanArcLayout>,
        spanPixelBounds: Map<Long, Pair<Float, Float>>,
        previousStates: Map<Long, ZoomAdaptiveSpanState>,
        filterConfig: ZoomAdaptiveBridgeFilterConfig,
        focusedTaskId: Long?
    ): SpanClassificationPartition {
        data class SpanEntry(
            val arc: WaveSpanArcLayout,
            val lo: Float,
            val hi: Float,
            val spanPx: Float
        )

        val entries = ArrayList<SpanEntry>(allSpanArcs.size)
        val updatedStates = LinkedHashMap<Long, ZoomAdaptiveSpanState>(allSpanArcs.size)

        val visStart = filterConfig.viewportStartPx
        val visEnd = filterConfig.viewportEndPx
        val hasViewport = visStart != null && visEnd != null && visEnd > visStart + 1f
        val viewportSpan = if (hasViewport) (visEnd!! - visStart!!) else 0f
        val enclosurePad = filterConfig.viewportEnclosurePadPx.coerceAtLeast(0f)
        val enclosureMinSpan = viewportSpan * filterConfig.viewportEnclosureSpanRatio
        val h = filterConfig.hysteresisRatio.coerceIn(0f, 0.35f)

        // Pass 1: Focus Override + Viewport-Enclosure Wall Rule + ±10% Hysteresis Window
        for (arc in allSpanArcs) {
            val bounds = spanPixelBounds[arc.taskId]
            val lo = if (bounds != null) min(bounds.first, bounds.second) else 0f
            val hi = if (bounds != null) max(bounds.first, bounds.second) else 0f
            val spanPx = (hi - lo).coerceAtLeast(0f)
            entries.add(SpanEntry(arc, lo, hi, spanPx))

            val isFocused = focusedTaskId != null && arc.taskId == focusedTaskId
            val state = when {
                isFocused && spanPx > 1f -> ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                hasViewport &&
                    lo < visStart!! - enclosurePad &&
                    hi > visEnd!! + enclosurePad &&
                    spanPx > enclosureMinSpan -> ZoomAdaptiveSpanState.HIDDEN_WIDE
                else -> classifySpanWithHysteresis(
                    spanPx = spanPx,
                    previousState = previousStates[arc.taskId],
                    config = filterConfig
                )
            }
            updatedStates[arc.taskId] = state
        }

        // Pass 2: Contextual Lonely-Bridge Protection for uncrowded short bridges in [lonelyMinSpanPx, minBridgeSpanPx)
        val lonelyMin = filterConfig.lonelyMinSpanPx
        if (lonelyMin > 1f) {
            val activeEntries = entries.filterTo(ArrayList()) {
                updatedStates[it.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE
            }
            val lonelyCandidates = entries.filter { entry ->
                if (updatedStates[entry.arc.taskId] != ZoomAdaptiveSpanState.FOLDED_SHORT) return@filter false
                val floor = if (previousStates[entry.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE) {
                    lonelyMin * (1f - h)
                } else {
                    lonelyMin
                }
                entry.spanPx >= floor
            }.sortedWith(
                compareByDescending<SpanEntry> { it.spanPx }
                    .thenBy { it.lo }
                    .thenBy { it.arc.taskId }
            )

            for (cand in lonelyCandidates) {
                val blockedByLargerOverlap = activeEntries.any { other ->
                    other.hi > cand.lo + ENDPOINT_EPS && cand.hi > other.lo + ENDPOINT_EPS &&
                        other.spanPx >= cand.spanPx - ENDPOINT_EPS
                }
                val blockedByCrossing = activeEntries.any { other ->
                    strictlyInterleaves(other.lo, other.hi, cand.lo, cand.hi)
                }
                if (!blockedByLargerOverlap && !blockedByCrossing) {
                    updatedStates[cand.arc.taskId] = ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                    activeEntries.add(cand)
                }
            }
        }

        // Pass 2b: Viewport Local-Shortest Survival Guarantee (prevents 0-bridge empty screen at max zoom!):
        // If NO surviving active bridge currently intersects the visible viewport, rescue the shortest 1–2
        // local spans that have at least one endpoint visible (and span <= 2.35 × viewport) so zooming to
        // maximum ALWAYS hides macro monsters while keeping local short/medium Star Bridges alive!
        if (hasViewport) {
            val vLo = visStart!!
            val vHi = visEnd!!
            val hasVisibleActive = entries.any { entry ->
                updatedStates[entry.arc.taskId] == ZoomAdaptiveSpanState.ACTIVE_BRIDGE &&
                    entry.hi >= vLo && entry.lo <= vHi
            }
            if (!hasVisibleActive) {
                val maxRescueSpan = viewportSpan * 2.35f
                val localHiddenCandidates = entries.filter { entry ->
                    updatedStates[entry.arc.taskId] == ZoomAdaptiveSpanState.HIDDEN_WIDE &&
                        entry.spanPx <= maxRescueSpan &&
                        (entry.lo in vLo..vHi || entry.hi in vLo..vHi)
                }.sortedWith(
                    compareBy<SpanEntry> { it.spanPx }
                        .thenBy { abs((it.lo + it.hi) * 0.5f - (vLo + vHi) * 0.5f) }
                        .thenBy { it.arc.taskId }
                )
                var rescuedCount = 0
                for (cand in localHiddenCandidates) {
                    if (rescuedCount >= 2) break
                    updatedStates[cand.arc.taskId] = ZoomAdaptiveSpanState.ACTIVE_BRIDGE
                    rescuedCount++
                }
            }
        }

        // Pass 3: Partition preserving original arc order
        val foldedShort = ArrayList<WaveSpanArcLayout>()
        val activeRaw = ArrayList<WaveSpanArcLayout>()
        val hiddenWide = ArrayList<WaveSpanArcLayout>()
        for (arc in allSpanArcs) {
            when (updatedStates[arc.taskId]) {
                ZoomAdaptiveSpanState.FOLDED_SHORT -> foldedShort.add(arc)
                ZoomAdaptiveSpanState.ACTIVE_BRIDGE -> activeRaw.add(arc)
                ZoomAdaptiveSpanState.HIDDEN_WIDE, null -> hiddenWide.add(arc)
            }
        }
        return SpanClassificationPartition(foldedShort, activeRaw, hiddenWide, updatedStates)
    }

    /**
     * Zoom-Adaptive Horizontal Star Bridge pipeline:
     * 1. Subdivided classification: dynamic golden window with ±10% hysteresis, Viewport-Enclosure Wall Rule,
     *    and Contextual Lonely-Bridge Protection.
     * 2. Re-runs 2-page planar side & concentric tier assignment ONLY on the surviving active pool ->
     *    when competing wide/short bridges hide, formerly crossing & middle-layer spans AUTOMATICALLY bloom!
     * 3. Runs [resolveHorizontalRegularBridges] on the active pool, strictly enforcing the `<= 2` inner-contained-layers
     *    invariant across ALL zoom levels!
     */
    fun resolveZoomAdaptiveHorizontalSpans(
        allSpanArcs: List<WaveSpanArcLayout>,
        spanPixelBounds: Map<Long, Pair<Float, Float>>,
        previousStates: Map<Long, ZoomAdaptiveSpanState>,
        filterConfig: ZoomAdaptiveBridgeFilterConfig,
        preferredSides: Map<Long, BridgeSide> = emptyMap(),
        resolveAnchorPoints: (WaveSpanArcLayout) -> Pair<GeoPoint, GeoPoint>?,
        centerYPx: Float,
        spineMaxExcursionPx: Float,
        minArchHeightPx: Float,
        maxArchHeightPx: Float,
        minTierGapPx: Float,
        baseShoulderPx: Float,
        minShoulderPx: Float,
        intermediateNodes: List<NodeObstacle>,
        densityScale: Float = 1f,
        nowMillis: Long = 0L,
        focusedTaskId: Long? = null,
        solveSkyBridges: Boolean = true
    ): ZoomAdaptiveHorizontalResult {
        if (allSpanArcs.isEmpty()) {
            return ZoomAdaptiveHorizontalResult(emptyList(), emptyList(), emptyList(), emptyMap())
        }

        val partition = partitionZoomAdaptiveSpans(
            allSpanArcs = allSpanArcs,
            spanPixelBounds = spanPixelBounds,
            previousStates = previousStates,
            filterConfig = filterConfig,
            focusedTaskId = focusedTaskId
        )
        val foldedShort = partition.foldedShort
        val activeRaw = partition.activeRaw
        val hiddenWide = partition.hiddenWide
        val updatedStates = partition.updatedStates

        if (activeRaw.isEmpty()) {
            return ZoomAdaptiveHorizontalResult(emptyList(), foldedShort, hiddenWide, updatedStates)
        }

        if (!solveSkyBridges) {
            // Fast 0-cost path for non-HORIZON_ARC curve styles (Mountain/Tide/Ribbon/Pulse):
            // Skip planar coloring, C2 lamination, and 25-point sky audits completely!
            val lightweight = activeRaw.mapIndexedNotNull { idx, arc ->
                val pts = resolveAnchorPoints(arc) ?: return@mapIndexedNotNull null
                val sx = min(pts.first.x, pts.second.x)
                val ex = max(pts.first.x, pts.second.x)
                val sy = if (pts.first.x <= pts.second.x) pts.first.y else pts.second.y
                val ey = if (pts.first.x <= pts.second.x) pts.second.y else pts.first.y
                if (ex - sx < 2f) return@mapIndexedNotNull null
                val clampedLane = if (arc.isLongSpan) idx % 3 else arc.laneIndex.coerceIn(0, 2)
                val normalizedArc = if (arc.laneIndex != clampedLane || arc.isLongSpan) {
                    arc.copy(laneIndex = clampedLane, isLongSpan = false)
                } else {
                    arc
                }
                ResolvedHorizontalBridge(
                    arc = normalizedArc,
                    sx = sx,
                    sy = sy,
                    ex = ex,
                    ey = ey,
                    side = normalizedArc.bridgeSide,
                    tier = 0,
                    archHeightPx = 0f,
                    shoulderPx = (ex - sx) * 0.5f,
                    crownY = centerYPx,
                    hasTopologicalCrossing = false,
                    isDemotedToTrack = true,
                    demotedTrackLane = clampedLane,
                    demotionScore = 0f,
                    coupledStarYs = null,
                    hasCoupledRibbon = false,
                    isOverflowFolded = normalizedArc.isOverflowFolded
                )
            }
            return ZoomAdaptiveHorizontalResult(lightweight, foldedShort, hiddenWide, updatedStates)
        }

        // Normalize previously-long spans that shrunk into active bridge window so track/morph lanes stay compact (0..2)
        val normalizedActive = activeRaw.mapIndexed { idx, arc ->
            val clampedLane = if (arc.isLongSpan) idx % 3 else arc.laneIndex.coerceIn(0, 2)
            if (arc.laneIndex != clampedLane || arc.isLongSpan) {
                arc.copy(laneIndex = clampedLane, isLongSpan = false)
            } else {
                arc
            }
        }

        // Dynamic active-pool 2-page planar side & concentric tier assignment -> automatic uncrossing!
        val planarActive = assignPlanarSidesAndTiers(
            regularSpans = normalizedActive,
            preferredSides = preferredSides
        )
        val startPts = HashMap<Long, GeoPoint>(planarActive.size)
        val endPts = HashMap<Long, GeoPoint>(planarActive.size)
        for (arc in planarActive) {
            val pts = resolveAnchorPoints(arc) ?: continue
            startPts[arc.taskId] = pts.first
            endPts[arc.taskId] = pts.second
        }

        val resolvedBridges = resolveHorizontalRegularBridges(
            regularArcs = planarActive,
            startPoints = startPts,
            endPoints = endPts,
            centerYPx = centerYPx,
            spineMaxExcursionPx = spineMaxExcursionPx,
            minArchHeightPx = minArchHeightPx,
            maxArchHeightPx = maxArchHeightPx,
            minTierGapPx = minTierGapPx,
            baseShoulderPx = baseShoulderPx,
            minShoulderPx = minShoulderPx,
            intermediateNodes = intermediateNodes,
            densityScale = densityScale,
            nowMillis = nowMillis,
            focusedTaskId = focusedTaskId
        )

        return ZoomAdaptiveHorizontalResult(
            resolvedBridges = resolvedBridges,
            foldedShortArcs = foldedShort,
            hiddenWideArcs = hiddenWide,
            spanStates = updatedStates
        )
    }

    /**
     * Zoom-Adaptive Vertical Star Bridge pipeline (single left cosmic sky):
     * 1. Subdivided classification: dynamic golden window with ±10% hysteresis, Viewport-Enclosure Wall Rule,
     *    and Contextual Lonely-Bridge Protection.
     * 2. Solves crossings & strict `<= 2` inner-contained-layers ONLY on the surviving active pool ->
     *    when competing wide/short bridges hide, formerly crossing & middle-layer spans AUTOMATICALLY bloom!
     */
    fun resolveZoomAdaptiveVerticalSpans(
        allSpanArcs: List<WaveSpanArcLayout>,
        spanPixelBounds: Map<Long, Pair<Float, Float>>,
        previousStates: Map<Long, ZoomAdaptiveSpanState>,
        filterConfig: ZoomAdaptiveBridgeFilterConfig,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        spineCenterXPx: Float,
        spineMaxExcursionPx: Float,
        minArchWidthPx: Float,
        maxArchWidthPx: Float,
        minTierGapPx: Float,
        baseShoulderPx: Float,
        minShoulderPx: Float,
        intermediateNodes: List<NodeObstacle> = emptyList(),
        densityScale: Float = 1f,
        nowMillis: Long = 0L,
        focusedTaskId: Long? = null,
        solveSkyBridges: Boolean = true
    ): ZoomAdaptiveVerticalResult {
        if (allSpanArcs.isEmpty()) {
            return ZoomAdaptiveVerticalResult(emptyList(), emptyList(), emptyList(), emptyMap())
        }

        val partition = partitionZoomAdaptiveSpans(
            allSpanArcs = allSpanArcs,
            spanPixelBounds = spanPixelBounds,
            previousStates = previousStates,
            filterConfig = filterConfig,
            focusedTaskId = focusedTaskId
        )
        val foldedShort = partition.foldedShort
        val activeRaw = partition.activeRaw
        val hiddenWide = partition.hiddenWide
        val updatedStates = partition.updatedStates

        if (activeRaw.isEmpty()) {
            return ZoomAdaptiveVerticalResult(emptyList(), foldedShort, hiddenWide, updatedStates)
        }

        if (!solveSkyBridges) {
            val lightweight = activeRaw.mapIndexedNotNull { idx, arc ->
                val sp = startPoints[arc.taskId] ?: return@mapIndexedNotNull null
                val ep = endPoints[arc.taskId] ?: return@mapIndexedNotNull null
                val sy = min(sp.y, ep.y)
                val ey = max(sp.y, ep.y)
                val sx = if (sp.y <= ep.y) sp.x else ep.x
                val ex = if (sp.y <= ep.y) ep.x else sp.x
                if (ey - sy < 2f) return@mapIndexedNotNull null
                val clampedLane = if (arc.isLongSpan) idx % 3 else arc.laneIndex.coerceIn(0, 2)
                val normalizedArc = if (arc.laneIndex != clampedLane || arc.isLongSpan) {
                    arc.copy(laneIndex = clampedLane, isLongSpan = false)
                } else {
                    arc
                }
                ResolvedVerticalBridge(
                    arc = normalizedArc,
                    sy = sy,
                    sx = sx,
                    ey = ey,
                    ex = ex,
                    tier = 0,
                    archWidthPx = 0f,
                    shoulderPx = (ey - sy) * 0.5f,
                    crownX = spineCenterXPx,
                    hasTopologicalCrossing = false,
                    isDemotedToTrack = true,
                    demotedTrackLane = clampedLane,
                    demotionScore = 0f,
                    coupledStarXs = null,
                    hasCoupledRibbon = false,
                    isOverflowFolded = normalizedArc.isOverflowFolded
                )
            }
            return ZoomAdaptiveVerticalResult(lightweight, foldedShort, hiddenWide, updatedStates)
        }

        val normalizedActive = activeRaw.mapIndexed { idx, arc ->
            val clampedLane = if (arc.isLongSpan) idx % 3 else arc.laneIndex.coerceIn(0, 2)
            if (arc.laneIndex != clampedLane || arc.isLongSpan) {
                arc.copy(laneIndex = clampedLane, isLongSpan = false)
            } else {
                arc
            }
        }

        val resolvedBridges = resolveVerticalRegularBridges(
            regularArcs = normalizedActive,
            startPoints = startPoints,
            endPoints = endPoints,
            spineCenterXPx = spineCenterXPx,
            spineMaxExcursionPx = spineMaxExcursionPx,
            minArchWidthPx = minArchWidthPx,
            maxArchWidthPx = maxArchWidthPx,
            minTierGapPx = minTierGapPx,
            baseShoulderPx = baseShoulderPx,
            minShoulderPx = minShoulderPx,
            intermediateNodes = intermediateNodes,
            densityScale = densityScale,
            nowMillis = nowMillis,
            focusedTaskId = focusedTaskId
        )

        return ZoomAdaptiveVerticalResult(
            resolvedBridges = resolvedBridges,
            foldedShortArcs = foldedShort,
            hiddenWideArcs = hiddenWide,
            spanStates = updatedStates
        )
    }
}
