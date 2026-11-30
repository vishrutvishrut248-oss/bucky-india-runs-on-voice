package com.bucky.companion.net

import com.bucky.companion.core.jsonOf
import com.bucky.companion.core.parseObject
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString

/** What the server's ears say (simulator/voice/ears.py): a turn of speech has begun, the person talked over the friend, or a turn has ended and this is what was said. */
interface ListenEvents {
    fun onReady() {}
    fun onSpeechStart() {}
    fun onBargeIn() {}
    fun onTurn(id: Int, text: String, language: String?, locale: String?) {}
    fun onError(detail: String) {}
    fun onClosed(failed: Boolean, reason: String) {}
}

data class ListenConfig(val lang: String = "auto", val cloud: String = "off", val locale: String? = null) {
    /** `auto` is the person's own choice of "work out which language I speak"; the server then needs a language to start with. */
    fun toJson() = jsonOf("type" to "config", "lang" to if (lang == "auto") "hinglish" else lang, "auto" to (lang == "auto"), "cloud" to cloud, "locale" to locale)
}

/** The microphone going up and the turns coming back, over one WebSocket (GET /v1/listen). Audio is 16 kHz, 16-bit, mono, little endian, any chunk size. */
class ListenSocket(private val client: ApiClient, private val events: ListenEvents) {
    @Volatile private var ws: WebSocket? = null
    @Volatile private var open = false

    val isOpen get() = open

    fun connect(config: ListenConfig) {
        close()
        val req = client.request("/v1/listen").build()
        ws = client.http.newBuilder().readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS).pingInterval(20, java.util.concurrent.TimeUnit.SECONDS).build().newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                open = true
                webSocket.send(config.toJson().toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val o = parseObject(text) ?: return
                when (o.optString("type")) {
                    "ready" -> events.onReady()
                    "speech_start" -> events.onSpeechStart()
                    "barge_in" -> events.onBargeIn()
                    "turn" -> events.onTurn(o.optInt("id"), o.optString("text"), o.optString("language").ifEmpty { null }, o.optString("locale").ifEmpty { null })
                    "error" -> events.onError(o.optString("detail"))
                }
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

    fun playing(on: Boolean) { if (open) ws?.send(jsonOf("type" to "playing", "on" to on).toString()) }

    fun reset() { if (open) ws?.send(jsonOf("type" to "reset").toString()) }

    fun close() {
        open = false
        ws?.close(1000, "done")
        ws = null
    }
}
