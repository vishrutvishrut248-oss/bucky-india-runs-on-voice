package com.bucky.companion.voice

import com.bucky.companion.wake.NameHeard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPolicyTest {
    private val p = SessionPolicy(firstTurnMs = 10_000, talkingMs = 30_000, followUpMs = 8_000)

    private fun run(vararg events: SessionEvent, from: SessionState = SessionState()): Pair<SessionState, List<SessionEffect>> {
        var s = from
        val fx = ArrayList<SessionEffect>()
        for (e in events) { val step = p.reduce(s, e); s = step.state; fx += step.effects }
        return s to fx
    }

    @Test fun `the name opens the conversation and sends the sentence it was said in`() {
        val (s, fx) = run(SessionEvent.Wake(1_000))
        assertEquals(Phase.Listening, s.phase)
        assertEquals(11_000L, s.deadlineMs)
        assertEquals(listOf<SessionEffect>(SessionEffect.OpenSocket, SessionEffect.SendMicrophone(true)), fx)
    }

    @Test fun `a turn is asked of the harness and the microphone is muted while it thinks`() {
        val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Turn("aaj ka mausam kaisa hai", 3_000))
        assertEquals(Phase.Thinking, s.phase)
        assertTrue(SessionEffect.AskHarness("aaj ka mausam kaisa hai") in fx && SessionEffect.MuteMicrophone in fx)
        assertEquals(1, s.turns)
    }

    @Test fun `after a reply the person has a few seconds to say more, then it is over`() {
        val after = run(SessionEvent.Wake(0), SessionEvent.Turn("hi", 1_000), SessionEvent.ReplyStarted, SessionEvent.ReplyFinished(6_000))
        assertEquals(Phase.Listening, after.first.phase)
        assertEquals(14_000L, after.first.deadlineMs)
        assertTrue(SessionEffect.SendMicrophone(false) in after.second)
        assertEquals(Phase.Listening, run(SessionEvent.Tick(13_999), from = after.first).first.phase)
        val (over, fx) = run(SessionEvent.Tick(14_000), from = after.first)
        assertEquals(Phase.Idle, over.phase)
        assertTrue(SessionEffect.CloseSocket in fx && SessionEffect.MuteMicrophone in fx)
    }

    @Test fun `someone who is talking gets longer`() {
        val (s, _) = run(SessionEvent.Wake(0), SessionEvent.SpeechStarted(8_000))
        assertEquals(38_000L, s.deadlineMs)
        assertEquals(Phase.Listening, run(SessionEvent.Tick(20_000), from = s).first.phase)
    }

    @Test fun `noise the ears did not understand is ignored`() {
        val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Turn("   ", 1_000))
        assertEquals(Phase.Listening, s.phase)
        assertTrue(fx.none { it is SessionEffect.AskHarness })
    }

    @Test fun `thanks and bye end it without an answer`() {
        for (text in listOf("bas", "thanks bye", "ok bas karo yaar", "that's all", "shukriya", "Bye!", "theek hai thanks")) {
            val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Turn(text, 1_000))
            assertEquals(text, Phase.Idle, s.phase)
            assertTrue(text, fx.none { it is SessionEffect.AskHarness } && SessionEffect.CloseSocket in fx)
        }
        for (text in listOf("bas ek minute ruko", "thank you for telling me about the moon", "stop being silly yaar", "bye the way what is the time", "aaj ka mausam batao")) {
            assertEquals(text, Phase.Thinking, run(SessionEvent.Wake(0), SessionEvent.Turn(text, 1_000)).first.phase)
        }
    }

    @Test fun `saying the name while the friend talks stops it and listens`() {
        val speaking = run(SessionEvent.Wake(0), SessionEvent.Turn("a long answer please", 1_000), SessionEvent.ReplyStarted).first
        assertEquals(Phase.Speaking, speaking.phase)
        val (s, fx) = run(SessionEvent.Interrupt(5_000), from = speaking)
        assertEquals(Phase.Listening, s.phase)
        assertEquals(listOf<SessionEffect>(SessionEffect.StopSpeaking, SessionEffect.SendMicrophone(true)), fx)
        assertEquals(15_000L, s.deadlineMs)
    }

    @Test fun `a wake the spotter was unsure about is dropped if the server did not hear the name`() {
        val (s, fx) = run(SessionEvent.Wake(0, sure = false), SessionEvent.Turn("baaki sab theek hai", 2_000, NameHeard.No))
        assertEquals(Phase.Idle, s.phase)
        assertTrue(SessionEffect.CloseSocket in fx && fx.none { it is SessionEffect.AskHarness })
        val (kept, fx2) = run(SessionEvent.Wake(0, sure = false), SessionEvent.Turn("bucky aaj ka mausam", 2_000, NameHeard.Yes))
        assertEquals(Phase.Thinking, kept.phase)
        assertTrue(kept.verified && fx2.any { it is SessionEffect.AskHarness })
    }

    @Test fun `a sure wake needs no check, and neither does a follow-up`() {
        val (s, _) = run(SessionEvent.Wake(0, sure = true), SessionEvent.Turn("mausam batao", 2_000, NameHeard.No))
        assertEquals(Phase.Thinking, s.phase)
        val (f, _) = run(SessionEvent.Wake(0, sure = false), SessionEvent.Turn("bucky hi", 1_000, NameHeard.Yes), SessionEvent.ReplyFinished(3_000), SessionEvent.Turn("aur batao", 5_000, NameHeard.No))
        assertEquals(Phase.Thinking, f.phase)
    }

    @Test fun `just the name keeps listening for what comes next`() {
        val (s, fx) = run(SessionEvent.Wake(0, sure = false), SessionEvent.Turn("Bucky", 2_000, NameHeard.OnlyName))
        assertEquals(Phase.Listening, s.phase)
        assertTrue(s.verified)
        assertEquals(12_000L, s.deadlineMs)
        assertTrue(fx.none { it is SessionEffect.AskHarness })
        val (asked, _) = run(SessionEvent.Turn("kitne baje hain", 4_000, NameHeard.No), from = s)
        assertEquals(Phase.Thinking, asked.phase)
    }

    @Test fun `a tap while idle opens it like the name does`() {
        val (s, fx) = run(SessionEvent.Interrupt(2_000))
        assertEquals(Phase.Listening, s.phase)
        assertTrue(SessionEffect.OpenSocket in fx)
    }

    @Test fun `a connection that breaks ends it and says so`() {
        val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Turn("hi", 1_000), SessionEvent.SocketLost)
        assertEquals(Phase.Idle, s.phase)
        assertTrue(SessionEffect.Say(Fixed.ConnectionLost) in fx && SessionEffect.StopSpeaking in fx)
        assertTrue(run(SessionEvent.SocketLost).second.isEmpty())
    }

    @Test fun `a reply that fails ends it and says sorry`() {
        val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Turn("hi", 1_000), SessionEvent.ReplyFailed)
        assertEquals(Phase.Idle, s.phase)
        assertTrue(SessionEffect.Say(Fixed.Sorry) in fx)
    }

    @Test fun `stop ends it whatever it was doing`() {
        for (before in listOf(arrayOf<SessionEvent>(SessionEvent.Wake(0)), arrayOf(SessionEvent.Wake(0), SessionEvent.Turn("hi", 1)), arrayOf(SessionEvent.Wake(0), SessionEvent.Turn("hi", 1), SessionEvent.ReplyStarted))) {
            val s = run(*before).first
            val (idle, fx) = run(SessionEvent.Stop, from = s)
            assertEquals(Phase.Idle, idle.phase)
            assertTrue(SessionEffect.CloseSocket in fx)
        }
        assertTrue(run(SessionEvent.Stop).second.isEmpty())
    }

    @Test fun `the name said during a conversation does not start another`() {
        val (s, fx) = run(SessionEvent.Wake(0), SessionEvent.Wake(500))
        assertEquals(10_000L, s.deadlineMs)
        assertEquals(2, fx.size)
        assertFalse(fx.count { it == SessionEffect.OpenSocket } > 1)
    }

    @Test fun `a turn that arrives while the friend is thinking or speaking is not asked`() {
        val thinking = run(SessionEvent.Wake(0), SessionEvent.Turn("one", 1_000)).first
        val (s, fx) = run(SessionEvent.Turn("two", 2_000), from = thinking)
        assertEquals(thinking, s)
        assertTrue(fx.isEmpty())
    }
}
