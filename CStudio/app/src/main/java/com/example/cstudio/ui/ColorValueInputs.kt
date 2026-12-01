package com.example.cstudio.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.cstudio.color.ColorUtils
import com.example.cstudio.color.HsvColor
import com.example.cstudio.color.RgbColor

@Composable
fun ColorValueInputs(
    argb: Int,
    allowAlpha: Boolean,
    onColorChanged: (Int) -> Unit,
    onSelectionFinished: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rgb = ColorUtils.argbToRgb(argb)
    val hsv = ColorUtils.argbToHsv(argb)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ColorHexInput(
            argb = argb,
            allowAlpha = allowAlpha,
            onColorChanged = onColorChanged,
            onSelectionFinished = onSelectionFinished,
            modifier = Modifier.fillMaxWidth()
        )

        Text("RGB")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumericColorField(
                label = "R",
                initialValue = rgb.red.toString(),
                range = 0f..255f,
                modifier = Modifier.weight(1f).testTag("color-rgb-red-input")
            ) { red ->
                val color = ColorUtils.rgbToArgb(rgb.copy(red = red.toInt()))
                onColorChanged(color)
                onSelectionFinished(color)
            }
            NumericColorField(
                label = "G",
                initialValue = rgb.green.toString(),
                range = 0f..255f,
                modifier = Modifier.weight(1f).testTag("color-rgb-green-input")
            ) { green ->
                val color = ColorUtils.rgbToArgb(rgb.copy(green = green.toInt()))
                onColorChanged(color)
                onSelectionFinished(color)
            }
            NumericColorField(
                label = "B",
                initialValue = rgb.blue.toString(),
                range = 0f..255f,
                modifier = Modifier.weight(1f).testTag("color-rgb-blue-input")
            ) { blue ->
                val color = ColorUtils.rgbToArgb(rgb.copy(blue = blue.toInt()))
                onColorChanged(color)
                onSelectionFinished(color)
            }
        }

        Text("HSB")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumericColorField(
                label = "Tono",
                initialValue = hsv.hue.toString(),
                range = 0f..360f,
                modifier = Modifier.weight(1f).testTag("color-hsb-hue-input")
            ) { hue ->
                val color = ColorUtils.hsvToArgb(hsv.copy(hue = hue))
                onColorChanged(color)
                onSelectionFinished(color)
            }
            NumericColorField(
                label = "Saturación %",
                initialValue = (hsv.saturation * 100f).toString(),
                range = 0f..100f,
                modifier = Modifier.weight(1f)
            ) { saturation ->
                val color = ColorUtils.hsvToArgb(hsv.copy(saturation = saturation / 100f))
                onColorChanged(color)
                onSelectionFinished(color)
            }
            NumericColorField(
                label = "Brillo %",
                initialValue = (hsv.value * 100f).toString(),
                range = 0f..100f,
                modifier = Modifier.weight(1f)
            ) { value ->
                val color = ColorUtils.hsvToArgb(hsv.copy(value = value / 100f))
                onColorChanged(color)
                onSelectionFinished(color)
            }
        }

        if (allowAlpha) {
            NumericColorField(
                label = "Alfa %",
                initialValue = (hsv.alpha * 100f).toString(),
                range = 0f..100f,
                modifier = Modifier.fillMaxWidth()
            ) { alpha ->
                val color = ColorUtils.hsvToArgb(hsv.copy(alpha = alpha / 100f))
                onColorChanged(color)
                onSelectionFinished(color)
            }
        }
    }
}

@Composable
fun ColorHexInput(
    argb: Int,
    allowAlpha: Boolean,
    onColorChanged: (Int) -> Unit,
    onSelectionFinished: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compactDesign: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var hexInput by remember(allowAlpha) {
        mutableStateOf(
            ColorUtils.toHex(
                argb,
                includeAlpha = allowAlpha && (argb ushr 24) != 0xFF
            )
        )
    }
    LaunchedEffect(argb, allowAlpha, isFocused) {
        if (!isFocused && parseHexInput(hexInput, allowAlpha) != argb) {
            hexInput = ColorUtils.toHex(
                argb,
                includeAlpha = allowAlpha && (argb ushr 24) != 0xFF
            )
        }
    }
    val parsedHex = parseHexInput(hexInput, allowAlpha)
    val fieldModifier = modifier
        .testTag("color-hex-input")
        .onFocusChanged { isFocused = it.isFocused }
    val keyboardActions = KeyboardActions(
        onDone = {
            parsedHex?.let {
                onColorChanged(it)
                onSelectionFinished(it)
            }
            focusManager.clearFocus()
        }
    )

    if (compactDesign) {
        Column {
            BasicTextField(
                value = hexInput,
                onValueChange = { input ->
                    hexInput = input
                    parseHexInput(input, allowAlpha)?.let(onColorChanged)
                },
                modifier = fieldModifier
                    .height(42.dp)
                    .border(
                        width = 1.dp,
                        color = if (parsedHex == null) MaterialTheme.colorScheme.error
                        else EditorColors.border
                    )
                    .padding(horizontal = 10.dp)
                    .semantics { contentDescription = "HEX" },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = EditorColors.content),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = keyboardActions,
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        innerTextField()
                    }
                }
            )
            if (parsedHex == null) {
                Text("HEX no válido", color = MaterialTheme.colorScheme.error)
            }
        }
    } else {
        OutlinedTextField(
            value = hexInput,
            onValueChange = { input ->
                hexInput = input
                parseHexInput(input, allowAlpha)?.let(onColorChanged)
            },
            modifier = fieldModifier,
            label = { Text("HEX") },
            singleLine = true,
            isError = parsedHex == null,
            supportingText = {
                if (parsedHex == null) Text("HEX no válido")
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = keyboardActions
        )
    }
}

private fun parseHexInput(input: String, allowAlpha: Boolean): Int? {
    val digits = input.trim().removePrefix("#")
    if (!allowAlpha && (digits.length == 4 || digits.length == 8)) return null
    val parsed = ColorUtils.parseHex(input) ?: return null
    return if (allowAlpha) parsed else parsed or 0xFF000000.toInt()
}

@Composable
private fun NumericColorField(
    label: String,
    initialValue: String,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onCommit: (Float) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val parsedValue = value.toFloatOrNull()
        ?.takeIf { it.isFinite() && it in range }

    fun commit() {
        parsedValue?.let(onCommit)
    }

    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        modifier = modifier.onFocusChanged { state ->
            if (isFocused && !state.isFocused) commit()
            isFocused = state.isFocused
        },
        label = { Text(label) },
        singleLine = true,
        isError = parsedValue == null,
        supportingText = {
            if (parsedValue == null) Text("Usa ${range.start}–${range.endInclusive}")
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                commit()
                focusManager.clearFocus()
            }
        )
    )
}
