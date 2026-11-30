package com.bucky.companion.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import com.bucky.companion.MainActivity
import com.bucky.companion.R
import com.bucky.companion.alerts.Incoming
import com.bucky.companion.net.Place

/**
 * Every notification the app makes. The channels matter: an emergency from somebody in your circle is on a channel that is as loud and as visible as Android allows (it asks to get past
 * Do Not Disturb, which only works if the person has allowed that in Settings), and the quiet "Bucky is listening" one stays out of the way.
 */
object Notifications {
    const val CH_LISTEN = "listening"
    const val CH_ALERT = "alerts"
    const val CH_MINE = "my_emergency"
    const val CH_CIRCLE = "circle"
    const val ID_LISTEN = 1001
    const val ID_MINE = 1002
    const val ID_RESUME = 1003
    const val ID_REEL_SOUND = 1004
    const val ID_ALERT_BASE = 3000
    const val ID_CIRCLE_BASE = 5000

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LISTEN, "Bucky is listening", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false); description = "Shown while Bucky listens for its name in the background" })
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Emergency from your circle", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When somebody in your circle needs help: a siren, their location and a warning"
            setBypassDnd(true); enableVibration(true); vibrationPattern = longArrayOf(0, 800, 300, 800, 300, 800); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)                                            // the siren is played by AlertService on the alarm stream, not by the channel
        })
        nm.createNotificationChannel(NotificationChannel(CH_MINE, "Your emergency", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setBypassDnd(true) })
        nm.createNotificationChannel(NotificationChannel(CH_CIRCLE, "Circle", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Requests to be in somebody's circle, and answers to yours" })
    }

    private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), flags())

    private fun service(context: Context, cls: Class<*>, action: String, code: Int): PendingIntent =
        PendingIntent.getService(context, code, Intent(context, cls).setAction(action), flags())

    /** The always-on notification: what Android requires of a microphone service, and the two things worth one tap from the lock screen. */
    fun listening(context: Context, status: String): Notification = NotificationCompat.Builder(context, CH_LISTEN)
        .setSmallIcon(R.drawable.ic_notification).setContentTitle(context.getString(R.string.listening_title)).setContentText(status)
        .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(openApp(context))
        .addAction(0, "Emergency", service(context, com.bucky.companion.service.EmergencyService::class.java, com.bucky.companion.service.EmergencyService.ACTION_START_BUTTON, 11))
        .addAction(0, "Stop listening", service(context, com.bucky.companion.service.ListenService::class.java, com.bucky.companion.service.ListenService.ACTION_STOP, 12))
        .build()

    /** While Bucky hears the sound of Instagram (what Android requires of a service that records another app's sound), with one tap to stop it. */
    fun reelSound(context: Context): Notification = NotificationCompat.Builder(context, CH_LISTEN)
        .setSmallIcon(R.drawable.ic_notification).setContentTitle("Bucky hears Instagram's sound").setContentText("So that it knows what is said in the Reel you are watching. Never the microphone, never the screen.")
        .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE).setContentIntent(openApp(context))
        .addAction(0, "Stop", service(context, com.bucky.companion.service.ReelAudioService::class.java, com.bucky.companion.service.ReelAudioService.ACTION_STOP, 13))
        .build()

    /** Shown when the system stopped the listening service and Android does not let an app start a microphone again by itself: one tap. */
    fun resume(context: Context): Notification = NotificationCompat.Builder(context, CH_LISTEN)
        .setSmallIcon(R.drawable.ic_notification).setContentTitle("Bucky stopped listening").setContentText("Tap to start listening again").setAutoCancel(true).setContentIntent(openApp(context)).build()

    fun generic(context: Context, title: String, text: String): Notification = NotificationCompat.Builder(context, CH_ALERT)
        .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setContentIntent(openApp(context)).setPriority(NotificationCompat.PRIORITY_HIGH).build()

    /** My own emergency: the countdown, then who was told. Opens over the lock screen. */
    fun myEmergency(context: Context, title: String, text: String, full: PendingIntent, cancelLabel: String?): Notification {
        val b = NotificationCompat.Builder(context, CH_MINE).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(full, true).setContentIntent(full).setOnlyAlertOnce(true)
        if (cancelLabel != null) b.addAction(0, cancelLabel, service(context, com.bucky.companion.service.EmergencyService::class.java, com.bucky.companion.service.EmergencyService.ACTION_CANCEL, 21))
        return b.build()
    }

    /** Somebody in my circle needs help: full screen over the lock screen, with the way to the map. */
    fun incomingAlert(context: Context, a: Incoming.Started, full: PendingIntent): Notification {
        val where = a.place?.let { "Location: ${"%.5f".format(it.lat)}, ${"%.5f".format(it.lon)}" } ?: "Location not known yet"
        val title = if (a.loud) "${a.sender.name} needs help" else "Test from ${a.sender.name}"
        val text = if (a.loud) "$where. Tap to see where they are." else "This is only a test of their circle: nothing is wrong."
        val b = NotificationCompat.Builder(context, CH_ALERT).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(full).setAutoCancel(!a.loud).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (a.loud) {
            b.setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true).setFullScreenIntent(full, true)
                .addAction(0, "Open the map", mapIntent(context, a.place, a.sender.name))
        } else {
            b.setPriority(NotificationCompat.PRIORITY_DEFAULT)
        }
        return b.build()
    }

    fun mapIntent(context: Context, place: Place?, label: String): PendingIntent {
        val uri = if (place != null) android.net.Uri.parse("geo:${place.lat},${place.lon}?q=${place.lat},${place.lon}(${android.net.Uri.encode(label)})") else android.net.Uri.parse("geo:0,0")
        return PendingIntent.getActivity(context, 31, Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags())
    }

    fun resolved(context: Context, name: String, status: String): Notification {
        val text = when (status) { "safe" -> "$name says they are safe. The siren has stopped."; "cancelled" -> "$name cancelled: it was a false alarm."; else -> "The alert from $name is over." }
        return NotificationCompat.Builder(context, CH_ALERT).setSmallIcon(R.drawable.ic_notification).setContentTitle("Alert over").setContentText(text).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build()
    }

    fun circle(context: Context, title: String, text: String, vararg actions: Pair<String, PendingIntent>): Notification {
        val b = NotificationCompat.Builder(context, CH_CIRCLE).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setAutoCancel(true).setContentIntent(openApp(context))
        actions.forEach { (label, intent) -> b.addAction(0, label, intent) }
        return b.build()
    }

    fun alarmAttributes(): AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    @Suppress("unused") val modern get() = Build.VERSION.SDK_INT >= 26
}
