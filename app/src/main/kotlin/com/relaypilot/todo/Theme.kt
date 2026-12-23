package com.relaypilot.todo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object TodoColors {
    val Accent = Color(0xFF2F5BEA)
    val Background = Color(0xFFF2F2F5)
    val Card = Color(0xFFFFFFFF)
    val Cloud = Color(0xFF5F5F66)
    val Error = Color(0xFFB3261E)
    val Line = Color(0xFFE8E8EC)
    val OnAccent = Color(0xFFFFFFFF)
    val OpenCircle = Color(0xFF8A8A90)
    val Outline = Color(0xFF8A8A90)
    val Placeholder = Color(0xFF76766F)
    val Text = Color(0xFF1A1A1A)
    val TextDone = Color(0xFF6B6B70)
    val Tick = Color(0xFFFFFFFF)
}

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

object TodoText {
    // Without this, Compose cuts the line height above the first line and below the last one.
    private val FullLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    val Title = TextStyle(
        color = TodoColors.Text,
        fontFamily = Inter,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        lineHeightStyle = FullLines,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).em,
    )
    val Task = TextStyle(
        color = TodoColors.Text,
        fontFamily = Inter,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        lineHeightStyle = FullLines,
    )
    val TaskDone = Task.copy(color = TodoColors.TextDone, textDecoration = TextDecoration.LineThrough)
    val Empty = Task.copy(textAlign = TextAlign.Center)
    val Field = TextStyle(color = TodoColors.Text, fontFamily = Inter, fontSize = 16.sp)
    val Placeholder = Field.copy(color = TodoColors.Placeholder)
    val Button = TextStyle(
        color = TodoColors.OnAccent,
        fontFamily = Inter,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
    val OutlinedButton = Button.copy(color = TodoColors.Accent)
    val Message = TextStyle(
        color = TodoColors.Error,
        fontFamily = Inter,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        lineHeightStyle = FullLines,
    )
}
