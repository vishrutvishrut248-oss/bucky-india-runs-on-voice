package com.bucky.companion.data

import com.bucky.companion.emergency.EmergencyRecord
import com.bucky.companion.emergency.RecordStore
import com.bucky.companion.net.CursorStore
import com.bucky.companion.wake.WakePolicy
import com.bucky.companion.wake.WakeWords
import org.json.JSONArray
import org.json.JSONObject

/** Where settings are kept: SharedPreferences on the phone, a map in the tests. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

class MemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    override fun getString(key: String) = map[key]
    override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}

/**
 * Everything the person chose, and what the app needs to remember between runs. Plain typed properties over a key-value store. The login token is in here, in the app's private storage: it is only
 * worth something to the server it was made for, and the person can sign out (which deletes it).
 */
class Settings(private val kv: KeyValueStore) : CursorStore, RecordStore {
    private fun s(key: String, default: String = "") = kv.getString(key) ?: default
    private fun b(key: String, default: Boolean) = kv.getString(key)?.let { it == "1" } ?: default
    private fun i(key: String, default: Int) = kv.getString(key)?.toIntOrNull() ?: default
    private fun put(key: String, value: Any?) = kv.putString(key, when (value) { null -> null; is Boolean -> if (value) "1" else "0"; else -> value.toString() })

    // ── who, and where ──
    var serverUrl: String get() = s("server_url"); set(v) = put("server_url", v.trim().trimEnd('/'))
    var token: String get() = s("token"); set(v) = put("token", v.ifEmpty { null })
    var userId: String get() = s("user_id"); set(v) = put("user_id", v.ifEmpty { null })
    var handle: String get() = s("handle"); set(v) = put("handle", v.ifEmpty { null })
    var myName: String get() = s("my_name"); set(v) = put("my_name", v)
    /** Use without a Bucky server account. Wake-word detection stays local; open-ended chat still needs internet and a configured provider key. Circle/emergency features require the server. */
    var phoneOnly: Boolean get() = b("phone_only", false); set(v) = put("phone_only", v)
    val signedIn get() = phoneOnly || (serverUrl.isNotEmpty() && token.isNotEmpty())

    // ── the friend ──
    var companionName: String get() = s("companion_name", "Bucky"); set(v) = put("companion_name", v.trim().ifEmpty { "Bucky" })
    var wakeSpellings: List<String> get() = s("wake_spellings").split('|').filter { it.isNotBlank() }.ifEmpty { WakeWords.Bucky.names }; set(v) = put("wake_spellings", v.joinToString("|"))
    var story: String get() = s("story"); set(v) = put("story", v)
    var language: String get() = s("language", "auto"); set(v) = put("language", v)
    /** off = Private (nothing leaves), hard = Balanced, always = Smartest: what the harness takes as prefs.cloud. */
    var cloud: String get() = s("cloud", "off"); set(v) = put("cloud", v)
    /** May the friend look the world up (the news, a name, a date) by itself? On unless the person turns it off: what leaves the server is the topic's own words, never their voice or their name (harness/research). */
    var online: Boolean get() = b("online", true); set(v) = put("online", v)
    /** The whole call on one connection to the server (GET /v1/agent): the fast way. Off, the older way (the text of the turn comes down, then the answer, then each sentence's voice) is used. */
    var agentOn: Boolean get() = b("agent_on", true); set(v) = put("agent_on", v)
    /** A soft tick the moment the person has finished speaking. */
    var thinkingSound: Boolean get() = b("thinking_sound", true); set(v) = put("thinking_sound", v)
    var shareCity: String get() = s("city"); set(v) = put("city", v)
    // ── Direct AI providers: Gemini first, Groq backup, OpenRouter free router last ──
    /** Personal keys are kept in app-private preferences and are never hard-coded in source or written to logs. */
    // The owner's keys ship INSIDE the app (built into the APK at build time), so a fresh install talks to
    // every free provider with nothing to type. Anything typed in Settings overrides them; clearing the field
    // goes back to the built-in key instead of breaking the app.
    var geminiKey: String get() = s("gemini_key").ifBlank { BuiltInKeys.clean(BuiltInKeys.GEMINI) }; set(v) = put("gemini_key", v.trim().ifEmpty { null })
    var groqKey: String get() = s("groq_key").ifBlank { BuiltInKeys.clean(BuiltInKeys.GROQ) }; set(v) = put("groq_key", v.trim().ifEmpty { null })
    var openRouterKey: String get() = s("openrouter_key").ifBlank { BuiltInKeys.clean(BuiltInKeys.OPENROUTER) }; set(v) = put("openrouter_key", v.trim().ifEmpty { null })
    /** The Gemini model to ask first; other Gemini models are tried if it is retired. */
    var geminiModel: String get() = s("gemini_model", GEMINI_LITE); set(v) = put("gemini_model", v.trim().ifEmpty { null })
    /** Gemini's natural voice; when unavailable, Android's installed Hindi/English voice is used. */
    var humanVoice: Boolean get() = b("human_voice", true); set(v) = put("human_voice", v)
    var voiceName: String get() = s("voice_name", "Kore"); set(v) = put("voice_name", v)
    // ── the two extra free providers (no card): NVIDIA NIM and Mistral ──
    var nvidiaKey: String get() = s("nvidia_key").ifBlank { BuiltInKeys.clean(BuiltInKeys.NVIDIA) }; set(v) = put("nvidia_key", v.trim().ifEmpty { null })
    var mistralKey: String get() = s("mistral_key").ifBlank { BuiltInKeys.clean(BuiltInKeys.MISTRAL) }; set(v) = put("mistral_key", v.trim().ifEmpty { null })

    /** Sarvam AI (Bulbul): Indian, human-sounding voices for Hindi/Hinglish. The person's own key (dashboard.sarvam.ai), kept only on this phone. With it, the friend speaks in this voice. */
    var sarvamKey: String get() = s("sarvam_key"); set(v) = put("sarvam_key", v.trim().ifEmpty { null })
    var sarvamVoice: String get() = s("sarvam_voice", "anushka"); set(v) = put("sarvam_voice", v)
    val smartBrain get() = geminiKey.isNotEmpty()
    val anyAiKey get() = geminiKey.isNotEmpty() || groqKey.isNotEmpty() || openRouterKey.isNotEmpty() ||
        nvidiaKey.isNotEmpty() || mistralKey.isNotEmpty()
    val voiceAiKey get() = geminiKey.isNotEmpty() || groqKey.isNotEmpty() || openRouterKey.isNotEmpty() || nvidiaKey.isNotEmpty()

    // ── AUTO-ROTATE ── a provider can hold several keys; a dead one is skipped and the next takes over.
    private fun ring(name: String, first: String?) = listOfNotNull(first?.trim()?.ifEmpty { null }) +
        s("${name}_ring").split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun ringOf(provider: String): List<String> = when (provider) {
        "gemini" -> ring("gemini", geminiKey)
        "groq" -> ring("groq", groqKey)
        "openrouter" -> ring("openrouter", openRouterKey)
        "nvidia" -> ring("nvidia", nvidiaKey)
        "mistral" -> ring("mistral", mistralKey)
        else -> emptyList()
    }.distinct()

    fun addToRing(provider: String, key: String) {
        val k = key.trim(); if (k.isEmpty()) return
        put("${provider}_ring", (ringOf(provider) + k).distinct().joinToString("|"))
    }

    // ── listening ──
    var wakeOn: Boolean get() = b("wake_on", false); set(v) = put("wake_on", v)
    var wakeSensitivity: Int get() = i("wake_sensitivity", 1); set(v) = put("wake_sensitivity", v.coerceIn(0, 2))
    var helpCallsOn: Boolean get() = b("help_calls", false); set(v) = put("help_calls", v)
    /** Talk over the friend (needs the phone's echo canceller, and a server conversation): speaking while it speaks stops it. */
    var talkOver: Boolean get() = b("talk_over", true); set(v) = put("talk_over", v)
    /** Floating bubble; removed (nothing is drawn over other apps any more). Kept only so the stored value is not lost; defaults to off. */
    var floatOn: Boolean get() = b("float_on", false); set(v) = put("float_on", v)
    val wakePolicy get() = WakePolicy.sensitivity(wakeSensitivity).copy(helpCallsEnabled = helpCallsOn)

    // ── Reels ──
    var reelsOn: Boolean get() = false; set(v) = put("reels_on", false)          // Reels removed (Play Protect): always off
    /** May pictures of a Reel go to a cloud brain that can see: its own question, never implied by anything else (harness prefs.vision). */
    var visionAllowed: Boolean get() = b("vision_allowed", false); set(v) = put("vision_allowed", v)
    /** May the friend hear the sound of the Reel (captured from Instagram's own audio output, never the microphone) so that it knows what is said in it? Android asks for its own permission each time the app starts. */
    var reelSoundOn: Boolean get() = b("reel_sound", false); set(v) = put("reel_sound", v)

    // ── emergency ──
    var countdownSeconds: Int get() = i("countdown", 5); set(v) = put("countdown", v.coerceIn(0, 15))
    /** No siren on this phone during my own emergency: the circle is told exactly the same. For when a loud phone would make things worse. */
    var silentEmergency: Boolean get() = b("silent_emergency", false); set(v) = put("silent_emergency", v)

    // ── push (the person's own Firebase project; empty = the inbox alone) ──
    var fcmApiKey: String get() = s("fcm_api_key"); set(v) = put("fcm_api_key", v.trim())
    var fcmAppId: String get() = s("fcm_app_id"); set(v) = put("fcm_app_id", v.trim())
    var fcmProjectId: String get() = s("fcm_project_id"); set(v) = put("fcm_project_id", v.trim())
    var fcmSenderId: String get() = s("fcm_sender_id"); set(v) = put("fcm_sender_id", v.trim())
    val fcmConfigured get() = fcmApiKey.isNotEmpty() && fcmAppId.isNotEmpty() && fcmProjectId.isNotEmpty()

    // ── what the app remembers ──
    override var cursor: Long get() = s("inbox_cursor").toLongOrNull() ?: 0L; set(v) = put("inbox_cursor", v)
    var onboarded: Boolean get() = b("onboarded", false); set(v) = put("onboarded", v)

    override var record: EmergencyRecord?
        get() = kv.getString("emergency_record")?.let { runCatching { JSONObject(it) }.getOrNull() }?.let { EmergencyRecord(it.optString("client_id"), it.optString("alert_id").ifEmpty { null }, it.optLong("started_at"), it.optBoolean("silent")) }
        set(v) = put("emergency_record", v?.let { JSONObject().put("client_id", it.clientId).put("alert_id", it.alertId ?: "").put("started_at", it.startedAtMs).put("silent", it.silent).toString() })

    override var pendingResolve: Pair<String, String>?
        get() = kv.getString("pending_resolve")?.let { runCatching { JSONArray(it) }.getOrNull() }?.let { it.optString(0) to it.optString(1) }
        set(v) = put("pending_resolve", v?.let { JSONArray().put(it.first).put(it.second).toString() })

    companion object {
        // Model ids as the free endpoints know them today (live-tested 2026-11-30).
        const val GEMINI_LITE = "gemini-3.5-flash-lite"      // the workhorse: fastest free model that also hears audio
        const val GEMINI_MAIN = GEMINI_LITE
        const val GEMINI_38 = "gemini-3.8-flash"
        const val GEMINI_36 = "gemini-3.6-flash"
        const val GROQ_CHAT_MODEL = "openai/gpt-oss-120b"
        const val GROQ_CHAT_BACKUP = "openai/gpt-oss-20b"
        const val OPENROUTER_FREE_ROUTER = "openrouter/free"
        const val OPENROUTER_OMNI = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free"
        const val OPENROUTER_HEYGEN = "heygen/heygen-voice-1-turbo:free"
        const val NVIDIA_CHAT_MODEL = "nvidia/nemotron-3-ultra-550b-a55b"
        const val NVIDIA_CHAT_BACKUP = "nvidia/nemotron-3.5-lightning-30b-a3b"
        const val MISTRAL_CHAT_MODEL = "mistral-small-latest"
        const val MISTRAL_SMALL_MODEL = "mistral-small-latest"

        /** The two ends of a key: enough for the owner to recognise it, useless to anyone reading over a shoulder. */
        fun masked(key: String): String =
            if (key.length <= 8) "••••" else "••••••" + key.takeLast(4)
    }

    /** Signing out: the login and the circle's local copy go; the friend's name and the choices stay. */
    fun signOut() { token = ""; userId = ""; handle = ""; cursor = 0; record = null; pendingResolve = null; phoneOnly = false }
}
