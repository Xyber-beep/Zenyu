package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.sensor.StabilizationMode
import com.example.stabilization.DynamicCropEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zenyuDataStore: DataStore<Preferences> by preferencesDataStore(name = "zenyu_settings")

enum class VideoResolutionOption(
    val id: String,
    val label: String,
    val shortLabel: String,
    val width: Int,
    val height: Int,
) {
    HD_720P("720p", "720p HD", "720p", 1280, 720),
    FHD_1080P("1080p", "1080p FHD", "1080p", 1920, 1080),
    UHD_2160P("4k", "4K UHD", "4K", 3840, 2160),
}

enum class VideoFpsOption(
    val fps: Int,
    val label: String,
) {
    FPS_30(30, "30 FPS"),
    FPS_60(60, "60 FPS"),
}

enum class AppThemeMode(
    val id: String,
    val label: String,
) {
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    SYSTEM("system", "Auto"),
}

data class ZenyuSettings(
    val defaultResolution: VideoResolutionOption = VideoResolutionOption.FHD_1080P,
    val defaultFps: VideoFpsOption = VideoFpsOption.FPS_30,
    val stabilizationEnabled: Boolean = true,
    val stabilizationMode: StabilizationMode = StabilizationMode.LOCK_360,
    val stabilizationStrength: Float = 1.0f,
    val stabilizationSmoothing: Float = 0.35f,
    val maxCropScale: Float = DynamicCropEngine.DEFAULT_MAX_CROP_SCALE,
    val cropGuardEnabled: Boolean = true,
    val showHorizonOverlay: Boolean = true,
    val showGridOverlay: Boolean = false,
    val autoFocusEnabled: Boolean = true,
    val recordAudio: Boolean = true,
    val highSensitivitySensorRate: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("default_resolution")
        val FPS = intPreferencesKey("default_fps")
        val STAB_ENABLED = booleanPreferencesKey("stab_enabled")
        val STAB_MODE = stringPreferencesKey("stab_mode")
        val STAB_STRENGTH = floatPreferencesKey("stab_strength")
        val STAB_SMOOTHING = floatPreferencesKey("stab_smoothing")
        val MAX_CROP_SCALE = floatPreferencesKey("max_crop_scale")
        val CROP_GUARD = booleanPreferencesKey("crop_guard")
        val HORIZON_OVERLAY = booleanPreferencesKey("horizon_overlay")
        val GRID_OVERLAY = booleanPreferencesKey("grid_overlay")
        val AUTO_FOCUS = booleanPreferencesKey("auto_focus")
        val RECORD_AUDIO = booleanPreferencesKey("record_audio")
        val HIGH_SENSITIVITY_SENSOR = booleanPreferencesKey("high_sensitivity_sensor")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<ZenyuSettings> = context.zenyuDataStore.data.map { prefs ->
        val resId = prefs[Keys.RESOLUTION] ?: VideoResolutionOption.FHD_1080P.id
        val fpsVal = prefs[Keys.FPS] ?: VideoFpsOption.FPS_30.fps
        val modeId = prefs[Keys.STAB_MODE] ?: StabilizationMode.LOCK_360.id
        val themeId = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.id

        ZenyuSettings(
            defaultResolution = VideoResolutionOption.entries.firstOrNull { it.id == resId }
                ?: VideoResolutionOption.FHD_1080P,
            defaultFps = VideoFpsOption.entries.firstOrNull { it.fps == fpsVal }
                ?: VideoFpsOption.FPS_30,
            stabilizationEnabled = prefs[Keys.STAB_ENABLED] ?: true,
            stabilizationMode = StabilizationMode.entries.firstOrNull { it.id == modeId }
                ?: StabilizationMode.LOCK_360,
            stabilizationStrength = (prefs[Keys.STAB_STRENGTH] ?: 1.0f).coerceIn(0f, 1f),
            stabilizationSmoothing = (prefs[Keys.STAB_SMOOTHING] ?: 0.35f).coerceIn(0f, 1f),
            maxCropScale = (prefs[Keys.MAX_CROP_SCALE] ?: DynamicCropEngine.DEFAULT_MAX_CROP_SCALE)
                .coerceIn(
                    DynamicCropEngine.MIN_SUPPORTED_CROP_SCALE,
                    DynamicCropEngine.MAX_PIPELINE_CROP_SCALE,
                ),
            cropGuardEnabled = prefs[Keys.CROP_GUARD] ?: true,
            showHorizonOverlay = prefs[Keys.HORIZON_OVERLAY] ?: true,
            showGridOverlay = prefs[Keys.GRID_OVERLAY] ?: false,
            autoFocusEnabled = prefs[Keys.AUTO_FOCUS] ?: true,
            recordAudio = prefs[Keys.RECORD_AUDIO] ?: true,
            highSensitivitySensorRate = prefs[Keys.HIGH_SENSITIVITY_SENSOR] ?: true,
            themeMode = AppThemeMode.entries.firstOrNull { it.id == themeId } ?: AppThemeMode.SYSTEM,
        )
    }

    suspend fun setDefaultResolution(option: VideoResolutionOption) {
        context.zenyuDataStore.edit { it[Keys.RESOLUTION] = option.id }
    }

    suspend fun setDefaultFps(option: VideoFpsOption) {
        context.zenyuDataStore.edit { it[Keys.FPS] = option.fps }
    }

    suspend fun setStabilizationEnabled(enabled: Boolean) {
        context.zenyuDataStore.edit { it[Keys.STAB_ENABLED] = enabled }
    }

    suspend fun setStabilizationMode(mode: StabilizationMode) {
        context.zenyuDataStore.edit { it[Keys.STAB_MODE] = mode.id }
    }

    suspend fun setStabilizationStrength(strength: Float) {
        context.zenyuDataStore.edit { it[Keys.STAB_STRENGTH] = strength.coerceIn(0f, 1f) }
    }

    suspend fun setStabilizationSmoothing(smoothing: Float) {
        context.zenyuDataStore.edit { it[Keys.STAB_SMOOTHING] = smoothing.coerceIn(0f, 1f) }
    }

    suspend fun setMaxCropScale(scale: Float) {
        context.zenyuDataStore.edit {
            it[Keys.MAX_CROP_SCALE] = scale.coerceIn(
                DynamicCropEngine.MIN_SUPPORTED_CROP_SCALE,
                DynamicCropEngine.MAX_PIPELINE_CROP_SCALE,
            )
        }
    }

    suspend fun setCropGuardEnabled(enabled: Boolean) {
        context.zenyuDataStore.edit { it[Keys.CROP_GUARD] = enabled }
    }

    suspend fun setShowHorizonOverlay(show: Boolean) {
        context.zenyuDataStore.edit { it[Keys.HORIZON_OVERLAY] = show }
    }

    suspend fun setShowGridOverlay(show: Boolean) {
        context.zenyuDataStore.edit { it[Keys.GRID_OVERLAY] = show }
    }

    suspend fun setAutoFocusEnabled(enabled: Boolean) {
        context.zenyuDataStore.edit { it[Keys.AUTO_FOCUS] = enabled }
    }

    suspend fun setRecordAudio(enabled: Boolean) {
        context.zenyuDataStore.edit { it[Keys.RECORD_AUDIO] = enabled }
    }

    suspend fun setHighSensitivitySensorRate(enabled: Boolean) {
        context.zenyuDataStore.edit { it[Keys.HIGH_SENSITIVITY_SENSOR] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.zenyuDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun resetAll() {
        context.zenyuDataStore.edit { it.clear() }
    }
}
