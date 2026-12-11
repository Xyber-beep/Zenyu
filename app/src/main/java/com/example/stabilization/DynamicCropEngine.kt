package com.example.stabilization

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

data class CropPipelineLimits(
    val frameWidth: Int,
    val frameHeight: Int,
    val aspectRatio: Float,
    val minSupportedScale: Float,
    val maxSupportedScale: Float,
    val full360RequiredScale: Float,
    val full360SupportedByPipeline: Boolean,
) {
    val minSupportedMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(minSupportedScale)

    val maxSupportedMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(maxSupportedScale)

    val full360RequiredMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(full360RequiredScale)
}

data class StabilizationFrameMetrics(
    val frameWidth: Int = 1080,
    val frameHeight: Int = 1920,
    val appliedRotationDeg: Float = 0f,
    val requestedRotationDeg: Float = 0f,
    val appliedCropScale: Float = 1f,
    val requiredCropScale: Float = 1f,
    val maxAllowedCropScale: Float = DynamicCropEngine.DEFAULT_MAX_CROP_SCALE,
    val minSupportedMarginPercent: Float = DynamicCropEngine.MIN_MARGIN_PERCENT,
    val maxSupportedMarginPercent: Float = DynamicCropEngine.MAX_PIPELINE_MARGIN_PERCENT,
    val full360RequiredMarginPercent: Float = 51.0f,
    val full360SupportedByPipeline: Boolean = true,
    val marginExceeded: Boolean = false,
) {
    val appliedCropMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(appliedCropScale)

    val requiredCropMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(requiredCropScale)

    val maxAllowedMarginPercent: Float
        get() = DynamicCropEngine.cropScaleToMarginPercent(maxAllowedCropScale)

    val availableMarginRemainingPercent: Float
        get() = (maxAllowedMarginPercent - appliedCropMarginPercent).coerceAtLeast(0f)

    val usableImageAreaPercent: Float
        get() = DynamicCropEngine.usableAreaPercent(appliedCropScale)

    val effectiveOutputWidthPx: Int
        get() = (frameWidth / appliedCropScale.coerceAtLeast(1f)).roundToInt().coerceAtLeast(1)

    val effectiveOutputHeightPx: Int
        get() = (frameHeight / appliedCropScale.coerceAtLeast(1f)).roundToInt().coerceAtLeast(1)

    val correctionReducedDeg: Float
        get() = abs(requestedRotationDeg - appliedRotationDeg)
}

data class DynamicCropEvaluation(
    val appliedCompensationRad: Float,
    val appliedCropScale: Float,
    val metrics: StabilizationFrameMetrics,
)

/**
 * Dynamic Crop Engine for ZENYU Horizon Lock stabilization.
 * Computes exact rotated frame bounding boxes from actual camera frame dimensions,
 * manages smooth zoom transitions without sudden jumps, guarantees zero exposed edges
 * when Crop Guard is enabled, and gracefully reduces stabilization angle when user
 * margin limits are exceeded.
 */
class DynamicCropEngine {

    private var smoothedAngleRad: Float = 0f
    private var smoothedScale: Float = 1.0f
    private var initialized: Boolean = false

    fun reset() {
        smoothedAngleRad = 0f
        smoothedScale = 1.0f
        initialized = false
    }

    fun evaluate(
        requestedCompensationRad: Float,
        frameWidth: Int,
        frameHeight: Int,
        userMaxCropScale: Float,
        cropGuardEnabled: Boolean,
        stabilizationEnabled: Boolean,
        dtSec: Float,
    ): DynamicCropEvaluation {
        val limits = computePipelineLimits(frameWidth, frameHeight)
        val safeW = limits.frameWidth
        val safeH = limits.frameHeight
        val aspectMax = max(limits.aspectRatio, 1f / limits.aspectRatio)
        val effectiveMaxScale = userMaxCropScale.coerceIn(
            limits.minSupportedScale,
            limits.maxSupportedScale,
        )

        val clampedDt = dtSec.coerceIn(0.001f, 0.25f)
        val rawRequested = if (stabilizationEnabled) requestedCompensationRad else 0f
        val requiredScaleForRequested = computeRequiredCropScale(rawRequested, safeW, safeH)

        val targetAngle: Float
        val marginExceeded: Boolean
        if (!stabilizationEnabled) {
            targetAngle = 0f
            marginExceeded = false
        } else if (!cropGuardEnabled) {
            targetAngle = rawRequested
            marginExceeded = requiredScaleForRequested > effectiveMaxScale && abs(rawRequested) > 0.02f
        } else {
            val (safeAngle, exceeded) = clampToSafeAngle(
                requestedRad = rawRequested,
                effectiveMaxScale = effectiveMaxScale,
                aspectMax = aspectMax,
                full360Scale = limits.full360RequiredScale,
            )
            targetAngle = safeAngle
            marginExceeded = exceeded
        }

        if (!initialized) {
            smoothedAngleRad = targetAngle
            smoothedScale = if (cropGuardEnabled && stabilizationEnabled) {
                computeRequiredCropScale(targetAngle, safeW, safeH).coerceIn(1f, effectiveMaxScale)
            } else {
                1f
            }
            initialized = true
        } else {
            // Fast responsive angle tracking; smoothly eases out discontinuities if limit is toggled
            val angleGap = abs(targetAngle - smoothedAngleRad)
            val angleTau = if (marginExceeded || !stabilizationEnabled || angleGap > 0.35f) 0.035f else 0.010f
            val angleAlpha = (1f - exp(-clampedDt / angleTau)).coerceIn(0.05f, 1f)
            smoothedAngleRad += angleAlpha * (targetAngle - smoothedAngleRad)

            if (cropGuardEnabled && stabilizationEnabled) {
                val hardFloorScale = computeRequiredCropScale(smoothedAngleRad, safeW, safeH)
                if (hardFloorScale > effectiveMaxScale) {
                    // Ensure smoothedAngleRad also obeys hard floor after transition
                    val (reclamped, _) = clampToSafeAngle(
                        requestedRad = smoothedAngleRad,
                        effectiveMaxScale = effectiveMaxScale,
                        aspectMax = aspectMax,
                        full360Scale = limits.full360RequiredScale,
                    )
                    smoothedAngleRad = reclamped
                }
            }
        }

        val finalAngle = smoothedAngleRad
        val appliedScale: Float = if (cropGuardEnabled && stabilizationEnabled) {
            val exactFloorScale = computeRequiredCropScale(finalAngle, safeW, safeH)
                .coerceIn(1f, effectiveMaxScale)
            if (exactFloorScale >= smoothedScale) {
                // Zoom in immediately enough to cover rotated corners (zero black borders)
                smoothedScale = exactFloorScale
            } else {
                // Smoothly relax zoom back toward 1.0x to avoid sudden zoom pumping
                val releaseAlpha = (1f - exp(-clampedDt / RELEASE_SCALE_TAU_SEC)).coerceIn(0.02f, 1f)
                smoothedScale += releaseAlpha * (exactFloorScale - smoothedScale)
                smoothedScale = max(smoothedScale, exactFloorScale)
            }
            smoothedScale.coerceIn(1f, effectiveMaxScale)
        } else {
            val releaseAlpha = (1f - exp(-clampedDt / RELEASE_SCALE_TAU_SEC)).coerceIn(0.02f, 1f)
            smoothedScale += releaseAlpha * (1f - smoothedScale)
            smoothedScale.coerceAtLeast(1f)
        }

        val metrics = StabilizationFrameMetrics(
            frameWidth = safeW,
            frameHeight = safeH,
            appliedRotationDeg = Math.toDegrees(finalAngle.toDouble()).toFloat(),
            requestedRotationDeg = Math.toDegrees(rawRequested.toDouble()).toFloat(),
            appliedCropScale = appliedScale,
            requiredCropScale = if (stabilizationEnabled) requiredScaleForRequested else 1f,
            maxAllowedCropScale = effectiveMaxScale,
            minSupportedMarginPercent = limits.minSupportedMarginPercent,
            maxSupportedMarginPercent = limits.maxSupportedMarginPercent,
            full360RequiredMarginPercent = limits.full360RequiredMarginPercent,
            full360SupportedByPipeline = limits.full360SupportedByPipeline,
            marginExceeded = marginExceeded,
        )

        return DynamicCropEvaluation(
            appliedCompensationRad = finalAngle,
            appliedCropScale = appliedScale,
            metrics = metrics,
        )
    }

    companion object {
        const val MIN_SUPPORTED_CROP_SCALE = 1.05f // ~4.8% crop margin
        const val MAX_PIPELINE_CROP_SCALE = 2.50f // 60.0% crop margin (16% usable area ceiling)
        const val DEFAULT_MAX_CROP_SCALE = 2.08f // ~51.9% crop margin (covers full 360° at 16:9)
        const val MIN_MARGIN_PERCENT = 4.8f
        const val MAX_PIPELINE_MARGIN_PERCENT = 60.0f
        private const val MIN_OUTPUT_SHORT_SIDE_PX = 320f
        private const val RELEASE_SCALE_TAU_SEC = 0.16f

        fun cropScaleToMarginPercent(scale: Float): Float {
            val s = scale.coerceAtLeast(1f)
            return ((1f - 1f / s) * 100f).coerceIn(0f, 99f)
        }

        fun marginPercentToCropScale(marginPercent: Float): Float {
            val clamped = (marginPercent / 100f).coerceIn(0f, 0.85f)
            return 1f / (1f - clamped)
        }

        fun usableAreaPercent(scale: Float): Float {
            val s = scale.coerceAtLeast(1f)
            return (100f / (s * s)).coerceIn(0f, 100f)
        }

        fun computePipelineLimits(frameWidth: Int, frameHeight: Int): CropPipelineLimits {
            val safeW = if (frameWidth > 0) frameWidth else 1080
            val safeH = if (frameHeight > 0) frameHeight else 1920
            val aspect = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.25f, 4.0f)
            val aspectMax = max(aspect, 1f / aspect)
            val full360Scale = sqrt(1f + aspectMax * aspectMax)
            val shortSide = min(safeW, safeH).toFloat()
            val qualityMaxScale = (shortSide / MIN_OUTPUT_SHORT_SIDE_PX).coerceAtLeast(1.25f)
            val maxSupported = min(MAX_PIPELINE_CROP_SCALE, qualityMaxScale)
                .coerceAtLeast(MIN_SUPPORTED_CROP_SCALE)

            return CropPipelineLimits(
                frameWidth = safeW,
                frameHeight = safeH,
                aspectRatio = aspect,
                minSupportedScale = MIN_SUPPORTED_CROP_SCALE,
                maxSupportedScale = maxSupported,
                full360RequiredScale = full360Scale,
                full360SupportedByPipeline = maxSupported >= full360Scale - 1e-3f,
            )
        }

        fun computeRequiredCropScale(angleRad: Float, frameWidth: Int, frameHeight: Int): Float {
            val safeW = if (frameWidth > 0) frameWidth else 1080
            val safeH = if (frameHeight > 0) frameHeight else 1920
            val aspect = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.25f, 4.0f)
            val aspectMax = max(aspect, 1f / aspect)
            val absCos = abs(cos(angleRad))
            val absSin = abs(sin(angleRad))
            return absCos + aspectMax * absSin
        }

        fun computeSafeTiltLimitRad(maxScale: Float, aspectMax: Float): Float {
            val peak = sqrt(1f + aspectMax * aspectMax)
            if (maxScale >= peak - 1e-4f) return PI.toFloat()
            if (maxScale <= 1.0f) return 0f
            val beta = atan2(1f, aspectMax)
            val gamma = asin((maxScale / peak).coerceIn(-1f, 1f))
            return (gamma - beta).coerceAtLeast(0f)
        }

        fun clampToSafeAngle(
            requestedRad: Float,
            effectiveMaxScale: Float,
            aspectMax: Float,
            full360Scale: Float = sqrt(1f + aspectMax * aspectMax),
        ): Pair<Float, Boolean> {
            if (effectiveMaxScale >= full360Scale - 1e-4f) {
                return requestedRad to false
            }

            val safeLimit = computeSafeTiltLimitRad(effectiveMaxScale, aspectMax)
            val wrapped = wrapAngleRad(requestedRad)
            val absWrapped = abs(wrapped)

            if (absWrapped <= safeLimit + 1e-4f) {
                return wrapped to false
            }

            // Graceful continuous reduction so zero black borders appear and ±180° has no jump
            val halfPi = (PI / 2.0).toFloat()
            val reducedMag = if (absWrapped <= halfPi) {
                safeLimit
            } else {
                val fade = ((PI.toFloat() - absWrapped) / halfPi).coerceIn(0f, 1f)
                safeLimit * fade
            }
            val signVal = if (wrapped >= 0f) 1f else -1f
            return (signVal * reducedMag) to true
        }

        /**
         * Stateless evaluation for still photo stabilization or instant previews.
         */
        fun computeStaticEvaluation(
            requestedCompensationRad: Float,
            frameWidth: Int,
            frameHeight: Int,
            userMaxCropScale: Float,
            cropGuardEnabled: Boolean,
            stabilizationEnabled: Boolean,
        ): DynamicCropEvaluation {
            val limits = computePipelineLimits(frameWidth, frameHeight)
            val safeW = limits.frameWidth
            val safeH = limits.frameHeight
            val aspectMax = max(limits.aspectRatio, 1f / limits.aspectRatio)
            val effectiveMaxScale = userMaxCropScale.coerceIn(
                limits.minSupportedScale,
                limits.maxSupportedScale,
            )
            val rawRequested = if (stabilizationEnabled) requestedCompensationRad else 0f
            val requiredScale = computeRequiredCropScale(rawRequested, safeW, safeH)

            val (appliedAngle, exceeded) = when {
                !stabilizationEnabled -> 0f to false
                !cropGuardEnabled -> rawRequested to (requiredScale > effectiveMaxScale && abs(rawRequested) > 0.02f)
                else -> clampToSafeAngle(rawRequested, effectiveMaxScale, aspectMax, limits.full360RequiredScale)
            }

            val appliedScale = if (cropGuardEnabled && stabilizationEnabled) {
                computeRequiredCropScale(appliedAngle, safeW, safeH).coerceIn(1f, effectiveMaxScale)
            } else {
                1f
            }

            return DynamicCropEvaluation(
                appliedCompensationRad = appliedAngle,
                appliedCropScale = appliedScale,
                metrics = StabilizationFrameMetrics(
                    frameWidth = safeW,
                    frameHeight = safeH,
                    appliedRotationDeg = Math.toDegrees(appliedAngle.toDouble()).toFloat(),
                    requestedRotationDeg = Math.toDegrees(rawRequested.toDouble()).toFloat(),
                    appliedCropScale = appliedScale,
                    requiredCropScale = if (stabilizationEnabled) requiredScale else 1f,
                    maxAllowedCropScale = effectiveMaxScale,
                    minSupportedMarginPercent = limits.minSupportedMarginPercent,
                    maxSupportedMarginPercent = limits.maxSupportedMarginPercent,
                    full360RequiredMarginPercent = limits.full360RequiredMarginPercent,
                    full360SupportedByPipeline = limits.full360SupportedByPipeline,
                    marginExceeded = exceeded,
                ),
            )
        }

        private fun wrapAngleRad(angle: Float): Float {
            var a = angle % (2f * PI.toFloat())
            if (a > PI.toFloat()) a -= 2f * PI.toFloat()
            if (a < -PI.toFloat()) a += 2f * PI.toFloat()
            return a
        }
    }
}
