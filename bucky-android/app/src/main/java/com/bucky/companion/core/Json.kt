package com.bucky.companion.core

import org.json.JSONArray
import org.json.JSONObject

/** Small helpers over org.json: the app talks JSON to its server and keeps its settings in it, and nothing else is needed. */
fun JSONObject.str(key: String, default: String = ""): String = if (isNull(key)) default else optString(key, default)

fun JSONObject.strOrNull(key: String): String? = if (isNull(key) || !has(key)) null else optString(key).ifEmpty { null }

fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key) || !has(key)) null else optDouble(key).takeIf { !it.isNaN() }

fun JSONObject.longOrNull(key: String): Long? = if (isNull(key) || !has(key)) null else optLong(key)

fun JSONObject.intOrNull(key: String): Int? = if (isNull(key) || !has(key)) null else optInt(key)

fun JSONObject.objOrNull(key: String): JSONObject? = optJSONObject(key)

fun JSONObject.list(key: String): List<JSONObject> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

fun jsonOf(vararg pairs: Pair<String, Any?>): JSONObject {
    val o = JSONObject()
    for ((k, v) in pairs) if (v != null) o.put(k, v)
    return o
}

fun parseObject(text: String): JSONObject? = try { JSONObject(text) } catch (e: Exception) { null }
