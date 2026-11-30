package com.bucky.companion.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelMoodTest {
    @Test fun `funny transcript maps to a local guess and identifies its source`() {
        val r = ReelMood.react("r1", "This is so funny haha")
        assertEquals("😂", r.emoji)
        assertEquals("Funny", r.mood)
        assertEquals(ReelContextSource.AUDIO_TRANSCRIPT, r.source)
        assertEquals("This is so funny haha", r.evidence)
    }

    @Test fun `Hindi caption is used if there is no audio transcript`() {
        val r = ReelMood.react("r2", "", caption = "यह बहुत मजेदार है")
        assertEquals("😂", r.emoji)
        assertEquals(ReelContextSource.CAPTION, r.source)
        assertEquals("यह बहुत मजेदार है", r.evidence)
    }

    @Test fun `on-screen words are disclosed as the basis when there is no caption or transcript`() {
        val r = ReelMood.react("r3", "", texts = listOf("A funny moment"))
        assertEquals("😂", r.emoji)
        assertEquals(ReelContextSource.ON_SCREEN_TEXT, r.source)
    }

    @Test fun `caption and other visible words are both disclosed`() {
        val r = ReelMood.react("r4", "", caption = "A story", texts = listOf("Never give up"))
        assertEquals(ReelContextSource.CAPTION_AND_ON_SCREEN_TEXT, r.source)
        assertEquals("A story Never give up", r.evidence)
        assertEquals("💪", r.emoji)
    }

    @Test fun `empty context does not pretend to understand the Reel`() {
        val r = ReelMood.react("r5", "")
        assertEquals("🤔", r.emoji)
        assertEquals("No usable text", r.mood)
        assertEquals(ReelContextSource.NONE, r.source)
        assertTrue(r.evidence.isEmpty())
    }

    @Test fun `unmatched text is not promoted to an interesting or understood mood`() {
        val r = ReelMood.react("r6", "A blue car is parked on the street")
        assertEquals("Unclear mood", r.mood)
        assertEquals(ReelContextSource.AUDIO_TRANSCRIPT, r.source)
    }

    @Test fun `transcript wins over caption and evidence is bounded`() {
        val r = ReelMood.react("r7", "word ".repeat(100), caption = "😂 funny")
        assertEquals(ReelContextSource.AUDIO_TRANSCRIPT, r.source)
        assertTrue(r.evidence.length <= 220)
    }
}
