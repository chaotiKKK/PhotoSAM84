package com.photosam84.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.photosam84.app.domain.model.BlendMode
import com.photosam84.app.domain.model.Layer
import com.photosam84.app.domain.model.LayerKind
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Minimal but real Adobe Photoshop (8BPS) codec.
 * Writer: raw uncompressed layers with RGB + transparency + optional mask.
 * Reader: raw and RLE (PackBits) compressed layers, masks, blend modes, visibility, opacity.
 */
object PsdCodec {

    data class PsdResult(val width: Int, val height: Int, val layers: List<Layer>)

    fun write(out: OutputStream, width: Int, height: Int, layers: List<Layer>, flattened: Bitmap) {
        val raster = layers.filter { it.kind != LayerKind.GROUP && it.bitmap != null && it.visible }
        val layerBlock = ByteArrayOutputStream()
        val ldos = DataOutputStream(layerBlock)

        ldos.writeShort(raster.size)
        for (layer in raster) {
            val bmp = layer.bitmap!!
            // Rect: top, left, bottom, right
            ldos.writeInt(0); ldos.writeInt(0); ldos.writeInt(height); ldos.writeInt(width)
            val hasMask = layer.mask != null
            val channelIds = mutableListOf(-1, 0, 1, 2)
            if (hasMask) channelIds.add(-2)
            ldos.writeShort(channelIds.size)
            for (id in channelIds) {
                ldos.writeShort(id)
                ldos.writeInt(2 + width * height) // 2 bytes compression + raw data
            }
            ldos.writeBytes("8BIM")
            ldos.writeBytes(layer.blendMode.psdKey)
            ldos.writeByte((layer.opacity.coerceIn(0f, 1f) * 255f).toInt())
            ldos.writeByte(if (layer.clipped) 1 else 0)
            ldos.writeByte(if (layer.visible) 0 else 2)
            ldos.writeByte(0)
            val nameBytes = layer.name.toByteArray(Charsets.ISO_8859_1).let {
                if (it.size > 255) it.copyOf(255) else it
            }
            val padLen = (4 - ((1 + nameBytes.size) % 4)) % 4
            val extraLen = 4 + 4 + 1 + nameBytes.size + padLen
            ldos.writeInt(extraLen)
            ldos.writeInt(0) // mask data length
            ldos.writeInt(0) // blending ranges length
            ldos.writeByte(nameBytes.size)
            ldos.write(nameBytes)
            repeat(padLen) { ldos.writeByte(0) }
        }
        // Channel image data
        for (layer in raster) {
            val bmp = layer.bitmap!!
            val pixels = IntArray(width * height)
            bmp.getPixels(pixels, 0, width, 0, 0, width, height)
            // Alpha channel (-1)
            ldos.writeShort(0)
            for (p in pixels) ldos.writeByte((p ushr 24) and 0xFF)
            // R, G, B channels (un-premultiplied for PSD compatibility)
            for (ch in 0..2) {
                ldos.writeShort(0)
                val shift = 16 - ch * 8
                for (p in pixels) {
                    val a = (p ushr 24) and 0xFF
                    val c = (p ushr shift) and 0xFF
                    val straight = if (a == 0) 0 else ((c * 255 + a / 2) / a).coerceAtMost(255)
                    ldos.writeByte(straight)
                }
            }
            if (layer.mask != null) {
                val mp = IntArray(width * height)
                layer.mask!!.getPixels(mp, 0, width, 0, 0, width, height)
                ldos.writeShort(0)
                for (p in mp) ldos.writeByte((p ushr 16) and 0xFF) // red channel as mask grey
            }
        }
        ldos.flush()
        val layerInfoLen = layerBlock.size() + 4 // + global mask length field? handled below
        // layer and mask info = layerInfo(4 + len) + globalLayerMaskInfo(4)
        val layerAndMaskLen = 4 + layerBlock.size() + 4

        val dos = DataOutputStream(out)
        dos.writeBytes("8BPS")
        dos.writeShort(1)
        repeat(6) { dos.writeByte(0) }
        dos.writeShort(3) // RGB composite channels
        dos.writeInt(height)
        dos.writeInt(width)
        dos.writeShort(8)
        dos.writeShort(3) // RGB mode
        dos.writeInt(0) // color mode data
        // Image resources: resolution info (3001 / 0x03ED) for correct DPI
        val res = ByteArrayOutputStream()
        val rd = DataOutputStream(res)
        rd.writeInt(72 * 65536)
        rd.writeShort(1) // h res unit px/inch
        rd.writeShort(1)
        rd.writeInt(72 * 65536)
        rd.writeShort(1)
        rd.writeShort(1)
        rd.flush()
        val resBytes = res.toByteArray()
        dos.writeInt(8 + resBytes.size)
        dos.writeBytes("8BIM")
        dos.writeShort(0x03ED)
        dos.writeByte(0); dos.writeByte(0)
        dos.writeInt(resBytes.size)
        dos.write(resBytes)

        dos.writeInt(layerAndMaskLen)
        dos.writeInt(layerBlock.size())
        dos.write(layerBlock.toByteArray())
        dos.writeInt(0) // global layer mask info
        // Merged image data: raw RGB over white
        dos.writeShort(0)
        val comp = IntArray(width * height)
        flattened.getPixels(comp, 0, width, 0, 0, width, height)
        for (ch in 0..2) {
            val shift = 16 - ch * 8
            for (p in comp) {
                val a = (p ushr 24) and 0xFF
                val c = (p ushr shift) and 0xFF
                dos.writeByte(((c * a + 255 * (255 - a)) / 255).coerceIn(0, 255))
            }
        }
        dos.flush()
    }

    fun read(input: InputStream): PsdResult {
        val dis = DataInputStream(input.buffered())
        val sig = ByteArray(4); dis.readFully(sig)
        require(String(sig, Charsets.US_ASCII) == "8BPS") { "Not a PSD file" }
        val version = dis.readUnsignedShort()
        require(version == 1) { "Unsupported PSD version" }
        dis.skipBytes(6)
        val channels = dis.readUnsignedShort()
        val height = dis.readInt()
        val width = dis.readInt()
        val depth = dis.readUnsignedShort()
        dis.readUnsignedShort() // color mode
        require(depth == 8) { "Only 8-bit PSD files are supported" }
        val colorModeLen = dis.readInt(); dis.skipBytes(colorModeLen)
        val resourcesLen = dis.readInt(); dis.skipBytes(resourcesLen)
        val layerAndMaskLen = dis.readInt()
        if (layerAndMaskLen <= 0) {
            return PsdResult(width, height, listOf(fallbackLayer(dis, width, height, channels)))
        }
        val layerInfoLen = dis.readInt()
        if (layerInfoLen <= 0) return PsdResult(width, height, listOf(fallbackLayer(dis, width, height, channels)))
        val layerCount = kotlin.math.abs(dis.readShort().toInt())
        data class Rec(
            val top: Int, val left: Int, val bottom: Int, val right: Int,
            val channelIds: List<Short>, val channelLens: List<Int>, val blend: BlendMode,
            val opacity: Float, val visible: Boolean, val clipped: Boolean, val name: String
        )
        val recs = ArrayList<Rec>(layerCount)
        for (i in 0 until layerCount) {
            val top = dis.readInt(); val left = dis.readInt(); val bottom = dis.readInt(); val right = dis.readInt()
            val n = dis.readUnsignedShort()
            val ids = ArrayList<Short>(n); val lens = ArrayList<Int>(n)
            repeat(n) { ids.add(dis.readShort()); lens.add(dis.readInt()) }
            val sig2 = ByteArray(4); dis.readFully(sig2)
            val keyBytes = ByteArray(4); dis.readFully(keyBytes)
            val blend = BlendMode.fromPsd(String(keyBytes, Charsets.US_ASCII))
            val opacity = dis.readUnsignedByte() / 255f
            val clipping = dis.readUnsignedByte() != 0
            val flags = dis.readUnsignedByte()
            dis.readUnsignedByte()
            val extraLen = dis.readInt()
            val extra = ByteArray(extraLen); dis.readFully(extra)
            var p = 0
            fun reInt(): Int { val v = ((extra[p].toInt() and 0xFF) shl 24) or ((extra[p + 1].toInt() and 0xFF) shl 16) or ((extra[p + 2].toInt() and 0xFF) shl 8) or (extra[p + 3].toInt() and 0xFF); p += 4; return v }
            val maskLen = reInt(); p += maskLen
            val blendRangesLen = reInt(); p += blendRangesLen
            val nameLen = extra[p].toInt() and 0xFF; p += 1
            val name = String(extra, p, nameLen.coerceAtMost(extraLen - p), Charsets.ISO_8859_1)
            recs.add(Rec(top, left, bottom, right, ids, lens, blend, opacity, (flags and 2) == 0, clipping, name))
        }
        val layers = ArrayList<Layer>()
        for (rec in recs) {
            val w = rec.right - rec.left
            val h = rec.bottom - rec.top
            // Read channel data regardless
            val chData = HashMap<Short, ByteArray>()
            for (idx in rec.channelIds.indices) {
                val id = rec.channelIds[idx]
                val len = rec.channelLens[idx]
                val startAvail = len
                val startPos = len - 2
                val compShort = dis.readUnsignedShort()
                val remain = len - 2
                if (w <= 0 || h <= 0 || (rec.top == 0 && rec.bottom == 0)) {
                    dis.skipBytes(remain); continue
                }
                when (compShort) {
                    0 -> { val b = ByteArray(remain); dis.readFully(b); chData[id] = b }
                    1 -> {
                        val rowCounts = IntArray(h) { dis.readUnsignedShort() }
                        val outBuf = ByteArray(w * h)
                        for (y in 0 until h) {
                            val row = ByteArray(w)
                            var x = 0
                            val end = rowCounts[y]
                            var used = 0
                            while (used < end && x < w) {
                                val n = dis.readByte().toInt()
                                used++
                                when {
                                    n >= 0 -> {
                                        val cnt = n + 1
                                        for (k in 0 until cnt) {
                                            val b = dis.readByte().toInt() and 0xFF; used++
                                            if (x < w) row[x++] = b.toByte()
                                        }
                                    }
                                    n > -128 -> {
                                        val cnt = 1 - n
                                        val b = dis.readByte(); used++
                                        repeat(cnt) { if (x < w) row[x++] = b }
                                    }
                                }
                            }
                            while (used < end) { dis.readByte(); used++ }
                            System.arraycopy(row, 0, outBuf, y * w, w)
                        }
                        chData[id] = outBuf
                    }
                    else -> { dis.skipBytes(remain); }
                }
            }
            if (w <= 0 || h <= 0) continue
            if (rec.name.startsWith("</") || rec.name == "<Layer group>") continue
            val anyData = chData[0] != null || chData[1] != null || chData[2] != null
            if (!anyData) continue
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(w * h)
            val r = chData[0]; val g = chData[1]; val b = chData[2]; val a = chData[-1]
            for (i in 0 until w * h) {
                val av = if (a != null) a[i].toInt() and 0xFF else 255
                val rv = if (r != null) r[i].toInt() and 0xFF else 0
                val gv = if (g != null) g[i].toInt() and 0xFF else 0
                val bv = if (b != null) b[i].toInt() and 0xFF else 0
                val pr = (rv * av + 127) / 255
                val pg = (gv * av + 127) / 255
                val pb = (bv * av + 127) / 255
                pixels[i] = (av shl 24) or (pr shl 16) or (pg shl 8) or pb
            }
            val sub = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawBitmap(sub, rec.left.toFloat(), rec.top.toFloat(), null)
            sub.recycle()
            var mask: Bitmap? = null
            val mData = chData[-2]
            if (mData != null) {
                val mbmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val mp = IntArray(w * h)
                for (i in 0 until w * h) {
                    val v = mData[i].toInt() and 0xFF
                    mp[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
                mbmp.setPixels(mp, 0, w, 0, 0, w, h)
                val mFull = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val mc = Canvas(mFull)
                mc.drawColor(0xFFFFFFFF.toInt())
                mc.drawBitmap(mbmp, rec.left.toFloat(), rec.top.toFloat(), null)
                mbmp.recycle()
                mask = mFull
            }
            layers.add(
                Layer(
                    id = UUID.randomUUID().toString(),
                    name = rec.name.ifBlank { "Layer" },
                    visible = rec.visible,
                    opacity = rec.opacity,
                    blendMode = rec.blend,
                    bitmap = bmp,
                    mask = mask,
                    clipped = rec.clipped
                )
            )
        }
        return PsdResult(width, height, layers)
    }

    private fun fallbackLayer(dis: DataInputStream, width: Int, height: Int, channels: Int): Layer {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val comp = dis.readUnsignedShort()
        if (comp == 0 && channels >= 3) {
            val r = ByteArray(width * height); val g = ByteArray(width * height); val b = ByteArray(width * height)
            dis.readFully(r); dis.readFully(g); dis.readFully(b)
            val px = IntArray(width * height) { i ->
                (0xFF shl 24) or ((r[i].toInt() and 0xFF) shl 16) or ((g[i].toInt() and 0xFF) shl 8) or (b[i].toInt() and 0xFF)
            }
            bmp.setPixels(px, 0, width, 0, 0, width, height)
        }
        return Layer(id = UUID.randomUUID().toString(), name = "PSD Composite", bitmap = bmp)
    }

    /** Composite a flattened bitmap from layer bitmaps (ignores filters) - used as PSD merged preview. */
    fun flatten(width: Int, height: Int, layers: List<Layer>): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        for (layer in layers) {
            if (!layer.visible || layer.kind == LayerKind.GROUP) continue
            val bmp = layer.bitmap ?: continue
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            paint.alpha = (layer.opacity * 255).toInt()
            when (layer.blendMode) {
                BlendMode.MULTIPLY -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                BlendMode.SCREEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                BlendMode.OVERLAY -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
                BlendMode.DARKEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DARKEN)
                BlendMode.LIGHTEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
                BlendMode.DIFFERENCE -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.XOR)
                else -> {}
            }
            c.drawBitmap(bmp, 0f, 0f, paint)
        }
        return out
    }
}
