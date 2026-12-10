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
 * Processes camera frames once and renders stabilized output simultaneously
 * to both Preview and VideoCapture (MediaCodec Recorder) surfaces.
 */
class HorizonSurfaceProcessor(
    private val sensorFusionEngine: SensorFusionEngine,
) : SurfaceProcessor, SurfaceTexture.OnFrameAvailableListener {

    private data class OutputTarget(
        val surfaceOutput: SurfaceOutput,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int,
    )

    private val glThread = HandlerThread("ZenyuHorizonGL").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val glExecutor: Executor = Executor { runnable -> glHandler.post(runnable) }

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private val renderer = HorizonLockGlRenderer()
    private var oesTextureId: Int = -1
    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null

    private val outputTargets = LinkedHashMap<SurfaceOutput, OutputTarget>()
    private val cameraTexMatrix = FloatArray(16)
    private val outputTexMatrix = FloatArray(16)

    @Volatile
    var maxCropScale: Float = 1.42f

    @Volatile
    var cropGuardEnabled: Boolean = true

    @Volatile
    private var isReleased = false

    private val _frameMetrics = MutableStateFlow(StabilizationFrameMetrics())
    val frameMetrics: StateFlow<StabilizationFrameMetrics> = _frameMetrics.asStateFlow()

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
            if (oesTextureId == -1) {
                oesTextureId = renderer.createOesTexture()
            }
            val resolution = request.resolution
            val st = SurfaceTexture(oesTextureId).apply {
                setDefaultBufferSize(resolution.width, resolution.height)
                setOnFrameAvailableListener(this@HorizonSurfaceProcessor, glHandler)
            }
            val surface = Surface(st)
            inputSurfaceTexture = st
            inputSurface = surface

            request.provideSurface(surface, glExecutor) {
                st.setOnFrameAvailableListener(null)
                st.release()
                surface.release()
                if (inputSurfaceTexture === st) inputSurfaceTexture = null
                if (inputSurface === surface) inputSurface = null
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
            outputTargets[surfaceOutput] = OutputTarget(
                surfaceOutput = surfaceOutput,
                eglSurface = eglSurface,
                width = surfaceOutput.size.width,
                height = surfaceOutput.size.height,
            )
        }
    }

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
        if (isReleased) return
        makeCurrentPbuffer()
        try {
            surfaceTexture.updateTexImage()
        } catch (_: Exception) {
            return
        }
        val frameTsNs = surfaceTexture.timestamp
        surfaceTexture.getTransformMatrix(cameraTexMatrix)

        val compensationRad = sensorFusionEngine.getCompensationForTimestamp(frameTsNs)
        var latestMetrics = StabilizationFrameMetrics()

        for ((_, target) in outputTargets) {
            if (!EGL14.eglMakeCurrent(eglDisplay, target.eglSurface, target.eglSurface, eglContext)) {
                continue
            }
            target.surfaceOutput.updateTransformMatrix(outputTexMatrix, cameraTexMatrix)
            latestMetrics = renderer.drawFrame(
                oesTextureId = oesTextureId,
                cameraTransformMatrix = outputTexMatrix,
                viewportWidth = target.width,
                viewportHeight = target.height,
                compensationRad = compensationRad,
                maxCropScale = maxCropScale,
                cropGuardEnabled = cropGuardEnabled,
            )
            EGLExt.eglPresentationTimeANDROID(eglDisplay, target.eglSurface, frameTsNs)
            EGL14.eglSwapBuffers(eglDisplay, target.eglSurface)
        }

        makeCurrentPbuffer()

        if (frameTsNs - lastMetricsEmitNs >= 32_000_000L || lastMetricsEmitNs == 0L) {
            lastMetricsEmitNs = frameTsNs
            _frameMetrics.value = latestMetrics
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        glHandler.post {
            outputTargets.keys.toList().forEach { removeOutputTarget(it) }
            inputSurfaceTexture?.setOnFrameAvailableListener(null)
            inputSurfaceTexture?.release()
            inputSurface?.release()
            inputSurfaceTexture = null
            inputSurface = null

            if (oesTextureId != -1) {
                GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
                oesTextureId = -1
            }
            renderer.release()
            releaseEgl()
            glThread.quitSafely()
        }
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
