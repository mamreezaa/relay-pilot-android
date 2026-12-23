package com.relaypilot.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun TodoScreen(list: ListState) {
    Column(
        Modifier
            .fillMaxSize()
            .background(TodoColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Text(
            "To-do",
            Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 16.dp),
            style = TodoText.Title,
        )
        when (list) {
            ListState.Loading -> {}
            is ListState.Loaded -> TaskList(list.todos)
            ListState.Failed -> Text("Can't reach the server", Modifier.padding(16.dp), style = TodoText.Task)
        }
    }
}

/** The rows together look like one card, which scrolls as a whole. */
@Composable
private fun TaskList(todos: List<Todo>) {
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 40.dp + navigationBar),
    ) {
        itemsIndexed(todos, key = { _, todo -> todo.id }) { index, todo ->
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
    Row(Modifier.testTag("task").fillMaxWidth().heightIn(min = 56.dp).padding(16.dp)) {
        Text(todo.title, style = TodoText.Task)
    }
}
