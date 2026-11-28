package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Blue & Red Crisp Productivity Palette — Light
val LightBackground = Color(0xFFF3F6FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EEF9)
val LightSurfaceContainerHigh = Color(0xFFDEE7F7)
val LightOnBackground = Color(0xFF0F172A)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFCBD5E1)
val LightOutlineVariant = Color(0xFFE2E8F0)

val BluePrimary = Color(0xFF1D4ED8)
val BlueOnPrimary = Color(0xFFFFFFFF)
val BlueContainer = Color(0xFFDBEAFE)
val BlueOnContainer = Color(0xFF1E3A8A)

val RedSecondary = Color(0xFFE11D48)
val RedOnSecondary = Color(0xFFFFFFFF)
val RedContainer = Color(0xFFFFE4E6)
val RedOnContainer = Color(0xFF881337)

val SkyTertiary = Color(0xFF0284C7)
val SkyOnTertiary = Color(0xFFFFFFFF)
val SkyContainer = Color(0xFFE0F2FE)
val SkyOnContainer = Color(0xFF0C4A6E)

// Blue & Red Deep Navy Palette — Dark
val DarkBackground = Color(0xFF0B1120)
val DarkSurface = Color(0xFF131C31)
val DarkSurfaceVariant = Color(0xFF1E293B)
val DarkSurfaceContainerHigh = Color(0xFF283548)
val DarkOnBackground = Color(0xFFF1F5F9)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF334155)
val DarkOutlineVariant = Color(0xFF1E293B)

val BluePrimaryDark = Color(0xFF60A5FA)
val BlueOnPrimaryDark = Color(0xFF0B1D4A)
val BlueContainerDark = Color(0xFF1E3A8A)
val BlueOnContainerDark = Color(0xFFDBEAFE)

val RedSecondaryDark = Color(0xFFFB7185)
val RedOnSecondaryDark = Color(0xFF4C0519)
val RedContainerDark = Color(0xFF881337)
val RedOnContainerDark = Color(0xFFFFE4E6)

val SkyTertiaryDark = Color(0xFF38BDF8)
val SkyOnTertiaryDark = Color(0xFF082F49)
val SkyContainerDark = Color(0xFF0C4A6E)
val SkyOnContainerDark = Color(0xFFE0F2FE)

// Curated Block & Activity Palette Swatches (hex strings)
val CuratedColorHexes = listOf(
    "#1D4ED8", // Royal Blue
    "#E11D48", // Crimson Red
    "#0284C7", // Sky Blue
    "#DC2626", // Bright Red
    "#2563EB", // Cobalt Blue
    "#059669", // Emerald Green
    "#F59E0B", // Amber Gold
    "#7C3AED", // Indigo Violet
    "#EC4899", // Rose Pink
    "#475569"  // Cool Slate
)

fun parseHexColor(hex: String, fallback: Color = BluePrimary): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val colorLong = when (cleaned.length) {
            6 -> ("FF$cleaned").toLong(16)
            8 -> cleaned.toLong(16)
            else -> return fallback
        }
        Color(colorLong)
    } catch (_: Exception) {
        fallback
    }
}
