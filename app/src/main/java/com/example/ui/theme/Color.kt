package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Primary Obsidian Dark Palette (Exact spec)
val ObsidianBlack = Color(0xFF090B0F)
val DeepGraphite = Color(0xFF11151B)
val SurfaceObsidian = Color(0xFF181E26)
val ElevatedSurface = Color(0xFF202833)
val PrimaryTextDark = Color(0xFFF4F6FA)
val SecondaryTextDark = Color(0xFF929BA9)
val SubtleBorderDark = Color(0xFF283240)
val GlassFillDark = Color(0xB8181E26)
val GlassBorderDark = Color(0x4069A9FF)

// Light Mode Companion Palette (Crisp Minimal Mineral Light)
val MineralWhite = Color(0xFFF6F8FB)
val CloudSlate = Color(0xFFEDF1F7)
val SurfaceLight = Color(0xFFFFFFFF)
val ElevatedSurfaceLight = Color(0xFFE4EAF2)
val PrimaryTextLight = Color(0xFF0E131B)
val SecondaryTextLight = Color(0xFF566171)
val SubtleBorderLight = Color(0xFFD0D8E4)
val GlassFillLight = Color(0xCCFFFFFF)
val GlassBorderLight = Color(0x331E63CC)

// Semantic & Accent Palette
val AccentBlue = Color(0xFF69A9FF)
val AccentCyan = Color(0xFF56D4E8)
val AccentViolet = Color(0xFF9E8CFF)
val AccentEmerald = Color(0xFF42C99A)

val SuccessGreen = Color(0xFF42C99A)
val WarningAmber = Color(0xFFE8B66A)
val ErrorCoral = Color(0xFFE87979)

// Folder custom accent swatches
val FolderColorSwatches = listOf(
    0xFF69A9FFL, // Electric Blue
    0xFF42C99AL, // Nebula Emerald
    0xFFE8B66AL, // Solar Amber
    0xFF9E8CFFL, // Pulsar Violet
    0xFF56D4E8L, // Ion Cyan
    0xFFE87979L, // Red Giant Coral
    0xFF929BA9L  // Graphite Silver
)

enum class AccentOption(val key: String, val label: String, val color: Color) {
    ORBITAL_BLUE("blue", "Orbital Blue", AccentBlue),
    NEBULA_EMERALD("emerald", "Nebula Emerald", AccentEmerald),
    ION_CYAN("cyan", "Ion Cyan", AccentCyan),
    PULSAR_VIOLET("violet", "Pulsar Violet", AccentViolet);

    companion object {
        fun fromKey(key: String): AccentOption =
            entries.firstOrNull { it.key == key } ?: ORBITAL_BLUE
    }
}
