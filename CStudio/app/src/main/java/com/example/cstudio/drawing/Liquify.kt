package com.example.cstudio.drawing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal class LiquifyWorkspace {
    var sourcePixels = IntArray(0)
        private set
    var destinationPixels = IntArray(0)
        private set
    val rotationCosine = FloatArray(ROTATION_TABLE_SIZE)
    val rotationSine = FloatArray(ROTATION_TABLE_SIZE)

    fun sourceBuffer(requiredSize: Int): IntArray {
        if (sourcePixels.size < requiredSize) {
            val grownSize = sourcePixels.size + sourcePixels.size / 2
            sourcePixels = IntArray(maxOf(requiredSize, grownSize))
        }
        return sourcePixels
    }

    fun destinationBuffer(requiredSize: Int): IntArray {
        if (destinationPixels.size < requiredSize) {
            val grownSize = destinationPixels.size + destinationPixels.size / 2
            destinationPixels = IntArray(maxOf(requiredSize, grownSize))
        }
        return destinationPixels
    }

    fun prepareRotationTable(angleScale: Float) {
        for (index in 0 until ROTATION_TABLE_SIZE) {
            val angle = angleScale * index / (ROTATION_TABLE_SIZE - 1)
            rotationCosine[index] = cos(angle)
            rotationSine[index] = sin(angle)
        }
    }

    fun clear() {
        sourcePixels = IntArray(0)
        destinationPixels = IntArray(0)
    }

    internal companion object {
        const val ROTATION_TABLE_SIZE = 256
    }
}

enum class LiquifyMode(val label: String) {
    PUSH("Empujar"),
    TWIRL_CLOCKWISE("Girar horario"),
    TWIRL_COUNTERCLOCKWISE("Girar antihorario"),
    EXPAND("Expandir"),
    CONTRACT("Contraer"),
    RESTORE("Restaurar")
}

data class LiquifySettings(
    val mode: LiquifyMode = LiquifyMode.PUSH,
    val sizeDp: Float = 72f,
    val strength: Float = 0.5f
)

internal object LiquifyEngine {
    fun affectedBounds(
        centerX: Float,
        centerY: Float,
        radius: Float,
        width: Int,
        height: Int
    ): Rect? {
        if (!radius.isFinite() || radius <= 0f || width <= 0 || height <= 0) return null
        val left = floor(centerX - radius).toInt().coerceIn(0, width)
        val top = floor(centerY - radius).toInt().coerceIn(0, height)
        val right = ceil(centerX + radius).toInt().coerceIn(0, width)
        val bottom = ceil(centerY + radius).toInt().coerceIn(0, height)
        if (right <= left || bottom <= top) return null
        return Rect(left, top, right, bottom)
    }

    fun apply(
        target: Bitmap,
        baseline: Bitmap,
        settings: LiquifySettings,
        centerX: Float,
        centerY: Float,
        deltaX: Float,
        deltaY: Float,
        radius: Float,
        workspace: LiquifyWorkspace = LiquifyWorkspace(),
        twirlAmount: Float? = null
    ): Boolean {
        val bounds = affectedBounds(centerX, centerY, radius, target.width, target.height)
            ?: return false
        val strength = settings.strength.coerceIn(0f, 1f)
        val movement = hypot(deltaX, deltaY)
        val dragFactor = (movement / radius).coerceIn(0f, 1f)
        val paddingX = if (settings.mode == LiquifyMode.PUSH) {
            ceil(kotlin.math.abs(deltaX) * strength).toInt() + 1
        } else {
            1
        }
        val paddingY = if (settings.mode == LiquifyMode.PUSH) {
            ceil(kotlin.math.abs(deltaY) * strength).toInt() + 1
        } else {
            1
        }
        val sourceBounds = Rect(
            (bounds.left - paddingX).coerceAtLeast(0),
            (bounds.top - paddingY).coerceAtLeast(0),
            (bounds.right + paddingX).coerceAtMost(target.width),
            (bounds.bottom + paddingY).coerceAtMost(target.height)
        )
        val sourceBitmap = if (settings.mode == LiquifyMode.RESTORE) baseline else target
        val sourcePixels = workspace.sourceBuffer(sourceBounds.width() * sourceBounds.height())
        readPixels(sourceBitmap, sourceBounds, sourcePixels)
        val destinationTileHeight = minOf(DESTINATION_TILE_ROWS, bounds.height())
        val destinationPixels =
            workspace.destinationBuffer(bounds.width() * destinationTileHeight)
        val radiusSquared = radius * radius
        val rotationCosine = workspace.rotationCosine
        val rotationSine = workspace.rotationSine
        if (
            settings.mode == LiquifyMode.TWIRL_CLOCKWISE ||
            settings.mode == LiquifyMode.TWIRL_COUNTERCLOCKWISE
        ) {
            val direction = if (settings.mode == LiquifyMode.TWIRL_CLOCKWISE) -1f else 1f
            val amount = (twirlAmount ?: dragFactor).coerceIn(0f, 1f)
            val angleScale = direction * strength * amount * (Math.PI / 2.0).toFloat()
            workspace.prepareRotationTable(angleScale)
        }
        var changed = false
        var tileTop = bounds.top
        while (tileTop < bounds.bottom) {
            val tileHeight = minOf(destinationTileHeight, bounds.bottom - tileTop)
            readPixels(
                target,
                bounds.left,
                tileTop,
                bounds.width(),
                tileHeight,
                destinationPixels
            )
            val tileChanged = processRows(
                bounds = bounds,
                sourceBounds = sourceBounds,
                sourcePixels = sourcePixels,
                destinationPixels = destinationPixels,
                tileTop = tileTop,
                rowStart = tileTop,
                rowEnd = tileTop + tileHeight,
                centerX = centerX,
                centerY = centerY,
                deltaX = deltaX,
                deltaY = deltaY,
                radius = radius,
                radiusSquared = radiusSquared,
                strength = strength,
                dragFactor = dragFactor,
                settings = settings,
                rotationCosine = rotationCosine,
                rotationSine = rotationSine
            )

            if (tileChanged) {
                target.setPixels(
                    destinationPixels,
                    0,
                    bounds.width(),
                    bounds.left,
                    tileTop,
                    bounds.width(),
                    tileHeight
                )
                changed = true
            }
            tileTop += tileHeight
        }

        return changed
    }

    private fun processRows(
        bounds: Rect,
        sourceBounds: Rect,
        sourcePixels: IntArray,
        destinationPixels: IntArray,
        tileTop: Int,
        rowStart: Int,
        rowEnd: Int,
        centerX: Float,
        centerY: Float,
        deltaX: Float,
        deltaY: Float,
        radius: Float,
        radiusSquared: Float,
        strength: Float,
        dragFactor: Float,
        settings: LiquifySettings,
        rotationCosine: FloatArray,
        rotationSine: FloatArray
    ): Boolean {
        var changed = false
        for (y in rowStart until rowEnd) {
            val dy = y + 0.5f - centerY
            val remainingRadiusSquared = radiusSquared - dy * dy
            if (remainingRadiusSquared < 0f) continue
            val halfWidth = sqrt(remainingRadiusSquared)
            val startX = ceil(centerX - halfWidth - 0.5f)
                .toInt().coerceAtLeast(bounds.left)
            val endX = (floor(centerX + halfWidth - 0.5f).toInt() + 1)
                .coerceAtMost(bounds.right)
            for (x in startX until endX) {
                val dx = x + 0.5f - centerX
                val distance = sqrt(dx * dx + dy * dy)
                val falloff = (1f - distance / radius).let { it * it }
                val effect = strength * falloff
                var sourceX = x + 0.5f
                var sourceY = y + 0.5f
                when (settings.mode) {
                    LiquifyMode.PUSH -> {
                        sourceX -= deltaX * effect
                        sourceY -= deltaY * effect
                    }
                    LiquifyMode.TWIRL_CLOCKWISE,
                    LiquifyMode.TWIRL_COUNTERCLOCKWISE -> {
                        val rotationIndex =
                            (falloff * (LiquifyWorkspace.ROTATION_TABLE_SIZE - 1)).toInt()
                                .coerceIn(0, LiquifyWorkspace.ROTATION_TABLE_SIZE - 1)
                        val cosine = rotationCosine[rotationIndex]
                        val sine = rotationSine[rotationIndex]
                        sourceX = centerX + dx * cosine - dy * sine
                        sourceY = centerY + dx * sine + dy * cosine
                    }
                    LiquifyMode.EXPAND -> {
                        val scale = 1f / (1f + effect * dragFactor)
                        sourceX = centerX + dx * scale
                        sourceY = centerY + dy * scale
                    }
                    LiquifyMode.CONTRACT -> {
                        val contraction = (effect * dragFactor * 0.9f).coerceAtMost(0.9f)
                        val scale = 1f / (1f - contraction)
                        sourceX = centerX + dx * scale
                        sourceY = centerY + dy * scale
                    }
                    LiquifyMode.RESTORE -> Unit
                }

                val source = sampleBilinear(sourcePixels, sourceBounds, sourceX, sourceY)
                val destinationIndex =
                    (y - tileTop) * bounds.width() + (x - bounds.left)
                val output = if (settings.mode == LiquifyMode.RESTORE) {
                    val amount = (effect * dragFactor.coerceAtLeast(0.12f)).coerceIn(0f, 1f)
                    blend(destinationPixels[destinationIndex], source, amount)
                } else {
                    source
                }
                if (output != destinationPixels[destinationIndex]) {
                    destinationPixels[destinationIndex] = output
                    changed = true
                }
            }
        }
        return changed
    }

    private fun readPixels(bitmap: Bitmap, bounds: Rect, pixels: IntArray) {
        readPixels(bitmap, bounds.left, bounds.top, bounds.width(), bounds.height(), pixels)
    }

    private fun readPixels(
        bitmap: Bitmap,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
        pixels: IntArray
    ) {
        bitmap.getPixels(
            pixels,
            0,
            width,
            left,
            top,
            width,
            height
        )
    }

    private fun sampleBilinear(
        pixels: IntArray,
        bounds: Rect,
        x: Float,
        y: Float
    ): Int {
        var sampleX = x - 0.5f
        if (sampleX < bounds.left) sampleX = bounds.left.toFloat()
        else if (sampleX > bounds.right - 1f) sampleX = bounds.right - 1f
        var sampleY = y - 0.5f
        if (sampleY < bounds.top) sampleY = bounds.top.toFloat()
        else if (sampleY > bounds.bottom - 1f) sampleY = bounds.bottom - 1f
        val x0 = sampleX.toInt()
        val y0 = sampleY.toInt()
        val x1 = (x0 + 1).coerceAtMost(bounds.right - 1)
        val y1 = (y0 + 1).coerceAtMost(bounds.bottom - 1)
        val fx = sampleX - x0
        val fy = sampleY - y0
        val inverseX = 1f - fx
        val inverseY = 1f - fy
        val weight00 = inverseX * inverseY
        val weight10 = fx * inverseY
        val weight01 = inverseX * fy
        val weight11 = fx * fy
        val topLeft = pixels[(y0 - bounds.top) * bounds.width() + (x0 - bounds.left)]
        val topRight = pixels[(y0 - bounds.top) * bounds.width() + (x1 - bounds.left)]
        val bottomLeft = pixels[(y1 - bounds.top) * bounds.width() + (x0 - bounds.left)]
        val bottomRight = pixels[(y1 - bounds.top) * bounds.width() + (x1 - bounds.left)]
        val alpha00 = topLeft ushr 24
        val alpha10 = topRight ushr 24
        val alpha01 = bottomLeft ushr 24
        val alpha11 = bottomRight ushr 24
        if (alpha00 == 255 && alpha10 == 255 && alpha01 == 255 && alpha11 == 255) {
            val topRed = (topLeft shr 16 and 0xff) +
                ((topRight shr 16 and 0xff) - (topLeft shr 16 and 0xff)) * fx
            val bottomRed = (bottomLeft shr 16 and 0xff) +
                ((bottomRight shr 16 and 0xff) - (bottomLeft shr 16 and 0xff)) * fx
            val topGreen = (topLeft shr 8 and 0xff) +
                ((topRight shr 8 and 0xff) - (topLeft shr 8 and 0xff)) * fx
            val bottomGreen = (bottomLeft shr 8 and 0xff) +
                ((bottomRight shr 8 and 0xff) - (bottomLeft shr 8 and 0xff)) * fx
            val topBlue = (topLeft and 0xff) + ((topRight and 0xff) - (topLeft and 0xff)) * fx
            val bottomBlue =
                (bottomLeft and 0xff) + ((bottomRight and 0xff) - (bottomLeft and 0xff)) * fx
            val red = (topRed + (bottomRed - topRed) * fy).toInt().coerceIn(0, 255)
            val green = (topGreen + (bottomGreen - topGreen) * fy).toInt().coerceIn(0, 255)
            val blue = (topBlue + (bottomBlue - topBlue) * fy).toInt().coerceIn(0, 255)
            return (0xff shl 24) or (red shl 16) or (green shl 8) or blue
        }
        if (alpha00 == 0 && alpha10 == 0 && alpha01 == 0 && alpha11 == 0) {
            return Color.TRANSPARENT
        }
        val alphaWeight =
            alpha00 * weight00 + alpha10 * weight10 +
                alpha01 * weight01 + alpha11 * weight11
        if (alphaWeight <= 0f) return Color.TRANSPARENT
        val redWeight =
            (topLeft shr 16 and 0xff) * alpha00 * weight00 +
                (topRight shr 16 and 0xff) * alpha10 * weight10 +
                (bottomLeft shr 16 and 0xff) * alpha01 * weight01 +
                (bottomRight shr 16 and 0xff) * alpha11 * weight11
        val greenWeight =
            (topLeft shr 8 and 0xff) * alpha00 * weight00 +
                (topRight shr 8 and 0xff) * alpha10 * weight10 +
                (bottomLeft shr 8 and 0xff) * alpha01 * weight01 +
                (bottomRight shr 8 and 0xff) * alpha11 * weight11
        val blueWeight =
            (topLeft and 0xff) * alpha00 * weight00 +
                (topRight and 0xff) * alpha10 * weight10 +
                (bottomLeft and 0xff) * alpha01 * weight01 +
                (bottomRight and 0xff) * alpha11 * weight11
        val alpha = alphaWeight.toInt().coerceIn(0, 255)
        val red = (redWeight / alphaWeight).toInt().coerceIn(0, 255)
        val green = (greenWeight / alphaWeight).toInt().coerceIn(0, 255)
        val blue = (blueWeight / alphaWeight).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun blend(first: Int, second: Int, amount: Float): Int {
        val firstAlpha = Color.alpha(first) / 255f
        val secondAlpha = Color.alpha(second) / 255f
        val inverse = 1f - amount
        val alpha = firstAlpha * inverse + secondAlpha * amount
        if (alpha <= 0f) return Color.TRANSPARENT
        fun channel(firstValue: Int, secondValue: Int): Int {
            val premultiplied =
                firstValue * firstAlpha * inverse + secondValue * secondAlpha * amount
            return (premultiplied / alpha).toInt().coerceIn(0, 255)
        }
        return Color.argb(
            (alpha * 255f).toInt().coerceIn(0, 255),
            channel(Color.red(first), Color.red(second)),
            channel(Color.green(first), Color.green(second)),
            channel(Color.blue(first), Color.blue(second))
        )
    }

    private const val DESTINATION_TILE_ROWS = 128
}
