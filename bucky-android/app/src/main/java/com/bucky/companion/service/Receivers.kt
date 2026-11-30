package com.bucky.companion.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bucky.companion.BuckyApp
import com.bucky.companion.android.Notifications
import com.bucky.companion.android.Perms
import com.bucky.companion.data.AppLog
import com.bucky.companion.R
import kotlinx.coroutines.launch
import java.util.Locale

/** The buttons on notifications: accept or decline somebody's request to have you in their circle, and say you have seen an alert. They work from the lock screen and without opening the app. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as BuckyApp
        val pending = goAsync()
        val id = intent.getLongExtra(EXTRA_ID, 0)
        val alert = intent.getStringExtra(EXTRA_ALERT).orEmpty()
        app.scope.launch {
            try {
                when (intent.action) {
                    ACCEPT -> app.circle.respond(id, "accept")
                    DECLINE -> app.circle.respond(id, "decline")
                    SEEN -> app.circle.ack(alert, "seen")
                    COMING -> app.circle.ack(alert, "coming")
                }
                app.model.refreshCircle()
                NotificationManagerCompat.from(context).cancel(Notifications.ID_CIRCLE_BASE + (id.toInt() and 0x3ff))
            } catch (e: Exception) {
                AppLog.add("action", "${intent.action} failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACCEPT = "com.bucky.companion.ACCEPT"
        const val DECLINE = "com.bucky.companion.DECLINE"
        const val SEEN = "com.bucky.companion.SEEN"
        const val COMING = "com.bucky.companion.COMING"
        const val EXTRA_ID = "request_id"
        const val EXTRA_ALERT = "alert_id"

        fun intent(context: Context, action: String, id: Long, alertId: String = ""): PendingIntent =
            PendingIntent.getBroadcast(context, (action.hashCode() xor id.toInt()), Intent(context, ActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id).putExtra(EXTRA_ALERT, alertId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/**
 * After the phone restarts. Android does not let an app start a microphone service from the boot broadcast, so the person is asked for one tap; the part that waits for alerts from the circle does
 * not need the microphone, and is started at once.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as BuckyApp
        if (!app.settings.signedIn) return
        try {
            androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, ListenService::class.java).putExtra(ListenService.EXTRA_WATCH_ONLY, true))
        } catch (e: Exception) {
            AppLog.add("boot", "could not start the alert watcher: ${e.message}")
        }
        if (app.settings.wakeOn) {
            try { NotificationManagerCompat.from(context).notify(Notifications.ID_RESUME, Notifications.resume(context)) } catch (e: SecurityException) { /* no notification permission */ }
        }
    }
}

/** A timer the friend set ("5 minute baad yaad dilana") going off: a notification, and the friend says so out loud. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as BuckyApp
        val label = intent.getStringExtra(TimerScheduler.EXTRA_LABEL).orEmpty()
        val text = if (label.isEmpty()) "Your timer is done." else "Your timer is done: $label"
        val n = NotificationCompat.Builder(context, Notifications.CH_CIRCLE).setSmallIcon(R.drawable.ic_notification).setContentTitle("Timer").setContentText(text).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM).setContentIntent(Notifications.openApp(context)).build()
        try { NotificationManagerCompat.from(context).notify(Notifications.ID_CIRCLE_BASE + 900 + (label.hashCode() and 0x3f), n) } catch (e: SecurityException) { /* no permission */ }
        app.speaker.sayLocal(when (app.settings.language) { "english" -> text; "hindi" -> "आपका टाइमर पूरा हो गया।"; else -> if (label.isEmpty()) "Your timer is done." else "Timer done: $label" }, Locale(if (app.settings.language == "hindi") "hi" else "en", "IN"))
    }
}

object TimerScheduler {
    const val EXTRA_LABEL = "label"

    /** Sets a real alarm: it goes off even if the phone is asleep and the app has been closed. */
    fun schedule(context: Context, seconds: Int, label: String) {
        val at = System.currentTimeMillis() + seconds * 1000L
        val pi = PendingIntent.getBroadcast(context, (at / 1000).toInt(), Intent(context, TimerReceiver::class.java).putExtra(EXTRA_LABEL, label), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at, Notifications.openApp(context)), pi)
        AppLog.add("timer", "set for $seconds s${if (label.isNotEmpty()) " ($label)" else ""}")
    }

    @Suppress("unused") fun canNotify(context: Context) = Perms.notifications(context)
}
