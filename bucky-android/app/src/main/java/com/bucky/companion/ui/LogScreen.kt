package com.bucky.companion.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bucky.companion.BuckyApp
import com.bucky.companion.data.AppLog
import com.bucky.companion.service.ReelAccessibilityService
import com.bucky.companion.talk.Latency
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/** What the log screen shows. */
data class LogUi(val recent: List<Latency> = emptyList(), val log: String = "", val position: String = "", val screenDump: String = "", val agent: Boolean = true)

class LogActions(
    val onSiren: () -> Unit = {}, val onVoice: () -> Unit = {}, val onServer: () -> Unit = {}, val onPosition: () -> Unit = {}, val onReadScreen: () -> Unit = {}, val onCopy: (String, String) -> Unit = { _, _ -> },
    val onClear: () -> Unit = {},
)

private val EndpointColor = Ink.Surface3
private val HearingColor = Color(0xFFE0A93B)
private val BrainColor = Ink.Glow
private val VoiceColor = Ink.Ink

/**
 * What the app is doing and why, with the buttons that check each part by itself. The first thing on it is how fast the friend answered: a bar for each of the last turns, split into the four
 * things a person waits for (the pause after the last word, the words being written down, the brain, the voice), so that a slow answer can be blamed on the right one.
 */
@Composable
fun LogContent(ui: LogUi, actions: LogActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("How it is going", style = MaterialTheme.typography.headlineMedium, color = Ink.Ink)
            Note("Everything stays on this phone, in memory. No audio is ever kept.")
        }
        Section("How fast it answers") { Speed(ui) }

        Section("Check each part") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("Siren · 3 s", actions.onSiren, Modifier.weight(1f))
                GhostButton("Voice", actions.onVoice, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("Server", actions.onServer, Modifier.weight(1f))
                GhostButton("Position", actions.onPosition, Modifier.weight(1f))
            }
            if (ui.position.isNotEmpty()) Note(ui.position)
        }

        Section("What the Reel reader sees", hint = "Reel reading is not available in this test build.") {
            PrimaryButton("Read the screen now", actions.onReadScreen)
            if (ui.screenDump.isNotEmpty()) {
                SelectionContainer { Text(ui.screenDump.take(1500), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Ink.Muted) }
                GhostButton("Copy the whole dump", { actions.onCopy("screen dump", ui.screenDump) })
            }
        }

        Section("Log") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("Copy", { actions.onCopy("log", ui.log) })
                GhostButton("Clear", actions.onClear)
            }
            SelectionContainer {
                Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(Radius.Sm)).background(Ink.Bg).verticalScroll(rememberScrollState(Int.MAX_VALUE)).padding(10.dp)) {
                    Text(ui.log.ifEmpty { "Nothing yet." }, fontFamily = Mono, fontSize = 10.sp, color = Ink.Muted)
                }
            }
        }
    }
}

@Composable
private fun Speed(ui: LogUi) {
    if (ui.recent.isEmpty()) {
        Note(if (ui.agent) "Nothing yet. Talk to the friend and each answer shows here: the time from your last word to its first sound, and where it went." else "The fast way (one connection to the server) is switched off in Settings, so there is nothing to measure here.")
        return
    }
    val totals = ui.recent.map { it.total }.sorted()
    val median = totals[totals.size / 2]
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("%.1f".format(median / 1000.0), style = MaterialTheme.typography.displaySmall.copy(fontFamily = Mono), color = Ink.Ink)
        Text("s to the first sound, typically", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, modifier = Modifier.padding(bottom = 6.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Legend(EndpointColor, "pause"); Legend(HearingColor, "words"); Legend(BrainColor, "brain"); Legend(VoiceColor, "voice")
    }
    val longest = max(1, ui.recent.maxOf { it.total })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ui.recent.takeLast(8).forEach { l ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("#${l.turn}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = Ink.Faint, modifier = Modifier.size(width = 26.dp, height = 14.dp))
                Row(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(l.total.toFloat() / longest).height(14.dp).clip(RoundedCornerShape(7.dp))) {
                        segment(l.endpoint, EndpointColor); segment(l.hearing, HearingColor); segment(l.brain, BrainColor); segment(l.voice, VoiceColor)
                    }
                }
                Text("%.2f s".format(l.total / 1000.0), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = Ink.Ink)
                if (l.looked) Pill("looked up")
            }
        }
    }
    Note("“words” is the wait for what you said to be written down: 0 when it was already done while you paused. The brain is the model or the lookup; the voice is making the first clip.")
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.segment(ms: Int, color: Color) {
    if (ms > 0) Box(Modifier.weight(ms.toFloat()).height(14.dp).background(color))
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.Muted)
    }
}


@Composable
fun LogScreen(app: BuckyApp) {
    val ctx = LocalContext.current
    val talk by app.talk.state.collectAsState()
    var log by remember { mutableStateOf(AppLog.text()) }
    var screen by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { log = AppLog.text(); delay(1000) } }
    fun copy(label: String, text: String) { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text)); app.model.say("Copied: $label") }
    LogContent(
        LogUi(talk.recent, log, place, screen, app.settings.agentOn),
        LogActions(
            onSiren = { app.checkSiren() },
            onVoice = { app.speaker.sayLocal(if (app.settings.language == "english") "Hello, I am ${app.settings.companionName}. Can you hear me?" else "Namaste, main ${app.settings.companionName} hoon. Meri awaaz aa rahi hai?", java.util.Locale(if (app.settings.language == "english") "en" else "hi", "IN")) },
            onServer = { app.model.checkServer(app.settings.serverUrl) },
            onPosition = {
                app.location.start { }
                scope.launch { delay(4000); val f = app.location.lastFix(); place = if (f == null) "No position yet: is Location on, and allowed?" else "Position ${"%.5f".format(f.lat)}, ${"%.5f".format(f.lon)}, accurate to about ${f.accuracyM?.toInt() ?: "?"} m" }
            },
            onReadScreen = { screen = ReelAccessibilityService.instance?.describeScreen() ?: "The Reel reader is not running. Turn it on in Accessibility settings." },
            onCopy = ::copy, onClear = { AppLog.clear(); log = "" },
        ),
    )
}
