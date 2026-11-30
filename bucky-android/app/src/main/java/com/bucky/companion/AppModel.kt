package com.bucky.companion

import android.os.Build
import com.bucky.companion.android.ModelDownload
import com.bucky.companion.data.AppLog
import com.bucky.companion.net.ApiClient
import com.bucky.companion.net.ApiException
import com.bucky.companion.net.CircleApi
import com.bucky.companion.net.CircleView
import com.bucky.companion.net.Features
import com.bucky.companion.push.FirebaseSetup
import com.bucky.companion.wake.WakeModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val features: Features = Features.None,
    val reachable: Boolean? = null,
    val circle: CircleView = CircleView.Empty,
    val busy: String? = null,
    val message: String? = null,
    val modelPercent: Float? = null,
    val modelInstalled: Boolean = false,
    val signedIn: Boolean = false,
)

/** What the screens show and what they ask for. Every action runs on the app's own scope, so that leaving a screen does not cancel it, and ends in a message a person can read. */
class AppModel(private val app: BuckyApp) {
    private val _ui = MutableStateFlow(UiState(signedIn = app.settings.signedIn, modelInstalled = WakeModel.installed(app.filesDir)))
    val ui: StateFlow<UiState> get() = _ui

    fun say(text: String?) = _ui.update { it.copy(message = text) }
    private val textBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var textTurn = -1
    /** Typed chat uses the direct provider chain. The Advanced server remains for circle/emergency functions, not normal AI chat. */
    fun sendText(raw: String) {
        val text = raw.trim().take(2000)
        if (text.isEmpty()) return
        if (!textBusy.compareAndSet(false, true)) { say("Please wait for Bucky's current answer."); return }
        val turn = textTurn--
        val history = app.talk.state.value.lines.filter { it.kind != com.bucky.companion.talk.LineKind.Quiet }.takeLast(12).map { (if (it.who == com.bucky.companion.talk.Who.You) "user" else "assistant") to it.text }
        app.talk.heard(turn, text)
        app.scope.launch {
            var answered = false
            try {
                if (!app.settings.anyAiKey) {
                    app.talk.quiet(turn, "Add a Gemini, Groq or OpenRouter key in Settings to get answers.")
                    return@launch
                }
                val result = app.aiBackends.answer(app.smartSystem(), history, text)
                com.bucky.companion.brain.Sentences().let { splitter ->
                    (splitter.feed(result.reply + " ") + splitter.flush()).ifEmpty { listOf(result.reply) }
                }.forEach { answered = true; app.talk.said(turn, it) }
                if (result.sources.isNotEmpty()) app.talk.looked(turn, result.sources)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                if (!answered) app.talk.quiet(turn, "No answer from the AI providers. Check your internet, API keys or free limits. (${e.message ?: "provider error"})")
            } finally { textBusy.set(false) }
        }
    }

    private fun busy(text: String?) = _ui.update { it.copy(busy = text) }

    /** The words for what went wrong: the server's own `code`, in a sentence that says what to do. */
    fun explain(e: Exception): String = when {
        e is ApiException && e.network -> "Cannot reach the server. Check the address (https://…), that the server is running, and your internet."
        e is ApiException -> when (e.code) {
            "handle_taken" -> "That handle is taken: choose another."
            "bad_handle" -> "A handle is 3 to 20 characters: lowercase letters, digits, _ and ., starting with a letter."
            "bad_signup_code" -> "The signup code is wrong."
            "signup_closed" -> "This server is not taking new people. Ask whoever runs it for a signup code."
            "no_such_handle" -> "Nobody has that Bucky ID on this server. Check the @handle and make sure they have signed up here."
            "circle_full" -> "Your circle is full (10 people): remove somebody first."
            "slow_down", "too_many_requests" -> "Too many tries: wait a little."
            "unauthorized" -> "You are signed out: sign in again."
            "already_in_circle" -> "They are already in your circle."
            "self_request" -> "You cannot add yourself."
            else -> e.message ?: "Something went wrong (${e.code})."
        }
        else -> e.message ?: "Something went wrong."
    }

    fun checkServer(url: String) {
        app.scope.launch {
            busy("Checking…")
            try {
                val f = CircleApi(ApiClient(url.trim())).health()
                _ui.update { it.copy(features = f, reachable = true, busy = null, message = describe(f)) }
            } catch (e: Exception) {
                _ui.update { it.copy(reachable = false, busy = null, message = explain(e)) }
            }
        }
    }

    private fun describe(f: Features): String {
        val on = listOfNotNull("circle".takeIf { f.circle }, "push".takeIf { f.push }, "chat".takeIf { f.chat }, "voice in".takeIf { f.listen }, "voice out".takeIf { f.tts }, "reels (pictures)".takeIf { f.vision })
        return "Server found. It offers: ${on.joinToString(", ").ifEmpty { "nothing yet" }}. Signing up: ${f.signup}."
    }

    fun signIn(url: String, name: String, handle: String, code: String) {
        app.scope.launch {
            busy("Signing up…")
            try {
                val tmp = ApiClient(url.trim())
                val r = CircleApi(tmp).register(handle.trim(), name.trim(), code.trim())
                app.settings.serverUrl = url
                app.settings.token = r.token
                app.settings.userId = r.userId
                app.settings.handle = r.handle
                app.settings.myName = r.name
                app.reconfigure()
                _ui.update { it.copy(signedIn = true, busy = null, message = "Welcome, ${r.name}. Your handle is @${r.handle}: give it to the people you want in your circle.") }
                refresh()
                com.bucky.companion.push.FirebaseSetup.init(app)
                app.ensureService(app)
            } catch (e: Exception) {
                _ui.update { it.copy(busy = null, message = explain(e)) }
            }
        }
    }

    fun signOut() {
        app.scope.launch {
            try { app.circle.deleteAccount() } catch (e: Exception) { AppLog.add("account", "server was not told: ${e.message}") }
            app.settings.signOut()
            app.reconfigure()
            _ui.update { UiState(modelInstalled = it.modelInstalled, message = "Signed out. Your account and your circle were deleted from the server.") }
        }
    }

    fun refresh() {
        if (!app.settings.signedIn) return
        app.scope.launch {
            try {
                val state = app.circle.state()
                app.board.replace(state.alerts.incoming)
                state.pushClient?.let(::adoptPush)
                _ui.update { it.copy(circle = state.circle, features = state.features, reachable = true, signedIn = true) }
            } catch (e: ApiException) {
                if (e.status == 401) { _ui.update { it.copy(signedIn = false, message = explain(e)) } } else _ui.update { it.copy(reachable = false) }
            } catch (e: Exception) {
                _ui.update { it.copy(reachable = false) }
            }
        }
    }

    fun refreshCircle() {
        if (!app.settings.signedIn) return
        app.scope.launch { try { _ui.update { it.copy(circle = app.circle.circle()) } } catch (e: Exception) { /* the next refresh will do */ } }
    }

    private fun act(label: String, done: String?, block: suspend () -> Unit) {
        app.scope.launch {
            busy(label)
            try { block(); _ui.update { it.copy(busy = null, message = done ?: it.message) }; refreshCircle() } catch (e: Exception) { _ui.update { it.copy(busy = null, message = explain(e)) } }
        }
    }

    fun requestAdd(handle: String) = act("Sending the friend request…", null) {
        val to = app.circle.requestAdd(handle)
        _ui.update { it.copy(message = "Found ${to.name} (@${to.handle}). Request sent; they get your emergency alerts only if they accept.") }
    }

    fun respond(requestId: Long, action: String) = act(
        when (action) { "accept" -> "Accepting request…"; "decline" -> "Declining request…"; else -> "Blocking request…" },
        when (action) {
            "accept" -> "Request accepted. You will receive their alerts; they will receive yours only if they accept a request from you."
            "decline" -> "Request declined. The sender is not told why."
            "block" -> "Request blocked. This handle cannot send you another request."
            else -> "Request updated."
        },
    ) { app.circle.respond(requestId, action) }
    fun cancelRequest(requestId: Long) = act("…", null) { app.circle.cancel(requestId) }
    fun removeGuardian(userId: String) = act("Removing…", "Removed from your circle.") { app.circle.removeGuardian(userId) }
    fun leave(userId: String) = act("Leaving…", "You will not get their alerts any more.") { app.circle.leave(userId) }

    /** A quiet test alert to the circle: they see a notification marked as a test, no siren sounds anywhere. */
    fun sendTest() = act("Sending a test…", null) {
        val r = app.emergency.sendTest()
        _ui.update { it.copy(message = if (r.notified == 0) "The test went nowhere: nobody is in your circle yet." else "Test sent to ${r.guardians.joinToString { g -> g.name }}. They see a notification marked TEST; no siren.") }
    }

    fun downloadModel() {
        app.scope.launch {
            _ui.update { it.copy(modelPercent = 0f, message = "Downloading the wake-word model (44 MB)…") }
            val r = ModelDownload.run(app) { p -> _ui.update { it.copy(modelPercent = p) } }
            val ok = r.isSuccess && WakeModel.installed(app.filesDir)
            if (ok) { app.settings.wakeOn = true; app.ensureService(app) }                         // downloaded to be used: the name is listened for from now on
            _ui.update { it.copy(modelPercent = null, modelInstalled = WakeModel.installed(app.filesDir), message = if (ok) "Done! Now just say \"${app.settings.companionName}\" — I'll hear you even when the screen is off or locked." else "Download failed: ${r.exceptionOrNull()?.message}") }
        }
    }


    /**
     * Start without a Bucky server account. The wake-word detector and Reel mood heuristic run locally; open-ended chat uses the person's internet provider key. The username is local identity and,
     * if they later connect a server for the emergency circle, the handle they can sign up with there.
     */
    fun startHere(name: String, username: String) {
        val handle = username.trim().removePrefix("@").lowercase()
        if (name.isBlank()) { say("Please enter your name."); return }
        if (!Regex("^[a-z][a-z0-9_.]{2,19}$").matches(handle)) { say("Username 3 se 20 letters ka ho: chhote letters, numbers, _ aur . (pehla letter a-z)."); return }
        val server = com.bucky.companion.BuildConfig.DEFAULT_SERVER.trim()
        if (server.isEmpty()) { startOnPhone(name, handle, null); return }
        app.scope.launch {                                                       // Instagram-style: the account is made on the circle server at once, so friends can find you by username
            busy("Creating your account…")
            try {
                val r = CircleApi(ApiClient(server)).register(handle, name.trim(), com.bucky.companion.BuildConfig.DEFAULT_SIGNUP_CODE)
                app.settings.serverUrl = server
                app.settings.token = r.token
                app.settings.userId = r.userId
                app.settings.handle = r.handle
                app.settings.myName = r.name
                app.settings.onboarded = true
                app.reconfigure()
                _ui.update { it.copy(signedIn = true, busy = null, message = "Welcome ${r.name}! Your ID is @${r.handle}. Find friends by username in the Circle tab and add them.") }
                refresh()
                FirebaseSetup.init(app)
                app.ensureService(app)
            } catch (e: Exception) {
                val msg = explain(e)
                if (msg.contains("handle", ignoreCase = true) && (msg.contains("taken", ignoreCase = true) || msg.contains("already", ignoreCase = true))) {
                    _ui.update { it.copy(busy = null, message = "@$handle is already taken. Please choose another username.") }
                } else startOnPhone(name, handle, msg)
            }
        }
    }

    /** No circle server reachable (or none built in): Bucky still works fully on this phone; the circle can be joined later. */
    private fun startOnPhone(name: String, handle: String, why: String?) {
        app.settings.myName = name.trim()
        app.settings.handle = handle
        app.settings.phoneOnly = true
        app.settings.onboarded = true
        val note = if (why != null) " (Couldn't reach the Circle server: $why. Talking still works.)" else ""
        _ui.update { it.copy(signedIn = true, busy = null, message = "Welcome ${name.trim()}! Finish the setup steps below, then tap Talk or say \"${app.settings.companionName}\".$note") }
        app.ensureService(app)
    }

    fun saveAiKeys() {
        // The dialog itself keeps the masked fields intact; here only the side effects that depend on keys run.
        if (!app.settings.voiceAiKey && app.settings.reelSoundOn) {
            app.settings.reelSoundOn = false
            com.bucky.companion.service.ReelAudioService.stop(app)
        }
        val enabled = listOfNotNull(
            "Gemini".takeIf { app.settings.geminiKey.isNotBlank() },
            "Groq".takeIf { app.settings.groqKey.isNotBlank() },
            "NVIDIA".takeIf { app.settings.nvidiaKey.isNotBlank() },
            "Mistral".takeIf { app.settings.mistralKey.isNotBlank() },
            "OpenRouter".takeIf { app.settings.openRouterKey.isNotBlank() },
        )
        say(if (enabled.isEmpty()) "AI keys removed. The wake word still works, but answers need at least one key." else "Saved: ${enabled.joinToString(" → ")}. Keys are stored only in this app's private storage. If one hits its limit, the next is used automatically.")
    }

    fun saveGeminiKey(key: String) { app.settings.geminiKey = key; saveAiKeys() }

    /** “This phone only”: no server/account is needed for chat, but one of the user's provider keys and internet are. */
    fun usePhoneOnly() {
        app.settings.phoneOnly = true
        _ui.update { it.copy(signedIn = true, message = "This phone only. Add Gemini, Groq, or OpenRouter in Settings for AI chat. The server is only for the emergency circle.") }
    }

    /** The friend's name, and the Devanagari spellings the wake-word recogniser needs for it (from the server's transliterator; Bucky has its own). */
    fun setCompanionName(name: String) {
        val clean = name.trim().ifEmpty { "Bucky" }
        app.settings.companionName = clean
        if (clean.equals("Bucky", ignoreCase = true)) { app.settings.wakeSpellings = com.bucky.companion.wake.WakeWords.Bucky.names; say("The friend is called Bucky."); return }
        app.scope.launch {
            try {
                val spellings = app.harness.translit(clean)
                if (spellings.isEmpty()) throw IllegalStateException("the server gave no spelling")
                app.settings.wakeSpellings = spellings
                say("The friend is called $clean. The wake word listens for: ${spellings.joinToString(", ")}. Say the name three times in Diagnostics to check it is heard.")
            } catch (e: Exception) {
                say("The name was saved, but the wake word could not be set up for it (${explain(e)}). Bucky's own spellings are used until it can.")
            }
        }
    }

    /** The server handed over its Firebase project: push is set up with it, once (and again only if the server changes project). */
    private fun adoptPush(c: com.bucky.companion.net.PushClient) {
        val s = app.settings
        if (s.fcmConfigured && s.fcmProjectId == c.projectId && s.fcmAppId == c.appId) { if (!FirebaseSetup.started) FirebaseSetup.init(app); return }
        s.fcmApiKey = c.apiKey; s.fcmAppId = c.appId; s.fcmProjectId = c.projectId; s.fcmSenderId = c.senderId
        AppLog.add("push", "set up from the server (project ${c.projectId})")
        FirebaseSetup.init(app)
    }

    fun saveFirebase(apiKey: String, appId: String, projectId: String, senderId: String) {
        app.settings.fcmApiKey = apiKey; app.settings.fcmAppId = appId; app.settings.fcmProjectId = projectId; app.settings.fcmSenderId = senderId
        say(if (FirebaseSetup.init(app)) "Push is set up. The server also needs the service-account key of the same project." else "Push needs the API key, the app id and the project id of your Firebase project.")
    }

    @Suppress("unused") val sdk get() = Build.VERSION.SDK_INT
}
