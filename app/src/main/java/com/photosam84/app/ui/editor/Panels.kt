package com.photosam84.app.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosam84.app.R
import com.photosam84.app.domain.model.BlendMode
import com.photosam84.app.domain.model.FilterType
import com.photosam84.app.domain.model.LookPresets
import com.photosam84.app.domain.model.FontChoice
import com.photosam84.app.domain.model.LayerUi
import com.photosam84.app.domain.model.SmartFilter
import com.photosam84.app.domain.model.TextData
import com.photosam84.app.domain.model.Tool
import com.photosam84.app.ui.EditorUiState
import com.photosam84.app.ui.EditorViewModel

@Composable
fun PanelHeader(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    valueText: String,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit = {}
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = min..max,
            modifier = Modifier.height(34.dp).semantics { contentDescription = "$label $valueText" }
        )
    }
}

@Composable
fun PanelChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.height(44.dp)
    )
}

// ---------------------------------------------------------------------------- Layers panel

@Composable
fun LayersPanelContent(state: EditorUiState, viewModel: EditorViewModel, onRename: (LayerUi) -> Unit) {
    val active = state.layers.firstOrNull { it.id == state.activeLayerId }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importLayerFromUri(uri)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            TonalAction(stringResource(R.string.add_layer), Icons.Filled.Add) { viewModel.addLayer() }
            TonalAction(stringResource(R.string.duplicate_layer), Icons.Filled.ContentCopy) { viewModel.duplicateLayer() }
            TonalAction(stringResource(R.string.merge_down), Icons.Filled.CallMerge) { viewModel.mergeDown() }
            TonalAction(stringResource(R.string.delete_layer), Icons.Filled.Delete) { viewModel.deleteLayer() }
            TonalAction(stringResource(R.string.import_layer), Icons.Filled.FolderOpen) { importLauncher.launch(arrayOf("image/*")) }
        }
        if (active != null) {
            LabeledSlider(
                stringResource(R.string.opacity), active.opacity, 0f, 1f, "${(active.opacity * 100).toInt()}%",
                modifier = Modifier.fillMaxWidth(),
                onChange = { viewModel.setLayerOpacity(active.id, it, false) },
                onFinished = { viewModel.setLayerOpacity(active.id, active.opacity, true) }
            )
            var blendMenu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { blendMenu = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(stringResource(R.string.blend_mode) + ": " + stringResource(blendLabelRes(active.blendMode)), modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = blendMenu, onDismissRequest = { blendMenu = false }) {
                    BlendMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(stringResource(blendLabelRes(mode))) },
                            onClick = { viewModel.setLayerBlendMode(active.id, mode); blendMenu = false },
                            leadingIcon = { if (mode == active.blendMode) Icon(Icons.Filled.Check, contentDescription = null) }
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                PanelChip(
                    stringResource(R.string.mask_add), active.hasMask,
                    onClick = { if (active.hasMask) viewModel.removeMask(active.id) else viewModel.addMask(active.id) }
                )
                if (active.hasMask) {
                    PanelChip(stringResource(R.string.mask_enabled), active.maskEnabled, onClick = { viewModel.toggleMaskEnabled(active.id) })
                    PanelChip(
                        stringResource(R.string.mask_paint_toggle), state.brush.paintTarget == com.photosam84.app.domain.model.PaintTarget.MASK,
                        onClick = {
                            viewModel.setBrush { b ->
                                b.copy(paintTarget = if (b.paintTarget == com.photosam84.app.domain.model.PaintTarget.MASK) com.photosam84.app.domain.model.PaintTarget.LAYER else com.photosam84.app.domain.model.PaintTarget.MASK)
                            }
                        }
                    )
                }
                PanelChip(stringResource(R.string.clipping), active.clipped, onClick = { viewModel.setLayerClipped(active.id, !active.clipped) })
                PanelChip(stringResource(R.string.effects_on), true, onClick = { viewModel.toggleEffectsEnabled(active.id) })
                if (active.isActive && state.activeLayerIsText && state.tool == Tool.TEXT) {
                    PanelChip(stringResource(R.string.text_edit), false, onClick = { viewModel.editActiveText() })
                }
            }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
            itemsIndexed(state.layers.reversed(), key = { _, item -> item.id }) { displayIndex, layer ->
                LayerRow(
                    layer = layer,
                    docIndex = state.layers.size - 1 - displayIndex,
                    total = state.layers.size,
                    onSelect = { viewModel.selectLayer(layer.id) },
                    onRename = { onRename(layer) },
                    onVisibility = { viewModel.toggleLayerVisibility(layer.id) },
                    onMove = { from, to -> viewModel.moveLayer(from, to) }
                )
            }
        }
    }
}

@Composable
private fun TonalAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.height(46.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun LayerRow(
    layer: LayerUi,
    docIndex: Int,
    total: Int,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onVisibility: () -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 62.dp.toPx() }
    var dragAcc by remember(layer.id) { mutableFloatStateOf(0f) }
    val bg = if (layer.isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (layer.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .graphicsLayer { translationY = dragAcc }
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .combinedClickable(onClick = onSelect, onLongClick = onRename)
            .padding(horizontal = 6.dp)
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (layer.thumbnail != null) {
                Image(layer.thumbnail.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth())
            } else {
                Icon(Icons.Filled.Layers, contentDescription = null, tint = fg.copy(alpha = 0.7f))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                layer.name + if (layer.kind == com.photosam84.app.domain.model.LayerKind.TEXT) " (T)" else "",
                style = MaterialTheme.typography.bodyMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${(layer.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.85f))
                if (layer.hasMask) Icon(Icons.Filled.Vignette, contentDescription = stringResource(R.string.mask_add), tint = fg, modifier = Modifier.size(16.dp))
                if (layer.filterCount > 0) Text("FX ${layer.filterCount}", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.85f))
                if (layer.clipped) Text(stringResource(R.string.clipping_short), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.85f))
            }
        }
        IconButton(onClick = onRename) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.rename), tint = fg, modifier = Modifier.size(20.dp)) }
        IconButton(onClick = onVisibility) {
            Icon(if (layer.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, contentDescription = stringResource(R.string.visibility), tint = fg)
        }
        Icon(
            Icons.Filled.DragHandle,
            contentDescription = stringResource(R.string.reorder),
            tint = fg,
            modifier = Modifier
                .size(40.dp)
                .padding(6.dp)
                .pointerInput(layer.id, total) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { dragAcc = 0f },
                        onDrag = { change, dragAmount -> change.consume(); dragAcc += dragAmount.y },
                        onDragEnd = {
                            val delta = (dragAcc / rowHeightPx).toInt()
                            if (delta != 0) {
                                val target = (docIndex - delta).coerceIn(0, total - 1)
                                onMove(docIndex, target)
                            }
                            dragAcc = 0f
                        },
                        onDragCancel = { dragAcc = 0f }
                    )
                }
        )
    }
}

// ---------------------------------------------------------------------------- Adjust / filter panel

@Composable
fun AdjustPanelContent(state: EditorUiState, viewModel: EditorViewModel) {
    var tab by remember { mutableStateOf(0) } // 0 = library, 1 = layer filters
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            PanelChip(stringResource(R.string.filter_library), tab == 0, { tab = 0 })
            PanelChip(stringResource(R.string.smart_filters), tab == 1, { tab = 1 })
        }
        if (tab == 0) {
            Text(stringResource(R.string.looks_title), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                LookPresets.ALL.forEachIndexed { index, look ->
                    PanelChip(stringResource(look.nameRes), false, { viewModel.applyLook(index); tab = 1 })
                }
                if (state.activeLayerFilters.isNotEmpty()) {
                    PanelChip(stringResource(R.string.remove_all_filters), false, { state.activeLayerId?.let { viewModel.clearFilters(it) } })
                }
            }
            if (state.recentFilters.isNotEmpty()) {
                Text(stringResource(R.string.recently_used), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    state.recentFilters.forEach { type ->
                        PanelChip(stringResource(type.titleRes), false, { viewModel.addFilter(type) })
                    }
                }
            }
            if (state.favoriteFilters.isNotEmpty()) {
                Text(stringResource(R.string.favorites), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    state.favoriteFilters.forEach { type ->
                        PanelChip(stringResource(type.titleRes), false, { viewModel.addFilter(type) })
                    }
                }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 230.dp)) {
                items(FilterType.entries) { type ->
                    val fav = type in state.favoriteFilters
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        IconButton(onClick = { viewModel.toggleFavorite(type) }) {
                            Icon(
                                if (fav) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = stringResource(R.string.favorites),
                                tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(stringResource(type.titleRes), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        FilledTonalButton(
                            onClick = { viewModel.addFilter(type); tab = 1 },
                            enabled = state.activeLayerId != null,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(42.dp)
                        ) { Text(stringResource(R.string.add_filter), maxLines = 1, softWrap = false) }
                    }
                    HorizontalDivider()
                }
            }
        } else {
            val layerId = state.activeLayerId
            if (layerId == null || state.activeLayerFilters.isEmpty()) {
                Text(stringResource(R.string.no_smart_filters), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.clearFilters(layerId) }, modifier = Modifier.height(42.dp)) { Text(stringResource(R.string.remove_all_filters)) }
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.activeLayerFilters, key = { it.id }) { filter ->
                        FilterEditorRow(filter, layerId, viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterEditorRow(filter: SmartFilter, layerId: String, viewModel: EditorViewModel) {
    var editing by remember(filter.id) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = filter.enabled, onCheckedChange = { viewModel.toggleFilter(layerId, filter.id) })
                Spacer(Modifier.width(8.dp))
                Text(stringResource(filter.type.titleRes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.removeFilter(layerId, filter.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
            filter.type.params.forEach { param ->
                val v = filter.value(param.key)
                val label = stringResource(param.label)
                val text = if (param.max - param.min > 10f) "%.0f".format(v) else "%.2f".format(v)
                LabeledSlider(
                    label = label, value = v, min = param.min, max = param.max, valueText = text,
                    modifier = Modifier.fillMaxWidth(),
                    onChange = { nv ->
                        if (!editing) { viewModel.beginFilterEdit(layerId, filter.id); editing = true }
                        viewModel.updateFilterValue(layerId, filter.id, param.key, nv)
                    },
                    onFinished = {
                        if (editing) { viewModel.endFilterEdit(layerId, filter.id); editing = false }
                    }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- History panel

@Composable
fun HistoryPanelContent(state: EditorUiState, viewModel: EditorViewModel, onSnapshot: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { viewModel.undo() }, enabled = state.canUndo, modifier = Modifier.height(46.dp)) {
                Icon(Icons.Filled.Undo, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.undo))
            }
            FilledTonalButton(onClick = { viewModel.redo() }, enabled = state.canRedo, modifier = Modifier.height(46.dp)) {
                Icon(Icons.Filled.Redo, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.redo))
            }
            FilledTonalButton(onClick = onSnapshot, modifier = Modifier.height(46.dp)) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.snapshot_add))
            }
        }
        if (state.history.isEmpty()) {
            Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)) {
                itemsIndexed(state.history, key = { _, item -> item.id }) { index, item ->
                    val isCurrent = index == state.historyIndex
                    val isUndone = index > state.historyIndex
                    val isSnapshot = state.snapshots.any { it.first == item.id }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.width(132.dp).height(96.dp).combinedClickable(
                            onClick = { viewModel.jumpToHistory(index) },
                            onLongClick = { viewModel.jumpToHistory(index) }
                        )
                    ) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.Start) {
                            Icon(
                                if (isSnapshot) Icons.Filled.Star else Icons.Filled.Edit,
                                contentDescription = null,
                                tint = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                "${index + 1}. ${item.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            if (state.snapshots.isNotEmpty()) {
                Text(stringResource(R.string.snapshots), style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.snapshots.forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { viewModel.restoreSnapshot(id) }, modifier = Modifier.height(40.dp)) { Text(stringResource(R.string.restore_snapshot)) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Export dialog

@Composable
fun ExportDialog(state: EditorUiState, viewModel: EditorViewModel, onDismiss: () -> Unit, onShare: (android.net.Uri) -> Unit) {
    var format by remember { mutableStateOf("PNG") }
    var quality by remember { mutableFloatStateOf(92f) }
    var watermark by remember { mutableStateOf("") }
    val formats = buildList {
        add("PNG"); add("JPG"); add("WEBP"); add("PSD"); add("PDF")
        if (state.docKind == com.photosam84.app.domain.model.DocumentKind.TEXT) add("TXT")
        add("PFORGE")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.export_format), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    formats.forEach { f ->
                        PanelChip(formatLabel(f), format == f, { format = f })
                    }
                }
                if (format == "JPG" || format == "WEBP") {
                    LabeledSlider(stringResource(R.string.export_quality), quality, 10f, 100f, "${quality.toInt()}%", Modifier.fillMaxWidth(), onChange = { quality = it })
                }
                if (format != "TXT" && format != "PFORGE") {
                    OutlinedTextField(value = watermark, onValueChange = { watermark = it }, label = { Text(stringResource(R.string.watermark)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Text(stringResource(R.string.export_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.export(format, quality.toInt(), watermark.ifBlank { null }, share = false); onDismiss() }) {
                    Text(stringResource(R.string.export_save))
                }
                Button(onClick = { viewModel.export(format, quality.toInt(), watermark.ifBlank { null }, share = true); onDismiss() }) {
                    Text(stringResource(R.string.export_share))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

fun formatLabel(format: String): String = when (format) {
    "PFORGE" -> "Projekt"
    "TXT" -> "Text"
    else -> format
}

// ---------------------------------------------------------------------------- Text layer editor

@Composable
fun TextEditorDialog(state: EditorUiState, viewModel: EditorViewModel, onColorPick: () -> Unit) {
    val editor = state.textEditor ?: return
    val d = editor.data
    var fontMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { viewModel.cancelTextEditor() },
        title = { Text(stringResource(R.string.text_editor_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = d.text, onValueChange = { viewModel.updateTextEditor(d.copy(text = it)) },
                    label = { Text(stringResource(R.string.text_content)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 180.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box { OutlinedButton(onClick = { fontMenu = true }, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.font) + ": " + d.font.name); Icon(Icons.Filled.ArrowDropDown, contentDescription = null) }
                        DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }) {
                            FontChoice.entries.forEach { f ->
                                DropdownMenuItem(text = { Text(f.name) }, onClick = { viewModel.updateTextEditor(d.copy(font = f, bold = f.name.contains("BOLD") || f.name.contains("BLACK"), italic = f == FontChoice.SERIF)); fontMenu = false })
                            }
                        }
                    }
                    OutlinedButton(onClick = onColorPick, modifier = Modifier.height(48.dp)) {
                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color(d.color)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.color))
                    }
                }
                LabeledSlider(stringResource(R.string.option_text_size), d.fontSize, 12f, 600f, "${d.fontSize.toInt()}", Modifier.fillMaxWidth(), onChange = { viewModel.updateTextEditor(d.copy(fontSize = it)) })
                LabeledSlider(stringResource(R.string.option_letter_spacing), d.letterSpacing, -0.1f, 0.5f, "%.2f".format(d.letterSpacing), Modifier.fillMaxWidth(), onChange = { viewModel.updateTextEditor(d.copy(letterSpacing = it)) })
                LabeledSlider(stringResource(R.string.option_line_height), d.lineHeight, 0.8f, 2.5f, "%.2f".format(d.lineHeight), Modifier.fillMaxWidth(), onChange = { viewModel.updateTextEditor(d.copy(lineHeight = it)) })
                LabeledSlider(stringResource(R.string.option_outline), d.outlineWidth, 0f, 24f, "${d.outlineWidth.toInt()}", Modifier.fillMaxWidth(), onChange = { viewModel.updateTextEditor(d.copy(outlineWidth = it)) })
                Text(stringResource(R.string.option_alignment), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelChip(stringResource(R.string.align_left), d.align == 0, { viewModel.updateTextEditor(d.copy(align = 0)) })
                    PanelChip(stringResource(R.string.align_center), d.align == 1, { viewModel.updateTextEditor(d.copy(align = 1)) })
                    PanelChip(stringResource(R.string.align_right), d.align == 2, { viewModel.updateTextEditor(d.copy(align = 2)) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanelChip(stringResource(R.string.bold), d.bold, { viewModel.updateTextEditor(d.copy(bold = !d.bold)) })
                    PanelChip(stringResource(R.string.italic), d.italic, { viewModel.updateTextEditor(d.copy(italic = !d.italic)) })
                    PanelChip(stringResource(R.string.option_shadow), d.shadow, { viewModel.updateTextEditor(d.copy(shadow = !d.shadow)) })
                }
            }
        },
        confirmButton = { Button(onClick = { viewModel.applyTextEditor() }, enabled = d.text.isNotBlank()) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = { viewModel.cancelTextEditor() }) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun TextDocumentDialog(state: EditorUiState, viewModel: EditorViewModel) {
    if (!state.showTextDocEditor) return
    var text by remember { mutableStateOf(viewModel.editorSession.doc?.sourceText ?: "") }
    AlertDialog(
        onDismissRequest = { viewModel.applyTextDocumentCancel() },
        title = { Text(stringResource(R.string.text_doc_title)) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(stringResource(R.string.text_content)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp))
        },
        confirmButton = { Button(onClick = { viewModel.applyTextDocument(text) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = { viewModel.applyTextDocumentCancel() }) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun RenameLayerDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.layer_name)) }, singleLine = true) },
        confirmButton = { Button(onClick = { onConfirm(name.trim()); onDismiss() }, enabled = name.isNotBlank()) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun SnapshotDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snapshot_add)) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.snapshot_prompt)) }, singleLine = true) },
        confirmButton = { Button(onClick = { onConfirm(name.trim().ifBlank { "Snapshot" }); onDismiss() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

// ---------------------------------------------------------------------------- Shared label helpers

fun blendLabelRes(mode: BlendMode): Int = when (mode) {
    BlendMode.NORMAL -> R.string.blend_normal
    BlendMode.MULTIPLY -> R.string.blend_multiply
    BlendMode.SCREEN -> R.string.blend_screen
    BlendMode.OVERLAY -> R.string.blend_overlay
    BlendMode.SOFT_LIGHT -> R.string.blend_soft_light
    BlendMode.HARD_LIGHT -> R.string.blend_hard_light
    BlendMode.DIFFERENCE -> R.string.blend_difference
    BlendMode.COLOR_DODGE -> R.string.blend_color_dodge
    BlendMode.COLOR_BURN -> R.string.blend_color_burn
    BlendMode.LIGHTEN -> R.string.blend_lighten
    BlendMode.DARKEN -> R.string.blend_darken
    BlendMode.LINEAR_DODGE -> R.string.blend_linear_dodge
    BlendMode.EXCLUSION -> R.string.blend_exclusion
    BlendMode.HUE -> R.string.blend_hue
    BlendMode.SATURATION -> R.string.blend_saturation
    BlendMode.COLOR -> R.string.blend_color
    BlendMode.LUMINOSITY -> R.string.blend_luminosity
}

fun brushLabelRes(type: com.photosam84.app.domain.model.BrushType): Int = when (type) {
    com.photosam84.app.domain.model.BrushType.ROUND -> R.string.brush_round
    com.photosam84.app.domain.model.BrushType.CALLIGRAPHY -> R.string.brush_calligraphy
    com.photosam84.app.domain.model.BrushType.TEXTURE -> R.string.brush_texture
    com.photosam84.app.domain.model.BrushType.AIRBRUSH -> R.string.brush_airbrush
    com.photosam84.app.domain.model.BrushType.SPRAY -> R.string.brush_spray
}
