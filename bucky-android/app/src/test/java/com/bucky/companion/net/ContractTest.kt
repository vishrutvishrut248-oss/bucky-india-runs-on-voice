package com.bucky.companion.net

import com.bucky.companion.alerts.Incoming
import com.bucky.companion.alerts.IncomingParser
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The Kotlin client against the real Python server (bucky_server), not a mock: the contract between the two. Skipped unless BUCKY_TEST_SERVER is the address of a server started with
 * `python3 -m bucky_server --port N --signup-code letmein --no-harness --db <a fresh file>`; `docs/real-build.md` has the one-line way to run it.
 */
class ContractTest {
    private val base = System.getenv("BUCKY_TEST_SERVER").orEmpty()
    private val suffix = (System.nanoTime() % 100000).toString()

    private suspend fun person(handle: String): Pair<ApiClient, CircleApi> {
        val anon = ApiClient(base)
        val r = CircleApi(anon).register("$handle$suffix", handle.replaceFirstChar { it.uppercase() }, (System.getenv("BUCKY_TEST_SIGNUP") ?: "letmein"))
        val client = ApiClient(base, r.token)
        return client to CircleApi(client)
    }

    @Test fun `asking, accepting, an emergency, a sighting, and safe`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER", base.isNotEmpty())
        val (_, asha) = person("asha")
        val (_, rahul) = person("rahul")
        assertTrue(CircleApi(ApiClient(base)).health().circle)

        val asked = asha.requestAdd("@rahul$suffix")
        assertEquals("rahul$suffix", asked.handle)
        val incoming = rahul.circle().incoming.single()
        assertEquals("asha$suffix", incoming.person.handle)
        rahul.respond(incoming.requestId, "accept")
        assertEquals("rahul$suffix", asha.circle().guardians.single().person.handle)

        val cursor = rahul.state().cursor
        val waiting = async { rahul.inbox(cursor, 20) }                                               // Rahul's phone is waiting for news, as a phone with the app open is
        delay(300)
        val started = asha.startAlert("client-$suffix", "emergency", Fix(18.5204, 73.8567, 12.0, System.currentTimeMillis()), 55)
        assertEquals(1, started.notified)
        assertEquals("rahul$suffix", started.guardians.single().handle)
        val retried = asha.startAlert("client-$suffix", "emergency", null, null)                       // the same alert sent again: still one
        assertTrue(retried.duplicate)
        assertEquals(started.alertId, retried.alertId)

        val box = waiting.await()
        val news = IncomingParser().parse(box.events.first().id, box.events.first().type, box.events.first().data) as Incoming.Started
        assertEquals(started.alertId, news.alertId)
        assertTrue(news.loud)
        assertEquals("Asha", news.sender.name)
        assertEquals(18.5204, news.place!!.lat, 0.0)
        assertEquals(55, news.battery)
        assertEquals(1, rahul.state().alerts.incoming.size)                                            // an app that opens later still learns about it

        rahul.ack(started.alertId, "coming")
        delay(1_100)
        asha.sendLocation(started.alertId, Fix(18.53, 73.86, 8.0, System.currentTimeMillis()), 54)
        val view = rahul.alert(started.alertId)
        assertEquals(18.53, view.location!!.lat, 0.0)
        assertEquals("coming", asha.alert(started.alertId).recipients.single().ack)
        assertNotNull(asha.state().alerts.mine)

        asha.resolve(started.alertId, "safe")
        assertEquals("safe", rahul.alert(started.alertId).status)
        assertTrue(rahul.state().alerts.incoming.isEmpty())
        val last = rahul.inbox(0, 0).events.map { it.type }
        assertTrue("alert_resolved" in last && "alert_location" in last && "circle_request" in last)

        rahul.leave(asha.state().me.id)
        assertTrue(asha.circle().guardians.isEmpty())
    }

    @Test fun `a person who is not signed in gets a code, not a crash`() = runBlocking {
        assumeTrue("no BUCKY_TEST_SERVER", base.isNotEmpty())
        try { CircleApi(ApiClient(base, "u_0000000000000000.nope")).state(); throw AssertionError("should have been refused") } catch (e: ApiException) { assertEquals("unauthorized", e.code) }
    }
}
