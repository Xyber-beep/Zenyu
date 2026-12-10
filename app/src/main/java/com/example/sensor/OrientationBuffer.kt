package com.example.sensor

import kotlin.math.PI
import kotlin.math.abs

data class OrientationSample(
    val timestampNs: Long,
    val quaternion: Quaternion,
    val unwrappedRollRad: Float,
    val compensationRad: Float,
)

/**
 * Thread-safe ring buffer for timestamp-synchronized camera frame & sensor orientation lookup.
 */
class OrientationBuffer(private val capacity: Int = 256) {
    private val lock = Any()
    private val samples = ArrayList<OrientationSample>(capacity)

    fun push(sample: OrientationSample) {
        synchronized(lock) {
            if (samples.size >= capacity) {
                samples.removeAt(0)
            }
            if (samples.isEmpty() || sample.timestampNs >= samples.last().timestampNs) {
                samples.add(sample)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            samples.clear()
        }
    }

    fun latest(): OrientationSample? {
        synchronized(lock) {
            return samples.lastOrNull()
        }
    }

    /**
     * Queries interpolated orientation sample matching [frameTimestampNs].
     * If camera HAL timestamps differ significantly (>5s) from sensor clock domain,
     * safely falls back to the latest low-latency sensor sample.
     */
    fun sampleAt(frameTimestampNs: Long): OrientationSample? {
        synchronized(lock) {
            if (samples.isEmpty()) return null
            val last = samples.last()
            if (frameTimestampNs <= 0L || abs(last.timestampNs - frameTimestampNs) > 5_000_000_000L) {
                return last
            }
            if (frameTimestampNs >= last.timestampNs) return last
            val first = samples.first()
            if (frameTimestampNs <= first.timestampNs) return first

            // Binary search for bracketing samples
            var low = 0
            var high = samples.lastIndex
            while (low <= high) {
                val mid = (low + high) ushr 1
                val midTs = samples[mid].timestampNs
                when {
                    midTs < frameTimestampNs -> low = mid + 1
                    midTs > frameTimestampNs -> high = mid - 1
                    else -> return samples[mid]
                }
            }
            val i1 = low.coerceIn(1, samples.lastIndex)
            val i0 = i1 - 1
            val s0 = samples[i0]
            val s1 = samples[i1]
            val span = (s1.timestampNs - s0.timestampNs).coerceAtLeast(1L)
            val t = ((frameTimestampNs - s0.timestampNs).toFloat() / span.toFloat()).coerceIn(0f, 1f)

            val q = Quaternion.slerp(s0.quaternion, s1.quaternion, t)
            val roll = s0.unwrappedRollRad + t * (s1.unwrappedRollRad - s0.unwrappedRollRad)
            val comp = interpolateAngleRad(s0.compensationRad, s1.compensationRad, t)
            return OrientationSample(
                timestampNs = frameTimestampNs,
                quaternion = q,
                unwrappedRollRad = roll,
                compensationRad = comp,
            )
        }
    }

    private fun interpolateAngleRad(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * PI.toFloat())
        if (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return a + diff * t
    }
}
