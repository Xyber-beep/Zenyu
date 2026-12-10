package com.example.sensor

import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Quaternion(
    val w: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
) {
    fun norm(): Float = sqrt(w * w + x * x + y * y + z * z)

    fun normalized(): Quaternion {
        val n = norm()
        if (n < 1e-6f) return IDENTITY
        val inv = 1f / n
        return Quaternion(w * inv, x * inv, y * inv, z * inv)
    }

    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    operator fun times(q: Quaternion): Quaternion {
        return Quaternion(
            w = w * q.w - x * q.x - y * q.y - z * q.z,
            x = w * q.x + x * q.w + y * q.z - z * q.y,
            y = w * q.y - x * q.z + y * q.w + z * q.x,
            z = w * q.z + x * q.y - y * q.x + z * q.w,
        )
    }

    fun dot(other: Quaternion): Float = w * other.w + x * other.x + y * other.y + z * other.z

    /**
     * Rotates vector v = (vx, vy, vz) by this unit quaternion: q * (0, v) * q^-1.
     */
    fun rotateVector(vx: Float, vy: Float, vz: Float): Triple<Float, Float, Float> {
        val qx = x
        val qy = y
        val qz = z
        val qw = w

        val ix = qw * vx + qy * vz - qz * vy
        val iy = qw * vy + qz * vx - qx * vz
        val iz = qw * vz + qx * vy - qy * vx
        val iw = -qx * vx - qy * vy - qz * vz

        val rx = ix * qw + iw * -qx + iy * -qz - iz * -qy
        val ry = iy * qw + iw * -qy + iz * -qx - ix * -qz
        val rz = iz * qw + iw * -qz + ix * -qy - iy * -qx
        return Triple(rx, ry, rz)
    }

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)

        fun slerp(a: Quaternion, b: Quaternion, t: Float): Quaternion {
            val clampedT = t.coerceIn(0f, 1f)
            var q1 = a.normalized()
            var q2 = b.normalized()
            var cosTheta = q1.dot(q2)

            // Shortest-path interpolation
            if (cosTheta < 0f) {
                q2 = Quaternion(-q2.w, -q2.x, -q2.y, -q2.z)
                cosTheta = -cosTheta
            }

            if (cosTheta > 0.9995f) {
                return Quaternion(
                    w = q1.w + clampedT * (q2.w - q1.w),
                    x = q1.x + clampedT * (q2.x - q1.x),
                    y = q1.y + clampedT * (q2.y - q1.y),
                    z = q1.z + clampedT * (q2.z - q1.z),
                ).normalized()
            }

            val theta0 = acos(cosTheta.coerceIn(-1f, 1f))
            val theta = theta0 * clampedT
            val sinTheta = sin(theta)
            val sinTheta0 = sin(theta0)

            val s0 = cos(theta) - cosTheta * sinTheta / sinTheta0
            val s1 = sinTheta / sinTheta0

            return Quaternion(
                w = s0 * q1.w + s1 * q2.w,
                x = s0 * q1.x + s1 * q2.x,
                y = s0 * q1.y + s1 * q2.y,
                z = s0 * q1.z + s1 * q2.z,
            ).normalized()
        }

        fun fromAxisAngle(ax: Float, ay: Float, az: Float, angleRad: Float): Quaternion {
            val half = angleRad * 0.5f
            val s = sin(half)
            val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-6f)
            return Quaternion(
                w = cos(half),
                x = (ax / len) * s,
                y = (ay / len) * s,
                z = (az / len) * s,
            ).normalized()
        }

        /**
         * Converts Android SensorManager 3x3 rotation matrix (row-major) into Quaternion.
         */
        fun fromRotationMatrix3x3(m: FloatArray): Quaternion {
            if (m.size < 9) return IDENTITY
            val trace = m[0] + m[4] + m[8]
            val q = if (trace > 0f) {
                val s = sqrt(trace + 1.0f) * 2f
                Quaternion(
                    w = 0.25f * s,
                    x = (m[7] - m[5]) / s,
                    y = (m[2] - m[6]) / s,
                    z = (m[3] - m[1]) / s,
                )
            } else if (m[0] > m[4] && m[0] > m[8]) {
                val s = sqrt(1.0f + m[0] - m[4] - m[8]) * 2f
                Quaternion(
                    w = (m[7] - m[5]) / s,
                    x = 0.25f * s,
                    y = (m[1] + m[3]) / s,
                    z = (m[2] + m[6]) / s,
                )
            } else if (m[4] > m[8]) {
                val s = sqrt(1.0f + m[4] - m[0] - m[8]) * 2f
                Quaternion(
                    w = (m[2] - m[6]) / s,
                    x = (m[1] + m[3]) / s,
                    y = 0.25f * s,
                    z = (m[5] + m[7]) / s,
                )
            } else {
                val s = sqrt(1.0f + m[8] - m[0] - m[4]) * 2f
                Quaternion(
                    w = (m[3] - m[1]) / s,
                    x = (m[2] + m[6]) / s,
                    y = (m[5] + m[7]) / s,
                    z = 0.25f * s,
                )
            }
            return q.normalized()
        }
    }
}
