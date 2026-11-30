package com.bucky.companion.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bucky.companion.BuckyApp
import com.bucky.companion.net.CircleView
import com.bucky.companion.net.Member

/** What the circle screen shows and what it can ask for. */
data class CircleUi(
    val circle: CircleView = CircleView.Empty,
    val busy: Boolean = false,
    val signedIn: Boolean = true,
    val myHandle: String = "",
)

class CircleActions(
    val onAdd: (String) -> Unit = {}, val onRespond: (Long, String) -> Unit = { _, _ -> }, val onCancel: (Long) -> Unit = {}, val onRemove: (String) -> Unit = {}, val onLeave: (String) -> Unit = {},
    val onTest: () -> Unit = {},
    val onSearch: suspend (String) -> List<com.bucky.companion.net.Person> = { emptyList() },
)

private val BUCKY_HANDLE_PATTERN = Regex("^[a-z][a-z0-9_.]{2,19}$")

private fun normalizeBuckyHandle(input: String): String = input.trim().removePrefix("@").lowercase()
    .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '.' }.take(20)

/** The people who get your emergency alerts, and the people whose alerts you get. Requests work like follow requests: both sides choose, independently. */
@Composable
fun CircleContent(ui: CircleUi, actions: CircleActions, modifier: Modifier = Modifier) {
    val c = ui.circle
    val context = LocalContext.current
    var handle by remember { mutableStateOf("") }
    val validHandle = BUCKY_HANDLE_PATTERN.matches(handle)
    var results by remember { mutableStateOf<List<com.bucky.companion.net.Person>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(handle) {                                                    // search as you type, like Instagram (a short pause first, so not every letter is a request)
        if (handle.length < 3) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(350)
        searching = true
        results = try { actions.onSearch(handle) } catch (e: Exception) { emptyList() }
        searching = false
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Your circle", style = MaterialTheme.typography.headlineMedium, color = Ink.Ink)
            Note("The people who are told if you are in danger, and the people whose emergency alerts you can receive. Only people you accept; no police, 112 or strangers.")
        }

        if (ui.myHandle.isNotBlank()) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(Ink.Surface).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Your Bucky ID", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
                Text("@${ui.myHandle}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = Mono), color = Ink.Ink)
            }
            GhostButton("Copy ID", {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Bucky ID", "@${ui.myHandle}"))
                Toast.makeText(context, "Bucky ID copied", Toast.LENGTH_SHORT).show()
            })
        }

        Section("Find someone by Bucky ID") {
            OutlinedTextField(
                value = handle,
                onValueChange = { handle = normalizeBuckyHandle(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Their Bucky ID") },
                prefix = { Text("@") },
                singleLine = true,
                shape = RoundedCornerShape(Radius.Md),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ink.Ink, unfocusedBorderColor = Ink.LineStrong, focusedLabelColor = Ink.Ink),
            )
            if (searching) Note("Searching…")
            results.forEach { p ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(Ink.Bg).border(BorderStroke(1.dp, Ink.Line), RoundedCornerShape(Radius.Md)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(p.name, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall, color = Ink.Ink)
                        Text("@${p.handle}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = Ink.Muted)
                    }
                    PrimaryButton("Add", { actions.onAdd(p.handle); handle = ""; results = emptyList() }, enabled = !ui.busy)
                }
            }
            if (!searching && handle.length >= 3 && results.isEmpty()) Note("No users found. Type the full username to send a request below.")
            PrimaryButton("Send friend request", { actions.onAdd(handle); handle = "" }, enabled = validHandle && !ui.busy)
            Note("Enter their Bucky @handle, not an Instagram username. Both people need accounts on the same Bucky server. They can accept or decline; they get your emergency alerts only if they accept.")
        }

        if (c.incoming.isNotEmpty()) Section("Friend requests", hint = "Like a follow request: if you accept, you receive THEIR emergency alerts. They do not get yours unless you also send them a request and they accept it.") {
            c.incoming.forEach { m ->
                Person(m, "wants you to get their alerts") {
                    GhostButton("Block", { actions.onRespond(m.requestId, "block") })
                    GhostButton("Decline", { actions.onRespond(m.requestId, "decline") })
                    PrimaryButton("Accept", { actions.onRespond(m.requestId, "accept") })
                }
            }
        }

        Section("People who get your alerts · ${c.guardians.size} of 10") {
            if (c.guardians.isEmpty() && c.outgoing.isEmpty()) Note("Nobody yet. An emergency would sound only your own siren.")
            c.guardians.forEach { m -> Person(m, "gets your alerts", PillTone.Good, "in your circle") { GhostButton("Remove", { actions.onRemove(m.person.id) }) } }
            if (c.outgoing.isNotEmpty()) Note("Sent requests · waiting for their answer")
            c.outgoing.forEach { m -> Person(m, "has not answered yet; gets your alerts only if they accept", PillTone.Warn, "waiting") { GhostButton("Take back", { actions.onCancel(m.requestId) }) } }
        }

        Section("You get their alerts") {
            if (c.protecting.isEmpty()) Note("Nobody has asked you yet.")
            c.protecting.forEach { m -> Person(m, "you get their emergency alerts", PillTone.Quiet, "you protect") { GhostButton("Stop", { actions.onLeave(m.person.id) }) } }
        }

        Section("Is it working?") {
            Note("Sends a quiet test to your circle. They see a notification marked TEST and no siren sounds anywhere.")
            GhostButton("Send a quiet test", actions.onTest, enabled = !ui.busy && c.guardians.isNotEmpty())
        }
    }
}

@Composable
private fun Person(m: Member, what: String, tone: PillTone? = null, badge: String? = null, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(Ink.Bg).border(BorderStroke(1.dp, Ink.Line), RoundedCornerShape(Radius.Md)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(m.person.name, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(m.person.name, style = MaterialTheme.typography.titleSmall, color = Ink.Ink)
                Text("@${m.person.handle}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = Ink.Muted)
            }
            if (badge != null && tone != null) Pill(badge, tone = tone)
        }
        Note(what)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
fun CircleScreen(app: BuckyApp) {
    val ui by app.model.ui.collectAsState()
    LaunchedEffect(Unit) { app.model.refresh() }
    val m = app.model
    if (app.settings.serverUrl.isEmpty()) {
        Section("Emergency circle", hint = "Your circle gets a siren and your location on their phones during an emergency. Find friends by username, just like Instagram.") {
            Note("You are offline-only right now. Join Circle so friends can find you as @${app.settings.handle}, and you can find them.")
            if (app.settings.handle.isNotBlank() && com.bucky.companion.BuildConfig.DEFAULT_SERVER.isNotBlank())
                PrimaryButton("Join Circle", { m.startHere(app.settings.myName.ifBlank { app.settings.handle }, app.settings.handle) }, enabled = ui.busy == null)
        }
        return
    }
    CircleContent(CircleUi(ui.circle, ui.busy != null, ui.signedIn, app.settings.handle), CircleActions(m::requestAdd, m::respond, m::cancelRequest, m::removeGuardian, m::leave, m::sendTest, onSearch = { q -> app.circle.search(q) }))
}
