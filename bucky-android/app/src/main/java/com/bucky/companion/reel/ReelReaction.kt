package com.bucky.companion.reel

/** Where the words for a Reel reaction came from. No option implies that Bucky watched or understood the video itself. */
enum class ReelContextSource(val sourceLabel: String) {
    AUDIO_TRANSCRIPT("Text-only guess · audio transcript"),
    CAPTION("Text-only guess · caption"),
    ON_SCREEN_TEXT("Text-only guess · on-screen text"),
    CAPTION_AND_ON_SCREEN_TEXT("Text-only guess · caption + screen text"),
    NONE("No readable text · no content guess"),
}

/** A short, explicitly text-based reaction about a visible Reel. */
data class ReelReaction(
    val signature: String,
    val emoji: String,
    val mood: String,
    val evidence: String,
    val source: ReelContextSource,
    val atMs: Long = System.currentTimeMillis(),
)

/** Tiny on-device keyword heuristic: zero chat tokens and no uploaded screenshot. It is a guess from words, not a claim to understand the video. */
object ReelMood {
    private val funny = Regex("\\b(lol|lmao|haha+|hilarious|funny|joke|comedy|meme|rofl)\\b|😂|🤣|मज़ेदार|मजेदार|हँसी|हंसी|जोक", RegexOption.IGNORE_CASE)
    private val sad = Regex("\\b(sad|cry|crying|miss you|lonely|alone|heartbreak|grief|sorry)\\b|😢|😭|💔|दुख|उदास|रोना|याद आ", RegexOption.IGNORE_CASE)
    private val angry = Regex("\\b(angry|anger|hate|furious|fight|annoyed)\\b|😡|🤬|गुस्सा|नफरत|लड़ाई", RegexOption.IGNORE_CASE)
    private val surprise = Regex("\\b(wow|what|really|unbelievable|shocking|surprise|omg)\\b|😮|😲|🤯|अरे|सच में|कमाल", RegexOption.IGNORE_CASE)
    private val love = Regex("\\b(love|cute|beautiful|sweet|adorable|romantic)\\b|🥰|😍|❤️|प्यार|प्यारा|खूबसूरत", RegexOption.IGNORE_CASE)
    private val inspiring = Regex("\\b(motivat|inspir|success|never give up|keep going|dream|work hard)\\b|💪|✨|मेहनत|हिम्मत|सपना|संघर्ष", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")

    fun react(signature: String, transcript: String, caption: String = "", texts: List<String> = emptyList()): ReelReaction {
        val heard = clean(transcript)
        val captionText = clean(caption)
        val screenText = clean(texts.joinToString(" "))
        val source = when {
            heard.isNotEmpty() -> ReelContextSource.AUDIO_TRANSCRIPT
            captionText.isNotEmpty() && screenText.isNotEmpty() -> ReelContextSource.CAPTION_AND_ON_SCREEN_TEXT
            captionText.isNotEmpty() -> ReelContextSource.CAPTION
            screenText.isNotEmpty() -> ReelContextSource.ON_SCREEN_TEXT
            else -> ReelContextSource.NONE
        }
        val sample = when (source) {
            ReelContextSource.AUDIO_TRANSCRIPT -> heard
            ReelContextSource.CAPTION -> captionText
            ReelContextSource.ON_SCREEN_TEXT -> screenText
            ReelContextSource.CAPTION_AND_ON_SCREEN_TEXT -> "$captionText $screenText"
            ReelContextSource.NONE -> ""
        }.take(220)

        if (sample.isBlank()) return ReelReaction(signature, "🤔", "No usable text", "", ReelContextSource.NONE)
        val (emoji, mood) = when {
            funny.containsMatchIn(sample) -> "😂" to "Funny"
            sad.containsMatchIn(sample) -> "🥺" to "Emotional"
            angry.containsMatchIn(sample) -> "😤" to "Angry energy"
            surprise.containsMatchIn(sample) -> "😮" to "Surprised"
            love.containsMatchIn(sample) -> "🥰" to "Sweet"
            inspiring.containsMatchIn(sample) -> "💪" to "Motivating"
            else -> "👀" to "Unclear mood"
        }
        return ReelReaction(signature, emoji, mood, sample, source)
    }

    private fun clean(value: String): String = value.replace(spaces, " ").trim()
}
