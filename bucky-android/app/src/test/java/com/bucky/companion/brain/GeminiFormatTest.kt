package com.bucky.companion.brain

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiFormatTest {
    @Test fun voiceAnswerIsSplitIntoHeardAndReply() {
        val (heard, reply) = GeminiFormat.split("HEARD: aaj ka score kya hai\nREPLY: India **jeet** gaya [1] 245 runs se!")
        assertEquals("aaj ka score kya hai", heard)
        assertEquals("India jeet gaya 245 runs se!", reply)
    }

    @Test fun noWordsMeansNothingHeard() = assertEquals("" to "", GeminiFormat.split("HEARD:\nREPLY:"))

    @Test fun aModelThatForgotTheFormatStillAnswers() = assertEquals(null to "Bas aise hi", GeminiFormat.split("Bas aise hi"))

    @Test fun aUsableUnlabelledVoiceReplyIsNotThrownAway() {
        assertTrue(GeminiFormat.hasUnlabelledVoiceReply(SmartReply(null, "Bas aise hi")))
        assertTrue(!GeminiFormat.hasUnlabelledVoiceReply(SmartReply("", "")))
        assertTrue(!GeminiFormat.hasUnlabelledVoiceReply(SmartReply("heard words", "reply")))
    }

    @Test fun theRequestCanUseSearchAndCarriesTheAudio() {
        val r = GeminiFormat.request("sys", listOf("user" to "hi", "assistant" to "hello"), null, ByteArray(10))
        assertTrue(r.getJSONArray("tools").getJSONObject(0).has("google_search"))
        val noSearch = GeminiFormat.request("sys", emptyList(), "hi", null, searchEnabled = false)
        assertTrue(!noSearch.has("tools"))
        val contents = r.getJSONArray("contents")
        assertEquals("model", contents.getJSONObject(1).getString("role"))
        assertEquals("audio/wav", contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("mimeType"))
    }

    @Test fun reelTranscriptionRequestHasNoSearchToolAndLimitsTheInstructionToTranscription() {
        val r = GeminiFormat.transcriptionRequest(ByteArray(100))
        assertTrue(!r.has("tools"))
        val parts = r.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("audio/wav", parts.getJSONObject(0).getJSONObject("inlineData").getString("mimeType"))
        assertTrue(parts.getJSONObject(1).getString("text").contains("Transcribe only"))
    }

    @Test fun answerAndSourcesAreRead() {
        val raw = JSONObject().put("candidates", JSONArray().put(JSONObject()
            .put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "HEARD: petrol price\nREPLY: Delhi mein 94 rupaye litre hai."))))
            .put("groundingMetadata", JSONObject().put("groundingChunks", JSONArray().put(JSONObject().put("web", JSONObject().put("title", "news.example")))))))
        val r = GeminiFormat.parseAnswer(raw, voice = true)
        assertEquals("petrol price", r.heard)
        assertEquals("Delhi mein 94 rupaye litre hai.", r.reply)
        assertEquals(listOf("news.example"), r.sources)
        assertNull(GeminiFormat.parseAnswer(raw, voice = false).heard)
    }

    @Test fun wavHeaderIsRight() {
        val w = GeminiFormat.wav(ByteArray(3200))
        assertEquals(3244, w.size)
        assertEquals("RIFF", String(w, 0, 4))
    }
}
