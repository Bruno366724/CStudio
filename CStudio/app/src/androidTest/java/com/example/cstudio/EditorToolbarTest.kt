package com.example.cstudio

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.cstudio.brush.BrushSettings
import com.example.cstudio.brush.Brushes
import com.example.cstudio.drawing.LiquifyMode
import com.example.cstudio.drawing.LiquifySettings
import com.example.cstudio.drawing.SelectionTool
import com.example.cstudio.ui.EditorToolbar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorToolbarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun colorPickerAndSavedPalettesOpenFromSeparateButtons() {
        composeRule.setContent {
            MaterialTheme {
                EditorToolbar(
                    settings = BrushSettings(0xFF000000.toInt(), 12f, 1f, Brushes.PENCIL),
                    recentColors = emptyList(),
                    palettes = emptyList(),
                    layersPanelOpen = false,
                    eyedropperActive = false,
                    liquifySettings = null,
                    onSettingsChange = {},
                    onLiquifySettingsChange = {},
                    onColorChanged = {},
                    onColorSelectionFinished = {},
                    onClearRecent = {},
                    onCreatePalette = { false },
                    onAddColorToPalette = { _, _ -> },
                    onDeletePalette = {},
                    onUndo = {},
                    onRedo = {},
                    onResetViewport = {},
                    onClear = {},
                    onExport = {},
                    onHome = {},
                    onEyedropper = {},
                    onLayers = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Selector de color").performClick()
        composeRule.onNodeWithContentDescription("Rueda de color").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Color").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("HEX").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Opacidad del color").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Paletas guardadas").performClick()
        composeRule.onNodeWithText("Paletas guardadas").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Rueda de color").assertCountEquals(0)
    }

    @Test
    fun colorWheelAndHexInputUpdateTheBrushColor() {
        val selectedColor = mutableStateOf(0xFF000000.toInt())
        composeRule.setContent {
            MaterialTheme {
                EditorToolbar(
                    settings = BrushSettings(selectedColor.value, 12f, 1f, Brushes.PENCIL),
                    recentColors = emptyList(),
                    palettes = emptyList(),
                    layersPanelOpen = false,
                    eyedropperActive = false,
                    liquifySettings = null,
                    onSettingsChange = {},
                    onLiquifySettingsChange = {},
                    onColorChanged = { selectedColor.value = it },
                    onColorSelectionFinished = {},
                    onClearRecent = {},
                    onCreatePalette = { false },
                    onAddColorToPalette = { _, _ -> },
                    onDeletePalette = {},
                    onUndo = {},
                    onRedo = {},
                    onResetViewport = {},
                    onClear = {},
                    onExport = {},
                    onHome = {},
                    onEyedropper = {},
                    onLayers = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Selector de color").performClick()
        val wheel = composeRule.onNodeWithContentDescription("Rueda de color")
        val wheelBounds = wheel.getBoundsInRoot()
        val wheelSize = with(composeRule.density) {
            Offset(
                (wheelBounds.right - wheelBounds.left).toPx(),
                (wheelBounds.bottom - wheelBounds.top).toPx()
            )
        }
        val wheelPadding = with(composeRule.density) { 12.dp.toPx() }
        val radius = minOf(wheelSize.x, wheelSize.y) / 2f - wheelPadding
        val triangleRadius = radius * 0.91f
        val center = Offset(wheelSize.x / 2f, wheelSize.y / 2f)
        val redPoint = Offset(
            center.x + triangleRadius * 0.737f,
            center.y - triangleRadius * 0.665f
        )
        wheel.performTouchInput {
            click(redPoint)
        }
        composeRule.runOnIdle {
            assertEquals(0xFFFF0000.toInt(), selectedColor.value)
        }

        val blackPoint = Offset(
            center.x + triangleRadius * 0.131f,
            center.y + triangleRadius * 0.997f
        )
        wheel.performTouchInput { click(blackPoint) }
        composeRule.runOnIdle {
            assertEquals(0xFF000000.toInt(), selectedColor.value)
        }

        composeRule.onNodeWithTag("color-hex-input").performTextClearance()
        composeRule.onNodeWithTag("color-hex-input").performTextInput("#00FF00")
        composeRule.runOnIdle {
            assertEquals(0xFF00FF00.toInt(), selectedColor.value)
        }
    }

    @Test
    fun colorOpacitySliderUpdatesAlphaAndHexKeepsIt() {
        val selectedColor = mutableStateOf(0xFF000000.toInt())
        composeRule.setContent {
            MaterialTheme {
                EditorToolbar(
                    settings = BrushSettings(selectedColor.value, 12f, 1f, Brushes.PENCIL),
                    recentColors = emptyList(),
                    palettes = emptyList(),
                    layersPanelOpen = false,
                    eyedropperActive = false,
                    liquifySettings = null,
                    onSettingsChange = {},
                    onLiquifySettingsChange = {},
                    onColorChanged = { selectedColor.value = it },
                    onColorSelectionFinished = {},
                    onClearRecent = {},
                    onCreatePalette = { false },
                    onAddColorToPalette = { _, _ -> },
                    onDeletePalette = {},
                    onUndo = {},
                    onRedo = {},
                    onResetViewport = {},
                    onClear = {},
                    onExport = {},
                    onHome = {},
                    onEyedropper = {},
                    onLayers = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Selector de color").performClick()
        composeRule.onNodeWithTag("color-opacity-slider").performSemanticsAction(
            SemanticsActions.SetProgress
        ) { setProgress ->
            assertTrue(setProgress(0.4f))
        }
        composeRule.runOnIdle {
            assertEquals(0x66000000, selectedColor.value)
        }

        composeRule.onNodeWithTag("color-hex-input").performTextClearance()
        composeRule.onNodeWithTag("color-hex-input").performTextInput("#FF0000")
        composeRule.runOnIdle {
            assertEquals(0x66FF0000, selectedColor.value)
        }
    }

    @Test
    fun liquifyModePanelActivatesAndDisablesSelectedMode() {
        val liquifySettings = mutableStateOf<LiquifySettings?>(null)
        composeRule.setContent {
            MaterialTheme {
                EditorToolbar(
                    settings = BrushSettings(0xFF000000.toInt(), 12f, 1f, Brushes.PENCIL),
                    recentColors = emptyList(),
                    palettes = emptyList(),
                    layersPanelOpen = false,
                    eyedropperActive = false,
                    liquifySettings = liquifySettings.value,
                    onSettingsChange = {},
                    onLiquifySettingsChange = { liquifySettings.value = it },
                    onColorChanged = {},
                    onColorSelectionFinished = {},
                    onClearRecent = {},
                    onCreatePalette = { false },
                    onAddColorToPalette = { _, _ -> },
                    onDeletePalette = {},
                    onUndo = {},
                    onRedo = {},
                    onResetViewport = {},
                    onClear = {},
                    onExport = {},
                    onHome = {},
                    onEyedropper = {},
                    onLayers = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Licuar").performClick()
        composeRule.onNodeWithText("Girar horario").performClick()
        composeRule.runOnIdle {
            assertEquals(LiquifyMode.TWIRL_CLOCKWISE, liquifySettings.value?.mode)
        }

        composeRule
            .onNodeWithContentDescription("Licuar: Girar horario activo")
            .performClick()
        composeRule.onNodeWithText("Desactivar Licuar").performClick()
        composeRule.runOnIdle {
            assertNull(liquifySettings.value)
        }
    }

    @Test
    fun selectionPanelOffersToolsAndClearsCurrentSelection() {
        val selectedTool = mutableStateOf<SelectionTool?>(null)
        var cleared = false
        composeRule.setContent {
            MaterialTheme {
                EditorToolbar(
                    settings = BrushSettings(0xFF000000.toInt(), 12f, 1f, Brushes.PENCIL),
                    recentColors = emptyList(),
                    palettes = emptyList(),
                    layersPanelOpen = false,
                    eyedropperActive = false,
                    liquifySettings = null,
                    hasSelection = true,
                    onSettingsChange = {},
                    onLiquifySettingsChange = {},
                    onSelectionToolChange = { selectedTool.value = it },
                    onClearSelection = { cleared = true },
                    onColorChanged = {},
                    onColorSelectionFinished = {},
                    onClearRecent = {},
                    onCreatePalette = { false },
                    onAddColorToPalette = { _, _ -> },
                    onDeletePalette = {},
                    onUndo = {},
                    onRedo = {},
                    onResetViewport = {},
                    onClear = {},
                    onExport = {},
                    onHome = {},
                    onEyedropper = {},
                    onLayers = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Selección activa").performClick()
        composeRule.onNodeWithText("Rectangular").assertIsDisplayed()
        composeRule.onNodeWithText("Varita mágica").assertIsDisplayed()
        composeRule.onNodeWithText("Libre").assertIsDisplayed()
        composeRule.onNodeWithText("Quitar selección").performClick()
        composeRule.runOnIdle { assertTrue(cleared) }

        composeRule.onNodeWithText("Varita mágica").performClick()
        composeRule.runOnIdle {
            assertEquals(SelectionTool.MAGIC_WAND, selectedTool.value)
        }
    }
}
