package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val IconBgSage = Color(0xFF78866A)
private val IconCameraBody = Color(0xFFF2EEE6)
private val IconLensDeep = Color(0xFF454E3D)
private val IconLensMint = Color(0xFFB7C9A8)
private val IconApertureDark = Color(0xFF292821)
private val IconIndicatorAmber = Color(0xFFD6A35D)

/**
 * Pure vector implementation of the ZENYU 100x100 SVG Camera Icon.
 * Matches app/src/main/assets/zenyu_icon.svg geometry & colors identically.
 */
@Composable
fun ZenyuIcon(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    showBackground: Boolean = true,
) {
    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.minDimension / 100f
        fun s(v: Float) = v * scale

        if (showBackground) {
            drawRoundRect(
                color = IconBgSage,
                topLeft = Offset.Zero,
                size = Size(s(100f), s(100f)),
                cornerRadius = CornerRadius(s(22f), s(22f)),
            )
        }

        // Top viewfinder prism hump
        val prismPath = Path().apply {
            moveTo(s(35f), s(29f))
            lineTo(s(40f), s(21f))
            cubicTo(s(41.2f), s(19.3f), s(43f), s(18.5f), s(45f), s(18.5f))
            lineTo(s(55f), s(18.5f))
            cubicTo(s(57f), s(18.5f), s(58.8f), s(19.3f), s(60f), s(21f))
            lineTo(s(65f), s(29f))
            close()
        }
        drawPath(path = prismPath, color = IconCameraBody)

        // Minimalist rounded camera body
        drawRoundRect(
            color = IconCameraBody,
            topLeft = Offset(s(16f), s(29f)),
            size = Size(s(68f), s(46f)),
            cornerRadius = CornerRadius(s(13f), s(13f)),
        )

        // Small warm amber indicator
        drawCircle(
            color = IconIndicatorAmber,
            radius = s(3.2f),
            center = Offset(s(72f), s(39f)),
        )

        // Large circular camera lens
        drawCircle(
            color = IconLensDeep,
            radius = s(17.5f),
            center = Offset(s(50f), s(52f)),
        )

        // Concentric lens ring
        drawCircle(
            color = IconLensMint,
            radius = s(13f),
            center = Offset(s(50f), s(52f)),
            style = Stroke(width = s(1.8f)),
        )

        // Inner aperture circles
        drawCircle(
            color = IconApertureDark,
            radius = s(7.5f),
            center = Offset(s(50f), s(52f)),
        )
        drawCircle(
            color = IconLensDeep,
            radius = s(3.5f),
            center = Offset(s(50f), s(52f)),
        )

        // Horizontal line passing through the lens (Horizon Lock symbol)
        drawLine(
            color = IconLensMint,
            start = Offset(s(25f), s(52f)),
            end = Offset(s(75f), s(52f)),
            strokeWidth = s(2.2f),
            cap = StrokeCap.Round,
        )
    }
}
