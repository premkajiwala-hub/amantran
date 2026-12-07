package com.amantran.app.logic

import com.amantran.app.model.Lang
import com.amantran.app.model.LangMessage
import com.amantran.app.model.MessageOrigin
import com.amantran.app.model.MessageSettings

/**
 * The message in each language. Each language keeps its own text. Amantran only ever writes
 * into a language that holds a ready-made message or one of its own translations; a message the
 * host wrote or changed is replaced only when the host asks (and they can undo it).
 */
object Messages {
    fun readyMade(lang: Lang, simple: Boolean = false): LangMessage =
        LangMessage((if (simple) Templates.SIMPLE else Templates.DEFAULTS).getValue(lang), MessageOrigin.READY_MADE)

    /** A new list: the ready-made message in every language. */
    fun initial(showing: Lang = Lang.EN): MessageSettings =
        MessageSettings(showing, Lang.entries.associateWith { readyMade(it) })

    /** The host typed or pasted [text] into [lang]'s box: it's their own message now. */
    fun edit(m: MessageSettings, lang: Lang, text: String): MessageSettings {
        if (text == m.of(lang).body) return m
        return m.copy(texts = m.texts + (lang to LangMessage(text, MessageOrigin.EDITED)))
    }

    /** Empties [lang]'s box. It stays empty (Amantran won't fill it again by itself). */
    fun clear(m: MessageSettings, lang: Lang): MessageSettings =
        m.copy(texts = m.texts + (lang to LangMessage("", MessageOrigin.EDITED)))

    /** Puts the ready-made message back in [lang]. */
    fun reset(m: MessageSettings, lang: Lang, simple: Boolean = false): MessageSettings =
        m.copy(texts = m.texts + (lang to readyMade(lang, simple)))

    /** A translation into [target] of [fromText], [from]'s message. */
    fun withTranslation(m: MessageSettings, target: Lang, from: Lang, fromText: String, text: String): MessageSettings =
        m.copy(texts = m.texts + (target to LangMessage(text, MessageOrigin.AUTO, from, fromText)))

    /** The host keeps an out-of-date translation as it is: it becomes their own. */
    fun keep(m: MessageSettings, lang: Lang): MessageSettings =
        m.copy(texts = m.texts + (lang to m.of(lang).copy(origin = MessageOrigin.EDITED, from = null, fromText = null)))

    /** True for a translation whose source message has changed since it was made. */
    fun isStale(m: MessageSettings, lang: Lang): Boolean {
        val lm = m.of(lang)
        val from = lm.from ?: return false
        return lm.origin == MessageOrigin.AUTO && m.of(from).body != lm.fromText
    }

    /** Translations that are out of date and can be made again (their source isn't empty). */
    fun staleLanguages(m: MessageSettings): List<Lang> =
        Lang.entries.filter { isStale(m, it) && m.of(m.of(it).from!!).body.isNotBlank() }

    /**
     * The languages [target] can be translated from: the host's own messages. Translations and
     * ready-made messages aren't offered, so a translation is always made from what the host
     * wrote, never from another translation.
     */
    fun sources(m: MessageSettings, target: Lang): List<Lang> =
        Lang.entries.filter { it != target && m.of(it).origin == MessageOrigin.EDITED && m.of(it).body.isNotBlank() }

    /** True when the host has written a message of their own in any language. */
    fun hasOwn(m: MessageSettings): Boolean = Lang.entries.any { m.of(it).origin == MessageOrigin.EDITED && m.of(it).body.isNotBlank() }

    /**
     * [text] in [target] without the translator, when [text] is one of the ready-made messages:
     * that message's own hand-written version. Null for anything else.
     */
    fun readyMadeIn(text: String, target: Lang): String? = Lang.entries.firstNotNullOfOrNull { l ->
        when (text) {
            Templates.DEFAULTS[l] -> Templates.DEFAULTS.getValue(target)
            Templates.SIMPLE[l] -> Templates.SIMPLE.getValue(target)
            else -> null
        }
    }

    // ---------- Tag checks ----------

    enum class TagProblem { MISSING, BROKEN, UNKNOWN }

    /** A tag problem in [lang]'s message. [tag] is the tag ("date") or the broken text ("{nmae"). */
    data class TagIssue(val lang: Lang, val problem: TagProblem, val tag: String, val usedIn: Lang? = null)

    private val BRACED = Regex("\\{[^{}\\n]{0,40}\\}")

    /** Text that looks like a tag but isn't one: "{Name}", "{ name }", "{नाम}", "{}", "{name", "name}". */
    fun brokenTags(text: String): List<String> {
        val out = mutableListOf<String>()
        val covered = BooleanArray(text.length)
        BRACED.findAll(text).forEach { m ->
            m.range.forEach { covered[it] = true }
            if (!Templates.TOKEN.matches(m.value)) out += m.value
        }
        text.forEachIndexed { i, c ->
            if ((c == '{' || c == '}') && !covered[i]) {
                // Show the stray bracket with the word next to it, e.g. "{date" or "name}".
                val word = Regex(if (c == '{') "^\\{[\\p{L}\\p{N}_]*" else "[\\p{L}\\p{N}_]*\\}$")
                val piece = if (c == '{') word.find(text.substring(i))?.value else word.find(text.substring(0, i + 1))?.value
                out += piece ?: c.toString()
            }
        }
        return out.distinct()
    }

    /**
     * Tag problems across [langs]' messages: a tag the others use is missing, a tag is written
     * wrongly, or a tag isn't one Amantran knows ([known] are the host's own tags).
     */
    fun tagIssues(m: MessageSettings, langs: Collection<Lang>, known: Set<String>): List<TagIssue> {
        val texts = langs.distinct().associateWith { m.of(it).body }.filterValues { it.isNotBlank() }
        val tags = texts.mapValues { (_, t) -> Templates.tagsIn(t) }
        val issues = mutableListOf<TagIssue>()
        for ((lang, text) in texts) {
            brokenTags(text).forEach { issues += TagIssue(lang, TagProblem.BROKEN, it) }
            tags.getValue(lang).filter { it != "name" && it != "date" && it !in known }.forEach { issues += TagIssue(lang, TagProblem.UNKNOWN, it) }
            for ((other, theirs) in tags) {
                if (other == lang) continue
                // A misspelled tag in another language is reported there, not as missing here.
                theirs.filter { it == "name" || it == "date" || it in known }
                    .filter { it !in tags.getValue(lang) && issues.none { i -> i.lang == lang && i.problem == TagProblem.MISSING && i.tag == it } }
                    .forEach { issues += TagIssue(lang, TagProblem.MISSING, it, usedIn = other) }
            }
        }
        return issues
    }
}
