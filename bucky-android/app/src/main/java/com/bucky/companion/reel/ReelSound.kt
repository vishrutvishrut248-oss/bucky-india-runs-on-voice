package com.bucky.companion.reel

import com.bucky.companion.data.AppLog
import com.bucky.companion.net.Heard
import com.bucky.companion.talk.ReelCard
import com.bucky.companion.talk.Sound
import com.bucky.companion.talk.Talk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reel playback audio is captured only after Android consent. The policy sends at most one short segment per Reel to the configured speech-to-text provider; the transcript is kept briefly for
 * the Reel card and local emoji classifier. If the person has not allowed capture, or Instagram/Android refuses it, visible caption text is used instead.
 */
class ReelSound(
    private val scope: CoroutineScope,
    private val talk: Talk,
    private val transcribe: suspend (ByteArray, String, String) -> Heard?,
    private val choices: () -> Pair<String, String>,                 // the person's language and their cloud choice
    private val allowed: () -> Boolean,
) {
    private val policy = ReelSoundPolicy()
    private val lock = Any()
    private var handle = ""
    private var caption = ""
    private var capturing = false
    private var first = CompletableDeferred<Unit>()

    private fun show() {
        val id = policy.reelId
        talk.reel(if (id == null) null else ReelCard(handle, caption, if (!allowed()) Sound.Off else policy.state, policy.transcript))
    }

    /** The Reel on the screen changed (null: it is not a Reel any more). */
    fun reelChanged(id: String?, handle: String = "", caption: String = "") {
        synchronized(lock) {
            if (id == policy.reelId) return
            this.handle = handle; this.caption = caption
            policy.reelChanged(id, capturing)
            first.complete(Unit)
            first = CompletableDeferred()
            show()
        }
    }

    /** The capture started or stopped. */
    fun capture(running: Boolean) = synchronized(lock) { capturing = running; policy.capturing(running); show() }

    fun blocked(why: String) = synchronized(lock) { AppLog.add("reelsound", "blocked: $why"); policy.blocked(); capturing = false; show() }

    /** One frame from the capture thread; the AudioRecord buffer is reused, so [validBytes] excludes its unused tail. */
    fun onAudio(frame: ByteArray, validBytes: Int = frame.size) {
        if (!allowed()) return
        val upload = synchronized(lock) {
            val before = policy.state
            val next = policy.onAudio(frame, validBytes)
            if (policy.state != before) show()                            // never publish a Talk/Compose update for every 20 ms audio frame
            next
        } ?: return
        scope.launch {
            val (lang, cloud) = choices()
            val heard = try {
                transcribe(upload.pcm, lang, cloud)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.add("reelsound", "not written down: ${e.message}")
                null
            }
            synchronized(lock) {
                if (heard == null) policy.onFailed(upload.reelId) else {
                    policy.onResult(upload.reelId, heard.kind, heard.text)
                    AppLog.add("reelsound", "${heard.kind}${if (heard.text.isNotEmpty()) ": \"${heard.text.take(60)}\"" else ""}")
                }
                if (upload.reelId == policy.reelId) first.complete(Unit)
                show()
            }
        }
    }

    /** What is said in this Reel so far, or "" (not allowed, not heard yet, only music). */
    fun transcriptFor(id: String): String = synchronized(lock) { if (allowed() && policy.reelId == id) policy.transcript else "" }

    /** Waits (at most [timeoutMs]) for the first stretch of this Reel to have been written down, so that the friend's first reaction can be about what is said in it. */
    suspend fun awaitFirst(id: String, timeoutMs: Long): Boolean {
        val wait = synchronized(lock) { if (!allowed() || !capturing || policy.reelId != id || policy.state == Sound.Speech) return policy.state == Sound.Speech; first }
        return withTimeoutOrNull(timeoutMs) { wait.await(); true } ?: false
    }
}
