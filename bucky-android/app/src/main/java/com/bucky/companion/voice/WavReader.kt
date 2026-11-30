package com.bucky.companion.voice

/** A WAV file from the server's voices, read just enough to play it: 16-bit PCM, any rate, mono or stereo. Anything else is refused, and the phone's own voice speaks instead. */
class Wav(val sampleRate: Int, val channels: Int, val pcm: ByteArray) {
    val durationMs get() = pcm.size / 2 / channels * 1000L / sampleRate
}

object WavReader {
    fun parse(bytes: ByteArray): Wav? {
        if (bytes.size < 44 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
        var pos = 12
        var rate = 0
        var channels = 0
        var bits = 0
        var format = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = le32(bytes, pos + 4)
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    if (size < 16 || body + 16 > bytes.size) return null
                    format = le16(bytes, body); channels = le16(bytes, body + 2); rate = le32(bytes, body + 4); bits = le16(bytes, body + 14)
                }
                "data" -> {
                    if (format != 1 && format != 0xFFFE || bits != 16 || channels !in 1..2 || rate !in 8_000..48_000) return null
                    val end = if (size < 0 || body + size > bytes.size) bytes.size else body + size           // a streamed file may claim a huge size: take what is there
                    return Wav(rate, channels, bytes.copyOfRange(body, end))
                }
            }
            if (size < 0) return null
            pos = body + size + (size and 1)
        }
        return null
    }

    private fun le16(b: ByteArray, i: Int) = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)
    private fun le32(b: ByteArray, i: Int) = le16(b, i) or (le16(b, i + 2) shl 16)
}
