package com.bucky.companion.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.bucky.companion.data.AppLog
import com.bucky.companion.emergency.SirenPort
import com.bucky.companion.emergency.SirenWave

/**
 * The siren, played on the alarm stream (so that the ringer switch does not silence it) at full volume, and looped until it is stopped. The volume the person had is put back afterwards. If Do Not
 * Disturb forbids changing the volume, the siren still plays at whatever the alarm volume is.
 */
class SirenPlayer(private val context: Context) : SirenPort {
    private var track: AudioTrack? = null
    private var savedVolume = -1

    @Synchronized override fun start() {
        if (track != null) return
        val am = context.getSystemService(AudioManager::class.java)
        try {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (e: SecurityException) {
            AppLog.add("siren", "could not raise the alarm volume: ${e.message}")
        }
        try {
            val pcm = SirenWave.pcm16()
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val format = AudioFormat.Builder().setSampleRate(SirenWave.SAMPLE_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            val t = AudioTrack(attrs, format, pcm.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE)
            t.write(pcm, 0, pcm.size)
            t.setLoopPoints(0, pcm.size, -1)
            t.play()
            track = t
            AppLog.add("siren", "on")
        } catch (e: Exception) {
            AppLog.add("siren", "could not start: ${e.message}")
        }
    }

    @Synchronized override fun stop() {
        track?.let {
            try { it.stop() } catch (e: IllegalStateException) { /* already stopped */ }
            it.release()
            AppLog.add("siren", "off")
        }
        track = null
        if (savedVolume >= 0) {
            try { context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0) } catch (e: SecurityException) { /* nothing to put back */ }
            savedVolume = -1
        }
    }

    val playing get() = track != null
}
