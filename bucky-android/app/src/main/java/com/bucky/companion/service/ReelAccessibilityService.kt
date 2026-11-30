package com.bucky.companion.service

import com.bucky.companion.net.ScreenSnapshot

/**
 * Removed on purpose. The Reel reader was an Android Accessibility service, and Google Play Protect blocks apps installed from outside the Play Store that ask for Accessibility
 * (India's "enhanced fraud protection"). Bucky never reads the screen now; this stub only keeps the old call sites compiling and always says "not running".
 */
class ReelAccessibilityService private constructor() {
    fun describeScreen(): String = "Screen reading has been removed from Bucky (Play Protect)."

    companion object {
        @Volatile var instance: ReelAccessibilityService? = null
        fun currentScreen(): ScreenSnapshot? = null
        fun refreshReels() {}
        fun lookNow(): Boolean = false
    }
}
