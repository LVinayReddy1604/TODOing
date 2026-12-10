package com.aitestdevelop.todong.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF0D0B14)
val Ink2 = Color(0xFF17131F)
val Ink3 = Color(0xFF221C2E)
val Ink4 = Color(0xFF2E2640)

val NeonPurple = Color(0xFFB388FF)
val HotPink = Color(0xFFFF4FD8)
val Lime = Color(0xFFC6FF3D)
val Cyan = Color(0xFF4DF3FF)
val Sunset = Color(0xFFFF8A3D)

val TextHi = Color(0xFFF5F2FF)
val TextLo = Color(0xFFA79FBF)

val VibeGradient = Brush.linearGradient(listOf(NeonPurple, HotPink))
val VibeGradientWide = Brush.horizontalGradient(listOf(NeonPurple, HotPink, Sunset))
val LimeGradient = Brush.horizontalGradient(listOf(Lime, Cyan))

/** Chart / category colors. */
val CategoryPalette = listOf(NeonPurple, HotPink, Lime, Cyan, Sunset, Color(0xFFFFD84D), Color(0xFF7CFFB2), Color(0xFFFF6B6B))
