package com.bucky.companion.emergency

import com.bucky.companion.core.Clock
import com.bucky.companion.net.AlertStarted
import com.bucky.companion.net.ApiException
import com.bucky.companion.net.Fix
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE = 1_800_000_000_000L

@OptIn(ExperimentalCoroutinesApi::class)
class EmergencyControllerTest {
    class Phone {
        val events = ArrayList<String>()
        var fix: Fix? = null
        var onFix: ((Fix) -> Unit)? = null
        var startFailures = 0                      // how many times telling the server fails (offline) before it works
        var resolveFailures = 0
        var resolveStatus = 0                      // an HTTP status to fail with instead (404 ...), 0 for a network error
        val started = ArrayList<List<Any?>>()
        val located = ArrayList<Pair<String, Fix>>()
        val resolved = ArrayList<Pair<String, String>>()
        var record: EmergencyRecord? = null
        var pending: Pair<String, String>? = null
        val lines = ArrayList<Line>()
        val states = ArrayList<EmergencyState>()
        var notified = 2
        var ids = 0
    }

    private fun build(scope: TestScope, phone: Phone): EmergencyController {
        val clock = Clock { BASE + scope.testScheduler.currentTime }
        return EmergencyController(
            scope = scope.backgroundScope, clock = clock,
            siren = object : SirenPort { override fun start() { phone.events += "siren on" }; override fun stop() { phone.events += "siren off" } },
            haptics = object : HapticsPort { override fun pulse() { phone.events += "vibrate" } },
            location = object : LocationPort {
                override fun start(onFix: (Fix) -> Unit) { phone.onFix = onFix; phone.events += "gps on" }
                override fun stop() { phone.onFix = null; phone.events += "gps off" }
                override fun lastFix() = phone.fix
            },
            alerts = object : AlertPort {
                override suspend fun start(clientId: String, kind: String, fix: Fix?, battery: Int?, message: String): AlertStarted {
                    phone.started += listOf(clientId, kind, fix, battery)
                    if (phone.startFailures > 0) { phone.startFailures--; throw ApiException(0, "network", "offline") }
                    return AlertStarted("a_${++phone.ids}", phone.notified, false, emptyList())
                }
                override suspend fun location(alertId: String, fix: Fix, battery: Int?) { phone.located += alertId to fix }
                override suspend fun resolve(alertId: String, status: String) {
                    if (phone.resolveFailures > 0) { phone.resolveFailures--; throw ApiException(phone.resolveStatus, "x", "failed") }
                    phone.resolved += alertId to status
                }
            },
            battery = object : BatteryPort { override fun percent() = 63 },
            store = object : RecordStore {
                override var record: EmergencyRecord? get() = phone.record; set(v) { phone.record = v }
                override var pendingResolve: Pair<String, String>? get() = phone.pending; set(v) { phone.pending = v }
            },
            ui = object : EmergencyUi { override fun changed(state: EmergencyState) { phone.states += state }; override fun say(line: Line) { phone.lines += line } },
            newId = { "client-1" },
        )
    }

    private fun place(scope: TestScope, lat: Double = 18.52) = Fix(lat, 73.85, 9.0, BASE + scope.testScheduler.currentTime)

    @Test fun `from the word to the circle being told, and back to safe`() = runTest {
        val p = Phone(); p.fix = place(this)
        val c = build(this, p)
        c.start(Trigger.Voice, 5)
        runCurrent()
        assertEquals(listOf("siren on", "vibrate", "gps on"), p.events)                                          // the siren is first
        assertTrue(c.state.value is EmergencyState.Countdown)
        assertTrue(p.started.isEmpty())
        advanceTimeBy(4_500); runCurrent()
        assertTrue("nobody is told before the countdown is over", p.started.isEmpty())
        advanceTimeBy(1_000); runCurrent()
        assertEquals(listOf<List<Any?>>(listOf("client-1", "emergency", p.fix, 63)), p.started)
        val active = c.state.value as EmergencyState.Active
        assertEquals(2, active.notified)
        assertTrue(Line.Told in p.lines)
        p.fix = place(this, 18.53); p.onFix!!(p.fix!!); runCurrent()                                              // a new place 0 s after: too soon to send
        assertTrue(p.located.isEmpty())
        advanceTimeBy(10_000); p.fix = place(this, 18.54); p.onFix!!(p.fix!!); runCurrent()
        assertEquals(listOf("a_1"), p.located.map { it.first })
        c.safe(); runCurrent()
        assertEquals(listOf("a_1" to "safe"), p.resolved)
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.Safe), c.state.value)
        assertTrue("siren off" in p.events && "gps off" in p.events)
        assertNull(p.record)
        assertNull(p.pending)
    }

    @Test fun `cancelled in time, nobody is told`() = runTest {
        val p = Phone(); p.fix = place(this)
        val c = build(this, p)
        c.start(Trigger.Button, 5); runCurrent()
        advanceTimeBy(2_000); runCurrent()
        c.cancel(); runCurrent()
        advanceTimeBy(10_000); runCurrent()
        assertTrue(p.started.isEmpty())
        assertEquals(EmergencyState.Over(EmergencyState.Over.Result.CancelledBeforeSending), c.state.value)
        assertTrue("siren off" in p.events)
        assertTrue(Line.Cancelled in p.lines)
    }

    @Test fun `with no connection it keeps trying, the siren keeps sounding and it says so`() = runTest {
        val p = Phone(); p.fix = place(this); p.startFailures = 3
        val c = build(this, p)
        c.start(Trigger.Voice, 0); runCurrent()
        assertEquals(1, p.started.size)
        advanceTimeBy(2_100); runCurrent(); assertEquals(2, p.started.size)
        advanceTimeBy(4_100); runCurrent(); assertEquals(3, p.started.size)
        advanceTimeBy(8_100); runCurrent(); assertEquals(4, p.started.size)
        assertTrue(c.state.value is EmergencyState.Active)
        assertEquals(1, p.lines.count { it == Line.Retrying })
        assertTrue("siren off" !in p.events)
        assertEquals(listOf("client-1"), p.started.map { it[0] }.distinct())                                    // the same alert every time: the server is told once
    }

    @Test fun `without a place the alert still goes, after four seconds`() = runTest {
        val p = Phone()
        val c = build(this, p)
        c.start(Trigger.Voice, 0); runCurrent()
        advanceTimeBy(3_900); runCurrent()
        assertTrue(p.started.isEmpty())
        advanceTimeBy(300); runCurrent()
        assertEquals(1, p.started.size)
        assertNull(p.started[0][2])
        assertTrue(c.state.value is EmergencyState.Active)
    }

    @Test fun `the circle's sirens stop even if the safe message has to be retried`() = runTest {
        val p = Phone(); p.fix = place(this); p.resolveFailures = 2
        val c = build(this, p)
        c.start(Trigger.Voice, 0); runCurrent()
        c.safe(); runCurrent()
        assertTrue(p.resolved.isEmpty())
        assertEquals("a_1" to "safe", p.pending)                                                                 // kept, in case the app dies before it gets through
        advanceTimeBy(2_100); runCurrent()
        advanceTimeBy(4_100); runCurrent()
        assertEquals(listOf("a_1" to "safe"), p.resolved)
        assertNull(p.pending)
    }

    @Test fun `a resolve that the server says does not exist is not retried for ever`() = runTest {
        val p = Phone(); p.fix = place(this); p.resolveFailures = 99; p.resolveStatus = 404
        val c = build(this, p)
        c.start(Trigger.Voice, 0); runCurrent()
        c.safe(); runCurrent()
        advanceTimeBy(60_000); runCurrent()
        assertNull(p.pending)
        assertTrue(p.resolved.isEmpty())
    }

    @Test fun `after the app was killed, an alert that had been created goes on`() = runTest {
        val p = Phone(); p.fix = place(this); p.record = EmergencyRecord("client-1", "a_7", BASE)
        val c = build(this, p)
        c.restore(); runCurrent()
        assertEquals("a_7", (c.state.value as EmergencyState.Active).alertId)
        assertTrue("siren on" in p.events && "gps on" in p.events)
        assertTrue(p.started.isEmpty())
    }

    @Test fun `after the app was killed, one that had not been sent yet is sent at once`() = runTest {
        val p = Phone(); p.fix = place(this); p.record = EmergencyRecord("client-9", null, BASE)
        val c = build(this, p)
        c.restore(); runCurrent()
        assertEquals("client-9", p.started.single()[0])
    }

    @Test fun `an unsent safe from before is retried when the app starts again`() = runTest {
        val p = Phone(); p.pending = "a_3" to "safe"
        val c = build(this, p)
        c.restore(); runCurrent()
        assertEquals(listOf("a_3" to "safe"), p.resolved)
    }

    @Test fun `a test goes to the circle quietly with no siren and no countdown`() = runTest {
        val p = Phone(); p.fix = place(this)
        val c = build(this, p)
        val started = c.sendTest()
        assertEquals("test", p.started.single()[1])
        assertEquals("a_1", started.alertId)
        assertTrue(p.events.isEmpty())
        assertEquals(EmergencyState.Idle, c.state.value)
    }
}
