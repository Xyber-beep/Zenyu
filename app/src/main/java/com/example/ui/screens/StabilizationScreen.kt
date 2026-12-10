package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.sensor.StabilizationMode
import com.example.ui.components.ClayButton
import com.example.ui.components.ClayInsetBox
import com.example.ui.components.ClaySurface
import com.example.ui.components.ZenyuIcon
import com.example.ui.theme.ZenyuAmber
import com.example.ui.theme.ZenyuBackground
import com.example.ui.theme.ZenyuDanger
import com.example.ui.theme.ZenyuDeepOlive
import com.example.ui.theme.ZenyuMint
import com.example.ui.theme.ZenyuPrimary
import com.example.ui.theme.ZenyuSecondaryText
import com.example.ui.theme.ZenyuSurface
import com.example.ui.theme.ZenyuSurfaceInset
import com.example.ui.theme.ZenyuText
import com.example.ui.theme.ZenyuWhite
import com.example.viewmodel.ZenyuViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StabilizationScreen(
    viewModel: ZenyuViewModel,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val frameMetrics by viewModel.frameMetrics.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("stabilization_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZenyuIcon(size = 38.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Horizon Lock 360°",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ZenyuText,
                    )
                    Text(
                        text = telemetry.statusLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZenyuSecondaryText,
                    )
                }
            }

            Switch(
                checked = settings.stabilizationEnabled,
                onCheckedChange = { viewModel.setStabilizationEnabled(it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ZenyuWhite,
                    checkedTrackColor = ZenyuPrimary,
                    uncheckedThumbColor = ZenyuSecondaryText,
                    uncheckedTrackColor = ZenyuSurfaceInset,
                ),
                modifier = Modifier.testTag("stabilization_master_switch"),
            )
        }

        // Sensor Hardware Capability Notice (never fake 360 accuracy if gyro missing)
        if (!telemetry.capabilities.full360Accurate) {
            ClaySurface(
                surfaceColor = ZenyuAmber.copy(alpha = 0.22f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Sensor limitation notice",
                        tint = ZenyuText,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (telemetry.capabilities.hasAccelerometer) {
                            "Gyroscope unavailable on this device. Falling back to limited tilt estimation; full 360° AHRS lock requires hardware gyroscope."
                        } else {
                            "Motion sensors unavailable on this device. Horizon stabilization cannot track rotation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZenyuText,
                    )
                }
            }
        }

        // Live Horizon Attitude Visualizer + Telemetry Readouts
        ClaySurface(
            cornerRadius = 28.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = null,
                            tint = ZenyuPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Mahony AHRS Quaternion Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = ZenyuText,
                        )
                    }
                    Text(
                        text = "${telemetry.sampleRateHz} Hz",
                        style = MaterialTheme.typography.labelMedium,
                        color = ZenyuPrimary,
                    )
                }

                ClayInsetBox(
                    cornerRadius = 22.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val outerR = size.minDimension * 0.40f

                            // Outer degree ring
                            drawCircle(
                                color = ZenyuSecondaryText.copy(alpha = 0.25f),
                                radius = outerR,
                                center = Offset(cx, cy),
                                style = Stroke(width = 2.dp.toPx()),
                            )

                            // Fixed level reference line
                            drawLine(
                                color = ZenyuPrimary.copy(alpha = 0.5f),
                                start = Offset(cx - outerR - 14.dp.toPx(), cy),
                                end = Offset(cx + outerR + 14.dp.toPx(), cy),
                                strokeWidth = 1.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )

                            // Physical Device Silhouette rotating with actual roll
                            rotate(degrees = telemetry.rollDegrees, pivot = Offset(cx, cy)) {
                                val boxW = outerR * 0.92f
                                val boxH = outerR * 1.45f
                                drawRoundRect(
                                    color = ZenyuDeepOlive.copy(alpha = 0.22f),
                                    topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                                    size = Size(boxW, boxH),
                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                )
                                drawRoundRect(
                                    color = ZenyuDeepOlive,
                                    topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                                    size = Size(boxW, boxH),
                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                    style = Stroke(width = 2.5.dp.toPx()),
                                )
                            }

                            // Stabilized Output Frame (compensates device roll!)
                            val netAngle = if (settings.stabilizationEnabled) {
                                telemetry.unwrappedRollDegrees + telemetry.compensationDegrees
                            } else {
                                telemetry.unwrappedRollDegrees
                            }
                            rotate(degrees = netAngle, pivot = Offset(cx, cy)) {
                                val frameW = outerR * 0.72f
                                val frameH = outerR * 1.1f
                                drawRoundRect(
                                    color = if (settings.stabilizationEnabled) ZenyuMint else ZenyuAmber,
                                    topLeft = Offset(cx - frameW / 2f, cy - frameH / 2f),
                                    size = Size(frameW, frameH),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                                drawLine(
                                    color = ZenyuAmber,
                                    start = Offset(cx - frameW * 0.45f, cy),
                                    end = Offset(cx + frameW * 0.45f, cy),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }

                        // Corner telemetry labels
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        ) {
                            Text(
                                text = "DEVICE ROLL",
                                style = MaterialTheme.typography.labelSmall,
                                color = ZenyuSecondaryText,
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f°", telemetry.rollDegrees),
                                style = MaterialTheme.typography.titleLarge,
                                color = ZenyuText,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            Text(
                                text = "COMPENSATION",
                                style = MaterialTheme.typography.labelSmall,
                                color = ZenyuSecondaryText,
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f°", telemetry.compensationDegrees),
                                style = MaterialTheme.typography.titleLarge,
                                color = ZenyuPrimary,
                            )
                        }
                    }
                }

                // Telemetry Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TelemetryMiniChip(
                        label = "Pitch",
                        value = String.format(Locale.US, "%.1f°", telemetry.pitchDegrees),
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryMiniChip(
                        label = "Gyro",
                        value = String.format(Locale.US, "%.2f r/s", telemetry.gyroMagnitudeRadSec),
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryMiniChip(
                        label = "Crop Zoom",
                        value = String.format(Locale.US, "%.2f×", frameMetrics.appliedCropScale),
                        modifier = Modifier.weight(1f),
                    )
                }

                // Calibration Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ClayButton(
                        onClick = { viewModel.calibrateSensors() },
                        containerColor = ZenyuPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("calibrate_sensors_button"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                tint = ZenyuWhite,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Calibrate Zero",
                                style = MaterialTheme.typography.labelLarge,
                                color = ZenyuWhite,
                            )
                        }
                    }

                    ClayButton(
                        onClick = { viewModel.resetCalibration() },
                        containerColor = ZenyuSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reset_calibration_button"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = ZenyuDeepOlive,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Reset Bias",
                                style = MaterialTheme.typography.labelLarge,
                                color = ZenyuDeepOlive,
                            )
                        }
                    }
                }
            }
        }

        // Stabilization Mode Selector (Mode A, B, C)
        Text(
            text = "Stabilization Mode",
            style = MaterialTheme.typography.titleLarge,
            color = ZenyuText,
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StabilizationMode.entries.forEachIndexed { index, mode ->
                val selected = settings.stabilizationMode == mode
                val prefix = when (index) {
                    0 -> "Mode A"
                    1 -> "Mode B"
                    else -> "Mode C"
                }
                ClaySurface(
                    cornerRadius = 22.dp,
                    surfaceColor = if (selected) ZenyuMint.copy(alpha = 0.42f) else ZenyuSurface,
                    elevation = if (selected) 10.dp else 5.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { viewModel.setStabilizationMode(mode) }
                        .testTag("mode_card_${mode.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$prefix — ${mode.title}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = ZenyuText,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZenyuSecondaryText,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected mode",
                                tint = ZenyuDeepOlive,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, ZenyuSecondaryText.copy(alpha = 0.4f), CircleShape)
                            )
                        }
                    }
                }
            }
        }

        // Strength, Smoothing, and Crop Margin Sliders
        ClaySurface(
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Engine Tuning & Crop Guard",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )

                // Strength Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Stabilization Strength",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZenyuText,
                        )
                        Text(
                            text = "${(settings.stabilizationStrength * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = ZenyuPrimary,
                        )
                    }
                    Slider(
                        value = settings.stabilizationStrength,
                        onValueChange = { viewModel.setStabilizationStrength(it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = ZenyuDeepOlive,
                            activeTrackColor = ZenyuPrimary,
                            inactiveTrackColor = ZenyuSurfaceInset,
                        ),
                        modifier = Modifier.testTag("strength_slider"),
                    )
                }

                // Smoothing Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Motion Smoothing",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZenyuText,
                        )
                        Text(
                            text = "${(settings.stabilizationSmoothing * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = ZenyuPrimary,
                        )
                    }
                    Slider(
                        value = settings.stabilizationSmoothing,
                        onValueChange = { viewModel.setStabilizationSmoothing(it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = ZenyuDeepOlive,
                            activeTrackColor = ZenyuPrimary,
                            inactiveTrackColor = ZenyuSurfaceInset,
                        ),
                        modifier = Modifier.testTag("smoothing_slider"),
                    )
                }

                // Crop Margin Budget Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Max Crop Margin",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZenyuText,
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f×", settings.maxCropScale),
                            style = MaterialTheme.typography.labelLarge,
                            color = ZenyuPrimary,
                        )
                    }
                    Slider(
                        value = settings.maxCropScale,
                        onValueChange = { viewModel.setMaxCropScale(it) },
                        valueRange = 1.15f..2.15f,
                        colors = SliderDefaults.colors(
                            thumbColor = ZenyuDeepOlive,
                            activeTrackColor = ZenyuAmber,
                            inactiveTrackColor = ZenyuSurfaceInset,
                        ),
                        modifier = Modifier.testTag("crop_margin_slider"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Crop Margin Guard",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ZenyuText,
                        )
                        Text(
                            text = "Dynamically zooms within margin limit to prevent corner clipping",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZenyuSecondaryText,
                        )
                    }
                    Switch(
                        checked = settings.cropGuardEnabled,
                        onCheckedChange = { viewModel.setCropGuardEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ZenyuWhite,
                            checkedTrackColor = ZenyuPrimary,
                        ),
                    )
                }
            }
        }

        // Application Footer
        Text(
            text = stringResource(R.string.author_credit_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = ZenyuSecondaryText,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun TelemetryMiniChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    ClayInsetBox(
        cornerRadius = 14.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ZenyuSecondaryText,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = ZenyuText,
            )
        }
    }
}
