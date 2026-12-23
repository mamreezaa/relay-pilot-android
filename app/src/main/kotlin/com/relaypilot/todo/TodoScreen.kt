package com.relaypilot.todo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.max

@Composable
fun TodoScreen(model: TodoViewModel) {
    TopAndRest(
        Modifier
            .fillMaxSize()
            .background(TodoColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .imePadding()
            .verticalScroll(rememberScrollState()),
        top = {
            Text(
                "To-do",
                Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 16.dp),
                style = TodoText.Title,
            )
            AddTask(model.draft, model.message, model::edit, model::add)
        },
        rest = {
            when (val list = model.list) {
                ListState.Loading -> InTheMiddle {
                    CircularProgressIndicator(Modifier.size(32.dp), TodoColors.Accent, strokeWidth = 3.dp)
                }
                is ListState.Loaded ->
                    if (list.todos.isEmpty()) {
                        InTheMiddle { Text("Nothing to do. Add your first task.", style = TodoText.Empty) }
                    } else {
                        TaskList(list.todos, model.scrollToEnd, model::scrolledToEnd)
                    }
                ListState.Failed -> Text(CANT_REACH, Modifier.padding(16.dp), style = TodoText.Task)
            }
        },
    )
}

/**
 * Puts [rest] below [top]. [rest] fills what is left of the minimum height, but is never lower than 160 dp:
 * in landscape the open keyboard leaves almost no space, and then the whole screen scrolls.
 */
@Composable
private fun TopAndRest(modifier: Modifier, top: @Composable () -> Unit, rest: @Composable () -> Unit) {
    Layout(
        content = {
            Column { top() }
            Box { rest() }
        },
        modifier,
    ) { (topPart, restPart), constraints ->
        val width = constraints.maxWidth
        val above = topPart.measure(Constraints.fixedWidth(width))
        val below = restPart.measure(
            Constraints.fixed(width, max(constraints.minHeight - above.height, 160.dp.roundToPx())),
        )
        layout(width, above.height + below.height) {
            above.place(0, 0)
            below.place(0, above.height)
        }
    }
}

/** Shows [content] in the middle of the space above the navigation bar or keyboard. It scrolls when it doesn't fit. */
@Composable
private fun InTheMiddle(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** The rows together look like one card, which scrolls as a whole. */
@Composable
private fun TaskList(todos: List<Todo>, scrollToEnd: Boolean, onScrolledToEnd: () -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(scrollToEnd, todos.size) {
        if (!scrollToEnd) return@LaunchedEffect
        try {
            state.scrollToItem(todos.lastIndex)
        } finally {
            // Also when a finger on the list stops the scrolling. It must not happen later, when the phone is turned.
            onScrolledToEnd()
        }
    }
    // The open keyboard covers the navigation bar.
    val navigationBar =
        WindowInsets.navigationBars.exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize(),
        state,
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 40.dp + navigationBar),
    ) {
        // No key: after a server restart a new task can have the id of a listed one, and a repeated key crashes.
        itemsIndexed(todos) { index, todo ->
            val top = if (index == 0) 16.dp else 0.dp
            val bottom = if (index == todos.lastIndex) 16.dp else 0.dp
            Column(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).background(TodoColors.Card)) {
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(TodoColors.Line))
                TaskRow(todo)
            }
        }
    }
}

@Composable
private fun TaskRow(todo: Todo) {
    Row(
        Modifier.testTag("task").fillMaxWidth().heightIn(min = 56.dp).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Circle(todo.done)
        Text(todo.title, style = if (todo.done) TodoText.TaskDone else TodoText.Task)
    }
}

@Composable
private fun Circle(done: Boolean) {
    val image = Modifier.size(24.dp).semantics {
        role = Role.Image
        contentDescription = if (done) "Done" else "Open"
    }
    Canvas(image) {
        if (done) {
            drawCircle(TodoColors.Accent, radius = 11.dp.toPx())
            val tick = Path().apply {
                moveTo(7.dp.toPx(), 12.5.dp.toPx())
                lineTo(10.2.dp.toPx(), 15.7.dp.toPx())
                lineTo(17.dp.toPx(), 9.dp.toPx())
            }
            drawPath(tick, TodoColors.Tick, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else {
            drawCircle(TodoColors.OpenCircle, radius = 10.5.dp.toPx(), style = Stroke(1.8.dp.toPx()))
        }
    }
}
