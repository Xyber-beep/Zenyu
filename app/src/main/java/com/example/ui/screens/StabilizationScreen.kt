package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import com.example.stabilization.DynamicCropEngine
import com.example.stabilization.StabilizationFrameMetrics
import com.example.ui.components.ZenyuCard
import com.example.ui.components.ZenyuGroupedCard
import com.example.ui.components.ZenyuHairlineDivider
import com.example.ui.components.ZenyuSectionHeader
import com.example.ui.components.ZenyuToggle
import com.example.ui.components.ZenyuTonalBox
import com.example.ui.theme.ZenyuAccentGreen
import com.example.ui.theme.ZenyuWarning
import com.example.viewmodel.ZenyuViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StabilizationScreen(
    viewModel: ZenyuViewModel,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val cropMetrics by viewModel.liveCropMetrics.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("stabilization_screen"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Minimal iOS-inspired Header with Master Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Stabilization",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = telemetry.statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (telemetry.capabilities.full360Accurate && settings.stabilizationEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            ZenyuToggle(
                checked = settings.stabilizationEnabled,
                onCheckedChange = { viewModel.setStabilizationEnabled(it) },
                modifier = Modifier.testTag("stabilization_master_switch"),
            )
        }

        // Sensor Hardware Capability Notice
        if (!telemetry.capabilities.full360Accurate) {
            ZenyuCard(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(0.75.dp, ZenyuWarning.copy(alpha = 0.35f)),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Sensor limitation notice",
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (telemetry.capabilities.hasAccelerometer) {
                            "Gyroscope unavailable on this device. Falling back to limited tilt estimation; full 360° AHRS lock requires hardware gyroscope."
                        } else {
                            "Motion sensors unavailable on this device. Horizon stabilization cannot track rotation."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        // 1. Live Horizon Attitude & Mahony AHRS Telemetry
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Horizon Attitude")

            ZenyuCard(contentPadding = PaddingValues(16.dp)) {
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
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Mahony AHRS Telemetry",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "${telemetry.sampleRateHz} Hz",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    ZenyuTonalBox(
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val deviceColor = MaterialTheme.colorScheme.onSurface
                            val outlineColor = MaterialTheme.colorScheme.outline
                            val frameColor = if (settings.stabilizationEnabled) {
                                ZenyuAccentGreen
                            } else {
                                ZenyuWarning
                            }

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val outerR = size.minDimension * 0.40f

                                // Outer degree ring
                                drawCircle(
                                    color = outlineColor,
                                    radius = outerR,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 1.25.dp.toPx()),
                                )

                                // Fixed level reference line
                                drawLine(
                                    color = deviceColor.copy(alpha = 0.28f),
                                    start = Offset(cx - outerR - 14.dp.toPx(), cy),
                                    end = Offset(cx + outerR + 14.dp.toPx(), cy),
                                    strokeWidth = 1.25.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )

                                // Physical Device Silhouette rotating with actual roll
                                rotate(degrees = telemetry.rollDegrees, pivot = Offset(cx, cy)) {
                                    val boxW = outerR * 0.92f
                                    val boxH = outerR * 1.45f
                                    drawRoundRect(
                                        color = deviceColor.copy(alpha = 0.08f),
                                        topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                                        size = Size(boxW, boxH),
                                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                                    )
                                    drawRoundRect(
                                        color = deviceColor.copy(alpha = 0.65f),
                                        topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                                        size = Size(boxW, boxH),
                                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                                        style = Stroke(width = 1.75.dp.toPx()),
                                    )
                                }

                                // Stabilized Output Frame
                                val netAngle = if (settings.stabilizationEnabled) {
                                    telemetry.unwrappedRollDegrees + cropMetrics.appliedRotationDeg
                                } else {
                                    telemetry.unwrappedRollDegrees
                                }
                                rotate(degrees = netAngle, pivot = Offset(cx, cy)) {
                                    val frameW = outerR * 0.72f
                                    val frameH = outerR * 1.1f
                                    drawRoundRect(
                                        color = frameColor,
                                        topLeft = Offset(cx - frameW / 2f, cy - frameH / 2f),
                                        size = Size(frameW, frameH),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                    drawLine(
                                        color = frameColor,
                                        start = Offset(cx - frameW * 0.45f, cy),
                                        end = Offset(cx + frameW * 0.45f, cy),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "DEVICE ROLL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = String.format(Locale.US, "%+.1f°", telemetry.rollDegrees),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = "APPLIED LOCK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = String.format(Locale.US, "%+.1f°", cropMetrics.appliedRotationDeg),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryMiniChip(
                            label = "Pitch",
                            value = String.format(Locale.US, "%.1f°", telemetry.pitchDegrees),
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryMiniChip(
                            label = "Gyro Rate",
                            value = String.format(Locale.US, "%.2f r/s", telemetry.gyroMagnitudeRadSec),
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryMiniChip(
                            label = "Sensor Frame",
                            value = "${cropMetrics.frameWidth}×${cropMetrics.frameHeight}",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { viewModel.calibrateSensors() },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("calibrate_sensors_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Calibrate Zero", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = { viewModel.resetCalibration() },
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("reset_calibration_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Bias", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 2. Stabilization Mode Selector (iOS grouped inset list)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Stabilization Mode")

            ZenyuGroupedCard {
                StabilizationMode.entries.forEachIndexed { index, mode ->
                    val selected = settings.stabilizationMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { viewModel.setStabilizationMode(mode) }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("mode_card_${mode.id}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (selected) {
                            Spacer(modifier = Modifier.width(12.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected mode",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (index < StabilizationMode.entries.lastIndex) {
                        ZenyuHairlineDivider(indentStart = 16.dp)
                    }
                }
            }
        }

        // 3. Sensor Stabilization Tuning
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Sensor Tuning")

            ZenyuCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Response & Damping",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Stabilization Strength",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${(settings.stabilizationStrength * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "Controls how much gyro/AHRS roll compensation is applied",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = settings.stabilizationStrength,
                            onValueChange = { viewModel.setStabilizationStrength(it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            modifier = Modifier.testTag("strength_slider"),
                        )
                    }

                    ZenyuHairlineDivider()

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Motion Smoothing",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${(settings.stabilizationSmoothing * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "Applies dt-normalized quaternion damping for cinematic glide",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = settings.stabilizationSmoothing,
                            onValueChange = { viewModel.setStabilizationSmoothing(it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            modifier = Modifier.testTag("smoothing_slider"),
                        )
                    }
                }
            }
        }

        // 4. Advanced Dynamic Crop Engine & Max Crop Margin
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Dynamic Crop Margin")

            ZenyuCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Crop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Dynamic Crop Engine",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            color = if (cropMetrics.marginExceeded) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = if (cropMetrics.marginExceeded) "Margin Capped" else "Edge-Safe",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (cropMetrics.marginExceeded) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // Live Preview of Crop Boundaries
                    CropBoundaryPreviewVisualizer(
                        metrics = cropMetrics,
                        stabilizationEnabled = settings.stabilizationEnabled,
                    )

                    // Warning Banner when requested stabilization exceeds Max Crop Margin
                    AnimatedVisibility(
                        visible = settings.stabilizationEnabled && cropMetrics.marginExceeded,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(0.75.dp, ZenyuWarning.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("crop_margin_warning_card"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Crop margin exceeded",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Requested rotation needs ${
                                        String.format(Locale.US, "%.1f%%", cropMetrics.requiredCropMarginPercent)
                                    } crop (limit ${
                                        String.format(Locale.US, "%.1f%%", cropMetrics.maxAllowedMarginPercent)
                                    }). Stabilization gracefully reduced by ${
                                        String.format(Locale.US, "%.1f°", cropMetrics.correctionReducedDeg)
                                    } to prevent black borders.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }

                    // 4 Separated Parameter Readout Tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CropMetricTile(
                            label = "Max Allowed Crop",
                            primary = String.format(Locale.US, "%.1f%%", cropMetrics.maxAllowedMarginPercent),
                            secondary = String.format(Locale.US, "%.2f× limit", cropMetrics.maxAllowedCropScale),
                            modifier = Modifier.weight(1f),
                        )
                        CropMetricTile(
                            label = "Current Dynamic Crop",
                            primary = String.format(Locale.US, "%.1f%%", cropMetrics.appliedCropMarginPercent),
                            secondary = String.format(Locale.US, "%.2f× active", cropMetrics.appliedCropScale),
                            highlightColor = if (cropMetrics.marginExceeded) {
                                ZenyuWarning
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CropMetricTile(
                            label = "Available Image Margin",
                            primary = String.format(Locale.US, "+%.1f%%", cropMetrics.availableMarginRemainingPercent),
                            secondary = if (cropMetrics.availableMarginRemainingPercent < 0.5f) "Limit reached" else "Headroom free",
                            highlightColor = if (cropMetrics.availableMarginRemainingPercent < 2f) {
                                ZenyuWarning
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.weight(1f),
                        )
                        CropMetricTile(
                            label = "Remaining Usable Area",
                            primary = String.format(Locale.US, "%.1f%%", cropMetrics.usableImageAreaPercent),
                            secondary = "${cropMetrics.effectiveOutputWidthPx}×${cropMetrics.effectiveOutputHeightPx} px",
                            highlightColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    ZenyuHairlineDivider()

                    // Dedicated Max Crop Margin Slider
                    val minMargin = cropMetrics.minSupportedMarginPercent
                    val maxMargin = cropMetrics.maxSupportedMarginPercent.coerceAtLeast(minMargin + 5f)
                    val currentMargin = DynamicCropEngine.cropScaleToMarginPercent(settings.maxCropScale)
                        .coerceIn(minMargin, maxMargin)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Max Crop Margin",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.1f%% (%.2f×)",
                                    currentMargin,
                                    DynamicCropEngine.marginPercentToCropScale(currentMargin),
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Slider(
                            value = currentMargin,
                            onValueChange = { viewModel.setMaxCropMarginPercent(it) },
                            valueRange = minMargin..maxMargin,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            modifier = Modifier.testTag("crop_margin_slider"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = String.format(Locale.US, "Min %.1f%%", minMargin),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (cropMetrics.full360SupportedByPipeline) {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "360° Full Lock: %.1f%%",
                                        cropMetrics.full360RequiredMarginPercent,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "Max %.1f%%", maxMargin),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    ZenyuHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Crop Margin Guard",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Prevents black borders by keeping rotated crop bounds inside sensor frame",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        ZenyuToggle(
                            checked = settings.cropGuardEnabled,
                            onCheckedChange = { viewModel.setCropGuardEnabled(it) },
                            modifier = Modifier.testTag("crop_guard_switch"),
                        )
                    }
                }
            }
        }

        // Application Footer
        Text(
            text = stringResource(R.string.author_credit_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun CropBoundaryPreviewVisualizer(
    metrics: StabilizationFrameMetrics,
    stabilizationEnabled: Boolean,
) {
    ZenyuTonalBox(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .height(186.dp)
            .testTag("crop_boundary_preview"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val deviceColor = MaterialTheme.colorScheme.onSurface
            val outlineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            val activeCropColor = if (!stabilizationEnabled) {
                outlineColor
            } else if (metrics.marginExceeded) {
                ZenyuWarning
            } else {
                ZenyuAccentGreen
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val frameAspect = (metrics.frameWidth.toFloat() / metrics.frameHeight.coerceAtLeast(1).toFloat())
                    .coerceIn(0.4f, 2.2f)
                val maxBoxH = size.height * 0.84f
                val maxBoxW = size.width * 0.84f
                val outerH: Float
                val outerW: Float
                if (maxBoxW / maxBoxH > frameAspect) {
                    outerH = maxBoxH
                    outerW = outerH * frameAspect
                } else {
                    outerW = maxBoxW
                    outerH = outerW / frameAspect
                }
                val cx = size.width / 2f
                val cy = size.height / 2f

                // 1. Full sensor frame
                val rotDeg = if (stabilizationEnabled) metrics.appliedRotationDeg else 0f
                rotate(degrees = rotDeg, pivot = Offset(cx, cy)) {
                    drawRoundRect(
                        color = outlineColor.copy(alpha = 0.14f),
                        topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                        size = Size(outerW, outerH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    )
                    drawRoundRect(
                        color = outlineColor,
                        topLeft = Offset(cx - outerW / 2f, cy - outerH / 2f),
                        size = Size(outerW, outerH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        style = Stroke(width = 1.25.dp.toPx()),
                    )
                }

                // 2. Max Allowed Crop Boundary (dashed neutral rectangle)
                val maxCropW = outerW / metrics.maxAllowedCropScale.coerceAtLeast(1f)
                val maxCropH = outerH / metrics.maxAllowedCropScale.coerceAtLeast(1f)
                drawRoundRect(
                    color = deviceColor.copy(alpha = 0.55f),
                    topLeft = Offset(cx - maxCropW / 2f, cy - maxCropH / 2f),
                    size = Size(maxCropW, maxCropH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(
                        width = 1.25.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )

                // 3. Current Dynamic Crop Window (solid inner usable area)
                val activeW = outerW / metrics.appliedCropScale.coerceAtLeast(1f)
                val activeH = outerH / metrics.appliedCropScale.coerceAtLeast(1f)
                drawRoundRect(
                    color = activeCropColor.copy(alpha = 0.18f),
                    topLeft = Offset(cx - activeW / 2f, cy - activeH / 2f),
                    size = Size(activeW, activeH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                drawRoundRect(
                    color = activeCropColor,
                    topLeft = Offset(cx - activeW / 2f, cy - activeH / 2f),
                    size = Size(activeW, activeH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            ) {
                Text(
                    text = "LIVE CROP BOUNDARIES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${metrics.frameWidth}×${metrics.frameHeight} frame",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "Dashed: Max Limit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Solid: Active Output",
                    style = MaterialTheme.typography.labelSmall,
                    color = activeCropColor,
                )
            }
        }
    }
}

@Composable
private fun CropMetricTile(
    label: String,
    primary: String,
    secondary: String,
    modifier: Modifier = Modifier,
    highlightColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    ZenyuTonalBox(
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(12.dp),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = primary,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = highlightColor,
        )
        Text(
            text = secondary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TelemetryMiniChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    ZenyuTonalBox(
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
