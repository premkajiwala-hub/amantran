package com.amantran.app.logic

import com.amantran.app.model.Lang

/**
 * Prepares a message for translation without breaking it: {tags} and line breaks are kept exactly
 * as they are, and only the words between them are sent to the translator.
 */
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

    /** True when a name has no letters of [lang]'s script (e.g. an English name in a Gujarati message). */
    fun needsScript(name: String, lang: Lang): Boolean =
        lang != Lang.EN && name.isNotBlank() && scriptOf(name) != lang

    /** A piece of the message: words to translate, or a part to keep (a {tag}, a line break, spaces). */
    data class Piece(val text: String, val translate: Boolean)

    fun pieces(template: String): List<Piece> {
        val out = mutableListOf<Piece>()
        val keep = Regex("\\{[a-z_][a-z0-9_]*\\}|\\n")
        var last = 0
        for (m in keep.findAll(template)) {
            addText(out, template.substring(last, m.range.first))
            out += Piece(m.value, false)
            last = m.range.last + 1
        }
        addText(out, template.substring(last))
        return out
    }

    /** Splits off leading and trailing spaces and punctuation-only runs so only words are translated. */
    private fun addText(out: MutableList<Piece>, text: String) {
        if (text.isEmpty()) return
        if (!LETTER.containsMatchIn(text)) {
            out += Piece(text, false)
            return
        }
        val lead = text.takeWhile { it.isWhitespace() }
        val trail = text.substring(lead.length).takeLastWhile { it.isWhitespace() }
        val core = text.substring(lead.length, text.length - trail.length)
        if (lead.isNotEmpty()) out += Piece(lead, false)
        out += Piece(core, true)
        if (trail.isNotEmpty()) out += Piece(trail, false)
    }

    /** Puts the message back together with the translated words, keeping tags and line breaks. */
    fun join(pieces: List<Piece>, translated: List<String>): String {
        var i = 0
        return pieces.joinToString("") { p -> if (p.translate) translated.getOrElse(i++) { p.text } else p.text }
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

    /** A text with its names swapped for numbers the translator leaves alone. */
    data class Protected(val text: String, val names: List<String>)

    private val WORD = Regex("[A-Za-z][A-Za-z'.]*")
    private const val FIRST_TOKEN = 7301

    /**
     * Swaps likely names in [text] for numbers before it goes to the translator, so "Rita and
     * Parth" or a guest called "Dad" are spelled, not translated. A capitalised word counts as a
     * name when it's mid-sentence, or when it's one of the guests' names ([known], lower case).
     */
    fun protectNames(text: String, known: Set<String>): Protected {
        val words = WORD.findAll(text).toList()
        val isName = words.map { m ->
            val w = m.value.trimEnd('.')
            val lower = w.lowercase()
            if (!w[0].isUpperCase() || lower in NOT_NAMES) return@map false
            val before = text.substring(0, m.range.first).trimEnd()
            val sentenceStart = before.isEmpty() || before.last() in ".!?:\n"
            !sentenceStart || lower in known
        }
        val names = mutableListOf<String>()
        val out = StringBuilder()
        var last = 0
        var i = 0
        while (i < words.size) {
            if (!isName[i]) { i++; continue }
            var j = i
            // Join runs like "Rita Shah" and "Rita & Parth" into one name.
            while (j + 1 < words.size && isName[j + 1] &&
                text.substring(words[j].range.last + 1, words[j + 1].range.first).trim().let { it.isEmpty() || it == "&" }
            ) j++
            out.append(text, last, words[i].range.first)
            out.append(FIRST_TOKEN + names.size)
            names += text.substring(words[i].range.first, words[j].range.last + 1)
            last = words[j].range.last + 1
            i = j + 1
        }
        out.append(text.substring(last))
        return Protected(out.toString(), names)
    }

    /** Puts the names back, spelled in [lang]'s letters; null if the translator lost one. */
    fun restoreNames(translated: String, names: List<String>, lang: Lang): String? {
        if (names.isEmpty()) return translated
        // Hindi and Gujarati digits count too, in case the translator rewrote the numbers.
        val ascii = translated.map { c ->
            when (c) {
                in '\u0966'..'\u096F' -> '0' + (c - '\u0966')
                in '\u0AE6'..'\u0AEF' -> '0' + (c - '\u0AE6')
                else -> c
            }
        }.joinToString("")
        val sb = StringBuilder(translated)
        val hits = names.indices.map { n -> ascii.indexOf((FIRST_TOKEN + n).toString()).also { if (it < 0) return null } }
        // Replace from the end so earlier positions stay right.
        names.indices.sortedByDescending { hits[it] }.forEach { n ->
            val at = hits[n]
            sb.replace(at, at + (FIRST_TOKEN + n).toString().length, Translit.toScript(names[n], lang))
        }
        return sb.toString()
    }

    /** True when a typed value is a name or names, like "Rita & Parth" or "Shubh Banquet, Surat". */
    fun looksLikeNames(value: String): Boolean {
        if (scriptOf(value) != Lang.EN) return false
        val words = WORD.findAll(value).map { it.value.trimEnd('.') }.filter { it.lowercase() != "and" }.toList()
        if (words.isEmpty() || words.size > 6) return false
        if (words.any { !it[0].isUpperCase() || it.lowercase() in NOT_NAMES }) return false
        return words.size >= 2 || value.contains('&')
    }
}
