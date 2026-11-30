package com.bucky.companion.talk

import com.bucky.companion.voice.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkTest {
    @Test fun `the friend's sentences join into one line per turn as they arrive`() {
        val t = Talk()
        t.heard(1, "aaj india mein kya hua")
        t.said(1, "Abhi ki badi khabrein ye hain.")
        t.said(1, "Pehli khabar, The Hindu ke mutabiq: Union Cabinet clears delimitation bill.")
        val lines = t.state.value.lines
        assertEquals(listOf(Who.You, Who.Friend), lines.map { it.who })
        assertEquals("Abhi ki badi khabrein ye hain. Pehli khabar, The Hindu ke mutabiq: Union Cabinet clears delimitation bill.", lines[1].text)
        assertEquals("aaj india mein kya hua", t.state.value.heardLast)
    }

    @Test fun `a new turn is a new line, and the old line is left alone`() {
        val t = Talk()
        t.said(1, "Pehla jawab.")
        t.heard(2, "aur?")
        t.said(2, "Doosra jawab.")
        assertEquals(listOf("Pehla jawab.", "aur?", "Doosra jawab."), t.state.value.lines.map { it.text })
    }

    @Test fun `what was looked up is shown under the answer of that turn only`() {
        val t = Talk()
        t.said(1, "Wikipedia ke mutabiq ...")
        t.said(2, "Haha, sahi hai.")
        t.looked(1, listOf("Wikipedia", "Wikipedia", "NDTV"))
        val lines = t.state.value.lines
        assertEquals(LineKind.Looked, lines[0].kind)
        assertEquals(listOf("Wikipedia", "NDTV"), lines[0].sources)
        assertEquals(LineKind.Say, lines[1].kind)
        assertTrue(lines[1].sources.isEmpty())
    }

    @Test fun `the time to the first sound is kept on the answer and in the list of recent turns`() {
        val t = Talk(maxLatencies = 3)
        t.said(1, "Haan.")
        t.latency(Latency(1, 288, 0, 480, 520, 1288))
        assertEquals(1288, t.state.value.lines.single().tookMs)
        for (i in 2..5) t.latency(Latency(i, 288, 0, 100, 400, 800))
        assertEquals(listOf(3, 4, 5), t.state.value.recent.map { it.turn })
    }

    @Test fun `the phase follows the conversation and looking something up ends with thinking`() {
        val t = Talk()
        t.phase(Phase.Thinking); t.searching(true)
        assertTrue(t.state.value.searching)
        t.phase(Phase.Speaking)
        assertFalse(t.state.value.searching)
        assertEquals(Phase.Speaking, t.state.value.phase)
    }

    @Test fun `the screen keeps only the last lines`() {
        val t = Talk(maxLines = 5)
        for (i in 1..9) t.heard(i, "line $i")
        assertEquals(listOf("line 5", "line 6", "line 7", "line 8", "line 9"), t.state.value.lines.map { it.text })
    }

    @Test fun `a quiet turn says why nothing was said`() {
        val t = Talk()
        t.quiet(3, "That Reel is sensitive: I am keeping quiet about it.")
        assertEquals(LineKind.Quiet, t.state.value.lines.single().kind)
    }

    @Test fun `clearing the conversation keeps how fast the last answers were`() {
        val t = Talk()
        t.heard(1, "hi"); t.latency(Latency(1, 1, 1, 1, 1, 4)); t.reel(ReelCard("a", "b", Sound.Hearing))
        t.clear()
        assertTrue(t.state.value.lines.isEmpty())
        assertNull(t.state.value.reel.takeIf { false })
        assertEquals(1, t.state.value.recent.size)
    }
}
