package com.bucky.companion.brain

import com.bucky.companion.data.AppLog
import com.bucky.companion.data.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Direct, user-keyed providers. Keys are read from app-private settings and are never logged. */
class AiBackends(
    private val settings: Settings,
    private val http: OkHttpClient = Gemini.shared,
    private val geminiApiBaseUrl: String = "https://generativelanguage.googleapis.com/v1beta/models",
    private val groqBaseUrl: String = "https://api.groq.com/openai/v1",
    private val openRouterBaseUrl: String = "https://openrouter.ai/api/v1",
    private val nvidiaBaseUrl: String = "https://integrate.api.nvidia.com/v1",
    private val mistralBaseUrl: String = "https://api.mistral.ai/v1",
) {
    private fun gemini(model: String = settings.geminiModel, key: String = settings.geminiKey) =
        Gemini(key, model, http, geminiApiBaseUrl)

    /** Every provider may hold a ring of keys; a revoked key (401/403) fails over to the next one silently. */
    private suspend fun withKeys(provider: String, call: suspend (String) -> SmartReply): SmartReply {
        val keys = settings.ringOf(provider)
        if (keys.isEmpty()) throw ProviderException(provider, 401, "no $provider key saved")
        var last: Exception? = null
        for (k in keys) {
            try { return call(k) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                last = e
                val dead = (e is ProviderException && (e.status == 401 || e.status == 403)) ||
                    (e is GeminiException && (e.status == 401 || e.status == 403))
                AppLog.add("brain", "$provider key ${Settings.masked(k)} failed" + if (dead) " (dead: skipping it)" else "")
                if (!dead) throw e
            }
        }
        throw last ?: ProviderException(provider, 401, "no working key")
    }

    fun anyChatKey(): Boolean = settings.anyAiKey
    fun anyVoiceKey(): Boolean = settings.voiceAiKey

    /** A provider that hit its rate limit/quota is skipped for 10 minutes so the next key answers instantly. */
    private fun ready(name: String): Boolean {
        val keyed = listOfNotNull("Gemini".takeIf { settings.geminiKey.isNotBlank() }, "Groq".takeIf { settings.groqKey.isNotBlank() },
            "OpenRouter".takeIf { settings.openRouterKey.isNotBlank() }, "NVIDIA".takeIf { settings.nvidiaKey.isNotBlank() },
            "Mistral".takeIf { settings.mistralKey.isNotBlank() })
        val now = System.currentTimeMillis()
        if (keyed.all { (restUntil[it] ?: 0L) > now }) return true   // everyone is resting: try anyway
        return (restUntil[name] ?: 0L) <= now
    }

    private fun rest(name: String, e: Exception) {
        val m = (e.message ?: "").lowercase()
        if ("429" in m || "quota" in m || "rate limit" in m || "resource_exhausted" in m || "402" in m) {
            restUntil[name] = System.currentTimeMillis() + 10 * 60_000L
            AppLog.add("brain", "$name limit reached; using the next key for 10 min")
        }
    }

    /** Normal text route: Gemini's newest ids first (they answer with search grounding), then the rest. */
    suspend fun answer(system: String, history: List<Pair<String, String>>, text: String): SmartReply {
        val errors = mutableListOf<String>()
        for (model in listOf(settings.geminiModel.ifBlank { Settings.GEMINI_LITE }, Settings.GEMINI_38, Settings.GEMINI_36, Settings.GEMINI_LITE).distinct()) {
            if (settings.geminiKey.isBlank() || !ready("Gemini")) break
            try { return withKeys("gemini") { k -> gemini(model, k).answer(system, history, text = text, allowSearch = settings.online) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                // 503/429/404 are per-model: try the next Gemini id, do not rest the whole provider.
                val perModel = e is GeminiException && e.status in setOf(400, 404, 429, 503)
                if (!perModel) rest("Gemini", e)
                errors += providerError("Gemini/$model", e)
                AppLog.add("brain", "Gemini/$model failed; next (${providerError("Gemini", e)})")
            }
        }
        for ((name, model) in listOf("Groq" to Settings.GROQ_CHAT_MODEL, "Groq" to Settings.GROQ_CHAT_BACKUP)) {
            if (settings.groqKey.isBlank() || !ready("Groq")) break
            try { return withKeys("groq") { k -> chat("Groq", groqBaseUrl, k, model, system, history, text) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("Groq", e); errors += providerError("Groq", e); AppLog.add("brain", "Groq failed; next (${providerError("Groq", e)})") }
        }
        if (settings.nvidiaKey.isNotBlank() && ready("NVIDIA")) {
            for (m in listOf(Settings.NVIDIA_CHAT_MODEL, Settings.NVIDIA_CHAT_BACKUP)) {
                try { return withKeys("nvidia") { k -> chat("NVIDIA", nvidiaBaseUrl, k, m, system, history, text) } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { rest("NVIDIA", e); errors += providerError("NVIDIA", e); AppLog.add("brain", "NVIDIA/$m failed; next") }
            }
        }
        if (settings.mistralKey.isNotBlank() && ready("Mistral")) {
            try { return withKeys("mistral") { k -> chat("Mistral", mistralBaseUrl, k, Settings.MISTRAL_CHAT_MODEL, system, history, text) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("Mistral", e); errors += providerError("Mistral", e); AppLog.add("brain", "Mistral failed; next") }
        }
        if (settings.openRouterKey.isNotBlank() && ready("OpenRouter")) {
            try { return withKeys("openrouter") { k -> chat("OpenRouter", openRouterBaseUrl, k, Settings.OPENROUTER_FREE_ROUTER, system, history, text, openRouter = true) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("OpenRouter", e); errors += providerError("OpenRouter", e); AppLog.add("brain", "OpenRouter failed (${providerError("OpenRouter", e)})") }
        }
        throw IOException(errors.joinToString("; ").ifBlank { "Koi AI key kaam nahi kar rahi. Settings me key daalo ya internet check karo." })
    }

    // ── LATENCY: split the spoken reply as soon as the text arrives, so sentence 1 is synthesised while
    //     sentence 2 is still being generated. This is the single biggest cut to time-to-first-word.
    private val splitterPool = java.util.concurrent.ConcurrentHashMap<String, Sentences>()

    /** Clears the incremental splitter for a turn (called when a new voice turn starts). */
    fun resetStream() { splitterPool.clear() }

    /** Text chunks as they would be spoken: complete sentences only, flushed at the end. */
    fun splitForSpeech(chunk: String, flush: Boolean = false): List<String> {
        val sp = splitterPool.getOrPut("s") { Sentences() }
        val out = if (flush) (sp.feed(chunk) + sp.flush()) else sp.feed(chunk)
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Voice route: Gemini hears and answers in one call; on failure Groq transcribes, then Groq/OpenRouter answers the text. */
    suspend fun answerVoice(system: String, history: List<Pair<String, String>>, pcm16kMono: ByteArray): SmartReply {
        val wav = GeminiFormat.wav(pcm16kMono, 16_000)
        if (settings.geminiKey.isNotBlank() && ready("Gemini")) {
            for (model in listOf(settings.geminiModel.ifBlank { Settings.GEMINI_LITE }, Settings.GEMINI_38, Settings.GEMINI_36, Settings.GEMINI_LITE).distinct()) {
                // LATENCY: a spoken turn never blocks on Google Search grounding (that alone was 3-8 s).
                // If the person's question really needs live facts, the typed chat path still searches.
                try { return withKeys("gemini") { k -> gemini(model, k).answer(system, history, wav = wav, allowSearch = false) } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    val perModel = e is GeminiException && e.status in setOf(400, 404, 429, 503)
                    if (!perModel) rest("Gemini", e)
                    AppLog.add("brain", "Gemini voice/$model failed; next (${e.message?.take(60)})")
                }
            }
        }
        if (settings.groqKey.isNotBlank() && ready("Groq")) {
            val heard = try { transcribeGroq(settings.groqKey, wav) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { AppLog.add("brain", "Groq transcription failed (${e.message})"); "" }
            if (heard.isNotBlank()) {
                val result = answerAfterGeminiFailure(system, history, heard)
                return result.copy(heard = heard)
            }
        }
        throw IOException("Voice could not be transcribed. Check the Gemini/Groq key or use tap-to-talk with the phone recogniser.")
    }


    /**
     * LATENCY-FIRST voice turn: identical audio-in answer, but sentence 1 is handed to [onSentence] the moment
     * it exists. The caller starts speaking immediately and appends later sentences as they arrive.
     * Returns the text that was spoken (or null when streaming is not possible, so the caller uses answerVoice).
     */
    suspend fun answerVoiceStream(
        system: String,
        history: List<Pair<String, String>>,
        pcm16kMono: ByteArray,
        onSentence: suspend (String) -> Unit,
    ): String? {
        if (settings.geminiKey.isBlank() || !ready("Gemini")) return null
        val wav = GeminiFormat.wav(pcm16kMono, 16_000)
        for (model in listOf(Settings.GEMINI_LITE, settings.geminiModel.ifBlank { Settings.GEMINI_LITE }, Settings.GEMINI_38, Settings.GEMINI_36).distinct()) {
            try {
                val text = withKeys("gemini") { k -> SmartReply(null, gemini(model, k).answerStream(system, history, wav, onSentence).orEmpty()) }.reply
                if (text.isNotBlank()) return text
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { AppLog.add("brain", "Gemini voice stream/$model failed; next (${e.message?.take(60)})") }
        }
        return null
    }

    /** Short optional Reel-audio transcript. Prefer the dedicated speech-to-text API to avoid an extra chat-generation call. */
    suspend fun transcribeReel(pcm16kMono: ByteArray): String? {
        val wav = GeminiFormat.wav(pcm16kMono, 16_000)
        if (settings.groqKey.isNotBlank() && ready("Groq")) {
            try { return transcribeGroq(settings.groqKey, wav).take(280).ifBlank { null } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { AppLog.add("reels", "Groq transcript unavailable (${e.message})") }
        }
        if (settings.geminiKey.isNotBlank() && ready("Gemini")) {
            try { return gemini().transcribe(wav).take(280).ifBlank { null } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { AppLog.add("reels", "Gemini transcript unavailable (${e.message})") }
        }
        return null
    }

    private suspend fun answerAfterGeminiFailure(system: String, history: List<Pair<String, String>>, text: String): SmartReply {
        val errors = mutableListOf<String>()
        if (settings.nvidiaKey.isNotBlank() && ready("NVIDIA")) {
            try { return withKeys("nvidia") { k -> chat("NVIDIA", nvidiaBaseUrl, k, Settings.NVIDIA_CHAT_MODEL, system, history, text) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("NVIDIA", e); errors += "NVIDIA: ${e.message ?: "failed"}" }
        }
        if (settings.mistralKey.isNotBlank() && ready("Mistral")) {
            try { return withKeys("mistral") { k -> chat("Mistral", mistralBaseUrl, k, Settings.MISTRAL_CHAT_MODEL, system, history, text) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("Mistral", e); errors += "Mistral: ${e.message ?: "failed"}" }
        }
        if (settings.groqKey.isNotBlank() && ready("Groq")) {
            try { return chat("Groq", groqBaseUrl, settings.groqKey, "llama-3.3-70b-versatile", system, history, text) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("Groq", e); errors += "Groq: ${e.message ?: "failed"}"; AppLog.add("brain", "Groq answer failed; trying OpenRouter (${e.message})") }
        }
        if (settings.openRouterKey.isNotBlank() && ready("OpenRouter")) {
            try { return chat("OpenRouter", openRouterBaseUrl, settings.openRouterKey, "openrouter/free", system, history, text, openRouter = true) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { rest("OpenRouter", e); errors += "OpenRouter: ${e.message ?: "failed"}" }
        }
        throw IOException(errors.joinToString("; ").ifBlank { "No backup chat provider is configured." })
    }

    private fun providerError(provider: String, error: Exception): String = when (error) {
        is GeminiException -> error.message ?: "$provider HTTP ${error.status}: failed"
        is ProviderException -> error.message ?: "$provider failed"
        else -> "$provider: ${error.message ?: "failed"}"
    }

    private suspend fun chat(
        provider: String,
        baseUrl: String,
        key: String,
        model: String,
        system: String,
        history: List<Pair<String, String>>,
        text: String,
        openRouter: Boolean = false,
    ): SmartReply = withContext(Dispatchers.IO) {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system.take(5000)))
        history.takeLast(8).forEach { (role, content) ->
            if (content.isNotBlank()) messages.put(JSONObject().put("role", if (role == "user") "user" else "assistant").put("content", content.take(1200)))
        }
        messages.put(JSONObject().put("role", "user").put("content", text.take(2000)))
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.55)
            .put("max_tokens", 260)
        val builder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
        if (openRouter) {
            builder.header("HTTP-Referer", "https://arena.ai")
                .header("X-Title", "Bucky Companion")
        }
        val request = builder.post(body.toString().toRequestBody(JSON)).build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ProviderException(provider, response.code, errorText(raw))
            val root = JSONObject(raw)
            val message = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val content = message?.opt("content")?.let(::contentText)?.trim().orEmpty()
            if (content.isBlank()) throw IOException("$provider returned an empty answer")
            AppLog.add("brain", "$provider answered")
            SmartReply(null, GeminiFormat.clean(content), emptyList())
        }
    }

    private suspend fun transcribeGroq(key: String, wav: ByteArray): String = withContext(Dispatchers.IO) {
        if (wav.size < 1_000) return@withContext ""
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart("response_format", "json")
            .addFormDataPart("temperature", "0")
            .addFormDataPart("file", "audio.wav", wav.toRequestBody(AUDIO))
            .build()
        val request = Request.Builder()
            .url("${groqBaseUrl.trimEnd('/')}/audio/transcriptions")
            .header("Authorization", "Bearer $key")
            .post(body)
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ProviderException("Groq transcription", response.code, errorText(raw))
            JSONObject(raw).optString("text").trim()
        }
    }

    private fun contentText(value: Any): String = when (value) {
        is String -> value
        is JSONArray -> (0 until value.length()).mapNotNull { i -> value.optJSONObject(i)?.optString("text")?.takeIf { it.isNotBlank() } }.joinToString(" ")
        else -> ""
    }

    private fun errorText(raw: String): String = runCatching {
        val root = JSONObject(raw)
        root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: root.optString("message").takeIf { it.isNotBlank() }
            ?: "request failed"
    }.getOrDefault("request failed").take(300)

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val AUDIO = "audio/wav".toMediaType()
    }
}

private val restUntil = java.util.concurrent.ConcurrentHashMap<String, Long>()

class ProviderException(val provider: String, val status: Int, detail: String) : IOException("$provider HTTP $status: $detail")

/** Safe, short explanation spoken after every configured provider has failed. Never includes an API key. */
object ProviderFailureHint {
    fun from(error: Throwable): String {
        val detail = generateSequence(error) { it.cause }.joinToString(" ") { it.message.orEmpty() }.lowercase()
        return when {
            "429" in detail || "quota" in detail || "rate limit" in detail ->
                "All AI providers hit their quota or rate limit. Add a backup key in Settings or try again later."
            "401" in detail || "403" in detail || "invalid api key" in detail || "unauthorized" in detail || "api key not valid" in detail ->
                "A saved AI key was rejected. Check it in Settings and save again."
            "unknownhost" in detail || "unable to resolve host" in detail || "timeout" in detail || "failed to connect" in detail || "connection reset" in detail ->
                "Couldn't connect to the AI provider. Check your internet and try again."
            "no ai api key" in detail ->
                "Save at least one AI provider key in Settings to get answers."
            else ->
                "No answer from the AI providers. Check your keys in Settings; the Log tab has the exact error."
        }
    }
}
