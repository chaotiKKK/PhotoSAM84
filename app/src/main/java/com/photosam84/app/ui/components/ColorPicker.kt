package com.photosam84.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photosam84.app.R
import kotlin.math.roundToInt

fun argbOf(color: Color): Int = android.graphics.Color.argb(
    (color.alpha * 255f).roundToInt(),
    (color.red * 255f).roundToInt(),
    (color.green * 255f).roundToInt(),
    (color.blue * 255f).roundToInt()
)

private val SWATCHES = listOf(
    0xFF000000, 0xFF424242, 0xFF757575, 0xFFBDBDBD, 0xFFFFFFFF, 0xFF7F0000, 0xFFD32F2F, 0xFFFF5252, 0xFFFF8A80,
    0xFFE65100, 0xFFFF9800, 0xFFFFC107, 0xFFFFEB3B, 0xFFFFF59D, 0xFF1B5E20, 0xFF2E7D32, 0xFF4CAF50, 0xFF8BC34A,
    0xFF00695C, 0xFF009688, 0xFF00BFA5, 0xFF4DD0E1, 0xFF00ACC1, 0xFF006064, 0xFF0D47A1, 0xFF1976D2, 0xFF42A5F5,
    0xFF1A237E, 0xFF3F51B5, 0xFF7986CB, 0xFF4A148C, 0xFF7B1FA2, 0xFFAB47BC, 0xFF880E4F, 0xFFC2185B, 0xFFF06292
).map { Color(it.toInt()) }

@Composable
fun ColorPickerDialog(
    title: String,
    initial: Int,
    allowTransparent: Boolean = false,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var color by remember { mutableStateOf(Color(initial)) }
    var alpha by remember { mutableStateOf(Color(initial).alpha) }
    val fieldLabel = stringResource(R.string.a11y_color_value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .size(width = 240.dp, height = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(color.red, color.green, color.blue, alpha))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .semantics { contentDescription = fieldLabel }
                )
                Text(stringResource(R.string.color_presets), style = MaterialTheme.typography.labelLarge)
                // Swatch grid: 6 per row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SWATCHES.chunked(6).forEachIndexed { rowIndex, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEachIndexed { i, swatch ->
                                val idx = rowIndex * 6 + i + 1
                                val label = stringResource(R.string.a11y_color_swatch, idx)
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        .clickable {
                                            color = swatch
                                            alpha = 1f
                                        }
                                        .semantics { contentDescription = label }
                                )
                            }
                        }
                    }
                }
                Text(stringResource(R.string.color_red), style = MaterialTheme.typography.labelMedium)
                Slider(value = color.red, onValueChange = { color = color.copy(red = it) })
                Text(stringResource(R.string.color_green), style = MaterialTheme.typography.labelMedium)
                Slider(value = color.green, onValueChange = { color = color.copy(green = it) })
                Text(stringResource(R.string.color_blue), style = MaterialTheme.typography.labelMedium)
                Slider(value = color.blue, onValueChange = { color = color.copy(blue = it) })
                if (allowTransparent) {
                    Text(stringResource(R.string.color_alpha), style = MaterialTheme.typography.labelMedium)
                    Slider(value = alpha, onValueChange = { alpha = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onPick(
                    android.graphics.Color.argb(
                        (alpha * 255f).roundToInt(),
                        (color.red * 255f).roundToInt(),
                        (color.green * 255f).roundToInt(),
                        (color.blue * 255f).roundToInt()
                    )
                )
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
