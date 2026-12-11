package com.example.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.VideoFpsOption
import com.example.data.VideoResolutionOption
import com.example.sensor.StabilizationMode
import com.example.stabilization.DynamicCropEngine
import com.example.ui.components.ZenyuGroupedCard
import com.example.ui.components.ZenyuHairlineDivider
import com.example.ui.components.ZenyuListRow
import com.example.ui.components.ZenyuSectionHeader
import com.example.ui.components.ZenyuSegmentedControl
import com.example.ui.components.ZenyuToggle
import com.example.viewmodel.ZenyuViewModel
import java.util.Locale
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
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Minimal iOS-inspired Header
        Column {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Camera, Stabilization & Appearance",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 1. Appearance (Light / Dark / System)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Appearance")

            ZenyuGroupedCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    ZenyuSegmentedControl(
                        items = AppThemeMode.entries,
                        selectedItem = settings.themeMode,
                        onSelect = { viewModel.setThemeMode(it) },
                        labelProvider = { it.label },
                        testTagProvider = { "theme_mode_${it.id}" },
                    )
                }
            }
        }

        // 2. Camera Preferences (Resolution, FPS, Grid, Auto Focus, Horizon Level, Audio)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Camera")

            ZenyuGroupedCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Default Video Resolution",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ZenyuSegmentedControl(
                        items = VideoResolutionOption.entries,
                        selectedItem = settings.defaultResolution,
                        onSelect = { viewModel.setDefaultResolution(it) },
                        labelProvider = { it.shortLabel },
                        testTagProvider = { "settings_res_${it.id}" },
                    )

                    Text(
                        text = "Default Frame Rate",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ZenyuSegmentedControl(
                        items = VideoFpsOption.entries,
                        selectedItem = settings.defaultFps,
                        onSelect = { viewModel.setDefaultFps(it) },
                        labelProvider = { it.label },
                        testTagProvider = { "settings_fps_${it.fps}" },
                    )
                }

                ZenyuHairlineDivider()

                ZenyuListRow(
                    title = "Grid",
                    subtitle = "Rule-of-thirds composition lines over viewfinder",
                    icon = Icons.Rounded.GridOn,
                    trailing = {
                        ZenyuToggle(
                            checked = settings.showGridOverlay,
                            onCheckedChange = { viewModel.setShowGridOverlay(it) },
                            modifier = Modifier.testTag("settings_grid_switch"),
                        )
                    },
                )

                ZenyuHairlineDivider(indentStart = 60.dp)

                ZenyuListRow(
                    title = "Auto Focus",
                    subtitle = "Continuous focus tracking (off locks focus until tapped)",
                    icon = Icons.Rounded.CenterFocusWeak,
                    trailing = {
                        ZenyuToggle(
                            checked = settings.autoFocusEnabled,
                            onCheckedChange = { viewModel.setAutoFocusEnabled(it) },
                            modifier = Modifier.testTag("settings_autofocus_switch"),
                        )
                    },
                )

                ZenyuHairlineDivider(indentStart = 60.dp)

                ZenyuListRow(
                    title = "Horizon Level Overlay",
                    subtitle = "Live horizon reticle and tilt readout",
                    icon = Icons.Rounded.Straighten,
                    trailing = {
                        ZenyuToggle(
                            checked = settings.showHorizonOverlay,
                            onCheckedChange = { viewModel.setShowHorizonOverlay(it) },
                            modifier = Modifier.testTag("settings_horizon_switch"),
                        )
                    },
                )

                ZenyuHairlineDivider(indentStart = 60.dp)

                ZenyuListRow(
                    title = "Record Audio",
                    subtitle = "Capture microphone audio with stabilized video",
                    icon = Icons.Rounded.Mic,
                    trailing = {
                        ZenyuToggle(
                            checked = settings.recordAudio,
                            onCheckedChange = { viewModel.setRecordAudio(it) },
                            modifier = Modifier.testTag("settings_audio_switch"),
                        )
                    },
                )
            }
        }

        // 3. Stabilization & Sensors
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Stabilization & Sensors")

            ZenyuGroupedCard {
                val activeHardware = listOfNotNull(
                    if (telemetry.capabilities.hasGyroscope) "Gyroscope" else null,
                    if (telemetry.capabilities.hasAccelerometer) "Accelerometer" else null,
                    if (telemetry.capabilities.hasRotationVector) "Rotation Vector" else null,
                ).ifEmpty { listOf("None detected") }.joinToString(" • ")
                val maxMarginPct = DynamicCropEngine.cropScaleToMarginPercent(settings.maxCropScale)

                ZenyuListRow(
                    title = activeHardware,
                    subtitle = "${settings.stabilizationMode.title} • Strength ${(settings.stabilizationStrength * 100).roundToInt()}% • Max Crop ${
                        String.format(Locale.US, "%.1f%%", maxMarginPct)
                    }",
                    icon = Icons.Rounded.Sensors,
                )

                ZenyuHairlineDivider()

                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Default Stabilization Mode",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ZenyuSegmentedControl(
                        items = StabilizationMode.entries,
                        selectedItem = settings.stabilizationMode,
                        onSelect = { viewModel.setStabilizationMode(it) },
                        labelProvider = { it.shortTitle },
                    )
                }

                ZenyuHairlineDivider()

                ZenyuListRow(
                    title = "High-Frequency Sampling (200 Hz)",
                    subtitle = "Synchronize Mahony AHRS updates with frame timestamps",
                    trailing = {
                        ZenyuToggle(
                            checked = settings.highSensitivitySensorRate,
                            onCheckedChange = { viewModel.setHighSensitivitySensorRate(it) },
                            modifier = Modifier.testTag("settings_high_rate_switch"),
                        )
                    },
                )
            }
        }

        // 4. Storage
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "Storage")

            ZenyuGroupedCard {
                KeyValueSettingsRow("ZENYU Captures", "${storage.zenyuCount} files")
                ZenyuHairlineDivider(indentStart = 16.dp)
                KeyValueSettingsRow("Media Used", Formatter.formatShortFileSize(context, storage.zenyuBytes))
                ZenyuHairlineDivider(indentStart = 16.dp)
                KeyValueSettingsRow("Device Available", Formatter.formatShortFileSize(context, storage.deviceAvailableBytes))
            }
        }

        // 5. About ZENYU
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenyuSectionHeader(title = "About")

            ZenyuGroupedCard {
                ZenyuListRow(
                    title = "ZENYU (静宇)",
                    subtitle = "PRECISION IN EVERY FRAME • Farrel Agallant",
                    icon = Icons.Rounded.Info,
                    onClick = onOpenAbout,
                    modifier = Modifier.testTag("settings_about_zenyu_card"),
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open About page",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }

        // 6. Reset Settings
        ZenyuGroupedCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clickable { showResetDialog = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("reset_settings_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Reset All Settings to Defaults",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.error,
                )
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

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reset Preferences?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "Restore default 1080p • 30 FPS camera configuration and Horizon Lock 360° settings?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetAllSettings()
                    }
                ) {
                    Text(
                        "Reset",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}

@Composable
private fun KeyValueSettingsRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
