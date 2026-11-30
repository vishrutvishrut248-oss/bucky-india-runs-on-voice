package com.bucky.companion.data

/**
 * AI keys that ship inside the app, so a fresh install works with nothing typed.
 *
 * The values are NOT written in this file: `tools/bake-keys.py` replaces the EMPTY placeholders at build
 * time and the build output is deleted right after the APK is made. Anything typed in Settings overrides
 * these; clearing a field falls back here instead of leaving the app keyless.
 */
object BuiltInKeys {
    const val GEMINI: String = "__GEMINI_KEY__"
    const val GROQ: String = "__GROQ_KEY__"
    const val OPENROUTER: String = "__OPENROUTER_KEY__"
    const val NVIDIA: String = "__NVIDIA_KEY__"
    const val MISTRAL: String = "__MISTRAL_KEY__"

    fun clean(v: String): String = if (v.startsWith("__") && v.endsWith("__")) "" else v

    val any: Boolean get() = clean(GEMINI).isNotEmpty() || clean(GROQ).isNotEmpty() ||
        clean(OPENROUTER).isNotEmpty() || clean(NVIDIA).isNotEmpty() || clean(MISTRAL).isNotEmpty()
}
