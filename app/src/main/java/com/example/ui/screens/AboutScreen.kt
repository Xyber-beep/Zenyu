package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.ZenyuCard
import com.example.ui.components.ZenyuGroupedCard
import com.example.ui.components.ZenyuHairlineDivider
import com.example.ui.components.ZenyuIcon
import com.example.ui.components.ZenyuSectionHeader
import com.example.ui.components.ZenyuTonalBox
import com.example.viewmodel.ZenyuViewModel

@Composable
fun AboutScreen(
    viewModel: ZenyuViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("about_screen"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Minimal iOS-inspired Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("about_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "About ZENYU",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // Hero Brand & Author Credit Card
        ZenyuCard(
            shape = MaterialTheme.shapes.extraLarge,
            elevation = 1.dp,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZenyuIcon(size = 78.dp)

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "ZENYU",
                    style = MaterialTheme.typography.displayLarge.copy(
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "静宇",
                    style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 6.sp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.6.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                ZenyuTonalBox(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Designed & Created by",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                        Text(
                            text = "Farrel Agallant",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // Application Profile (iOS grouped list)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Application Profile")

            ZenyuGroupedCard {
                AboutInfoRow("Application Name", "ZENYU (静宇)")
                ZenyuHairlineDivider(indentStart = 16.dp)
                AboutInfoRow("Category", "Camera & Video Stabilization")
                ZenyuHairlineDivider(indentStart = 16.dp)
                AboutInfoRow("Author / Creator", "Farrel Agallant")
                ZenyuHairlineDivider(indentStart = 16.dp)
                AboutInfoRow("Tagline", "PRECISION IN EVERY FRAME")
                ZenyuHairlineDivider(indentStart = 16.dp)
                AboutInfoRow("Version", BuildConfig.VERSION_NAME)
            }
        }

        // Architecture & Engine Notes
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Engine & Architecture")

            ZenyuCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Horizon Lock 360° & Dynamic Crop Engine",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "• Sensor Fusion: Android SensorManager fuses Gyroscope, Accelerometer, and Rotation Vector via a Mahony AHRS quaternion estimator with timestamp interpolation.\n" +
                            "• Dynamic Crop Engine: Computes exact rotated bounding boxes from active camera frame dimensions, enforces smooth zoom transitions, and gracefully attenuates tilt when margin limits are reached so black borders never appear.\n" +
                            "• GPU Pipeline: CameraX SurfaceProcessor routes live camera frames through OpenGL ES 2.0 (EGL14) directly to both Preview and VideoCapture Recorder surfaces.\n" +
                            "• Active Sensors: Gyro=${telemetry.capabilities.hasGyroscope}, Accel=${telemetry.capabilities.hasAccelerometer}, RotVec=${telemetry.capabilities.hasRotationVector}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Application Footer
        Text(
            text = stringResource(R.string.author_credit_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
