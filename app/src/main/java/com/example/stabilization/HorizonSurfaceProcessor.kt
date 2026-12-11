package com.example.stabilization

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import com.example.sensor.SensorFusionEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * CameraX SurfaceProcessor backed by EGL14 + OpenGL ES 2.0.
 * Processes camera frames once and renders Dynamic-Crop-protected Horizon Lock output
 * simultaneously to both Preview and VideoCapture (MediaCodec Recorder) surfaces.
 */
class HorizonSurfaceProcessor(
    private val sensorFusionEngine: SensorFusionEngine,
) : SurfaceProcessor, SurfaceTexture.OnFrameAvailableListener {

    private data class OutputTarget(
        val surfaceOutput: SurfaceOutput,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int,
        val cropEngine: DynamicCropEngine = DynamicCropEngine(),
    )

    private val glThread = HandlerThread("ZenyuHorizonGL").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val glExecutor: Executor = Executor { runnable -> glHandler.post(runnable) }

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private val renderer = HorizonLockGlRenderer()
    private var activeOesTextureId: Int = -1
    private var activeInputSurfaceTexture: SurfaceTexture? = null

    private val outputTargets = LinkedHashMap<SurfaceOutput, OutputTarget>()
    private val cameraTexMatrix = FloatArray(16)
    private val outputTexMatrix = FloatArray(16)

    @Volatile
    var maxCropScale: Float = DynamicCropEngine.DEFAULT_MAX_CROP_SCALE

    @Volatile
    var cropGuardEnabled: Boolean = true

    @Volatile
    var isFrontCamera: Boolean = false

    @Volatile
    private var isReleased = false

    private val _frameMetrics = MutableStateFlow(StabilizationFrameMetrics())
    val frameMetrics: StateFlow<StabilizationFrameMetrics> = _frameMetrics.asStateFlow()

    private val _activeFrameDimensions = MutableStateFlow(Pair(1080, 1920))
    val activeFrameDimensions: StateFlow<Pair<Int, Int>> = _activeFrameDimensions.asStateFlow()

    private var lastFrameTsNs = 0L
    private var lastMetricsEmitNs = 0L

    init {
        glHandler.post { initEgl() }
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (isReleased) {
            request.willNotProvideSurface()
            return
        }
        glHandler.post {
            if (isReleased) {
                request.willNotProvideSurface()
                return@post
            }
            ensureEglInitialized()
            makeCurrentPbuffer()

            val texId = renderer.createOesTexture()
            val resolution = request.resolution
            val st = SurfaceTexture(texId).apply {
                setDefaultBufferSize(resolution.width, resolution.height)
                setOnFrameAvailableListener(this@HorizonSurfaceProcessor, glHandler)
            }
            val surface = Surface(st)
            activeOesTextureId = texId
            activeInputSurfaceTexture = st

            request.provideSurface(surface, glExecutor) {
                st.setOnFrameAvailableListener(null)
                st.release()
                surface.release()
                if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                    makeCurrentPbuffer()
                    GLES20.glDeleteTextures(1, intArrayOf(texId), 0)
                }
                if (activeInputSurfaceTexture === st) {
                    activeInputSurfaceTexture = null
                }
                if (activeOesTextureId == texId) {
                    activeOesTextureId = -1
                }
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (isReleased) {
            surfaceOutput.close()
            return
        }
        glHandler.post {
            if (isReleased) {
                surfaceOutput.close()
                return@post
            }
            ensureEglInitialized()
            val surface = surfaceOutput.getSurface(glExecutor) {
                removeOutputTarget(surfaceOutput)
            }
            val eglSurface = createWindowSurface(surface)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                surfaceOutput.close()
                return@post
            }
            val queriedW = querySurfaceDim(eglSurface, EGL14.EGL_WIDTH)
            val queriedH = querySurfaceDim(eglSurface, EGL14.EGL_HEIGHT)
            val width = if (queriedW > 0) queriedW else surfaceOutput.size.width
            val height = if (queriedH > 0) queriedH else surfaceOutput.size.height

            outputTargets[surfaceOutput] = OutputTarget(
                surfaceOutput = surfaceOutput,
                eglSurface = eglSurface,
                width = width,
                height = height,
            )
            if (width > 0 && height > 0) {
                _activeFrameDimensions.value = Pair(width, height)
            }
        }
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
        if (isReleased || surfaceTexture !== activeInputSurfaceTexture) return
        val texId = activeOesTextureId
        if (texId == -1) return

        makeCurrentPbuffer()
        try {
            surfaceTexture.updateTexImage()
        } catch (_: Exception) {
            return
        }
        val frameTsNs = surfaceTexture.timestamp
        val dtSec = if (lastFrameTsNs > 0L && frameTsNs > lastFrameTsNs) {
            ((frameTsNs - lastFrameTsNs) * 1e-9f).coerceIn(0.001f, 0.25f)
        } else {
            1f / 30f
        }
        lastFrameTsNs = frameTsNs

        surfaceTexture.getTransformMatrix(cameraTexMatrix)

        val compensationRad = sensorFusionEngine.getCompensationForTimestamp(frameTsNs)
        val stabEnabled = sensorFusionEngine.stabilizationEnabled
        val frontCam = isFrontCamera
        var latestMetrics: StabilizationFrameMetrics? = null
        var reportedDims: Pair<Int, Int>? = null

        for ((_, target) in outputTargets) {
            if (!EGL14.eglMakeCurrent(eglDisplay, target.eglSurface, target.eglSurface, eglContext)) {
                continue
            }
            target.surfaceOutput.updateTransformMatrix(outputTexMatrix, cameraTexMatrix)

            val isVideoTarget = (target.surfaceOutput.targets and CameraEffect.VIDEO_CAPTURE) != 0
            val isPreviewTarget = (target.surfaceOutput.targets and CameraEffect.PREVIEW) != 0

            // Front camera Preview is mirrored horizontally by CameraX (matches rear screen orientation),
            // whereas unmirrored front VideoCapture requires opposite compensation sign.
            val isUnmirroredFrontVideo = frontCam && isVideoTarget && !isPreviewTarget
            val targetCompensation = if (isUnmirroredFrontVideo) -compensationRad else compensationRad

            val drawW = querySurfaceDim(target.eglSurface, EGL14.EGL_WIDTH).let {
                if (it > 0) it else target.width
            }
            val drawH = querySurfaceDim(target.eglSurface, EGL14.EGL_HEIGHT).let {
                if (it > 0) it else target.height
            }

            val eval = target.cropEngine.evaluate(
                requestedCompensationRad = targetCompensation,
                frameWidth = drawW,
                frameHeight = drawH,
                userMaxCropScale = maxCropScale,
                cropGuardEnabled = cropGuardEnabled,
                stabilizationEnabled = stabEnabled,
                dtSec = dtSec,
            )

            renderer.drawFrame(
                oesTextureId = texId,
                cameraTransformMatrix = outputTexMatrix,
                viewportWidth = drawW,
                viewportHeight = drawH,
                appliedCompensationRad = eval.appliedCompensationRad,
                appliedCropScale = eval.appliedCropScale,
            )

            if (isPreviewTarget || latestMetrics == null) {
                latestMetrics = if (isUnmirroredFrontVideo) {
                    eval.metrics.copy(
                        appliedRotationDeg = -eval.metrics.appliedRotationDeg,
                        requestedRotationDeg = -eval.metrics.requestedRotationDeg,
                    )
                } else {
                    eval.metrics
                }
            }
            if ((isVideoTarget || reportedDims == null) && drawW > 0 && drawH > 0) {
                reportedDims = Pair(drawW, drawH)
            }
            EGLExt.eglPresentationTimeANDROID(eglDisplay, target.eglSurface, frameTsNs)
            EGL14.eglSwapBuffers(eglDisplay, target.eglSurface)
        }

        makeCurrentPbuffer()

        if (frameTsNs - lastMetricsEmitNs >= 32_000_000L || lastMetricsEmitNs == 0L) {
            lastMetricsEmitNs = frameTsNs
            latestMetrics?.let { _frameMetrics.value = it }
            reportedDims?.let {
                if (_activeFrameDimensions.value != it) {
                    _activeFrameDimensions.value = it
                }
            }
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        glHandler.post {
            outputTargets.keys.toList().forEach { removeOutputTarget(it) }
            activeInputSurfaceTexture?.setOnFrameAvailableListener(null)
            activeInputSurfaceTexture = null
            if (activeOesTextureId != -1) {
                GLES20.glDeleteTextures(1, intArrayOf(activeOesTextureId), 0)
                activeOesTextureId = -1
            }
            renderer.release()
            releaseEgl()
            glThread.quitSafely()
        }
    }

    private fun querySurfaceDim(eglSurface: EGLSurface, attribute: Int): Int {
        val out = IntArray(1)
        return if (EGL14.eglQuerySurface(eglDisplay, eglSurface, attribute, out, 0)) out[0] else -1
    }

    private fun removeOutputTarget(surfaceOutput: SurfaceOutput) {
        val target = outputTargets.remove(surfaceOutput)
        if (target != null && eglDisplay != EGL14.EGL_NO_DISPLAY) {
            makeCurrentPbuffer()
            EGL14.eglDestroySurface(eglDisplay, target.eglSurface)
        }
        try {
            surfaceOutput.close()
        } catch (_: Exception) {
        }
    }

    private fun ensureEglInitialized() {
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            initEgl()
        }
    }

    private fun initEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) return
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        eglConfig = configs[0]

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE,
        )
        eglContext = EGL14.eglCreateContext(
            eglDisplay,
            eglConfig,
            EGL14.EGL_NO_CONTEXT,
            contextAttribs,
            0,
        )

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE,
        )
        pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        makeCurrentPbuffer()
        renderer.initProgram()
    }

    private fun createWindowSurface(surface: Surface): EGLSurface {
        val config = eglConfig ?: return EGL14.EGL_NO_SURFACE
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        return EGL14.eglCreateWindowSurface(eglDisplay, config, surface, surfaceAttribs, 0)
    }

    private fun makeCurrentPbuffer() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && pbufferSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)
        }
    }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT,
            )
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
                pbufferSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }
}
