package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Warm Architectural Swiss Productivity Palette — Light
val LightBackground = Color(0xFFF7F5F0)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECE8DF)
val LightSurfaceContainerHigh = Color(0xFFE5E0D5)
val LightOnBackground = Color(0xFF18181B)
val LightOnSurface = Color(0xFF18181B)
val LightOnSurfaceVariant = Color(0xFF57534E)
val LightOutline = Color(0xFFD6D1C7)
val LightOutlineVariant = Color(0xFFE7E2D8)

val TerracottaPrimary = Color(0xFFD94E28)
val TerracottaOnPrimary = Color(0xFFFFFFFF)
val TerracottaContainer = Color(0xFFFFE5DC)
val TerracottaOnContainer = Color(0xFF5C1907)

val ForestTealSecondary = Color(0xFF0F766E)
val ForestTealOnSecondary = Color(0xFFFFFFFF)
val ForestTealContainer = Color(0xFFCCFBF1)
val ForestTealOnContainer = Color(0xFF064E3B)

val OchreTertiary = Color(0xFFD97706)
val OchreOnTertiary = Color(0xFFFFFFFF)
val OchreContainer = Color(0xFFFEF3C7)
val OchreOnContainer = Color(0xFF78350F)

// Warm Obsidian Palette — Dark
val DarkBackground = Color(0xFF111214)
val DarkSurface = Color(0xFF1A1C20)
val DarkSurfaceVariant = Color(0xFF25282F)
val DarkSurfaceContainerHigh = Color(0xFF2E323B)
val DarkOnBackground = Color(0xFFF4F2ED)
val DarkOnSurface = Color(0xFFF4F2ED)
val DarkOnSurfaceVariant = Color(0xFFA8A29E)
val DarkOutline = Color(0xFF3F4451)
val DarkOutlineVariant = Color(0xFF2B2E36)

val CoralPrimaryDark = Color(0xFFF26B44)
val CoralOnPrimaryDark = Color(0xFF240901)
val CoralContainerDark = Color(0xFF5A2010)
val CoralOnContainerDark = Color(0xFFFFDBD0)

val MintSecondaryDark = Color(0xFF2DD4BF)
val MintOnSecondaryDark = Color(0xFF022C22)
val MintContainerDark = Color(0xFF134E4A)
val MintOnContainerDark = Color(0xFFCCFBF1)

val AmberTertiaryDark = Color(0xFFFBBF24)
val AmberOnTertiaryDark = Color(0xFF2E1500)
val AmberContainerDark = Color(0xFF5C3A06)
val AmberOnContainerDark = Color(0xFFFEF3C7)

// Curated Block & Tag Palette Swatches (hex strings)
val CuratedColorHexes = listOf(
    "#D94E28", // Terracotta
    "#0F766E", // Deep Teal
    "#2563EB", // Cobalt Blue
    "#D97706", // Ochre Amber
    "#7C3AED", // Royal Violet
    "#059669", // Emerald
    "#DB2777", // Berry Rose
    "#475569", // Architectural Slate
    "#0284C7", // Cerulean
    "#CA8A04", // Mustard Gold
)

fun parseHexColor(hex: String, fallback: Color = TerracottaPrimary): Color {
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
