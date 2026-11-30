package com.bucky.companion.emergency

import com.bucky.companion.net.Fix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyMachineTest {
    private val m = EmergencyMachine(updateEveryMs = 10_000, fixTimeoutMs = 4_000)
    private val fix = Fix(18.5204, 73.8567, 12.0, 1_000)

    private fun run(vararg events: EmergencyEvent, from: EmergencyState = EmergencyState.Idle): Pair<EmergencyState, List<EmergencyEffect>> {
        var s = from
        val all = ArrayList<EmergencyEffect>()
        for (e in events) { val step = m.reduce(s, e); s = step.state; all += step.effects }
        return s to all
    }

    private fun start(source: Trigger = Trigger.Voice, seconds: Int = 5, now: Long = 0) = EmergencyEvent.Start(source, "c1", seconds, now)

    @Test fun `the siren starts first and nobody is told yet`() {
        val (s, fx) = run(start())
        assertTrue(s is EmergencyState.Countdown)
        assertEquals(5_000L, (s as EmergencyState.Countdown).deadlineMs)
        assertTrue(EmergencyEffect.StartSiren in fx && EmergencyEffect.StartLocationUpdates in fx && EmergencyEffect.Vibrate in fx)
        assertTrue(fx.none { it is EmergencyEffect.SendAlert })
    }

    @Test fun `cancelling in the countdown tells nobody and stops the siren`() {
        val (s, fx) = run(start(), EmergencyEvent.Tick(2_000), EmergencyEvent.Cancel)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), s)
        assertTrue(EmergencyEffect.StopSiren in fx && EmergencyEffect.Say(Line.Cancelled) in fx)
        assertTrue(fx.none { it is EmergencyEffect.SendAlert })
        assertTrue(EmergencyEffect.Save(null) in fx)                                                           // nothing is left to resume
    }

    @Test fun `the countdown ends by itself and asks for the place`() {
        val (s, fx) = run(start(), EmergencyEvent.Tick(4_999))
        assertTrue(s is EmergencyState.Countdown)
        val (s2, fx2) = run(EmergencyEvent.Tick(5_000), from = s)
        assertTrue(s2 is EmergencyState.Sending && (s2 as EmergencyState.Sending).waitingForFix)
        assertEquals(listOf<EmergencyEffect>(EmergencyEffect.RequestFix(4_000)), fx2)
        assertTrue(fx.none { it is EmergencyEffect.RequestFix })
    }

    @Test fun `a countdown of zero sends at once`() {
        val (s, fx) = run(start(seconds = 0))
        assertTrue(s is EmergencyState.Sending)
        assertTrue(EmergencyEffect.StartSiren in fx && fx.any { it is EmergencyEffect.RequestFix })
    }

    @Test fun `a fix sends the alert with it, and a timeout sends it without`() {
        val sending = run(start(), EmergencyEvent.Tick(5_000)).first
        val (s, fx) = run(EmergencyEvent.FixArrived(fix, 5_100), from = sending)
        assertEquals(listOf<EmergencyEffect>(EmergencyEffect.SendAlert("c1", fix)), fx)
        assertTrue((s as EmergencyState.Sending).creating)
        val (_, fx2) = run(EmergencyEvent.FixTimeout, from = sending)
        assertEquals(listOf<EmergencyEffect>(EmergencyEffect.SendAlert("c1", null)), fx2)
        val (_, fx3) = run(EmergencyEvent.FixTimeout, from = s)                                                 // a late timeout after the fix did arrive changes nothing
        assertTrue(fx3.isEmpty())
    }

    @Test fun `the alert is created and the person is told how many were told`() {
        val sending = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100)).first
        val (s, fx) = run(EmergencyEvent.AlertCreated("a_1", 3, 5_300), from = sending)
        assertTrue(s is EmergencyState.Active && (s as EmergencyState.Active).alertId == "a_1" && s.notified == 3)
        assertTrue(EmergencyEffect.Say(Line.Told) in fx && EmergencyEffect.Save(EmergencyRecord("c1", "a_1", 5_300)) in fx)
        val (_, none) = run(EmergencyEvent.AlertCreated("a_2", 0, 5_300), from = sending)
        assertTrue(EmergencyEffect.Say(Line.NobodyInCircle) in none)                                            // the siren keeps sounding; the person is told the circle is empty
    }

    @Test fun `a failed send is tried again with a growing wait, for as long as it takes`() {
        var s: EmergencyState = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100)).first
        val waits = ArrayList<Long>()
        repeat(6) {
            val failed = m.reduce(s, EmergencyEvent.AlertFailed(true, "offline"))
            waits += failed.effects.filterIsInstance<EmergencyEffect.ScheduleRetry>().map { it.afterMs }
            val retry = m.reduce(failed.state, EmergencyEvent.RetryDue)
            assertTrue(retry.effects.single() is EmergencyEffect.SendAlert)
            s = retry.state
        }
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 15_000L, 15_000L, 15_000L), waits)
        val first = m.reduce(run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100)).first, EmergencyEvent.AlertFailed(true, "offline"))
        assertTrue(EmergencyEffect.Say(Line.Retrying) in first.effects)
        val signedOut = m.reduce(run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100)).first, EmergencyEvent.AlertFailed(false, "401"))
        assertTrue(EmergencyEffect.Say(Line.SignInAgain) in signedOut.effects)
    }

    @Test fun `a newer place is used for the next try`() {
        val sending = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100), EmergencyEvent.AlertFailed(true, "offline")).first
        val newer = Fix(18.6, 73.9, 8.0, 9_000)
        val s = run(EmergencyEvent.FixArrived(newer, 9_000), from = sending).first
        val (_, fx) = run(EmergencyEvent.RetryDue, from = s)
        assertEquals(listOf<EmergencyEffect>(EmergencyEffect.SendAlert("c1", newer)), fx)
    }

    @Test fun `location updates go out every ten seconds, not more`() {
        val active = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100), EmergencyEvent.AlertCreated("a_1", 2, 5_300)).first
        val f2 = Fix(1.0, 2.0, 5.0, 8_000)
        val (s1, fx1) = run(EmergencyEvent.FixArrived(f2, 8_000), from = active)
        assertTrue(fx1.isEmpty())                                                                              // 2.7 s after the last: kept, not sent
        val f3 = Fix(1.1, 2.1, 5.0, 15_400)
        val (s2, fx2) = run(EmergencyEvent.FixArrived(f3, 15_400), from = s1)
        assertEquals(listOf<EmergencyEffect>(EmergencyEffect.SendLocation("a_1", f3)), fx2)
        assertEquals(15_400L, (s2 as EmergencyState.Active).lastUpdateMs)
    }

    @Test fun `safe after sending ends it, resolves it and stops the siren`() {
        val active = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100), EmergencyEvent.AlertCreated("a_1", 2, 5_300)).first
        val (s, fx) = run(EmergencyEvent.Safe, from = active)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.Safe), s)
        assertTrue(EmergencyEffect.Resolve("a_1", "safe") in fx && EmergencyEffect.StopSiren in fx && EmergencyEffect.StopLocationUpdates in fx)
    }

    @Test fun `cancelling while the alert is on its way takes it back the moment it lands`() {
        val creating = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100)).first
        val (cancelled, fx) = run(EmergencyEvent.Cancel, from = creating)
        assertTrue((cancelled as EmergencyState.Sending).cancelRequested)
        assertTrue(fx.isEmpty())                                                                               // the siren goes on until we know where the request stands
        val (s, fx2) = run(EmergencyEvent.AlertCreated("a_1", 2, 5_400), from = cancelled)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.CancelledAfterSending), s)
        assertTrue(EmergencyEffect.Resolve("a_1", "cancelled") in fx2 && EmergencyEffect.StopSiren in fx2)
        val (s2, fx3) = run(EmergencyEvent.AlertFailed(true, "offline"), from = cancelled)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), s2)
        assertTrue(EmergencyEffect.StopSiren in fx3)
    }

    @Test fun `cancelling while waiting for the place, before anything was sent, just stops`() {
        val waiting = run(start(), EmergencyEvent.Tick(5_000)).first
        val (s, fx) = run(EmergencyEvent.Cancel, from = waiting)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), s)
        assertTrue(fx.none { it is EmergencyEffect.Resolve })
    }

    @Test fun `pressing it again does nothing while one is running`() {
        val (s, fx) = run(start(now = 0), start(Trigger.Button, now = 1_000, seconds = 3))
        assertEquals(5_000L, (s as EmergencyState.Countdown).deadlineMs)
        assertEquals(1, fx.count { it == EmergencyEffect.StartSiren })
    }

    @Test fun `after it is over a new one can start`() {
        val over = run(start(), EmergencyEvent.Cancel).first
        assertTrue(m.reduce(over, start(now = 50_000)).state is EmergencyState.Countdown)
        assertEquals(EmergencyState.Idle, m.reduce(over, EmergencyEvent.Dismiss).state)
    }

    @Test fun `acks are collected while it is active, and only then`() {
        val active = run(start(), EmergencyEvent.Tick(5_000), EmergencyEvent.FixArrived(fix, 5_100), EmergencyEvent.AlertCreated("a_1", 2, 5_300)).first
        val s = run(EmergencyEvent.Acked("Rahul", "coming"), EmergencyEvent.Acked("Meera", "seen"), from = active).first as EmergencyState.Active
        assertEquals(mapOf("Rahul" to "coming", "Meera" to "seen"), s.acks)
        assertEquals(EmergencyState.Idle, run(EmergencyEvent.Acked("X", "seen")).first)
    }

    @Test fun `an emergency that was running when the app died goes on`() {
        val (s, fx) = run(EmergencyEvent.Restored("a_9", 2, fix, 100_000))
        assertTrue(s is EmergencyState.Active && (s as EmergencyState.Active).alertId == "a_9")
        assertTrue(EmergencyEffect.StartLocationUpdates in fx && EmergencyEffect.StartSiren in fx)
    }

    @Test fun `no effect can call or text anybody`() {
        val names = EmergencyEffect::class.java.declaredClasses.map { it.simpleName }
        assertTrue(names.size >= 10)
        assertFalse(names.any { it.contains("Call", true) || it.contains("Sms", true) || it.contains("Text", true) || it.contains("Police", true) })
    }

    @Test fun `the service that keeps the phone awake does not stop before the emergency has registered`() {
        assertFalse("idle on the very first look: the start has not landed yet", WatchRule.mayStop(EmergencyState.Idle, seenRunning = false, sinceStartMs = 100))
        assertTrue("idle after it was running: it is over", WatchRule.mayStop(EmergencyState.Idle, seenRunning = true, sinceStartMs = 100))
        assertTrue("idle for good three seconds after a start that never landed", WatchRule.mayStop(EmergencyState.Idle, seenRunning = false, sinceStartMs = 3_500))
        assertFalse(WatchRule.mayStop(EmergencyState.Countdown(1, Trigger.Button, "c"), seenRunning = true, sinceStartMs = 99_000))
    }
}
