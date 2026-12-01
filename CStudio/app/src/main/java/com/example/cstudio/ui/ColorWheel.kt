package com.example.cstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.cstudio.color.ColorUtils
import com.example.cstudio.color.HsvColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private data class WheelTriangle(
    val white: Offset,
    val hue: Offset,
    val black: Offset
)

private data class TriangleWeights(
    val white: Float,
    val hue: Float,
    val black: Float
)

private data class WheelSelection(
    val color: Int,
    val hue: Float
)

private const val HUE_RING_WIDTH_RATIO = 0.22f
private const val TRIANGLE_RADIUS_RATIO = 0.91f
private const val TRIANGLE_WHITE_X_RATIO = -0.975f
private const val TRIANGLE_WHITE_Y_RATIO = -0.222f
private const val TRIANGLE_HUE_X_RATIO = 0.737f
private const val TRIANGLE_HUE_Y_RATIO = -0.665f
private const val TRIANGLE_BLACK_X_RATIO = 0.131f
private const val TRIANGLE_BLACK_Y_RATIO = 0.997f

private val hueSpectrum = listOf(
    Color.Red,
    Color.Yellow,
    Color.Green,
    Color.Cyan,
    Color.Blue,
    Color.Magenta,
    Color.Red
)

@Composable
fun ColorWheel(
    argb: Int,
    allowAlpha: Boolean,
    onColorChanged: (Int) -> Unit,
    onSelectionFinished: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showBrightnessSlider: Boolean = true
) {
    val hsv = ColorUtils.argbToHsv(argb)
    var selectedHue by remember { mutableFloatStateOf(hsv.hue) }
    val latestColor = rememberUpdatedState(argb)
    val latestHue = rememberUpdatedState(selectedHue)
    val onColorChangedState = rememberUpdatedState(onColorChanged)
    val onFinishedState = rememberUpdatedState(onSelectionFinished)
    var sliderColor by remember { mutableIntStateOf(argb) }
    SideEffect {
        sliderColor = argb
        if (hsv.saturation > 0f) selectedHue = hsv.hue
    }
    val paddingPx = with(LocalDensity.current) { 12.dp.toPx() }
    val radius = 120.dp
    val selection = Modifier
        .size(radius * 2)
        .clipToBounds()
        .semantics {
            contentDescription = "Rueda de color"
            progressBarRangeInfo = ProgressBarRangeInfo(hsv.saturation, 0f..1f)
            stateDescription =
                "Tono ${selectedHue.roundToInt()} grados, saturación ${(hsv.saturation * 100).roundToInt()} por ciento"
            setProgress { requested ->
                val current = ColorUtils.argbToHsv(latestColor.value)
                val updated = ColorUtils.hsvToArgb(
                    current.copy(
                        hue = latestHue.value,
                        saturation = requested.coerceIn(0f, 1f),
                        alpha = if (allowAlpha) current.alpha else 1f
                    )
                )
                onColorChangedState.value(updated)
                onFinishedState.value(updated)
                true
            }
        }
        .focusable()
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyUp) {
                false
            } else {
                val current = ColorUtils.argbToHsv(latestColor.value).copy(hue = latestHue.value)
                val updated = when (event.key) {
                    Key.DirectionLeft -> current.copy(hue = (current.hue - 1f + 360f) % 360f)
                    Key.DirectionRight -> current.copy(hue = (current.hue + 1f) % 360f)
                    Key.DirectionDown -> current.copy(saturation = (current.saturation - 0.01f).coerceAtLeast(0f))
                    Key.DirectionUp -> current.copy(saturation = (current.saturation + 0.01f).coerceAtMost(1f))
                    else -> return@onKeyEvent false
                }
                selectedHue = updated.hue
                ColorUtils.hsvToArgb(
                    updated.copy(alpha = if (allowAlpha) updated.alpha else 1f)
                ).also {
                    onColorChangedState.value(it)
                    onFinishedState.value(it)
                }
                true
            }
        }
        .pointerInput(Unit) {
            detectTapGestures { position ->
                val selected = wheelColorAt(
                    position,
                    Size(size.width.toFloat(), size.height.toFloat()),
                    paddingPx,
                    latestColor.value,
                    latestHue.value,
                    allowAlpha
                ) ?: return@detectTapGestures
                selectedHue = selected.hue
                onColorChangedState.value(selected.color)
                onFinishedState.value(selected.color)
            }
        }
        .pointerInput(Unit) {
            var lastSelected = latestColor.value
            var selecting = false
            detectDragGestures(
                onDragStart = { position ->
                    val selected = wheelColorAt(
                        position,
                        Size(size.width.toFloat(), size.height.toFloat()),
                        paddingPx,
                        latestColor.value,
                        latestHue.value,
                        allowAlpha
                    )
                    selecting = selected != null
                    selected?.let {
                        selectedHue = it.hue
                        lastSelected = it.color
                        onColorChangedState.value(it.color)
                    }
                },
                onDragEnd = {
                    if (selecting) onFinishedState.value(lastSelected)
                    selecting = false
                },
                onDrag = { change, _ ->
                    if (selecting) {
                        change.consume()
                        wheelColorAt(
                            change.position,
                            Size(size.width.toFloat(), size.height.toFloat()),
                            paddingPx,
                            lastSelected,
                            latestHue.value,
                            allowAlpha
                        )?.let {
                            selectedHue = it.hue
                            lastSelected = it.color
                            onColorChangedState.value(it.color)
                        }
                    }
                }
            )
        }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(modifier = selection) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val wheelRadius = min(size.width, size.height) / 2f - paddingPx
            val ringWidth = hueRingWidth(wheelRadius)
            drawCircle(
                brush = Brush.sweepGradient(hueSpectrum, center),
                radius = wheelRadius,
                center = center,
                style = Stroke(width = ringWidth)
            )
            val triangle = triangleVertices(
                Size(size.width, size.height),
                paddingPx
            )
            val trianglePath = Path().apply {
                moveTo(triangle.white.x, triangle.white.y)
                lineTo(triangle.hue.x, triangle.hue.y)
                lineTo(triangle.black.x, triangle.black.y)
                close()
            }
            val pureHue = Color(
                ColorUtils.hsvToArgb(
                    hsv.copy(
                        hue = selectedHue,
                        saturation = 1f,
                        value = 1f,
                        alpha = 1f
                    )
                )
            )
            drawPath(
                path = trianglePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, pureHue),
                    start = triangle.white,
                    end = triangle.hue
                )
            )
            drawPath(
                path = trianglePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    start = Offset(
                        (triangle.white.x + triangle.hue.x) / 2f,
                        (triangle.white.y + triangle.hue.y) / 2f
                    ),
                    end = triangle.black
                )
            )
            drawPath(
                path = trianglePath,
                color = Color.DarkGray,
                style = Stroke(width = 1.dp.toPx())
            )

            val hueMarkerRadius = wheelRadius
            val hueMarker = Offset(
                center.x + cos(Math.toRadians(selectedHue.toDouble())).toFloat() * hueMarkerRadius,
                center.y + sin(Math.toRadians(selectedHue.toDouble())).toFloat() * hueMarkerRadius
            )
            drawCircle(Color.Black, radius = 8.dp.toPx(), center = hueMarker)
            drawCircle(Color.White, radius = 5.dp.toPx(), center = hueMarker)

            val triangleMarker = triangleMarker(triangle, hsv.saturation, hsv.value)
            drawCircle(Color.Black, radius = 8.dp.toPx(), center = triangleMarker)
            drawCircle(Color.White, radius = 5.dp.toPx(), center = triangleMarker)
            drawCircle(Color(argb), radius = 3.dp.toPx(), center = triangleMarker)
        }

        if (showBrightnessSlider) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brillo")
                Slider(
                    value = hsv.value,
                    onValueChange = { value ->
                        val current = ColorUtils.argbToHsv(sliderColor)
                        sliderColor = ColorUtils.hsvToArgb(
                            current.copy(
                                hue = latestHue.value,
                                value = value,
                                alpha = if (allowAlpha) current.alpha else 1f
                            )
                        )
                        onColorChanged(sliderColor)
                    },
                    onValueChangeFinished = { onSelectionFinished(sliderColor) },
                    valueRange = 0f..1f
                )
            }
        }
        if (allowAlpha) {
            AlphaSlider(
                alpha = hsv.alpha,
                onValueChange = { alpha ->
                    val current = ColorUtils.argbToHsv(sliderColor)
                    sliderColor = ColorUtils.hsvToArgb(
                        current.copy(hue = latestHue.value, alpha = alpha)
                    )
                    onColorChanged(sliderColor)
                },
                onValueChangeFinished = { onSelectionFinished(sliderColor) }
            )
        }
    }
}

private fun wheelColorAt(
    position: Offset,
    size: Size,
    padding: Float,
    sourceColor: Int,
    sourceHue: Float,
    allowAlpha: Boolean
): WheelSelection? {
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val radius = min(centerX, centerY) - padding
    val dx = position.x - centerX
    val dy = position.y - centerY
    val distance = hypot(dx, dy)
    val source = ColorUtils.argbToHsv(sourceColor)
    val triangle = triangleVertices(size, padding)
    val weights = triangleWeights(position, triangle)
    if (weights != null) {
        val value = (weights.white + weights.hue).coerceIn(0f, 1f)
        val saturation = if (value == 0f) {
            0f
        } else {
            (weights.hue / value).coerceIn(0f, 1f)
        }

        return WheelSelection(
            color = ColorUtils.hsvToArgb(
                HsvColor(
                    hue = sourceHue,
                    saturation = saturation,
                    value = value,
                    alpha = if (allowAlpha) source.alpha else 1f
                )
            ),
            hue = sourceHue
        )
    }

    val ringHalfWidth = hueRingWidth(radius) / 2f
    if (distance in (radius - ringHalfWidth)..(radius + ringHalfWidth)) {
        val hue = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0)
            .toFloat()
        return WheelSelection(
            color = ColorUtils.hsvToArgb(
                source.copy(hue = hue, alpha = if (allowAlpha) source.alpha else 1f)
            ),
            hue = hue
        )
    }

    return null
}

private fun triangleVertices(size: Size, padding: Float): WheelTriangle {
    val radius = min(size.width, size.height) / 2f - padding
    val center = Offset(size.width / 2f, size.height / 2f)
    val triangleRadius = radius * TRIANGLE_RADIUS_RATIO
    return WheelTriangle(
        white = Offset(
            center.x + triangleRadius * TRIANGLE_WHITE_X_RATIO,
            center.y + triangleRadius * TRIANGLE_WHITE_Y_RATIO
        ),
        hue = Offset(
            center.x + triangleRadius * TRIANGLE_HUE_X_RATIO,
            center.y + triangleRadius * TRIANGLE_HUE_Y_RATIO
        ),
        black = Offset(
            center.x + triangleRadius * TRIANGLE_BLACK_X_RATIO,
            center.y + triangleRadius * TRIANGLE_BLACK_Y_RATIO
        )
    )
}

private fun hueRingWidth(radius: Float) = radius * HUE_RING_WIDTH_RATIO

private fun triangleWeights(position: Offset, triangle: WheelTriangle): TriangleWeights? {
    val denominator =
        (triangle.hue.y - triangle.black.y) * (triangle.white.x - triangle.black.x) +
            (triangle.black.x - triangle.hue.x) * (triangle.white.y - triangle.black.y)
    val white = (
        (triangle.hue.y - triangle.black.y) * (position.x - triangle.black.x) +
            (triangle.black.x - triangle.hue.x) * (position.y - triangle.black.y)
        ) / denominator
    val hue = (
        (triangle.black.y - triangle.white.y) * (position.x - triangle.black.x) +
            (triangle.white.x - triangle.black.x) * (position.y - triangle.black.y)
        ) / denominator
    val black = 1f - white - hue
    if (white < -0.001f || hue < -0.001f || black < -0.001f) return null

    val clampedWhite = white.coerceAtLeast(0f)
    val clampedHue = hue.coerceAtLeast(0f)
    val clampedBlack = black.coerceAtLeast(0f)
    val total = clampedWhite + clampedHue + clampedBlack
    return TriangleWeights(
        white = clampedWhite / total,
        hue = clampedHue / total,
        black = clampedBlack / total
    )
}

private fun triangleMarker(triangle: WheelTriangle, saturation: Float, value: Float): Offset {
    val hueWeight = saturation * value
    val whiteWeight = (1f - saturation) * value
    val blackWeight = 1f - value
    return Offset(
        x = triangle.white.x * whiteWeight +
            triangle.hue.x * hueWeight +
            triangle.black.x * blackWeight,
        y = triangle.white.y * whiteWeight +
            triangle.hue.y * hueWeight +
            triangle.black.y * blackWeight
    )
}
