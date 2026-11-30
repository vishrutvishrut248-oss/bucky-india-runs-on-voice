package com.bucky.companion.brain

import com.bucky.companion.data.MemoryStore
import com.bucky.companion.data.Settings
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AiBackendsTest {
    private lateinit var server: MockWebServer

    @Before fun start() { server = MockWebServer().also { it.start() } }
    @After fun stop() { server.shutdown() }

    private fun json(body: String, status: Int = 200) = MockResponse()
        .setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

    private fun backends(): AiBackends {
        val settings = Settings(MemoryStore()).apply {
            geminiKey = "gemini-test-key"
            groqKey = "groq-test-key"
            openRouterKey = "openrouter-test-key"
            online = false
        }
        val local = server.url("/").toString().trimEnd('/')
        return AiBackends(
            settings = settings,
            http = OkHttpClient(),
            geminiApiBaseUrl = "$local/v1beta/models",
            groqBaseUrl = "$local/openai/v1",
            openRouterBaseUrl = "$local/openai/v1",
        )
    }

    @Test fun `text answer immediately moves to Groq then OpenRouter after quota errors`() = runBlocking {
        server.enqueue(json("""{"error":{"code":429,"message":"Gemini quota exceeded"}}""", 429))
        server.enqueue(json("""{"error":{"message":"Groq rate limit reached"}}""", 429))
        server.enqueue(json("""{"choices":[{"message":{"content":"The backup answered."}}]}"""))

        val answer = backends().answer("system", emptyList(), "hello")

        assertEquals("The backup answered.", answer.reply)
        val gemini = server.takeRequest()
        val groq = server.takeRequest()
        val openRouter = server.takeRequest()
        assertEquals("/v1beta/models/gemini-flash-latest:generateContent", gemini.path)
        assertEquals("/openai/v1/chat/completions", groq.path)
        assertEquals("Bearer groq-test-key", groq.getHeader("Authorization"))
        assertEquals("/openai/v1/chat/completions", openRouter.path)
        assertEquals("Bearer openrouter-test-key", openRouter.getHeader("Authorization"))
    }

    @Test fun `voice quota fallback transcribes with Groq then uses OpenRouter if Groq chat is also limited`() = runBlocking {
        server.enqueue(json("""{"error":{"code":429,"message":"Gemini daily quota exceeded"}}""", 429))
        server.enqueue(json("""{"text":"Kya haal hai?"}"""))
        server.enqueue(json("""{"error":{"message":"Groq rate limit reached"}}""", 429))
        server.enqueue(json("""{"choices":[{"message":{"content":"Haan, main theek hoon."}}]}"""))

        val reply = backends().answerVoice("system", emptyList(), ByteArray(2_000))

        assertEquals("Kya haal hai?", reply.heard)
        assertEquals("Haan, main theek hoon.", reply.reply)
        assertEquals("/v1beta/models/gemini-flash-latest:generateContent", server.takeRequest().path)
        val transcript = server.takeRequest()
        assertEquals("/openai/v1/audio/transcriptions", transcript.path)
        assertEquals("Bearer groq-test-key", transcript.getHeader("Authorization"))
        assertEquals("/openai/v1/chat/completions", server.takeRequest().path)
        val openRouter = server.takeRequest()
        assertEquals("/openai/v1/chat/completions", openRouter.path)
        assertEquals("Bearer openrouter-test-key", openRouter.getHeader("Authorization"))
    }
}
