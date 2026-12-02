package com.amantran.app.logic

import com.amantran.app.model.Lang

/** Which language a text is in, and which capitalised words are names rather than words. */
object MessageTranslate {
    private val GUJARATI = Regex("[\\u0A80-\\u0AFF]")
    private val DEVANAGARI = Regex("[\\u0900-\\u097F]")
    private val LETTER = Regex("[\\p{L}]")

    /** The language a text is written in, judged by its script. */
    fun scriptOf(text: String): Lang = when {
        GUJARATI.containsMatchIn(text) -> Lang.GU
        DEVANAGARI.containsMatchIn(text) -> Lang.HI
        else -> Lang.EN
    }

    /**
     * The language a message is written in: the script most of its letters are in ({tags} and
     * the odd English word in a Hindi message don't count). [fallback] when it has no letters.
     */
    fun languageOf(text: String, fallback: Lang): Lang {
        val bare = text.replace(Regex("\\{[a-z_][a-z0-9_]*\\}|https?://\\S+"), "")
        var en = 0
        var hi = 0
        var gu = 0
        for (c in bare) {
            when {
                c in 'A'..'Z' || c in 'a'..'z' -> en++
                c in '\u0900'..'\u097F' -> hi++
                c in '\u0A80'..'\u0AFF' -> gu++
            }
        }
        if (en + hi + gu == 0) return fallback
        return when (maxOf(en, hi, gu)) {
            gu -> Lang.GU
            hi -> Lang.HI
            else -> Lang.EN
        }
    }

    /** Capitalised words that aren't names, so they are translated as usual. */
    val NOT_NAMES = setOf(
        "i", "dear", "whatsapp", "please", "the", "a", "an", "we", "our", "you", "your", "with", "and", "to", "of", "on", "at", "in",
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        // Everyday invitation words that are often capitalised but should be translated.
        "team", "family", "wedding", "reception", "ceremony", "engagement", "party", "birthday", "anniversary",
        "dinner", "lunch", "breakfast", "function", "celebration", "invitation", "card", "date", "venue", "time",
        "hall", "hotel", "garden", "lawn", "temple", "house", "home", "road", "street", "kindly", "regards",
        "thanks", "thank", "love", "best", "warm", "warmest", "yours", "sincerely", "blessings", "rsvp", "no", "yes",
        "this", "that", "these", "it", "he", "she", "they", "his", "her", "their", "my", "me", "us", "all", "everyone",
        "hello", "hi", "namaste", "congratulations", "welcome", "join", "come", "see", "save", "note", "venue",
    )

    private val WORD = Regex("[A-Za-z][A-Za-z'.]*")

    /** True when a typed value is a name or names, like "Rita & Parth" or "Shubh Banquet, Surat". */
    fun looksLikeNames(value: String): Boolean {
        if (scriptOf(value) != Lang.EN) return false
        val words = WORD.findAll(value).map { it.value.trimEnd('.') }.filter { it.lowercase() != "and" }.toList()
        if (words.isEmpty() || words.size > 6) return false
        if (words.any { !it[0].isUpperCase() || it.lowercase() in NOT_NAMES }) return false
        return words.size >= 2 || value.contains('&')
    }
}
