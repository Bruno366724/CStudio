package com.example.cstudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cstudio.R
import com.example.cstudio.brush.Brush
import com.example.cstudio.brush.BrushSettings
import com.example.cstudio.brush.Brushes
import com.example.cstudio.color.SavedPalette
import com.example.cstudio.drawing.LiquifyMode
import com.example.cstudio.drawing.LiquifySettings
import com.example.cstudio.drawing.SelectionTool
import kotlin.math.roundToInt

private enum class EditorPanel {
    BRUSH,
    COLOR,
    PALETTES,
    LIQUIFY,
    SELECTION
}

@Composable
fun EditorToolbar(
    settings: BrushSettings,
    recentColors: List<Int>,
    palettes: List<SavedPalette>,
    layersPanelOpen: Boolean,
    eyedropperActive: Boolean,
    liquifySettings: LiquifySettings?,
    selectionTool: SelectionTool? = null,
    hasSelection: Boolean = false,
    selectionTolerance: Int = 24,
    selectionBusy: Boolean = false,
    onSettingsChange: (BrushSettings) -> Unit,
    onLiquifySettingsChange: (LiquifySettings?) -> Unit,
    onSelectionToolChange: (SelectionTool?) -> Unit = {},
    onSelectionToleranceChange: (Int) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onColorChanged: (Int) -> Unit,
    onColorSelectionFinished: (Int) -> Unit,
    onClearRecent: () -> Unit,
    onCreatePalette: (String) -> Boolean,
    onAddColorToPalette: (String, Int) -> Unit,
    onDeletePalette: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetViewport: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
    onHome: () -> Unit,
    onEyedropper: () -> Unit,
    onLayers: () -> Unit,
) {
    var activePanel by remember { mutableStateOf<EditorPanel?>(null) }
    var moreActionsExpanded by remember { mutableStateOf(false) }
    var lastDrawingBrush by remember { mutableStateOf(Brushes.PENCIL) }
    var liquifyDraft by remember { mutableStateOf(LiquifySettings()) }
    SideEffect { liquifySettings?.let { liquifyDraft = it } }
    val outsidePanelInteraction = remember { MutableInteractionSource() }
    val isEraser = settings.brush.isEraser
    val deactivateLiquify = {
        if (liquifySettings != null) onLiquifySettingsChange(null)
        if (selectionTool != null) onSelectionToolChange(null)
    }

    BackHandler(enabled = activePanel != null) {
        activePanel = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (activePanel != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = outsidePanelInteraction,
                        indication = null
                    ) { activePanel = null }
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(70.dp)
                .background(EditorColors.background)
                .border(1.dp, EditorColors.border)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorImageButton(
                    painter = painterResource(R.drawable.editor_brush),
                    description = "Pinceles",
                    selected = !isEraser && liquifySettings == null && selectionTool == null,
                    onClick = {
                        deactivateLiquify()
                        if (isEraser) {
                            onSettingsChange(settings.copy(brush = lastDrawingBrush))
                        }
                        activePanel = if (activePanel == EditorPanel.BRUSH) null else EditorPanel.BRUSH
                    }
                )
                EditorImageButton(
                    painter = painterResource(R.drawable.editor_eraser_mode),
                    description = if (isEraser) "Cambiar a pincel" else "Cambiar a borrador",
                    selected = isEraser && selectionTool == null,
                    onClick = {
                        deactivateLiquify()
                        if (isEraser) {
                            onSettingsChange(settings.copy(brush = lastDrawingBrush))
                        } else {
                            lastDrawingBrush = settings.brush
                            onSettingsChange(settings.copy(brush = Brushes.ERASER))
                        }
                    }
                )
                EditorImageButton(
                    painter = painterResource(R.drawable.editor_selection),
                    description = when {
                        selectionTool != null -> "Cancelar herramienta de selección"
                        hasSelection -> "Selección activa"
                        else -> "Herramientas de selección"
                    },
                    selected = selectionTool != null || hasSelection,
                    onClick = {
                        if (selectionTool != null) {
                            onSelectionToolChange(null)
                            activePanel = null
                        } else {
                            deactivateLiquify()
                            activePanel = if (activePanel == EditorPanel.SELECTION) {
                                null
                            } else {
                                EditorPanel.SELECTION
                            }
                        }
                    }
                )
                EditorImageButton(
                    painter = painterResource(R.drawable.editor_liquify),
                    description = if (liquifySettings == null) {
                        "Licuar"
                    } else {
                        "Licuar: ${liquifySettings.mode.label} activo"
                    },
                    selected = liquifySettings != null,
                    onClick = {
                        activePanel = if (activePanel == EditorPanel.LIQUIFY) {
                            null
                        } else {
                            EditorPanel.LIQUIFY
                        }
                    }
                )
                EditorImageButton(
                    painter = painterResource(R.drawable.editor_eyedropper),
                    description = if (eyedropperActive) "Cancelar cuentagotas" else "Cuentagotas",
                    selected = eyedropperActive,
                    onClick = {
                        deactivateLiquify()
                        onEyedropper()
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorImageButton(
                painter = painterResource(R.drawable.editor_undo),
                description = "Deshacer",
                onClick = {
                    deactivateLiquify()
                    onUndo()
                }
            )
            EditorImageButton(
                painter = painterResource(R.drawable.editor_redo),
                description = "Rehacer",
                onClick = {
                    deactivateLiquify()
                    onRedo()
                }
            )
            Box {
                TextButton(
                    onClick = { moreActionsExpanded = true },
                    modifier = Modifier
                        .background(EditorColors.button)
                        .border(1.dp, EditorColors.border)
                        .semantics { contentDescription = "Más acciones" }
                ) {
                    Text("⋮", fontSize = 28.sp, color = EditorColors.content)
                }
                MaterialTheme(colorScheme = EditorColors.colorScheme) {
                    DropdownMenu(
                        expanded = moreActionsExpanded,
                        onDismissRequest = { moreActionsExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Ajustar lienzo") },
                            onClick = {
                                moreActionsExpanded = false
                                deactivateLiquify()
                                onResetViewport()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Limpiar capa") },
                            onClick = {
                                moreActionsExpanded = false
                                deactivateLiquify()
                                onClear()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Inicio") },
                            onClick = {
                                moreActionsExpanded = false
                                deactivateLiquify()
                                onHome()
                            }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditorImageButton(
                painter = painterResource(R.drawable.editor_color_wheel),
                description = "Selector de color",
                selected = activePanel == EditorPanel.COLOR,
                onClick = {
                    activePanel = if (activePanel == EditorPanel.COLOR) null else EditorPanel.COLOR
                }
            )
            EditorImageButton(
                painter = painterResource(R.drawable.editor_palette),
                description = "Paletas guardadas",
                selected = activePanel == EditorPanel.PALETTES,
                onClick = {
                    activePanel = if (activePanel == EditorPanel.PALETTES) null else EditorPanel.PALETTES
                }
            )
        }

        EditorImageButton(
            painter = painterResource(R.drawable.editor_layers),
            description = "Capas",
            selected = layersPanelOpen,
            onClick = {
                deactivateLiquify()
                activePanel = null
                onLayers()
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
        )

        EditorImageButton(
            painter = painterResource(R.drawable.editor_export),
            description = "Exportar",
            onClick = {
                deactivateLiquify()
                onExport()
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 8.dp)
        )

        when (activePanel) {
            EditorPanel.BRUSH -> MaterialTheme(colorScheme = EditorColors.colorScheme) {
                BrushSettingsPanel(
                    settings = settings,
                    onBrushSelected = { brush ->
                        deactivateLiquify()
                        lastDrawingBrush = brush
                        onSettingsChange(settings.copy(brush = brush))
                    },
                    onSettingsChange = onSettingsChange,
                    onDismiss = { activePanel = null },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 78.dp, top = 8.dp)
                )
            }
            EditorPanel.LIQUIFY -> MaterialTheme(colorScheme = EditorColors.colorScheme) {
                LiquifySettingsPanel(
                    settings = liquifyDraft,
                    activeMode = liquifySettings?.mode,
                    onSettingsChange = { updated ->
                        liquifyDraft = updated
                        if (liquifySettings != null) onLiquifySettingsChange(updated)
                    },
                    onModeSelected = { mode ->
                        val updated = liquifyDraft.copy(mode = mode)
                        liquifyDraft = updated
                        onLiquifySettingsChange(updated)
                        activePanel = null
                    },
                    onDeactivate = {
                        onLiquifySettingsChange(null)
                        activePanel = null
                    },
                    onDismiss = { activePanel = null },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 78.dp, top = 8.dp)
                )
            }
            EditorPanel.SELECTION -> MaterialTheme(colorScheme = EditorColors.colorScheme) {
                SelectionSettingsPanel(
                    activeTool = selectionTool,
                    hasSelection = hasSelection,
                    tolerance = selectionTolerance,
                    busy = selectionBusy,
                    onToolSelected = {
                        deactivateLiquify()
                        onSelectionToolChange(it)
                        activePanel = null
                    },
                    onToleranceChange = onSelectionToleranceChange,
                    onClearSelection = onClearSelection,
                    onDismiss = { activePanel = null },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 78.dp, top = 8.dp)
                )
            }
            EditorPanel.COLOR, EditorPanel.PALETTES -> ColorPanel(
                mode = if (activePanel == EditorPanel.COLOR) {
                    ColorPanelMode.PICKER
                } else {
                    ColorPanelMode.PALETTES
                },
                argb = settings.color,
                recentColors = recentColors,
                palettes = palettes,
                onColorChanged = onColorChanged,
                onColorSelectionFinished = onColorSelectionFinished,
                onClearRecent = onClearRecent,
                onCreatePalette = onCreatePalette,
                onAddColorToPalette = onAddColorToPalette,
                onDeletePalette = onDeletePalette,
                onDismiss = { activePanel = null },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 70.dp, top = 8.dp)
            )
            null -> Unit
        }
    }
}

@Composable
private fun BrushSettingsPanel(
    settings: BrushSettings,
    onBrushSelected: (Brush) -> Unit,
    onSettingsChange: (BrushSettings) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.widthIn(max = 300.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, EditorColors.border),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = EditorColors.background
        )
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pinceles", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                EditorTextButton(onClick = onDismiss) { Text("Cerrar") }
            }
            Brushes.available.forEach { brush ->
                EditorTextButton(
                    onClick = { onBrushSelected(brush) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = brush.name
                            selected = settings.brush == brush
                            role = Role.Button
                        }
                ) {
                    Text(
                        text = if (settings.brush == brush) "✓  ${brush.name}" else brush.name,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text("Tamaño: ${settings.sizeDp.roundToInt()} dp")
            Slider(
                value = settings.sizeDp,
                onValueChange = { onSettingsChange(settings.copy(sizeDp = it)) },
                valueRange = 1f..60f
            )
            Text("Opacidad: ${(settings.opacity * 100).roundToInt()}%")
            Slider(
                value = settings.opacity,
                onValueChange = { onSettingsChange(settings.copy(opacity = it)) },
                valueRange = 0.05f..1f
            )
        }
    }
}

@Composable
private fun LiquifySettingsPanel(
    settings: LiquifySettings,
    activeMode: LiquifyMode?,
    onSettingsChange: (LiquifySettings) -> Unit,
    onModeSelected: (LiquifyMode) -> Unit,
    onDeactivate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.widthIn(max = 300.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, EditorColors.border),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = EditorColors.background
        )
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Licuar", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                EditorTextButton(onClick = onDismiss) { Text("Cerrar") }
            }
            Text("Modo")
            LiquifyMode.values().forEach { mode ->
                EditorTextButton(
                    onClick = { onModeSelected(mode) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = mode.label
                            selected = activeMode == mode
                            role = Role.Button
                        }
                ) {
                    Text(
                        text = if (activeMode == mode) "✓  ${mode.label}" else mode.label,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text("Tamaño: ${settings.sizeDp.roundToInt()} dp")
            Slider(
                value = settings.sizeDp,
                onValueChange = { onSettingsChange(settings.copy(sizeDp = it)) },
                valueRange = 12f..72f
            )
            Text("Intensidad: ${(settings.strength * 100).roundToInt()}%")
            Slider(
                value = settings.strength,
                onValueChange = { onSettingsChange(settings.copy(strength = it)) },
                valueRange = 0f..1f
            )
            if (activeMode != null) {
                EditorTextButton(
                    onClick = onDeactivate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Desactivar Licuar")
                }
            }
        }
    }
}

@Composable
private fun SelectionSettingsPanel(
    activeTool: SelectionTool?,
    hasSelection: Boolean,
    tolerance: Int,
    busy: Boolean,
    onToolSelected: (SelectionTool) -> Unit,
    onToleranceChange: (Int) -> Unit,
    onClearSelection: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.widthIn(max = 300.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, EditorColors.border),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = EditorColors.background
        )
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Selección", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                EditorTextButton(onClick = onDismiss) { Text("Cerrar") }
            }
            Text("Herramienta")
            SelectionTool.values().forEach { tool ->
                FilterChip(
                    selected = activeTool == tool,
                    onClick = { onToolSelected(tool) },
                    label = { Text(tool.label) }
                )
            }
            Text("Tolerancia de varita: $tolerance")
            Slider(
                value = tolerance.toFloat(),
                onValueChange = { onToleranceChange(it.roundToInt()) },
                valueRange = 0f..128f,
                steps = 127
            )
            when {
                busy -> Text("Calculando selección…")
                hasSelection -> Text(
                    "La selección limita el pincel y el borrador."
                )
                else -> Text("Elige una herramienta y marca un área del lienzo.")
            }
            if (hasSelection) {
                EditorTextButton(
                    onClick = onClearSelection,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Quitar selección")
                }
            }
        }
    }
}

@Composable
private fun EditorImageButton(
    painter: Painter,
    description: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(54.dp)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
                this.selected = selected
            }
    ) {
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
        )
        if (selected) {
            Box(modifier = Modifier.fillMaxSize().drawWithContent {
                drawContent()
                drawCornerFrame()
            })
        }
    }
}

private fun DrawScope.drawCornerFrame() {
    val color = EditorColors.accent
    val strokeWidth = 3.dp.toPx()
    val inset = 4.dp.toPx()
    val arm = 10.dp.toPx()
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    listOf(
        Offset(left, top) to Offset(left + arm, top),
        Offset(left, top) to Offset(left, top + arm),
        Offset(right - arm, top) to Offset(right, top),
        Offset(right, top) to Offset(right, top + arm),
        Offset(left, bottom) to Offset(left + arm, bottom),
        Offset(left, bottom - arm) to Offset(left, bottom),
        Offset(right - arm, bottom) to Offset(right, bottom),
        Offset(right, bottom - arm) to Offset(right, bottom)
    ).forEach { (start, end) ->
        drawLine(color, start, end, strokeWidth, cap = StrokeCap.Square)
    }
}
