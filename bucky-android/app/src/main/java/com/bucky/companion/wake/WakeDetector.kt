package com.bucky.companion.wake

import com.bucky.companion.core.Clock
import org.json.JSONObject

/** What the recogniser's grammar made of a stretch of speech. */
sealed interface WakeEvent {
    /** The friend's name was said: open the conversation. */
    data class Wake(val confidence: Double) : WakeEvent {
        /** So sure that the server need not check the name. */
        fun trusted(policy: WakePolicy) = confidence >= policy.trustWakeConf
    }

    /** The name, then "emergency", within three seconds, in this order. The one voice trigger that is always on. */
    data object EmergencyPair : WakeEvent

    /** A cry for help without the name ("bachao", "madad"): only if the person turned it on, and only when the recogniser is nearly sure. It starts the cancel countdown, never an instant alert. */
    data class HelpCall(val word: String, val confidence: Double) : WakeEvent

    /** "cancel": ends a countdown that has not sent anything yet. */
    data object Cancel : WakeEvent
}

/**
 * How sure the recogniser must be before each thing counts. This is the part with the least evidence behind it. Measured (docs/research/2026-11-26-open-questions.md, Vosk with a grammar,
 * synthetic speakers, no room noise): the name alone woke the app by mistake on about 4 % of everyday sentences and 16 % of look-alike words; a help word alone was far too trigger-happy
 * (25 %); the pair name-then-emergency had no false accept on 768 negatives. And on this build's own check with a robotic voice the true name scored 0.56 and the look-alike "baaki" 0.62:
 * the recogniser's confidence does not tell them apart. So the bar for waking is low (a missed wake is worse than a false one), a wake that is not very confident ([trustWakeConf]) is
 * checked by the server's much better recogniser before anything is answered (NameVerifier), a help call without the name is off unless asked for and then needs 0.95, and every number
 * here can be changed in Settings. None of it is measured on real people in real rooms.
 */
data class WakePolicy(
    val minWakeConf: Double = 0.50,
    val trustWakeConf: Double = 0.85,
    val minEmergencyConf: Double = 0.60,
    val minHelpConf: Double = 0.95,
    val minCancelConf: Double = 0.70,
    val pairWindowMs: Long = 3_000,
    val helpCallsEnabled: Boolean = false,
) {
    companion object {
        /** The three settings a person sees: how easily the name wakes it. */
        fun sensitivity(level: Int) = when (level) {
            0 -> WakePolicy(minWakeConf = 0.75, trustWakeConf = 0.90, minEmergencyConf = 0.75)
            2 -> WakePolicy(minWakeConf = 0.35, trustWakeConf = 0.85, minEmergencyConf = 0.45)
            else -> WakePolicy()
        }
    }
}

private data class Heard(val word: String, val conf: Double, val start: Double, val end: Double)

/**
 * Turns Vosk's JSON into events. Only *final* results are used: a partial result has no confidence, and the answer to "was that really the name?" is the whole point. With the grammar the
 * recogniser says nothing at all about speech that is not one of the words, so most results are empty.
 */
class WakeDetector(private val words: WakeWords, var policy: WakePolicy = WakePolicy(), private val clock: Clock = Clock.System) {
    private var nameAtMs = -1L

    fun reset() { nameAtMs = -1L }

    fun onResult(json: String): List<WakeEvent> {
        val heard = read(json)
        if (heard.isEmpty()) return emptyList()
        val now = clock.nowMs()
        val names = heard.filter { it.word in words.names && it.conf >= policy.minWakeConf }
        val emergency = heard.filter { it.word in words.emergency && it.conf >= policy.minEmergencyConf }
        val inOneBreath = names.any { n -> emergency.any { e -> e.start >= n.start && (e.end - n.start) * 1000 <= policy.pairWindowMs } }
        val acrossBreaths = names.isEmpty() && emergency.isNotEmpty() && nameAtMs >= 0 && now - nameAtMs <= policy.pairWindowMs
        if (inOneBreath || acrossBreaths) {
            nameAtMs = -1L
            return listOf(WakeEvent.EmergencyPair)
        }
        val out = ArrayList<WakeEvent>()
        if (names.isNotEmpty()) {
            nameAtMs = now
            out += WakeEvent.Wake(names.maxOf { it.conf })
        }
        if (policy.helpCallsEnabled) {
            heard.filter { (it.word in words.help || it.word in words.emergency) && it.conf >= policy.minHelpConf }.maxByOrNull { it.conf }?.let { out += WakeEvent.HelpCall(it.word, it.conf) }
        }
        if (heard.any { it.word in words.cancel && it.conf >= policy.minCancelConf }) out += WakeEvent.Cancel
        return out
    }

    private fun read(json: String): List<Heard> {
        val o = try { JSONObject(json) } catch (e: Exception) { return emptyList() }
        val result = o.optJSONArray("result")
        if (result != null) {
            return (0 until result.length()).mapNotNull { i ->
                val w = result.optJSONObject(i) ?: return@mapNotNull null
                val word = w.optString("word")
                if (word.isEmpty() || word == "[unk]") null else Heard(word, w.optDouble("conf", 1.0), w.optDouble("start", 0.0), w.optDouble("end", 0.0))
            }
        }
        // a recogniser that was not asked for word details: the text is all there is, and without a confidence only the name is believed (never a call for help)
        return o.optString("text").split(' ').filter { it.isNotEmpty() && it != "[unk]" }.mapIndexed { i, w -> Heard(w, if (w in words.names) policy.minWakeConf else 0.0, i.toDouble(), i + 0.5) }
    }
}
