package app.animix.android

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.animix.NewSenseNavigation
import app.animix.core.ThemeMode
import app.animix.ui.components.NavigationOptics
import app.animix.ui.navigation.Tab
import app.animix.ui.theme.AniMixTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class NavigationHoldTest {
    @Test fun lensKeepsItsOpticsDuringAStillHoldAndSelectsAfterDragging() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val input = instrumentation.uiAutomation
        val selection = AtomicReference(Tab.Downloads)
        val rail = AtomicReference<Rect>()
        val layout = CountDownLatch(1)
        var density = 1f
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setShowWhenLocked(true)
                activity.setTurnScreenOn(true)
                density = activity.resources.displayMetrics.density
                activity.setContent {
                    AniMixTheme(ThemeMode.Dusk) {
                        var selected by remember { mutableStateOf(Tab.Downloads) }
                        NavigationOptics(enabled = true) { recording ->
                            Box(Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize().then(recording).background(AniMixTheme.colors.background))
                                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp)) {
                                    Box(Modifier.onGloballyPositioned {
                                        val bounds = it.boundsInWindow()
                                        rail.set(Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt()))
                                        layout.countDown()
                                    }) {
                                        NewSenseNavigation(selected, { selected = it; selection.set(it) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            assertTrue("Navigation was not laid out", layout.await(8, TimeUnit.SECONDS))
            input.waitForIdle(300, 8_000)
            val bounds = checkNotNull(rail.get())
            val slot = (bounds.width() - 100 * density) / 4
            val x = bounds.left + 16 * density + 3.5f * slot
            val listsX = x - slot
            val y = bounds.exactCenterY()
            val region = Rect(listsX.toInt() - slot.toInt() / 2, bounds.top, bounds.right, bounds.bottom)
            val saveFrames = InstrumentationRegistry.getArguments().getString("animixScreenshots") == "true"
            fun frame(name: String? = null): IntArray = checkNotNull(input.takeScreenshot()).let { screenshot ->
                if (saveFrames && name != null) {
                    val folder = File(instrumentation.targetContext.filesDir, "qa-nav").apply { mkdirs() }
                    File(folder, "$name.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                val crop = Bitmap.createBitmap(screenshot, region.left, region.top, region.width(), region.height())
                IntArray(crop.width * crop.height).also {
                    crop.getPixels(it, 0, crop.width, 0, 0, crop.width, crop.height)
                    crop.recycle()
                    screenshot.recycle()
                }
            }
            val idle = frame("rest")
            val started = SystemClock.uptimeMillis()
            fun touch(action: Int, at: Float) {
                val event = MotionEvent.obtain(started, SystemClock.uptimeMillis(), action, at, y, 0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try { assertTrue(input.injectInputEvent(event, true)) } finally { event.recycle() }
            }
            var currentX = x
            touch(MotionEvent.ACTION_DOWN, currentX)
            try {
                SystemClock.sleep(650)
                val raised = frame("held")
                SystemClock.sleep(1_200)
                val stillRaised = frame("held-later")
                assertTrue("The held lens must differ visibly from its idle state", difference(idle, raised) > .02f)
                assertTrue("Stationary optics must not switch off during the hold", difference(raised, stillRaised) < .02f)
                currentX += 1
                touch(MotionEvent.ACTION_MOVE, currentX)
                SystemClock.sleep(300)
                assertTrue("A one-pixel movement must not toggle the optics", difference(raised, frame("jitter")) < .02f)
                repeat(6) { step ->
                    currentX = x + (listsX - x) * ((step + 1) / 6f)
                    touch(MotionEvent.ACTION_MOVE, currentX)
                    SystemClock.sleep(45)
                }
                SystemClock.sleep(550)
                assertTrue("The held lens must travel with the pointer", difference(stillRaised, frame("dragged")) > .02f)
                assertTrue(selection.get() == Tab.Downloads)
            } finally { touch(MotionEvent.ACTION_UP, currentX) }
            input.waitForIdle(300, 8_000)
            frame("released")
            assertTrue("Expected Lists after release, was ${selection.get()}", selection.get() == Tab.Lists)
        }
    }

    private fun difference(first: IntArray, second: IntArray): Float =
        first.indices.count { first[it] != second[it] }.toFloat() / first.size
}
