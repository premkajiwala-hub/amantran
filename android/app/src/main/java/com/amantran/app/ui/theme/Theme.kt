package com.amantran.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Amantran's light, Apple-style palette: grey grouped background, white cards, one rose accent. */
object Palette {
    val Rose = Color(0xFFD92D66)
    val RoseDeep = Color(0xFFC21F58)
    val RoseTint = Color(0xFFFDE7EF)
    val Ink = Color(0xFF1D1D1F)
    val Secondary = Color(0xFF6E6E73)
    val Grouped = Color(0xFFF2F2F7)
    val Card = Color(0xFFFFFFFF)
    val Separator = Color(0xFFE5E5EA)
    val Fill = Color(0xFFEFEFF4)
    val Green = Color(0xFF1F9D55)
    val GreenTint = Color(0xFFE6F6EC)
    val Amber = Color(0xFFC88A00)
    val AmberTint = Color(0xFFFFF4D6)
    val Blue = Color(0xFF0A84FF)
    val BlueTint = Color(0xFFE8F2FF)
}

private val Light = lightColorScheme(
    primary = Palette.Rose,
    onPrimary = Color.White,
    primaryContainer = Palette.RoseTint,
    onPrimaryContainer = Palette.RoseDeep,
    secondary = Palette.Amber,
    onSecondary = Color.White,
    secondaryContainer = Palette.AmberTint,
    onSecondaryContainer = Color(0xFF5C4000),
    tertiary = Palette.Green,
    onTertiary = Color.White,
    tertiaryContainer = Palette.GreenTint,
    onTertiaryContainer = Color(0xFF0B4D28),
    background = Palette.Grouped,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.Fill,
    onSurfaceVariant = Palette.Secondary,
    surfaceContainerLowest = Palette.Card,
    surfaceContainerLow = Palette.Card,
    surfaceContainer = Palette.Card,
    surfaceContainerHigh = Palette.Fill,
    surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0xFFAEAEB2),
    outlineVariant = Palette.Separator,
    error = Color(0xFFD70015),
    errorContainer = Color(0xFFFFE5E7),
    onErrorContainer = Color(0xFF8A0010),
)

private val Type = Typography().run {
    copy(
        headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun AmantranTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Light,
        typography = Type,
        shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp)),
        content = content,
    )
}
