package com.bucky.companion.android

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import com.bucky.companion.data.AppLog

/**
 * The phone in "call" mode for the length of a conversation, the way a calling app does it: Android's echo canceller works best (on many phones, only) in this mode, and the voice comes out of the
 * loudspeaker, or the headset if one is connected. Entered when a conversation opens, left when it closes; the phone is back to normal between conversations, while only the name is listened for.
 */
class CallAudio(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private var active = false
    private var oldMode = AudioManager.MODE_NORMAL
    private var oldSpeaker = false

    @Synchronized fun enter() {
        if (active) return
        try {
            oldMode = audio.mode
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= 31) {
                val devices = audio.availableCommunicationDevices
                val headset = devices.firstOrNull { it.type in HEADSETS }
                val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                (headset ?: speaker)?.let { audio.setCommunicationDevice(it) }
            } else {
                speakerUnlessHeadset()
            }
            active = true
        } catch (e: Exception) {
            AppLog.add("audio", "call mode refused: ${e.message}")
        }
    }

    @Synchronized fun exit() {
        if (!active) return
        try {
            if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice() else restoreSpeaker()
            audio.mode = oldMode
        } catch (e: Exception) {
            AppLog.add("audio", "call mode not left cleanly: ${e.message}")
        }
        active = false
    }

    @Suppress("DEPRECATION")
    private fun speakerUnlessHeadset() {
        oldSpeaker = audio.isSpeakerphoneOn
        if (!audio.isWiredHeadsetOn && !audio.isBluetoothScoOn) audio.isSpeakerphoneOn = true
    }

    @Suppress("DEPRECATION")
    private fun restoreSpeaker() { audio.isSpeakerphoneOn = oldSpeaker }

    companion object {
        private val HEADSETS = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET)

        /** Can this phone take its own voice out of the microphone? Without that, talking over the friend would make it hear itself. */
        fun echoCancellerAvailable(): Boolean = try { AcousticEchoCanceler.isAvailable() } catch (e: Exception) { false }
    }
}
