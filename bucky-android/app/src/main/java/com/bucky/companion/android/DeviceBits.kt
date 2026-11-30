package com.bucky.companion.android

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.bucky.companion.emergency.BatteryPort
import com.bucky.companion.emergency.HapticsPort

class PhoneBattery(private val context: Context) : BatteryPort {
    override fun percent(): Int? = try {
        context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
    } catch (e: Exception) { null }
}

class PhoneHaptics(private val context: Context) : HapticsPort {
    @Suppress("DEPRECATION")
    override fun pulse() {
        try {
            val v = context.getSystemService(Vibrator::class.java) ?: return
            val pattern = longArrayOf(0, 500, 200, 500, 200, 500)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1)) else v.vibrate(pattern, -1)
        } catch (e: Exception) { /* a phone with no vibrator */ }
    }
}
