package com.bucky.companion.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin

/**
 * The friend's voice when the server streams it (GET /v1/agent): audio focus (other sound, a Reel playing, is turned down while the friend speaks and given back afterwards), the streaming
 * player, and whether the friend is speaking now (the wake-word recogniser is muted while it is: its own voice must not wake it, or ask for an emergency).
 */
class AgentVoice(context: Context, sinkFor: ((Int, Boolean) -> PcmSink)? = null) {
    /** The voice of a call where the person may talk over the friend (ListenService turns it on with the echo canceller): played as a call so the echo canceller can take it out. */
    @Volatile var callMode = false
    private val player: PcmPlayer = PcmPlayer({ rate -> sinkFor?.invoke(rate, callMode) ?: AudioTrackSink(rate, callMode) })
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private var focus: AudioFocusRequest? = null
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> get() = _speaking

    @Synchronized fun begin(rate: Int) {
        requestFocus()
        _speaking.value = true
        player.start(rate)
    }

    fun write(pcm: ByteArray) = player.write(pcm)

    /** No more of this reply is coming: [done] runs when its last sample has been played. */
    fun finish(done: () -> Unit) = player.end { quiet(); done() }

    @Synchronized fun stop() {
        player.stop()
        quiet()
    }

    private fun quiet() {
        abandonFocus()
        _speaking.value = false
    }

    private fun requestFocus() {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener { }.build()
        focus = req
        audio.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }
}

/** A short soft tick that says "I heard you" the moment a turn is over, so that the wait for the answer does not feel like nothing happened (the way a phone's assistant does). */
object Earcon {
    private const val RATE = 24_000

    /** 16-bit mono samples of a 120 ms tone that rises a little and fades out: quiet enough to be a hint, not a notification. */
    fun samples(): ShortArray {
        val n = RATE * 120 / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val envelope = sin(PI * i / n).let { it * it }
            (sin(2 * PI * (660.0 + 520.0 * t) * t) * envelope * 0.22 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun play() {
        val pcm = samples()
        try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
            track.write(pcm, 0, pcm.size)
            track.setNotificationMarkerPosition(pcm.size - 1)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) { t?.release() }
                override fun onPeriodicNotification(t: AudioTrack?) {}
            })
            track.play()
        } catch (e: Exception) {
            /* no sound device: a tick is not worth a crash */
        }
    }
}
