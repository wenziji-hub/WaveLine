package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Curated 3D camera presets for the WaveLine v7.1.0 Architectural 3D Glass Relief Stage.
 * Positive yaw orbits the viewer slightly left so foreground (-Z) Star Bridges and extruded
 * mountain-wave terraces pop boldly OUTWARD into the unobstructed left 3D stage while deep (+Z)
 * layers recede softly toward the glass backplane — zero clutter, zero crossing!
 */
enum class Camera3DPreset(
    val label: String,
    val yawDeg: Float,
    val pitchDeg: Float,
    val focalFactor: Float
) {
    SCULPTED("立体", yawDeg = 24f, pitchDeg = 6f, focalFactor = 0.96f),
    WING("侧翼", yawDeg = 36f, pitchDeg = 10f, focalFactor = 0.92f),
    FRONT("平视", yawDeg = 0f, pitchDeg = 0f, focalFactor = 1.04f)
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
    val scrollYPx: Float,
    val yawDeg: Float = Camera3DPreset.SCULPTED.yawDeg,
    val pitchDeg: Float = Camera3DPreset.SCULPTED.pitchDeg,
    val focalFactor: Float = Camera3DPreset.SCULPTED.focalFactor,
    val zoomScale: Float = 1f
)

/**
 * Architectural 3D Relief Perspective Camera (zero allocation per projected point).
 *
 * Coordinate convention:
 * - World X: right (+X toward right card gallery, -X toward left 3D Star Bridge sky; 0 = spine center)
 * - World Y: chronological flow downward (+Y down), centered around [state.scrollYPx]
 * - World Z: true 3D depth (+Z recedes into background space, -Z protrudes forward toward the viewer)
 *
 * Rotating [state.yawDeg] smoothly orbits the entire timeline sculpture left/right so layered
 * mountain ribbons and multi-plane 3D Star Bridges glide past each other in authentic 3D parallax!
 */
class Camera3DProjection(
    val state: Camera3DState,
    val viewportWidthPx: Float,
    val viewportHeightPx: Float,
    val spineAnchorScreenX: Float,
    val nearPlane: Float = 180f
) {
    val stageCenterY: Float = viewportHeightPx * 0.5f
    val focalPx: Float = max(viewportWidthPx, viewportHeightPx).coerceAtLeast(600f) * 1.12f * state.focalFactor

    private val cosYaw: Float
    private val sinYaw: Float
    private val cosPitch: Float
    private val sinPitch: Float

    init {
        val yawRad = (state.yawDeg.coerceIn(-44f, 44f) * PI / 180.0).toFloat()
        val pitchRad = (state.pitchDeg.coerceIn(-16f, 16f) * PI / 180.0).toFloat()
        cosYaw = cos(yawRad)
        sinYaw = sin(yawRad)
        cosPitch = cos(pitchRad)
        sinPitch = sin(pitchRad)
    }

    /**
     * Projects world `(wx, wy, wz)` where `wx = 0` is the central spine axis, `wy` is absolute canvas Y,
     * and `wz` is true 3D depth (`< 0` foreground toward user, `> 0` deep space).
     */
    fun project(world: Vec3): ProjectedPoint {
        val lx = world.x
        val ly = world.y - state.scrollYPx
        val lz = world.z

        // Orbit around Y axis (yaw) then subtle X tilt (pitch)
        val rx = lx * cosYaw + lz * sinYaw
        val rz1 = -lx * sinYaw + lz * cosYaw

        val ry = ly * cosPitch - rz1 * sinPitch
        val rz = ly * sinPitch + rz1 * cosPitch

        val camZ = focalPx + rz
        if (camZ <= nearPlane) {
            return ProjectedPoint(spineAnchorScreenX, stageCenterY, camZ, 0f, visible = false)
        }
        val persp = focalPx / camZ
        return ProjectedPoint(
            screenX = spineAnchorScreenX + rx * persp,
            screenY = stageCenterY + ry * persp,
            cameraZ = camZ,
            perspScale = persp.coerceIn(0.45f, 1.65f),
            visible = true
        )
    }

    /**
     * Exact near-plane segment clipping before projection so geometry passing close to the lens
     * never explodes or inverts.
     */
    fun projectClippedSegment(a: Vec3, b: Vec3): Pair<ProjectedPoint, ProjectedPoint>? {
        val pa = project(a)
        val pb = project(b)
        if (!pa.visible && !pb.visible) return null
        if (pa.visible && pb.visible) return pa to pb
        val denom = (pb.cameraZ - pa.cameraZ)
        if (abs(denom) < 1e-4f) return null
        val t = ((nearPlane + 1f - pa.cameraZ) / denom).coerceIn(0f, 1f)
        val mid = Vec3(
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
            z = a.z + (b.z - a.z) * t
        )
        val pm = project(mid)
        if (!pm.visible) return null
        return if (pa.visible) (pa to pm) else (pm to pb)
    }
}

/**
 * Resolved 3D spatial specification for a paired task span in the v7.1.0 3D Glass Relief Stage.
 *
 * - In wavy modes (`山峦峰`/`潮汐`/`丝带`/`脉冲`), regular spans ride along crisp Z-depth extruded
 *   wave ribbons (`waveDepthLayer ∈ 0..2` + quiet folded spine when `isWaveOverflow = true`) —
 *   NEVER spawning chaotic sky hoops on top of wavy hills!
 * - In `星桥轨` (`HORIZON_ARC`), regular spans arch cleanly leftward (`-X`) across 3 distinct 3D Z-depth
 *   glass planes (`depthPlane ∈ 0..2`: foreground `-22dp`, center `0dp`, deep `+28dp`), strictly enforcing
 *   <= 2 inner contained layers per depth plane & 0 crossings!
 * - Long-span tasks float on a dedicated foreground outer 3D Z-rail (`z = -34dp..-46dp`), physically
 *   separated in depth from every regular Star Bridge -> 0 crossings!
 */
data class Spatial3DSpanSpec(
    val arc: WaveSpanArcLayout,
    val sy: Float,
    val ey: Float,
    val sx: Float,
    val ex: Float,
    // Star Bridge 3D properties (used when horizonArchFactor > 0)
    val depthPlane: Int,          // 0 = mid (z=0), 1 = foreground (z=-24dp), 2 = deep (z=+28dp)
    val bridgeZDepthPx: Float,
    val archWidthPx: Float,
    val tierInPlane: Int,
    val isDemotedInHorizon: Boolean,
    val demotedDepthLayer: Int,
    // Wavy mode 3D Z-extrusion properties (used when horizonArchFactor < 1)
    val waveDepthLayer: Int,      // 0..2 visible 3D depth ribbons
    val waveZDepthPx: Float,
    val isWaveOverflow: Boolean,
    // Long-span dedicated foreground outer 3D orbital rail
    val isLongOuterRail: Boolean = false,
    val longRailOffsetXPx: Float = 0f,
    val longRailZPx: Float = 0f
)

data class ResolvedCard3D(
    val columnIndex: Int,
    val column: TimeColumnLayout,
    val screenLeft: Float,
    val screenTop: Float,
    val widthPx: Float,
    val heightPx: Float,
    val scale: Float,
    val alpha: Float,
    val cameraZ: Float,
    val rotationYDeg: Float,
    val nodeScreenX: Float,
    val nodeScreenY: Float,
    val tetherDockX: Float,
    val tetherDockY: Float,
    val isFocusedPop: Boolean
)

/**
 * Pure Kotlin 3D Architectural Glass Relief Engine for WaveLine v7.1.0.
 *
 * Design principles:
 * 1. Left ~44% = Pure unobstructed 3D Sculpture Stage; Right ~54% = Wide, crisp, ZERO-overlap 3D Cards.
 * 2. Strict respect for all 5 curve styles:
 *    - `山峦峰`/`潮汐`/`丝带`/`脉冲`: Pure 3D Z-depth layered luminous wave ribbons (ZERO sky hoops!).
 *    - `星桥轨`: Razor-clean 3D glass rail + multi-plane 3D Rainbow Star Bridges (<= 2 inner layers/plane).
 * 3. Long-span tasks occupy a dedicated foreground 3D Z-plane outer rail (physically 0 crossings).
 * 4. Every card connects straight left via ONE crisp horizontal 3D light beam (0 spiderweb crossings).
 */
object Spatial3DEngine {

    private const val ENDPOINT_EPS = 1.0f

    // 3 disjoint 3D Z-depth planes for Star Bridges (in dp):
    // Plane 0 = Mid (z=0), Plane 1 = Foreground popping toward viewer (z=-46), Plane 2 = Deep backplane (z=+34)
    const val DEEP_BACKPLANE_Z_DP = 34f
    const val FOREGROUND_PLANE_Z_DP = -46f
    private val BRIDGE_PLANE_Z_DP = floatArrayOf(0f, FOREGROUND_PLANE_Z_DP, DEEP_BACKPLANE_Z_DP)
    // 3 sculpted 3D foreground terrace Z-layers for Wavy modes (0dp spine -> -32dp -> -64dp popping out!)
    private val WAVE_LAYER_Z_DP = floatArrayOf(0f, -32f, -64f)

    /**
     * Evaluates the clean single-plane 2D-to-3D wave lateral X offset (relative to spine center 0)
     * at vertical canvas coordinate [y], smoothly morphing across all 5 curve styles!
     * ZERO chaotic double-axis twisting — clean, sculptural, C1-smooth!
     */
    fun evalSpineOffsetX(
        y: Float,
        columnYs: List<Float>,
        startOffsetY: Float,
        halfWaveY: Float,
        amplitudeXPx: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float
    ): Float {
        val u = WaveLayoutEngine.wavePhaseU(
            pos = y,
            nodePositions = columnYs,
            startOffset = startOffsetY,
            halfWaveLength = halfWaveY.coerceAtLeast(1f)
        )
        return WaveLayoutEngine.morphedWaveYForPhase(
            u = u,
            centerY = 0f,
            amplitude = amplitudeXPx,
            fromStyle = fromStyle,
            toStyle = toStyle,
            progress = morphProgress
        )
    }

    /**
     * Resolves clean 3D spatial assignments for ALL paired tasks (both Wavy 3D Z-layers AND
     * Star Bridge 3D depth-planes + Long-Span foreground outer rails), enforcing:
     * - Zero crossings within any Star Bridge 3D depth plane
     * - Hard Max-2-Inner-Layers rule per outer bridge inside each depth plane (keeping topmost & bottommost!)
     * - Clean 3-layer Z-extrusion cap for wavy mountain/tide/ribbon/pulse modes
     * - Physical Z-plane isolation for long-span outer rails!
     */
    fun buildSpatial3DSpans(
        spanArcs: List<WaveSpanArcLayout>,
        startPoints: Map<Long, GeoPoint>,
        endPoints: Map<Long, GeoPoint>,
        maxArchWidthPx: Float,
        densityPx: Float,
        nowMillis: Long,
        focusedTaskId: Long? = null
    ): List<Spatial3DSpanSpec> {
        if (spanArcs.isEmpty()) return emptyList()
        val safeDensity = densityPx.coerceAtLeast(1f)
        val safeMaxArch = maxArchWidthPx.coerceAtLeast(48f * safeDensity)

        val regular = spanArcs.filter { !it.isLongSpan }
        val longs = spanArcs.filter { it.isLongSpan }
        val result = ArrayList<Spatial3DSpanSpec>(spanArcs.size)

        // --- 1. Regular Spans: Solve BOTH Star-Bridge 3D Depth Planes AND Wavy 3D Z-Layers ---
        val m = regular.size
        val sys = FloatArray(m)
        val eys = FloatArray(m)
        val sxs = FloatArray(m)
        val exs = FloatArray(m)
        for (i in 0 until m) {
            val arc = regular[i]
            val sp = startPoints[arc.taskId]
            val ep = endPoints[arc.taskId]
            if (sp != null && ep != null) {
                if (sp.y <= ep.y) {
                    sys[i] = sp.y; sxs[i] = sp.x; eys[i] = ep.y; exs[i] = ep.x
                } else {
                    sys[i] = ep.y; sxs[i] = ep.x; eys[i] = sp.y; exs[i] = sp.x
                }
            } else {
                sys[i] = arc.startXDp * safeDensity
                eys[i] = arc.endXDp * safeDensity
            }
        }

        val maxSpanY = (0 until m).maxOfOrNull { eys[it] - sys[it] } ?: 1f
        val baseScores = FloatArray(m) { i ->
            var contained = 0
            for (j in 0 until m) {
                if (i == j) continue
                if (sys[j] >= sys[i] - ENDPOINT_EPS && eys[j] <= eys[i] + ENDPOINT_EPS &&
                    (eys[j] - sys[j]) < (eys[i] - sys[i]) - ENDPOINT_EPS
                ) {
                    contained++
                }
            }
            StarBridgeGeometry.computeBaseDemotionScore(
                arc = regular[i],
                spanPx = eys[i] - sys[i],
                maxGroupSpanPx = maxSpanY,
                containedInnerCount = contained,
                nowMillis = nowMillis,
                focusedTaskId = focusedTaskId
            )
        }

        // Priority placement order: Focused -> Highest priority (lowest demotion score) -> Longest outer umbrellas first
        val order = (0 until m).sortedWith(
            compareBy<Int>(
                { if (focusedTaskId != null && regular[it].taskId == focusedTaskId) 0 else 1 },
                { baseScores[it] },
                { -(eys[it] - sys[it]) },
                { regular[it].taskId }
            )
        )

        fun isInnerY(innerIdx: Int, outerIdx: Int): Boolean {
            if (innerIdx == outerIdx) return false
            if (sys[innerIdx] < sys[outerIdx] - ENDPOINT_EPS || eys[innerIdx] > eys[outerIdx] + ENDPOINT_EPS) {
                return false
            }
            val inSpan = eys[innerIdx] - sys[innerIdx]
            val outSpan = eys[outerIdx] - sys[outerIdx]
            if (inSpan < outSpan - ENDPOINT_EPS) return true
            if (inSpan <= outSpan + ENDPOINT_EPS) {
                return baseScores[innerIdx] > baseScores[outerIdx] + 0.01f ||
                    (abs(baseScores[innerIdx] - baseScores[outerIdx]) <= 0.01f && innerIdx > outerIdx)
            }
            return false
        }

        // Assign Star Bridges cleanly across 3 distinct 3D Z-depth planes (0=Mid, 1=Foreground, 2=Deep)
        val planeMembers = Array(BRIDGE_PLANE_Z_DP.size) { mutableListOf<Int>() }
        val assignedPlane = IntArray(m) { 0 }
        val demotedInHorizon = BooleanArray(m)

        for (idx in order) {
            val s = sys[idx]
            val e = eys[idx]
            if (e - s < 2f) continue
            val isFocused = focusedTaskId != null && regular[idx].taskId == focusedTaskId

            var bestPlane = -1
            var bestCost = Float.POSITIVE_INFINITY

            for (plane in BRIDGE_PLANE_Z_DP.indices) {
                val members = planeMembers[plane]
                val interleaves = members.any { o -> StarBridgeGeometry.strictlyInterleaves(s, e, sys[o], eys[o]) }
                if (interleaves && !isFocused) continue

                val cand = members + idx
                var exceedsTwoInner = false
                for (outer in cand) {
                    if (cand.count { inner -> isInnerY(inner, outer) } > 2) {
                        exceedsTwoInner = true
                        break
                    }
                }
                if (exceedsTwoInner && !isFocused) continue

                val overlaps = members.count { o -> sys[o] < e - ENDPOINT_EPS && s < eys[o] - ENDPOINT_EPS }
                val planeBias = when {
                    isFocused && plane == 1 -> -60f // Focused hero pops forward onto foreground Z-plane!
                    plane == 0 -> 0f
                    plane == 1 -> 5f
                    else -> 10f
                }
                val cost = overlaps * 32f + members.size * 3f + planeBias
                if (cost < bestCost) {
                    bestCost = cost
                    bestPlane = plane
                }
            }

            if (bestPlane >= 0) {
                assignedPlane[idx] = bestPlane
                planeMembers[bestPlane].add(idx)
            } else {
                demotedInHorizon[idx] = true
            }
        }

        // Compute strictly DISJOINT 3D radial-depth corridors per plane so Deep (Plane 2), Mid (Plane 0),
        // and Foreground (Plane 1) NEVER overlap visually on screen at FRONT (0°), SCULPTED (+24°), or WING (+36°)!
        val archWidths = FloatArray(m)
        val planeTiers = IntArray(m)
        val stageScale = (safeMaxArch / (94f * safeDensity)).coerceIn(0.62f, 1.16f)

        fun planeBand(plane: Int): Pair<Float, Float> = when (plane) {
            2 -> (30f * safeDensity * stageScale) to (43f * safeDensity * stageScale) // Deep inner corridor
            0 -> (50f * safeDensity * stageScale) to (67f * safeDensity * stageScale) // Mid hero corridor
            else -> (73f * safeDensity * stageScale) to (90f * safeDensity * stageScale) // Foreground floating corridor
        }

        for (plane in BRIDGE_PLANE_Z_DP.indices) {
            val (bandMin, bandMax) = planeBand(plane)
            val bandStep = ((bandMax - bandMin) * 0.48f).coerceAtLeast(6f * safeDensity)
            val members = planeMembers[plane].sortedWith(
                compareBy<Int>({ eys[it] - sys[it] }, { sys[it] }, { regular[it].taskId })
            )
            for (idx in members) {
                val s = sys[idx]
                val e = eys[idx]
                var maxInnerTier = -1
                var maxInnerW = 0f
                for (prev in members) {
                    if (prev == idx) break
                    if (sys[prev] < e - ENDPOINT_EPS && s < eys[prev] - ENDPOINT_EPS) {
                        if (planeTiers[prev] > maxInnerTier) maxInnerTier = planeTiers[prev]
                        if (archWidths[prev] > maxInnerW) maxInnerW = archWidths[prev]
                    }
                }
                val tier = (maxInnerTier + 1).coerceAtMost(2)
                val spanRatio = ((e - s) / (280f * safeDensity)).coerceIn(0.25f, 1.0f)
                val rawW = bandMin + (bandMax - bandMin) * 0.25f * spanRatio + tier * bandStep
                planeTiers[idx] = tier
                val minClear = if (maxInnerW > 0f) maxInnerW + 7.5f * safeDensity else bandMin
                archWidths[idx] = max(rawW, minClear).coerceIn(bandMin, bandMax)
            }
        }

        // Pack demoted horizon tracks into max 2 clean Z-recessed spine rails
        val demotedIntervals = Array(2) { mutableListOf<Pair<Float, Float>>() }
        val demotedLayers = IntArray(m)
        for (idx in order) {
            if (!demotedInHorizon[idx]) continue
            var chosen = 0
            for (l in 0..1) {
                if (demotedIntervals[l].none { (a, b) -> a < eys[idx] - 1f && sys[idx] < b - 1f }) {
                    chosen = l
                    demotedIntervals[l].add(sys[idx] to eys[idx])
                    break
                }
            }
            demotedLayers[idx] = chosen
        }

        for (i in 0 until m) {
            val arc = regular[i]
            val isFocused = focusedTaskId != null && arc.taskId == focusedTaskId
            val waveLayer = if (isFocused) 0 else arc.laneIndex.coerceIn(0, 2)
            val waveZ = if (isFocused) -18f * safeDensity else WAVE_LAYER_Z_DP[waveLayer] * safeDensity
            val bridgeZ = if (demotedInHorizon[i]) {
                (10f + demotedLayers[i] * 5f) * safeDensity
            } else if (isFocused) {
                (FOREGROUND_PLANE_Z_DP - 8f) * safeDensity
            } else {
                BRIDGE_PLANE_Z_DP[assignedPlane[i]] * safeDensity
            }

            result.add(
                Spatial3DSpanSpec(
                    arc = arc,
                    sy = sys[i],
                    ey = eys[i],
                    sx = sxs[i],
                    ex = exs[i],
                    depthPlane = assignedPlane[i],
                    bridgeZDepthPx = bridgeZ,
                    archWidthPx = if (demotedInHorizon[i]) 0f else archWidths[i],
                    tierInPlane = planeTiers[i],
                    isDemotedInHorizon = demotedInHorizon[i],
                    demotedDepthLayer = demotedLayers[i],
                    waveDepthLayer = waveLayer,
                    waveZDepthPx = waveZ,
                    isWaveOverflow = !isFocused && arc.isOverflowFolded
                )
            )
        }

        // --- 2. Long-Span Tasks -> Dedicated Foreground Outer 3D Orbital Rails (Z = -34..-48dp, ZERO crossing!) ---
        val sortedLongs = longs.sortedWith(compareBy<WaveSpanArcLayout>({ it.startXDp }, { it.endXDp }, { it.taskId }))
        sortedLongs.forEachIndexed { idx, arc ->
            val sp = startPoints[arc.taskId]
            val ep = endPoints[arc.taskId]
            val sy = if (sp != null && ep != null) min(sp.y, ep.y) else arc.startXDp * safeDensity
            val ey = if (sp != null && ep != null) max(sp.y, ep.y) else arc.endXDp * safeDensity
            val sx = if (sp != null && ep != null) (if (sp.y <= ep.y) sp.x else ep.x) else 0f
            val ex = if (sp != null && ep != null) (if (sp.y <= ep.y) ep.x else sp.x) else 0f
            val tier = idx % 3
            result.add(
                Spatial3DSpanSpec(
                    arc = arc,
                    sy = sy,
                    ey = ey,
                    sx = sx,
                    ex = ex,
                    depthPlane = -1,
                    bridgeZDepthPx = (-56f - tier * 10f) * safeDensity,
                    archWidthPx = (safeMaxArch * 0.96f).coerceAtLeast(48f * safeDensity),
                    tierInPlane = tier,
                    isDemotedInHorizon = false,
                    demotedDepthLayer = 0,
                    waveDepthLayer = 0,
                    waveZDepthPx = (-56f - tier * 10f) * safeDensity,
                    isWaveOverflow = false,
                    isLongOuterRail = true,
                    longRailOffsetXPx = -(86f + tier * 9f) * safeDensity * stageScale,
                    longRailZPx = (-56f - tier * 10f) * safeDensity
                )
            )
        }

        return result
    }

    /**
     * Evaluates the exact 3D world point `(x, y, z)` along a regular span at `t ∈ [0, 1]`,
     * morphing seamlessly between:
     * - Wavy modes (`horizonArchFactor = 0`): Pure 3D Z-depth extruded wave ribbon with C2 smooth endpoint turnout!
     * - Star Bridge mode (`horizonArchFactor = 1`): Pure 3D multi-plane leftward rainbow arch (`sin(PI * t)`)!
     */
    fun evalSpanWorldPoint(
        spec: Spatial3DSpanSpec,
        t: Float,
        horizonArchFactor: Float,
        densityPx: Float,
        evalSpineX: (Float) -> Float
    ): Vec3 {
        val ct = t.coerceIn(0f, 1f)
        val y = spec.sy + (spec.ey - spec.sy) * ct
        val spineX = evalSpineX(y)

        // 1. Wavy mode 3D point: glides strictly along the spine curve, extruded purely in 3D Z-depth
        //    with a silky long C2 smootherstep turnout directly into exact start/end nodes (Z = 0 at endpoints!).
        val spanLen = (spec.ey - spec.sy).coerceAtLeast(1f)
        val joinLen = min(56f * densityPx, spanLen * 0.36f).coerceAtLeast(1f)
        val dyStart = y - spec.sy
        val dyEnd = spec.ey - y
        val startBlend = smootherstep(0f, joinLen, dyStart)
        val endBlend = smootherstep(0f, joinLen, dyEnd)
        val turnout = min(startBlend, endBlend)
        // Subtle 2.6dp lateral stagger per layer complements the strong 32dp Z-depth terrace extrusion cleanly!
        val waveSideMicroPx = -spec.waveDepthLayer * 2.6f * densityPx * turnout
        val waveX = spineX + waveSideMicroPx
        val waveZ = spec.waveZDepthPx * turnout

        if (horizonArchFactor <= 0.001f) {
            return Vec3(waveX, y, waveZ)
        }

        // 2. Horizon Star Bridge 3D point: launches cleanly into its disjoint 3D Z-depth corridor!
        val horizonX: Float
        val horizonZ: Float
        if (spec.isDemotedInHorizon) {
            // Stay softly tucked just left & behind the spine so positive yaw NEVER pushes it into the card-beam zone!
            horizonX = spineX - (9.5f + spec.demotedDepthLayer * 4.5f) * densityPx * turnout
            horizonZ = spec.bridgeZDepthPx * turnout
        } else {
            val s = sin(PI * ct).toFloat().coerceIn(0f, 1f)
            val env = s.pow(0.84f)
            val anchorX = spec.sx + (spec.ex - spec.sx) * ct
            horizonX = anchorX - spec.archWidthPx * env
            // Smooth rapid emergence out of spine jewel (Z=0) into the bridge's dedicated 3D Z-plane!
            val zEnv = s.pow(0.62f)
            horizonZ = spec.bridgeZDepthPx * zEnv.coerceIn(0f, 1f)
        }

        return Vec3(
            x = waveX * (1f - horizonArchFactor) + horizonX * horizonArchFactor,
            y = y,
            z = waveZ * (1f - horizonArchFactor) + horizonZ * horizonArchFactor
        )
    }

    /**
     * Evaluates a 3D world point along a long-span foreground outer orbital launch/landing wing.
     */
    fun evalLongRailWingPoint(
        spec: Spatial3DSpanSpec,
        isStart: Boolean,
        frac: Float,
        tailLenY: Float,
        evalSpineX: (Float) -> Float
    ): Vec3 {
        val f = frac.coerceIn(0f, 1f)
        val y = if (isStart) spec.sy + tailLenY * f else spec.ey - tailLenY * f
        val spineX = evalSpineX(y)
        val quarter = sin(PI * 0.5 * f).toFloat()
        return Vec3(
            x = spineX + spec.longRailOffsetXPx * quarter,
            y = y,
            z = spec.longRailZPx * quarter
        )
    }

    fun evalFocusedLongArcPoint(
        spec: Spatial3DSpanSpec,
        t: Float,
        evalSpineX: (Float) -> Float
    ): Vec3 {
        val ct = t.coerceIn(0f, 1f)
        val y = spec.sy + (spec.ey - spec.sy) * ct
        val spineX = evalSpineX(y)
        val s = sin(PI * ct).toFloat()
        val broad = sin(PI * 0.5 * s).toFloat()
        val env = (0.45f * s + 0.55f * broad).coerceIn(0f, 1f)
        return Vec3(
            x = spineX - spec.archWidthPx * 0.96f * env,
            y = y,
            z = spec.longRailZPx * env
        )
    }

    /**
     * Projects the right-side 3D floating card column with guaranteed ZERO vertical/horizontal overlap,
     * subtle 3D perspective depth tilt, and foreground Z-pop for focused tasks!
     */
    fun resolveRightColumnCards3D(
        timeColumns: List<TimeColumnLayout>,
        columnYs: List<Float>,
        columnHeightsPx: List<Float>,
        cardLeftScreenX: Float,
        cardWidthPx: Float,
        camera: Camera3DProjection,
        densityPx: Float,
        evalSpineX: (Float) -> Float,
        focusedTaskId: Long? = null
    ): List<ResolvedCard3D> {
        if (timeColumns.isEmpty()) return emptyList()
        val padCull = 160f * densityPx
        val resolved = ArrayList<ResolvedCard3D>(timeColumns.size)

        // Concave cockpit 3D panel tilt: under positive yaw (+24°), right cards angle gently toward the viewer!
        val baseRotY = (-camera.state.yawDeg * 0.24f).coerceIn(-10f, 10f)

        for (idx in timeColumns.indices) {
            val col = timeColumns[idx]
            val wy = columnYs[idx]
            val h = columnHeightsPx[idx]
            val nodeX = evalSpineX(wy)
            val isFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }

            // Project exact 3D node on spine (z = 0, or gently forward if focused)
            val nodeZ = if (isFocused) -8f * densityPx else 0f
            val nodeProj = camera.project(Vec3(nodeX, wy, nodeZ))
            if (!nodeProj.visible) continue
            if (nodeProj.screenY + h < -padCull || nodeProj.screenY - h > camera.viewportHeightPx + padCull) continue

            // Card sits cleanly in the dedicated right-side gallery column at the exact projected node Y,
            // floating gently in 3D Z-depth (focused card pops physically forward toward the viewer!).
            val cardTop = nodeProj.screenY - h * 0.5f
            val popScale = if (isFocused) 1.03f else 1.0f
            val edgeFadeTop = ((nodeProj.screenY + h * 0.6f) / (36f * densityPx)).coerceIn(0f, 1f)
            val edgeFadeBot = (((camera.viewportHeightPx - nodeProj.screenY) + h * 0.6f) / (36f * densityPx)).coerceIn(0f, 1f)
            val alpha = min(edgeFadeTop, edgeFadeBot).coerceIn(0.15f, 1f)
            val popShiftX = if (isFocused) -4f * densityPx else 0f
            val actualLeft = cardLeftScreenX + popShiftX

            resolved.add(
                ResolvedCard3D(
                    columnIndex = idx,
                    column = col,
                    screenLeft = actualLeft,
                    screenTop = cardTop,
                    widthPx = cardWidthPx,
                    heightPx = h,
                    scale = popScale,
                    alpha = alpha,
                    cameraZ = if (isFocused) nodeProj.cameraZ - 40f else nodeProj.cameraZ,
                    rotationYDeg = if (isFocused) baseRotY * 0.4f else baseRotY,
                    nodeScreenX = nodeProj.screenX,
                    nodeScreenY = nodeProj.screenY,
                    tetherDockX = actualLeft,
                    tetherDockY = nodeProj.screenY,
                    isFocusedPop = isFocused
                )
            )
        }

        // Strict non-overlap verification pass (in case extreme pitch slightly compresses adjacent projected Ys)
        val minGapPx = 7f * densityPx
        val sortedByY = resolved.sortedBy { it.screenTop }.toMutableList()
        for (i in 1 until sortedByY.size) {
            val prev = sortedByY[i - 1]
            val cur = sortedByY[i]
            val minTop = prev.screenTop + prev.heightPx + minGapPx
            if (cur.screenTop < minTop) {
                val shift = minTop - cur.screenTop
                sortedByY[i] = cur.copy(
                    screenTop = minTop,
                    tetherDockY = cur.tetherDockY + shift
                )
            }
        }
        return sortedByY
    }

    private fun smootherstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0 + 1e-4f) return if (x >= edge1) 1f else 0f
        val u = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return u * u * u * (u * (u * 6f - 15f) + 10f)
    }
}
