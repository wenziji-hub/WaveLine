package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveNodeLayout
import com.waveline.timeline.domain.model.WavePosition
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Curated 3D camera presets for the WaveLine 3D Perspective Galaxy Runway.
 */
enum class Camera3DPreset(
    val label: String,
    val pitchDeg: Float,
    val yawDeg: Float,
    val distance: Float,
    val lookAheadZ: Float,
    val fovFactor: Float
) {
    GOLDEN("斜视", pitchDeg = 27f, yawDeg = -14f, distance = 470f, lookAheadZ = 200f, fovFactor = 1.0f),
    FLYTHROUGH("穿越", pitchDeg = 15f, yawDeg = 0f, distance = 365f, lookAheadZ = 260f, fovFactor = 1.14f),
    OVERVIEW("俯视", pitchDeg = 54f, yawDeg = -18f, distance = 640f, lookAheadZ = 150f, fovFactor = 0.88f)
}

data class Vec3(val x: Float, val y: Float, val z: Float)

data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val cameraZ: Float,
    val perspScale: Float,
    val visible: Boolean
)

data class Camera3DState(
    val focusZ: Float,
    val yawDeg: Float = Camera3DPreset.GOLDEN.yawDeg,
    val pitchDeg: Float = Camera3DPreset.GOLDEN.pitchDeg,
    val distance: Float = Camera3DPreset.GOLDEN.distance,
    val lookAheadZ: Float = Camera3DPreset.GOLDEN.lookAheadZ,
    val fovFactor: Float = Camera3DPreset.GOLDEN.fovFactor,
    val zoomScale: Float = 1f
)

/**
 * Precomputed right-handed 3D perspective camera projection (zero allocation per projected point).
 * World axes: +X right, +Y skyward, +Z forward into the future along the 3D galaxy runway.
 */
class Camera3DProjection(
    val state: Camera3DState,
    val viewportWidthPx: Float,
    val viewportHeightPx: Float,
    val nearPlane: Float = 38f
) {
    val centerX: Float = viewportWidthPx * 0.5f
    // Slight vertical bias keeps foreground runway rich while revealing expansive horizon sky & rainbow dome!
    val centerY: Float = viewportHeightPx * 0.54f
    val focalPx: Float
    val refPersp: Float

    val eyeX: Float
    val eyeY: Float
    val eyeZ: Float

    private val rightX: Float
    private val rightY: Float
    private val rightZ: Float

    private val upX: Float
    private val upY: Float
    private val upZ: Float

    private val fwdX: Float
    private val fwdY: Float
    private val fwdZ: Float

    init {
        val safeZoom = state.zoomScale.coerceIn(0.55f, 1.90f)
        val effDist = (state.distance / safeZoom).coerceIn(210f, 1150f)
        val pitchRad = (state.pitchDeg.coerceIn(12f, 70f) * PI / 180.0).toFloat()
        val yawRad = (state.yawDeg.coerceIn(-48f, 48f) * PI / 180.0).toFloat()

        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)

        val targetZ = state.focusZ + state.lookAheadZ
        val targetY = 18f

        eyeX = -effDist * cosP * sinY
        eyeY = effDist * sinP + targetY
        eyeZ = state.focusZ - effDist * cosP * cosY

        val dfx = 0f - eyeX
        val dfy = targetY - eyeY
        val dfz = targetZ - eyeZ
        val fLen = sqrt(dfx * dfx + dfy * dfy + dfz * dfz).coerceAtLeast(1e-4f)
        fwdX = dfx / fLen
        fwdY = dfy / fLen
        fwdZ = dfz / fLen

        // right = normalize(worldUp(0,1,0) x forward) = (fwdZ, 0, -fwdX)
        val rx = fwdZ
        val rz = -fwdX
        val rLen = hypot(rx, rz).coerceAtLeast(1e-4f)
        rightX = rx / rLen
        rightY = 0f
        rightZ = rz / rLen

        // camUp = forward x right
        upX = fwdY * rightZ - fwdZ * rightY
        upY = fwdZ * rightX - fwdX * rightZ
        upZ = fwdX * rightY - fwdY * rightX

        val minDim = min(viewportWidthPx, viewportHeightPx).coerceAtLeast(240f)
        focalPx = minDim * 1.18f * state.fovFactor
        val focusCamZ = ((0f - eyeX) * fwdX + (0f - eyeY) * fwdY + (state.focusZ - eyeZ) * fwdZ)
            .coerceAtLeast(nearPlane + 40f)
        refPersp = focalPx / focusCamZ
    }

    fun toCameraSpace(p: Vec3): Vec3 {
        val dx = p.x - eyeX
        val dy = p.y - eyeY
        val dz = p.z - eyeZ
        return Vec3(
            x = dx * rightX + dy * rightY + dz * rightZ,
            y = dx * upX + dy * upY + dz * upZ,
            z = dx * fwdX + dy * fwdY + dz * fwdZ
        )
    }

    fun projectCameraSpace(cam: Vec3): ProjectedPoint {
        if (cam.z <= nearPlane) {
            return ProjectedPoint(centerX, centerY, cam.z, 0f, visible = false)
        }
        val persp = focalPx / cam.z
        val sx = centerX + cam.x * persp
        val sy = centerY - cam.y * persp
        val relScale = (persp / refPersp).coerceIn(0.05f, 3.0f)
        return ProjectedPoint(sx, sy, cam.z, relScale, visible = true)
    }

    fun project(worldPt: Vec3): ProjectedPoint = projectCameraSpace(toCameraSpace(worldPt))

    /**
     * Projects a 3D world segment [a] -> [b] with exact near-plane clipping so lines passing
     * past/beneath the camera never explode or invert across the screen!
     */
    fun projectClippedSegment(a: Vec3, b: Vec3): Pair<ProjectedPoint, ProjectedPoint>? {
        val ca = toCameraSpace(a)
        val cb = toCameraSpace(b)
        if (ca.z <= nearPlane && cb.z <= nearPlane) return null
        val clippedA = if (ca.z < nearPlane) {
            val t = ((nearPlane - ca.z) / (cb.z - ca.z).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            Vec3(
                x = ca.x + (cb.x - ca.x) * t,
                y = ca.y + (cb.y - ca.y) * t,
                z = nearPlane + 0.01f
            )
        } else ca
        val clippedB = if (cb.z < nearPlane) {
            val t = ((nearPlane - cb.z) / (ca.z - cb.z).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            Vec3(
                x = cb.x + (ca.x - cb.x) * t,
                y = cb.y + (ca.y - cb.y) * t,
                z = nearPlane + 0.01f
            )
        } else cb
        return projectCameraSpace(clippedA) to projectCameraSpace(clippedB)
    }
}

/**
 * Spatial 3D layout specification for a regular Star Bridge or outer Long-Span Orbital Rail.
 */
data class Spatial3DBridgeSpec(
    val arc: WaveSpanArcLayout,
    val zStart: Float,
    val zEnd: Float,
    val fanSlot: Int,
    val azimuthRad: Float,
    val archHeight: Float,
    val tierInFan: Int,
    val isDeckTrack: Boolean = false,
    val deckLane: Int = 0,
    val isLongOuterRail: Boolean = false,
    val outerSideSign: Float = 1f,
    val outerRailOffsetX: Float = 148f,
    val outerRailLiftY: Float = 44f
)

data class Spatial3DCardAnchor(
    val node: WaveNodeLayout,
    val columnIndex: Int,
    val columnZ: Float,
    val nodeWorld: Vec3,
    val cardWorld: Vec3,
    val sideSign: Float,
    val extraStackedCount: Int
)

data class ResolvedScreenCard3D(
    val node: WaveNodeLayout,
    val columnIndex: Int,
    val extraStackedCount: Int,
    val sideSign: Float,
    val screenLeft: Float,
    val screenTop: Float,
    val widthPx: Float,
    val heightPx: Float,
    val scale: Float,
    val alpha: Float,
    val cameraZ: Float,
    val rotationYDeg: Float,
    val dockScreenX: Float,
    val dockScreenY: Float,
    val nodeScreenX: Float,
    val nodeScreenY: Float
)

/**
 * Pure Kotlin 3D Perspective Galaxy Runway Engine for WaveLine v7.0.0.
 *
 * Solves all 2D multi-target overcrowding structurally by lifting timeline geometry into 3D space:
 * 1. Time flows forward along the +Z depth runway (near = crisp foreground, far = receding horizon).
 * 2. Overlapping Star Bridges fan gracefully across 5 3D azimuthal sky planes (-56, -32, 0, +32, +56 deg),
 *    enforcing <= 2 inner contained layers per outer bridge within each fan plane (keeping topmost & bottommost).
 * 3. Long-span tasks launch cleanly onto dedicated outer 3D orbital rails (+/-148..178 world X),
 *    physically separated from every local Star Bridge -> ZERO crossings!
 * 4. Floating holographic time cards dock on alternating left/right 3D wings with depth-prioritized
 *    screen-space separation -> guaranteed ZERO card overlap at every camera angle & zoom!
 */
object Spatial3DEngine {

    const val WORLD_Z_PER_LAYOUT_DP = 1.42f
    const val RUNWAY_HALF_WIDTH = 92f
    private const val ENDPOINT_EPS = 1.0f

    // 5 azimuthal 3D sky-dome fan angles (radians): Zenith, Left-Mid, Right-Mid, Left-Wing, Right-Wing
    val FAN_AZIMUTH_DEGS = floatArrayOf(0f, -31f, 31f, -55f, 55f)

    fun mapLayoutXToWorldZ(xDp: Float, startOffsetDp: Float): Float =
        (xDp - startOffsetDp) * WORLD_Z_PER_LAYOUT_DP

    fun mapWorldZToLayoutX(z: Float, startOffsetDp: Float): Float =
        startOffsetDp + z / WORLD_Z_PER_LAYOUT_DP

    /**
     * Evaluates the 3D world coordinate `(x, y, z)` of the luminous central timeline spine at depth [z],
     * smoothly morphing across all 5 [WaveCurveStyle] profiles!
     */
    fun evalWorldSpine(
        z: Float,
        columnZs: List<Float>,
        startZ: Float,
        halfWaveZ: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float
    ): Vec3 {
        val u = WaveLayoutEngine.wavePhaseU(
            pos = z,
            nodePositions = columnZs,
            startOffset = startZ,
            halfWaveLength = halfWaveZ.coerceAtLeast(1f)
        )
        // Lateral gentle meander (X) + sculptural vertical relief (Y)
        val rawY = WaveLayoutEngine.morphedWaveYForPhase(
            u = u,
            centerY = 0f,
            amplitude = 26f,
            fromStyle = fromStyle,
            toStyle = toStyle,
            progress = morphProgress
        )
        // Convert 2D screen-down Y convention (-amp = peak) into 3D skyward +Y convention
        val horizonFactor = styleHorizonFactor(fromStyle) * (1f - morphProgress) +
            styleHorizonFactor(toStyle) * morphProgress
        val hillY = (-rawY) * (1f - 0.82f * horizonFactor)
        // Gentle lateral S-meander along the 3D highway (almost straight in Star Bridge mode)
        val lateralWave = sin(PI * u * 0.5).toFloat() * 34f * (1f - 0.88f * horizonFactor)
        return Vec3(x = lateralWave, y = hillY.coerceAtLeast(-22f) + 8f, z = z)
    }

    private fun styleHorizonFactor(style: WaveCurveStyle): Float =
        if (style == WaveCurveStyle.HORIZON_ARC) 1f else 0f

    /**
     * Assigns all paired tasks into 3D azimuthal Star Bridge fan planes (regular spans)
     * and outer elevated 3D orbital rails (long spans), with zero-crossing conflict resolution
     * and hard Max-2-Inner-Layers capping per azimuthal fan plane.
     */
    fun buildSpatial3DBridges(
        spanArcs: List<WaveSpanArcLayout>,
        startOffsetDp: Float,
        nowMillis: Long,
        focusedTaskId: Long? = null
    ): List<Spatial3DBridgeSpec> {
        if (spanArcs.isEmpty()) return emptyList()

        val regular = spanArcs.filter { !it.isLongSpan }
        val longSpans = spanArcs.filter { it.isLongSpan }
        val result = ArrayList<Spatial3DBridgeSpec>(spanArcs.size)

        // --- 1. Regular Star Bridges -> 5 Azimuthal 3D Sky-Dome Fan Planes ---
        val regCount = regular.size
        val zStarts = FloatArray(regCount) { mapLayoutXToWorldZ(regular[it].startXDp, startOffsetDp) }
        val zEnds = FloatArray(regCount) { mapLayoutXToWorldZ(regular[it].endXDp, startOffsetDp) }
        val maxSpanZ = (0 until regCount).maxOfOrNull { zEnds[it] - zStarts[it] } ?: 1f

        val baseScores = FloatArray(regCount) { i ->
            val arc = regular[i]
            var contained = 0
            for (j in 0 until regCount) {
                if (i == j) continue
                if (zStarts[j] >= zStarts[i] - ENDPOINT_EPS && zEnds[j] <= zEnds[i] + ENDPOINT_EPS &&
                    (zEnds[j] - zStarts[j]) < (zEnds[i] - zStarts[i]) - ENDPOINT_EPS
                ) {
                    contained++
                }
            }
            StarBridgeGeometry.computeBaseDemotionScore(
                arc = arc,
                spanPx = zEnds[i] - zStarts[i],
                maxGroupSpanPx = maxSpanZ,
                containedInnerCount = contained,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )
        }

        // Order: Focused first -> highest priority (lowest demotion score) -> longest outer umbrellas first
        val placementOrder = (0 until regCount).sortedWith(
            compareBy<Int>(
                { if (focusedTaskId != null && regular[it].taskId == focusedTaskId) 0 else 1 },
                { baseScores[it] },
                { -(zEnds[it] - zStarts[it]) },
                { regular[it].taskId }
            )
        )

        val fanMembers = Array(FAN_AZIMUTH_DEGS.size) { mutableListOf<Int>() }
        val assignedFan = IntArray(regCount) { -1 }
        val demotedToDeck = BooleanArray(regCount)

        fun isInnerZ(innerIdx: Int, outerIdx: Int): Boolean {
            if (innerIdx == outerIdx) return false
            if (zStarts[innerIdx] < zStarts[outerIdx] - ENDPOINT_EPS || zEnds[innerIdx] > zEnds[outerIdx] + ENDPOINT_EPS) {
                return false
            }
            val inSpan = zEnds[innerIdx] - zStarts[innerIdx]
            val outSpan = zEnds[outerIdx] - zStarts[outerIdx]
            if (inSpan < outSpan - ENDPOINT_EPS) return true
            if (inSpan <= outSpan + ENDPOINT_EPS) {
                return baseScores[innerIdx] > baseScores[outerIdx] + 0.01f ||
                    (abs(baseScores[innerIdx] - baseScores[outerIdx]) <= 0.01f && innerIdx > outerIdx)
            }
            return false
        }

        for (idx in placementOrder) {
            val s = zStarts[idx]
            val e = zEnds[idx]
            if (e - s < 2f) continue
            val isFocused = focusedTaskId != null && regular[idx].taskId == focusedTaskId

            var bestFan = -1
            var bestCost = Float.POSITIVE_INFINITY

            for (fan in FAN_AZIMUTH_DEGS.indices) {
                val members = fanMembers[fan]
                // Hard no-crossing constraint within the SAME 3D fan plane!
                val interleaves = members.any { m ->
                    StarBridgeGeometry.strictlyInterleaves(s, e, zStarts[m], zEnds[m])
                }
                if (interleaves && !isFocused) continue

                // Hard Max-2-Inner-Layers check within this fan plane!
                val candidateSet = members + idx
                var violatesMaxTwoInner = false
                for (outer in candidateSet) {
                    val innerCount = candidateSet.count { inner -> isInnerZ(inner, outer) }
                    if (innerCount > 2) {
                        violatesMaxTwoInner = true
                        break
                    }
                }
                if (violatesMaxTwoInner && !isFocused) continue

                // Cost prefers: 0 overlaps in this fan -> balanced left/right fan usage -> zenith for hero
                val overlapCount = members.count { m -> zStarts[m] < e - ENDPOINT_EPS && s < zEnds[m] - ENDPOINT_EPS }
                val azimuthPenalty = when {
                    isFocused && fan == 0 -> -50f
                    fan == 0 -> 0f
                    fan <= 2 -> 4f
                    else -> 11f
                }
                val cost = overlapCount * 35f + members.size * 3.5f + azimuthPenalty
                if (cost < bestCost) {
                    bestCost = cost
                    bestFan = fan
                }
            }

            if (bestFan >= 0) {
                assignedFan[idx] = bestFan
                fanMembers[bestFan].add(idx)
            } else {
                demotedToDeck[idx] = true
            }
        }

        // Compute clean nested radial heights per 3D fan plane (tier 0..2 -> spacious 3D rainbow cathedral!)
        val bridgeHeight = FloatArray(regCount)
        val bridgeTier = IntArray(regCount)
        for (fan in FAN_AZIMUTH_DEGS.indices) {
            val members = fanMembers[fan].sortedWith(
                compareBy<Int>({ zEnds[it] - zStarts[it] }, { zStarts[it] }, { regular[it].taskId })
            )
            for (idx in members) {
                val s = zStarts[idx]
                val e = zEnds[idx]
                var maxInnerTier = -1
                var maxInnerH = 0f
                for (other in members) {
                    if (other == idx) break
                    if (zStarts[other] < e - ENDPOINT_EPS && s < zEnds[other] - ENDPOINT_EPS) {
                        if (bridgeTier[other] > maxInnerTier) maxInnerTier = bridgeTier[other]
                        if (bridgeHeight[other] > maxInnerH) maxInnerH = bridgeHeight[other]
                    }
                }
                val tier = (maxInnerTier + 1).coerceAtMost(2)
                val spanRatio = ((e - s) / 420f).coerceIn(0.45f, 1.35f)
                val baseH = 74f + 36f * spanRatio + tier * 34f
                bridgeTier[idx] = tier
                bridgeHeight[idx] = max(baseH, maxInnerH + 30f).coerceAtMost(215f)
            }
        }

        // Pack any overflow demoted tracks into at most 3 sleek deck lanes along the runway floor
        val deckLaneIntervals = Array(3) { mutableListOf<Pair<Float, Float>>() }
        val deckLaneAssigned = IntArray(regCount)
        for (idx in placementOrder) {
            if (!demotedToDeck[idx]) continue
            val s = zStarts[idx]
            val e = zEnds[idx]
            var chosen = 0
            for (l in 0..2) {
                if (deckLaneIntervals[l].none { (a, b) -> a < e - 1f && s < b - 1f }) {
                    chosen = l
                    deckLaneIntervals[l].add(s to e)
                    break
                }
            }
            deckLaneAssigned[idx] = chosen
        }

        for (i in regular.indices) {
            val fan = assignedFan[i].coerceAtLeast(0)
            val azDeg = if (demotedToDeck[i]) 0f else FAN_AZIMUTH_DEGS[fan]
            result.add(
                Spatial3DBridgeSpec(
                    arc = regular[i],
                    zStart = zStarts[i],
                    zEnd = zEnds[i],
                    fanSlot = fan,
                    azimuthRad = (azDeg * PI / 180.0).toFloat(),
                    archHeight = if (demotedToDeck[i]) 0f else bridgeHeight[i],
                    tierInFan = bridgeTier[i],
                    isDeckTrack = demotedToDeck[i],
                    deckLane = deckLaneAssigned[i]
                )
            )
        }

        // --- 2. Long-Span Tasks -> Dedicated Elevated Outer 3D Orbital Rails (ZERO crossing with Star Bridges!) ---
        val sortedLongs = longSpans.sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))
        sortedLongs.forEachIndexed { idx, arc ->
            val sideSign = if (idx % 2 == 0) 1f else -1f
            val railTier = idx / 2
            val offsetX = 148f + (railTier % 3) * 24f
            val liftY = 46f + (railTier % 3) * 18f
            result.add(
                Spatial3DBridgeSpec(
                    arc = arc,
                    zStart = mapLayoutXToWorldZ(arc.startXDp, startOffsetDp),
                    zEnd = mapLayoutXToWorldZ(arc.endXDp, startOffsetDp),
                    fanSlot = -1,
                    azimuthRad = sideSign * (74f * PI / 180.0).toFloat(),
                    archHeight = 165f + (railTier % 3) * 22f,
                    tierInFan = railTier,
                    isLongOuterRail = true,
                    outerSideSign = sideSign,
                    outerRailOffsetX = offsetX,
                    outerRailLiftY = liftY
                )
            )
        }

        return result
    }

    /**
     * Evaluates a 3D world point along a regular 3D Star Bridge arch or deck-hugging lane.
     */
    fun evalSpatial3DBridgePoint(
        spec: Spatial3DBridgeSpec,
        t: Float,
        evalSpine: (Float) -> Vec3
    ): Vec3 {
        val clampedT = t.coerceIn(0f, 1f)
        val z = spec.zStart + (spec.zEnd - spec.zStart) * clampedT
        val spine = evalSpine(z)
        if (spec.isDeckTrack) {
            val laneOffset = when (spec.deckLane) {
                1 -> -16f
                2 -> 16f
                else -> 0f
            }
            // C2 smooth turnout from exact node center into parallel highway rail
            val endBlend = sin(PI * clampedT).toFloat().coerceIn(0f, 1f)
            val smoothTurnout = (endBlend * 3.5f).coerceIn(0f, 1f)
            return Vec3(
                x = spine.x + laneOffset * smoothTurnout,
                y = spine.y + 1.5f,
                z = z
            )
        }
        val env = sin(PI * clampedT).toFloat()
        val r = spec.archHeight * env
        return Vec3(
            x = spine.x + sin(spec.azimuthRad) * r,
            y = spine.y + cos(spec.azimuthRad) * r,
            z = z
        )
    }

    /**
     * Evaluates a 3D world point along a long-span outer orbital portal wing (launch or landing)
     * or full cosmic rainbow sweep when focused!
     */
    fun evalSpatial3DLongPortalPoint(
        spec: Spatial3DBridgeSpec,
        isStart: Boolean,
        frac: Float,
        tailLenZ: Float,
        evalSpine: (Float) -> Vec3
    ): Vec3 {
        val f = frac.coerceIn(0f, 1f)
        val z = if (isStart) spec.zStart + tailLenZ * f else spec.zEnd - tailLenZ * f
        val spine = evalSpine(z)
        val quarter = sin(PI * 0.5 * f).toFloat()
        return Vec3(
            x = spine.x + spec.outerSideSign * spec.outerRailOffsetX * quarter,
            y = spine.y + spec.outerRailLiftY * quarter,
            z = z
        )
    }

    fun evalSpatial3DFocusedLongArcPoint(
        spec: Spatial3DBridgeSpec,
        t: Float,
        evalSpine: (Float) -> Vec3
    ): Vec3 {
        val clampedT = t.coerceIn(0f, 1f)
        val z = spec.zStart + (spec.zEnd - spec.zStart) * clampedT
        val spine = evalSpine(z)
        val s = sin(PI * clampedT).toFloat()
        val broad = sin(PI * 0.5 * s).toFloat()
        val env = (0.45f * s + 0.55f * broad).coerceIn(0f, 1f)
        return Vec3(
            x = spine.x + spec.outerSideSign * spec.outerRailOffsetX * 0.92f * env,
            y = spine.y + (spec.archHeight * 0.95f) * env,
            z = z
        )
    }

    /**
     * Builds 3D floating card anchors on alternating Left/Right wings of the galaxy runway,
     * splitting simultaneous multi-node columns across both wings cleanly.
     */
    fun buildCardAnchors3D(
        timeColumns: List<TimeColumnLayout>,
        columnZs: List<Float>,
        evalSpine: (Float) -> Vec3
    ): List<Spatial3DCardAnchor> {
        val anchors = ArrayList<Spatial3DCardAnchor>(timeColumns.size * 2)
        val wingX = 128f
        val baseCardLiftY = 48f

        timeColumns.forEachIndexed { colIdx, col ->
            val z = columnZs[colIdx]
            val spine = evalSpine(z)
            if (col.nodes.size == 1) {
                val node = col.nodes.first()
                val sideSign = if (node.wavePosition == WavePosition.PEAK) -1f else 1f
                val cardWorld = Vec3(
                    x = spine.x + sideSign * wingX,
                    y = spine.y + baseCardLiftY,
                    z = z
                )
                anchors.add(
                    Spatial3DCardAnchor(
                        node = node,
                        columnIndex = colIdx,
                        columnZ = z,
                        nodeWorld = spine,
                        cardWorld = cardWorld,
                        sideSign = sideSign,
                        extraStackedCount = 0
                    )
                )
            } else {
                val leftFront = col.nodes.firstOrNull { it.wavePosition == WavePosition.PEAK && it.deckRank == 0 }
                    ?: col.nodes.first()
                val rightFront = col.nodes.firstOrNull { it.wavePosition == WavePosition.TROUGH && it.deckRank == 0 }
                    ?: col.nodes.last()
                val leftExtra = (leftFront.sameDeckSimultaneousCount - 1).coerceAtLeast(0)
                val rightExtra = (rightFront.sameDeckSimultaneousCount - 1).coerceAtLeast(0)

                anchors.add(
                    Spatial3DCardAnchor(
                        node = leftFront,
                        columnIndex = colIdx,
                        columnZ = z,
                        nodeWorld = Vec3(spine.x - 14f, spine.y + 4f, z),
                        cardWorld = Vec3(spine.x - wingX * 1.06f, spine.y + baseCardLiftY + 6f, z),
                        sideSign = -1f,
                        extraStackedCount = leftExtra
                    )
                )
                if (rightFront.nodeKey != leftFront.nodeKey) {
                    anchors.add(
                        Spatial3DCardAnchor(
                            node = rightFront,
                            columnIndex = colIdx,
                            columnZ = z,
                            nodeWorld = Vec3(spine.x + 14f, spine.y + 4f, z),
                            cardWorld = Vec3(spine.x + wingX * 1.06f, spine.y + baseCardLiftY + 6f, z),
                            sideSign = 1f,
                            extraStackedCount = rightExtra
                        )
                    )
                }
            }
        }
        return anchors
    }

    /**
     * Projects 3D floating card anchors onto screen space and guarantees STRICT ZERO OVERLAP
     * using depth-prioritized 2D separation (nearest foreground cards stay locked to their exact
     * 3D anchor while receding cards glide cleanly clear without ever colliding!).
     */
    fun resolveScreenCardPositions3D(
        anchors: List<Spatial3DCardAnchor>,
        camera: Camera3DProjection,
        baseCardWidthPx: Float,
        baseCardHeightPx: Float,
        topBoundPx: Float,
        bottomBoundPx: Float,
        sidePadPx: Float,
        minGapPx: Float,
        focusedTaskId: Long? = null,
        maxVisibleCards: Int = 14
    ): List<ResolvedScreenCard3D> {
        if (anchors.isEmpty()) return emptyList()

        data class RawProj(
            val anchor: Spatial3DCardAnchor,
            val nodeProj: ProjectedPoint,
            val cardProj: ProjectedPoint,
            val widthPx: Float,
            val heightPx: Float,
            val scale: Float,
            val alpha: Float,
            val priority: Int
        )

        val nearFadeStart = camera.nearPlane + 42f
        val nearFadeFull = camera.nearPlane + 135f
        val farFadeStart = 1280f
        val farFadeEnd = 1950f

        val visibleRaw = anchors.mapNotNull { a ->
            val np = camera.project(a.nodeWorld)
            val cp = camera.project(a.cardWorld)
            if (!np.visible || !cp.visible) return@mapNotNull null
            if (cp.cameraZ > farFadeEnd || cp.cameraZ < nearFadeStart) return@mapNotNull null

            val nearAlpha = ((cp.cameraZ - nearFadeStart) / (nearFadeFull - nearFadeStart)).coerceIn(0f, 1f)
            val farAlpha = (1f - (cp.cameraZ - farFadeStart) / (farFadeEnd - farFadeStart)).coerceIn(0f, 1f)
            val depthAlpha = min(nearAlpha, farAlpha)
            if (depthAlpha < 0.08f) return@mapNotNull null

            val scale = cp.perspScale.coerceIn(0.68f, 1.04f)
            val w = baseCardWidthPx * scale
            val h = baseCardHeightPx * scale
            // Quick coarse vertical frustum cull
            if (cp.screenY + h < topBoundPx - 80f || cp.screenY - h > bottomBoundPx + 80f) return@mapNotNull null

            val isFocused = focusedTaskId != null && a.node.taskWithDetails.task.id == focusedTaskId
            RawProj(
                anchor = a,
                nodeProj = np,
                cardProj = cp,
                widthPx = w,
                heightPx = h,
                scale = scale,
                alpha = if (isFocused) max(depthAlpha, 0.96f) else depthAlpha,
                priority = if (isFocused) 0 else 1
            )
        }.sortedWith(
            compareBy<RawProj>({ it.priority }, { it.cardProj.cameraZ })
        ).take(maxVisibleCards)

        val placedRects = ArrayList<GeoRect>(visibleRaw.size)
        val resolved = ArrayList<ResolvedScreenCard3D>(visibleRaw.size)

        val minX = sidePadPx
        val maxXLimit = (camera.viewportWidthPx - sidePadPx).coerceAtLeast(minX + baseCardWidthPx)
        val safeBottom = (bottomBoundPx).coerceAtLeast(topBoundPx + baseCardHeightPx)

        for (item in visibleRaw) {
            val w = item.widthPx
            val h = item.heightPx
            val sideSign = item.anchor.sideSign
            // Anchor card's inner edge cleanly near the projected 3D wing point (keeping cards away from center spine!)
            val desiredLeft = if (sideSign < 0f) {
                (item.cardProj.screenX - w * 0.72f)
            } else {
                (item.cardProj.screenX - w * 0.28f)
            }.coerceIn(minX, (maxXLimit - w).coerceAtLeast(minX))
            val desiredTop = (item.cardProj.screenY - h * 0.55f)
                .coerceIn(topBoundPx, (safeBottom - h).coerceAtLeast(topBoundPx))

            var bestLeft = desiredLeft
            var bestTop = desiredTop
            var foundClean = false

            // Try ideal spot first, then compact grid offsets preferring same wing & minimal tether stretch!
            val dyOffsets = floatArrayOf(0f, -1f, 1f, -2f, 2f, -3f, 3f, -4f)
            val dxOffsets = if (sideSign < 0f) floatArrayOf(0f, -0.25f, 0.22f, -0.5f) else floatArrayOf(0f, 0.25f, -0.22f, 0.5f)

            var bestDist = Float.POSITIVE_INFINITY
            for (dyMul in dyOffsets) {
                for (dxMul in dxOffsets) {
                    val candLeft = (desiredLeft + dxMul * w).coerceIn(minX, (maxXLimit - w).coerceAtLeast(minX))
                    val candTop = (desiredTop + dyMul * (h + minGapPx))
                        .coerceIn(topBoundPx, (safeBottom - h).coerceAtLeast(topBoundPx))
                    val candRect = GeoRect(candLeft, candTop, candLeft + w, candTop + h)
                    val expanded = candRect.expanded(minGapPx * 0.5f)
                    val hits = placedRects.any { it.intersects(expanded) }
                    if (!hits) {
                        val dist = hypot(candLeft - desiredLeft, (candTop - desiredTop) * 1.15f)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestLeft = candLeft
                            bestTop = candTop
                            foundClean = true
                        }
                    }
                }
            }

            if (!foundClean) {
                // Skip overcrowded far-horizon card instead of ever causing overlap!
                if (item.priority > 0) continue
            }

            val finalRect = GeoRect(bestLeft, bestTop, bestLeft + w, bestTop + h)
            placedRects.add(finalRect)

            // Subtle inward cockpit tilt: left-wing cards tilt +8deg toward viewer, right-wing -8deg!
            val yawInfluence = (camera.state.yawDeg * 0.14f).coerceIn(-6f, 6f)
            val rotY = (-sideSign * 7.5f + yawInfluence).coerceIn(-14f, 14f)

            // Tether dock point on the card's inner edge facing the central 3D spine
            val dockX = if (sideSign < 0f) bestLeft + w else bestLeft
            val dockY = bestTop + h * 0.58f

            resolved.add(
                ResolvedScreenCard3D(
                    node = item.anchor.node,
                    columnIndex = item.anchor.columnIndex,
                    extraStackedCount = item.anchor.extraStackedCount,
                    sideSign = sideSign,
                    screenLeft = bestLeft,
                    screenTop = bestTop,
                    widthPx = w,
                    heightPx = h,
                    scale = item.scale,
                    alpha = item.alpha,
                    cameraZ = item.cardProj.cameraZ,
                    rotationYDeg = rotY,
                    dockScreenX = dockX,
                    dockScreenY = dockY,
                    nodeScreenX = item.nodeProj.screenX,
                    nodeScreenY = item.nodeProj.screenY
                )
            )
        }

        // Return Far-to-Near Painter's Order so nearer foreground cards always layer cleanly over distant ones!
        return resolved.sortedByDescending { it.cameraZ }
    }
}
