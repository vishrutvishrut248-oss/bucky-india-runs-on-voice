package com.bucky.companion.wake

import org.json.JSONArray

/**
 * What the wake-word recogniser is allowed to hear. Vosk with a run-time grammar of a handful of words is far more reliable than any open-vocabulary spotter that was tried (see
 * docs/research/2026-11-26-open-questions.md section 3), but it only knows words of its model: the small Hindi model knows Devanagari, so the friend's name goes in as the spellings the
 * server's transliterator gives ("Bucky" is बकी or बक्की), next to the words that matter in an emergency.
 */
data class WakeWords(val names: List<String>, val emergency: List<String>, val help: List<String>, val cancel: List<String>) {
    val all get() = (names + emergency + help + cancel).distinct()

    /** The grammar as Vosk takes it: a JSON array of the words, and "[unk]" for everything else (which makes the recogniser say *nothing* about speech that is not one of them). */
    fun grammarJson(): String = JSONArray().also { a -> all.forEach(a::put); a.put("[unk]") }.toString()

    companion object {
        val EMERGENCY = listOf("इमरजेंसी", "एमरजेंसी")
        val HELP = listOf("बचाओ", "मदद")
        val CANCEL = listOf("कैंसल")                       // one word, on purpose: "ruko" (wait) is said all day, and a cancel can end a countdown

        /** The default friend. Another name needs its spellings from the server (POST /v1/translit). */
        val Bucky = WakeWords(listOf("बकी", "बक्की"), EMERGENCY, HELP, CANCEL)

        fun forName(spellings: List<String>) = WakeWords(spellings.map { it.trim() }.filter { it.isNotEmpty() }.distinct().ifEmpty { Bucky.names }, EMERGENCY, HELP, CANCEL)
    }
}
