package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZenyuLightColorScheme = lightColorScheme(
    primary = ZenyuPrimary,
    onPrimary = ZenyuWhite,
    primaryContainer = ZenyuMint,
    onPrimaryContainer = ZenyuDeepOlive,
    secondary = ZenyuDeepOlive,
    onSecondary = ZenyuWhite,
    secondaryContainer = ZenyuSurfaceInset,
    onSecondaryContainer = ZenyuText,
    tertiary = ZenyuAmber,
    onTertiary = ZenyuText,
    tertiaryContainer = ZenyuAmber.copy(alpha = 0.22f),
    onTertiaryContainer = ZenyuText,
    background = ZenyuBackground,
    onBackground = ZenyuText,
    surface = ZenyuSurface,
    onSurface = ZenyuText,
    surfaceVariant = ZenyuSurfaceInset,
    onSurfaceVariant = ZenyuSecondaryText,
    outline = ZenyuSecondaryText.copy(alpha = 0.35f),
    outlineVariant = ZenyuWhite.copy(alpha = 0.8f),
    error = ZenyuDanger,
    onError = ZenyuWhite,
)

val ZenyuShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun ZenyuTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ZenyuLightColorScheme,
        typography = ZenyuTypography,
        shapes = ZenyuShapes,
        content = content,
    )
}
