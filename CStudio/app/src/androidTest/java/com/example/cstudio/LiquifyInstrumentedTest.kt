package com.example.cstudio

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cstudio.drawing.DrawingView
import com.example.cstudio.drawing.LiquifyEngine
import com.example.cstudio.drawing.LiquifyMode
import com.example.cstudio.drawing.LiquifySettings
import com.example.cstudio.storage.ProjectLayerMetadata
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
