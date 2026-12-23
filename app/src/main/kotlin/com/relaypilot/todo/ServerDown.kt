package com.relaypilot.todo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Shows in place of the list when that can't be loaded. It scrolls when it doesn't fit. */
@Composable
fun ServerDown(onRetry: () -> Unit) {
    Column(
        // The 80 already include the navigation bar.
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Cloud()
        Text(CANT_REACH, style = TodoText.Empty)
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = 48.dp),
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TodoColors.Accent),
            border = BorderStroke(1.dp, TodoColors.Accent),
            contentPadding = PaddingValues(horizontal = 24.dp),
        ) {
            Text("Try again", style = TodoText.OutlinedButton)
        }
    }
}

/** The crossed-out cloud, in a box of 24 × 24. */
private val CloudPath = PathParser()
    .parsePathString("M7 18.5h10.5a4 4 0 0 0 .6-7.95A6 6 0 0 0 7.1 9.1 4.75 4.75 0 0 0 7 18.5z M3 3l18 18")
    .toPath()

@Composable
private fun Cloud() {
    Canvas(Modifier.testTag("cloud").size(40.dp)) {
        scale(size.width / 24, pivot = Offset.Zero) {
            drawPath(CloudPath, TodoColors.Cloud, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
