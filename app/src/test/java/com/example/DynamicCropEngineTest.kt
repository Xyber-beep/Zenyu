package com.example

import com.example.stabilization.DynamicCropEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class DynamicCropEngineTest {

    @Test
    fun pipelineLimits_reflectActualFrameDimensions() {
        val limits720p = DynamicCropEngine.computePipelineLimits(720, 1280)
        val limits1080p = DynamicCropEngine.computePipelineLimits(1080, 1920)
        val limits480p = DynamicCropEngine.computePipelineLimits(480, 854)

        // 720p: 720 / 320 = 2.25x -> 55.6% max margin (supports full 360° on 16:9 which needs 2.04x / 51.0%)
        assertEquals(2.25f, limits720p.maxSupportedScale, 0.01f)
        assertTrue(limits720p.full360SupportedByPipeline)

        // 1080p: capped at pipeline quality ceiling 2.50x (60.0% margin)
        assertEquals(2.50f, limits1080p.maxSupportedScale, 0.01f)
        assertTrue(limits1080p.full360SupportedByPipeline)

        // 480p: 480 / 320 = 1.50x -> honestly reports full 360° exceeds safe resolution margin
        assertEquals(1.50f, limits480p.maxSupportedScale, 0.01f)
        assertFalse(limits480p.full360SupportedByPipeline)
    }

    @Test
    fun dynamicCrop_preventsExposedBorders_andReducesCorrectionWhenMarginExceeded() {
        val maxCrop133 = DynamicCropEngine.marginPercentToCropScale(25f) // ~1.333x
        val eval = DynamicCropEngine.computeStaticEvaluation(
            requestedCompensationRad = Math.toRadians(45.0).toFloat(),
            frameWidth = 1080,
            frameHeight = 1920,
            userMaxCropScale = maxCrop133,
            cropGuardEnabled = true,
            stabilizationEnabled = true,
        )

        assertTrue("Expected marginExceeded=true at 45 deg with 25% limit", eval.metrics.marginExceeded)
        assertTrue("Applied crop must not exceed user max", eval.appliedCropScale <= maxCrop133 + 1e-4f)
        assertTrue("Applied angle must be reduced from 45 deg", abs(eval.metrics.appliedRotationDeg) < 20f)

        // Critical border-free invariant: appliedCropScale >= requiredCropScale(appliedAngle)
        val neededForApplied = DynamicCropEngine.computeRequiredCropScale(
            eval.appliedCompensationRad,
            1080,
            1920,
        )
        assertTrue(
            "Applied scale (${eval.appliedCropScale}) must cover rotated frame ($neededForApplied)",
            eval.appliedCropScale + 1e-4f >= neededForApplied,
        )
    }

    @Test
    fun dynamicCrop_full360_withinBudget_neverExceedsOrDrops() {
        val engine = DynamicCropEngine()
        val maxCrop55Pct = DynamicCropEngine.marginPercentToCropScale(55f) // ~2.22x > 2.04x needed for 16:9

        for (deg in 0..360 step 15) {
            val rad = Math.toRadians(deg.toDouble()).toFloat()
            val eval = engine.evaluate(
                requestedCompensationRad = rad,
                frameWidth = 1080,
                frameHeight = 1920,
                userMaxCropScale = maxCrop55Pct,
                cropGuardEnabled = true,
                stabilizationEnabled = true,
                dtSec = 0.016f,
            )
            assertFalse("55% margin should support ${deg}° without warning", eval.metrics.marginExceeded)
            val neededForApplied = DynamicCropEngine.computeRequiredCropScale(
                eval.appliedCompensationRad,
                1080,
                1920,
            )
            assertTrue(
                "Border-free invariant failed at ${deg}°: applied=${eval.appliedCropScale}, needed=$neededForApplied",
                eval.appliedCropScale + 1e-4f >= neededForApplied,
            )
        }
    }

    @Test
    fun dynamicCrop_zoomOutSmoothly_noSuddenZoomDrop() {
        val engine = DynamicCropEngine()
        val maxCrop55Pct = DynamicCropEngine.marginPercentToCropScale(55f)

        // Start tilted 45 deg
        val tilted = engine.evaluate(
            requestedCompensationRad = (PI / 4.0).toFloat(),
            frameWidth = 1080,
            frameHeight = 1920,
            userMaxCropScale = maxCrop55Pct,
            cropGuardEnabled = true,
            stabilizationEnabled = true,
            dtSec = 0.016f,
        )
        assertTrue(tilted.appliedCropScale > 1.7f)

        // Snap angle back to 0 deg over a single 16ms frame; scale should relax gradually, not drop instantly to 1.0
        val relaxed = engine.evaluate(
            requestedCompensationRad = 0f,
            frameWidth = 1080,
            frameHeight = 1920,
            userMaxCropScale = maxCrop55Pct,
            cropGuardEnabled = true,
            stabilizationEnabled = true,
            dtSec = 0.016f,
        )
        assertTrue(
            "Expected smooth zoom-out (>1.5x after 1 frame), got ${relaxed.appliedCropScale}",
            relaxed.appliedCropScale > 1.5f && relaxed.appliedCropScale < tilted.appliedCropScale,
        )
    }
}
