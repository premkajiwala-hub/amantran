package com.amantran.app.logic

import com.amantran.app.model.Lang

/** Sends texts to a translator and gets them back in the same order. */
typealias TranslateTexts = suspend (texts: List<String>) -> List<String>

/** The same, between any two languages (for Hindi words inside an English message and the like). */
typealias TranslateBetween = suspend (texts: List<String>, from: Lang, to: Lang) -> List<String>

/** A translation that didn't pass the checks, so it's never shown. */
class TranslationCheckFailed(message: String) : Exception(message)

/**
 * Translates a whole message so that only its words change, and the language of invitations is
 * written the way people write it.
 *
 * The phone's translator works word by word on what it's given. It merges lines, translates the
 * words inside {tags}, pads WhatsApp's *bold* marks with spaces, garbles names, writes a number
 * twice, turns "{name} जी" into "{name}g", leaves sign-offs like "सप्रेम" untranslated and
 * translates "समस्त परिवार" as "All family". So, before anything reaches it:
 * - lines that are set phrases are written from [InvitationPhrases] or the ready-made messages:
 *   sign-offs, family signatures, titles, invocations ("॥ श्री गणेशाय नमः ॥") and greetings;
 * - greetings, titles and honorifics around a name ("Smt. {name}", "{name} जी", "ચિ. પાર્થ"),
 *   {tags}, clock times and names travel as short numbers and are written in the new language
 *   afterwards; respectful verbs it doesn't know ("પધારશો") are said plainly;
 * - each line, and each sentence in it, is translated on its own; *bold*, _italic_ and ~strike~
 *   words are translated separately and their marks put back.
 * Afterwards "on {date}" gets the target's own word for "on", and anything still in the old
 * script is written in the new one. Every sentence is checked (each number back exactly once,
 * real numbers kept) and retried if needed; the whole message is checked at the end (same tags,
 * formatting and lines, really translated) and refused if anything is off.
 */
object MessageTranslator {
    private val TAG = Regex("\\{[a-z_][a-z0-9_]*\\}")
    private val WORD = Regex("[A-Za-z][A-Za-z']*")
    private val LETTER = Regex("\\p{L}")
    private val SENTENCE_END = Regex("(?<=[.!?।])\\s+")
    private val INDIC_RUN = Regex("[\\u0900-\\u0963\\u0966-\\u097F\\u0A80-\\u0AFF]+(?:[\\s,]+[\\u0900-\\u0963\\u0966-\\u097F\\u0A80-\\u0AFF]+)*")

    suspend fun translate(
        text: String,
        from: Lang,
        to: Lang,
        known: Set<String>,
        other: TranslateBetween? = null,
        tr: TranslateTexts,
    ): String {
        if (text.isBlank()) return text
        var source = text
        var src = from
        // Hindi typed in English letters is Hindi.
        if (from == Lang.EN && InvitationPhrases.isHinglish(text)) {
            source = InvitationPhrases.hinglishToHindi(text)
            src = Lang.HI
        }
        if (src == to) return finish(englishWords(source, to, other), text, src, to, other)
        // The main translator goes from [from]; Hinglish needs Hindi to [to].
        val main: TranslateTexts = if (src == from) tr else { texts -> other?.invoke(texts, src, to) ?: tr(texts) }
        val names = if (to == Lang.EN) emptyMap() else namesToKeep(source, known, to, main)
        val lines = source.split("\n").map { planLine(it, src, to, names) }
        val all = lines.flatMap { it.sentences }
        // Formatted words first, since the sentences around them put them back in.
        resolve(all.filter { it.inner }, src, main)
        resolve(all.filter { !it.inner }, src, main)
        return finish(lines.joinToString("\n") { it.assemble() }, text, src, to, other)
    }

    /** English words in a message that's otherwise Hindi (Hinglish), translated: "Dear", "on". */
    private suspend fun englishWords(text: String, to: Lang, other: TranslateBetween?): String {
        val lines = text.split("\n").map { line ->
            val m = OPENING.find(line)
            val p = m?.let { InvitationPhrases.find(InvitationPhrases.GREETINGS, it.value) }
            if (m != null && p != null) p.of(to) + line.substring(m.range.last + 1) else line
        }
        if (other == null) return lines.joinToString("\n")
        val runs = Regex("[A-Za-z][A-Za-z' ]*[A-Za-z]|[A-Za-z]").findAll(lines.joinToString("\n").replace(TAG, "\u0000"))
            .map { it.value }.filter { it.isNotBlank() }.distinct().toList()
        if (runs.isEmpty()) return lines.joinToString("\n")
        val outs = other(runs, Lang.EN, to)
        var out = lines.joinToString("\n")
        runs.zip(outs).sortedByDescending { it.first.length }.forEach { (a, b) ->
            out = Regex("(?<![A-Za-z{_])" + Regex.escape(a) + "(?![A-Za-z}_])").replace(out, b.replace("$", "\\$"))
        }
        return out
    }

    /** Grammar around tags and times, anything left in the old script, then the checks. */
    private suspend fun finish(out: String, original: String, from: Lang, to: Lang, other: TranslateBetween?): String {
        val lines = out.split("\n").map { tidy(it, to) }
        val written = lines.map { scripts(it, from, to, other) }.joinToString("\n") { spellLeftovers(it, to) }
        check(original, written, to)
        return written
    }

    // ---------- Whole lines that are set phrases ----------

    private val TEMPLATE_LINES: Map<String, Pair<Map<Lang, String>, Int>> by lazy {
        val out = mutableMapOf<String, Pair<Map<Lang, String>, Int>>()
        for (set in listOf(Templates.DEFAULTS, Templates.SIMPLE)) {
            for ((_, body) in set) body.split("\n").forEachIndexed { i, l -> if (l.isNotBlank()) out.putIfAbsent(withoutEnd(l), set to i) }
        }
        out
    }

    /** A line without the spaces and emoji at its ends (they're kept apart from the words). */
    private fun withoutEnd(line: String): String = line.trim().trimEnd { it.isWhitespace() || isSymbol(it) }

    private val INVOCATION =Regex("^(॥|\\|\\|)\\s*(.+?)\\s*(॥|\\|\\|)$")
    private val PUNCT = ",:;.!।"

    /** A whole line written straight from what's known, or null if it has to be translated. */
    private fun setLine(core: String, to: Lang): String? {
        TEMPLATE_LINES[withoutEnd(core)]?.let { (set, i) ->
            val target = set.getValue(to).split("\n")
            val source = set.values.first().split("\n")
            if (target.size == source.size) return withoutEnd(target[i])
        }
        INVOCATION.find(core.trim())?.let { m ->
            val inner = m.groupValues[2]
            val written = if (to == Lang.EN) Translit.toLatin(inner) else Translit.shift(Translit.toScript(inner, to), to)
            return if (to == Lang.EN) "|| $written ||" else "॥ $written ॥"
        }
        val trimmed = core.trim()
        val bare = trimmed.trimEnd { it in PUNCT }
        val punct = trimmed.substring(bare.length).let { if (to == Lang.GU || to == Lang.EN) it.replace("।", ".") else it }
        for (list in listOf(InvitationPhrases.CLOSINGS, InvitationPhrases.TITLES, InvitationPhrases.GREETINGS)) {
            InvitationPhrases.find(list, bare)?.let { p ->
                // "लि." keeps its own full stop as part of the word.
                return if (InvitationPhrases.find(list, trimmed) == p && trimmed.endsWith(".") && p.forms.any { it.endsWith(".") && it == trimmed }) p.of(to)
                else p.of(to) + punct
            }
        }
        InvitationPhrases.family(bare, to)?.let { return it + punct }
        return null
    }

    // ---------- Names ----------

    /**
     * The names in the message to keep as names, with how to write them. Each capitalised word
     * in mid-sentence is first translated on its own:
     * - left in English letters, the translator doesn't know it ("Amantran"): spelled by sound;
     * - written by sound ("Parth" → "पार्थ", "Surat" → "सूरत"): a name, kept with that spelling,
     *   since in a sentence the translator may turn it into something else ("Perth");
     * - turned into other words ("Lord Ganesha" → "भगवान गणेश"): translated in its sentence.
     * A guest's name is always kept.
     */
    private suspend fun namesToKeep(text: String, known: Set<String>, to: Lang, tr: TranslateTexts): Map<String, String> {
        val found = text.split("\n").flatMap { candidates(it.replace(TAG, " "), known) }.distinct()
        if (found.isEmpty()) return emptyMap()
        val alone = tr(found)
        val out = mutableMapOf<String, String>()
        found.forEachIndexed { i, w ->
            val single = alone.getOrElse(i) { w }.trim()
            val spelled = Translit.toScript(w, to)
            when {
                MessageTranslate.scriptOf(single) == Lang.EN -> out[w] = spelled
                soundsAlike(single, spelled) -> out[w] = single
                w.lowercase().split(Regex("\\W+")).any { it in known } -> out[w] = spelled
            }
        }
        return out
    }

    /**
     * True when two Hindi or Gujarati spellings have the same consonants, give or take the ones
     * English letters can't tell apart (t/ट/त, d/ड/द, n/ण/न, sh/श/ष/स).
     */
    fun soundsAlike(a: String, b: String): Boolean {
        val x = skeleton(a)
        val y = skeleton(b)
        if (x.isEmpty() || y.isEmpty()) return false
        val d = editDistance(x, y)
        return d * 3 <= maxOf(x.length, y.length)
    }

    private fun skeleton(s: String): String = buildString {
        for (c0 in s) {
            // Gujarati letters sit 0x180 after the matching Devanagari ones.
            val c = if (c0 in '઀'..'૿') (c0.code - 0x180).toChar() else c0
            if (c !in 'क'..'ह') continue
            append(
                when (c) {
                    'ट', 'त' -> 'त'; 'ठ', 'थ' -> 'थ'; 'ड', 'द' -> 'द'; 'ढ', 'ध' -> 'ध'
                    'ण', 'न' -> 'न'; 'श', 'ष', 'स' -> 'स'; 'व', 'ब' -> 'ब'
                    else -> c
                },
            )
        }
    }

    private fun editDistance(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val cur = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = cur
            }
        }
        return d[b.length]
    }

    /** Runs of capitalised words that aren't at the start of a sentence, plus words of guests' names. */
    fun candidates(text: String, known: Set<String>): List<String> {
        val words = WORD.findAll(text).toList()
        val isName = words.map { m ->
            val w = m.value
            val lower = w.lowercase()
            if (!w[0].isUpperCase() || lower in MessageTranslate.NOT_NAMES) return@map false
            // Short all-capital words are abbreviations (PM, RSVP), not names.
            if (w.length <= 4 && w.all { it.isUpperCase() }) return@map false
            // Titles and honorifics are written from the phrasebook.
            if (InvitationPhrases.find(InvitationPhrases.PREFIXES, w) != null || InvitationPhrases.find(InvitationPhrases.SUFFIXES, w) != null) return@map false
            val before = text.substring(0, m.range.first).trimEnd()
            val sentenceStart = before.isEmpty() || before.last() in ".!?:\n"
            !sentenceStart || lower in known
        }
        val out = mutableListOf<String>()
        var i = 0
        while (i < words.size) {
            if (!isName[i]) { i++; continue }
            var j = i
            while (j + 1 < words.size && isName[j + 1] &&
                text.substring(words[j].range.last + 1, words[j + 1].range.first).trim().let { it.isEmpty() || it == "&" }
            ) j++
            out += text.substring(words[i].range.first, words[j].range.last + 1)
            i = j + 1
        }
        return out
    }

    // ---------- Planning ----------

    /** A piece of a sentence: words for the translator, or something to put back afterwards. */
    private sealed interface Chunk {
        data class Words(val text: String) : Chunk
        /** [surface]: how a name was written in the message, which the translator handles best in a sentence. */
        class Slot(val surface: String? = null, val value: () -> String) : Chunk
    }

    private class Sentence(val chunks: List<Chunk>, val inner: Boolean) {
        var result: String? = null
        val slots: List<Chunk.Slot> get() = chunks.filterIsInstance<Chunk.Slot>()
        val needsTranslation: Boolean get() = chunks.any { it is Chunk.Words && LETTER.containsMatchIn(it.text) }

        fun render(token: (Int) -> String): String {
            var k = 0
            return chunks.joinToString("") { c -> if (c is Chunk.Words) c.text else token(k++) }
        }

        /** Puts the slots back; null if any token is missing or appears twice. */
        fun restore(translated: String, token: (Int) -> String): String? {
            val normal = asciiDigits(translated)
            val hits = slots.indices.map { k ->
                val found = tokenPattern(token(k)).findAll(normal).toList()
                if (found.size != 1) return null
                k to found.single().range
            }
            // Real numbers in the sentence (12/B, 2026) must all come back too.
            val ownNumbers = numbers(chunks.filterIsInstance<Chunk.Words>().joinToString(" ") { it.text })
            val left = StringBuilder(normal)
            hits.sortedByDescending { it.second.first }.forEach { (_, r) -> left.replace(r.first, r.last + 1, " ") }
            if (numbers(left.toString()) != ownNumbers) return null
            val sb = StringBuilder(translated)
            hits.sortedByDescending { it.second.first }.forEach { (k, r) -> sb.replace(r.first, r.last + 1, slots[k].value()) }
            return sb.toString()
        }

        /** The spaces the sentence started and ended with (the translator drops them). */
        fun keepSpaces(translated: String): String {
            val src = render { "x" }
            return src.takeWhile { it.isWhitespace() } + translated.trim() + src.takeLastWhile { it.isWhitespace() }
        }

        fun direct(): String = chunks.joinToString("") { c -> if (c is Chunk.Words) c.text else (c as Chunk.Slot).value() }

        /** Slots whose value is plain words ("पार्थ", "*रीता*") rather than a {tag}. */
        private fun inline(k: Int): Boolean = slots[k].surface != null

        private fun inlineToken(n: Int) = (101 * (n + 1)).toString()

        fun renderInline(): String {
            var k = 0
            var n = 0
            return chunks.joinToString("") { c ->
                if (c is Chunk.Words) c.text else { val i = k++; if (inline(i)) slots[i].surface!! else inlineToken(n++) }
            }
        }

        /** Puts the {tags} back and checks every inline value came through once; null if not. */
        fun restoreInline(translated: String): String? {
            // The translator pads formatting marks with spaces: "* पार्थ *".
            var out = Regex("([*_~])\\s+([^*_~\\n]+?)\\s+\\1").replace(translated) { "${it.groupValues[1]}${it.groupValues[2]}${it.groupValues[1]}" }
            var n = 0
            val tokens = mutableListOf<Pair<String, String>>()
            for (k in slots.indices) {
                val v = slots[k].value()
                if (inline(k)) {
                    if (Regex(Regex.escape(v)).findAll(out).count() != 1) return null
                } else tokens += inlineToken(n++) to v
            }
            for ((t, v) in tokens) {
                val found = tokenPattern(t).findAll(asciiDigits(out)).toList()
                if (found.size != 1) return null
                out = out.replaceRange(found.single().range, v)
            }
            // Real numbers (an address's PIN code) must come back as they were.
            val ownNumbers = numbers(chunks.filterIsInstance<Chunk.Words>().joinToString(" ") { it.text } +
                " " + slots.filter { it.surface != null }.joinToString(" ") { it.value() })
            if (numbers(TAG.replace(out, " ")) != (ownNumbers + numbers(TAG.replace(tokens.joinToString(" ") { it.second }, " "))).sorted()) return null
            return out
        }
    }

    private class Line(
        val original: String,
        val lead: String,
        val trail: String,
        val sentences: List<Sentence>,
        val outer: List<Sentence>,
        val gaps: List<String>,
        val head: Chunk.Slot? = null,
        val tail: Chunk.Slot? = null,
        val fixed: String? = null,
    ) {
        fun assemble(): String {
            if (fixed != null) return lead + fixed + trail
            if (outer.isEmpty() && head == null && tail == null) return original
            val sb = StringBuilder(lead)
            head?.let { sb.append(it.value()) }
            outer.forEachIndexed { i, s ->
                if (i > 0) sb.append(gaps[i - 1])
                sb.append(s.result ?: s.direct())
            }
            tail?.let { sb.append(it.value()) }
            return sb.append(trail).toString()
        }
    }

    private fun planLine(line: String, from: Lang, to: Lang, names: Map<String, String>): Line {
        if (!LETTER.containsMatchIn(line.replace(TAG, ""))) return Line(line, "", "", emptyList(), emptyList(), emptyList())
        // Dashes, bullets, emoji and spaces at the edges stay as they are.
        val lead = line.takeWhile { !it.isLetterOrDigit() && it != '{' && it != '*' && it != '_' && it != '~' && it != '॥' && it != '|' }
        val afterLead = line.substring(lead.length)
        val trail = afterLead.takeLastWhile { it.isWhitespace() || isSymbol(it) }
        val core = afterLead.substring(0, afterLead.length - trail.length)
        setLine(core, to)?.let { return Line(line, lead, trail, emptyList(), emptyList(), emptyList(), fixed = it) }

        val sentences = mutableListOf<Sentence>()
        val chunks = mutableListOf<Chunk>()
        var last = 0
        // Formatted words: translated on their own, then wrapped in their marks again.
        val runs = WaFormat.runs(core).sortedBy { it.start }
        // A label like "*Venue:*" at the start of a line (or a formatted ending) is translated on
        // its own and kept in place; inside a sentence it travels as a token.
        val head = runs.firstOrNull()?.takeIf { it.start == 1 }
        val tail = runs.lastOrNull()?.takeIf { it.end == core.length - 1 && it != head }
        val pieces = mutableListOf<Any>()
        for (run in runs) {
            if (run.start - 1 < last) continue
            chunks += maskWords(core.substring(last, run.start - 1), from, to, names, lineStart = last == 0)
            val innerText = core.substring(run.start, run.end)
            val fixed = setLine(innerText, to)
            val inner = Sentence(if (fixed != null) listOf(Chunk.Slot(null) { fixed }) else maskWords(innerText, from, to, names, lineStart = true), inner = true)
            sentences += inner
            val mark = run.style.mark
            // A formatted name goes into the sentence as it was written ("*Parth*").
            val innerSurface = (inner.chunks.singleOrNull() as? Chunk.Slot)?.surface
            val slot = Chunk.Slot(innerSurface?.let { "$mark$it$mark" }) { "$mark${(inner.result ?: inner.direct()).trim()}$mark" }
            when (run) {
                head -> pieces += slot
                tail -> pieces += slot
                else -> chunks += slot
            }
            last = run.end + 1
        }
        chunks += maskWords(core.substring(last), from, to, names, lineStart = last == 0)
        val headSlot = if (head != null) pieces.first() as Chunk.Slot else null
        val tailSlot = if (tail != null) pieces.last() as Chunk.Slot else null

        // Split into sentences at ". ", "! ", "? ", "। ", but not after a short title like "ચિ." or "Dr.".
        val outer = mutableListOf<Sentence>()
        val gaps = mutableListOf<String>()
        var current = mutableListOf<Chunk>()
        for (c in chunks) {
            if (c !is Chunk.Words) { current += c; continue }
            var rest = c.text
            while (true) {
                val m = SENTENCE_END.findAll(rest).firstOrNull { m ->
                    val before = rest.substring(0, m.range.first).trimEnd('.', ' ').substringAfterLast(' ').lowercase()
                    before !in ABBREVIATIONS && !(before.length <= 3 && before.any { it.isLetter() })
                } ?: break
                current += Chunk.Words(rest.substring(0, m.range.first))
                outer += Sentence(current, inner = false)
                gaps += m.value
                current = mutableListOf()
                rest = rest.substring(m.range.last + 1)
            }
            if (rest.isNotEmpty()) current += Chunk.Words(rest)
        }
        if (current.isNotEmpty()) outer += Sentence(current, inner = false)
        if (outer.size == 1 && outer[0].chunks.all { it is Chunk.Words && it.text.isBlank() } && (head != null || tail != null)) {
            gaps.clear()
        }
        sentences += outer
        return Line(line, lead, trail, sentences, outer, gaps, headSlot, tailSlot)
    }

    private val PREFIX_ALT by lazy { InvitationPhrases.alternation(InvitationPhrases.PREFIXES) }
    private val SUFFIX_ALT by lazy { InvitationPhrases.alternation(InvitationPhrases.SUFFIXES) }
    private val GREETING_ALT by lazy { InvitationPhrases.alternation(InvitationPhrases.GREETINGS + InvitationPhrases.CLOSINGS) }

    /** A title, the {tag} or name it belongs to, and an honorific after it: "Smt. {name}", "{name}ભાઈ". */
    private val NAMED by lazy {
        Regex("(?i)(?<![\\p{L}\\p{M}])(?:($PREFIX_ALT)\\s*)?(\\{[a-z_][a-z0-9_]*\\})(?:(\\s*)($SUFFIX_ALT)(?![\\p{L}\\p{M}]))?")
    }

    /** A title in Hindi or Gujarati and the name after it: "चि. अमित", "ચિ. પાર્થના". */
    private val TITLED_NAME by lazy {
        val indic = InvitationPhrases.PREFIXES.flatMap { listOf(it.hi, it.gu) + it.forms.filter { f -> f.any { c -> c.code > 0x900 } } }.distinct()
            .sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        Regex("(?<![\\p{L}\\p{M}])($indic)\\s*([\\u0900-\\u0963\\u0970-\\u097F\\u0A80-\\u0AE3\\u0AF0-\\u0AFF]+)")
    }

    private val FORMULA by lazy {
        Regex("(?i)(?<![\\p{L}\\p{M}])(" + InvitationPhrases.FORMULAS.flatMap { it.forms }.distinct().sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{M}])")
    }

    /** At the start of a line: a greeting ("आदरणीय", "Dear") or a sign-off with more after it ("दर्शनाभिलाषी:"). */
    private val OPENING by lazy { Regex("(?i)^($GREETING_ALT)(?=\\s|,|:|$)") }

    private val GU_CASE_ENDINGS = listOf("નાં", "ના", "ની", "નું", "નો", "ને")

    /**
     * Splits text into words for the translator and slots for what's written without it: {tags}
     * with their titles and honorifics, Hindi or Gujarati names after a title, a greeting at the
     * start of a line, clock times, Hindi or Gujarati words inside an English message, and names.
     * The respectful verbs left for the translator are said plainly.
     */
    private fun maskWords(text: String, from: Lang, to: Lang, names: Map<String, String>, lineStart: Boolean): List<Chunk> {
        if (text.isEmpty()) return emptyList()
        val keep = mutableListOf<Triple<IntRange, String?, () -> String>>()
        fun free(r: IntRange) = keep.none { it.first.first <= r.last && r.first <= it.first.last }
        fun add(r: IntRange, v: String, surface: String? = null) { if (free(r)) keep += Triple(r, surface, { v }) }

        if (lineStart) OPENING.find(text)?.let { m ->
            val p = InvitationPhrases.find(InvitationPhrases.GREETINGS, m.value) ?: InvitationPhrases.find(InvitationPhrases.CLOSINGS, m.value)
            if (p != null) add(m.range, p.of(to))
        }
        for (m in NAMED.findAll(text)) {
            val pre = m.groups[1]?.value?.let { InvitationPhrases.find(InvitationPhrases.PREFIXES, it) }
            val suf = m.groups[4]?.value?.let { InvitationPhrases.find(InvitationPhrases.SUFFIXES, it) }
            val glued = m.groups[3]?.value?.isEmpty() == true
            val sufText = suf?.of(to)?.let { s -> if (glued && s.lowercase() in setOf("bhai", "ben", "भाई", "बेन", "ભાઈ", "બેન")) s else " $s" }.orEmpty()
            add(m.range, (pre?.let { it.of(to) + " " } ?: "") + m.groupValues[2] + sufText)
        }
        if (from != Lang.EN) {
            for (m in TITLED_NAME.findAll(text)) {
                val pre = InvitationPhrases.find(InvitationPhrases.PREFIXES, m.groupValues[1]) ?: continue
                var name = m.groupValues[2]
                var ending = ""
                GU_CASE_ENDINGS.firstOrNull { name.endsWith(it) && name.length > it.length + 2 }?.let { ending = it; name = name.dropLast(it.length) }
                val range = m.range.first until (m.range.last + 1 - ending.length)
                add(range, pre.of(to) + " " + Translit.write(name, to))
            }
        }
        // Set expressions only as a whole clause: dropped into the middle of a sentence they'd break it.
        FORMULA.findAll(text).forEach { m ->
            val before = text.substring(0, m.range.first).trimEnd()
            val after = text.substring(m.range.last + 1).trimStart()
            val whole = (before.isEmpty() || before.last() in ".,!?।:;") && (after.isEmpty() || after.first() in ".,!?।;")
            val p = InvitationPhrases.find(InvitationPhrases.FORMULAS, m.value)
            // "Mr. & Mrs." is a title before a name, not a clause.
            if (p != null && (whole || p.en.startsWith("Mr."))) add(m.range, p.of(to))
        }
        InvitationPhrases.times(text).forEach { t -> add(t.range, t.write(to)) }
        TAG.findAll(text).forEach { m -> add(m.range, m.value) }
        // Hindi or Gujarati words in an English message stay as they are, in the right letters.
        if (from == Lang.EN && to != Lang.EN) INDIC_RUN.findAll(text).forEach { m -> add(m.range, Translit.write(m.value, to)) }
        for ((name, written) in names.entries.sortedByDescending { it.key.length }) {
            Regex("(?<![A-Za-z])" + Regex.escape(name) + "(?![A-Za-z])").findAll(text).forEach { m -> add(m.range, written, m.value) }
        }
        val out = mutableListOf<Chunk>()
        var last = 0
        for ((range, surface, value) in keep.sortedBy { it.first.first }) {
            if (range.first > last) out += Chunk.Words(InvitationPhrases.plain(text.substring(last, range.first), from))
            out += Chunk.Slot(surface, value)
            last = range.last + 1
        }
        if (last < text.length) out += Chunk.Words(InvitationPhrases.plain(text.substring(last), from))
        return out
    }

    private fun numbers(s: String): List<String> = Regex("[0-9]+").findAll(asciiDigits(s)).map { it.value }.sorted().toList()

    // ---------- Translating ----------

    /** Token styles tried in turn: the translator keeps short distinct numbers best. */
    private val STYLES: List<(Int) -> String> = listOf(
        { k -> listOf("101", "202", "303", "404", "505", "606", "808", "909")[k % 8] + if (k >= 8) "${k / 8}" else "" },
        { k -> (7301 + k * 11).toString() },
        { k -> listOf("①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨")[k % 9] + if (k >= 9) "${k / 9}" else "" },
    )

    private suspend fun resolve(sentences: List<Sentence>, from: Lang, tr: TranslateTexts) {
        sentences.filter { !it.needsTranslation }.forEach { it.result = it.direct() }
        var pending = sentences.filter { it.needsTranslation }
        // Sentences with names: first with the names as written (the translator reads them as names
        // there); a number in their place reads like a quantity and moves words around.
        pending.filter { s -> s.slots.any { it.surface != null } }.takeIf { it.isNotEmpty() }?.let { named ->
            val outs = tr(named.map { it.renderInline() })
            if (outs.size == named.size) named.forEachIndexed { i, s -> s.result = s.restoreInline(outs[i])?.let { s.keepSpaces(it) } }
            pending = pending.filter { it.result == null }
        }
        for (style in STYLES) {
            if (pending.isEmpty()) return
            // A style can't be used if its tokens already appear in the sentence.
            val usable = pending.filter { s -> s.slots.indices.none { k -> s.render { "" }.contains(style(k)) } }
            if (usable.isNotEmpty()) {
                val outs = tr(usable.map { it.render(style) })
                if (outs.size != usable.size) throw TranslationCheckFailed("The translator returned ${outs.size} of ${usable.size} parts.")
                usable.forEachIndexed { i, s -> s.result = s.restore(outs[i], style)?.let { s.keepSpaces(it) } }
            }
            pending = pending.filter { it.result == null }
        }
        // Next: the slots that are words in the target language (names, formatted names) go into
        // the sentence as they are, so it reads naturally; only {tags} stay numbers.
        if (pending.isEmpty()) return
        run {
            val outs = tr(pending.map { it.renderInline() })
            if (outs.size == pending.size) pending.forEachIndexed { i, s -> s.result = s.restoreInline(outs[i])?.let { s.keepSpaces(it) } }
            pending = pending.filter { it.result == null }
        }
        // Last resort: the words between the slots, one stretch at a time.
        if (pending.isEmpty()) return
        val stretches = pending.flatMap { s -> s.chunks.filterIsInstance<Chunk.Words>().filter { LETTER.containsMatchIn(it.text) } }
        val words = stretches.map { it.text.trim() }
        val outs = tr(words)
        if (outs.size != words.size) throw TranslationCheckFailed("The translator returned ${outs.size} of ${words.size} parts.")
        val byChunk = stretches.indices.associate { stretches[it] to outs[it] }
        for (s in pending) {
            s.result = s.keepSpaces(s.chunks.joinToString("") { c ->
                when (c) {
                    is Chunk.Slot -> c.value()
                    is Chunk.Words -> byChunk[c]?.let { t -> c.text.takeWhile { it.isWhitespace() } + t + c.text.takeLastWhile { it.isWhitespace() } } ?: c.text
                }
            })
        }
    }

    // ---------- After translating ----------

    /**
     * Grammar the translator gets wrong around placeholders: a date takes "को" in Hindi and
     * "ના રોજ" in Gujarati where it wrote "on" word for word ("पर", "પર"), and a clock time that
     * already says "बजे" doesn't say it again.
     */
    private fun tidy(line: String, to: Lang): String = when (to) {
        Lang.HI -> line
            .replace(Regex("\\{date\\}\\s+पर(?![\\u0900-\\u097F])"), "{date} को")
            .replace(Regex("(बजे|तक)\\s+(को|पर)(?![\\u0900-\\u097F])"), "$1")
            .replace(Regex("बजे\\s+आगे(?![\\u0900-\\u097F])"), "बजे से")
            .replace(Regex("बजे(\\s+(बजे|पर|को))+(?![\\u0900-\\u097F])"), "बजे")
        Lang.GU -> line
            .replace(Regex("\\{date\\}\\s+(પર|વાગ્યે)(?![\\u0A80-\\u0AFF])"), "{date} ના રોજ")
            .replace(Regex("વાગ્યે(\\s+(વાગ્યે|વાગે|પર|એ))+(?![\\u0A80-\\u0AFF])"), "વાગ્યે")
            .replace(Regex("(વાગ્યે|સુધી)\\s+ના\\s+રોજ"), "$1")
            .replace(Regex("(વાગ્યા\\s+સુધી|સુધી)\\s+પર(?![\\u0A80-\\u0AFF])"), "$1")
            .replace(Regex("વાગ્યે\\s+આગળ(?![\\u0A80-\\u0AFF])"), "વાગ્યાથી")
        Lang.EN -> line
            .replace("।", ".")
            .replace(Regex("\\b([Aa])t \\{date\\}")) { if (it.groupValues[1] == "A") "On {date}" else "on {date}" }
            // A sentence starts with a capital, also where a set expression was put in.
            .replace(Regex("(^|[.!?]\\s+|^[*_~])([a-z])")) { it.groupValues[1] + it.groupValues[2].uppercase() }
            .replace(Regex("([AP]M)\\s+o'clock"), "$1")
    }

    /**
     * Words still in another script: Hindi and Gujarati letters swap into each other, and Hindi
     * or Gujarati in an English message is translated (or, for a name, written in English letters).
     */
    private suspend fun scripts(line: String, from: Lang, to: Lang, other: TranslateBetween?): String {
        if (to == Lang.EN) {
            val runs = INDIC_RUN.findAll(line).toList()
            if (runs.isEmpty()) return line
            val sb = StringBuilder(line)
            for (m in runs.reversed()) {
                val run = m.value
                val lang = if (Regex("[\\u0A80-\\u0AFF]").containsMatchIn(run)) Lang.GU else Lang.HI
                val known = listOf(InvitationPhrases.CLOSINGS, InvitationPhrases.TITLES, InvitationPhrases.GREETINGS).firstNotNullOfOrNull { InvitationPhrases.find(it, run) }
                val written = known?.of(Lang.EN)
                    ?: if (other != null && run.trim().contains(' ')) other(listOf(run), lang, Lang.EN).single().takeIf { MessageTranslate.languageOf(it, lang) == Lang.EN }
                    else null
                sb.replace(m.range.first, m.range.last + 1, written ?: Translit.toLatin(run))
            }
            return sb.toString()
        }
        return Translit.shift(line, to)
    }

    private val ABBREVIATIONS = setOf("mr", "mrs", "ms", "dr", "st", "smt", "shri", "kum", "no", "vs", "etc", "jr", "sr")

    /** Brand names that stay in English letters. */
    private val KEEP_LATIN = setOf("whatsapp", "google", "instagram", "facebook", "youtube", "zoom")

    /**
     * Words the translator didn't know come back in English letters ("Mehendi"); in a Hindi or
     * Gujarati line they're spelled in its letters. Only when most of the line was translated:
     * a line left in English isn't hidden by spelling it, it fails the check instead.
     */
    private fun spellLeftovers(line: String, to: Lang): String {
        if (to == Lang.EN) return line
        val bare = line.replace(TAG, "")
        val letters = LETTER.findAll(bare).map { it.value[0] }.toList()
        val latin = letters.count { it in 'A'..'Z' || it in 'a'..'z' }
        if (latin == 0 || latin * 2 >= letters.size) return line
        val tags = TAG.findAll(line).map { it.range }.toList()
        return WORD.replace(line) { m ->
            val w = m.value
            when {
                tags.any { m.range.first >= it.first && m.range.last <= it.last } -> w
                w.length <= 4 && w.all { it.isUpperCase() } -> w
                w.lowercase() in KEEP_LATIN -> w
                else -> Translit.toScript(w, to)
            }
        }
    }

    // ---------- Checks ----------

    private fun check(original: String, translated: String, to: Lang) {
        val inLines = original.split("\n")
        val outLines = translated.split("\n")
        if (inLines.size != outLines.size) throw TranslationCheckFailed("Line breaks changed.")
        for ((a, b) in inLines.zip(outLines)) {
            if (tags(a) != tags(b)) throw TranslationCheckFailed("A {tag} was changed.")
            if (WaFormat.runs(a).map { it.style }.sorted() != WaFormat.runs(b).map { it.style }.sorted()) {
                throw TranslationCheckFailed("Bold, italic or strikethrough was lost.")
            }
            if (a.isNotBlank() && b.isBlank()) throw TranslationCheckFailed("A line came back empty.")
        }
        // Mostly still in the old script means the translator didn't really translate it.
        val letters = LETTER.findAll(translated.replace(TAG, "")).map { it.value[0] }.toList()
        if (letters.isNotEmpty()) {
            val inTarget = letters.count { MessageTranslate.scriptOf(it.toString()) == to }
            if (inTarget * 2 < letters.size) throw TranslationCheckFailed("The message wasn't fully translated.")
        }
    }

    private fun tags(text: String): List<String> = TAG.findAll(text).map { it.value }.sorted().toList()

    private fun isSymbol(c: Char): Boolean = Character.getType(c).let {
        it == Character.OTHER_SYMBOL.toInt() || it == Character.SURROGATE.toInt() || c == '️' || c == '‍'
    }

    /** Hindi and Gujarati digits read as 0-9, keeping positions the same. */
    private fun asciiDigits(s: String): String = buildString {
        for (c in s) append(
            when (c) {
                in '०'..'९' -> '0' + (c - '०')
                in '૦'..'૯' -> '0' + (c - '૦')
                else -> c
            },
        )
    }

    /** A token, also when the translator wrote "7,301" or "7 301"; never part of a longer number. */
    private fun tokenPattern(token: String): Regex =
        if (token.all { it.isDigit() }) Regex("(?<![0-9])" + token.toList().joinToString("[,\\s]?") + "(?![0-9])")
        else Regex(Regex.escape(token))
}
