package com.bucky.companion.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bucky.companion.BuckyApp
import com.bucky.companion.android.Perms
import com.bucky.companion.service.ReelAudioService
import com.bucky.companion.talk.Sound
import com.bucky.companion.wake.WakeModel

/** Everything the settings screen shows, as plain values. */
data class SettingsUi(
    val name: String = "Bucky", val story: String = "", val language: String = "auto", val cloud: String = "off", val online: Boolean = true, val city: String = "",
    val wakeOn: Boolean = false, val modelInstalled: Boolean = true, val modelPercent: Float? = null, val modelMb: Int = 44, val sensitivity: Int = 1,
    val agentOn: Boolean = true, val agentAvailable: Boolean = true, val thinkingSound: Boolean = true, val listenAvailable: Boolean = true,
    val helpCalls: Boolean = false, val countdown: Int = 5,
    val reelsOn: Boolean = false, val readerOn: Boolean = false, val vision: Boolean = false, val visionAvailable: Boolean = false, val reelSound: Boolean = false, val soundState: Sound = Sound.Off,
    val checks: List<SetupItem> = emptyList(),
    val fcmKey: String = "", val fcmAppId: String = "", val fcmProject: String = "", val fcmSender: String = "", val pushAvailable: Boolean = false,
    val account: String = "", val signedIn: Boolean = true,
    val phoneOnly: Boolean = false,
    val smartKeySet: Boolean = false, val geminiKeySet: Boolean = false, val humanVoice: Boolean = true, val voiceName: String = "Kore", val talkOver: Boolean = true, val silentEmergency: Boolean = false,
)

class SettingsActions(
    val onName: (String) -> Unit = {}, val onStory: (String) -> Unit = {}, val onLanguage: (String) -> Unit = {}, val onCloud: (String) -> Unit = {}, val onOnline: (Boolean) -> Unit = {}, val onCity: (String) -> Unit = {},
    val onWake: (Boolean) -> Unit = {}, val onDownloadModel: () -> Unit = {}, val onSensitivity: (Int) -> Unit = {}, val onAgent: (Boolean) -> Unit = {}, val onThinkingSound: (Boolean) -> Unit = {},
    val onHelpCalls: (Boolean) -> Unit = {}, val onCountdown: (Int) -> Unit = {},
    val onReels: (Boolean) -> Unit = {}, val onOpenAccessibility: () -> Unit = {}, val onOpenAppInfo: () -> Unit = {}, val onVision: (Boolean) -> Unit = {}, val onReelSound: (Boolean) -> Unit = {},
    val onFix: (String) -> Unit = {}, val onSaveFirebase: (String, String, String, String) -> Unit = { _, _, _, _ -> }, val onSignOut: () -> Unit = {},
    val onPhoneOnly: (Boolean) -> Unit = {},
    val onKey: () -> Unit = {}, val onHumanVoice: (Boolean) -> Unit = {}, val onVoice: (String) -> Unit = {}, val onTalkOver: (Boolean) -> Unit = {}, val onSilent: (Boolean) -> Unit = {},
)

@Composable
fun SettingsContent(ui: SettingsUi, a: SettingsActions, modifier: Modifier = Modifier) {
    var name by remember(ui.name) { mutableStateOf(ui.name) }
    var story by remember(ui.story) { mutableStateOf(ui.story) }
    var city by remember(ui.city) { mutableStateOf(ui.city) }
    var key by remember(ui.fcmKey) { mutableStateOf(ui.fcmKey) }
    var appId by remember(ui.fcmAppId) { mutableStateOf(ui.fcmAppId) }
    var project by remember(ui.fcmProject) { mutableStateOf(ui.fcmProject) }
    var sender by remember(ui.fcmSender) { mutableStateOf(ui.fcmSender) }
    var confirmOut by remember { mutableStateOf(false) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = Ink.Ink)
            Note("Each switch says plainly what leaves the phone, and where it goes.")
        }

        Section("Your friend") {
            Field(name, { name = it }, "Its name (also the wake word)")
            GhostButton("Save the name", { a.onName(name) })
            Field(story, { story = it; a.onStory(it) }, "The story you share, in your own words", minLines = 2, singleLine = false)
            Text("Language", style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
            Choice(listOf("auto" to "Auto", "hinglish" to "Hinglish", "hindi" to "हिन्दी", "english" to "English"), ui.language, a.onLanguage)
        }

        Section("Talking") {
            SettingRow("Listen for “${ui.name}” in the background", "Works with the screen off and on the lock screen. The name is recognised on the phone: nothing is sent anywhere until it is heard.") { Toggle(ui.wakeOn, a.onWake) }
            if (!ui.modelInstalled) {
                val p = ui.modelPercent
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Ink.Ink, trackColor = Ink.Surface2)
                else PrimaryButton("Download the wake-word model · ${ui.modelMb} MB", a.onDownloadModel)
            }
            Text("How easily the name wakes it", style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
            Choice(listOf(0 to "Careful", 1 to "Normal", 2 to "Eager"), ui.sensitivity, a.onSensitivity)
            Note("If it misses you, choose Eager; if it wakes by itself, Careful. The log shows what it heard.")
            Rule()
            SettingRow("A soft tick when I have heard you", "So the wait for the answer never feels like nothing happened.") { Toggle(ui.thinkingSound, a.onThinkingSound) }
            SettingRow("Interrupt anytime", "Say the name or tap the button while Bucky is speaking to stop it.") { Toggle(ui.talkOver, a.onTalkOver) }
        }

        Section("AI providers") {
            Note(if (ui.smartKeySet) "Order: Gemini → Groq → OpenRouter/free. If a provider returns an error or quota limit, Bucky immediately tries the next saved key. Gemini can use Google Search; backups may not." else "Add at least one key plus internet for AI answers. Bucky tries saved keys in this order: Gemini → Groq → OpenRouter/free; a failed/limited provider falls through to the next. No 1.4 GB phone-chat model is downloaded.")
            PrimaryButton(if (ui.smartKeySet) "Manage AI keys" else "Add AI keys", a.onKey)
            SettingRow("Gemini natural voice", "If Gemini answers, use its selected voice; otherwise use the phone's installed voice.") { Toggle(ui.humanVoice, a.onHumanVoice, ui.geminiKeySet) }
            if (ui.geminiKeySet && ui.humanVoice) {
                Text("Gemini voice", style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
                Choice(listOf("Kore" to "Kore ♀", "Aoede" to "Aoede ♀", "Puck" to "Puck ♂", "Charon" to "Charon ♂"), ui.voiceName, a.onVoice)
            }
            Note("Background audio stays on-device for local wake-word detection. A spoken question is sent only after wake/tap; typed text is sent only when you submit it. If direct audio providers fail or are unavailable, Android speech recognition may process the activated question. API keys are not put in source code.")
        }

        Section("Phone-only mode") {
            Note("The 1.44 GB chat model is removed. The small wake-word model still listens on this phone; natural chat needs internet and at least one provider key. The server is for the emergency circle only.")
            SettingRow("Use this phone only (no server account)", "No circle or server account. Add a provider key for AI chat; SOS circle features need the Advanced server.") { Toggle(ui.phoneOnly, a.onPhoneOnly) }
        }

        Section("Live information") {
            SettingRow("Allow Gemini Google Search", "When Gemini is used, it may search for changing facts. Groq/OpenRouter backups may not search; they should say when a live fact cannot be checked.") { Toggle(ui.online, a.onOnline) }
            Field(city, { city = it; a.onCity(it) }, "Your city (optional context)")
        }

        Section("Instagram Reels") {
            Note("Removed. Reading Reels needed the Accessibility permission, which Google Play Protect blocks for sideloaded apps. Bucky no longer reads your screen, so installing works smoothly.")
        }

        Section("Emergency") {
            Text("Time to cancel before your circle is told", style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
            Choice(listOf(3 to "3 s", 5 to "5 s", 10 to "10 s"), ui.countdown, a.onCountdown)
            SettingRow("Silent emergency", "No siren on this phone (when noise could make things worse). Your circle is still alerted.") { Toggle(ui.silentEmergency, a.onSilent) }
            SettingRow("A cry for help, without the name", "“bachao” or “madad” starts the countdown. It can be fooled by other words, so it is off unless you want it.") { Toggle(ui.helpCalls, a.onHelpCalls) }
            Note("Holding SOS sounds a siren on this phone and, after the countdown, tells only the people in your circle: your location, a warning and the siren on their phones. Nothing calls 112 or the police.")
        }

        Section("What is set up") {
            ui.checks.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (c.ok) Glyph.Check else Glyph.Warning, if (c.ok) Ink.Ok else Ink.Warn, 20.dp)
                    Text(c.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (c.ok) Ink.Ink else Ink.Warn)
                    if (!c.ok) GhostButton("Allow", { a.onFix(c.label) })
                }
            }
            Note("Some phones (Xiaomi, Oppo, Vivo, Samsung) also keep their own “autostart” and “battery” lists: if Bucky stops listening after a while, allow it there too.")
        }

        Section("Push notifications (optional)", hint = "Without this, alerts from your circle reach the phone while Bucky is listening in the background. With it, they also wake a sleeping phone. It needs a free Firebase project of your own: paste its details here.") {
            Field(key, { key = it }, "API key"); Field(appId, { appId = it }, "App id (1:123…:android:…)"); Field(project, { project = it }, "Project id"); Field(sender, { sender = it }, "Sender id (optional)")
            GhostButton("Save and start push", { a.onSaveFirebase(key, appId, project, sender) })
            Note(if (ui.pushAvailable) "The server can send push messages." else "The server has no push set up: it only uses the inbox.")
        }

        Section("Account") {
            Note("Signed in as ${ui.account}")
            GhostButton("Sign out and delete my account", { confirmOut = true })
        }
    }
    if (confirmOut) AlertDialog(onDismissRequest = { confirmOut = false }, title = { Text("Delete your account?") },
        text = { Text("Your account, your circle and any alert of yours are deleted from the server. The people in your circle stop getting your alerts.") },
        confirmButton = { TextButton(onClick = { confirmOut = false; a.onSignOut() }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { confirmOut = false }) { Text("Keep it") } })
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, minLines: Int = 1, singleLine: Boolean = true) {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, minLines = minLines, singleLine = singleLine, shape = RoundedCornerShape(Radius.Md),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ink.Ink, unfocusedBorderColor = Ink.LineStrong, focusedLabelColor = Ink.Ink, unfocusedLabelColor = Ink.Muted, focusedTextColor = Ink.Ink, unfocusedTextColor = Ink.Ink))
}

@Composable
fun SettingsScreen(app: BuckyApp) {
    val s = app.settings
    val ctx = LocalContext.current
    val ui by app.model.ui.collectAsState()
    val talk by app.talk.state.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val askAll = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    @Suppress("UNUSED_EXPRESSION") tick

    var name by remember { mutableStateOf(s.companionName) }
    var language by remember { mutableStateOf(s.language) }
    var cloud by remember { mutableStateOf(s.cloud) }
    var online by remember { mutableStateOf(s.online) }
    var wake by remember { mutableStateOf(s.wakeOn) }
    var sensitivity by remember { mutableIntStateOf(s.wakeSensitivity) }
    var agent by remember { mutableStateOf(s.agentOn) }
    var tickSound by remember { mutableStateOf(s.thinkingSound) }
    var help by remember { mutableStateOf(s.helpCallsOn) }
    var seconds by remember { mutableIntStateOf(s.countdownSeconds) }
    var reels by remember { mutableStateOf(s.reelsOn) }
    var vision by remember { mutableStateOf(s.visionAllowed) }
    var reelSound by remember { mutableStateOf(s.reelSoundOn) }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val denied = r.resultCode != Activity.RESULT_OK || r.data == null
        ReelAudioService.granted(ctx, r.resultCode, r.data)
        if (denied) {
            reelSound = false
            s.reelSoundOn = false
            app.model.say("Audio capture was not allowed. Automatic Reel reactions still use visible text.")
        }
        tick++
    }
    var humanVoice by remember { mutableStateOf(s.humanVoice) }
    var voiceName by remember { mutableStateOf(s.voiceName) }
    var talkOver by remember { mutableStateOf(s.talkOver) }
    var silent by remember { mutableStateOf(s.silentEmergency) }
    var keyDialog by remember { mutableStateOf(false) }
    var accessibilityDisclosure by remember { mutableStateOf(false) }

    val checks = listOf(
        SetupItem("Microphone", Perms.microphone(ctx)), SetupItem("Location, for the emergency", Perms.fineLocation(ctx)), SetupItem("Notifications", Perms.notifications(ctx)),
        SetupItem("Alerts over the lock screen", Perms.fullScreen(ctx)), SetupItem("Alerts get past Do Not Disturb", Perms.overridesDoNotDisturb(ctx)), SetupItem("Not put to sleep by the battery saver", Perms.ignoringBatteryOptimisation(ctx)),
    )
    val actions = SettingsActions(
        onName = { name = it; app.model.setCompanionName(it) }, onStory = { s.story = it }, onLanguage = { language = it; s.language = it }, onCloud = { cloud = it; s.cloud = it }, onOnline = { online = it; s.online = it },
        onCity = { s.shareCity = it },
        onWake = { on ->
            if (on && !ui.modelInstalled) { app.model.say("First download the wake-word model."); return@SettingsActions }
            if (on && !Perms.microphone(ctx)) { askAll.launch(permissionList()); return@SettingsActions }
            wake = on; s.wakeOn = on
            if (on) app.startListening(ctx) else ctx.startService(Intent(ctx, com.bucky.companion.service.ListenService::class.java).setAction(com.bucky.companion.service.ListenService.ACTION_STOP))
        },
        onDownloadModel = { app.model.downloadModel() }, onSensitivity = { sensitivity = it; s.wakeSensitivity = it }, onAgent = { agent = it; s.agentOn = it }, onThinkingSound = { tickSound = it; s.thinkingSound = it },
        onHelpCalls = { help = it; s.helpCallsOn = it }, onCountdown = { seconds = it; s.countdownSeconds = it },
        onReels = { on ->
            reels = on; s.reelsOn = on
            if (!on && s.reelSoundOn) { reelSound = false; s.reelSoundOn = false; ReelAudioService.stop(ctx) }
            com.bucky.companion.service.ReelAccessibilityService.refreshReels()
        },
        onOpenAccessibility = { accessibilityDisclosure = true },
        onVision = { vision = it; s.visionAllowed = it },
        onReelSound = { on ->
            if (on && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) { app.model.say("Reel audio capture needs Android 10 or newer. Visible Reel text still works."); return@SettingsActions }
            if (on && !s.voiceAiKey) { app.model.say("Reel audio transcription needs a Gemini or Groq key. Without one, visible Reel text is still used."); return@SettingsActions }
            if (on && !Perms.microphone(ctx)) {
                app.model.say("Playback capture also needs Android's Microphone permission. Allow it, then turn this switch on again.")
                askAll.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                return@SettingsActions
            }
            reelSound = on; s.reelSoundOn = on
            if (on) ReelAudioService.askConsent(ctx, capture::launch) else ReelAudioService.stop(ctx)
        },
        onFix = { label ->
            when {
                label.startsWith("Microphone") || label.startsWith("Location") || label.startsWith("Notifications") -> askAll.launch(permissionList())
                label.startsWith("Alerts over") -> if (Build.VERSION.SDK_INT >= 34) ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                label.startsWith("Alerts get past") -> ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else -> try { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        },
        onSaveFirebase = app.model::saveFirebase, onSignOut = app.model::signOut,
        onPhoneOnly = { on -> s.phoneOnly = on; tick++ },
        onKey = { keyDialog = true }, onHumanVoice = { humanVoice = it; s.humanVoice = it }, onVoice = { voiceName = it; s.voiceName = it },
        onTalkOver = { talkOver = it; s.talkOver = it }, onSilent = { silent = it; s.silentEmergency = it },
    )
    SettingsContent(
        SettingsUi(name, s.story, language, cloud, online, s.shareCity, wake, ui.modelInstalled, ui.modelPercent, (WakeModel.BYTES / 1_000_000).toInt(), sensitivity, agent, ui.features.agent, tickSound, ui.features.listen || !ui.signedIn,
            help, seconds, reels, Perms.reelReaderOn(ctx), vision, ui.features.vision, reelSound, talk.reel?.sound ?: if (reelSound) Sound.Waiting else Sound.Off, checks, s.fcmApiKey, s.fcmAppId, s.fcmProjectId, s.fcmSenderId, ui.features.push,
            if (s.serverUrl.isEmpty()) "${s.myName} (@${s.handle}), this phone only" else "${s.myName} (@${s.handle}) on ${s.serverUrl}", ui.signedIn,
            phoneOnly = s.phoneOnly,
            smartKeySet = s.anyAiKey, geminiKeySet = s.smartBrain, humanVoice = humanVoice, voiceName = voiceName, talkOver = talkOver, silentEmergency = silent),
        actions,
    )
    if (keyDialog) AiKeysDialog(s.geminiKey, s.groqKey, s.openRouterKey, onSave = { g, q, o -> app.model.saveAiKeys(g, q, o); reelSound = s.reelSoundOn; keyDialog = false; tick++ }, onDismiss = { keyDialog = false })
    if (accessibilityDisclosure) AlertDialog(
        onDismissRequest = { accessibilityDisclosure = false },
        title = { Text("Before enabling Instagram access") },
        text = { Text("Bucky observes app-package changes so Reel reading only happens while Instagram is in front. When Instagram is in front and Reel reactions are on, Bucky reads visible accessibility text and view identifiers to detect Reels and make an on-device keyword guess from the caption/on-screen words. It does not analyze video frames or claim to understand the visuals; an on-screen label says where the text came from or when there is no readable text. This text, screenshots and video are not uploaded, and Bucky never taps, swipes, likes, comments, shares or types. Optional Reel audio is a separate switch: it requires Android's Microphone permission and a separate capture-consent prompt; while a recognized Reel is visible, it can send one short sample to your configured speech-to-text provider. You can turn Reel reactions off here and disable the service in Android Settings at any time. Continue only if you agree.") },
        confirmButton = { TextButton(onClick = { accessibilityDisclosure = false; ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("I understand — continue") } },
        dismissButton = { TextButton(onClick = { accessibilityDisclosure = false }) { Text("Cancel") } },
    )
}

fun permissionList(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()
