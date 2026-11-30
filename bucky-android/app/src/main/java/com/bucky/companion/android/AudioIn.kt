package com.bucky.companion.android

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import com.bucky.companion.data.AppLog

/**
 * The microphone: 16 kHz, 16-bit, mono, handed over 20 ms at a time (640 bytes), which is what the speech gate, the wake-word recogniser and the server's ears all expect. One thread, and it
 * does nothing but read: what is done with the audio happens somewhere else (ListenService), so that a slow recogniser can never make the microphone drop sound.
 */
class AudioIn(private val onFrame: (ByteArray) -> Unit, private val onFail: (String) -> Unit, private val source: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION,
              /** Talk over the friend: the phone's echo canceller takes the friend's own voice out of the microphone, so the person can interrupt by speaking (VOICE_COMMUNICATION is the source Android
               *  applies it to, the one every calling app uses). */
              private val echoCancel: Boolean = false) {
    @Volatile private var running = false
    private var thread: Thread? = null

    val active get() = running

    @SuppressLint("MissingPermission")
    @Synchronized fun start(): Boolean {
        if (running) return true
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) { onFail("this phone gave no microphone buffer"); return false }
        val rec = try {
            AudioRecord(if (echoCancel) MediaRecorder.AudioSource.VOICE_COMMUNICATION else source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, FRAME * 16))
        } catch (e: Exception) { onFail("the microphone could not be opened: ${e.message}"); return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); onFail("the microphone is busy or not allowed"); return false }
        val effects = if (echoCancel) attachEffects(rec.audioSessionId) else emptyList()
        running = true
        thread = Thread({
            try {
                rec.startRecording()
                val buf = ByteArray(FRAME)
                while (running) {
                    var got = 0
                    while (got < FRAME && running) {
                        val n = rec.read(buf, got, FRAME - got)
                        if (n < 0) { onFail("the microphone stopped (code $n)"); running = false; break }
                        got += n
                    }
                    if (got == FRAME) onFrame(buf.copyOf())
                }
            } catch (e: Exception) {
                AppLog.add("mic", "stopped: ${e.message}")
                onFail(e.message ?: "the microphone stopped")
            } finally {
                try { rec.stop() } catch (e: IllegalStateException) { /* not started */ }
                effects.forEach { try { it.release() } catch (e: Exception) { /* already gone */ } }
                rec.release()
                running = false
            }
        }, "bucky-mic").also { it.priority = Thread.MAX_PRIORITY; it.start() }
        return true
    }

    private fun attachEffects(session: Int): List<AudioEffect> {
        val out = ArrayList<AudioEffect>()
        try { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(session)?.let { it.setEnabled(true); out += it } } catch (e: Exception) { AppLog.add("mic", "no echo canceller: ${e.message}") }
        try { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(session)?.let { it.setEnabled(true); out += it } } catch (e: Exception) { /* the call still works without it */ }
        AppLog.add("mic", if (out.any { it is AcousticEchoCanceler }) "echo canceller on: you can talk over the friend" else "this phone gave no echo canceller")
        return out
    }

    @Synchronized fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME = 640            // 20 ms of 16-bit samples
    }
}
