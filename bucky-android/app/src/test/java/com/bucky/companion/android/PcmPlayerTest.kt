package com.bucky.companion.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** A loudspeaker that plays what it is given at the speed the test says: nothing comes out until [advance] is called. */
class FakeSink(private val capacityFrames: Int = Int.MAX_VALUE) : PcmSink {
    val written = java.io.ByteArrayOutputStream()
    @Volatile var played = 0L
    @Volatile var playing = false
    @Volatile var flushed = 0
    @Volatile var released = false
    private val lock = Object()

    override fun write(data: ByteArray, offset: Int, length: Int): Int {
        synchronized(lock) {
            while (!released && (written.size() / 2 - played) + length / 2 > capacityFrames) lock.wait(5)          // a full buffer: the writer waits, as a real one does
            if (released) return -1
            written.write(data, offset, length)
        }
        return length
    }
    override fun play() { playing = true }
    override fun pause() { playing = false }
    override fun flush() { flushed++; synchronized(lock) { played = (written.size() / 2).toLong(); lock.notifyAll() } }
    override fun release() { released = true; synchronized(lock) { lock.notifyAll() } }
    override fun playedFrames() = played
    fun advance(frames: Long) { synchronized(lock) { played = minOf(written.size() / 2L, played + frames); lock.notifyAll() } }
    fun everything() { advance(Long.MAX_VALUE / 4) }
}

class PcmPlayerTest {
    private fun clip(frames: Int, v: Int = 100) = ByteArray(frames * 2) { (v + it % 7).toByte() }

    private fun waitFor(what: String, ms: Long = 3000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!ok() && System.currentTimeMillis() < end) Thread.sleep(5)
        assertTrue(what, ok())
    }

    private fun player(sinks: MutableList<FakeSink>, rates: MutableList<Int> = ArrayList(), capacity: Int = Int.MAX_VALUE) = PcmPlayer({ rate -> rates += rate; FakeSink(capacity).also { sinks += it } }, pollMs = 2)

    @Test fun `the first clip is playing before the rest of the reply has arrived`() {
        val sinks = ArrayList<FakeSink>(); val rates = ArrayList<Int>()
        val p = player(sinks, rates)
        p.start(24_000)
        p.write(clip(4_800))
        waitFor("the first clip reaches the loudspeaker") { sinks.firstOrNull()?.written?.size() == 9_600 }
        assertTrue(sinks[0].playing)
        assertEquals(listOf(24_000), rates)
        p.write(clip(4_800, 50))
        waitFor("the second clip follows") { sinks[0].written.size() == 19_200 }
        p.stop()
    }

    @Test fun `the audio is written in the order it arrived`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks)
        p.start(24_000)
        val a = clip(100, 10); val b = clip(100, 60); val c = clip(100, 110)
        p.write(a); p.write(b); p.write(c)
        waitFor("all of it") { sinks[0].written.size() == 600 }
        assertTrue((a + b + c).contentEquals(sinks[0].written.toByteArray()))
        p.stop()
    }

    @Test fun `the end of a reply is reported when its last sample has been played, not when it was handed over`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks)
        val done = CountDownLatch(1)
        p.start(24_000)
        p.write(clip(2_400))
        p.end { done.countDown() }
        waitFor("everything written") { sinks[0].written.size() == 4_800 }
        assertFalse("not yet: nothing has been played", done.await(150, TimeUnit.MILLISECONDS))
        sinks[0].advance(1_200)
        assertFalse("half way is not the end", done.await(100, TimeUnit.MILLISECONDS))
        sinks[0].everything()
        assertTrue(done.await(2, TimeUnit.SECONDS))
        assertTrue(sinks[0].released)
        waitFor("the player is free again") { !p.active }
    }

    @Test fun `stopping throws away what has not played and never reports an end`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks, capacity = 2_400)                                                    // a small buffer: most of the reply is still waiting to be written
        val ended = AtomicInteger()
        p.start(24_000)
        repeat(10) { p.write(clip(2_400)) }
        p.end { ended.incrementAndGet() }
        waitFor("it has begun") { sinks[0].written.size() >= 4_800 }
        p.stop()
        waitFor("the loudspeaker is released") { sinks[0].released }
        assertTrue(sinks[0].flushed >= 1)
        assertFalse(sinks[0].playing)
        assertTrue("most of the reply was never written", sinks[0].written.size() < 48_000)
        Thread.sleep(100)
        assertEquals(0, ended.get())
        assertFalse(p.active)
    }

    @Test fun `a new reply replaces the one that is still playing`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks)
        p.start(24_000)
        p.write(clip(2_400))
        waitFor("first begun") { sinks.size == 1 && sinks[0].written.size() > 0 }
        p.start(24_000)
        waitFor("the first one was stopped") { sinks[0].released }
        p.write(clip(1_200, 77))
        waitFor("the second one plays") { sinks.size == 2 && sinks[1].written.size() == 2_400 }
        assertEquals(4_800, sinks[0].written.size())
        p.stop()
    }

    @Test fun `audio with no reply open is ignored, and an end with nothing playing reports at once`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks)
        p.write(clip(100))
        assertTrue(sinks.isEmpty())
        val done = AtomicInteger()
        p.end { done.incrementAndGet() }
        assertEquals(1, done.get())
    }

    @Test fun `a loudspeaker that disappears ends the stream quietly`() {
        val sinks = ArrayList<FakeSink>()
        val p = player(sinks)
        p.start(24_000)
        p.write(clip(100))
        waitFor("begun") { sinks.isNotEmpty() && sinks[0].written.size() == 200 }
        sinks[0].release()
        p.write(clip(100))
        Thread.sleep(80)
        p.stop()
    }

    @Test fun `the soft tick is short quiet and fades in and out`() {
        val s = Earcon.samples()
        assertEquals(24_000 * 120 / 1000, s.size)
        assertEquals(0, s.first().toInt())
        assertTrue(Math.abs(s.last().toInt()) < 400)
        assertTrue("quiet: well under half the full scale", s.maxOf { Math.abs(it.toInt()) } < 0.3 * Short.MAX_VALUE)
        assertTrue("but it can be heard", s.maxOf { Math.abs(it.toInt()) } > 0.1 * Short.MAX_VALUE)
    }
}
