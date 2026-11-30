package com.bucky.companion.wake

/** What the server's recogniser heard at the start of a conversation, compared with the friend's name. */
enum class NameHeard { No, Yes, OnlyName }

/**
 * The second look at the wake word. The phone's spotter is small and eager; the server's recogniser is far better. When the spotter was not very sure, the first thing the server writes down
 * must contain the friend's name (or a way of spelling how it sounds), or the "wake" was the room talking, and nothing is answered. Spellings are compared by a skeleton (case, double letters,
 * "ck" and "c" and "q" as k, "y" "ie" "ee" as i, Devanagari matras and halant) so that "Bucky", "bucky,", "Bukki" and "बक्की" are one name.
 */
class NameVerifier(val latinNames: List<String>, val devanagariNames: List<String>, private val lookAt: Int = 4) {
    private val keys: Set<String> = (latinNames.map(::latinKey) + devanagariNames.map(::devanagariKey)).filter { it.length >= 2 }.toSet()

    /**
     * "baaki" ("the rest") sounds like "Bucky", and the server's recogniser writes the name itself as "Baki". Such a spelling is the name only as the FIRST word, and only when the next word is not
     * one "baaki" is normally followed by ("baaki sab theek hai", "baaki kaam"). The same rule as bucky_server/agent/gate.py; both are tested against gate_fixtures.json.
     */
    private fun isName(words: List<String>, i: Int): Boolean {
        val w = words[i]
        if (w !in keys) return false
        if (w !in AMBIGUOUS) return true
        return i == 0 && (words.size == 1 || words[1] !in FOLLOWERS)
    }

    fun check(transcript: String): NameHeard {
        val words = tokens(transcript)
        if (words.isEmpty()) return NameHeard.No
        val hit = (0 until minOf(lookAt, words.size)).firstOrNull { isName(words, it) } ?: -1
        if (hit < 0) return NameHeard.No
        val rest = words.size - 1
        return if (rest <= 0) NameHeard.OnlyName else NameHeard.Yes
    }

    private fun tokens(text: String): List<String> = Regex("[\\p{L}\\p{M}']+").findAll(text).map { w -> if (w.value.any { it in 'ऀ'..'ॿ' }) devanagariKey(w.value) else latinKey(w.value) }.toList()

    companion object {
        /**
         * "Bucky" as a recogniser writes it. Run for real on this build's own server (a Hindi voice saying "Bucky, aaj ka mausam kaisa hai?" through the Hinglish recogniser), it wrote "Baki": so "baki"
         * and "बाकी" count, which means the look-alike word itself passes this check. What the check still stops is the spotter waking on speech that has nothing like the name in it.
         */
        val BUCKY_LATIN = listOf("bucky", "buckey", "bukki", "bukky", "bucki", "baki", "bakki")

        val AMBIGUOUS: Set<String> by lazy { setOf(latinKey("baki"), devanagariKey("बाकी")) }
        val FOLLOWERS: Set<String> by lazy {
            listOf("sab", "sabhi", "sabko", "sara", "saara", "saare", "saari", "hai", "hain", "he", "tha", "thi", "the", "kaam", "log", "logon", "din", "paise", "paisa", "cheez", "cheezein", "bacha",
                "bache", "bachi", "rah", "reh", "raha", "rahi", "rahe", "rehta", "ka", "ki", "ke", "ko", "se", "mein", "bhi", "kuch", "baat", "baatein", "part", "amount", "time", "hisab", "hisaab").map(::latinKey).toSet() +
                listOf("सब", "सभी", "सारा", "सारे", "है", "हैं", "था", "थी", "थे", "काम", "लोग", "दिन", "पैसे", "बचा", "बचे", "रह", "रहा", "का", "की", "के", "को", "से", "में", "भी", "कुछ", "बात").map(::devanagariKey).toSet()
        }

        fun forBucky() = NameVerifier(BUCKY_LATIN, WakeWords.Bucky.names + listOf("बाकी", "बकि"))

        fun latinKey(word: String): String {
            var w = word.lowercase().replace("'s", "").replace("'", "")
            w = w.replace("ck", "k").replace("cc", "k").replace("c", "k").replace("q", "k").replace("ee", "i").replace("ie", "i").replace("ey", "i").replace("y", "i")
            return w.replace(Regex("(.)\\1+"), "$1")
        }

        fun devanagariKey(word: String): String {
            val w = word.replace("्", "").replace("ि", "ी").replace("ु", "ू").replace("ँ", "").replace("ं", "").replace("़", "")
            return w.replace(Regex("(.)\\1+"), "$1")
        }
    }
}
