package com.bucky.companion.net

import com.bucky.companion.voice.WavReader
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The phone's call WebSocket (OkHttp, AgentSocket) against the real voice agent of the Python server, with its real ears, its real voices and a scripted brain: the contract between the two, and
 * the only test here that sends real speech through the phone's own protocol. Skipped unless BUCKY_TEST_SERVER_AGENT is the address of a server started with
 * `BUCKY_BRAIN=fake BUCKY_USE_SCALE=100 python3 -m bucky_server --port N --signup-code letmein --db <a fresh file>` and the models of simulator/voice/download_models.py (listen, kokoro, asr).
 */
class AgentContractTest {
    private val base = System.getenv("BUCKY_TEST_SERVER_AGENT").orEmpty()
    private val suffix = (System.nanoTime() % 100000).toString()

    private class Call(client: ApiClient, config: AgentConfig) : AgentEvents {
        val messages = CopyOnWriteArrayList<AgentMessage>()
        val audioBytes = java.util.concurrent.atomic.AtomicInteger()
        val socket = AgentSocket(client, this)
        init { socket.connect(config) }
        override fun onMessage(m: AgentMessage) { messages += m }
        override fun onAudio(pcm: ByteArray) { audioBytes.addAndGet(pcm.size) }

        fun waitFor(what: String, ms: Long = 20_000, ok: (AgentMessage) -> Boolean): AgentMessage {
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end) { messages.firstOrNull(ok)?.let { return it }; Thread.sleep(10) }
            throw AssertionError("waited ${ms / 1000} s for $what; got ${messages.map { it::class.simpleName }}")
        }
    }

    private suspend fun person(): ApiClient {
        val reg = CircleApi(ApiClient(base)).register("agent$suffix", "Agent", (System.getenv("BUCKY_TEST_SIGNUP") ?: "letmein"))
        return ApiClient(base, reg.token)
    }

    private fun chat(lang: String) = JSONObject().put("name", "Bucky").put("prefs", JSONObject().put("lang", lang).put("cloud", "off").put("online", false))

    /** The server's own voice saying [text], as 16 kHz 16-bit speech: what a microphone would give. */
    private suspend fun speech(client: ApiClient, text: String, voice: String): ByteArray {
        val wav = WavReader.parse(HarnessApi(client).tts(text, voice, null) ?: throw AssertionError("the server made no voice"))!!
        val n = wav.pcm.size / 2
        val out = ByteArray((n * 16000L / wav.sampleRate).toInt() * 2)
        for (i in 0 until out.size / 2) {                                                          // linear resampling, 24 kHz down to 16 kHz
            val pos = i * wav.sampleRate.toDouble() / 16000
            val a = pos.toInt().coerceAtMost(n - 1); val b = (a + 1).coerceAtMost(n - 1)
            val sa = (wav.pcm[2 * a].toInt() and 0xFF) or (wav.pcm[2 * a + 1].toInt() shl 8)
            val sb = (wav.pcm[2 * b].toInt() and 0xFF) or (wav.pcm[2 * b + 1].toInt() shl 8)
            val v = (sa + (sb - sa) * (pos - a)).toInt()
            out[2 * i] = (v and 0xFF).toByte(); out[2 * i + 1] = (v shr 8).toByte()
        }
        return out
    }

    /** Sends silence, the speech, then silence again, at the speed of a real microphone, until the call has answered (or [seconds] have passed). */
    private fun talk(call: Call, pcm: ByteArray, until: () -> Boolean, seconds: Int = 25) {
        val audio = ByteArray(16_000 * 2 / 2) + pcm                                                  // half a second of quiet first
        val start = System.nanoTime()
        var i = 0
        while (System.nanoTime() - start < seconds * 1_000_000_000L) {
            val frame = ByteArray(640)
            if ((i + 1) * 640 <= audio.size) System.arraycopy(audio, i * 640, frame, 0, 640) else if (i * 640 < audio.size) System.arraycopy(audio, i * 640, frame, 0, audio.size - i * 640)
            val due = start + i * 20_000_000L
            val wait = due - System.nanoTime()
            if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
            call.socket.sendAudio(frame)
            i++
            if (i * 640 > audio.size && until()) return
        }
    }

    @Test fun `a typed message is answered by voice, with the time each stage took`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_AGENT", base.isNotEmpty())
        val call = Call(person(), AgentConfig(lang = "english", chat = chat("english")))
        try {
            val ready = call.waitFor("ready") { it is AgentMessage.Ready } as AgentMessage.Ready
            assertEquals(24000, ready.rate)
            call.socket.say("what time is it")
            val start = call.waitFor("the voice to start") { it is AgentMessage.AudioStart } as AgentMessage.AudioStart
            assertEquals(24000, start.rate)
            val done = call.waitFor("the end of the reply") { it is AgentMessage.Done } as AgentMessage.Done
            assertTrue("the voice came down as binary frames: ${call.audioBytes.get()} bytes", call.audioBytes.get() > 24_000)
            assertTrue(call.messages.any { it is AgentMessage.AudioEnd })
            assertTrue(call.messages.any { it is AgentMessage.Sentence })
            assertTrue("the server measured the first sound: ${done.timeline}", done.timeline.total in 1..15_000)
            assertFalse(done.interrupted)
        } finally { call.socket.close() }
    }

    @Test fun `real speech through the phone's protocol is heard, answered and spoken`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_AGENT", base.isNotEmpty())
        val client = person()
        val pcm = speech(client, "What time is it right now", "kokoro:af_heart")
        val call = Call(client, AgentConfig(lang = "english", chat = chat("english")))
        try {
            call.waitFor("ready") { it is AgentMessage.Ready }
            talk(call, pcm, { call.messages.any { it is AgentMessage.Done } })
            val turn = call.waitFor("what was heard") { it is AgentMessage.Turn } as AgentMessage.Turn
            assertTrue("heard: ${turn.text}", turn.text.lowercase().contains("time"))
            assertTrue(turn.answered)
            val thinking = call.messages.firstOrNull { it is AgentMessage.Thinking } as AgentMessage.Thinking?
            assertNotNull(thinking)
            assertTrue("it said how long the person spoke: ${thinking!!.speechMs}", thinking.speechMs > 800)
            call.waitFor("the voice to start") { it is AgentMessage.AudioStart }
            val done = call.waitFor("the end") { it is AgentMessage.Done } as AgentMessage.Done
            assertTrue(call.audioBytes.get() > 20_000)
            assertTrue("the pause after the last word is the endpoint: ${done.timeline}", done.timeline.endpoint in 250..450)
            assertTrue(done.timeline.total > done.timeline.endpoint)
        } finally { call.socket.close() }
    }

    @Test fun `speech that is not for the friend is not answered when the wake word was unsure`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_AGENT", base.isNotEmpty())
        val client = person()
        val pcm = speech(client, "What time is it right now", "kokoro:af_heart")
        val call = Call(client, AgentConfig(lang = "english", chat = chat("english"), latinNames = com.bucky.companion.wake.NameVerifier.BUCKY_LATIN, devanagariNames = listOf("बकी"), verified = false))
        try {
            call.waitFor("ready") { it is AgentMessage.Ready }
            talk(call, pcm, { call.messages.any { it is AgentMessage.End } })
            val turn = call.waitFor("what was heard") { it is AgentMessage.Turn } as AgentMessage.Turn
            assertFalse(turn.answered)
            assertEquals("not_for_us", turn.gate)
            val end = call.waitFor("the end of the call") { it is AgentMessage.End } as AgentMessage.End
            assertEquals("not_for_us", end.reason)
            Thread.sleep(1500)
            assertTrue("nothing was said", call.messages.none { it is AgentMessage.AudioStart })
            assertEquals(0, call.audioBytes.get())
        } finally { call.socket.close() }
    }

    @Test fun `a greeting request is spoken too`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_AGENT", base.isNotEmpty())
        val call = Call(person(), AgentConfig(lang = "hinglish", chat = chat("hinglish")))
        try {
            call.waitFor("ready") { it is AgentMessage.Ready }
            call.socket.request(JSONObject().put("greeting", true).put("prefs", JSONObject().put("lang", "hinglish")))
            call.waitFor("the voice to start") { it is AgentMessage.AudioStart }
            call.waitFor("the end") { it is AgentMessage.Done }
            assertTrue(call.audioBytes.get() > 20_000)
        } finally { call.socket.close() }
    }

    @Test fun `the server says what it can do and the phone understands it`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_AGENT", base.isNotEmpty())
        val f = CircleApi(ApiClient(base)).health()
        assertTrue("the server offers the agent", f.agent)
        assertTrue(f.tts && f.listen && f.chat)
    }
}
