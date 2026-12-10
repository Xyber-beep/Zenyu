package com.example.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.VideoFpsOption
import com.example.data.VideoResolutionOption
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
import com.example.ui.theme.ZenyuText
import com.example.ui.theme.ZenyuWhite
import com.example.viewmodel.ZenyuViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: ZenyuViewModel,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val storage by viewModel.storageSummary.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    var showResetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshGallery()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            ZenyuIcon(size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ZenyuText,
                )
                Text(
                    text = "Camera, Sensors & App Preferences",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZenyuSecondaryText,
                )
            }
        }

        // Camera Preferences
        ClaySurface(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Camera Preferences",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Default Video Resolution",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZenyuSecondaryText,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoResolutionOption.entries.forEach { option ->
                            val selected = settings.defaultResolution == option
                            ClayButton(
                                onClick = { viewModel.setDefaultResolution(option) },
                                cornerRadius = 14.dp,
                                containerColor = if (selected) ZenyuPrimary else ZenyuBackground,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_res_${option.id}"),
                            ) {
                                Text(
                                    text = option.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ZenyuWhite else ZenyuText,
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Default Frame Rate",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZenyuSecondaryText,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoFpsOption.entries.forEach { option ->
                            val selected = settings.defaultFps == option
                            ClayButton(
                                onClick = { viewModel.setDefaultFps(option) },
                                cornerRadius = 14.dp,
                                containerColor = if (selected) ZenyuPrimary else ZenyuBackground,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_fps_${option.fps}"),
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ZenyuWhite else ZenyuText,
                                )
                            }
                        }
                    }
                }

                SettingsToggleRow(
                    title = "Record Audio",
                    subtitle = "Capture microphone audio with stabilized video",
                    checked = settings.recordAudio,
                    onCheckedChange = { viewModel.setRecordAudio(it) },
                )

                SettingsToggleRow(
                    title = "Horizon Level Overlay",
                    subtitle = "Display live reticle and tilt angle over preview",
                    checked = settings.showHorizonOverlay,
                    onCheckedChange = { viewModel.setShowHorizonOverlay(it) },
                )
            }
        }

        // Sensor & Stabilization Preferences
        ClaySurface(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Sensor & Stabilization Preferences",
                    style = MaterialTheme.typography.titleMedium,
                    color = ZenyuText,
                )

                ClayInsetBox(cornerRadius = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Active Hardware: " + listOfNotNull(
                                if (telemetry.capabilities.hasGyroscope) "Gyroscope" else null,
                                if (telemetry.capabilities.hasAccelerometer) "Accelerometer" else null,
                                if (telemetry.capabilities.hasRotationVector) "Rotation Vector" else null,
                            ).ifEmpty { listOf("None detected") }.joinToString(" • "),
                            style = MaterialTheme.typography.labelLarge,
                            color = ZenyuDeepOlive,
                        )
                        Text(
                            text = "Default Mode: ${settings.stabilizationMode.title} • Strength ${(settings.stabilizationStrength * 100).roundToInt()}% • Smoothing ${(settings.stabilizationSmoothing * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ZenyuSecondaryText,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StabilizationMode.entries.forEach { mode ->
                        val selected = settings.stabilizationMode == mode
                        ClayButton(
                            onClick = { viewModel.setStabilizationMode(mode) },
                            cornerRadius = 14.dp,
                            containerColor = if (selected) ZenyuMint else ZenyuBackground,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = mode.shortTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = ZenyuDeepOlive,
                            )
                        }
                    }
                }

                SettingsToggleRow(
                    title = "High-Frequency Sensor Sampling",
                    subtitle = "Synchronize Mahony AHRS updates with camera frame timestamps",
                    checked = settings.highSensitivitySensorRate,
                    onCheckedChange = { viewModel.setHighSensitivitySensorRate(it) },
                )
            }
        }

        // Storage Information
        ClaySurface(cornerRadius = 24.dp, contentPadding = PaddingValues(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SdStorage,
                        contentDescription = null,
                        tint = ZenyuPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Storage Information",
                        style = MaterialTheme.typography.titleMedium,
                        color = ZenyuText,
                    )
                }

                ClayInsetBox(cornerRadius = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StorageRow("ZENYU Captures", "${storage.zenyuCount} files")
                        StorageRow("ZENYU Media Used", Formatter.formatShortFileSize(context, storage.zenyuBytes))
                        StorageRow("Device Available", Formatter.formatShortFileSize(context, storage.deviceAvailableBytes))
                    }
                }
            }
        }

        // About ZENYU Section (Required Fields + Link to Dedicated About Page)
        ClaySurface(
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onOpenAbout)
                .testTag("settings_about_zenyu_card"),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = ZenyuPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "About ZENYU",
                            style = MaterialTheme.typography.titleMedium,
                            color = ZenyuText,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open About page",
                        tint = ZenyuDeepOlive,
                    )
                }

                ClayInsetBox(cornerRadius = 14.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StorageRow("Application Name", "ZENYU (静宇)")
                        StorageRow("Application Category", "Camera & Video Stabilization")
                        StorageRow("Author / Creator", "Farrel Agallant")
                        StorageRow("Tagline", "PRECISION IN EVERY FRAME")
                    }
                }

                Text(
                    text = "Tap to view full About ZENYU & architecture notes",
                    style = MaterialTheme.typography.labelMedium,
                    color = ZenyuPrimary,
                )
            }
        }

        // Reset Settings Button
        ClayButton(
            onClick = { showResetDialog = true },
            containerColor = ZenyuAmber.copy(alpha = 0.25f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reset_settings_button"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = ZenyuText,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reset All Settings to Defaults",
                    style = MaterialTheme.typography.labelLarge,
                    color = ZenyuText,
                )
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

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ZenyuSurface,
            title = { Text("Reset Preferences?", color = ZenyuText) },
            text = {
                Text(
                    "Restore default 1080p • 30 FPS camera configuration and Horizon Lock 360° settings?",
                    color = ZenyuSecondaryText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetAllSettings()
                    }
                ) {
                    Text("Reset", color = ZenyuDanger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = ZenyuDeepOlive)
                }
            },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = ZenyuText)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = ZenyuSecondaryText)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ZenyuWhite,
                checkedTrackColor = ZenyuPrimary,
            ),
        )
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = ZenyuSecondaryText)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = ZenyuText)
    }
}
