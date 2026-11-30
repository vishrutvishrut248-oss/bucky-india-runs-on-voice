package com.bucky.companion.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.bucky.companion.data.AppLog

/**
 * The phone's own speech recogniser (Google's, free, no key): the ears of a conversation when there is no server and no smart-brain key. One sentence per [listen]; the service asks again for
 * the next. Android wants it used from the main thread, so every call is posted there.
 */
class PhoneEars(context: Context, private val events: Events) {
    interface Events {
        fun onBegin()
        fun onText(text: String)
        /** Nothing was said (silence, or nothing understood): the service listens again if the conversation is still open. */
        fun onNothing()
        fun onFailed(code: Int)
    }

    private val ctx = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    @Volatile var active = false
        private set

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun listen(languageTag: String) = main.post {
        try {
            val r = rec ?: SpeechRecognizer.createSpeechRecognizer(ctx).also { rec = it; it.setRecognitionListener(listener) }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            active = true
            r.startListening(intent)
        } catch (e: Exception) {
            active = false
            AppLog.add("ears", "the phone's recogniser did not start: ${e.message}")
            events.onFailed(-1)
        }
    }

    fun stop() = main.post {
        active = false
        try { rec?.cancel() } catch (e: Exception) { /* not listening */ }
    }

    fun destroy() = main.post {
        active = false
        try { rec?.destroy() } catch (e: Exception) { /* gone */ }
        rec = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() { events.onBegin() }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onResults(results: Bundle?) {
            if (!active) return
            active = false
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (text.isEmpty()) events.onNothing() else events.onText(text)
        }
        override fun onError(error: Int) {
            if (!active) return
            active = false
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> events.onNothing()
                else -> { AppLog.add("ears", "the phone's recogniser failed (code $error)"); events.onFailed(error) }
            }
        }
    }

    companion object {
        /** Google's Hindi recogniser understands Hinglish too; English alone gets Indian English. */
        fun languageFor(setting: String): String = if (setting == "english") "en-IN" else "hi-IN"
    }
}
