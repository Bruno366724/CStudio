package com.example.cstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cstudio.R
import com.example.cstudio.color.SavedPalette
import kotlin.math.roundToInt

enum class ColorPanelMode {
    PICKER,
    PALETTES
}

@Composable
fun ColorPanel(
    mode: ColorPanelMode,
    argb: Int,
    recentColors: List<Int>,
    palettes: List<SavedPalette>,
    onColorChanged: (Int) -> Unit,
    onColorSelectionFinished: (Int) -> Unit,
    onClearRecent: () -> Unit,
    onCreatePalette: (String) -> Boolean,
    onAddColorToPalette: (String, Int) -> Unit,
    onDeletePalette: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var opacityColor by remember { mutableIntStateOf(argb) }
    SideEffect { opacityColor = argb }
    val alpha = ((argb ushr 24) and 0xFF) / 255f

    MaterialTheme(colorScheme = EditorColors.colorScheme) {
        Card(
            modifier = modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth()
                .heightIn(max = if (mode == ColorPanelMode.PICKER) 520.dp else 700.dp),
            shape = RoundedCornerShape(0.dp),
            border = BorderStroke(1.dp, EditorColors.border),
            colors = CardDefaults.cardColors(containerColor = EditorColors.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                if (mode == ColorPanelMode.PICKER) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .background(EditorColors.panelHeader),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.color_panel_title),
                            contentDescription = "Color",
                            modifier = Modifier.size(width = 85.dp, height = 42.dp)
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    ColorWheel(
                        argb = argb,
                        allowAlpha = false,
                        onColorChanged = { onColorChanged(preserveSourceAlpha(it, argb)) },
                        onSelectionFinished = {
                            onColorSelectionFinished(preserveSourceAlpha(it, argb))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        showBrightnessSlider = false
                    )
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.color_panel_hex),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 28.dp)
                            .size(width = 53.dp, height = 32.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    ColorHexInput(
                        argb = argb,
                        allowAlpha = false,
                        onColorChanged = { onColorChanged(preserveSourceAlpha(it, argb)) },
                        onSelectionFinished = {
                            onColorSelectionFinished(preserveSourceAlpha(it, argb))
                        },
                        modifier = Modifier
                            .padding(start = 28.dp)
                            .width(178.dp),
                        compactDesign = true
                    )
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.color_panel_opacity),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 28.dp)
                            .size(width = 116.dp, height = 33.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Slider(
                        value = alpha,
                        onValueChange = { value ->
                            val updated = withAlpha(argb, (value * 255f).roundToInt())
                            opacityColor = updated
                            onColorChanged(updated)
                        },
                        onValueChangeFinished = {
                            onColorSelectionFinished(opacityColor)
                        },
                        modifier = Modifier
                            .padding(horizontal = 28.dp)
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("color-opacity-slider")
                            .semantics {
                                contentDescription = "Opacidad del color"
                            },
                        valueRange = 0f..1f
                    )
                    Spacer(Modifier.height(32.dp))
                } else {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Paletas", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.weight(1f))
                            EditorTextButton(onClick = onDismiss) { Text("Cerrar") }
                        }
                        Text("Colores recientes", style = MaterialTheme.typography.titleMedium)
                        RecentColorsRow(
                            colors = recentColors,
                            selectedColor = argb,
                            onColorSelected = {
                                onColorChanged(it)
                                onColorSelectionFinished(it)
                            },
                            onClear = onClearRecent,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Paletas guardadas", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.weight(1f))
                            EditorTextButton(onClick = { showCreateDialog = true }) { Text("Nueva") }
                        }
                        if (palettes.isEmpty()) {
                            Text("Crea una paleta para guardar colores.")
                        } else {
                            palettes.forEach { palette ->
                                SavedPaletteRow(
                                    palette = palette,
                                    selectedColor = argb,
                                    onColorSelected = {
                                        onColorChanged(it)
                                        onColorSelectionFinished(it)
                                    },
                                    onAddCurrentColor = { onAddColorToPalette(palette.name, argb) },
                                    onDelete = { pendingDelete = palette.name }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showCreateDialog) {
            CreatePaletteDialog(
                onDismiss = { showCreateDialog = false },
                onCreate = { name ->
                    if (onCreatePalette(name)) {
                        showCreateDialog = false
                        true
                    } else {
                        false
                    }
                }
            )
        }

        pendingDelete?.let { name ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Eliminar paleta") },
                text = { Text("¿Eliminar la paleta \"$name\"?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeletePalette(name)
                            pendingDelete = null
                        }
                    ) { Text("Eliminar") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
                }
            )
        }
    }
}

private fun preserveSourceAlpha(color: Int, sourceColor: Int): Int =
    withAlpha(color, (sourceColor ushr 24) and 0xFF)

private fun withAlpha(color: Int, alpha: Int): Int =
    (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 0xFF)) shl 24)

@Composable
private fun SavedPaletteRow(
    palette: SavedPalette,
    selectedColor: Int,
    onColorSelected: (Int) -> Unit,
    onAddCurrentColor: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(palette.name, modifier = Modifier.weight(1f))
            EditorTextButton(
                onClick = onDelete,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Eliminar")
            }
        }
        EditorTextButton(
            onClick = onAddCurrentColor,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
        ) {
            Text("Añadir color actual")
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            palette.colors.forEach { color ->
                val isSelected = color == selectedColor
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(color) }
                        .semantics {
                            contentDescription = "Color de ${palette.name}"
                            selected = isSelected
                            role = Role.Button
                        }
                )
            }
        }
    }
}

@Composable
private fun CreatePaletteDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Boolean
) {
    var name by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva paleta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text("Nombre") },
                    singleLine = true,
                    isError = nameError
                )
                if (nameError) {
                    Text(
                        if (name.isBlank()) "Escribe un nombre." else "Ya existe una paleta con ese nombre.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorColors.button,
                    contentColor = EditorColors.content
                ),
                onClick = {
                    nameError = !onCreate(name)
                }
            ) { Text("Crear") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
