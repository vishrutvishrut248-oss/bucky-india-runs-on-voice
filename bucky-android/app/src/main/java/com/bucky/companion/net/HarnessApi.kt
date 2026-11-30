package com.bucky.companion.net

import com.bucky.companion.core.jsonOf
import com.bucky.companion.core.parseObject
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** What the harness says while it answers, one event at a time (harness/core.py): the sentences to speak, the actions to carry out, how it ended. */
sealed interface ChatEvent {
    data class Understanding(val kind: String, val replyLanguage: String, val otherLocale: String?, val raw: JSONObject) : ChatEvent
    data class Looking(val x: Unit = Unit) : ChatEvent
    data class Sentence(val text: String, val voice: String?, val lang: String?, val speakText: String) : ChatEvent
    data class Actions(val actions: List<JSONObject>) : ChatEvent
    data class Done(val kind: String, val label: String, val checks: JSONObject, val finish: String, val raw: JSONObject) : ChatEvent
    data class Failed(val code: String, val detail: String) : ChatEvent
}

fun parseChatEvent(line: String): ChatEvent? {
    val o = parseObject(line) ?: return null
    return when {
        o.has("understanding") -> o.getJSONObject("understanding").let { u ->
            ChatEvent.Understanding(u.optString("kind"), u.optString("reply_language", "hinglish"), u.optJSONObject("other_language")?.optString("locale")?.ifEmpty { null }, u)
        }
        o.optString("status") == "looking" -> ChatEvent.Looking()
        o.has("sentence") -> {
            val speak = o.optJSONObject("speak")
            ChatEvent.Sentence(o.getString("sentence"), speak?.optString("voice")?.takeIf { it.isNotEmpty() && it != "null" }, speak?.optString("lang")?.ifEmpty { null }, speak?.optString("text")?.ifEmpty { null } ?: o.getString("sentence"))
        }
        o.has("actions") -> ChatEvent.Actions((0 until o.getJSONArray("actions").length()).mapNotNull { o.getJSONArray("actions").optJSONObject(it) })
        o.optBoolean("done") -> ChatEvent.Done(o.optString("kind"), o.optString("label"), o.optJSONObject("checks") ?: JSONObject(), o.optString("finish"), o)
        o.has("error") -> ChatEvent.Failed(o.optString("error"), o.optString("detail"))
        else -> null                                       // a trace step, a status: the Diagnostics screen may want it one day, the conversation does not
    }
}

/** The person's choices as the harness takes them (harness/schema.py Prefs): how the friend may think, and whether pictures of the screen may go to a cloud brain. */
data class ChatPrefs(val lang: String = "auto", val cloud: String = "off", val online: Boolean = false, val vision: Boolean = false, val selfGender: String? = null, val userGender: String = "",
                     val place: String = "", val tzOffsetMin: Int? = null) {
    fun toJson(): JSONObject = jsonOf("lang" to lang, "cloud" to cloud, "online" to online, "vision" to vision, "self_gender" to selfGender, "user_gender" to userGender.ifEmpty { null },
                                      "place" to place.ifEmpty { null }, "tz_offset_min" to tzOffsetMin)
}

data class Persona(val name: String = "Bucky", val about: String = "", val userName: String = "")

class ScreenFrame(val mime: String, val base64: String)

/** What the server made of a stretch of a Reel's sound: [kind] is "speech" (with the [text]), "music", "silence" or "unclear". */
data class Heard(val kind: String, val text: String, val language: String?, val speechSeconds: Double)

/** What is on the screen, as the phone read it (harness/screen.py): the words, and pictures only if the person allowed them. */
class ScreenSnapshot(val handle: String, val caption: String, val audio: String, val texts: List<String>, val frames: List<ScreenFrame>, val ageSeconds: Double = 0.0, val transcript: String = "") {
    fun toJson(): JSONObject = jsonOf("kind" to "reel", "app" to "Instagram", "handle" to handle, "caption" to caption, "audio" to audio, "texts" to JSONArray(texts), "age_s" to ageSeconds, "transcript" to transcript.ifEmpty { null },
        "frames" to JSONArray().also { a -> frames.forEach { a.put(jsonOf("mime" to it.mime, "data" to it.base64)) } })
}

class HarnessApi(val client: ApiClient) {
    /**
     * One turn with the harness. [onEvent] is called for every event as it arrives (so the first sentence can be spoken while the model is still writing the rest). Returns normally when the
     * stream ends; throws ApiException if it could not even start (offline, not signed in, no brain), and CancellationException when the caller moves on (the connection is dropped, which stops the model).
     */
    suspend fun chat(
        history: List<Pair<String, String>>, prefs: ChatPrefs, persona: Persona, screen: ScreenSnapshot? = null, reaction: Boolean = false, maxTokens: Int = 160, source: String = "voice",
        onEvent: suspend (ChatEvent) -> Unit,
    ) {
        val messages = JSONArray().also { a -> history.forEach { (role, text) -> a.put(jsonOf("role" to role, "content" to text)) } }
        val body = jsonOf("messages" to messages, "prefs" to prefs.toJson(), "name" to persona.name, "about" to persona.about.ifEmpty { null }, "user_name" to persona.userName.ifEmpty { null },
                          "max_tokens" to maxTokens, "source" to source, "screen" to screen?.toJson(), "reaction" to if (reaction) true else null)
        val http = client.patient(90)
        val call = http.newCall(client.request("/v1/chat").post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build())
        val resp = try { call.await() } catch (e: CancellationException) { call.cancel(); throw e }
        resp.use { r ->
            if (!r.isSuccessful) {
                val o = parseObject(r.body?.string().orEmpty())
                throw ApiException(r.code, o?.optString("error").orEmpty().ifEmpty { "http_${r.code}" }, o?.optString("detail").orEmpty().ifEmpty { "the server said ${r.code}" })
            }
            val lines = r.body?.source() ?: return
            try {
                while (true) {
                    val line = lines.readUtf8Line() ?: break
                    if (line.isBlank()) continue
                    parseChatEvent(line)?.let { onEvent(it) }
                }
            } catch (e: IOException) {
                if (call.isCanceled()) throw CancellationException("chat cancelled") else throw ApiException(0, "network", e.message ?: "the connection broke")
            }
        }
    }

    /** One sentence as a WAV file from the server's voices, or null when the server has no voice to give (the phone's own voice speaks instead). */
    suspend fun tts(text: String, voice: String, lang: String? = null): ByteArray? {
        val body = jsonOf("text" to text, "voice" to voice, "lang" to lang)
        return try {
            client.http.newCall(client.request("/v1/tts").post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()).await().use { r ->
                if (r.isSuccessful) r.body?.bytes() else null
            }
        } catch (e: ApiException) {
            null
        } catch (e: IOException) {
            null
        }
    }

    /** What is said in up to thirty seconds of a Reel's sound (16 kHz, 16-bit, mono). Only speech is written down; the answer says whether it was speech, music or nothing. Null when the server cannot. */
    suspend fun transcribe(pcm: ByteArray, lang: String, cloud: String): Heard? {
        val body = jsonOf("pcm" to android.util.Base64.encodeToString(pcm, android.util.Base64.NO_WRAP), "lang" to if (lang == "auto") "auto" else lang, "cloud" to cloud)
        val o = client.post("/v1/transcribe", body)
        return Heard(o.optString("kind"), o.optString("text"), o.optString("language").ifEmpty { null }, o.optDouble("speech_s", 0.0))
    }

    /** The Devanagari spellings of the friend's name, for the wake-word recogniser. */
    suspend fun translit(name: String): List<String> {
        val out = client.post("/v1/translit", jsonOf("name" to name))
        val a = out.optJSONArray("hindi") ?: return emptyList()
        return (0 until a.length()).map { a.getString(it) }
    }
}
