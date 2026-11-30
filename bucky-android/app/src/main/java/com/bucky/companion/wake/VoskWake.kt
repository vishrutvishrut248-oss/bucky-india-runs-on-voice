package com.bucky.companion.wake

import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/** The wake-word recogniser: Vosk's small Hindi model restricted to a grammar of a few words (WakeWords). It only ever answers with words of the grammar, so most of what it is given produces nothing. */
class VoskWake(modelDir: File, grammarJson: String) : AutoCloseable {
    private val model: Model
    private val rec: Recognizer

    init {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        model = Model(modelDir.absolutePath)
        rec = Recognizer(model, 16000f, grammarJson).also { it.setWords(true) }
    }

    /** Audio in; JSON out when the recogniser decided a stretch of speech has ended (its own pause detector), otherwise null. */
    fun accept(pcm: ByteArray): String? = if (rec.acceptWaveForm(pcm, pcm.size)) rec.result else null

    /** The speech gate says a sentence is over: what the recogniser makes of it, and a fresh start. */
    fun finish(): String {
        val r = rec.finalResult
        rec.reset()
        return r
    }

    fun reset() = rec.reset()

    override fun close() {
        rec.close()
        model.close()
    }
}
