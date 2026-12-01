package com.example.cstudio

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cstudio.drawing.LayerInfo
import com.example.cstudio.ui.LayersPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayersPanelAccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun layerRowsExposeSelectionAndVisibilityActions() {
        composeRule.setContent {
            MaterialTheme {
                LayersPanel(
                    layers = listOf(
                        LayerInfo("layer-bottom", visible = false, opacity = 1f),
                        LayerInfo("layer-top", visible = true, opacity = 1f)
                    ),
                    activeLayerIndex = 1,
                    onSelectLayer = {},
                    onToggleVisibility = { _, _ -> },
                    onOpacityChange = { _, _ -> },
                    onAdd = {},
                    onMove = { _, _ -> },
                    onClear = {},
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Capa 2").assertIsSelected()
        composeRule.onNodeWithContentDescription("Capa 1").assertIsNotSelected()
        composeRule.onNodeWithContentDescription("Ocultar capa 2").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mostrar capa 1").assertIsDisplayed()
    }

    @Test
    fun draggingLayerUpMovesItAboveTheNextLayer() {
        val move = mutableStateOf<Pair<Int, Int>?>(null)
        composeRule.setContent {
            MaterialTheme {
                LayersPanel(
                    layers = listOf(
                        LayerInfo("layer-bottom", visible = true, opacity = 1f),
                        LayerInfo("layer-top", visible = true, opacity = 1f)
                    ),
                    activeLayerIndex = 0,
                    onSelectLayer = {},
                    onToggleVisibility = { _, _ -> },
                    onOpacityChange = { _, _ -> },
                    onAdd = {},
                    onMove = { index, delta -> move.value = index to delta },
                    onClear = {},
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }

        val layerRow = composeRule.onNodeWithContentDescription("Capa 1")
        val rowBounds = layerRow.getBoundsInRoot()
        val rowHeight = with(composeRule.density) {
            (rowBounds.bottom - rowBounds.top).toPx()
        }
        layerRow.performTouchInput {
            down(center)
            advanceEventTime(600)
            moveTo(center + Offset(0f, -rowHeight * 1.2f))
            advanceEventTime(100)
            up()
        }

        composeRule.runOnIdle {
            assertEquals(0 to 1, move.value)
        }
    }

    @Test
    fun layerOverflowCanClearTheSelectedLayer() {
        val selectedLayer = mutableStateOf(-1)
        val cleared = mutableStateOf(false)
        composeRule.setContent {
            MaterialTheme {
                LayersPanel(
                    layers = listOf(
                        LayerInfo("layer-bottom", visible = true, opacity = 1f),
                        LayerInfo("layer-top", visible = true, opacity = 1f)
                    ),
                    activeLayerIndex = 0,
                    onSelectLayer = { selectedLayer.value = it },
                    onToggleVisibility = { _, _ -> },
                    onOpacityChange = { _, _ -> },
                    onAdd = {},
                    onMove = { _, _ -> },
                    onClear = { cleared.value = true },
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Opciones de capa 2").performClick()
        composeRule.onNodeWithText("Limpiar capa").performClick()

        composeRule.runOnIdle {
            assertEquals(1, selectedLayer.value)
            assertEquals(true, cleared.value)
        }
    }
}
