package com.bucky.companion.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.bucky.companion.data.AppLog
import com.bucky.companion.net.HarnessApi
import com.bucky.companion.voice.Wav
import com.bucky.companion.voice.WavReader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** One sentence to be said: [text] in the form the voice reads best (the harness's speak plan), with the voice it chose, or no voice and a locale for a language the studio voices do not have. */
data class Line(val text: String, val voice: String?, val lang: String?)

/**
 * The friend's voice. The studio voices of the server when it has them (a sentence is fetched while the one before it is still playing, so that a reply flows), the phone's own voice when it does
 * not, or when the harness says a language has none. While it speaks it asks Android to turn other audio down (a Reel playing) and gives the volume back afterwards.
 */
class Speaker(private val context: Context, private val scope: CoroutineScope, private val api: () -> HarnessApi?, private val gemini: () -> com.bucky.companion.brain.Gemini? = { null }) {
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> get() = _speaking
    private val active = AtomicInteger(0)
    @Volatile private var current: Turn? = null
    private val audio = context.getSystemService(AudioManager::class.java)
    private var focus: AudioFocusRequest? = null

    // ── the phone's own voice ──
    private var tts: TextToSpeech? = null
    private val ttsReady = CompletableDeferred<Boolean>()
    private val utterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private fun engine(): TextToSpeech {
        tts?.let { return it }
        synchronized(this) {
            tts?.let { return it }
            val t = TextToSpeech(context.applicationContext) { status -> ttsReady.complete(status == TextToSpeech.SUCCESS) }
            t.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { utterances.remove(utteranceId)?.complete(Unit) }
                @Deprecated("old platforms") override fun onError(utteranceId: String?) { utterances.remove(utteranceId)?.complete(Unit) }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { utterances.remove(utteranceId)?.complete(Unit) }
            })
            tts = t
            return t
        }
    }

    // ── a turn: sentences go in as the model writes them, sound comes out in order ──
    inner class Turn {
        private val input = Channel<Line>(Channel.UNLIMITED)
        private val clips = Channel<Pair<Line, Deferred<Clip>>>(Channel.UNLIMITED)
        private val finished = CompletableDeferred<Unit>()
        private val producer: Job
        private val player: Job

        init {
            active.incrementAndGet()
            producer = scope.launch(Dispatchers.IO) {
                for (line in input) clips.send(line to async { fetch(line) })
                clips.close()
            }
            player = scope.launch {
                try {
                    _speaking.value = true
                    requestFocus()
                    for ((line, clip) in clips) play(line, clip.await())
                } finally {
                    abandonFocus()
                    if (active.decrementAndGet() == 0) _speaking.value = false
                    finished.complete(Unit)
                }
            }
        }

        fun add(line: Line) { input.trySend(line) }

        /** No more sentences are coming: [onDone] runs when the last one has been said (or the turn was stopped). */
        fun end(onDone: () -> Unit) {
            input.close()
            scope.launch { finished.await(); onDone() }
        }

        fun stop() {
            producer.cancel(); player.cancel(); input.close(); clips.cancel()
            stopSound()
        }
    }

    fun begin(): Turn {
        current?.stop()
        return Turn().also { current = it }
    }

    /** A line that belongs to the app and not to the harness ("Sorry, that went wrong"), in the phone's voice. */
    fun sayLocal(text: String, locale: Locale, onDone: () -> Unit = {}) {
        val t = begin()
        t.add(Line(text, null, locale.toLanguageTag()))
        t.end(onDone)
    }

    fun stop() { current?.stop(); current = null }

    // ── getting and playing a sentence ──
    private sealed interface Clip {
        class Studio(val wav: Wav) : Clip
        data object Phone : Clip
    }

    private suspend fun fetch(line: Line): Clip {
        val voice = line.voice ?: return Clip.Phone
        if (voice.startsWith("sarvam:")) {                                                   // Sarvam's Indian human voice (the person's own key), or the phone's voice if it fails
            val key = (context.applicationContext as? com.bucky.companion.BuckyApp)?.settings?.sarvamKey.orEmpty()
            val bytes = com.bucky.companion.brain.SarvamVoice.speak(key, line.text, voice.removePrefix("sarvam:"), line.lang ?: "hi-IN") ?: return Clip.Phone
            return WavReader.parse(bytes)?.let { Clip.Studio(it) } ?: Clip.Phone
        }
        if (voice.startsWith("gemini:")) {                                                   // the smart brain's own natural voice (no server): 24 kHz PCM, or the phone's voice if it fails
            val pcm = try { gemini()?.speak(line.text, voice.removePrefix("gemini:")) } catch (e: Exception) { null } ?: return Clip.Phone
            return Clip.Studio(com.bucky.companion.voice.Wav(24_000, 1, pcm))
        }
        val bytes = try { api()?.tts(line.text, voice, null) } catch (e: Exception) { null } ?: return Clip.Phone
        val wav = WavReader.parse(bytes) ?: return Clip.Phone
        return Clip.Studio(wav)
    }

    private suspend fun play(line: Line, clip: Clip) {
        when (clip) {
            is Clip.Studio -> playWav(clip.wav)
            Clip.Phone -> playPhone(line)
        }
    }

    @Volatile private var track: AudioTrack? = null

    private suspend fun playWav(w: Wav) = withContext(Dispatchers.IO) {
        val frames = w.pcm.size / 2 / w.channels
        if (frames <= 0) return@withContext
        val mask = if (w.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val t = AudioTrack(attrs, AudioFormat.Builder().setSampleRate(w.sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(mask).build(), w.pcm.size, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE)
        track = t
        try {
            t.write(w.pcm, 0, w.pcm.size)
            withTimeoutOrNull(w.durationMs + 2_000) {
                suspendCancellableCoroutine<Unit> { cont ->
                    t.setNotificationMarkerPosition(maxOf(1, frames - 1))
                    t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                        override fun onMarkerReached(track: AudioTrack?) { if (cont.isActive) cont.resume(Unit) }
                        override fun onPeriodicNotification(track: AudioTrack?) {}
                    })
                    cont.invokeOnCancellation { try { t.stop() } catch (e: IllegalStateException) { /* stopped */ } }
                    t.play()
                }
            }
        } finally {
            if (track === t) track = null
            try { t.stop() } catch (e: IllegalStateException) { /* stopped */ }
            t.release()
        }
    }

    private suspend fun playPhone(line: Line) {
        val t = engine()
        if (ttsReady.await().not()) { AppLog.add("voice", "the phone has no voice engine"); return }
        val locale = localeFor(line)
        if (t.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
            AppLog.add("voice", "the phone has no voice for ${locale.toLanguageTag()}: using English")
            t.setLanguage(Locale("en", "IN"))
        }
        bestVoice(t, t.voice?.locale ?: locale)?.let { if (t.voice?.name != it.name) t.setVoice(it) }
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        utterances[id] = done
        val params = Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC) }
        if (t.speak(line.text, TextToSpeech.QUEUE_ADD, params, id) != TextToSpeech.SUCCESS) { utterances.remove(id); return }
        withTimeoutOrNull(40_000) { done.await() }
        utterances.remove(id)
    }

    /** The most natural voice the phone has for this language (Google's "high quality" ones, which may stream from the network), instead of whatever the engine picked first. */
    private fun bestVoice(t: TextToSpeech, locale: Locale): android.speech.tts.Voice? = try {
        t.voices?.filter { v -> v.locale.language == locale.language && (locale.country.isEmpty() || v.locale.country == locale.country) &&
            !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            ?.maxWithOrNull(compareBy({ it.quality }, { if (it.isNetworkConnectionRequired) 1 else 0 }, { -it.latency }))
    } catch (e: Exception) { null }

    private fun stopSound() {
        try { track?.stop() } catch (e: IllegalStateException) { /* stopped */ }
        try { tts?.stop() } catch (e: Exception) { /* no engine */ }
        utterances.values.forEach { it.complete(Unit) }
        utterances.clear()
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

    fun shutdown() { stop(); tts?.shutdown(); tts = null }

    companion object {
        private val DEVANAGARI = Regex("[\\u0900-\\u097F]")

        /** The phone's voice for a line: the language the harness named, else Hindi for Hindi voices and Devanagari, else Indian English. */
        fun localeFor(line: Line): Locale = when {
            !line.lang.isNullOrEmpty() -> Locale.forLanguageTag(line.lang)
            line.voice?.let { Regex("^[a-z]+:h[fm]_").containsMatchIn(it) } == true || DEVANAGARI.containsMatchIn(line.text) -> Locale("hi", "IN")
            else -> Locale("en", "IN")
        }
    }
}
