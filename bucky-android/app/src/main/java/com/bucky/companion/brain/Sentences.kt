package com.bucky.companion.brain

/** Splits streamed answer text into speakable sentences as the provider writes them. No on-device language model is involved. */
class Sentences(private val maxLen: Int = 400) {
    private val buf = StringBuilder()
    private val titles = setOf("dr", "mr", "mrs", "ms", "prof", "st", "no", "etc", "vs", "sr", "jr", "inc", "ltd")

    fun feed(piece: String): List<String> {
        buf.append(piece)
        val out = mutableListOf<String>()
        var cut: Int
        while (true) {
            cut = -1
            for (i in buf.indices) {
                val c = buf[i]
                val last = i == buf.length - 1
                if (!last && buf[i + 1] != ' ') continue
                when (c) {
                    '।', '\n' -> cut = i
                    '!', '?' -> if (i >= 1) cut = i
                    '.' -> {
                        if (last) continue
                        val word = buf.substring(0, i).takeLastWhile { it.isLetter() }.lowercase()
                        if (word.length > 1 && word !in titles) cut = i
                    }
                }
                if (cut >= 0) break
            }
            if (cut < 0 && buf.length > maxLen) cut = buf.lastIndexOf(' ', maxLen).coerceAtLeast(40)
            if (cut < 0) break
            val sentence = buf.substring(0, cut + 1).trim()
            buf.delete(0, cut + 1)
            if (sentence.isNotEmpty()) out += sentence
        }
        return out
    }

    fun flush(): List<String> {
        val rest = buf.toString().trim()
        buf.clear()
        return if (rest.isEmpty()) emptyList() else listOf(rest)
    }
}
