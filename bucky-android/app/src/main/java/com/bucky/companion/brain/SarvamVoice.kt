package com.bucky.companion.brain

import com.bucky.companion.data.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Sarvam AI's Bulbul voices: made for Indian languages and Hinglish, and far more human than the phone's own voice. Called straight from the phone with the person's own key; the answer is a WAV
 * file. Any failure returns null and the phone's voice speaks instead, so a bad key or no internet never leaves the friend silent.
 */
object SarvamVoice {
    val VOICES = listOf("anushka" to "Anushka ♀", "manisha" to "Manisha ♀", "vidya" to "Vidya ♀", "arya" to "Arya ♀", "abhilash" to "Abhilash ♂", "karun" to "Karun ♂", "hitesh" to "Hitesh ♂")
    private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS).build()
    @Volatile private var restUntil = 0L

    fun request(text: String, speaker: String, languageTag: String): JSONObject = JSONObject()
        .put("text", text.take(1400))
        .put("target_language_code", "hi-IN")                                              // the Hindi voice for Hinglish and English alike
        .put("speaker", speaker)
        .put("model", "bulbul:v2")
        .put("pace", 1.05)
        .put("enable_preprocessing", true)                                                   // numbers, dates and mixed Hindi-English read the way people say them
        .put("speech_sample_rate", 24000)

    /** The WAV bytes for [text], or null. */
    suspend fun speak(key: String, text: String, speaker: String, languageTag: String): ByteArray? = withContext(Dispatchers.IO) {
        if (key.isBlank() || text.isBlank() || System.currentTimeMillis() < restUntil) return@withContext null
        try {
            val req = Request.Builder().url("https://api.sarvam.ai/text-to-speech")
                .header("api-subscription-key", key).header("Content-Type", "application/json")
                .post(request(text, speaker, languageTag).toString().toRequestBody("application/json".toMediaType())).build()
            http.newCall(req).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    if (r.code == 429 || r.code == 402 || r.code == 403) restUntil = System.currentTimeMillis() + 10 * 60_000L
                    AppLog.add("voice", "Sarvam voice failed (HTTP ${r.code}): ${body.take(160)}")
                    return@withContext null
                }
                val audios = JSONObject(body).optJSONArray("audios") ?: return@withContext null
                val parts = (0 until audios.length()).map { Base64.getDecoder().decode(audios.getString(it)) }
                parts.firstOrNull()                                                             // one text in, one WAV out
            }
        } catch (e: Exception) {
            AppLog.add("voice", "Sarvam voice failed: ${e.message}")
            null
        }
    }
}
