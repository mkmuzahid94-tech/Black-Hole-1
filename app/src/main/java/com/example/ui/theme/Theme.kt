package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

@Immutable
data class BlackHoleExtendedColors(
    val obsidianCanvas: Color,
    val deepGraphite: Color,
    val elevatedSurface: Color,
    val subtleBorder: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val isDark: Boolean
)

val LocalBlackHoleColors = staticCompositionLocalOf {
    BlackHoleExtendedColors(
        obsidianCanvas = ObsidianBlack,
        deepGraphite = DeepGraphite,
        elevatedSurface = ElevatedSurface,
        subtleBorder = SubtleBorderDark,
        glassFill = GlassFillDark,
        glassBorder = GlassBorderDark,
        success = SuccessGreen,
        warning = WarningAmber,
        error = ErrorCoral,
        isDark = true
    )
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MyBlackHoleTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentOption: AccentOption = AccentOption.ORBITAL_BLUE,
    animationsEnabled: Boolean = true,
    languageCode: String = "en",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val targetAccent = accentOption.color
    val animDuration = if (animationsEnabled) 260 else 0

    val animatedBg = animateColorAsState(
        targetValue = if (useDark) ObsidianBlack else MineralWhite,
        animationSpec = tween(animDuration),
        label = "bg"
    ).value
    val animatedSurface = animateColorAsState(
        targetValue = if (useDark) SurfaceObsidian else SurfaceLight,
        animationSpec = tween(animDuration),
        label = "surface"
    ).value
    val animatedSurfaceVariant = animateColorAsState(
        targetValue = if (useDark) DeepGraphite else CloudSlate,
        animationSpec = tween(animDuration),
        label = "surfaceVar"
    ).value
    val animatedAccent = animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(animDuration),
        label = "accent"
    ).value

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = animatedAccent,
            onPrimary = ObsidianBlack,
            primaryContainer = animatedAccent.copy(alpha = 0.16f),
            onPrimaryContainer = PrimaryTextDark,
            secondary = SecondaryTextDark,
            onSecondary = ObsidianBlack,
            secondaryContainer = ElevatedSurface,
            onSecondaryContainer = PrimaryTextDark,
            tertiary = SuccessGreen,
            background = animatedBg,
            onBackground = PrimaryTextDark,
            surface = animatedSurface,
            onSurface = PrimaryTextDark,
            surfaceVariant = animatedSurfaceVariant,
            onSurfaceVariant = SecondaryTextDark,
            outline = SubtleBorderDark,
            outlineVariant = SubtleBorderDark.copy(alpha = 0.5f),
            error = ErrorCoral,
            onError = ObsidianBlack
        )
    } else {
        lightColorScheme(
            primary = animatedAccent,
            onPrimary = Color.White,
            primaryContainer = animatedAccent.copy(alpha = 0.14f),
            onPrimaryContainer = PrimaryTextLight,
            secondary = SecondaryTextLight,
            onSecondary = Color.White,
            secondaryContainer = ElevatedSurfaceLight,
            onSecondaryContainer = PrimaryTextLight,
            tertiary = SuccessGreen,
            background = animatedBg,
            onBackground = PrimaryTextLight,
            surface = animatedSurface,
            onSurface = PrimaryTextLight,
            surfaceVariant = animatedSurfaceVariant,
            onSurfaceVariant = SecondaryTextLight,
            outline = SubtleBorderLight,
            outlineVariant = SubtleBorderLight.copy(alpha = 0.6f),
            error = ErrorCoral,
            onError = Color.White
        )
    }

    val extended = BlackHoleExtendedColors(
        obsidianCanvas = animatedBg,
        deepGraphite = animatedSurfaceVariant,
        elevatedSurface = if (useDark) ElevatedSurface else ElevatedSurfaceLight,
        subtleBorder = if (useDark) SubtleBorderDark else SubtleBorderLight,
        glassFill = if (useDark) GlassFillDark else GlassFillLight,
        glassBorder = if (useDark) animatedAccent.copy(alpha = 0.22f) else animatedAccent.copy(alpha = 0.25f),
        success = SuccessGreen,
        warning = WarningAmber,
        error = ErrorCoral,
        isDark = useDark
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let {
                it.statusBarColor = Color.Transparent.toArgb()
                it.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(it, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    val strings = if (languageCode == "bn") BengaliStrings else EnglishStrings

    CompositionLocalProvider(
        LocalBlackHoleColors provides extended,
        LocalStrings provides strings,
        LocalAnimationsEnabled provides animationsEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

val LocalAnimationsEnabled = staticCompositionLocalOf { true }
