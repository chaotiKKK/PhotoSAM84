package com.photosam84.app.render

import android.graphics.PointF
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * Canvas view transform shared by touch handling and the renderer.
 * screen = offset + scale * R(rotation) * (doc - docCenter)
 */
class ViewState {
    @Volatile var scale: Float = 1f
    @Volatile var offsetX: Float = 0f
    @Volatile var offsetY: Float = 0f
    @Volatile var rotationDeg: Float = 0f
    @Volatile var viewW: Int = 1
    @Volatile var viewH: Int = 1
    @Volatile var fitted: Boolean = false

    @Synchronized
    fun fit(docW: Int, docH: Int) {
        if (viewW <= 1 || viewH <= 1) return
        scale = min(viewW.toFloat() / docW, viewH.toFloat() / docH) * 0.92f
        offsetX = viewW / 2f
        offsetY = viewH / 2f
        rotationDeg = 0f
        fitted = true
    }

    @Synchronized
    fun reset(docW: Int, docH: Int) {
        fitted = false
        fit(docW, docH)
    }

    fun docToScreen(docX: Float, docY: Float, docW: Int, docH: Int): PointF {
        val s = scale
        val r = Math.toRadians(rotationDeg.toDouble())
        val c = cos(r).toFloat()
        val sn = sin(r).toFloat()
        val dx = docX - docW / 2f
        val dy = docY - docH / 2f
        return PointF(offsetX + s * (dx * c - dy * sn), offsetY + s * (dx * sn + dy * c))
    }

    fun screenToDoc(sx: Float, sy: Float, docW: Int, docH: Int): PointF {
        val s = scale
        val r = Math.toRadians(rotationDeg.toDouble())
        val c = cos(r).toFloat()
        val sn = sin(r).toFloat()
        val qx = (sx - offsetX) / s
        val qy = (sy - offsetY) / s
        return PointF(qx * c + qy * sn + docW / 2f, -qx * sn + qy * c + docH / 2f)
    }

    @Synchronized
    fun zoomAt(factor: Float, focusX: Float, focusY: Float, docW: Int, docH: Int) {
        val old = scale
        val minScale = min(viewW.toFloat() / docW, viewH.toFloat() / docH) * 0.05f
        val maxScale = maxOf(32f, 3200f / docW * 10f).coerceAtMost(40f) // zoom up to ~3200%
        val newScale = (old * factor).coerceIn(minScale.coerceAtLeast(0.01f), maxScale)
        if (newScale == old) return
        val r = Math.toRadians(rotationDeg.toDouble())
        val c = cos(r).toFloat()
        val sn = sin(r).toFloat()
        val qx = (focusX - offsetX) / old
        val qy = (focusY - offsetY) / old
        val docDx = qx * c + qy * sn
        val docDy = -qx * sn + qy * c
        scale = newScale
        offsetX = focusX - newScale * (docDx * c - docDy * sn)
        offsetY = focusY - newScale * (docDx * sn + docDy * c)
    }

    @Synchronized
    fun panBy(dx: Float, dy: Float) {
        offsetX += dx
        offsetY += dy
    }

    @Synchronized
    fun rotateBy(deltaDeg: Float) {
        rotationDeg = (rotationDeg + deltaDeg) % 360f
    }

    @Synchronized
    fun snapRotationTo90() {
        val snapped = round(rotationDeg / 90f) * 90f
        if (kotlin.math.abs(snapped - rotationDeg) <= 7f) rotationDeg = ((snapped % 360f) + 360f) % 360f
    }

    fun zoomPercent(docW: Int): Int {
        // 100% = 1 doc pixel per screen pixel
        return (scale * 100f).toInt().coerceAtLeast(1)
    }
}
