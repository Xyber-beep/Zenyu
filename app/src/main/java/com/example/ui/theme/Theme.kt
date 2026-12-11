package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val ZenyuLightColorScheme = lightColorScheme(
    primary = ZenyuPrimary,
    onPrimary = ZenyuOnPrimary,
    primaryContainer = ZenyuPrimaryContainer,
    onPrimaryContainer = ZenyuOnPrimaryContainer,
    secondary = ZenyuSecondary,
    onSecondary = ZenyuOnSecondary,
    secondaryContainer = ZenyuSecondaryContainer,
    onSecondaryContainer = ZenyuOnSecondaryContainer,
    tertiary = ZenyuTertiary,
    onTertiary = ZenyuOnTertiary,
    tertiaryContainer = ZenyuWarningContainer,
    onTertiaryContainer = ZenyuOnWarningContainer,
    background = ZenyuBackground,
    onBackground = ZenyuOnSurface,
    surface = ZenyuSurface,
    onSurface = ZenyuOnSurface,
    surfaceVariant = ZenyuSurfaceVariant,
    onSurfaceVariant = ZenyuOnSurfaceVariant,
    surfaceContainerLowest = ZenyuSurface,
    surfaceContainerLow = ZenyuSurfaceContainerLow,
    surfaceContainer = ZenyuSurfaceContainer,
    surfaceContainerHigh = ZenyuSurfaceContainerHigh,
    surfaceContainerHighest = ZenyuSurfaceVariant,
    outline = ZenyuOutline,
    outlineVariant = ZenyuOutlineVariant,
    error = ZenyuError,
    onError = Color.White,
    errorContainer = ZenyuErrorContainer,
    onErrorContainer = ZenyuOnErrorContainer,
)

val ZenyuShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ZenyuTheme(
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(LocalContext.current)
    } else {
        ZenyuLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ZenyuTypography,
        shapes = ZenyuShapes,
        content = content,
    )
}
