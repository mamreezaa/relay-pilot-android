package com.relaypilot.todo

import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun testAC35TextFollowsThePhonesTextSize() {
        val long = "Water the plants ".repeat(12).take(200)
        fun assertWorksAt(scale: Float, heightBefore: Int): Int {
            shell("settings put system font_scale $scale")
            waitForTextSize(scale)
            val running = server.start()
            running.add("Buy milk")
            running.add(long)
            return launchApp(running.url).use {
                compose.waitForText("Buy milk")
                val height = compose.textLayout("Buy milk").size.height
                assertTrue("at $scale \"Buy milk\" is $height high, before $heightBefore", height > heightBefore)
                assertNoTextIsCut("To-do", "New task", "Add", "Buy milk", long)
                assertTextIsInside("Add", compose.addButton())
                if (scale == 1.3f) takeScreenshot().writeToTestStorage("qa-AC35")

                compose.field().performTextInput("Oat milk")
                compose.addButton().performClick()
                compose.waitUntil(timeoutMillis = 10_000) { "Oat milk" in compose.rows() }
                height
            }
        }
        val old = textSize()
        // `use` waits also after a failure: else the next test's screen could open again in the middle of that test.
        // When both fail, it reports the test's failure and not the wait's.
        AutoCloseable { waitForTextSize(old) }.use {
            restoring("system font_scale") {
                val normal = assertWorksAt(1f, heightBefore = 0)
                // The largest size in Android 10's settings, and the largest since Android 14.
                val larger = assertWorksAt(1.3f, normal)
                assertWorksAt(2f, larger)

                compose.onServerDownScreen(server) {
                    val tryAgain = compose.onNodeWithText(TRY_AGAIN)
                    tryAgain.performScrollTo()
                    assertNoTextIsCut("To-do", "New task", "Add", "Can't reach the server", TRY_AGAIN)
                    assertTextIsInside(TRY_AGAIN, tryAgain)
                    server.start()
                    tryAgain.performClick()
                    val noTasks = "Nothing to do. Add your first task."
                    compose.waitForText(noTasks)

                    compose.field().performTextInput("a".repeat(201))
                    compose.addButton().performClick()
                    compose.waitForText(REFUSED)
                    assertNoTextIsCut("To-do", "Add", REFUSED, noTasks)
                    assertTextIsInside("Add", compose.addButton())
                }
            }
        }
    }

    @Test
    fun testAC36ScreenReadersGetTheNamesAndTheMessage() {
        val running = server.start()
        running.add("Buy milk")
        running.complete(running.add("Call mum"))
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.circle("Buy milk", "Open").assertIsDisplayed()
            compose.circle("Call mum", "Done").assertIsDisplayed()

            // Compose sends events and accepts the accessibility focus only while a screen reader runs.
            val root = checkNotNull(compose.onRoot().fetchSemanticsNode().root)
            compose.runOnUiThread { root.forceAccessibilityForTesting(true) }
            compose.waitUntil("the app's window is active", timeoutMillis = 10_000) {
                automation.rootInActiveWindow?.packageName == "com.relaypilot.todo"
            }
            val nodes = automation.rootInActiveWindow.withDescendants()
            assertEquals(listOf("Open", "Done"), nodes.mapNotNull { it.contentDescription?.toString() })
            val field = nodes.single { it.isEditable }
            assertEquals("New task", field.hintText?.toString())
            val otherNames = nodes.filter { it.isVisibleToUser && it.text?.toString() == "New task" }
            assertTrue("the placeholder repeats the field's name", otherNames.isEmpty())

            val tooLong = "a".repeat(201)
            compose.field().performTextInput(tooLong)
            assertTrue(field.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS))
            fun assertFieldHasNameTextAndFocus() {
                compose.waitForIdle()
                assertTrue("the field is gone", field.refresh())
                assertEquals("New task", field.hintText?.toString())
                assertEquals(tooLong, field.text?.toString())
                assertTrue("no input focus", field.isFocused)
                assertTrue("no accessibility focus", field.isAccessibilityFocused)
            }
            assertFieldHasNameTextAndFocus()

            // What makes a screen reader say the message: a live region reports that its content changed.
            val changes = CopyOnWriteArrayList<AccessibilityEvent>()
            automation.setOnAccessibilityEventListener {
                if (it.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) changes += it
            }
            try {
                compose.field().performImeAction()
                compose.waitForText(REFUSED)
                compose.waitUntil("a live region reports the message", timeoutMillis = 10_000) {
                    changes.mapNotNull { it.source }.any { source ->
                        source.liveRegion == View.ACCESSIBILITY_LIVE_REGION_POLITE &&
                            source.withDescendants().any { it.text?.toString() == REFUSED }
                    }
                }
            } finally {
                automation.setOnAccessibilityEventListener(null)
            }
            assertFieldHasNameTextAndFocus()
            takeScreenshot().writeToTestStorage("qa-AC36")
        }
    }

    /** Waits until the app gets the phone's new text size. */
    private fun waitForTextSize(scale: Float) =
        compose.waitUntil("the text size is $scale", timeoutMillis = 10_000) { textSize() == scale }

    private fun textSize(): Float =
        InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.fontScale

    /** Exactly the [texts] are on the screen, and each one has all the space it needs. */
    private fun assertNoTextIsCut(vararg texts: String) {
        assertEquals(texts.toSet(), compose.textsOnScreen())
        for (text in texts) {
            val layout = compose.textLayout(text)
            val space = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().size
            // Not hasVisualOverflow: a text narrower than its space always has that here.
            val width = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
            assertFalse("\"$text\" has lines without space", layout.didOverflowHeight)
            assertTrue("\"$text\" is ${layout.size.height} high in $space", layout.size.height <= space.height)
            assertTrue("\"$text\" is $width wide in $space", width <= space.width)
        }
    }

    /** The [button] is completely on the screen, and so is its [text] in it. */
    private fun assertTextIsInside(text: String, button: SemanticsNodeInteraction) {
        val inside = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val outside = button.fetchSemanticsNode()
        assertEquals("$text is cut off", outside.size.toSize(), outside.boundsInRoot.size)
        val textBounds = Rect(inside.positionInRoot, inside.size.toSize())
        assertEquals("$text isn't inside its button", textBounds, textBounds.intersect(outside.boundsInRoot))
    }
}
