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
    fun mahonyAhrs_convergesToUprightGravity() {
        val ahrs = MahonyAhrs()
        repeat(60) {
            ahrs.updateIMU(
                gx = 0f,
                gy = 0f,
                gz = 0f,
                ax = 0f,
                ay = 9.81f,
                az = 0f,
                dtSec = 0.02f,
            )
        }
        val (ux, uy, uz) = ahrs.quaternion.conjugate().rotateVector(0f, 0f, 1f)
        assertTrue("Expected uy > 0.9 but was $uy", uy > 0.9f)
        assertEquals(0f, ux, 0.1f)
        assertEquals(0f, uz, 0.15f)
    }

    @Test
    fun orientationBuffer_interpolatesAcrossTimestamps() {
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
                timestampNs = 2_000_000_000L,
                quaternion = Quaternion.fromAxisAngle(0f, 0f, 1f, 1.0f),
                unwrappedRollRad = 1.0f,
                compensationRad = -1.0f,
            )
        )

        val mid = buffer.sampleAt(1_500_000_000L)
        assertNotNull(mid)
        assertTrue(abs((mid?.compensationRad ?: 0f) - (-0.5f)) < 1e-3f)
    }
}
