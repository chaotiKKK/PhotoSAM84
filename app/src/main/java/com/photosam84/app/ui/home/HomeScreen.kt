package com.photosam84.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.photosam84.app.BuildConfig
import com.photosam84.app.R
import com.photosam84.app.data.UpdateInfo
import com.photosam84.app.domain.model.Document
import com.photosam84.app.ui.HomeUiState
import com.photosam84.app.ui.HomeViewModel
import com.photosam84.app.ui.components.ColorPickerDialog
import com.photosam84.app.ui.theme.buildColorScheme
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDocument: (Document) -> Unit,
    onOpenUri: (Uri) -> Unit
) {
    val state by viewModel.state.collectAsState()
    var showNewDoc by remember { mutableStateOf(false) }
    var showNewText by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showGestures by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(!state.onboardingDone) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenUri(uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenUri(uri)
    }
    val textPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenUri(uri)
    }
    val anyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenUri(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showGestures = true }) {
                        Icon(Icons.Filled.Help, contentDescription = stringResource(R.string.gesture_help_title))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.home_hero_title), style = MaterialTheme.typography.titleLarge)
                        }
                        Text(stringResource(R.string.home_hero_body), style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { showNewDoc = true },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.new_document))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = { imagePicker.launch(arrayOf("image/*", "image/vnd.adobe.photoshop", "application/octet-stream")) },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.open_file))
                            }
                            FilledTonalButton(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.open_pdf))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = { textPicker.launch(arrayOf("text/*")) },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.open_text))
                            }
                            FilledTonalButton(
                                onClick = { showNewText = true },
                                modifier = Modifier.weight(1f).height(52.dp)
                            ) {
                                Icon(Icons.Filled.TextFields, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.open_text_new))
                            }
                        }
                        TextButton(onClick = { anyPicker.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.open_any_file))
                        }
                    }
                }
            }

            if (state.hasAutosave) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.recover_autosave), style = MaterialTheme.typography.titleMedium)
                            }
                            Text(stringResource(R.string.recover_autosave_body), style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = {
                                    viewModel.recoverAutosave()?.let(onOpenDocument)
                                }, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.recover)) }
                                OutlinedButton(onClick = { viewModel.discardAutosave() }, modifier = Modifier.height(48.dp)) {
                                    Text(stringResource(R.string.discard))
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.recent_title), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (state.recents.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_recent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(state.recents, key = { it.path }) { item ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth().clickable {
                            viewModel.openRecent(item)?.let(onOpenDocument)
                        }
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val thumb = state.thumbs[item.path]
                                if (thumb != null) {
                                    Image(thumb.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    "${item.width} × ${item.height} px · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(item.timestamp)),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewModel.deleteRecent(item) }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().clickable { showGestures = true }
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.quick_start_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.quick_start_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showNewDoc) {
        NewDocumentDialog(
            onDismiss = { showNewDoc = false },
            onCreate = { name, w, h, dpi, bg ->
                showNewDoc = false
                viewModel.createDocument(name, w, h, dpi, bg)?.let(onOpenDocument)
            }
        )
    }
    if (showNewText) {
        NewTextDialog(
            onDismiss = { showNewText = false },
            onCreate = { name, text ->
                showNewText = false
                onOpenDocument(viewModel.openTextDocument(name, text))
            }
        )
    }
    if (showSettings) {
        SettingsDialog(state = state, viewModel = viewModel, onDismiss = { showSettings = false })
    }
    if (showGestures) {
        GestureHelpDialog(onDismiss = { showGestures = false })
    }
    if (!state.onboardingDone || showOnboarding) {
        if (!state.onboardingDone) {
            OnboardingDialog(onDone = {
                viewModel.completeOnboarding()
                showOnboarding = false
            })
        }
    }
    val update = state.updateAvailable
    if (update != null) {
        UpdateDialog(
            state = state,
            update = update,
            onUpdate = { viewModel.downloadAndInstallUpdate() },
            onLater = { viewModel.dismissUpdate() }
        )
    }
}

@Composable
private fun UpdateDialog(state: HomeUiState, update: UpdateInfo, onUpdate: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!state.updateDownloading) onLater() },
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.update_available_body, BuildConfig.VERSION_NAME, update.version),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (update.notes.isNotEmpty()) {
                    Text(
                        update.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())
                    )
                }
                if (state.updateDownloading) {
                    LinearProgressIndicator(progress = { state.updateProgress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(
                        stringResource(R.string.update_downloading, state.updateProgress),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                state.updateStatus?.let { res ->
                    Text(stringResource(res), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            Button(onClick = onUpdate, enabled = !state.updateDownloading) { Text(stringResource(R.string.update_now)) }
        },
        dismissButton = {
            TextButton(onClick = onLater, enabled = !state.updateDownloading) { Text(stringResource(R.string.update_later)) }
        }
    )
}

// ---------------------------------------------------------------------------- Dialogs

@Composable
private fun NewDocumentDialog(onDismiss: () -> Unit, onCreate: (String, Int, Int, Int, Int?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var width by remember { mutableStateOf("2048") }
    var height by remember { mutableStateOf("2048") }
    var unit by remember { mutableIntStateOf(0) } // 0 px, 1 mm, 2 inch
    var dpi by remember { mutableStateOf("300") }
    var bgMode by remember { mutableIntStateOf(1) } // 0 transparent, 1 white, 2 color
    var bgColor by remember { mutableStateOf(0xFF5FE3CE.toInt()) }
    var colorPicker by remember { mutableStateOf(false) }

    val dpiValue = dpi.toFloatOrNull()?.coerceIn(36f, 1200f) ?: 72f
    fun toPx(v: String): Int {
        val n = v.toFloatOrNull() ?: return 0
        return when (unit) {
            0 -> n.roundToInt()
            1 -> (n / 25.4f * dpiValue).roundToInt()
            else -> (n * dpiValue).roundToInt()
        }
    }
    val wPx = toPx(width)
    val hPx = toPx(height)
    val valid = wPx in 16..12000 && hPx in 16..12000

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.doc_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.doc_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.doc_unit), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.unit_px, R.string.unit_mm, R.string.unit_inch).forEachIndexed { i, res ->
                        FilterChip(selected = unit == i, onClick = {
                            if (unit != i) {
                                // Convert current value so the physical size stays roughly equal
                                val n = width.toFloatOrNull()
                                if (n != null) {
                                    val px = when (unit) { 0 -> n; 1 -> n / 25.4f * dpiValue; else -> n * dpiValue }
                                    width = when (i) { 0 -> px.roundToInt().toString(); 1 -> "%.1f".format(px / dpiValue * 25.4f); else -> "%.2f".format(px / dpiValue) }
                                    val n2 = height.toFloatOrNull()
                                    if (n2 != null) {
                                        val px2 = when (unit) { 0 -> n2; 1 -> n2 / 25.4f * dpiValue; else -> n2 * dpiValue }
                                        height = when (i) { 0 -> px2.roundToInt().toString(); 1 -> "%.1f".format(px2 / dpiValue * 25.4f); else -> "%.2f".format(px2 / dpiValue) }
                                    }
                                }
                                unit = i
                            }
                        }, label = { Text(stringResource(res)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = width, onValueChange = { width = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.doc_width)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = height, onValueChange = { height = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.doc_height)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = dpi, onValueChange = { dpi = it.filter { c -> c.isDigit() } }, label = { Text(stringResource(R.string.doc_dpi)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.doc_background), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.bg_transparent, R.string.bg_white, R.string.bg_color).forEachIndexed { i, res ->
                        FilterChip(selected = bgMode == i, onClick = { bgMode = i }, label = { Text(stringResource(res)) })
                    }
                }
                if (bgMode == 2) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(bgColor)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)))
                        OutlinedButton(onClick = { colorPicker = true }) { Text(stringResource(R.string.bg_color)) }
                    }
                }
                Text(
                    "${wPx.coerceAtLeast(0)} × ${hPx.coerceAtLeast(0)} px",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                val bg = when (bgMode) { 0 -> null; 1 -> 0xFFFFFFFF.toInt(); else -> bgColor }
                onCreate(name.ifBlank { "Untitled" }, wPx, hPx, dpiValue.roundToInt(), bg)
            }) { Text(stringResource(R.string.doc_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
    if (colorPicker) {
        ColorPickerDialog(
            title = stringResource(R.string.bg_color),
            initial = bgColor,
            onPick = { bgColor = it; colorPicker = false },
            onDismiss = { colorPicker = false }
        )
    }
}

@Composable
private fun NewTextDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.text_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.doc_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(stringResource(R.string.text_content)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp))
            }
        },
        confirmButton = {
            Button(enabled = text.isNotBlank(), onClick = { onCreate(name.ifBlank { "Dokument" }, text) }) { Text(stringResource(R.string.doc_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun SettingsDialog(state: HomeUiState, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    val dark = when (state.darkMode) { 1 -> false; 2 -> true; else -> androidx.compose.foundation.isSystemInDarkTheme() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.theme_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(0, 1, 2, 3).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { id ->
                            val scheme = buildColorScheme(id, dark)
                            val label = stringResource(
                                when (id) { 0 -> R.string.theme_minze; 1 -> R.string.theme_turquoise; 2 -> R.string.theme_aqua; else -> R.string.theme_petrol }
                            )
                            val selected = state.themeId == id
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer),
                                modifier = Modifier.weight(1f).border(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) scheme.primary else scheme.outlineVariant,
                                    RoundedCornerShape(14.dp)
                                ).clickable { viewModel.setTheme(id) }
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(scheme.primary))
                                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(scheme.primaryContainer))
                                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(scheme.tertiary))
                                    }
                                    Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                                    Text(
                                        stringResource(if (selected) R.string.selected else R.string.tap_to_select),
                                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.mode_auto, R.string.mode_light, R.string.mode_dark).forEachIndexed { i, res ->
                        FilterChip(selected = state.darkMode == i, onClick = { viewModel.setDarkMode(i) }, label = { Text(stringResource(res)) })
                    }
                }
                SettingSwitch(stringResource(R.string.dynamic_color), state.dynamicColor) { viewModel.setDynamic(it) }
                HorizontalDivider()
                Text(stringResource(R.string.accessibility), style = MaterialTheme.typography.titleMedium)
                SettingSwitch(stringResource(R.string.large_text), state.largeText) { viewModel.setLargeText(it) }
                SettingSwitch(stringResource(R.string.haptics), state.haptics) { viewModel.setHaptics(it) }
                HorizontalDivider()
                Text(stringResource(R.string.stylus_title), style = MaterialTheme.typography.titleMedium)
                SettingSwitch(stringResource(R.string.stylus_only), state.stylusOnly) { viewModel.setStylusOnly(it) }
                SettingSwitch(stringResource(R.string.invert_gestures), state.invertGestures) { viewModel.setInvertGestures(it) }
                HorizontalDivider()
                Text(stringResource(R.string.gesture_help_title), style = MaterialTheme.typography.titleMedium)
                SettingSwitch(stringResource(R.string.one_hand_mode), state.oneHand) { viewModel.setOneHand(it) }
                HorizontalDivider()
                Text(stringResource(R.string.update_section), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.update_version_line, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { viewModel.checkForUpdates(manual = true) }, enabled = !state.updateChecking) {
                    Icon(Icons.Filled.Refresh, contentDescription = null); Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (state.updateChecking) R.string.update_checking else R.string.update_check))
                }
                state.updateStatus?.let { res ->
                    Text(stringResource(res), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = { viewModel.resetOnboarding(); onDismiss() }) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.show_onboarding))
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun OnboardingDialog(onDone: () -> Unit) {
    val pages = listOf(
        Triple(Icons.Filled.Add, R.string.ob_title1, R.string.ob_body1),
        Triple(Icons.Filled.TouchApp, R.string.ob_title2, R.string.ob_body2),
        Triple(Icons.Filled.Palette, R.string.ob_title3, R.string.ob_body3),
        Triple(Icons.Filled.Description, R.string.ob_title4, R.string.ob_body4)
    )
    var page by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).heightIn(max = maxHeight)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(pages[page].first, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(pages[page].second), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = onDone) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.skip)) }
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text(stringResource(pages[page].third), style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pages.indices.forEach { i ->
                            Box(
                                Modifier.size(width = if (i == page) 26.dp else 10.dp, height = 10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDone, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.skip)) }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { if (page < pages.size - 1) page++ else onDone() },
                            modifier = Modifier.height(48.dp).semantics { contentDescription = "Onboarding" }
                        ) { Text(stringResource(if (page < pages.size - 1) R.string.next else R.string.start)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gesture_help_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                GestureRow(R.string.gesture_zoom_title, R.string.gesture_zoom_body)
                GestureRow(R.string.gesture_pan_title, R.string.gesture_pan_body)
                GestureRow(R.string.gesture_rotate_title, R.string.gesture_rotate_body)
                GestureRow(R.string.gesture_undo_title, R.string.gesture_undo_body)
                GestureRow(R.string.gesture_redo_title, R.string.gesture_redo_body)
                GestureRow(R.string.gesture_tap_title, R.string.gesture_tap_body)
                GestureRow(R.string.gesture_hold_title, R.string.gesture_hold_body)
                GestureRow(R.string.gesture_edges_title, R.string.gesture_edges_body)
                GestureRow(R.string.gesture_stylus_title, R.string.gesture_stylus_body)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.close)) } }
    )
}

@Composable
private fun GestureRow(title: Int, body: Int) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
