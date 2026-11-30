package com.bucky.companion.wake

import com.bucky.companion.core.ManualClock
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeDetectorTest {
    private val clock = ManualClock()
    private fun detector(policy: WakePolicy = WakePolicy()) = WakeDetector(WakeWords.Bucky, policy, clock)

    private fun result(vararg words: Triple<String, Double, Pair<Double, Double>>): String = JSONObject()
        .put("result", JSONArray().also { a -> words.forEach { (w, c, t) -> a.put(JSONObject().put("word", w).put("conf", c).put("start", t.first).put("end", t.second)) } })
        .put("text", words.joinToString(" ") { it.first }).toString()

    private fun w(word: String, conf: Double, start: Double, end: Double) = Triple(word, conf, start to end)

    @Test fun `the name wakes it, if the recogniser is at least half sure, and a sure wake is trusted`() {
        assertEquals(listOf<WakeEvent>(WakeEvent.Wake(0.93)), detector().onResult(result(w("बकी", 0.93, 0.5, 0.9))))
        val unsure = detector().onResult(result(w("बकी", 0.6, 0.5, 0.9))).single() as WakeEvent.Wake
        assertFalse("not sure enough to skip the server's check", unsure.trusted(WakePolicy()))
        assertTrue((detector().onResult(result(w("बकी", 0.93, 0.5, 0.9))).single() as WakeEvent.Wake).trusted(WakePolicy()))
        assertTrue(detector().onResult(result(w("बकी", 0.4, 0.5, 0.9))).isEmpty())
        assertTrue("a careful setting asks for more", detector(WakePolicy.sensitivity(0)).onResult(result(w("बकी", 0.6, 0.5, 0.9))).isEmpty())
        assertTrue("an eager one for less", detector(WakePolicy.sensitivity(2)).onResult(result(w("बकी", 0.4, 0.5, 0.9))).isNotEmpty())
        assertEquals(listOf<WakeEvent>(WakeEvent.Wake(0.9)), detector().onResult(result(w("बक्की", 0.9, 0.5, 0.9))))               // the other spelling
    }

    @Test fun `an unrelated word never wakes it`() {
        assertTrue(detector().onResult(result(w("मदद", 0.99, 0.2, 0.6))).none { it is WakeEvent.Wake })
        assertTrue(detector().onResult("""{"text": ""}""").isEmpty())
        assertTrue(detector().onResult("not json at all").isEmpty())
        assertTrue(detector().onResult("""{"partial": "बकी"}""").isEmpty())                                                           // a partial result has no confidence: it is never believed
    }

    @Test fun `the name then emergency in one breath is an emergency, not a wake`() {
        val events = detector().onResult(result(w("बकी", 0.9, 0.4, 0.8), w("इमरजेंसी", 0.88, 1.0, 1.7)))
        assertEquals(listOf<WakeEvent>(WakeEvent.EmergencyPair), events)
    }

    @Test fun `emergency before the name is not the pair`() {
        val events = detector().onResult(result(w("इमरजेंसी", 0.95, 0.2, 0.9), w("बकी", 0.95, 1.0, 1.4)))
        assertTrue(WakeEvent.EmergencyPair !in events)
        assertTrue(events.any { it is WakeEvent.Wake })
    }

    @Test fun `the name, a pause, then emergency within three seconds is the pair too`() {
        val d = detector()
        assertTrue(d.onResult(result(w("बकी", 0.9, 0.2, 0.6))).single() is WakeEvent.Wake)
        clock.advance(2_500)
        assertEquals(listOf<WakeEvent>(WakeEvent.EmergencyPair), d.onResult(result(w("इमरजेंसी", 0.8, 0.1, 0.8))))
    }

    @Test fun `after three seconds the pair is gone`() {
        val d = detector()
        d.onResult(result(w("बकी", 0.9, 0.2, 0.6)))
        clock.advance(3_500)
        assertTrue(d.onResult(result(w("इमरजेंसी", 0.99, 0.1, 0.8))).isEmpty())                                                      // emergency alone is not enough, whatever it sounds like
    }

    @Test fun `emergency alone is nothing unless a cry for help is switched on, and then only when it is nearly certain`() {
        assertTrue(detector().onResult(result(w("बचाओ", 0.99, 0.2, 0.7))).isEmpty())
        val on = detector(WakePolicy(helpCallsEnabled = true))
        assertTrue(on.onResult(result(w("बचाओ", 0.9, 0.2, 0.7))).isEmpty())
        assertEquals(listOf<WakeEvent>(WakeEvent.HelpCall("बचाओ", 0.97)), on.onResult(result(w("बचाओ", 0.97, 0.2, 0.7))))
        assertEquals(WakeEvent.HelpCall("इमरजेंसी", 0.96), on.onResult(result(w("इमरजेंसी", 0.96, 0.2, 0.9))).single())
    }

    @Test fun `cancel needs to be clear`() {
        assertEquals(listOf<WakeEvent>(WakeEvent.Cancel), detector().onResult(result(w("कैंसल", 0.9, 0.2, 0.7))))
        assertTrue(detector().onResult(result(w("कैंसल", 0.5, 0.2, 0.7))).isEmpty())          // under 0.7: too unsure to end a countdown
        assertTrue(WakeWords.CANCEL == listOf("कैंसल"))                                                                               // "ruko" is said all day: it is not a cancel
    }

    @Test fun `speech the grammar does not know is skipped`() {
        val events = detector().onResult(result(w("[unk]", 1.0, 0.0, 0.4), w("बकी", 0.9, 0.5, 0.9), w("[unk]", 1.0, 1.0, 1.5)))
        assertEquals(1, events.size)
    }

    @Test fun `a result without word details falls back to the text and believes only the name`() {
        val d = detector()
        assertTrue(d.onResult("""{"text": "बकी"}""").single() is WakeEvent.Wake)
        assertTrue(d.onResult("""{"text": "बचाओ"}""").isEmpty())
    }

    @Test fun `the grammar is the words that matter and the unknown`() {
        val g = JSONArray(WakeWords.Bucky.grammarJson())
        val words = (0 until g.length()).map { g.getString(it) }
        assertTrue(words.containsAll(listOf("बकी", "बक्की", "इमरजेंसी", "बचाओ", "मदद", "कैंसल", "[unk]")))
        assertEquals("[unk]", words.last())
        assertEquals(WakeWords.Bucky.names, WakeWords.forName(emptyList()).names)
        assertEquals(listOf("जोरो"), WakeWords.forName(listOf(" जोरो ", "जोरो")).names)
    }

    /**
     * The shapes below are what Vosk really wrote (vosk-model-small-hi-0.22 with this grammar, run on a robotic synthetic voice: src/test/resources/vosk_fixtures.json). They are a check of the
     * format and of what the policy does with real numbers, not a measurement of how well it hears people: on this voice the true name scored 0.56 and the look-alike "baaki" 0.62.
     */
    @Test fun `the phone spotter can hear a look-alike but the name check rejects the common phrase`() {
        val fixtures = JSONArray(javaClass.classLoader!!.getResource("vosk_fixtures.json")!!.readText())
        val wakes = HashMap<String, Double>()
        var seenResult = 0
        for (i in 0 until fixtures.length()) {
            val f = fixtures.getJSONObject(i)
            val events = f.getJSONArray("events")
            val d = detector()
            for (j in 0 until events.length()) {
                val kind = events.getJSONArray(j).getString(0)
                val body = events.getJSONArray(j).getJSONObject(1)
                if (kind == "result" || kind == "final") {
                    if (body.has("result")) seenResult++
                    d.onResult(body.toString()).filterIsInstance<WakeEvent.Wake>().forEach { wakes[f.getString("text")] = it.confidence }
                } else {
                    assertTrue("a partial result is never turned into an event", d.onResult(body.toString()).isEmpty())
                }
            }
        }
        assertTrue("the fixtures have real results with words in them", seenResult >= 4)
        assertTrue("the name was heard in the sentence that has it: $wakes", "bucky what is the weather like today" in wakes)
        assertTrue("and in the look-alike: $wakes", "baaki sab theek hai" in wakes)
        assertTrue("neither was sure enough to be trusted, so the server is asked", wakes.values.none { it >= WakePolicy().trustWakeConf })
        val verifier = NameVerifier.forBucky()
        assertEquals(NameHeard.Yes, verifier.check("bucky what is the weather like today"))
        assertEquals("the server-side coarse filter rejects this common phrase", NameHeard.No, verifier.check("baaki sab theek hai"))
        assertEquals(NameHeard.No, verifier.check("sab kuch theek hai yaar"))
    }
}
