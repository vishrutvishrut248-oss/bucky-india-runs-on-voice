package com.bucky.companion.service

import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.bucky.companion.BuckyApp
import com.bucky.companion.android.AudioIn
import com.bucky.companion.android.CallAudio
import com.bucky.companion.brain.GeminiFormat
import com.bucky.companion.brain.Sentences
import com.bucky.companion.brain.SmartReply
import com.bucky.companion.brain.TextLanguage
import com.bucky.companion.voice.Duplex
import com.bucky.companion.voice.PhoneEars
import com.bucky.companion.wake.NameHeard
import com.bucky.companion.android.FgsType
import com.bucky.companion.android.Line
import com.bucky.companion.android.Notifications
import com.bucky.companion.android.Perms
import com.bucky.companion.android.Speaker
import com.bucky.companion.core.Clock
import com.bucky.companion.data.AppLog
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.Trigger
import com.bucky.companion.android.Earcon
import com.bucky.companion.net.AgentConfig
import com.bucky.companion.net.AgentEvents
import com.bucky.companion.net.AgentMessage
import com.bucky.companion.net.AgentSocket
import com.bucky.companion.net.ApiException
import com.bucky.companion.net.ChatEvent
import com.bucky.companion.net.ChatPrefs
import com.bucky.companion.net.InboxPoller
import com.bucky.companion.net.ListenConfig
import com.bucky.companion.net.ListenEvents
import com.bucky.companion.net.ListenSocket
import com.bucky.companion.net.Persona
import com.bucky.companion.voice.Fixed
import com.bucky.companion.voice.Phase
import com.bucky.companion.voice.SessionEffect
import com.bucky.companion.voice.SessionEvent
import com.bucky.companion.voice.SessionPolicy
import com.bucky.companion.voice.SessionState
import com.bucky.companion.core.jsonOf
import com.bucky.companion.talk.Latency
import com.bucky.companion.wake.NameVerifier
import com.bucky.companion.wake.SpeechGate
import com.bucky.companion.wake.VoskWake
import com.bucky.companion.wake.WakeDetector
import com.bucky.companion.wake.WakeEvent
import com.bucky.companion.wake.WakeModel
import com.bucky.companion.wake.WakeWords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.TimeZone

/**
 * Bucky in the background, with the screen off and on the lock screen: the part of the app that is always there.
 *
 *   microphone -> speech gate -> local Vosk wake-word recogniser -> the name, or "name emergency" (ambient audio stays on the phone)
 *   after the name or a tap -> only that question is sent to the direct provider chain: Gemini, then Groq, then OpenRouter/free; the answer is spoken sentence by sentence
 *   if Gemini/Groq audio understanding is unavailable, Android speech recognition produces text after activation, then the same text-provider chain answers
 *   "name emergency" -> the emergency (EmergencyService): siren, then the circle, with no model and no server in the way of the siren
 *   the inbox -> an alert from somebody in the circle, when push is not set up (or while it sleeps)
 *
 * Android allows a microphone in a foreground service, but not one started from the background or at boot: so the person starts it once from the app, and after a restart it asks for one tap.
 */
class ListenService : Service() {
    private val app get() = application as BuckyApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock = Clock.System

    private var mic: AudioIn? = null
    private val frames = Channel<ByteArray>(capacity = 500, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var pump: Job? = null
    private var poller: Job? = null
    private var ticker: Job? = null

    private var wake: VoskWake? = null
    private var detector: WakeDetector? = null
    private val gate = SpeechGate()
    private var verifier = NameVerifier.forBucky()

    private val policy = SessionPolicy()
    private var session = SessionState()
    private val lock = Any()

    private var socket: ListenSocket? = null
    private var agent: AgentSocket? = null
    @Volatile private var agentMode = false
    @Volatile private var agentBroken = false                 // the server did not answer /v1/agent: the older way is used until the app is restarted
    @Volatile private var agentReply = 0                       // the turn the friend is answering now (0: none)
    @Volatile private var agentAudio = false                   // has the voice of this reply begun?
    private val agentSaid = StringBuilder()
    private val turnInfo = HashMap<Int, AgentMessage.Turn>()
    private val lookedAt = HashSet<Int>()
    @Volatile private var legacyTurn = 0
    @Volatile private var socketReady = false
    @Volatile private var forwarding = false
    private val beforeReady = ByteArrayOutputStream()
    private var chatJob: Job? = null
    private var turn: Speaker.Turn? = null
    private val history = ArrayList<Pair<String, String>>()
    private var heardLocale: String? = null
    @Volatile private var mutedUntil = 0L

    // ── the post-wake conversation sent directly to the selected AI provider ──
    @Volatile private var phoneMode = false
    @Volatile private var lastWakeMs = 0L                                                    // when the name was last heard: the sentence it was said in is only worth sending right then
    private val turnGate = SpeechGate(hangoverFrames = 55, maxSegmentFrames = 1000)         // 1.1 s of quiet ends what the person is saying (a thinking pause is not the end); 20 s at most
    private var cloudJob: Job? = null
    @Volatile private var pending: Pair<String, SmartReply>? = null
    @Volatile private var phoneTurnId = 1_000_000
    private var ears: PhoneEars? = null
    @Volatile private var earsActive = false
    private var earsFailures = 0

    // ── talking over the friend (a server conversation, with the phone's echo canceller) ──
    @Volatile private var duplex = false
    private val callAudio by lazy { CallAudio(this) }

    override fun onCreate() {
        super.onCreate()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ── starting and stopping ──
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopListening(); return START_NOT_STICKY }
        val watchOnly = intent?.getBooleanExtra(EXTRA_WATCH_ONLY, false) == true
        val micWanted = !watchOnly && app.settings.wakeOn && Perms.microphone(this) && WakeModel.installed(filesDir)
        val tapped = intent?.action == ACTION_TAP && Perms.microphone(this)                      // "tap to talk" from the app's own screen needs the microphone even if the name is not being listened for
        if (!goForeground(micWanted || tapped || mic != null, watchOnly)) { stopSelf(); return START_NOT_STICKY }
        if (mic == null && (micWanted || tapped)) startMicrophone(wakeWord = micWanted)
        else if (micWanted && wake == null && mic != null) startMicrophone(wakeWord = true)      // the name was switched on while the microphone was already open for a tap
        if (intent?.action == ACTION_HALT) dispatch(SessionEvent.Stop)
        if (poller == null && app.settings.signedIn) startInbox()
        if (ticker == null) ticker = scope.launch { while (true) { delay(500); dispatch(SessionEvent.Tick(clock.nowMs())) } }
        if (intent?.action == ACTION_TAP) dispatch(SessionEvent.Interrupt(clock.nowMs()))
        return START_STICKY
    }

    private fun status(micOn: Boolean) = if (micOn) "Say \"${app.settings.companionName}\" to talk. Say \"${app.settings.companionName} emergency\" if you need help." else "Waiting for alerts from your circle."

    private fun goForeground(micWanted: Boolean, watchOnly: Boolean): Boolean {
        val n = Notifications.listening(this, status(micWanted))
        return try {
            ServiceCompat.startForeground(this, Notifications.ID_LISTEN, n, FgsType.listening(Build.VERSION.SDK_INT, micWanted, Perms.fineLocation(this) && !watchOnly))
            true
        } catch (e: Exception) {
            AppLog.add("listen", "Android would not let the service listen: ${e.message}")
            try { NotificationManagerCompat.from(this).notify(Notifications.ID_RESUME, Notifications.resume(this)) } catch (se: SecurityException) { /* no notification permission */ }
            false
        }
    }

    private fun stopListening() {
        AppLog.add("listen", "stopped")
        scope.cancel()
        mic?.stop(); mic = null
        socket?.close()
        agent?.close()
        app.agentVoice.stop()
        turn?.stop()
        ears?.destroy(); ears = null
        callAudio.exit()
        try { wake?.close() } catch (e: Exception) { /* closing twice */ }
        wake = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        mic?.stop()
        ears?.destroy()
        callAudio.exit()
        try { wake?.close() } catch (e: Exception) { /* closed */ }
        super.onDestroy()
    }

    // ── the microphone, the gate and the wake word ──
    private fun startMicrophone(wakeWord: Boolean = true) {
        scope.launch(Dispatchers.Default) {
            if (wakeWord && wake == null) try {
                val spellings = app.settings.wakeSpellings
                val words = WakeWords.forName(spellings)
                wake = VoskWake(WakeModel.dir(filesDir), words.grammarJson())
                detector = WakeDetector(words, app.settings.wakePolicy, clock)
                verifier = NameVerifier(listOf(app.settings.companionName) + if (app.settings.companionName.equals("Bucky", true)) listOf("bukki", "bucki") else emptyList(), spellings)
                AppLog.add("wake", "listening for ${spellings.joinToString()} (sensitivity ${app.settings.wakeSensitivity}${if (app.settings.helpCallsOn) ", help calls on" else ""})")
            } catch (e: Throwable) {
                AppLog.add("wake", "the wake-word recogniser did not start: ${e.message}")
                return@launch
            }
            if (mic != null || earsActive) return@launch                                       // already open, or the phone's recogniser has the microphone right now
            duplex = app.settings.talkOver && app.settings.serverUrl.isNotEmpty() && CallAudio.echoCancellerAvailable()
            val audio = AudioIn(onFrame = { frames.trySend(it) }, onFail = { msg -> AppLog.add("mic", msg); stopListeningFromAudio() }, echoCancel = duplex)
            if (!audio.start()) return@launch
            mic = audio
            if (pump?.isActive != true) pump = scope.launch(Dispatchers.Default.limitedParallelismOne()) { for (f in frames) handle(f) }
        }
    }

    private fun stopListeningFromAudio() { scope.launch { delay(200); stopListening() } }

    private fun handle(frame: ByteArray) {
        val friendTalking = app.speaker.speaking.value || (app.agentVoice.speaking.value && !duplex)
        if (friendTalking) mutedUntil = clock.nowMs() + 700                                                                // the friend's own voice, and its echo in the room, is not the person
        if (forwarding) { if (phoneMode) { if (clock.nowMs() >= mutedUntil) collectTurn(frame) } else sendUp(frame) }
        val w = wake ?: return
        if (clock.nowMs() < mutedUntil) { if (gate.speaking) { gate.reset(); w.reset() }; return }
        for (out in gate.feed(frame)) {
            when (out) {
                is SpeechGate.Out.Audio -> w.accept(out.pcm)?.let(::heard)
                SpeechGate.Out.Ended -> heard(w.finish())
            }
        }
    }

    private fun heard(json: String) {
        val d = detector ?: return
        val events = d.onResult(json)
        if (events.isNotEmpty() || JSONObject(json).optString("text").isNotEmpty()) AppLog.add("wake", "heard ${JSONObject(json).optString("text")} -> ${events.joinToString { it::class.simpleName ?: "?" }.ifEmpty { "nothing" }}")
        for (e in events) onWake(e)
    }

    private fun onWake(e: WakeEvent) {
        when (e) {
            is WakeEvent.Wake -> { lastWakeMs = clock.nowMs(); dispatch(if (session.phase == Phase.Idle) SessionEvent.Wake(clock.nowMs(), sure = e.trusted(app.settings.wakePolicy)) else SessionEvent.Interrupt(clock.nowMs())) }
            WakeEvent.EmergencyPair -> { dispatch(SessionEvent.Stop); EmergencyService.start(this, Trigger.Voice) }
            is WakeEvent.HelpCall -> if (!app.emergency.running) EmergencyService.start(this, Trigger.HelpCall)
            WakeEvent.Cancel -> if (app.emergency.state.value is EmergencyState.Countdown) app.emergency.cancel()          // only before anything was sent: after that, only a tap ends it
        }
    }

    // ── the conversation ──
    private fun dispatch(e: SessionEvent) {
        val effects: List<SessionEffect>
        synchronized(lock) {
            val step = policy.reduce(session, e)
            if (step.state.phase != session.phase) { AppLog.add("session", "${session.phase} -> ${step.state.phase}"); app.talk.phase(step.state.phase) }
            session = step.state
            effects = step.effects
        }
        effects.forEach(::run)
    }

    private fun run(effect: SessionEffect) {
        when (effect) {
            SessionEffect.OpenSocket -> openSocket()
            is SessionEffect.SendMicrophone -> {
                if (phoneMode) { phoneListen(effect.withLastSentence); return }
                forwarding = true
                if (effect.withLastSentence) {
                    val seg = gate.segment()
                    val now = synchronized(beforeReady) { if (!socketReady) { beforeReady.reset(); beforeReady.write(seg); false } else true }
                    if (now) uplink(seg)
                }
            }
            SessionEffect.MuteMicrophone -> { forwarding = !phoneMode && agentMode && Duplex.keepMicOpen(session.phase, duplex); if (phoneMode) ears?.stop() }   // never keep collecting question audio while the friend is speaking
            is SessionEffect.AskHarness -> when {
                phoneMode -> phoneAnswer(effect.text)
                !agentMode -> ask(effect.text)                                                 // on the agent connection the server has been answering since the turn ended
            }
            SessionEffect.StopSpeaking -> { turn?.stop(); chatJob?.cancel(); cloudJob?.cancel(); pending = null; socket?.playing(false); agent?.cancel(); agentAudio = false; agentReply = 0; app.agentVoice.stop() }
            SessionEffect.CloseSocket -> {
                forwarding = false; socketReady = false; socket?.close(); socket = null; agent?.close(); agent = null; agentMode = false; agentReply = 0; agentAudio = false
                synchronized(beforeReady) { beforeReady.reset() }
                callAudio.exit(); app.agentVoice.callMode = false
                if (phoneMode) {
                    phoneMode = false; cloudJob?.cancel(); pending = null
                    if (earsActive) { earsActive = false; ears?.stop() }
                }
                when {
                    app.settings.wakeOn && WakeModel.installed(filesDir) -> if (mic == null) scope.launch { delay(400); startMicrophone(wakeWord = true) }     // back to listening for the name (after the phone's recogniser let go)
                    mic != null -> stopMicrophone()                                                  // nobody asked to be listened for in the background: the microphone is off the moment the conversation is
                }
            }
            is SessionEffect.Say -> app.speaker.sayLocal(fixedLine(effect.line), Locale(if (app.settings.language == "hindi") "hi" else "en", "IN"))
        }
    }

    private fun fixedLine(f: Fixed): String = when (app.settings.language) {
        "english" -> when (f) { Fixed.Sorry -> "Sorry, that went wrong."; Fixed.ConnectionLost -> "I lost the connection."; Fixed.NoServer -> "I cannot reach the server." }
        "hindi" -> when (f) { Fixed.Sorry -> "माफ़ कीजिए, कुछ गड़बड़ हो गई।"; Fixed.ConnectionLost -> "कनेक्शन टूट गया।"; Fixed.NoServer -> "सर्वर नहीं मिल रहा।" }
        else -> when (f) { Fixed.Sorry -> "Sorry, something went wrong."; Fixed.ConnectionLost -> "Connection lost."; Fixed.NoServer -> "Can't reach the server." }
    }

    private fun sendUp(frame: ByteArray) {
        synchronized(beforeReady) {
            if (!socketReady) { if (beforeReady.size() < 16_000 * 2 * 10) beforeReady.write(frame); return }            // until the connection is open: ten seconds at most
        }
        uplink(frame)
    }

    private fun uplink(bytes: ByteArray) { if (agentMode) agent?.sendAudio(bytes) else socket?.sendAudio(bytes) }

    private fun stopMicrophone() {
        mic?.stop(); mic = null
        pump?.cancel(); pump = null
        goForeground(false, true)
    }

    /** The microphone closes, but the service may open it again later (a tap or the wake word). */
    private fun releaseMic() { mic?.stop(); mic = null }

    private fun openSocket() {
        // Conversation audio goes straight to the user's selected AI provider, never to the circle server.
        phoneMode = true; socketReady = true; earsFailures = 0
        AppLog.add("talk", if (app.settings.anyAiKey) "direct AI providers: Gemini → Groq → OpenRouter" else "local wake-word/phone recogniser; add an AI key for answers")
    }

    private fun openListen() {
        socketReady = false
        val s = ListenSocket(app.api, object : ListenEvents {
            override fun onReady() {
                synchronized(beforeReady) {                                              // what was said while the connection opened goes first, and from here on frames go straight up
                    if (beforeReady.size() > 0) { socket?.sendAudio(beforeReady.toByteArray()); beforeReady.reset() }
                    socketReady = true
                }
            }
            override fun onSpeechStart() = dispatch(SessionEvent.SpeechStarted(clock.nowMs()))
            override fun onTurn(id: Int, text: String, language: String?, locale: String?) {
                AppLog.add("ears", "heard: \"$text\"${language?.let { " ($it)" } ?: ""}")
                heardLocale = locale
                if (text.isNotBlank()) { legacyTurn = id; app.talk.heard(id, text) }
                dispatch(SessionEvent.Turn(text, clock.nowMs(), verifier.check(text)))
            }
            override fun onError(detail: String) = AppLog.add("ears", "error: $detail")
            override fun onClosed(failed: Boolean, reason: String) { if (failed) { AppLog.add("ears", "connection lost: $reason"); dispatch(SessionEvent.SocketLost) } }
        })
        socket = s
        s.connect(ListenConfig(lang = app.settings.language, cloud = app.settings.cloud))
    }

    private fun ask(text: String) {
        history += "user" to text
        while (history.size > 12) history.removeAt(0)
        val s = app.settings
        val said = StringBuilder()
        val t = app.speaker.begin()
        turn = t
        var started = false
        var failed = false
        chatJob?.cancel()
        chatJob = scope.launch {
            try {
                app.harness.chat(history.toList(), ChatPrefs(lang = s.language, cloud = s.cloud, online = s.online, vision = s.visionAllowed, place = s.shareCity, tzOffsetMin = TimeZone.getDefault().rawOffset / 60000),
                    Persona(s.companionName, s.story, s.myName), screen = ReelAccessibilityService.currentScreen(), source = "voice") { ev ->
                    when (ev) {
                        is ChatEvent.Sentence -> {
                            if (!started) { started = true; socket?.playing(true); dispatch(SessionEvent.ReplyStarted) }
                            said.append(ev.text).append(' ')
                            app.talk.said(legacyTurn, ev.text)
                            t.add(Line(ev.speakText, ev.voice, ev.lang))
                        }
                        is ChatEvent.Actions -> ev.actions.forEach(::act)
                        is ChatEvent.Failed -> { failed = true; AppLog.add("chat", "${ev.code}: ${ev.detail}") }
                        is ChatEvent.Done -> {
                            AppLog.add("chat", "${ev.kind} (${ev.label})")
                            sources(ev.raw.optJSONObject("research"))?.let { app.talk.looked(legacyTurn, it) }
                        }
                        else -> Unit
                    }
                }
                if (started) {
                    history += "assistant" to said.toString().trim()
                    t.end { socket?.playing(false); dispatch(SessionEvent.ReplyFinished(clock.nowMs())) }
                } else {
                    t.stop()
                    dispatch(if (failed) SessionEvent.ReplyFailed else SessionEvent.ReplyFinished(clock.nowMs()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                AppLog.add("chat", "failed: ${e.message}")
                t.stop()
                dispatch(SessionEvent.ReplyFailed)
            }
        }
    }


    // ── post-wake conversation through direct AI providers ──
    /** In a conversation on this phone the person is never asked to say the name in every sentence: the name, or the tap, already opened it. */
    private fun nameFor(text: String): NameHeard = if (verifier.check(text) == NameHeard.OnlyName) NameHeard.OnlyName else NameHeard.Yes

    private fun hearingLocale(): String = PhoneEars.languageFor(app.settings.language)

    /** After wake/tap: send the question audio to Gemini/Groq when configured, otherwise use Android speech recognition and send only its transcript. */
    private fun phoneListen(withLastSentence: Boolean) {
        if (app.settings.voiceAiKey) {
            turnGate.reset()
            if (withLastSentence && clock.nowMs() - lastWakeMs < 2_000) {
                val seg = gate.segment()
                if (seg.size > 16_000 * 2 * 16 / 10) { forwarding = false; cloudTurn(seg); return }     // "Bucky, aaj ka score kya hai" in one breath: the question is already here
            }
            if (mic == null) startMicrophone(wakeWord = false)
            if (withLastSentence) Earcon.play()                                                 // "I'm listening"
            forwarding = true
            return
        }
        if (!startPhoneRecognizer(if (withLastSentence) 250 else 100)) {
            app.talk.quiet(phoneTurnId, "This phone has no speech recognizer. Add a Gemini or Groq key in Settings so Bucky can understand speech.")
            dispatch(SessionEvent.Stop)
        }
    }

    /** The Android recognizer is a post-activation fallback only; it never handles ambient wake-word audio. */
    private fun startPhoneRecognizer(delayMs: Long): Boolean {
        val e = ears ?: PhoneEars(this, earsEvents).also { ears = it }
        if (!e.available()) return false
        earsFailures = 0
        earsActive = true
        forwarding = false
        releaseMic()                                                                            // the recognizer needs the microphone to itself
        scope.launch { delay(delayMs); if (earsActive && session.phase == Phase.Listening) e.listen(hearingLocale()) }
        return true
    }

    private val earsEvents = object : PhoneEars.Events {
        override fun onBegin() = dispatch(SessionEvent.SpeechStarted(clock.nowMs()))
        override fun onText(text: String) {
            earsFailures = 0
            val id = phoneTurnId++
            legacyTurn = id
            AppLog.add("ears", "heard (phone): \"$text\"")
            app.talk.heard(id, text)
            dispatch(SessionEvent.Turn(text, clock.nowMs(), nameFor(text)))
            if (session.phase == Phase.Listening && earsActive) ears?.listen(hearingLocale())      // only the name, or nothing to answer: listen on
        }
        override fun onNothing() { if (session.phase == Phase.Listening && earsActive) scope.launch { delay(150); if (session.phase == Phase.Listening && earsActive) ears?.listen(hearingLocale()) } }
        override fun onFailed(code: Int) {
            earsFailures++
            if (earsFailures >= 3 || session.phase != Phase.Listening) {
                if (earsFailures >= 3) app.talk.quiet(phoneTurnId, "The phone speech recognizer is not working (code $code). Check internet, speech services or your AI keys.")
                dispatch(SessionEvent.Stop)
            } else scope.launch { delay(600); if (session.phase == Phase.Listening && earsActive) ears?.listen(hearingLocale()) }
        }
    }

    /** What the person is saying, cut where they stop: each finished sentence goes to the smart brain. */
    private fun collectTurn(frame: ByteArray) {
        for (out in turnGate.feed(frame)) {
            when (out) {
                is SpeechGate.Out.Audio -> if (out.first) dispatch(SessionEvent.SpeechStarted(clock.nowMs()))
                SpeechGate.Out.Ended -> {
                    val seg = turnGate.segment()
                    if (seg.size >= 16_000 * 2 / 2) { forwarding = false; cloudTurn(seg) }       // half a second or more: words, not a click
                }
            }
        }
    }

    /** One voice turn goes through the direct provider chain; audio is not sent to the circle server. */
    private fun cloudTurn(pcm: ByteArray) {
        if (!app.settings.voiceAiKey) return
        val id = phoneTurnId++
        if (app.settings.thinkingSound) Earcon.play()
        app.talk.searching(false)
        cloudJob?.cancel()
        cloudJob = scope.launch {
            try {
                // LATENCY: stream the answer, speak sentence 1 the moment it exists. Only if streaming is
                // impossible (no Gemini, SSE blocked) does the older one-shot path run.
                val streamed = run {
                    val t = app.speaker.begin(); turn = t
                    val s = app.settings
                    val voice = when {
                        s.sarvamKey.isNotEmpty() -> "sarvam:${s.sarvamVoice}"
                        s.humanVoice && s.geminiKey.isNotEmpty() && com.bucky.companion.brain.Gemini.voiceAvailable() -> "gemini:${s.voiceName}"
                        else -> null
                    }
                    var spoke = false
                    val said = StringBuilder()
                    val text = try {
                        app.aiBackends.answerVoiceStream(app.smartSystem(), history.toList(), pcm) { sentence ->
                            spoke = true
                            said.append(sentence).append(" ")
                            t.add(Line(sentence, voice, if (TextLanguage.language(sentence) == "hindi") "hi-IN" else "en-IN"))
                        }
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                    if (!spoke || text.isNullOrBlank()) { t.stop(); null } else {
                        t.end { }
                        said.toString().trim()
                    }
                }
                val r = if (streamed != null) {
                    history += "user" to (app.talk.state.value.lines.lastOrNull { it.who == com.bucky.companion.talk.Who.You }?.text ?: "")
                    while (history.size > 12) history.removeAt(0)
                    history += "assistant" to streamed
                    while (history.size > 12) history.removeAt(0)
                    SmartReply(null, streamed)
                } else app.aiBackends.answerVoice(app.smartSystem(), history.toList(), pcm)
                val heard = r.heard?.trim().orEmpty()
                val alreadySpoken = streamed != null
                if (heard.isEmpty() && !alreadySpoken) {
                    AppLog.add("ears", "AI provider heard no words; trying Android speech recognition")
                    if (session.phase == Phase.Listening && startPhoneRecognizer(100)) {
                        app.talk.quiet(id, "The provider couldn't understand that. Trying phone speech recognition — please say it again.")
                    } else {
                        app.talk.quiet(id, "Couldn't understand the audio. Check your Gemini/Groq key, internet or provider limits.")
                        if (session.phase == Phase.Listening) dispatch(SessionEvent.Stop)
                    }
                    return@launch
                }
                if (heard.isNotEmpty()) AppLog.add("ears", "heard by direct AI provider: \"${heard.take(100)}\"")
                legacyTurn = id
                pending = heard to r
                app.talk.heard(id, heard)
                dispatch(SessionEvent.Turn(heard, clock.nowMs(), nameFor(heard)))
                if (session.phase == Phase.Listening) { pending = null; turnGate.reset(); forwarding = true }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.add("brain", "voice providers failed: ${e.message}")
                if (session.phase == Phase.Listening && startPhoneRecognizer(100)) {
                    app.talk.quiet(id, "The voice provider is unavailable right now. Please say it again; trying the phone recognizer.")
                } else {
                    app.talk.quiet(id, "Couldn't understand the audio. Check your Gemini/Groq key, internet or provider limits.")
                    if (session.phase == Phase.Listening) dispatch(SessionEvent.Stop)
                }
            }
        }
    }

    /** A typed or recogniser-transcribed voice turn uses Gemini → Groq → OpenRouter. */
    private fun phoneAnswer(text: String) {
        history += "user" to text
        while (history.size > 12) history.removeAt(0)
        val ready = pending?.takeIf { it.first == text }?.second
        pending = null
        val id = legacyTurn
        if (ready != null) { speakReply(ready, id); return }
        chatJob?.cancel()
        chatJob = scope.launch {
            try {
                if (!app.settings.anyAiKey) {
                    val line = "Add a Gemini, Groq or OpenRouter key in Settings so I can answer."
                    app.talk.quiet(id, line)
                    app.speaker.sayLocal(line, Locale("hi", "IN")) { dispatch(SessionEvent.ReplyFinished(clock.nowMs())) }
                    return@launch
                }
                speakReply(app.aiBackends.answer(app.smartSystem(), history.toList().dropLast(1), text), id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.add("brain", "provider chain failed: ${e.message}")
                val line = "The AI providers could not answer right now. Check internet, keys or free limits."
                app.talk.quiet(id, line)
                app.speaker.sayLocal(line, Locale("hi", "IN")) { dispatch(SessionEvent.ReplyFailed) }
            }
        }
    }

    /** The answer, sentence by sentence, in Gemini's natural voice (or the phone's), with the pages it looked at under it. */
    private fun speakReply(r: SmartReply, id: Int) {
        val reply = r.reply.ifBlank { "Hmm, I couldn't find an answer to that." }
        history += "assistant" to reply
        while (history.size > 12) history.removeAt(0)
        val s = app.settings
        val voice = when {
            s.sarvamKey.isNotEmpty() -> "sarvam:${s.sarvamVoice}"                              // Indian human voice
            s.humanVoice && s.geminiKey.isNotEmpty() && com.bucky.companion.brain.Gemini.voiceAvailable() -> "gemini:${s.voiceName}"
            else -> null                                                                        // the phone's own voice
        }
        val t = app.speaker.begin(); turn = t
        val split = Sentences()
        val sentences = (split.feed(reply + " ") + split.flush()).ifEmpty { listOf(reply) }
        sentences.forEach { app.talk.said(id, it) }
        // A cloud voice reads best (and costs fewest requests) in big pieces: the first sentence alone so it starts quickly, then all the rest in one go while the first is playing.
        val pieces = if (voice == null || sentences.size <= 1) sentences else listOf(sentences.first(), sentences.drop(1).joinToString(" "))
        for (piece in pieces) t.add(Line(piece, voice, if (TextLanguage.language(piece) == "hindi") "hi-IN" else "en-IN"))
        if (r.sources.isNotEmpty()) app.talk.looked(id, r.sources)
        dispatch(SessionEvent.ReplyStarted)
        t.end { dispatch(SessionEvent.ReplyFinished(clock.nowMs())) }
    }

    // ── the whole call on one connection ──
    private fun sources(research: JSONObject?): List<String>? = research?.optJSONArray("sources")?.let { a -> (0 until a.length()).map { a.getString(it) } }?.takeIf { it.isNotEmpty() }

    private fun chatSetup(): org.json.JSONObject {
        val s = app.settings
        val prefs = ChatPrefs(lang = s.language, cloud = s.cloud, online = s.online, vision = s.visionAllowed, place = s.shareCity, tzOffsetMin = TimeZone.getDefault().rawOffset / 60000)
        return jsonOf("name" to s.companionName, "about" to s.story.ifEmpty { null }, "user_name" to s.myName.ifEmpty { null }, "prefs" to prefs.toJson(), "max_tokens" to 160)
    }

    private fun openAgent() {
        socketReady = false
        agentReply = 0; agentAudio = false; agentSaid.setLength(0); turnInfo.clear(); lookedAt.clear()
        val s = app.settings
        val a = AgentSocket(app.api, object : AgentEvents {
            override fun onMessage(m: AgentMessage) = onAgent(m)
            override fun onAudio(pcm: ByteArray) { if (agentAudio) app.agentVoice.write(pcm) }
            override fun onClosed(failed: Boolean, reason: String) {
                if (failed) {
                    AppLog.add("agent", "connection lost: $reason")
                    if (!socketReady) { agentBroken = true; AppLog.add("agent", "the server did not take the call: the older way is used from now on") }
                    dispatch(SessionEvent.SocketLost)
                }
            }
        })
        agent = a
        if (duplex) { callAudio.enter(); app.agentVoice.callMode = true }
        a.connect(AgentConfig(lang = s.language, cloud = s.cloud, chat = chatSetup(), latinNames = verifier.latinNames, devanagariNames = verifier.devanagariNames, verified = session.verified, history = history.toList().takeLast(12)))
    }

    private fun onAgent(m: AgentMessage) {
        when (m) {
            is AgentMessage.Ready -> synchronized(beforeReady) {
                if (beforeReady.size() > 0) { agent?.sendAudio(beforeReady.toByteArray()); beforeReady.reset() }
                socketReady = true
            }
            AgentMessage.SpeechStart -> dispatch(SessionEvent.SpeechStarted(clock.nowMs()))
            is AgentMessage.Thinking -> if (app.settings.thinkingSound && m.speechMs >= 800) Earcon.play()                        // a sentence, not a cough
            is AgentMessage.Turn -> {
                AppLog.add("ears", "heard: \"${m.text}\"${m.language?.let { " ($it)" } ?: ""} in ${m.sttMs} ms${if (m.speculated) ", recognised while you paused" else ""}")
                heardLocale = m.locale
                turnInfo[m.turn] = m
                if (m.text.isNotBlank()) app.talk.heard(m.turn, m.text)
                if (m.answered) { agentReply = m.turn; agentAudio = false; agentSaid.setLength(0); history += "user" to m.text; while (history.size > 12) history.removeAt(0) }
                dispatch(SessionEvent.Turn(m.text, clock.nowMs(), verifier.check(m.text)))
            }
            is AgentMessage.End -> { AppLog.add("agent", "the server ended the call: ${m.reason}"); dispatch(SessionEvent.Stop) }
            is AgentMessage.Sentence -> { app.talk.said(m.turn, m.text); agentSaid.append(m.text).append(' ') }
            is AgentMessage.AudioStart -> {
                if (m.turn != agentReply) return
                agentAudio = true
                app.agentVoice.begin(m.rate)
                agent?.playing(true)
                dispatch(SessionEvent.ReplyStarted)
            }
            is AgentMessage.AudioEnd -> {
                if (m.turn != agentReply) return
                val turn = m.turn
                app.agentVoice.finish {
                    if (agentReply != turn) return@finish                                          // something newer took its place while it was playing out
                    agentReply = 0; agentAudio = false
                    agent?.playing(false)
                    if (agentSaid.isNotBlank()) { history += "assistant" to agentSaid.toString().trim(); while (history.size > 12) history.removeAt(0) }
                    dispatch(SessionEvent.ReplyFinished(clock.nowMs()))
                }
            }
            is AgentMessage.SayLocal -> { agentAudio = true; app.talk.said(m.turn, m.text); app.speaker.sayLocal(m.text, Locale.forLanguageTag(m.lang ?: "en-IN")) { if (agentReply == m.turn) { agentReply = 0; dispatch(SessionEvent.ReplyFinished(clock.nowMs())) } } }
            is AgentMessage.StopAudio -> { app.agentVoice.stop(); agentAudio = false }
            is AgentMessage.Event -> agentEvent(m.turn, m.event)
            is AgentMessage.Done -> {
                val info = turnInfo.remove(m.turn)
                if (m.timeline.total > 0) app.talk.latency(Latency(m.turn, m.timeline.endpoint, m.timeline.hearing, m.timeline.brain, m.timeline.voice, m.timeline.total, info?.engine ?: "", info?.speculated ?: false, m.turn in lookedAt))
                lookedAt.remove(m.turn)
                if (m.turn == agentReply && !agentAudio) { agentReply = 0; dispatch(SessionEvent.ReplyFinished(clock.nowMs())) }            // nothing was spoken (the friend stayed quiet): back to listening
            }
            is AgentMessage.Failure -> {
                AppLog.add("agent", "${m.code}: ${m.detail}")
                if (m.turn == agentReply && !agentAudio && m.code in setOf("stt_failed", "no_listening", "slow_down", "failed")) { agentReply = 0; dispatch(SessionEvent.ReplyFailed) }
            }
            AgentMessage.BargeIn -> if (duplex && (session.phase == Phase.Thinking || session.phase == Phase.Speaking)) {          // the person spoke over the friend: it stops at once and listens
                AppLog.add("agent", "you spoke over me: stopping")
                app.agentVoice.stop(); agentAudio = false; agentReply = 0; agent?.playing(false)
                dispatch(SessionEvent.BargeIn(clock.nowMs()))
            }
            AgentMessage.Discarded -> Unit
        }
    }

    private fun agentEvent(turn: Int, e: JSONObject) {
        when {
            e.has("actions") -> (0 until e.getJSONArray("actions").length()).mapNotNull { e.getJSONArray("actions").optJSONObject(it) }.forEach(::act)
            e.optString("status") == "searching" -> app.talk.searching(true)
            e.optBoolean("done") -> {
                AppLog.add("chat", "${e.optString("kind")} (${e.optString("label")})")
                sources(e.optJSONObject("research"))?.let { lookedAt += turn; app.talk.looked(turn, it) }
            }
        }
    }

    /** What the harness asked the phone to do. A call is never one of them: the friend does not phone anybody. */
    private fun act(a: JSONObject) {
        when (a.optString("type")) {
            "timer" -> TimerScheduler.schedule(this, a.optInt("seconds", 60).coerceIn(1, 24 * 3600), a.optString("label"))
            "set_language" -> app.settings.language = a.optString("value", "auto").takeIf { it in setOf("auto", "hinglish", "hindi", "english") } ?: app.settings.language
            "emergency" -> EmergencyService.start(this, Trigger.Harness)
            "look_at_screen" -> if (!ReelAccessibilityService.lookNow()) AppLog.add("reels", "asked to look, but the Reel reader is not running")
            else -> AppLog.add("chat", "ignored action ${a.optString("type")}")
        }
    }

    // ── what happens to the circle ──
    private fun startInbox() {
        if (app.settings.serverUrl.isEmpty()) return                                       // this phone only: there is no inbox to poll
        poller = scope.launch {
            try { app.syncAlerts() } catch (e: Exception) { AppLog.add("inbox", "first sync failed: ${e.message}") }
            InboxPoller(app.circle, app.settings, { app.handleInbox(it) }, { online -> AppLog.add("inbox", if (online) "online" else "offline") }, { AppLog.add("inbox", "signed out"); app.model.refresh() }).run()
        }
    }

    companion object {
        const val ACTION_STOP = "com.bucky.companion.LISTEN_STOP"
        const val ACTION_TAP = "com.bucky.companion.LISTEN_TAP"
        const val ACTION_HALT = "com.bucky.companion.LISTEN_HALT"
        const val EXTRA_WATCH_ONLY = "watch_only"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun kotlinx.coroutines.CoroutineDispatcher.limitedParallelismOne() = limitedParallelism(1)
