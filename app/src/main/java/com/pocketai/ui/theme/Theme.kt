package com.pocketai.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// OLED palette: true black, near-black cards, one blue accent.
val Accent = Color(0xFF1E7BF2)
val AccentSoft = Color(0xFF5EA2FF)
val Card = Color(0xFF151515)
val CardHigh = Color(0xFF1F1F1F)
val Good = Color(0xFF34C759)
val Warn = Color(0xFFF4D03F)
val WarnBg = Color(0xFF2E2A12)
val Bad = Color(0xFFFF5A52)
val Muted = Color(0xFF9AA0A6)
val Violet = Color(0xFF8E7CFF)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E2A52),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = AccentSoft,
    onSecondary = Color.Black,
    secondaryContainer = CardHigh,
    onSecondaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = CardHigh,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Card,
    surfaceContainerHigh = CardHigh,
    surfaceContainerHighest = Color(0xFF2A2A2A),
    outline = Color(0xFF333333),
    outlineVariant = Color(0xFF222222),
    error = Bad,
)

/** Screens draw on a plain Box (no Surface), so set the default text/icon colour to white here. */
@Composable
fun PocketTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors) {
    CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
}
