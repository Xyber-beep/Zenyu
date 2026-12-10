package com.example.sensor

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Mahony AHRS complementary quaternion filter fusing 3-axis gyroscope and 3-axis accelerometer
 * using hardware sensor timestamps (dt in seconds) with dynamic linear-acceleration gating.
 */
class MahonyAhrs(
    private var twoKp: Float = 2.0f * 1.35f,
    private var twoKi: Float = 2.0f * 0.05f,
) {
    var quaternion: Quaternion = Quaternion.IDENTITY
        private set

    var isSeeded: Boolean = false
        private set

    private var integralFBx: Float = 0f
    private var integralFBy: Float = 0f
    private var integralFBz: Float = 0f

    fun reset(initialQuaternion: Quaternion = Quaternion.IDENTITY) {
        quaternion = initialQuaternion.normalized()
        integralFBx = 0f
        integralFBy = 0f
        integralFBz = 0f
        isSeeded = initialQuaternion != Quaternion.IDENTITY
    }

    fun clearIntegralBias() {
        integralFBx = 0f
        integralFBy = 0f
        integralFBz = 0f
    }

    fun seedFromGravity(ax: Float, ay: Float, az: Float) {
        if (isSeeded) return
        val norm = sqrt(ax * ax + ay * ay + az * az)
        if (norm < 1.0f) return
        // Align measured gravity reaction vector (ax, ay, az) with world +Z (0, 0, 1)
        val nx = ax / norm
        val ny = ay / norm
        val nz = az / norm
        val dot = nz.coerceIn(-1f, 1f)
        quaternion = when {
            dot > 0.9995f -> Quaternion.IDENTITY
            dot < -0.9995f -> Quaternion(0f, 1f, 0f, 0f)
            else -> {
                val axisX = -ny
                val axisY = nx
                val axisLen = sqrt(axisX * axisX + axisY * axisY).coerceAtLeast(1e-6f)
                val angle = acos(dot)
                Quaternion.fromAxisAngle(axisX / axisLen, axisY / axisLen, 0f, -angle)
            }
        }
        isSeeded = true
    }

    /**
     * Updates the AHRS state with calibrated gyroscope (rad/s) and accelerometer (m/s^2) samples.
     * Rejects/attenuates accelerometer correction during rapid translational shaking so linear
     * acceleration does not pull the locked horizon off-level.
     */
    fun updateIMU(
        gx: Float,
        gy: Float,
        gz: Float,
        ax: Float,
        ay: Float,
        az: Float,
        dtSec: Float,
    ): Quaternion {
        if (dtSec <= 0f || dtSec > 0.25f) return quaternion

        seedFromGravity(ax, ay, az)

        var q0 = quaternion.w
        var q1 = quaternion.x
        var q2 = quaternion.y
        var q3 = quaternion.z

        var cgx = gx
        var cgy = gy
        var cgz = gz

        val accelNormSq = ax * ax + ay * ay + az * az
        if (accelNormSq > 1.0f) {
            val accelMag = sqrt(accelNormSq)
            val gravityDeviation = abs(accelMag - GRAVITY_MAGNITUDE)
            // Quadratic attenuation when linear acceleration deviates from 1g; zero trust above 3.8 m/s^2
            val linearTrust = (1f - (gravityDeviation / 3.8f).coerceIn(0f, 1f))
            val accTrust = linearTrust * linearTrust

            if (accTrust > 0.01f) {
                val invNorm = 1.0f / accelMag
                val nax = ax * invNorm
                val nay = ay * invNorm
                val naz = az * invNorm

                // Estimated direction of gravity in body frame from quaternion
                val halfvx = q1 * q3 - q0 * q2
                val halfvy = q0 * q1 + q2 * q3
                val halfvz = q0 * q0 - 0.5f + q3 * q3

                // Error is cross product between measured and estimated gravity direction
                val halfex = (nay * halfvz - naz * halfvy)
                val halfey = (naz * halfvx - nax * halfvz)
                val halfez = (nax * halfvy - nay * halfvx)

                val kpEff = twoKp * accTrust
                val kiEff = twoKi * accTrust

                if (kiEff > 0f) {
                    integralFBx = (integralFBx + kiEff * halfex * dtSec).coerceIn(-MAX_INTEGRAL_RAD_S, MAX_INTEGRAL_RAD_S)
                    integralFBy = (integralFBy + kiEff * halfey * dtSec).coerceIn(-MAX_INTEGRAL_RAD_S, MAX_INTEGRAL_RAD_S)
                    integralFBz = (integralFBz + kiEff * halfez * dtSec).coerceIn(-MAX_INTEGRAL_RAD_S, MAX_INTEGRAL_RAD_S)
                    cgx += integralFBx
                    cgy += integralFBy
                    cgz += integralFBz
                }

                cgx += kpEff * halfex
                cgy += kpEff * halfey
                cgz += kpEff * halfez
            }
        }

        // Integrate rate of change of quaternion
        val halfDt = 0.5f * dtSec
        val qa = q0
        val qb = q1
        val qc = q2

        q0 += (-qb * cgx - qc * cgy - q3 * cgz) * halfDt
        q1 += (qa * cgx + qc * cgz - q3 * cgy) * halfDt
        q2 += (qa * cgy - qb * cgz + q3 * cgx) * halfDt
        q3 += (qa * cgz + qb * cgy - qc * cgx) * halfDt

        quaternion = Quaternion(q0, q1, q2, q3).normalized()
        return quaternion
    }

    companion object {
        private const val GRAVITY_MAGNITUDE = 9.80665f
        private const val MAX_INTEGRAL_RAD_S = 0.15f
    }
}
