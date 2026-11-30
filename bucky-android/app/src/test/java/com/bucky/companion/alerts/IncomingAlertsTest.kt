package com.bucky.companion.alerts

import com.bucky.companion.net.AlertView
import com.bucky.companion.net.Person
import com.bucky.companion.net.Place
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingAlertsTest {
    private fun started(id: String = "a_1", kind: String = "emergency") = JSONObject("""{"alert_id":"$id","kind":"$kind","sender":{"id":"u_1","handle":"asha","name":"Asha"},"message":"help","started_at":1800000000.5,
        "location":{"lat":18.52,"lon":73.85,"accuracy":9.5,"at":1800000000.0},"battery":41}""")

    @Test fun `an emergency is loud, a test is not`() {
        val p = IncomingParser()
        val e = p.parse(1, "alert_started", started()) as Incoming.Started
        assertTrue(e.loud)
        assertEquals("Asha", e.sender.name)
        assertEquals(18.52, e.place!!.lat, 0.0)
        assertEquals(41, e.battery)
        assertFalse((p.parse(2, "alert_started", started("a_2", "test")) as Incoming.Started).loud)
    }

    @Test fun `the same alert delivered by push and by the inbox sounds once`() {
        val p = IncomingParser()
        assertNotNull(p.parse(7, "alert_started", started()))
        assertNull("the same event id", p.parse(7, "alert_started", started()))
        assertNull("the same alert under another event id", p.parse(8, "alert_started", started()))
        assertNotNull(p.parse(9, "alert_started", started("a_other")))
    }

    @Test fun `a push is read like an inbox event`() {
        val p = IncomingParser()
        val data = mapOf("type" to "alert_started", "event_id" to "12", "payload" to started().toString())
        assertEquals("a_1", (p.parsePush(data) as Incoming.Started).alertId)
        assertNull(p.parsePush(data))                                                          // delivered again
        assertNull(p.parsePush(mapOf("type" to "alert_started", "payload" to "{broken")))
        assertNull(p.parsePush(emptyMap()))
    }

    @Test fun `a resolved alert is announced once, and other news is read`() {
        val p = IncomingParser()
        val resolved = JSONObject("""{"alert_id":"a_1","status":"safe","sender":{"id":"u_1","handle":"asha","name":"Asha"}}""")
        assertEquals("safe", (p.parse(3, "alert_resolved", resolved) as Incoming.Resolved).status)
        assertNull(p.parse(4, "alert_resolved", resolved))
        assertEquals("coming", (p.parse(5, "alert_ack", JSONObject("""{"alert_id":"a_1","by":{"id":"u_2","handle":"rahul","name":"Rahul"},"ack":"coming"}""")) as Incoming.Acked).ack)
        assertEquals(41L, (p.parse(6, "circle_request", JSONObject("""{"request_id":41,"from":{"id":"u_3","handle":"meera","name":"Meera"}}""")) as Incoming.Request).requestId)
        assertEquals("meera", (p.parse(7, "circle_accepted", JSONObject("""{"by":{"id":"u_3","handle":"meera","name":"Meera"}}""")) as Incoming.Accepted).by.handle)
        assertEquals("protecting", (p.parse(8, "circle_removed", JSONObject("""{"by":{"id":"u_3","handle":"meera","name":"Meera"},"role":"protecting"}""")) as Incoming.Removed).role)
        assertNull(p.parse(9, "something_new_in_a_later_version", JSONObject()))
        assertNull(p.parse(10, "alert_location", JSONObject("""{"alert_id":"a_1"}""")))                  // no place in it: nothing to show
    }

    @Test fun `the board follows an alert from start to safe`() {
        val board = AlertBoard()
        val p = IncomingParser()
        board.apply(p.parse(1, "alert_started", started())!!)
        assertTrue(board.hasActiveEmergency())
        board.apply(p.parse(2, "alert_location", JSONObject("""{"alert_id":"a_1","lat":18.6,"lon":73.9,"accuracy":5.0,"battery":39}"""))!!)
        val a = board.alerts.value["a_1"]!!
        assertEquals(18.6, a.location!!.lat, 0.0)
        assertEquals(39, a.battery)
        board.apply(Incoming.Resolved("a_1", "safe", Person("u_1", "asha", "Asha")))
        assertTrue(board.alerts.value.isEmpty())
        assertFalse(board.hasActiveEmergency())
    }

    @Test fun `a test alert is not an emergency on the board`() {
        val board = AlertBoard()
        board.apply(IncomingParser().parse(1, "alert_started", started("a_t", "test"))!!)
        assertEquals(1, board.alerts.value.size)
        assertFalse(board.hasActiveEmergency())
    }

    @Test fun `syncing replaces the board with what is really going on`() {
        val board = AlertBoard()
        board.apply(IncomingParser().parse(1, "alert_started", started("stale"))!!)
        val live = AlertView("a_9", "emergency", "active", Person("u_1", "asha", "Asha"), "", 1.0, 2.0, Place(1.0, 2.0, null, null), null, emptyList())
        val done = live.copy(id = "a_10", status = "safe")
        board.replace(listOf(live, done))
        assertEquals(setOf("a_9"), board.alerts.value.keys)
    }

    @Test fun `the memory of what was seen is bounded`() {
        val seen = MemorySeen(limit = 3)
        assertTrue(seen.firstTime("a")); assertTrue(seen.firstTime("b")); assertTrue(seen.firstTime("c"))
        assertFalse(seen.firstTime("a"))
        assertTrue(seen.firstTime("d"))
        assertTrue("the oldest was forgotten", seen.firstTime("a"))
    }
}
