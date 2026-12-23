package com.relaypilot.todo

import android.app.UiAutomation
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue

/** What the server says to a title that is too long. */
const val REFUSED = "title must be 1-200 characters"
const val TRY_AGAIN = "Try again"

/** Opens the app. Without a [serverUrl] it uses the address it was built with. */
fun launchApp(serverUrl: String?): ActivityScenario<MainActivity> {
    val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
    if (serverUrl != null) intent.putExtra(SERVER_URL_EXTRA, serverUrl)
    return ActivityScenario.launch(intent)
}

/** Runs [test] in the app, which was opened while its [server] is stopped. */
fun ComposeTestRule.onServerDownScreen(server: TestServer, test: (ActivityScenario<MainActivity>) -> Unit) {
    val running = server.start()
    server.stop()
    launchApp(running.url).use { app ->
        waitForText(TRY_AGAIN)
        test(app)
    }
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

fun ComposeTestRule.spinner(): SemanticsNodeInteraction =
    onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))

/** The circle in the row of the task [title]. Its [state] is "Open" or "Done". */
fun ComposeTestRule.circle(title: String, state: String): SemanticsNodeInteraction =
    onNode(hasContentDescriptionExactly(state) and hasAnySibling(hasText(title)))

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

/** How the [text] is laid out on the screen. */
fun ComposeTestRule.textLayout(text: String): TextLayoutResult =
    // Merged, the placeholder would be a part of the field, which answers for its own text.
    onNodeWithText(text, useUnmergedTree = true).textLayout()

fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
    return results.single()
}

val automation: UiAutomation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

fun AccessibilityNodeInfo.withDescendants(): List<AccessibilityNodeInfo> =
    listOf(this) + (0 until childCount).mapNotNull { getChild(it) }.flatMap { it.withDescendants() }

/** Runs [command] on the emulator and waits for its end. */
fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
        .bufferedReader().use { it.readText().trim() }

/** Runs [test] and puts the old value of the [setting] back, also when the test fails. */
fun restoring(setting: String, test: (setting: String) -> Unit) {
    val old = shell("settings get $setting")
    try {
        test(setting)
    } finally {
        shell(if (old == "null") "settings delete $setting" else "settings put $setting $old")
    }
}
