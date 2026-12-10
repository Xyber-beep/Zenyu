package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuHighlightLight
import com.example.ui.theme.ZenyuShadowDark
import com.example.ui.theme.ZenyuShadowSoft
import com.example.ui.theme.ZenyuSurface
import com.example.ui.theme.ZenyuSurfaceElevated
import com.example.ui.theme.ZenyuSurfaceInset

@Composable
fun ClaySurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    surfaceColor: Color = ZenyuSurface,
    elevation: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = ZenyuShadowSoft,
                spotColor = ZenyuShadowDark,
            )
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        surfaceColor.copy(alpha = 0.98f),
                        surfaceColor,
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ZenyuHighlightLight,
                        ZenyuSurfaceInset.copy(alpha = 0.55f),
                    ),
                    start = Offset.Zero,
                    end = Offset(400f, 400f),
                ),
                shape = shape,
            )
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun ClayInsetBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ZenyuSurfaceInset.copy(alpha = 0.85f),
                        ZenyuBackground,
                        ZenyuSurfaceElevated.copy(alpha = 0.55f),
                    )
                )
            )
            .drawBehind {
                drawRoundRect(
                    color = ZenyuShadowDark.copy(alpha = 0.14f),
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun ClayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp = 20.dp,
    containerColor: Color = ZenyuSurface,
    shape: Shape = RoundedCornerShape(cornerRadius),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "clay_button_scale",
    )

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (isPressed || !enabled) 2.dp else 7.dp,
                shape = shape,
                ambientColor = ZenyuShadowSoft,
                spotColor = ZenyuShadowDark,
            )
            .clip(shape)
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.5f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        ZenyuHighlightLight.copy(alpha = if (enabled) 0.85f else 0.3f),
                        ZenyuShadowDark.copy(alpha = 0.10f),
                    )
                ),
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
