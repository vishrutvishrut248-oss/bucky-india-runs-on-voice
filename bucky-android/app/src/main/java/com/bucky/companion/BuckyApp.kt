package com.bucky.companion

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.bucky.companion.alerts.AlertBoard
import com.bucky.companion.alerts.Incoming
import com.bucky.companion.alerts.IncomingParser
import com.bucky.companion.alerts.SeenStore
import com.bucky.companion.android.AgentVoice
import com.bucky.companion.android.Notifications
import com.bucky.companion.android.PhoneBattery
import com.bucky.companion.android.PhoneHaptics
import com.bucky.companion.android.PhoneLocation
import com.bucky.companion.android.PrefsStore
import com.bucky.companion.android.SirenPlayer
import com.bucky.companion.android.Speaker
import com.bucky.companion.brain.AiBackends
import com.bucky.companion.core.Clock
import com.bucky.companion.data.AppLog
import com.bucky.companion.data.KeyValueStore
import com.bucky.companion.data.Settings
import com.bucky.companion.emergency.AlertPort
import com.bucky.companion.emergency.EmergencyController
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.EmergencyUi
import com.bucky.companion.emergency.Line
import com.bucky.companion.net.AlertStarted
import com.bucky.companion.net.ApiClient
import com.bucky.companion.net.CircleApi
import com.bucky.companion.net.Fix
import com.bucky.companion.net.HarnessApi
import com.bucky.companion.net.InboxEvent
import com.bucky.companion.push.FirebaseSetup
import com.bucky.companion.reel.ReelSound
import com.bucky.companion.reel.ReelReaction
import com.bucky.companion.service.AlertService
import com.bucky.companion.service.ListenService
import com.bucky.companion.talk.Talk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The one place the parts are put together, for the whole life of the process: the login, the servers' APIs, the siren, the voice, the emergency, and what is going on in the circle. Services,
 * screens, the push receiver and the accessibility service all reach the same objects from here, so that "an emergency is running" means the same thing to all of them.
 */
class BuckyApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var settings: Settings
    /** True while the Accessibility service sees Instagram's package in front; used only to clear Reels state on app changes. */
    val instagramForeground = MutableStateFlow(false)
    /** True only after the Instagram-only tree matches the local Reel detector. Reel reading is gated on this. */
    val recognizedReelVisible = MutableStateFlow(false)
    val reelReaction = MutableStateFlow<ReelReaction?>(null)
    val aiBackends: AiBackends by lazy { AiBackends(settings) }
    lateinit var api: ApiClient
    lateinit var circle: CircleApi
    lateinit var harness: HarnessApi
    lateinit var siren: SirenPlayer
    lateinit var alertSiren: SirenPlayer
    lateinit var speaker: Speaker
    lateinit var agentVoice: AgentVoice
    lateinit var reelSound: ReelSound
    lateinit var location: PhoneLocation
    lateinit var emergency: EmergencyController
    lateinit var model: AppModel
    val board = AlertBoard()
    /** What the home screen shows of the conversation: written by the listening service, read by the screen. */
    val talk = Talk()
    /** Emergencies of others whose siren the person has stopped on this phone (until the app is killed): they are not sounded again just because the inbox is read again. */
    val silenced: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
    lateinit var incoming: IncomingParser

    private val _line = MutableStateFlow<Line?>(null)
    /** The last thing the emergency told the person (a key; the screen chooses the words). */
    val emergencyLine: StateFlow<Line?> get() = _line

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = Settings(PrefsStore(this))
        api = ApiClient(settings.serverUrl, settings.token)
        circle = CircleApi(api)
        harness = HarnessApi(api)
        incoming = IncomingParser(PersistentSeen(PrefsStore(this)))
        siren = SirenPlayer(this)
        alertSiren = SirenPlayer(this)                // the siren of somebody else's emergency is its own: stopping mine must not silence theirs
        location = PhoneLocation(this)
        speaker = Speaker(this, scope, { if (settings.signedIn && settings.serverUrl.isNotEmpty()) harness else null }, { gemini() })
        agentVoice = AgentVoice(this)
        reelSound = ReelSound(scope, talk, { pcm, lang, _ ->
            val transcript = aiBackends.transcribeReel(pcm)
            transcript?.takeIf { it.isNotBlank() }?.let { com.bucky.companion.net.Heard("speech", it, lang, pcm.size / 32_000.0) }
        }, { settings.language to settings.cloud }, { settings.reelSoundOn })
        Notifications.createChannels(this)
        emergency = EmergencyController(
            scope = scope, clock = Clock.System, siren = siren, haptics = PhoneHaptics(this), location = location,
            alerts = object : AlertPort {
                override suspend fun start(clientId: String, kind: String, fix: Fix?, battery: Int?, message: String): AlertStarted = circle.startAlert(clientId, kind, fix, battery, message)
                override suspend fun location(alertId: String, fix: Fix, battery: Int?) = circle.sendLocation(alertId, fix, battery)
                override suspend fun resolve(alertId: String, status: String) = circle.resolve(alertId, status)
                override fun hasServer(): Boolean = settings.serverUrl.isNotEmpty() && settings.token.isNotEmpty()
            },
            battery = PhoneBattery(this), store = settings,
            ui = object : EmergencyUi {
                override fun changed(state: EmergencyState) { AppLog.add("emergency", state::class.simpleName ?: "?") }
                override fun say(line: Line) { _line.value = line; AppLog.add("emergency", "line: $line") }
            },
        )
        model = AppModel(this)
        FirebaseSetup.init(this)
        if (settings.signedIn) scope.launch {
            emergency.restore()
            kotlinx.coroutines.delay(800)
            if (emergency.running) com.bucky.companion.service.EmergencyService.resume(this@BuckyApp)          // an emergency that was going on when the process died: its notification, and the siren it restarted
        }
    }

    /** Direct Gemini client for features such as its optional natural voice; normal chat uses [aiBackends] for fallback routing. */
    fun gemini(): com.bucky.companion.brain.Gemini? = settings.geminiKey.takeIf { it.isNotEmpty() }?.let { com.bucky.companion.brain.Gemini(it, settings.geminiModel) }

    /** The persona and moment shared with the selected direct AI provider. */
    fun smartSystem(): String {
        val now = java.text.SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", java.util.Locale.ENGLISH).format(java.util.Date()) + " (" + java.util.TimeZone.getDefault().id + ")"
        return com.bucky.companion.brain.SmartPrompt.system(settings.companionName, settings.story, settings.myName, settings.language, now, settings.shareCity)
    }

    /** After the login or the server address changed. */
    fun reconfigure() {
        api.baseUrl = settings.serverUrl
        api.token = settings.token
    }

    /** News for this person, from the push or from the inbox: one door, so that the two can never disagree about what to do. */
    fun handleIncoming(change: Incoming) {
        AppLog.add("incoming", change::class.simpleName ?: "?")
        board.apply(change)
        when (change) {
            is Incoming.Started -> AlertService.show(this, change)
            is Incoming.Resolved -> AlertService.resolved(this, change)
            is Incoming.Acked -> emergency.acked(change.by.name, change.ack)
            is Incoming.Request -> { AlertService.circleRequest(this, change); model.refreshCircle() }
            is Incoming.Accepted, is Incoming.Removed -> model.refreshCircle()
            is Incoming.Location -> Unit
        }
    }

    fun handleInbox(e: InboxEvent) {
        incoming.parse(e.id, e.type, e.data)?.let(::handleIncoming)
    }

    /** What is going on right now, asked of the server when the app starts: an alert that began while the phone was off must not be missed. */
    suspend fun syncAlerts() {
        val state = circle.state()
        if (settings.cursor == 0L) settings.cursor = state.cursor
        board.replace(state.alerts.incoming)
        for (a in state.alerts.incoming) {
            val started = Incoming.Started(a.id, a.kind, a.sender, a.message, a.startedAt, a.location, a.battery)
            if (incoming.markStarted(a.id)) handleIncoming(started) else AlertService.ensure(this, a)       // already announced once, but the siren may have died with the process
        }
    }

    /** The phone's push address, to the server (only if push is set up). */
    fun registerPushToken(token: String) {
        scope.launch { try { if (settings.signedIn) circle.setPush(token) } catch (e: Exception) { AppLog.add("push", "token not sent: ${e.message}") } }
    }

    /** Three seconds of the siren, so that the person knows it works and how loud it is. */
    fun checkSiren() {
        siren.start()
        scope.launch { kotlinx.coroutines.delay(3_000); if (!emergency.running) siren.stop() }
    }

    fun startListening(context: Context = this) {
        ContextCompat.startForegroundService(context, Intent(context, ListenService::class.java))
    }

    /** Keeps the service that waits for alerts running (and listening, if the wake word is on). Called whenever the app is in front: that is when Android lets a microphone service start. */
    fun ensureService(context: Context) {
        if (!settings.signedIn) return
        try {
            ContextCompat.startForegroundService(context, Intent(context, ListenService::class.java).putExtra(ListenService.EXTRA_WATCH_ONLY, !settings.wakeOn))
        } catch (e: Exception) {
            AppLog.add("listen", "service not started: ${e.message}")
        }
    }

    companion object {
        lateinit var instance: BuckyApp
            private set
    }
}

/** What has been handled, kept across restarts: a push that arrives again after the process was killed must not sound the siren a second time. */
class PersistentSeen(private val kv: KeyValueStore, private val limit: Int = 100) : SeenStore {
    @Synchronized override fun firstTime(key: String): Boolean {
        val keys = (kv.getString("seen") ?: "").split(',').filter { it.isNotEmpty() }.toMutableList()
        if (key in keys) return false
        keys.add(key)
        while (keys.size > limit) keys.removeAt(0)
        kv.putString("seen", keys.joinToString(","))
        return true
    }
}
