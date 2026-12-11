package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageCapture
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppThemeMode
import com.example.data.MediaGalleryRepository
import com.example.data.SettingsRepository
import com.example.data.StorageSummary
import com.example.data.VideoFpsOption
import com.example.data.VideoResolutionOption
import com.example.data.ZenyuMediaItem
import com.example.data.ZenyuSettings
import com.example.sensor.SensorFusionEngine
import com.example.sensor.SensorTelemetryState
import com.example.sensor.StabilizationMode
import com.example.stabilization.DynamicCropEngine
import com.example.stabilization.HorizonSurfaceProcessor
import com.example.stabilization.PhotoStabilizer
import com.example.stabilization.StabilizationFrameMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CaptureMode {
    PHOTO,
    VIDEO,
}

data class CameraRuntimeState(
    val captureMode: CaptureMode = CaptureMode.VIDEO,
    val isRearCamera: Boolean = true,
    val hasFrontCamera: Boolean = false,
    val hasBackCamera: Boolean = true,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val hasFlashUnit: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 4.0f,
    val selectedResolution: VideoResolutionOption = VideoResolutionOption.FHD_1080P,
    val supportedResolutions: List<VideoResolutionOption> = VideoResolutionOption.entries,
    val selectedFps: VideoFpsOption = VideoFpsOption.FPS_30,
    val supports60Fps: Boolean = true,
    val isRecording: Boolean = false,
    val isCapturingPhoto: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val gpuEffectActive: Boolean = false,
    val cameraBound: Boolean = false,
    val cameraError: String? = null,
    val statusToast: String? = null,
)

class ZenyuViewModel(application: Application) : AndroidViewModel(application) {

    val settingsRepository = SettingsRepository(application)
    val mediaRepository = MediaGalleryRepository(application)
    val sensorFusionEngine = SensorFusionEngine(application)
    val surfaceProcessor = HorizonSurfaceProcessor(sensorFusionEngine)

    private val studioPreviewCropEngine = DynamicCropEngine()
    private var lastStudioEvalMs: Long = 0L

    val settings: StateFlow<ZenyuSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = ZenyuSettings(),
    )

    val telemetry: StateFlow<SensorTelemetryState> = sensorFusionEngine.telemetry
    val frameMetrics: StateFlow<StabilizationFrameMetrics> = surfaceProcessor.frameMetrics

    private val _cameraState = MutableStateFlow(CameraRuntimeState())
    val cameraState: StateFlow<CameraRuntimeState> = _cameraState.asStateFlow()

    /**
     * Live crop & margin telemetry driven by actual camera frame dimensions (from the active
     * CameraX surface or configured resolution fallback) and live Mahony AHRS compensation.
     */
    val liveCropMetrics: StateFlow<StabilizationFrameMetrics> = combine(
        telemetry,
        settings,
        surfaceProcessor.activeFrameDimensions,
        _cameraState,
    ) { tel, cfg, activeDims, cam ->
        val frameW = if (cam.cameraBound && activeDims.first > 0) activeDims.first else cam.selectedResolution.height
        val frameH = if (cam.cameraBound && activeDims.second > 0) activeDims.second else cam.selectedResolution.width
        val nowMs = SystemClock.elapsedRealtime()
        val dtSec = if (lastStudioEvalMs > 0L) {
            ((nowMs - lastStudioEvalMs) * 0.001f).coerceIn(0.004f, 0.25f)
        } else {
            0.016f
        }
        lastStudioEvalMs = nowMs

        val requestedRad = Math.toRadians(tel.compensationDegrees.toDouble()).toFloat()
        studioPreviewCropEngine.evaluate(
            requestedCompensationRad = requestedRad,
            frameWidth = frameW,
            frameHeight = frameH,
            userMaxCropScale = cfg.maxCropScale,
            cropGuardEnabled = cfg.cropGuardEnabled,
            stabilizationEnabled = cfg.stabilizationEnabled,
            dtSec = dtSec,
        ).metrics
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = StabilizationFrameMetrics(),
    )

    private val _galleryItems = MutableStateFlow<List<ZenyuMediaItem>>(emptyList())
    val galleryItems: StateFlow<List<ZenyuMediaItem>> = _galleryItems.asStateFlow()

    private val _isLoadingGallery = MutableStateFlow(false)
    val isLoadingGallery: StateFlow<Boolean> = _isLoadingGallery.asStateFlow()

    private val _storageSummary = MutableStateFlow(StorageSummary())
    val storageSummary: StateFlow<StorageSummary> = _storageSummary.asStateFlow()

    private val _selectedMediaDetail = MutableStateFlow<ZenyuMediaItem?>(null)
    val selectedMediaDetail: StateFlow<ZenyuMediaItem?> = _selectedMediaDetail.asStateFlow()

    private var timerJob: Job? = null
    private var initialDefaultsApplied = false

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collectLatest { cfg ->
                sensorFusionEngine.stabilizationEnabled = cfg.stabilizationEnabled
                sensorFusionEngine.stabilizationMode = cfg.stabilizationMode
                sensorFusionEngine.strength = cfg.stabilizationStrength
                sensorFusionEngine.smoothing = cfg.stabilizationSmoothing
                sensorFusionEngine.setHighFrequencyEnabled(cfg.highSensitivitySensorRate)
                surfaceProcessor.maxCropScale = cfg.maxCropScale
                surfaceProcessor.cropGuardEnabled = cfg.cropGuardEnabled

                if (!initialDefaultsApplied) {
                    initialDefaultsApplied = true
                    _cameraState.value = _cameraState.value.copy(
                        selectedResolution = cfg.defaultResolution,
                        selectedFps = cfg.defaultFps,
                    )
                }
            }
        }
        refreshGallery()
    }

    fun startSensors() {
        sensorFusionEngine.start()
    }

    fun stopSensors() {
        sensorFusionEngine.stop()
    }

    fun updateDisplayRotation(rotation: Int) {
        sensorFusionEngine.displayRotation = rotation
    }

    fun setCaptureMode(mode: CaptureMode) {
        if (_cameraState.value.isRecording) return
        _cameraState.value = _cameraState.value.copy(captureMode = mode)
    }

    fun toggleCameraLens() {
        if (_cameraState.value.isRecording) return
        val nextRear = !_cameraState.value.isRearCamera
        sensorFusionEngine.isFrontCamera = !nextRear
        surfaceProcessor.isFrontCamera = !nextRear
        _cameraState.value = _cameraState.value.copy(isRearCamera = nextRear)
    }

    fun cycleFlashMode() {
        val next = when (_cameraState.value.flashMode) {
            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        _cameraState.value = _cameraState.value.copy(flashMode = next)
    }

    fun updateCameraHardwareCapabilities(
        hasBack: Boolean,
        hasFront: Boolean,
        hasFlash: Boolean,
        minZoom: Float,
        maxZoom: Float,
        supportedResolutions: List<VideoResolutionOption>,
        supports60Fps: Boolean,
        gpuEffectActive: Boolean,
        cameraBound: Boolean,
        error: String? = null,
    ) {
        val current = _cameraState.value
        val validResolution = if (supportedResolutions.contains(current.selectedResolution)) {
            current.selectedResolution
        } else {
            supportedResolutions.firstOrNull() ?: VideoResolutionOption.FHD_1080P
        }
        val validFps = if (!supports60Fps && current.selectedFps == VideoFpsOption.FPS_60) {
            VideoFpsOption.FPS_30
        } else {
            current.selectedFps
        }
        _cameraState.value = current.copy(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasFlashUnit = hasFlash,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            zoomRatio = current.zoomRatio.coerceIn(minZoom, maxZoom),
            supportedResolutions = supportedResolutions.ifEmpty { VideoResolutionOption.entries },
            selectedResolution = validResolution,
            selectedFps = validFps,
            supports60Fps = supports60Fps,
            gpuEffectActive = gpuEffectActive,
            cameraBound = cameraBound,
            cameraError = error,
        )
    }

    fun setZoomRatio(zoom: Float) {
        val clamped = zoom.coerceIn(_cameraState.value.minZoomRatio, _cameraState.value.maxZoomRatio)
        _cameraState.value = _cameraState.value.copy(zoomRatio = clamped)
    }

    fun setResolution(option: VideoResolutionOption) {
        if (_cameraState.value.isRecording) return
        _cameraState.value = _cameraState.value.copy(selectedResolution = option)
    }

    fun setFps(option: VideoFpsOption) {
        if (_cameraState.value.isRecording) return
        _cameraState.value = _cameraState.value.copy(selectedFps = option)
    }

    fun setRecordingActive(active: Boolean) {
        timerJob?.cancel()
        if (active) {
            _cameraState.value = _cameraState.value.copy(
                isRecording = true,
                recordingDurationMs = 0L,
            )
            timerJob = viewModelScope.launch {
                val startMs = System.currentTimeMillis()
                while (true) {
                    delay(200L)
                    _cameraState.value = _cameraState.value.copy(
                        recordingDurationMs = System.currentTimeMillis() - startMs
                    )
                }
            }
        } else {
            _cameraState.value = _cameraState.value.copy(
                isRecording = false,
                recordingDurationMs = 0L,
            )
        }
    }

    fun setCapturingPhoto(capturing: Boolean) {
        _cameraState.value = _cameraState.value.copy(isCapturingPhoto = capturing)
    }

    fun showStatusToast(message: String) {
        _cameraState.value = _cameraState.value.copy(statusToast = message)
        viewModelScope.launch {
            delay(2600L)
            if (_cameraState.value.statusToast == message) {
                _cameraState.value = _cameraState.value.copy(statusToast = null)
            }
        }
    }

    fun processAndSaveCapturedPhoto(
        bitmap: Bitmap,
        rotationDegrees: Float,
        onSaved: (Uri?) -> Unit,
    ) {
        viewModelScope.launch {
            val cfg = settings.value
            val isFront = !_cameraState.value.isRearCamera
            val compRad = sensorFusionEngine.getCompensationForTimestamp(SystemClock.elapsedRealtimeNanos())
            val stabilized = withContext(Dispatchers.Default) {
                PhotoStabilizer.stabilizeBitmap(
                    source = bitmap,
                    rotationDegrees = rotationDegrees,
                    compensationRad = compRad,
                    stabilizationEnabled = cfg.stabilizationEnabled,
                    cropGuardEnabled = cfg.cropGuardEnabled,
                    maxCropScale = cfg.maxCropScale,
                    isFrontCamera = isFront,
                )
            }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "ZENYU_IMG_$stamp.jpg"
            val uri = mediaRepository.saveStabilizedPhoto(stabilized, fileName)
            if (stabilized !== bitmap) {
                stabilized.recycle()
            }
            bitmap.recycle()
            setCapturingPhoto(false)
            if (uri != null) {
                showStatusToast("Photo saved to Gallery")
                refreshGallery()
            } else {
                showStatusToast("Failed to save photo")
            }
            onSaved(uri)
        }
    }

    fun generateVideoFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val res = _cameraState.value.selectedResolution.shortLabel
        val fps = _cameraState.value.selectedFps.fps
        return "ZENYU_VID_${stamp}_${res}_${fps}FPS.mp4"
    }

    fun refreshGallery() {
        viewModelScope.launch {
            _isLoadingGallery.value = true
            val items = mediaRepository.loadZenyuMedia()
            _galleryItems.value = items
            _storageSummary.value = mediaRepository.getStorageSummary()
            _isLoadingGallery.value = false
        }
    }

    fun openMediaDetail(item: ZenyuMediaItem) {
        _selectedMediaDetail.value = item
        viewModelScope.launch {
            val enriched = mediaRepository.enrichVideoMetadata(item)
            _selectedMediaDetail.value = enriched
        }
    }

    fun closeMediaDetail() {
        _selectedMediaDetail.value = null
    }

    fun deleteMedia(item: ZenyuMediaItem, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val deleted = mediaRepository.deleteMedia(item.uri)
            if (deleted) {
                if (_selectedMediaDetail.value?.id == item.id) {
                    _selectedMediaDetail.value = null
                }
                refreshGallery()
                showStatusToast("Deleted ${item.displayName}")
            } else {
                showStatusToast("Could not delete media")
            }
            onDone(deleted)
        }
    }

    fun exportMediaCopy(sourceUri: Uri, destinationUri: Uri) {
        viewModelScope.launch {
            val ok = mediaRepository.copyUriToDestination(sourceUri, destinationUri)
            showStatusToast(if (ok) "Saved copy to chosen folder" else "Export failed")
        }
    }

    // Stabilization & Settings mutations
    fun toggleStabilization() {
        viewModelScope.launch {
            settingsRepository.setStabilizationEnabled(!settings.value.stabilizationEnabled)
        }
    }

    fun setStabilizationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setStabilizationEnabled(enabled) }
    }

    fun setStabilizationMode(mode: StabilizationMode) {
        viewModelScope.launch { settingsRepository.setStabilizationMode(mode) }
    }

    fun setStabilizationStrength(strength: Float) {
        viewModelScope.launch { settingsRepository.setStabilizationStrength(strength) }
    }

    fun setStabilizationSmoothing(smoothing: Float) {
        viewModelScope.launch { settingsRepository.setStabilizationSmoothing(smoothing) }
    }

    fun setMaxCropScale(scale: Float) {
        viewModelScope.launch { settingsRepository.setMaxCropScale(scale) }
    }

    fun setMaxCropMarginPercent(marginPercent: Float) {
        val scale = DynamicCropEngine.marginPercentToCropScale(marginPercent)
        setMaxCropScale(scale)
    }

    fun setCropGuardEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCropGuardEnabled(enabled) }
    }

    fun setShowHorizonOverlay(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowHorizonOverlay(show) }
    }

    fun setShowGridOverlay(show: Boolean) {
        viewModelScope.launch { settingsRepository.setShowGridOverlay(show) }
    }

    fun setAutoFocusEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoFocusEnabled(enabled) }
    }

    fun setRecordAudio(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRecordAudio(enabled) }
    }

    fun setDefaultResolution(option: VideoResolutionOption) {
        viewModelScope.launch {
            settingsRepository.setDefaultResolution(option)
            if (!_cameraState.value.isRecording) {
                _cameraState.value = _cameraState.value.copy(selectedResolution = option)
            }
        }
    }

    fun setDefaultFps(option: VideoFpsOption) {
        viewModelScope.launch {
            settingsRepository.setDefaultFps(option)
            if (!_cameraState.value.isRecording) {
                _cameraState.value = _cameraState.value.copy(selectedFps = option)
            }
        }
    }

    fun setHighSensitivitySensorRate(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHighSensitivitySensorRate(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun calibrateSensors() {
        sensorFusionEngine.calibrate()
        showStatusToast("Gyroscope calibrated to true level")
    }

    fun resetCalibration() {
        sensorFusionEngine.resetCalibration()
        showStatusToast("Sensor calibration reset")
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepository.resetAll()
            sensorFusionEngine.resetCalibration()
            showStatusToast("Settings restored to defaults")
        }
    }

    override fun onCleared() {
        super.onCleared()
        sensorFusionEngine.stop()
        surfaceProcessor.release()
    }
}
