package com.bucky.companion.emergency

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SirenWaveTest {
    private val pcm = SirenWave.pcm16()

    @Test fun `it is loud, and is exactly the length asked for`() {
        assertEquals((1.4 * SirenWave.SAMPLE_RATE).toInt() * 2, pcm.size)
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("peak $peak", peak > 28_000)                                                                // 0.92 of full scale: a siren, not a hint
    }

    @Test fun `it sweeps between the two tones`() {
        val rate = SirenWave.SAMPLE_RATE
        fun hz(from: Double, ms: Int): Double {
            val start = (from * rate).toInt(); val n = rate * ms / 1000
            var crossings = 0
            for (i in start + 1 until start + n) if ((pcm[i - 1] < 0) != (pcm[i] < 0)) crossings++
            return crossings / 2.0 / (ms / 1000.0)
        }
        val low = hz(0.0, 40)                                  // the very start of a sweep
        val high = hz(0.68, 40)                                // the peak of the rise (half way through a 1.4 s sweep)
        assertTrue("low $low", low in 600.0..800.0)
        assertTrue("high $high", high in 1300.0..1500.0)
    }

    @Test fun `it loops without a click`() {
        val jump = abs(pcm.last().toInt() - pcm.first().toInt())
        val typicalStep = (1 until 2000).map { abs(pcm[it].toInt() - pcm[it - 1].toInt()) }.average()
        assertTrue("the step across the loop point ($jump) is no bigger than a normal one (${typicalStep.toInt()}) by more than a little", jump < typicalStep * 3 + 500)
    }

    @Test fun `bytes are little endian 16-bit`() {
        val b = SirenWave.bytes(shortArrayOf(1, -2, 256))
        assertEquals(listOf<Byte>(1, 0, -2, -1, 0, 1), b.toList())
    }
}
