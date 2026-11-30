package com.bucky.companion.net

import com.bucky.companion.core.jsonOf
import com.bucky.companion.core.list
import com.bucky.companion.core.str
import org.json.JSONObject

/** The circle, the alerts and the inbox: bucky_server/app.py, route by route. */
class CircleApi(val client: ApiClient) : InboxSource {
    suspend fun health(): Features = Features.from(client.get("/v1/health").optJSONObject("features"))

    suspend fun register(handle: String, name: String, signupCode: String, pushToken: String? = null): Registered {
        val out = client.post("/v1/register", jsonOf("handle" to handle, "name" to name, "signup_code" to signupCode, "push_token" to pushToken))
        return Registered(out.str("user_id"), out.str("token"), out.str("handle"), out.str("name"))
    }

    suspend fun state(): State = State.from(client.get("/v1/state"))
    suspend fun circle(): CircleView = CircleView.from(client.get("/v1/circle"))

    suspend fun setPush(token: String) { client.put("/v1/push", jsonOf("token" to token, "platform" to "fcm")) }

    /** Instagram-style: people whose Bucky ID starts with [prefix] (3+ letters). */
    suspend fun search(prefix: String): List<Person> {
        val q = java.net.URLEncoder.encode(prefix.trim().removePrefix("@").lowercase(), "UTF-8")
        val o = client.get("/v1/users/search?q=$q")
        val a = o.optJSONArray("people") ?: o.optJSONArray("users") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Person.from(it) }.filter { it.handle.isNotEmpty() }
    }

    suspend fun requestAdd(handle: String): Person = Person.from(client.post("/v1/circle/requests", jsonOf("handle" to handle.trim().removePrefix("@"))).optJSONObject("to"))
    suspend fun respond(requestId: Long, action: String) { client.post("/v1/circle/requests/$requestId/$action") }
    suspend fun cancel(requestId: Long) = respond(requestId, "cancel")
    suspend fun removeGuardian(userId: String) { client.delete("/v1/circle/guardians/$userId") }
    suspend fun leave(userId: String) { client.delete("/v1/circle/protecting/$userId") }

    suspend fun startAlert(clientId: String, kind: String, fix: Fix?, battery: Int?, message: String = ""): AlertStarted {
        val out = client.post("/v1/alerts", jsonOf("client_id" to clientId, "kind" to kind, "location" to fix?.toJson(), "battery" to battery, "message" to message.ifEmpty { null }))
        return AlertStarted(out.str("alert_id"), out.optInt("notified"), out.optBoolean("duplicate"), out.list("guardians").map { Person.from(it) })
    }

    suspend fun sendLocation(alertId: String, fix: Fix, battery: Int?) { client.post("/v1/alerts/$alertId/location", jsonOf("location" to fix.toJson(), "battery" to battery)) }
    suspend fun resolve(alertId: String, status: String) { client.post("/v1/alerts/$alertId/resolve", jsonOf("status" to status)) }
    suspend fun ack(alertId: String, ack: String) { client.post("/v1/alerts/$alertId/ack", jsonOf("ack" to ack)) }
    suspend fun alert(alertId: String): AlertView = AlertView.from(client.get("/v1/alerts/$alertId"))

    /** News since `after`. With `waitSeconds` > 0 the server holds the request until there is some (or the time is up). */
    override suspend fun inbox(after: Long, waitSeconds: Int): Inbox {
        val http = if (waitSeconds > 0) client.patient(waitSeconds + 15L) else client.http
        val out = client.get("/v1/inbox?after=$after&wait=$waitSeconds", http)
        return Inbox(out.list("events").map(InboxEvent::from), out.optLong("cursor", after))
    }

    suspend fun deleteAccount() { client.delete("/v1/me") }
    suspend fun rawMe(): JSONObject = client.get("/v1/me")
}
