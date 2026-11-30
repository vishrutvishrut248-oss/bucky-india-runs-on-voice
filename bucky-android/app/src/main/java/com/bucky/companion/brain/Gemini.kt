package com.bucky.companion.brain

import com.bucky.companion.data.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

/** What the smart brain said: [heard] is what it understood of a voice message (null for typed text), [reply] what the friend says, [sources] the pages Google Search found. */
data class SmartReply(val heard: String?, val reply: String, val sources: List<String> = emptyList())

class GeminiException(val status: Int, detail: String) : IOException("Gemini HTTP $status: $detail")

/**
 * Direct Gemini API client used by the provider chain. Requests leave the phone over the internet with the person's own key; optional Google Search is controlled by Settings. For voice, a short
 * post-activation question can be sent as audio so Gemini transcribes and answers in one request. Background wake-word audio is handled separately on-device by Vosk.
 */
class Gemini(
    private val key: String,
    private val firstModel: String = "gemini-flash-latest",
    private val http: OkHttpClient = shared,
    private val apiBaseUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
) {

    suspend fun answer(system: String, history: List<Pair<String, String>>, text: String? = null, wav: ByteArray? = null, allowSearch: Boolean = true): SmartReply = withContext(Dispatchers.IO) {
        val body = GeminiFormat.request(system, history, text, wav, searchEnabled = allowSearch)
        var last: Exception? = null
        for (model in GeminiFormat.models(firstModel)) {
            try {
                val raw = post(model, body)
                val r = GeminiFormat.parseAnswer(raw, voice = wav != null)
                AppLog.add("brain", "Gemini ($model) answered${if (r.sources.isNotEmpty()) " after searching ${r.sources.size} pages" else ""}")
                return@withContext r
            } catch (e: GeminiException) {
                last = e
                if (e.status == 400 && e.message?.contains("thinking", ignoreCase = true) == true) {             // a model that does not take the thinking budget: once more without it
                    try { return@withContext GeminiFormat.parseAnswer(post(model, GeminiFormat.request(system, history, text, wav, thinking = false, searchEnabled = allowSearch)), voice = wav != null) } catch (e2: Exception) { last = e2 }
                }
                // 503 "high demand" and 429 are per-MODEL on the free tier: the next id often answers fine.
                if (e.status != 404 && e.status != 400 && e.status != 503 && e.status != 429) throw e
                AppLog.add("brain", "Gemini model $model refused (${e.status}): trying the next")
            }
        }
        throw last ?: IOException("no Gemini model answered")
    }


    /**
     * STREAMING answer: the first complete sentence reaches [onSentence] while the model is still writing the
     * rest, so the voice starts in about a second instead of after the whole reply. Returns the full text at the end.
     * Falls back to the normal non-streaming call if SSE is not available for this model.
     */
    suspend fun answerStream(
        system: String,
        history: List<Pair<String, String>>,
        wav: ByteArray? = null,
        onSentence: suspend (String) -> Unit,
    ): String? = withContext(Dispatchers.IO) {
        val body = GeminiFormat.request(system, history, null, wav, searchEnabled = false)
        for (model in GeminiFormat.models(firstModel)) {
            try {
                val url = "${apiBaseUrl.trimEnd('/')}/$model:streamGenerateContent?alt=sse"
                val req = Request.Builder().url(url).header("x-goog-api-key", key)
                    .post(body.toString().toRequestBody(JSON)).build()
                val whole = StringBuilder()
                val split = GeminiFormat.newSplitter()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw GeminiException(r.code, GeminiFormat.errorMessage(r.body?.string().orEmpty()) ?: "HTTP ${r.code}")
                    val src = r.body?.source() ?: return@use
                    while (!src.exhausted()) {
                        val raw = src.readUtf8Line() ?: break
                        if (!raw.startsWith("data:")) continue
                        val payload = raw.removePrefix("data:").trim()
                        if (payload.isEmpty() || payload == "[DONE]") continue
                        val piece = runCatching { GeminiFormat.pieceText(JSONObject(payload)) }.getOrNull() ?: continue
                        if (piece.isEmpty()) continue
                        whole.append(piece)
                        for (sentence in split.feed(piece)) onSentence(sentence)
                    }
                }
                for (sentence in split.flush()) onSentence(sentence)
                val text = whole.toString().trim()
                if (text.isNotEmpty()) return@withContext text
            } catch (e: CancellationException) { throw e
            } catch (e: GeminiException) {
                // 503/429 per model: next id. Anything else: the caller's normal chain handles it.
                if (e.status != 404 && e.status != 400 && e.status != 503 && e.status != 429) throw e
                AppLog.add("brain", "Gemini stream $model refused (${e.status}); next")
            } catch (e: Exception) {
                AppLog.add("brain", "Gemini stream $model failed: ${e.message?.take(60)}")
            }
        }
        null
    }

    /** Transcribe one short Reel-audio sample. It returns only the words, never an invented caption. */
    suspend fun transcribe(wav: ByteArray): String = withContext(Dispatchers.IO) {
        val body = GeminiFormat.transcriptionRequest(wav)
        var last: Exception? = null
        for (model in GeminiFormat.models(firstModel)) {
            try {
                return@withContext GeminiFormat.parseTranscript(post(model, body))
            } catch (e: GeminiException) {
                last = e
                if (e.status != 404 && e.status != 400) throw e
                AppLog.add("reels", "Gemini transcript model $model refused (${e.status}); trying the next")
            }
        }
        throw last ?: IOException("no Gemini model transcribed the audio")
    }

    /** Gemini's own voice for a sentence: 16-bit mono PCM at 24 kHz, or null (the phone's voice speaks instead). */
    suspend fun speak(text: String, voiceName: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!voiceAvailable()) return@withContext null
        for (model in GeminiFormat.TTS_MODELS) {
            try {
                val pcm = GeminiFormat.parseAudio(post(model, GeminiFormat.ttsRequest(text, voiceName), fast))
                if (pcm != null && pcm.size > 2000) return@withContext pcm
            } catch (e: GeminiException) {
                if (e.status == 429) {                                        // free voice quota really used up: rest 15 min
                    voiceRestUntil = System.currentTimeMillis() + 15 * 60_000L
                    AppLog.add("voice", "Gemini voice quota reached; phone voice for a while")
                    return@withContext null
                }
                if (e.status == 404 || e.status == 400 || e.status == 503) {  // retired / busy id: next TTS model
                    AppLog.add("voice", "Gemini TTS $model busy (${e.status}); next")
                    continue
                }
                AppLog.add("voice", "Gemini voice failed: ${e.message}"); return@withContext null
            } catch (e: Exception) {
                AppLog.add("voice", "Gemini voice failed: ${e.message}"); return@withContext null
            }
        }
        null
    }

    private fun post(model: String, body: JSONObject, client: OkHttpClient = http): JSONObject {
        val req = Request.Builder().url("${apiBaseUrl.trimEnd('/')}/$model:generateContent")
            .header("x-goog-api-key", key).post(body.toString().toRequestBody(JSON)).build()
        client.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw GeminiException(r.code, GeminiFormat.errorMessage(text) ?: "HTTP ${r.code}")
            return JSONObject(text)
        }
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        val shared: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).build()
        private val fast: OkHttpClient = shared.newBuilder().callTimeout(9, TimeUnit.SECONDS).build()
        @Volatile private var voiceRestUntil = 0L
        fun voiceAvailable(): Boolean = System.currentTimeMillis() >= voiceRestUntil
    }
}

/** Everything about Gemini's wire format that can be tested without a network: the request, the answer, the voice. */
object GeminiFormat {
    val TTS_MODELS = listOf("gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts", "gemini-2.5-flash-preview-tts")
    // Live-tested 2026-11-30: gemini-3.5-flash-lite answers + hears audio; 3.8/3.6 answer 503 "high demand".
    // Order matters: the cheapest working id first, the newest ids as the second chance, never a retired one.
    private val FALLBACK = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-flash-latest")

    /** A sentence splitter for streamed pieces (same rules as the app's Sentences). */
    fun newSplitter(): Sentences = Sentences()

    /** The text of one SSE chunk, if it carries any. */
    fun pieceText(chunk: JSONObject): String? {
        val parts = chunk.optJSONArray("candidates") ?: return null
        val c0 = parts.optJSONObject(0) ?: return null
        val content = c0.optJSONObject("content") ?: return null
        val ps = content.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until ps.length()) sb.append(ps.optJSONObject(i)?.optString("text").orEmpty())
        return sb.toString()
    }

    fun models(first: String): List<String> = (listOf(first) + FALLBACK).filter { it.isNotBlank() }.distinct()

    const val VOICE_ASK = "The audio above is the person speaking to you now. First write one line starting with HEARD: and exactly what they said (Hinglish in Roman letters, Hindi in Devanagari, " +
        "English as English). Then write one line starting with REPLY: and your spoken answer. If the audio has no clear words meant for you (noise, TV, silence), write HEARD: and REPLY: with nothing after them."

    fun request(system: String, history: List<Pair<String, String>>, text: String?, wav: ByteArray?, thinking: Boolean = true, searchEnabled: Boolean = true): JSONObject {
        // A voice turn is answered fast: no grounding call, no thinking, short output. `searchEnabled` is honoured
        // for typed chat but a spoken question must come back in under a second, so grounding is skipped there.
        val contents = JSONArray()
        for ((role, said) in history.takeLast(12)) {
            if (said.isBlank()) continue
            contents.put(JSONObject().put("role", if (role == "user") "user" else "model").put("parts", JSONArray().put(JSONObject().put("text", said))))
        }
        val parts = JSONArray()
        if (wav != null) {
            parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "audio/wav").put("data", Base64.getEncoder().encodeToString(wav))))
            parts.put(JSONObject().put("text", VOICE_ASK))
        } else parts.put(JSONObject().put("text", text ?: ""))
        contents.put(JSONObject().put("role", "user").put("parts", parts))
        // LATENCY: shorter answers mean fewer TTS round-trips and much less waiting. 320 tokens is still
        // 3-4 spoken sentences; anything longer the person asks for explicitly.
        val gen = JSONObject().put("temperature", 0.9).put("maxOutputTokens", 320)
        if (thinking) gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))                       // a friend answers at once: no long "thinking" before the first word
        val request = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", gen)
        if (searchEnabled) request.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        return request
    }

    fun transcriptionRequest(wav: ByteArray): JSONObject {
        val parts = JSONArray()
            .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "audio/wav").put("data", Base64.getEncoder().encodeToString(wav))))
            .put(JSONObject().put("text", "Transcribe only the clearly audible speech, in its original language/script. Do not summarize, translate, add labels, or guess missing words. If there is no speech, return an empty string."))
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0).put("maxOutputTokens", 220).put("thinkingConfig", JSONObject().put("thinkingBudget", 0)))
    }

    fun parseTranscript(raw: JSONObject): String {
        val parts = raw.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException(raw.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { !it.isNullOrBlank() }?.let { "blocked: $it" } ?: "no transcript")
        val text = (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }
            .filter { !it.optBoolean("thought") }.joinToString("") { it.optString("text") }
        return clean(text).take(280)
    }

    fun parseAnswer(raw: JSONObject, voice: Boolean): SmartReply {
        val cand = raw.optJSONArray("candidates")?.optJSONObject(0) ?: throw IOException(raw.optJSONObject("promptFeedback")?.optString("blockReason")?.let { "blocked: $it" } ?: "no answer")
        val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val text = (0 until parts.length()).mapNotNull { parts.optJSONObject(it) }.filter { !it.optBoolean("thought") }.joinToString("") { it.optString("text") }
        val sources = cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("web")?.optString("title")?.takeIf { t -> t.isNotBlank() } }
        }.orEmpty().distinct().take(6)
        if (!voice) return SmartReply(null, clean(text), sources)
        val (heard, reply) = split(text)
        return SmartReply(heard, reply, sources)
    }

    /** If a voice-capable model answers but omits the HEARD/REPLY labels, keep its usable reply instead of discarding it and forcing another transcription. */
    fun hasUnlabelledVoiceReply(reply: SmartReply): Boolean = reply.heard == null && reply.reply.isNotBlank()

    /** "HEARD: …\nREPLY: …" → the two parts. A model that forgot the format: everything is the reply, and what was heard is unknown (null). */
    fun split(text: String): Pair<String?, String> {
        val h = Regex("(?is)HEARD\\s*:(.*?)(?=REPLY\\s*:|$)").find(text)
        val r = Regex("(?is)REPLY\\s*:(.*)$").find(text)
        if (h == null && r == null) return null to clean(text)
        return clean(h?.groupValues?.get(1) ?: "") to clean(r?.groupValues?.get(1) ?: "")
    }

    /** What the voice should not read out: markdown, citation marks, links. */
    fun clean(text: String): String = text
        .replace(Regex("\\[(\\d+(,\\s*\\d+)*)]"), "")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("https?://\\S+"), "")
        .replace(Regex("[*#_`>]+"), "")
        .replace(Regex("^\\s*[-•]\\s+", RegexOption.MULTILINE), "")
        .replace(Regex("\\s+"), " ")
        .trim().trim('"')

    fun ttsRequest(text: String, voiceName: String): JSONObject = JSONObject()
        .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Say this like a close Indian friend talking casually, warm and natural, not too fast: $text")))))
        .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)))))

    fun parseAudio(raw: JSONObject): ByteArray? {
        val parts = raw.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val data = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data")?.takeIf { it.isNotEmpty() } ?: continue
            return Base64.getDecoder().decode(data)
        }
        return null
    }

    fun errorMessage(body: String): String? = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()?.takeIf { it.isNotBlank() }

    /** 16-bit mono PCM → a WAV file (what Gemini is sent, and what the speaker plays). */
    fun wav(pcm: ByteArray, rate: Int = 16_000): ByteArray {
        val out = ByteArrayOutputStream(pcm.size + 44)
        fun i32(v: Int) { out.write(v and 0xff); out.write(v shr 8 and 0xff); out.write(v shr 16 and 0xff); out.write(v shr 24 and 0xff) }
        fun i16(v: Int) { out.write(v and 0xff); out.write(v shr 8 and 0xff) }
        out.write("RIFF".toByteArray()); i32(36 + pcm.size); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); i32(16); i16(1); i16(1); i32(rate); i32(rate * 2); i16(2); i16(16)
        out.write("data".toByteArray()); i32(pcm.size); out.write(pcm)
        return out.toByteArray()
    }
}

/** Who the friend is when the smart brain answers: the same friend as on the server, and allowed to look things up. */
object SmartPrompt {
    fun system(name: String, story: String, userName: String, language: String, now: String, city: String): String {
        val who = userName.ifBlank { "the person" }
        val lang = when (language) {
            "hindi" -> "Always answer in Hindi (Devanagari)."
            "english" -> "Always answer in English."
            "hinglish" -> "Always answer in Hinglish (Roman Hindi mixed with English)."
            else -> "Answer in the language the person used: Hinglish (Roman letters) if they mixed Hindi and English, Hindi in Devanagari if they spoke pure Hindi, English if English."
        }
        return "You are $name, $who's close friend in their phone. Talk like a real Indian friend: warm, casual, funny, caring — never like customer service. Start with a tiny friendly reaction, then answer. " +
            (if (story.isNotBlank()) "What you two share: $story. " else "") +
            "Right now it is $now${if (city.isNotBlank()) ", and $who is in $city" else ""}. " +
            "If a live search tool is available, use it for changing facts (news, scores, prices, weather, dates, people, places). If no search tool is available, say you cannot verify live details; never pretend you searched or invent facts. " +
            "Spoken aloud: 1-2 short sentences, no lists/markdown/emoji/links. Get to the point. " +
            "Do not talk like an assistant or keep reminding them you are an AI; but if they sincerely ask, say honestly that you are their AI friend. If $who seems in danger, tell them to say \"$name emergency\". $lang"
    }
}
