package com.relaypilot.todo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ServerTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun testAC2AppUsesTheAddressItWasBuiltWith() {
        val built = InstrumentationRegistry.getArguments().getString("serverUrl")!!
        val title = if (built == "http://localhost:8090") "Buy milk" else "Call mum"
        server.start(devicePort = URL(built).port).add(title)
        launchApp(serverUrl = null).use {
            compose.waitForText(title)
            compose.onNodeWithText(title).assertIsDisplayed()
            takeScreenshot().writeToTestStorage("qa-AC2")
        }
    }

    @Test
    fun testAC3PlainHttpToTheServerWorks() {
        server.start(devicePort = 8090).add("Buy milk")
        launchApp(serverUrl = null).use {
            compose.waitForText("Buy milk")
            compose.onNodeWithText("Buy milk").assertIsDisplayed()
            compose.onNodeWithText("Can't reach the server").assertDoesNotExist()
            takeScreenshot().writeToTestStorage("qa-AC3")
        }
    }

    @Test
    fun testAC39ATaskOnPort8090NeverShows() {
        server.start(devicePort = 8090).add("Not from this test")
        server.start(devicePort = 18090).add("Buy milk")
        launchApp("http://localhost:18090").use {
            compose.waitForText("Buy milk")
            assertEquals(listOf("Buy milk"), compose.rows())
            takeScreenshot().writeToTestStorage("qa-AC39")
        }
    }
}
