package com.photosam84.app.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.DocumentKind
import com.photosam84.app.domain.model.FontChoice
import com.photosam84.app.domain.model.Layer
import com.photosam84.app.domain.model.LayerKind
import com.photosam84.app.domain.model.TextData
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepository @Inject constructor(private val context: Context) {

    private val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
    private val autosaveDir = File(context.filesDir, "autosave").apply { mkdirs() }
    private val autosaveFile = File(autosaveDir, "autosave.pforge")

    // ---------------------------------------------------------------- New document

    fun newDocument(name: String, width: Int, height: Int, dpi: Int, bgArgb: Int?): Document {
        val doc = Document(
            name = name.ifBlank { "Untitled" },
            width = width.coerceIn(16, 12000),
            height = height.coerceIn(16, 12000),
            dpi = dpi.coerceIn(36, 1200),
            kind = DocumentKind.IMAGE,
            backgroundArgb = bgArgb ?: 0
        )
        if (bgArgb != null) {
            val bg = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            bg.eraseColor(bgArgb)
            doc.layers.add(Layer(id = UUID.randomUUID().toString(), name = "Background", bitmap = bg, isBackground = true))
        } else {
            val empty = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            doc.layers.add(Layer(id = UUID.randomUUID().toString(), name = "Layer 1", bitmap = empty))
        }
        doc.activeLayerId = doc.layers.last().id
        return doc
    }

    // ---------------------------------------------------------------- Import

    fun displayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    fun openUri(uri: Uri, hintName: String? = null): Document {
        val name = hintName ?: displayName(uri) ?: "Imported"
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: ""
        val lower = name.lowercase()
        return when {
            mime == "application/pdf" || lower.endsWith(".pdf") -> importPdf(uri, 0, name)
            lower.endsWith(".pforge") -> ProjectCodec.load(copyUriToTemp(uri))
            lower.endsWith(".psd") || mime.contains("photoshop") -> importPsd(uri, name)
            mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".csv") || lower.endsWith(".log") ->
                importText(uri, name)
            else -> importImage(uri, name)
        }
    }

    fun importImage(uri: Uri, name: String): Document {
        val bmp = decodeBitmap(uri)
        val doc = Document(
            name = name.substringBeforeLast('.').ifBlank { "Image" },
            width = bmp.width,
            height = bmp.height,
            dpi = 72,
            kind = DocumentKind.IMAGE,
            backgroundArgb = 0
        )
        val layer = Layer(id = UUID.randomUUID().toString(), name = "Background", bitmap = bmp, isBackground = true)
        doc.layers.add(layer)
        doc.activeLayerId = layer.id
        return doc
    }

    private fun decodeBitmap(uri: Uri): Bitmap {
        val resolver = context.contentResolver
        // First pass: bounds only, to decide on downsampling very large images.
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } }
        var sample = 1
        val maxPixels = 40_000_000L
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            var w = opts.outWidth.toLong(); var h = opts.outHeight.toLong()
            while (w * h > maxPixels) { sample *= 2; w /= 2; h /= 2 }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
        if (bmp != null) return makeOpaqueIfNeeded(bmp, opts.outWidth, opts.outHeight, sample)
        // Fallback (HEIC on some devices, exotic formats): ImageDecoder handles HEIF, GIF first frame etc.
        val source = android.graphics.ImageDecoder.createSource(resolver, uri)
        val decoded = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            var w = info.size.width.toLong(); var h = info.size.height.toLong()
            var s = 1
            while (w * h > maxPixels) { s *= 2; w /= 2; h /= 2 }
            if (s > 1) decoder.setTargetSampleSize(s)
        }
        return makeOpaqueIfNeeded(decoded, decoded.width, decoded.height, 1)
    }

    /** BitmapFactory decodes JPG without alpha as opaque, ensure ARGB_8888 (mutable for drawing). */
    private fun makeOpaqueIfNeeded(bmp: Bitmap, origW: Int, origH: Int, sample: Int): Bitmap {
        if (bmp.config == Bitmap.Config.ARGB_8888 && bmp.isMutable) return bmp
        val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
        if (copy != null) { bmp.recycle(); return copy }
        return bmp
    }

    private fun importPsd(uri: Uri, name: String): Document {
        val result = context.contentResolver.openInputStream(uri)!!.use { PsdCodec.read(it) }
        val doc = Document(
            name = name.substringBeforeLast('.').ifBlank { "PSD" },
            width = result.width,
            height = result.height,
            dpi = 72,
            kind = DocumentKind.IMAGE
        )
        if (result.layers.isEmpty()) {
            doc.layers.add(Layer(id = UUID.randomUUID().toString(), name = "Layer 1", bitmap = Bitmap.createBitmap(result.width, result.height, Bitmap.Config.ARGB_8888)))
        } else {
            doc.layers.addAll(result.layers)
        }
        doc.activeLayerId = doc.layers.lastOrNull { it.kind != LayerKind.GROUP }?.id ?: doc.layers.last().id
        return doc
    }

    fun importPdf(uri: Uri, pageIndex: Int, name: String): Document {
        val resolver = context.contentResolver
        var pfd: ParcelFileDescriptor? = null
        val doc = try {
            pfd = resolver.openFileDescriptor(uri, "r")!!
            val renderer = PdfRenderer(pfd)
            val count = renderer.pageCount
            val idx = pageIndex.coerceIn(0, count - 1)
            val page = renderer.openPage(idx)
            // Render at ~200 dpi-equivalent, capped to 3000px on the long edge.
            val targetW = minOf(2480, maxOf(1200, (page.width * 2.2f).toInt()))
            val scale = targetW.toFloat() / page.width.toFloat()
            val bw = (page.width * scale).toInt().coerceAtLeast(1)
            val bh = (page.height * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            page.render(bmp, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            renderer.close()
            Document(
                name = name.substringBeforeLast('.').ifBlank { "PDF" },
                width = bw,
                height = bh,
                dpi = 150,
                kind = DocumentKind.PDF,
                pdfPageCount = count,
                pdfPageIndex = idx,
                backgroundArgb = 0xFFFFFFFF.toInt()
            ).also { d ->
                d.layers.add(Layer(id = UUID.randomUUID().toString(), name = "Page ${idx + 1}", bitmap = bmp, isBackground = true))
                d.activeLayerId = d.layers.last().id
            }
        } finally {
            runCatching { pfd?.close() }
        }
        return doc
    }

    fun importText(uri: Uri, name: String): Document {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }.take(200_000)
        return createTextDocument(name.substringBeforeLast('.').ifBlank { "Text" }, text)
    }

    fun createTextDocument(name: String, text: String): Document {
        val doc = Document(
            name = name,
            width = 1240,
            height = 1754,
            dpi = 150,
            kind = DocumentKind.TEXT,
            sourceText = text,
            backgroundArgb = 0xFFFFFFFF.toInt()
        )
        val bg = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val bgLayer = Layer(id = UUID.randomUUID().toString(), name = "Paper", bitmap = bg, isBackground = true)
        doc.layers.add(bgLayer)
        val textLayer = Layer(id = UUID.randomUUID().toString(), name = "Text", kind = LayerKind.TEXT)
        textLayer.textData = TextData(
            text = text,
            font = FontChoice.SANS,
            fontSize = 44f,
            color = 0xFF101820.toInt(),
            lineHeight = 1.35f,
            x = 90f,
            y = 120f
        )
        doc.layers.add(textLayer)
        doc.activeLayerId = textLayer.id
        return doc
    }

    // ---------------------------------------------------------------- Export

    fun exportImage(doc: Document, composite: Bitmap, format: String, quality: Int, watermark: String?): File {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val ext = when (format.uppercase()) {
            "JPG", "JPEG" -> "jpg"; "WEBP" -> "webp"; "PSD" -> "psd"; "PDF" -> "pdf"; "TXT" -> "txt"; "PFORGE" -> "pforge"; else -> "png"
        }
        val safeName = doc.name.replace(Regex("[^A-Za-z0-9_\\- ]"), "_").ifBlank { "PhotoSAM84" }
        val file = File(outDir, "$safeName.$ext")

        when (format.uppercase()) {
            "PSD" -> FileOutputStream(file).use { PsdCodec.write(it, doc.width, doc.height, doc.layers, composite) }
            "PDF" -> writePdf(file, doc, composite)
            "TXT" -> file.writeText(compositeText(doc))
            "PFORGE" -> ProjectCodec.save(file, doc)
            else -> {
                var bmp = composite
                if (watermark != null && watermark.isNotBlank()) {
                    bmp = composite.copy(Bitmap.Config.ARGB_8888, true)
                    val c = Canvas(bmp)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(150, 255, 255, 255)
                        textSize = maxOf(28f, bmp.width / 28f)
                        typeface = Typeface.DEFAULT_BOLD
                        setShadowLayer(4f, 0f, 0f, Color.argb(160, 0, 0, 0))
                    }
                    val tw = p.measureText(watermark)
                    c.drawText(watermark, bmp.width - tw - bmp.width * 0.03f, bmp.height - bmp.height * 0.03f, p)
                }
                val fmt = when (format.uppercase()) {
                    "JPG", "JPEG" -> Bitmap.CompressFormat.JPEG
                    "WEBP" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                    else -> Bitmap.CompressFormat.PNG
                }
                val flat = if (fmt == Bitmap.CompressFormat.JPEG) {
                    val bg = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bg); c.drawColor(Color.WHITE); c.drawBitmap(bmp, 0f, 0f, null); bg
                } else bmp
                file.outputStream().use { flat.compress(fmt, quality.coerceIn(1, 100), it) }
            }
        }
        return file
    }

    private fun compositeText(doc: Document): String {
        if (!doc.sourceText.isNullOrEmpty()) return doc.sourceText!!
        return doc.layers.filter { it.kind == LayerKind.TEXT }.joinToString("\n\n") { it.textData?.text ?: "" }
    }

    private fun writePdf(file: File, doc: Document, composite: Bitmap) {
        val pdf = PdfDocument()
        val dpi = doc.dpi.coerceAtLeast(36)
        val pageW = maxOf(1, (doc.width * 72f / dpi).toInt())
        val pageH = maxOf(1, (doc.height * 72f / dpi).toInt())
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val c = page.canvas
        c.drawColor(Color.WHITE)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(composite, Rect(0, 0, composite.width, composite.height), Rect(0, 0, pageW, pageH), paint)
        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
    }

    /** Saves an exported file into the public Downloads collection (API 29+ MediaStore). */
    fun publishToDownloads(file: File, mime: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PhotoSAM84")
        }
        return runCatching {
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            uri
        }.getOrNull()
    }

    fun mimeFor(format: String): String = when (format.uppercase()) {
        "JPG", "JPEG" -> "image/jpeg"; "PNG" -> "image/png"; "WEBP" -> "image/webp"
        "PSD" -> "image/vnd.adobe.photoshop"; "PDF" -> "application/pdf"; "TXT" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun shareUri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    // ---------------------------------------------------------------- Autosave / projects

    fun autosave(doc: Document) {
        runCatching { ProjectCodec.save(autosaveFile, doc) }
    }

    fun hasAutosave(): Boolean = autosaveFile.exists() && autosaveFile.length() > 0

    fun loadAutosave(): Document? = runCatching { ProjectCodec.load(autosaveFile) }.getOrNull()

    fun openProjectFile(file: File): Document = ProjectCodec.load(file)

    fun clearAutosave() { runCatching { autosaveFile.delete() } }

    fun projectsDir(): File = File(context.filesDir, "projects").apply { mkdirs() }

    fun saveProject(name: String, doc: Document): File {
        val safe = name.replace(Regex("[^A-Za-z0-9_\\- ]"), "_").ifBlank { "project" }
        val f = File(projectsDir(), "$safe.pforge")
        ProjectCodec.save(f, doc)
        return f
    }

    private fun copyUriToTemp(uri: Uri): File {
        val tmp = File(context.cacheDir, "import_${System.currentTimeMillis()}.pforge")
        context.contentResolver.openInputStream(uri)!!.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
        return tmp
    }
}
