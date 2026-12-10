package com.aitestdevelop.todong.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VibeScheme = darkColorScheme(
    primary = NeonPurple,
    onPrimary = Ink,
    primaryContainer = Ink4,
    onPrimaryContainer = TextHi,
    secondary = HotPink,
    onSecondary = Ink,
    tertiary = Lime,
    onTertiary = Ink,
    background = Ink,
    onBackground = TextHi,
    surface = Ink,
    onSurface = TextHi,
    surfaceVariant = Ink3,
    onSurfaceVariant = TextLo,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Ink2,
    surfaceContainer = Ink2,
    surfaceContainerHigh = Ink3,
    surfaceContainerHighest = Ink4,
    outline = Ink4,
    outlineVariant = Ink3,
)

private val VibeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Dark-first neon theme. */
@Composable
fun TODOingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VibeScheme,
        typography = Typography,
        shapes = VibeShapes,
        content = content,
    )
}
