package com.bucky.companion.emergency

import kotlin.math.PI
import kotlin.math.sin

/**
 * The siren, made on the spot instead of shipped as a file: a two-tone wail that rises and falls between [lowHz] and [highHz]. It is built to loop without a click (it holds a whole number of
 * sweeps and starts and ends at the same point of the wave), is loud on purpose, and is the same on every phone.
 */
object SirenWave {
    const val SAMPLE_RATE = 22_050

    /** 16-bit mono PCM, little endian, [sweeps] full rises and falls of [sweepSeconds] each. */
    fun pcm16(sweeps: Int = 2, sweepSeconds: Double = 1.4, lowHz: Double = 650.0, highHz: Double = 1450.0, amplitude: Double = 0.92): ShortArray {
        val perSweep = (sweepSeconds * SAMPLE_RATE).toInt()
        val step = DoubleArray(perSweep) { i ->
            val t = i.toDouble() / perSweep                                                        // 0..1 through one sweep
            val tri = if (t < 0.5) t * 2 else 2 - t * 2                                            // rises, then falls
            2 * PI * (lowHz + (highHz - lowHz) * tri) / SAMPLE_RATE
        }
        val total = step.sum()
        val scale = 2 * PI * Math.round(total / (2 * PI)) / total                                  // the sweep ends on a whole number of cycles: the loop has no click
        val one = ShortArray(perSweep)
        var phase = 0.0
        for (i in 0 until perSweep) {
            phase += step[i] * scale
            one[i] = (sin(phase) * amplitude * Short.MAX_VALUE).toInt().toShort()
        }
        return ShortArray(perSweep * sweeps) { one[it % perSweep] }
    }

    fun bytes(samples: ShortArray): ByteArray {
        val b = ByteArray(samples.size * 2)
        for (i in samples.indices) { b[2 * i] = (samples[i].toInt() and 0xff).toByte(); b[2 * i + 1] = (samples[i].toInt() shr 8).toByte() }
        return b
    }
}
