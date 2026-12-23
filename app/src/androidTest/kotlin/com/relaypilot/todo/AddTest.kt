package com.relaypilot.todo

import android.app.UiAutomation
import android.content.res.Configuration
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val REFUSED = "title must be 1-200 characters"

private val automation: UiAutomation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

@RunWith(AndroidJUnit4::class)
class AddTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun testAC12AnAddedTaskIsTheLastRow() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.field().performTextInput("Oat milk")
            compose.addButton().performClick()
            waitForRows("Buy milk", "Oat milk")
            compose.onNode(hasContentDescriptionExactly("Open") and hasAnySibling(hasText("Oat milk"))).assertIsDisplayed()
            assertFieldIsEmpty()
            assertEquals(listOf("Buy milk", "Oat milk"), running.titles())
            takeScreenshot().writeToTestStorage("qa-AC12")
        }
    }

    @Test
    fun testAC13DoneOnTheKeyboardAddsTheTask() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.field().performTextInput("Oat milk")
            compose.field().performImeAction()
            waitForRows("Buy milk", "Oat milk")
            assertFieldIsEmpty()
            takeScreenshot().writeToTestStorage("qa-AC13")
        }
    }

    @Test
    fun testAC14SpacesAroundTheTitleAreRemoved() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.field().performTextInput("  Oat milk  ")
            compose.addButton().performClick()
            waitForRows("Buy milk", "Oat milk")
            assertEquals(listOf("Buy milk", "Oat milk"), running.titles())
            takeScreenshot().writeToTestStorage("qa-AC14")
        }
    }

    @Test
    fun testAC15AnEmptyTitleDoesNothing() {
        val running = server.start(count = true)
        running.add("Buy milk")
        val before = running.count("POST /todos")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            fun addDoesNothing(vararg texts: String) {
                compose.addButton().performClick()
                compose.waitForIdle()
                // Being idle doesn't include requests, so one that is sent by mistake gets time to arrive.
                Thread.sleep(1_000)

                assertEquals(before, running.count("POST /todos"))
                assertEquals(listOf("Buy milk"), compose.rows())
                // Any other text would be a message.
                assertEquals(texts.toSet(), compose.textsOnScreen())
                compose.addButton().assertIsEnabled()
            }
            addDoesNothing("To-do", "New task", "Add", "Buy milk")
            compose.field().performTextInput("   ")
            addDoesNothing("To-do", "Add", "Buy milk")
            takeScreenshot().writeToTestStorage("qa-AC15")
        }
    }

    @Test
    fun testAC16RepeatedTapsAddTheTaskOnce() {
        val running = server.start(slow = "POST /todos")
        launchApp(running.url).use {
            compose.waitForText("Nothing to do. Add your first task.")
            compose.field().performTextInput("Oat milk")
            // From before the first tap, so that slow taps don't bring the end of the 2 seconds near the answer.
            val end = SystemClock.elapsedRealtime() + 2_000
            repeat(3) { compose.addButton().performClick() }
            while (SystemClock.elapsedRealtime() < end) {
                assertEquals(emptyList<String>(), compose.rows())
                Thread.sleep(100)
            }
            takeScreenshot().writeToTestStorage("qa-AC16")
            // The picture shows the wait only if the answer still isn't there.
            assertEquals(emptyList<String>(), compose.rows())

            waitForRows("Oat milk")
            assertEquals(1, running.count("POST /todos"))
        }
    }

    @Test
    fun testAC17ARefusedTitleShowsTheServersMessage() {
        val running = server.start(count = true)
        running.add("Buy milk")
        val before = running.count("POST /todos")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.field().performTextInput("a".repeat(201))
            compose.addButton().performClick()
            compose.waitForText(REFUSED)

            compose.onNodeWithText(REFUSED).assertIsDisplayed()
            val message = compose.onNodeWithText(REFUSED).getUnclippedBoundsInRoot()
            assertTrue("not below the field", message.top >= compose.field().getUnclippedBoundsInRoot().bottom)
            assertTrue("not above the list", message.bottom <= compose.onNodeWithTag("task").getUnclippedBoundsInRoot().top)
            compose.field().assertTextEquals("a".repeat(201))
            assertEquals(listOf("Buy milk"), compose.rows())
            assertEquals(before + 1, running.count("POST /todos"))
            takeScreenshot().writeToTestStorage("qa-AC17")
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun testAC18TheMessageGoesWhenTheTextIsEdited() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.field().performTextInput("a".repeat(201))
            compose.addButton().performClick()
            compose.waitForText(REFUSED)

            compose.field().performKeyInput { pressKey(Key.Backspace) }
            compose.field().assertTextEquals("a".repeat(200))
            compose.onAllNodesWithText(REFUSED).assertCountEquals(0)
            takeScreenshot().writeToTestStorage("qa-AC18")

            compose.addButton().performClick()
            waitForRows("Buy milk", "a".repeat(200))
            compose.onAllNodesWithText(REFUSED).assertCountEquals(0)
        }
    }

    @Test
    fun testAC34AnAddedTaskIsVisibleAboveTheKeyboard() {
        val running = server.start()
        for (n in 1..30) running.add("Task $n")
        restoring("secure show_ime_with_hard_keyboard") { setting ->
            // The emulator hides its keyboard when it has a hardware one, unless this setting is on.
            shell("settings put $setting 1")
            launchApp(running.url).use { app ->
                compose.waitForText("Task 1")
                val list = compose.onNode(hasScrollToNodeAction())
                fun fixedParts() = listOf(compose.onNodeWithText("To-do"), compose.field(), compose.addButton())
                    .map { it.getUnclippedBoundsInRoot() }
                val before = fixedParts()
                list.performTouchInput { swipeUp() }
                compose.onAllNodesWithText("Task 1").assertCountEquals(0)
                assertEquals(before, fixedParts())
                list.performScrollToNode(hasText("Task 1"))

                compose.field().performClick()
                // The list ends at the keyboard once that has opened completely.
                compose.waitUntil(timeoutMillis = 10_000) { app.keyboardTop()?.let { list.bottom() <= it } == true }
                compose.field().performTextInput("Oat milk")
                compose.addButton().performClick()
                compose.waitUntil(timeoutMillis = 10_000) { "Oat milk" in compose.rows() }

                val row = compose.onNode(hasTestTag("task") and hasAnyDescendant(hasText("Oat milk"))).assertIsDisplayed()
                val keyboardTop = app.keyboardTop() ?: throw AssertionError("the keyboard is closed")
                assertTrue("the row ends at ${row.bottom()}, the keyboard starts at $keyboardTop", row.bottom() <= keyboardTop)
                takeScreenshot().writeToTestStorage("qa-AC34")
            }
        }
    }

    @Test
    fun testAC11TurningThePhoneKeepsEverything() {
        val running = server.start(count = true)
        running.add("Buy milk")
        turning {
            launchApp(running.url).use { app ->
                compose.waitForText("Buy milk")
                compose.field().performTextInput("a".repeat(201))
                compose.addButton().performClick()
                compose.waitForText(REFUSED)
                fun assertEverythingIsThere() {
                    compose.onNodeWithText("Buy milk").assertIsDisplayed()
                    compose.field().assertIsDisplayed().assertTextEquals("a".repeat(201))
                    compose.onNodeWithText(REFUSED).assertIsDisplayed()
                }
                turn(UiAutomation.ROTATION_FREEZE_90)
                app.waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
                assertEverythingIsThere()

                turn(UiAutomation.ROTATION_FREEZE_0)
                app.waitForOrientation(Configuration.ORIENTATION_PORTRAIT)
                assertEverythingIsThere()
                assertEquals(1, running.count("GET /todos"))
                // Only the picture waits for the end of the phone's turning animation.
                Thread.sleep(1_000)
                takeScreenshot().writeToTestStorage("qa-AC11")
            }
        }
    }

    @Test
    fun testInLandscapeTheFieldStaysAboveTheKeyboard() {
        val running = server.start()
        running.add("Buy milk")
        typingInLandscape(running) { app ->
            val keyboardTop = checkNotNull(app.keyboardTop())
            compose.field().assertIsWholeAbove(keyboardTop)
            compose.addButton().assertIsWholeAbove(keyboardTop)

            compose.onNodeWithTag("task").swipeAbove(keyboardTop)
        }
    }

    @Test
    fun testInLandscapeTryAgainCanBeReached() {
        val stopped = server.start()
        server.stop()
        typingInLandscape(stopped, opensWith = "Try again") { app ->
            compose.onNodeWithText("Try again").swipeAbove(checkNotNull(app.keyboardTop()))
            server.start().add("Buy milk")
            compose.onNodeWithText("Try again").performClick()
            waitForRows("Buy milk")
        }
    }

    @Test
    fun testAC17InLandscapeTheMessageStaysAboveTheKeyboard() {
        val running = server.start()
        running.add("Buy milk")
        typingInLandscape(running) { app ->
            compose.field().performTextInput("a".repeat(201))
            compose.addButton().performClick()
            compose.waitForText(REFUSED)

            val keyboardTop = app.keyboardTop() ?: throw AssertionError("the keyboard is closed")
            compose.onNodeWithText(REFUSED).assertIsWholeAbove(keyboardTop)
            compose.field().assertIsWholeAbove(keyboardTop)
        }
    }

    /** The new server counts its ids from the start, so the new task gets the id of the listed one. */
    @Test
    fun testAddingAfterAServerRestartShowsTheTask() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            server.start()
            compose.field().performTextInput("Oat milk")
            compose.addButton().performClick()
            waitForRows("Buy milk", "Oat milk")
        }
    }

    private fun waitForRows(vararg titles: String) {
        compose.waitUntil(timeoutMillis = 10_000) { compose.rows().size == titles.size }
        assertEquals(titles.toList(), compose.rows())
    }

    /** No typed text, and the placeholder shows. */
    private fun assertFieldIsEmpty() {
        compose.field().assertTextEquals("New task", "")
    }

    /** Runs [test] and puts the old value of the [setting] back, also when the test fails. */
    private fun restoring(setting: String, test: (setting: String) -> Unit) {
        val old = shell("settings get $setting")
        try {
            test(setting)
        } finally {
            shell(if (old == "null") "settings delete $setting" else "settings put $setting $old")
        }
    }

    /** Runs [test], which may [turn] the phone, and turns the phone back, also when the test fails. */
    private fun turning(test: () -> Unit) {
        // Unfreezing turns the phone back, but it switches auto-rotate on and can leave the last rotation in user_rotation.
        restoring("system accelerometer_rotation") {
            restoring("system user_rotation") {
                try {
                    test()
                } finally {
                    turn(UiAutomation.ROTATION_UNFREEZE)
                }
            }
        }
    }

    /** Runs [test] with the app in landscape, the text [opensWith] below the field and the keyboard open for the field. */
    private fun typingInLandscape(
        running: TestServer.Running,
        opensWith: String = "Buy milk",
        test: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        restoring("secure show_ime_with_hard_keyboard") { setting ->
            shell("settings put $setting 1")
            turning {
                launchApp(running.url).use { app ->
                    turn(UiAutomation.ROTATION_FREEZE_90)
                    app.waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
                    compose.waitForText(opensWith)

                    compose.field().performClick()
                    compose.waitUntil("the keyboard is open", timeoutMillis = 10_000) { app.keyboardTop() != null }
                    // The keyboard slides in, and the field moves with it.
                    compose.waitUntil("the field is above the keyboard", timeoutMillis = 10_000) {
                        app.keyboardTop()?.let { compose.field().bottom() <= it } == true
                    }
                    test(app)
                }
            }
        }
    }

    /** Runs [command] on the emulator and waits for its end. */
    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }

    private fun turn(rotation: Int) = assertTrue("can't turn the emulator", automation.setRotation(rotation))

    private fun ActivityScenario<MainActivity>.waitForOrientation(orientation: Int) =
        compose.waitUntil(timeoutMillis = 10_000) {
            var now = Configuration.ORIENTATION_UNDEFINED
            onActivity { now = it.resources.configuration.orientation }
            now == orientation
        }

    /** The bottom edge in the window. Unlike the node's bounds, it doesn't stop where the node is cut off. */
    private fun SemanticsNodeInteraction.bottom(): Float =
        fetchSemanticsNode().run { positionInWindow.y + size.height }

    /** The node ends above [keyboardTop] and isn't cut off at the top or bottom. */
    private fun SemanticsNodeInteraction.assertIsWholeAbove(keyboardTop: Int) {
        assertIsDisplayed()
        assertTrue("ends at ${bottom()}, the keyboard starts at $keyboardTop", bottom() <= keyboardTop)
        val node = fetchSemanticsNode()
        assertEquals("cut off", node.size.height.toFloat(), node.boundsInRoot.height)
    }

    /** Swipes up from the keyboard until the node is whole above [keyboardTop]. */
    private fun SemanticsNodeInteraction.swipeAbove(keyboardTop: Int) {
        val hidden = bottom() - keyboardTop
        // Slowly, because a fling would move the node out at the top.
        compose.onRoot().performTouchInput {
            val start = keyboardTop - 1f
            // The first part of a swipe, the touch slop, doesn't scroll yet.
            val distance = hidden + viewConfiguration.touchSlop + 4.dp.toPx()
            swipeUp(startY = start, endY = start - distance, durationMillis = 1_000)
        }
        assertIsWholeAbove(keyboardTop)
    }

    /** The keyboard's top edge in the window, or null while the keyboard is closed. */
    private fun ActivityScenario<MainActivity>.keyboardTop(): Int? = topOf(WindowInsetsCompat.Type.ime())

    private fun TestServer.Running.titles(): List<String> = parseTodos(todos()).map { it.title }
}
