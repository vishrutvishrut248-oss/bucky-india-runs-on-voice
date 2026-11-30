package com.bucky.companion.wake

import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * Decides which of the microphone's audio the wake-word recogniser has to look at. A phone that decoded every second of the day would be warm in a pocket; speech is a small part of
 * it, so a plain energy gate (the loudness of each 20 ms against the room's own noise, with a short run-up and a half-second tail) finds it, and everything else is skipped.
 *
 * It also keeps the audio of the speech it is inside, with the quarter second before it: when the name is heard, the rest of that very sentence ("Bucky, what is the weather") is already
 * here and is sent to the server, so that the person does not have to say it again.
 */
class SpeechGate(
    private val frameSamples: Int = 320,                // 20 ms at 16 kHz
    private val startFrames: Int = 3,
    // LATENCY: 300 ms of quiet ends the turn (was 500 ms). Still long enough that a breath between two
    // words does not cut the person off, but it takes 200 ms off every single reply.
    private val hangoverFrames: Int = 15,
    private val preRollFrames: Int = 12,
    private val minRms: Double = 300.0,
    private val noiseFactor: Double = 3.0,
    private val maxSegmentFrames: Int = 750,            // 15 s: a pocket full of a long conversation is not one sentence
) {
    sealed interface Out {
        /** Audio for the recogniser; [first] is true for the first frames of a stretch of speech (they include the run-up). */
        class Audio(val pcm: ByteArray, val first: Boolean) : Out
        data object Ended : Out
    }

    private var noise = 120.0
    private var loud = 0
    private var quiet = 0
    private var inSpeech = false
    private val preRoll = ArrayDeque<ByteArray>()
    private var segment = ByteArrayOutputStream()
    private var segmentFrames = 0
    private var finished = ByteArray(0)
    private val window = ArrayDeque<Double>()               // the loudness of the last two seconds of a stretch of "speech": speech moves, a fan does not

    val speaking get() = inSpeech

    /** The audio of the stretch of speech that is going on, or of the last one that ended (from its run-up), as 16-bit PCM: the recogniser's verdict on a sentence comes after the sentence is over. */
    fun segment(): ByteArray = if (inSpeech) segment.toByteArray() else finished

    fun reset() { inSpeech = false; loud = 0; quiet = 0; preRoll.clear(); window.clear(); segment = ByteArrayOutputStream(); segmentFrames = 0; finished = ByteArray(0) }

    /** One frame of 16-bit little-endian PCM (any size, but about 20 ms is what the thresholds were chosen for). */
    fun feed(frame: ByteArray): List<Out> {
        val rms = rms(frame)
        val threshold = maxOf(minRms, noise * noiseFactor)
        val isLoud = rms >= threshold
        val out = ArrayList<Out>(2)
        if (!inSpeech) {
            if (!isLoud) noise = 0.95 * noise + 0.05 * rms                    // the room's own noise, followed slowly, and only while nobody is talking
            preRoll.addLast(frame)
            while (preRoll.size > preRollFrames) preRoll.removeFirst()
            loud = if (isLoud) loud + 1 else 0
            if (loud >= startFrames) {
                inSpeech = true; quiet = 0; segment = ByteArrayOutputStream(); segmentFrames = 0
                val run = ByteArrayOutputStream()
                preRoll.forEach { run.write(it); segment.write(it); segmentFrames++ }
                preRoll.clear()
                out += Out.Audio(run.toByteArray(), true)
            }
            return out
        }
        segment.write(frame); segmentFrames++
        out += Out.Audio(frame, false)
        quiet = if (isLoud) 0 else quiet + 1
        window.addLast(rms)
        while (window.size > STEADY_FRAMES) window.removeFirst()
        val steady = window.size == STEADY_FRAMES && window.max() / (window.min() + 1.0) < STEADY_RATIO
        if (steady) noise = window.average()                                  // a loudness that does not move for two seconds is the room, not a person: learn it and stop listening to it
        if (quiet >= hangoverFrames || segmentFrames >= maxSegmentFrames || steady) {
            finished = segment.toByteArray()
            inSpeech = false; loud = 0; quiet = 0; window.clear()
            out += Out.Ended
        }
        return out
    }

    companion object {
        private const val STEADY_FRAMES = 100
        private const val STEADY_RATIO = 1.8

        fun rms(frame: ByteArray): Double {
            val n = frame.size / 2
            if (n == 0) return 0.0
            var sum = 0.0
            for (i in 0 until n) {
                val s = ((frame[2 * i + 1].toInt() shl 8) or (frame[2 * i].toInt() and 0xff)).toShort().toInt()
                sum += s.toDouble() * s
            }
            return sqrt(sum / n)
        }
    }
}
