package com.bucky.companion.net

import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AgentMessagesTest {
    @Test fun `every message the server sends is understood`() {
        assertEquals(AgentMessage.Ready(24000, true), parseAgentMessage("""{"type":"ready","audio":{"format":"pcm_s16le","rate":24000,"channels":1},"turn_detector":true}"""))
        assertEquals(AgentMessage.SpeechStart, parseAgentMessage("""{"type":"speech_start"}"""))
        assertEquals(AgentMessage.Thinking(3, 1400), parseAgentMessage("""{"type":"thinking","turn":3,"speech_ms":1400}"""))
        val turn = parseAgentMessage("""{"type":"turn","turn":3,"text":"aaj ki khabar","engine":"local:hinglish","stt_ms":412,"language":"hinglish","speculated":true,"answered":true,"gate":"answer"}""") as AgentMessage.Turn
        assertEquals(Triple(3, "aaj ki khabar", true), Triple(turn.turn, turn.text, turn.speculated))
        assertEquals(412, turn.sttMs)
        assertEquals("answer", turn.gate)
        assertEquals(AgentMessage.End(3, "dismissed"), parseAgentMessage("""{"type":"end","turn":3,"reason":"dismissed"}"""))
        assertEquals(AgentMessage.Sentence(3, "Haan bolo."), parseAgentMessage("""{"type":"sentence","turn":3,"text":"Haan bolo."}"""))
        assertEquals(AgentMessage.AudioStart(3, 24000), parseAgentMessage("""{"type":"audio_start","turn":3,"rate":24000}"""))
        assertEquals(AgentMessage.AudioEnd(3, 4.5), parseAgentMessage("""{"type":"audio_end","turn":3,"seconds":4.5}"""))
        assertEquals(AgentMessage.SayLocal(3, "வணக்கம்", "ta-IN"), parseAgentMessage("""{"type":"say_local","turn":3,"text":"வணக்கம்","lang":"ta-IN"}"""))
        assertEquals(AgentMessage.StopAudio(3, "barge_in"), parseAgentMessage("""{"type":"stop_audio","turn":3,"reason":"barge_in"}"""))
        val done = parseAgentMessage("""{"type":"done","turn":3,"interrupted":false,"timeline":{"endpoint":288,"hearing":0,"brain":480,"voice":520,"total":1288},"sentences":2}""") as AgentMessage.Done
        assertEquals(Timeline(288, 0, 480, 520, 1288), done.timeline)
        assertEquals(AgentMessage.Failure(3, "no_tts", "no voice"), parseAgentMessage("""{"type":"error","turn":3,"code":"no_tts","detail":"no voice"}"""))
        val ev = parseAgentMessage("""{"type":"event","turn":3,"event":{"actions":[{"type":"timer","seconds":60}]}}""") as AgentMessage.Event
        assertEquals(60, ev.event.getJSONArray("actions").getJSONObject(0).getInt("seconds"))
    }

    @Test fun `what is not understood is ignored and never crashes a call`() {
        for (text in listOf("not json", "[]", """{"type":"something new"}""", """{"type":"event"}""", "{}", "")) assertNull(text, parseAgentMessage(text))
    }

    @Test fun `a turn the server did not mark is taken to be an ordinary one`() {
        val t = parseAgentMessage("""{"type":"turn","turn":1,"text":"hi"}""") as AgentMessage.Turn
        assertTrue(t.answered)
        assertEquals("answer", t.gate)
        assertFalse(t.speculated)
    }

    @Test fun `the first thing the phone says is what it speaks, what it may be called and what the server may use`() {
        val chat = JSONObject().put("name", "Bucky").put("prefs", JSONObject().put("lang", "hinglish"))
        val j = AgentConfig(lang = "auto", cloud = "hard", chat = chat, latinNames = listOf("bucky", "baki"), devanagariNames = listOf("बकी"), verified = false,
            history = listOf("user" to "hi", "assistant" to "hello")).toJson()
        assertEquals("config", j.getString("type"))
        assertEquals("hinglish", j.getString("lang"))                                           // "auto" is the person's choice; the server needs a language to start with
        assertTrue(j.getBoolean("auto"))
        assertEquals("hard", j.getString("cloud"))
        assertEquals("Bucky", j.getJSONObject("chat").getString("name"))
        assertEquals(listOf("bucky", "baki"), (0 until 2).map { j.getJSONObject("gate").getJSONArray("latin").getString(it) })
        assertFalse(j.getJSONObject("gate").getBoolean("verified"))
        assertEquals("hello", j.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test fun `without a name there is no gate and without history no messages`() {
        val j = AgentConfig(lang = "hindi").toJson()
        assertFalse(j.has("gate"))
        assertFalse(j.has("messages"))
        assertFalse(j.getBoolean("auto"))
        assertEquals("hindi", j.getString("lang"))
    }
}

/** The socket against a WebSocket server of this test's own: what it sends first, how audio and text are told apart, what is sent up. */
class AgentSocketTest {
    private val server = MockWebServer()

    @After fun stop() { try { server.shutdown() } catch (e: Exception) { /* already down */ } }

    private class Heard : AgentEvents {
        val messages = CopyOnWriteArrayList<AgentMessage>()
        val audio = CopyOnWriteArrayList<ByteArray>()
        val closed = CountDownLatch(1)
        val done = CountDownLatch(1)
        @Volatile var failed: Boolean? = null
        override fun onMessage(m: AgentMessage) { messages += m; if (m is AgentMessage.Done) done.countDown() }
        override fun onAudio(pcm: ByteArray) { audio += pcm }
        override fun onClosed(failed: Boolean, reason: String) { this.failed = failed; closed.countDown() }
    }

    @Test fun `it opens by sending its config, then audio goes up as binary and the voice comes down as binary`() {
        val fromPhone = CopyOnWriteArrayList<Any>()
        val gotAudio = CountDownLatch(1)
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                fromPhone += text
                if (JSONObject(text).optString("type") == "config") {
                    webSocket.send("""{"type":"ready","audio":{"rate":24000},"turn_detector":true}""")
                }
            }
            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                fromPhone += bytes.size
                gotAudio.countDown()
                webSocket.send("""{"type":"audio_start","turn":1,"rate":24000}""")
                webSocket.send(ByteArray(4800).toByteString())
                webSocket.send("""{"type":"done","turn":1,"interrupted":false,"timeline":{"total":900},"sentences":1}""")
            }
        }))
        server.start()
        val heard = Heard()
        val socket = AgentSocket(ApiClient(server.url("/").toString().trimEnd('/'), "u_1.tok"), heard)
        socket.connect(AgentConfig(lang = "english", chat = JSONObject().put("name", "Bucky")))
        val end = System.currentTimeMillis() + 5000
        while (!socket.isOpen && System.currentTimeMillis() < end) Thread.sleep(5)
        while (heard.messages.none { it is AgentMessage.Ready } && System.currentTimeMillis() < end) Thread.sleep(5)
        assertTrue(socket.sendAudio(ByteArray(640)))
        assertTrue(gotAudio.await(5, TimeUnit.SECONDS))
        assertTrue(heard.done.await(5, TimeUnit.SECONDS))
        assertEquals("config", JSONObject(fromPhone[0] as String).getString("type"))
        assertEquals(640, fromPhone[1])
        assertTrue(heard.messages.any { it is AgentMessage.Ready })
        assertEquals(AgentMessage.AudioStart(1, 24000), heard.messages.first { it is AgentMessage.AudioStart })
        assertEquals(4800, heard.audio.single().size)
        assertEquals(900, (heard.messages.last() as AgentMessage.Done).timeline.total)
        socket.close()
        assertFalse(socket.isOpen)
    }

    @Test fun `the short messages the phone sends are the ones the server reads`() {
        val texts = CopyOnWriteArrayList<JSONObject>()
        val seen = CountDownLatch(6)
        server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { texts += JSONObject(text); seen.countDown() }
        }))
        server.start()
        val socket = AgentSocket(ApiClient(server.url("/").toString().trimEnd('/'), "u_1.tok"), Heard())
        socket.connect(AgentConfig())
        val end = System.currentTimeMillis() + 5000
        while (!socket.isOpen && System.currentTimeMillis() < end) Thread.sleep(5)
        socket.playing(true); socket.cancel(); socket.reset(); socket.say("hello there"); socket.request(JSONObject().put("greeting", true))
        assertTrue(seen.await(5, TimeUnit.SECONDS))
        assertEquals(listOf("config", "playing", "cancel", "reset", "say", "request"), texts.map { it.getString("type") })
        assertTrue(texts[1].getBoolean("on"))
        assertEquals("hello there", texts[4].getString("text"))
        assertTrue(texts[5].getJSONObject("payload").getBoolean("greeting"))
        socket.close()
    }

    @Test fun `a server that refuses is reported as a failure with its status`() {
        server.enqueue(MockResponse().setResponseCode(401))
        server.start()
        val heard = Heard()
        AgentSocket(ApiClient(server.url("/").toString().trimEnd('/'), "u_1.tok"), heard).connect(AgentConfig())
        assertTrue(heard.closed.await(5, TimeUnit.SECONDS))
        assertEquals(true, heard.failed)
    }

    @Test fun `nothing can be sent before the call is open`() {
        val socket = AgentSocket(ApiClient("http://127.0.0.1:1", "t"), Heard())
        assertFalse(socket.sendAudio(ByteArray(10)))
        socket.cancel(); socket.say("x")
        assertNotNull(socket)
    }
}
