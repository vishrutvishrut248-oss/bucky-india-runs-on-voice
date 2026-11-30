package com.bucky.companion.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class WavReaderTest {
    private fun le(v: Int, bytes: Int) = ByteArray(bytes) { ((v shr (8 * it)) and 0xff).toByte() }

    private fun wav(rate: Int = 24_000, channels: Int = 1, bits: Int = 16, format: Int = 1, samples: Int = 2400, dataSize: Int? = null, extraChunk: Boolean = false): ByteArray {
        val data = ByteArray(samples * channels * bits / 8) { (it % 100).toByte() }
        val out = ByteArrayOutputStream()
        out.write("RIFF".toByteArray()); out.write(le(36 + data.size, 4)); out.write("WAVE".toByteArray())
        if (extraChunk) { out.write("LIST".toByteArray()); out.write(le(5, 4)); out.write(ByteArray(6)) }          // an odd-sized chunk is padded to even
        out.write("fmt ".toByteArray()); out.write(le(16, 4)); out.write(le(format, 2)); out.write(le(channels, 2)); out.write(le(rate, 4))
        out.write(le(rate * channels * bits / 8, 4)); out.write(le(channels * bits / 8, 2)); out.write(le(bits, 2))
        out.write("data".toByteArray()); out.write(le(dataSize ?: data.size, 4)); out.write(data)
        return out.toByteArray()
    }

    @Test fun `a voice file is read`() {
        val w = WavReader.parse(wav())!!
        assertEquals(24_000, w.sampleRate); assertEquals(1, w.channels); assertEquals(4800, w.pcm.size); assertEquals(100L, w.durationMs)
    }

    @Test fun `stereo, and a chunk before the format, are fine`() {
        assertEquals(2, WavReader.parse(wav(channels = 2))!!.channels)
        assertNotNull(WavReader.parse(wav(extraChunk = true)))
    }

    @Test fun `a streamed file that claims a huge size is read as far as it goes`() {
        val w = WavReader.parse(wav(dataSize = -1))!!
        assertEquals(4800, w.pcm.size)
    }

    @Test fun `what cannot be played is refused`() {
        assertNull(WavReader.parse(wav(bits = 8)))
        assertNull(WavReader.parse(wav(format = 3)))
        assertNull(WavReader.parse(wav(rate = 1000)))
        assertNull(WavReader.parse("not a wav file at all, just some text that is long enough to pass the size check".toByteArray()))
        assertNull(WavReader.parse(ByteArray(10)))
        assertNull(WavReader.parse(wav().copyOf(30)))
    }
}
