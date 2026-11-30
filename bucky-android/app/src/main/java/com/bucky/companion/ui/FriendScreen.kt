package com.bucky.companion.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bucky.companion.talk.LineKind
import com.bucky.companion.talk.ReelCard
import com.bucky.companion.talk.Sound
import com.bucky.companion.talk.TalkLine
import com.bucky.companion.talk.TalkState
import com.bucky.companion.talk.Who
import com.bucky.companion.voice.Phase

data class SetupItem(val label: String, val ok: Boolean)

/** Everything the home screen shows, as plain values: the screen is drawn from this and nothing else, so that every state of it can be looked at without a phone (ui/ScreensShotTest). */
data class FriendUi(
    val name: String = "Bucky",
    val talk: TalkState = TalkState(),
    val wakeOn: Boolean = false,
    val language: String = "Hinglish",
    val online: Boolean = true,
    val reelsOn: Boolean = false,
    val setup: List<SetupItem> = emptyList(),
    val emergencyOn: Boolean = false,
    val examples: List<String> = listOf("aaj ki khabar batao", "Chandrayaan kab launch hua?", "cricket ka score?"),
)

class FriendActions(
    val onTalk: () -> Unit = {}, val onStop: () -> Unit = {}, val onSos: () -> Unit = {}, val onOpenEmergency: () -> Unit = {},
    val onFixSetup: () -> Unit = {}, val onType: () -> Unit = {}, val onExample: (String) -> Unit = {},
)

@Composable
fun FriendContent(ui: FriendUi, actions: FriendActions, modifier: Modifier = Modifier, orbAt: Float? = null) {
    val talk = ui.talk
    Column(modifier.fillMaxSize().background(Ink.Bg)) {
        Header(ui)
        val missing = ui.setup.filter { !it.ok }
        if (missing.isNotEmpty()) SetupBanner(missing, actions.onFixSetup)
        OrbBlock(ui, orbAt)
        talk.reel?.let { ReelCardView(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        Conversation(ui, actions, Modifier.weight(1f))
        BottomBar(ui, actions)
    }
}

@Composable
private fun Header(ui: FriendUi) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(ui.name, 42.dp)
        Column(Modifier.weight(1f)) {
            Text(ui.name, style = MaterialTheme.typography.titleLarge, color = Ink.Ink)
            Text(if (ui.wakeOn) "Listening for “${ui.name}”" else "Not listening in the background", style = MaterialTheme.typography.bodySmall, color = Ink.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Pill(ui.language, tone = PillTone.Strong)
            Pill(if (ui.online) "search allowed" else "search off", tone = if (ui.online) PillTone.Good else PillTone.Quiet)
        }
    }
}

@Composable
private fun SetupBanner(missing: List<SetupItem>, fix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(Radius.Md)).background(Color(0xFFFBEFD9)).border(BorderStroke(1.dp, Color(0x33B45309)), RoundedCornerShape(Radius.Md)).clickable(onClick = fix).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Glyph.Warning, Ink.Warn, 22.dp)
        Column(Modifier.weight(1f)) {
            Text("${missing.size} ${if (missing.size == 1) "thing needs" else "things need"} your OK", style = MaterialTheme.typography.labelLarge, color = Ink.Warn)
            Text(missing.joinToString(", ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Ink.Warn, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("Fix", style = MaterialTheme.typography.labelLarge, color = Ink.Warn)
    }
}

@Composable
private fun OrbBlock(ui: FriendUi, orbAt: Float?) {
    val phase = ui.talk.phase
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Orb(phase, ui.talk.searching, 168.dp, at = orbAt)
        Text(
            when {
                phase == Phase.Listening -> "Listening…"
                phase == Phase.Thinking && ui.talk.searching -> "Looking it up…"
                phase == Phase.Thinking -> "Thinking…"
                phase == Phase.Speaking -> "Speaking · tap the button to stop"
                ui.wakeOn -> "Say “${ui.name}” to talk"
                else -> "Tap the mic to talk"
            }, style = MaterialTheme.typography.labelLarge, color = Ink.Muted, modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun ReelCardView(reel: ReelCard, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(Ink.White).border(BorderStroke(1.dp, Ink.Line), RoundedCornerShape(Radius.Md)).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Ink.Surface2), contentAlignment = Alignment.Center) { Icon(Glyph.Reel, Ink.Ink, 24.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Watching with you", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
                val (label, tone) = soundLabel(reel.sound)
                Pill(label, tone = tone)
            }
            Text("@${reel.handle.trimStart('@')}  ${reel.caption}", style = MaterialTheme.typography.bodyMedium, color = Ink.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (reel.heard.isNotEmpty()) Text("“${reel.heard}”", style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = Ink.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun soundLabel(s: Sound): Pair<String, PillTone> = when (s) {
    Sound.Off -> "sound off" to PillTone.Quiet
    Sound.NeedsPermission -> "allow its sound" to PillTone.Warn
    Sound.Waiting -> "waiting for sound" to PillTone.Quiet
    Sound.Hearing -> "listening to it" to PillTone.Good
    Sound.Speech -> "heard what is said" to PillTone.Good
    Sound.Music -> "only music" to PillTone.Quiet
    Sound.Silent -> "nothing playing" to PillTone.Quiet
    Sound.Blocked -> "Instagram keeps its sound" to PillTone.Warn
}

@Composable
private fun Conversation(ui: FriendUi, actions: FriendActions, modifier: Modifier) {
    val lines = ui.talk.lines
    val state = rememberLazyListState()
    LaunchedEffect(lines.size, lines.lastOrNull()?.text?.length) { if (lines.isNotEmpty()) state.animateScrollToItem(lines.size - 1) }
    if (lines.isEmpty()) {
        Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tap to talk, use the wake word, or type. Add an AI provider key in Settings for open-ended replies. Gemini Search is optional.", style = MaterialTheme.typography.bodyMedium, color = Ink.Muted, textAlign = TextAlign.Center)
            ExampleChips(ui.examples, actions.onExample)
        }
        return
    }
    LazyColumn(modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(lines, key = { it.id }) { Bubble(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExampleChips(examples: List<String>, pick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        examples.forEach { e ->
            Box(Modifier.clip(CircleShape).background(Ink.White).border(BorderStroke(1.dp, Ink.Line), CircleShape).clickable(role = Role.Button) { pick(e) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("“$e”", style = MaterialTheme.typography.labelMedium, color = Ink.Ink)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Bubble(line: TalkLine) {
    val you = line.who == Who.You
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (you) Arrangement.End else Arrangement.Start) {
        val shape = RoundedCornerShape(topStart = if (you) 20.dp else 6.dp, topEnd = if (you) 6.dp else 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        val quiet = line.kind == LineKind.Quiet
        Column(
            Modifier.widthIn(max = 320.dp).clip(shape).background(if (you) Ink.Ink else if (quiet) Ink.Surface else Ink.White).let { if (you) it else it.border(BorderStroke(1.dp, Ink.Line), shape) }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(line.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = if (you) Ink.Bg else if (quiet) Ink.Muted else Ink.Ink)
            if (line.kind == LineKind.Looked && line.sources.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.clip(CircleShape).background(Ink.Ink).padding(horizontal = 8.dp, vertical = 3.dp), contentAlignment = Alignment.Center) { Text("looked up", style = MaterialTheme.typography.labelSmall, color = Ink.Bg) }
                    line.sources.forEach { Pill(it) }
                }
            }
            line.tookMs?.let { if (!you) Text("first sound in %.1f s".format(it / 1000.0), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = Ink.Faint) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomBar(ui: FriendUi, actions: FriendActions) {
    val busy = ui.talk.phase != Phase.Idle
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.size(width = 84.dp, height = 52.dp).clip(RoundedCornerShape(26.dp)).background(Ink.Danger)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (ui.emergencyOn) "Emergency active. Tap to open." else "SOS. Hold to alert your emergency circle."
                    }
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = if (ui.emergencyOn) "Open active emergency" else null,
                        onLongClickLabel = if (ui.emergencyOn) null else "Send SOS alert",
                        onLongClick = if (ui.emergencyOn) null else actions.onSos,
                        onClick = { if (ui.emergencyOn) actions.onOpenEmergency() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (ui.emergencyOn) "ON" else "SOS", color = Color.White, style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.5.sp))
            }
            Text(if (ui.emergencyOn) "open it" else "hold", style = MaterialTheme.typography.labelSmall, color = Ink.Faint)
        }
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(if (busy) Ink.Danger.copy(alpha = 0.92f) else Ink.Ink)
                .semantics(mergeDescendants = true) { contentDescription = if (busy) "Stop voice chat" else "Talk to Bucky" }
                .clickable(role = Role.Button) { if (busy) actions.onStop() else actions.onTalk() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (busy) Glyph.Stop else Glyph.Mic, Color.White, 32.dp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.size(width = 84.dp, height = 52.dp).clip(RoundedCornerShape(26.dp)).background(Ink.Surface)
                    .border(BorderStroke(1.dp, Ink.Line), RoundedCornerShape(26.dp))
                    .semantics(mergeDescendants = true) { contentDescription = "Type a message" }
                    .clickable(role = Role.Button, onClick = actions.onType),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Glyph.Keyboard, Ink.Ink, 26.dp)
            }
            Text("type", style = MaterialTheme.typography.labelSmall, color = Ink.Faint)
        }
    }
}
