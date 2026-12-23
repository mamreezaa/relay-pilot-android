package com.relaypilot.todo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object TodoColors {
    val Background = Color(0xFFF2F2F5)
    val Text = Color(0xFF1A1A1A)
}

object TodoText {
    val Title = TextStyle(
        color = TodoColors.Text,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).em,
    )
}
