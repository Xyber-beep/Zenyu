package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.ClaySurface
import com.example.ui.components.ZenyuIcon
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuDeepOlive
import com.example.ui.theme.ZenyuPrimary
import com.example.ui.theme.ZenyuSecondaryText
import com.example.ui.theme.ZenyuText
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
        delay(1350L)
        onFinished()
    }

    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "splash_scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "splash_alpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .safeDrawingPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            )
            .padding(24.dp)
            .testTag("splash_screen"),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .scale(scale)
                .alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ClaySurface(
                cornerRadius = 36.dp,
                elevation = 12.dp,
                contentPadding = PaddingValues(18.dp),
            ) {
                ZenyuIcon(size = 96.dp)
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "ZENYU",
                style = MaterialTheme.typography.displayLarge.copy(
                    letterSpacing = 6.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = ZenyuText,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.app_chinese_name),
                style = MaterialTheme.typography.titleLarge.copy(
                    letterSpacing = 8.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = ZenyuPrimary,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = ZenyuDeepOlive,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp)
                .alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.author_credit_splash),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                ),
                color = ZenyuSecondaryText,
            )
        }
    }
}
