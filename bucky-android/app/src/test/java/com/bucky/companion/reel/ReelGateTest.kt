package com.bucky.companion.reel

import com.bucky.companion.core.ManualClock
import com.bucky.companion.reel.ReelGate.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class ReelGateTest {
    private val clock = ManualClock()
    private fun gate() = ReelGate(clock, dwellMs = 3_500, cooldownMs = 9_000, maxPerHour = 3)
    private fun reel(id: String) = ReelRead("h", "c", "", emptyList(), id)

    @Test fun `a reel flicked past gets nothing, one that is watched gets a reaction once`() {
        val g = gate()
        assertEquals(Decision.Wait, g.look(reel("a")))
        clock.advance(1_000)
        assertEquals(Decision.Wait, g.look(reel("a")))
        assertEquals(Decision.Wait, g.look(reel("b")))                                       // swiped: the clock starts again
        clock.advance(3_600)
        assertEquals(Decision.React, g.look(reel("b")))
        clock.advance(10_000)
        assertEquals("the same reel is reacted to once", Decision.Nothing, g.look(reel("b")))
    }

    @Test fun `a breather between two reactions`() {
        val g = gate()
        g.look(reel("a")); clock.advance(4_000)
        assertEquals(Decision.React, g.look(reel("a")))
        g.look(reel("b")); clock.advance(4_000)
        assertEquals("only 4 s since the last one", Decision.Wait, g.look(reel("b")))
        clock.advance(5_100)
        assertEquals(Decision.React, g.look(reel("b")))
    }

    @Test fun `an hour holds only so many reactions`() {
        val g = gate()
        repeat(3) { i -> g.look(reel("r$i")); clock.advance(10_000); assertEquals(Decision.React, g.look(reel("r$i"))) }
        g.look(reel("r4")); clock.advance(10_000)
        assertEquals(Decision.Nothing, g.look(reel("r4")))
        clock.advance(3_600_000)
        g.look(reel("r5")); clock.advance(4_000)
        assertEquals(Decision.React, g.look(reel("r5")))
    }

    @Test fun `asking for a reaction skips the waiting, the breather and the cap`() {
        val g = gate()
        assertEquals(Decision.React, g.look(reel("a"), forced = true))
        assertEquals(Decision.React, g.look(reel("a"), forced = true))
        repeat(5) { assertEquals(Decision.React, g.look(reel("x$it"), forced = true)) }
        assertEquals(Decision.Nothing, g.look(null, forced = true))
    }

    @Test fun `leaving the reels forgets the reel`() {
        val g = gate()
        g.look(reel("a")); clock.advance(4_000)
        assertEquals(Decision.React, g.look(reel("a")))
        assertEquals(Decision.Nothing, g.look(null))
        clock.advance(20_000)
        g.look(reel("a"))                                                                    // back on it later: it is a new look
        clock.advance(4_000)
        assertEquals(Decision.React, g.look(reel("a")))
    }

    @Test fun `the scheduler is told how long until a look is due`() {
        val g = gate()
        assertEquals(-1L, g.msUntilDue())
        g.look(reel("a"))
        assertEquals(3_500L, g.msUntilDue())
        clock.advance(1_000)
        assertEquals(2_500L, g.msUntilDue())
        clock.advance(5_000)
        assertEquals(0L, g.msUntilDue())
        g.look(reel("a"))
        assertEquals(-1L, g.msUntilDue())
    }

    @Test fun `the scheduler sleeps for the remaining cooldown instead of polling every hundred milliseconds`() {
        val g = gate()
        assertEquals(Decision.React, g.look(reel("a"), forced = true))
        g.look(reel("b"))
        assertEquals(9_000L, g.msUntilDue())
        clock.advance(4_000)
        assertEquals(Decision.Wait, g.look(reel("b")))
        assertEquals(5_000L, g.msUntilDue())
        clock.advance(4_999)
        assertEquals(Decision.Wait, g.look(reel("b")))
        assertEquals(1L, g.msUntilDue())
        clock.advance(1)
        assertEquals(Decision.React, g.look(reel("b")))
    }
}
