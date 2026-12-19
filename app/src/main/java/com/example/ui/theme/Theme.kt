package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class RahaSemanticColors(
    val connected: Color,
    val connecting: Color,
    val danger: Color,
    val upload: Color,
    val cardBorder: Color,
    val isDark: Boolean
)

val LocalRahaColors = staticCompositionLocalOf {
    RahaSemanticColors(
        connected = EmeraldConnected,
        connecting = AmberConnecting,
        danger = CoralError,
        upload = VioletUpload,
        cardBorder = ObsidianBorder,
        isDark = true
    )
}

private val RahaDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = Color(0xFF0E3A4A),
    onPrimaryContainer = CyanPrimary,
    secondary = EmeraldConnected,
    onSecondary = ObsidianBg,
    secondaryContainer = Color(0xFF093829),
    onSecondaryContainer = EmeraldConnected,
    tertiary = AmberConnecting,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1A273B),
    error = CoralError,
    onError = Color.White
)

private val RahaLightColorScheme = lightColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF155E75),
    secondary = EmeraldConnectedDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = AmberConnectingDark,
    onTertiary = Color.White,
    background = PorcelainBg,
    onBackground = PorcelainTextPrimary,
    surface = PorcelainSurface,
    onSurface = PorcelainTextPrimary,
    surfaceVariant = PorcelainSurfaceHigh,
    onSurfaceVariant = PorcelainTextSecondary,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = PorcelainSurface,
    surfaceContainer = PorcelainSurfaceHigh,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = PorcelainBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = CoralErrorDark,
    onError = Color.White
)

private val RahaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RahaVpnTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RahaDarkColorScheme else RahaLightColorScheme
    val semanticColors = if (darkTheme) {
        RahaSemanticColors(
            connected = EmeraldConnected,
            connecting = AmberConnecting,
            danger = CoralError,
            upload = VioletUpload,
            cardBorder = ObsidianBorder,
            isDark = true
        )
    } else {
        RahaSemanticColors(
            connected = EmeraldConnectedDark,
            connecting = AmberConnectingDark,
            danger = CoralErrorDark,
            upload = Color(0xFF7C3AED),
            cardBorder = PorcelainBorder,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalRahaColors provides semanticColors,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RahaTypography,
            shapes = RahaShapes,
            content = content
        )
    }
}
