package com.example

import com.example.sensor.MahonyAhrs
import com.example.sensor.OrientationBuffer
import com.example.sensor.OrientationSample
import com.example.sensor.Quaternion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class SensorFusionEngineTest {

    @Test
    fun quaternionRotation_90DegAroundZ_rotatesXToY() {
        val q = Quaternion.fromAxisAngle(0f, 0f, 1f, (PI / 2.0).toFloat())
        val (rx, ry, rz) = q.rotateVector(1f, 0f, 0f)
        assertEquals(0f, rx, 1e-4f)
        assertEquals(1f, ry, 1e-4f)
        assertEquals(0f, rz, 1e-4f)
    }

    @Test
    fun quaternionSlerp_midpoint_isHalfAngle() {
        val a = Quaternion.IDENTITY
        val b = Quaternion.fromAxisAngle(0f, 0f, 1f, (PI / 2.0).toFloat())
        val mid = Quaternion.slerp(a, b, 0.5f)
        val (rx, ry, _) = mid.rotateVector(1f, 0f, 0f)
        val expected = kotlin.math.sqrt(0.5f)
        assertEquals(expected, rx, 1e-4f)
        assertEquals(expected, ry, 1e-4f)
    }

    @Test
    fun mahonyAhrs_seedsAndHoldsUprightGravity() {
        val ahrs = MahonyAhrs()
        repeat(60) {
            ahrs.updateIMU(
                gx = 0f,
                gy = 0f,
                gz = 0f,
                ax = 0f,
                ay = 9.80665f,
                az = 0f,
                dtSec = 0.005f,
            )
        }
        val (ux, uy, uz) = ahrs.quaternion.conjugate().rotateVector(0f, 0f, 1f)
        assertTrue("Expected uy > 0.99 but was $uy", uy > 0.99f)
        assertEquals(0f, ux, 0.02f)
        assertEquals(0f, uz, 0.02f)
    }

    @Test
    fun mahonyAhrs_rejectsDynamicLinearShake_keepsHorizonSteady() {
        val ahrs = MahonyAhrs()
        ahrs.seedFromGravity(0f, 9.80665f, 0f)
        // Simulate lateral shaking (+/- 6 m/s^2) while phone stays upright with zero rotation
        for (i in 0 until 200) {
            val lateralShake = 6.0f * sin(i * 0.2f)
            ahrs.updateIMU(
                gx = 0f,
                gy = 0f,
                gz = 0f,
                ax = lateralShake,
                ay = 9.80665f,
                az = 0f,
                dtSec = 0.005f,
            )
        }
        val (ux, uy, _) = ahrs.quaternion.conjugate().rotateVector(0f, 0f, 1f)
        val rollDeg = Math.toDegrees(atan2(-ux.toDouble(), uy.toDouble()))
        assertTrue("Expected roll error < 2 deg under shake, got $rollDeg", abs(rollDeg) < 2.0)
    }

    @Test
    fun mahonyAhrs_tracksFull360RollContinuously() {
        val ahrs = MahonyAhrs()
        ahrs.seedFromGravity(0f, 9.80665f, 0f)
        val dt = 0.005f // 200 Hz
        val omegaCw = PI.toFloat() // 180 deg/s CW -> gz = -pi
        var theta = 0f
        var maxErrDeg = 0.0

        repeat(400) { // 2.0s = full 360 deg roll
            theta += omegaCw * dt
            val ax = -9.80665f * sin(theta)
            val ay = 9.80665f * cos(theta)
            ahrs.updateIMU(
                gx = 0f,
                gy = 0f,
                gz = -omegaCw,
                ax = ax,
                ay = ay,
                az = 0f,
                dtSec = dt,
            )
            val (ux, uy, _) = ahrs.quaternion.conjugate().rotateVector(0f, 0f, 1f)
            val estRad = atan2(-ux, uy)
            var diff = (estRad - theta).toDouble()
            while (diff > PI) diff -= 2 * PI
            while (diff < -PI) diff += 2 * PI
            maxErrDeg = maxOf(maxErrDeg, abs(Math.toDegrees(diff)))
        }
        assertTrue("Max 360-deg tracking error too high: $maxErrDeg deg", maxErrDeg < 2.0)
    }

    @Test
    fun orientationBuffer_interpolatesAndGuardsClockMismatch() {
        val buffer = OrientationBuffer()
        buffer.push(
            OrientationSample(
                timestampNs = 1_000_000_000L,
                quaternion = Quaternion.IDENTITY,
                unwrappedRollRad = 0f,
                compensationRad = 0f,
            )
        )
        buffer.push(
            OrientationSample(
                timestampNs = 1_100_000_000L,
                quaternion = Quaternion.fromAxisAngle(0f, 0f, 1f, 1.0f),
                unwrappedRollRad = 1.0f,
                compensationRad = -1.0f,
            )
        )

        val mid = buffer.sampleAt(1_050_000_000L)
        assertNotNull(mid)
        assertTrue(abs((mid?.compensationRad ?: 0f) - (-0.5f)) < 1e-3f)

        // Clock-domain mismatch (e.g., 2s behind) must return latest sample, NOT stale first sample
        val mismatched = buffer.sampleAt(100_000L)
        assertNotNull(mismatched)
        assertEquals(-1.0f, mismatched?.compensationRad ?: 0f, 1e-4f)
    }
}
