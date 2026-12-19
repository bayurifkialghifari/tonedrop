package com.karuhundeveloper.tonedrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class TonePalette(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentPressed: Color,
    val onAccent: Color,
    val trackOff: Color,
    val divider: Color,
    val warningBackground: Color,
    val warningText: Color,
    val success: Color,
)

// Warm paper base matching TeddyGuard, paired with a distinct industrial acoustic-teal accent.
val LightTonePalette = TonePalette(
    background = Color(0xFFFAF7F2),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFF1ECE4),
    text = Color(0xFF191410),
    muted = Color(0xFF746B62),
    accent = Color(0xFF0E7C7B),
    accentPressed = Color(0xFF0A6463),
    onAccent = Color(0xFFFFFFFF),
    trackOff = Color(0xFFE7E1D8),
    divider = Color(0x14000000),
    warningBackground = Color(0xFFFFF0DC),
    warningText = Color(0xFF8A4B00),
    success = Color(0xFF1F8A5B),
)

val DarkTonePalette = TonePalette(
    background = Color(0xFF0F0D0B),
    surface = Color(0xFF1B1713),
    surfaceMuted = Color(0xFF262019),
    text = Color(0xFFF6EFE7),
    muted = Color(0xFFA79C91),
    accent = Color(0xFF35B5AE),
    accentPressed = Color(0xFF289993),
    onAccent = Color(0xFF052221),
    trackOff = Color(0xFF322B24),
    divider = Color(0x1FFFFFFF),
    warningBackground = Color(0xFF2E2113),
    warningText = Color(0xFFFFC47A),
    success = Color(0xFF4CC490),
)

val LocalTonePalette = staticCompositionLocalOf { LightTonePalette }

object ToneTheme {
    val palette: TonePalette
        @Composable
        @ReadOnlyComposable
        get() = LocalTonePalette.current
}

val ToneTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun ToneDropTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkTonePalette else LightTonePalette

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.muted,
            outline = palette.muted,
            error = Color(0xFFE46A5E),
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.muted,
            outline = palette.muted,
            error = Color(0xFFC4443A),
        )
    }

    CompositionLocalProvider(LocalTonePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ToneTypography,
            content = content,
        )
    }
}
