package com.amantran.app.logic

import com.amantran.app.model.Lang

/**
 * Spells guests' names (English letters) in Gujarati or Hindi letters, by sound. For each name:
 *
 * 1. the host's own spelling of that whole name, from a correction in any event ([NameMemory]);
 * 2. otherwise each word on its own:
 *    - the host's spelling of that word, learnt from their corrections;
 *    - Amantran's checked word list (honorifics, relations, common names; see [Translit]), and
 *      single letters (initials) by the spelling rules;
 *    - the model's spelling, remembered from before;
 *    - a name with a joined ending ("Prathambhai") is spelled as the name plus the ending;
 *    - otherwise the model (IndicXlit) is asked, once for all the new words of all the names,
 *      and its top answer is remembered for next time.
 *
 * Text that isn't English letters ("&", ".") is kept. A name whose words the model couldn't spell
 * comes back as null, so the caller can fall back to the spelling rules and try again later.
 */
class NameSpeller(private val memory: NameMemory, private val model: Model) {
    fun interface Model {
        /** The spelling of each of [words] (lower case English letters) in [lang]; words it can't spell are left out. */
        fun spell(words: List<String>, lang: Lang): Map<String, String>
    }

    companion object {
        private val LATIN_WORD = Regex("[A-Za-z]+")
    }

    /** Each of [names] in [lang]'s letters, or null for a name that couldn't be spelled. */
    fun spell(names: Collection<String>, lang: Lang): Map<String, String?> {
        require(lang != Lang.EN)
        val unique = names.distinct()
        val ask = linkedSetOf<String>()
        for (name in unique) {
            if (memory.hostName(lang, name) != null) continue
            LATIN_WORD.findAll(name).forEach { m -> forModel(m.value.lowercase(), lang)?.let(ask::add) }
        }
        if (ask.isNotEmpty()) {
            val learnt = try {
                model.spell(ask.toList(), lang)
            } catch (_: Exception) {
                emptyMap()
            }
            memory.putAuto(lang, learnt.filter { (w, s) -> w in ask && s.isNotBlank() })
        }
        return unique.associateWith { name -> memory.hostName(lang, name) ?: spellWords(name, lang) }
    }

    /** One name, asking the model if needed. */
    fun spell(name: String, lang: Lang): String? = spell(listOf(name), lang)[name]

    private fun spellWords(name: String, lang: Lang): String? {
        var complete = true
        val out = LATIN_WORD.replace(name) { m -> word(m.value.lowercase(), lang) ?: run { complete = false; m.value } }
        // Any Hindi or Gujarati letters already in the name are moved into [lang]'s letters, as the rules do.
        return if (complete) Translit.shift(out, lang) else null
    }

    /** The spelling of [w] without asking the model, or null when the model hasn't spelled it yet. */
    private fun word(w: String, lang: Lang): String? {
        memory.hostWord(lang, w)?.let { return it }
        val (stem, ending) = split(w) ?: return base(w, lang)
        return base(stem, lang)?.let { it + Translit.write(ending, lang) }
    }

    /** The word the model has to spell so [w] can be spelled, or null when none is needed. */
    private fun forModel(w: String, lang: Lang): String? {
        if (word(w, lang) != null) return null
        return split(w)?.first ?: w
    }

    private fun base(w: String, lang: Lang): String? =
        memory.hostWord(lang, w)
            ?: (if (w.length == 1 || Translit.knows(w)) Translit.write(w, lang) else null)
            ?: memory.autoWord(lang, w)

    /** "prathambhai" → ("pratham", "bhai"): a name with an ending joined to it. */
    private fun split(w: String): Pair<String, String>? =
        Translit.SUFFIXES.firstOrNull { w.endsWith(it) && w.length > it.length + 1 }?.let { w.dropLast(it.length) to it }
}
