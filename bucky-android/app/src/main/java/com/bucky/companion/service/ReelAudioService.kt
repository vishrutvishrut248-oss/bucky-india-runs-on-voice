package com.bucky.companion.service

import android.content.Context
import android.content.Intent

/** Removed on purpose: capturing another app's sound needed screen-capture (media projection), which Play Protect treats as risky. This stub keeps old call sites compiling and does nothing. */
class ReelAudioService private constructor() {
    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.bucky.companion.REEL_SOUND_STOP"
        fun askConsent(context: Context, launch: (Intent) -> Unit) {}
        fun granted(context: Context, resultCode: Int, data: Intent?) {}
        fun stop(context: Context) {}
    }
}
