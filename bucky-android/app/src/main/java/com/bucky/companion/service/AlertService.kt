package com.bucky.companion.service

import android.app.NotificationManager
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
import com.bucky.companion.alerts.Incoming
import com.bucky.companion.android.FgsType
import com.bucky.companion.android.Notifications
import com.bucky.companion.data.AppLog
import com.bucky.companion.net.AlertView
import com.bucky.companion.ui.IncomingAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Somebody in the circle needs help: the siren on this phone, the notification over the lock screen, and the screen with the map. It keeps going until the alert is over (the sender says they are
 * safe, or they are removed from the circle) or the person stops the siren. A test from the circle makes a quiet notification here instead and starts nothing.
 */
class AlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var started = false
    private var watcher: kotlinx.coroutines.Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as BuckyApp
        when (intent?.action) {
            ACTION_STOP_SIREN -> {
                app.alertSiren.stop()
                app.silenced.addAll(loudAlerts(app).map { it.id })                       // the person silenced it: it is not started again when the app restarts
                return START_NOT_STICKY.also { if (!started) stopSelf() }
            }
            else -> {
                val loud = loudAlerts(app)
                val first = loud.firstOrNull() ?: intent?.getStringExtra(EXTRA_ALERT)?.let { app.board.alerts.value[it] }
                val n = if (first != null) Notifications.incomingAlert(this, asStarted(first), full(first.id)) else Notifications.generic(this, "Emergency alert", "Somebody in your circle needs help. Tap to see where.")
                try {
                    ServiceCompat.startForeground(this, Notifications.ID_ALERT_BASE, n, FgsType.siren(Build.VERSION.SDK_INT))
                } catch (e: Exception) {
                    AppLog.add("alert", "could not go foreground: ${e.message}")
                    try { NotificationManagerCompat.from(this).notify(Notifications.ID_ALERT_BASE, n) } catch (se: SecurityException) { /* nothing more to try */ }
                }
                started = true
                if (loud.isNotEmpty()) app.alertSiren.start()
                watch(app)
            }
        }
        return START_NOT_STICKY
    }

    private fun watch(app: BuckyApp) {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            app.board.alerts.collect { all ->
                val loud = all.values.filter { it.active && !it.isTest }
                if (loud.isEmpty()) {
                    app.alertSiren.stop()
                    ServiceCompat.stopForeground(this@AlertService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    val a = loud.first()
                    try { NotificationManagerCompat.from(this@AlertService).notify(Notifications.ID_ALERT_BASE, Notifications.incomingAlert(this@AlertService, asStarted(a), full(a.id))) } catch (e: SecurityException) { /* no permission */ }
                }
            }
        }
    }

    private fun full(alertId: String): PendingIntent = Companion.full(this, alertId)

    override fun onDestroy() {
        (application as BuckyApp).alertSiren.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW = "com.bucky.companion.ALERT_SHOW"
        const val ACTION_STOP_SIREN = "com.bucky.companion.ALERT_STOP_SIREN"
        const val EXTRA_ALERT = "alert_id"

        fun full(context: Context, alertId: String): PendingIntent = PendingIntent.getActivity(context, 50 + (alertId.hashCode() and 0xff),
            Intent(context, IncomingAlertActivity::class.java).putExtra(EXTRA_ALERT, alertId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        private fun loudAlerts(app: BuckyApp): List<AlertView> = app.board.alerts.value.values.filter { it.active && !it.isTest }

        fun asStarted(a: AlertView) = Incoming.Started(a.id, a.kind, a.sender, a.message, a.startedAt, a.location, a.battery)

        /** After the app restarts, or the phone's connection comes back: an emergency that is still going on and has no siren (the process that was sounding it died) gets one again, unless the person silenced it. */
        fun ensure(context: Context, a: AlertView) {
            val app = context.applicationContext as BuckyApp
            if (!a.active || a.isTest || a.id in app.silenced || app.alertSiren.playing) return
            show(context, asStarted(a))
        }

        /** An alert has begun (the board already has it). An emergency starts the service and its siren; a test is a quiet notification. */
        fun show(context: Context, a: Incoming.Started) {
            if (!a.loud) {
                try { NotificationManagerCompat.from(context).notify(Notifications.ID_ALERT_BASE + 1 + (a.alertId.hashCode() and 0x3ff), Notifications.incomingAlert(context, a, full(context, a.alertId))) } catch (e: SecurityException) { AppLog.add("alert", "no notification permission") }
                return
            }
            try {
                ContextCompat.startForegroundService(context, Intent(context, AlertService::class.java).setAction(ACTION_SHOW).putExtra(EXTRA_ALERT, a.alertId))
            } catch (e: Exception) {
                AppLog.add("alert", "service not started (${e.message}): the siren plays from the app")
                (context.applicationContext as BuckyApp).alertSiren.start()
                try { NotificationManagerCompat.from(context).notify(Notifications.ID_ALERT_BASE, Notifications.incomingAlert(context, a, full(context, a.alertId))) } catch (se: SecurityException) { /* nothing more to try */ }
            }
        }

        fun resolved(context: Context, r: Incoming.Resolved) {
            val app = context.applicationContext as BuckyApp
            if (loudAlerts(app).isEmpty()) app.alertSiren.stop()
            val nm = context.getSystemService(NotificationManager::class.java)
            try { NotificationManagerCompat.from(context).notify(Notifications.ID_ALERT_BASE + 2000 + (r.alertId.hashCode() and 0x3ff), Notifications.resolved(context, r.sender.name, r.status)) } catch (e: SecurityException) { /* no permission */ }
            nm.cancel(Notifications.ID_ALERT_BASE)
        }

        fun circleRequest(context: Context, r: Incoming.Request) {
            val accept = ActionReceiver.intent(context, ActionReceiver.ACCEPT, r.requestId)
            val decline = ActionReceiver.intent(context, ActionReceiver.DECLINE, r.requestId)
            val n = Notifications.circle(context, "${r.from.name} wants you in their circle", "If you accept, you will get ${r.from.name}'s emergency alerts: a siren, their location and a warning. You never see where they are otherwise.",
                "Accept" to accept, "Decline" to decline)
            try { NotificationManagerCompat.from(context).notify(Notifications.ID_CIRCLE_BASE + (r.requestId.toInt() and 0x3ff), n) } catch (e: SecurityException) { /* no permission */ }
        }
    }
}
