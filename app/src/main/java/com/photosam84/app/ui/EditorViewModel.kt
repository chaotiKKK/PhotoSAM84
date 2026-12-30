package com.photosam84.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.photosam84.app.R
import com.photosam84.app.ai.OfflineCutout
import com.photosam84.app.data.DocumentRepository
import com.photosam84.app.data.RecentsStore
import com.photosam84.app.data.SettingsStore
import com.photosam84.app.domain.model.BlendMode
import com.photosam84.app.domain.model.BrushSettings
import com.photosam84.app.domain.model.BrushType
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.DocumentKind
import com.photosam84.app.domain.model.FilterType
import com.photosam84.app.domain.model.LookPresets
import com.photosam84.app.domain.model.FontChoice
import com.photosam84.app.domain.model.GradientType
import com.photosam84.app.domain.model.HistoryUi
import com.photosam84.app.domain.model.Layer
import com.photosam84.app.domain.model.LayerKind
import com.photosam84.app.domain.model.LayerTransform
import com.photosam84.app.domain.model.LayerUi
import com.photosam84.app.domain.model.RecentItem
import com.photosam84.app.domain.model.ShapeType
import com.photosam84.app.domain.model.SmartFilter
import com.photosam84.app.domain.model.TextData
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.domain.model.isSelectionTool
import com.photosam84.app.editor.EditorSession
import com.photosam84.app.tools.CpuTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

data class TextEditorState(val layerId: String, val data: TextData, val isDocumentText: Boolean = false)

data class ExportState(val exporting: Boolean = false, val lastUri: Uri? = null, val lastFile: java.io.File? = null)

data class EditorUiState(
    val hasDoc: Boolean = false,
    val docName: String = "",
    val docWidth: Int = 0,
    val docHeight: Int = 0,
    val docDpi: Int = 72,
    val docKind: DocumentKind = DocumentKind.IMAGE,
    val pdfPageCount: Int = 0,
    val pdfPageIndex: Int = 0,
    val layers: List<LayerUi> = emptyList(),
    val activeLayerId: String? = null,
    val activeLayerHasMask: Boolean = true,
    val activeLayerIsText: Boolean = false,
    val activeLayerHasTransform: Boolean = false,
    val activeLayerFilters: List<SmartFilter> = emptyList(),
    val tool: Tool = Tool.BRUSH,
    val brush: BrushSettings = BrushSettings(),
    val primaryColor: Int = 0xFF101820.toInt(),
    val secondaryColor: Int = 0xFFFFFFFF.toInt(),
    val fillTolerance: Int = 32,
    val shapeType: ShapeType = ShapeType.RECT,
    val gradientType: GradientType = GradientType.LINEAR,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val history: List<HistoryUi> = emptyList(),
    val historyIndex: Int = -1,
    val snapshots: List<Pair<Long, String>> = emptyList(),
    val zoomPercent: Int = 100,
    val rotation: Float = 0f,
    val hasSelection: Boolean = false,
    val cropRect: RectF? = null,
    val dragOverlay: RectF? = null,
    val lassoOverlay: List<Pair<Float, Float>> = emptyList(),
    val loupeVisible: Boolean = false,
    val loupeX: Float = 0f,
    val loupeY: Float = 0f,
    val loupeBitmap: Bitmap? = null,
    val loupeColor: Int = Color.BLACK,
    val textEditor: TextEditorState? = null,
    val showTextDocEditor: Boolean = false,
    val clonePicking: Boolean = false,
    val favoriteFilters: Set<FilterType> = emptySet(),
    val recentFilters: List<FilterType> = emptyList(),
    val showSuccessMsg: String? = null
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    application: Application,
    private val repository: DocumentRepository,
    private val session: EditorSession,
    private val settings: SettingsStore,
    private val recents: RecentsStore
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private val _panelRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val panelRequests: SharedFlow<String> = _panelRequests

    private val _quickMenu = MutableSharedFlow<Pair<Float, Float>>(extraBufferCapacity = 2)
    val quickMenu: SharedFlow<Pair<Float, Float>> = _quickMenu

    val hover = MutableStateFlow(Triple(false, 0f, 0f))

    private val appContext = application.applicationContext

    val editorSession: EditorSession get() = session

    // ---------------------------------------------------------------- History

    private data class HistoryEntry(val id: Long, val label: String, val undo: () -> Unit, val redo: () -> Unit)

    private val history = ArrayList<HistoryEntry>()
    private var historyIndex = -1
    private var nextHistoryId = 1L
    private val snapshots = ArrayList<Pair<Long, String>>()

    private var thumbCache = HashMap<String, Pair<Int, Bitmap>>()
    private var autosaveJob: Job? = null
    private var filterEditOld: SmartFilter? = null
    private var filterEditLayerId: String? = null
    private var cropDragMode = 0 // 0 new, 1 move, 2 resize
    private var cropDragLastX = 0f
    private var cropDragLastY = 0f
    private var cropStartRect: RectF? = null
    private var openedFromIntentUri: Uri? = null

    init {
        wireSession()
    }

    private fun wireSession() {
        session.onUndo = { undo() }
        session.onRedo = { redo() }
        session.onQuickMenu = { x, y -> _quickMenu.tryEmit(x to y) }
        session.onColorPicked = { color ->
            if (color != -1) {
                session.primaryColor = color
                session.brush = session.brush // no-op
                refresh()
            }
        }
        session.onCloneSourcePicked = { x, y ->
            session.cloneSourceX = x; session.cloneSourceY = y
            session.clonePicking = false
            refresh()
            toast(getString(R.string.msg_clone_source_set))
        }
        session.onLoupe = { x, y, bmp, color ->
            if (bmp != null) {
                _state.value = _state.value.copy(
                    loupeVisible = true, loupeX = x, loupeY = y, loupeBitmap = bmp,
                    loupeColor = if (color != -1) color else _state.value.loupeColor
                )
            }
        }
        session.onLoupeEnd = {
            _state.value = _state.value.copy(loupeVisible = false, loupeBitmap = null)
        }
        session.onStrokeCommitted = { layerId, before, maskTarget ->
            val doc = session.doc
            val layer = doc?.layerById(layerId)
            if (layer != null) {
                val after = if (maskTarget) layer.mask else layer.bitmap
                if (after != null && before !== after) {
                    pushHistory(
                        getString(if (maskTarget) R.string.history_mask_stroke else R.string.history_brush_stroke),
                        undo = {
                            if (maskTarget) { layer.mask = before; layer.maskVersion++ }
                            else { layer.bitmap = before; layer.bitmapVersion++ }
                            session.requestRender()
                        },
                        redo = {
                            if (maskTarget) { layer.mask = after; layer.maskVersion++ }
                            else { layer.bitmap = after; layer.bitmapVersion++ }
                            session.requestRender()
                        }
                    )
                }
            }
        }
        session.onViewChanged = { scale, rot ->
            val doc = session.doc
            val z = if (doc != null) (scale * 100f).toInt().coerceAtLeast(1) else 100
            _state.value = _state.value.copy(zoomPercent = z, rotation = rot)
        }
        session.onPanelSwipe = { edge ->
            val panel = when (edge) {
                "left" -> "tools"
                "right" -> "layers"
                else -> "adjust"
            }
            _panelRequests.tryEmit(panel)
        }
        session.onHover = { x, y, active -> hover.value = if (active) Triple(true, x, y) else Triple(false, 0f, 0f) }
        session.onDragUpdate = { x0, y0, x1, y1 -> onDragUpdate(x0, y0, x1, y1) }
        session.onDragResult = { x0, y0, x1, y1 -> onDragResult(x0, y0, x1, y1) }
        session.onLassoResult = { pts -> onLasso(pts) }
        session.onTapCanvas = { x, y -> onTapCanvas(x, y) }
        session.onTransformGesture = { dx, dy, scaleF, rotD -> onTransformGesture(dx, dy, scaleF, rotD) }
        session.stylusOnly = settings.stylusOnly
        session.invertGestures = settings.invertGestures
        session.haptics = settings.haptics
        session.snapRotation = settings.snapRotation
    }

    private fun getString(resId: Int): String = appContext.getString(resId)

    private fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    // ---------------------------------------------------------------- Document lifecycle

    fun openDocument(doc: Document) {
        history.clear()
        historyIndex = -1
        snapshots.clear()
        thumbCache.clear()
        session.resetForNewDocument(doc)
        session.brush = BrushSettings(
            size = if (doc.width >= 3000) 90f else 48f,
            pressureSize = session.brush.pressureSize,
            pressureOpacity = session.brush.pressureOpacity
        )
        session.tool = Tool.BRUSH
        session.requestRender()
        session.fitToScreen()
        refresh()
        scheduleAutosave()
    }

    fun openUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val doc = withContext(Dispatchers.IO) { repository.openUri(uri) }
                doc.sourceUri = uri.toString()
                openDocument(doc)
                recordRecent(doc)
            } catch (e: Exception) {
                toast(getString(R.string.error_open_failed) + ": " + (e.message ?: ""))
            }
        }
    }

    fun changePdfPage(page: Int) {
        val doc = session.doc ?: return
        val uriStr = doc.sourceUri ?: return
        viewModelScope.launch {
            try {
                val newDoc = withContext(Dispatchers.IO) {
                    repository.importPdf(Uri.parse(uriStr), page, doc.name + ".pdf")
                }
                newDoc.sourceUri = uriStr
                newDoc.pdfPageIndex = page
                openDocument(newDoc)
            } catch (e: Exception) {
                toast(getString(R.string.error_open_failed))
            }
        }
    }

    private fun recordRecent(doc: Document) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val composite = session.renderer?.captureComposite() ?: doc.layers.lastOrNull { it.bitmap != null }?.bitmap
                val thumb = composite?.let { CpuTools.thumbnail(it, 320) }
                val saved = File_stub.saveProject(repository, doc)
                val thumbPath = thumb?.let { recents.saveThumb(saved.absolutePath, it) }
                recents.add(
                    RecentItem(
                        name = doc.name, path = saved.absolutePath, kind = "PFORGE", timestamp = System.currentTimeMillis(),
                        width = doc.width, height = doc.height, thumbPath = thumbPath
                    )
                )
            }
        }
    }

    fun saveOnPause() {
        val doc = session.doc ?: return
        viewModelScope.launch(Dispatchers.IO) { runCatching { repository.autosave(doc) } }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(2500)
            val doc = session.doc ?: return@launch
            withContext(Dispatchers.IO) { runCatching { repository.autosave(doc) } }
        }
    }

    // ---------------------------------------------------------------- UI state refresh

    fun refresh() {
        val doc = session.doc ?: run {
            _state.value = EditorUiState()
            return
        }
        val active = doc.activeLayer()
        val layerUis = doc.layers.map { l ->
            val thumb = thumbFor(l)
            LayerUi(
                id = l.id, name = l.name, kind = l.kind, visible = l.visible, opacity = l.opacity,
                blendMode = l.blendMode, hasMask = l.mask != null, maskEnabled = l.maskEnabled,
                clipped = l.clipped, filterCount = l.smartFilters.size, isBackground = l.isBackground,
                textData = l.textData, isActive = l.id == active?.id, thumbnail = thumb
            )
        }
        val prev = _state.value
        _state.value = prev.copy(
            hasDoc = true,
            docName = doc.name, docWidth = doc.width, docHeight = doc.height, docDpi = doc.dpi,
            docKind = doc.kind, pdfPageCount = doc.pdfPageCount, pdfPageIndex = doc.pdfPageIndex,
            layers = layerUis,
            activeLayerId = active?.id,
            activeLayerHasMask = active?.mask != null,
            activeLayerIsText = active?.kind == LayerKind.TEXT,
            activeLayerHasTransform = active != null && !active.transform.isIdentity,
            activeLayerFilters = active?.smartFilters?.toList() ?: emptyList(),
            tool = session.tool,
            brush = session.brush,
            primaryColor = session.primaryColor,
            secondaryColor = session.secondaryColor,
            fillTolerance = session.fillTolerance,
            shapeType = session.shapeType,
            gradientType = session.gradientType,
            canUndo = historyIndex >= 0,
            canRedo = historyIndex < history.size - 1,
            history = history.map { HistoryUi(it.id, it.label) },
            historyIndex = historyIndex,
            snapshots = snapshots.toList(),
            zoomPercent = (session.renderer?.view?.scale ?: 1f).let { (it * 100f).toInt().coerceAtLeast(1) },
            rotation = session.renderer?.view?.rotationDeg ?: 0f,
            hasSelection = session.selection != null,
            textEditor = prev.textEditor,
            showTextDocEditor = prev.showTextDocEditor,
            clonePicking = session.clonePicking,
            cropRect = prev.cropRect
        )
    }

    private fun thumbFor(l: Layer): Bitmap? {
        val bmp = l.bitmap ?: return null
        val cached = thumbCache[l.id]
        if (cached != null && cached.first == l.bitmapVersion) return cached.second
        val thumb = runCatching { CpuTools.thumbnail(bmp, 96) }.getOrNull() ?: return null
        thumbCache[l.id] = l.bitmapVersion to thumb
        return thumb
    }

    private fun pushHistory(label: String, undo: () -> Unit, redo: () -> Unit) {
        while (history.size > historyIndex + 1) {
            val removed = history.removeAt(history.size - 1)
            snapshots.removeAll { it.first == removed.id }
        }
        val entry = HistoryEntry(nextHistoryId++, label, undo, redo)
        history.add(entry)
        if (history.size > 120) {
            val removed = history.removeAt(0)
            snapshots.removeAll { it.first == removed.id }
            snapshots.replaceAll { (id, name) -> id to name }
        }
        historyIndex = history.size - 1
        refresh()
        session.requestRender()
        scheduleAutosave()
    }

    private fun stepUndo(): Boolean {
        if (historyIndex < 0) return false
        val e = history[historyIndex]
        runCatching { e.undo() }
        historyIndex--
        refresh()
        session.requestRender()
        return true
    }

    private fun stepRedo(): Boolean {
        if (historyIndex >= history.size - 1) return false
        historyIndex++
        val e = history[historyIndex]
        runCatching { e.redo() }
        refresh()
        session.requestRender()
        return true
    }

    fun undo() {
        if (stepUndo()) toast(getString(R.string.msg_undo))
    }

    fun redo() {
        if (stepRedo()) toast(getString(R.string.msg_redo))
    }

    fun jumpToHistory(index: Int) {
        val target = index.coerceIn(-1, history.size - 1)
        while (historyIndex > target) stepUndo()
        while (historyIndex < target) stepRedo()
        session.requestRender()
    }

    fun addSnapshot(name: String) {
        if (historyIndex < 0) {
            pushHistory(getString(R.string.history_snapshot) + ": $name", undo = {}, redo = {})
        } else {
            // Mark current step and add a named marker
            pushHistory(getString(R.string.history_snapshot) + ": $name", undo = {}, redo = {})
        }
        val id = history.last().id
        snapshots.add(id to name)
        refresh()
        scheduleAutosave()
    }

    fun restoreSnapshot(historyId: Long) {
        val idx = history.indexOfFirst { it.id == historyId }
        if (idx >= 0) jumpToHistory(idx)
        toast(getString(R.string.msg_snapshot_restored))
    }

    // ---------------------------------------------------------------- Tools / settings mutators

    fun selectTool(tool: Tool) {
        if (session.tool == tool) return
        session.tool = tool
        session.clonePicking = false
        if (tool != Tool.CROP) {
            _state.value = _state.value.copy(cropRect = null, dragOverlay = null, lassoOverlay = emptyList())
        } else {
            val doc = session.doc
            if (doc != null) {
                _state.value = _state.value.copy(cropRect = RectF(doc.width * 0.1f, doc.height * 0.1f, doc.width * 0.9f, doc.height * 0.9f))
            }
        }
        if (tool == Tool.TRANSFORM) {
            val doc = session.doc
            if (doc != null) {
                _state.value = _state.value.copy(cropRect = null)
            }
        }
        refresh()
    }

    fun setBrush(transform: (BrushSettings) -> BrushSettings) {
        session.brush = transform(session.brush)
        session.pressureSize = session.brush.pressureSize
        session.pressureOpacity = session.brush.pressureOpacity
        refresh()
    }

    fun setPrimaryColor(color: Int) {
        session.primaryColor = color
        refresh()
    }

    fun swapColors() {
        val p = session.primaryColor
        session.primaryColor = session.secondaryColor
        session.secondaryColor = p
        refresh()
    }

    fun setSecondaryColor(color: Int) {
        session.secondaryColor = color
        refresh()
    }

    fun setTolerance(v: Int) { session.fillTolerance = v; refresh() }
    fun setShapeType(s: ShapeType) { session.shapeType = s; refresh() }
    fun setGradientType(g: GradientType) { session.gradientType = g; refresh() }

    // ---------------------------------------------------------------- Layer operations

    private fun activeLayer(): Layer? = session.doc?.activeLayer()

    private fun bump(layer: Layer, bitmap: Boolean = true, mask: Boolean = false, filter: Boolean = false) {
        if (bitmap) layer.bitmapVersion++
        if (mask) layer.maskVersion++
        if (filter) layer.filterVersion++
    }

    fun selectLayer(id: String) {
        val doc = session.doc ?: return
        doc.activeLayerId = id
        refresh()
    }

    fun addLayer() {
        val doc = session.doc ?: return
        val bmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val layer = Layer(id = UUID.randomUUID().toString(), name = "Layer ${doc.layers.size + 1}", bitmap = bmp)
        val prevActive = doc.activeLayerId
        val insertAt = (doc.layers.indexOfFirst { it.id == prevActive }.takeIf { it >= 0 } ?: (doc.layers.size - 1)) + 1
        synchronized(session.lock) {
            doc.layers.add(insertAt, layer)
            doc.activeLayerId = layer.id
        }
        pushHistory(
            getString(R.string.history_add_layer),
            undo = { synchronized(session.lock) { doc.layers.remove(layer); doc.activeLayerId = prevActive }; session.renderer?.purgeUnusedLayers() },
            redo = { synchronized(session.lock) { doc.layers.add(insertAt, layer); doc.activeLayerId = layer.id } }
        )
    }

    fun duplicateLayer(id: String? = null) {
        val doc = session.doc ?: return
        val layerId = id ?: doc.activeLayerId ?: return
        val src = doc.layerById(layerId) ?: return
        val origId = layerId
        val copyBmp = src.bitmap?.copy(Bitmap.Config.ARGB_8888, true)
        val copyMask = src.mask?.copy(Bitmap.Config.ARGB_8888, true)
        val copy = Layer(
            id = UUID.randomUUID().toString(), name = src.name + " " + getString(R.string.copy_suffix), kind = src.kind,
            visible = src.visible, opacity = src.opacity, blendMode = src.blendMode, bitmap = copyBmp, mask = copyMask,
            maskEnabled = src.maskEnabled, clipped = src.clipped, textData = src.textData
        )
        copy.smartFilters = src.smartFilters.map { it.copy(id = UUID.randomUUID().toString()) }.toMutableList()
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        synchronized(session.lock) {
            doc.layers.add(idx + 1, copy)
            doc.activeLayerId = copy.id
        }
        pushHistory(
            getString(R.string.history_duplicate_layer),
            undo = { synchronized(session.lock) { doc.layers.remove(copy); doc.activeLayerId = origId }; session.renderer?.purgeUnusedLayers() },
            redo = { synchronized(session.lock) { doc.layers.add(idx + 1, copy); doc.activeLayerId = copy.id } }
        )
    }

    fun deleteLayer(id: String? = null) {
        val doc = session.doc ?: return
        val layerId = id ?: doc.activeLayerId ?: return
        if (doc.layers.size <= 1) { toast(getString(R.string.msg_last_layer)); return }
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx < 0) return
        val layer = doc.layers[idx]
        val prevActive = doc.activeLayerId
        synchronized(session.lock) {
            doc.layers.removeAt(idx)
            doc.activeLayerId = doc.layers.getOrNull((idx - 1).coerceAtLeast(0))?.id
        }
        session.renderer?.purgeUnusedLayers()
        pushHistory(
            getString(R.string.history_delete_layer),
            undo = { synchronized(session.lock) { doc.layers.add(idx.coerceAtMost(doc.layers.size), layer); doc.activeLayerId = prevActive } },
            redo = { synchronized(session.lock) { doc.layers.remove(layer); doc.activeLayerId = doc.layers.getOrNull((idx - 1).coerceAtLeast(0))?.id }; session.renderer?.purgeUnusedLayers() }
        )
    }

    fun mergeDown(id: String? = null) {
        val doc = session.doc ?: return
        val layerId = id ?: doc.activeLayerId ?: return
        val idx = doc.layers.indexOfFirst { it.id == layerId }
        if (idx <= 0) { toast(getString(R.string.msg_no_layer_below)); return }
        val top = doc.layers[idx]
        val bottom = doc.layers[idx - 1]
        val bottomBmp = bottom.bitmap ?: return
        val topBmp = top.bitmap ?: return
        val beforeBottom = bottomBmp.copy(Bitmap.Config.ARGB_8888, true)
        val merged = bottomBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(merged)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        paint.alpha = (top.opacity * 255).toInt()
        when (top.blendMode) {
            BlendMode.MULTIPLY -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            BlendMode.SCREEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            BlendMode.OVERLAY -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            BlendMode.DARKEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DARKEN)
            BlendMode.LIGHTEN -> paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
            else -> {}
        }
        canvas.drawBitmap(topBmp, 0f, 0f, paint)
        val prevActive = doc.activeLayerId
        synchronized(session.lock) {
            bottom.bitmap = merged
            bump(bottom)
            top.visible = false
            doc.layers.removeAt(idx)
            doc.layers.remove(top)
            doc.activeLayerId = bottom.id
        }
        session.renderer?.purgeUnusedLayers()
        pushHistory(
            getString(R.string.history_merge_down),
            undo = {
                synchronized(session.lock) {
                    bottom.bitmap = beforeBottom; bump(bottom)
                    top.visible = true
                    doc.layers.add(idx, top)
                    doc.activeLayerId = prevActive
                }
            },
            redo = {
                synchronized(session.lock) {
                    bottom.bitmap = merged; bump(bottom)
                    doc.layers.remove(top)
                    doc.activeLayerId = bottom.id
                }
                session.renderer?.purgeUnusedLayers()
            }
        )
    }

    fun renameLayer(id: String, name: String) {
        val layer = session.doc?.layerById(id) ?: return
        if (name.isBlank() || layer.name == name) return
        val old = layer.name
        layer.name = name
        pushHistory(getString(R.string.history_rename_layer), undo = { layer.name = old }, redo = { layer.name = name })
    }

    fun moveLayer(fromIndex: Int, toIndex: Int) {
        val doc = session.doc ?: return
        if (fromIndex == toIndex || fromIndex !in doc.layers.indices || toIndex !in doc.layers.indices) return
        val prev = doc.layers.toMutableList()
        val next = doc.layers.toMutableList()
        val item = next.removeAt(fromIndex)
        next.add(toIndex, item)
        synchronized(session.lock) { doc.layers = next }
        pushHistory(
            getString(R.string.history_reorder_layers),
            undo = { synchronized(session.lock) { doc.layers = prev.toMutableList() } },
            redo = { synchronized(session.lock) { doc.layers = next.toMutableList() } }
        )
    }

    fun setLayerVisibility(id: String, visible: Boolean) {
        val layer = session.doc?.layerById(id) ?: return
        val old = layer.visible
        layer.visible = visible
        pushHistory(getString(R.string.history_visibility), undo = { layer.visible = old }, redo = { layer.visible = visible })
    }

    fun toggleLayerVisibility(id: String) {
        val layer = session.doc?.layerById(id) ?: return
        setLayerVisibility(id, !layer.visible)
    }

    private var opacityDragStart: Float? = null
    private var opacityDragLayerId: String? = null

    fun setLayerOpacity(id: String, opacity: Float, commit: Boolean) {
        val layer = session.doc?.layerById(id) ?: return
        if (!commit) {
            if (opacityDragLayerId != id) { opacityDragLayerId = id; opacityDragStart = layer.opacity }
            layer.opacity = opacity.coerceIn(0f, 1f)
            _state.value = _state.value.copy(layers = _state.value.layers.map { if (it.id == id) it.copy(opacity = layer.opacity) else it })
            session.requestRender()
            return
        }
        val old = opacityDragStart ?: layer.opacity
        val newVal = layer.opacity
        opacityDragStart = null; opacityDragLayerId = null
        if (old != newVal) {
            pushHistory(getString(R.string.history_opacity), undo = { layer.opacity = old; refresh(); session.requestRender() }, redo = { layer.opacity = newVal; refresh(); session.requestRender() })
        } else {
            refresh()
        }
    }

    fun applyTextDocumentCancel() {
        _state.value = _state.value.copy(showTextDocEditor = false)
    }

    fun setLayerBlendMode(id: String, mode: BlendMode) {
        val layer = session.doc?.layerById(id) ?: return
        val old = layer.blendMode
        layer.blendMode = mode
        pushHistory(getString(R.string.history_blend_mode), undo = { layer.blendMode = old }, redo = { layer.blendMode = mode })
    }

    fun setLayerClipped(id: String, clipped: Boolean) {
        val layer = session.doc?.layerById(id) ?: return
        val old = layer.clipped
        layer.clipped = clipped
        pushHistory(getString(R.string.history_clipping), undo = { layer.clipped = old }, redo = { layer.clipped = clipped })
    }

    fun toggleMaskEnabled(id: String) {
        val layer = session.doc?.layerById(id) ?: return
        val old = layer.maskEnabled
        layer.maskEnabled = !old
        pushHistory(getString(R.string.history_mask_toggle), undo = { layer.maskEnabled = old }, redo = { layer.maskEnabled = !old })
    }

    fun toggleEffectsEnabled(id: String) {
        val layer = session.doc?.layerById(id) ?: return
        val old = layer.effectsEnabled
        layer.effectsEnabled = !old
        layer.filterVersion++
        pushHistory(getString(R.string.history_effects_toggle), undo = { layer.effectsEnabled = old; layer.filterVersion++ }, redo = { layer.effectsEnabled = !old; layer.filterVersion++ })
    }

    fun addMask(id: String? = null) {
        val doc = session.doc ?: return
        val layer = doc.layerById(id ?: doc.activeLayerId ?: return) ?: return
        if (layer.mask != null) return
        val mask = CpuTools.newWhiteMask(doc.width, doc.height)
        layer.mask = mask
        layer.maskVersion++
        pushHistory(
            getString(R.string.history_add_mask),
            undo = { layer.mask = null; layer.maskVersion++ },
            redo = { layer.mask = mask; layer.maskVersion++ }
        )
    }

    fun removeMask(id: String? = null) {
        val doc = session.doc ?: return
        val layer = doc.layerById(id ?: doc.activeLayerId ?: return) ?: return
        val old = layer.mask ?: return
        layer.mask = null
        layer.maskVersion++
        pushHistory(
            getString(R.string.history_remove_mask),
            undo = { layer.mask = old; layer.maskVersion++ },
            redo = { layer.mask = null; layer.maskVersion++ }
        )
    }

    fun importLayerFromUri(uri: Uri) {
        val doc = session.doc ?: return
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching { repository.importImage(uri, "import") }.getOrNull()
            } ?: run { toast(getString(R.string.error_open_failed)); return@launch }
            val src = imported.layers.firstOrNull()?.bitmap ?: return@launch
            val bmp = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val scale = minOf(doc.width.toFloat() / src.width, doc.height.toFloat() / src.height)
            val dw = src.width * scale; val dh = src.height * scale
            canvas.drawBitmap(src, null, RectF((doc.width - dw) / 2f, (doc.height - dh) / 2f, (doc.width + dw) / 2f, (doc.height + dh) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
            val layer = Layer(id = UUID.randomUUID().toString(), name = imported.name, bitmap = bmp)
            val prevActive = doc.activeLayerId
            synchronized(session.lock) {
                doc.layers.add(layer)
                doc.activeLayerId = layer.id
            }
            pushHistory(
                getString(R.string.history_import_layer),
                undo = { synchronized(session.lock) { doc.layers.remove(layer); doc.activeLayerId = prevActive }; session.renderer?.purgeUnusedLayers() },
                redo = { synchronized(session.lock) { doc.layers.add(layer); doc.activeLayerId = layer.id } }
            )
        }
    }

    // ---------------------------------------------------------------- Smart filters

    fun addFilter(type: FilterType) {
        val layer = activeLayer() ?: return
        val filter = SmartFilter(id = UUID.randomUUID().toString(), type = type)
        layer.smartFilters.add(filter)
        layer.filterVersion++
        val recent = (listOf(type) + _state.value.recentFilters.filter { it != type }).take(6)
        _state.value = _state.value.copy(recentFilters = recent)
        pushHistory(
            getString(R.string.history_add_filter) + ": " + getString(type.titleRes),
            undo = { layer.smartFilters.remove(filter); layer.filterVersion++ },
            redo = { layer.smartFilters.add(filter); layer.filterVersion++ }
        )
    }

    fun removeFilter(layerId: String, filterId: String) {
        val layer = session.doc?.layerById(layerId) ?: return
        val idx = layer.smartFilters.indexOfFirst { it.id == filterId }
        if (idx < 0) return
        val filter = layer.smartFilters[idx]
        layer.smartFilters.removeAt(idx)
        layer.filterVersion++
        pushHistory(
            getString(R.string.history_remove_filter),
            undo = { layer.smartFilters.add(idx.coerceAtMost(layer.smartFilters.size), filter); layer.filterVersion++ },
            redo = { layer.smartFilters.remove(filter); layer.filterVersion++ }
        )
    }

    fun toggleFilter(layerId: String, filterId: String) {
        val layer = session.doc?.layerById(layerId) ?: return
        val filter = layer.smartFilters.firstOrNull { it.id == filterId } ?: return
        val old = filter.enabled
        replaceFilter(layer, filter.copy(enabled = !old), record = true, label = getString(R.string.history_toggle_filter))
    }

    private fun replaceFilter(layer: Layer, newFilter: SmartFilter, record: Boolean, label: String) {
        val idx = layer.smartFilters.indexOfFirst { it.id == newFilter.id }
        if (idx < 0) return
        val old = layer.smartFilters[idx]
        layer.smartFilters[idx] = newFilter
        layer.filterVersion++
        if (record) {
            pushHistory(
                label,
                undo = { layer.smartFilters[idx] = old; layer.filterVersion++ },
                redo = { layer.smartFilters[idx] = newFilter; layer.filterVersion++ }
            )
        } else {
            refresh()
            session.requestRender()
        }
    }

    fun beginFilterEdit(layerId: String, filterId: String) {
        val layer = session.doc?.layerById(layerId) ?: return
        val f = layer.smartFilters.firstOrNull { it.id == filterId } ?: return
        filterEditOld = f
        filterEditLayerId = layerId
    }

    fun updateFilterValue(layerId: String, filterId: String, key: String, value: Float) {
        val layer = session.doc?.layerById(layerId) ?: return
        val f = layer.smartFilters.firstOrNull { it.id == filterId } ?: return
        val updated = f.withValue(key, value)
        layer.smartFilters[layer.smartFilters.indexOfFirst { it.id == filterId }] = updated
        layer.filterVersion++
        refresh()
        session.requestRender()
    }

    fun endFilterEdit(layerId: String, filterId: String) {
        val old = filterEditOld
        val layer = session.doc?.layerById(layerId)
        val current = layer?.smartFilters?.firstOrNull { it.id == filterId }
        filterEditOld = null
        if (old != null && layer != null && current != null && old != current) {
            val idx = layer.smartFilters.indexOfFirst { it.id == filterId }
            if (idx >= 0) {
                // Keep the new value applied; the history entry only records how to go back and forth.
                pushHistory(
                    getString(R.string.history_adjust_filter) + ": " + getString(current.type.titleRes),
                    undo = { layer.smartFilters[idx] = old; layer.filterVersion++ },
                    redo = { layer.smartFilters[idx] = current; layer.filterVersion++ }
                )
            }
        }
    }

    /** Applies a complete look: replaces the layer filter stack with the preset stack (undoable). */
    fun applyLook(index: Int) {
        val layer = activeLayer() ?: return
        val preset = LookPresets.ALL.getOrNull(index) ?: return
        val old = layer.smartFilters.toList()
        val added = preset.filters.map { (type, overrides) ->
            SmartFilter(
                id = UUID.randomUUID().toString(),
                type = type,
                values = type.params.associate { it.key to (overrides[it.key] ?: it.default) }
            )
        }
        layer.smartFilters.clear()
        layer.smartFilters.addAll(added)
        layer.filterVersion++
        val newList = added.toList()
        pushHistory(
            getString(R.string.history_add_filter) + ": " + getString(preset.nameRes),
            undo = { layer.smartFilters.clear(); layer.smartFilters.addAll(old); layer.filterVersion++ },
            redo = { layer.smartFilters.clear(); layer.smartFilters.addAll(newList); layer.filterVersion++ }
        )
        toast(getString(preset.nameRes))
    }

    fun toggleFavorite(type: FilterType) {
        val favs = _state.value.favoriteFilters
        _state.value = _state.value.copy(favoriteFilters = if (type in favs) favs - type else favs + type)
    }

    fun clearFilters(layerId: String) {
        val layer = session.doc?.layerById(layerId) ?: return
        if (layer.smartFilters.isEmpty()) return
        val old = layer.smartFilters.toList()
        layer.smartFilters.clear()
        layer.filterVersion++
        pushHistory(
            getString(R.string.history_clear_filters),
            undo = { layer.smartFilters.addAll(old); layer.filterVersion++ },
            redo = { layer.smartFilters.clear(); layer.filterVersion++ }
        )
    }

    // ---------------------------------------------------------------- Selection

    private fun setSelection(mask: Bitmap?, label: String) {
        val old = session.selection
        val oldVersion = session.selectionVersion
        session.selection = mask
        session.selectionVersion++
        refresh()
        session.requestRender()
        if (mask != null) toast(label)
    }

    fun clearSelection() {
        if (session.selection == null) return
        setSelection(null, getString(R.string.msg_selection_cleared))
    }

    fun selectAll() {
        val doc = session.doc ?: return
        val mask = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        mask.eraseColor(0xFFFFFFFF.toInt())
        setSelection(mask, getString(R.string.msg_selection_all))
    }

    fun invertSelection() {
        val doc = session.doc ?: return
        val cur = session.selection
        val mask = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(mask)
        if (cur == null) {
            c.drawColor(Color.WHITE)
        } else {
            c.drawColor(Color.WHITE)
            val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
            // current mask alpha -> invert
            c.saveLayer(null, null)
            c.drawColor(Color.WHITE)
            c.drawBitmap(cur, 0f, 0f, Paint())
            c.restore()
            // simpler invert: alpha of cur removed from white
            mask.eraseColor(Color.WHITE)
            val inv = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
            inv.eraseColor(Color.WHITE)
            val ci = Canvas(inv)
            ci.drawBitmap(cur, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            setSelection(inv, getString(R.string.msg_selection_inverted))
            return
        }
        setSelection(mask, getString(R.string.msg_selection_inverted))
    }

    private fun onLasso(points: List<Pair<Float, Float>>) {
        val doc = session.doc ?: return
        if (points.size < 3) return
        val mask = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(mask)
        val path = Path()
        path.moveTo(points[0].first, points[0].second)
        for (i in 1 until points.size) path.lineTo(points[i].first, points[i].second)
        path.close()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL })
        setSelection(mask, getString(R.string.msg_selection_made))
    }

    private fun onTapCanvas(x: Float, y: Float) {
        val doc = session.doc ?: return
        val tool = session.tool
        when (tool) {
            Tool.FILL -> fillAt(x, y)
            Tool.WAND -> {
                val layer = activeLayer() ?: return
                val bmp = layer.bitmap ?: return
                viewModelScope.launch {
                    val mask = withContext(Dispatchers.Default) {
                        runCatching { CpuTools.magicWandMask(bmp, x.toInt(), y.toInt(), session.fillTolerance) }.getOrNull()
                    }
                    if (mask != null) setSelection(mask, getString(R.string.msg_selection_made))
                }
            }
            Tool.AI_CUTOUT -> {
                val layer = activeLayer() ?: return
                val bmp = layer.bitmap ?: return
                viewModelScope.launch {
                    toast(getString(R.string.msg_ai_working))
                    val mask = withContext(Dispatchers.Default) { runCatching { OfflineCutout.cutoutMask(bmp) }.getOrNull() }
                    if (mask != null) {
                        val oldMask = layer.mask
                        val oldEnabled = layer.maskEnabled
                        layer.mask = mask
                        layer.maskEnabled = true
                        layer.maskVersion++
                        pushHistory(
                            getString(R.string.history_ai_cutout),
                            undo = { layer.mask = oldMask; layer.maskEnabled = oldEnabled; layer.maskVersion++ },
                            redo = { layer.mask = mask; layer.maskEnabled = true; layer.maskVersion++ }
                        )
                        toast(getString(R.string.msg_ai_done))
                    } else {
                        toast(getString(R.string.msg_ai_failed))
                    }
                }
            }
            Tool.TEXT -> {
                val layer = Layer(
                    id = UUID.randomUUID().toString(),
                    name = getString(R.string.layer_text_name),
                    kind = LayerKind.TEXT,
                    bitmap = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
                )
                val data = TextData(
                    text = "",
                    fontSize = if (doc.width > 2000) (doc.width / 22f) else 84f,
                    color = session.primaryColor or (0xFF shl 24),
                    x = x.coerceIn(24f, doc.width - 200f),
                    y = y.coerceIn(24f, doc.height - 120f)
                )
                layer.textData = data
                val prevActive = doc.activeLayerId
                synchronized(session.lock) {
                    doc.layers.add(layer)
                    doc.activeLayerId = layer.id
                }
                _state.value = _state.value.copy(textEditor = TextEditorState(layer.id, data))
            }
            else -> {}
        }
    }

    // ---------------------------------------------------------------- Drag tools: shapes, gradients, selection, crop

    private fun onDragUpdate(x0: Float, y0: Float, x1: Float, y1: Float) {
        when (session.tool) {
            Tool.SELECT_RECT, Tool.SELECT_ELLIPSE, Tool.SHAPE, Tool.GRADIENT ->
                _state.value = _state.value.copy(dragOverlay = RectF(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1)))
            Tool.CROP -> updateCropDrag(x0, y0, x1, y1, final = false)
            Tool.LASSO -> _state.value = _state.value.copy(lassoOverlay = _state.value.lassoOverlay + (x1 to y1))
            else -> {}
        }
    }

    private fun updateCropDrag(x0: Float, y0: Float, x1: Float, y1: Float, final: Boolean) {
        val doc = session.doc ?: return
        val rect = _state.value.cropRect ?: RectF(0f, 0f, doc.width.toFloat(), doc.height.toFloat())
        if (x0 == 0f && y0 == 0f && x1 == 0f && y1 == 0f) return
        // start of drag
        if (!final && cropDragLastX == x0 && cropDragLastY == y0 && cropStartRect == null) {
            cropStartRect = RectF(rect)
            cropDragLastX = x1; cropDragLastY = y1
            return
        }
        val handle = 110f
        val start = cropStartRect ?: RectF(rect)
        val nearCorner = listOf(
            start.left to start.top, start.right to start.top, start.left to start.bottom, start.right to start.bottom
        ).any { (cx, cy) -> kotlin.math.hypot(cx - x0, cy - y0) < handle }
        val inside = start.contains(x0, y0)
        val newRect: RectF
        if (nearCorner) {
            // resize: move the nearest corner towards current point
            newRect = RectF(start)
            val corners = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)
            var best = 0; var bestD = Float.MAX_VALUE
            corners.forEachIndexed { i, (cx, cy) ->
                val px = if (cx == 0) start.left else start.right
                val py = if (cy == 0) start.top else start.bottom
                val d = kotlin.math.hypot(px - x0, py - y0)
                if (d < bestD) { bestD = d; best = i }
            }
            when (best) {
                0 -> { newRect.left = x1; newRect.top = y1 }
                1 -> { newRect.right = x1; newRect.top = y1 }
                2 -> { newRect.left = x1; newRect.bottom = y1 }
                else -> { newRect.right = x1; newRect.bottom = y1 }
            }
        } else if (inside) {
            val dx = x1 - x0; val dy = y1 - y0
            newRect = RectF(start)
            newRect.offset(dx, dy)
            cropDragLastX = x1; cropDragLastY = y1
            // fall through to clamp
        } else {
            newRect = RectF(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
        }
        // normalize and clamp
        val l = minOf(newRect.left, newRect.right).coerceIn(0f, doc.width.toFloat())
        val r = maxOf(newRect.left, newRect.right).coerceIn(0f, doc.width.toFloat())
        val t = minOf(newRect.top, newRect.bottom).coerceIn(0f, doc.height.toFloat())
        val b = maxOf(newRect.top, newRect.bottom).coerceIn(0f, doc.height.toFloat())
        val norm = RectF(l, t, r.coerceAtLeast(l + 16f).coerceAtMost(doc.width.toFloat()), b.coerceAtLeast(t + 16f).coerceAtMost(doc.height.toFloat()))
        _state.value = _state.value.copy(cropRect = norm)
        if (final) { cropStartRect = null; cropDragLastX = 0f; cropDragLastY = 0f }
    }

    private fun onDragResult(x0: Float, y0: Float, x1: Float, y1: Float) {
        val doc = session.doc ?: return
        val tool = session.tool
        when (tool) {
            Tool.SELECT_RECT, Tool.SELECT_ELLIPSE -> {
                val l = minOf(x0, x1).toInt().coerceIn(0, doc.width - 1)
                val r = maxOf(x0, x1).toInt().coerceIn(1, doc.width)
                val t = minOf(y0, y1).toInt().coerceIn(0, doc.height - 1)
                val b = maxOf(y0, y1).toInt().coerceIn(1, doc.height)
                _state.value = _state.value.copy(dragOverlay = null)
                if (r - l < 3 || b - t < 3) { clearSelection(); return }
                val mask = Bitmap.createBitmap(doc.width, doc.height, Bitmap.Config.ARGB_8888)
                val c = Canvas(mask)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                if (tool == Tool.SELECT_RECT) c.drawRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat(), paint)
                else c.drawOval(RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()), paint)
                setSelection(mask, getString(R.string.msg_selection_made))
            }
            Tool.SHAPE -> {
                _state.value = _state.value.copy(dragOverlay = null)
                if (kotlin.math.hypot(x1 - x0, y1 - y0) < 4f) return
                val layer = activeLayer() ?: return
                val bmp = layer.bitmap ?: return
                val before = bmp.copy(Bitmap.Config.ARGB_8888, true)
                val strokeW = (session.brush.size * 0.25f).coerceIn(2f, 60f)
                CpuTools.drawShape(bmp, session.shapeType, x0, y0, x1, y1, session.primaryColor, session.secondaryColor, strokeW)
                bump(layer)
                pushBitmapHistory(layer, before, getString(R.string.history_shape))
            }
            Tool.GRADIENT -> {
                _state.value = _state.value.copy(dragOverlay = null)
                if (kotlin.math.hypot(x1 - x0, y1 - y0) < 4f) onTapCanvas(x0, y0)
                val layer = activeLayer() ?: return
                val bmp = layer.bitmap ?: return
                val before = bmp.copy(Bitmap.Config.ARGB_8888, true)
                CpuTools.drawGradient(bmp, session.gradientType, x0, y0, x1, y1, session.primaryColor, session.secondaryColor)
                bump(layer)
                pushBitmapHistory(layer, before, getString(R.string.history_gradient))
            }
            Tool.CROP -> updateCropDrag(x0, y0, x1, y1, final = true)
            else -> {}
        }
    }

    private fun pushBitmapHistory(layer: Layer, before: Bitmap, label: String) {
        val after = layer.bitmap ?: return
        // capture `after` as the mutated bitmap; undo swaps back
        val afterRef = after
        // layer.bitmap may be replaced by later ops, so restore explicitly
        val beforeCopy = before
        pushHistory(
            label,
            undo = { layer.bitmap = beforeCopy; layer.bitmapVersion++; session.requestRender() },
            redo = { layer.bitmap = afterRef; layer.bitmapVersion++; session.requestRender() }
        )
    }

    /** Fill bucket: called from the tool option bar (tap on canvas would also work). */
    fun fillAt(x: Float, y: Float) {
        val layer = activeLayer() ?: return
        val bmp = layer.bitmap ?: return
        val before = bmp.copy(Bitmap.Config.ARGB_8888, true)
        val changed = CpuTools.floodFill(bmp, x.toInt(), y.toInt(), session.primaryColor, session.fillTolerance)
        if (changed) {
            bump(layer)
            pushBitmapHistory(layer, before, getString(R.string.history_fill))
        }
    }

    fun fillSelectionOrAll() {
        val doc = session.doc ?: return
        fillAt(doc.width / 2f, doc.height / 2f)
    }

    // ---------------------------------------------------------------- Text layers

    fun editActiveText() {
        val layer = activeLayer() ?: return
        val doc = session.doc ?: return
        if (layer.kind != LayerKind.TEXT) return
        val data = layer.textData ?: return
        _state.value = _state.value.copy(textEditor = TextEditorState(layer.id, data))
    }

    fun openTextDocEditor() {
        if (session.doc?.kind == DocumentKind.TEXT) _state.value = _state.value.copy(showTextDocEditor = true)
    }

    fun updateTextEditor(data: TextData) {
        val st = _state.value.textEditor ?: return
        _state.value = _state.value.copy(textEditor = st.copy(data = data))
    }

    fun cancelTextEditor() {
        val st = _state.value.textEditor ?: return
        // If the layer is still empty (newly created), remove it
        val doc = session.doc
        val layer = doc?.layerById(st.layerId)
        if (layer != null && (layer.textData?.text.isNullOrEmpty()) && _state.value.layers.any { it.id == layer.id && it.name == getString(R.string.layer_text_name) }) {
            synchronized(session.lock) { doc.layers.remove(layer) }
            doc?.let { d -> d.activeLayerId = d.layers.lastOrNull { it.kind != LayerKind.GROUP }?.id }
            session.renderer?.purgeUnusedLayers()
        }
        _state.value = _state.value.copy(textEditor = null)
        refresh()
    }

    fun applyTextEditor() {
        val st = _state.value.textEditor ?: return
        val doc = session.doc ?: return
        val layer = doc.layerById(st.layerId) ?: return
        val data = st.data
        val before = layer.bitmap?.copy(Bitmap.Config.ARGB_8888, true)
        val oldData = layer.textData
        val rendered = CpuTools.renderText(doc.width, doc.height, data)
        layer.textData = data
        layer.bitmap = rendered
        layer.bitmapVersion++
        layer.name = data.text.lineSequence().firstOrNull()?.take(24)?.ifBlank { getString(R.string.layer_text_name) } ?: getString(R.string.layer_text_name)
        _state.value = _state.value.copy(textEditor = null)
        pushHistory(
            getString(R.string.history_text),
            undo = {
                layer.textData = oldData
                if (before != null) layer.bitmap = before
                layer.bitmapVersion++
                refresh(); session.requestRender()
            },
            redo = {
                layer.textData = data
                layer.bitmap = rendered
                layer.bitmapVersion++
                refresh(); session.requestRender()
            }
        )
    }

    fun applyTextDocument(newText: String) {
        val doc = session.doc ?: return
        val oldText = doc.sourceText
        doc.sourceText = newText
        val textLayer = doc.layers.firstOrNull { it.kind == LayerKind.TEXT }
        if (textLayer != null) {
            val data = (textLayer.textData ?: TextData()).copy(text = newText)
            val before = textLayer.bitmap
            textLayer.textData = data
            textLayer.bitmap = CpuTools.renderText(doc.width, doc.height, data)
            textLayer.bitmapVersion++
            _state.value = _state.value.copy(showTextDocEditor = false)
            pushHistory(
                getString(R.string.history_text),
                undo = { doc.sourceText = oldText; textLayer.bitmap = before; textLayer.bitmapVersion++; refresh(); session.requestRender() },
                redo = { doc.sourceText = newText; textLayer.bitmap = CpuTools.renderText(doc.width, doc.height, data); textLayer.bitmapVersion++; refresh(); session.requestRender() }
            )
        } else {
            _state.value = _state.value.copy(showTextDocEditor = false)
            refresh()
            scheduleAutosave()
        }
    }

    // ---------------------------------------------------------------- Transform tool

    private fun onTransformGesture(dx: Float, dy: Float, scaleFactor: Float, rotationDelta: Float) {
        val layer = activeLayer() ?: return
        val t = layer.transform
        layer.transform = t.copy(tx = t.tx + dx, ty = t.ty + dy, scaleX = t.scaleX * scaleFactor, scaleY = t.scaleY * scaleFactor, rotation = t.rotation + rotationDelta)
        _state.value = _state.value.copy(activeLayerHasTransform = !layer.transform.isIdentity)
        session.requestRender()
    }

    fun setActiveLayerTransform(transform: (LayerTransform) -> LayerTransform) {
        val layer = activeLayer() ?: return
        layer.transform = transform(layer.transform)
        _state.value = _state.value.copy(activeLayerHasTransform = !layer.transform.isIdentity)
        session.requestRender()
    }

    fun applyTransform() {
        val layer = activeLayer() ?: return
        val doc = session.doc ?: return
        val t = layer.transform
        if (t.isIdentity) return
        val bmp = layer.bitmap ?: return
        val before = bmp
        val baked = CpuTools.bakeTransform(bmp, t, doc.width, doc.height)
        layer.bitmap = baked
        layer.bitmapVersion++
        layer.transform = LayerTransform()
        pushHistory(
            getString(R.string.history_transform),
            undo = { layer.bitmap = before; layer.transform = t; layer.bitmapVersion++; refresh(); session.requestRender() },
            redo = { layer.bitmap = baked; layer.transform = LayerTransform(); layer.bitmapVersion++; refresh(); session.requestRender() }
        )
    }

    fun cancelTransform() {
        val layer = activeLayer() ?: return
        layer.transform = LayerTransform()
        _state.value = _state.value.copy(activeLayerHasTransform = false)
        session.requestRender()
    }

    // ---------------------------------------------------------------- Crop / rotate / flip document

    fun applyCrop() {
        val doc = session.doc ?: return
        val rectF = _state.value.cropRect ?: return
        val rect = Rect(rectF.left.toInt().coerceIn(0, doc.width - 4), rectF.top.toInt().coerceIn(0, doc.height - 4), rectF.right.toInt().coerceIn(4, doc.width), rectF.bottom.toInt().coerceIn(4, doc.height))
        if (rect.width() < 4 || rect.height() < 4) return
        val oldW = doc.width; val oldH = doc.height
        val newW = rect.width(); val newH = rect.height()
        val oldBitmaps = HashMap<String, Bitmap?>()
        val oldMasks = HashMap<String, Bitmap?>()
        val newBitmaps = HashMap<String, Bitmap?>()
        val newMasks = HashMap<String, Bitmap?>()
        for (l in doc.layers) {
            oldBitmaps[l.id] = l.bitmap
            oldMasks[l.id] = l.mask
            l.bitmap?.let { newBitmaps[l.id] = CpuTools.crop(it, rect) }
            l.mask?.let { newMasks[l.id] = CpuTools.crop(it, rect) }
        }
        fun applyState(w: Int, h: Int, bm: Map<String, Bitmap?>, ms: Map<String, Bitmap?>) {
            doc.width = w; doc.height = h
            for (l in doc.layers) {
                l.bitmap = bm[l.id]; l.mask = ms[l.id]
                l.bitmapVersion++; l.maskVersion++
                l.transform = LayerTransform()
            }
            thumbCache.clear()
            session.selection = null; session.selectionVersion++
            session.fitToScreen()
        }
        applyState(newW, newH, newBitmaps, newMasks)
        _state.value = _state.value.copy(cropRect = null, dragOverlay = null)
        session.tool = Tool.BRUSH
        pushHistory(
            getString(R.string.history_crop),
            undo = { applyState(oldW, oldH, oldBitmaps, oldMasks); session.tool = Tool.CROP },
            redo = { applyState(newW, newH, newBitmaps, newMasks); session.tool = Tool.BRUSH }
        )
    }

    fun rotateDocument(clockwise: Boolean) {
        val doc = session.doc ?: return
        val oldW = doc.width; val oldH = doc.height
        val oldB = HashMap<String, Bitmap?>(); val oldM = HashMap<String, Bitmap?>()
        val newB = HashMap<String, Bitmap?>(); val newM = HashMap<String, Bitmap?>()
        for (l in doc.layers) {
            oldB[l.id] = l.bitmap; oldM[l.id] = l.mask
            // bake pending transform first
            val src = l.bitmap?.let { b -> if (!l.transform.isIdentity) CpuTools.bakeTransform(b, l.transform, doc.width, doc.height) else b }
            l.transform = LayerTransform()
            src?.let { newB[l.id] = CpuTools.rotate90(it, clockwise) }
            l.mask?.let { newM[l.id] = CpuTools.rotate90(it, clockwise) }
        }
        fun applyState(w: Int, h: Int, bm: Map<String, Bitmap?>, ms: Map<String, Bitmap?>) {
            doc.width = w; doc.height = h
            for (l in doc.layers) { l.bitmap = bm[l.id]; l.mask = ms[l.id]; l.bitmapVersion++; l.maskVersion++; l.transform = LayerTransform() }
            thumbCache.clear()
            session.selection = null; session.selectionVersion++
            session.fitToScreen()
        }
        applyState(doc.height, doc.width, newB, newM)
        val newW = doc.width; val newH = doc.height
        pushHistory(
            getString(R.string.history_rotate),
            undo = { applyState(oldW, oldH, oldB, oldM) },
            redo = { applyState(newW, newH, newB, newM) }
        )
    }

    fun flipDocument(horizontal: Boolean) {
        val doc = session.doc ?: return
        val w = doc.width; val h = doc.height
        val oldB = HashMap<String, Bitmap?>(); val oldM = HashMap<String, Bitmap?>()
        val newB = HashMap<String, Bitmap?>(); val newM = HashMap<String, Bitmap?>()
        for (l in doc.layers) {
            oldB[l.id] = l.bitmap; oldM[l.id] = l.mask
            l.transform = LayerTransform()
            l.bitmap?.let { newB[l.id] = CpuTools.flip(it, horizontal) }
            l.mask?.let { newM[l.id] = CpuTools.flip(it, horizontal) }
        }
        fun applyState(bm: Map<String, Bitmap?>, ms: Map<String, Bitmap?>) {
            for (l in doc.layers) { l.bitmap = bm[l.id]; l.mask = ms[l.id]; l.bitmapVersion++; l.maskVersion++; l.transform = LayerTransform() }
            thumbCache.clear()
            session.requestRender(); refresh()
        }
        applyState(newB, newM)
        pushHistory(
            getString(R.string.history_flip),
            undo = { applyState(oldB, oldM) },
            redo = { applyState(newB, newM) }
        )
    }

    // ---------------------------------------------------------------- Clone source

    fun startCloneSourcePick() {
        session.clonePicking = true
        refresh()
        toast(getString(R.string.msg_clone_pick_hint))
    }

    // ---------------------------------------------------------------- Export / share / save

    fun export(format: String, quality: Int, watermark: String? = null, share: Boolean = false) {
        val doc = session.doc ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(showSuccessMsg = null)
            toast(getString(R.string.msg_exporting))
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    var composite = session.renderer?.captureComposite()
                    if (composite == null) {
                        // CPU fallback if GL context is gone
                        composite = PsdLikeFallback.flatten(doc)
                    }
                    val fmt = format.uppercase()
                    val effFormat = if (doc.kind == DocumentKind.TEXT && fmt == "TXT") "TXT" else fmt
                    val file = repository.exportImage(doc, composite!!, effFormat, quality, watermark)
                    val uri = repository.publishToDownloads(file, repository.mimeFor(effFormat))
                    Triple(file, uri, effFormat)
                }
            }
            result.onSuccess { (file, uri, fmt) ->
                val shareUri = runCatching { repository.shareUri(file) }.getOrNull()
                _state.value = _state.value.copy(showSuccessMsg = getString(R.string.msg_exported) + ": " + file.name)
                toast(getString(R.string.msg_exported) + ": " + file.name)
                recordExportRecent(doc, fmt, file)
                _lastExportedUri = shareUri ?: uri
                if (share && shareUri != null) _shareRequests.tryEmit(shareUri)
            }.onFailure { e ->
                toast(getString(R.string.error_export_failed) + ": " + (e.message ?: ""))
            }
            refresh()
        }
    }

    private var _lastExportedUri: Uri? = null
    private val _shareRequests = MutableSharedFlow<Uri>(extraBufferCapacity = 2)
    val shareRequests: SharedFlow<Uri> = _shareRequests

    fun shareLastExport() {
        val doc = session.doc ?: return
        viewModelScope.launch {
            val uri = withContext(Dispatchers.Default) {
                runCatching {
                    val composite = session.renderer?.captureComposite() ?: PsdLikeFallback.flatten(doc)
                    val file = repository.exportImage(doc, composite, "PNG", 100, null)
                    repository.shareUri(file)
                }.getOrNull()
            }
            if (uri != null) _shareRequests.tryEmit(uri) else toast(getString(R.string.error_export_failed))
        }
    }

    private fun recordExportRecent(doc: Document, format: String, file: java.io.File) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val saved = repository.saveProject(doc.name, doc)
                val thumb = doc.layers.lastOrNull { it.bitmap != null }?.bitmap?.let { CpuTools.thumbnail(it, 320) }
                recents.add(
                    RecentItem(
                        name = doc.name, path = saved.absolutePath, kind = "PFORGE", timestamp = System.currentTimeMillis(),
                        width = doc.width, height = doc.height,
                        thumbPath = thumb?.let { recents.saveThumb(saved.absolutePath, it) }
                    )
                )
            }
        }
    }

    fun saveProjectFile(): java.io.File? {
        val doc = session.doc ?: return null
        return runCatching { repository.saveProject(doc.name, doc) }.getOrNull()
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(showSuccessMsg = null)
    }

    override fun onCleared() {
        session.onStrokeCommitted = null
        super.onCleared()
    }
}

private object File_stub {
    fun saveProject(repository: DocumentRepository, doc: Document): java.io.File = repository.saveProject(doc.name, doc)
}

internal object PsdLikeFallback {
    fun flatten(doc: Document): Bitmap = com.photosam84.app.data.PsdCodec.flatten(doc.width, doc.height, doc.layers)
}
