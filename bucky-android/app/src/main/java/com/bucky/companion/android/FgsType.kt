package com.bucky.companion.android

import android.content.pm.ServiceInfo

/**
 * Which foreground-service types a service may ask for on which Android. The types are bits that did not all exist before Android 14 (and the microphone not before 11), and asking for one the phone
 * does not know makes it refuse to start the service at all: so each version is asked for what it understands. Pure, so that it is tested for every version.
 */
object FgsType {
    private const val LOCATION = 8              // ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, since Android 10
    private const val DATA_SYNC = 1             // ... DATA_SYNC, since Android 10
    private const val MICROPHONE = 128          // ... MICROPHONE, since Android 11
    private const val MEDIA_PLAYBACK = 2        // ... MEDIA_PLAYBACK, since Android 10
    private const val SPECIAL_USE = 1 shl 30    // ... SPECIAL_USE, since Android 14
    private const val MEDIA_PROJECTION = 32     // ... MEDIA_PROJECTION, since Android 10

    /** The always-on service: the microphone when the wake word is on, otherwise just waiting for alerts; the position too when it is allowed (the emergency needs it while the screen is off). */
    fun listening(sdk: Int, mic: Boolean, location: Boolean): Int {
        if (sdk < 29) return 0
        var t = 0
        if (mic && sdk >= 30) t = t or MICROPHONE
        if (location) t = t or LOCATION
        if (t == 0 || !mic) t = t or if (sdk >= 34) SPECIAL_USE else DATA_SYNC                  // waiting for alerts is not one of the older types: the closest is a data sync
        return t
    }

    /** My own emergency: the position, or if that is not allowed, the general-purpose type. */
    fun emergency(sdk: Int, location: Boolean): Int = when {
        sdk < 29 -> 0
        location -> LOCATION
        sdk >= 34 -> SPECIAL_USE
        else -> DATA_SYNC
    }

    fun siren(sdk: Int): Int = if (sdk >= 29) MEDIA_PLAYBACK else 0

    /** Capturing what another app plays (a Reel's sound) needs a media projection, and from Android 10 the service that holds it must say so. */
    fun reelSound(sdk: Int): Int = if (sdk >= 29) MEDIA_PROJECTION else 0

    @Suppress("unused") private val checkAgainstPlatform = intArrayOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
}
