package com.bucky.companion.brain

/** Lightweight local script/language heuristic used only to choose the Android text-to-speech locale. */
object TextLanguage {
    private val hinglish = setOf(
        "hai", "hain", "hoon", "hun", "kya", "kyaa", "kaise", "kaisa", "kaisi", "kyun", "kyu", "kab", "kahan", "kaun", "nahi", "nahin", "nhi", "mat", "yaar", "bhai", "dost",
        "main", "mai", "tum", "tumhe", "tumhara", "tumhari", "aap", "aapka", "mera", "meri", "mere", "mujhe", "mujhko", "hum", "humko", "tera", "teri", "tu", "tujhe",
        "karo", "karna", "karta", "kar", "batao", "bata", "bolo", "suno", "suna", "dekho", "aaj", "kal", "abhi", "baad", "pehle", "achha", "accha", "theek", "thik",
        "bahut", "bohot", "thoda", "kuch", "koi", "sab", "aur", "par", "lekin", "phir", "fir", "bhi", "toh", "to", "ka", "ki", "ke", "ko", "se", "mein", "me", "hai.", "haan",
    )

    fun language(text: String): String {
        if (text.any { it.code in 0x0900..0x097F }) return "hindi"
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{N}']+")).filter { it.isNotEmpty() }
        val hindi = words.count { it in hinglish }
        return if (words.size >= 4 && hindi == 0) "english" else "hinglish"
    }
}
