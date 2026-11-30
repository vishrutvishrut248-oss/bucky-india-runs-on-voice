package com.bucky.companion.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bucky.companion.BuckyApp
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.Line
import kotlinx.coroutines.delay

private val Red = Color(0xFFB3261E)
private val DeepRed = Color(0xFF7F1D17)

/** My own emergency, over the lock screen: the countdown with one big button, then who was told and who is coming, and one deliberate button to say I am safe. */
class EmergencyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else {
            @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as BuckyApp
        setContent { BuckyTheme { EmergencyScreen(app) { finish() } } }
    }
}

class EmergencyActions(val onCancel: () -> Unit = {}, val onSafe: () -> Unit = {}, val onClose: () -> Unit = {})

/** The emergency screen drawn from its state: nothing else is needed, so every state can be looked at without a phone. */
@Composable
fun EmergencyContent(state: EmergencyState, now: Long, line: Line?, actions: EmergencyActions, modifier: Modifier = Modifier) {
    var confirm by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(Red).padding(24.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 18.dp)) {
            Icon(Glyph.Warning, Color.White, 28.dp)
            Text(when (state) { is EmergencyState.Active -> "YOUR CIRCLE KNOWS"; is EmergencyState.Over -> "OVER"; else -> "EMERGENCY" }, color = Color.White, style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.sp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (state) {
                is EmergencyState.Countdown -> {
                    val left = ((state.deadlineMs - now + 999) / 1000).coerceAtLeast(0)
                    Box(Modifier.size(220.dp).clip(CircleShape).background(DeepRed).border(6.dp, Color.White.copy(alpha = 0.85f), CircleShape), contentAlignment = Alignment.Center) {
                        Text("$left", color = Color.White, style = MaterialTheme.typography.displaySmall.copy(fontSize = 110.sp, fontFamily = Mono))
                    }
                    Text("Your circle is told when this reaches 0. The siren is on.", color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                }
                is EmergencyState.Sending -> {
                    Text(if (state.attempts > 0) "No connection yet. Trying again until it gets through." else "Finding where you are and telling your circle…", color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                }
                is EmergencyState.Active -> {
                    Text(if (state.notified == 0) "Nobody is in your circle yet, so nobody was told. The siren is on." else "${state.notified} ${if (state.notified == 1) "person was" else "people were"} told your location.", color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    state.acks.forEach { (name, ack) ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Md)).background(DeepRed).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(name, 40.dp)
                            Text("$name ${if (ack == "coming") "is coming" else "has seen it"}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Text(state.fix?.let { "Your position is being sent · ±${it.accuracyM?.toInt() ?: "?"} m" } ?: "Waiting for a position…", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
                }
                is EmergencyState.Over -> Text(when (state.result) {
                    EmergencyState.Over.Result.CancelledBeforeSending -> "Cancelled. Nobody was told."
                    EmergencyState.Over.Result.CancelledAfterSending -> "Cancelled. Your circle was told it was a false alarm."
                    EmergencyState.Over.Result.Safe -> "You are safe. Your circle was told."
                }, color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                EmergencyState.Idle -> Unit
            }
            line?.let { Text(lineText(it), color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            when (state) {
                is EmergencyState.Countdown -> WhiteButton("CANCEL · IT IS A MISTAKE", actions.onCancel, 92.dp)
                is EmergencyState.Sending -> WhiteButton("Cancel", actions.onCancel, 64.dp)
                is EmergencyState.Active -> WhiteButton("I AM SAFE", { confirm = true }, 80.dp)
                is EmergencyState.Over -> WhiteButton("Close", actions.onClose, 64.dp)
                EmergencyState.Idle -> Unit
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Are you safe?") }, text = { Text("This stops the siren on your circle's phones and tells them you are safe.") },
        confirmButton = { TextButton(onClick = { confirm = false; actions.onSafe() }) { Text("Yes, I am safe") } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text("No, keep going") } })
}

@Composable
private fun WhiteButton(text: String, onClick: () -> Unit, height: androidx.compose.ui.unit.Dp) {
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(Radius.Lg)).background(Color.White).let { it }.clickableNoRipple(onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Red, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp))
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit) = this.then(Modifier.clickable(onClick = onClick))

@Composable
fun EmergencyScreen(app: BuckyApp, close: () -> Unit) {
    val state by app.emergency.state.collectAsState()
    val line by app.emergencyLine.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(200) } }
    LaunchedEffect(state) { if (state is EmergencyState.Idle) close() }
    EmergencyContent(state, now, line, EmergencyActions(onCancel = { app.emergency.cancel() }, onSafe = { app.emergency.safe() }, onClose = { app.emergency.dismiss(); close() }))
}

fun lineText(l: Line): String = when (l) {
    Line.Cancelled -> "Cancelled."
    Line.CancelledAfterSending -> "Your circle was told it was a false alarm."
    Line.NobodyInCircle -> "Nobody is in your circle yet. Add people in the Circle tab."
    Line.Retrying -> "No connection: the alert will go the moment there is one."
    Line.Told -> "Your circle has been told."
    Line.Safe -> "You are safe. Your circle was told."
    Line.SignInAgain -> "The server did not accept this phone's login: open Bucky and sign in again."
    Line.NoServer -> "The siren is playing on this phone only. Your circle was not alerted because you are not connected to a server. Call 112 if you need help."
}
