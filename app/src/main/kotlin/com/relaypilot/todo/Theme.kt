package com.relaypilot.todo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object TodoColors {
    val Background = Color(0xFFF2F2F5)
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0xFFE8E8EC)
    val Text = Color(0xFF1A1A1A)
}

object TodoText {
    // Without this, Compose cuts the line height above the first line and below the last one.
    private val FullLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    val Title = TextStyle(
        color = TodoColors.Text,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        lineHeightStyle = FullLines,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).em,
    )
    val Task = TextStyle(
        color = TodoColors.Text,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = FullLines,
    )
}
