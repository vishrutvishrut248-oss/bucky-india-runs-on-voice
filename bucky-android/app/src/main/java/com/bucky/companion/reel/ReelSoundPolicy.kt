package com.bucky.companion.reel

import com.bucky.companion.talk.Sound
import java.io.ByteArrayOutputStream

/**
 * What to do with the sound of the Reel that is on the screen, as it arrives from the capture in small frames (16 kHz, 16-bit, mono): keep it, and when enough has been heard of this Reel hand a
 * stretch of it over to be written down; never hand over silence; and keep what came back as the transcript of this Reel (and forget it when the Reel changes). Pure: the capture, the network and
 * the screen are somewhere else (ReelSound), so that every rule here is tested without a phone.
 *
 * At most one short stretch goes after [firstChunkS] seconds. A later Reel change resets the budget; the transcript is capped at [maxTranscript] characters.
 */
class ReelSoundPolicy(
    private val rate: Int = 16_000, private val firstChunkS: Double = 6.0, private val maxChunkS: Double = 8.0,
    private val maxTranscript: Int = 280, private val silentAfterS: Double = 5.0, private val maxUploadsPerReel: Int = 1,
) {
    class Upload(val reelId: String, val pcm: ByteArray, val seconds: Double)

    var reelId: String? = null; private set
    var state: Sound = Sound.Off; private set
    var transcript: String = ""; private set
    private val buffer = ByteArrayOutputStream()
    private var inFlight = false
    private var uploads = 0
    private var heardAnything = false
    private var quietSeconds = 0.0

    private val bytesPerSecond get() = rate * 2

    /** A new Reel came on screen (or the person left Instagram: null). Everything about the old one is forgotten. */
    fun reelChanged(id: String?, capturing: Boolean): Sound {
        reelId = id
        buffer.reset()
        transcript = ""
        inFlight = false
        uploads = 0
        heardAnything = false
        quietSeconds = 0.0
        state = if (id == null) Sound.Off else if (capturing) Sound.Waiting else Sound.NeedsPermission
        return state
    }

    fun capturing(on: Boolean) {
        if (reelId == null) return
        if (on) {
            if (state in setOf(Sound.NeedsPermission, Sound.Off, Sound.Blocked, Sound.Waiting)) state = Sound.Waiting
        } else {
            if (state in setOf(Sound.NeedsPermission, Sound.Off, Sound.Waiting, Sound.Hearing, Sound.Blocked)) {
                buffer.reset()                                               // discard an incomplete, never-uploaded sample when capture stops
                heardAnything = false
                quietSeconds = 0.0
                inFlight = false
                if (state != Sound.Blocked) state = Sound.NeedsPermission
            }
        }
    }

    /** The system or the app would not let the sound be captured: the person is told why the friend does not know what is said. */
    fun blocked(): Sound {
        if (reelId != null) {
            state = Sound.Blocked
            buffer.reset()
            heardAnything = false
            quietSeconds = 0.0
            inFlight = false
        }
        return state
    }

    /** One frame of the sound. [validBytes] lets AudioRecord's reusable buffer be consumed without a per-frame copy. */
    fun onAudio(frame: ByteArray, validBytes: Int = frame.size): Upload? {
        val id = reelId ?: return null
        if (state == Sound.Blocked || uploads >= maxUploadsPerReel) return null
        val size = (validBytes.coerceIn(0, frame.size) / 2) * 2             // PCM16: never count a partial sample or stale buffer tail
        if (size == 0) return null
        val frameS = size.toDouble() / bytesPerSecond
        val loud = hasSignal(frame, size)
        if (loud) { heardAnything = true; quietSeconds = 0.0 } else quietSeconds += frameS
        buffer.write(frame, 0, size)
        val seconds = buffer.size().toDouble() / bytesPerSecond
        if (!heardAnything && quietSeconds >= silentAfterS) {
            buffer.reset()                                                      // digital silence: nothing playing, or the app does not share it. It is never sent anywhere
            quietSeconds = 0.0
            if (transcript.isEmpty()) state = Sound.Silent
            return null
        }
        if (state == Sound.Waiting || state == Sound.Silent) if (loud) state = Sound.Hearing
        if (inFlight || !heardAnything) return null
        if (seconds < firstChunkS) return null
        val all = buffer.toByteArray()
        buffer.reset()
        val limit = (maxChunkS * bytesPerSecond).toInt()
        val chunk = if (all.size > limit) all.copyOfRange(all.size - limit, all.size) else all
        inFlight = true
        uploads++
        heardAnything = false
        quietSeconds = 0.0
        return Upload(id, chunk, chunk.size.toDouble() / bytesPerSecond)
    }

    /** What the server made of a stretch: "speech" with the words, "music", "silence" or "unclear". An answer about a Reel that is no longer on the screen is ignored. */
    fun onResult(forReel: String, kind: String, text: String): Sound {
        if (forReel != reelId) return state
        inFlight = false
        when (kind) {
            "speech" -> if (text.isNotBlank()) {
                transcript = (if (transcript.isEmpty()) text.trim() else "$transcript ${text.trim()}").let { if (it.length > maxTranscript) it.take(maxTranscript).substringBeforeLast(' ') else it }
                state = Sound.Speech
            }
            "music", "unclear" -> if (transcript.isEmpty()) state = Sound.Music
            "silence" -> if (transcript.isEmpty()) state = Sound.Silent
        }
        return state
    }

    /** The one permitted upload did not get through. Do not retry it on this Reel; a later Reel gets a fresh budget. */
    fun onFailed(forReel: String) { if (forReel == reelId) inFlight = false }

    private fun hasSignal(frame: ByteArray, size: Int): Boolean {
        var i = 0
        while (i + 1 < size) {
            val s = ((frame[i + 1].toInt() shl 8) or (frame[i].toInt() and 0xFF)).toShort().toInt()
            if (s > 64 || s < -64) return true
            i += 2
        }
        return false
    }
}
