package com.bucky.companion.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentencesTest {
    private fun said(vararg pieces: String): List<String> {
        val s = Sentences()
        val out = mutableListOf<String>()
        pieces.forEach { out += s.feed(it) }
        out += s.flush()
        return out
    }

    @Test fun `a sentence is let out as soon as it is finished, however the provider splits its pieces`() {
        assertEquals(listOf("Haan yaar, sab theek hai.", "Tum batao."), said("Haan yaar, sab theek ", "hai. Tum ", "batao."))
        assertEquals(listOf("Ek baat suno!", "Phir batata hoon."), said("Ek baat suno! Phir batata hoon."))
    }

    @Test fun `devanagari ends a sentence too`() {
        assertEquals(listOf("मैं ठीक हूँ।", "तुम सुनाओ।"), said("मैं ठीक हूँ। तुम सुनाओ।"))
    }

    @Test fun `titles and initials do not end a sentence but short words do`() {
        assertEquals(listOf("Dr. Verma se milna hai."), said("Dr. Verma se milna hai."))
        assertEquals(listOf("Haan.", "Bilkul sahi kaha tumne."), said("Haan. Bilkul sahi kaha tumne."))
        assertEquals(listOf("A. P. J. Abdul Kalam ne kaha tha."), said("A. P. J. Abdul Kalam ne kaha tha."))
    }

    @Test fun `a dot at the end of the pieces waits for what comes next`() {
        val s = Sentences()
        assertEquals(emptyList<String>(), s.feed("Version 3."))
        assertEquals(emptyList<String>(), s.feed("5 is out."))
        assertEquals(listOf("Version 3.5 is out."), s.flush())
    }

    @Test fun `nothing is lost when the provider stops without a full stop`() {
        assertEquals(listOf("Theek hai, main samajh gaya"), said("Theek hai, main samajh gaya"))
    }

    @Test fun `a runaway sentence is cut at a space instead of growing forever`() {
        val out = said("word ".repeat(200))
        assertTrue(out.isNotEmpty())
        assertTrue(out.all { it.length <= 420 })
    }
}

class TextLanguageTest {
    @Test fun `the TTS locale follows the reply language`() {
        assertEquals("hindi", TextLanguage.language("तुम कैसे हो?"))
        assertEquals("hinglish", TextLanguage.language("yaar aaj kya karein"))
        assertEquals("hinglish", TextLanguage.language("hi"))
        assertEquals("english", TextLanguage.language("what should we do today my friend"))
    }
}
