package com.example.sensor

import kotlin.math.sqrt

/**
 * Mahony AHRS complementary quaternion filter fusing 3-axis gyroscope and 3-axis accelerometer
 * using hardware sensor timestamps (dt in seconds).
 */
class MahonyAhrs(
    private var twoKp: Float = 2.0f * 1.5f,
    private var twoKi: Float = 2.0f * 0.04f,
) {
    var quaternion: Quaternion = Quaternion.IDENTITY
        private set

    private var integralFBx: Float = 0f
    private var integralFBy: Float = 0f
    private var integralFBz: Float = 0f

    private var initializedFromGravity = false

    fun reset(initialQuaternion: Quaternion = Quaternion.IDENTITY) {
        quaternion = initialQuaternion.normalized()
        integralFBx = 0f
        integralFBy = 0f
        integralFBz = 0f
        initializedFromGravity = initialQuaternion != Quaternion.IDENTITY
    }

    fun clearIntegralBias() {
        integralFBx = 0f
        integralFBy = 0f
        integralFBz = 0f
    }

    fun seedFromGravity(ax: Float, ay: Float, az: Float) {
        if (initializedFromGravity) return
        val norm = sqrt(ax * ax + ay * ay + az * az)
        if (norm < 1e-3f) return
        // Align device gravity vector (ax, ay, az) with world +Z (0, 0, 1)
        val nx = ax / norm
        val ny = ay / norm
        val nz = az / norm
        // Cross product of worldUp(0,0,1) and measured(nx,ny,nz) gives rotation axis
        val dot = nz.coerceIn(-1f, 1f)
        if (dot > 0.9995f) {
            quaternion = Quaternion.IDENTITY
        } else if (dot < -0.9995f) {
            quaternion = Quaternion(0f, 1f, 0f, 0f)
        } else {
            val axisX = -ny
            val axisY = nx
            val axisZ = 0f
            val axisLen = sqrt(axisX * axisX + axisY * axisY).coerceAtLeast(1e-6f)
            val angle = kotlin.math.acos(dot)
            quaternion = Quaternion.fromAxisAngle(axisX / axisLen, axisY / axisLen, axisZ, -angle)
        }
        initializedFromGravity = true
    }

    /**
     * Updates the AHRS state with calibrated gyroscope (rad/s) and accelerometer (m/s^2) samples.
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
        if (accelNormSq > 1e-4f) {
            val invNorm = 1.0f / sqrt(accelNormSq)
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

            if (twoKi > 0f) {
                integralFBx += twoKi * halfex * dtSec
                integralFBy += twoKi * halfey * dtSec
                integralFBz += twoKi * halfez * dtSec
                cgx += integralFBx
                cgy += integralFBy
                cgz += integralFBz
            }

            cgx += twoKp * halfex
            cgy += twoKp * halfey
            cgz += twoKp * halfez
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
}
