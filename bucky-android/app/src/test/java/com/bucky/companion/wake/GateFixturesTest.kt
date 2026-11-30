package com.bucky.companion.wake

import com.bucky.companion.voice.Dismissal
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** The phone's two checks and the server's copy of them (bucky_server/agent/gate.py) are tested against one list of cases, so that they cannot drift apart. */
class GateFixturesTest {
    private val fixtures = JSONObject(javaClass.getResourceAsStream("/gate_fixtures.json")!!.bufferedReader().readText())

    private fun strings(o: JSONObject, key: String) = (0 until o.getJSONArray(key).length()).map { o.getJSONArray(key).getString(it) }

    private fun expected(s: String) = when (s) { "yes" -> NameHeard.Yes; "no" -> NameHeard.No; else -> NameHeard.OnlyName }

    @Test fun `the name is found as the server finds it`() {
        val bucky = fixtures.getJSONObject("bucky")
        assertEquals(strings(bucky, "latin"), NameVerifier.forBucky().latinNames)
        assertEquals(strings(bucky, "devanagari"), NameVerifier.forBucky().devanagariNames)
        val v = NameVerifier.forBucky()
        val cases = fixtures.getJSONArray("names")
        for (i in 0 until cases.length()) { val c = cases.getJSONObject(i); assertEquals(c.getString("text"), expected(c.getString("expect")), v.check(c.getString("text"))) }
    }

    @Test fun `another name works the same way`() {
        val other = fixtures.getJSONObject("other_name")
        val v = NameVerifier(strings(other, "latin"), strings(other, "devanagari"))
        val cases = other.getJSONArray("cases")
        for (i in 0 until cases.length()) { val c = cases.getJSONObject(i); assertEquals(c.getString("text"), expected(c.getString("expect")), v.check(c.getString("text"))) }
    }

    @Test fun `a goodbye is a goodbye as the server hears it`() {
        val cases = fixtures.getJSONArray("dismissals")
        for (i in 0 until cases.length()) { val c = cases.getJSONObject(i); assertEquals(c.getString("text"), c.getBoolean("expect"), Dismissal.isDismissal(c.getString("text"))) }
    }
}
