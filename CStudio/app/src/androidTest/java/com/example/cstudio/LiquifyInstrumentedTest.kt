package com.example.cstudio

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cstudio.drawing.DrawingView
import com.example.cstudio.drawing.LiquifyEngine
import com.example.cstudio.drawing.LiquifyMode
import com.example.cstudio.drawing.LiquifySettings
import com.example.cstudio.storage.ProjectLayerMetadata
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiquifyInstrumentedTest {
    @Test
    fun allLiquifyModesModifyTheSourcePixels() {
        val baseline = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(64 * 64) { index ->
            val x = index % 64
            val y = index / 64
            Color.rgb(x * 3, y * 3, (x + y) * 2)
        }
        baseline.setPixels(pixels, 0, 64, 0, 0, 64, 64)

        listOf(
            LiquifyMode.PUSH,
            LiquifyMode.TWIRL_CLOCKWISE,
            LiquifyMode.TWIRL_COUNTERCLOCKWISE,
            LiquifyMode.EXPAND,
            LiquifyMode.CONTRACT
        ).forEach { mode ->
            val target = baseline.copy(Bitmap.Config.ARGB_8888, true)
            val changed = LiquifyEngine.apply(
                target = target,
                baseline = baseline,
                settings = LiquifySettings(mode = mode, strength = 0.8f),
                centerX = 32.5f,
                centerY = 32.5f,
                deltaX = 7f,
                deltaY = 4f,
                radius = 22f
            )
            assertTrue("$mode did not change the pixels", changed)
            target.recycle()
        }

        baseline.recycle()
    }

    @Test
    fun twirlDirectionsChangePixelsWithoutDragging() {
        val baseline = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(64 * 64) { index ->
            val x = index % 64
            val y = index / 64
            Color.rgb(x * 3, y * 3, (x + y) * 2)
        }
        baseline.setPixels(pixels, 0, 64, 0, 0, 64, 64)
        val clockwise = baseline.copy(Bitmap.Config.ARGB_8888, true)
        val counterclockwise = baseline.copy(Bitmap.Config.ARGB_8888, true)
        val workspace = com.example.cstudio.drawing.LiquifyWorkspace()

        try {
            listOf(
                LiquifyMode.TWIRL_CLOCKWISE to clockwise,
                LiquifyMode.TWIRL_COUNTERCLOCKWISE to counterclockwise
            ).forEach { (mode, target) ->
                assertTrue(
                    LiquifyEngine.apply(
                        target = target,
                        baseline = baseline,
                        settings = LiquifySettings(mode = mode, strength = 1f),
                        centerX = 32f,
                        centerY = 32f,
                        deltaX = 0f,
                        deltaY = 0f,
                        radius = 24f,
                        workspace = workspace,
                        twirlAmount = 0.1f
                    )
                )
            }

            val clockwisePixels = IntArray(64 * 64)
            val counterclockwisePixels = IntArray(64 * 64)
            clockwise.getPixels(clockwisePixels, 0, 64, 0, 0, 64, 64)
            counterclockwise.getPixels(counterclockwisePixels, 0, 64, 0, 0, 64, 64)
            assertTrue(
                "Twirl directions produced the same result",
                !clockwisePixels.contentEquals(counterclockwisePixels)
            )
        } finally {
            counterclockwise.recycle()
            clockwise.recycle()
            baseline.recycle()
        }
    }

    @Test
    fun twirlContinuesWhilePointerIsHeldStillAndCanBeUndone() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        var downTime = 0L
        val originalPixels = IntArray(64 * 64) { index ->
            val x = index % 64
            val y = index / 64
            Color.rgb(x * 3, y * 3, (x + y) * 2)
        }

        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 64, 64)
            val layer = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                setPixels(originalPixels, 0, 64, 0, 0, 64, 64)
            }
            view.replaceLayer(layer, takeOwnership = true)
            view.liquifySettings = LiquifySettings(
                mode = LiquifyMode.TWIRL_CLOCKWISE,
                sizeDp = 48f,
                strength = 1f
            )
            downTime = SystemClock.uptimeMillis()
            dispatchTouch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 32f, 32f)
        }

        try {
            SystemClock.sleep(240)
            instrumentation.runOnMainSync {
                val now = SystemClock.uptimeMillis()
                dispatchTouch(view, downTime, now, MotionEvent.ACTION_UP, 32f, 32f)
            }
            val changed = view.snapshotLayer()
            val changedPixels = IntArray(64 * 64)
            changed.getPixels(changedPixels, 0, 64, 0, 0, 64, 64)
            changed.recycle()
            assertTrue(
                "Holding still did not rotate the image",
                !changedPixels.contentEquals(originalPixels)
            )

            instrumentation.runOnMainSync { view.undo() }
            val undone = view.snapshotLayer()
            val undonePixels = IntArray(64 * 64)
            undone.getPixels(undonePixels, 0, 64, 0, 0, 64, 64)
            undone.recycle()
            assertArrayEquals(originalPixels, undonePixels)
        } finally {
            instrumentation.runOnMainSync {
                view.liquifySettings = null
                view.replaceLayer(
                    Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888),
                    takeOwnership = true
                )
            }
        }
    }

    @Test
    fun restoreModeReturnsPixelsTowardTheLiquifyBaseline() {
        val baseline = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        baseline.setPixel(32, 32, Color.BLUE)
        val target = baseline.copy(Bitmap.Config.ARGB_8888, true)
        target.setPixel(32, 32, Color.RED)

        LiquifyEngine.apply(
            target = target,
            baseline = baseline,
            settings = LiquifySettings(mode = LiquifyMode.RESTORE, strength = 1f),
            centerX = 32.5f,
            centerY = 32.5f,
            deltaX = 12f,
            deltaY = 0f,
            radius = 12f
        )

        assertEquals(Color.BLUE, target.getPixel(32, 32))
        target.recycle()
        baseline.recycle()
    }

    @Test
    fun pushGestureChangesOnlyTheActiveLayerAndSupportsUndoRedo() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 64, 64)
            val lowerLayer = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                setPixel(25, 32, Color.BLUE)
            }
            val activeLayer = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                setPixel(25, 32, Color.RED)
            }
            view.replaceLayers(
                bitmaps = listOf(lowerLayer, activeLayer),
                metadata = listOf(
                    ProjectLayerMetadata("lower", "lower.png", true, 1f),
                    ProjectLayerMetadata("active", "active.png", true, 1f)
                ),
                takeOwnership = true
            )
            view.liquifySettings = LiquifySettings(
                mode = LiquifyMode.PUSH,
                sizeDp = 8f,
                strength = 1f
            )

            val downTime = SystemClock.uptimeMillis()
            dispatchTouch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 25f, 32f)
            dispatchTouch(view, downTime, downTime + 10, MotionEvent.ACTION_MOVE, 31f, 32f)
            dispatchTouch(view, downTime, downTime + 20, MotionEvent.ACTION_UP, 31f, 32f)
        }

        val lower = view.snapshotLayerAt(0)
        val pushed = view.snapshotLayerAt(1)
        assertEquals(Color.BLUE, lower.getPixel(25, 32))
        assertEquals(Color.TRANSPARENT, lower.getPixel(31, 32))
        assertTrue(Color.alpha(pushed.getPixel(31, 32)) > 0)
        lower.recycle()
        pushed.recycle()

        instrumentation.runOnMainSync { view.undo() }
        val undone = view.snapshotLayerAt(1)
        assertEquals(Color.RED, undone.getPixel(25, 32))
        assertEquals(Color.TRANSPARENT, undone.getPixel(31, 32))
        undone.recycle()

        instrumentation.runOnMainSync { view.redo() }
        val redone = view.snapshotLayerAt(1)
        assertTrue(Color.alpha(redone.getPixel(31, 32)) > 0)
        redone.recycle()

        instrumentation.runOnMainSync {
            view.liquifySettings = null
            view.replaceLayer(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), takeOwnership = true)
        }
    }

    @Test
    fun largeBrushLiquifyDragRemainsUndoable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        val originalPixels = IntArray(512 * 512) { index ->
            val x = index % 512
            val y = index / 512
            Color.rgb(x % 256, y % 256, (x + y) % 256)
        }

        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 512, 512)
            val layer = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
                setPixels(originalPixels, 0, 512, 0, 0, 512, 512)
            }
            view.replaceLayer(layer, takeOwnership = true)
            view.liquifySettings = LiquifySettings(
                mode = LiquifyMode.PUSH,
                sizeDp = 180f,
                strength = 1f
            )

            val downTime = SystemClock.uptimeMillis()
            dispatchTouch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 80f, 256f)
            dispatchTouch(view, downTime, downTime + 10, MotionEvent.ACTION_MOVE, 432f, 256f)
            dispatchTouch(view, downTime, downTime + 20, MotionEvent.ACTION_UP, 432f, 256f)
        }

        val changed = view.snapshotLayer()
        val changedPixels = IntArray(512 * 512)
        changed.getPixels(changedPixels, 0, 512, 0, 0, 512, 512)
        assertTrue("Liquify did not change the large-brush stroke", !changedPixels.contentEquals(originalPixels))
        changed.recycle()

        instrumentation.runOnMainSync { view.undo() }
        val undone = view.snapshotLayer()
        val undonePixels = IntArray(512 * 512)
        undone.getPixels(undonePixels, 0, 512, 0, 0, 512, 512)
        assertArrayEquals(originalPixels, undonePixels)
        undone.recycle()

        instrumentation.runOnMainSync {
            view.liquifySettings = null
            view.replaceLayer(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), takeOwnership = true)
        }
    }

    @Test
    fun shortLiquifyMovementIsAppliedWhenReleased() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        val originalPixels = IntArray(64 * 64) { index ->
            val x = index % 64
            val y = index / 64
            Color.rgb(x * 3, y * 3, (x + y) * 2)
        }

        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 64, 64)
            val layer = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                setPixels(originalPixels, 0, 64, 0, 0, 64, 64)
            }
            view.replaceLayer(layer, takeOwnership = true)
            view.liquifySettings = LiquifySettings(sizeDp = 72f, strength = 1f)

            val downTime = SystemClock.uptimeMillis()
            dispatchTouch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 20f, 32f)
            dispatchTouch(view, downTime, downTime + 10, MotionEvent.ACTION_MOVE, 30f, 32f)
            dispatchTouch(view, downTime, downTime + 20, MotionEvent.ACTION_UP, 30f, 32f)
        }

        val changed = view.snapshotLayer()
        val changedPixels = IntArray(64 * 64)
        changed.getPixels(changedPixels, 0, 64, 0, 0, 64, 64)
        assertTrue("The final short movement was dropped", !changedPixels.contentEquals(originalPixels))
        changed.recycle()

        instrumentation.runOnMainSync { view.undo() }
        val undone = view.snapshotLayer()
        val undonePixels = IntArray(64 * 64)
        undone.getPixels(undonePixels, 0, 64, 0, 0, 64, 64)
        assertArrayEquals(originalPixels, undonePixels)
        undone.recycle()

        instrumentation.runOnMainSync {
            view.liquifySettings = null
            view.replaceLayer(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), takeOwnership = true)
        }
    }

    @Test
    fun benchmarkLiquifySamplesOnDevice() {
        val width = 1920
        val height = 1080
        val baseline = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val initialPixels = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            Color.rgb(x % 256, y % 256, (x + y) % 256)
        }
        baseline.setPixels(initialPixels, 0, width, 0, 0, width, height)
        val target = baseline.copy(Bitmap.Config.ARGB_8888, true)
        val workspace = com.example.cstudio.drawing.LiquifyWorkspace()
        val results = mutableListOf<Long>()
        try {
            listOf(160f, 400f).forEach { radius ->
                repeat(3) { index ->
                    LiquifyEngine.apply(
                        target = target,
                        baseline = baseline,
                        settings = LiquifySettings(mode = LiquifyMode.PUSH, strength = 0.75f),
                        centerX = 400f + index * 3f,
                        centerY = 500f,
                        deltaX = 8f,
                        deltaY = 2f,
                        radius = radius,
                        workspace = workspace
                    )
                }
                results.clear()
                repeat(15) { index ->
                    val start = SystemClock.elapsedRealtimeNanos()
                    LiquifyEngine.apply(
                        target = target,
                        baseline = baseline,
                        settings = LiquifySettings(mode = LiquifyMode.PUSH, strength = 0.75f),
                        centerX = 500f + index * 3f,
                        centerY = 500f,
                        deltaX = 8f,
                        deltaY = 2f,
                        radius = radius,
                        workspace = workspace
                    )
                    results += SystemClock.elapsedRealtimeNanos() - start
                }
                val sorted = results.sorted()
                val medianMs = sorted[sorted.size / 2] / 1_000_000.0
                val p95Ms = sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.lastIndex)] / 1_000_000.0
                Log.i(
                    "LiquifyPerf",
                    "canvas=${width}x$height radius=${radius.toInt()}px " +
                        "median=${"%.2f".format(medianMs)}ms p95=${"%.2f".format(p95Ms)}ms " +
                        "nativeHeap=${Debug.getNativeHeapAllocatedSize() / (1024 * 1024)}MiB"
                )
            }
        } finally {
            target.recycle()
            baseline.recycle()
        }
    }

    @Test
    fun benchmarkLiquifyTouchLatencyOnDevice() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val width = 1920
        val height = 1080
        listOf(48f, 72f, 180f).forEach { sizeDp ->
            lateinit var view: DrawingView
            instrumentation.runOnMainSync {
                view = DrawingView(instrumentation.targetContext)
                view.layout(0, 0, 1080, 2200)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val pixels = IntArray(width * height) { index ->
                    val x = index % width
                    val y = index / width
                    Color.rgb(x % 256, y % 256, (x + y) % 256)
                }
                bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                view.replaceLayer(bitmap, takeOwnership = true)
                view.liquifySettings = LiquifySettings(
                    mode = LiquifyMode.PUSH,
                    sizeDp = sizeDp,
                    strength = 0.75f
                )
                val downTime = SystemClock.uptimeMillis()
                dispatchTouch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 540f, 1100f)
                val moveTimes = mutableListOf<Long>()
                repeat(16) { index ->
                    val start = SystemClock.elapsedRealtimeNanos()
                    dispatchTouch(
                        view,
                        downTime,
                        downTime + (index + 1) * 16L,
                        MotionEvent.ACTION_MOVE,
                        540f + (index + 1) * 5f,
                        1100f
                    )
                    moveTimes += SystemClock.elapsedRealtimeNanos() - start
                }
                dispatchTouch(
                    view,
                    downTime,
                    downTime + 300L,
                    MotionEvent.ACTION_UP,
                    620f,
                    1100f
                )
                val sorted = moveTimes.sorted()
                val medianMs = sorted[sorted.size / 2] / 1_000_000.0
                val p95Ms =
                    sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.lastIndex)] / 1_000_000.0
                val maxMs = sorted.last() / 1_000_000.0
                Log.i(
                    "LiquifyPerf",
                    "touch canvas=${width}x$height brush=${sizeDp.toInt()}dp " +
                        "median=${"%.2f".format(medianMs)}ms p95=${"%.2f".format(p95Ms)}ms " +
                        "max=${"%.2f".format(maxMs)}ms"
                )
                view.liquifySettings = null
            }
        }
    }

    private fun dispatchTouch(
        view: DrawingView,
        downTime: Long,
        eventTime: Long,
        action: Int,
        x: Float,
        y: Float
    ) {
        val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        try {
            view.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }
}
