package com.bucky.companion.voice

import com.bucky.companion.wake.NameHeard

/**
 * A conversation with the friend, as rules: the name is said, the server's ears start listening, a turn comes back as text, the harness answers one sentence at a time, the voice speaks them, and
 * if nothing more is said for a few seconds the conversation is over and the phone goes back to listening for the name only. Pure (state + event -> state + things to do): the interplay of
 * speaking, listening and interrupting is where voice assistants go wrong, so it is written down once and tested.
 *
 * While the friend speaks the microphone is not sent to the server (the phone's speaker would be heard as the person): the person interrupts by saying the name, or by tapping. With the echo
 * canceller on (Settings, "Talk over the friend") it is sent all the same and the person interrupts by speaking: see [Duplex].
 */
enum class Phase { Idle, Listening, Thinking, Speaking }

/** [verified]: the server has confirmed that the name was really said (or the spotter was sure, or the person tapped): until then the first thing heard must contain the name. */
data class SessionState(val phase: Phase = Phase.Idle, val deadlineMs: Long = 0, val turns: Int = 0, val verified: Boolean = true)

sealed interface SessionEvent {
    data class Wake(val nowMs: Long, val sure: Boolean = true) : SessionEvent
    data class SpeechStarted(val nowMs: Long) : SessionEvent
    data class Turn(val text: String, val nowMs: Long, val name: NameHeard = NameHeard.Yes) : SessionEvent
    data object ReplyStarted : SessionEvent
    data class ReplyFinished(val nowMs: Long) : SessionEvent
    data object ReplyFailed : SessionEvent
    data class Interrupt(val nowMs: Long) : SessionEvent
    /** The person spoke over the friend and the server heard it (talk over, with the echo canceller): the friend has stopped, and what the person is saying is already on its way up. */
    data class BargeIn(val nowMs: Long) : SessionEvent
    data class Tick(val nowMs: Long) : SessionEvent
    data object SocketLost : SessionEvent
    data object Stop : SessionEvent
}

sealed interface SessionEffect {
    data object OpenSocket : SessionEffect
    data object CloseSocket : SessionEffect
    /** Start sending the microphone to the server; [withLastSentence] also sends the sentence the name was said in, so that nothing has to be repeated. */
    data class SendMicrophone(val withLastSentence: Boolean) : SessionEffect
    data object MuteMicrophone : SessionEffect
    data class AskHarness(val text: String) : SessionEffect
    data object StopSpeaking : SessionEffect
    data class Say(val line: Fixed) : SessionEffect
}

enum class Fixed { Sorry, ConnectionLost, NoServer }

data class SessionStep(val state: SessionState, val effects: List<SessionEffect> = emptyList())

class SessionPolicy(private val firstTurnMs: Long = 10_000, private val talkingMs: Long = 30_000, private val followUpMs: Long = 8_000) {
    fun reduce(s: SessionState, e: SessionEvent): SessionStep = when (e) {
        is SessionEvent.Wake -> if (s.phase == Phase.Idle) SessionStep(SessionState(Phase.Listening, e.nowMs + firstTurnMs, 0, verified = e.sure), listOf(SessionEffect.OpenSocket, SessionEffect.SendMicrophone(true))) else SessionStep(s)
        is SessionEvent.SpeechStarted -> if (s.phase == Phase.Listening) SessionStep(s.copy(deadlineMs = e.nowMs + talkingMs)) else SessionStep(s)
        is SessionEvent.Turn -> turn(s, e)
        SessionEvent.ReplyStarted -> if (s.phase == Phase.Thinking) SessionStep(s.copy(phase = Phase.Speaking)) else SessionStep(s)
        is SessionEvent.ReplyFinished ->
            if (s.phase == Phase.Thinking || s.phase == Phase.Speaking) SessionStep(s.copy(phase = Phase.Listening, deadlineMs = e.nowMs + followUpMs), listOf(SessionEffect.SendMicrophone(false)))
            else SessionStep(s)
        SessionEvent.ReplyFailed -> if (s.phase == Phase.Thinking || s.phase == Phase.Speaking) SessionStep(SessionState(), listOf(SessionEffect.Say(Fixed.Sorry), SessionEffect.CloseSocket)) else SessionStep(s)
        is SessionEvent.Interrupt -> when (s.phase) {
            Phase.Thinking, Phase.Speaking -> SessionStep(s.copy(phase = Phase.Listening, deadlineMs = e.nowMs + firstTurnMs, verified = true), listOf(SessionEffect.StopSpeaking, SessionEffect.SendMicrophone(true)))
            Phase.Idle -> SessionStep(SessionState(Phase.Listening, e.nowMs + firstTurnMs, 0, verified = true), listOf(SessionEffect.OpenSocket, SessionEffect.SendMicrophone(true)))
            Phase.Listening -> SessionStep(s.copy(deadlineMs = e.nowMs + firstTurnMs))
        }
        is SessionEvent.BargeIn -> if (s.phase == Phase.Thinking || s.phase == Phase.Speaking) SessionStep(s.copy(phase = Phase.Listening, deadlineMs = e.nowMs + talkingMs, verified = true)) else SessionStep(s)
        is SessionEvent.Tick -> if (s.phase == Phase.Listening && e.nowMs >= s.deadlineMs) SessionStep(SessionState(), listOf(SessionEffect.MuteMicrophone, SessionEffect.CloseSocket)) else SessionStep(s)
        SessionEvent.SocketLost -> if (s.phase != Phase.Idle) SessionStep(SessionState(), listOf(SessionEffect.StopSpeaking, SessionEffect.Say(Fixed.ConnectionLost))) else SessionStep(s)
        SessionEvent.Stop -> if (s.phase != Phase.Idle) SessionStep(SessionState(), listOf(SessionEffect.StopSpeaking, SessionEffect.MuteMicrophone, SessionEffect.CloseSocket)) else SessionStep(s)
    }

    private fun turn(s: SessionState, e: SessionEvent.Turn): SessionStep {
        if (s.phase != Phase.Listening) return SessionStep(s)
        val text = e.text.trim()
        if (text.isEmpty()) return SessionStep(s)                                                          // the ears heard noise: keep waiting
        if (!s.verified && e.name == NameHeard.No) return SessionStep(SessionState(), listOf(SessionEffect.MuteMicrophone, SessionEffect.CloseSocket))     // the room was talking, not the person: nothing is answered
        if (e.name == NameHeard.OnlyName) return SessionStep(s.copy(deadlineMs = e.nowMs + firstTurnMs, verified = true))                                  // just the name: now say it
        if (Dismissal.isDismissal(text)) return SessionStep(SessionState(), listOf(SessionEffect.MuteMicrophone, SessionEffect.CloseSocket))
        return SessionStep(SessionState(Phase.Thinking, 0, s.turns + 1, verified = true), listOf(SessionEffect.MuteMicrophone, SessionEffect.AskHarness(text)))
    }
}

/**
 * Talk over the friend: with the phone's echo canceller on, the microphone keeps going to the server while the friend thinks and speaks, and the server stops the friend the moment the person
 * speaks (barge-in). Without it, the microphone is muted then (the friend's own voice would be heard as the person) and a tap or the name interrupts.
 */
object Duplex {
    fun keepMicOpen(phase: Phase, duplex: Boolean): Boolean = duplex && (phase == Phase.Thinking || phase == Phase.Speaking)
}

/** "bas", "thanks", "bye": the person is done, and the friend does not have to answer that with a paragraph. Only a whole short utterance counts: "bas ek minute" is not a goodbye. */
object Dismissal {
    private val words = setOf("bas", "thanks", "thank", "you", "shukriya", "dhanyavaad", "dhanyawad", "bye", "alvida", "stop", "nothing", "kuch", "nahi", "nahin", "no", "ok", "okay", "accha", "acha",
        "theek", "thik", "hai", "karo", "itna", "hi", "rehne", "rahne", "do", "chhod", "chhodo", "bhai", "yaar", "great", "cool", "done", "that's", "all", "thats", "enough", "good", "night", "see", "later", "tata")
    private val phrases = listOf("bas", "bas karo", "bas itna hi", "bas itna hi tha", "thanks", "thank you", "thanks bye", "thank you bye", "shukriya", "dhanyavaad", "dhanyawad", "bye", "bye bye", "alvida", "stop",
        "rehne do", "rahne do", "chhod do", "chhodo", "kuch nahi", "nothing", "no thanks", "ok bye", "okay bye", "ok thanks", "okay thanks", "ok bas", "okay bas", "accha bas", "accha theek hai bye", "that's all", "thats all",
        "that is all", "enough", "good night", "see you later", "tata", "ok thank you", "theek hai bas", "thik hai bas", "theek hai thanks", "theek hai bye", "thik hai bye")

    fun isDismissal(text: String): Boolean {
        val t = text.lowercase().replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty() || t.split(' ').size > 5) return false
        return t in phrases || (t.split(' ').all { it in words } && t.split(' ').any { it in setOf("bye", "thanks", "thank", "shukriya", "bas", "alvida", "tata", "stop") })
    }
}
