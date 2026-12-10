package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.provider.MediaStore
import android.util.Range
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.MediaType
import com.example.data.VideoFpsOption
import com.example.data.VideoResolutionOption
import com.example.sensor.SensorTelemetryState
import com.example.stabilization.HorizonSurfaceProcessor
import com.example.stabilization.StabilizationFrameMetrics
import com.example.ui.components.ClayButton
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
import com.example.ui.theme.ZenyuViewfinderBackdrop
import com.example.ui.theme.ZenyuWhite
import com.example.viewmodel.CaptureMode
import com.example.viewmodel.ZenyuViewModel
import java.util.Locale
import kotlin.math.abs

private class ZenyuHorizonCameraEffect(
    processor: HorizonSurfaceProcessor,
    errorConsumer: (Throwable) -> Unit,
) : CameraEffect(
    PREVIEW or VIDEO_CAPTURE,
    processor.glExecutor,
    processor,
    { error -> errorConsumer(error) },
)

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
@Composable
fun CameraStudioScreen(
    viewModel: ZenyuViewModel,
    onOpenGallery: () -> Unit,
    onOpenStabilization: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val cameraState by viewModel.cameraState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val frameMetrics by viewModel.frameMetrics.collectAsStateWithLifecycle()
    val galleryItems by viewModel.galleryItems.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    // Bind camera objects
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureUseCase by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCaptureUseCase by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var retryCounter by remember { mutableStateOf(0) }

    // Synchronize zoom ratio smoothly
    LaunchedEffect(cameraState.zoomRatio, boundCamera) {
        boundCamera?.cameraControl?.setZoomRatio(cameraState.zoomRatio)
    }

    // Synchronize flash mode on ImageCapture
    LaunchedEffect(cameraState.flashMode, imageCaptureUseCase) {
        imageCaptureUseCase?.flashMode = cameraState.flashMode
    }

    // Rebind CameraX whenever lens, resolution, FPS, permission, or retryCounter changes
    DisposableEffect(
        hasCameraPermission,
        previewView,
        cameraState.isRearCamera,
        cameraState.selectedResolution,
        cameraState.selectedFps,
        retryCounter,
    ) {
        if (!hasCameraPermission || previewView == null) {
            onDispose { }
        } else {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            var isDisposed = false

            cameraProviderFuture.addListener({
                if (isDisposed) return@addListener
                val pv = previewView ?: return@addListener
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val hasBack = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val hasFront = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)

                    if (!hasBack && !hasFront) {
                        viewModel.updateCameraHardwareCapabilities(
                            hasBack = false,
                            hasFront = false,
                            hasFlash = false,
                            minZoom = 1f,
                            maxZoom = 1f,
                            supportedResolutions = emptyList(),
                            supports60Fps = false,
                            gpuEffectActive = false,
                            cameraBound = false,
                            error = "No camera hardware detected on this device.",
                        )
                        return@addListener
                    }

                    val selector = when {
                        cameraState.isRearCamera && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                        !cameraState.isRearCamera && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                        hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                        else -> CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val camInfo = cameraProvider.getCameraInfo(selector)
                    val videoCaps = Recorder.getVideoCapabilities(camInfo)
                    val supportedQualities = videoCaps.getSupportedQualities(
                        androidx.camera.core.DynamicRange.SDR
                    )
                    val supportedRes = buildList {
                        if (supportedQualities.contains(Quality.HD)) add(VideoResolutionOption.HD_720P)
                        if (supportedQualities.contains(Quality.FHD)) add(VideoResolutionOption.FHD_1080P)
                        if (supportedQualities.contains(Quality.UHD)) add(VideoResolutionOption.UHD_2160P)
                    }.ifEmpty { listOf(VideoResolutionOption.FHD_1080P, VideoResolutionOption.HD_720P) }

                    val supports60 = try {
                        val c2Info = Camera2CameraInfo.from(camInfo)
                        val ranges = c2Info.getCameraCharacteristic(
                            CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
                        )
                        ranges?.any { it.upper >= 60 } ?: false
                    } catch (_: Exception) {
                        false
                    }

                    val targetFps = if (supports60 && cameraState.selectedFps == VideoFpsOption.FPS_60) {
                        60
                    } else {
                        30
                    }

                    val previewBuilder = Preview.Builder()
                    try {
                        Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(
                            android.hardware.camera2.CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                            Range(targetFps, targetFps),
                        )
                    } catch (_: Exception) {
                    }
                    val preview = previewBuilder.build().apply {
                        surfaceProvider = pv.surfaceProvider
                    }

                    val desiredQuality = when (cameraState.selectedResolution) {
                        VideoResolutionOption.HD_720P -> Quality.HD
                        VideoResolutionOption.FHD_1080P -> Quality.FHD
                        VideoResolutionOption.UHD_2160P -> Quality.UHD
                    }
                    val qualitySelector = QualitySelector.from(
                        desiredQuality,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
                    )
                    val recorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()

                    val videoCapture = VideoCapture.Builder(recorder)
                        .setTargetFrameRate(Range(targetFps, targetFps))
                        .build()

                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(cameraState.flashMode)
                        .build()

                    cameraProvider.unbindAll()

                    var gpuActive = true
                    val camera = try {
                        val effect = ZenyuHorizonCameraEffect(viewModel.surfaceProcessor) {
                            gpuActive = false
                        }
                        val group = UseCaseGroup.Builder()
                            .addUseCase(preview)
                            .addUseCase(videoCapture)
                            .addUseCase(imageCapture)
                            .addEffect(effect)
                            .build()
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, group)
                    } catch (_: Exception) {
                        // Graceful fallback if device HAL rejects CameraEffect on one use case
                        gpuActive = false
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            videoCapture,
                            imageCapture,
                        )
                    }

                    boundCamera = camera
                    imageCaptureUseCase = imageCapture
                    videoCaptureUseCase = videoCapture

                    val zoomState = camera.cameraInfo.zoomState.value
                    val displayRot = pv.display?.rotation ?: Surface.ROTATION_0
                    viewModel.updateDisplayRotation(displayRot)

                    viewModel.updateCameraHardwareCapabilities(
                        hasBack = hasBack,
                        hasFront = hasFront,
                        hasFlash = camera.cameraInfo.hasFlashUnit(),
                        minZoom = zoomState?.minZoomRatio ?: 1f,
                        maxZoom = (zoomState?.maxZoomRatio ?: 4f).coerceAtMost(8f),
                        supportedResolutions = supportedRes,
                        supports60Fps = supports60,
                        gpuEffectActive = gpuActive,
                        cameraBound = true,
                        error = null,
                    )
                } catch (e: Exception) {
                    viewModel.updateCameraHardwareCapabilities(
                        hasBack = true,
                        hasFront = false,
                        hasFlash = false,
                        minZoom = 1f,
                        maxZoom = 1f,
                        supportedResolutions = listOf(VideoResolutionOption.FHD_1080P),
                        supports60Fps = false,
                        gpuEffectActive = false,
                        cameraBound = false,
                        error = e.localizedMessage ?: "Unable to initialize camera pipeline.",
                    )
                }
            }, mainExecutor)

            onDispose {
                isDisposed = true
                try {
                    activeRecording?.stop()
                } catch (_: Exception) {
                }
                activeRecording = null
            }
        }
    }

    fun takePhoto() {
        val ic = imageCaptureUseCase ?: return
        if (cameraState.isCapturingPhoto || cameraState.isRecording) return
        viewModel.setCapturingPhoto(true)
        ic.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rot = image.imageInfo.rotationDegrees.toFloat()
                    val bmp = imageProxyToBitmap(image)
                    image.close()
                    if (bmp != null) {
                        viewModel.processAndSaveCapturedPhoto(bmp, rot) {}
                    } else {
                        viewModel.setCapturingPhoto(false)
                        viewModel.showStatusToast("Failed to decode captured image")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    viewModel.setCapturingPhoto(false)
                    viewModel.showStatusToast("Capture failed: ${exception.message ?: "Error"}")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun toggleVideoRecording() {
        val currentRec = activeRecording
        if (currentRec != null) {
            currentRec.stop()
            activeRecording = null
            return
        }

        val vc = videoCaptureUseCase ?: return
        val fileName = viewModel.generateVideoFileName()
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        )
            .setContentValues(viewModel.mediaRepository.buildVideoContentValues(fileName))
            .build()

        var pending = vc.output.prepareRecording(context, outputOptions)
        if (settings.recordAudio && hasAudioPermission) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    viewModel.setRecordingActive(true)
                }
                is VideoRecordEvent.Finalize -> {
                    viewModel.setRecordingActive(false)
                    activeRecording = null
                    if (!event.hasError()) {
                        viewModel.showStatusToast("Video saved to Gallery")
                        viewModel.refreshGallery()
                    } else {
                        viewModel.showStatusToast("Recording error (${event.error})")
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("camera_studio_screen"),
    ) {
        // Top Studio Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Brand Pill + Sensor Status
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(ZenyuSurface)
                    .border(1.dp, ZenyuWhite.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenStabilization)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("header_sensor_pill"),
            ) {
                ZenyuIcon(size = 24.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "ZENYU 静宇",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = ZenyuText,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val dotColor = when {
                            !settings.stabilizationEnabled -> ZenyuSecondaryText
                            telemetry.capabilities.full360Accurate -> ZenyuPrimary
                            telemetry.capabilities.hasAccelerometer -> ZenyuAmber
                            else -> ZenyuDanger
                        }
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (settings.stabilizationEnabled) {
                                telemetry.statusLabel
                            } else {
                                "Stabilization Off"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = ZenyuSecondaryText,
                        )
                    }
                }
            }

            // Right Action Buttons: Flash & Camera Flip
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (cameraState.hasFlashUnit) {
                    ClayButton(
                        onClick = { viewModel.cycleFlashMode() },
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(10.dp),
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("flash_toggle_button"),
                    ) {
                        val flashIcon = when (cameraState.flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                            else -> Icons.Rounded.FlashOff
                        }
                        Icon(
                            imageVector = flashIcon,
                            contentDescription = "Toggle flash",
                            tint = if (cameraState.flashMode == ImageCapture.FLASH_MODE_OFF) {
                                ZenyuDeepOlive
                            } else {
                                ZenyuAmber
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                ClayButton(
                    onClick = { viewModel.toggleCameraLens() },
                    enabled = !cameraState.isRecording && cameraState.hasFrontCamera && cameraState.hasBackCamera,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(10.dp),
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("switch_camera_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch front and rear camera",
                        tint = ZenyuDeepOlive,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Main Viewfinder Area (Occupies largest visual area)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(ZenyuViewfinderBackdrop)
                .border(1.5.dp, ZenyuWhite.copy(alpha = 0.65f), RoundedCornerShape(28.dp))
                .pointerInput(cameraState.minZoomRatio, cameraState.maxZoomRatio) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (zoomChange != 1f) {
                            viewModel.setZoomRatio(cameraState.zoomRatio * zoomChange)
                        }
                    }
                },
        ) {
            when {
                !hasCameraPermission -> {
                    CameraPermissionCard(
                        onRequestPermission = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    Manifest.permission.RECORD_AUDIO,
                                )
                            )
                        }
                    )
                }

                cameraState.cameraError != null -> {
                    CameraUnavailableCard(
                        error = cameraState.cameraError!!,
                        onRetry = { retryCounter++ },
                    )
                }

                else -> {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }.also { previewView = it }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Live Horizon Level Indicator Overlay
                    if (settings.showHorizonOverlay) {
                        HorizonLevelOverlay(
                            telemetry = telemetry,
                            frameMetrics = frameMetrics,
                            stabilizationEnabled = settings.stabilizationEnabled,
                            modeShortLabel = settings.stabilizationMode.shortTitle,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Top-center Recording Timer or GPU Pipeline Pill
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (cameraState.isRecording) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ZenyuText.copy(alpha = 0.78f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("recording_timer_pill"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ZenyuDanger)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = formatDurationMs(cameraState.recordingDurationMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ZenyuWhite,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${cameraState.selectedResolution.shortLabel} • ${cameraState.selectedFps.fps}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ZenyuMint,
                                )
                            }
                        } else {
                            // Subtle pipeline & mode readout pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ZenyuText.copy(alpha = 0.52f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = if (cameraState.gpuEffectActive) {
                                        "GPU HORIZON • ${settings.stabilizationMode.shortTitle}"
                                    } else {
                                        "CAMERA READY • ${settings.stabilizationMode.shortTitle}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ZenyuMint,
                                )
                            }
                        }

                        // Margin Warning Banner when requested tilt correction exceeds crop margin
                        AnimatedVisibility(
                            visible = settings.stabilizationEnabled && frameMetrics.marginExceeded,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ZenyuAmber.copy(alpha = 0.92f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("margin_warning_banner"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Margin limit warning",
                                    tint = ZenyuText,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Crop Margin Limit (${String.format(Locale.US, "%.2f", frameMetrics.requiredCropScale)}×)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ZenyuText,
                                )
                            }
                        }
                    }

                    // Bottom Viewfinder Overlay: Resolution/FPS + Zoom Pills
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Resolution & FPS selectors (Video mode)
                        if (cameraState.captureMode == CaptureMode.VIDEO && !cameraState.isRecording) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ZenyuText.copy(alpha = 0.56f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                cameraState.supportedResolutions.forEach { res ->
                                    val selected = cameraState.selectedResolution == res
                                    Text(
                                        text = res.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) ZenyuText else ZenyuWhite,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) ZenyuMint else Color.Transparent)
                                            .clickable { viewModel.setResolution(res) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("res_chip_${res.id}"),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(14.dp)
                                        .background(ZenyuWhite.copy(alpha = 0.3f))
                                )
                                VideoFpsOption.entries.forEach { fps ->
                                    val supported = fps == VideoFpsOption.FPS_30 || cameraState.supports60Fps
                                    if (supported) {
                                        val selected = cameraState.selectedFps == fps
                                        Text(
                                            text = "${fps.fps} FPS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) ZenyuText else ZenyuWhite,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) ZenyuAmber else Color.Transparent)
                                                .clickable { viewModel.setFps(fps) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .testTag("fps_chip_${fps.fps}"),
                                        )
                                    }
                                }
                            }
                        }

                        // Zoom Control Chips
                        val zoomSteps = remember(cameraState.minZoomRatio, cameraState.maxZoomRatio) {
                            buildList {
                                if (cameraState.minZoomRatio < 0.85f) add(cameraState.minZoomRatio)
                                add(1.0f)
                                if (cameraState.maxZoomRatio >= 2.0f) add(2.0f)
                                if (cameraState.maxZoomRatio >= 3.0f) add(3.0f)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(ZenyuText.copy(alpha = 0.56f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            zoomSteps.forEach { z ->
                                val isCurrent = abs(cameraState.zoomRatio - z) < 0.15f
                                val label = if (z < 1f) {
                                    String.format(Locale.US, "%.1fx", z)
                                } else {
                                    "${z.toInt()}x"
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) ZenyuText else ZenyuWhite,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isCurrent) ZenyuSurface else Color.Transparent)
                                        .clickable { viewModel.setZoomRatio(z) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }

                    // Status toast overlay
                    androidx.compose.animation.AnimatedVisibility(
                        visible = cameraState.statusToast != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(ZenyuText.copy(alpha = 0.82f))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = cameraState.statusToast ?: "",
                                style = MaterialTheme.typography.labelLarge,
                                color = ZenyuSurface,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Tactile Clay Control Deck
        ClaySurface(
            cornerRadius = 26.dp,
            elevation = 8.dp,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Capture Mode Switcher (PHOTO / VIDEO)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CaptureMode.entries.forEach { mode ->
                        val active = cameraState.captureMode == mode
                        Text(
                            text = mode.name,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 1.2.sp,
                            ),
                            color = if (active) ZenyuDeepOlive else ZenyuSecondaryText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) ZenyuMint.copy(alpha = 0.5f) else Color.Transparent)
                                .clickable(enabled = !cameraState.isRecording) {
                                    viewModel.setCaptureMode(mode)
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("capture_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Main Shutter Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Latest Gallery Thumbnail
                    val latestItem = galleryItems.firstOrNull()
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ZenyuBackground)
                            .border(1.5.dp, ZenyuWhite, RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenGallery)
                            .testTag("camera_gallery_shortcut"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (latestItem != null && latestItem.mediaType == MediaType.PHOTO) {
                            AsyncImage(
                                model = latestItem.uri,
                                contentDescription = "Open latest media in gallery",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Open gallery",
                                tint = ZenyuDeepOlive,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // Center: Prominent Circular One-Handed Capture / Record Button
                    ShutterClayButton(
                        isVideoMode = cameraState.captureMode == CaptureMode.VIDEO,
                        isRecording = cameraState.isRecording,
                        isCapturingPhoto = cameraState.isCapturingPhoto,
                        enabled = hasCameraPermission && cameraState.cameraBound,
                        onClick = {
                            if (cameraState.captureMode == CaptureMode.PHOTO) {
                                takePhoto()
                            } else {
                                toggleVideoRecording()
                            }
                        },
                    )

                    // Right: Quick Horizon Lock Toggle
                    ClayButton(
                        onClick = { viewModel.toggleStabilization() },
                        cornerRadius = 18.dp,
                        containerColor = if (settings.stabilizationEnabled) {
                            ZenyuMint.copy(alpha = 0.55f)
                        } else {
                            ZenyuBackground
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .size(width = 64.dp, height = 52.dp)
                            .testTag("quick_horizon_lock_toggle"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (settings.stabilizationEnabled) {
                                    Icons.Rounded.Lock
                                } else {
                                    Icons.Rounded.LockOpen
                                },
                                contentDescription = "Toggle Horizon Lock",
                                tint = if (settings.stabilizationEnabled) ZenyuDeepOlive else ZenyuSecondaryText,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (settings.stabilizationEnabled) {
                                    settings.stabilizationMode.shortTitle
                                } else {
                                    "OFF"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (settings.stabilizationEnabled) ZenyuDeepOlive else ZenyuSecondaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShutterClayButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isCapturingPhoto: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 10.dp else 28.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_corner",
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 26.dp else 50.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_size",
    )
    val innerColor by animateColorAsState(
        targetValue = when {
            isRecording -> ZenyuDanger
            isVideoMode -> ZenyuAmber
            else -> ZenyuDeepOlive
        },
        label = "shutter_color",
    )

    Box(
        modifier = Modifier
            .size(72.dp)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(ZenyuSurface)
            .border(2.dp, ZenyuWhite, CircleShape)
            .clickable(enabled = enabled && !isCapturingPhoto, onClick = onClick)
            .semantics {
                contentDescription = if (isVideoMode) {
                    if (isRecording) "Stop recording" else "Start recording"
                } else {
                    "Capture photo"
                }
            }
            .testTag("shutter_button"),
        contentAlignment = Alignment.Center,
    ) {
        if (isCapturingPhoto) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = ZenyuPrimary,
                strokeWidth = 3.dp,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCorner))
                    .background(if (enabled) innerColor else innerColor.copy(alpha = 0.4f))
            )
        }
    }
}

@Composable
private fun HorizonLevelOverlay(
    telemetry: SensorTelemetryState,
    frameMetrics: StabilizationFrameMetrics,
    stabilizationEnabled: Boolean,
    modeShortLabel: String,
    modifier: Modifier = Modifier,
) {
    val residualAngle = if (stabilizationEnabled) {
        // Output image is already horizon-locked; show true residual deviation using unwrapped roll
        telemetry.unwrappedRollDegrees + telemetry.compensationDegrees
    } else {
        telemetry.unwrappedRollDegrees
    }
    val animatedAngle by animateFloatAsState(
        targetValue = residualAngle,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "overlay_horizon_angle",
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val span = size.minDimension * 0.28f
            val isLevel = abs(residualAngle % 360f) < 2.5f

            // Fixed center crosshair
            drawCircle(
                color = ZenyuWhite.copy(alpha = 0.45f),
                radius = 5.dp.toPx(),
                center = Offset(cx, cy),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()),
            )

            // Horizon reference line
            val lineColor = when {
                frameMetrics.marginExceeded && stabilizationEnabled -> ZenyuAmber
                isLevel && stabilizationEnabled -> ZenyuMint
                else -> ZenyuWhite.copy(alpha = 0.85f)
            }

            rotate(degrees = -animatedAngle, pivot = Offset(cx, cy)) {
                drawLine(
                    color = lineColor,
                    start = Offset(cx - span, cy),
                    end = Offset(cx - 14.dp.toPx(), cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = lineColor,
                    start = Offset(cx + 14.dp.toPx(), cy),
                    end = Offset(cx + span, cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Compact numeric roll badge right under crosshair
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ZenyuText.copy(alpha = 0.48f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (stabilizationEnabled) {
                    "LOCK $modeShortLabel • TILT ${String.format(Locale.US, "%+.1f°", telemetry.rollDegrees)}"
                } else {
                    "TILT ${String.format(Locale.US, "%+.1f°", telemetry.rollDegrees)}"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (stabilizationEnabled) ZenyuMint else ZenyuSurface,
            )
        }
    }
}

@Composable
private fun CameraPermissionCard(
    onRequestPermission: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        ClaySurface(
            cornerRadius = 28.dp,
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Camera permission needed",
                    tint = ZenyuPrimary,
                    modifier = Modifier.size(44.dp),
                )
                Text(
                    text = "Camera Access Required",
                    style = MaterialTheme.typography.titleLarge,
                    color = ZenyuText,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "ZENYU needs camera access for live Horizon Lock stabilization and microphone access to capture audio in recorded video.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZenyuSecondaryText,
                    textAlign = TextAlign.Center,
                )
                ClayButton(
                    onClick = onRequestPermission,
                    containerColor = ZenyuPrimary,
                    modifier = Modifier.testTag("grant_camera_permission_button"),
                ) {
                    Text(
                        text = "Grant Camera Permission",
                        style = MaterialTheme.typography.labelLarge,
                        color = ZenyuWhite,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraUnavailableCard(
    error: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenyuBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        ClaySurface(
            cornerRadius = 28.dp,
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Camera unavailable",
                    tint = ZenyuAmber,
                    modifier = Modifier.size(42.dp),
                )
                Text(
                    text = "Camera Unavailable",
                    style = MaterialTheme.typography.titleLarge,
                    color = ZenyuText,
                )
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZenyuSecondaryText,
                    textAlign = TextAlign.Center,
                )
                ClayButton(
                    onClick = onRetry,
                    containerColor = ZenyuPrimary,
                    modifier = Modifier.testTag("retry_camera_button"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = ZenyuWhite,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Retry Camera",
                            style = MaterialTheme.typography.labelLarge,
                            color = ZenyuWhite,
                        )
                    }
                }
            }
        }
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    return try {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
