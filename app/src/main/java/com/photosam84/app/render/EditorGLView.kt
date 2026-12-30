package com.photosam84.app.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.photosam84.app.domain.model.PaintTarget
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.domain.model.isPaintTool
import com.photosam84.app.editor.EditorSession
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * GLSurfaceView with a touch handler written for fingers and styluses:
 * pinch zoom / two-finger pan / rotate (snap to 90°), two-finger tap undo, three-finger tap redo,
 * long-press eyedropper with loupe, edge swipes for panels, palm rejection and stylus pressure/tilt.
 */
@SuppressLint("ClickableViewAccessibility")
class EditorGLView(context: Context, private val session: EditorSession) : android.opengl.GLSurfaceView(context) {

    val renderer = EditorRenderer(session)
    private val density = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
        renderer.attach(this)
        session.renderer = renderer
    }

    private enum class Mode { NONE, DRAW, MULTI, EYEDROPPER, EDGE_CONSUMED, TAP_ONLY }

    private var mode = Mode.NONE
    private var activePointerId = -1
    private var activePointerIndex = -1
    private var strokeBefore: Bitmap? = null
    private var strokeLayerId: String? = null
    private var strokeMask = false

    // multi-touch gesture tracking
    private var maxPointers = 0
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var totalMove = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var lastDist = 0f
    private var lastAngle = 0f
    private var rotationChanged = false

    // edge swipes
    private var edgeCandidate: String? = null

    // long press
    private var lpTriggered = false
    private val longPressRunnable = Runnable {
        if (mode == Mode.DRAW || mode == Mode.NONE || mode == Mode.TAP_ONLY) {
            if (mode == Mode.DRAW && strokeBefore != null) {
                queueEvent { renderer.cancelStroke() }
                strokeBefore = null
                strokeLayerId = null
            }
            edgeCandidate = null
            lpTriggered = true
            mode = Mode.EYEDROPPER
            session.onLongPressEyedropper?.invoke(true)
            queueEvent { renderer.sampleAt(downX, downY, 22, true) }
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }
    }

    // double tap
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f

    // drag state for shape / selection / crop / text tools
    private var dragStartDocX = 0f
    private var dragStartDocY = 0f
    private var dragCurrentDocX = 0f
    private var dragCurrentDocY = 0f
    private var lassoPoints = ArrayList<Pair<Float, Float>>()

    @Volatile private var hoverActive = false
    private var hoverX = 0f
    private var hoverY = 0f

    fun hoverState(): Triple<Boolean, Float, Float> = Triple(hoverActive, hoverX, hoverY)

    private fun resetGesture() {
        handler.removeCallbacks(longPressRunnable)
        mode = Mode.NONE
        activePointerId = -1
        activePointerIndex = -1
        edgeCandidate = null
        lpTriggered = false
        rotationChanged = false
        lassoPoints = ArrayList()
    }

    private fun docPoint(sx: Float, sy: Float): FloatArray {
        val doc = session.doc ?: return floatArrayOf(0f, 0f)
        val p = renderer.view.screenToDoc(sx, sy, doc.width, doc.height)
        return floatArrayOf(p.x, p.y)
    }

    private fun canDrawWith(toolType: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        return when (toolType) {
            MotionEvent.TOOL_TYPE_UNKNOWN -> false
            MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> {
                session.lastStylusTime = now
                true
            }
            else -> {
                if (session.stylusOnly) return false
                // Palm rejection: shortly after a stylus was used, ignore finger drawing
                now - session.lastStylusTime > 1500L
            }
        }
    }

    private fun vibrate(constant: Int) {
        if (session.haptics) runCatching { performHapticFeedback(constant) }
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                hoverActive = true
                hoverX = event.x; hoverY = event.y
                session.onHover?.invoke(event.x, event.y, true)
                invalidate()
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                hoverActive = false
                session.onHover?.invoke(0f, 0f, false)
                invalidate()
            }
        }
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val doc = session.doc ?: return false
        val tool = session.tool

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetGesture()
                downTime = event.eventTime
                downX = event.x; downY = event.y
                totalMove = 0f; maxPointers = 1
                val toolType = event.getToolType(0)
                if (toolType == MotionEvent.TOOL_TYPE_UNKNOWN) {
                    // Unknown tool types are treated like a palm and ignored
                    mode = Mode.NONE
                    return true
                }
                val now = SystemClock.uptimeMillis()
                if (toolType == MotionEvent.TOOL_TYPE_STYLUS) session.lastStylusTime = now

                // Edge swipes open panels
                if (session.edgeSwipes) {
                    val edge = 22f * density
                    edgeCandidate = when {
                        event.x < edge -> "left"
                        event.x > width - edge -> "right"
                        event.y > height - edge -> "bottom"
                        else -> null
                    }
                }

                activePointerId = event.getPointerId(0)
                activePointerIndex = 0

                if (edgeCandidate == null) handler.postDelayed(longPressRunnable, 420L)

                when {
                    tool.isPaintTool() -> {
                        if (tool == Tool.CLONE && session.clonePicking) {
                            mode = Mode.TAP_ONLY
                        } else if (canDrawWith(toolType)) {
                            startStroke(event, 0)
                        } else {
                            mode = Mode.NONE
                        }
                    }
                    tool == Tool.EYEDROPPER -> {
                        mode = Mode.EYEDROPPER
                        val ex = event.x; val ey = event.y
                        queueEvent { renderer.sampleAt(ex, ey, 22, true) }
                    }
                    tool == Tool.TEXT && !session.clonePicking -> { mode = Mode.TAP_ONLY }
                    tool == Tool.WAND || tool == Tool.AI_CUTOUT || tool == Tool.FILL -> { mode = Mode.TAP_ONLY }
                    else -> {
                        mode = Mode.TAP_ONLY
                        val p = docPoint(event.x, event.y)
                        dragStartDocX = p[0]; dragStartDocY = p[1]
                        dragCurrentDocX = p[0]; dragCurrentDocY = p[1]
                        lassoPoints = ArrayList()
                        if (tool == Tool.LASSO) lassoPoints.add(p[0] to p[1])
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                handler.removeCallbacks(longPressRunnable)
                edgeCandidate = null
                maxPointers = max(maxPointers, event.pointerCount)
                if (mode == Mode.DRAW) {
                    if (strokeBefore != null) {
                        queueEvent { renderer.cancelStroke() }
                        strokeBefore = null; strokeLayerId = null
                    }
                    mode = Mode.MULTI
                } else if (mode == Mode.EYEDROPPER) {
                    session.onLoupeEnd?.invoke()
                    mode = Mode.MULTI
                } else {
                    mode = Mode.MULTI
                }
                initMultiBaseline(event)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val count = event.pointerCount
                if (mode == Mode.MULTI || count >= 2) {
                    if (count >= 2 && mode != Mode.MULTI) {
                        mode = Mode.MULTI
                        initMultiBaseline(event)
                        return true
                    }
                    if (count >= 2) {
                        val f0 = 0; val f1 = 1
                        val fx = (event.getX(f0) + event.getX(f1)) / 2f
                        val fy = (event.getY(f0) + event.getY(f1)) / 2f
                        val dx = event.getX(f1) - event.getX(f0)
                        val dy = event.getY(f1) - event.getY(f0)
                        val dist = hypot(dx, dy).coerceAtLeast(1f)
                        val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
                        if (lastDist > 0f) {
                            val factor = dist / lastDist
                            val panX = fx - lastFocusX
                            val panY = fy - lastFocusY
                            totalMove += abs(panX) + abs(panY) + abs(dist - lastDist)
                            renderer.panBy(panX, panY)
                            if (abs(factor - 1f) > 0.002f) renderer.zoomAt(factor, fx, fy)
                            var dAngle = Math.toDegrees((angle - lastAngle).toDouble()).toFloat()
                            if (dAngle > 180f) dAngle -= 360f
                            if (dAngle < -180f) dAngle += 360f
                            if (abs(dAngle) > 0.05f) {
                                renderer.rotateBy(dAngle)
                                rotationChanged = true
                                totalMove += abs(dAngle)
                            }
                        }
                        lastFocusX = fx; lastFocusY = fy; lastDist = dist; lastAngle = angle
                    }
                    return true
                }

                if (mode == Mode.EYEDROPPER) {
                    val ex = event.x; val ey = event.y
                    queueEvent { renderer.sampleAt(ex, ey, 22, true) }
                    totalMove += hypot(event.x - downX, event.y - downY)
                    return true
                }

                // Edge swipe detection (single pointer)
                edgeCandidate?.let { edge ->
                    val dx = event.x - downX
                    val dy = event.y - downY
                    val threshold = 56f * density
                    val triggered = when (edge) {
                        "left" -> dx > threshold
                        "right" -> dx < -threshold
                        "bottom" -> dy < -threshold
                        else -> false
                    }
                    if (triggered) {
                        handler.removeCallbacks(longPressRunnable)
                        edgeCandidate = null
                        if (mode == Mode.DRAW) {
                            queueEvent { renderer.cancelStroke() }
                            strokeBefore = null; strokeLayerId = null
                        }
                        mode = Mode.EDGE_CONSUMED
                        session.onPanelSwipe?.invoke(edge)
                        vibrate(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        return true
                    } else {
                        // Cancel only when the finger clearly moves away from the edge or slides along it.
                        val away = when (edge) { "left" -> -dx; "right" -> dx; "bottom" -> dy; else -> 0f }
                        if (away > 24f * density || (edge != "bottom" && abs(dy) > 2.5f * threshold) || (edge == "bottom" && abs(dx) > 2.5f * threshold)) {
                            // Not an edge swipe after all: continue as normal interaction
                            edgeCandidate = null
                            if (session.edgeSwipes) handler.postDelayed(longPressRunnable, Math.max(50L, 420L - (SystemClock.uptimeMillis() - event.downTime)))
                        }
                    }
                }

                if (mode == Mode.DRAW) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx < 0) return true
                    val x = event.getX(idx); val y = event.getY(idx)
                    totalMove = max(totalMove, hypot(x - downX, y - downY))
                    if (totalMove > 10f * density) handler.removeCallbacks(longPressRunnable)
                    val p = docPoint(x, y)
                    when {
                        tool.isPaintTool() -> {
                            val pressure = pressureOf(event, idx)
                            val px = p[0]; val py = p[1]
                            queueEvent { renderer.strokeMove(px, py, pressure) }
                        }
                        tool == Tool.LASSO -> {
                            lassoPoints.add(p[0] to p[1])
                        }
                        tool == Tool.TRANSFORM -> {
                            val pdx = x - lastFocusX
                            val pdy = y - lastFocusY
                            lastFocusX = x; lastFocusY = y
                            if (pdx != 0f || pdy != 0f) session.onTransformGesture?.invoke(pdx, pdy, 1f, 0f)
                        }
                        else -> {
                            dragCurrentDocX = p[0]; dragCurrentDocY = p[1]
                            session.onDragUpdate?.invoke(dragStartDocX, dragStartDocY, dragCurrentDocX, dragCurrentDocY)
                        }
                    }
                    return true
                }

                if (mode == Mode.TAP_ONLY || mode == Mode.NONE) {
                    totalMove = max(totalMove, hypot(event.x - downX, event.y - downY))
                    if (totalMove > touchSlop) {
                        handler.removeCallbacks(longPressRunnable)
                        edgeCandidate = null
                        if (!tool.isPaintTool()) {
                            mode = Mode.DRAW
                            val p = docPoint(downX, downY)
                            dragStartDocX = p[0]; dragStartDocY = p[1]
                            dragCurrentDocX = p[0]; dragCurrentDocY = p[1]
                            lastFocusX = event.x; lastFocusY = event.y
                            if (tool == Tool.LASSO) { lassoPoints = ArrayList(); lassoPoints.add(p[0] to p[1]) }
                        }
                    }
                    if (mode == Mode.DRAW) {
                        val x = event.x; val y = event.y
                        val p = docPoint(x, y)
                        if (tool == Tool.LASSO) {
                            lassoPoints.add(p[0] to p[1])
                        } else if (tool == Tool.TRANSFORM) {
                            val pdx = x - lastFocusX; val pdy = y - lastFocusY
                            lastFocusX = x; lastFocusY = y
                            if (pdx != 0f || pdy != 0f) session.onTransformGesture?.invoke(pdx, pdy, 1f, 0f)
                        } else {
                            dragCurrentDocX = p[0]; dragCurrentDocY = p[1]
                            session.onDragUpdate?.invoke(dragStartDocX, dragStartDocY, dragCurrentDocX, dragCurrentDocY)
                        }
                    }
                    return true
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val leavingIndex = event.actionIndex
                val leavingId = event.getPointerId(leavingIndex)
                if (mode == Mode.MULTI) {
                    // Re-baseline with remaining pointers
                    initMultiBaselineExcluding(event, leavingIndex)
                    maxPointers = max(maxPointers, event.pointerCount)
                } else if (leavingId == activePointerId && mode == Mode.DRAW) {
                    if (tool.isPaintTool()) finishStroke()
                    mode = Mode.MULTI
                    maxPointers = max(maxPointers, event.pointerCount)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                val duration = event.eventTime - downTime
                when (mode) {
                    Mode.MULTI -> {
                        // Two-/three-finger tap => undo / redo
                        if (maxPointers >= 2 && duration < 330 && totalMove < 26f * density) {
                            val two = maxPointers == 2
                            val redo = if (session.invertGestures) two else !two
                            vibrate(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                            if (redo) session.onRedo?.invoke() else session.onUndo?.invoke()
                        } else if (rotationChanged) {
                            renderer.snapRotation()
                        }
                        mode = Mode.NONE
                        return true
                    }
                    Mode.EYEDROPPER -> {
                        if (lpTriggered) session.onLongPressEyedropper?.invoke(false)
                        session.onLoupeEnd?.invoke()
                        if (lpTriggered) vibrate(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                        resetGesture()
                        return true
                    }
                    Mode.DRAW -> {
                        if (tool.isPaintTool()) {
                            finishStroke()
                        } else if (tool == Tool.LASSO) {
                            session.onLassoResult?.invoke(lassoPoints.toList())
                        } else if (tool == Tool.TRANSFORM) {
                            // nothing to finalize per gesture
                        } else {
                            session.onDragResult?.invoke(dragStartDocX, dragStartDocY, dragCurrentDocX, dragCurrentDocY)
                        }
                        resetGesture()
                        return true
                    }
                    Mode.EDGE_CONSUMED, Mode.NONE, Mode.TAP_ONLY -> {
                        val moved = hypot(event.x - downX, event.y - downY) < 12f * density && duration < 500
                        if (moved) {
                            handleTap(event.x, event.y, tool)
                        }
                        resetGesture()
                        return true
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.DRAW && tool.isPaintTool()) {
                    queueEvent { renderer.cancelStroke() }
                    strokeBefore = null
                }
                if (mode == Mode.EYEDROPPER) session.onLoupeEnd?.invoke()
                resetGesture()
                return true
            }
        }
        return true
    }

    private fun handleTap(x: Float, y: Float, tool: Tool) {
        val doc = session.doc ?: return
        val p = renderer.view.screenToDoc(x, y, doc.width, doc.height)
        if (tool == Tool.CLONE && session.clonePicking) {
            session.onCloneSourcePicked?.invoke(p.x, p.y)
            vibrate(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }
        val now = SystemClock.uptimeMillis()
        // Double tap => quick menu
        if (now - lastTapTime < 320L && hypot(x - lastTapX, y - lastTapY) < 40f * density) {
            lastTapTime = 0L
            session.onQuickMenu?.invoke(x, y)
            vibrate(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }
        lastTapTime = now; lastTapX = x; lastTapY = y
        when (tool) {
            Tool.TEXT, Tool.WAND, Tool.AI_CUTOUT, Tool.FILL -> session.onTapCanvas?.invoke(p.x, p.y)
            Tool.BRUSH, Tool.ERASER, Tool.SMUDGE, Tool.CLONE, Tool.HEAL -> {
                // handled by stroke engine
            }
            else -> session.onTapCanvas?.invoke(p.x, p.y)
        }
    }

    private fun pressureOf(event: MotionEvent, idx: Int): Float {
        val type = event.getToolType(idx)
        if (type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER) {
            return event.getPressure(idx).coerceIn(0.05f, 1f)
        }
        return 1f
    }

    private fun startStroke(event: MotionEvent, idx: Int) {
        val doc = session.doc ?: return
        val layer = doc.activeLayer() ?: return
        val tool = session.tool
        val maskTarget = session.brush.paintTarget == PaintTarget.MASK && layer.mask != null &&
            (tool == Tool.BRUSH || tool == Tool.ERASER)
        val source = if (maskTarget) layer.mask else layer.bitmap
        strokeBefore = source?.let { runCatching { it.copy(it.config ?: Bitmap.Config.ARGB_8888, false) }.getOrNull() }
        strokeLayerId = layer.id
        strokeMask = maskTarget
        mode = Mode.DRAW
        activePointerId = event.getPointerId(idx)
        activePointerIndex = idx
        val p = docPoint(event.getX(idx), event.getY(idx))
        val pressure = pressureOf(event, idx)
        val stylus = event.getToolType(idx) == MotionEvent.TOOL_TYPE_STYLUS
        val px = p[0]; val py = p[1]
        queueEvent { renderer.strokeBegin(px, py, pressure, stylus) }
        session.onHaptic?.invoke("stroke")
    }

    private fun finishStroke() {
        queueEvent { renderer.strokeEnd() }
        val before = strokeBefore
        val layerId = strokeLayerId
        val mask = strokeMask
        strokeBefore = null; strokeLayerId = null
        if (before != null && layerId != null) {
            session.onStrokeCommitted?.invoke(layerId, before, mask)
        }
    }

    private fun initMultiBaseline(event: MotionEvent) {
        if (event.pointerCount < 2) return
        val fx = (event.getX(0) + event.getX(1)) / 2f
        val fy = (event.getY(0) + event.getY(1)) / 2f
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        lastFocusX = fx; lastFocusY = fy
        lastDist = hypot(dx, dy).coerceAtLeast(1f)
        lastAngle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
    }

    private fun initMultiBaselineExcluding(event: MotionEvent, leavingIndex: Int) {
        if (event.pointerCount < 3) return
        val indices = (0 until event.pointerCount).filter { it != leavingIndex }
        if (indices.size < 2) return
        val a = indices[0]; val b = indices[1]
        lastFocusX = (event.getX(a) + event.getX(b)) / 2f
        lastFocusY = (event.getY(a) + event.getY(b)) / 2f
        val dx = event.getX(b) - event.getX(a)
        val dy = event.getY(b) - event.getY(a)
        lastDist = hypot(dx, dy).coerceAtLeast(1f)
        lastAngle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
    }
}
