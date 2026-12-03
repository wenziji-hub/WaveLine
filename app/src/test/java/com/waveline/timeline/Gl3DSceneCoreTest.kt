package com.waveline.timeline

import com.waveline.timeline.data.local.entity.CategoryEntity
import com.waveline.timeline.data.local.entity.TaskWithDetails
import com.waveline.timeline.data.local.entity.TimelineTaskEntity
import com.waveline.timeline.domain.layout.Gl3DCameraSpec
import com.waveline.timeline.domain.layout.Gl3DFramePacket
import com.waveline.timeline.domain.layout.Gl3DMeshData
import com.waveline.timeline.domain.layout.Gl3DSceneCore
import com.waveline.timeline.domain.layout.GlMat4
import com.waveline.timeline.domain.layout.Sculpted3DEngine
import com.waveline.timeline.domain.model.TimeScale
import com.waveline.timeline.domain.model.TimelineLayoutMode
import com.waveline.timeline.domain.model.WaveCurveStyle
import com.waveline.timeline.domain.layout.WaveLayoutEngine
import com.waveline.timeline.ui.gl3d.Gl3DShaders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-JVM unit tests for WaveLine v9.0.0 OpenGL ES 3.0 True 3D Crystal Engine ([Gl3DSceneCore] + [Gl3DShaders]).
 * Also provides an env-gated REAL `#version 300 es` WebGL2/GLES30 HTML renderer (`WAVELINE_RENDER_GL3D_PREVIEW_DIR`)
 * that feeds the EXACT Kotlin meshes, matrices, and verbatim GLSL shaders into a real OpenGL ES 3.0 pipeline!
 */
class Gl3DSceneCoreTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val baseDay = LocalDate.of(2026, 11, 28)
    private val nowMs = baseDay.atTime(16, 20).atZone(zone).toInstant().toEpochMilli()

    private val workCat = CategoryEntity(1L, "工作", 0xFF38BDF8L, "work")
    private val healthCat = CategoryEntity(2L, "健康", 0xFF10B981L, "fitness")
    private val studyCat = CategoryEntity(3L, "学习", 0xFFA78BFAL, "school")
    private val lifeCat = CategoryEntity(4L, "生活", 0xFFFB7185L, "home")

    private fun at(dayOffset: Long, hour: Int, min: Int): Long =
        baseDay.plusDays(dayOffset).atTime(hour, min).atZone(zone).toInstant().toEpochMilli()

    private fun buildShowcaseTasks(): List<TaskWithDetails> = listOf(
        // Concentric nested upright crystal arches: Outer Jade (09:30 -> 16:00) + Inner Amethyst (11:30 -> 14:30)
        TaskWithDetails(TimelineTaskEntity(1L, "晨会同步", categoryId = 2L, startTimeMillis = at(0, 9, 30), deadlineMillis = at(0, 16, 0)), healthCat),
        TaskWithDetails(TimelineTaskEntity(2L, "产品评审", categoryId = 3L, startTimeMillis = at(0, 11, 30), deadlineMillis = at(0, 14, 30)), studyCat),
        // Crossing task (13:30 -> 18:30) -> smooth low-profile Rose-Quartz flank bypass glass arc (ZERO 90° pipe!)
        TaskWithDetails(TimelineTaskEntity(3L, "算法压测", categoryId = 4L, startTimeMillis = at(0, 13, 30), deadlineMillis = at(0, 18, 30)), lifeCat),
        // Evening standalone crystal arch
        TaskWithDetails(TimelineTaskEntity(4L, "晚间慢跑", categoryId = 1L, startTimeMillis = at(0, 20, 0), deadlineMillis = at(0, 21, 0)), workCat),
        // Tomorrow step terrace tasks
        TaskWithDetails(TimelineTaskEntity(5L, "设计稿终审", categoryId = 3L, startTimeMillis = at(1, 10, 0), deadlineMillis = at(1, 14, 30)), studyCat)
    )

    private fun assertMeshValid(name: String, mesh: Gl3DMeshData, requireNonEmpty: Boolean = true) {
        if (requireNonEmpty) {
            assertTrue("$name must have vertices", mesh.vertexCount > 0)
            assertTrue("$name must have indices", mesh.indexCount > 0)
        }
        assertEquals("$name index count must be multiple of 3", 0, mesh.indexCount % 3)
        val stride = Gl3DMeshData.FLOATS_PER_VERTEX
        for (v in 0 until mesh.vertexCount) {
            val base = v * stride
            for (k in 0 until stride) {
                assertTrue("$name vertex $v float $k must be finite", mesh.vertices[base + k].isFinite())
            }
            val nx = mesh.vertices[base + 3]
            val ny = mesh.vertices[base + 4]
            val nz = mesh.vertices[base + 5]
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            assertTrue("$name vertex $v normal must be unit length (got $nLen)", abs(nLen - 1f) < 0.08f)
        }
        for (idx in mesh.indices) {
            assertTrue("$name index $idx out of vertex range 0..${mesh.vertexCount - 1}", idx in 0 until mesh.vertexCount)
        }
    }

    @Test
    fun mat4PerspectiveAndLookAt_projectYUpRightHandedWorldAccurately() {
        val spec = Gl3DCameraSpec(1080f, 2160f, 3f, scrollWorldZ = 200f)
        val m = Gl3DSceneCore.computeCameraMatrices(spec)

        val earlier = GlMat4.projectPoint(0f, 0f, 0f, m.viewProjMatrix, 1080f, 2160f)
        val center = GlMat4.projectPoint(0f, 0f, 200f, m.viewProjMatrix, 1080f, 2160f)
        val later = GlMat4.projectPoint(0f, 0f, 400f, m.viewProjMatrix, 1080f, 2160f)
        val sky = GlMat4.projectPoint(0f, 90f, 200f, m.viewProjMatrix, 1080f, 2160f)
        val right = GlMat4.projectPoint(80f, 0f, 200f, m.viewProjMatrix, 1080f, 2160f)

        assertTrue("Earlier time (-Z) must project higher on screen than later time (+Z)", earlier.y < center.y && center.y < later.y)
        assertTrue("Sky (+Y) must project clearly upward (-screenY)", sky.y < center.y - 120f)
        assertTrue("Right (+X) must project clearly rightward (+screenX)", right.x > center.x + 120f)
        assertTrue("Earlier time must be farther in clipW than later time", earlier.clipW > center.clipW && center.clipW > later.clipW)
    }

    @Test
    fun buildFrame_generatesValid3DMeshesUprightArchesGalleryMorphBypassAndMaxZoomSurvival() {
        val layout = WaveLayoutEngine.buildLayout(
            tasks = buildShowcaseTasks(),
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)

        // 1. Scheme A (ORGANIC_HILLS): upright +Y crystal arches + smooth flank bypass + valid meshes!
        val specA = Gl3DCameraSpec(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldZ = world.nowWorldY,
            basePitchDeg = Gl3DSceneCore.recommendedBasePitchDeg(WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f),
            baseYawDeg = Gl3DSceneCore.recommendedBaseYawDeg(WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f)
        )
        val pktA = Gl3DSceneCore.buildFrame(
            layout = layout,
            cameraSpec = specA,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            liveNowMillis = nowMs,
            bouncePhase = 0.42f,
            timeSec = 1.2f,
            isDark = true,
            focusedTaskId = null,
            focusDimFactor = 0f,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )

        assertMeshValid("terraceMesh", pktA.terraceMesh)
        assertMeshValid("ribbonMesh", pktA.ribbonMesh)
        assertMeshValid("stemCollarMesh", pktA.stemCollarMesh)
        assertMeshValid("archGlassMesh", pktA.archGlassMesh)
        assertMeshValid("bypassGlassMesh", pktA.bypassGlassMesh)
        assertMeshValid("gemMesh", pktA.gemMesh)
        assertMeshValid("nowOrbMesh", pktA.nowOrbMesh)
        assertMeshValid("rippleQuadMesh", pktA.rippleQuadMesh)

        assertTrue("Expected >= 2 upright crystal arches in showcase", pktA.archCount >= 2)
        assertTrue("Expected >= 1 smooth flank bypass arc for crossing task", pktA.bypassCount >= 1)
        assertNotNull("NOW droplet must be projected when camera at NOW", pktA.projectedNow)

        // Verify upright +Y arches actually stand tall in true 3D space (maxY > 80dp!)
        var maxArchY = 0f
        for (v in 0 until pktA.archGlassMesh.vertexCount) {
            val y = pktA.archGlassMesh.vertices[v * Gl3DMeshData.FLOATS_PER_VERTEX + 1]
            if (y > maxArchY) maxArchY = y
        }
        assertTrue("Upright +Y crystal arches must stand proudly tall in 3D space (maxY=$maxArchY)", maxArchY > 80f)

        // 2. Scheme B (HORIZON_ARC): smooth left 3D crystal gallery + right-column frameless typography!
        val specB = Gl3DCameraSpec(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldZ = world.nowWorldY,
            basePitchDeg = Gl3DSceneCore.recommendedBasePitchDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f),
            baseYawDeg = Gl3DSceneCore.recommendedBaseYawDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        )
        val pktB = Gl3DSceneCore.buildFrame(
            layout = layout,
            cameraSpec = specB,
            fromStyle = WaveCurveStyle.HORIZON_ARC,
            toStyle = WaveCurveStyle.HORIZON_ARC,
            morphProgress = 1f,
            nowMillis = nowMs,
            liveNowMillis = nowMs,
            bouncePhase = 0.14f,
            timeSec = 1.2f,
            isDark = true,
            focusedTaskId = null,
            focusDimFactor = 0f,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        var minArchX = Float.POSITIVE_INFINITY
        for (v in 0 until pktB.archGlassMesh.vertexCount) {
            val x = pktB.archGlassMesh.vertices[v * Gl3DMeshData.FLOATS_PER_VERTEX]
            if (x < minArchX) minArchX = x
        }
        assertTrue("HORIZON_ARC gallery arches must extend cleanly left (-X), got minX=$minArchX", minArchX < -35f)
        assertTrue("HORIZON_ARC must align all frameless typography to right column", pktB.projectedBeacons.all { !it.labelAlignRight })

        // 3. Max Zoom 2.20x local survival guarantee!
        val worldMax = Sculpted3DEngine.computeWorldGeometry(layout, 2.20f, zone)
        val specMax = specA.copy(scrollWorldZ = worldMax.nowWorldY, zoomScale = 2.20f)
        val pktMax = Gl3DSceneCore.buildFrame(
            layout = layout,
            cameraSpec = specMax,
            fromStyle = WaveCurveStyle.ORGANIC_HILLS,
            toStyle = WaveCurveStyle.ORGANIC_HILLS,
            morphProgress = 1f,
            nowMillis = nowMs,
            liveNowMillis = nowMs,
            bouncePhase = 0.25f,
            timeSec = 1.2f,
            isDark = true,
            focusedTaskId = null,
            focusDimFactor = 0f,
            pinnedFocalColumnIndex = null,
            scrollVelocityDpPerSec = 0f,
            showFloatingArches = true,
            previousElevatedArchTaskIds = emptySet(),
            zoneId = zone
        )
        assertTrue("Max zoom 2.20x must keep local 3D crystal arches alive!", pktMax.archCount >= 1)
    }

    @Test
    fun exportRealGlEs30WebGl2HarnessIfRequested() {
        val outDirPath = System.getenv("WAVELINE_RENDER_GL3D_PREVIEW_DIR")
        if (outDirPath.isNullOrBlank()) return

        val outDir = File(outDirPath).apply { mkdirs() }
        val layout = WaveLayoutEngine.buildLayout(
            tasks = buildShowcaseTasks(),
            nowMillis = nowMs,
            layoutMode = TimelineLayoutMode.PEAK_TROUGH,
            timeScale = TimeScale.DAY,
            selectedCategoryId = null,
            isolateCategory = false,
            showCompleted = true,
            zoneId = zone
        )
        val world = Sculpted3DEngine.computeWorldGeometry(layout, 1f, zone)

        val specA = Gl3DCameraSpec(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldZ = world.nowWorldY,
            basePitchDeg = Gl3DSceneCore.recommendedBasePitchDeg(WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f),
            baseYawDeg = Gl3DSceneCore.recommendedBaseYawDeg(WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f)
        )
        val specB = Gl3DCameraSpec(
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f,
            density = 3f,
            scrollWorldZ = world.nowWorldY,
            basePitchDeg = Gl3DSceneCore.recommendedBasePitchDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f),
            baseYawDeg = Gl3DSceneCore.recommendedBaseYawDeg(WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f)
        )
        val specOrbit = specA.copy(dragYawDeg = 22f)

        val pktADark = Gl3DSceneCore.buildFrame(layout, specA, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f, nowMs, nowMs, 0.36f, 1.5f, true, null, 0f, null, 0f, true, emptySet(), zoneId = zone)
        val pktBDark = Gl3DSceneCore.buildFrame(layout, specB, WaveCurveStyle.HORIZON_ARC, WaveCurveStyle.HORIZON_ARC, 1f, nowMs, nowMs, 0.14f, 1.5f, true, null, 0f, null, 0f, true, emptySet(), zoneId = zone)
        val pktALight = Gl3DSceneCore.buildFrame(layout, specA, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f, nowMs, nowMs, 0.14f, 1.5f, false, null, 0f, null, 0f, true, emptySet(), zoneId = zone)
        val pktOrbit = Gl3DSceneCore.buildFrame(layout, specOrbit, WaveCurveStyle.ORGANIC_HILLS, WaveCurveStyle.ORGANIC_HILLS, 1f, nowMs, nowMs, 0.16f, 1.5f, true, null, 0f, null, 0f, true, emptySet(), zoneId = zone)

        File(outDir, "gl3d_scheme_a_dark.html").writeText(buildWebGl2HarnessHtml(pktADark))
        File(outDir, "gl3d_scheme_b_horizon_dark.html").writeText(buildWebGl2HarnessHtml(pktBDark))
        File(outDir, "gl3d_scheme_a_light.html").writeText(buildWebGl2HarnessHtml(pktALight))
        File(outDir, "gl3d_scheme_a_orbit_peek.html").writeText(buildWebGl2HarnessHtml(pktOrbit))
    }

    private fun jsEsc(s: String): String =
        s.replace("\\", "\\\\").replace("`", "\\`").replace("\$", "\\\$")

    private fun floatArrayToJs(arr: FloatArray): String {
        val sb = StringBuilder(arr.size * 7)
        sb.append('[')
        for (i in arr.indices) {
            if (i > 0) sb.append(',')
            sb.append(String.format(Locale.US, "%.3f", arr[i]))
        }
        sb.append(']')
        return sb.toString()
    }

    private fun intArrayToJs(arr: IntArray): String {
        val sb = StringBuilder(arr.size * 5)
        sb.append('[')
        for (i in arr.indices) {
            if (i > 0) sb.append(',')
            sb.append(arr[i])
        }
        sb.append(']')
        return sb.toString()
    }

    private fun meshToJs(m: Gl3DMeshData): String =
        "{v:${floatArrayToJs(m.vertices)},i:${intArrayToJs(m.indices)}}"

    private fun buildWebGl2HarnessHtml(pkt: Gl3DFramePacket): String {
        val w = pkt.cameraSpec.viewportWidthPx.toInt()
        val h = pkt.cameraSpec.viewportHeightPx.toInt()
        val m = pkt.matrices
        val daysJson = pkt.projectedDays.joinToString(",") { d ->
            """{"label":"${jsEsc(d.label)}","isToday":${d.isToday},"x":${d.screenX},"y":${d.screenY},"ang":${d.angleDeg}}"""
        }
        val beaconsJson = pkt.projectedBeacons.joinToString(",") { b ->
            """{"clock":"${jsEsc(b.clockLabel)}","title":"${jsEsc(b.shortTitle)}","lx":${b.labelX},"ly":${b.labelY},"alignRight":${b.labelAlignRight},"alpha":${b.labelAlpha}}"""
        }
        val nowJson = pkt.projectedNow?.let { n ->
            """{"label":"${jsEsc(n.label)}","gx":${n.groundScreenX},"gy":${n.groundScreenY},"scale":${n.scale},"hNorm":${n.bounce.heightNorm},"r1p":${n.bounce.ripple1Progress},"r1a":${n.bounce.ripple1Alpha},"r2p":${n.bounce.ripple2Progress},"r2a":${n.bounce.ripple2Alpha},"fl":${n.bounce.impactFlashAlpha}}"""
        } ?: "null"

        return """<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<style>
  html, body { margin: 0; padding: 0; width: ${w}px; height: ${h}px; overflow: hidden; background: #000; }
  canvas { position: absolute; left: 0; top: 0; width: ${w}px; height: ${h}px; }
</style>
</head>
<body>
<canvas id="gl" width="$w" height="$h"></canvas>
<canvas id="ui" width="$w" height="$h"></canvas>
<script>
const W = $w, H = $h;
const IS_DARK = ${if (pkt.isDark) "1.0" else "0.0"};
const TIME_SEC = ${pkt.timeSec};
const VIEW_PROJ = new Float32Array(${floatArrayToJs(m.viewProjMatrix)});
const LIGHT_VP = new Float32Array(${floatArrayToJs(m.lightViewProjMatrix)});
const CAM_POS = [${m.eyeX}, ${m.eyeY}, ${m.eyeZ}];
const LIGHT_DIR = [${m.lightDirX}, ${m.lightDirY}, ${m.lightDirZ}];

const MESHES = {
  terrace: ${meshToJs(pkt.terraceMesh)},
  ribbon: ${meshToJs(pkt.ribbonMesh)},
  stemCollar: ${meshToJs(pkt.stemCollarMesh)},
  archGlass: ${meshToJs(pkt.archGlassMesh)},
  bypassGlass: ${meshToJs(pkt.bypassGlassMesh)},
  gem: ${meshToJs(pkt.gemMesh)},
  nowOrb: ${meshToJs(pkt.nowOrbMesh)},
  ripple: ${meshToJs(pkt.rippleQuadMesh)}
};

const SHADERS = {
  bgV: `${jsEsc(Gl3DShaders.BACKGROUND_VERTEX)}`,
  bgF: `${jsEsc(Gl3DShaders.BACKGROUND_FRAGMENT)}`,
  shV: `${jsEsc(Gl3DShaders.SHADOW_VERTEX)}`,
  shF: `${jsEsc(Gl3DShaders.SHADOW_FRAGMENT)}`,
  stV: `${jsEsc(Gl3DShaders.CRYSTAL_STAGE_VERTEX)}`,
  stF: `${jsEsc(Gl3DShaders.CRYSTAL_STAGE_FRAGMENT)}`,
  rpV: `${jsEsc(Gl3DShaders.WATER_RIPPLE_VERTEX)}`,
  rpF: `${jsEsc(Gl3DShaders.WATER_RIPPLE_FRAGMENT)}`
};

const DAYS = [$daysJson];
const BEACONS = [$beaconsJson];
const NOW_INFO = $nowJson;

const gl = document.getElementById('gl').getContext('webgl2', { antialias: true, alpha: false, preserveDrawingBuffer: true });
if (!gl) throw new Error('WebGL2 unavailable');

function compile(type, src) {
  const s = gl.createShader(type);
  gl.shaderSource(s, src);
  gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s));
  return s;
}
function link(vs, fs) {
  const p = gl.createProgram();
  gl.attachShader(p, compile(gl.VERTEX_SHADER, vs));
  gl.attachShader(p, compile(gl.FRAGMENT_SHADER, fs));
  gl.linkProgram(p);
  if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
  return p;
}
function uploadMesh(m) {
  const vao = gl.createVertexArray();
  gl.bindVertexArray(vao);
  const vbo = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, vbo);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(m.v), gl.STATIC_DRAW);
  const ibo = gl.createBuffer();
  gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ibo);
  gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, new Uint32Array(m.i), gl.STATIC_DRAW);
  const stride = 11 * 4;
  gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 3, gl.FLOAT, false, stride, 0);
  gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 3, gl.FLOAT, false, stride, 12);
  gl.enableVertexAttribArray(2); gl.vertexAttribPointer(2, 2, gl.FLOAT, false, stride, 24);
  gl.enableVertexAttribArray(3); gl.vertexAttribPointer(3, 3, gl.FLOAT, false, stride, 32);
  gl.bindVertexArray(null);
  return { vao, count: m.i.length };
}
function drawSlot(slot) {
  if (!slot || slot.count <= 0) return;
  gl.bindVertexArray(slot.vao);
  gl.drawElements(gl.TRIANGLES, slot.count, gl.UNSIGNED_INT, 0);
  gl.bindVertexArray(null);
}

const bgProg = link(SHADERS.bgV, SHADERS.bgF);
const shProg = link(SHADERS.shV, SHADERS.shF);
const stProg = link(SHADERS.stV, SHADERS.stF);
const rpProg = link(SHADERS.rpV, SHADERS.rpF);

const slots = {};
for (const k of Object.keys(MESHES)) slots[k] = uploadMesh(MESHES[k]);
const emptyVao = gl.createVertexArray();

// 1024x1024 Shadow Map FBO (identical to Android GL3DTextureSurface.kt!)
const SHADOW_SIZE = 1024;
const shFbo = gl.createFramebuffer();
const shTex = gl.createTexture();
gl.bindTexture(gl.TEXTURE_2D, shTex);
gl.texImage2D(gl.TEXTURE_2D, 0, gl.DEPTH_COMPONENT24, SHADOW_SIZE, SHADOW_SIZE, 0, gl.DEPTH_COMPONENT, gl.UNSIGNED_INT, null);
gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
gl.bindFramebuffer(gl.FRAMEBUFFER, shFbo);
gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.TEXTURE_2D, shTex, 0);
gl.drawBuffers([gl.NONE]);
gl.readBuffer(gl.NONE);
const shadowReady = gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE;
gl.bindFramebuffer(gl.FRAMEBUFFER, null);

// Pass 1: Shadow Depth Map
if (shadowReady) {
  gl.bindFramebuffer(gl.FRAMEBUFFER, shFbo);
  gl.viewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
  gl.enable(gl.DEPTH_TEST);
  gl.depthMask(true);
  gl.disable(gl.BLEND);
  gl.clear(gl.DEPTH_BUFFER_BIT);
  gl.enable(gl.CULL_FACE);
  gl.cullFace(gl.FRONT);
  gl.useProgram(shProg);
  gl.uniformMatrix4fv(gl.getUniformLocation(shProg, 'uLightViewProj'), false, LIGHT_VP);
  drawSlot(slots.terrace);
  drawSlot(slots.ribbon);
  drawSlot(slots.stemCollar);
  drawSlot(slots.archGlass);
  drawSlot(slots.bypassGlass);
  drawSlot(slots.gem);
  drawSlot(slots.nowOrb);
  gl.disable(gl.CULL_FACE);
}

// Pass 2: Main Canvas + Backdrop
gl.bindFramebuffer(gl.FRAMEBUFFER, null);
gl.viewport(0, 0, W, H);
gl.depthMask(true);
gl.clear(gl.DEPTH_BUFFER_BIT);
gl.disable(gl.DEPTH_TEST);
gl.disable(gl.BLEND);
gl.useProgram(bgProg);
gl.uniform1f(gl.getUniformLocation(bgProg, 'uIsDark'), IS_DARK);
gl.bindVertexArray(emptyVao);
gl.drawArrays(gl.TRIANGLES, 0, 3);
gl.bindVertexArray(null);

// Pass 3: Opaque & Semi-Translucent Stage
gl.enable(gl.DEPTH_TEST);
gl.depthFunc(gl.LEQUAL);
gl.enable(gl.BLEND);
gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
gl.useProgram(stProg);
gl.uniformMatrix4fv(gl.getUniformLocation(stProg, 'uViewProj'), false, VIEW_PROJ);
gl.uniformMatrix4fv(gl.getUniformLocation(stProg, 'uLightViewProj'), false, LIGHT_VP);
gl.uniform3f(gl.getUniformLocation(stProg, 'uCameraPos'), CAM_POS[0], CAM_POS[1], CAM_POS[2]);
gl.uniform3f(gl.getUniformLocation(stProg, 'uLightDir'), LIGHT_DIR[0], LIGHT_DIR[1], LIGHT_DIR[2]);
gl.uniform1f(gl.getUniformLocation(stProg, 'uIsDark'), IS_DARK);
gl.uniform1f(gl.getUniformLocation(stProg, 'uTime'), TIME_SEC);
gl.uniform1f(gl.getUniformLocation(stProg, 'uPassAlphaMul'), 1.0);
gl.uniform1f(gl.getUniformLocation(stProg, 'uShadowEnabled'), shadowReady ? 1.0 : 0.0);
if (shadowReady) {
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, shTex);
  gl.uniform1i(gl.getUniformLocation(stProg, 'uShadowMap'), 0);
}
const matLoc = gl.getUniformLocation(stProg, 'uMaterialType');
const passLoc = gl.getUniformLocation(stProg, 'uPassAlphaMul');

gl.depthMask(true);
gl.uniform1i(matLoc, 0); drawSlot(slots.terrace);
gl.uniform1i(matLoc, 1); drawSlot(slots.ribbon);

if (NOW_INFO) {
  gl.depthMask(false);
  gl.useProgram(rpProg);
  gl.uniformMatrix4fv(gl.getUniformLocation(rpProg, 'uViewProj'), false, VIEW_PROJ);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uRipple1Prog'), NOW_INFO.r1p);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uRipple1Alpha'), NOW_INFO.r1a);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uRipple2Prog'), NOW_INFO.r2p);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uRipple2Alpha'), NOW_INFO.r2a);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uImpactFlash'), NOW_INFO.fl);
  gl.uniform1f(gl.getUniformLocation(rpProg, 'uIsDark'), IS_DARK);
  drawSlot(slots.ripple);
  gl.useProgram(stProg);
  gl.depthMask(true);
}

gl.uniform1i(matLoc, 4); drawSlot(slots.stemCollar);
gl.uniform1i(matLoc, 5); drawSlot(slots.gem); drawSlot(slots.nowOrb);

// Pass 4: Two-Pass VisionOS High-Clarity Crystal Arches & Flank Bypass Arcs
gl.depthMask(false);
gl.enable(gl.CULL_FACE);
gl.cullFace(gl.FRONT);
gl.uniform1f(passLoc, 0.56);
gl.uniform1i(matLoc, 3); drawSlot(slots.bypassGlass);
gl.uniform1i(matLoc, 2); drawSlot(slots.archGlass);

gl.cullFace(gl.BACK);
gl.uniform1f(passLoc, 1.0);
gl.uniform1i(matLoc, 3); drawSlot(slots.bypassGlass);
gl.uniform1i(matLoc, 2); drawSlot(slots.archGlass);
gl.disable(gl.CULL_FACE);
gl.depthMask(true);

// Layer 2: Sub-Pixel Locked Native Frameless Typography Overlay + Whisper-Soft Feathered Scrim Halo!
const ctx = document.getElementById('ui').getContext('2d');
const isDark = IS_DARK > 0.5;
for (const d of DAYS) {
  ctx.save();
  ctx.translate(d.x, d.y);
  ctx.rotate(d.ang * Math.PI / 180);
  ctx.font = '500 31px "Microsoft YaHei", sans-serif';
  ctx.fillStyle = isDark ? 'rgba(166,194,226,0.78)' : 'rgba(71,85,105,0.78)';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  if (d.isToday) {
    ctx.beginPath(); ctx.arc(-94, 0, 7, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(86,204,242,0.88)'; ctx.fill();
    ctx.fillStyle = isDark ? 'rgba(196,220,248,0.88)' : 'rgba(51,65,85,0.88)';
  }
  ctx.fillText(d.label, 0, 0);
  ctx.restore();
}
for (const b of BEACONS) {
  ctx.save();
  ctx.globalAlpha = b.alpha;
  ctx.font = '600 30px monospace';
  const cw = ctx.measureText(b.clock).width;
  ctx.font = '600 35px "Microsoft YaHei", sans-serif';
  const tw = ctx.measureText(b.title).width;
  const maxW = Math.max(cw, tw);
  const leftX = b.alignRight ? b.lx - maxW : b.lx;
  const topY = b.ly - 18;
  const cx = leftX + maxW * 0.5, cy = topY + 34;
  const sr = Math.max(maxW * 0.58, 64);
  const grad = ctx.createRadialGradient(cx, cy, 4, cx, cy, sr);
  grad.addColorStop(0, isDark ? 'rgba(10,20,38,0.36)' : 'rgba(220,233,247,0.40)');
  grad.addColorStop(0.5, isDark ? 'rgba(10,20,38,0.14)' : 'rgba(220,233,247,0.16)');
  grad.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = grad;
  ctx.beginPath(); ctx.arc(cx, cy, sr, 0, Math.PI * 2); ctx.fill();

  ctx.shadowColor = isDark ? 'rgba(4,9,20,0.85)' : 'rgba(255,255,255,0.75)';
  ctx.shadowBlur = 8; ctx.shadowOffsetY = 2;
  ctx.textAlign = 'left'; ctx.textBaseline = 'top';
  ctx.font = '600 30px monospace';
  ctx.fillStyle = isDark ? '#B4CBE6' : '#475569';
  ctx.fillText(b.clock, leftX, topY);
  ctx.font = '600 35px "Microsoft YaHei", sans-serif';
  ctx.fillStyle = isDark ? '#F8FAFC' : '#0F172A';
  ctx.fillText(b.title, leftX, topY + 36);
  ctx.restore();
}
if (NOW_INFO) {
  ctx.save();
  ctx.font = '700 31px monospace';
  const tw = ctx.measureText(NOW_INFO.label).width;
  const pw = tw + 54, ph = 58;
  const placeRight = NOW_INFO.gx < W * 0.66;
  const px = Math.max(36, Math.min(W - 108 - pw, placeRight ? NOW_INFO.gx + 58 * NOW_INFO.scale : NOW_INFO.gx - 58 * NOW_INFO.scale - pw));
  const py = NOW_INFO.gy - ph * 0.5 - 12 * NOW_INFO.hNorm;
  ctx.beginPath(); ctx.roundRect(px, py, pw, ph, ph * 0.5);
  ctx.fillStyle = isDark ? 'rgba(20,36,59,0.66)' : 'rgba(255,255,255,0.86)';
  ctx.fill();
  ctx.strokeStyle = isDark ? 'rgba(125,211,252,0.45)' : 'rgba(2,132,199,0.38)';
  ctx.lineWidth = 2.4; ctx.stroke();
  ctx.fillStyle = isDark ? '#F0FBFF' : '#0C4A6E';
  ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
  ctx.fillText(NOW_INFO.label, px + pw * 0.5, py + ph * 0.5);
  ctx.restore();
}
</script>
</body>
</html>
"""
    }
}
