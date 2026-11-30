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
    // ── KEY HIDING ── anything that looks like an API key is replaced before it can reach the log,
    // logcat, a diagnose paste or a screenshot. Patterns cover every provider the app talks to.
    private val KEY_PATTERNS = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{20,}"),                      // Google / Gemini
        Regex("AQ\\.[0-9A-Za-z_\\-]{20,}"),                    // Gemini newer-format keys
        Regex("gsk_[0-9A-Za-z]{20,}"),                           // Groq
        Regex("sk-or-v1-[0-9a-f]{20,}"),                         // OpenRouter
        Regex("nvapi-[0-9A-Za-z_\\-]{20,}"),                    // NVIDIA NIM
        Regex("mstrl_[0-9A-Za-z_\\-]{16,}"),                    // Mistral
        Regex("(?i)(api[_-]?key|authorization|bearer)\\s*[:=]\\s*[^\\s,;}]+"),
    )

    /** The same text with every key-shaped string blanked out. */
    fun scrub(message: String): String {
        var out = message
        for (p in KEY_PATTERNS) out = p.replace(out, "***hidden***")
        return out
    }

    private val lines = ArrayDeque<String>()
    private val fmt = object : ThreadLocal<SimpleDateFormat>() { override fun initialValue() = SimpleDateFormat("HH:mm:ss", Locale.US) }

    @Synchronized fun add(tag: String, message: String) {
        val safe = scrub(message)
        val line = "${fmt.get()!!.format(Date())} [$tag] $safe"
        lines.addLast(line)
        while (lines.size > 400) lines.removeFirst()
        try { Log.i("Bucky", "[$tag] $safe") } catch (e: Throwable) { /* a unit test */ }
    }

    @Synchronized fun text(): String = lines.joinToString("\n")
    @Synchronized fun lastLines(n: Int = 60): List<String> = lines.toList().takeLast(n)
    @Synchronized fun clear() = lines.clear()
}
