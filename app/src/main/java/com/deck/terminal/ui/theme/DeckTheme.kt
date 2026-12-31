package com.deck.terminal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DeckColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0A0A0C)
    val SurfaceElevated = Color(0xFF121215)
    val SurfacePressed = Color(0xFF1C1C21)
    val Border = Color(0xFF1F1F24)
    val BorderStrong = Color(0xFF32323A)
    val Foreground = Color(0xFFF4F4F5)
    val Muted = Color(0xFF8A8A93)
    val Accent = Color(0xFFFFFFFF)
    val OnAccent = Color(0xFF000000)
    val Error = Color(0xFFF87171)
}

private val DeckColorScheme = darkColorScheme(
    primary = DeckColors.Accent,
    onPrimary = DeckColors.OnAccent,
    secondary = DeckColors.SurfaceElevated,
    onSecondary = DeckColors.Foreground,
    background = DeckColors.Background,
    onBackground = DeckColors.Foreground,
    surface = DeckColors.Surface,
    onSurface = DeckColors.Foreground,
    surfaceVariant = DeckColors.SurfaceElevated,
    onSurfaceVariant = DeckColors.Muted,
    outline = DeckColors.Border,
    outlineVariant = DeckColors.BorderStrong,
    error = DeckColors.Error,
    onError = DeckColors.OnAccent
)

private val DeckTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun DeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DeckColorScheme,
        typography = DeckTypography,
        content = content
    )
}
