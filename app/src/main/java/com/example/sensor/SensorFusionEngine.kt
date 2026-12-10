package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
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
 * Modular Android SensorManager engine implementing Gyroscope, Accelerometer, Rotation Vector,
 * Mahony AHRS fusion, continuous 360° roll unwrapping, and camera coordinate compensation.
 */
class SensorFusionEngine(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val rotationVectorSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val capabilities = SensorCapabilities(
        hasGyroscope = gyroSensor != null,
        hasAccelerometer = accelSensor != null,
        hasRotationVector = rotationVectorSensor != null,
        // Full 360-degree accuracy requires a real gyroscope + accelerometer (or rotation vector backed by gyro)
        full360Accurate = gyroSensor != null && accelSensor != null,
    )

    private val mahony = MahonyAhrs()
    private val orientationBuffer = OrientationBuffer()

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

    // Raw sensor state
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

    // Gyro bias calibration
    private val gyroBias = FloatArray(3)
    private var calibratingSamplesRemaining = 0
    private val biasAccum = FloatArray(3)

    // Sample rate monitoring
    private var rateWindowStartNs: Long = 0L
    private var rateSampleCount: Int = 0
    private var measuredHz: Int = 0

    private var lastUiEmitNs: Long = 0L

    fun start() {
        var registeredAny = false
        gyroSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            registeredAny = true
        }
        accelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            registeredAny = true
        }
        rotationVectorSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            registeredAny = true
        }
        lastGyroTimestampNs = 0L
        _telemetry.value = _telemetry.value.copy(
            isActive = registeredAny,
            capabilities = capabilities,
            statusLabel = buildStatusLabel(registeredAny),
        )
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        lastGyroTimestampNs = 0L
        _telemetry.value = _telemetry.value.copy(
            isActive = false,
            statusLabel = buildStatusLabel(false),
        )
    }

    fun calibrate() {
        calibratingSamplesRemaining = 45
        biasAccum[0] = 0f
        biasAccum[1] = 0f
        biasAccum[2] = 0f
        rollZeroOffsetRad = unwrappedRollRad
        mahony.clearIntegralBias()
        _telemetry.value = _telemetry.value.copy(
            isCalibrating = true,
            calibrationOffsetDegrees = Math.toDegrees(rollZeroOffsetRad.toDouble()).toFloat(),
        )
    }

    fun resetCalibration() {
        rollZeroOffsetRad = 0f
        gyroBias[0] = 0f
        gyroBias[1] = 0f
        gyroBias[2] = 0f
        mahony.clearIntegralBias()
        _telemetry.value = _telemetry.value.copy(
            isCalibrating = false,
            calibrationOffsetDegrees = 0f,
        )
    }

    /**
     * Synchronized lookup for OpenGL ES frame rendering.
     */
    fun getCompensationForTimestamp(frameTimestampNs: Long): Float {
        if (!stabilizationEnabled) return 0f
        if (!capabilities.full360Accurate && stabilizationMode == StabilizationMode.LOCK_360) {
            // Do not claim full 360-degree accuracy on accelerometer-only fallback;
            // still provide safe level estimation if accel exists.
            val sample = orientationBuffer.sampleAt(frameTimestampNs) ?: return 0f
            return sample.compensationRad
        }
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
                    // Accelerometer-only fallback: update attitude without claiming 360-degree gyro fusion
                    processAccelOnlyFallback(event.timestamp)
                }
            }

            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                hwRotationQuat = Quaternion.fromRotationMatrix3x3(rotMatrix)
            }

            Sensor.TYPE_GYROSCOPE -> {
                val ts = event.timestamp
                if (calibratingSamplesRemaining > 0) {
                    biasAccum[0] += event.values[0]
                    biasAccum[1] += event.values[1]
                    biasAccum[2] += event.values[2]
                    calibratingSamplesRemaining--
                    if (calibratingSamplesRemaining == 0) {
                        gyroBias[0] = biasAccum[0] / 45f
                        gyroBias[1] = biasAccum[1] / 45f
                        gyroBias[2] = biasAccum[2] / 45f
                        _telemetry.value = _telemetry.value.copy(isCalibrating = false)
                    }
                }

                lastGyro[0] = event.values[0] - gyroBias[0]
                lastGyro[1] = event.values[1] - gyroBias[1]
                lastGyro[2] = event.values[2] - gyroBias[2]

                if (lastGyroTimestampNs != 0L) {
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

        val ax = if (hasAccelSample) lastAccel[0] else 0f
        val ay = if (hasAccelSample) lastAccel[1] else 0f
        val az = if (hasAccelSample) lastAccel[2] else 9.81f

        val mahonyQuat = mahony.updateIMU(
            gx = lastGyro[0],
            gy = lastGyro[1],
            gz = lastGyro[2],
            ax = ax,
            ay = ay,
            az = az,
            dtSec = dtSec,
        )

        // Blend gently with hardware rotation vector if present for long-term stability
        val fusedQuat = hwRotationQuat?.let { hw ->
            Quaternion.slerp(mahonyQuat, hw, 0.08f)
        } ?: mahonyQuat

        // Project world-Up (0, 0, 1) into device frame using conjugate quaternion
        val (ux, uy, uz) = fusedQuat.conjugate().rotateVector(0f, 0f, 1f)
        val horizMag = hypot(ux, uy)

        // Compute continuous roll angle around camera optical axis (-Z)
        val wrappedRoll: Float = if (horizMag >= 0.14f) {
            atan2(-ux, uy)
        } else {
            // Near zenith/nadir pole: integrate gyro Z to avoid gimbal jump
            val prev = prevWrappedRollRad ?: 0f
            wrapAngleRad(prev - lastGyro[2] * dtSec)
        }

        updateUnwrappedAndEmit(
            timestampNs = timestampNs,
            fusedQuat = fusedQuat,
            wrappedRoll = wrappedRoll,
            ux = ux,
            uy = uy,
            uz = uz,
            dtSec = dtSec,
        )
    }

    private fun processAccelOnlyFallback(timestampNs: Long) {
        val ax = lastAccel[0]
        val ay = lastAccel[1]
        val az = lastAccel[2]
        val norm = sqrt(ax * ax + ay * ay + az * az)
        if (norm < 1e-3f) return
        val ux = ax / norm
        val uy = ay / norm
        val uz = az / norm
        val wrappedRoll = atan2(-ux, uy)
        updateUnwrappedAndEmit(
            timestampNs = timestampNs,
            fusedQuat = hwRotationQuat ?: Quaternion.IDENTITY,
            wrappedRoll = wrappedRoll,
            ux = ux,
            uy = uy,
            uz = uz,
            dtSec = 0.02f,
        )
    }

    private fun updateUnwrappedAndEmit(
        timestampNs: Long,
        fusedQuat: Quaternion,
        wrappedRoll: Float,
        ux: Float,
        uy: Float,
        uz: Float,
        dtSec: Float,
    ) {
        val prev = prevWrappedRollRad
        if (prev == null) {
            unwrappedRollRad = wrappedRoll
        } else {
            var delta = wrappedRoll - prev
            if (delta > PI.toFloat()) delta -= 2f * PI.toFloat()
            if (delta < -PI.toFloat()) delta += 2f * PI.toFloat()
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

        // Compute target compensation angle based on active stabilization mode
        val rawTargetCompensation = when (stabilizationMode) {
            StabilizationMode.LOCK_360 -> {
                if (capabilities.full360Accurate) {
                    -calibratedRoll * strength
                } else {
                    // Limited tilt-only fallback when no gyroscope exists
                    -wrappedRoll.coerceIn(-0.6f, 0.6f) * strength
                }
            }
            StabilizationMode.LEVEL_LOCK -> {
                // Correct ordinary device tilt (±45°) while softly yielding for dramatic tilts
                val wrappedCal = wrapAngleRad(calibratedRoll)
                val limit = Math.toRadians(45.0).toFloat()
                val levelTilt = if (abs(wrappedCal) <= limit) {
                    wrappedCal
                } else {
                    val sign = if (wrappedCal >= 0f) 1f else -1f
                    val excess = abs(wrappedCal) - limit
                    sign * (limit * (1f - (excess / (PI.toFloat() - limit)).coerceIn(0f, 1f)))
                }
                -levelTilt * strength
            }
            StabilizationMode.SMOOTH_LOCK -> {
                -calibratedRoll * strength
            }
        }

        val cameraAdjustedTarget = if (isFrontCamera) -rawTargetCompensation else rawTargetCompensation

        // Mode-dependent temporal smoothing & quaternion SLERP
        val effectiveSmoothing = when (stabilizationMode) {
            StabilizationMode.SMOOTH_LOCK -> (0.55f + smoothing * 0.42f).coerceIn(0.1f, 0.97f)
            StabilizationMode.LOCK_360 -> (smoothing * 0.72f).coerceIn(0.02f, 0.92f)
            StabilizationMode.LEVEL_LOCK -> (0.20f + smoothing * 0.65f).coerceIn(0.05f, 0.94f)
        }
        val alpha = (1f - effectiveSmoothing).coerceIn(0.03f, 1.0f)

        // Shortest-path angle smoothing on unwrapped compensation
        val compDelta = cameraAdjustedTarget - smoothedCompensationRad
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

        // Throttle Compose UI StateFlow updates to ~60Hz while sensor buffer runs at full speed
        if (timestampNs - lastUiEmitNs >= 16_000_000L) {
            lastUiEmitNs = timestampNs
            val pitchRad = kotlin.math.asin((-uz).coerceIn(-1f, 1f))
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
}
