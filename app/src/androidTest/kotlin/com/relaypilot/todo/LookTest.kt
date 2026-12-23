package com.relaypilot.todo

import android.Manifest
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LookTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    private val resources: Resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun testAC32InterComesFromTheAppItself() {
        val fonts = listOf(R.font.inter_regular, R.font.inter_medium, R.font.inter_semibold, R.font.inter_bold)
        assertEquals(listOf(400, 500, 600, 700), fonts.map { Font.Builder(resources, it).build().style.weight })
        val licence = resources.openRawResource(R.raw.inter_license).bufferedReader().use { it.readText() }
        assertTrue(licence, "SIL OPEN FONT LICENSE Version 1.1" in licence)

        val running = server.start()
        running.add("Buy milk")
        withoutInternet {
            launchApp(running.url).use {
                compose.waitForText("Buy milk")
                assertShowsIn(R.font.inter_regular, "Buy milk", 16.sp, letterSpacing = 0f, notIn = Typeface.DEFAULT)
                assertShowsIn(R.font.inter_bold, "To-do", 32.sp, letterSpacing = -0.02f, notIn = Typeface.DEFAULT_BOLD)
                takeScreenshot().writeToTestStorage("qa-AC32")
            }
        }
    }

    @Test
    fun testAC27TheTopHasItsSizesInEveryState() {
        val top = launchApp(server.start(slow = "GET /todos").url).use {
            compose.spinner().assertIsDisplayed()
            val whileLoading = assertTopHasItsSizes()
            // The app was still loading while the sizes were checked.
            compose.spinner().assertIsDisplayed()

            compose.waitForText("Nothing to do. Add your first task.")
            assertEquals("no tasks", whileLoading, assertTopHasItsSizes())
            whileLoading
        }

        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            assertEquals("a list", top, assertTopHasItsSizes())
            takeScreenshot().writeToTestStorage("qa-AC27")

            addFromKeyboard("a".repeat(201))
            compose.waitForText(REFUSED)
            assertEquals("a refused title", top, assertTopHasItsSizes(typed = "a".repeat(201)))

            compose.field().performTextClearance()
            server.stop()
            addFromKeyboard("Oat milk")
            compose.waitForText("Can't reach the server")
            assertEquals("a failed add", top, assertTopHasItsSizes(typed = "Oat milk"))
        }

        compose.onServerDownScreen(server) { assertEquals("server down", top, assertTopHasItsSizes()) }
    }

    @Test
    fun testAC28TheListIsOneCard() {
        val titles = listOf("Buy milk", "Call mum", "Eggs")
        val running = server.start()
        titles.forEach { running.add(it) }
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            val screen = compose.onRoot().getUnclippedBoundsInRoot()
            val field = compose.field().getUnclippedBoundsInRoot()
            val rows = compose.onAllNodesWithTag("task")
            val first = rows[0].getUnclippedBoundsInRoot()
            val last = rows[2].getUnclippedBoundsInRoot()
            val picture = Picture()

            // The middle of the screen is right of these short titles.
            val downwards = picture.alongColumn(screen.width / 2, from = field.bottom, to = last.bottom + 8.dp)
            assertStretches(
                downwards,
                Background to 16.dp,
                White to 56.dp,
                Line to 1.dp,
                White to 56.dp,
                Line to 1.dp,
                White to 56.dp,
                Background to 8.dp,
            )
            for (row in listOf(first, rows[1].getUnclippedBoundsInRoot())) {
                val acrossTheLine = picture.alongRow(row.bottom + 0.5.dp)
                assertStretches(acrossTheLine, Background to 16.dp, Line to screen.width - 32.dp, Background to 16.dp)
            }
            picture.assertCorners(DpRect(first.left, first.top, last.right, last.bottom), 16.dp, White)

            for (title in titles) {
                val circle = compose.circle(title, "Open").getUnclippedBoundsInRoot()
                circle.width.assertIsEqualTo(24.dp, "the circle's width")
                circle.left.assertIsEqualTo(32.dp, "the circle's left edge")
                val text = compose.onNodeWithText(title).getUnclippedBoundsInRoot()
                (text.left - circle.right).assertIsEqualTo(16.dp, "from the circle to the title")
                assertText(title, 16.sp, FontWeight.Normal)
            }
            takeScreenshot().writeToTestStorage("qa-AC28")
        }
    }

    @Test
    fun testAC29TheServerDownContentHasItsSizes() = compose.onServerDownScreen(server) {
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val cloud = compose.onNodeWithTag("cloud").getUnclippedBoundsInRoot()
        val message = compose.onNodeWithText("Can't reach the server").getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText(TRY_AGAIN).getUnclippedBoundsInRoot()
        cloud.width.assertIsEqualTo(40.dp, "the cloud's width")
        button.height.assertIsEqualTo(48.dp, "the button's height")
        (message.top - cloud.bottom).assertIsEqualTo(16.dp, "from the cloud to the message")
        (button.top - message.bottom).assertIsEqualTo(16.dp, "from the message to the button")
        for (part in listOf(cloud, message, button)) {
            ((part.left + part.right) / 2).assertIsEqualTo(screen.width / 2, "the middle of a part")
        }
        assertText("Can't reach the server", 16.sp, FontWeight.Normal, Color(0xFF1A1A1A))
        assertText(TRY_AGAIN, 15.sp, FontWeight.SemiBold, Blue)

        val picture = Picture()
        // The cloud's lower edge, in the design's box of 24 × 24.
        assertEquals(Color(0xFF5F5F66), picture.at(cloud.left + 40.dp * 12 / 24, cloud.top + 40.dp * 18.5f / 24))
        picture.assertOutline(button, Blue, 1.dp, inside = Background)
        picture.assertCorners(button, 24.dp, Blue)
        takeScreenshot().writeToTestStorage("qa-AC29")
    }

    @Test
    fun testAC30TheColoursMatchAlsoInDarkMode() {
        val running = server.start()
        running.add("Buy milk")
        running.complete(running.add("Call mum"))
        withNightMode("no") {
            launchApp(running.url).use { app -> assertHasTheColours(app, Configuration.UI_MODE_NIGHT_NO) }
        }
        withNightMode("yes") {
            launchApp(running.url).use { app ->
                assertHasTheColours(app, Configuration.UI_MODE_NIGHT_YES)
                takeScreenshot().writeToTestStorage("qa-AC30")
            }
        }
    }

    @Test
    fun testAC31TheOutlineShowsTheFieldsState() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use { app ->
            compose.waitForText("Buy milk")
            fun assertOutline(color: Color, width: Dp) =
                Picture().assertOutline(compose.field().getUnclippedBoundsInRoot(), color, width, inside = White)
            compose.field().assertIsNotFocused()
            assertOutline(Grey, 1.dp)

            compose.field().performClick()
            compose.field().performTextInput("a".repeat(201))
            assertOutline(Blue, 2.dp)

            compose.field().performImeAction()
            compose.waitForText(REFUSED)
            compose.field().assertIsFocused()
            assertOutline(Red, 2.dp)
            assertText(REFUSED, 13.sp, FontWeight.Normal, Red)
            takeScreenshot().writeToTestStorage("qa-AC31")

            compose.field().performTextReplacement("Oat milk")
            assertOutline(Blue, 2.dp)

            server.stop()
            compose.field().performImeAction()
            compose.waitForText("Can't reach the server")
            app.onActivity { it.currentFocus?.clearFocus() }
            compose.field().assertIsNotFocused()
            assertOutline(Red, 2.dp)
            assertText("Can't reach the server", 13.sp, FontWeight.Normal, Red)
        }
    }

    @Test
    fun testAC33ALongTitleWrapsInTheListOnly() {
        val words = "Water the plants ".repeat(12).take(200)
        val running = server.start()
        running.add(words)
        running.add("a".repeat(200))
        launchApp(running.url).use {
            compose.waitForText(words)
            for (title in listOf(words, "a".repeat(200))) {
                val layout = compose.textLayout(title)
                assertTrue("one line only", layout.lineCount > 1)
                assertFalse("text is cut", layout.hasVisualOverflow)
                assertFalse("an ellipsis", (0 until layout.lineCount).any { layout.isLineEllipsized(it) })
                val row = compose.onNode(hasTestTag("task") and hasAnyDescendant(hasText(title)))
                val height = with(compose.density) { layout.size.height.toDp() }
                assertTrue("the title is higher than its row", height <= row.getUnclippedBoundsInRoot().height)
            }

            compose.field().performTextInput(words)
            assertEquals(1, compose.field().textLayout().lineCount)
            compose.field().getUnclippedBoundsInRoot().height.assertIsEqualTo(56.dp, "the field's height")
            takeScreenshot().writeToTestStorage("qa-AC33")
        }
    }

    /**
     * Checks the title, the field and Add, and returns their bounds. With a [typed] text the field has the focus or
     * a message, and so another outline, which isn't checked here.
     */
    private fun assertTopHasItsSizes(typed: String? = null): List<DpRect> {
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("To-do").getUnclippedBoundsInRoot()
        val field = compose.field().getUnclippedBoundsInRoot()
        val add = compose.addButton().getUnclippedBoundsInRoot()
        title.left.assertIsEqualTo(16.dp, "the title's left edge")
        field.left.assertIsEqualTo(16.dp, "the field's left edge")
        field.height.assertIsEqualTo(56.dp, "the field's height")
        (add.left - field.right).assertIsEqualTo(8.dp, "from the field to Add")
        add.height.assertIsEqualTo(48.dp, "Add's height")
        (screen.right - add.right).assertIsEqualTo(16.dp, "from Add to the edge")

        assertText("To-do", 32.sp, FontWeight.Bold)
        assertText(typed ?: "New task", 16.sp, FontWeight.Normal)
        assertText("Add", 15.sp, FontWeight.SemiBold)

        val picture = Picture()
        val outline = picture.at(field.left + 0.5.dp, (field.top + field.bottom) / 2)
        picture.assertCorners(field, 12.dp, outline)
        picture.assertCorners(add, 24.dp, Blue)
        if (typed == null) picture.assertOutline(field, Grey, 1.dp, inside = White)
        return listOf(title, field, add)
    }

    /** Checks the app with an open "Buy milk" and a done "Call mum", while the phone is in [nightMode]. */
    private fun assertHasTheColours(app: ActivityScenario<MainActivity>, nightMode: Int) {
        compose.waitForText("Buy milk")
        var shownIn = Configuration.UI_MODE_NIGHT_UNDEFINED
        var window = Rect.Zero
        app.onActivity {
            shownIn = it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            window = it.window.decorView.run { Rect(0f, 0f, width.toFloat(), height.toFloat()) }
        }
        assertEquals("the night mode", nightMode, shownIn)
        val root = compose.onRoot()
        assertEquals("the app isn't behind the bars", window, root.fetchSemanticsNode().boundsInWindow)

        val screen = root.getUnclippedBoundsInRoot()
        val field = compose.field().getUnclippedBoundsInRoot()
        val add = compose.addButton().getUnclippedBoundsInRoot()
        val rows = compose.onAllNodesWithTag("task")
        val first = rows[0].getUnclippedBoundsInRoot()
        val second = rows[1].getUnclippedBoundsInRoot()
        val picture = Picture()

        // Behind the status bar, above and below the card, and behind the navigation bar.
        for (y in listOf(1.dp, first.top - 8.dp, second.bottom + 8.dp, screen.bottom - 1.dp)) {
            assertStretches(picture.alongRow(y), Background to screen.width)
        }
        assertEquals("the field", White, picture.at(field.right - 8.dp, (field.top + field.bottom) / 2))
        assertEquals("Add", Blue, picture.at(add.left + 12.dp, (add.top + add.bottom) / 2))
        for (row in listOf(first, second)) assertEquals("the card", White, picture.at(row.right - 8.dp, row.top + 8.dp))
        assertEquals("the line", Line, picture.at(screen.width / 2, first.bottom + 0.5.dp))

        assertEquals("the open circle", Grey, picture.strongest(compose.circle("Buy milk", "Open")))
        assertEquals("the done circle", Blue, picture.strongest(compose.circle("Call mum", "Done")))
        val texts = listOf(
            "Add" to White,
            "Buy milk" to Color(0xFF1A1A1A),
            "Call mum" to Color(0xFF6B6B70),
            "New task" to Color(0xFF76766F),
        )
        for ((text, color) in texts) {
            assertEquals(text, color, picture.strongest(compose.onNodeWithText(text, useUnmergedTree = true)))
        }
    }

    /** Adds the task without a tap on Add, whose ripple would still colour it in a picture. */
    private fun addFromKeyboard(title: String) {
        compose.field().performTextInput(title)
        compose.field().performImeAction()
    }

    private fun assertText(text: String, size: TextUnit, weight: FontWeight, color: Color? = null) {
        val style = compose.textLayout(text).layoutInput.style
        assertEquals("the size of \"$text\"", size, style.fontSize)
        assertEquals("the weight of \"$text\"", weight, style.fontWeight ?: FontWeight.Normal)
        if (color != null) assertEquals("the colour of \"$text\"", color, style.color)
    }

    /** What the app shows now, to look up by the position in dp. The keyboard is never in it. */
    private inner class Picture {
        private val pixels = compose.onRoot().captureToImage().toPixelMap()

        fun at(x: Dp, y: Dp): Color = pixels[x.toPixel(), y.toPixel()]

        /** The colour in [node] that differs the most from the one in its corner, such as a text's from the card's. */
        fun strongest(node: SemanticsNodeInteraction): Color {
            val area = node.getUnclippedBoundsInRoot()
            val behind = at(area.left, area.top)
            return (area.top.toPixel() until area.bottom.toPixel())
                .flatMap { y -> (area.left.toPixel() until area.right.toPixel()).map { x -> pixels[x, y] } }
                .maxBy { it.distanceTo(behind) }
        }

        /** The colours from the left edge of the screen to the right one, each with its length. */
        fun alongRow(y: Dp): List<Pair<Color, Dp>> = stretches((0 until pixels.width).map { pixels[it, y.toPixel()] })

        /** The colours downwards, each with its length. */
        fun alongColumn(x: Dp, from: Dp, to: Dp): List<Pair<Color, Dp>> =
            stretches((from.toPixel() until to.toPixel()).map { pixels[x.toPixel(), it] })

        /** Goes to the right through the middle of the left edge of [shape]. */
        fun assertOutline(shape: DpRect, color: Color, width: Dp, inside: Color) {
            val y = ((shape.top + shape.bottom) / 2).toPixel()
            val expected = listOf(Background, color, inside)
            // On a round end the pixels next to the edge can be one colour level off.
            val row = (0 until pixels.width).map { x ->
                expected.firstOrNull { it.distanceTo(pixels[x, y]) < 0.012 } ?: pixels[x, y]
            }
            val (around, outline, fill) = stretches(row)
            assertEquals(expected, listOf(around.first, outline.first, fill.first))
            around.second.assertIsEqualTo(shape.left, "the outline's left edge")
            outline.second.assertIsEqualTo(width, "the outline's width")
        }

        /**
         * Each corner of [shape], which has the colour [edge] at its edge, cuts off as much background as an arc with
         * this [radius] does, within 0.5 dp of radius. Only the area is measured, not that the corner is an arc.
         */
        fun assertCorners(shape: DpRect, radius: Dp, edge: Color) {
            val size = radius.toPixel()
            for ((x, inwards) in listOf(shape.left.toPixel() to 1, shape.right.toPixel() - 1 to -1)) {
                for ((y, onwards) in listOf(shape.top.toPixel() to 1, shape.bottom.toPixel() - 1 to -1)) {
                    val cutOff = (0 until size).sumOf { row ->
                        (0 until size).map { pixels[x + it * inwards, y + row * onwards].shareOfBackground(edge) }
                            // Not further than the edge: the background's colour can be inside the outline too.
                            .takeWhile { it > 0.1 }.sum()
                    }
                    val measured = with(compose.density) { sqrt(cutOff / (1 - PI / 4)).toFloat().toDp() }
                    measured.assertIsEqualTo(radius, "the radius of the corner at pixel $x, $y")
                }
            }
        }

        /** How much of a pixel on the edge is background, from 0 to 1: there the background and [edge] are blended. */
        private fun Color.shareOfBackground(edge: Color): Double = distanceTo(edge) / Background.distanceTo(edge)

        private fun Color.distanceTo(other: Color): Double =
            (abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue)).toDouble()

        private fun stretches(colors: List<Color>): List<Pair<Color, Dp>> {
            val starts = colors.indices.filter { it == 0 || colors[it] != colors[it - 1] }
            return (starts + colors.size).zipWithNext { start, end ->
                colors[start] to with(compose.density) { (end - start).toDp() }
            }
        }

        // An edge is a whole number of pixels, but can be a little less after the way to dp and back.
        private fun Dp.toPixel(): Int = with(compose.density) { (toPx() + 0.01f).toInt() }
    }

    private fun assertStretches(actual: List<Pair<Color, Dp>>, vararg expected: Pair<Color, Dp>) {
        assertEquals(expected.map { it.first }, actual.map { it.first })
        for ((stretch, shown) in expected.zip(actual)) shown.second.assertIsEqualTo(stretch.second, "a length in $actual")
    }

    /** The [text] on the screen is as wide as Android itself draws it in [font], and not as wide as in [notIn]. */
    private fun assertShowsIn(font: Int, text: String, size: TextUnit, letterSpacing: Float, notIn: Typeface) {
        fun widthIn(typeface: Typeface): Float {
            val paint = Paint()
            paint.typeface = typeface
            paint.textSize = with(compose.density) { size.toPx() }
            paint.letterSpacing = letterSpacing
            return paint.measureText(text)
        }
        val shown = compose.textLayout(text).getLineRight(0)
        assertEquals("\"$text\" isn't in Inter", widthIn(resources.getFont(font)), shown, 1f)
        assertNotEquals("\"$text\" could be in the phone's font", widthIn(notIn), shown, 1f)
    }

    /** Runs [test] with the phone's dark mode set to [mode] and puts the old one back, also when the test fails. */
    private fun withNightMode(mode: String, test: () -> Unit) {
        // The answer is like "Night mode: no".
        val old = shell("cmd uimode night").substringAfter(": ")
        try {
            shell("cmd uimode night $mode")
            test()
        } finally {
            shell("cmd uimode night $old")
        }
    }

    /** Runs [test] with wifi and mobile data off and switches both on again, also when the test fails. */
    private fun withoutInternet(test: () -> Unit) {
        try {
            shell("svc wifi disable")
            shell("svc data disable")
            compose.waitUntil("the emulator is offline", timeoutMillis = 10_000) { network() == null }
            test()
        } finally {
            try {
                shell("svc wifi enable")
            } finally {
                shell("svc data enable")
            }
            // While the network comes back, looking up "localhost" can fail, and with it the next test.
            compose.waitUntil("the emulator is online", timeoutMillis = 10_000) {
                network()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            }
        }
    }

    /** What the phone's network can do, or null without one. */
    private fun network(): NetworkCapabilities? {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.getSystemService(ConnectivityManager::class.java)
        // The app itself has no permission to ask for the network.
        automation.adoptShellPermissionIdentity(Manifest.permission.ACCESS_NETWORK_STATE)
        try {
            return manager.getNetworkCapabilities(manager.activeNetwork)
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }
}

private val Background = Color(0xFFF2F2F5)
private val Blue = Color(0xFF2F5BEA)
private val Grey = Color(0xFF8A8A90)
private val Line = Color(0xFFE8E8EC)
private val Red = Color(0xFFB3261E)
private val White = Color(0xFFFFFFFF)
