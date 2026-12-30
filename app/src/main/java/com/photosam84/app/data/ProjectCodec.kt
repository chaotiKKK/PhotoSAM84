package com.photosam84.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.photosam84.app.domain.model.BlendMode
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.DocumentKind
import com.photosam84.app.domain.model.FilterType
import com.photosam84.app.domain.model.FontChoice
import com.photosam84.app.domain.model.Layer
import com.photosam84.app.domain.model.LayerKind
import com.photosam84.app.domain.model.SmartFilter
import com.photosam84.app.domain.model.TextData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Native project format ".pforge": a zip with document metadata + PNG layers and masks. */
object ProjectCodec {

    fun save(file: File, doc: Document) {
        file.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            val root = JSONObject()
            root.put("version", 1)
            root.put("name", doc.name)
            root.put("width", doc.width)
            root.put("height", doc.height)
            root.put("dpi", doc.dpi)
            root.put("kind", doc.kind.name)
            root.put("activeLayerId", doc.activeLayerId ?: "")
            root.put("sourceText", doc.sourceText ?: "")
            root.put("backgroundArgb", doc.backgroundArgb)
            val arr = JSONArray()
            doc.layers.forEachIndexed { index, layer ->
                val o = JSONObject()
                o.put("id", layer.id)
                o.put("name", layer.name)
                o.put("kind", layer.kind.name)
                o.put("visible", layer.visible)
                o.put("opacity", layer.opacity.toDouble())
                o.put("blend", layer.blendMode.name)
                o.put("clipped", layer.clipped)
                o.put("maskEnabled", layer.maskEnabled)
                o.put("effectsEnabled", layer.effectsEnabled)
                o.put("isBackground", layer.isBackground)
                val filters = JSONArray()
                layer.smartFilters.forEach { f ->
                    val fo = JSONObject()
                    fo.put("id", f.id)
                    fo.put("type", f.type.name)
                    fo.put("enabled", f.enabled)
                    val vals = JSONObject()
                    f.values.forEach { (k, v) -> vals.put(k, v.toDouble()) }
                    fo.put("values", vals)
                    filters.put(fo)
                }
                o.put("filters", filters)
                layer.textData?.let { t ->
                    val to = JSONObject()
                    to.put("text", t.text)
                    to.put("font", t.font.name)
                    to.put("fontSize", t.fontSize.toDouble())
                    to.put("color", t.color)
                    to.put("letterSpacing", t.letterSpacing.toDouble())
                    to.put("lineHeight", t.lineHeight.toDouble())
                    to.put("align", t.align)
                    to.put("outlineWidth", t.outlineWidth.toDouble())
                    to.put("outlineColor", t.outlineColor)
                    to.put("shadow", t.shadow)
                    to.put("bold", t.bold)
                    to.put("italic", t.italic)
                    to.put("x", t.x.toDouble())
                    to.put("y", t.y.toDouble())
                    o.put("textData", to)
                }
                arr.put(o)
                layer.bitmap?.let { bmp ->
                    zip.putNextEntry(ZipEntry("layer_$index.png"))
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
                    zip.closeEntry()
                }
                layer.mask?.let { m ->
                    zip.putNextEntry(ZipEntry("mask_$index.png"))
                    m.compress(Bitmap.CompressFormat.PNG, 100, zip)
                    zip.closeEntry()
                }
                o.put("hasBitmap", layer.bitmap != null)
                o.put("hasMask", layer.mask != null)
            }
            root.put("layers", arr)
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }

    fun load(file: File): Document {
        ZipFile(file).use { zip ->
            val root = JSONObject(zip.getInputStream(zip.getEntry("project.json")).bufferedReader().readText())
            val width = root.getInt("width")
            val height = root.getInt("height")
            val layers = ArrayList<Layer>()
            val arr = root.getJSONArray("layers")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id", UUID.randomUUID().toString())
                val kind = runCatching { LayerKind.valueOf(o.optString("kind", "RASTER")) }.getOrDefault(LayerKind.RASTER)
                val layer = Layer(
                    id = id,
                    name = o.optString("name", "Layer"),
                    kind = kind,
                    visible = o.optBoolean("visible", true),
                    opacity = o.optDouble("opacity", 1.0).toFloat(),
                    blendMode = runCatching { BlendMode.valueOf(o.optString("blend", "NORMAL")) }.getOrDefault(BlendMode.NORMAL),
                    clipped = o.optBoolean("clipped", false),
                    maskEnabled = o.optBoolean("maskEnabled", true),
                    effectsEnabled = o.optBoolean("effectsEnabled", true),
                    isBackground = o.optBoolean("isBackground", false)
                )
                val filters = o.optJSONArray("filters")
                if (filters != null) {
                    for (j in 0 until filters.length()) {
                        val fo = filters.getJSONObject(j)
                        val type = runCatching { FilterType.valueOf(fo.getString("type")) }.getOrNull() ?: continue
                        val vals = HashMap<String, Float>()
                        val vo = fo.optJSONObject("values")
                        if (vo != null) {
                            val keys = vo.keys()
                            while (keys.hasNext()) { val k = keys.next(); vals[k] = vo.getDouble(k).toFloat() }
                        }
                        layer.smartFilters.add(
                            SmartFilter(
                                id = fo.optString("id", UUID.randomUUID().toString()),
                                type = type,
                                values = if (vals.isEmpty()) type.params.associate { it.key to it.default } else vals,
                                enabled = fo.optBoolean("enabled", true)
                            )
                        )
                    }
                }
                o.optJSONObject("textData")?.let { t ->
                    layer.textData = TextData(
                        text = t.optString("text", ""),
                        font = runCatching { FontChoice.valueOf(t.optString("font", "SANS")) }.getOrDefault(FontChoice.SANS),
                        fontSize = t.optDouble("fontSize", 96.0).toFloat(),
                        color = t.optInt("color", 0xFF101820.toInt()),
                        letterSpacing = t.optDouble("letterSpacing", 0.0).toFloat(),
                        lineHeight = t.optDouble("lineHeight", 1.2).toFloat(),
                        align = t.optInt("align", 0),
                        outlineWidth = t.optDouble("outlineWidth", 0.0).toFloat(),
                        outlineColor = t.optInt("outlineColor", 0xFF000000.toInt()),
                        shadow = t.optBoolean("shadow", false),
                        bold = t.optBoolean("bold", false),
                        italic = t.optBoolean("italic", false),
                        x = t.optDouble("x", 0.0).toFloat(),
                        y = t.optDouble("y", 0.0).toFloat()
                    )
                }
                zip.getEntry("layer_$i.png")?.let { e ->
                    layer.bitmap = BitmapFactory.decodeStream(zip.getInputStream(e))
                }
                zip.getEntry("mask_$i.png")?.let { e ->
                    layer.mask = BitmapFactory.decodeStream(zip.getInputStream(e))
                }
                layers.add(layer)
            }
            val doc = Document(
                name = root.optString("name", "Project"),
                width = width,
                height = height,
                dpi = root.optInt("dpi", 72),
                kind = runCatching { DocumentKind.valueOf(root.optString("kind", "IMAGE")) }.getOrDefault(DocumentKind.IMAGE),
                layers = layers,
                activeLayerId = root.optString("activeLayerId").takeIf { it.isNotEmpty() } ?: layers.lastOrNull()?.id,
                sourceText = root.optString("sourceText").takeIf { it.isNotEmpty() },
                backgroundArgb = root.optInt("backgroundArgb", 0xFFFFFFFF.toInt())
            )
            // increase versions so renderers upload fresh textures
            layers.forEach { it.bitmapVersion++; it.maskVersion++; it.filterVersion++ }
            return doc
        }
    }
}
