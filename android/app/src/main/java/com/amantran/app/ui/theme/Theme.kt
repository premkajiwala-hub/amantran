package com.amantran.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Maroon = Color(0xFF8B1E2D)
private val MaroonDark = Color(0xFF5E0F1B)
private val Gold = Color(0xFFC8902E)
private val Cream = Color(0xFFFFF8F0)

private val Light = lightColorScheme(
    primary = Maroon,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDADC),
    onPrimaryContainer = MaroonDark,
    secondary = Gold,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6BF),
    onSecondaryContainer = Color(0xFF4A3000),
    tertiary = Color(0xFF2E6B4F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC9F0DA),
    onTertiaryContainer = Color(0xFF0B3D27),
    background = Cream,
    onBackground = Color(0xFF2A2118),
    surface = Cream,
    onSurface = Color(0xFF2A2118),
    surfaceVariant = Color(0xFFF3E6DA),
    onSurfaceVariant = Color(0xFF5A4A3E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF2E6),
    surfaceContainer = Color(0xFFFBEBDD),
    surfaceContainerHigh = Color(0xFFF6E4D4),
    surfaceContainerHighest = Color(0xFFF0DDCB),
    outline = Color(0xFF8E7B6C),
    outlineVariant = Color(0xFFE0CDBE),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB3B8),
    onPrimary = Color(0xFF5E0F1B),
    primaryContainer = Color(0xFF7A1626),
    onPrimaryContainer = Color(0xFFFFDADC),
    secondary = Color(0xFFF0C177),
    onSecondary = Color(0xFF452B00),
    secondaryContainer = Color(0xFF5E4100),
    onSecondaryContainer = Color(0xFFFFE6BF),
    tertiary = Color(0xFF9DD5B9),
    onTertiary = Color(0xFF0B3D27),
    tertiaryContainer = Color(0xFF1F5139),
    onTertiaryContainer = Color(0xFFC9F0DA),
    background = Color(0xFF1C1612),
    onBackground = Color(0xFFF0E0D3),
    surface = Color(0xFF1C1612),
    onSurface = Color(0xFFF0E0D3),
    surfaceVariant = Color(0xFF4A3E35),
    onSurfaceVariant = Color(0xFFD8C4B5),
    surfaceContainerLowest = Color(0xFF15100D),
    surfaceContainerLow = Color(0xFF241D18),
    surfaceContainer = Color(0xFF29211C),
    surfaceContainerHigh = Color(0xFF332B25),
    surfaceContainerHighest = Color(0xFF3E3530),
    outline = Color(0xFFA08D7F),
    outlineVariant = Color(0xFF4A3E35),
)

@Composable
fun AmantranTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
