package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sqrt

enum class StabilizationMode(
    val id: String,
    val title: String,
    val shortTitle: String,
    val description: String,
) {
    LOCK_360(
        id = "lock_360",
        title = "360° Lock",
        shortTitle = "360°",
        description = "Keeps the horizon level through full 360-degree camera roll rotations.",
    ),
    LEVEL_LOCK(
        id = "level_lock",
        title = "Level Lock",
        shortTitle = "LEVEL",
        description = "Corrects everyday camera tilt while preserving natural handheld motion.",
    ),
    SMOOTH_LOCK(
        id = "smooth_lock",
        title = "Smooth Lock",
        shortTitle = "SMOOTH",
        description = "Applies extra quaternion damping and temporal smoothing for cinematic glide.",
    ),
}

data class SensorCapabilities(
    val hasGyroscope: Boolean = false,
    val hasAccelerometer: Boolean = false,
    val hasRotationVector: Boolean = false,
    val full360Accurate: Boolean = false,
)

data class SensorTelemetryState(
    val isActive: Boolean = false,
    val capabilities: SensorCapabilities = SensorCapabilities(),
    val rollDegrees: Float = 0f,
    val unwrappedRollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val yawDegrees: Float = 0f,
    val compensationDegrees: Float = 0f,
    val gyroMagnitudeRadSec: Float = 0f,
    val sampleRateHz: Int = 0,
    val quaternion: Quaternion = Quaternion.IDENTITY,
    val isCalibrating: Boolean = false,
    val calibrationOffsetDegrees: Float = 0f,
    val statusLabel: String = "Initializing sensors…",
)

/**
 * High-frequency dedicated-thread Android SensorManager engine implementing Gyroscope,
 * Accelerometer, Rotation Vector fallback, 6-DoF Mahony AHRS fusion with dynamic linear-acceleration
 * rejection, continuous 360° roll unwrapping, and dt-normalized low-latency smoothing.
 */
class SensorFusionEngine(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val rotationVectorSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val capabilities = SensorCapabilities(
        hasGyroscope = gyroSensor != null,
        hasAccelerometer = accelSensor != null,
        hasRotationVector = rotationVectorSensor != null,
        full360Accurate = gyroSensor != null && accelSensor != null,
    )

    private val mahony = MahonyAhrs()
    private val orientationBuffer = OrientationBuffer()

    private val sensorLock = Any()
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var isStarted = false

    private val _telemetry = MutableStateFlow(
        SensorTelemetryState(
            capabilities = capabilities,
            statusLabel = buildStatusLabel(isActive = false),
        )
    )
    val telemetry: StateFlow<SensorTelemetryState> = _telemetry.asStateFlow()

    @Volatile
    var stabilizationEnabled: Boolean = true

    @Volatile
    var stabilizationMode: StabilizationMode = StabilizationMode.LOCK_360

    @Volatile
    var strength: Float = 1.0f // 0.0f .. 1.0f

    @Volatile
    var smoothing: Float = 0.35f // 0.0f .. 1.0f

    @Volatile
    var displayRotation: Int = Surface.ROTATION_0

    @Volatile
    var isFrontCamera: Boolean = false

    @Volatile
    var highFrequencyEnabled: Boolean = true
        private set

    // Raw sensor state (accessed on sensor thread)
    private val lastAccel = FloatArray(3)
    private var hasAccelSample = false
    private val lastGyro = FloatArray(3)
    private var lastGyroTimestampNs: Long = 0L

    private val rotMatrix = FloatArray(9)
    private var hwRotationQuat: Quaternion? = null

    // Continuous 360° roll tracking & smoothing
    private var unwrappedRollRad: Float = 0f
    private var prevWrappedRollRad: Float? = null
    private var smoothedCompensationRad: Float = 0f
    private var smoothedQuat: Quaternion = Quaternion.IDENTITY
    private var rollZeroOffsetRad: Float = 0f

    // Gyro bias calibration (manual + subtle stationary auto-trim)
    private val gyroBias = FloatArray(3)
    private var calibratingSamplesRemaining = 0
    private val biasAccum = FloatArray(3)
    private var stationaryCount = 0

    // Sample rate monitoring
    private var rateWindowStartNs: Long = 0L
    private var rateSampleCount: Int = 0
    private var measuredHz: Int = 0

    private var lastUiEmitNs: Long = 0L

    fun start() {
        synchronized(sensorLock) {
            if (isStarted) return
            val thread = HandlerThread("ZenyuSensorFusion", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply {
                start()
            }
            val handler = Handler(thread.looper)
            sensorThread = thread
            sensorHandler = handler
            isStarted = true

            val registeredAny = registerSensorsLocked(handler)
            lastGyroTimestampNs = 0L
            _telemetry.value = _telemetry.value.copy(
                isActive = registeredAny,
                capabilities = capabilities,
                statusLabel = buildStatusLabel(registeredAny),
            )
        }
    }

    fun stop() {
        synchronized(sensorLock) {
            if (!isStarted) return
            sensorManager.unregisterListener(this)
            isStarted = false
            lastGyroTimestampNs = 0L
            sensorThread?.quitSafely()
            sensorThread = null
            sensorHandler = null
            _telemetry.value = _telemetry.value.copy(
                isActive = false,
                statusLabel = buildStatusLabel(false),
            )
        }
    }

    fun setHighFrequencyEnabled(enabled: Boolean) {
        if (highFrequencyEnabled == enabled) return
        highFrequencyEnabled = enabled
        synchronized(sensorLock) {
            if (isStarted) {
                val handler = sensorHandler ?: return
                sensorManager.unregisterListener(this)
                lastGyroTimestampNs = 0L
                registerSensorsLocked(handler)
            }
        }
    }

    private fun registerSensorsLocked(handler: Handler): Boolean {
        val periodUs = if (highFrequencyEnabled) HIGH_RATE_PERIOD_US else STANDARD_RATE_PERIOD_US
        var registeredAny = false
        gyroSensor?.let {
            sensorManager.registerListener(this, it, periodUs, 0, handler)
            registeredAny = true
        }
        accelSensor?.let {
            sensorManager.registerListener(this, it, periodUs, 0, handler)
            registeredAny = true
        }
        // Only register rotation vector if gyroscope is missing, or as secondary capability monitor at low rate
        rotationVectorSensor?.let {
            val rvPeriodUs = if (capabilities.hasGyroscope) STANDARD_RATE_PERIOD_US else periodUs
            sensorManager.registerListener(this, it, rvPeriodUs, 0, handler)
            registeredAny = true
        }
        return registeredAny
    }

    fun calibrate() {
        val handler = sensorHandler
        val block = {
            calibratingSamplesRemaining = CALIBRATION_SAMPLES
            biasAccum[0] = 0f
            biasAccum[1] = 0f
            biasAccum[2] = 0f
            rollZeroOffsetRad = 0f
            prevWrappedRollRad = null
            mahony.reset()
            if (hasAccelSample) {
                mahony.seedFromGravity(lastAccel[0], lastAccel[1], lastAccel[2])
            }
            _telemetry.value = _telemetry.value.copy(
                isCalibrating = true,
                calibrationOffsetDegrees = 0f,
            )
        }
        if (handler != null) {
            handler.post(block)
        } else {
            block()
        }
    }

    fun resetCalibration() {
        val handler = sensorHandler
        val block = {
            rollZeroOffsetRad = 0f
            gyroBias[0] = 0f
            gyroBias[1] = 0f
            gyroBias[2] = 0f
            stationaryCount = 0
            calibratingSamplesRemaining = 0
            prevWrappedRollRad = null
            mahony.reset()
            if (hasAccelSample) {
                mahony.seedFromGravity(lastAccel[0], lastAccel[1], lastAccel[2])
            }
            _telemetry.value = _telemetry.value.copy(
                isCalibrating = false,
                calibrationOffsetDegrees = 0f,
            )
        }
        if (handler != null) {
            handler.post(block)
        } else {
            block()
        }
    }

    /**
     * Synchronized lookup for OpenGL ES frame rendering.
     */
    fun getCompensationForTimestamp(frameTimestampNs: Long): Float {
        if (!stabilizationEnabled) return 0f
        return orientationBuffer.sampleAt(frameTimestampNs)?.compensationRad ?: smoothedCompensationRad
    }

    fun getLatestOrientationSample(frameTimestampNs: Long): OrientationSample? {
        return orientationBuffer.sampleAt(frameTimestampNs) ?: orientationBuffer.latest()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccel[0] = event.values[0]
                lastAccel[1] = event.values[1]
                lastAccel[2] = event.values[2]
                hasAccelSample = true
                if (!capabilities.hasGyroscope) {
                    processNoGyroFallback(event.timestamp)
                }
            }

            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                hwRotationQuat = Quaternion.fromRotationMatrix3x3(rotMatrix)
                if (!capabilities.hasGyroscope) {
                    processNoGyroFallback(event.timestamp)
                }
            }

            Sensor.TYPE_GYROSCOPE -> {
                val ts = event.timestamp
                val rawX = event.values[0]
                val rawY = event.values[1]
                val rawZ = event.values[2]

                if (calibratingSamplesRemaining > 0) {
                    biasAccum[0] += rawX
                    biasAccum[1] += rawY
                    biasAccum[2] += rawZ
                    calibratingSamplesRemaining--
                    if (calibratingSamplesRemaining == 0) {
                        gyroBias[0] = biasAccum[0] / CALIBRATION_SAMPLES.toFloat()
                        gyroBias[1] = biasAccum[1] / CALIBRATION_SAMPLES.toFloat()
                        gyroBias[2] = biasAccum[2] / CALIBRATION_SAMPLES.toFloat()
                        _telemetry.value = _telemetry.value.copy(isCalibrating = false)
                    }
                } else {
                    // Subtle automatic stationary bias trim when device is resting still
                    val rawMag = sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ)
                    val accelMag = if (hasAccelSample) {
                        sqrt(lastAccel[0] * lastAccel[0] + lastAccel[1] * lastAccel[1] + lastAccel[2] * lastAccel[2])
                    } else {
                        9.81f
                    }
                    if (rawMag < 0.035f && abs(accelMag - 9.80665f) < 0.35f) {
                        stationaryCount++
                        if (stationaryCount > 25) {
                            gyroBias[0] += 0.015f * (rawX - gyroBias[0])
                            gyroBias[1] += 0.015f * (rawY - gyroBias[1])
                            gyroBias[2] += 0.015f * (rawZ - gyroBias[2])
                        }
                    } else {
                        stationaryCount = 0
                    }
                }

                lastGyro[0] = rawX - gyroBias[0]
                lastGyro[1] = rawY - gyroBias[1]
                lastGyro[2] = rawZ - gyroBias[2]

                if (lastGyroTimestampNs != 0L && hasAccelSample) {
                    val dtSec = (ts - lastGyroTimestampNs) * 1e-9f
                    processGyroFusionStep(ts, dtSec)
                }
                lastGyroTimestampNs = ts
            }
        }
    }

    private fun processGyroFusionStep(timestampNs: Long, dtSec: Float) {
        if (dtSec <= 0f || dtSec > 0.25f) return

        // Measure sensor sample rate
        if (rateWindowStartNs == 0L) rateWindowStartNs = timestampNs
        rateSampleCount++
        if (timestampNs - rateWindowStartNs >= 1_000_000_000L) {
            measuredHz = rateSampleCount
            rateSampleCount = 0
            rateWindowStartNs = timestampNs
        }

        // Pure 6-DoF Mahony AHRS (never cross-SLERP with magnetometer-yawed rotation vector!)
        val fusedQuat = mahony.updateIMU(
            gx = lastGyro[0],
            gy = lastGyro[1],
            gz = lastGyro[2],
            ax = lastAccel[0],
            ay = lastAccel[1],
            az = lastAccel[2],
            dtSec = dtSec,
        )

        // Project world-Up (0, 0, 1) into device body frame using conjugate quaternion
        val (ux, uy, uz) = fusedQuat.conjugate().rotateVector(0f, 0f, 1f)
        val horizMag = hypot(ux, uy)

        // Smooth pole handling near zenith/nadir (camera pointed straight up/down):
        // smoothly fade gravity atan2 weight to 0 when horizMag < 0.28 so gyro-Z takes over seamlessly.
        val gravityWrapped = atan2(-ux, uy)
        val prev = prevWrappedRollRad
        val wrappedRoll: Float = if (prev == null) {
            gravityWrapped
        } else if (horizMag >= 0.28f) {
            gravityWrapped
        } else {
            val gyroPredicted = wrapAngleRad(prev - lastGyro[2] * dtSec)
            val t = ((horizMag - 0.06f) / (0.28f - 0.06f)).coerceIn(0f, 1f)
            val smoothWeight = t * t * (3f - 2f * t)
            val diff = wrapAngleRad(gravityWrapped - gyroPredicted)
            wrapAngleRad(gyroPredicted + smoothWeight * diff)
        }

        updateUnwrappedAndEmit(
            timestampNs = timestampNs,
            fusedQuat = fusedQuat,
            wrappedRoll = wrappedRoll,
            uz = uz,
            dtSec = dtSec,
        )
    }

    private fun processNoGyroFallback(timestampNs: Long) {
        val hw = hwRotationQuat
        val (ux, uy, uz) = if (hw != null) {
            hw.conjugate().rotateVector(0f, 0f, 1f)
        } else {
            val ax = lastAccel[0]
            val ay = lastAccel[1]
            val az = lastAccel[2]
            val norm = sqrt(ax * ax + ay * ay + az * az)
            if (norm < 1e-3f) return
            Triple(ax / norm, ay / norm, az / norm)
        }
        val wrappedRoll = atan2(-ux, uy)
        updateUnwrappedAndEmit(
            timestampNs = timestampNs,
            fusedQuat = hw ?: Quaternion.IDENTITY,
            wrappedRoll = wrappedRoll,
            uz = uz,
            dtSec = 0.02f,
        )
    }

    private fun updateUnwrappedAndEmit(
        timestampNs: Long,
        fusedQuat: Quaternion,
        wrappedRoll: Float,
        uz: Float,
        dtSec: Float,
    ) {
        val prev = prevWrappedRollRad
        if (prev == null) {
            unwrappedRollRad = wrappedRoll
        } else {
            val delta = wrapAngleRad(wrappedRoll - prev)
            unwrappedRollRad += delta
        }
        prevWrappedRollRad = wrappedRoll

        // Adjust for device display rotation
        val displayOffsetRad = when (displayRotation) {
            Surface.ROTATION_90 -> (PI / 2.0).toFloat()
            Surface.ROTATION_180 -> PI.toFloat()
            Surface.ROTATION_270 -> (-PI / 2.0).toFloat()
            else -> 0f
        }
        val calibratedRoll = unwrappedRollRad - rollZeroOffsetRad + displayOffsetRad

        // Compute physical screen-aligned target compensation (front video mirroring handled per-target in SurfaceProcessor)
        val targetCompensation = when (stabilizationMode) {
            StabilizationMode.LOCK_360 -> {
                if (capabilities.full360Accurate || capabilities.hasRotationVector) {
                    -calibratedRoll * strength
                } else {
                    -wrappedRoll.coerceIn(-0.6f, 0.6f) * strength
                }
            }
            StabilizationMode.LEVEL_LOCK -> {
                // Smooth soft-knee level correction (~±45° natural handheld range)
                val wrappedCal = wrapAngleRad(calibratedRoll)
                val limit = Math.toRadians(45.0).toFloat()
                val softTilt = limit * atan((wrappedCal / limit) * 1.15f) / atan(1.15f)
                -softTilt * strength
            }
            StabilizationMode.SMOOTH_LOCK -> {
                -calibratedRoll * strength
            }
        }

        // Sample-rate-independent dt-based low-pass smoothing (zero lag when smoothing is low)
        val tauSec = when (stabilizationMode) {
            StabilizationMode.LOCK_360 -> 0.002f + smoothing * 0.040f
            StabilizationMode.LEVEL_LOCK -> 0.008f + smoothing * 0.065f
            StabilizationMode.SMOOTH_LOCK -> 0.045f + smoothing * 0.180f
        }
        val alpha = (1f - exp(-dtSec / tauSec)).coerceIn(0.02f, 1.0f)

        val compDelta = targetCompensation - smoothedCompensationRad
        smoothedCompensationRad += alpha * compDelta
        smoothedQuat = Quaternion.slerp(smoothedQuat, fusedQuat, alpha)

        val finalCompensation = if (stabilizationEnabled) smoothedCompensationRad else 0f

        orientationBuffer.push(
            OrientationSample(
                timestampNs = timestampNs,
                quaternion = smoothedQuat,
                unwrappedRollRad = calibratedRoll,
                compensationRad = finalCompensation,
            )
        )

        // Throttle Compose UI StateFlow updates to ~60Hz while sensor buffer runs at full sensor rate
        if (timestampNs - lastUiEmitNs >= 16_000_000L || lastUiEmitNs == 0L) {
            lastUiEmitNs = timestampNs
            val pitchRad = asin((-uz).coerceIn(-1f, 1f))
            val yawRad = atan2(
                2f * (smoothedQuat.w * smoothedQuat.z + smoothedQuat.x * smoothedQuat.y),
                1f - 2f * (smoothedQuat.y * smoothedQuat.y + smoothedQuat.z * smoothedQuat.z),
            )
            val gyroMag = sqrt(
                lastGyro[0] * lastGyro[0] + lastGyro[1] * lastGyro[1] + lastGyro[2] * lastGyro[2]
            )
            _telemetry.value = SensorTelemetryState(
                isActive = true,
                capabilities = capabilities,
                rollDegrees = Math.toDegrees(wrapAngleRad(calibratedRoll).toDouble()).toFloat(),
                unwrappedRollDegrees = Math.toDegrees(calibratedRoll.toDouble()).toFloat(),
                pitchDegrees = Math.toDegrees(pitchRad.toDouble()).toFloat(),
                yawDegrees = Math.toDegrees(yawRad.toDouble()).toFloat(),
                compensationDegrees = Math.toDegrees(finalCompensation.toDouble()).toFloat(),
                gyroMagnitudeRadSec = gyroMag,
                sampleRateHz = measuredHz,
                quaternion = smoothedQuat,
                isCalibrating = calibratingSamplesRemaining > 0,
                calibrationOffsetDegrees = Math.toDegrees(rollZeroOffsetRad.toDouble()).toFloat(),
                statusLabel = buildStatusLabel(true),
            )
        }
    }

    private fun buildStatusLabel(isActive: Boolean): String {
        if (!isActive) return "Sensors paused"
        return when {
            capabilities.full360Accurate -> "360° AHRS Active"
            capabilities.hasRotationVector -> "Rotation Vector Active"
            capabilities.hasAccelerometer -> "Accel-Only (Limited Tilt)"
            else -> "No Motion Sensors"
        }
    }

    private fun wrapAngleRad(angle: Float): Float {
        var a = angle % (2f * PI.toFloat())
        if (a > PI.toFloat()) a -= 2f * PI.toFloat()
        if (a < -PI.toFloat()) a += 2f * PI.toFloat()
        return a
    }

    companion object {
        private const val HIGH_RATE_PERIOD_US = 5_000 // 200 Hz (Android 12+ safe without extra permission)
        private const val STANDARD_RATE_PERIOD_US = 20_000 // 50 Hz
        private const val CALIBRATION_SAMPLES = 60
    }
}
