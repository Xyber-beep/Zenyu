package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode

private val ZenyuLightColorScheme = lightColorScheme(
    primary = ZenyuAccentGreen,
    onPrimary = Color.White,
    primaryContainer = ZenyuSubtleGreenSurface,
    onPrimaryContainer = ZenyuDeepGreen,
    secondary = ZenyuDeepGreen,
    onSecondary = Color.White,
    secondaryContainer = ZenyuSurfaceMuted,
    onSecondaryContainer = ZenyuPrimaryText,
    tertiary = ZenyuWarning,
    onTertiary = Color.White,
    tertiaryContainer = ZenyuWarningContainer,
    onTertiaryContainer = ZenyuOnWarningContainer,
    background = ZenyuBackground,
    onBackground = ZenyuPrimaryText,
    surface = ZenyuSurface,
    onSurface = ZenyuPrimaryText,
    surfaceVariant = ZenyuSurfaceMuted,
    onSurfaceVariant = ZenyuSecondaryText,
    surfaceContainerLowest = ZenyuSurface,
    surfaceContainerLow = ZenyuBackground,
    surfaceContainer = ZenyuSurfaceMuted,
    surfaceContainerHigh = ZenyuDivider,
    surfaceContainerHighest = ZenyuDivider,
    outline = ZenyuDivider,
    outlineVariant = ZenyuDivider,
    error = ZenyuError,
    onError = Color.White,
    errorContainer = ZenyuErrorContainer,
    onErrorContainer = ZenyuError,
)

private val ZenyuDarkColorScheme = darkColorScheme(
    primary = ZenyuAccentGreen,
    onPrimary = Color.White,
    primaryContainer = ZenyuDarkGreenSurface,
    onPrimaryContainer = ZenyuDarkGreenText,
    secondary = ZenyuDarkGreenText,
    onSecondary = ZenyuDarkBackground,
    secondaryContainer = ZenyuDarkSurfaceElevated,
    onSecondaryContainer = ZenyuDarkText,
    tertiary = ZenyuWarning,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3B2809),
    onTertiaryContainer = Color(0xFFFFDFAA),
    background = ZenyuDarkBackground,
    onBackground = ZenyuDarkText,
    surface = ZenyuDarkSurface,
    onSurface = ZenyuDarkText,
    surfaceVariant = ZenyuDarkSurfaceElevated,
    onSurfaceVariant = ZenyuDarkSecondaryText,
    surfaceContainerLowest = ZenyuDarkBackground,
    surfaceContainerLow = ZenyuDarkSurface,
    surfaceContainer = ZenyuDarkSurfaceElevated,
    surfaceContainerHigh = ZenyuDarkDivider,
    surfaceContainerHighest = ZenyuDarkDivider,
    outline = ZenyuDarkDivider,
    outlineVariant = ZenyuDarkDivider,
    error = Color(0xFFEF6B63),
    onError = ZenyuDarkBackground,
    errorContainer = Color(0xFF421916),
    onErrorContainer = Color(0xFFFAD2CF),
)

val ZenyuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun ZenyuTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (useDark) ZenyuDarkColorScheme else ZenyuLightColorScheme,
        typography = ZenyuTypography,
        shapes = ZenyuShapes,
        content = content,
    )
}
