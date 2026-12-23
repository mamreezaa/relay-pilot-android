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
import java.util.concurrent.TimeoutException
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

        // `use` goes home in the end too. When both fail, it reports the test's failure and not the way home's.
        AutoCloseable { goHome() }.use {
            goHome()
            val area = showInAllApps("To-do")
            val screen = takeScreenshot()
            screen.writeToTestStorage("qa-AC37")
            val shown = Bitmap.createBitmap(screen, area.left, area.top, area.width(), area.height()).pixels()
            assertTrue("the list shows another icon", Blue in shown && Color.WHITE in shown)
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

    /** Shows the home screen and waits until it is in front, without the list of all apps. */
    private fun goHome() {
        // Asked in the shell, because the app itself may not see the launcher. The last line is "package/activity".
        val launcher = shell("cmd package resolve-activity --brief -a ${Intent.ACTION_MAIN} -c ${Intent.CATEGORY_HOME}")
            .lines().last().substringBefore('/')
        shell("input keyevent KEYCODE_HOME")
        val end = SystemClock.uptimeMillis() + 10_000
        while (automation.rootInActiveWindow?.packageName != launcher || listOfAllApps() != null) {
            val inFront = automation.rootInActiveWindow?.packageName
            assertTrue("no home screen or its list stays open, in front: $inFront", SystemClock.uptimeMillis() < end)
            SystemClock.sleep(100)
        }
    }

    /** Opens the phone's list of all apps, scrolls until the app [name] is whole in view, and returns its place. */
    private fun showInAllApps(name: String): Rect {
        val end = SystemClock.uptimeMillis() + 60_000
        while (SystemClock.uptimeMillis() < end) {
            val list = listOfAllApps()
            if (list == null) {
                // After a shorter swipe the list can close again.
                automation.rootInActiveWindow?.bounds()?.swipeUp(from = 0.8f, to = 0.1f)
            } else {
                val area = list.bounds()
                // Only the list's own entries, not the row of suggested apps. A cut entry ends at the list's edge.
                list.children().filter { it.text?.toString() == name }.map { it.bounds() }
                    .firstOrNull { it.top > area.top && it.bottom < area.bottom }?.let { return it }
                // Short and slow, so that no entry is jumped over.
                area.swipeUp(from = 0.75f, to = 0.5f)
            }
            try {
                automation.waitForIdle(500, 5_000)
            } catch (_: TimeoutException) {
                // The phone isn't quiet. Look all the same, until the time is up.
            }
        }
        throw AssertionError("\"$name\" isn't in the list of all apps of ${automation.rootInActiveWindow?.packageName}")
    }

    /** The list of all apps, if it is open. The home screen has lists too, but only low ones. */
    private fun listOfAllApps(): AccessibilityNodeInfo? {
        val root = automation.rootInActiveWindow ?: return null
        return root.withDescendants().firstOrNull {
            it.collectionInfo != null && it.isVisibleToUser && it.bounds().height() > root.bounds().height() / 2
        }
    }

    private fun AccessibilityNodeInfo.children() = (0 until childCount).mapNotNull { getChild(it) }

    private fun AccessibilityNodeInfo.bounds() = Rect().also { getBoundsInScreen(it) }

    /** Swipes within one second between two heights of this area, given as parts of it. */
    private fun Rect.swipeUp(from: Float, to: Float) {
        fun y(part: Float) = top + (height() * part).toInt()
        shell("input swipe ${centerX()} ${y(from)} ${centerX()} ${y(to)} 1000")
    }
}
