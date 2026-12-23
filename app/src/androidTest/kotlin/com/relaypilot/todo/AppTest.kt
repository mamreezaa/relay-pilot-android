package com.relaypilot.todo

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider

/** Opens the app. Without a [serverUrl] it uses the address it was built with. */
fun launchApp(serverUrl: String?): ActivityScenario<MainActivity> {
    val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
    if (serverUrl != null) intent.putExtra(SERVER_URL_EXTRA, serverUrl)
    return ActivityScenario.launch(intent)
}

@OptIn(ExperimentalTestApi::class)
fun ComposeTestRule.waitForText(text: String) = waitUntilAtLeastOneExists(hasText(text), timeoutMillis = 10_000)

/** The text of every row, from top to bottom on the screen. */
fun ComposeTestRule.rows(): List<String> =
    onAllNodesWithTag("task", useUnmergedTree = true).fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
        .map { row -> row.children.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString() }

/** The field for a new task. */
fun ComposeTestRule.field(): SemanticsNodeInteraction = onNode(hasSetTextAction())

fun ComposeTestRule.addButton(): SemanticsNodeInteraction = onNode(hasText("Add") and hasClickAction())
