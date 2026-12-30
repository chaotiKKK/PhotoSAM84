package com.photosam84.app.ai

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Fully offline, on-device subject cutout.
 * Grows a background region from all border pixels using colour-distance region growing,
 * then produces a feathered alpha mask (white = keep subject, black = remove background).
 * No network, no model download, typical runtime well below 3 s on mid-range devices.
 */
object OfflineCutout {

    fun cutoutMask(source: Bitmap, tolerance: Int = 42): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // For speed on very large images, compute region on a downscaled grid.
        val step = if (w * h > 6_000_000) 2 else 1
        val gw = (w + step - 1) / step
        val gh = (h + step - 1) / step
        val tol = tolerance.coerceIn(4, 120) * 3

        val background = BooleanArray(gw * gh)
        val queue = IntArray(gw * gh)
        var head = 0
        var tail = 0

        fun gridColor(gx: Int, gy: Int): Int = pixels[(gy * step).coerceAtMost(h - 1) * w + (gx * step).coerceAtMost(w - 1)]

        fun colorDist(a: Int, b: Int): Int =
            abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

        // Reference background colour: average of the border pixels.
        var refR = 0L; var refG = 0L; var refB = 0L; var refN = 0L
        fun addRef(c: Int) { refR += Color.red(c); refG += Color.green(c); refB += Color.blue(c); refN++ }
        for (x in 0 until gw) { addRef(gridColor(x, 0)); addRef(gridColor(x, gh - 1)) }
        for (y in 0 until gh) { addRef(gridColor(0, y)); addRef(gridColor(gw - 1, y)) }
        val ref = Color.rgb((refR / refN).toInt(), (refG / refN).toInt(), (refB / refN).toInt())
        // A background pixel must resemble its neighbour AND the border background. The second rule
        // stops the region from creeping along soft anti-aliased subject edges into the subject.
        val refTol = tol * 3 / 2

        fun push(gx: Int, gy: Int, fromColor: Int) {
            val i = gy * gw + gx
            if (background[i]) return
            val c = gridColor(gx, gy)
            if (colorDist(c, fromColor) <= tol && colorDist(c, ref) <= refTol) {
                background[i] = true
                queue[tail++] = i
            }
        }

        // Seed from every border pixel.
        for (x in 0 until gw) { push(x, 0, gridColor(x, 0)); push(x, gh - 1, gridColor(x, gh - 1)) }
        for (y in 0 until gh) { push(0, y, gridColor(0, y)); push(gw - 1, y, gridColor(gw - 1, y)) }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % gw
            val y = idx / gw
            val c = gridColor(x, y)
            if (x > 0) push(x - 1, y, c)
            if (x < gw - 1) push(x + 1, y, c)
            if (y > 0) push(x, y - 1, c)
            if (y < gh - 1) push(x, y + 1, c)
        }

        // Build full-resolution mask: subject = white, background = black.
        val maskPixels = IntArray(w * h)
        for (y in 0 until h) {
            val gy = y / step
            for (x in 0 until w) {
                val gx = x / step
                val isBg = background[gy * gw + gx]
                maskPixels[y * w + x] = if (isBg) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        // Soften mask edges (3x3 box blur on luminance)
        val soft = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0
                for (dy in -1..1) {
                    val yy = (y + dy).coerceIn(0, h - 1)
                    for (dx in -1..1) {
                        val xx = (x + dx).coerceIn(0, w - 1)
                        sum += (maskPixels[yy * w + xx] ushr 16) and 0xFF
                    }
                }
                val v = sum / 9
                soft[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(soft, 0, w, 0, 0, w, h)
        return out
    }
}
