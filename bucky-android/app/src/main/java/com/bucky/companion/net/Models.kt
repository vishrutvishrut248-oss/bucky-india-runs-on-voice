package com.bucky.companion.net

import com.bucky.companion.core.doubleOrNull
import com.bucky.companion.core.intOrNull
import com.bucky.companion.core.list
import com.bucky.companion.core.objOrNull
import com.bucky.companion.core.str
import org.json.JSONObject

/** What the server says, as plain values. Everything is read defensively: a missing field is a default, never a crash in the middle of an emergency. */
data class Person(val id: String, val handle: String, val name: String) {
    companion object {
        fun from(o: JSONObject?) = Person(o?.str("id") ?: "", o?.str("handle") ?: "", o?.str("name") ?: "Someone")
    }
}

data class Member(val person: Person, val requestId: Long, val since: Double) {
    companion object {
        fun from(o: JSONObject) = Member(Person.from(o), o.optLong("request_id"), o.optDouble("since", 0.0))
    }
}

data class CircleView(val guardians: List<Member>, val protecting: List<Member>, val outgoing: List<Member>, val incoming: List<Member>) {
    companion object {
        val Empty = CircleView(emptyList(), emptyList(), emptyList(), emptyList())
        fun from(o: JSONObject) = CircleView(o.list("guardians").map(Member::from), o.list("protecting").map(Member::from), o.list("outgoing").map(Member::from), o.list("incoming").map(Member::from))
    }
}

data class Place(val lat: Double, val lon: Double, val accuracyM: Double?, val atMs: Long?) {
    companion object {
        fun from(o: JSONObject?): Place? {
            if (o == null) return null
            val lat = o.doubleOrNull("lat") ?: return null
            val lon = o.doubleOrNull("lon") ?: return null
            return Place(lat, lon, o.doubleOrNull("accuracy"), o.doubleOrNull("at")?.let { (it * 1000).toLong() })
        }
    }
}

data class Recipient(val person: Person, val ack: String, val ackAt: Double?)

data class AlertView(
    val id: String, val kind: String, val status: String, val sender: Person, val message: String, val startedAt: Double, val updatedAt: Double,
    val location: Place?, val battery: Int?, val recipients: List<Recipient>,
) {
    val active get() = status == "active"
    val isTest get() = kind == "test"

    companion object {
        fun from(o: JSONObject) = AlertView(
            o.str("id"), o.str("kind", "emergency"), o.str("status", "active"), Person.from(o.objOrNull("sender")), o.str("message"), o.optDouble("started_at", 0.0), o.optDouble("updated_at", 0.0),
            Place.from(o.objOrNull("location")), o.intOrNull("battery"), o.list("recipients").map { Recipient(Person.from(it.objOrNull("user")), it.str("ack"), it.doubleOrNull("ack_at")) },
        )
    }
}

data class ActiveAlerts(val mine: AlertView?, val incoming: List<AlertView>) {
    companion object {
        val None = ActiveAlerts(null, emptyList())
        fun from(o: JSONObject?) = if (o == null) None else ActiveAlerts(o.objOrNull("mine")?.let(AlertView::from), o.list("incoming").map(AlertView::from))
    }
}

data class Features(val circle: Boolean, val push: Boolean, val chat: Boolean, val listen: Boolean, val tts: Boolean, val vision: Boolean, val signup: String, val agent: Boolean = false) {
    companion object {
        val None = Features(false, false, false, false, false, false, "closed", false)
        fun from(o: JSONObject?) = if (o == null) None else Features(o.optBoolean("circle"), o.optBoolean("push"), o.optBoolean("chat"), o.optBoolean("listen"), o.optBoolean("tts"), o.optBoolean("vision"), o.str("signup", "closed"), o.optBoolean("agent"))
    }
}

/** The public half of the server's Firebase project (not a secret: every Android app ships these). With it the phone sets push up by itself; nobody types anything. */
data class PushClient(val apiKey: String, val appId: String, val projectId: String, val senderId: String) {
    companion object {
        fun from(o: JSONObject?): PushClient? {
            if (o == null) return null
            val c = PushClient(o.str("api_key"), o.str("app_id"), o.str("project_id"), o.str("sender_id"))
            return c.takeIf { it.apiKey.isNotEmpty() && it.appId.isNotEmpty() && it.projectId.isNotEmpty() }
        }
    }
}

data class State(val me: Person, val circle: CircleView, val alerts: ActiveAlerts, val cursor: Long, val features: Features, val pushClient: PushClient? = null) {
    companion object {
        fun from(o: JSONObject) = State(Person.from(o.objOrNull("me")), CircleView.from(o.objOrNull("circle") ?: JSONObject()), ActiveAlerts.from(o.objOrNull("alerts")), o.optLong("cursor"),
            Features.from(o.objOrNull("features")), PushClient.from(o.objOrNull("push_client")))
    }
}

data class Registered(val userId: String, val token: String, val handle: String, val name: String)

data class InboxEvent(val id: Long, val type: String, val atSeconds: Double, val data: JSONObject) {
    companion object {
        fun from(o: JSONObject) = InboxEvent(o.optLong("id"), o.str("type"), o.optDouble("at", 0.0), o.objOrNull("data") ?: JSONObject())
    }
}

data class Inbox(val events: List<InboxEvent>, val cursor: Long)

data class AlertStarted(val alertId: String, val notified: Int, val duplicate: Boolean, val guardians: List<Person>)

/** A fix of the phone's position, in the shape the server takes. */
data class Fix(val lat: Double, val lon: Double, val accuracyM: Double?, val atMs: Long) {
    fun toJson(): JSONObject = JSONObject().put("lat", lat).put("lon", lon).apply { accuracyM?.let { put("accuracy_m", it) } }.put("at", atMs / 1000.0)
}
