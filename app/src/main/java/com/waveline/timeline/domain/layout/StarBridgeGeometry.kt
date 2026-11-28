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
    val nodeY: Float
) {
    constructor(x: Float, yTop: Float, yBottom: Float) : this(
        beakX = x,
        beakY = yTop,
        nodeX = x,
        nodeY = yBottom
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

        // Track cumulative & local overlap density so bridges balance symmetrically across UPPER & LOWER skies!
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
                // Evaluate both valid 0-crossing orientations balancing local congestion + preferences:
                // Option A: color 0 -> UPPER, color 1 -> LOWER
                // Option B: color 0 -> LOWER, color 1 -> UPPER
                var costA = 0
                var costB = 0
                var aUpper = 0
                var aLower = 0
                for (u in comp) {
                    val isZero = (color[u] ?: 0) == 0
                    val ovU = localOverlapCount(u, upperAssigned)
                    val ovL = localOverlapCount(u, lowerAssigned)
                    // Strongly avoid piling 3+ overlapping bridges on one sky when the opposite sky is cleaner!
                    val congU = ovU * 14 + (ovU - 1).coerceAtLeast(0) * 32
                    val congL = ovL * 14 + (ovL - 1).coerceAtLeast(0) * 32
                    if (isZero) {
                        aUpper++
                        costA += congU + (if (prefSign[u] > 0) prefSign[u] * 4 else 0)
                        costB += congL + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0)
                    } else {
                        aLower++
                        costA += congL + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0)
                        costB += congU + (if (prefSign[u] > 0) prefSign[u] * 4 else 0)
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
                // Non-bipartite (odd cycle like K3): greedy degree-ordered min-crossing + local congestion balance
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
                    val costUpper = crossUpper * 100 + ovU * 14 + (if (prefSign[u] > 0) prefSign[u] * 4 else 0) + upperCount
                    val costLower = crossLower * 100 + ovL * 14 + (if (prefSign[u] < 0) (-prefSign[u]) * 4 else 0) + lowerCount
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
        val crownCoord: Float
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
     * Solves organic, non-forced tangent ribbon lamination ("自然顺势上下贴合") for all
     * surviving non-crossing sky bridges on one side.
     *
     * Key aesthetic principles (ZERO forced pinching, ZERO S-wiggle, ZERO downward dent!):
     * 1. Inner arch stays 100% pure & undented — NEVER dragged downward toward the wave or upward.
     * 2. Outer arch NEVER gets forcibly yanked inward from open sky; it ONLY rides flush along
     *    the inner arch's top edge (5.0dp pitch) where the raw curves naturally crowd/overlap,
     *    then lifts off smoothly along a C2 cubic smoothMax tangent fillet (6.0dp) into its pure
     *    natural rainbow arc once clear!
     * 3. Shared pins fan out gently over 28dp from behind the node jewel (no abrupt hood flare);
     *    solo non-shared endpoints detach cleanly with C2 continuity (zero jump at exit).
     * 4. If two arches stay tightly parallel across their ENTIRE overlap (max gap <= 8.0dp),
     *    a gentle global crown alignment prevents fidgety micro-slivers while keeping both curves
     *    purely convex single-peak rainbows.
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
        if (n < 2) {
            return List(n) { CoupledProfileResult(null, false) }
        }

        val ribbonPitchPx = 5.0f * safeDensity
        val filletRadiusPx = 6.0f * safeDensity
        val parallelCrownSnapMaxGapPx = 8.0f * safeDensity
        val pinSpreadLenPx = 28.0f * safeDensity
        val detachLenBasePx = 28.0f * safeDensity
        val sharedEps = 3.0f * safeDensity
        val sampleMargin = 4.0f * safeDensity
        val sampleCount = 40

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
        val orderByCrown = (0 until n).sortedBy { sideSign * (curves[it].crownCoord - centerCoord) }
        for (oi in 1 until n) {
            val outerIdx = orderByCrown[oi]
            val cOut = curves[outerIdx]
            var bestInnerIdx = -1
            var bestMinSpanGap = Float.POSITIVE_INFINITY
            for (oj in 0 until oi) {
                val innerIdx = orderByCrown[oj]
                val cIn = curves[innerIdx]
                val o0 = max(cIn.start, cOut.start)
                val o1 = min(cIn.end, cOut.end)
                if (o1 - o0 <= 12f * safeDensity) continue
                // Only consider closely parallel spans (overlap covers >= 72% of outer span)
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

        val crownAlts = FloatArray(n) { i -> sideSign * (effectiveCrowns[i] - centerCoord) }

        fun evalRawCoord(idx: Int, pos: Float): Float {
            val c = curves[idx]
            val span = (c.end - c.start).coerceAtLeast(1f)
            val t = ((pos - c.start) / span).coerceIn(0f, 1f)
            val anchor = c.startBase + (c.endBase - c.startBase) * t
            return anchor + (effectiveCrowns[idx] - anchor) * evalRainbowArchEnvelope(pos, c.start, c.end)
        }

        fun solveAtPos(pos: Float, targetIdx: Int, coupledOut: BooleanArray): Float {
            val active = ArrayList<Int>(n)
            for (i in 0 until n) {
                val c = curves[i]
                if (pos >= c.start - 0.05f && pos <= c.end + 0.05f) {
                    active.add(i)
                }
            }
            if (active.size <= 1) return evalRawCoord(targetIdx, pos)

            val k = active.size
            val rawAltsMap = FloatArray(n)
            for (idx in active) {
                rawAltsMap[idx] = sideSign * (evalRawCoord(idx, pos) - centerCoord)
            }
            active.sortWith(
                compareBy<Int>(
                    { rawAltsMap[it] },
                    { crownAlts[it] },
                    { curves[it].end - curves[it].start },
                    { it }
                )
            )

            val hRaw = FloatArray(k) { r -> rawAltsMap[active[r]] }
            val attach = FloatArray(k) { r ->
                val idx = active[r]
                val c = curves[idx]
                val span = (c.end - c.start).coerceAtLeast(1f)
                val detachLen = min(detachLenBasePx, span * 0.28f).coerceAtLeast(6f * safeDensity)
                val sAtt = if (startShared[idx]) 1f else smootherstep(0f, detachLen, pos - c.start)
                val eAtt = if (endShared[idx]) 1f else smootherstep(0f, detachLen, c.end - pos)
                min(sAtt, eAtt)
            }

            // One-sided C2 tangent lamination pass:
            // Inner rail hNew[0] stays 100% pure & undented; each outer rail glides flush along the
            // lower rail ONLY where they naturally approach/crowd, peeling off seamlessly along tangent!
            val hNew = FloatArray(k)
            hNew[0] = hRaw[0]
            for (r in 1 until k) {
                val prevIdx = active[r - 1]
                val currIdx = active[r]
                val ca = curves[prevIdx]
                val cb = curves[currIdx]
                val pairAttach = min(attach[r - 1], attach[r])

                val distSharedStart = if (abs(ca.start - cb.start) <= sharedEps) abs(pos - ca.start) else Float.POSITIVE_INFINITY
                val distSharedEnd = if (abs(ca.end - cb.end) <= sharedEps) abs(ca.end - pos) else Float.POSITIVE_INFINITY
                val minSharedDist = min(distSharedStart, distSharedEnd)
                val pinSpread = if (minSharedDist < pinSpreadLenPx) smootherstep(0f, pinSpreadLenPx, minSharedDist) else 1f

                val localPitch = ribbonPitchPx * pinSpread * pairAttach
                val localFillet = filletRadiusPx * pairAttach
                val floorAlt = hNew[r - 1] + localPitch
                val lifted = smoothMax(hRaw[r], floorAlt, localFillet)
                hNew[r] = lifted

                if (pairAttach > 0.25f && (lifted - hNew[r - 1]) < ribbonPitchPx + 2.5f * safeDensity) {
                    if (prevIdx == targetIdx || currIdx == targetIdx) {
                        coupledOut[0] = true
                    }
                }
            }

            // Softly clamp ceiling overshoot only if tangent stacking slightly exceeded maxSkyAltitudePx
            val topOvershoot = hNew[k - 1] - maxSkyAltitudePx
            if (topOvershoot > 0f) {
                var obsFloor = 0f
                for (z in clearanceZones) {
                    if (abs(pos - z.axisPos) < z.halfAxis + sampleMargin) {
                        if (z.minClearAltitude > obsFloor) obsFloor = z.minClearAltitude
                    }
                }
                val maxDrop = (hNew[0] - obsFloor).coerceAtLeast(0f)
                val drop = min(topOvershoot, maxDrop)
                if (drop > 0f) {
                    for (r in 0 until k) hNew[r] -= drop
                }
            }

            val targetRank = active.indexOf(targetIdx)
            val resolvedAlt = if (targetRank >= 0) hNew[targetRank] else rawAltsMap[targetIdx]
            return centerCoord + sideSign * resolvedAlt
        }

        val results = ArrayList<CoupledProfileResult>(n)
        for (i in 0 until n) {
            val c = curves[i]
            val span = c.end - c.start
            if (span <= 1f) {
                results.add(CoupledProfileResult(null, false))
                continue
            }
            val overlapsAny = (0 until n).any { j ->
                j != i && curves[j].start < c.end - 0.5f && c.start < curves[j].end - 0.5f
            }
            if (!overlapsAny) {
                results.add(CoupledProfileResult(null, false))
                continue
            }
            val arr = FloatArray(sampleCount + 1)
            val coupledFlag = booleanArrayOf(false)
            arr[0] = c.startBase
            arr[sampleCount] = c.endBase
            var maxDelta = 0f
            for (s in 1 until sampleCount) {
                val pos = c.start + span * (s.toFloat() / sampleCount)
                val solved = solveAtPos(pos, i, coupledFlag)
                arr[s] = solved
                val rawOriginal = run {
                    val t = ((pos - c.start) / span).coerceIn(0f, 1f)
                    val anchor = c.startBase + (c.endBase - c.startBase) * t
                    anchor + (c.crownCoord - anchor) * evalRainbowArchEnvelope(pos, c.start, c.end)
                }
                val d = abs(solved - rawOriginal)
                if (d > maxDelta) maxDelta = d
            }
            val hasTrimOrShift = maxDelta > 0.20f
            if (hasTrimOrShift || coupledFlag[0]) {
                results.add(CoupledProfileResult(if (hasTrimOrShift) arr else null, coupledFlag[0]))
            } else {
                results.add(CoupledProfileResult(null, false))
            }
        }
        return results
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
     * and natural tight parallel wave flow in mountain-wave / demoted track modes.
     */
    fun evalHorizontalBridgeY(
        bridge: ResolvedHorizontalBridge,
        x: Float,
        horizonArchFactor: Float,
        laneStepPx: Float,
        baseWaveY: (Float) -> Float
    ): Float {
        val rawWaveOffset = computeWaveLaneOffsetPx(bridge.arc.laneIndex, laneStepPx)
        val waveY = baseWaveY(x) + evalGentleParallelTrackOffset(x, rawWaveOffset, baseWaveY)
        if (horizonArchFactor <= 0.001f || bridge.ex - bridge.sx <= 1f) {
            return waveY
        }
        val horizonY = if (bridge.isDemotedToTrack) {
            val rawDemotedOffset = computeWaveLaneOffsetPx(bridge.demotedTrackLane, laneStepPx * 0.84f)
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
        val rawWaveOffset = if (bridge.arc.laneIndex <= 0) 0f else -bridge.arc.laneIndex * laneStepPx
        val waveX = baseWaveX(y) + evalGentleParallelTrackOffset(y, rawWaveOffset, baseWaveX)
        if (horizonArchFactor <= 0.001f || bridge.ey - bridge.sy <= 1f) {
            return waveX
        }
        val horizonX = if (bridge.isDemotedToTrack) {
            val rawDemotedOffset = if (bridge.demotedTrackLane <= 0) 0f else -bridge.demotedTrackLane * laneStepPx * 0.84f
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
                        if (env > 0.28f) {
                            val tObs = ((obs.x - sx) / span).coerceIn(0f, 1f)
                            val anchorBlendY = sy + (ey - sy) * tObs
                            val targetY = if (side == BridgeSide.UPPER) {
                                obs.y - obs.halfH - nodeClearPad
                            } else {
                                obs.y + obs.halfH + nodeClearPad
                            }
                            val neededCrownY = anchorBlendY + (targetY - anchorBlendY) / env
                            val neededHeight = sideSign * (neededCrownY - centerYPx) - spineMaxExcursionPx
                            if (neededHeight > minNodeFloor) minNodeFloor = neededHeight
                            if (height < neededHeight) height = neededHeight
                        }
                    }
                }

                for (inner in resolved) {
                    val overlaps = inner.sx < ex - ENDPOINT_EPS && sx < inner.ex - ENDPOINT_EPS
                    if (!overlaps) continue
                    var minRequiredHeight = inner.heightPx + minTierGapPx * 0.85f
                    // For nested pure sin(PI*t) arches (including shared start/end), ensure the outer arch
                    // rises steeply enough to stay cleanly outside the inner arch whenever sky headroom permits.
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

            val crowns = FloatArray(resolved.size) { i ->
                centerYPx + sideSign * (spineMaxExcursionPx + finalHeights[i])
            }

            // --- Intelligent Conflict Demotion Decision Algorithm ---
            // Detect same-side sky arch crossings or severe visual collisions between pure sin(PI*t) arches
            val m = resolved.size
            val conflictAdj = Array(m) { HashSet<Int>() }
            fun evalSkyY(idx: Int, x: Float): Float {
                val b = resolved[idx]
                val t = ((x - b.sx) / (b.ex - b.sx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val anchorY = b.sy + (b.ey - b.sy) * t
                return anchorY + (crowns[idx] - anchorY) * evalRainbowArchEnvelope(x, b.sx, b.ex)
            }
            for (i in 0 until m) {
                val a = resolved[i]
                for (j in i + 1 until m) {
                    val b = resolved[j]
                    val o0 = max(a.sx, b.sx) + sampleMargin
                    val o1 = min(a.ex, b.ex) - sampleMargin
                    if (o1 <= o0) continue
                    var conflicts = strictlyInterleaves(a.sx, a.ex, b.sx, b.ex)
                    if (!conflicts) {
                        var prevDiff: Float? = null
                        val samples = 16
                        for (s in 0..samples) {
                            val tx = o0 + (o1 - o0) * (s.toFloat() / samples)
                            val diff = evalSkyY(i, tx) - evalSkyY(j, tx)
                            val envA = evalRainbowArchEnvelope(tx, a.sx, a.ex)
                            val envB = evalRainbowArchEnvelope(tx, b.sx, b.ex)
                            val sharedEndProximity = min(envA, envB).coerceIn(0f, 1f)
                            val reqCollapse = minSkyCollapsePx * sharedEndProximity
                            if (prevDiff != null && prevDiff * diff < 0f) {
                                conflicts = true
                                break
                            }
                            if (sharedEndProximity > 0.28f && abs(diff) < reqCollapse) {
                                conflicts = true
                                break
                            }
                            if (abs(diff) > 0.35f) prevDiff = diff
                        }
                    }
                    if (conflicts) {
                        conflictAdj[i].add(j)
                        conflictAdj[j].add(i)
                    }
                }
            }

            // Count strictly/weakly contained inner curves on the same side for each bridge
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

            // --- Step 2B: HARD MAX-2 INNER CONTAINED LAYERS RULE ("一个彩虹桥内最多只能内包含两层，
            // 非包含关系的内部两个桥也算两层，留最上面和最下面的层") + Max-3 Vertical Slice Ceiling ---
            fun isInnerOf(innerIdx: Int, outerIdx: Int): Boolean {
                if (innerIdx == outerIdx) return false
                val inner = resolved[innerIdx]
                val outer = resolved[outerIdx]
                if (inner.sx < outer.sx - ENDPOINT_EPS || inner.ex > outer.ex + ENDPOINT_EPS) return false
                val inSpan = inner.ex - inner.sx
                val outSpan = outer.ex - outer.sx
                if (inSpan < outSpan - ENDPOINT_EPS) return true
                return inSpan <= outSpan + ENDPOINT_EPS && finalHeights[innerIdx] < finalHeights[outerIdx] - 0.1f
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

                // Keep topmost (violatingOuter) and protect bottommost tier-0 anchor; demote cluttered middle layers first!
                val minInnerHeight = violatingInners.minOf { finalHeights[it] }
                val bottommostGroup = violatingInners.filter { finalHeights[it] <= minInnerHeight + 3f * safeDensity }
                val protectedBottomIdx = bottommostGroup.minByOrNull { baseScores[it] } ?: -1

                var bestDemoteIdx = -1
                var bestDemoteScore = Float.NEGATIVE_INFINITY
                for (cIdx in violatingInners) {
                    if (focusedTaskId != null && resolved[cIdx].arc.taskId == focusedTaskId) continue
                    val isBottommost = cIdx in bottommostGroup
                    val layerBias = when {
                        !isBottommost -> 210f             // Middle sandwich layer -> demote first! ("留最上面和最下面")
                        cIdx == protectedBottomIdx -> -180f // Protect bottommost anchor layer!
                        else -> 40f                        // Extra bottom sibling when 3+ disjoint sit inside P
                    }
                    val score = baseScores[cIdx] + layerBias
                    if (score > bestDemoteScore + 0.01f ||
                        (abs(score - bestDemoteScore) <= 0.01f && bestDemoteIdx >= 0 &&
                            (resolved[cIdx].ex - resolved[cIdx].sx) < (resolved[bestDemoteIdx].ex - resolved[bestDemoteIdx].sx))
                    ) {
                        bestDemoteScore = score
                        bestDemoteIdx = cIdx
                    }
                }
                if (bestDemoteIdx < 0) break
                demoted[bestDemoteIdx] = true
                finalDecisionScore[bestDemoteIdx] = bestDemoteScore
            }

            // Also ensure no single vertical slice x stacks more than 3 sky arches (topmost + at most 2 inner)
            while (true) {
                val skyNow = (0 until m).filter { !demoted[it] }
                if (skyNow.size <= 3) break
                var worstIdx = -1
                var worstScore = Float.NEGATIVE_INFINITY
                for (idx in skyNow) {
                    if (focusedTaskId != null && resolved[idx].arc.taskId == focusedTaskId) continue
                    val tb = resolved[idx]
                    val midX = (tb.sx + tb.ex) * 0.5f
                    val stackAtMid = skyNow.filter { o -> resolved[o].sx < midX && resolved[o].ex > midX }
                    if (stackAtMid.size > 3) {
                        val minH = stackAtMid.minOf { finalHeights[it] }
                        val maxH = stackAtMid.maxOf { finalHeights[it] }
                        val isMiddle = finalHeights[idx] > minH + 2f * safeDensity && finalHeights[idx] < maxH - 2f * safeDensity
                        val sc = baseScores[idx] + (if (isMiddle) 200f else 0f)
                        if (sc > worstScore) {
                            worstScore = sc
                            worstIdx = idx
                        }
                    }
                }
                if (worstIdx < 0) break
                demoted[worstIdx] = true
                finalDecisionScore[worstIdx] = worstScore
            }

            // --- Step 2C: Re-pack surviving sky bridges into clean, generous, spacious tiers (0..2)! ---
            val skyIndices = (0 until m).filter { !demoted[it] }.toMutableList()
            val finalTiers = IntArray(m) { resolved[it].tier }
            for (repackPass in 0..2) {
                if (skyIndices.isEmpty()) break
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
                        var req = prevH + minTierGapPx * 0.90f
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
                    val clampedH = fh.coerceIn(minFinalFloor, safeMaxArch)
                    packedHeights[idx] = clampedH
                    finalHeights[idx] = clampedH
                    crowns[idx] = centerYPx + sideSign * (spineMaxExcursionPx + clampedH)
                    finalTiers[idx] = tNew
                }

                // Safety check: confirm ZERO sky crossings remain after spacious re-pack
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
                        for (s in 0..14) {
                            val tx = o0 + (o1 - o0) * (s / 14f)
                            val diff = evalSkyY(i, tx) - evalSkyY(j, tx)
                            if (prevD != null && prevD * diff < 0f) {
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

            // --- Step 2D: Priority 3-Lane Cap + Quiet Spine Folding for demoted track bridges ---
            val demotedIndices = (0 until m).filter { demoted[it] }.sortedWith(
                compareBy<Int>({ baseScores[it] }, { resolved[it].sx }, { resolved[it].arc.taskId })
            )
            val maxDemotedVisibleLanes = 3
            val demotedIntervals = Array(maxDemotedVisibleLanes) { mutableListOf<Pair<Float, Float>>() }
            val demotedLanes = IntArray(m)
            val overflowFolded = BooleanArray(m)
            for (idx in demotedIndices) {
                val tb = resolved[idx]
                var lane = -1
                for (l in 0 until maxDemotedVisibleLanes) {
                    val hits = demotedIntervals[l].any { (s, e) ->
                        s < tb.ex + 6f * safeDensity && tb.sx < e + 6f * safeDensity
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

            // Compute organic smoothMax tangent lamination ONLY for surviving sky arches!
            val skyRawCurves = skyIndices.map { idx ->
                val tb = resolved[idx]
                RawSkyCurve(tb.sx, tb.ex, tb.sy, tb.ey, crowns[idx])
            }
            val obsZones = intermediateNodes.map { obs ->
                val targetY = if (side == BridgeSide.UPPER) obs.y - obs.halfH - nodeClearPad else obs.y + obs.halfH + nodeClearPad
                NodeClearanceZone(
                    axisPos = obs.x,
                    halfAxis = obs.halfW,
                    minClearAltitude = sideSign * (targetY - centerYPx)
                )
            }
            val coupledProfiles = solveCoupledSkyProfiles(
                curves = skyRawCurves,
                sideSign = sideSign,
                centerCoord = centerYPx,
                maxSkyAltitudePx = spineMaxExcursionPx + safeMaxArch,
                clearanceZones = obsZones,
                safeDensity = safeDensity
            )
            val coupledByIdx = HashMap<Int, CoupledProfileResult>(skyIndices.size)
            skyIndices.forEachIndexed { posInSky, origIdx ->
                coupledByIdx[origIdx] = coupledProfiles[posInSky]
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
                    isOverflowFolded = overflowFolded[i] || tb.arc.isOverflowFolded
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
                    if (env > 0.28f) {
                        val tObs = ((obs.y - sy) / span).coerceIn(0f, 1f)
                        val anchorBlendX = sx + (ex - sx) * tObs
                        val targetX = obs.x - obs.halfW - nodeClearPad
                        val neededCrownX = anchorBlendX + (targetX - anchorBlendX) / env
                        val neededW = (spineCenterXPx - neededCrownX) - spineMaxExcursionPx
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

        val crowns = FloatArray(resolved.size) { i -> spineCenterXPx - spineMaxExcursionPx - finalWidths[i] }

        // --- Vertical Sky-Bridge Conflict Demotion Decision Algorithm ---
        val m = resolved.size
        val conflictAdj = Array(m) { HashSet<Int>() }
        fun evalSkyX(idx: Int, y: Float): Float {
            val b = resolved[idx]
            val t = ((y - b.sy) / (b.ey - b.sy).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val anchorX = b.sx + (b.ex - b.sx) * t
            return anchorX + (crowns[idx] - anchorX) * evalRainbowArchEnvelope(y, b.sy, b.ey)
        }
        for (i in 0 until m) {
            val a = resolved[i]
            for (j in i + 1 until m) {
                val b = resolved[j]
                val o0 = max(a.sy, b.sy) + sampleMargin
                val o1 = min(a.ey, b.ey) - sampleMargin
                if (o1 <= o0) continue
                var conflicts = strictlyInterleaves(a.sy, a.ey, b.sy, b.ey)
                if (!conflicts) {
                    var prevDiff: Float? = null
                    val samples = 16
                    for (s in 0..samples) {
                        val ty = o0 + (o1 - o0) * (s.toFloat() / samples)
                        val diff = evalSkyX(i, ty) - evalSkyX(j, ty)
                        val envA = evalRainbowArchEnvelope(ty, a.sy, a.ey)
                        val envB = evalRainbowArchEnvelope(ty, b.sy, b.ey)
                        val sharedEndProximity = min(envA, envB).coerceIn(0f, 1f)
                        val reqCollapse = minSkyCollapsePx * sharedEndProximity
                        if (prevDiff != null && prevDiff * diff < 0f) {
                            conflicts = true
                            break
                        }
                        if (sharedEndProximity > 0.28f && abs(diff) < reqCollapse) {
                            conflicts = true
                            break
                        }
                        if (abs(diff) > 0.35f) prevDiff = diff
                    }
                }
                if (conflicts) {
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

        // --- Vertical Step 2B: HARD MAX-2 INNER CONTAINED LAYERS RULE + Keep Topmost & Bottommost ---
        fun isVInnerOf(innerIdx: Int, outerIdx: Int): Boolean {
            if (innerIdx == outerIdx) return false
            val inner = resolved[innerIdx]
            val outer = resolved[outerIdx]
            if (inner.sy < outer.sy - ENDPOINT_EPS || inner.ey > outer.ey + ENDPOINT_EPS) return false
            val inSpan = inner.ey - inner.sy
            val outSpan = outer.ey - outer.sy
            if (inSpan < outSpan - ENDPOINT_EPS) return true
            return inSpan <= outSpan + ENDPOINT_EPS && finalWidths[innerIdx] < finalWidths[outerIdx] - 0.1f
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

            val minInnerW = violatingInners.minOf { finalWidths[it] }
            val bottommostGroup = violatingInners.filter { finalWidths[it] <= minInnerW + 3f * safeDensity }
            val protectedBottomIdx = bottommostGroup.minByOrNull { baseScores[it] } ?: -1

            var bestDemoteIdx = -1
            var bestDemoteScore = Float.NEGATIVE_INFINITY
            for (cIdx in violatingInners) {
                if (focusedTaskId != null && resolved[cIdx].arc.taskId == focusedTaskId) continue
                val isBottommost = cIdx in bottommostGroup
                val layerBias = when {
                    !isBottommost -> 210f
                    cIdx == protectedBottomIdx -> -180f
                    else -> 40f
                }
                val score = baseScores[cIdx] + layerBias
                if (score > bestDemoteScore + 0.01f ||
                    (abs(score - bestDemoteScore) <= 0.01f && bestDemoteIdx >= 0 &&
                        (resolved[cIdx].ey - resolved[cIdx].sy) < (resolved[bestDemoteIdx].ey - resolved[bestDemoteIdx].sy))
                ) {
                    bestDemoteScore = score
                    bestDemoteIdx = cIdx
                }
            }
            if (bestDemoteIdx < 0) break
            demoted[bestDemoteIdx] = true
            finalDecisionScore[bestDemoteIdx] = bestDemoteScore
        }

        while (true) {
            val skyNow = (0 until m).filter { !demoted[it] }
            if (skyNow.size <= 3) break
            var worstIdx = -1
            var worstScore = Float.NEGATIVE_INFINITY
            for (idx in skyNow) {
                if (focusedTaskId != null && resolved[idx].arc.taskId == focusedTaskId) continue
                val tb = resolved[idx]
                val midY = (tb.sy + tb.ey) * 0.5f
                val stackAtMid = skyNow.filter { o -> resolved[o].sy < midY && resolved[o].ey > midY }
                if (stackAtMid.size > 3) {
                    val minW = stackAtMid.minOf { finalWidths[it] }
                    val maxW = stackAtMid.maxOf { finalWidths[it] }
                    val isMiddle = finalWidths[idx] > minW + 2f * safeDensity && finalWidths[idx] < maxW - 2f * safeDensity
                    val sc = baseScores[idx] + (if (isMiddle) 200f else 0f)
                    if (sc > worstScore) {
                        worstScore = sc
                        worstIdx = idx
                    }
                }
            }
            if (worstIdx < 0) break
            demoted[worstIdx] = true
            finalDecisionScore[worstIdx] = worstScore
        }

        // --- Vertical Step 2C: Re-pack surviving sky arches into clean generous tiers (0..2) ---
        val vSkyIndices = (0 until m).filter { !demoted[it] }.toMutableList()
        val finalVTiers = IntArray(m) { resolved[it].tier }
        for (repackPass in 0..2) {
            if (vSkyIndices.isEmpty()) break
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
                    var req = prevW + minTierGapPx * 0.90f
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
                val clampedW = fw.coerceIn(minFinalFloor, safeMaxArch)
                packedWidths[idx] = clampedW
                finalWidths[idx] = clampedW
                crowns[idx] = spineCenterXPx - spineMaxExcursionPx - clampedW
                finalVTiers[idx] = tNew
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
                    for (s in 0..14) {
                        val ty = o0 + (o1 - o0) * (s / 14f)
                        val diff = evalSkyX(i, ty) - evalSkyX(j, ty)
                        if (prevD != null && prevD * diff < 0f) {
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

        // --- Vertical Step 2D: Priority 3-Lane Cap + Quiet Spine Folding for demoted track bridges ---
        val demotedIndices = (0 until m).filter { demoted[it] }.sortedWith(
            compareBy<Int>({ baseScores[it] }, { resolved[it].sy }, { resolved[it].arc.taskId })
        )
        val maxDemotedVisibleLanes = 3
        val demotedIntervals = Array(maxDemotedVisibleLanes) { mutableListOf<Pair<Float, Float>>() }
        val demotedLanes = IntArray(m)
        val overflowFolded = BooleanArray(m)
        for (idx in demotedIndices) {
            val tb = resolved[idx]
            var lane = -1
            for (l in 0 until maxDemotedVisibleLanes) {
                val hits = demotedIntervals[l].any { (s, e) ->
                    s < tb.ey + 6f * safeDensity && tb.sy < e + 6f * safeDensity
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

        val vSkyRawCurves = vSkyIndices.map { idx ->
            val tb = resolved[idx]
            RawSkyCurve(tb.sy, tb.ey, tb.sx, tb.ex, crowns[idx])
        }
        val vObsZones = intermediateNodes.map { obs ->
            val targetX = obs.x - obs.halfW - nodeClearPad
            NodeClearanceZone(
                axisPos = obs.y,
                halfAxis = obs.halfH,
                minClearAltitude = spineCenterXPx - targetX
            )
        }
        val vCoupledProfiles = solveCoupledSkyProfiles(
            curves = vSkyRawCurves,
            sideSign = -1f,
            centerCoord = spineCenterXPx,
            maxSkyAltitudePx = spineMaxExcursionPx + safeMaxArch,
            clearanceZones = vObsZones,
            safeDensity = safeDensity
        )
        val vCoupledByIdx = HashMap<Int, CoupledProfileResult>(vSkyIndices.size)
        vSkyIndices.forEachIndexed { posInSky, origIdx ->
            vCoupledByIdx[origIdx] = vCoupledProfiles[posInSky]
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
                isOverflowFolded = overflowFolded[idx] || tb.arc.isOverflowFolded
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
        densityScale: Float = 1f
    ): List<ResolvedHorizontalPortal> {
        if (longArcs.isEmpty()) return emptyList()
        val safeDensity = densityScale.coerceAtLeast(0.75f)
        val minGapFloor = 36f * safeDensity
        val minSpanPx = 24f * safeDensity
        val nodeStartClear = 15f * safeDensity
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
            preferUpper: Boolean
        ): Pair<Float, Float> {
            val tailFactors = listOf(1.0f, 0.74f, 0.50f)
            val anchorWaveY = evalWaveY(anchorX)
            val anchorSideDelta = anchorY - anchorWaveY
            var bestLaneY = (anchorY + (if (preferUpper) -waveClearPx else waveClearPx)).coerceIn(upperSafeTopY, lowerSafeBottomY)
            var bestTail = maxTailLen
            var bestPenalty = Float.POSITIVE_INFINITY

            for (tFactor in tailFactors) {
                val candTail = (maxTailLen * tFactor).coerceAtLeast(minAllowedTail)
                val x0 = if (isStart) anchorX else anchorX - candTail - fadeTipPx
                val x1 = if (isStart) anchorX + candTail + fadeTipPx else anchorX

                var waveMinY = anchorWaveY
                var waveMaxY = anchorWaveY
                for (s in 0..10) {
                    val tx = x0 + (x1 - x0) * (s / 10f)
                    val wy = evalWaveY(tx)
                    if (wy < waveMinY) waveMinY = wy
                    if (wy > waveMaxY) waveMaxY = wy
                }

                val upperLow = min(waveMinY - waveClearPx * 0.85f, anchorY - waveClearPx * 0.50f)
                    .coerceIn(upperSafeTopY, lowerSafeBottomY)
                val lowerHigh = max(waveMaxY + waveClearPx * 0.85f, anchorY + waveClearPx * 0.50f)
                    .coerceIn(upperSafeTopY, lowerSafeBottomY)
                val stepsPerSide = 9
                // Compact graceful rise cap measured from the spine (<= 30dp from anchorWaveY):
                // avoids slicing bridges WITHOUT plunging deep into cards even from a twin capsule pole!
                val gracefulCap = min(30f * safeDensity, max(waveClearPx * 1.55f, candTail * 0.68f))
                val upperTopBound = max(upperSafeTopY, min(anchorWaveY - gracefulCap, upperLow))
                val lowerBotBound = min(lowerSafeBottomY, max(anchorWaveY + gracefulCap, lowerHigh))

                val upperCandidates = buildList(stepsPerSide + 1) {
                    for (i in 0..stepsPerSide) {
                        val f = i.toFloat() / stepsPerSide
                        add(upperLow + (upperTopBound - upperLow) * f)
                    }
                }
                val lowerCandidates = buildList(stepsPerSide + 1) {
                    for (i in 0..stepsPerSide) {
                        val f = i.toFloat() / stepsPerSide
                        add(lowerHigh + (lowerBotBound - lowerHigh) * f)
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
                    for (s in 1..14) {
                        val tx = x0 + (x1 - x0) * (s / 14f)
                        if (abs(tx - anchorX) < nodeStartClear) continue
                        val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                        val diff = py - evalWaveY(tx)
                        if (prevWaveDiff != null && prevWaveDiff * diff < 0f) {
                            waveCrossings++
                        } else if (abs(diff) < waveClearPx * 0.55f) {
                            waveProxHits++
                        }
                        prevWaveDiff = diff
                    }

                    // 2. STRONG anti-crossing check against ALL visible regular Star Bridges!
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
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        for (s in 0..14) {
                            val tx = o0 + (o1 - o0) * (s / 14f)
                            val py = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                            val ry = evalHorizontalBridgeY(reg, tx, horizonArchFactor, regularLaneStepPx, evalWaveY)
                            val nearOwnAnchor = abs(tx - anchorX) < nodeStartClear && abs(ry - anchorY) < nodeStartClear
                            val diff = py - ry
                            if (!nearOwnAnchor) {
                                if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                    crossed = true
                                    break
                                }
                                if (abs(diff) < bridgeAvoidPx) {
                                    tooClose = true
                                }
                                if (abs(diff) > 0.5f) {
                                    prevClearDiff = diff
                                }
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
                        for (s in 0..12) {
                            val tx = o0 + (o1 - o0) * (s / 12f)
                            val py1 = evalQuarterArchPortalY(tx, anchorX, anchorY, candY, candTail, isStart)
                            val py2 = evalQuarterArchPortalY(tx, other.anchorX, other.anchorY, other.laneY, other.tailLen, other.isStart)
                            val nearSameAnchor = sameAnchor && abs(tx - anchorX) < nodeStartClear
                            val diff = py1 - py2
                            if (!nearSameAnchor) {
                                if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                    crossed = true
                                    break
                                }
                                if (abs(diff) < bridgeAvoidPx) {
                                    tooClose = true
                                }
                                if (abs(diff) > 0.5f) {
                                    prevClearDiff = diff
                                }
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

                    val jumpHeightDp = abs(candY - anchorY) / safeDensity
                    val sidePenalty = if (isPreferredHalf) 0f else 18_000f
                    val tailShrinkPenalty = (1f - tFactor) * 22f
                    val penalty = waveCrossings * 500_000f +
                        portalCrossings * 300_000f +
                        bridgeCrossings * 140_000f +
                        nodeHits * 60_000f +
                        waveProxHits * 25_000f +
                        sidePenalty +
                        portalProxHits * 15_000f +
                        bridgeProxHits * 10_000f +
                        tailShrinkPenalty +
                        jumpHeightDp * 0.8f

                    if (penalty < bestPenalty) {
                        bestPenalty = penalty
                        bestLaneY = candY
                        bestTail = candTail
                    }
                }
            }
            return bestLaneY to bestTail
        }

        return longArcs.mapNotNull { arc ->
            val sp = startPoints[arc.taskId] ?: return@mapNotNull null
            val ep = endPoints[arc.taskId] ?: return@mapNotNull null
            val sx = min(sp.x, ep.x)
            val ex = max(sp.x, ep.x)
            val sy = if (sp.x <= ep.x) sp.y else ep.y
            val ey = if (sp.x <= ep.x) ep.y else sp.y
            val spanW = ex - sx
            if (spanW < minSpanPx) return@mapNotNull null

            val maxStartTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, nextGapAfter(sx) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))
            val maxEndTail = baseTailLenPx
                .coerceAtMost(min(spanW * 0.24f, prevGapBefore(ex) * 0.48f))
                .coerceAtLeast(minTailLenPx.coerceAtMost(spanW * 0.28f))
            val minAllowedTail = min(minTailLenPx * 0.72f, spanW * 0.20f).coerceAtLeast(14f * safeDensity)

            val startAnchorSideDelta = sy - evalWaveY(sx)
            val endAnchorSideDelta = ey - evalWaveY(ex)
            val startPreferUpper = if (abs(startAnchorSideDelta) > poleDeltaEps) startAnchorSideDelta < 0f else true
            val endPreferUpper = if (abs(endAnchorSideDelta) > poleDeltaEps) endAnchorSideDelta < 0f else true

            val (startLaneY, startTail) = pickZeroCrossingPortal(
                anchorX = sx,
                anchorY = sy,
                maxTailLen = maxStartTail,
                minAllowedTail = minAllowedTail.coerceAtMost(maxStartTail),
                isStart = true,
                preferUpper = startPreferUpper
            )
            placed.add(PlacedSegment(sx, sy, sx, sx + startTail + fadeTipPx, startLaneY, startTail, isStart = true))

            val (endLaneY, endTail) = pickZeroCrossingPortal(
                anchorX = ex,
                anchorY = ey,
                maxTailLen = maxEndTail,
                minAllowedTail = minAllowedTail.coerceAtMost(maxEndTail),
                isStart = false,
                preferUpper = endPreferUpper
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
     * Solves zero-crossing vertical long-span quarter-arch portals across 18 fine-grained left-sky X lanes.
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
        val nodeStartClear = 15f * safeDensity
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
        ): Pair<Float, Float> {
            val tailFactors = listOf(1.0f, 0.74f, 0.50f)
            var bestX = (anchorX - waveClearPx).coerceAtLeast(safeLeftX)
            var bestTail = maxTailLen
            var bestPenalty = Float.POSITIVE_INFINITY

            for (tFactor in tailFactors) {
                val candTail = (maxTailLen * tFactor).coerceAtLeast(minAllowedTail)
                val y0 = if (isStart) anchorY else anchorY - candTail - fadeTipPx
                val y1 = if (isStart) anchorY + candTail + fadeTipPx else anchorY

                val anchorWaveX = evalWaveX(anchorY)
                var waveMinX = anchorWaveX
                for (s in 0..10) {
                    val ty = y0 + (y1 - y0) * (s / 10f)
                    val wx = evalWaveX(ty)
                    if (wx < waveMinX) waveMinX = wx
                }
                val safeRight = min(waveMinX - waveClearPx * 0.85f, anchorX - waveClearPx * 0.50f)
                    .coerceAtLeast(safeLeftX)
                val gracefulCap = min(30f * safeDensity, max(waveClearPx * 1.55f, candTail * 0.68f))
                val leftGracefulBound = max(safeLeftX, min(anchorWaveX - gracefulCap, safeRight))
                val steps = 9

                for (i in 0..steps) {
                    val f = i.toFloat() / steps
                    val candX = safeRight + (leftGracefulBound - safeRight) * f

                    var waveCrossings = 0
                    var waveProxHits = 0
                    var prevWaveDiff: Float? = null
                    for (s in 1..14) {
                        val ty = y0 + (y1 - y0) * (s / 14f)
                        if (abs(ty - anchorY) < nodeStartClear) continue
                        val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                        val diff = px - evalWaveX(ty)
                        if (prevWaveDiff != null && prevWaveDiff * diff < 0f) {
                            waveCrossings++
                        } else if (abs(diff) < waveClearPx * 0.55f) {
                            waveProxHits++
                        }
                        prevWaveDiff = diff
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
                        var prevClearDiff: Float? = null
                        var crossed = false
                        var tooClose = false
                        for (s in 0..14) {
                            val ty = o0 + (o1 - o0) * (s / 14f)
                            val px = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                            val rx = evalVerticalBridgeX(reg, ty, horizonArchFactor, regularLaneStepPx, evalWaveX)
                            val nearOwn = abs(ty - anchorY) < nodeStartClear && abs(rx - anchorX) < nodeStartClear
                            val diff = px - rx
                            if (!nearOwn) {
                                if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                    crossed = true
                                    break
                                }
                                if (abs(diff) < bridgeAvoidPx) {
                                    tooClose = true
                                }
                                if (abs(diff) > 0.5f) {
                                    prevClearDiff = diff
                                }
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
                        for (s in 0..12) {
                            val ty = o0 + (o1 - o0) * (s / 12f)
                            val px1 = evalQuarterArchVerticalPortalX(ty, anchorY, anchorX, candX, candTail, isStart)
                            val px2 = evalQuarterArchVerticalPortalX(ty, other.anchorY, other.anchorX, other.laneX, other.tailLen, other.isStart)
                            val nearSame = sameAnchor && abs(ty - anchorY) < nodeStartClear
                            val diff = px1 - px2
                            if (!nearSame) {
                                if (prevClearDiff != null && prevClearDiff * diff < 0f) {
                                    crossed = true
                                    break
                                }
                                if (abs(diff) < bridgeAvoidPx) {
                                    tooClose = true
                                }
                                if (abs(diff) > 0.5f) {
                                    prevClearDiff = diff
                                }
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

                    val jumpWidthPx = abs(candX - anchorX)
                    val penalty = waveCrossings * 500_000f +
                        portalCrossings * 300_000f +
                        bridgeCrossings * 140_000f +
                        nodeHits * 60_000f +
                        waveProxHits * 25_000f +
                        portalProxHits * 15_000f +
                        bridgeProxHits * 10_000f +
                        (1f - tFactor) * 22f +
                        (jumpWidthPx / safeDensity) * 0.8f

                    if (penalty < bestPenalty) {
                        bestPenalty = penalty
                        bestX = candX
                        bestTail = candTail
                    }
                }
            }
            return bestX to bestTail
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
            val minAllowedTail = min(minTailLenPx * 0.72f, spanH * 0.20f).coerceAtLeast(14f * safeDensity)

            val (startLaneX, startTail) = pickZeroCrossingVPortal(sy, sx, maxStartTail, minAllowedTail.coerceAtMost(maxStartTail), isStart = true)
            placed.add(PlacedVSeg(sy, sx, sy, sy + startTail + fadeTipPx, startLaneX, startTail, isStart = true))

            val (endLaneX, endTail) = pickZeroCrossingVPortal(ey, ex, maxEndTail, minAllowedTail.coerceAtMost(maxEndTail), isStart = false)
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
                // Sample exact cubic Bezier: P0=(beakX, beakY), P1=(beakX, midY), P2=(nodeX, midY), P3=(nodeX, nodeY)
                val midY = (t.beakY + t.nodeY) * 0.5f
                val steps = 12
                for (s in 0..steps) {
                    val u = s.toFloat() / steps
                    val omt = 1f - u
                    val omt2 = omt * omt
                    val u2 = u * u
                    val bx = (omt2 * omt + 3f * omt2 * u) * t.beakX + (3f * omt * u2 + u2 * u) * t.nodeX
                    val by = omt2 * omt * t.beakY + 3f * omt2 * u * midY + 3f * omt * u2 * midY + u2 * u * t.nodeY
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
                val sEnd = p.sx + p.startTailLen + p.fadeTipPx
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
                val eStart = p.ex - p.endTailLen - p.fadeTipPx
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
                val sEnd = p.sy + p.startTailLen + p.fadeTipPx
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
                val eStart = p.ey - p.endTailLen - p.fadeTipPx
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
}
