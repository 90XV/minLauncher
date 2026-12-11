package com.minlauncher.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.minlauncher.app.model.ThemeMode

@Immutable
data class MinPalette(
    val background: Color,
    val surface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val divider: Color,
    val isDark: Boolean
)

val OledDarkPalette = MinPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF111113),
    primaryText = Color(0xFFFFFFFF),
    secondaryText = Color(0xFFB3B3B8),
    mutedText = Color(0xFF6E6E73),
    divider = Color(0xFF242426),
    isDark = true
)

val EinkLightPalette = MinPalette(
    background = Color(0xFFF4F3EE),
    surface = Color(0xFFE9E7E0),
    primaryText = Color(0xFF111111),
    secondaryText = Color(0xFF474641),
    mutedText = Color(0xFF7A7872),
    divider = Color(0xFFD0CCC2),
    isDark = false
)

val LocalMinPalette = staticCompositionLocalOf { OledDarkPalette }

private val MinTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.2.sp
    )
)

@Composable
fun MinLauncherTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK_OLED -> true
        ThemeMode.LIGHT_EINK -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val palette = if (useDark) OledDarkPalette else EinkLightPalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.primaryText,
            onPrimary = palette.background,
            background = palette.background,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.primaryText,
            onPrimary = palette.background,
            background = palette.background,
            onBackground = palette.primaryText,
            surface = palette.surface,
            onSurface = palette.primaryText,
            surfaceVariant = palette.surface,
            onSurfaceVariant = palette.secondaryText,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(LocalMinPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MinTypography,
            content = content
        )
    }
}
