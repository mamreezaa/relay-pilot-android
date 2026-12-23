package com.relaypilot.todo

import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val MESSAGE = "Can't reach the server"
private const val TRY_AGAIN = "Try again"

@RunWith(AndroidJUnit4::class)
class ServerDownTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun testAC19TheServerDownScreenShows() = onServerDownScreen {
        val cloud = compose.onNodeWithTag("cloud")
        assertShowInOrder(compose.field(), cloud, compose.onNodeWithText(MESSAGE), compose.onNodeWithText(TRY_AGAIN))
        assertEquals(emptyList<String>(), compose.rows())
        spinner().assertDoesNotExist()

        val picture = cloud.captureToImage().toPixelMap()
        // In the design's box of 24 × 24.
        fun colorAt(x: Double, y: Double) = picture[(x / 24 * picture.width).toInt(), (y / 24 * picture.height).toInt()]
        assertEquals("the line", Color(0xFF5F5F66), colorAt(4.0, 4.0))
        assertEquals("the cloud's lower edge", Color(0xFF5F5F66), colorAt(12.0, 18.5))

        compose.field().performTextInput("Oat milk")
        compose.field().assertTextEquals("Oat milk")
        compose.addButton().assertIsEnabled()
        takeScreenshot().writeToTestStorage("qa-AC19")
    }

    @Test
    fun testAC20TryAgainLoadsTheTasks() = onServerDownScreen {
        val running = server.start(slow = "GET /todos")
        running.add("Buy milk")
        running.add("Call mum")
        compose.onNodeWithText(TRY_AGAIN).performClick()
        spinner().assertIsDisplayed()
        compose.onNodeWithText(MESSAGE).assertDoesNotExist()
        compose.onNodeWithText(TRY_AGAIN).assertDoesNotExist()

        compose.waitForText("Buy milk")
        assertEquals(listOf("Buy milk", "Call mum"), compose.rows())
        takeScreenshot().writeToTestStorage("qa-AC20")
    }

    @Test
    fun testAC21TryAgainCanFailAgain() = onServerDownScreen {
        fun assertItShowsAgain() {
            compose.waitForText(TRY_AGAIN)
            compose.onNodeWithText(MESSAGE).assertIsDisplayed()
            compose.onNodeWithText(TRY_AGAIN).assertIsDisplayed().assertIsEnabled()
        }
        compose.onNodeWithText(TRY_AGAIN).performClick()
        assertItShowsAgain()

        // A button that does nothing would pass until here. This server ends only after it got the request.
        val running = server.start(slow = "GET /todos")
        compose.onNodeWithText(TRY_AGAIN).performClick()
        compose.waitUntil("the app loads again", timeoutMillis = 10_000) { running.count("GET /todos") == 1 }
        compose.onNodeWithText(TRY_AGAIN).assertDoesNotExist()
        server.stop()
        assertItShowsAgain()
        takeScreenshot().writeToTestStorage("qa-AC21")
    }

    @Test
    fun testAC22AFailedAddKeepsTheTextAndTheList() {
        val running = server.start()
        running.add("Buy milk")
        launchApp(running.url).use {
            compose.waitForText("Buy milk")
            server.stop()
            addOatMilk()
            compose.waitForText(MESSAGE)
            assertShowInOrder(compose.field(), compose.onNodeWithText(MESSAGE), compose.onNodeWithTag("task"))
            compose.field().assertTextEquals("Oat milk")
            assertEquals(listOf("Buy milk"), compose.rows())
            compose.onNodeWithText(TRY_AGAIN).assertDoesNotExist()
            takeScreenshot().writeToTestStorage("qa-AC22")
        }
    }

    @Test
    fun testAC23AnAddFromTheServerDownScreenShowsTheWholeList() = onServerDownScreen {
        server.start().add("Buy milk")
        addOatMilk()
        compose.waitUntil("the list shows", timeoutMillis = 10_000) { compose.rows().isNotEmpty() }
        assertEquals(listOf("Buy milk", "Oat milk"), compose.rows())
        compose.assertFieldIsEmpty()
        compose.onNodeWithText(MESSAGE).assertDoesNotExist()
        takeScreenshot().writeToTestStorage("qa-AC23")
    }

    @Test
    fun testAC24WhenTheLoadAfterAnAddFailsTheFieldIsEmpty() = onServerDownScreen {
        val running = server.start(faked = "GET /todos" to Answer(500))
        addOatMilk()
        // Until then, the screen of the first failed load still shows.
        compose.waitUntil("the app loads again", timeoutMillis = 10_000) { running.count("GET /todos") == 1 }
        compose.waitForText(TRY_AGAIN)
        assertShowInOrder(compose.field(), compose.onNodeWithText(MESSAGE), compose.onNodeWithText(TRY_AGAIN))
        compose.assertFieldIsEmpty()
        assertEquals(1, running.count("POST /todos"))
        takeScreenshot().writeToTestStorage("qa-AC24")
    }

    @Test
    fun testAC25ErrorAnswersToALoadShowTheServerDownScreen() {
        for (answer in listOf(Answer(500), Answer(403, """{"error":"forbidden"}"""), Answer(200, "not json"))) {
            launchApp(server.start(faked = "GET /todos" to answer).url).use {
                compose.waitForText(TRY_AGAIN)
                assertShowInOrder(compose.field(), compose.onNodeWithText(MESSAGE), compose.onNodeWithText(TRY_AGAIN))
                assertEquals(emptyList<String>(), compose.rows())
            }
        }
    }

    @Test
    fun testAC25ErrorAnswersToAnAddShowTheMessage() {
        launchApp(server.start(faked = "GET /todos" to Answer(500)).url).use {
            compose.waitForText(TRY_AGAIN)
            for (answer in listOf(Answer(500), Answer(400, "not json"))) {
                val running = server.start(faked = "POST /todos" to answer)
                // Removes the message of the round before.
                compose.field().performTextClearance()
                compose.onNodeWithText(MESSAGE).assertIsDisplayed()

                addOatMilk()
                val messages = compose.onAllNodesWithText(MESSAGE)
                compose.waitUntil("both messages show", timeoutMillis = 10_000) { messages.fetchSemanticsNodes().size == 2 }
                assertShowInOrder(compose.field(), messages[0], compose.onNodeWithTag("cloud"), messages[1])
                compose.field().assertTextEquals("Oat milk")
                assertEquals(1, running.count("POST /todos"))
            }
            takeScreenshot().writeToTestStorage("qa-AC25")
        }
    }

    @Test
    fun testAC26NoAnswerCountsAsServerDown() {
        val url = server.start(silent = "GET /todos").url
        val beforeLaunch = SystemClock.elapsedRealtime()
        launchApp(url).use {
            val opened = SystemClock.elapsedRealtime()
            do {
                val waited = SystemClock.elapsedRealtime() - beforeLaunch
                spinner().assertIsDisplayed()
                compose.onNodeWithText(TRY_AGAIN).assertDoesNotExist()
                Thread.sleep(100)
            } while (waited < 8_000)

            val left = opened + 12_000 - SystemClock.elapsedRealtime()
            compose.waitUntil("Try again shows", left) {
                compose.onAllNodesWithText(TRY_AGAIN).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(MESSAGE).assertIsDisplayed()
            spinner().assertDoesNotExist()
            assertEquals(emptyList<String>(), compose.rows())
            takeScreenshot().writeToTestStorage("qa-AC26")
        }
    }

    private fun addOatMilk() {
        compose.field().performTextInput("Oat milk")
        compose.addButton().performClick()
    }

    /** All [parts] show, each below the one before. */
    private fun assertShowInOrder(vararg parts: SemanticsNodeInteraction) {
        parts.forEach { it.assertIsDisplayed() }
        for ((upper, lower) in parts.map { it.getUnclippedBoundsInRoot() }.zipWithNext()) {
            assertTrue("$lower isn't below $upper", lower.top >= upper.bottom)
        }
    }

    /** Runs [test] in the app, which was opened while its server is stopped. */
    private fun onServerDownScreen(test: () -> Unit) {
        val running = server.start()
        server.stop()
        launchApp(running.url).use {
            compose.waitForText(TRY_AGAIN)
            test()
        }
    }

    private fun spinner(): SemanticsNodeInteraction =
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
}
