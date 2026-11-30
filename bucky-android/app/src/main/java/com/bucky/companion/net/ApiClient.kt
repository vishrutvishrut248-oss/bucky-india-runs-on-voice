package com.bucky.companion.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The server said no (status, a stable `code` to switch on, and a sentence for a person), or could not be reached (status 0, code "network"). */
class ApiException(val status: Int, val code: String, message: String) : Exception(message) {
    val network get() = status == 0
    val retryable get() = status == 0 || status == 429 || status >= 500
}

fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(ApiException(0, "network", e.message ?: "could not reach the server"))
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response)
        }
    })
}

/** One server, one login. Every call is a suspend function that either returns JSON or throws ApiException; nothing here knows what the JSON means (CircleApi and HarnessApi do). */
open class ApiClient(baseUrl: String, token: String = "", val http: OkHttpClient = defaultHttpClient()) {
    @Volatile var baseUrl: String = baseUrl.trim().trimEnd('/')
    @Volatile var token: String = token

    val configured get() = baseUrl.toHttpUrlOrNull() != null

    fun request(path: String): Request.Builder {
        val url = (baseUrl + path).toHttpUrlOrNull() ?: throw ApiException(0, "bad_url", "the server address is not valid: $baseUrl")
        val b = Request.Builder().url(url)
        if (token.isNotEmpty()) b.header("Authorization", "Bearer $token")
        return b
    }

    private fun jsonBody(body: JSONObject?) = (body?.toString() ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType())

    suspend fun call(builder: Request.Builder, client: OkHttpClient = http): JSONObject {
        client.newCall(builder.build()).await().use { resp ->
            val text = try { resp.body?.string().orEmpty() } catch (e: IOException) { throw ApiException(0, "network", e.message ?: "the connection broke") }
            val json = try { if (text.isBlank()) JSONObject() else JSONObject(text) } catch (e: Exception) { null }
            if (resp.isSuccessful) return json ?: throw ApiException(resp.code, "bad_reply", "the server's answer was not JSON")
            throw ApiException(resp.code, json?.optString("error").orEmpty().ifEmpty { "http_${resp.code}" }, json?.optString("detail").orEmpty().ifEmpty { "the server said ${resp.code}" })
        }
    }

    suspend fun get(path: String, client: OkHttpClient = http) = call(request(path).get(), client)
    suspend fun post(path: String, body: JSONObject? = null, client: OkHttpClient = http) = call(request(path).post(jsonBody(body)), client)
    suspend fun put(path: String, body: JSONObject? = null) = call(request(path).put(jsonBody(body)))
    suspend fun patch(path: String, body: JSONObject? = null) = call(request(path).patch(jsonBody(body)))
    suspend fun delete(path: String) = call(request(path).delete())

    /** A client whose reads may wait this long: a long poll holds the connection open for up to half a minute. */
    fun patient(seconds: Long): OkHttpClient = http.newBuilder().readTimeout(seconds, TimeUnit.SECONDS).build()
}
