package com.bucky.companion.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bucky.companion.BuckyApp
import com.bucky.companion.alerts.Incoming
import com.bucky.companion.net.AlertView
import com.bucky.companion.service.AlertService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Somebody in my circle needs help: who, where, since when, how much battery they have left; the way to the map; and two buttons to tell them I have seen it, or that I am coming. */
class IncomingAlertActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else {
            @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as BuckyApp
        val id = intent.getStringExtra(AlertService.EXTRA_ALERT).orEmpty()
        setContent { BuckyTheme { IncomingAlertScreen(app, id) { finish() } } }
    }
}

class IncomingActions(val onMap: (AlertView) -> Unit = {}, val onComing: () -> Unit = {}, val onSeen: () -> Unit = {}, val onStopSiren: () -> Unit = {}, val onClose: () -> Unit = {})

private val Red = Color(0xFFB3261E)
private val DeepRed = Color(0xFF7F1D17)
private val Teal = Color(0xFF06515B)

/** The alert of somebody else, drawn from the alert and the time: red for an emergency, teal for a test. */
@Composable
fun IncomingContent(alert: AlertView?, now: Long, answered: String, myId: String, actions: IncomingActions, modifier: Modifier = Modifier) {
    val base = if (alert?.isTest == true) Teal else Red
    Column(modifier.fillMaxSize().background(base).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (alert == null) {
            Text("This alert is over.", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Pill("closed", tone = PillTone.Quiet)
            Block("Close", base, actions.onClose, 60.dp)
            return@Column
        }
        val name = alert.sender.name
        Avatar(name, 84.dp)
        Text(if (alert.isTest) "TEST from $name" else "$name NEEDS HELP", color = Color.White, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp), textAlign = TextAlign.Center)
        if (alert.isTest) Text("Nothing is wrong: $name is checking that their circle works.", color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        val ago = ((now / 1000.0 - alert.startedAt) / 60).toInt().coerceAtLeast(0)
        Text(if (ago == 0) "Started just now" else "Started $ago min ago", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
        val loc = alert.location
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.Lg)).background(DeepRed.copy(alpha = if (alert.isTest) 0.35f else 1f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loc != null) {
                Text("%.5f, %.5f".format(loc.lat, loc.lon), color = Color.White, style = MaterialTheme.typography.titleLarge.copy(fontFamily = Mono))
                Text("accurate to about ${loc.accuracyM?.toInt() ?: "?"} m" + (loc.atMs?.let { ", ${(now - it) / 1000} s ago" } ?: ""), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
                Block("OPEN THE MAP", Color.White, { actions.onMap(alert) }, 56.dp, textColor = Red)
            } else Text("Their location is not known yet. It will appear here.", color = Color.White, style = MaterialTheme.typography.bodyLarge)
            alert.battery?.let { Text("Their battery: $it %", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium) }
        }
        if (alert.message.isNotEmpty()) Text("“${alert.message}”", color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (!alert.isTest) {
            Block("I AM COMING", Color.White, actions.onComing, 72.dp, textColor = Red)
            Outlined("I have seen it", actions.onSeen)
            Outlined("Stop the siren on this phone", actions.onStopSiren)
        } else Outlined("Got it", actions.onClose)
        if (answered.isNotEmpty()) Pill(if (answered == "coming") "$name knows you are coming" else "$name knows you have seen it", tone = PillTone.Good)
        alert.recipients.filter { it.ack.isNotEmpty() && it.person.id != myId }.forEach { Text("${it.person.name} ${if (it.ack == "coming") "is coming" else "has seen it"}", color = Color.White, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Block(text: String, background: Color, onClick: () -> Unit, height: Dp, textColor: Color = Color.White) {
    val solid = background == Color.White
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(Radius.Lg)).background(if (solid) Color.White else Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = if (solid) textColor else Color.White, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
    }
}

@Composable
private fun Outlined(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(Radius.Lg)).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun IncomingAlertScreen(app: BuckyApp, alertId: String, close: () -> Unit) {
    val ctx = LocalContext.current
    val board by app.board.alerts.collectAsState()
    val alert = board[alertId]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var answered by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(alertId) {
        while (true) {                                           // the position moves: ask for the newest every few seconds, in case neither push nor inbox has brought it
            now = System.currentTimeMillis()
            try { val fresh = app.circle.alert(alertId); if (fresh.active) app.board.apply(Incoming.Location(fresh.id, fresh.location ?: break, fresh.battery)) else { app.board.replace(app.board.alerts.value.values.filter { it.id != alertId }) } } catch (e: Exception) { /* offline: the push or the inbox will bring it */ }
            delay(5_000)
        }
    }
    IncomingContent(alert, now, answered, app.settings.userId, IncomingActions(
        onMap = { a -> a.location?.let { loc -> ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${loc.lat},${loc.lon}?q=${loc.lat},${loc.lon}(${Uri.encode(a.sender.name)})")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        onComing = { answered = "coming"; scope.launch { try { app.circle.ack(alertId, "coming") } catch (e: Exception) { answered = "" } } },
        onSeen = { answered = answered.ifEmpty { "seen" }; scope.launch { try { app.circle.ack(alertId, "seen") } catch (e: Exception) { /* they will see it next time */ } } },
        onStopSiren = { ctx.startService(Intent(ctx, AlertService::class.java).setAction(AlertService.ACTION_STOP_SIREN)) },
        onClose = { scope.launch { try { app.circle.ack(alertId, "seen") } catch (e: Exception) { /* ignore */ } }; close() },
    ))
}
