package com.bucky.companion.emergency

import com.bucky.companion.net.Fix

/**
 * An emergency, as rules and nothing else. No language model, no network, no Android in this file: the person says "Bucky emergency" or presses the button, a siren sounds on their own phone,
 * and unless they cancel within a few seconds the people in their circle are told. It is written as a pure function (state + event -> new state + things to do) so that every path of it can be
 * tested by hand, including the ones that only happen when the connection is bad.
 *
 * What it never does: call anybody, send a text to anybody, or tell anybody outside the circle. There is no effect for it.
 *
 * A **silent** emergency (Settings, "Silent emergency") is the same in every way except that this phone makes no siren: a siren can make a dangerous situation worse, and the circle is told just the same.
 */
enum class Trigger { Voice, Button, HelpCall, Harness, Shake, Tile }

sealed interface EmergencyState {
    data object Idle : EmergencyState

    /** The siren is sounding and nobody has been told yet: the person can still cancel. */
    data class Countdown(val deadlineMs: Long, val source: Trigger, val clientId: String, val silent: Boolean = false) : EmergencyState

    /** The countdown is over: finding the place and telling the circle, again and again until it works. */
    data class Sending(val clientId: String, val source: Trigger, val fix: Fix?, val attempts: Int, val waitingForFix: Boolean, val creating: Boolean, val cancelRequested: Boolean,
                       val silent: Boolean = false, val noServer: Boolean = false) : EmergencyState

    /** The circle has been told. [acks] is who has said they have seen it (name to "seen" or "coming"). */
    data class Active(val alertId: String, val notified: Int, val fix: Fix?, val lastUpdateMs: Long, val acks: Map<String, String>, val silent: Boolean = false) : EmergencyState

    data class Over(val result: Result) : EmergencyState {
        enum class Result { CancelledBeforeSending, CancelledAfterSending, Safe }
    }
}

sealed interface EmergencyEvent {
    data class Start(val source: Trigger, val clientId: String, val countdownSeconds: Int, val nowMs: Long, val silent: Boolean = false) : EmergencyEvent
    data class Tick(val nowMs: Long) : EmergencyEvent
    data object Cancel : EmergencyEvent
    data object Safe : EmergencyEvent
    data class FixArrived(val fix: Fix, val nowMs: Long) : EmergencyEvent
    data object FixTimeout : EmergencyEvent
    data class AlertCreated(val alertId: String, val notified: Int, val nowMs: Long) : EmergencyEvent
    /** [noServer]: this phone has no server at all ("this phone only"): there is nobody to tell, so it is said once and not retried. */
    data class AlertFailed(val retryable: Boolean, val detail: String, val noServer: Boolean = false) : EmergencyEvent
    data object RetryDue : EmergencyEvent
    data class Acked(val name: String, val ack: String) : EmergencyEvent
    data class Restored(val alertId: String, val notified: Int, val fix: Fix?, val nowMs: Long, val silent: Boolean = false) : EmergencyEvent
    data object Dismiss : EmergencyEvent
}

sealed interface EmergencyEffect {
    data object StartSiren : EmergencyEffect
    data object StopSiren : EmergencyEffect
    data object Vibrate : EmergencyEffect
    data object StartLocationUpdates : EmergencyEffect
    data object StopLocationUpdates : EmergencyEffect
    data class RequestFix(val timeoutMs: Long) : EmergencyEffect
    data class SendAlert(val clientId: String, val fix: Fix?) : EmergencyEffect
    data class SendLocation(val alertId: String, val fix: Fix) : EmergencyEffect
    data class Resolve(val alertId: String, val status: String) : EmergencyEffect
    data class ScheduleRetry(val afterMs: Long) : EmergencyEffect
    data class Say(val key: Line) : EmergencyEffect
    data class Save(val record: EmergencyRecord?) : EmergencyEffect
}

/** What the person is told. A key, not a sentence: the screens and the voice choose the words (and the language). */
enum class Line { Cancelled, CancelledAfterSending, NobodyInCircle, Retrying, Told, Safe, SignInAgain, NoServer }

/** The part of an emergency that must survive the app being killed: who it is, and how far it got. */
data class EmergencyRecord(val clientId: String, val alertId: String?, val startedAtMs: Long, val silent: Boolean = false)

data class Step(val state: EmergencyState, val effects: List<EmergencyEffect> = emptyList())

class EmergencyMachine(private val updateEveryMs: Long = 10_000, private val fixTimeoutMs: Long = 4_000) {
    fun backoffMs(attempts: Int): Long = minOf(15_000L, 2_000L shl minOf(attempts, 3))          // the wait after the n-th failure (n from 0): 2 s, 4 s, 8 s, 15 s, 15 s ... for as long as it takes

    fun reduce(s: EmergencyState, e: EmergencyEvent): Step = when (e) {
        is EmergencyEvent.Start -> start(s, e)
        is EmergencyEvent.Tick -> if (s is EmergencyState.Countdown && e.nowMs >= s.deadlineMs) sending(s.clientId, s.source, null, s.silent) else Step(s)
        EmergencyEvent.Cancel -> cancel(s)
        EmergencyEvent.Safe -> cancel(s)
        is EmergencyEvent.FixArrived -> fix(s, e)
        EmergencyEvent.FixTimeout -> if (s is EmergencyState.Sending && s.waitingForFix) Step(s.copy(waitingForFix = false, creating = true), listOf(EmergencyEffect.SendAlert(s.clientId, null))) else Step(s)
        is EmergencyEvent.AlertCreated -> created(s, e)
        is EmergencyEvent.AlertFailed -> failed(s, e)
        EmergencyEvent.RetryDue -> if (s is EmergencyState.Sending && !s.creating && !s.cancelRequested) Step(s.copy(creating = true), listOf(EmergencyEffect.SendAlert(s.clientId, s.fix))) else Step(s)
        is EmergencyEvent.Acked -> if (s is EmergencyState.Active) Step(s.copy(acks = s.acks + (e.name to e.ack))) else Step(s)
        is EmergencyEvent.Restored -> if (s is EmergencyState.Idle || s is EmergencyState.Over) Step(
            EmergencyState.Active(e.alertId, e.notified, e.fix, e.nowMs, emptyMap(), e.silent), listOfNotNull(EmergencyEffect.StartLocationUpdates, EmergencyEffect.StartSiren.takeUnless { e.silent }),
        ) else Step(s)
        EmergencyEvent.Dismiss -> if (s is EmergencyState.Over) Step(EmergencyState.Idle) else Step(s)
    }

    private fun start(s: EmergencyState, e: EmergencyEvent.Start): Step {
        if (s !is EmergencyState.Idle && s !is EmergencyState.Over) return Step(s)                         // already running: pressing it again changes nothing
        val record = EmergencyEffect.Save(EmergencyRecord(e.clientId, null, e.nowMs, e.silent))
        val loud = listOfNotNull(EmergencyEffect.StartSiren.takeUnless { e.silent }, EmergencyEffect.Vibrate, EmergencyEffect.StartLocationUpdates, record)   // the siren starts first (unless silent), and the place is being found already
        if (e.countdownSeconds <= 0) {
            val sending = sending(e.clientId, e.source, null, e.silent)
            return Step(sending.state, loud + sending.effects)
        }
        return Step(EmergencyState.Countdown(e.nowMs + e.countdownSeconds * 1000L, e.source, e.clientId, e.silent), loud)
    }

    private fun sending(clientId: String, source: Trigger, fix: Fix?, silent: Boolean) =
        Step(EmergencyState.Sending(clientId, source, fix, 0, waitingForFix = true, creating = false, cancelRequested = false, silent = silent), listOf(EmergencyEffect.RequestFix(fixTimeoutMs)))

    private fun cancel(s: EmergencyState): Step {
        val stop = listOf(EmergencyEffect.StopSiren, EmergencyEffect.StopLocationUpdates, EmergencyEffect.Save(null))
        return when (s) {
            is EmergencyState.Countdown -> Step(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), stop + EmergencyEffect.Say(Line.Cancelled))
            is EmergencyState.Sending ->
                if (s.creating) Step(s.copy(cancelRequested = true))                                       // a request is on its way: when it lands, it is taken back at once
                else Step(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), stop + EmergencyEffect.Say(Line.Cancelled))
            is EmergencyState.Active -> Step(EmergencyState.Over(EmergencyState.Over.Result.Safe), listOf(EmergencyEffect.Resolve(s.alertId, "safe")) + stop + EmergencyEffect.Say(Line.Safe))
            else -> Step(s)
        }
    }

    private fun fix(s: EmergencyState, e: EmergencyEvent.FixArrived): Step = when {
        s is EmergencyState.Sending && s.waitingForFix -> Step(s.copy(fix = e.fix, waitingForFix = false, creating = true), listOf(EmergencyEffect.SendAlert(s.clientId, e.fix)))
        s is EmergencyState.Sending -> Step(s.copy(fix = e.fix))                                         // kept for the next try
        s is EmergencyState.Active && e.nowMs - s.lastUpdateMs >= updateEveryMs -> Step(s.copy(fix = e.fix, lastUpdateMs = e.nowMs), listOf(EmergencyEffect.SendLocation(s.alertId, e.fix)))
        s is EmergencyState.Active -> Step(s.copy(fix = e.fix))
        else -> Step(s)
    }

    private fun created(s: EmergencyState, e: EmergencyEvent.AlertCreated): Step {
        if (s !is EmergencyState.Sending) return Step(s)
        if (s.cancelRequested) {
            return Step(EmergencyState.Over(EmergencyState.Over.Result.CancelledAfterSending),
                listOf(EmergencyEffect.Resolve(e.alertId, "cancelled"), EmergencyEffect.StopSiren, EmergencyEffect.StopLocationUpdates, EmergencyEffect.Save(null), EmergencyEffect.Say(Line.CancelledAfterSending)))
        }
        val say = EmergencyEffect.Say(if (e.notified == 0) Line.NobodyInCircle else Line.Told)
        return Step(EmergencyState.Active(e.alertId, e.notified, s.fix, e.nowMs, emptyMap(), s.silent), listOf(EmergencyEffect.Save(EmergencyRecord(s.clientId, e.alertId, e.nowMs, s.silent)), say))
    }

    private fun failed(s: EmergencyState, e: EmergencyEvent.AlertFailed): Step {
        if (s !is EmergencyState.Sending) return Step(s)
        if (s.cancelRequested) {
            return Step(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), listOf(EmergencyEffect.StopSiren, EmergencyEffect.StopLocationUpdates, EmergencyEffect.Save(null), EmergencyEffect.Say(Line.Cancelled)))
        }
        if (e.noServer) return Step(s.copy(attempts = s.attempts + 1, creating = false, noServer = true), if (s.noServer) emptyList() else listOf(EmergencyEffect.Say(Line.NoServer)))   // nobody to tell: the siren goes on until the person stops it
        val next = s.copy(attempts = s.attempts + 1, creating = false)
        val say = if (s.attempts == 0) listOf(EmergencyEffect.Say(if (!e.retryable) Line.SignInAgain else Line.Retrying)) else emptyList()
        return Step(next, say + EmergencyEffect.ScheduleRetry(backoffMs(s.attempts)))
    }
}
