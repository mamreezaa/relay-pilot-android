package com.relaypilot.todo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EMPTY = "Nothing to do. Add your first task."

@RunWith(AndroidJUnit4::class)
class ListTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun testAC4TasksShowOldestFirst() {
        val running = server.start()
        listOf("Buy milk", "Call mum", "Eggs").forEach { running.add(it) }
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            assertEquals(listOf("Buy milk", "Call mum", "Eggs"), compose.rows())
            takeScreenshot().writeToTestStorage("qa-AC4")
        }
    }

    @Test
    fun testAC4TextIsAsHighAsInTheDesign() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.onNodeWithText("To-do").assertHeightIsEqualTo(40.dp)
            compose.onNodeWithText("Buy milk").assertHeightIsEqualTo(24.dp)
        }
    }

    @Test
    fun testAC4ALongListScrollsToItsLastTask() {
        val running = server.start()
        for (n in 1..30) running.add("Task $n")
        launchApp(running.url).use {
            compose.waitForText("Task 1")
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Task 30"))
            compose.onNodeWithText("Task 30").assertIsDisplayed()
            compose.onNodeWithText("To-do").assertIsDisplayed()
        }
    }

    @Test
    fun testAC5DoneTasksHaveATickAndAreStruckThrough() {
        val running = server.start()
        running.add("Buy milk")
        running.complete(running.add("Call mum"))
        launchApp(running.url).use {
            compose.waitForText("Buy milk")

            val open = circle("Buy milk", "Open")
            assertTrue("no outline", Color(0xFF8A8A90) in open.pixels())
            assertFalse("blue in an open circle", Blue in open.pixels())
            assertEquals(setOf(Color.White), open.pixels(middle = true))
            assertNotEquals(TextDecoration.LineThrough, titleStyle("Buy milk").textDecoration)

            // The card around the circle is white too, so only the middle shows that there is a tick.
            val done = circle("Call mum", "Done").pixels(middle = true)
            assertTrue("no blue in a done circle", Blue in done)
            assertTrue("no white tick", Color.White in done)
            assertEquals(TextDecoration.LineThrough, titleStyle("Call mum").textDecoration)
            assertEquals(Color(0xFF6B6B70), titleStyle("Call mum").color)
            takeScreenshot().writeToTestStorage("qa-AC5")
        }
    }

    @Test
    fun testAC6ATaskInAGroupIsANormalRow() {
        val running = server.start()
        running.add("Buy milk")
        running.add("Eggs", groupId = running.addGroup("Groceries"))
        running.add("Call mum")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            assertEquals(listOf("Buy milk", "Eggs", "Call mum"), compose.rows())
            compose.onAllNodes(hasText("Groceries", substring = true)).assertCountEquals(0)
            takeScreenshot().writeToTestStorage("qa-AC6")
        }
    }

    @Test
    fun testAC7TappingARowDoesNothing() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            // Checked after each tap, because a second one could undo what the first did.
            fun tapDoesNothing(node: SemanticsNodeInteraction) {
                node.performTouchInput { click() }
                compose.waitForIdle()
                // Being idle doesn't include requests, so one that a tap sends by mistake gets time to arrive.
                Thread.sleep(1_000)

                circle("Buy milk", "Open").assertIsDisplayed()
                assertNotEquals(TextDecoration.LineThrough, titleStyle("Buy milk").textDecoration)
                val todos = running.todos()
                assertTrue(todos, "\"done\":false" in todos)
                assertFalse(todos, "\"done\":true" in todos)
            }
            tapDoesNothing(circle("Buy milk", "Open"))
            tapDoesNothing(compose.onNodeWithText("Buy milk"))

            val row = hasTestTag("task")
            compose.onAllNodes(hasClickAction() and (row or hasAnyAncestor(row))).assertCountEquals(0)
            takeScreenshot().writeToTestStorage("qa-AC7")
        }
    }

    @Test
    fun testAC8TheSpinnerShowsUntilTheServerAnswers() {
        val running = server.start(slow = "GET /todos")
        // While the test clock runs by itself, endless animations stand still, and the picture shows only a short arc.
        compose.mainClock.autoAdvance = false
        launchApp(running.url).use {
            compose.mainClock.advanceTimeBy(2_000)
            val spinner = compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            spinner.assertIsDisplayed()
            val top = spinner.getUnclippedBoundsInRoot().top
            assertTrue("not below the field", top >= compose.field().getUnclippedBoundsInRoot().bottom)
            compose.onNodeWithText(EMPTY).assertDoesNotExist()
            takeScreenshot().writeToTestStorage("qa-AC8")
            compose.mainClock.autoAdvance = true

            compose.waitForText(EMPTY)
            spinner.assertDoesNotExist()
        }
    }

    @Test
    fun testAC9AnEmptyListShowsItsText() {
        val running = server.start()
        launchApp(running.url).use { app ->
            compose.waitForText(EMPTY)
            val text = compose.onNodeWithText(EMPTY).assertIsDisplayed().getUnclippedBoundsInRoot()
            val screen = compose.onRoot().getUnclippedBoundsInRoot()
            val navigationBar = checkNotNull(app.topOf(WindowInsetsCompat.Type.navigationBars()))
            val end = with(compose.density) { navigationBar.toDp() }
            val middle = (compose.field().getUnclippedBoundsInRoot().bottom + end) / 2
            assertEquals(screen.width.value / 2, (text.left + text.right).value / 2, 1f)
            assertEquals(middle.value, (text.top + text.bottom).value / 2, 1f)
            assertEquals(emptyList<String>(), compose.rows())
            takeScreenshot().writeToTestStorage("qa-AC9")
        }
    }

    @Test
    fun testAC10TheAppDoesNotLoadAgainByItself() {
        val running = server.start(count = true)
        running.add("Buy milk")
        launchApp(running.url).use { app ->
            compose.waitForText("Buy milk")
            running.add("Eggs")
            repeat(30) {
                Thread.sleep(1_000)
                // In a test, Compose's own clock only moves when told to.
                compose.mainClock.advanceTimeBy(1_000)
            }
            assertEquals(Lifecycle.State.RESUMED, app.state)
            assertEquals(listOf("Buy milk"), compose.rows())
            assertEquals(1, running.count("GET /todos"))
            takeScreenshot().writeToTestStorage("qa-AC10")
        }
    }

    @Test
    fun testAC41ThereAreNoOtherControls() {
        val running = server.start()
        running.add("Buy milk")
        running.complete(running.add("Call mum"))
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            compose.addButton().assertIsDisplayed()
            compose.onAllNodes(hasClickAction() and !hasSetTextAction()).assertCountEquals(1)
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(1)

            fun rowBounds() = compose.onAllNodesWithTag("task").fetchSemanticsNodes().map { it.boundsInRoot }
            val bounds = rowBounds()
            fun assertNothingElseShows() {
                assertEquals(listOf("Buy milk", "Call mum"), compose.rows())
                assertEquals(bounds, rowBounds())
                assertEquals(setOf("To-do", "New task", "Add", "Buy milk", "Call mum"), compose.textsOnScreen())
                // A menu or a dialog would be a root of its own.
                compose.onAllNodes(isRoot()).assertCountEquals(1)
            }
            assertNothingElseShows()
            for (title in listOf("Buy milk", "Call mum")) {
                val row = compose.onNode(hasTestTag("task") and hasAnyDescendant(hasText(title)))
                row.performTouchInput { swipeLeft() }
                assertNothingElseShows()
                row.performTouchInput { swipeRight() }
                assertNothingElseShows()
                row.performTouchInput { longClick() }
                assertNothingElseShows()
            }
            takeScreenshot().writeToTestStorage("qa-AC41")
        }
    }

    private fun circle(title: String, state: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescriptionExactly(state) and hasAnySibling(hasText(title)))

    private fun titleStyle(title: String): TextStyle {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(title).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
        return results.single().layoutInput.style
    }

    /** The colours in the node's picture, or only in the [middle] half of its width and height. */
    private fun SemanticsNodeInteraction.pixels(middle: Boolean = false): Set<Color> {
        val map = captureToImage().toPixelMap()
        val margin = if (middle) map.width / 4 else 0
        val range = margin until map.width - margin
        return range.flatMap { x -> range.map { y -> map[x, y] } }.toSet()
    }
}

private val Blue = Color(0xFF2F5BEA)
