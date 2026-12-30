package com.photosam84.app.editor

import android.graphics.Bitmap
import com.photosam84.app.domain.model.BrushSettings
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.GradientType
import com.photosam84.app.domain.model.ShapeType
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.render.EditorRenderer
import javax.inject.Inject
import javax.inject.Singleton

/** Shared state between the Compose UI / ViewModel and the GL renderer. */
@Singleton
class EditorSession @Inject constructor() {
    val lock = Any()

    var doc: Document? = null
    var selection: Bitmap? = null
    var selectionVersion = 0

    @Volatile var tool: Tool = Tool.BRUSH
    @Volatile var brush: BrushSettings = BrushSettings()
    @Volatile var primaryColor: Int = 0xFF101820.toInt()
    @Volatile var secondaryColor: Int = 0xFFFFFFFF.toInt()
    @Volatile var fillTolerance: Int = 32
    @Volatile var shapeType: ShapeType = ShapeType.RECT
    @Volatile var gradientType: GradientType = GradientType.LINEAR

    // Stylus / palm rejection
    @Volatile var stylusOnly: Boolean = false
    @Volatile var lastStylusTime: Long = 0L
    @Volatile var pressureSize: Boolean = true
    @Volatile var pressureOpacity: Boolean = false

    // Gesture preferences
    @Volatile var snapRotation: Boolean = true
    @Volatile var haptics: Boolean = true
    @Volatile var invertGestures: Boolean = false
    @Volatile var edgeSwipes: Boolean = true

    // Clone stamp source (doc coordinates)
    @Volatile var cloneSourceX: Float = Float.NaN
    @Volatile var cloneSourceY: Float = Float.NaN
    @Volatile var clonePicking: Boolean = false

    var renderer: EditorRenderer? = null

    // Callbacks registered by the ViewModel
    var onUndo: (() -> Unit)? = null
    var onRedo: (() -> Unit)? = null
    var onQuickMenu: ((Float, Float) -> Unit)? = null
    var onPanelSwipe: ((String) -> Unit)? = null
    var onColorPicked: ((Int) -> Unit)? = null
    var onCloneSourcePicked: ((Float, Float) -> Unit)? = null
    var onLoupe: ((Float, Float, Bitmap?, Int) -> Unit)? = null
    var onLoupeEnd: (() -> Unit)? = null
    var onStrokeCommitted: ((layerId: String, before: Bitmap, maskTarget: Boolean) -> Unit)? = null
    var onViewChanged: ((Float, Float) -> Unit)? = null
    var onHistoryStep: ((Boolean) -> Unit)? = null
    var onHaptic: ((String) -> Unit)? = null

    // Canvas drag callbacks for shape / gradient / selection / text / crop / transform tools
    var onDragResult: ((x0: Float, y0: Float, x1: Float, y1: Float) -> Unit)? = null
    var onLassoResult: ((points: List<Pair<Float, Float>>) -> Unit)? = null
    var onTapCanvas: ((x: Float, y: Float) -> Unit)? = null
    var onDragUpdate: ((x0: Float, y0: Float, x1: Float, y1: Float) -> Unit)? = null
    var onTransformGesture: ((dx: Float, dy: Float, scaleFactor: Float, rotationDelta: Float) -> Unit)? = null
    var onLongPressEyedropper: ((Boolean) -> Unit)? = null
    var onHover: ((x: Float, y: Float, active: Boolean) -> Unit)? = null

    fun requestRender() {
        renderer?.requestRender()
    }

    fun fitToScreen() {
        val d = doc ?: return
        renderer?.fit(d.width, d.height)
    }

    fun resetForNewDocument(newDoc: Document) {
        synchronized(lock) {
            doc = newDoc
            selection = null
            selectionVersion++
        }
        cloneSourceX = Float.NaN
        cloneSourceY = Float.NaN
    }
}
