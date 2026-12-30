package com.photosam84.app.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.photosam84.app.domain.model.GradientType
import com.photosam84.app.domain.model.LayerTransform
import com.photosam84.app.domain.model.ShapeType
import com.photosam84.app.domain.model.TextData
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** CPU raster helpers used for shape/text/fill/gradient/transform operations. */
object CpuTools {

    // -------------------------------------------------------------- Text

    fun renderText(docWidth: Int, docHeight: Int, data: TextData): Bitmap {
        val bmp = Bitmap.createBitmap(docWidth, docHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = data.color
            textSize = data.fontSize
            typeface = resolveTypeface(data)
            letterSpacing = data.letterSpacing
            textAlign = when (data.align) { 1 -> Paint.Align.CENTER; 2 -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
            isFakeBoldText = data.bold
            if (data.shadow) setShadowLayer(data.fontSize * 0.08f, data.fontSize * 0.03f, data.fontSize * 0.05f, 0xAA000000.toInt())
        }
        val outline = if (data.outlineWidth > 0f) Paint(paint).apply {
            style = Paint.Style.STROKE
            strokeWidth = data.outlineWidth
            color = data.outlineColor
            clearShadowLayer()
        } else null

        val margin = max(16f, data.x.coerceAtLeast(0f)).let { if (data.x > 0f) data.x else 40f }
        val maxWidth = (docWidth - if (data.x > 0f) data.x else 40f - margin).coerceAtLeast(80f)
        val lines = wrapText(data.text, paint, maxWidth)
        val lineSpacing = data.fontSize * data.lineHeight
        var y = (if (data.y > 0f) data.y else 80f) + data.fontSize
        val startX = when (data.align) {
            1 -> data.x.takeIf { it > 0f } ?: (docWidth / 2f)
            2 -> data.x.takeIf { it > 0f } ?: (docWidth - margin)
            else -> data.x.takeIf { it > 0f } ?: 40f
        }
        for (line in lines) {
            if (y > docHeight + data.fontSize) break
            outline?.let { c.drawText(line, startX, y, it) }
            c.drawText(line, startX, y, paint)
            y += lineSpacing
        }
        return bmp
    }

    private fun resolveTypeface(data: TextData): Typeface {
        val style = (if (data.bold && !data.font.familyName.contains("bold") && !data.font.familyName.contains("black")) Typeface.BOLD else Typeface.NORMAL) or
            (if (data.italic) Typeface.ITALIC else Typeface.NORMAL)
        return Typeface.create(data.font.familyName, style)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val out = ArrayList<String>()
        for (paragraph in text.split('\n')) {
            if (paragraph.isEmpty()) { out.add(""); continue }
            var line = StringBuilder()
            for (word in paragraph.split(' ')) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth || line.isEmpty()) {
                    line = StringBuilder(candidate)
                } else {
                    out.add(line.toString())
                    line = StringBuilder(word)
                }
            }
            out.add(line.toString())
        }
        return out
    }

    // -------------------------------------------------------------- Shapes

    fun drawShape(bitmap: Bitmap, shape: ShapeType, x0: Float, y0: Float, x1: Float, y1: Float, fill: Int, stroke: Int, strokeW: Float) {
        val c = Canvas(bitmap)
        val left = min(x0, x1); val top = min(y0, y1)
        val right = max(x0, x1); val bottom = max(y0, y1)
        val w = right - left; val h = bottom - top
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill; style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stroke; style = Paint.Style.STROKE; strokeWidth = strokeW; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val hasFill = (fill ushr 24) != 0
        val hasStroke = strokeW > 0f && (stroke ushr 24) != 0
        val path = Path()
        when (shape) {
            ShapeType.RECT -> path.addRect(left, top, right, bottom, Path.Direction.CW)
            ShapeType.ELLIPSE -> path.addOval(RectF(left, top, right, bottom), Path.Direction.CW)
            ShapeType.LINE -> { c.drawLine(x0, y0, x1, y1, strokePaint); return }
            ShapeType.ARROW -> {
                val angle = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                val head = max(28f, strokeW * 5f)
                c.drawLine(x0, y0, x1, y1, strokePaint)
                val a1 = angle + Math.toRadians(150.0)
                val a2 = angle - Math.toRadians(150.0)
                c.drawLine(x1, y1, x1 + (head * cos(a1)).toFloat(), y1 + (head * sin(a1)).toFloat(), strokePaint)
                c.drawLine(x1, y1, x1 + (head * cos(a2)).toFloat(), y1 + (head * sin(a2)).toFloat(), strokePaint)
                return
            }
            ShapeType.STAR -> {
                val cx = (left + right) / 2f; val cy = (top + bottom) / 2f
                val rOut = min(w, h) / 2f; val rIn = rOut * 0.42f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) rOut else rIn
                    val ang = -Math.PI / 2 + i * Math.PI / 5
                    val px = cx + (r * cos(ang)).toFloat(); val py = cy + (r * sin(ang)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            ShapeType.POLYGON -> {
                val cx = (left + right) / 2f; val cy = (top + bottom) / 2f
                val r = min(w, h) / 2f
                for (i in 0 until 6) {
                    val ang = -Math.PI / 2 + i * Math.PI / 3
                    val px = cx + (r * cos(ang)).toFloat(); val py = cy + (r * sin(ang)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            ShapeType.HEART -> {
                val cx = (left + right) / 2f; val cy = top + h * 0.3f
                path.moveTo(cx, bottom)
                path.cubicTo(left - w * 0.15f, cy + h * 0.35f, left + w * 0.05f, top - h * 0.1f, cx, cy + h * 0.1f)
                path.cubicTo(right - w * 0.05f, top - h * 0.1f, right + w * 0.15f, cy + h * 0.35f, cx, bottom)
                path.close()
            }
            ShapeType.BUBBLE -> {
                val r = min(w, h) * 0.18f
                path.addRoundRect(RectF(left, top, right, bottom - h * 0.16f), r, r, Path.Direction.CW)
                path.moveTo(left + w * 0.22f, bottom - h * 0.16f)
                path.lineTo(left + w * 0.18f, bottom)
                path.lineTo(left + w * 0.38f, bottom - h * 0.16f)
                path.close()
            }
        }
        if (hasFill) c.drawPath(path, fillPaint)
        if (hasStroke) c.drawPath(path, strokePaint)
    }

    // -------------------------------------------------------------- Fill / Gradient

    fun floodFill(bitmap: Bitmap, startX: Int, startY: Int, color: Int, tolerance: Int): Boolean {
        val w = bitmap.width; val h = bitmap.height
        if (startX !in 0 until w || startY !in 0 until h) return false
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val target = pixels[startY * w + startX]
        if (target == color && tolerance == 0) return false
        val tol = tolerance.coerceIn(0, 255)
        fun matches(p: Int): Boolean {
            if (p == color) return true
            return abs(Color.red(p) - Color.red(target)) <= tol &&
                abs(Color.green(p) - Color.green(target)) <= tol &&
                abs(Color.blue(p) - Color.blue(target)) <= tol &&
                abs(Color.alpha(p) - Color.alpha(target)) <= tol
        }
        if (!matches(target) && tol == 0) return false
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0; var tail = 0
        queue[tail++] = startY * w + startX
        visited[startY * w + startX] = true
        var changed = false
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w; val y = idx / w
            if (!matches(pixels[idx])) continue
            if (pixels[idx] != color) { pixels[idx] = color; changed = true }
            if (x > 0) { val n = idx - 1; if (!visited[n] && matches(pixels[n])) { visited[n] = true; queue[tail++] = n } }
            if (x < w - 1) { val n = idx + 1; if (!visited[n] && matches(pixels[n])) { visited[n] = true; queue[tail++] = n } }
            if (y > 0) { val n = idx - w; if (!visited[n] && matches(pixels[n])) { visited[n] = true; queue[tail++] = n } }
            if (y < h - 1) { val n = idx + w; if (!visited[n] && matches(pixels[n])) { visited[n] = true; queue[tail++] = n } }
        }
        if (changed) bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        return changed
    }

    /** Returns a selection mask (white = selected) for the magic wand at the given point. */
    fun magicWandMask(bitmap: Bitmap, startX: Int, startY: Int, tolerance: Int): Bitmap? {
        val w = bitmap.width; val h = bitmap.height
        if (startX !in 0 until w || startY !in 0 until h) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val target = pixels[startY * w + startX]
        val tol = tolerance.coerceIn(0, 255)
        fun matches(p: Int): Boolean =
            abs(Color.red(p) - Color.red(target)) <= tol &&
                abs(Color.green(p) - Color.green(target)) <= tol &&
                abs(Color.blue(p) - Color.blue(target)) <= tol &&
                abs(Color.alpha(p) - Color.alpha(target)) <= tol
        val mask = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0; var tail = 0
        queue[tail++] = startY * w + startX
        mask[startY * w + startX] = true
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w; val y = idx / w
            if (x > 0) { val n = idx - 1; if (!mask[n] && matches(pixels[n])) { mask[n] = true; queue[tail++] = n } }
            if (x < w - 1) { val n = idx + 1; if (!mask[n] && matches(pixels[n])) { mask[n] = true; queue[tail++] = n } }
            if (y > 0) { val n = idx - w; if (!mask[n] && matches(pixels[n])) { mask[n] = true; queue[tail++] = n } }
            if (y < h - 1) { val n = idx + w; if (!mask[n] && matches(pixels[n])) { mask[n] = true; queue[tail++] = n } }
        }
        val out = IntArray(w * h)
        for (i in out.indices) out[i] = if (mask[i]) 0xFFFFFFFF.toInt() else 0
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    fun drawGradient(bitmap: Bitmap, type: GradientType, x0: Float, y0: Float, x1: Float, y1: Float, colorA: Int, colorB: Int) {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val dx = x1 - x0; val dy = y1 - y0
        val len2 = dx * dx + dy * dy
        if (len2 < 1f) return
        val len = kotlin.math.sqrt(len2)
        val ar = Color.red(colorA); val ag = Color.green(colorA); val ab = Color.blue(colorA); val aa = Color.alpha(colorA)
        val br = Color.red(colorB); val bg = Color.green(colorB); val bb = Color.blue(colorB); val ba = Color.alpha(colorB)
        val ux = dx / len; val uy = dy / len
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = x - x0; val py = y - y0
                var t = when (type) {
                    GradientType.LINEAR -> (px * dx + py * dy) / len2
                    GradientType.REFLECTED -> { val v = (px * dx + py * dy) / len2; abs(((v % 2f) + 2f) % 2f - 1f) }
                    GradientType.RADIAL -> kotlin.math.sqrt(px * px + py * py) / len
                    GradientType.ANGLE -> ((atan2(py.toDouble(), px.toDouble()) - atan2(dy.toDouble(), dx.toDouble()) + Math.PI * 3) % (Math.PI * 2) / (Math.PI * 2)).toFloat()
                    GradientType.DIAMOND -> {
                        val rx = ux * px + uy * py; val ry = -uy * px + ux * py
                        (abs(rx) + abs(ry)) / len
                    }
                }
                t = t.coerceIn(0f, 1f)
                val r = (ar + (br - ar) * t).toInt()
                val g = (ag + (bg - ag) * t).toInt()
                val b = (ab + (bb - ab) * t).toInt()
                val a = (aa + (ba - aa) * t).toInt()
                val sr = r * a / 255; val sg = g * a / 255; val sb = b * a / 255
                val dst = pixels[y * w + x]
                val da = (dst ushr 24) and 0xFF
                val inv = 255 - a
                val oa = a + da * inv / 255
                val or = sr + ((dst ushr 16) and 0xFF) * inv / 255
                val og = sg + ((dst ushr 8) and 0xFF) * inv / 255
                val ob = sb + (dst and 0xFF) * inv / 255
                pixels[y * w + x] = (oa shl 24) or (or.coerceAtMost(255) shl 16) or (og.coerceAtMost(255) shl 8) or ob.coerceAtMost(255)
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    // -------------------------------------------------------------- Transform / crop

    fun flattenToOpaque(bitmap: Bitmap, color: Int): Bitmap {
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(color); c.drawBitmap(bitmap, 0f, 0f, null)
        return out
    }

    /** Bakes the live preview transform of a layer into its bitmap (around document centre). */
    fun bakeTransform(src: Bitmap, t: LayerTransform, docW: Int, docH: Int): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val cx = docW / 2f; val cy = docH / 2f
        val m = Matrix()
        m.postTranslate(-cx, -cy)
        m.postScale(t.scaleX * (if (t.flipH) -1f else 1f), t.scaleY * (if (t.flipV) -1f else 1f))
        m.postRotate(t.rotation)
        m.postTranslate(cx + t.tx, cy + t.ty)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        c.drawBitmap(src, m, paint)
        return out
    }

    fun flip(src: Bitmap, horizontal: Boolean): Bitmap {
        val m = Matrix().apply { if (horizontal) postScale(-1f, 1f, src.width / 2f, src.height / 2f) else postScale(1f, -1f, src.width / 2f, src.height / 2f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun rotate90(src: Bitmap, clockwise: Boolean): Bitmap {
        val m = Matrix().apply { postRotate(if (clockwise) 90f else -90f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun crop(src: Bitmap, rect: Rect): Bitmap {
        val r = Rect(rect.left.coerceIn(0, src.width - 1), rect.top.coerceIn(0, src.height - 1), rect.right.coerceIn(1, src.width), rect.bottom.coerceIn(1, src.height))
        return Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())
    }

    fun eraseAll(bitmap: Bitmap) {
        bitmap.eraseColor(0)
    }

    fun applyMaskVisibility(mask: Bitmap): Bitmap {
        // white = visible -> returns ARGB mask where alpha = luminance
        val w = mask.width; val h = mask.height
        val px = IntArray(w * h); mask.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val lum = Color.red(px[i])
            px[i] = (0xFF shl 24) or (lum shl 16) or (lum shl 8) or lum
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    fun newWhiteMask(w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }

    /** Draws an image scaled to fit inside a square of side [size] (thumbnails). */
    fun thumbnail(src: Bitmap, size: Int): Bitmap {
        val scale = size.toFloat() / max(src.width, src.height).coerceAtLeast(1)
        val w = max(1, (src.width * scale).toInt()); val h = max(1, (src.height * scale).toInt())
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(src, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun clearPorterDuff(bitmap: Bitmap) {
        Canvas(bitmap).drawColor(0, PorterDuff.Mode.CLEAR)
    }
}
