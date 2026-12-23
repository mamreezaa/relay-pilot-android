package com.relaypilot.todo

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val REFUSED = "title must be 1-200 characters"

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
                assertEquals(texts.toSet(), textsOnScreen())
                compose.addButton().assertIsEnabled()
            }
            addDoesNothing("To-do", "New task", "Add", "Buy milk")
            compose.field().performTextInput("   ")
            addDoesNothing("To-do", "Add", "Buy milk")
            takeScreenshot().writeToTestStorage("qa-AC15")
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

    private fun textsOnScreen(): Set<String> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
            .toSet()

    private fun TestServer.Running.titles(): List<String> = parseTodos(todos()).map { it.title }
}
