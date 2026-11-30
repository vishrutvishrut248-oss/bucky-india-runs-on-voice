package com.bucky.companion.alerts

import com.bucky.companion.core.intOrNull
import com.bucky.companion.core.objOrNull
import com.bucky.companion.core.str
import com.bucky.companion.net.AlertView
import com.bucky.companion.net.Person
import com.bucky.companion.net.Place
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** One thing that happened to this person, read from an inbox event or a push (the same JSON either way). */
sealed interface Incoming {
    data class Started(val alertId: String, val kind: String, val sender: Person, val message: String, val startedAt: Double, val place: Place?, val battery: Int?) : Incoming {
        /** An emergency sounds the siren; a test is a quiet notification, so that checking it works frightens nobody. */
        val loud get() = kind == "emergency"
    }
    data class Location(val alertId: String, val place: Place, val battery: Int?) : Incoming
    data class Resolved(val alertId: String, val status: String, val sender: Person) : Incoming
    data class Acked(val alertId: String, val by: Person, val ack: String) : Incoming
    data class Request(val requestId: Long, val from: Person) : Incoming
    data class Accepted(val by: Person) : Incoming
    data class Removed(val by: Person, val role: String) : Incoming
}

/** What has been handled already, so that an alert delivered twice (by push and by the inbox) sounds the siren once. */
interface SeenStore {
    fun firstTime(key: String): Boolean
}

class MemorySeen(private val limit: Int = 200) : SeenStore {
    private val keys = LinkedHashSet<String>()
    @Synchronized override fun firstTime(key: String): Boolean {
        if (!keys.add(key)) return false
        while (keys.size > limit) keys.remove(keys.first())
        return true
    }
}

class IncomingParser(private val seen: SeenStore = MemorySeen()) {
    /** null for something already handled, or a kind of news this version of the app does not know (it is ignored, not an error). */
    fun parse(eventId: Long?, type: String, data: JSONObject): Incoming? {
        if (eventId != null && eventId > 0 && !seen.firstTime("e$eventId")) return null
        return when (type) {
            "alert_started" -> {
                val id = data.str("alert_id")
                if (id.isEmpty() || !seen.firstTime("a$id")) null
                else Incoming.Started(id, data.str("kind", "emergency"), Person.from(data.objOrNull("sender")), data.str("message"), data.optDouble("started_at", 0.0), Place.from(data.objOrNull("location")), data.intOrNull("battery"))
            }
            "alert_location" -> {
                val place = Place.from(data) ?: return null
                Incoming.Location(data.str("alert_id"), place, data.intOrNull("battery"))
            }
            "alert_resolved" -> data.str("alert_id").let { id -> if (id.isEmpty() || !seen.firstTime("r$id")) null else Incoming.Resolved(id, data.str("status", "safe"), Person.from(data.objOrNull("sender"))) }
            "alert_ack" -> Incoming.Acked(data.str("alert_id"), Person.from(data.objOrNull("by")), data.str("ack", "seen"))
            "circle_request" -> Incoming.Request(data.optLong("request_id"), Person.from(data.objOrNull("from")))
            "circle_accepted" -> Incoming.Accepted(Person.from(data.objOrNull("by")))
            "circle_removed" -> Incoming.Removed(Person.from(data.objOrNull("by")), data.str("role"))
            else -> null
        }
    }

    /** For the start-up sync: true the first time this alert is announced, so that one found by asking the server is not announced again if the push or the inbox already did. */
    fun markStarted(alertId: String): Boolean = seen.firstTime("a$alertId")

    /** The data of a push message: {"type", "event_id", "payload": "<json>"} (bucky_server/notifier.py). */
    fun parsePush(data: Map<String, String>): Incoming? {
        val type = data["type"] ?: return null
        val payload = try { JSONObject(data["payload"] ?: "{}") } catch (e: Exception) { return null }
        return parse(data["event_id"]?.toLongOrNull(), type, payload)
    }
}

/** The alerts of the people this person protects that are going on right now, as the screens show them: who, where, how long ago, who has answered. */
class AlertBoard {
    private val _alerts = MutableStateFlow<Map<String, AlertView>>(emptyMap())
    val alerts: StateFlow<Map<String, AlertView>> get() = _alerts

    fun replace(all: List<AlertView>) { _alerts.value = all.filter { it.active }.associateBy { it.id } }

    fun apply(change: Incoming) {
        when (change) {
            is Incoming.Started -> _alerts.value = _alerts.value + (change.alertId to AlertView(change.alertId, change.kind, "active", change.sender, change.message, change.startedAt, change.startedAt, change.place, change.battery, emptyList()))
            is Incoming.Location -> _alerts.value[change.alertId]?.let { a -> _alerts.value = _alerts.value + (a.id to a.copy(location = change.place, battery = change.battery ?: a.battery)) }
            is Incoming.Resolved -> _alerts.value = _alerts.value - change.alertId
            else -> Unit
        }
    }

    fun hasActiveEmergency() = _alerts.value.values.any { it.active && !it.isTest }
}
