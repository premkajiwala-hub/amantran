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
}
