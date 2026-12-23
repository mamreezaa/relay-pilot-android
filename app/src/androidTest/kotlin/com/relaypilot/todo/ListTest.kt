package com.relaypilot.todo

import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
}
