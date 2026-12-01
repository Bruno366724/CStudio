package com.example.cstudio.drawing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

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
        radius: Float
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
        val sourcePixels = readPixels(sourceBitmap, sourceBounds)
        val destinationPixels = readPixels(target, bounds)
        var changed = false

        for (y in bounds.top until bounds.bottom) {
            for (x in bounds.left until bounds.right) {
                val dx = x + 0.5f - centerX
                val dy = y + 0.5f - centerY
                val distance = hypot(dx, dy)
                if (distance > radius) continue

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
                        val direction = if (settings.mode == LiquifyMode.TWIRL_CLOCKWISE) -1f else 1f
                        val angle = direction * strength * dragFactor * falloff * (Math.PI / 2.0).toFloat()
                        val cosine = cos(angle)
                        val sine = sin(angle)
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
                    (y - bounds.top) * bounds.width() + (x - bounds.left)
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

        if (changed) {
            target.setPixels(
                destinationPixels,
                0,
                bounds.width(),
                bounds.left,
                bounds.top,
                bounds.width(),
                bounds.height()
            )
        }
        return changed
    }

    private fun readPixels(bitmap: Bitmap, bounds: Rect): IntArray {
        return IntArray(bounds.width() * bounds.height()).also {
            bitmap.getPixels(it, 0, bounds.width(), bounds.left, bounds.top, bounds.width(), bounds.height())
        }
    }

    private fun sampleBilinear(
        pixels: IntArray,
        bounds: Rect,
        x: Float,
        y: Float
    ): Int {
        val sampleX = (x - 0.5f).coerceIn(bounds.left.toFloat(), bounds.right - 1f)
        val sampleY = (y - 0.5f).coerceIn(bounds.top.toFloat(), bounds.bottom - 1f)
        val x0 = floor(sampleX).toInt()
        val y0 = floor(sampleY).toInt()
        val x1 = (x0 + 1).coerceAtMost(bounds.right - 1)
        val y1 = (y0 + 1).coerceAtMost(bounds.bottom - 1)
        val fx = sampleX - x0
        val fy = sampleY - y0
        val topLeft = pixelAt(pixels, bounds, x0, y0)
        val topRight = pixelAt(pixels, bounds, x1, y0)
        val bottomLeft = pixelAt(pixels, bounds, x0, y1)
        val bottomRight = pixelAt(pixels, bounds, x1, y1)
        val topLeftWeight = (1f - fx) * (1f - fy)
        val topRightWeight = fx * (1f - fy)
        val bottomLeftWeight = (1f - fx) * fy
        val bottomRightWeight = fx * fy
        val topLeftAlpha = Color.alpha(topLeft) / 255f
        val topRightAlpha = Color.alpha(topRight) / 255f
        val bottomLeftAlpha = Color.alpha(bottomLeft) / 255f
        val bottomRightAlpha = Color.alpha(bottomRight) / 255f
        val alpha =
            topLeftAlpha * topLeftWeight +
                topRightAlpha * topRightWeight +
                bottomLeftAlpha * bottomLeftWeight +
                bottomRightAlpha * bottomRightWeight
        if (alpha <= 0f) return Color.TRANSPARENT
        val red =
            Color.red(topLeft) * topLeftAlpha * topLeftWeight +
                Color.red(topRight) * topRightAlpha * topRightWeight +
                Color.red(bottomLeft) * bottomLeftAlpha * bottomLeftWeight +
                Color.red(bottomRight) * bottomRightAlpha * bottomRightWeight
        val green =
            Color.green(topLeft) * topLeftAlpha * topLeftWeight +
                Color.green(topRight) * topRightAlpha * topRightWeight +
                Color.green(bottomLeft) * bottomLeftAlpha * bottomLeftWeight +
                Color.green(bottomRight) * bottomRightAlpha * bottomRightWeight
        val blue =
            Color.blue(topLeft) * topLeftAlpha * topLeftWeight +
                Color.blue(topRight) * topRightAlpha * topRightWeight +
                Color.blue(bottomLeft) * bottomLeftAlpha * bottomLeftWeight +
                Color.blue(bottomRight) * bottomRightAlpha * bottomRightWeight
        return Color.argb(
            (alpha * 255f).toInt().coerceIn(0, 255),
            (red / alpha).toInt().coerceIn(0, 255),
            (green / alpha).toInt().coerceIn(0, 255),
            (blue / alpha).toInt().coerceIn(0, 255)
        )
    }

    private fun pixelAt(pixels: IntArray, bounds: Rect, x: Int, y: Int): Int =
        pixels[(y - bounds.top) * bounds.width() + (x - bounds.left)]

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
}
