package com.bucky.companion.android

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.core.content.ContextCompat

/** What the person has allowed, asked in one place: Home shows it as a checklist, and the services check it before they start anything that needs it. */
object Perms {
    private fun granted(c: Context, p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

    fun microphone(c: Context) = granted(c, Manifest.permission.RECORD_AUDIO)
    fun fineLocation(c: Context) = granted(c, Manifest.permission.ACCESS_FINE_LOCATION)
    fun anyLocation(c: Context) = fineLocation(c) || granted(c, Manifest.permission.ACCESS_COARSE_LOCATION)
    fun notifications(c: Context) = Build.VERSION.SDK_INT < 33 || granted(c, Manifest.permission.POST_NOTIFICATIONS)

    /** An alert that lights the screen over the lock screen. Android 14 asks the person for this one separately. */
    fun fullScreen(c: Context): Boolean = Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** An alert that gets past Do Not Disturb. */
    fun overridesDoNotDisturb(c: Context): Boolean = c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /** Not being put to sleep by the battery saver: a listening service that is killed after ten minutes is of no use. */
    fun ignoringBatteryOptimisation(c: Context): Boolean = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** Is Bucky's Reel reader switched on in Accessibility settings? */
    fun reelReaderOn(c: Context): Boolean {
        val enabled = AndroidSettings.Secure.getString(c.contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.split(':').any { it.startsWith("${c.packageName}/") && it.contains("ReelAccessibilityService") }
    }
}
