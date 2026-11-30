package com.bucky.companion.net

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The phone's microphone WebSocket (OkHttp) against the real front door of the Python server and its WebSocket (which is hand-written: this is the test that says the two understand each other).
 * Skipped unless BUCKY_TEST_SERVER_EARS is the address of a server started with
 * `BUCKY_EARS=fake python3 -m bucky_server --port N --signup-code letmein --no-harness --db <a fresh file>`: scripted ears that say "speech begins" after a second of audio and a sentence after three.
 */
class ListenContractTest {
    private val base = System.getenv("BUCKY_TEST_SERVER_EARS").orEmpty()
    private val suffix = (System.nanoTime() % 100000).toString()

    @Test fun `the microphone goes up in 20 ms frames and the turn comes back`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_EARS", base.isNotEmpty())
        val reg = CircleApi(ApiClient(base)).register("ears$suffix", "Ears", (System.getenv("BUCKY_TEST_SIGNUP") ?: "letmein"))
        val client = ApiClient(base, reg.token)
        val ready = CompletableDeferred<Unit>()
        val speech = CompletableDeferred<Unit>()
        val turn = CompletableDeferred<Triple<Int, String, String?>>()
        val socket = ListenSocket(client, object : ListenEvents {
            override fun onReady() { ready.complete(Unit) }
            override fun onSpeechStart() { speech.complete(Unit) }
            override fun onTurn(id: Int, text: String, language: String?, locale: String?) { turn.complete(Triple(id, text, language)) }
        })
        socket.connect(ListenConfig(lang = "auto", cloud = "off"))
        withTimeout(10_000) { ready.await() }
        assertTrue(socket.isOpen)
        val frame = ByteArray(640)
        repeat(3 * 16_000 * 2 / 640 + 5) { assertTrue(socket.sendAudio(frame)) }
        withTimeout(10_000) {
            speech.await()
            assertEquals(Triple(1, "bucky aaj ka mausam batao", "hinglish"), turn.await())
        }
        socket.playing(true)
        socket.reset()
        socket.close()
        assertTrue(!socket.isOpen)
    }

    @Test fun `what was said while the connection opened goes up as one big message`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_EARS", base.isNotEmpty())
        val reg = CircleApi(ApiClient(base)).register("burst$suffix", "Burst", (System.getenv("BUCKY_TEST_SIGNUP") ?: "letmein"))
        val ready = CompletableDeferred<Unit>()
        val turn = CompletableDeferred<String>()
        val socket = ListenSocket(ApiClient(base, reg.token), object : ListenEvents {
            override fun onReady() { ready.complete(Unit) }
            override fun onTurn(id: Int, text: String, language: String?, locale: String?) { turn.complete(text) }
        })
        socket.connect(ListenConfig())
        withTimeout(10_000) { ready.await() }
        assertTrue(socket.sendAudio(ByteArray(16_000 * 2 * 4)))                                          // four seconds at once: 128 KB in one frame
        assertEquals("bucky aaj ka mausam batao", withTimeout(10_000) { turn.await() })
        socket.close()
    }

    @Test fun `a phone that is not signed in is refused and told so`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER_EARS", base.isNotEmpty())
        val closed = CompletableDeferred<Pair<Boolean, String>>()
        val socket = ListenSocket(ApiClient(base, "u_0000000000000000.nope"), object : ListenEvents {
            override fun onClosed(failed: Boolean, reason: String) { closed.complete(failed to reason) }
        })
        socket.connect(ListenConfig())
        val (failed, reason) = withTimeout(10_000) { closed.await() }
        assertTrue(failed)
        assertTrue(reason, reason.contains("401"))
    }
}
