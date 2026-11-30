package com.bucky.companion.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameVerifierTest {
    private val v = NameVerifier.forBucky()

    @Test fun `the name is found however the server spells it`() {
        for (t in listOf("Bucky", "bucky,", "Bucky aaj ka mausam batao", "hey Bucky what's up", "Bucky's there", "Bukki sun", "bucki", "बकी", "बक्की सुनो", "बकि आज क्या है", "haan bucky sunna")) {
            assertTrue(t, v.check(t) != NameHeard.No)
        }
    }

    @Test fun `just the name is just the name`() {
        assertEquals(NameHeard.OnlyName, v.check("Bucky"))
        assertEquals(NameHeard.OnlyName, v.check("  bucky!  "))
        assertEquals(NameHeard.OnlyName, v.check("बकी"))
        assertEquals(NameHeard.Yes, v.check("bucky ruko"))
    }

    @Test fun `speech with nothing like the name in it is not a wake`() {
        for (t in listOf("sab kuch theek hai yaar", "सब कुछ ठीक है", "bucket list", "buy a key", "lucky number", "ok let us start", "I want to be a baker", "", "   ")) {
            assertEquals(t, NameHeard.No, v.check(t))
        }
    }

    @Test fun `recogniser spellings work but the common baki phrase is rejected`() {
        assertEquals("what the Hinglish recogniser of this build wrote for a Hindi voice saying Bucky", NameHeard.Yes, v.check("Baki aaj ka mausam kaisa hai?"))
        assertEquals("what the English one wrote", NameHeard.Yes, v.check("Bucky, what is the time right now?"))
        assertEquals("do not mistake 'baaki sab theek hai' for the wake word", NameHeard.No, v.check("baaki sab theek hai"))
    }

    @Test fun `the name has to be near the start`() {
        assertEquals(NameHeard.No, v.check("I went to the shop and then the shop said bucky"))
        assertEquals(NameHeard.Yes, v.check("ok so bucky tell me"))
    }

    @Test fun `another name works the same way`() {
        val zoro = NameVerifier(listOf("Zoro"), listOf("जोरो"))
        assertEquals(NameHeard.Yes, zoro.check("zoro what time is it"))
        assertEquals(NameHeard.Yes, zoro.check("जोरो टाइम क्या हुआ"))
        assertEquals(NameHeard.No, zoro.check("bucky what time is it"))
    }

    @Test fun `spellings are compared by their skeleton`() {
        assertEquals(NameVerifier.latinKey("Bucky"), NameVerifier.latinKey("bukki"))
        assertEquals(NameVerifier.latinKey("Bucky"), NameVerifier.latinKey("BUCKEY"))
        assertTrue(NameVerifier.latinKey("baker") != NameVerifier.latinKey("bucky"))
        assertEquals(NameVerifier.devanagariKey("बकी"), NameVerifier.devanagariKey("बक्की"))
        assertTrue(NameVerifier.devanagariKey("बाकी") != NameVerifier.devanagariKey("बकी"))             // two different spellings; both are listed for Bucky
    }
}
