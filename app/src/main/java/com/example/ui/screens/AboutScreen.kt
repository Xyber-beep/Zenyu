package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayInsetBox
import com.example.ui.components.ClaySurface
import com.example.ui.components.ZenyuIcon
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuDeepOlive
import com.example.ui.theme.ZenyuPrimary
import com.example.ui.theme.ZenyuSecondaryText
import com.example.ui.theme.ZenyuText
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
            .background(ZenyuBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("about_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClayButton(
                onClick = onBack,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(10.dp),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("about_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ZenyuDeepOlive,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "About ZENYU",
                style = MaterialTheme.typography.headlineMedium,
                color = ZenyuText,
            )
        }

        // Hero Brand & Premium Author Credit Card
        ClaySurface(
            cornerRadius = 30.dp,
            elevation = 10.dp,
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZenyuIcon(size = 84.dp)

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "ZENYU",
                    style = MaterialTheme.typography.displayLarge.copy(
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = ZenyuText,
                )
                Text(
                    text = "静宇",
                    style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 6.sp),
                    color = ZenyuPrimary,
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.6.sp),
                    color = ZenyuDeepOlive,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(6.dp))

                ClayInsetBox(
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "ZENYU",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                            ),
                            color = ZenyuText,
                        )
                        Text(
                            text = "Designed & Created by",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZenyuSecondaryText,
                        )
                        Text(
                            text = "Farrel Agallant",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = ZenyuDeepOlive,
                        )
                    }
                }
            }
        }

        // Application Metadata
        ClaySurface(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Application Profile",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )
                AboutInfoRow("Application Name", "ZENYU (静宇)")
                AboutInfoRow("Application Category", "Camera & Video Stabilization")
                AboutInfoRow("Author / Creator", "Farrel Agallant")
                AboutInfoRow("Tagline", "PRECISION IN EVERY FRAME")
                AboutInfoRow("Version", BuildConfig.VERSION_NAME)
            }
        }

        // Architecture & Compatibility Notes
        ClaySurface(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Horizon Lock 360° Architecture & Notes",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )
                Text(
                    text = "• Sensor Fusion: Android SensorManager fuses Gyroscope, Accelerometer, and Rotation Vector via a Mahony AHRS quaternion estimator with timestamp interpolation.\n" +
                        "• GPU Pipeline: CameraX SurfaceProcessor routes live camera frames through OpenGL ES 2.0 (EGL14) directly to both Preview and VideoCapture Recorder surfaces.\n" +
                        "• Hardware Compatibility: Full 360° Horizon Lock requires a hardware gyroscope. Devices with accelerometer-only hardware gracefully fall back to limited tilt estimation.\n" +
                        "• Active Sensors: Gyro=${telemetry.capabilities.hasGyroscope}, Accel=${telemetry.capabilities.hasAccelerometer}, RotVec=${telemetry.capabilities.hasRotationVector}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZenyuSecondaryText,
                )
            }
        }

        // Application Footer
        Text(
            text = stringResource(R.string.author_credit_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = ZenyuSecondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    ClayInsetBox(
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = ZenyuSecondaryText)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = value, style = MaterialTheme.typography.labelLarge, color = ZenyuText)
        }
    }
}
