package com.bucky.companion.reel

import com.bucky.companion.talk.Sound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelSoundPolicyTest {
    /** 20 ms of sound at 16 kHz: loud enough to count, or digital silence. */
    private fun frame(loud: Boolean): ByteArray = ByteArray(640).also { b -> if (loud) for (i in 0 until 320) { val v = if (i % 2 == 0) 3000 else -3000; b[2 * i] = (v and 0xFF).toByte(); b[2 * i + 1] = (v shr 8).toByte() } }

    private fun feed(p: ReelSoundPolicy, seconds: Double, loud: Boolean = true): ReelSoundPolicy.Upload? {
        var out: ReelSoundPolicy.Upload? = null
        repeat((seconds * 50).toInt()) { p.onAudio(frame(loud))?.let { out = it } }
        return out
    }

    @Test fun `nothing is uploaded before the short six second sample is ready`() {
        val p = ReelSoundPolicy(); p.reelChanged("reel-1", capturing = true)
        assertNull(feed(p, 5.9)); assertEquals(Sound.Hearing, p.state)
    }

    @Test fun `one short audio stretch is uploaded for a Reel`() {
        val p = ReelSoundPolicy(); p.reelChanged("reel-1", capturing = true)
        val up = feed(p, 6.2)
        assertNotNull(up); assertEquals("reel-1", up!!.reelId)
        assertTrue(up.seconds <= 8.01)
        assertEquals(up.pcm.size.toDouble() / 32_000, up.seconds, 1e-9)
    }

    @Test fun `reused AudioRecord buffers count only the valid even byte prefix`() {
        val p = ReelSoundPolicy(); p.reelChanged("reel-1", capturing = true)
        val padded = frame(loud = true)
        repeat(300) { assertNull(p.onAudio(padded, validBytes = 320)) } // 3 seconds of PCM, not 6 seconds of backing-array capacity
        var upload: ReelSoundPolicy.Upload? = null
        repeat(300) { p.onAudio(padded, validBytes = 320)?.let { upload = it } }
        val sent = upload ?: throw AssertionError("the six-second sample was not emitted")
        assertEquals(6.0, sent.seconds, 1e-9)
        assertEquals(192_000, sent.pcm.size)
        assertNull(p.onAudio(padded, validBytes = 1))               // an incomplete PCM16 sample is ignored
    }

    @Test fun `there is never a second audio upload for the same Reel even after success or failure`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", true)
        assertNotNull(feed(p, 6.2)); p.onResult("r", "speech", "pehli baat")
        assertNull(feed(p, 30.0))
        p.reelChanged("r2", true)
        assertNotNull(feed(p, 6.2))
    }

    @Test fun `silence is never sent anywhere and is called silence`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", true)
        assertNull(feed(p, 8.0, loud = false)); assertEquals(Sound.Silent, p.state)
    }

    @Test fun `a transcript is capped at the configured short limit`() {
        val p = ReelSoundPolicy(maxTranscript = 40); p.reelChanged("r", true)
        feed(p, 6.2); p.onResult("r", "speech", "ek do teen char paanch chhe saat aath nau das gyarah barah terah")
        assertTrue(p.transcript.length <= 40)
    }

    @Test fun `with no Reel on the screen nothing is kept`() {
        val p = ReelSoundPolicy(); p.reelChanged(null, true)
        assertEquals(Sound.Off, p.state); assertNull(feed(p, 10.0))
    }

    @Test fun `without permission audio is not captured`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", capturing = false)
        assertEquals(Sound.NeedsPermission, p.state)
        p.capturing(true); assertEquals(Sound.Waiting, p.state)
        p.capturing(false); assertEquals(Sound.NeedsPermission, p.state)
    }

    @Test fun `stopping and resuming capture never joins old unuploaded audio to the next sample`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", capturing = true)
        assertNull(feed(p, 3.0)); assertEquals(Sound.Hearing, p.state)
        p.capturing(false); assertEquals(Sound.NeedsPermission, p.state)
        p.capturing(true)
        assertNull(feed(p, 2.9))
        assertNotNull(feed(p, 3.2))
    }

    @Test fun `when Instagram does not share audio none is uploaded`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", true); p.blocked()
        assertEquals(Sound.Blocked, p.state); assertNull(feed(p, 20.0))
    }

    @Test fun `stopping a blocked capture does not erase the reason it failed`() {
        val p = ReelSoundPolicy(); p.reelChanged("r", true); p.blocked()
        p.capturing(false)
        assertEquals(Sound.Blocked, p.state)
        p.capturing(true)
        assertEquals(Sound.Waiting, p.state)
    }
}
