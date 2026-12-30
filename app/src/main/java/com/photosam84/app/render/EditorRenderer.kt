package com.photosam84.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.FilterType
import com.photosam84.app.domain.model.Layer
import com.photosam84.app.domain.model.LayerKind
import com.photosam84.app.domain.model.LayerTransform
import com.photosam84.app.domain.model.PaintTarget
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.domain.model.isPaintTool
import com.photosam84.app.editor.EditorSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Random
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * GPU compositor + brush engine (OpenGL ES 3.0).
 * Layers live in GPU textures. Strokes are rendered directly into the active layer texture
 * with a stamp shader; the final image is composited with ping-pong framebuffers so that
 * all Photoshop-style blend modes can be evaluated in a fragment shader.
 */
class EditorRenderer(private val session: EditorSession) : GLSurfaceView.Renderer {

    val view = ViewState()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var glView: GLSurfaceView? = null

    // Programs and locations
    private var blendProg = 0
    private var stampProg = 0
    private var finalProg = 0
    private var checkerProg = 0
    private val locs = HashMap<String, Int>()

    private var quadVao = 0
    private var quadVbo = 0

    private class GpuLayer(val tex: Int, val w: Int, val h: Int) {
        var uploadedBitmapVersion = -1
        var maskTex = 0
        var uploadedMaskVersion = -1
        var maskW = 0
        var maskH = 0
    }

    private val layerGpu = HashMap<String, GpuLayer>()
    private val compFbo = IntArray(2)
    private val compTex = IntArray(2)
    private var compW = 0
    private var compH = 0

    private val expFbo = IntArray(2)
    private val expTex = IntArray(2)
    private var expW = 0
    private var expH = 0
    private var expAllocated = false

    private var layerFbo = 0

    private var scratchTex = 0
    private var scratchFbo = 0
    private var scratchW = 0
    private var scratchH = 0

    private var dummyTex = 0
    private var selTex = 0
    private var selVersion = -1
    private var selW = 0
    private var selH = 0

    private var lastPreviewFbo = 0
    private var lastPreviewW = 0
    private var lastPreviewH = 0

    private var glReady = false
    private var rnd = Random(System.nanoTime())

    // ------------------------------------------------------------------ Stroke state

    private class StrokeState(
        val layerId: String,
        val maskTarget: Boolean,
        val mode: Int,
        val size: Float,
        val hardness: Float,
        val opacity: Float,
        val flow: Float,
        val spacing: Float,
        val jitter: Float,
        val stabilizer: Float,
        val pressureSize: Boolean,
        val pressureOpacity: Boolean,
        val aspect: Float,
        val angle: Float,
        val grain: Float,
        val colorArgb: Int,
        val targetTex: Int,
        var startX: Float,
        var startY: Float
    ) {
        var sx = startX
        var sy = startY
        var lastStampX = startX
        var lastStampY = startY
        var prevStampX = startX
        var prevStampY = startY
        var started = false
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var lastMoveX = startX
        var lastMoveY = startY
    }

    private var stroke: StrokeState? = null

    fun attach(view: GLSurfaceView) { glView = view }

    fun requestRender() { glView?.requestRender() }

    private fun queue(block: () -> Unit) { glView?.queueEvent(block) }

    fun fit(docW: Int, docH: Int) {
        view.reset(docW, docH)
        requestRender()
    }

    // ------------------------------------------------------------------ GL setup

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        layerGpu.clear()
        selTex = 0; selVersion = -1
        compFbo.fill(0); compTex.fill(0); compW = 0; compH = 0
        expFbo.fill(0); expTex.fill(0); expAllocated = false
        scratchTex = 0; scratchFbo = 0
        layerFbo = 0
        stroke = null

        blendProg = link(Shaders.FULLSCREEN_VERT, Shaders.BLEND_FRAG)
        stampProg = link(Shaders.STAMP_VERT, Shaders.STAMP_FRAG)
        finalProg = link(Shaders.FULLSCREEN_VERT, Shaders.FINAL_FRAG)
        checkerProg = link(Shaders.FULLSCREEN_VERT, Shaders.CHECKER_FRAG)

        val arr = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val vao = IntArray(1); GLES30.glGenVertexArrays(1, vao, 0); quadVao = vao[0]
        val vbo = IntArray(1); GLES30.glGenBuffers(1, vbo, 0); quadVbo = vbo[0]
        GLES30.glBindVertexArray(quadVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo)
        val fb = ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(arr).position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, arr.size * 4, fb, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindVertexArray(0)

        dummyTex = createTexture()
        val one = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        one.eraseColor(0)
        uploadTexture(dummyTex, one)
        one.recycle()

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        glReady = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        view.viewW = width
        view.viewH = height
        GLES30.glViewport(0, 0, width, height)
        val doc = session.doc
        if (!view.fitted && doc != null) {
            view.fit(doc.width, doc.height)
            mainHandler.post { session.onViewChanged?.invoke(view.scale, view.rotationDeg) }
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!glReady) return
        val doc = session.doc
        val w = view.viewW
        val h = view.viewH
        if (doc == null || w <= 1 || h <= 1) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, max(1, w), max(1, h))
            GLES30.glClearColor(0.07f, 0.09f, 0.10f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        ensureComposite(w, h)
        val layers: List<Layer>
        synchronized(session.lock) { layers = doc.layers.toList() }
        val cur = renderComposite(compFbo, compTex, w, h, layers, doc, checker = true, export = false)
        drawFinalToScreen(compTex[cur], w, h)
        lastPreviewFbo = compFbo[cur]
        lastPreviewW = w
        lastPreviewH = h
    }

    private fun drawFinalToScreen(tex: Int, w: Int, h: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(finalProg)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glUniform1i(loc(finalProg, "uTex"), 0)
        drawQuad()
    }

    private fun ensureComposite(w: Int, h: Int) {
        if (compW == w && compH == h && compFbo[0] != 0) return
        deleteFbos(compFbo, compTex)
        for (i in 0..1) {
            val ids = createFboTexture(w, h)
            compFbo[i] = ids.first
            compTex[i] = ids.second
        }
        compW = w; compH = h
    }

    private fun ensureExport(w: Int, h: Int) {
        if (expAllocated && expW == w && expH == h) return
        deleteFbos(expFbo, expTex)
        for (i in 0..1) {
            val ids = createFboTexture(w, h)
            expFbo[i] = ids.first
            expTex[i] = ids.second
        }
        expW = w; expH = h; expAllocated = true
    }

    private fun freeExport() {
        if (!expAllocated) return
        deleteFbos(expFbo, expTex)
        expAllocated = false
    }

    private fun deleteFbos(fbos: IntArray, texs: IntArray) {
        for (i in fbos.indices) {
            if (fbos[i] != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbos[i]), 0)
            if (texs[i] != 0) GLES30.glDeleteTextures(1, intArrayOf(texs[i]), 0)
            fbos[i] = 0; texs[i] = 0
        }
    }

    private fun createFboTexture(w: Int, h: Int): Pair<Int, Int> {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val tex = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        val fboIds = IntArray(1)
        GLES30.glGenFramebuffers(1, fboIds, 0)
        val fbo = fboIds[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        return fbo to tex
    }

    // ------------------------------------------------------------------ Compositing

    private fun encodeBlend(mode: Int): Int = mode

    private fun renderComposite(
        fbos: IntArray, texs: IntArray, w: Int, h: Int, layers: List<Layer>, doc: Document,
        checker: Boolean, export: Boolean
    ): Int {
        var cur = 0
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
        GLES30.glViewport(0, 0, w, h)
        GLES30.glDisable(GLES30.GL_BLEND)
        if (checker) {
            GLES30.glUseProgram(checkerProg)
            drawQuad()
        } else {
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }

        ensureSelectionTexture(doc)

        // View parameters
        val offX: Float; val offY: Float; val sc: Float; val cosR: Float; val sinR: Float
        if (export) {
            offX = w / 2f; offY = h / 2f
            sc = w.toFloat() / doc.width
            cosR = 1f; sinR = 0f
        } else {
            offX = view.offsetX; offY = view.offsetY
            sc = view.scale
            val r = Math.toRadians(view.rotationDeg.toDouble())
            cosR = cos(r).toFloat(); sinR = sin(r).toFloat()
        }

        var clipGpu: GpuLayer? = null
        for (layer in layers) {
            if (layer.kind == LayerKind.GROUP) continue
            if (!layer.visible || layer.opacity <= 0.001f) continue
            val bmp = layer.bitmap ?: continue
            val gpu = ensureLayerGpu(layer, bmp, doc.width, doc.height) ?: continue
            if (!layer.clipped) clipGpu = gpu
            val next = 1 - cur
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[next])
            GLES30.glViewport(0, 0, w, h)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(blendProg)

            bindTex(0, texs[cur])
            bindTex(1, gpu.tex)
            val hasMask = layer.mask != null && gpu.maskTex != 0 && layer.maskEnabled
            bindTex(2, if (hasMask) gpu.maskTex else gpu.tex)
            val clip = if (layer.clipped) clipGpu else null
            bindTex(3, clip?.tex ?: gpu.tex)
            val hasSel = session.selection != null && selTex != 0
            bindTex(4, if (hasSel) selTex else gpu.tex)

            GLES30.glUniform1i(loc(blendProg, "uPrev"), 0)
            GLES30.glUniform1i(loc(blendProg, "uLayer"), 1)
            GLES30.glUniform1i(loc(blendProg, "uMask"), 2)
            GLES30.glUniform1i(loc(blendProg, "uClip"), 3)
            GLES30.glUniform1i(loc(blendProg, "uSel"), 4)
            GLES30.glUniform2f(loc(blendProg, "uViewport"), w.toFloat(), h.toFloat())
            GLES30.glUniform2f(loc(blendProg, "uDocSize"), doc.width.toFloat(), doc.height.toFloat())
            GLES30.glUniform2f(loc(blendProg, "uCenter"), doc.width / 2f, doc.height / 2f)
            GLES30.glUniform2f(loc(blendProg, "uOffset"), offX, offY)
            GLES30.glUniform1f(loc(blendProg, "uCos"), cosR)
            GLES30.glUniform1f(loc(blendProg, "uSin"), sinR)
            GLES30.glUniform1f(loc(blendProg, "uScale"), sc)
            GLES30.glUniform1f(loc(blendProg, "uOpacity"), if (layer.kind == LayerKind.GROUP) 1f else layer.opacity)
            GLES30.glUniform1i(loc(blendProg, "uBlend"), blendModeIndex(layer.blendMode.ordinal))
            GLES30.glUniform1i(loc(blendProg, "uUseMask"), if (hasMask) 1 else 0)
            GLES30.glUniform1i(loc(blendProg, "uUseClip"), if (clip != null) 1 else 0)
            GLES30.glUniform1i(loc(blendProg, "uUseSel"), if (hasSel) 1 else 0)
            GLES30.glUniform1i(loc(blendProg, "uHasLayer"), 1)

            val inv = layerInverseMatrix(layer.transform, doc.width / 2f, doc.height / 2f)
            GLES30.glUniformMatrix3fv(loc(blendProg, "uLayerInv"), 1, false, inv, 0)

            setFilterUniforms(layer)

            drawQuad()
            cur = next
        }
        return cur
    }

    private fun blendModeIndex(ordinal: Int): Int = ordinal // enum order matches shader codes 0..16

    private fun setFilterUniforms(layer: Layer) {
        var bright = 0f; var contrast = 0f; var exposure = 0f; var gamma = 1f
        var saturation = 0f; var hue = 0f; var temp = 0f; var tint = 0f
        var cr = 0f; var cg = 0f; var cb = 0f
        var vignette = 0f; var vigSoft = 0.5f; var grain = 0f; var blur = 0f; var sharpen = 0f
        var pixelate = 0f; var posterize = 0f; var invert = 0f
        var gray = 0f; var sepia = 0f; var duo = 0f
        var duoDark = floatArrayOf(0.07f, 0.17f, 0.53f); var duoLight = floatArrayOf(0.96f, 0.87f, 0.43f)
        var glow = 0f; var chroma = 0f; var halftone = 0f; var glitch = 0f; var comic = 0f
        var any = false
        if (layer.effectsEnabled) {
            for (f in layer.smartFilters) {
                if (!f.enabled) continue
                any = true
                val a = f.value("amount")
                when (f.type) {
                    FilterType.BRIGHTNESS -> bright += a / 100f * 0.55f
                    FilterType.CONTRAST -> contrast += a / 100f * 0.9f
                    FilterType.EXPOSURE -> exposure += a
                    FilterType.GAMMA -> gamma *= a
                    FilterType.SATURATION -> saturation += a / 100f
                    FilterType.HUE -> hue += a
                    FilterType.TEMPERATURE -> temp += a / 100f
                    FilterType.TINT -> tint += a / 100f
                    FilterType.COLOR_BALANCE -> { cr += f.value("red") / 100f * 0.35f; cg += f.value("green") / 100f * 0.35f; cb += f.value("blue") / 100f * 0.35f }
                    FilterType.VIGNETTE -> { vignette += a / 100f * 0.9f; vigSoft = (f.value("softness") / 100f).coerceIn(0.05f, 1f) * 0.9f + 0.05f }
                    FilterType.GRAIN -> grain += a / 100f * 0.35f
                    FilterType.BLUR -> blur += a
                    FilterType.SHARPEN -> sharpen += a / 100f * 1.3f
                    FilterType.PIXELATE -> pixelate = max(pixelate, a)
                    FilterType.POSTERIZE -> posterize = if (posterize == 0f) a else (posterize + a) / 2f
                    FilterType.INVERT -> invert = (invert + a / 100f).coerceAtMost(1f)
                    FilterType.GRAYSCALE -> gray = max(gray, a / 100f)
                    FilterType.SEPIA -> sepia = max(sepia, a / 100f)
                    FilterType.DUOTONE -> {
                        duo = max(duo, a / 100f)
                        duoDark = hsvToRgb(f.value("dark"), 0.78f, 0.30f)
                        duoLight = hsvToRgb(f.value("light"), 0.55f, 0.96f)
                    }
                    FilterType.GLOW -> glow = (glow + a / 100f).coerceAtMost(1.5f)
                    FilterType.CHROMATIC -> chroma = max(chroma, a)
                    FilterType.HALFTONE -> halftone = max(halftone, a)
                    FilterType.GLITCH -> glitch = max(glitch, a / 100f)
                    FilterType.COMIC -> comic = max(comic, a / 100f)
                }
            }
        }
        GLES30.glUniform1f(loc(blendProg, "uUseFilters"), if (any) 1f else 0f)
        GLES30.glUniform1f(loc(blendProg, "uBright"), bright)
        GLES30.glUniform1f(loc(blendProg, "uContrast"), contrast)
        GLES30.glUniform1f(loc(blendProg, "uExposure"), exposure.coerceIn(-4f, 4f))
        GLES30.glUniform1f(loc(blendProg, "uGamma"), gamma.coerceIn(0.05f, 8f))
        GLES30.glUniform1f(loc(blendProg, "uSaturation"), saturation.coerceIn(-1f, 2f))
        GLES30.glUniform1f(loc(blendProg, "uHue"), hue)
        GLES30.glUniform1f(loc(blendProg, "uTemp"), temp.coerceIn(-1.5f, 1.5f))
        GLES30.glUniform1f(loc(blendProg, "uTint"), tint.coerceIn(-1.5f, 1.5f))
        GLES30.glUniform3f(loc(blendProg, "uColorBal"), cr, cg, cb)
        GLES30.glUniform1f(loc(blendProg, "uVignette"), vignette.coerceIn(0f, 1f))
        GLES30.glUniform1f(loc(blendProg, "uVigSoft"), vigSoft)
        GLES30.glUniform1f(loc(blendProg, "uGrain"), grain)
        GLES30.glUniform1f(loc(blendProg, "uBlur"), blur)
        GLES30.glUniform1f(loc(blendProg, "uSharpen"), sharpen)
        GLES30.glUniform1f(loc(blendProg, "uPixelate"), pixelate)
        GLES30.glUniform1f(loc(blendProg, "uPosterize"), posterize)
        GLES30.glUniform1f(loc(blendProg, "uInvert"), invert)
        GLES30.glUniform1f(loc(blendProg, "uGray"), gray.coerceIn(0f, 1f))
        GLES30.glUniform1f(loc(blendProg, "uSepia"), sepia.coerceIn(0f, 1f))
        GLES30.glUniform1f(loc(blendProg, "uDuo"), duo.coerceIn(0f, 1f))
        GLES30.glUniform3f(loc(blendProg, "uDuoDark"), duoDark[0], duoDark[1], duoDark[2])
        GLES30.glUniform3f(loc(blendProg, "uDuoLight"), duoLight[0], duoLight[1], duoLight[2])
        GLES30.glUniform1f(loc(blendProg, "uGlow"), glow.coerceIn(0f, 1.5f))
        GLES30.glUniform1f(loc(blendProg, "uChroma"), chroma.coerceIn(0f, 30f))
        GLES30.glUniform1f(loc(blendProg, "uHalftone"), halftone)
        GLES30.glUniform1f(loc(blendProg, "uGlitch"), glitch.coerceIn(0f, 1f))
        GLES30.glUniform1f(loc(blendProg, "uComic"), comic.coerceIn(0f, 1f))
    }

    private fun hsvToRgb(hDeg: Float, s: Float, v: Float): FloatArray {
        val h = ((hDeg % 360f) + 360f) % 360f / 60f
        val c = v * s
        val x = c * (1f - kotlin.math.abs(h % 2f - 1f))
        val m = v - c
        val (r, g, b) = when (h.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return floatArrayOf(r + m, g + m, b + m)
    }

    private fun layerInverseMatrix(t: LayerTransform, cx: Float, cy: Float): FloatArray {
        if (t.isIdentity) return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val sx = 1f / (t.scaleX * (if (t.flipH) -1f else 1f))
        val sy = 1f / (t.scaleY * (if (t.flipV) -1f else 1f))
        val r = Math.toRadians(-t.rotation.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        val a = c * sx; val b = -s * sx; val e = s * sy; val f = c * sy
        val tx = -(cx + t.tx); val ty = -(cy + t.ty)
        val cc = a * tx + b * ty + cx
        val ff = e * tx + f * ty + cy
        return floatArrayOf(a, e, 0f, b, f, 0f, cc, ff, 1f)
    }

    private fun bindTex(unit: Int, tex: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
    }

    private fun ensureLayerGpu(layer: Layer, bmp: Bitmap, docW: Int, docH: Int): GpuLayer? {
        var gpu = layerGpu[layer.id]
        if (gpu == null || gpu.w != docW || gpu.h != docH) {
            gpu?.let {
                GLES30.glDeleteTextures(1, intArrayOf(it.tex), 0)
                if (it.maskTex != 0) GLES30.glDeleteTextures(1, intArrayOf(it.maskTex), 0)
            }
            val tex = createTexture()
            gpu = GpuLayer(tex, docW, docH)
            layerGpu[layer.id] = gpu
        }
        if (gpu.uploadedBitmapVersion != layer.bitmapVersion) {
            uploadTexture(gpu.tex, bmp)
            gpu.uploadedBitmapVersion = layer.bitmapVersion
        }
        val mask = layer.mask
        if (mask != null && (gpu.maskTex == 0 || gpu.uploadedMaskVersion != layer.maskVersion)) {
            if (gpu.maskTex == 0) gpu.maskTex = createTexture()
            uploadTexture(gpu.maskTex, mask)
            gpu.uploadedMaskVersion = layer.maskVersion
            gpu.maskW = mask.width; gpu.maskH = mask.height
        }
        return gpu
    }

    private fun createTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val tex = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return tex
    }

    private fun uploadTexture(tex: Int, bitmap: Bitmap) {
        val b = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0)
        if (b !== bitmap) b.recycle()
    }

    private fun ensureSelectionTexture(doc: Document) {
        val sel = session.selection
        if (sel == null) return
        if (selTex == 0) selTex = createTexture()
        if (selVersion != session.selectionVersion || selW != sel.width || selH != sel.height) {
            uploadTexture(selTex, sel)
            selVersion = session.selectionVersion
            selW = sel.width; selH = sel.height
        }
    }

    // ------------------------------------------------------------------ GL program helpers

    private fun compile(type: Int, src: String): Int {
        val sh = GLES30.glCreateShader(type)
        GLES30.glShaderSource(sh, src)
        GLES30.glCompileShader(sh)
        val status = IntArray(1)
        GLES30.glGetShaderiv(sh, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(sh)
            GLES30.glDeleteShader(sh)
            throw RuntimeException("Shader compile failed: $log")
        }
        return sh
    }

    private fun link(vsSrc: String, fsSrc: String): Int {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs)
        GLES30.glAttachShader(p, fs)
        GLES30.glLinkProgram(p)
        val status = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(p)
            GLES30.glDeleteProgram(p)
            throw RuntimeException("Program link failed: $log")
        }
        return p
    }

    private fun loc(prog: Int, name: String): Int {
        val key = "$prog:$name"
        return locs.getOrPut(key) { GLES30.glGetUniformLocation(prog, name) }
    }

    private fun drawQuad() {
        GLES30.glBindVertexArray(quadVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
    }

    // ------------------------------------------------------------------ Brush engine

    fun strokeBegin(docX: Float, docY: Float, pressure: Float, isStylus: Boolean) {
        if (!glReady) return
        val doc = session.doc ?: return
        val layer = doc.activeLayer() ?: return
        val tool = session.tool
        if (!tool.isPaintTool()) return
        val brush = session.brush
        val maskTarget = brush.paintTarget == PaintTarget.MASK && layer.mask != null &&
            (tool == Tool.BRUSH || tool == Tool.ERASER)
        var gpu = ensureLayerGpu(layer, layer.bitmap ?: return, doc.width, doc.height) ?: return
        if (layer.bitmap == null) return

        val mode = when (tool) {
            Tool.ERASER -> 1
            Tool.CLONE, Tool.HEAL, Tool.SMUDGE -> 3
            else -> 0
        }
        val targetTex = if (maskTarget) {
            if (gpu.maskTex == 0) {
                gpu.maskTex = createTexture()
                uploadTexture(gpu.maskTex, layer.mask!!)
                gpu.uploadedMaskVersion = layer.maskVersion
            }
            gpu.maskTex
        } else gpu.tex

        if (layerFbo == 0) {
            val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); layerFbo = f[0]
        }

        if (mode == 3) {
            ensureScratch(doc.width, doc.height)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, scratchFbo)
            GLES30.glViewport(0, 0, doc.width, doc.height)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(finalProg)
            bindTex(0, gpu.tex)
            GLES30.glUniform1i(loc(finalProg, "uTex"), 0)
            drawQuad()
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, layerFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, targetTex, 0)
        GLES30.glViewport(0, 0, doc.width, doc.height)
        GLES30.glEnable(GLES30.GL_BLEND)
        if (mode == 1) GLES30.glBlendFunc(GLES30.GL_ZERO, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        else GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(stampProg)
        GLES30.glUniform2f(loc(stampProg, "uDocSize"), doc.width.toFloat(), doc.height.toFloat())
        GLES30.glUniform1i(loc(stampProg, "uSrc"), 0)
        GLES30.glUniform1i(loc(stampProg, "uSel"), 1)
        val hasSel = session.selection != null && selTex != 0 && !maskTarget
        GLES30.glUniform1i(loc(stampProg, "uUseSel"), if (hasSel) 1 else 0)
        // Never bind the render target as a sampler while painting into it (any unit).
        bindTex(0, if (mode == 3) scratchTex else dummyTex)
        bindTex(1, if (hasSel && selTex != 0) selTex else dummyTex)
        bindTex(2, dummyTex)
        bindTex(3, dummyTex)
        bindTex(4, dummyTex)

        // Colour for the stroke
        val colorArgb = when {
            maskTarget && tool == Tool.ERASER -> 0xFFFFFFFF.toInt()
            maskTarget -> {
                val p = session.primaryColor
                val lum = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
                (0xFF shl 24) or (lum shl 16) or (lum shl 8) or lum
            }
            else -> session.primaryColor
        }
        val aspect = if (brush.type == com.photosam84.app.domain.model.BrushType.CALLIGRAPHY) 0.3f else 1f
        val angle = if (brush.type == com.photosam84.app.domain.model.BrushType.CALLIGRAPHY) (Math.PI / 4).toFloat() else 0f
        val hardness = if (brush.type == com.photosam84.app.domain.model.BrushType.AIRBRUSH) min(brush.hardness, 0.15f) else brush.hardness
        val grain = if (brush.type == com.photosam84.app.domain.model.BrushType.TEXTURE) 0.55f else 0f
        val flow = if (brush.type == com.photosam84.app.domain.model.BrushType.AIRBRUSH) brush.flow * 0.4f else brush.flow

        GLES30.glUniform1f(loc(stampProg, "uAspect"), aspect)
        GLES30.glUniform1f(loc(stampProg, "uAngle"), angle)
        GLES30.glUniform1f(loc(stampProg, "uHardness"), hardness)
        GLES30.glUniform1f(loc(stampProg, "uGrain"), grain)
        GLES30.glUniform1f(loc(stampProg, "uMode"), mode.toFloat())

        val s = StrokeState(
            layerId = layer.id, maskTarget = maskTarget, mode = mode,
            size = brush.size, hardness = hardness, opacity = brush.opacity, flow = flow,
            spacing = brush.spacing.coerceIn(0.02f, 1f), jitter = brush.jitter,
            stabilizer = brush.stabilizer, pressureSize = brush.pressureSize, pressureOpacity = brush.pressureOpacity,
            aspect = aspect, angle = angle, grain = grain, colorArgb = colorArgb, targetTex = targetTex,
            startX = docX, startY = docY
        )
        stroke = s
        // First dab immediately, so taps paint a dot
        emitStamp(s, docX, docY, pressure, scatter = brush.type == com.photosam84.app.domain.model.BrushType.SPRAY)
        s.started = true
        requestRender()
    }


    /** Re-establishes all GL state needed to draw brush stamps into the stroke target. */
    private fun setupStampPass(s: StrokeState) {
        val doc = session.doc ?: return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, layerFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, s.targetTex, 0)
        GLES30.glViewport(0, 0, doc.width, doc.height)
        GLES30.glEnable(GLES30.GL_BLEND)
        if (s.mode == 1) GLES30.glBlendFunc(GLES30.GL_ZERO, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        else GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(stampProg)
        GLES30.glUniform2f(loc(stampProg, "uDocSize"), doc.width.toFloat(), doc.height.toFloat())
        GLES30.glUniform1i(loc(stampProg, "uSrc"), 0)
        GLES30.glUniform1i(loc(stampProg, "uSel"), 1)
        val hasSel = session.selection != null && selTex != 0 && !s.maskTarget
        GLES30.glUniform1i(loc(stampProg, "uUseSel"), if (hasSel) 1 else 0)
        // Never bind the render target as a sampler while painting into it (any unit).
        bindTex(0, if (s.mode == 3) scratchTex else dummyTex)
        bindTex(1, if (hasSel && selTex != 0) selTex else dummyTex)
        bindTex(2, dummyTex)
        bindTex(3, dummyTex)
        bindTex(4, dummyTex)
        GLES30.glUniform1f(loc(stampProg, "uAspect"), s.aspect)
        GLES30.glUniform1f(loc(stampProg, "uAngle"), s.angle)
        GLES30.glUniform1f(loc(stampProg, "uHardness"), s.hardness)
        GLES30.glUniform1f(loc(stampProg, "uGrain"), s.grain)
        GLES30.glUniform1f(loc(stampProg, "uMode"), s.mode.toFloat())
    }

    fun strokeMove(docX: Float, docY: Float, pressure: Float) {
        val s = stroke ?: return
        setupStampPass(s)
        val k = 1f - s.stabilizer * 0.9f
        s.sx += (docX - s.sx) * k
        s.sy += (docY - s.sy) * k
        var dx = s.sx - s.lastStampX
        var dy = s.sy - s.lastStampY
        var dist = hypot(dx, dy)
        val pressScale = if (s.pressureSize) 0.25f + 0.75f * pressure else 1f
        val spacingPx = max(0.75f, s.size * pressScale * s.spacing)
        var guard = 0
        while (dist >= spacingPx && guard < 240) {
            val t = spacingPx / dist
            s.prevStampX = s.lastStampX
            s.prevStampY = s.lastStampY
            s.lastStampX += dx * t
            s.lastStampY += dy * t
            emitStamp(s, s.lastStampX, s.lastStampY, pressure, scatter = false)
            dx = s.sx - s.lastStampX
            dy = s.sy - s.lastStampY
            dist = hypot(dx, dy)
            guard++
        }
        s.lastMoveX = docX
        s.lastMoveY = docY
        requestRender()
    }

    private fun emitStamp(s: StrokeState, x: Float, y: Float, pressure: Float, scatter: Boolean) {
        val p = pressure.coerceIn(0.05f, 1f)
        val pressScale = if (s.pressureSize) 0.25f + 0.75f * p else 1f
        var radius = max(0.75f, s.size * pressScale / 2f)
        var cx = x; var cy = y
        if (s.jitter > 0f) {
            cx += (rnd.nextFloat() - 0.5f) * 2f * radius * s.jitter
            cy += (rnd.nextFloat() - 0.5f) * 2f * radius * s.jitter
        }
        val pressureAlpha = if (s.pressureOpacity) 0.25f + 0.75f * p else 1f
        var alpha = (s.flow * s.opacity * pressureAlpha).coerceIn(0f, 1f)
        if (s.mode == 3 && session.tool == Tool.HEAL) alpha *= 0.55f

        GLES30.glUniform2f(loc(stampProg, "uCenter"), cx, cy)
        GLES30.glUniform1f(loc(stampProg, "uRadius"), radius)
        GLES30.glUniform4f(
            loc(stampProg, "uColor"),
            Color.red(s.colorArgb) / 255f, Color.green(s.colorArgb) / 255f, Color.blue(s.colorArgb) / 255f, alpha
        )
        if (s.mode == 3) {
            var ox = -radius * 2.5f
            var oy = -radius * 2.5f
            if (session.tool == Tool.SMUDGE) {
                ox = (s.prevStampX - cx) * 0.85f
                oy = (s.prevStampY - cy) * 0.85f
            } else if (!session.cloneSourceX.isNaN() && !session.cloneSourceY.isNaN()) {
                ox = session.cloneSourceX - cx
                oy = session.cloneSourceY - cy
            }
            GLES30.glUniform2f(loc(stampProg, "uCloneOffset"), ox, oy)
        }
        drawQuad()
        val margin = radius * 1.3f + 2f
        s.minX = min(s.minX, cx - margin); s.maxX = max(s.maxX, cx + margin)
        s.minY = min(s.minY, cy - margin); s.maxY = max(s.maxY, cy + margin)

        if (scatter) {
            val sub = s.size * 0.22f
            repeat(5) {
                val ang = rnd.nextFloat() * (Math.PI * 2).toFloat()
                val d = rnd.nextFloat() * s.size * 1.4f
                val px = x + cos(ang) * d
                val py = y + sin(ang) * d
                GLES30.glUniform2f(loc(stampProg, "uCenter"), px, py)
                GLES30.glUniform1f(loc(stampProg, "uRadius"), max(0.75f, sub))
                val a2 = alpha * 0.8f
                GLES30.glUniform4f(loc(stampProg, "uColor"), Color.red(s.colorArgb) / 255f, Color.green(s.colorArgb) / 255f, Color.blue(s.colorArgb) / 255f, a2)
                if (s.mode == 3) GLES30.glUniform2f(loc(stampProg, "uCloneOffset"), -sub * 3f, -sub * 3f)
                drawQuad()
                s.minX = min(s.minX, px - sub - 2f); s.maxX = max(s.maxX, px + sub + 2f)
                s.minY = min(s.minY, py - sub - 2f); s.maxY = max(s.maxY, py + sub + 2f)
            }
        }
    }

    fun strokeEnd() {
        val s = stroke ?: return
        stroke = null
        val doc = session.doc ?: return
        val layer = doc.layerById(s.layerId)
        if (layer == null) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return
        }
        val w = doc.width; val h = doc.height
        val x0 = floor(s.minX).toInt().coerceIn(0, w - 1)
        val y0 = floor(s.minY).toInt().coerceIn(0, h - 1)
        val x1 = (s.maxX.toInt() + 1).coerceIn(x0 + 1, w)
        val y1 = (s.maxY.toInt() + 1).coerceIn(y0 + 1, h)
        val rw = x1 - x0; val rh = y1 - y0

        // Rendering frames since the last move may have changed the bound FBO: rebind the stroke target.
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, layerFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, s.targetTex, 0)
        val region = readRegionFromCurrentFbo(x0, y0, rw, rh, w, h)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)

        if (region != null) {
            val target = if (s.maskTarget) layer.mask else layer.bitmap
            if (target != null) {
                val canvas = Canvas(target)
                val paint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
                canvas.drawBitmap(region, x0.toFloat(), y0.toFloat(), paint)
                region.recycle()
                val gpu = layerGpu[layer.id]
                if (s.maskTarget) {
                    layer.maskVersion++
                    gpu?.uploadedMaskVersion = layer.maskVersion
                } else {
                    layer.bitmapVersion++
                    gpu?.uploadedBitmapVersion = layer.bitmapVersion
                }
            }
        }
        requestRender()
    }

    fun cancelStroke() {
        val s = stroke ?: return
        stroke = null
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
        val gpu = layerGpu[s.layerId] ?: return
        if (s.maskTarget) gpu.uploadedMaskVersion = -1 else gpu.uploadedBitmapVersion = -1
        requestRender()
    }

    private fun readRegionFromCurrentFbo(x: Int, y: Int, w: Int, h: Int, docW: Int, docH: Int): Bitmap? {
        if (w <= 0 || h <= 0) return null
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        // Window Y equals document Y in the layer FBO, so row 0 of the read is the top row of the region.
        GLES30.glReadPixels(x, y, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        buf.position(0)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(buf)
        return bmp
    }

    private fun ensureScratch(w: Int, h: Int) {
        if (scratchTex != 0 && scratchW == w && scratchH == h) return
        if (scratchTex != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(scratchTex), 0)
            GLES30.glDeleteFramebuffers(1, intArrayOf(scratchFbo), 0)
        }
        val ids = createFboTexture(w, h)
        scratchFbo = ids.first; scratchTex = ids.second
        scratchW = w; scratchH = h
    }

    // ------------------------------------------------------------------ Export / sampling

    /** Renders the document at full resolution (transparent background) and returns it as a bitmap. */
    fun captureComposite(): Bitmap? {
        if (!glReady) return null
        val latch = CountDownLatch(1)
        var result: Bitmap? = null
        queue {
            result = runCatching { doCaptureComposite() }.getOrNull()
            latch.countDown()
        }
        return if (latch.await(30, TimeUnit.SECONDS)) result else null
    }

    private fun doCaptureComposite(): Bitmap? {
        val doc = session.doc ?: return null
        val w = doc.width; val h = doc.height
        ensureExport(w, h)
        val layers = synchronized(session.lock) { doc.layers.toList() }
        val cur = renderComposite(expFbo, expTex, w, h, layers, doc, checker = false, export = true)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, expFbo[cur])
        val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        freeExport()

        buf.position(0)
        val all = ByteArray(w * h * 4)
        buf.get(all)
        val flipped = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        val rowBytes = w * 4
        var y = h - 1
        while (y >= 0) {
            flipped.put(all, y * rowBytes, rowBytes)
            y--
        }
        flipped.position(0)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(flipped)
        // Restore preview framebuffer
        lastPreviewFbo = compFbo[0]
        requestRender()
        return bmp
    }

    /** Samples the composited pixel under the given screen position; also returns a magnifier bitmap. */
    fun sampleAt(screenX: Float, screenY: Float, radiusPx: Int, withLoupe: Boolean) {
        if (!glReady || lastPreviewFbo == 0) return
        val w = lastPreviewW; val h = lastPreviewH
        val sx = screenX.toInt(); val sy = screenY.toInt()
        if (sx !in 0 until w || sy !in 0 until h) return
        val dst = if (withLoupe) {
            val x0 = (sx - radiusPx).coerceIn(0, max(0, w - 1))
            val y0 = (sy - radiusPx).coerceIn(0, max(0, h - 1))
            val rw = min(radiusPx * 2 + 1, w - x0)
            val rh = min(radiusPx * 2 + 1, h - y0)
            intArrayOf(x0, y0, rw, rh)
        } else intArrayOf(sx, sy, 1, 1)
        val x0 = dst[0]; val y0 = dst[1]; val rw = dst[2]; val rh = dst[3]
        val buf = ByteBuffer.allocateDirect(rw * rh * 4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, lastPreviewFbo)
        GLES30.glReadPixels(x0, h - y0 - rh, rw, rh, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
        buf.position(0)
        val all = ByteArray(rw * rh * 4)
        buf.get(all)
        // Center pixel colour (buffer is bottom-up)
        val rowFromBottom = rh - 1 - (radiusPx.coerceAtMost(rh - 1))
        val centerIdx = if (withLoupe) (rh - 1 - (sy - y0)) * rw * 4 + (sx - x0) * 4 else 0
        val r = all[centerIdx].toInt() and 0xFF
        val g = all[centerIdx + 1].toInt() and 0xFF
        val b = all[centerIdx + 2].toInt() and 0xFF
        val color = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        var loupe: Bitmap? = null
        if (withLoupe) {
            val flipped = ByteBuffer.allocateDirect(rw * rh * 4).order(ByteOrder.nativeOrder())
            for (ry in rh - 1 downTo 0) {
                flipped.put(all, ry * rw * 4, rw * 4)
            }
            flipped.position(0)
            val bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(flipped)
            loupe = bmp
        }
        mainHandler.post {
            session.onColorPicked?.invoke(color)
            session.onLoupe?.invoke(screenX, screenY, loupe, color)
        }
    }

    fun sampleColorSync(screenX: Float, screenY: Float): Int {
        if (!glReady || lastPreviewFbo == 0) return 0xFF000000.toInt()
        val w = lastPreviewW; val h = lastPreviewH
        val sx = screenX.toInt().coerceIn(0, w - 1)
        val sy = screenY.toInt().coerceIn(0, h - 1)
        val buf = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, lastPreviewFbo)
        GLES30.glReadPixels(sx, h - sy - 1, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
        buf.position(0)
        val r = buf.get(0).toInt() and 0xFF
        val g = buf.get(1).toInt() and 0xFF
        val b = buf.get(2).toInt() and 0xFF
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    // ------------------------------------------------------------------ Touch-facing helpers

    fun zoomAt(factor: Float, focusX: Float, focusY: Float) {
        val doc = session.doc ?: return
        view.zoomAt(factor, focusX, focusY, doc.width, doc.height)
        notifyView()
    }

    fun panBy(dx: Float, dy: Float) {
        view.panBy(dx, dy)
        notifyView()
    }

    fun rotateBy(deg: Float) {
        view.rotateBy(deg)
        notifyView()
    }

    fun snapRotation() {
        if (session.snapRotation) view.snapRotationTo90()
        notifyView()
    }

    private fun notifyView() {
        requestRender()
        val z = view.scale; val r = view.rotationDeg
        mainHandler.post { session.onViewChanged?.invoke(z, r) }
    }

    /** Frees GPU memory of layers that were removed from the document. */
    fun purgeUnusedLayers() {
        queue {
            val ids = session.doc?.layers?.map { it.id }?.toSet() ?: emptySet()
            val it = layerGpu.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.key !in ids) {
                    GLES30.glDeleteTextures(1, intArrayOf(e.value.tex), 0)
                    if (e.value.maskTex != 0) GLES30.glDeleteTextures(1, intArrayOf(e.value.maskTex), 0)
                    it.remove()
                }
            }
            requestRender()
        }
    }
}
