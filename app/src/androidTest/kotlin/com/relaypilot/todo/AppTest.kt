package com.relaypilot.todo

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

/** Every text on the screen, also inside the field and the button. */
fun ComposeTestRule.textsOnScreen(): Set<String> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
        .map { it.text }
        .toSet()

/** The field for a new task. */
fun ComposeTestRule.field(): SemanticsNodeInteraction = onNode(hasSetTextAction())

/** No typed text, and the placeholder shows. */
fun ComposeTestRule.assertFieldIsEmpty() {
    field().assertTextEquals("New task", "")
}

fun ComposeTestRule.addButton(): SemanticsNodeInteraction = onNode(hasText("Add") and hasClickAction())

/** The top edge in the window of the keyboard or bar with this [WindowInsetsCompat.Type], or null while it is hidden. */
fun ActivityScenario<MainActivity>.topOf(type: Int): Int? {
    var top: Int? = null
    onActivity {
        val window = it.window.decorView
        val insets = checkNotNull(ViewCompat.getRootWindowInsets(window))
        if (insets.isVisible(type)) top = window.height - insets.getInsets(type).bottom
    }
    return top
}
