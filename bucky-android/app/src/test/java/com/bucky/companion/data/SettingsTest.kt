package com.bucky.companion.data

import com.bucky.companion.emergency.EmergencyRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private val kv = MemoryStore()
    private val s = Settings(kv)

    @Test fun `the defaults are the careful ones`() {
        assertFalse(s.signedIn)
        assertEquals("off", s.cloud)                                                 // nothing leaves the phone unless the person said so
        assertFalse(s.visionAllowed); assertFalse(s.reelsOn); assertFalse(s.helpCallsOn); assertFalse(s.wakeOn); assertTrue(s.talkOver); assertFalse(s.floatOn); assertTrue(s.humanVoice); assertFalse(s.smartBrain)
        assertFalse(s.anyAiKey); assertFalse(s.voiceAiKey); assertEquals("", s.groqKey); assertEquals("", s.openRouterKey)
        assertEquals(5, s.countdownSeconds)
        assertEquals("Bucky", s.companionName)
        assertEquals(listOf("बकी", "बक्की"), s.wakeSpellings)
        assertFalse(s.wakePolicy.helpCallsEnabled)
        assertFalse(s.reelSoundOn)                                                   // hearing the sound of another app is its own question, never implied
    }

    @Test fun `the friend looks the world up by itself unless told not to, and uses the fast connection and the soft tick`() {
        assertTrue(s.online)
        assertTrue(s.agentOn)
        assertTrue(s.thinkingSound)
        s.online = false; s.agentOn = false; s.thinkingSound = false; s.reelSoundOn = true
        val again = Settings(kv)
        assertFalse(again.online); assertFalse(again.agentOn); assertFalse(again.thinkingSound); assertTrue(again.reelSoundOn)
    }

    @Test fun `what is set is what comes back, and survives a new Settings over the same store`() {
        s.serverUrl = " https://bucky.example.com/ "; s.token = "u_1.abc"; s.companionName = "  Zoro "; s.wakeSpellings = listOf("जोरो", "ज़ोरो"); s.cloud = "always"; s.visionAllowed = true; s.countdownSeconds = 10
        s.geminiKey = "g-key"; s.groqKey = "q-key"; s.openRouterKey = "o-key"
        val again = Settings(kv)
        assertEquals("https://bucky.example.com", again.serverUrl)
        assertTrue(again.signedIn)
        assertEquals("Zoro", again.companionName)
        assertEquals(listOf("जोरो", "ज़ोरो"), again.wakeSpellings)
        assertEquals("always", again.cloud); assertTrue(again.visionAllowed); assertEquals(10, again.countdownSeconds)
        assertEquals("g-key", again.geminiKey); assertEquals("q-key", again.groqKey); assertEquals("o-key", again.openRouterKey); assertTrue(again.anyAiKey); assertTrue(again.voiceAiKey)
        again.companionName = "   "
        assertEquals("Bucky", again.companionName)
        again.countdownSeconds = 99
        assertEquals(15, again.countdownSeconds)
    }

    @Test fun `an emergency and an unsent safe survive the app being killed`() {
        s.record = EmergencyRecord("c1", "a_5", 123L)
        s.pendingResolve = "a_5" to "safe"
        val again = Settings(kv)
        assertEquals(EmergencyRecord("c1", "a_5", 123L), again.record)
        assertEquals("a_5" to "safe", again.pendingResolve)
        again.record = EmergencyRecord("c2", null, 5L)
        assertNull(Settings(kv).record!!.alertId)
        again.record = null; again.pendingResolve = null
        assertNull(Settings(kv).record); assertNull(Settings(kv).pendingResolve)
    }

    @Test fun `signing out forgets the login, not the friend`() {
        s.serverUrl = "https://x.example"; s.token = "u_1.abc"; s.userId = "u_1"; s.handle = "asha"; s.cursor = 44; s.companionName = "Zoro"; s.reelsOn = true
        s.signOut()
        assertFalse(s.signedIn); assertEquals(0L, s.cursor); assertEquals("", s.handle)
        assertEquals("Zoro", s.companionName); assertTrue(s.reelsOn)
    }

    @Test fun `the wake sensitivity is a policy, and help calls are the person's own switch`() {
        s.wakeSensitivity = 2; s.helpCallsOn = true
        assertEquals(0.35, s.wakePolicy.minWakeConf, 0.0)
        assertTrue(s.wakePolicy.helpCallsEnabled)
        s.wakeSensitivity = 7
        assertEquals(2, s.wakeSensitivity)
    }

    @Test fun `push counts as set up only with its three parts`() {
        s.fcmApiKey = "k"; s.fcmAppId = "a"
        assertFalse(s.fcmConfigured)
        s.fcmProjectId = "p"
        assertTrue(s.fcmConfigured)
    }
}
