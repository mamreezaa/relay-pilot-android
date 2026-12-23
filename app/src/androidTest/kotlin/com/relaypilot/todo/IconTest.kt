package com.relaypilot.todo

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// An adaptive icon is 108 units wide and high. Launchers show at most the 72 in its middle.
private const val PIXELS_PER_UNIT = 10
private const val SIZE = 108 * PIXELS_PER_UNIT
private const val CENTRE = SIZE / 2f
private val Blue = Color.parseColor("#2F5BEA")

@RunWith(AndroidJUnit4::class)
class IconTest {
    @Test
    fun testAC37TheHomeScreenShowsNameAndIcon() {
        val packages = InstrumentationRegistry.getInstrumentation().targetContext.packageManager
        val launcherEntries = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage("com.relaypilot.todo")
        val entry = packages.queryIntentActivities(launcherEntries, 0).single()
        assertEquals("To-do", entry.loadLabel(packages).toString())
        val icon = entry.loadIcon(packages)
        assertTrue("the icon is a $icon", icon is AdaptiveIconDrawable)
        icon as AdaptiveIconDrawable

        val background = draw(icon.background).pixels().toSet()
        assertEquals(listOf("#FF2F5BEA"), background.map { "#%08X".format(it) })
        assertIsTheTick(draw(icon.foreground))

        val round = Path().apply { addCircle(CENTRE, CENTRE, 36f * PIXELS_PER_UNIT, Path.Direction.CW) }
        val whole = draw(icon.background, icon.foreground)
        val masked = draw(icon.background, icon.foreground, mask = round)
        assertEquals("a round icon cuts the tick", whole.whitePixels(), masked.whitePixels())

        try {
            val area = Rect().also { showInAllApps("To-do").getBoundsInScreen(it) }
            val screen = takeScreenshot()
            screen.writeToTestStorage("qa-AC37")
            val shown = Bitmap.createBitmap(screen, area.left, area.top, area.width(), area.height()).pixels()
            assertTrue("the list shows another icon", Blue in shown && Color.WHITE in shown)
        } finally {
            shell("input keyevent KEYCODE_HOME")
        }
    }

    /** White, in the place of the iPhone icon's tick, and inside the circle that no icon shape cuts. */
    private fun assertIsTheTick(foreground: Bitmap) {
        val pixels = foreground.pixels()
        val drawn = pixels.indices.filter { Color.alpha(pixels[it]) > 0 }
        // The tick's edge is partly transparent, but white too.
        assertEquals(setOf(Color.WHITE), drawn.map { pixels[it] or Color.BLACK }.toSet())
        val farthest = drawn.maxOf { hypot(it % SIZE + 0.5f - CENTRE, it / SIZE + 0.5f - CENTRE) }
        assertTrue("the tick reaches $farthest pixels from the centre", farthest <= 33 * PIXELS_PER_UNIT)

        fun assertEdge(name: String, expected: Float, pixel: Int) =
            assertEquals("the tick's $name", expected, pixel.toFloat() / PIXELS_PER_UNIT, 0.5f)
        assertEdge("left", 32.9f, drawn.minOf { it % SIZE })
        assertEdge("top", 37.7f, drawn.minOf { it / SIZE })
        assertEdge("right", 75.7f, drawn.maxOf { it % SIZE } + 1)
        assertEdge("bottom", 71.7f, drawn.maxOf { it / SIZE } + 1)
    }

    private fun draw(vararg layers: Drawable, mask: Path? = null): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (mask != null) canvas.clipPath(mask)
        for (layer in layers) {
            layer.setBounds(0, 0, SIZE, SIZE)
            layer.draw(canvas)
        }
        return bitmap
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun Bitmap.whitePixels() = pixels().count { it == Color.WHITE }

    /** Opens the phone's list of all apps and scrolls until the app [name] is completely in view. */
    private fun showInAllApps(name: String): AccessibilityNodeInfo {
        shell("input keyevent KEYCODE_HOME")
        val (width, height) = takeScreenshot().run { width to height }
        val end = SystemClock.uptimeMillis() + 60_000
        while (SystemClock.uptimeMillis() < end) {
            // The first swipe opens the list, the next ones scroll it. After a shorter one it can close again.
            shell("input swipe ${width / 2} ${height * 8 / 10} ${width / 2} ${height / 10} 1000")
            automation.waitForIdle(500, 10_000)
            val nodes = automation.rootInActiveWindow?.withDescendants().orEmpty()
            nodes.firstOrNull { it.text?.toString() == name && it.isInViewInAList() }?.let { return it }
        }
        throw AssertionError("\"$name\" isn't in the list of all apps of ${automation.rootInActiveWindow?.packageName}")
    }

    /** Not in the row of suggested apps, which is no list, and not cut off: then it would end where the list ends. */
    private fun AccessibilityNodeInfo.isInViewInAList(): Boolean {
        val list = parent?.takeIf { it.collectionInfo != null } ?: return false
        val bottom = Rect().also { getBoundsInScreen(it) }.bottom
        return isVisibleToUser && bottom < Rect().also { list.getBoundsInScreen(it) }.bottom
    }
}
