package com.bucky.companion.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.bucky.companion.BuckyApp
import com.bucky.companion.android.FgsType
import com.bucky.companion.android.Notifications
import com.bucky.companion.android.Perms
import com.bucky.companion.data.AppLog
import com.bucky.companion.emergency.EmergencyState
import com.bucky.companion.emergency.WatchRule
import com.bucky.companion.emergency.Trigger
import com.bucky.companion.ui.EmergencyActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the phone awake enough to finish an emergency: the siren, the position, and the alert to the circle, retried until it gets through. The emergency itself lives in [BuckyApp.emergency];
 * this service gives it a foreground notification (so that Android does not stop the process), puts that notification over the lock screen with the one button that matters (cancel), and ends
 * itself a few seconds after the emergency is over. Nothing here calls anybody.
 */
class EmergencyService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as BuckyApp
        goForeground("Emergency", "Starting…", null)
        when (intent?.action) {
            ACTION_START_BUTTON -> app.emergency.start(Trigger.Button, app.settings.countdownSeconds, app.settings.silentEmergency)
            ACTION_START_VOICE -> app.emergency.start(Trigger.Voice, app.settings.countdownSeconds, app.settings.silentEmergency)
            ACTION_START_HELP -> app.emergency.start(Trigger.HelpCall, app.settings.countdownSeconds, app.settings.silentEmergency)
            ACTION_START_HARNESS -> app.emergency.start(Trigger.Harness, app.settings.countdownSeconds, app.settings.silentEmergency)
            ACTION_RESUME -> Unit                                                                                  // an emergency already running (restored after the app was killed): only keep the phone awake for it
            ACTION_CANCEL -> if (app.emergency.state.value is EmergencyState.Countdown) app.emergency.cancel()          // after the alert is sent, only the person's own tap on "I am safe" ends it
        }
        watch(app)
        return START_STICKY
    }

    private fun full(): PendingIntent = PendingIntent.getActivity(this, 40, Intent(this, EmergencyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun goForeground(title: String, text: String, cancel: String?) {
        val n = Notifications.myEmergency(this, title, text, full(), cancel)
        try {
            ServiceCompat.startForeground(this, Notifications.ID_MINE, n, FgsType.emergency(Build.VERSION.SDK_INT, Perms.fineLocation(this)))
        } catch (e: Exception) {
            AppLog.add("emergency", "could not go foreground: ${e.message}")
            try { NotificationManagerCompat.from(this).notify(Notifications.ID_MINE, n) } catch (se: SecurityException) { /* no notification permission: the siren still sounds */ }
        }
    }

    private fun watch(app: BuckyApp) {
        if (watching?.isActive == true) return
        watching = scope.launch {
            var shown: String? = null
            var seen = false                                                       // starting an emergency is asynchronous: until it has shown up, "idle" does not mean "nothing is happening"
            val began = System.currentTimeMillis()
            while (true) {
                val st = app.emergency.state.value
                if (st !is EmergencyState.Idle) seen = true
                val (title, text, cancel) = describe(st)
                val key = "$title|$text"
                if (key != shown) { shown = key; goForeground(title, text, cancel) }
                if (st is EmergencyState.Over) { delay(4_000); app.emergency.dismiss(); stopSelfClean(); return@launch }
                if (WatchRule.mayStop(st, seen, System.currentTimeMillis() - began)) { stopSelfClean(); return@launch }
                delay(500)
            }
        }
    }

    private fun describe(st: EmergencyState): Triple<String, String, String?> = when (st) {
        is EmergencyState.Countdown -> {
            val left = ((st.deadlineMs - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            Triple("Emergency: telling your circle in $left s", "The siren is on. Tap Cancel if this is a mistake.", "Cancel")
        }
        is EmergencyState.Sending -> Triple("Emergency: telling your circle…", if (st.attempts > 0) "No connection yet: trying again." else "Finding where you are.", null)
        is EmergencyState.Active -> Triple("Emergency: your circle knows", (if (st.notified == 0) "Nobody is in your circle yet. " else "${st.notified} people were told. ") + st.acks.entries.joinToString { (n, a) -> "$n: ${if (a == "coming") "coming" else "has seen it"}" }.ifEmpty { "Waiting for somebody to answer." }, null)
        is EmergencyState.Over -> Triple("Emergency over", when (st.result) {
            EmergencyState.Over.Result.CancelledBeforeSending -> "Cancelled. Nobody was told."
            EmergencyState.Over.Result.CancelledAfterSending -> "Cancelled. Your circle was told it was a false alarm."
            EmergencyState.Over.Result.Safe -> "You are marked safe. Your circle was told."
        }, null)
        EmergencyState.Idle -> Triple("Emergency", "", null)
    }

    private fun stopSelfClean() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_BUTTON = "com.bucky.companion.EMERGENCY_BUTTON"
        const val ACTION_START_VOICE = "com.bucky.companion.EMERGENCY_VOICE"
        const val ACTION_START_HELP = "com.bucky.companion.EMERGENCY_HELP"
        const val ACTION_START_HARNESS = "com.bucky.companion.EMERGENCY_HARNESS"
        const val ACTION_CANCEL = "com.bucky.companion.EMERGENCY_CANCEL"
        const val ACTION_RESUME = "com.bucky.companion.EMERGENCY_RESUME"

        fun resume(context: Context) {
            try { ContextCompat.startForegroundService(context, Intent(context, EmergencyService::class.java).setAction(ACTION_RESUME)) } catch (e: Exception) { AppLog.add("emergency", "could not resume the service: ${e.message}") }
        }

        /** Starts an emergency. If Android will not let this app start a service from where it is called, the emergency is run without one: the siren and the alert do not depend on it. */
        fun start(context: Context, trigger: Trigger) {
            val action = when (trigger) { Trigger.Voice -> ACTION_START_VOICE; Trigger.HelpCall -> ACTION_START_HELP; Trigger.Harness -> ACTION_START_HARNESS; else -> ACTION_START_BUTTON }
            try {
                ContextCompat.startForegroundService(context, Intent(context, EmergencyService::class.java).setAction(action))
            } catch (e: Exception) {
                AppLog.add("emergency", "service not started (${e.message}): running it in the app")
                val app = context.applicationContext as BuckyApp
                app.emergency.start(trigger, app.settings.countdownSeconds, app.settings.silentEmergency)
            }
        }
    }
}
