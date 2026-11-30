package com.bucky.companion.android

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/** Where PCM goes to be played: an AudioTrack on the phone, a fake in the tests. */
interface PcmSink {
    /** Writes 16-bit mono samples; blocks while the buffer is full. Returns the bytes written, or a negative number if the sink is gone. */
    fun write(data: ByteArray, offset: Int, length: Int): Int
    fun play()
    fun pause()
    fun flush()
    fun release()
    /** How many frames (samples) have really come out of the loudspeaker so far. */
    fun playedFrames(): Long
}

class AudioTrackSink(rate: Int, call: Boolean = false) : PcmSink {
    private val track: AudioTrack = run {
        val format = AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // in a call (talk over the friend) the voice is a call's voice: that is the sound the phone's echo canceller knows to take out of the microphone
        val attrs = AudioAttributes.Builder().setUsage(if (call) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        AudioTrack.Builder().setAudioAttributes(attrs).setAudioFormat(format).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min, rate))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build()   // a second of buffer: the network may stall for a moment
    }

    override fun write(data: ByteArray, offset: Int, length: Int) = track.write(data, offset, length)
    override fun play() = track.play()
    override fun pause() = try { track.pause() } catch (e: IllegalStateException) { /* released */ }
    override fun flush() = try { track.flush() } catch (e: IllegalStateException) { /* released */ }
    override fun release() { try { track.stop() } catch (e: IllegalStateException) { /* stopped */ }; track.release() }
    override fun playedFrames() = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
}

/**
 * The friend's voice as it arrives: PCM clips are written to the loudspeaker the moment they come, so the first sound plays while the rest of the reply is still being made. One stream per reply:
 * [start], then [write] for every frame, then [end] (its callback runs when the last sample has really been played, not when it was handed over). [stop] throws away what has not played
 * (the person spoke, or tapped, or another turn began) and never runs the callback of the stream it stopped.
 */
class PcmPlayer(private val newSink: (Int) -> PcmSink, private val pollMs: Long = 20) {
    private sealed interface Item {
        class Data(val bytes: ByteArray) : Item
        class End(val done: () -> Unit) : Item
    }

    private inner class Stream(val rate: Int) {
        val sink = newSink(rate)
        val queue = LinkedBlockingQueue<Item>()
        val stopped = AtomicBoolean(false)
        @Volatile var written = 0L
        val thread = Thread({ run() }, "bucky-voice-out").also { it.isDaemon = true }

        fun run() {
            var started = false
            try {
                while (!stopped.get()) {
                    when (val item = queue.take()) {
                        is Item.Data -> {
                            var at = 0
                            while (at < item.bytes.size && !stopped.get()) {
                                val n = sink.write(item.bytes, at, item.bytes.size - at)
                                if (n < 0) return
                                at += n
                                written += n / 2
                                if (!started) { sink.play(); started = true }
                            }
                        }
                        is Item.End -> {
                            if (!started) { sink.play(); started = true }
                            val left = written - sink.playedFrames()
                            val deadline = System.currentTimeMillis() + left * 1000 / rate + 1500
                            while (!stopped.get() && sink.playedFrames() < written && System.currentTimeMillis() < deadline) Thread.sleep(pollMs)
                            if (!stopped.get()) item.done()
                            return
                        }
                    }
                }
            } catch (e: InterruptedException) {
                /* stopped */
            } finally {
                sink.release()
            }
        }
    }

    @Volatile private var current: Stream? = null

    val active get() = current != null

    @Synchronized fun start(rate: Int) {
        stop()
        current = Stream(rate).also { it.thread.start() }
    }

    @Synchronized fun write(bytes: ByteArray) {
        current?.queue?.put(Item.Data(bytes))
    }

    /** No more audio will come for this reply: [done] runs after the last of it has been played. */
    @Synchronized fun end(done: () -> Unit) {
        val s = current ?: run { done(); return }
        s.queue.put(Item.End { synchronized(this) { if (current === s) current = null }; done() })
    }

    @Synchronized fun stop() {
        val s = current ?: return
        current = null
        s.stopped.set(true)
        s.queue.clear()
        s.sink.pause()
        s.sink.flush()
        s.thread.interrupt()
    }
}
