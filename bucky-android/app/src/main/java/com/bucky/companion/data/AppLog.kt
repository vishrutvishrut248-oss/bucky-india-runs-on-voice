package com.bucky.companion.data

import android.util.Log
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * What the app has been doing, kept in memory (the last 400 lines) and shown in Diagnostics. A phone that does not do what was expected is the normal case for the first runs of a voice assistant,
 * and "what did it hear, and why did it do that" has to be answerable without a computer. Nothing here is written to disk or sent anywhere, and no audio is ever kept.
 */
object AppLog {
    private val lines = ArrayDeque<String>()
    private val fmt = object : ThreadLocal<SimpleDateFormat>() { override fun initialValue() = SimpleDateFormat("HH:mm:ss", Locale.US) }

    @Synchronized fun add(tag: String, message: String) {
        val line = "${fmt.get()!!.format(Date())} [$tag] $message"
        lines.addLast(line)
        while (lines.size > 400) lines.removeFirst()
        try { Log.i("Bucky", "[$tag] $message") } catch (e: Throwable) { /* a unit test */ }
    }

    @Synchronized fun text(): String = lines.joinToString("\n")
    @Synchronized fun lastLines(n: Int = 60): List<String> = lines.toList().takeLast(n)
    @Synchronized fun clear() = lines.clear()
}
