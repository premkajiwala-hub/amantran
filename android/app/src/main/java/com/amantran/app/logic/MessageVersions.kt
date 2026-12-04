package com.amantran.app.logic

import com.amantran.app.model.Lang
import com.amantran.app.model.MessageSettings

/**
 * Keeps a message's original and its translations in step. While a translation is showing, the
 * host may be correcting it (the original stays) or writing a new message over it (the new text
 * becomes the original, and translations of the old one are dropped so they can't show again).
 */
object MessageVersions {
    /** What an edited translation is, judged by how much of the translation is left in it. */
    enum class Change { NONE, CORRECTION, UNCLEAR, NEW_MESSAGE }

    private const val MOSTLY_KEPT = 0.6
    private const val MOSTLY_GONE = 0.2

    /** The host typed or pasted [text] into the message box. */
    fun edit(m: MessageSettings, text: String): MessageSettings {
        if (text == m.body) return m
        val lang = MessageTranslate.languageOf(text, m.language)
        if (!showsTranslation(m)) return own(text, lang)
        // Emptied: the translation is gone, and whatever is written next is a new message. Until
        // then the original is still there to go back to.
        if (text.isBlank()) return m.copy(body = text, translations = m.translations - m.language, generated = m.generated - m.language)
        if (m.body.isBlank()) return own(text, lang)
        // Another language altogether, unless it's only an addition (an address, say) to the translation.
        val translation = m.generated[m.language] ?: m.body
        if (lang != m.language && kept(translation, text) < 0.5) return own(text, lang)
        return m.copy(body = text, translations = m.translations + (m.language to text))
    }

    /** What the host has made of the translation that's showing. */
    fun change(m: MessageSettings): Change {
        if (!showsTranslation(m) || m.body.isBlank()) return Change.NONE
        // Saved before the app kept the translator's own text: no telling, so the host is asked.
        val translation = m.generated[m.language] ?: return Change.UNCLEAR
        if (m.body == translation) return Change.NONE
        val stillThere = kept(m.body, translation)
        return when {
            stillThere >= MOSTLY_KEPT -> Change.CORRECTION
            stillThere < MOSTLY_GONE -> Change.NEW_MESSAGE
            else -> Change.UNCLEAR
        }
    }

    /** The text that's showing becomes the host's original message. */
    fun asNewMessage(m: MessageSettings): MessageSettings = own(m.body, MessageTranslate.languageOf(m.body, m.language))

    /** The text that's showing is a corrected translation: kept, and not asked about again. */
    fun asCorrection(m: MessageSettings): MessageSettings =
        m.copy(translations = m.translations + (m.language to m.body), generated = m.generated + (m.language to m.body))

    /** A translation made from the original. */
    fun withTranslation(m: MessageSettings, lang: Lang, text: String): MessageSettings = m.copy(
        language = lang,
        body = text,
        edited = true,
        translations = m.translations + (lang to text),
        generated = m.generated + (lang to text),
    )

    /** The message in [lang] without translating: the original, or a translation made before. */
    fun stored(m: MessageSettings, lang: Lang): MessageSettings? {
        val original = m.original ?: return null
        val text = if (lang == m.originalLanguage || original.isBlank()) original else m.translations[lang] ?: return null
        return m.copy(language = lang, body = text)
    }

    /** What tapping a language does with the message in the box. */
    sealed interface Switch {
        /** Shown straight away: the box is empty, it's a ready-made message, or it's stored. */
        data class Show(val message: MessageSettings) : Switch
        /** The host's own message, not yet in that language: it has to be translated. */
        data object Translate : Switch
    }

    /** True for a ready-made message the host hasn't changed. */
    fun isReadyMade(m: MessageSettings): Boolean =
        !m.edited || m.body == Templates.DEFAULTS[m.language] || m.body == Templates.SIMPLE[m.language]

    fun switchTo(m: MessageSettings, lang: Lang): Switch = when {
        m.body.isBlank() -> Switch.Show(own("", lang))
        isReadyMade(m) -> Switch.Show(MessageSettings(lang, (if (m.body == Templates.SIMPLE[m.language]) Templates.SIMPLE else Templates.DEFAULTS).getValue(lang)))
        else -> stored(m, lang)?.let { Switch.Show(it) } ?: Switch.Translate
    }

    /** The host's own message, with nothing translated from it yet. */
    fun own(text: String, lang: Lang) = MessageSettings(language = lang, body = text, edited = true, original = text, originalLanguage = lang)

    private fun showsTranslation(m: MessageSettings) = m.edited && m.original != null && m.language != m.originalLanguage

    private val NOT_WORDS = Regex("\\{[a-z_][a-z0-9_]*\\}|https?://\\S+")
    private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")

    private fun words(text: String): List<String> =
        WORD.findAll(text.replace(NOT_WORDS, " ")).map { it.value.lowercase() }.toList()

    /** The share of [text]'s words that are also in [other] (each counted as often as it's there). */
    private fun kept(text: String, other: String): Double {
        val mine = words(text)
        if (mine.isEmpty()) return 1.0
        val left = words(other).groupingBy { it }.eachCount().toMutableMap()
        val same = mine.count { w -> (left[w] ?: 0).also { if (it > 0) left[w] = it - 1 } > 0 }
        return same.toDouble() / mine.size
    }
}
