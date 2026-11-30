package com.bucky.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.bucky.companion.BuckyApp

enum class Tab(val label: String, val glyph: Glyph) { Friend("Friend", Glyph.Friend), Circle("Circle", Glyph.People), Settings("Settings", Glyph.Gear), Log("Log", Glyph.Pulse) }

/** The bottom bar: four places, each a drawn icon and a word. */
@Composable
fun BottomNav(tab: Tab, onTab: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(Ink.White).border(BorderStroke(1.dp, Ink.Line)).padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        Tab.values().forEach { t ->
            val on = t == tab
            Column(Modifier.weight(1f).clip(RoundedCornerShape(Radius.Md)).clickable { onTab(t) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Ink.Surface2 else Ink.White).padding(horizontal = 18.dp, vertical = 5.dp)) { Icon(t.glyph, if (on) Ink.Ink else Ink.Faint, 24.dp) }
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = if (on) Ink.Ink else Ink.Faint)
            }
        }
    }
}

/** A message from the app, in a card at the top: what just happened or what to do. */
@Composable
fun Banner(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(Ink.Ink).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Ink.Bg)
        Text("OK", style = MaterialTheme.typography.labelLarge, color = Ink.Bg, modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp))
    }
}

@Composable
fun Root(app: BuckyApp) {
    val ui by app.model.ui.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.Friend) }
    LaunchedEffect(Unit) { app.model.refresh() }
    Column(Modifier.fillMaxSize().background(Ink.Bg)) {
        ui.busy?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = Ink.Muted); LinearProgressIndicator(Modifier.fillMaxWidth(), color = Ink.Ink, trackColor = Ink.Surface2) }
        ui.message?.let { Banner(it, { app.model.say(null) }, Modifier.padding(12.dp)) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !ui.signedIn -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { SignInScreen(app) }
                tab == Tab.Friend -> HomeScreen(app) { tab = Tab.Settings }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
                    when (tab) {
                        Tab.Circle -> CircleScreen(app)
                        Tab.Settings -> SettingsScreen(app)
                        else -> LogScreen(app)
                    }
                }
            }
        }
        if (ui.signedIn) BottomNav(tab, { tab = it })
    }
}

/** What the sign-in screen asks and offers. */
data class SignInUi(val url: String = "", val name: String = "", val handle: String = "", val code: String = "", val busy: Boolean = false, val reachable: Boolean? = null)

class SignInActions(val onCheck: (String) -> Unit = {}, val onSignUp: (String, String, String, String) -> Unit = { _, _, _, _ -> }, val onPhoneOnly: () -> Unit = {},
                    val onStart: (String, String) -> Unit = { _, _ -> })

@Composable
fun SignInContent(ui: SignInUi, a: SignInActions, modifier: Modifier = Modifier) {
    var url by remember(ui.url) { mutableStateOf(ui.url) }
    var name by remember(ui.name) { mutableStateOf(ui.name) }
    var handle by remember(ui.handle) { mutableStateOf(ui.handle) }
    var code by remember(ui.code) { mutableStateOf(ui.code) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val handleOk = Regex("^[a-z][a-z0-9_.]{2,19}$").matches(handle)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Orb(com.bucky.companion.voice.Phase.Idle, size = 72.dp, at = 0.25f)
            Column {
                Text("Meet Bucky", style = MaterialTheme.typography.headlineMedium, color = Ink.Ink)
                Note("Your AI companion: talk or type. AI chat needs internet and a provider key; wake-word detection runs fully on your phone.")
            }
        }
        Section("Get started", hint = "Pick a name and a unique username, like on Instagram. Friends can find you by your username.") {
            Field(name, { name = it.take(40) }, "Tumhara naam")
            Field(handle, { handle = it.lowercase().replace(" ", "").removePrefix("@").take(20) }, "Username (jaise asha_99)")
            if (handle.isNotEmpty() && !handleOk) Pill("3 se 20: chhote letters, numbers, _ aur . (pehla letter a-z)", tone = PillTone.Warn)
            PrimaryButton("Let's go", { a.onStart(name, handle) }, enabled = name.isNotBlank() && handleOk && !ui.busy)
        }
        GhostButton(if (advanced) "Hide advanced" else "Advanced: custom server", { advanced = !advanced })
        if (advanced) {
            Section("Custom Bucky server", hint = "Only needed if you run your own Circle server (docs/real-build.md). Not required for talking to Bucky.") {
                Field(url, { url = it }, "Server address (https://…)")
                GhostButton("Check server", { a.onCheck(url) }, enabled = url.length > 8)
                if (url.startsWith("http://") && !isPrivateAddress(url)) Pill("Not https:// and not a local network: traffic can be read in transit", tone = PillTone.Warn)
                ui.reachable?.let { Pill(if (it) "Server reachable" else "Server not reachable", tone = if (it) PillTone.Good else PillTone.Bad) }
                Field(code, { code = it }, "Signup code (agar server maange)")
                PrimaryButton("Server pe sign up", { a.onSignUp(url, name, handle, code) }, enabled = url.length > 8 && name.isNotBlank() && handleOk && !ui.busy)
            }
        }
    }
}

@Composable
fun SignInScreen(app: BuckyApp) {
    val ui by app.model.ui.collectAsState()
    SignInContent(SignInUi(app.settings.serverUrl, app.settings.myName, app.settings.handle, "", ui.busy != null, ui.reachable),
        SignInActions(app.model::checkServer, app.model::signIn, app.model::usePhoneOnly, app.model::startHere))
}

/** 192.168.x.x, 10.x.x.x, 172.16-31.x.x, localhost: a home network, where http is a reasonable thing to use. */
fun isPrivateAddress(url: String): Boolean {
    val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
    if (host == "localhost" || host.endsWith(".local")) return true
    val p = host.split('.').mapNotNull { it.toIntOrNull() }
    if (p.size != 4) return false
    return p[0] == 10 || (p[0] == 172 && p[1] in 16..31) || (p[0] == 192 && p[1] == 168) || p[0] == 127
}
