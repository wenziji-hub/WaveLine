package com.waveline.timeline.ui.gl3d

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.util.Log
import android.view.TextureView
import com.waveline.timeline.domain.layout.Gl3DFramePacket
import com.waveline.timeline.domain.layout.Gl3DMeshData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.min

private const val TAG = "WaveLineGl3D"
private const val SHADOW_MAP_SIZE = 1024

/**
 * Reusable OpenGL ES 3.0 VAO + VBO + IBO mesh slot with zero-GC direct ByteBuffer reuse.
 */
private class GlDynamicMeshSlot {
    private var vao = 0
    private var vbo = 0
    private var ibo = 0
    private var vertexCapacityFloats = 0
    private var indexCapacityInts = 0
    private var floatBuf: FloatBuffer? = null
    private var intBuf: IntBuffer? = null
    var indexCount: Int = 0
        private set

    fun init() {
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        vao = vaos[0]
        vbo = bufs[0]
        ibo = bufs[1]

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)

        val stride = Gl3DMeshData.STRIDE_BYTES
        // location 0: aPosition (vec3)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        // location 1: aNormal (vec3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        // location 2: aUv (vec2)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        // location 3: aColor (vec3)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, stride, 8 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun upload(mesh: Gl3DMeshData) {
        indexCount = mesh.indexCount
        if (mesh.vertexCount == 0 || mesh.indexCount == 0) return

        val vLen = mesh.vertices.size
        if (vLen > vertexCapacityFloats || floatBuf == null) {
            val newCap = maxOf(vLen, (vertexCapacityFloats * 3) / 2, 1024)
            vertexCapacityFloats = newCap
            floatBuf = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        }
        val fb = floatBuf!!
        fb.clear()
        fb.put(mesh.vertices, 0, vLen)
        fb.flip()

        val iLen = mesh.indices.size
        if (iLen > indexCapacityInts || intBuf == null) {
            val newCap = maxOf(iLen, (indexCapacityInts * 3) / 2, 2048)
            indexCapacityInts = newCap
            intBuf = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        }
        val ib = intBuf!!
        ib.clear()
        ib.put(mesh.indices, 0, iLen)
        ib.flip()

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vLen * 4, fb, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iLen * 4, ib, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        if (indexCount <= 0 || vao == 0) return
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        if (vbo != 0 || ibo != 0) {
            GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
            vbo = 0; ibo = 0
        }
        floatBuf = null
        intBuf = null
        indexCount = 0
    }
}

/**
 * Native Compose-friendly OpenGL ES 3.0 `TextureView` hosting the VisionOS optical crystal renderer:
 * - Zero SurfaceView hole-punch / modal clipping / navigation flash artifacts!
 * - Hardware 4x MSAA offscreen FBO resolved via `glBlitFramebuffer` (with clean graceful fallback).
 * - Real 1024x1024 PCF soft shadow map + two-pass optical crystal refraction/Fresnel rendering!
 * - Zero-poll lock/condition driven GL thread -> instant response on frame submission, 0% CPU when paused!
 */
class Gl3DCrystalTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: Gl3DRenderThread? = null
    private var latestPacket: Gl3DFramePacket? = null
    private var isHostResumed: Boolean = true

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun submitFrame(packet: Gl3DFramePacket) {
        latestPacket = packet
        renderThread?.submitFrame(packet)
    }

    fun setHostResumed(resumed: Boolean) {
        isHostResumed = resumed
        renderThread?.setPaused(!resumed)
    }

    fun shutdown() {
        renderThread?.requestExitAndWait()
        renderThread = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.requestExitAndWait()
        val thread = Gl3DRenderThread(surface, width, height)
        thread.setPaused(!isHostResumed)
        latestPacket?.let { thread.submitFrame(it) }
        thread.start()
        renderThread = thread
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.notifyResize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        renderThread?.requestExitAndWait()
        renderThread = null
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

private class Gl3DRenderThread(
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int
) : Thread("WaveLine-GLES30") {

    private val lock = ReentrantLock()
    private val wakeCondition = lock.newCondition()

    private var pendingPacket: Gl3DFramePacket? = null
    private var lastRenderedPacket: Gl3DFramePacket? = null
    private var hasNewFrame = false
    private var paused = false
    private var shouldExit = false
    private var surfaceW = initialWidth.coerceAtLeast(1)
    private var surfaceH = initialHeight.coerceAtLeast(1)
    private var sizeChanged = true

    // EGL state
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    // Shader programs
    private var bgProgram = 0
    private var bgIsDarkLoc = -1
    private var emptyVao = 0

    private var shadowProgram = 0
    private var shadowLightVpLoc = -1

    private var stageProgram = 0
    private var stViewProjLoc = -1
    private var stLightVpLoc = -1
    private var stCamPosLoc = -1
    private var stLightDirLoc = -1
    private var stIsDarkLoc = -1
    private var stTimeLoc = -1
    private var stMatTypeLoc = -1
    private var stPassAlphaLoc = -1
    private var stShadowEnabledLoc = -1
    private var stShadowMapLoc = -1

    private var rippleProgram = 0
    private var rpViewProjLoc = -1
    private var rpR1ProgLoc = -1
    private var rpR1AlphaLoc = -1
    private var rpR2ProgLoc = -1
    private var rpR2AlphaLoc = -1
    private var rpFlashLoc = -1
    private var rpIsDarkLoc = -1

    // Framebuffers: 1024x1024 shadow FBO + 4x MSAA offscreen FBO
    private var shadowFbo = 0
    private var shadowDepthTex = 0
    private var shadowReady = false

    private var msaaFbo = 0
    private var msaaColorRbo = 0
    private var msaaDepthRbo = 0
    private var msaaReady = false
    private var msaaW = 0
    private var msaaH = 0

    // Reusable dynamic mesh slots
    private val terraceSlot = GlDynamicMeshSlot()
    private val ribbonSlot = GlDynamicMeshSlot()
    private val stemCollarSlot = GlDynamicMeshSlot()
    private val archGlassSlot = GlDynamicMeshSlot()
    private val bypassGlassSlot = GlDynamicMeshSlot()
    private val gemSlot = GlDynamicMeshSlot()
    private val nowOrbSlot = GlDynamicMeshSlot()
    private val rippleSlot = GlDynamicMeshSlot()

    fun submitFrame(packet: Gl3DFramePacket) {
        lock.withLock {
            pendingPacket = packet
            hasNewFrame = true
            wakeCondition.signal()
        }
    }

    fun notifyResize(w: Int, h: Int) {
        lock.withLock {
            surfaceW = w.coerceAtLeast(1)
            surfaceH = h.coerceAtLeast(1)
            sizeChanged = true
            hasNewFrame = true
            wakeCondition.signal()
        }
    }

    fun setPaused(isPaused: Boolean) {
        lock.withLock {
            paused = isPaused
            if (!isPaused) {
                hasNewFrame = true
                wakeCondition.signal()
            }
        }
    }

    fun requestExitAndWait() {
        lock.withLock {
            shouldExit = true
            wakeCondition.signal()
        }
        try {
            join(1500L)
        } catch (_: InterruptedException) {
            currentThread().interrupt()
        }
    }

    override fun run() {
        if (!initEgl()) {
            Log.e(TAG, "Failed to initialize EGL14 / OpenGL ES 3.0")
            return
        }
        try {
            if (!initGlResources()) {
                Log.e(TAG, "Failed to compile OpenGL ES 3.0 shaders")
                return
            }
            while (true) {
                var packetToDraw: Gl3DFramePacket? = null
                var needResize = false
                var curW = 1
                var curH = 1

                lock.withLock {
                    while (!shouldExit && (paused || !hasNewFrame || (pendingPacket == null && lastRenderedPacket == null))) {
                        try {
                            wakeCondition.await()
                        } catch (_: InterruptedException) {
                            shouldExit = true
                            break
                        }
                    }
                    if (shouldExit) return
                    packetToDraw = pendingPacket ?: lastRenderedPacket
                    pendingPacket = null
                    hasNewFrame = false
                    needResize = sizeChanged
                    sizeChanged = false
                    curW = surfaceW
                    curH = surfaceH
                }

                if (needResize) {
                    rebuildMsaaFbo(curW, curH)
                }
                val pkt = packetToDraw
                if (pkt != null) {
                    lastRenderedPacket = pkt
                    renderPacket(pkt, curW, curH)
                    EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected GL3D render loop error", t)
        } finally {
            releaseGlResources()
            releaseEgl()
        }
    }

    private fun initEgl(): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, 0x00000040, // EGL_OPENGL_ES3_BIT_KHR
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 24,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        var ok = EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        if (!ok || numConfigs[0] <= 0) {
            // Fallback to 16-bit depth + ES2 bit if device reports ES3 via ES2 flag
            val fallbackAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_NONE
            )
            ok = EGL14.eglChooseConfig(eglDisplay, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0)
            if (!ok || numConfigs[0] <= 0) return false
        }
        val chosenConfig = configs[0] ?: return false

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, chosenConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false

        val surfAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, chosenConfig, surfaceTexture, surfAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false

        return EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error ($type): ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun linkProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return 0
        }
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
            GLES30.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun initGlResources(): Boolean {
        bgProgram = linkProgram(Gl3DShaders.BACKGROUND_VERTEX, Gl3DShaders.BACKGROUND_FRAGMENT)
        shadowProgram = linkProgram(Gl3DShaders.SHADOW_VERTEX, Gl3DShaders.SHADOW_FRAGMENT)
        stageProgram = linkProgram(Gl3DShaders.CRYSTAL_STAGE_VERTEX, Gl3DShaders.CRYSTAL_STAGE_FRAGMENT)
        rippleProgram = linkProgram(Gl3DShaders.WATER_RIPPLE_VERTEX, Gl3DShaders.WATER_RIPPLE_FRAGMENT)
        if (bgProgram == 0 || shadowProgram == 0 || stageProgram == 0 || rippleProgram == 0) return false

        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        emptyVao = vaos[0]

        bgIsDarkLoc = GLES30.glGetUniformLocation(bgProgram, "uIsDark")
        shadowLightVpLoc = GLES30.glGetUniformLocation(shadowProgram, "uLightViewProj")

        stViewProjLoc = GLES30.glGetUniformLocation(stageProgram, "uViewProj")
        stLightVpLoc = GLES30.glGetUniformLocation(stageProgram, "uLightViewProj")
        stCamPosLoc = GLES30.glGetUniformLocation(stageProgram, "uCameraPos")
        stLightDirLoc = GLES30.glGetUniformLocation(stageProgram, "uLightDir")
        stIsDarkLoc = GLES30.glGetUniformLocation(stageProgram, "uIsDark")
        stTimeLoc = GLES30.glGetUniformLocation(stageProgram, "uTime")
        stMatTypeLoc = GLES30.glGetUniformLocation(stageProgram, "uMaterialType")
        stPassAlphaLoc = GLES30.glGetUniformLocation(stageProgram, "uPassAlphaMul")
        stShadowEnabledLoc = GLES30.glGetUniformLocation(stageProgram, "uShadowEnabled")
        stShadowMapLoc = GLES30.glGetUniformLocation(stageProgram, "uShadowMap")

        rpViewProjLoc = GLES30.glGetUniformLocation(rippleProgram, "uViewProj")
        rpR1ProgLoc = GLES30.glGetUniformLocation(rippleProgram, "uRipple1Prog")
        rpR1AlphaLoc = GLES30.glGetUniformLocation(rippleProgram, "uRipple1Alpha")
        rpR2ProgLoc = GLES30.glGetUniformLocation(rippleProgram, "uRipple2Prog")
        rpR2AlphaLoc = GLES30.glGetUniformLocation(rippleProgram, "uRipple2Alpha")
        rpFlashLoc = GLES30.glGetUniformLocation(rippleProgram, "uImpactFlash")
        rpIsDarkLoc = GLES30.glGetUniformLocation(rippleProgram, "uIsDark")

        terraceSlot.init()
        ribbonSlot.init()
        stemCollarSlot.init()
        archGlassSlot.init()
        bypassGlassSlot.init()
        gemSlot.init()
        nowOrbSlot.init()
        rippleSlot.init()

        initShadowMapFbo()
        return true
    }

    private fun initShadowMapFbo() {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        shadowFbo = fbos[0]
        shadowDepthTex = texs[0]

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24,
            SHADOW_MAP_SIZE, SHADOW_MAP_SIZE, 0,
            GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
            GLES30.GL_TEXTURE_2D, shadowDepthTex, 0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        shadowReady = (status == GLES30.GL_FRAMEBUFFER_COMPLETE)
        if (!shadowReady) {
            Log.w(TAG, "Shadow FBO incomplete (status=$status); continuing cleanly without shadow map.")
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun releaseMsaaFbo() {
        if (msaaFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(msaaFbo), 0)
            msaaFbo = 0
        }
        if (msaaColorRbo != 0 || msaaDepthRbo != 0) {
            GLES30.glDeleteRenderbuffers(2, intArrayOf(msaaColorRbo, msaaDepthRbo), 0)
            msaaColorRbo = 0; msaaDepthRbo = 0
        }
        msaaReady = false
    }

    private fun rebuildMsaaFbo(w: Int, h: Int) {
        if (msaaReady && msaaW == w && msaaH == h) return
        releaseMsaaFbo()
        val maxSamplesArr = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, maxSamplesArr, 0)
        val samples = min(4, maxSamplesArr[0])
        if (samples < 2) {
            msaaReady = false
            return
        }
        val fbos = IntArray(1)
        val rbos = IntArray(2)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenRenderbuffers(2, rbos, 0)
        msaaFbo = fbos[0]
        msaaColorRbo = rbos[0]
        msaaDepthRbo = rbos[1]

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaColorRbo)
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_RGBA8, w, h)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaDepthRbo)
        GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_DEPTH_COMPONENT24, w, h)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFbo)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, msaaColorRbo)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, msaaDepthRbo)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status == GLES30.GL_FRAMEBUFFER_COMPLETE) {
            msaaReady = true
            msaaW = w
            msaaH = h
        } else {
            Log.w(TAG, "MSAA FBO incomplete (status=$status); falling back to default framebuffer.")
            releaseMsaaFbo()
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun renderPacket(pkt: Gl3DFramePacket, w: Int, h: Int) {
        terraceSlot.upload(pkt.terraceMesh)
        ribbonSlot.upload(pkt.ribbonMesh)
        stemCollarSlot.upload(pkt.stemCollarMesh)
        archGlassSlot.upload(pkt.archGlassMesh)
        bypassGlassSlot.upload(pkt.bypassGlassMesh)
        gemSlot.upload(pkt.gemMesh)
        nowOrbSlot.upload(pkt.nowOrbMesh)
        rippleSlot.upload(pkt.rippleQuadMesh)

        val m = pkt.matrices
        val isDarkF = if (pkt.isDark) 1f else 0f

        // 1. 1024x1024 Real Soft Shadow Map Depth Pass
        if (shadowReady) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
            GLES30.glViewport(0, 0, SHADOW_MAP_SIZE, SHADOW_MAP_SIZE)
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glCullFace(GLES30.GL_FRONT)

            GLES30.glUseProgram(shadowProgram)
            GLES30.glUniformMatrix4fv(shadowLightVpLoc, 1, false, m.lightViewProjMatrix, 0)
            terraceSlot.draw()
            ribbonSlot.draw()
            stemCollarSlot.draw()
            archGlassSlot.draw()
            bypassGlassSlot.draw()
            gemSlot.draw()
            nowOrbSlot.draw()
            GLES30.glDisable(GLES30.GL_CULL_FACE)
        }

        // 2. Main Render Target (4x MSAA FBO or default framebuffer 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (msaaReady) msaaFbo else 0)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)

        // 2a. Fullscreen VisionOS atmospheric sky gradient (no depth write)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(bgProgram)
        GLES30.glUniform1f(bgIsDarkLoc, isDarkF)
        GLES30.glBindVertexArray(emptyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)

        // 3. Opaque & Semi-Translucent Depth-Writing Stage Elements
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        GLES30.glUseProgram(stageProgram)
        GLES30.glUniformMatrix4fv(stViewProjLoc, 1, false, m.viewProjMatrix, 0)
        GLES30.glUniformMatrix4fv(stLightVpLoc, 1, false, m.lightViewProjMatrix, 0)
        GLES30.glUniform3f(stCamPosLoc, m.eyeX, m.eyeY, m.eyeZ)
        GLES30.glUniform3f(stLightDirLoc, m.lightDirX, m.lightDirY, m.lightDirZ)
        GLES30.glUniform1f(stIsDarkLoc, isDarkF)
        GLES30.glUniform1f(stTimeLoc, pkt.timeSec)
        GLES30.glUniform1f(stPassAlphaLoc, 1f)
        GLES30.glUniform1f(stShadowEnabledLoc, if (shadowReady) 1f else 0f)
        if (shadowReady) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowDepthTex)
            GLES30.glUniform1i(stShadowMapLoc, 0)
        }

        // 3a. Beveled Crystal Day Terrace Slabs
        GLES30.glDepthMask(true)
        GLES30.glUniform1i(stMatTypeLoc, 0)
        terraceSlot.draw()

        // 3b. Translucent Liquid-Crystal Time-River
        GLES30.glUniform1i(stMatTypeLoc, 1)
        ribbonSlot.draw()

        // 3c. Real GPU Animated Water Ripples on top of the crystal river
        pkt.projectedNow?.let { nowInfo ->
            GLES30.glDepthMask(false)
            GLES30.glUseProgram(rippleProgram)
            GLES30.glUniformMatrix4fv(rpViewProjLoc, 1, false, m.viewProjMatrix, 0)
            GLES30.glUniform1f(rpR1ProgLoc, nowInfo.bounce.ripple1Progress)
            GLES30.glUniform1f(rpR1AlphaLoc, nowInfo.bounce.ripple1Alpha)
            GLES30.glUniform1f(rpR2ProgLoc, nowInfo.bounce.ripple2Progress)
            GLES30.glUniform1f(rpR2AlphaLoc, nowInfo.bounce.ripple2Alpha)
            GLES30.glUniform1f(rpFlashLoc, nowInfo.bounce.impactFlashAlpha)
            GLES30.glUniform1f(rpIsDarkLoc, isDarkF)
            rippleSlot.draw()
            GLES30.glUseProgram(stageProgram)
            GLES30.glDepthMask(true)
        }

        // 3d. Brushed Platinum-Crystal Stems & Turned Pier Socket Collars
        GLES30.glUniform1i(stMatTypeLoc, 4)
        stemCollarSlot.draw()

        // 3e. Sculpted 3D Crystal Pearls, Sharp Faceted Ruby Diamonds & Bouncing Aqua Droplet
        GLES30.glUniform1i(stMatTypeLoc, 5)
        gemSlot.draw()
        nowOrbSlot.draw()

        // 4. HERO Two-Pass VisionOS High-Clarity Optical Crystal Arches & Smooth Flank Bypass Arcs!
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        // Sub-pass 4a: Far inner glass walls (back-faces)
        GLES30.glCullFace(GLES30.GL_FRONT)
        GLES30.glUniform1f(stPassAlphaLoc, 0.56f)
        GLES30.glUniform1i(stMatTypeLoc, 3)
        bypassGlassSlot.draw()
        GLES30.glUniform1i(stMatTypeLoc, 2)
        archGlassSlot.draw()

        // Sub-pass 4b: Near outer glass walls (front-faces with razor-crisp Fresnel & studio reflections!)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glUniform1f(stPassAlphaLoc, 1.0f)
        GLES30.glUniform1i(stMatTypeLoc, 3)
        bypassGlassSlot.draw()
        GLES30.glUniform1i(stMatTypeLoc, 2)
        archGlassSlot.draw()

        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)

        // 5. Resolve 4x MSAA Offscreen FBO -> TextureView Display Surface
        if (msaaReady) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msaaFbo)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
            GLES30.glBlitFramebuffer(
                0, 0, w, h,
                0, 0, w, h,
                GLES30.GL_COLOR_BUFFER_BIT,
                GLES30.GL_NEAREST
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        }
    }

    private fun releaseGlResources() {
        terraceSlot.release()
        ribbonSlot.release()
        stemCollarSlot.release()
        archGlassSlot.release()
        bypassGlassSlot.release()
        gemSlot.release()
        nowOrbSlot.release()
        rippleSlot.release()
        releaseMsaaFbo()
        if (shadowFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(shadowFbo), 0)
            shadowFbo = 0
        }
        if (shadowDepthTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(shadowDepthTex), 0)
            shadowDepthTex = 0
        }
        if (emptyVao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(emptyVao), 0)
            emptyVao = 0
        }
        if (bgProgram != 0) { GLES30.glDeleteProgram(bgProgram); bgProgram = 0 }
        if (shadowProgram != 0) { GLES30.glDeleteProgram(shadowProgram); shadowProgram = 0 }
        if (stageProgram != 0) { GLES30.glDeleteProgram(stageProgram); stageProgram = 0 }
        if (rippleProgram != 0) { GLES30.glDeleteProgram(rippleProgram); rippleProgram = 0 }
    }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }
}
