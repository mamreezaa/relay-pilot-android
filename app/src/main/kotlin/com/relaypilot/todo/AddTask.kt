package com.relaypilot.todo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/** The field for a new task with its button, and below them the [message] that says why an add failed. */
@Composable
fun AddTask(draft: TextFieldValue, message: String?, onEdit: (TextFieldValue) -> Unit, onAdd: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(draft, hasError = message != null, onEdit, onAdd, Modifier.weight(1f))
            Button(
                onClick = onAdd,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(TodoColors.Accent, TodoColors.OnAccent),
                contentPadding = PaddingValues(horizontal = 24.dp),
            ) {
                Text("Add", style = TodoText.Button)
            }
        }
        // Compose reports a change on the closest ancestor that merges its descendants. For the message that is this
        // Box, so the Box is the live region.
        Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            if (message != null) {
                val inView = remember { BringIntoViewRequester() }
                // In landscape the message would appear behind the open keyboard.
                LaunchedEffect(message) { inView.bringIntoView() }
                Text(
                    message,
                    Modifier.bringIntoViewRequester(inView).padding(start = 14.dp, top = 6.dp, end = 14.dp),
                    style = TodoText.Message,
                )
            }
        }
    }
}

// Deprecated for the field with a TextFieldState, but the view model holds the text as a TextFieldValue.
@Suppress("DEPRECATION")
@Composable
private fun Field(
    draft: TextFieldValue,
    hasError: Boolean,
    onEdit: (TextFieldValue) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val interactions = remember { MutableInteractionSource() }
    val hasFocus by interactions.collectIsFocusedAsState()
    val outline = when {
        hasError -> BorderStroke(2.dp, TodoColors.Error)
        hasFocus -> BorderStroke(2.dp, TodoColors.Accent)
        else -> BorderStroke(1.dp, TodoColors.Outline)
    }
    BasicTextField(
        value = draft,
        onValueChange = onEdit,
        // Not a content description: Android can read that out in place of the typed text.
        modifier = modifier.semantics { hintText = "New task" },
        textStyle = TodoText.Field,
        // With an action of its own, Done doesn't close the keyboard.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onAdd() }),
        singleLine = true,
        interactionSource = interactions,
        decorationBox = { text ->
            Box(
                Modifier
                    .heightIn(min = 56.dp)
                    .background(TodoColors.Card, shape)
                    .border(outline, shape)
                    // The design's 14 inside the thin outline. The same with the thick one, so that the text doesn't move.
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (draft.text.isEmpty()) {
                    // Screen readers already get the hint, and would say the name twice.
                    Text("New task", Modifier.semantics { hideFromAccessibility() }, style = TodoText.Placeholder)
                }
                text()
            }
        },
    )
}
