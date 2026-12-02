package com.example.cstudio.drawing

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Region
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class SelectionTool(val label: String) {
    RECTANGLE("Rectangular"),
    MAGIC_WAND("Varita mágica"),
    FREEHAND("Libre")
}

internal object SelectionEngine {
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "CStudio-selection").apply { isDaemon = true }
    }

    fun submit(task: () -> Unit) {
        worker.execute(task)
    }

    fun rectangle(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        width: Int,
        height: Int
    ): Region {
        val left = floor(min(startX, endX)).toInt().coerceIn(0, width)
        val top = floor(min(startY, endY)).toInt().coerceIn(0, height)
        val right = ceil(max(startX, endX)).toInt().coerceIn(0, width)
        val bottom = ceil(max(startY, endY)).toInt().coerceIn(0, height)
        return if (right > left && bottom > top) {
            Region(left, top, right, bottom)
        } else {
            Region()
        }
    }

    fun fromPath(path: Path, width: Int, height: Int): Region {
        val region = Region()
        region.setPath(path, Region(0, 0, width, height))
        return region
    }

    fun magicWand(bitmap: Bitmap, seedX: Int, seedY: Int, tolerance: Int): Region {
        if (seedX !in 0 until bitmap.width || seedY !in 0 until bitmap.height) return Region()
        val width = bitmap.width
        val height = bitmap.height
        val size = width * height
        val pixels = IntArray(size)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val visited = ByteArray(size)
        val target = pixels[seedY * width + seedX]
        val allowedDifference = tolerance.coerceIn(0, 255)
        val pending = IntQueue()
        val path = Path()
        var selected = 0
        pending.add(seedY * width + seedX)

        while (pending.isNotEmpty) {
            val seed = pending.removeLast()
            if (visited[seed].toInt() != 0 || !matches(pixels[seed], target, allowedDifference)) {
                continue
            }

            val y = seed / width
            val rowStart = y * width
            val seedXInRow = seed - rowStart
            var left = seedXInRow
            var right = seedXInRow
            while (
                left > 0 &&
                visited[rowStart + left - 1].toInt() == 0 &&
                matches(pixels[rowStart + left - 1], target, allowedDifference)
            ) {
                left--
            }
            while (
                right < width - 1 &&
                visited[rowStart + right + 1].toInt() == 0 &&
                matches(pixels[rowStart + right + 1], target, allowedDifference)
            ) {
                right++
            }

            for (x in left..right) visited[rowStart + x] = 1
            selected += right - left + 1
            path.addRect(
                left.toFloat(),
                y.toFloat(),
                right + 1f,
                y + 1f,
                Path.Direction.CW
            )

            if (y > 0) enqueueNeighborRuns(
                y - 1,
                left,
                right,
                width,
                pixels,
                visited,
                target,
                allowedDifference,
                pending
            )
            if (y < height - 1) enqueueNeighborRuns(
                y + 1,
                left,
                right,
                width,
                pixels,
                visited,
                target,
                allowedDifference,
                pending
            )
        }

        if (selected == 0) return Region()
        return fromPath(path, width, height)
    }

    private fun enqueueNeighborRuns(
        y: Int,
        left: Int,
        right: Int,
        width: Int,
        pixels: IntArray,
        visited: ByteArray,
        target: Int,
        tolerance: Int,
        pending: IntQueue
    ) {
        val rowStart = y * width
        var x = left
        while (x <= right) {
            val index = rowStart + x
            if (
                visited[index].toInt() == 0 &&
                matches(pixels[index], target, tolerance)
            ) {
                pending.add(index)
                x++
                while (
                    x <= right &&
                    visited[rowStart + x].toInt() == 0 &&
                    matches(pixels[rowStart + x], target, tolerance)
                ) {
                    x++
                }
            } else {
                x++
            }
        }
    }

    private fun matches(first: Int, second: Int, tolerance: Int): Boolean {
        return abs((first ushr 24) - (second ushr 24)) <= tolerance &&
            abs((first shr 16 and 0xff) - (second shr 16 and 0xff)) <= tolerance &&
            abs((first shr 8 and 0xff) - (second shr 8 and 0xff)) <= tolerance &&
            abs((first and 0xff) - (second and 0xff)) <= tolerance
    }

    private class IntQueue {
        private var values = IntArray(64)
        private var size = 0

        val isNotEmpty: Boolean
            get() = size > 0

        fun add(value: Int) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }

        fun removeLast(): Int = values[--size]
    }
}
