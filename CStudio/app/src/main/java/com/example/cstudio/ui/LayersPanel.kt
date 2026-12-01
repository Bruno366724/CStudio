package com.example.cstudio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cstudio.drawing.LayerInfo

@Composable
fun LayersPanel(
    layers: List<LayerInfo>,
    activeLayerIndex: Int,
    onSelectLayer: (Int) -> Unit,
    onToggleVisibility: (Int, Boolean) -> Unit,
    onOpacityChange: (Int, Float) -> Unit,
    onAdd: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDeleteIndex by remember { mutableIntStateOf(-1) }
    val onMoveState = rememberUpdatedState(onMove)
    val activeInfo = layers.getOrNull(activeLayerIndex)
    val deleteLayerNumber = pendingDeleteIndex + 1

    Card(
        modifier = modifier.widthIn(max = 300.dp).fillMaxWidth().heightIn(max = 620.dp),
        border = BorderStroke(1.dp, EditorColors.border),
        colors = CardDefaults.cardColors(containerColor = EditorColors.background)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Capas", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                EditorTextButton(onClick = onDismiss) { Text("Cerrar") }
            }

            layers.indices.reversed().forEach { index ->
                val info = layers[index]
                var menuExpanded by remember(info.id) { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pointerInput(index) {
                            var draggedIndex = index
                            var dragDistance = 0f
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggedIndex = index
                                    dragDistance = 0f
                                },
                                onDragEnd = { dragDistance = 0f },
                                onDragCancel = { dragDistance = 0f },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragDistance += dragAmount.y
                                    val rowHeight = size.height.toFloat().coerceAtLeast(1f)
                                    while (dragDistance <= -rowHeight && draggedIndex < layers.lastIndex) {
                                        onMoveState.value(draggedIndex, 1)
                                        draggedIndex++
                                        dragDistance += rowHeight
                                    }
                                    while (dragDistance >= rowHeight && draggedIndex > 0) {
                                        onMoveState.value(draggedIndex, -1)
                                        draggedIndex--
                                        dragDistance -= rowHeight
                                    }
                                    if (draggedIndex == 0 && dragDistance > 0f ||
                                        draggedIndex == layers.lastIndex && dragDistance < 0f
                                    ) {
                                        dragDistance = 0f
                                    }
                                }
                            )
                        }
                        .clickable { onSelectLayer(index) }
                        .semantics {
                            contentDescription = "Capa ${index + 1}"
                            selected = index == activeLayerIndex
                            role = Role.Button
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (if (index == activeLayerIndex) "● " else "") + "Capa ${index + 1}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    EditorTextButton(
                        onClick = { onToggleVisibility(index, !info.visible) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = if (info.visible) {
                                    "Ocultar capa ${index + 1}"
                                } else {
                                    "Mostrar capa ${index + 1}"
                                }
                            }
                    ) {
                        Text(if (info.visible) "Ocultar" else "Mostrar")
                    }
                    Box {
                        EditorTextButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.semantics {
                                contentDescription = "Opciones de capa ${index + 1}"
                            }
                        ) {
                            Text("⋮")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Subir") },
                                enabled = index < layers.lastIndex,
                                onClick = {
                                    menuExpanded = false
                                    onMove(index, 1)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Bajar") },
                                enabled = index > 0,
                                onClick = {
                                    menuExpanded = false
                                    onMove(index, -1)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Limpiar capa") },
                                onClick = {
                                    menuExpanded = false
                                    onSelectLayer(index)
                                    onClear()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Eliminar capa") },
                                enabled = layers.size > 1,
                                onClick = {
                                    menuExpanded = false
                                    pendingDeleteIndex = index
                                }
                            )
                        }
                    }
                }
            }

            Text("Opacidad: ${((activeInfo?.opacity ?: 1f) * 100).toInt()}%")
            Slider(
                value = activeInfo?.opacity ?: 1f,
                onValueChange = { opacity -> onOpacityChange(activeLayerIndex, opacity) },
                enabled = activeInfo != null
            )

            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditorColors.button,
                    contentColor = EditorColors.content
                )
            ) { Text("Agregar capa") }
        }
    }

    if (pendingDeleteIndex >= 0) {
        AlertDialog(
            onDismissRequest = { pendingDeleteIndex = -1 },
            title = { Text("Borrar capa") },
            text = {
                Text("¿Borrar la capa $deleteLayerNumber? Sus trazos dejarán de estar en el historial de deshacer.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSelectLayer(pendingDeleteIndex)
                        pendingDeleteIndex = -1
                        onDelete()
                    }
                ) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteIndex = -1 }) { Text("Cancelar") }
            }
        )
    }
}
