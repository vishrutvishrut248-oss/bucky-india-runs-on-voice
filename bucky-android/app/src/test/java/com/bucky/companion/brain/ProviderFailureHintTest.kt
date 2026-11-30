package com.bucky.companion.brain

import java.io.IOException
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderFailureHintTest {
    @Test fun quotaFailureIsExplainedWithoutExposingSecrets() {
        val hint = ProviderFailureHint.from(IOException("Gemini HTTP 429: quota exceeded; key=should-not-appear"))
        assertTrue(hint.contains("quota"))
        assertTrue(!hint.contains("should-not-appear"))
    }

    @Test fun rejectedKeyGetsAKeyHint() {
        val hint = ProviderFailureHint.from(IOException("Groq HTTP 401: invalid api key"))
        assertTrue(hint.contains("key"))
    }

    @Test fun connectivityFailureGetsAnInternetHint() {
        val hint = ProviderFailureHint.from(IOException("UnknownHostException: unable to resolve host"))
        assertTrue(hint.contains("internet"))
    }

    @Test fun unknownProviderFailurePointsToOnDeviceLog() {
        val hint = ProviderFailureHint.from(IOException("provider returned an invalid response"))
        assertTrue(hint.contains("Log"))
    }
}
