package com.example.cstudio

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cstudio.brush.BrushSettings
import com.example.cstudio.brush.Brushes
import com.example.cstudio.drawing.DrawingView
import com.example.cstudio.drawing.SelectionEngine
import com.example.cstudio.drawing.SelectionTool
import com.example.cstudio.storage.ProjectLayerMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SelectionInstrumentedTest {
    @Test
    fun rectangleSelectionRestrictsBrushAndUndoRestoresPixels() {
        val view = createView()
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                view.selectionTool = SelectionTool.RECTANGLE
                drag(view, 10f, 10f, 30f, 30f)
                assertTrue(view.hasSelection)
                assertTrue(view.isPointSelected(20, 20))
                assertFalse(view.isPointSelected(5, 5))

                view.brushSettings = BrushSettings(Color.BLUE, 4f, 1f, Brushes.PENCIL)
                drag(view, 4f, 20f, 40f, 20f)
            }

            val drawn = view.snapshotLayer()
            try {
                assertEquals(Color.TRANSPARENT, drawn.getPixel(8, 20))
                assertTrue(Color.alpha(drawn.getPixel(20, 20)) > 0)
                assertEquals(Color.TRANSPARENT, drawn.getPixel(32, 20))
            } finally {
                drawn.recycle()
            }

            InstrumentationRegistry.getInstrumentation().runOnMainSync { view.undo() }
            val undone = view.snapshotLayer()
            try {
                assertEquals(Color.TRANSPARENT, undone.getPixel(20, 20))
            } finally {
                undone.recycle()
            }
        } finally {
            cleanUp(view)
        }
    }

    @Test
    fun rectangleSelectionRestrictsEraserToSelectedPixels() {
        val view = createView()
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                view.replaceLayer(bitmap, takeOwnership = true)
                view.selectionTool = SelectionTool.RECTANGLE
                drag(view, 16f, 16f, 32f, 32f)
                view.brushSettings = BrushSettings(Color.BLACK, 4f, 1f, Brushes.ERASER)
                drag(view, 4f, 24f, 44f, 24f)
            }

            val erased = view.snapshotLayer()
            try {
                assertEquals(Color.RED, erased.getPixel(8, 24))
                assertEquals(Color.TRANSPARENT, erased.getPixel(24, 24))
                assertEquals(Color.RED, erased.getPixel(40, 24))
            } finally {
                erased.recycle()
            }
        } finally {
            cleanUp(view)
        }
    }

    @Test
    fun freehandSelectionKeepsTheClosedPolygonArea() {
        val view = createView()
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                view.selectionTool = SelectionTool.FREEHAND
                val downTime = SystemClock.uptimeMillis()
                dispatch(view, downTime, downTime, MotionEvent.ACTION_DOWN, 10f, 10f)
                dispatch(view, downTime, downTime + 10, MotionEvent.ACTION_MOVE, 30f, 10f)
                dispatch(view, downTime, downTime + 20, MotionEvent.ACTION_MOVE, 20f, 30f)
                dispatch(view, downTime, downTime + 30, MotionEvent.ACTION_UP, 10f, 10f)
            }
            assertTrue(view.isPointSelected(20, 15))
            assertFalse(view.isPointSelected(12, 25))
        } finally {
            cleanUp(view)
        }
    }

    @Test
    fun magicWandUsesVisibleCompositeAndLimitsFollowingStroke() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        val selectionReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 64, 64)
            val bottom = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.RED)
            }
            val top = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
                for (y in 16 until 32) {
                    for (x in 16 until 32) setPixel(x, y, Color.BLUE)
                }
            }
            view.replaceLayers(
                listOf(bottom, top),
                listOf(
                    ProjectLayerMetadata("bottom", "bottom.png", true, 1f),
                    ProjectLayerMetadata("top", "top.png", true, 1f)
                ),
                takeOwnership = true
            )
            view.selectionTolerance = 0
            view.onSelectionChanged = { if (it) selectionReady.countDown() }
            view.selectionTool = SelectionTool.MAGIC_WAND
            val now = SystemClock.uptimeMillis()
            dispatch(view, now, now, MotionEvent.ACTION_DOWN, 20f, 20f)
            dispatch(view, now, now + 10, MotionEvent.ACTION_UP, 20f, 20f)
        }

        try {
            assertTrue("Magic wand did not finish", selectionReady.await(5, TimeUnit.SECONDS))
            assertTrue(view.isPointSelected(20, 20))
            assertFalse(view.isPointSelected(8, 8))

            instrumentation.runOnMainSync {
                view.brushSettings = BrushSettings(Color.GREEN, 4f, 1f, Brushes.PENCIL)
                drag(view, 4f, 20f, 40f, 20f)
            }
            val composite = view.snapshotComposite()
            try {
                assertEquals(Color.RED, composite.getPixel(8, 20))
                assertEquals(Color.GREEN, composite.getPixel(20, 20))
                assertEquals(Color.RED, composite.getPixel(36, 20))
            } finally {
                composite.recycle()
            }
        } finally {
            cleanUp(view)
        }
    }

    @Test
    fun magicWandToleranceIncludesOnlyAdjacentSimilarColors() {
        val bitmap = Bitmap.createBitmap(4, 1, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(
            intArrayOf(
                Color.rgb(200, 20, 20),
                Color.rgb(210, 25, 20),
                Color.BLUE,
                Color.rgb(205, 20, 20)
            ),
            0,
            4,
            0,
            0,
            4,
            1
        )
        try {
            val region = SelectionEngine.magicWand(bitmap, 0, 0, 12)
            assertTrue(region.contains(0, 0))
            assertTrue(region.contains(1, 0))
            assertFalse(region.contains(2, 0))
            assertFalse(region.contains(3, 0))
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun magicWandCanScanTheMaximumNewCanvasSize() {
        val bitmap = Bitmap.createBitmap(2048, 2048, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            val blueHalf = Bitmap.createBitmap(1024, 2048, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLUE)
            }
            android.graphics.Canvas(this).drawBitmap(blueHalf, 0f, 0f, null)
            blueHalf.recycle()
        }
        try {
            val started = SystemClock.elapsedRealtimeNanos()
            val region = SelectionEngine.magicWand(bitmap, 16, 16, 0)
            val durationMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000f
            assertTrue(region.contains(16, 16))
            assertFalse(region.contains(1500, 16))
            android.util.Log.i("SelectionPerf", "2048x2048 solid region: ${durationMs}ms")
        } finally {
            bitmap.recycle()
        }
    }

    private fun createView(): DrawingView {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var view: DrawingView
        instrumentation.runOnMainSync {
            view = DrawingView(instrumentation.targetContext)
            view.layout(0, 0, 64, 64)
            view.replaceLayer(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), true)
        }
        return view
    }

    private fun cleanUp(view: DrawingView) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view.selectionTool = null
            view.clearSelection()
            view.replaceLayer(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), true)
        }
    }

    private fun drag(view: DrawingView, startX: Float, startY: Float, endX: Float, endY: Float) {
        val downTime = SystemClock.uptimeMillis()
        dispatch(view, downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY)
        dispatch(view, downTime, downTime + 10, MotionEvent.ACTION_MOVE, endX, endY)
        dispatch(view, downTime, downTime + 20, MotionEvent.ACTION_UP, endX, endY)
    }

    private fun dispatch(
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
