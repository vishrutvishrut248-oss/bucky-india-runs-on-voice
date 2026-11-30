package com.bucky.companion.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpeechGateTest {
    private fun frame(amplitude: Double, hz: Double = 300.0, phase: Int = 0): ByteArray {
        val b = ByteArray(640)
        for (i in 0 until 320) {
            val s = (sin(2 * PI * hz * (phase * 320 + i) / 16000.0) * amplitude).toInt().toShort().toInt()
            b[2 * i] = (s and 0xff).toByte(); b[2 * i + 1] = (s shr 8).toByte()
        }
        return b
    }

    private val quiet get() = frame(40.0)
    private val loud get() = frame(6000.0)

    @Test fun `silence passes nothing`() {
        val gate = SpeechGate()
        repeat(200) { assertTrue(gate.feed(quiet).isEmpty()) }
        assertFalse(gate.speaking)
    }

    @Test fun `speech starts after a few loud frames and brings its run-up with it`() {
        val gate = SpeechGate()
        repeat(30) { gate.feed(quiet) }
        assertTrue(gate.feed(loud).isEmpty())
        assertTrue(gate.feed(loud).isEmpty())
        val out = gate.feed(loud)
        val audio = out.single() as SpeechGate.Out.Audio
        assertTrue(audio.first)
        assertEquals("12 frames of run-up, which include the three loud ones", 12 * 640, audio.pcm.size)
        assertTrue(gate.speaking)
        val next = gate.feed(loud).single() as SpeechGate.Out.Audio
        assertFalse(next.first)
        assertEquals(640, next.pcm.size)
    }

    @Test fun `half a second of quiet ends it`() {
        val gate = SpeechGate()
        repeat(10) { gate.feed(loud) }
        var ended = -1
        for (i in 1..40) if (gate.feed(quiet).any { it === SpeechGate.Out.Ended }) { ended = i; break }
        assertEquals(25, ended)
        assertFalse(gate.speaking)
    }

    @Test fun `a click is not speech`() {
        val gate = SpeechGate()
        repeat(30) { gate.feed(quiet) }
        gate.feed(loud); gate.feed(loud)
        gate.feed(quiet)
        repeat(30) { assertTrue(gate.feed(quiet).isEmpty()) }
        assertFalse(gate.speaking)
    }

    @Test fun `the sentence is kept, with its run-up, and is still there after it ended`() {
        val gate = SpeechGate()
        repeat(30) { gate.feed(quiet) }
        repeat(50) { gate.feed(loud) }
        assertEquals((12 + 47) * 640, gate.segment().size)                                       // the three frames that started it are in the run-up
        repeat(25) { gate.feed(quiet) }
        assertFalse(gate.speaking)
        assertTrue("the verdict on a sentence comes after it: its audio must still be here", gate.segment().size > 50 * 640)
        repeat(3) { gate.feed(loud) }
        assertTrue(gate.segment().size < 20 * 640)                                               // a new sentence has begun: the old one is gone
    }

    @Test fun `a noisy room raises the bar, a quiet one does not hide a soft voice`() {
        val noisy = SpeechGate()
        repeat(200) { noisy.feed(frame(900.0, 150.0, it)) }                                        // a fan: loud, steady, and learned as the room
        assertFalse(noisy.speaking)
        val soft = SpeechGate()
        repeat(30) { soft.feed(quiet) }
        repeat(5) { soft.feed(frame(1500.0)) }
        assertTrue(soft.speaking)
    }

    @Test fun `one very long sentence is cut into stretches`() {
        val gate = SpeechGate()
        var ended = 0
        repeat(1600) { if (gate.feed(loud).any { it === SpeechGate.Out.Ended }) ended++ }
        assertTrue(ended >= 1)
    }

    @Test fun `loudness is read from 16-bit little endian samples`() {
        assertEquals(0.0, SpeechGate.rms(ByteArray(0)), 0.0)
        val one = byteArrayOf(0x10, 0x27, 0x10, 0x27)                                            // 10000, 10000
        assertEquals(10000.0, SpeechGate.rms(one), 0.001)
    }
}
