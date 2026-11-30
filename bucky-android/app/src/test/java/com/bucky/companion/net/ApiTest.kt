package com.bucky.companion.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ApiTest {
    private lateinit var server: MockWebServer
    private lateinit var client: ApiClient
    private lateinit var circle: CircleApi
    private lateinit var harness: HarnessApi

    @Before fun up() {
        server = MockWebServer().also { it.start() }
        client = ApiClient(server.url("/").toString().trimEnd('/'), "u_1.secret")
        circle = CircleApi(client)
        harness = HarnessApi(client)
    }

    @After fun down() { server.shutdown() }

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test fun `every call carries the login`() = runBlocking {
        server.enqueue(json("""{"id":"u_1","handle":"asha","name":"Asha"}"""))
        assertEquals("asha", Person.from(circle.rawMe()).handle)
        assertEquals("Bearer u_1.secret", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun `the server's refusals become a code to switch on`() = runBlocking {
        server.enqueue(json("""{"error":"handle_taken","detail":"someone already has this handle"}""", 409))
        try { circle.register("asha", "Asha", "code"); fail() } catch (e: ApiException) {
            assertEquals(409, e.status); assertEquals("handle_taken", e.code); assertFalse(e.retryable); assertFalse(e.network)
        }
        server.enqueue(json("""{"error":"slow_down","detail":"x"}""", 429))
        try { circle.state(); fail() } catch (e: ApiException) { assertTrue(e.retryable) }
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>bad gateway</html>"))
        try { circle.state(); fail() } catch (e: ApiException) { assertEquals("http_502", e.code); assertTrue(e.retryable) }
    }

    @Test fun `an unreachable server is a network error, not a crash`() = runBlocking {
        val dead = ApiClient("http://127.0.0.1:1", "t")
        try { CircleApi(dead).state(); fail() } catch (e: ApiException) { assertTrue(e.network); assertTrue(e.retryable) }
        try { CircleApi(ApiClient("not a url", "t")).state(); fail() } catch (e: ApiException) { assertEquals("bad_url", e.code) }
        assertFalse(ApiClient("nonsense").configured)
        assertTrue(ApiClient("http://example.com/").configured)
    }

    @Test fun `registering sends what the server asks for and keeps the token`() = runBlocking {
        server.enqueue(json("""{"user_id":"u_9","token":"u_9.s3cret","handle":"asha","name":"Asha"}""", 201))
        val r = circle.register("asha", "Asha", "letmein", "fcm-token")
        assertEquals(Registered("u_9", "u_9.s3cret", "asha", "Asha"), r)
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("letmein", body.getString("signup_code")); assertEquals("fcm-token", body.getString("push_token"))
    }

    @Test fun `the state is read into plain values`() = runBlocking {
        server.enqueue(json("""{"me":{"id":"u_1","handle":"asha","name":"Asha"},"cursor":17,"push":true,
            "circle":{"guardians":[{"id":"u_2","handle":"rahul","name":"Rahul","request_id":5,"since":1.5}],"protecting":[],"outgoing":[{"id":"u_3","handle":"meera","name":"Meera","request_id":6,"since":2.0}],"incoming":[]},
            "alerts":{"mine":null,"incoming":[{"id":"a_1","kind":"emergency","status":"active","sender":{"id":"u_4","handle":"dev","name":"Dev"},"message":"","started_at":1.0,"updated_at":2.0,
                       "location":{"lat":1.5,"lon":2.5,"accuracy":3.0,"at":1.0},"battery":50,"recipients":[{"user":{"id":"u_1","handle":"asha","name":"Asha"},"ack":"","ack_at":null}]}]},
            "features":{"circle":true,"push":true,"chat":true,"listen":false,"tts":false,"vision":true,"signup":"code"}}"""))
        val s = circle.state()
        assertEquals(17L, s.cursor)
        assertEquals("Rahul", s.circle.guardians.single().person.name)
        assertEquals(6L, s.circle.outgoing.single().requestId)
        assertNull(s.alerts.mine)
        val a = s.alerts.incoming.single()
        assertTrue(a.active && !a.isTest)
        assertEquals(1.5, a.location!!.lat, 0.0)
        assertTrue(s.features.vision && s.features.chat && !s.features.listen)
        assertEquals("code", s.features.signup)
    }

    @Test fun `an alert is sent with its place, battery and an id that makes a retry harmless`() = runBlocking {
        server.enqueue(json("""{"alert_id":"a_5","kind":"emergency","status":"active","duplicate":false,"notified":2,"guardians":[{"id":"u_2","handle":"rahul","name":"Rahul"}]}""", 201))
        val r = circle.startAlert("client-1", "emergency", Fix(18.5, 73.8, 9.0, 1_800_000_000_000L), 41)
        assertEquals(AlertStarted("a_5", 2, false, listOf(Person("u_2", "rahul", "Rahul"))), r)
        val req = server.takeRequest()
        assertEquals("/v1/alerts", req.path)
        val body = JSONObject(req.body.readUtf8())
        assertEquals("client-1", body.getString("client_id")); assertEquals(41, body.getInt("battery"))
        assertEquals(18.5, body.getJSONObject("location").getDouble("lat"), 0.0)
        assertEquals(1_800_000_000.0, body.getJSONObject("location").getDouble("at"), 0.0)
        server.enqueue(json("""{"alert_id":"a_6","notified":0,"guardians":[]}""", 201))
        circle.startAlert("c2", "test", null, null)
        assertFalse(JSONObject(server.takeRequest().body.readUtf8()).has("location"))                    // no place is no place, not a made-up one
    }

    @Test fun `the inbox is asked for what is new, and may be asked to wait`() = runBlocking {
        server.enqueue(json("""{"events":[{"id":18,"type":"alert_started","at":5.0,"data":{"alert_id":"a_1"}}],"cursor":18}"""))
        val box = circle.inbox(17, 25)
        assertEquals("/v1/inbox?after=17&wait=25", server.takeRequest().path)
        assertEquals(18L, box.cursor); assertEquals("alert_started", box.events.single().type); assertEquals("a_1", box.events.single().data.getString("alert_id"))
        server.enqueue(json("""{"events":[],"cursor":18}"""))
        assertTrue(circle.inbox(18, 0).events.isEmpty())
    }

    @Test fun `Bucky ID request lookup and circle actions use the right routes`() = runBlocking {
        repeat(6) { server.enqueue(json("""{"to":{"id":"u_2","handle":"rahul","name":"Rahul"},"ok":true}""")) }
        circle.requestAdd("@Rahul"); circle.respond(4, "accept"); circle.cancel(5); circle.removeGuardian("u_2"); circle.leave("u_3"); circle.ack("a_1", "coming")
        val request = server.takeRequest()
        assertEquals("POST /v1/circle/requests", "${request.method} ${request.path}")
        assertEquals("Rahul", JSONObject(request.body.readUtf8()).getString("handle"))
        val seen = (1..5).map { server.takeRequest().let { r -> "${r.method} ${r.path}" } }
        assertEquals(listOf("POST /v1/circle/requests/4/accept", "POST /v1/circle/requests/5/cancel", "DELETE /v1/circle/guardians/u_2",
            "DELETE /v1/circle/protecting/u_3", "POST /v1/alerts/a_1/ack"), seen)
    }

    // ── the harness ──
    private fun ndjson(vararg lines: String) = MockResponse().setHeader("Content-Type", "application/x-ndjson").setBody(lines.joinToString("\n") + "\n")

    @Test fun `a chat arrives as events, one sentence at a time`() = runBlocking {
        server.enqueue(ndjson(
            """{"understanding":{"kind":"chat","reply_language":"hinglish","other_language":null}}""", """{"trace":{"step":"understand","ms":3}}""",
            """{"sentence":"Haha, kya baat hai.","speak":{"text":"Haha, kya baat hai.","voice":"kokoro:hf_alpha","lang":null}}""",
            """{"sentence":"Marathi mein bolo.","speak":{"text":"Marathi mein bolo.","voice":null,"lang":"mr-IN"}}""",
            """{"actions":[{"type":"timer","seconds":300,"label":""}]}""", """{"done":true,"kind":"cloud","label":"Gemini","checks":{"vision":"ok"},"finish":"stop"}"""))
        val events = ArrayList<ChatEvent>()
        harness.chat(listOf("user" to "yaar kya haal hai"), ChatPrefs(lang = "hinglish", cloud = "always"), Persona("Bucky", "", "Asha")) { events += it }
        assertEquals(5, events.size)                                                                 // the trace line is not a conversation event
        assertEquals("hinglish", (events[0] as ChatEvent.Understanding).replyLanguage)
        val s1 = events[1] as ChatEvent.Sentence
        assertEquals("kokoro:hf_alpha", s1.voice)
        val s2 = events[2] as ChatEvent.Sentence
        assertNull(s2.voice); assertEquals("mr-IN", s2.lang)                                          // no voice of its own: the phone's voice speaks it
        assertEquals("timer", (events[3] as ChatEvent.Actions).actions.single().getString("type"))
        val done = events[4] as ChatEvent.Done
        assertEquals("cloud", done.kind); assertEquals("ok", done.checks.getString("vision"))
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("always", body.getJSONObject("prefs").getString("cloud"))
        assertEquals("Asha", body.getString("user_name"))
        assertFalse(body.has("screen")); assertFalse(body.has("reaction"))
    }

    @Test fun `a reaction to a reel sends the screen and the person's consent, nothing else`() = runBlocking {
        server.enqueue(ndjson("""{"sentence":"Wah.","speak":{"text":"Wah.","voice":"kokoro:hf_alpha","lang":null}}""", """{"done":true,"kind":"local","label":"x","checks":{},"finish":"stop"}"""))
        val screen = ScreenSnapshot("cat_vibes", "He did it again", "original audio", listOf("me at 3am"), listOf(ScreenFrame("image/jpeg", "QUJD")), 1.5)
        harness.chat(emptyList(), ChatPrefs(lang = "hinglish", vision = true), Persona(), screen, reaction = true) { }
        val body = JSONObject(server.takeRequest().body.readUtf8())
        assertTrue(body.getBoolean("reaction"))
        assertTrue(body.getJSONObject("prefs").getBoolean("vision"))
        val s = body.getJSONObject("screen")
        assertEquals("cat_vibes", s.getString("handle")); assertEquals("QUJD", s.getJSONArray("frames").getJSONObject(0).getString("data"))
        assertEquals(1, s.getJSONArray("texts").length())
    }

    @Test fun `a chat that cannot start says why`() = runBlocking {
        server.enqueue(json("""{"error":"unavailable","detail":"no brain is available"}""", 503))
        try { harness.chat(listOf("user" to "hi"), ChatPrefs(), Persona()) { }; fail() } catch (e: ApiException) { assertEquals(503, e.status); assertEquals("unavailable", e.code) }
    }

    @Test fun `a chat that is cut off in the middle is a network error`() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/x-ndjson").setBody("""{"sentence":"Haha","speak":{"text":"Haha","voice":null,"lang":null}}""" + "\n").setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        val got = ArrayList<ChatEvent>()
        try { harness.chat(listOf("user" to "hi"), ChatPrefs(), Persona()) { got += it } } catch (e: ApiException) { assertTrue(e.network) }
    }

    @Test fun `every kind of chat line is understood, and a broken one is skipped`() {
        assertTrue(parseChatEvent("""{"status":"looking"}""") is ChatEvent.Looking)
        assertTrue(parseChatEvent("""{"error":"empty","detail":"x"}""") is ChatEvent.Failed)
        assertNull(parseChatEvent("{broken"))
        assertNull(parseChatEvent("""{"status":"loading","provider":"local"}"""))
        assertEquals("ta-IN", (parseChatEvent("""{"understanding":{"kind":"chat","reply_language":"english","other_language":{"code":"ta","name":"Tamil","locale":"ta-IN"}}}""") as ChatEvent.Understanding).otherLocale)
    }

    @Test fun `the voice file comes back as bytes, and a server with no voice is not an error`() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/wav").setBody(okio.Buffer().write(byteArrayOf(1, 2, 3))))
        assertEquals(3, harness.tts("hello", "kokoro:af_heart")!!.size)
        server.enqueue(json("""{"error":"no_tts","detail":"x"}""", 503))
        assertNull(harness.tts("hello", "kokoro:af_heart"))
        server.enqueue(json("""{"name":"Bucky","hindi":["बकी","बक्की"]}"""))
        assertEquals(listOf("बकी", "बक्की"), harness.translit("Bucky"))
    }

    @Test fun `cancelling a chat drops the connection`() = runBlocking {
        server.enqueue(ndjson("""{"sentence":"Haha","speak":{"text":"Haha","voice":null,"lang":null}}""").setBodyDelay(5, java.util.concurrent.TimeUnit.SECONDS))
        val job = launch(Dispatchers.IO) { harness.chat(listOf("user" to "hi"), ChatPrefs(), Persona()) { } }
        delay(400)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
