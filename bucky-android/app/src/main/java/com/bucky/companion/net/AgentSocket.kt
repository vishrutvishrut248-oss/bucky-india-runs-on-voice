package com.bucky.companion.net

import com.bucky.companion.core.jsonOf
import com.bucky.companion.core.parseObject
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Where the time of one turn went on the server (bucky_server/agent/timeline.py), in milliseconds. */
data class Timeline(val endpoint: Int, val hearing: Int, val brain: Int, val voice: Int, val total: Int) {
    companion object {
        fun from(o: JSONObject?) = Timeline(o?.optInt("endpoint") ?: 0, o?.optInt("hearing") ?: 0, o?.optInt("brain") ?: 0, o?.optInt("voice") ?: 0, o?.optInt("total") ?: 0)
    }
}

/** Everything the server's voice agent says over its one WebSocket, as plain values (bucky_server/agent/session.py has the protocol). Audio frames are binary and are not in this list. */
sealed interface AgentMessage {
    data class Ready(val rate: Int, val turnDetector: Boolean) : AgentMessage
    data object SpeechStart : AgentMessage
    data object BargeIn : AgentMessage
    data object Discarded : AgentMessage
    data class Thinking(val turn: Int, val speechMs: Int = 0) : AgentMessage
    data class Turn(val turn: Int, val text: String, val answered: Boolean, val gate: String, val language: String?, val locale: String?, val speculated: Boolean, val sttMs: Int, val engine: String) : AgentMessage
    data class End(val turn: Int, val reason: String) : AgentMessage
    data class Sentence(val turn: Int, val text: String) : AgentMessage
    data class AudioStart(val turn: Int, val rate: Int) : AgentMessage
    data class AudioEnd(val turn: Int, val seconds: Double) : AgentMessage
    data class SayLocal(val turn: Int, val text: String, val lang: String?) : AgentMessage
    data class StopAudio(val turn: Int, val reason: String) : AgentMessage
    data class Event(val turn: Int, val event: JSONObject) : AgentMessage
    data class Done(val turn: Int, val interrupted: Boolean, val timeline: Timeline, val sentences: Int) : AgentMessage
    data class Failure(val turn: Int, val code: String, val detail: String) : AgentMessage
}

fun parseAgentMessage(text: String): AgentMessage? {
    val o = parseObject(text) ?: return null
    val turn = o.optInt("turn")
    return when (o.optString("type")) {
        "ready" -> AgentMessage.Ready(o.optJSONObject("audio")?.optInt("rate", 24000) ?: 24000, o.optBoolean("turn_detector"))
        "speech_start" -> AgentMessage.SpeechStart
        "barge_in" -> AgentMessage.BargeIn
        "discarded" -> AgentMessage.Discarded
        "thinking" -> AgentMessage.Thinking(turn, o.optInt("speech_ms"))
        "turn" -> AgentMessage.Turn(turn, o.optString("text"), o.optBoolean("answered", true), o.optString("gate", "answer"), o.optString("language").ifEmpty { null }, o.optString("locale").ifEmpty { null },
            o.optBoolean("speculated"), o.optInt("stt_ms"), o.optString("engine"))
        "end" -> AgentMessage.End(turn, o.optString("reason"))
        "sentence" -> AgentMessage.Sentence(turn, o.optString("text"))
        "audio_start" -> AgentMessage.AudioStart(turn, o.optInt("rate", 24000))
        "audio_end" -> AgentMessage.AudioEnd(turn, o.optDouble("seconds", 0.0))
        "say_local" -> AgentMessage.SayLocal(turn, o.optString("text"), o.optString("lang").ifEmpty { null })
        "stop_audio" -> AgentMessage.StopAudio(turn, o.optString("reason"))
        "event" -> o.optJSONObject("event")?.let { AgentMessage.Event(turn, it) }
        "done" -> AgentMessage.Done(turn, o.optBoolean("interrupted"), Timeline.from(o.optJSONObject("timeline")), o.optInt("sentences"))
        "error" -> AgentMessage.Failure(turn, o.optString("code"), o.optString("detail"))
        else -> null
    }
}

interface AgentEvents {
    fun onMessage(m: AgentMessage) {}
    /** A piece of the friend's voice: 16-bit mono PCM at the rate of the last audio_start. */
    fun onAudio(pcm: ByteArray) {}
    fun onClosed(failed: Boolean, reason: String) {}
}

/** What the call is told when it opens. [chat] is the fixed part of every /v1/chat request; [gate] the name the friend answers to, so that the server can tell "not for us" and "bye" without asking the phone. */
data class AgentConfig(
    val lang: String = "auto", val cloud: String = "off", val locale: String? = null, val chat: JSONObject = JSONObject(), val latinNames: List<String> = emptyList(),
    val devanagariNames: List<String> = emptyList(), val verified: Boolean = true, val speed: Double = 1.0, val history: List<Pair<String, String>> = emptyList(),
) {
    fun toJson(): JSONObject = jsonOf(
        "type" to "config", "lang" to if (lang == "auto") "hinglish" else lang, "auto" to (lang == "auto"), "cloud" to cloud, "locale" to locale, "chat" to chat, "speed" to speed,
        "gate" to if (latinNames.isEmpty() && devanagariNames.isEmpty()) null else jsonOf("latin" to JSONArray(latinNames), "devanagari" to JSONArray(devanagariNames), "verified" to verified),
        "messages" to if (history.isEmpty()) null else JSONArray().also { a -> history.forEach { (role, text) -> a.put(jsonOf("role" to role, "content" to text)) } },
    )
}

/**
 * The whole call on one WebSocket (GET /v1/agent): the microphone goes up (16 kHz, 16-bit, mono), and the server does the rest, from the pause after the last word to the first clip of the
 * friend's voice, which comes down as PCM while the rest of the reply is still being written. Nothing else is asked of the phone between the microphone and the loudspeaker.
 */
class AgentSocket(private val client: ApiClient, private val events: AgentEvents) {
    @Volatile private var ws: WebSocket? = null
    @Volatile private var open = false

    val isOpen get() = open

    fun connect(config: AgentConfig) {
        close()
        val req = client.request("/v1/agent").build()
        ws = client.http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(20, TimeUnit.SECONDS).build().newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                open = true
                webSocket.send(config.toJson().toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseAgentMessage(text)?.let(events::onMessage)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                events.onAudio(bytes.toByteArray())
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                open = false
                events.onClosed(false, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                open = false
                events.onClosed(true, response?.let { "the server said ${it.code}" } ?: (t.message ?: "the connection broke"))
            }
        })
    }

    fun sendAudio(pcm: ByteArray, length: Int = pcm.size): Boolean = open && ws?.send(pcm.toByteString(0, length)) == true

    private fun send(o: JSONObject) { if (open) ws?.send(o.toString()) }

    /** The phone's loudspeaker is (not) playing the friend now: it knows better than the server's estimate. */
    fun playing(on: Boolean) = send(jsonOf("type" to "playing", "on" to on))
    fun cancel() = send(jsonOf("type" to "cancel"))
    fun reset() = send(jsonOf("type" to "reset"))
    fun say(text: String) = send(jsonOf("type" to "say", "text" to text))
    fun request(payload: JSONObject) = send(jsonOf("type" to "request", "payload" to payload))
    fun update(config: AgentConfig) = send(config.toJson())

    fun close() {
        open = false
        ws?.close(1000, "done")
        ws = null
    }
}
