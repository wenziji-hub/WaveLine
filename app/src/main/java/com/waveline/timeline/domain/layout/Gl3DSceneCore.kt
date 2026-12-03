package com.waveline.timeline.domain.layout

import com.waveline.timeline.domain.model.TaskUrgency
import com.waveline.timeline.domain.model.TimeColumnLayout
import com.waveline.timeline.domain.model.TimelineNodeType
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.model.WaveSpanArcLayout
import com.waveline.timeline.domain.model.WaveTimelineLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin column-major 4x4 matrix math (identical layout to OpenGL ES 3.0 & WebGL2 `mat4`).
 * Zero Android/GLES dependencies -> bit-for-bit identical projection on Android GPU, Compose overlay,
 * JVM unit tests, and the real `#version 300 es` WebGL2 visual verification harness!
 */
object GlMat4 {
    fun identity(): FloatArray = FloatArray(16).apply {
        this[0] = 1f; this[5] = 1f; this[10] = 1f; this[15] = 1f
    }

    fun perspective(fovYDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / tan((fovYDeg * PI / 360.0)).toFloat()
        val nf = 1f / (near - far)
        val out = FloatArray(16)
        out[0] = f / aspect.coerceAtLeast(0.1f)
        out[5] = f
        out[10] = (far + near) * nf
        out[11] = -1f
        out[14] = (2f * far * near) * nf
        return out
    }

    fun ortho(left: Float, right: Float, bottom: Float, top: Float, near: Float, far: Float): FloatArray {
        val out = FloatArray(16)
        val rl = 1f / (right - left)
        val tb = 1f / (top - bottom)
        val fn = 1f / (far - near)
        out[0] = 2f * rl
        out[5] = 2f * tb
        out[10] = -2f * fn
        out[12] = -(right + left) * rl
        out[13] = -(top + bottom) * tb
        out[14] = -(far + near) * fn
        out[15] = 1f
        return out
    }

    fun lookAt(
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float, upY: Float, upZ: Float
    ): FloatArray {
        var fx = centerX - eyeX
        var fy = centerY - eyeY
        var fz = centerZ - eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fx /= fLen; fy /= fLen; fz /= fLen

        // s = normalize(f x up)
        var sx = fy * upZ - fz * upY
        var sy = fz * upX - fx * upZ
        var sz = fx * upY - fy * upX
        val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
        sx /= sLen; sy /= sLen; sz /= sLen

        // u = s x f
        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        val out = FloatArray(16)
        out[0] = sx; out[4] = sy; out[8] = sz; out[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
        out[1] = ux; out[5] = uy; out[9] = uz; out[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
        out[2] = -fx; out[6] = -fy; out[10] = -fz; out[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
        out[15] = 1f
        return out
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0 until 4) {
            val b0 = b[col * 4]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]
            out[col * 4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
        return out
    }

    fun projectPoint(
        wx: Float,
        wy: Float,
        wz: Float,
        viewProj: FloatArray,
        viewportW: Float,
        viewportH: Float
    ): GlProjectedPoint {
        val cx = viewProj[0] * wx + viewProj[4] * wy + viewProj[8] * wz + viewProj[12]
        val cy = viewProj[1] * wx + viewProj[5] * wy + viewProj[9] * wz + viewProj[13]
        val cz = viewProj[2] * wx + viewProj[6] * wy + viewProj[10] * wz + viewProj[14]
        val cw = (viewProj[3] * wx + viewProj[7] * wy + viewProj[11] * wz + viewProj[15]).coerceAtLeast(1e-3f)
        val ndcX = cx / cw
        val ndcY = cy / cw
        val ndcZ = cz / cw
        val sx = (ndcX * 0.5f + 0.5f) * viewportW
        val sy = (0.5f - ndcY * 0.5f) * viewportH
        val approxScale = (1480f / cw).coerceIn(0.60f, 1.45f)
        return GlProjectedPoint(sx, sy, ndcZ, cw, approxScale)
    }
}

data class GlProjectedPoint(
    val x: Float,
    val y: Float,
    val ndcZ: Float,
    val clipW: Float,
    val scale: Float
)

/**
 * True 3D telephoto orbital camera for OpenGL ES 3.0 WaveLine v9.0 (Right-Handed Y-Up):
 * - `+X`: right across the crystal terrace
 * - `+Y`: straight UP into the sky (upright crystal arches & floating gems!)
 * - `+Z`: forward chronologically in time (top = earlier, bottom = later)
 */
data class Gl3DCameraSpec(
    val viewportWidthPx: Float,
    val viewportHeightPx: Float,
    val density: Float,
    val scrollWorldZ: Float,
    val zoomScale: Float = 1f,
    val basePitchDeg: Float = 38.5f,
    val baseYawDeg: Float = 17.0f,
    val dragYawDeg: Float = 0f,
    val gyroYawDeg: Float = 0f,
    val gyroPitchDeg: Float = 0f,
    val fovYDeg: Float = 30.0f,
    val distanceDp: Float = 1480f
) {
    val effectivePitchDeg: Float get() = (basePitchDeg + gyroPitchDeg).coerceIn(22f, 52f)
    val effectiveYawDeg: Float get() = (baseYawDeg + dragYawDeg + gyroYawDeg).coerceIn(-36f, 44f)
    val aspect: Float get() = (viewportWidthPx / viewportHeightPx.coerceAtLeast(1f)).coerceIn(0.32f, 2.5f)
}

data class Gl3DCameraMatrices(
    val eyeX: Float,
    val eyeY: Float,
    val eyeZ: Float,
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val viewMatrix: FloatArray,
    val projMatrix: FloatArray,
    val viewProjMatrix: FloatArray,
    val lightDirX: Float,
    val lightDirY: Float,
    val lightDirZ: Float,
    val lightViewProjMatrix: FloatArray
)

/**
 * Compact interleaved GPU mesh buffer:
 * Layout per vertex (11 floats = 44 bytes):
 * `[px, py, pz, nx, ny, nz, u, v, r, g, b]`
 */
class Gl3DMeshData(
    val vertices: FloatArray,
    val indices: IntArray
) {
    val vertexCount: Int get() = vertices.size / FLOATS_PER_VERTEX
    val indexCount: Int get() = indices.size

    companion object {
        const val FLOATS_PER_VERTEX = 11
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

/**
 * Mutable procedural 3D mesh accumulator (zero external assets, pure analytical geometry!).
 */
class Gl3DMeshBuilder(initialVerts: Int = 512, initialIndices: Int = 1536) {
    private var verts = FloatArray(initialVerts * Gl3DMeshData.FLOATS_PER_VERTEX)
    private var vertCount = 0
    private var idx = IntArray(initialIndices)
    private var idxCount = 0

    fun addVertex(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float
    ): Int {
        val needed = (vertCount + 1) * Gl3DMeshData.FLOATS_PER_VERTEX
        if (needed > verts.size) {
            verts = verts.copyOf(max(verts.size * 2, needed))
        }
        val base = vertCount * Gl3DMeshData.FLOATS_PER_VERTEX
        verts[base] = px; verts[base + 1] = py; verts[base + 2] = pz
        verts[base + 3] = nx; verts[base + 4] = ny; verts[base + 5] = nz
        verts[base + 6] = u; verts[base + 7] = v
        verts[base + 8] = r; verts[base + 9] = g; verts[base + 10] = b
        return vertCount++
    }

    fun addTriangle(i0: Int, i1: Int, i2: Int) {
        if (idxCount + 3 > idx.size) {
            idx = idx.copyOf(max(idx.size * 2, idxCount + 3))
        }
        idx[idxCount++] = i0
        idx[idxCount++] = i1
        idx[idxCount++] = i2
    }

    fun addQuad(i0: Int, i1: Int, i2: Int, i3: Int) {
        addTriangle(i0, i1, i2)
        addTriangle(i0, i2, i3)
    }

    fun build(): Gl3DMeshData = Gl3DMeshData(
        vertices = verts.copyOf(vertCount * Gl3DMeshData.FLOATS_PER_VERTEX),
        indices = idx.copyOf(idxCount)
    )

    /**
     * Generates a true 3D rounded-rectangle VisionOS crystal glass slab with crisp 45° top & bottom bevels!
     * Top surface sits at `topY`, bottom at `topY - thickness`.
     */
    fun addBeveledCrystalSlab(
        halfW: Float,
        startZ: Float,
        endZ: Float,
        topY: Float,
        thickness: Float,
        cornerRadius: Float,
        bevelSize: Float,
        r: Float, g: Float, b: Float
    ) {
        val depth = (endZ - startZ).coerceAtLeast(16f)
        val cz = (startZ + endZ) * 0.5f
        val halfD = depth * 0.5f
        val cr = min(cornerRadius, min(halfW * 0.35f, halfD * 0.40f)).coerceAtLeast(4f)
        val bv = min(bevelSize, min(cr * 0.45f, thickness * 0.30f)).coerceAtLeast(1.2f)
        val botY = topY - thickness

        // Build closed CCW perimeter loop in XZ plane (looking down from +Y: CCW means +X -> -Z -> -X -> +Z!)
        // Wait: in OpenGL right-handed Y-up, cross((p1 - p0), (p2 - p0)) points +Y when going
        // (+X, +Z) -> (+X, -Z) -> (-X, -Z) -> (-X, +Z) — verified: (0,0,-1) x (-1,0,0) = (0,+1,0)!!
        val segsPerCorner = 6
        fun buildLoop(hw: Float, hd: Float, rad: Float): List<Pair<Float, Float>> {
            val pts = ArrayList<Pair<Float, Float>>(segsPerCorner * 4 + 4)
            val ix = (hw - rad).coerceAtLeast(0.5f)
            val iz = (hd - rad).coerceAtLeast(0.5f)
            // Corner 0: Front-Right (+ix, +iz), angle 90° down to 0° (wait: +Z is +sin, +X is +cos -> +Z->+X is 90->0)
            // Let's trace CCW from +Y looking down (X right, Z down):
            //   Front-Right (+ix, +iz): angle PI/2 -> 0 (gives (+ix, +hd) -> (+hw, +iz))
            //   Back-Right  (+ix, -iz): angle 0 -> -PI/2 (gives (+hw, -iz) -> (+ix, -hd))
            //   Back-Left   (-ix, -iz): angle -PI/2 -> -PI (gives (-ix, -hd) -> (-hw, -iz))
            //   Front-Left  (-ix, +iz): angle PI -> PI/2 (gives (-hw, +iz) -> (-ix, +hd))
            val corners = arrayOf(
                floatArrayOf(ix, iz, (PI * 0.5).toFloat(), 0f),
                floatArrayOf(ix, -iz, 0f, (-PI * 0.5).toFloat()),
                floatArrayOf(-ix, -iz, (-PI * 0.5).toFloat(), (-PI).toFloat()),
                floatArrayOf(-ix, iz, PI.toFloat(), (PI * 0.5).toFloat())
            )
            for (c in corners) {
                for (s in 0..segsPerCorner) {
                    val t = s.toFloat() / segsPerCorner
                    val ang = c[2] + (c[3] - c[2]) * t
                    val px = c[0] + cos(ang) * rad
                    val pz = cz + c[1] + sin(ang) * rad
                    pts.add(px to pz)
                }
            }
            return pts
        }

        val innerTop = buildLoop(halfW - bv, halfD - bv, (cr - bv).coerceAtLeast(1f))
        val outerRing = buildLoop(halfW, halfD, cr)
        val n = innerTop.size

        // 1. Flat sculpted top deck (clean +Y normal, subtle UV)
        val centerIdx = addVertex(0f, topY, cz, 0f, 1f, 0f, 0.5f, 0.5f, r, g, b)
        val topLoopIdx = IntArray(n) { i ->
            val (px, pz) = innerTop[i]
            val u = (px / halfW) * 0.5f + 0.5f
            val v = ((pz - startZ) / depth).coerceIn(0f, 1f)
            addVertex(px, topY, pz, 0f, 1f, 0f, u, v, r, g, b)
        }
        for (i in 0 until n) {
            val next = (i + 1) % n
            addTriangle(centerIdx, topLoopIdx[i], topLoopIdx[next])
        }

        // 2. Crisp 45° upper chamfer bevel ring (catches razor-sharp VisionOS studio glass rim catchlights!)
        val topBevelUpper = IntArray(n)
        val topBevelLower = IntArray(n)
        val sideUpper = IntArray(n)
        val sideLower = IntArray(n)
        val invSqrt2 = 0.70710677f

        for (i in 0 until n) {
            val (ix, iz) = innerTop[i]
            val (ox, oz) = outerRing[i]
            var onx = ox - ix
            var onz = oz - iz
            val olen = hypot(onx, onz).coerceAtLeast(1e-4f)
            onx /= olen; onz /= olen

            val bnx = onx * invSqrt2
            val bny = invSqrt2
            val bnz = onz * invSqrt2
            val u = (ox / halfW) * 0.5f + 0.5f
            val v = ((oz - startZ) / depth).coerceIn(0f, 1f)

            // Brighten bevel slightly for crisp optical chamfer catchlight
            val br = (r * 1.12f).coerceAtMost(1f)
            val bg = (g * 1.12f).coerceAtMost(1f)
            val bb = (b * 1.14f).coerceAtMost(1f)
            topBevelUpper[i] = addVertex(ix, topY, iz, bnx, bny, bnz, u, v, br, bg, bb)
            topBevelLower[i] = addVertex(ox, topY - bv, oz, bnx, bny, bnz, u, v, br, bg, bb)

            // Vertical outer glass wall skirt
            val sr = r * 0.84f
            val sg = g * 0.86f
            val sb = b * 0.92f
            sideUpper[i] = addVertex(ox, topY - bv, oz, onx, 0f, onz, u, 0f, sr, sg, sb)
            sideLower[i] = addVertex(ox, botY, oz, onx, 0f, onz, u, 1f, sr * 0.82f, sg * 0.84f, sb * 0.90f)
        }
        for (i in 0 until n) {
            val next = (i + 1) % n
            // Top bevel quad (CCW outward)
            addQuad(topBevelUpper[i], topBevelLower[i], topBevelLower[next], topBevelUpper[next])
            // Vertical skirt wall quad (CCW outward)
            addQuad(sideUpper[i], sideLower[i], sideLower[next], sideUpper[next])
        }
    }

    /**
     * Generates a smooth 3D rounded-top extruded crystal glass time-river ribbon flowing along `(xs[i], topY, zs[i])`.
     */
    fun addSweptCrystalRibbon(
        xs: FloatArray,
        zs: FloatArray,
        baseY: Float,
        topY: Float,
        halfWidth: Float,
        startColor: FloatArray,
        midColor: FloatArray,
        endColor: FloatArray
    ) {
        val count = xs.size
        if (count < 2) return
        val h = (topY - baseY).coerceAtLeast(1f)
        val bevel = min(2.4f, h * 0.38f)

        // Cross-section profile points (offsetRight, offsetY, normalRight, normalY) from left-base -> left-top -> right-top -> right-base
        val profile = arrayOf(
            floatArrayOf(-halfWidth, 0f, -1f, 0f),
            floatArrayOf(-halfWidth, h - bevel, -0.92f, 0.39f),
            floatArrayOf(-halfWidth + bevel, h, -0.39f, 0.92f),
            floatArrayOf(-halfWidth * 0.35f, h + 0.45f, -0.06f, 0.998f),
            floatArrayOf(halfWidth * 0.35f, h + 0.45f, 0.06f, 0.998f),
            floatArrayOf(halfWidth - bevel, h, 0.39f, 0.92f),
            floatArrayOf(halfWidth, h - bevel, 0.92f, 0.39f),
            floatArrayOf(halfWidth, 0f, 1f, 0f)
        )
        val pCount = profile.size
        val ringIndices = Array(count) { IntArray(pCount) }

        for (i in 0 until count) {
            val t = i.toFloat() / (count - 1)
            val prev = (i - 1).coerceAtLeast(0)
            val next = (i + 1).coerceAtMost(count - 1)
            var tx = xs[next] - xs[prev]
            var tz = zs[next] - zs[prev]
            val tLen = hypot(tx, tz).coerceAtLeast(1e-4f)
            tx /= tLen; tz /= tLen
            // Right-hand perpendicular in XZ plane when forward is +Z (tx=0, tz=1 -> right=(+1, 0)):
            // right = (tz, -tx)
            val rx = tz
            val rz = -tx

            val (cr, cg, cb) = if (t < 0.5f) {
                val u = t * 2f
                Triple(
                    startColor[0] + (midColor[0] - startColor[0]) * u,
                    startColor[1] + (midColor[1] - startColor[1]) * u,
                    startColor[2] + (midColor[2] - startColor[2]) * u
                )
            } else {
                val u = (t - 0.5f) * 2f
                Triple(
                    midColor[0] + (endColor[0] - midColor[0]) * u,
                    midColor[1] + (endColor[1] - midColor[1]) * u,
                    midColor[2] + (endColor[2] - midColor[2]) * u
                )
            }

            for (p in 0 until pCount) {
                val offR = profile[p][0]
                val offY = profile[p][1]
                val nR = profile[p][2]
                val nY = profile[p][3]
                val px = xs[i] + rx * offR
                val py = baseY + offY
                val pz = zs[i] + rz * offR
                val nx = rx * nR
                val ny = nY
                val nz = rz * nR
                val vCoord = p.toFloat() / (pCount - 1)
                ringIndices[i][p] = addVertex(px, py, pz, nx, ny, nz, t, vCoord, cr, cg, cb)
            }
        }

        for (i in 0 until count - 1) {
            val r0 = ringIndices[i]
            val r1 = ringIndices[i + 1]
            for (p in 0 until pCount - 1) {
                // Verify CCW outward (+Y on top face): r0[p] (left, z0) -> r1[p] (left, z1) -> r1[p+1] (right, z1) -> r0[p+1] (right, z0)
                // Edge1 = (0,0,+dz), Edge2 = (+dx,0,+dz) -> Edge1 x Edge2 = (0, +dz*dx, 0) = +Y!
                addQuad(r0[p], r1[p], r1[p + 1], r0[p + 1])
            }
        }
    }

    /**
     * Generates a true 3D smooth circular-cross-section crystal glass tube swept along `(xs, ys, zs)`
     * using Rotation-Minimizing Parallel Transport frames (ZERO twist pinch on 3D arches!).
     */
    fun addSweptCrystalTube(
        xs: FloatArray,
        ys: FloatArray,
        zs: FloatArray,
        radius: Float,
        radialSegments: Int,
        startColor: FloatArray,
        coreColor: FloatArray,
        endColor: FloatArray,
        capEnds: Boolean = false
    ) {
        val count = xs.size
        if (count < 2 || radialSegments < 6) return

        // Compute unit tangents
        val txs = FloatArray(count)
        val tys = FloatArray(count)
        val tzs = FloatArray(count)
        for (i in 0 until count) {
            val p0 = (i - 1).coerceAtLeast(0)
            val p1 = (i + 1).coerceAtMost(count - 1)
            var tx = xs[p1] - xs[p0]
            var ty = ys[p1] - ys[p0]
            var tz = zs[p1] - zs[p0]
            val len = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
            txs[i] = tx / len; tys[i] = ty / len; tzs[i] = tz / len
        }

        // Initial orthonormal frame (N0, B0) perpendicular to T0
        var nx: Float; var ny: Float; var nz: Float
        run {
            val tx = txs[0]; val ty = tys[0]; val tz = tzs[0]
            val refX = if (abs(tx) < 0.85f) 1f else 0f
            val refY = if (abs(tx) < 0.85f) 0f else 1f
            val refZ = 0f
            // N = normalize(ref x T)
            nx = refY * tz - refZ * ty
            ny = refZ * tx - refX * tz
            nz = refX * ty - refY * tx
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= nLen; ny /= nLen; nz /= nLen
        }

        val rings = Array(count) { IntArray(radialSegments + 1) }

        for (i in 0 until count) {
            val tx = txs[i]; val ty = tys[i]; val tz = tzs[i]
            if (i > 0) {
                // Parallel transport previous N onto plane orthogonal to current T
                val dot = nx * tx + ny * ty + nz * tz
                nx -= dot * tx
                ny -= dot * ty
                nz -= dot * tz
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen
            }
            // B = T x N (right-handed so angle increasing around T yields outward CCW faces!)
            val bx = ty * nz - tz * ny
            val by = tz * nx - tx * nz
            val bz = tx * ny - ty * nx

            val u = i.toFloat() / (count - 1)
            // Category-first luminous crystal color with delicate start/end optical kisses ONLY near tips
            val (cr, cg, cb) = when {
                u < 0.16f -> {
                    val f = u / 0.16f
                    Triple(
                        startColor[0] + (coreColor[0] - startColor[0]) * f,
                        startColor[1] + (coreColor[1] - startColor[1]) * f,
                        startColor[2] + (coreColor[2] - startColor[2]) * f
                    )
                }
                u > 0.84f -> {
                    val f = (u - 0.84f) / 0.16f
                    Triple(
                        coreColor[0] + (endColor[0] - coreColor[0]) * f,
                        coreColor[1] + (endColor[1] - coreColor[1]) * f,
                        coreColor[2] + (endColor[2] - coreColor[2]) * f
                    )
                }
                else -> Triple(coreColor[0], coreColor[1], coreColor[2])
            }

            // Slight graceful architectural thickening near base piers (looks sculpted, not pinched!)
            val pierFlare = 1f + 0.10f * (1f - sin(PI * u).toFloat()).pow(4f)
            val rad = radius * pierFlare

            for (s in 0..radialSegments) {
                val v = s.toFloat() / radialSegments
                val ang = (2.0 * PI * v).toFloat()
                val ca = cos(ang)
                val sa = sin(ang)
                val vnx = nx * ca + bx * sa
                val vny = ny * ca + by * sa
                val vnz = nz * ca + bz * sa
                val px = xs[i] + vnx * rad
                val py = ys[i] + vny * rad
                val pz = zs[i] + vnz * rad
                rings[i][s] = addVertex(px, py, pz, vnx, vny, vnz, u, v, cr, cg, cb)
            }
        }

        for (i in 0 until count - 1) {
            val r0 = rings[i]
            val r1 = rings[i + 1]
            for (s in 0 until radialSegments) {
                // T x (N cos + B sin) is tangent along +s; verify CCW outward:
                // (r0[s] -> r1[s] -> r1[s+1]): (T) x (B) = -N (inward!), so reverse order -> (r0[s], r0[s+1], r1[s+1], r1[s])!
                // Wait: Edge1 = r0[s+1]-r0[s] = +B_ang, Edge2 = r1[s]-r0[s] = +T -> B_ang x T:
                // at ang=0: B_ang = +B = T x N, so B x T = (T x N) x T = +N (OUTWARD!!)
                addQuad(r0[s], r0[s + 1], r1[s + 1], r1[s])
            }
        }

        if (capEnds) {
            val c0 = addVertex(xs[0], ys[0], zs[0], -txs[0], -tys[0], -tzs[0], 0f, 0.5f, startColor[0], startColor[1], startColor[2])
            val c1 = addVertex(xs[count - 1], ys[count - 1], zs[count - 1], txs[count - 1], tys[count - 1], tzs[count - 1], 1f, 0.5f, endColor[0], endColor[1], endColor[2])
            for (s in 0 until radialSegments) {
                addTriangle(c0, rings[0][s + 1], rings[0][s])
                addTriangle(c1, rings[count - 1][s], rings[count - 1][s + 1])
            }
        }
    }

    /**
     * Generates a sleek lathe-turned 3D pier collar ring grounding a crystal arch cleanly onto the glass river.
     */
    fun addPierCollarRing(
        cx: Float,
        baseY: Float,
        cz: Float,
        innerRadius: Float,
        outerRadius: Float,
        height: Float,
        segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val prof = arrayOf(
            floatArrayOf(outerRadius, 0f, 1f, 0f),
            floatArrayOf(outerRadius, height * 0.65f, 0.85f, 0.52f),
            floatArrayOf(outerRadius - (outerRadius - innerRadius) * 0.45f, height, 0.25f, 0.97f),
            floatArrayOf(innerRadius, height, 0f, 1f)
        )
        val pCount = prof.size
        val rings = Array(pCount) { IntArray(segments + 1) }
        for (p in 0 until pCount) {
            val rad = prof[p][0]
            val py = baseY + prof[p][1]
            val nr = prof[p][2]
            val ny = prof[p][3]
            for (s in 0..segments) {
                val ang = (2.0 * PI * s / segments).toFloat()
                // CCW around +Y when going angle 0 -> -2PI (wait: +X -> -Z -> -X -> +Z!)
                val ca = cos(ang)
                val sa = -sin(ang)
                rings[p][s] = addVertex(cx + ca * rad, py, cz + sa * rad, ca * nr, ny, sa * nr, s.toFloat() / segments, p.toFloat() / (pCount - 1), r, g, b)
            }
        }
        for (p in 0 until pCount - 1) {
            for (s in 0 until segments) {
                addQuad(rings[p][s], rings[p][s + 1], rings[p + 1][s + 1], rings[p + 1][s])
            }
        }
    }

    /**
     * Generates a slender tapered brushed-platinum crystal pedestal stem connecting the river to a floating gem.
     */
    fun addTaperedStem(
        cx: Float,
        baseY: Float,
        topY: Float,
        cz: Float,
        baseRadius: Float,
        topRadius: Float,
        segments: Int,
        r: Float, g: Float, b: Float
    ) {
        val bot = IntArray(segments + 1)
        val top = IntArray(segments + 1)
        for (s in 0..segments) {
            val ang = (2.0 * PI * s / segments).toFloat()
            val ca = cos(ang)
            val sa = -sin(ang)
            bot[s] = addVertex(cx + ca * baseRadius, baseY, cz + sa * baseRadius, ca, 0.08f, sa, s.toFloat() / segments, 0f, r * 0.85f, g * 0.88f, b * 0.92f)
            top[s] = addVertex(cx + ca * topRadius, topY, cz + sa * topRadius, ca, 0.08f, sa, s.toFloat() / segments, 1f, r, g, b)
        }
        for (s in 0 until segments) {
            addQuad(bot[s], bot[s + 1], top[s + 1], top[s])
        }
    }

    /**
     * Generates a smooth high-resolution 3D UV sphere with optional squash-and-stretch (`scaleXZ`, `scaleY`).
     */
    fun addUvSphere(
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        scaleXZ: Float = 1f,
        scaleY: Float = 1f,
        stacks: Int = 14,
        slices: Int = 20,
        r: Float, g: Float, b: Float
    ) {
        val rx = radius * scaleXZ
        val ry = radius * scaleY
        val rings = Array(stacks + 1) { IntArray(slices + 1) }
        for (st in 0..stacks) {
            val v = st.toFloat() / stacks
            val phi = (PI * v).toFloat() // 0 (north pole +Y) -> PI (south pole -Y)
            val sinP = sin(phi)
            val cosP = cos(phi)
            for (sl in 0..slices) {
                val u = sl.toFloat() / slices
                val theta = (2.0 * PI * u).toFloat()
                val sx = sinP * cos(theta)
                val sy = cosP
                val sz = -sinP * sin(theta)
                // Analytical normal for ellipsoid (sx/rx, sy/ry, sz/rx)
                var nx = sx / scaleXZ.coerceAtLeast(0.2f)
                var ny = sy / scaleY.coerceAtLeast(0.2f)
                var nz = sz / scaleXZ.coerceAtLeast(0.2f)
                val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= nLen; ny /= nLen; nz /= nLen
                rings[st][sl] = addVertex(cx + sx * rx, cy + sy * ry, cz + sz * rx, nx, ny, nz, u, v, r, g, b)
            }
        }
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                // Verify CCW outward: north (st) to south (st+1) goes -Y; sl -> sl+1 goes CCW around +Y -> (down) x (+theta) = outward!
                addQuad(rings[st][sl], rings[st + 1][sl], rings[st + 1][sl + 1], rings[st][sl + 1])
            }
        }
    }

    /**
     * Generates a razor-crisp 16-facet cut ruby-coral crystal octahedron/bipyramid with TRUE PER-FACE FLAT NORMALS
     * so individual gemstone facets sparkle realistically as the user orbits or tilts the 3D view!
     */
    fun addFacetedCutDiamond(
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        r: Float, g: Float, b: Float
    ) {
        val sides = 8
        val girdleR = radius * 0.94f
        val topH = radius * 1.18f
        val botH = radius * 1.24f

        fun addFlatTri(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float
        ) {
            val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
            val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= nLen; ny /= nLen; nz /= nLen
            val i0 = addVertex(x0, y0, z0, nx, ny, nz, 0.5f, 0f, r, g, b)
            val i1 = addVertex(x1, y1, z1, nx, ny, nz, 0f, 1f, r, g, b)
            val i2 = addVertex(x2, y2, z2, nx, ny, nz, 1f, 1f, r, g, b)
            addTriangle(i0, i1, i2)
        }

        val gx = FloatArray(sides)
        val gz = FloatArray(sides)
        for (i in 0 until sides) {
            val ang = (2.0 * PI * i / sides).toFloat()
            gx[i] = cx + cos(ang) * girdleR
            gz[i] = cz - sin(ang) * girdleR
        }
        val topY = cy + topH
        val botY = cy - botH
        for (i in 0 until sides) {
            val next = (i + 1) % sides
            // Upper crown facet (CCW outward: top -> girdle[i] -> girdle[next])
            addFlatTri(cx, topY, cz, gx[i], cy, gz[i], gx[next], cy, gz[next])
            // Lower pavilion facet (CCW outward: bot -> girdle[next] -> girdle[i])
            addFlatTri(cx, botY, cz, gx[next], cy, gz[next], gx[i], cy, gz[i])
        }
    }

    /**
     * Generates a flat UV-mapped horizontal quad (`u,v in [0,1]`) for real GPU water ripple shader rendering.
     */
    fun addHorizontalDiscQuad(cx: Float, y: Float, cz: Float, halfSize: Float, r: Float, g: Float, b: Float) {
        val i0 = addVertex(cx - halfSize, y, cz - halfSize, 0f, 1f, 0f, 0f, 0f, r, g, b)
        val i1 = addVertex(cx - halfSize, y, cz + halfSize, 0f, 1f, 0f, 0f, 1f, r, g, b)
        val i2 = addVertex(cx + halfSize, y, cz + halfSize, 0f, 1f, 0f, 1f, 1f, r, g, b)
        val i3 = addVertex(cx + halfSize, y, cz - halfSize, 0f, 1f, 0f, 1f, 0f, r, g, b)
        addQuad(i0, i1, i2, i3)
    }
}

data class Gl3DProjectedDayLabel(
    val label: String,
    val isToday: Boolean,
    val screenX: Float,
    val screenY: Float,
    val angleDeg: Float
)

data class Gl3DProjectedBeacon(
    val columnIndex: Int,
    val column: TimeColumnLayout,
    val worldZ: Float,
    val worldX: Float,
    val headScreenX: Float,
    val headScreenY: Float,
    val headScale: Float,
    val labelX: Float,
    val labelY: Float,
    val labelAlignRight: Boolean,
    val labelAlpha: Float,
    val clockLabel: String,
    val shortTitle: String,
    val isStart: Boolean,
    val isFocused: Boolean,
    val isFocalBand: Boolean,
    val isSimultaneousCluster: Boolean,
    val isCompleted: Boolean,
    val isDimmed: Boolean,
    val urgency: TaskUrgency,
    val focalBloom: Float
)

data class Gl3DProjectedNow(
    val label: String,
    val worldX: Float,
    val worldZ: Float,
    val groundScreenX: Float,
    val groundScreenY: Float,
    val orbScreenX: Float,
    val orbScreenY: Float,
    val scale: Float,
    val bounce: NowOrbBounceState
)

data class Gl3DFramePacket(
    val cameraSpec: Gl3DCameraSpec,
    val matrices: Gl3DCameraMatrices,
    val world: StageWorldGeometry3D,
    val isDark: Boolean,
    val timeSec: Float,
    val focusDimFactor: Float,
    val terraceMesh: Gl3DMeshData,
    val ribbonMesh: Gl3DMeshData,
    val stemCollarMesh: Gl3DMeshData,
    val archGlassMesh: Gl3DMeshData,
    val bypassGlassMesh: Gl3DMeshData,
    val gemMesh: Gl3DMeshData,
    val nowOrbMesh: Gl3DMeshData,
    val rippleQuadMesh: Gl3DMeshData,
    val projectedDays: List<Gl3DProjectedDayLabel>,
    val projectedBeacons: List<Gl3DProjectedBeacon>,
    val projectedNow: Gl3DProjectedNow?,
    val focalColumnIndex: Int?,
    val elevatedArchTaskIds: Set<Long>,
    val spanStates: Map<Long, ZoomAdaptiveSpanState>,
    val dateAnchors: List<TimelineDateAnchor>,
    val archCount: Int,
    val bypassCount: Int
)

/**
 * Pure-Kotlin OpenGL ES 3.0 True 3D Crystal Scene Core (`WaveLine v9.0.0`):
 * - VisionOS high-clarity optical crystal aesthetics (beveled glass slabs, translucent liquid-crystal
 *   river, upright `+Y` cylindrical glass arches with turned pier collars, smooth curved low-profile
 *   flank bypass glass arcs for crossings — ZERO 90° plumbing brackets!, faceted cut gems, living
 *   bouncing aqua-pearl droplet with real GPU shader ripples!).
 * - Reuses 100% of our battle-tested zoom-adaptive bridge rules (`Sculpted3DEngine.selectAdaptive3DArches`,
 *   max-zoom survival guarantee, strict `<= 2` inner layers, zero mid-air crossings, continuous focal bloom!).
 */
object Gl3DSceneCore {
    const val SLAB_HALF_WIDTH_DP = 154f
    const val SLAB_THICKNESS_DP = 13.5f
    const val SLAB_BEVEL_DP = 2.6f
    const val SLAB_CORNER_RADIUS_DP = 20f
    const val RIBBON_HALF_WIDTH_DP = 12.0f
    const val RIBBON_TOP_Y_DP = 6.5f
    const val CURVED_RIVER_AMP_DP = 18.5f
    const val GALLERY_SPINE_X_DP = 14.0f
    const val GALLERY_RIVER_AMP_DP = 3.2f
    const val NORMAL_GEM_HOVER_Y_DP = 20f
    const val PRIORITY_GEM_HOVER_Y_DP = 29f

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

    fun recommendedBaseYawDeg(fromStyle: WaveCurveStyle, toStyle: WaveCurveStyle, morphProgress: Float): Float {
        val hm = Sculpted3DEngine.horizonMorphFactor(fromStyle, toStyle, morphProgress)
        return 13.5f + (5.5f - 13.5f) * hm
    }

    fun recommendedBasePitchDeg(fromStyle: WaveCurveStyle, toStyle: WaveCurveStyle, morphProgress: Float): Float {
        val hm = Sculpted3DEngine.horizonMorphFactor(fromStyle, toStyle, morphProgress)
        return 38.0f + (41.5f - 38.0f) * hm
    }

    fun evalRiverWorldX(
        worldZ: Float,
        colZs: List<Float>,
        halfWaveDp: Float,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float
    ): Float {
        val u = WaveLayoutEngine.wavePhaseU(
            pos = worldZ,
            nodePositions = colZs,
            startOffset = colZs.firstOrNull() ?: 0f,
            halfWaveLength = halfWaveDp
        )
        fun evalSingle(style: WaveCurveStyle): Float =
            if (style == WaveCurveStyle.HORIZON_ARC) {
                GALLERY_SPINE_X_DP + GALLERY_RIVER_AMP_DP * WaveLayoutEngine.normalizedWaveFactor(u, style)
            } else {
                CURVED_RIVER_AMP_DP * WaveLayoutEngine.normalizedWaveFactor(u, style)
            }
        if (fromStyle == toStyle || morphProgress >= 0.999f) return evalSingle(toStyle)
        val x0 = evalSingle(fromStyle)
        if (morphProgress <= 0.001f) return x0
        return x0 + (evalSingle(toStyle) - x0) * morphProgress.coerceIn(0f, 1f)
    }

    fun computeCameraMatrices(spec: Gl3DCameraSpec): Gl3DCameraMatrices {
        val pitchRad = spec.effectivePitchDeg * (PI / 180.0)
        val yawRad = spec.effectiveYawDeg * (PI / 180.0)
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()
        val cosY = cos(yawRad).toFloat()
        val sinY = sin(yawRad).toFloat()

        // Gentle +12dp camera-target shift centers the river slightly left-of-center so the entire
        // right-side frameless reading column stays 100% open from top (09:30) to bottom (21:00)!
        val targetX = 14f
        val targetY = 16f
        val targetZ = spec.scrollWorldZ

        val eyeX = targetX + spec.distanceDp * cosP * sinY
        val eyeY = targetY + spec.distanceDp * sinP
        val eyeZ = targetZ + spec.distanceDp * cosP * cosY

        val view = GlMat4.lookAt(eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        val proj = GlMat4.perspective(spec.fovYDeg, spec.aspect, 180f, 4400f)
        val viewProj = GlMat4.multiply(proj, view)

        // Studio directional key light from upper-left-back -> casts unmistakable diagonal soft shadows onto crystal slabs!
        var lx = -0.58f; var ly = 0.88f; var lz = -0.32f
        val lLen = sqrt(lx * lx + ly * ly + lz * lz)
        lx /= lLen; ly /= lLen; lz /= lLen

        val lightEyeX = targetX + lx * 720f
        val lightEyeY = targetY + ly * 720f
        val lightEyeZ = targetZ + lz * 720f
        val lightView = GlMat4.lookAt(lightEyeX, lightEyeY, lightEyeZ, targetX, 0f, targetZ, 0f, 1f, 0f)
        val lightProj = GlMat4.ortho(-360f, 360f, -540f, 540f, 120f, 1650f)
        val lightViewProj = GlMat4.multiply(lightProj, lightView)

        return Gl3DCameraMatrices(
            eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            targetX = targetX, targetY = targetY, targetZ = targetZ,
            viewMatrix = view,
            projMatrix = proj,
            viewProjMatrix = viewProj,
            lightDirX = lx, lightDirY = ly, lightDirZ = lz,
            lightViewProjMatrix = lightViewProj
        )
    }

    /** Softly tunes raw category ARGB hex into luminous high-clarity VisionOS optical crystal RGB `[0..1]`. */
    fun toVisionCrystalRgb(argbHex: Long, isDark: Boolean): FloatArray {
        val r = ((argbHex shr 16) and 0xFF).toFloat() / 255f
        val g = ((argbHex shr 8) and 0xFF).toFloat() / 255f
        val b = (argbHex and 0xFF).toFloat() / 255f
        val lift = if (isDark) 0.16f else 0.08f
        return floatArrayOf(
            (r + (0.86f - r) * lift).coerceIn(0f, 1f),
            (g + (0.94f - g) * lift).coerceIn(0f, 1f),
            (b + (1.00f - b) * lift).coerceIn(0f, 1f)
        )
    }

    /**
     * Builds the complete true-3D mesh packet + exact matching screen-space projected anchors for one frame.
     */
    fun buildFrame(
        layout: WaveTimelineLayout,
        cameraSpec: Gl3DCameraSpec,
        fromStyle: WaveCurveStyle,
        toStyle: WaveCurveStyle,
        morphProgress: Float,
        nowMillis: Long,
        liveNowMillis: Long,
        bouncePhase: Float,
        timeSec: Float,
        isDark: Boolean,
        focusedTaskId: Long?,
        focusDimFactor: Float,
        pinnedFocalColumnIndex: Int?,
        scrollVelocityDpPerSec: Float,
        showFloatingArches: Boolean,
        previousElevatedArchTaskIds: Set<Long>,
        previousSpanStates: Map<Long, ZoomAdaptiveSpanState> = emptyMap(),
        archLiftProvider: (Long) -> Float = { 1f },
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Gl3DFramePacket {
        val world = Sculpted3DEngine.computeWorldGeometry(layout, cameraSpec.zoomScale, zoneId)
        val matrices = computeCameraMatrices(cameraSpec)
        val cols = layout.timeColumns
        val colZs = world.columnWorldYs // Reuse chronological dp axis as OpenGL +Z!
        val horizonMorph = Sculpted3DEngine.horizonMorphFactor(fromStyle, toStyle, morphProgress)

        val visibleWorldSpanZ = (cameraSpec.distanceDp * 2f * tan((cameraSpec.fovYDeg * PI / 360.0)).toFloat()) /
            sin(cameraSpec.effectivePitchDeg * PI / 180.0).toFloat().coerceAtLeast(0.45f)
        val visMinZ = cameraSpec.scrollWorldZ - visibleWorldSpanZ * 0.62f
        val visMaxZ = cameraSpec.scrollWorldZ + visibleWorldSpanZ * 0.66f

        val colXs = colZs.map { wz ->
            evalRiverWorldX(wz, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
        }

        // Continuous proximity-driven focal bloom wave
        val proximityWave = TimelineNavigationEngine.computeProximityBloomWave(
            focalPosPx = cameraSpec.scrollWorldZ,
            columnPositionsPx = colZs,
            outerRadiusPx = Sculpted3DEngine.FOCAL_BAND_RADIUS_DP,
            innerPlateauPx = Sculpted3DEngine.FOCAL_BAND_RADIUS_DP * 0.24f,
            pinnedColumnIndex = pinnedFocalColumnIndex?.takeIf {
                it in colZs.indices && abs(colZs[it] - cameraSpec.scrollWorldZ) <= 150f
            },
            maxActiveCards = 2
        )
        val bloomByColIdx = HashMap<Int, Float>(proximityWave.size)
        proximityWave.forEach { bloomByColIdx[it.columnIndex] = it.bloom }
        val focalColumnIndex = proximityWave.firstOrNull()?.columnIndex
        val focalColumnTaskIds = focalColumnIndex?.let { idx ->
            cols.getOrNull(idx)?.nodes?.map { it.taskWithDetails.task.id }?.toSet()
        } ?: emptySet()

        val dateAnchors = TimelineNavigationEngine.buildMergedDateAnchors(
            columnPositionsPx = colZs,
            columnTimestampsMillis = cols.map { it.timestampMillis },
            nowPosPx = world.nowWorldY,
            nowMillis = nowMillis
        )
        val liveNowWorldZ = TimelineNavigationEngine.interpolatePosAtTimestamp(
            timestampMillis = liveNowMillis,
            anchors = dateAnchors,
            fallbackPosPx = world.nowWorldY
        )

        // 1. Beveled VisionOS Translucent Crystal Day Terraces + Engraved Date Anchors
        val terraceBuilder = Gl3DMeshBuilder(512, 1536)
        val projectedDays = ArrayList<Gl3DProjectedDayLabel>()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        run {
            data class DaySpan(val date: LocalDate, var minZ: Float, var maxZ: Float)
            val grouped = LinkedHashMap<LocalDate, DaySpan>()
            for (i in cols.indices) {
                val d = Instant.ofEpochMilli(cols[i].timestampMillis).atZone(zoneId).toLocalDate()
                val wz = colZs[i]
                val ex = grouped[d]
                if (ex == null) grouped[d] = DaySpan(d, wz, wz)
                else {
                    if (wz < ex.minZ) ex.minZ = wz
                    if (wz > ex.maxZ) ex.maxZ = wz
                }
            }
            val todaySpan = grouped[today]
            if (todaySpan == null) {
                grouped[today] = DaySpan(today, liveNowWorldZ, liveNowWorldZ)
            } else {
                if (liveNowWorldZ < todaySpan.minZ) todaySpan.minZ = liveNowWorldZ
                if (liveNowWorldZ > todaySpan.maxZ) todaySpan.maxZ = liveNowWorldZ
            }
            val sortedDays = grouped.values.sortedBy { it.date }
            val stepGap = 11f
            for (i in sortedDays.indices) {
                val ds = sortedDays[i]
                val startZ = if (i == 0) ds.minZ - 98f else (sortedDays[i - 1].maxZ + ds.minZ) * 0.5f + stepGap * 0.5f
                val rawEndZ = if (i == sortedDays.lastIndex) ds.maxZ + 112f else (ds.maxZ + sortedDays[i + 1].minZ) * 0.5f - stepGap * 0.5f
                val endZ = max(rawEndZ, startZ + 32f)
                if (endZ < visMinZ - 140f || startZ > visMaxZ + 140f) continue

                val isToday = ds.date == today
                val topY = when {
                    isToday -> 0.0f
                    ds.date.isBefore(today) -> 1.8f
                    else -> -2.2f
                }
                val (sr, sg, sb) = if (isDark) {
                    // Rich velvety dark smoked-obsidian VisionOS optical glass (makes luminous crystal arches POP!)
                    if (isToday) Triple(0.11f, 0.17f, 0.27f) else Triple(0.08f, 0.12f, 0.20f)
                } else {
                    // Airy frosted gallery pearl-glacier glass (never clips to flat blown-out white -> crisp shadows & bevels!)
                    if (isToday) Triple(0.82f, 0.87f, 0.94f) else Triple(0.75f, 0.81f, 0.90f)
                }
                terraceBuilder.addBeveledCrystalSlab(
                    halfW = SLAB_HALF_WIDTH_DP,
                    startZ = startZ,
                    endZ = endZ,
                    topY = topY,
                    thickness = SLAB_THICKNESS_DP,
                    cornerRadius = SLAB_CORNER_RADIUS_DP,
                    bevelSize = SLAB_BEVEL_DP,
                    r = sr, g = sg, b = sb
                )

                val slabSpan = endZ - startZ
                val padZ = min(26f, slabSpan * 0.30f)
                val minLZ = startZ + padZ
                val maxLZ = max(minLZ, endZ - padZ)
                val naturalLZ = (startZ + 44f).coerceIn(minLZ, maxLZ)
                val labelZ = if (startZ < visMinZ + 80f && endZ > visMinZ + 160f) {
                    max(naturalLZ, visMinZ + 110f).coerceIn(minLZ, maxLZ)
                } else naturalLZ
                val labelX = -SLAB_HALF_WIDTH_DP + 44f
                val pLbl = GlMat4.projectPoint(labelX, topY + 0.6f, labelZ, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
                val pE0 = GlMat4.projectPoint(labelX - 24f, topY + 0.6f, labelZ, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
                val pE1 = GlMat4.projectPoint(labelX + 24f, topY + 0.6f, labelZ, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
                val ang = (atan2((pE1.y - pE0.y).toDouble(), (pE1.x - pE0.x).toDouble()) * 180.0 / PI).toFloat()
                projectedDays.add(
                    Gl3DProjectedDayLabel(
                        label = TimelineNavigationEngine.formatHeaderDateLabel(ds.date, today),
                        isToday = isToday,
                        screenX = pLbl.x,
                        screenY = pLbl.y,
                        angleDeg = ang
                    )
                )
            }
        }

        // 2. Smooth 3D Swept Liquid-Crystal Time-River Ribbon
        val ribbonBuilder = Gl3DMeshBuilder(768, 3072)
        run {
            val z0 = max(world.minWorldY, visMinZ - 40f)
            val z1 = min(world.maxWorldY, visMaxZ + 40f)
            if (z1 > z0 + 4f) {
                val samples = 76
                val rxs = FloatArray(samples + 1)
                val rzs = FloatArray(samples + 1)
                for (i in 0..samples) {
                    val t = i.toFloat() / samples
                    val wz = z0 + (z1 - z0) * t
                    rzs[i] = wz
                    rxs[i] = evalRiverWorldX(wz, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
                }
                val cStart = if (isDark) floatArrayOf(0.36f, 0.88f, 0.98f) else floatArrayOf(0.24f, 0.74f, 0.94f)
                val cMid = if (isDark) floatArrayOf(0.46f, 0.72f, 1.00f) else floatArrayOf(0.34f, 0.62f, 0.96f)
                val cEnd = if (isDark) floatArrayOf(0.66f, 0.56f, 0.98f) else floatArrayOf(0.54f, 0.48f, 0.92f)
                ribbonBuilder.addSweptCrystalRibbon(
                    xs = rxs,
                    zs = rzs,
                    baseY = 0.0f,
                    topY = RIBBON_TOP_Y_DP,
                    halfWidth = RIBBON_HALF_WIDTH_DP,
                    startColor = cStart,
                    midColor = cMid,
                    endColor = cEnd
                )
            }
        }

        // 3. Adaptive 3D Crystal Cylindrical Arches + Smooth Flank Bypass Glass Arcs (ZERO 90° pipes!)
        val nodesByTaskAndType = layout.nodes.associateBy { it.taskWithDetails.task.id to it.nodeType }
        val colIndexToPos = cols.indices.associate { idx -> cols[idx].columnIndex to idx }
        val worldScale = 0.92f * cameraSpec.zoomScale.coerceIn(0.32f, 2.50f)
        val spanWorldBounds = HashMap<Long, Pair<Float, Float>>(layout.spanArcs.size)
        for (arc in layout.spanArcs) {
            val sn = nodesByTaskAndType[arc.taskId to TimelineNodeType.START]
            val dn = nodesByTaskAndType[arc.taskId to TimelineNodeType.DEADLINE]
            val sz = sn?.let { colIndexToPos[it.columnIndex]?.let(colZs::get) }
                ?: Sculpted3DEngine.mapXDpToWorldY(arc.startXDp, cols, colZs, worldScale)
            val ez = dn?.let { colIndexToPos[it.columnIndex]?.let(colZs::get) }
                ?: Sculpted3DEngine.mapXDpToWorldY(arc.endXDp, cols, colZs, worldScale)
            spanWorldBounds[arc.taskId] = min(sz, ez) to max(sz, ez)
        }

        val archSelection = Sculpted3DEngine.selectAdaptive3DArches(
            allSpanArcs = layout.spanArcs,
            spanWorldBounds = spanWorldBounds,
            scrollWorldY = cameraSpec.scrollWorldZ,
            viewportVisibleWorldSpan = visibleWorldSpanZ,
            scrollVelocityDpPerSec = scrollVelocityDpPerSec,
            focusedTaskId = focusedTaskId,
            focalColumnTaskIds = focalColumnTaskIds,
            showFloatingArches = showFloatingArches,
            previousElevatedTaskIds = previousElevatedArchTaskIds,
            nowMillis = nowMillis,
            zoomScale = cameraSpec.zoomScale,
            previousSpanStates = previousSpanStates
        )

        val stemCollarBuilder = Gl3DMeshBuilder(1024, 3072)
        val archGlassBuilder = Gl3DMeshBuilder(2048, 8192)
        val bypassGlassBuilder = Gl3DMeshBuilder(1024, 4096)

        val startKissRgb = floatArrayOf(0.22f, 0.92f, 0.72f)
        val endKissRgb = floatArrayOf(0.98f, 0.48f, 0.60f)

        // Sort elevated arches shorter-first to compute concentric tier levels cleanly
        val sortedElevated = archSelection.elevatedArcs.sortedBy {
            val b = spanWorldBounds[it.taskId]
            if (b != null) b.second - b.first else 0f
        }
        val tiers = HashMap<Long, Int>(sortedElevated.size)
        for (i in sortedElevated.indices) {
            val a = sortedElevated[i]
            val ba = spanWorldBounds[a.taskId] ?: continue
            var maxInner = -1
            for (j in 0 until i) {
                val b = sortedElevated[j]
                val bb = spanWorldBounds[b.taskId] ?: continue
                if (bb.first < ba.second - 0.5f && ba.first < bb.second - 0.5f) {
                    maxInner = max(maxInner, tiers[b.taskId] ?: 0)
                }
            }
            tiers[a.taskId] = maxInner + 1
        }

        var builtArchCount = 0
        for (arc in sortedElevated) {
            val b = spanWorldBounds[arc.taskId] ?: continue
            val sz = b.first
            val ez = b.second
            val span = ez - sz
            if (span < 4f) continue
            val lift = archLiftProvider(arc.taskId).coerceIn(0.02f, 1f)
            val sx = evalRiverWorldX(sz, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val ex = evalRiverWorldX(ez, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val tier = tiers[arc.taskId] ?: 0
            val isFocused = focusedTaskId == arc.taskId

            // Scheme A (`hm=0`): PROUDLY UPRIGHT `+Y` VisionOS Crystal Aqueduct Arches with a gentle sculptural
            // left bow (`-16..-44dp`) so even long spans open a wide, majestic 3D crystal window at 0° AND orbit peek!
            // Scheme B (`hm=1`, HORIZON_ARC): Symmetric Concentric Left 3D Crystal Bridge Gallery!
            val peakYA = (76f + min(span * 0.12f, 26f) + tier * 34f).coerceIn(76f, 166f)
            val peakYB = (32f + min(span * 0.04f, 12f) + tier * 17f).coerceIn(32f, 78f)
            val bowXA = -(16f + tier * 16f)
            val bowXB = -(54f + tier * 32f + min(span * 0.04f, 14f)).coerceAtMost(132f)

            val samples = 44
            val txs = FloatArray(samples + 1)
            val tys = FloatArray(samples + 1)
            val tzs = FloatArray(samples + 1)
            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val baseWz = sz + span * t
                val chordX = sx + (ex - sx) * t
                val env = sin(PI * t).toFloat().coerceIn(0f, 1f)
                // Architectural rounded-U crown profile: sturdy rising vertical piers + graceful circular dome!
                val archU = if (env > 0f) (0.34f * env + 0.66f * env.pow(0.56f)) else 0f
                val galleryBowU = if (env > 0f) env.pow(0.80f) else 0f

                val wxA = (chordX + bowXA * env * lift).coerceAtLeast(-SLAB_HALF_WIDTH_DP + 18f)
                val wyA = RIBBON_TOP_Y_DP + peakYA * archU * lift
                val wxB = (chordX + bowXB * galleryBowU * lift).coerceAtLeast(-SLAB_HALF_WIDTH_DP + 16f)
                val wyB = RIBBON_TOP_Y_DP + peakYB * env * lift
                // Subtle forward pitch compensation in HORIZON_ARC keeps left gallery rings perfectly symmetric!
                val wzB = baseWz + (peakYB * env * 0.65f * lift)

                txs[i] = wxA + (wxB - wxA) * horizonMorph
                tys[i] = wyA + (wyB - wyA) * horizonMorph
                tzs[i] = baseWz + (wzB - baseWz) * horizonMorph
            }

            val baseRgb = toVisionCrystalRgb(arc.categoryColorHex, isDark)
            val dimScale = if (focusedTaskId != null && !isFocused) (1f - 0.52f * focusDimFactor) else 1f
            val coreCol = floatArrayOf(baseRgb[0] * dimScale, baseRgb[1] * dimScale, baseRgb[2] * dimScale)
            val sCol = floatArrayOf(
                (coreCol[0] * 0.68f + startKissRgb[0] * 0.32f),
                (coreCol[1] * 0.68f + startKissRgb[1] * 0.32f),
                (coreCol[2] * 0.68f + startKissRgb[2] * 0.32f)
            )
            val eCol = floatArrayOf(
                (coreCol[0] * 0.68f + endKissRgb[0] * 0.32f),
                (coreCol[1] * 0.68f + endKissRgb[1] * 0.32f),
                (coreCol[2] * 0.68f + endKissRgb[2] * 0.32f)
            )
            val tubeRadius = (if (isFocused) 8.4f else 7.2f) * (0.78f + 0.22f * lift)
            archGlassBuilder.addSweptCrystalTube(
                xs = txs, ys = tys, zs = tzs,
                radius = tubeRadius,
                radialSegments = 22,
                startColor = sCol,
                coreColor = coreCol,
                endColor = eCol,
                capEnds = false
            )
            // Turned metallic-crystal pier base collars grounding both ends seamlessly onto the river!
            val collarR = if (isDark) 0.78f else 0.72f
            val collarG = if (isDark) 0.88f else 0.80f
            val collarB = if (isDark) 0.96f else 0.90f
            stemCollarBuilder.addPierCollarRing(sx, RIBBON_TOP_Y_DP - 0.5f, sz, tubeRadius * 0.85f, tubeRadius * 1.36f, 4.0f, 18, collarR, collarG, collarB)
            stemCollarBuilder.addPierCollarRing(ex, RIBBON_TOP_Y_DP - 0.5f, ez, tubeRadius * 0.85f, tubeRadius * 1.36f, 4.0f, 18, collarR, collarG, collarB)
            builtArchCount++
        }

        // Smooth Graceful Low-Profile Flank Bypass Glass Arcs ("柔弧侧绕玻璃桥 · 遇到交叉旁边开路") — ZERO sharp 90° corners!
        var bypassSlot = 0
        for (arc in archSelection.recessedArcs) {
            if (arc.taskId !in archSelection.bypassDetourTaskIds) continue
            val b = spanWorldBounds[arc.taskId] ?: continue
            if (b.second < visMinZ || b.first > visMaxZ) continue
            val sz = b.first
            val ez = b.second
            val span = ez - sz
            if (span < 6f) continue
            val slot = bypassSlot++
            val sx = evalRiverWorldX(sz, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val ex = evalRiverWorldX(ez, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
            val isFocused = focusedTaskId == arc.taskId

            // Graceful continuous low-profile glass arc bowing smoothly to the open right flank (+48dp..+88dp)
            val sideSign = if (horizonMorph > 0.5f) 1f else if (slot % 2 == 0) 1f else -1f
            val flankBowX = sideSign * (48f + (slot / 2) * 18f + min(span * 0.04f, 16f)).coerceAtMost(94f)
            val lowPeakY = 22f + (slot % 3) * 8f

            val samples = 36
            val bxs = FloatArray(samples + 1)
            val bys = FloatArray(samples + 1)
            val bzs = FloatArray(samples + 1)
            for (i in 0..samples) {
                val t = i.toFloat() / samples
                val wz = sz + span * t
                val chordX = sx + (ex - sx) * t
                val env = sin(PI * t).toFloat().coerceIn(0f, 1f)
                val smoothBow = env.pow(0.88f)
                bxs[i] = (chordX + flankBowX * smoothBow).coerceIn(-SLAB_HALF_WIDTH_DP + 16f, SLAB_HALF_WIDTH_DP - 16f)
                bys[i] = RIBBON_TOP_Y_DP + lowPeakY * env
                bzs[i] = wz
            }

            val baseRgb = toVisionCrystalRgb(arc.categoryColorHex, isDark)
            val dimScale = if (focusedTaskId != null && !isFocused) (1f - 0.58f * focusDimFactor) else 1f
            val coreCol = floatArrayOf(baseRgb[0] * dimScale, baseRgb[1] * dimScale, baseRgb[2] * dimScale)
            val bypassR = if (isFocused) 5.8f else 4.9f
            bypassGlassBuilder.addSweptCrystalTube(
                xs = bxs, ys = bys, zs = bzs,
                radius = bypassR,
                radialSegments = 16,
                startColor = coreCol,
                coreColor = coreCol,
                endColor = coreCol,
                capEnds = false
            )
            stemCollarBuilder.addPierCollarRing(sx, RIBBON_TOP_Y_DP - 0.4f, sz, bypassR * 0.8f, bypassR * 1.35f, 2.8f, 14, 0.80f, 0.88f, 0.96f)
            stemCollarBuilder.addPierCollarRing(ex, RIBBON_TOP_Y_DP - 0.4f, ez, bypassR * 0.8f, bypassR * 1.35f, 2.8f, 14, 0.80f, 0.88f, 0.96f)
        }

        // 4. Sculpted 3D Crystal Jewels (Emerald Sphere / Cut Faceted Ruby Octahedron) + Slender Brushed Stems + Projected Frameless Labels
        val gemBuilder = Gl3DMeshBuilder(1536, 4096)
        val rawBeacons = ArrayList<Gl3DProjectedBeacon>()
        val estLabelWidthPx = 52f * cameraSpec.density
        val safeMinX = 14f * cameraSpec.density
        val safeMaxX = cameraSpec.viewportWidthPx - 24f * cameraSpec.density

        // Precompute projected NOW anchor so beacon labels gracefully avoid overlapping `此刻 HH:mm`
        val nowWorldX = evalRiverWorldX(liveNowWorldZ, colZs, world.halfWaveWorldDp, fromStyle, toStyle, morphProgress)
        val bounce = TimelineNavigationEngine.computeBouncingNowOrbPhysics(bouncePhase)
        val nowOrbWorldY = RIBBON_TOP_Y_DP + 7.5f + 26f * bounce.heightNorm
        val nowVisible = liveNowWorldZ in (visMinZ - 30f)..(visMaxZ + 30f)
        val projectedNow = if (nowVisible) {
            val pGround = GlMat4.projectPoint(nowWorldX, RIBBON_TOP_Y_DP + 0.5f, liveNowWorldZ, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
            val pOrb = GlMat4.projectPoint(nowWorldX, nowOrbWorldY, liveNowWorldZ, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
            val clock = Instant.ofEpochMilli(liveNowMillis).atZone(zoneId).format(clockFormatter)
            Gl3DProjectedNow(
                label = "此刻 $clock",
                worldX = nowWorldX,
                worldZ = liveNowWorldZ,
                groundScreenX = pGround.x,
                groundScreenY = pGround.y,
                orbScreenX = pOrb.x,
                orbScreenY = pOrb.y,
                scale = pOrb.scale,
                bounce = bounce
            )
        } else null

        for (idx in cols.indices) {
            val wz = colZs[idx]
            if (wz < visMinZ - 40f || wz > visMaxZ + 40f) continue
            val wx = colXs[idx]
            val col = cols[idx]
            val promoted = TimelineNavigationEngine.promoteFocusedInColumn(col.nodes, focusedTaskId)
            val lead = promoted.first()
            val task = lead.taskWithDetails.task
            val isFocused = focusedTaskId != null && col.nodes.any { it.taskWithDetails.task.id == focusedTaskId }
            val focalBloom = bloomByColIdx[idx] ?: 0f
            val isFocalBand = focalColumnIndex == idx
            val isStart = lead.nodeType == TimelineNodeType.START
            val isPriority = isFocused || (!task.isCompleted && (lead.urgency == TaskUrgency.OVERDUE || lead.urgency == TaskUrgency.CRITICAL || lead.urgency == TaskUrgency.IN_PROGRESS))
            val baseHoverY = if (isPriority) PRIORITY_GEM_HOVER_Y_DP else NORMAL_GEM_HOVER_Y_DP
            val hoverY = baseHoverY + 7.5f * focalBloom + if (isFocused) 4f else 0f
            val gemCenterY = RIBBON_TOP_Y_DP + hoverY
            val gemRadius = 7.4f + 1.8f * focalBloom + if (isFocused) 1.0f else 0f

            val dimScale = if (focusedTaskId != null && !isFocused) (1f - 0.58f * focusDimFactor) else 1f
            val (gr, gg, gb) = when {
                task.isCompleted -> Triple(0.55f * dimScale, 0.64f * dimScale, 0.72f * dimScale)
                isStart -> Triple(0.14f * dimScale, 0.88f * dimScale, 0.64f * dimScale)
                lead.urgency == TaskUrgency.OVERDUE -> Triple(0.98f * dimScale, 0.28f * dimScale, 0.36f * dimScale)
                else -> Triple(0.98f * dimScale, 0.42f * dimScale, 0.52f * dimScale)
            }

            // Slender brushed-platinum crystal pedestal stem + foot disc
            stemCollarBuilder.addTaperedStem(wx, RIBBON_TOP_Y_DP, gemCenterY - gemRadius * 0.7f, wz, 1.4f, 0.95f, 10, 0.82f * dimScale, 0.90f * dimScale, 0.98f * dimScale)
            stemCollarBuilder.addPierCollarRing(wx, RIBBON_TOP_Y_DP - 0.2f, wz, 1.3f, 3.6f, 1.4f, 12, gr, gg, gb)

            if (isStart) {
                gemBuilder.addUvSphere(wx, gemCenterY, wz, gemRadius, 1f, 1f, 14, 20, gr, gg, gb)
            } else {
                gemBuilder.addFacetedCutDiamond(wx, gemCenterY, wz, gemRadius * 1.12f, gr, gg, gb)
            }

            // Project gem head into exact screen-space coordinates for crisp native frameless typography!
            val pHead = GlMat4.projectPoint(wx, gemCenterY, wz, matrices.viewProjMatrix, cameraSpec.viewportWidthPx, cameraSpec.viewportHeightPx)
            val clock = Instant.ofEpochMilli(col.timestampMillis).atZone(zoneId).format(clockFormatter)
            val title = if (col.nodes.size >= 2) "${task.title.take(5)} 等${col.nodes.size}项" else task.title.take(8)

            val labelOffsetPx = 20f * cameraSpec.density * pHead.scale
            val fitsRight = (pHead.x + labelOffsetPx + estLabelWidthPx) <= safeMaxX
            val fitsLeft = (pHead.x - labelOffsetPx - estLabelWidthPx) >= safeMinX
            val isGallery = horizonMorph > 0.5f
            // Unified right reading column: keeps 09:30/11:30 cleanly clear of upright crystal arches & left date mark!
            val placeRight = when {
                isGallery -> true
                fitsRight || pHead.x <= cameraSpec.viewportWidthPx * 0.78f -> true
                fitsLeft -> false
                else -> pHead.x < cameraSpec.viewportWidthPx * 0.55f
            }
            val lx = if (placeRight) {
                (pHead.x + labelOffsetPx).coerceAtMost((safeMaxX - estLabelWidthPx).coerceAtLeast(safeMinX))
            } else {
                (pHead.x - labelOffsetPx).coerceAtLeast(safeMinX + estLabelWidthPx)
            }
            var ly = pHead.y - 4f * cameraSpec.density
            if (projectedNow != null &&
                abs(lx - projectedNow.groundScreenX) < 84f * cameraSpec.density &&
                abs(ly - projectedNow.groundScreenY) < 30f * cameraSpec.density
            ) {
                ly = if (ly <= projectedNow.groundScreenY) {
                    projectedNow.groundScreenY - 34f * cameraSpec.density
                } else {
                    projectedNow.groundScreenY + 30f * cameraSpec.density
                }
            }

            val depthAlpha = (0.78f + (pHead.scale - 0.85f) * 1.0f).coerceIn(0.72f, 1f)
            val labelAlpha = when {
                isFocused -> 1f
                focalBloom > 0.01f -> depthAlpha + (1f - depthAlpha) * focalBloom
                lead.isDimmed -> 0.24f
                task.isCompleted -> 0.56f
                else -> depthAlpha
            }

            rawBeacons.add(
                Gl3DProjectedBeacon(
                    columnIndex = idx,
                    column = col,
                    worldZ = wz,
                    worldX = wx,
                    headScreenX = pHead.x,
                    headScreenY = pHead.y,
                    headScale = pHead.scale,
                    labelX = lx,
                    labelY = ly,
                    labelAlignRight = !placeRight,
                    labelAlpha = labelAlpha,
                    clockLabel = clock,
                    shortTitle = title,
                    isStart = isStart,
                    isFocused = isFocused,
                    isFocalBand = isFocalBand,
                    isSimultaneousCluster = col.nodes.size >= 2,
                    isCompleted = task.isCompleted,
                    isDimmed = col.nodes.all { it.isDimmed },
                    urgency = lead.urgency,
                    focalBloom = focalBloom
                )
            )
        }

        // Gentle vertical de-overlap pass on frameless labels
        val minGapPx = 30f * cameraSpec.density
        val adjustedBeacons = rawBeacons.sortedBy { it.labelY }.toMutableList()
        for (i in 1 until adjustedBeacons.size) {
            val prev = adjustedBeacons[i - 1]
            val cur = adjustedBeacons[i]
            if (abs(cur.labelX - prev.labelX) < 78f * cameraSpec.density) {
                val gap = cur.labelY - prev.labelY
                if (gap < minGapPx) {
                    adjustedBeacons[i] = cur.copy(labelY = prev.labelY + minGapPx)
                }
            }
        }

        // 5. True 3D Living Bouncing `此刻` Liquid-Crystal Aqua Orb + Splash Droplets + Real Shader Water Ripple Disc!
        val nowOrbBuilder = Gl3DMeshBuilder(512, 2048)
        val rippleBuilder = Gl3DMeshBuilder(8, 12)
        if (nowVisible) {
            val orbR = 8.8f
            nowOrbBuilder.addUvSphere(
                cx = nowWorldX,
                cy = nowOrbWorldY,
                cz = liveNowWorldZ,
                radius = orbR,
                scaleXZ = bounce.scaleX,
                scaleY = bounce.scaleY,
                stacks = 18,
                slices = 24,
                r = 0.36f, g = 0.94f, b = 1.00f
            )
            // 6 tiny rising 3D aqua crystal splash droplets on touchdown!
            if (bounce.splashAlpha > 0.04f) {
                val sp = bounce.splashProgress
                val arcY = 4f * sp * (1f - sp) * 16f
                val radOut = 6f + 22f * sp
                val dropR = (2.1f - 1.1f * sp).coerceAtLeast(0.7f)
                for (k in 0 until 6) {
                    val ang = k * (PI / 3.0) + 0.35
                    val dx = nowWorldX + radOut * cos(ang).toFloat()
                    val dz = liveNowWorldZ + radOut * sin(ang).toFloat()
                    nowOrbBuilder.addUvSphere(dx, RIBBON_TOP_Y_DP + 1.5f + arcY, dz, dropR, 1f, 1f, 6, 8, 0.78f, 0.98f, 1.0f)
                }
            }
            // Water ripple shader disc sitting right on top of the crystal river
            rippleBuilder.addHorizontalDiscQuad(
                cx = nowWorldX,
                y = RIBBON_TOP_Y_DP + 0.45f,
                cz = liveNowWorldZ,
                halfSize = 48f,
                r = if (isDark) 0.46f else 0.10f,
                g = if (isDark) 0.94f else 0.68f,
                b = if (isDark) 1.00f else 0.96f
            )
        }

        return Gl3DFramePacket(
            cameraSpec = cameraSpec,
            matrices = matrices,
            world = world,
            isDark = isDark,
            timeSec = timeSec,
            focusDimFactor = focusDimFactor,
            terraceMesh = terraceBuilder.build(),
            ribbonMesh = ribbonBuilder.build(),
            stemCollarMesh = stemCollarBuilder.build(),
            archGlassMesh = archGlassBuilder.build(),
            bypassGlassMesh = bypassGlassBuilder.build(),
            gemMesh = gemBuilder.build(),
            nowOrbMesh = nowOrbBuilder.build(),
            rippleQuadMesh = rippleBuilder.build(),
            projectedDays = projectedDays,
            projectedBeacons = adjustedBeacons,
            projectedNow = projectedNow,
            focalColumnIndex = focalColumnIndex,
            elevatedArchTaskIds = archSelection.elevatedTaskIds,
            spanStates = archSelection.spanStates,
            dateAnchors = dateAnchors,
            archCount = builtArchCount,
            bypassCount = bypassSlot
        )
    }

    fun hitTestBeacon(
        tapX: Float,
        tapY: Float,
        beacons: List<Gl3DProjectedBeacon>,
        hitRadiusPx: Float
    ): Gl3DProjectedBeacon? {
        for (i in beacons.lastIndex downTo 0) {
            val b = beacons[i]
            val dHead = hypot(tapX - b.headScreenX, tapY - b.headScreenY)
            val dLabel = hypot(tapX - b.labelX, tapY - b.labelY)
            if (dHead <= hitRadiusPx || dLabel <= hitRadiusPx * 1.25f) return b
        }
        return null
    }
}
