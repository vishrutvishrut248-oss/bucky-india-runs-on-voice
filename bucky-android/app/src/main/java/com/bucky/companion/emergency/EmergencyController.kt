package com.bucky.companion.emergency

import com.bucky.companion.core.Clock
import com.bucky.companion.net.AlertStarted
import com.bucky.companion.net.ApiException
import com.bucky.companion.net.Fix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Everything the emergency needs from the phone, as small interfaces: the real ones are in android/, the tests use fakes. */
interface SirenPort { fun start(); fun stop() }
interface HapticsPort { fun pulse() }
interface LocationPort {
    /** Starts reporting fixes (the best the phone can do, as often as it can). */
    fun start(onFix: (Fix) -> Unit)
    fun stop()
    fun lastFix(): Fix?
}
interface AlertPort {
    suspend fun start(clientId: String, kind: String, fix: Fix?, battery: Int?, message: String): AlertStarted
    suspend fun location(alertId: String, fix: Fix, battery: Int?)
    suspend fun resolve(alertId: String, status: String)
    /** False on "this phone only": there is no server, so there is nobody to tell. */
    fun hasServer(): Boolean = true
}
interface BatteryPort { fun percent(): Int? }
interface RecordStore {
    var record: EmergencyRecord?
    /** An "I am safe" that has not reached the server yet: the circle's sirens stop only when it does, so it is kept until it has. */
    var pendingResolve: Pair<String, String>?
}
interface EmergencyUi {
    fun changed(state: EmergencyState)
    fun say(line: Line)
}

/**
 * Runs [EmergencyMachine] against the phone. One event at a time (a lock), so the rules never see two things at once; the slow parts (finding the place, talking to the server) run beside it
 * and report back as events. Nothing here can end an emergency by itself: only the person (cancel, safe) or the clock (the countdown) moves it.
 */
class EmergencyController(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val siren: SirenPort,
    private val haptics: HapticsPort,
    private val location: LocationPort,
    private val alerts: AlertPort,
    private val battery: BatteryPort,
    private val store: RecordStore,
    private val ui: EmergencyUi,
    private val machine: EmergencyMachine = EmergencyMachine(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val tickMs: Long = 250,
    private val freshFixMs: Long = 30_000,
    private val lowBatteryPercent: Int = 5,
) {
    private val _state = MutableStateFlow<EmergencyState>(EmergencyState.Idle)
    val state: StateFlow<EmergencyState> get() = _state
    private val lock = Mutex()
    private var ticker: Job? = null
    private var retry: Job? = null
    @Volatile private var lastWordSent = false

    val running get() = _state.value.let { it !is EmergencyState.Idle && it !is EmergencyState.Over }

    fun start(source: Trigger, countdownSeconds: Int, silent: Boolean = false) = dispatch(EmergencyEvent.Start(source, newId(), countdownSeconds, clock.nowMs(), silent))
    fun cancel() = dispatch(EmergencyEvent.Cancel)
    fun safe() = dispatch(EmergencyEvent.Safe)
    fun acked(name: String, ack: String) = dispatch(EmergencyEvent.Acked(name, ack))
    fun dismiss() = dispatch(EmergencyEvent.Dismiss)

    /** After the app was killed in the middle of one: an alert that had been created goes on (location, siren); one that had not is sent now, with no countdown. */
    fun restore() {
        val r = store.record
        if (r != null && !running) {
            if (r.alertId != null) dispatch(EmergencyEvent.Restored(r.alertId, 0, location.lastFix(), clock.nowMs(), r.silent))
            else dispatch(EmergencyEvent.Start(Trigger.Button, r.clientId, 0, clock.nowMs(), r.silent))
        }
        store.pendingResolve?.let { (id, status) -> resolveUntilItWorks(id, status) }
    }

    /** A test: the circle gets a quiet, clearly labelled notification, no siren sounds anywhere, and nothing here moves. */
    suspend fun sendTest(): AlertStarted = alerts.start(newId(), "test", location.lastFix(), battery.percent(), "")

    fun dispatch(e: EmergencyEvent) {
        scope.launch { lock.withLock { apply(e) } }
    }

    private fun apply(e: EmergencyEvent) {
        val before = _state.value
        val step = machine.reduce(before, e)
        _state.value = step.state
        if (step.state != before) ui.changed(step.state)
        step.effects.forEach(::run)
        manageTicker(step.state)
    }

    private fun manageTicker(state: EmergencyState) {
        if (state is EmergencyState.Countdown) {
            if (ticker?.isActive != true) ticker = scope.launch { while (true) { delay(tickMs); dispatch(EmergencyEvent.Tick(clock.nowMs())) } }
        } else {
            ticker?.cancel(); ticker = null
        }
        if (state !is EmergencyState.Sending) { retry?.cancel(); retry = null }
    }

    private fun run(effect: EmergencyEffect) {
        when (effect) {
            EmergencyEffect.StartSiren -> siren.start()
            EmergencyEffect.StopSiren -> siren.stop()
            EmergencyEffect.Vibrate -> haptics.pulse()
            EmergencyEffect.StartLocationUpdates -> { lastWordSent = false; location.start { fix -> dispatch(EmergencyEvent.FixArrived(fix, clock.nowMs())); lastWordIfLow(fix) } }
            EmergencyEffect.StopLocationUpdates -> location.stop()
            is EmergencyEffect.RequestFix -> scope.launch {
                val fix = withTimeoutOrNull(effect.timeoutMs) {
                    var f = location.lastFix()?.takeIf { clock.nowMs() - it.atMs <= freshFixMs }
                    while (f == null) { delay(100); f = location.lastFix()?.takeIf { clock.nowMs() - it.atMs <= freshFixMs } }
                    f
                }
                dispatch(if (fix != null) EmergencyEvent.FixArrived(fix, clock.nowMs()) else EmergencyEvent.FixTimeout)
            }
            is EmergencyEffect.SendAlert -> scope.launch {
                if (!alerts.hasServer()) { dispatch(EmergencyEvent.AlertFailed(false, "this phone has no server", noServer = true)); return@launch }
                try {
                    val r = alerts.start(effect.clientId, "emergency", effect.fix, battery.percent(), "")
                    dispatch(EmergencyEvent.AlertCreated(r.alertId, r.notified, clock.nowMs()))
                } catch (e: ApiException) {
                    dispatch(EmergencyEvent.AlertFailed(e.retryable, e.message ?: ""))
                } catch (e: Exception) {
                    dispatch(EmergencyEvent.AlertFailed(true, e.message ?: ""))
                }
            }
            is EmergencyEffect.SendLocation -> scope.launch { try { alerts.location(effect.alertId, effect.fix, battery.percent()) } catch (e: Exception) { /* the next fix tries again */ } }
            is EmergencyEffect.Resolve -> {
                store.pendingResolve = effect.alertId to effect.status
                resolveUntilItWorks(effect.alertId, effect.status)
            }
            is EmergencyEffect.ScheduleRetry -> { retry?.cancel(); retry = scope.launch { delay(effect.afterMs); dispatch(EmergencyEvent.RetryDue) } }
            is EmergencyEffect.Say -> ui.say(effect.key)
            is EmergencyEffect.Save -> store.record = effect.record
        }
    }

    /**
     * The battery is nearly gone: the place goes to the circle now, without waiting for the next ten-second slot, so that the last thing they see is as fresh as it can be. Their screen
     * shows how long ago it was ("last seen 4 min ago, battery 3 %") once the updates stop. Once per emergency.
     */
    private fun lastWordIfLow(fix: Fix) {
        val st = _state.value as? EmergencyState.Active ?: return
        val percent = battery.percent() ?: return
        if (percent > lowBatteryPercent || lastWordSent) return
        lastWordSent = true
        scope.launch { try { alerts.location(st.alertId, fix, percent) } catch (e: Exception) { lastWordSent = false } }
    }

    private fun resolveUntilItWorks(alertId: String, status: String) {
        scope.launch {
            var attempt = 0
            while (true) {
                try {
                    alerts.resolve(alertId, status)
                    store.pendingResolve = null
                    return@launch
                } catch (e: ApiException) {
                    if (e.status == 404 || e.status == 401) { store.pendingResolve = null; return@launch }          // nothing to resolve any more, or no longer signed in: retrying cannot help
                } catch (e: Exception) {
                    // offline: try again
                }
                delay(machine.backoffMs(attempt++))
            }
        }
    }
}

/** When the service that keeps the phone awake for an emergency may stop. Starting one is asynchronous, so "nothing is happening yet" is not "nothing is happening": a service that stopped on its first look would end an emergency before it began. */
object WatchRule {
    const val GRACE_MS = 3_000L

    fun mayStop(state: EmergencyState, seenRunning: Boolean, sinceStartMs: Long): Boolean = state is EmergencyState.Idle && (seenRunning || sinceStartMs > GRACE_MS)
}
