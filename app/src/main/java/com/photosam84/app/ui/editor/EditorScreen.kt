package com.photosam84.app.ui.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.Image
import com.photosam84.app.R
import com.photosam84.app.domain.model.BrushType
import com.photosam84.app.domain.model.GradientType
import com.photosam84.app.domain.model.PaintTarget
import com.photosam84.app.domain.model.ShapeType
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.render.EditorGLView
import com.photosam84.app.ui.EditorUiState
import com.photosam84.app.ui.EditorViewModel
import com.photosam84.app.ui.components.ColorPickerDialog

private val LISTED_TOOLS = listOf(
    Tool.BRUSH, Tool.ERASER, Tool.SMUDGE, Tool.CLONE, Tool.HEAL, Tool.EYEDROPPER, Tool.FILL, Tool.GRADIENT,
    Tool.TEXT, Tool.SHAPE, Tool.SELECT_RECT, Tool.SELECT_ELLIPSE, Tool.LASSO, Tool.WAND, Tool.AI_CUTOUT, Tool.TRANSFORM, Tool.CROP
)

@Composable
fun EditorScreen(viewModel: EditorViewModel, onBack: () -> Unit, onShare: (android.net.Uri) -> Unit) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var panel by remember { mutableStateOf<String?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var renameLayer by remember { mutableStateOf<com.photosam84.app.domain.model.LayerUi?>(null) }
    var colorTarget by remember { mutableStateOf<String?>(null) }
    var showSnapshot by remember { mutableStateOf(false) }
    var quickMenu by remember { mutableStateOf(false) }
    var moreOptions by remember { mutableStateOf(false) }
    val glRef = remember { mutableStateOf<EditorGLView?>(null) }
    val hover by viewModel.hover.collectAsState()
    val session = viewModel.editorSession

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        viewModel.shareRequests.collect { uri -> onShare(uri) }
    }
    LaunchedEffect(Unit) {
        viewModel.panelRequests.collect { p -> panel = if (panel == p) null else p }
    }
    LaunchedEffect(Unit) {
        viewModel.quickMenu.collect { quickMenu = true }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 840.dp
            Column(Modifier.fillMaxSize()) {
                // ---------------- Top context bar
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Text(state.docName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "${state.docWidth}×${state.docHeight} px · ${state.zoomPercent}% · ${state.rotation.toInt()}°",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                            )
                        }
                        IconButton(onClick = { viewModel.undo() }, enabled = state.canUndo, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.undo), tint = if (state.canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        }
                        IconButton(onClick = { viewModel.redo() }, enabled = state.canRedo, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.redo), tint = if (state.canRedo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        }
                        if (wide) {
                            PanelToggle(Icons.Filled.Layers, stringResource(R.string.layers), panel == "layers") { panel = if (panel == "layers") null else "layers" }
                            PanelToggle(Icons.Filled.Tune, stringResource(R.string.adjustments), panel == "adjust") { panel = if (panel == "adjust") null else "adjust" }
                            PanelToggle(Icons.Filled.History, stringResource(R.string.history), panel == "history") { panel = if (panel == "history") null else "history" }
                        }
                        IconButton(onClick = { showExport = true }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Filled.Save, contentDescription = stringResource(R.string.export_title), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                // ---------------- Canvas + panels
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Row(Modifier.fillMaxSize()) {
                        if (wide) {
                            // Left tool rail (tablet landscape): thumb friendly vertical column
                            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(84.dp).fillMaxHeight()) {
                                Column(
                                    Modifier.fillMaxHeight().padding(vertical = 6.dp).horizontalScrollEnabled(false),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Column(
                                        Modifier.fillMaxHeight().verticalScrollCompat(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ColorSwatchButton(state.primaryColor, stringResource(R.string.color)) { colorTarget = "primary" }
                                        LISTED_TOOLS.forEach { tool ->
                                            ToolButton(tool, selected = state.tool == tool, compact = true) { viewModel.selectTool(tool) }
                                        }
                                    }
                                }
                            }
                        }
                        EditorCanvas(state, viewModel, glRef, hover, Modifier.weight(1f).fillMaxHeight())
                    }
                    if (!wide && panel != null) {
                        PanelHost(
                            panel = panel!!,
                            state = state,
                            viewModel = viewModel,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp).heightIn(max = 460.dp),
                            onClose = { panel = null },
                            onRename = { renameLayer = it },
                            onSnapshot = { showSnapshot = true },
                            onQuick = { quickMenu = true }
                        )
                    }
                    if (state.loupeVisible) {
                        LoupeBubble(state, Modifier.align(Alignment.TopStart))
                    }
                    if (quickMenu) {
                        QuickToolMenu(
                            state = state,
                            onPick = { viewModel.selectTool(it); quickMenu = false },
                            onDismiss = { quickMenu = false },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // ---------------- Contextual tool options + tool row
                ToolOptionsBar(state, viewModel, moreOptions, onMoreToggle = { moreOptions = !moreOptions }, onColor = { colorTarget = "primary" })
                if (!wide) {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                        Row(
                            Modifier.fillMaxWidth().height(74.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ColorSwatchButton(state.primaryColor, stringResource(R.string.color), small = true) { colorTarget = "primary" }
                            LISTED_TOOLS.forEach { tool ->
                                ToolButton(tool, selected = state.tool == tool, compact = true) { viewModel.selectTool(tool) }
                            }
                        }
                    }
                }
            }

            if (wide && panel != null) {
                PanelHost(
                    panel = panel!!,
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.align(Alignment.CenterEnd).width(390.dp).fillMaxHeight().padding(8.dp),
                    onClose = { panel = null },
                    onRename = { renameLayer = it },
                    onSnapshot = { showSnapshot = true },
                    onQuick = { quickMenu = true }
                )
            }
        }
    }

    if (showExport) ExportDialog(state, viewModel, { showExport = false }, onShare)
    state.textEditor?.let { TextEditorDialog(state, viewModel, onColorPick = { colorTarget = "text" }) }
    TextDocumentDialog(state, viewModel)
    renameLayer?.let { layer ->
        RenameLayerDialog(layer.name, onDismiss = { renameLayer = null }, onConfirm = { viewModel.renameLayer(layer.id, it) })
    }
    if (showSnapshot) {
        SnapshotDialog(onDismiss = { showSnapshot = false }, onConfirm = { viewModel.addSnapshot(it); panel = "history" })
    }
    colorTarget?.let { target ->
        val initial = when (target) {
            "secondary" -> state.secondaryColor
            "text" -> state.textEditor?.data?.color ?: state.primaryColor
            else -> state.primaryColor
        }
        ColorPickerDialog(
            title = stringResource(R.string.color_picker_title),
            initial = initial,
            onPick = { picked ->
                when (target) {
                    "text" -> state.textEditor?.let { ed -> viewModel.updateTextEditor(ed.data.copy(color = picked)) }
                    "secondary" -> viewModel.setSecondaryColor(picked)
                    else -> viewModel.setPrimaryColor(picked)
                }
                colorTarget = null
            },
            onDismiss = { colorTarget = null }
        )
    }
}

@Composable
private fun PanelToggle(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------------------- Canvas

@Composable
private fun EditorCanvas(
    state: EditorUiState,
    viewModel: EditorViewModel,
    glRef: androidx.compose.runtime.MutableState<EditorGLView?>,
    hover: Triple<Boolean, Float, Float>,
    modifier: Modifier
) {
    val session = viewModel.editorSession
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glRef.value?.onResume()
                Lifecycle.Event.ON_PAUSE -> glRef.value?.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glRef.value?.onPause()
        }
    }
    Box(modifier.background(Color(0xFF141B1E))) {
        AndroidView(
            factory = { ctx ->
                EditorGLView(ctx, session).also { v ->
                    glRef.value = v
                    v.onResume()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        // Vector overlays (crop grid, drag preview, lasso, hover cursor) drawn in doc space mapped to screen
        val view = session.renderer?.view
        Canvas(Modifier.fillMaxSize()) {
            if (view == null) return@Canvas
            val docW = state.docWidth
            val docH = state.docHeight
            if (docW <= 0 || docH <= 0) return@Canvas
            fun pt(x: Float, y: Float): androidx.compose.ui.geometry.Offset {
                val p = view.docToScreen(x, y, docW, docH)
                return androidx.compose.ui.geometry.Offset(p.x, p.y)
            }
            // Crop overlay
            state.cropRect?.let { r ->
                val tl = pt(r.left, r.top)
                val br = pt(r.right, r.bottom)
                val scrim = Color(0xAA000000)
                // four scrim rectangles
                drawRect(scrim, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, tl.y.coerceAtLeast(0f)))
                drawRect(scrim, androidx.compose.ui.geometry.Offset(0f, br.y), androidx.compose.ui.geometry.Size(size.width, (size.height - br.y).coerceAtLeast(0f)))
                drawRect(scrim, androidx.compose.ui.geometry.Offset(0f, tl.y), androidx.compose.ui.geometry.Size(tl.x.coerceAtLeast(0f), (br.y - tl.y).coerceAtLeast(0f)))
                drawRect(scrim, androidx.compose.ui.geometry.Offset(br.x, tl.y), androidx.compose.ui.geometry.Size((size.width - br.x).coerceAtLeast(0f), (br.y - tl.y).coerceAtLeast(0f)))
                val white = Color.White
                val stroke = 3f * density
                drawRect(white, topLeft = tl, size = androidx.compose.ui.geometry.Size(br.x - tl.x, br.y - tl.y), style = Stroke(stroke))
                // Rule of thirds grid
                for (i in 1..2) {
                    val x = tl.x + (br.x - tl.x) * i / 3f
                    val y = tl.y + (br.y - tl.y) * i / 3f
                    drawLine(Color(0xCCFFFFFF), androidx.compose.ui.geometry.Offset(x, tl.y), androidx.compose.ui.geometry.Offset(x, br.y), strokeWidth = 1.5f * density)
                    drawLine(Color(0xCCFFFFFF), androidx.compose.ui.geometry.Offset(tl.x, y), androidx.compose.ui.geometry.Offset(br.x, y), strokeWidth = 1.5f * density)
                }
                // corner handles
                val hs = 12f * density
                listOf(tl, androidx.compose.ui.geometry.Offset(br.x, tl.y), androidx.compose.ui.geometry.Offset(tl.x, br.y), br).forEach { c ->
                    drawCircle(Color.White, radius = hs, center = c)
                    drawCircle(Color(0xFF006B5A), radius = hs * 0.55f, center = c)
                }
            }
            // Drag preview rectangle
            state.dragOverlay?.let { r ->
                val tl = pt(r.left, r.top)
                val br = pt(r.right, r.bottom)
                drawRect(
                    Color(0xFF5FE3CE), topLeft = tl, size = androidx.compose.ui.geometry.Size(br.x - tl.x, br.y - tl.y),
                    style = Stroke(2.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
                )
            }
            // Lasso preview
            if (state.lassoOverlay.size > 1) {
                val path = androidx.compose.ui.graphics.Path()
                val first = pt(state.lassoOverlay[0].first, state.lassoOverlay[0].second)
                path.moveTo(first.x, first.y)
                for (i in 1 until state.lassoOverlay.size) {
                    val p = pt(state.lassoOverlay[i].first, state.lassoOverlay[i].second)
                    path.lineTo(p.x, p.y)
                }
                drawPath(path, Color(0xFF5FE3CE), style = Stroke(3f * density))
            }
            // Stylus hover cursor (brush tip preview)
            if (hover.first && (state.tool == Tool.BRUSH || state.tool == Tool.ERASER || state.tool == Tool.CLONE || state.tool == Tool.HEAL || state.tool == Tool.SMUDGE)) {
                val radius = (state.brush.size / 2f) * view.scale
                drawCircle(Color.White, radius = radius.coerceIn(3f, 400f), center = androidx.compose.ui.geometry.Offset(hover.second, hover.third), style = Stroke(2.5f))
                drawCircle(Color(0xFF0E3B3A), radius = radius.coerceIn(3f, 400f) + 2f, center = androidx.compose.ui.geometry.Offset(hover.second, hover.third), style = Stroke(1.2f))
            }
        }
        // Small context chip
        val hint = toolHintRes(state)
        if (hint != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
            ) {
                Text(stringResource(hint), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
    }
}

private fun toolHintRes(state: EditorUiState): Int? = when (state.tool) {
    Tool.CROP -> R.string.hint_crop
    Tool.TRANSFORM -> R.string.hint_transform
    Tool.SELECT_RECT, Tool.SELECT_ELLIPSE -> R.string.hint_select_drag
    Tool.LASSO -> R.string.hint_lasso
    Tool.WAND -> R.string.hint_wand
    Tool.FILL -> R.string.hint_fill
    Tool.GRADIENT -> R.string.hint_gradient
    Tool.SHAPE -> R.string.hint_shape
    Tool.TEXT -> R.string.hint_text
    Tool.AI_CUTOUT -> R.string.hint_ai
    Tool.CLONE -> if (state.clonePicking) R.string.hint_clone_pick else R.string.hint_clone
    Tool.EYEDROPPER -> R.string.hint_eyedropper
    else -> null
}

@Composable
private fun LoupeBubble(state: EditorUiState, modifier: Modifier) {
    Card(
        modifier = modifier.padding(top = 60.dp, start = 12.dp).width(132.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(10.dp)).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))) {
                state.loupeBitmap?.let { bmp ->
                    Image(bmp.asImageBitmap(), contentDescription = null, filterQuality = FilterQuality.None, modifier = Modifier.fillMaxSize())
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(state.loupeColor)).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                Text(String.format("#%06X", 0xFFFFFF and state.loupeColor), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ---------------------------------------------------------------------------- Tool options bar

@Composable
private fun ToolOptionsBar(state: EditorUiState, viewModel: EditorViewModel, more: Boolean, onMoreToggle: () -> Unit, onColor: () -> Unit) {
    val tool = state.tool
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            when {
                tool == Tool.BRUSH || tool == Tool.ERASER || tool == Tool.SMUDGE || tool == Tool.CLONE || tool == Tool.HEAL -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LabeledSlider(stringResource(R.string.option_size), state.brush.size, 1f, 500f, "${state.brush.size.toInt()} px", Modifier.width(150.dp), onChange = { v -> viewModel.setBrush { it.copy(size = v) } })
                            if (tool != Tool.CLONE && tool != Tool.HEAL && tool != Tool.SMUDGE) {
                                LabeledSlider(stringResource(R.string.option_opacity), state.brush.opacity, 0.01f, 1f, "${(state.brush.opacity * 100).toInt()}%", Modifier.width(150.dp), onChange = { v -> viewModel.setBrush { it.copy(opacity = v) } })
                            }
                            if (tool == Tool.CLONE) {
                                Button(onClick = { viewModel.startCloneSourcePick() }, modifier = Modifier.height(46.dp), enabled = !state.clonePicking) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.clone_set_source))
                                }
                            }
                        }
                        IconButton(onClick = onMoreToggle, modifier = Modifier.size(48.dp)) {
                            Icon(if (more) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = stringResource(R.string.more_options))
                        }
                    }
                    if (more) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (tool == Tool.BRUSH) {
                                LabeledSlider(stringResource(R.string.option_hardness), state.brush.hardness, 0f, 1f, "${(state.brush.hardness * 100).toInt()}%", Modifier.width(140.dp), onChange = { v -> viewModel.setBrush { it.copy(hardness = v) } })
                                LabeledSlider(stringResource(R.string.option_flow), state.brush.flow, 0.05f, 1f, "${(state.brush.flow * 100).toInt()}%", Modifier.width(140.dp), onChange = { v -> viewModel.setBrush { it.copy(flow = v) } })
                                LabeledSlider(stringResource(R.string.option_spacing), state.brush.spacing, 0.02f, 1f, "${(state.brush.spacing * 100).toInt()}%", Modifier.width(140.dp), onChange = { v -> viewModel.setBrush { it.copy(spacing = v) } })
                                LabeledSlider(stringResource(R.string.option_jitter), state.brush.jitter, 0f, 1f, "${(state.brush.jitter * 100).toInt()}%", Modifier.width(140.dp), onChange = { v -> viewModel.setBrush { it.copy(jitter = v) } })
                                LabeledSlider(stringResource(R.string.option_stabilizer), state.brush.stabilizer, 0f, 1f, "${(state.brush.stabilizer * 100).toInt()}%", Modifier.width(150.dp), onChange = { v -> viewModel.setBrush { it.copy(stabilizer = v) } })
                            }
                            BrushType.entries.forEach { bt ->
                                FilterChip(
                                    selected = state.brush.type == bt,
                                    onClick = { viewModel.setBrush { it.copy(type = bt) } },
                                    label = { Text(stringResource(brushLabelRes(bt))) },
                                    modifier = Modifier.height(44.dp)
                                )
                            }
                            FilterChip(
                                selected = state.brush.pressureSize,
                                onClick = { viewModel.setBrush { it.copy(pressureSize = !it.pressureSize) } },
                                label = { Text(stringResource(R.string.option_pressure_size)) },
                                modifier = Modifier.height(44.dp)
                            )
                            FilterChip(
                                selected = state.brush.pressureOpacity,
                                onClick = { viewModel.setBrush { it.copy(pressureOpacity = !it.pressureOpacity) } },
                                label = { Text(stringResource(R.string.option_pressure_opacity)) },
                                modifier = Modifier.height(44.dp)
                            )
                            if (state.activeLayerHasMask && (tool == Tool.BRUSH || tool == Tool.ERASER)) {
                                FilterChip(
                                    selected = state.brush.paintTarget == PaintTarget.MASK,
                                    onClick = {
                                        viewModel.setBrush { it.copy(paintTarget = if (it.paintTarget == PaintTarget.MASK) PaintTarget.LAYER else PaintTarget.MASK) }
                                    },
                                    label = { Text(stringResource(R.string.option_paint_mask)) },
                                    modifier = Modifier.height(44.dp)
                                )
                            }
                            if (tool == Tool.BRUSH) {
                                FilledTonalButton(onClick = onColor, modifier = Modifier.height(44.dp)) { Text(stringResource(R.string.color)) }
                            }
                        }
                    }
                }
                tool == Tool.SELECT_RECT || tool == Tool.SELECT_ELLIPSE || tool == Tool.LASSO -> {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(onClick = { viewModel.selectAll() }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.select_all)) }
                        FilledTonalButton(onClick = { viewModel.invertSelection() }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.invert_selection)) }
                        FilledTonalButton(onClick = { viewModel.clearSelection() }, enabled = state.hasSelection, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.deselect)) }
                        Text(stringResource(R.string.option_feather), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                tool == Tool.WAND || tool == Tool.FILL -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LabeledSlider(stringResource(R.string.option_tolerance), state.fillTolerance.toFloat(), 0f, 255f, "${state.fillTolerance}", Modifier.width(180.dp), onChange = { v -> viewModel.setTolerance(v.toInt()) })
                        if (tool == Tool.WAND) {
                            FilledTonalButton(onClick = { viewModel.selectAll() }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.select_all)) }
                            FilledTonalButton(onClick = { viewModel.clearSelection() }, enabled = state.hasSelection, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.deselect)) }
                        }
                    }
                }
                tool == Tool.SHAPE -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShapeType.entries.forEach { s ->
                            FilterChip(selected = state.shapeType == s, onClick = { viewModel.setShapeType(s) }, label = { Text(stringResource(shapeLabelRes(s))) }, modifier = Modifier.height(44.dp))
                        }
                    }
                }
                tool == Tool.GRADIENT -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        GradientType.entries.forEach { g ->
                            FilterChip(selected = state.gradientType == g, onClick = { viewModel.setGradientType(g) }, label = { Text(stringResource(gradientLabelRes(g))) }, modifier = Modifier.height(44.dp))
                        }
                    }
                }
                tool == Tool.CROP -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { viewModel.applyCrop() }, enabled = state.cropRect != null, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.crop_apply)) }
                        OutlinedButton(onClick = { viewModel.selectTool(Tool.BRUSH) }, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.cancel)) }
                        Text(stringResource(R.string.crop_thirds_hint), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                tool == Tool.TRANSFORM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = { viewModel.applyTransform() }, enabled = state.activeLayerHasTransform, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.apply)) }
                            OutlinedButton(onClick = { viewModel.cancelTransform() }, enabled = state.activeLayerHasTransform, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.cancel)) }
                            FilledTonalButton(onClick = { viewModel.setActiveLayerTransform { it.copy(flipH = !it.flipH) } }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.flip_h)) }
                            FilledTonalButton(onClick = { viewModel.setActiveLayerTransform { it.copy(flipV = !it.flipV) } }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.flip_v)) }
                            LabeledSlider(stringResource(R.string.transform_scale), 1f, 0.25f, 3f, "", Modifier.width(130.dp), onChange = { v -> viewModel.setActiveLayerTransform { it.copy(scaleX = v, scaleY = v) } })
                            LabeledSlider(stringResource(R.string.transform_rotate), 0f, -180f, 180f, "°", Modifier.width(130.dp), onChange = { v -> viewModel.setActiveLayerTransform { it.copy(rotation = v) } })
                        }
                    }
                }
                tool == Tool.TEXT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.activeLayerIsText && state.layers.any { it.id == state.activeLayerId }) {
                            Button(onClick = { viewModel.editActiveText() }, modifier = Modifier.height(46.dp)) { Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.text_edit)) }
                        }
                        if (state.docKind == com.photosam84.app.domain.model.DocumentKind.TEXT) {
                            FilledTonalButton(onClick = { viewModel.openTextDocEditor() }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.text_doc_edit)) }
                        }
                        if (!state.activeLayerIsText) {
                            Text(stringResource(R.string.hint_text), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                tool == Tool.AI_CUTOUT -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.ai_hint), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
                tool == Tool.EYEDROPPER -> {
                    Text(stringResource(R.string.hint_eyedropper), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
                }
                else -> {
                    Text(stringResource(R.string.hint_paint), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
                }
            }
        }
    }
}

private fun shapeLabelRes(s: ShapeType): Int = when (s) {
    ShapeType.RECT -> R.string.shape_rect; ShapeType.ELLIPSE -> R.string.shape_ellipse; ShapeType.LINE -> R.string.shape_line
    ShapeType.ARROW -> R.string.shape_arrow; ShapeType.STAR -> R.string.shape_star; ShapeType.POLYGON -> R.string.shape_polygon
    ShapeType.HEART -> R.string.shape_heart; ShapeType.BUBBLE -> R.string.shape_bubble
}

private fun gradientLabelRes(g: GradientType): Int = when (g) {
    GradientType.LINEAR -> R.string.grad_linear; GradientType.RADIAL -> R.string.grad_radial
    GradientType.ANGLE -> R.string.grad_angle; GradientType.REFLECTED -> R.string.grad_reflected; GradientType.DIAMOND -> R.string.grad_diamond
}

// ---------------------------------------------------------------------------- Tool buttons

@Composable
private fun ColorSwatchButton(color: Int, label: String, small: Boolean = false, onClick: () -> Unit) {
    val size = if (small) 44.dp else 52.dp
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(size - 8.dp).clip(CircleShape).background(Color(color))
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

@Composable
fun ToolButton(tool: Tool, selected: Boolean, compact: Boolean = true, onClick: () -> Unit) {
    val label = stringResource(toolLabelRes(tool))
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .width(62.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(2.dp)
    ) {
        Icon(toolIcon(tool), contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun toolLabelRes(tool: Tool): Int = when (tool) {
    Tool.BRUSH -> R.string.tool_brush; Tool.ERASER -> R.string.tool_eraser; Tool.SMUDGE -> R.string.tool_smudge
    Tool.CLONE -> R.string.tool_clone; Tool.HEAL -> R.string.tool_heal; Tool.EYEDROPPER -> R.string.tool_eyedropper
    Tool.FILL -> R.string.tool_fill; Tool.GRADIENT -> R.string.tool_gradient; Tool.TEXT -> R.string.tool_text
    Tool.SHAPE -> R.string.tool_shape; Tool.SELECT_RECT -> R.string.tool_select_rect; Tool.SELECT_ELLIPSE -> R.string.tool_select_ellipse
    Tool.LASSO -> R.string.tool_lasso; Tool.WAND -> R.string.tool_wand; Tool.AI_CUTOUT -> R.string.tool_ai_cutout
    Tool.TRANSFORM -> R.string.tool_transform; Tool.CROP -> R.string.tool_crop
}

fun toolIcon(tool: Tool): ImageVector = when (tool) {
    Tool.BRUSH -> Icons.Filled.Brush
    Tool.ERASER -> Icons.Filled.CleaningServices
    Tool.SMUDGE -> Icons.Filled.BlurOn
    Tool.CLONE -> Icons.Filled.ContentCopy
    Tool.HEAL -> Icons.Filled.Healing
    Tool.EYEDROPPER -> Icons.Filled.Colorize
    Tool.FILL -> Icons.Filled.FormatColorFill
    Tool.GRADIENT -> Icons.Filled.Gradient
    Tool.TEXT -> Icons.Filled.TextFields
    Tool.SHAPE -> Icons.Filled.Category
    Tool.SELECT_RECT -> Icons.Filled.CropSquare
    Tool.SELECT_ELLIPSE -> Icons.Filled.RadioButtonUnchecked
    Tool.LASSO -> Icons.Filled.Gesture
    Tool.WAND -> Icons.Filled.AutoFixHigh
    Tool.AI_CUTOUT -> Icons.Filled.AutoAwesome
    Tool.TRANSFORM -> Icons.Filled.Transform
    Tool.CROP -> Icons.Filled.Crop
}

// ---------------------------------------------------------------------------- Panels host + quick menu

@Composable
private fun PanelHost(
    panel: String,
    state: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier,
    onClose: () -> Unit,
    onRename: (com.photosam84.app.domain.model.LayerUi) -> Unit,
    onSnapshot: () -> Unit,
    onQuick: () -> Unit
) {
    val title = when (panel) {
        "layers" -> stringResource(R.string.layers)
        "adjust" -> stringResource(R.string.adjustments)
        "history" -> stringResource(R.string.history)
        else -> stringResource(R.string.tools)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.98f),
        tonalElevation = 4.dp,
        shadowElevation = 10.dp
    ) {
        Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
            PanelHeader(title, onClose)
            when (panel) {
                "layers" -> LayersPanelContent(state, viewModel, onRename)
                "adjust" -> AdjustPanelContent(state, viewModel)
                "history" -> HistoryPanelContent(state, viewModel, onSnapshot)
                else -> ToolsPanelContent(viewModel, onClose)
            }
        }
    }
}

@Composable
private fun ToolsPanelContent(viewModel: EditorViewModel, onClose: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LISTED_TOOLS.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { tool ->
                    ToolButton(tool, selected = false, compact = true) {
                        viewModel.selectTool(tool)
                        onClose()
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { viewModel.rotateDocument(false) }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.rotate_left)) }
            FilledTonalButton(onClick = { viewModel.rotateDocument(true) }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.rotate_right)) }
            FilledTonalButton(onClick = { viewModel.flipDocument(true) }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.flip_h)) }
            FilledTonalButton(onClick = { viewModel.flipDocument(false) }, modifier = Modifier.height(46.dp)) { Text(stringResource(R.string.flip_v)) }
        }
    }
}

@Composable
private fun QuickToolMenu(state: EditorUiState, onPick: (Tool) -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier.padding(12.dp).width(320.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp
    ) {
        Column(Modifier.padding(12.dp)) {
            PanelHeader(stringResource(R.string.quick_menu_title), onDismiss)
            LISTED_TOOLS.chunked(5).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { tool ->
                        ToolButton(tool, selected = state.tool == tool) { onPick(tool) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Small layout helpers

private fun Modifier.horizontalScrollEnabled(enabled: Boolean): Modifier = this

@Composable
private fun Modifier.verticalScrollCompat(): Modifier = this.verticalScroll(rememberScrollState())
