package com.pocketai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Teal = Color(0xFF4FD1C5)
val Violet = Color(0xFF9F7AEA)
val Good = Color(0xFF48BB78)
val Warn = Color(0xFFECC94B)
val Bad = Color(0xFFF56565)
val Muted = Color(0xFF8B949E)

private val colors = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF12403C),
    onPrimaryContainer = Color(0xFFB2F5EA),
    secondary = Violet,
    onSecondary = Color(0xFF1A0B3B),
    secondaryContainer = Color(0xFF2E2350),
    onSecondaryContainer = Color(0xFFE9D8FD),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF0D1117),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1C232C),
    onSurfaceVariant = Color(0xFFADBAC7),
    surfaceContainer = Color(0xFF161B22),
    surfaceContainerHigh = Color(0xFF1C232C),
    surfaceContainerHighest = Color(0xFF242C36),
    surfaceContainerLow = Color(0xFF12171E),
    outline = Color(0xFF30363D),
    outlineVariant = Color(0xFF21262D),
    error = Bad,
)

@Composable
fun PocketTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
