package com.bucky.companion.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FgsTypeTest {
    private val loc = 8; private val sync = 1; private val mic = 128; private val special = 1 shl 30; private val media = 2

    @Test fun `each Android is asked only for the types it knows`() {
        assertEquals(mic or loc, FgsType.listening(34, mic = true, location = true))
        assertEquals(mic or loc, FgsType.listening(31, mic = true, location = true))
        assertEquals("Android 10 has no microphone type", loc, FgsType.listening(29, mic = true, location = true))
        assertEquals(0, FgsType.listening(28, mic = true, location = true))
    }

    @Test fun `waiting for alerts without the microphone is a data sync before Android 14 and a special use after`() {
        assertEquals(special, FgsType.listening(34, mic = false, location = false))
        assertEquals(sync, FgsType.listening(33, mic = false, location = false))
        assertEquals(special or loc, FgsType.listening(34, mic = false, location = true))
    }

    @Test fun `the emergency wants the position, and has a fallback`() {
        assertEquals(loc, FgsType.emergency(34, true)); assertEquals(special, FgsType.emergency(34, false)); assertEquals(sync, FgsType.emergency(31, false)); assertEquals(0, FgsType.emergency(26, true))
    }

    @Test fun `the siren is media playback`() {
        assertEquals(media, FgsType.siren(33)); assertEquals(0, FgsType.siren(27))
    }

    @Test fun `the constants are the platform's own`() {
        assertTrue(android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION == loc && android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC == sync && android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE == mic)
        assertEquals(special, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    @Test fun `hearing another app's sound needs the media projection type from Android 10`() {
        assertEquals(32, FgsType.reelSound(34)); assertEquals(32, FgsType.reelSound(29)); assertEquals(0, FgsType.reelSound(28))
    }
}
