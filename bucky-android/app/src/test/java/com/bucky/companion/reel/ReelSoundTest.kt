package com.bucky.companion.reel

import com.bucky.companion.net.Heard
import com.bucky.companion.talk.Sound
import com.bucky.companion.talk.Talk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class ReelSoundTest {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val sent = CopyOnWriteArrayList<Triple<Int, String, String>>()

    private fun frame() = ByteArray(640).also { b -> for (i in 0 until 320) { val v = if (i % 2 == 0) 3000 else -3000; b[2 * i] = (v and 0xFF).toByte(); b[2 * i + 1] = (v shr 8).toByte() } }

    private fun make(talk: Talk = Talk(), allowed: Boolean = true, answer: (ByteArray) -> Heard? = { Heard("speech", "Bhai aaj main aapko dikhaunga", "hinglish", 5.0) }) =
        ReelSound(scope, talk, { pcm, lang, cloud -> sent += Triple(pcm.size, lang, cloud); answer(pcm) }, { "hinglish" to "off" }, { allowed })

    private fun play(r: ReelSound, seconds: Double) = repeat((seconds * 50).toInt()) { r.onAudio(frame()) }

    private fun waitFor(ms: Long = 3000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!ok() && System.currentTimeMillis() < end) Thread.sleep(5); assertTrue(ok()) }

    @Test fun `what is said in the Reel reaches its card and the friend`() {
        val talk = Talk()
        val r = make(talk)
        r.capture(true)
        r.reelChanged("r1", "food_with_asha", "Easy biryani")
        assertEquals(Sound.Waiting, talk.state.value.reel!!.sound)
        play(r, 6.2)
        waitFor { r.transcriptFor("r1").isNotEmpty() }
        assertEquals("Bhai aaj main aapko dikhaunga", r.transcriptFor("r1"))
        val card = talk.state.value.reel!!
        assertEquals(Sound.Speech, card.sound)
        assertEquals("food_with_asha", card.handle)
        assertEquals("Bhai aaj main aapko dikhaunga", card.heard)
        assertEquals(1, sent.size)
        assertEquals("hinglish", sent[0].second)
        assertEquals("off", sent[0].third)
    }

    @Test fun `the friend waits for the first words when the sound is on, and not for ever`() = runBlocking {
        val r = make()
        r.capture(true)
        r.reelChanged("r1", "a", "b")
        scope.run { Thread { Thread.sleep(150); play(r, 6.2) }.start() }
        assertTrue(r.awaitFirst("r1", 3000))
        assertEquals("Bhai aaj main aapko dikhaunga", r.transcriptFor("r1"))
        val quiet = make()
        quiet.capture(true)
        quiet.reelChanged("r1", "a", "b")
        val started = System.currentTimeMillis()
        assertFalse(quiet.awaitFirst("r1", 200))
        assertTrue(System.currentTimeMillis() - started < 1500)
    }

    @Test fun `it does not wait at all when nothing can be heard`() = runBlocking {
        val off = make(allowed = false)
        off.reelChanged("r1", "a", "b")
        assertFalse(off.awaitFirst("r1", 5000))
        val noCapture = make()
        noCapture.reelChanged("r1", "a", "b")                                                         // allowed, but Android is not capturing: no permission yet
        assertFalse(noCapture.awaitFirst("r1", 5000))
    }

    @Test fun `a person who has not allowed it sends nothing and the card says so`() {
        val talk = Talk()
        val r = make(talk, allowed = false)
        r.capture(true)
        r.reelChanged("r1", "a", "b")
        play(r, 12.0)
        Thread.sleep(150)
        assertTrue(sent.isEmpty())
        assertEquals(Sound.Off, talk.state.value.reel!!.sound)
        assertEquals("", r.transcriptFor("r1"))
    }

    @Test fun `without the permission of Android the card asks for it`() {
        val talk = Talk()
        val r = make(talk)
        r.reelChanged("r1", "a", "b")
        assertEquals(Sound.NeedsPermission, talk.state.value.reel!!.sound)
        r.capture(true)
        assertEquals(Sound.Waiting, talk.state.value.reel!!.sound)
        r.blocked("Instagram does not share its sound")
        assertEquals(Sound.Blocked, talk.state.value.reel!!.sound)
    }

    @Test fun `swiping to the next Reel forgets the last one`() {
        val talk = Talk()
        val r = make(talk)
        r.capture(true)
        r.reelChanged("r1", "a", "one")
        play(r, 6.2)
        waitFor { r.transcriptFor("r1").isNotEmpty() }
        r.reelChanged("r2", "b", "two")
        assertEquals("", r.transcriptFor("r1"))
        assertEquals("", r.transcriptFor("r2"))
        assertEquals("two", talk.state.value.reel!!.caption)
        r.reelChanged(null)
        assertNull(talk.state.value.reel)
    }

    @Test fun `a failed transcript is not retried for the same Reel but the next Reel gets its own sample`() {
        val tries = java.util.concurrent.atomic.AtomicInteger()
        val r = make(answer = { if (tries.incrementAndGet() == 1) throw java.io.IOException("offline") else Heard("speech", "kuch bola", null, 3.0) })
        r.capture(true)
        r.reelChanged("r1", "a", "b")
        play(r, 6.2)
        waitFor { tries.get() == 1 }
        play(r, 30.0)
        Thread.sleep(100)
        assertEquals(1, tries.get())
        assertEquals("", r.transcriptFor("r1"))
        r.reelChanged("r2", "b", "next")
        play(r, 6.2)
        waitFor { r.transcriptFor("r2") == "kuch bola" }
        assertEquals(2, tries.get())
        assertNotNull(r)
    }

    @Test fun `music and silence from the server are shown as such`() {
        val talk = Talk()
        val r = make(talk, answer = { Heard("music", "", null, 0.4) })
        r.capture(true)
        r.reelChanged("r1", "a", "b")
        play(r, 6.2)
        waitFor { talk.state.value.reel?.sound == Sound.Music }
        assertEquals("", r.transcriptFor("r1"))
    }
}
