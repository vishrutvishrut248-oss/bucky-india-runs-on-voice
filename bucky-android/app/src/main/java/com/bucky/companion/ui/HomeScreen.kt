package com.bucky.companion.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bucky.companion.BuckyApp
import com.bucky.companion.android.Perms
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.Trigger
import com.bucky.companion.service.EmergencyService
import com.bucky.companion.service.ListenService
import android.net.Uri
import android.provider.Settings as AndroidSettings
import com.bucky.companion.data.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bucky.companion.wake.WakeModel

fun languageLabel(code: String) = when (code) { "hinglish" -> "Hinglish"; "hindi" -> "हिन्दी"; "english" -> "English"; else -> "Auto" }

/** The home screen of the real app: the conversation with the friend, drawn by [FriendContent] from what the listening service writes into `app.talk`. */
@Composable
fun HomeScreen(app: BuckyApp, onOpenSettings: () -> Unit = {}) {
    val ctx = LocalContext.current
    val talk by app.talk.state.collectAsState()
    val emergency by app.emergency.state.collectAsState()
    var tick by remember { mutableIntStateOf(0) }                         // a permission the person just gave: asked about again when the answer comes back
    val askAll = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    @Suppress("UNUSED_EXPRESSION") tick
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val s = app.settings
    val ui by app.model.ui.collectAsState()
    val life = LocalLifecycleOwner.current
    DisposableEffect(life) {                                                 // back from Android's settings (battery, permissions): the checklist is looked at again
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { tick++; app.ensureService(ctx) } }
        life.lifecycle.addObserver(o); onDispose { life.lifecycle.removeObserver(o) }
    }
    var keyDialog by remember { mutableStateOf(false) }
    val steps = listOf(
        Step("Microphone & notifications", "So I can hear you and keep running in the background.", Perms.microphone(ctx) && Perms.notifications(ctx)) { askAll.launch(permissionList()) },
        Step("Keep running in background", "Stop battery saver from putting Bucky to sleep.", Perms.ignoringBatteryOptimisation(ctx)) {
            try { ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (e: Exception) { ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
        Step("Say \"${s.companionName}\" to wake", if (ui.modelPercent != null) "Downloading…" else "Works on the lock screen too. One-time 44 MB download; detection stays on your phone.", ui.modelInstalled && s.wakeOn, ui.modelPercent) {
            when {
                !Perms.microphone(ctx) -> askAll.launch(permissionList())
                !ui.modelInstalled -> app.model.downloadModel()
                else -> { s.wakeOn = true; app.startListening(ctx); tick++ }
            }
        },
        Step("AI keys", "Gemini primary → Groq backup → OpenRouter/free. No 1.4 GB phone brain download.", s.anyAiKey) { keyDialog = true },
    )
    val missing = steps.filter { !it.ok }

    Column(Modifier.fillMaxSize()) {
        if (missing.isNotEmpty()) SetupCard(missing, steps.size)
        FriendContent(
            FriendUi(name = s.companionName, talk = talk, wakeOn = s.wakeOn, language = languageLabel(s.language), online = s.online, reelsOn = false, setup = emptyList(), emergencyOn = emergency !is EmergencyState.Idle),
            FriendActions(
                onTalk = { if (!Perms.microphone(ctx)) askAll.launch(permissionList()) else androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, ListenService::class.java).setAction(ListenService.ACTION_TAP)) },
                onStop = { ctx.startService(Intent(ctx, ListenService::class.java).setAction(ListenService.ACTION_HALT)) },
                onSos = { EmergencyService.start(ctx, Trigger.Button); ctx.startActivity(Intent(ctx, EmergencyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                onOpenEmergency = { ctx.startActivity(Intent(ctx, EmergencyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                onFixSetup = { onOpenSettings() },
                onType = { typing = true },
                onExample = { app.model.say("Bolke dekho: “$it”") },
            ),
            Modifier.weight(1f),
        )
    }
    if (keyDialog) AiKeysDialog(onSave = { app.model.saveAiKeys(); keyDialog = false }, onDismiss = { keyDialog = false })
    if (typing) AlertDialog(
        onDismissRequest = { typing = false }, title = { Text("Message Bucky") },
        text = { OutlinedTextField(value = typed, onValueChange = { typed = it.take(2000) }, label = { Text("What is on your mind?") }, minLines = 2) },
        confirmButton = { TextButton(onClick = { app.model.sendText(typed); typed = ""; typing = false }, enabled = typed.isNotBlank()) { Text("Send") } },
        dismissButton = { TextButton(onClick = { typing = false }) { Text("Cancel") } },
    )
}


/** One step of getting Bucky ready, with the one button that does it. */
class Step(val title: String, val sub: String, val ok: Boolean, val percent: Float? = null, val fix: () -> Unit)

@Composable
fun SetupCard(missing: List<Step>, total: Int) {
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(Radius.Md)).background(Ink.Surface2).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Setup: ${total - missing.size}/$total complete", style = MaterialTheme.typography.titleMedium, color = Ink.Ink)
        missing.forEach { st ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(st.title, style = MaterialTheme.typography.labelLarge, color = Ink.Ink)
                    Text(st.sub, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
                    st.percent?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = Ink.Ink, trackColor = Ink.Line) }
                }
                if (st.percent == null) GhostButton("Karo", st.fix)
            }
        }
    }
}

/** User-owned API keys: never pasted into chat or hard-coded into the APK. */
@Composable
internal fun AiKeysDialog(onSave: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val settings = (ctx.applicationContext as com.bucky.companion.BuckyApp).settings
    var sarvamVoice by remember { mutableStateOf(settings.sarvamVoice) }
    // NO KEY IS EVER SHOWN HERE. All five providers ship inside the app; there is nothing to type.
    // Only a person who brings their OWN key replaces one (the field starts empty; blank = keep the built-in).
    var gemini by remember { mutableStateOf("") }
    var groq by remember { mutableStateOf("") }
    var openRouter by remember { mutableStateOf("") }
    var nvidia by remember { mutableStateOf("") }
    var mistral by remember { mutableStateOf("") }
    var sarvam by remember { mutableStateOf("") }
    val hide = PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI provider keys") },
        text = {
            Column(
                Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Sab keys pehle se app ke andar lagi hain — Gemini, Groq, NVIDIA, Mistral, OpenRouter. Kuch type nahi karna, kuch dikhta bhi nahi. Sirf tab bharo jab tum apni khud ki key lagana chaaho (blank chhodne se built-in key hi chalti rahegi).", style = MaterialTheme.typography.bodySmall)
                Text("Order: Gemini → Groq → NVIDIA → Mistral → OpenRouter/free — quota khatam hote hi app khud agla utha leti hai.", style = MaterialTheme.typography.bodySmall)
                if (localKeyPresent(settings)) {
                    Text("Tumhari apni key lagi hui hai. Neeche nayi daalne par wahi chalegi.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = gemini, onValueChange = { gemini = it }, label = { Text("Apni Gemini key (optional)") }, singleLine = true, visualTransformation = hide)
                OutlinedTextField(value = groq, onValueChange = { groq = it }, label = { Text("Apni Groq key (optional)") }, singleLine = true, visualTransformation = hide)
                OutlinedTextField(value = nvidia, onValueChange = { nvidia = it }, label = { Text("Apni NVIDIA key (optional)") }, singleLine = true, visualTransformation = hide)
                OutlinedTextField(value = mistral, onValueChange = { mistral = it }, label = { Text("Apni Mistral key (optional)") }, singleLine = true, visualTransformation = hide)
                OutlinedTextField(value = openRouter, onValueChange = { openRouter = it }, label = { Text("Apni OpenRouter key (optional)") }, singleLine = true, visualTransformation = hide)
                Text("Voice", style = MaterialTheme.typography.titleSmall)
                Text("Gemini 3.8 voice free hai. Limit khatam ho to phone ki HD voice chalti hai — baat band nahi hoti.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    try { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (e: Exception) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Install HD phone voices") }
                Text("Optional: Sarvam AI (Indian voice)", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(value = sarvam, onValueChange = { sarvam = it }, label = { Text("Apni Sarvam key (optional)") }, singleLine = true, visualTransformation = hide)
                com.bucky.companion.brain.SarvamVoice.VOICES.forEach { (id, label) ->
                    TextButton(onClick = { sarvamVoice = id }) { Text(if (sarvamVoice == id) "✓ $label" else label) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // blank = built-in key stays, so nothing is ever wiped by accident
                if (gemini.isNotBlank()) settings.geminiKey = gemini.trim()
                if (groq.isNotBlank()) settings.groqKey = groq.trim()
                if (nvidia.isNotBlank()) settings.nvidiaKey = nvidia.trim()
                if (mistral.isNotBlank()) settings.mistralKey = mistral.trim()
                if (openRouter.isNotBlank()) settings.openRouterKey = openRouter.trim()
                if (sarvam.isNotBlank()) settings.sarvamKey = sarvam.trim()
                settings.sarvamVoice = sarvamVoice
                onSave()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** True only when the phone holds a key the owner typed (not the built-in one). */
private fun localKeyPresent(s: com.bucky.companion.data.Settings): Boolean =
    s.ringOf("gemini").size > 1 || s.ringOf("groq").size > 1 || s.ringOf("nvidia").size > 1 ||
        s.ringOf("mistral").size > 1 || s.ringOf("openrouter").size > 1
