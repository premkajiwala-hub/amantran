package com.amantran.app.logic

import com.amantran.app.model.Lang

/** Sends texts to a translator and gets them back in the same order. */
typealias TranslateTexts = suspend (texts: List<String>) -> List<String>

/** A translation that didn't pass the checks, so it's never shown. */
class TranslationCheckFailed(message: String) : Exception(message)

/**
 * Translates a whole message so that only its words change.
 *
 * The phone's translator merges lines, translates the words inside {tags}, pads WhatsApp's
 * *bold* marks with spaces, garbles names it doesn't know and sometimes writes a number twice.
 * So the message is translated sentence by sentence:
 * - each line on its own, with its line breaks, leading dashes and emoji kept as they are;
 * - {tags} and names are swapped for short numbers the translator leaves alone, then put back:
 *   tags exactly as they were, names spelled in the new script;
 * - the words inside *bold*, _italic_ and ~strike~ are translated on their own and the marks
 *   put back around them.
 * Every sentence is checked: each number must come back exactly once. A sentence that fails is
 * tried again with different numbers, then word by word. The whole message is checked at the
 * end (same tags, same formatting, same lines, really translated) and refused if anything is off.
 */
object MessageTranslator {
    private val TAG = Regex("\\{[a-z_][a-z0-9_]*\\}")
    private val WORD = Regex("[A-Za-z][A-Za-z']*")
    private val LETTER = Regex("\\p{L}")
    private val SENTENCE_END = Regex("(?<=[.!?।])\\s+")

    suspend fun translate(text: String, from: Lang, to: Lang, known: Set<String>, tr: TranslateTexts): String {
        if (from == to || text.isBlank()) return text
        val names = if (to == Lang.EN) emptyMap() else namesToKeep(text, known, to, tr)
        val lines = text.split("\n").map { planLine(it, to, names) }
        val all = lines.flatMap { it.sentences }
        // Formatted words first, since the sentences around them put them back in.
        resolve(all.filter { it.inner }, tr)
        resolve(all.filter { !it.inner }, tr)
        val out = lines.joinToString("\n") { spellLeftovers(it.assemble(), to) }
        check(text, out, to)
        return out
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
            val c = if (c0 in '\u0A80'..'\u0AFF') (c0.code - 0x180).toChar() else c0
            if (c !in '\u0915'..'\u0939') continue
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
        class Slot(val value: () -> String) : Chunk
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
            // Real numbers in the sentence (7 PM, 2026) must all come back too.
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
    ) {
        fun assemble(): String {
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

    private fun planLine(line: String, to: Lang, names: Map<String, String>): Line {
        if (!LETTER.containsMatchIn(line.replace(TAG, ""))) return Line(line, "", "", emptyList(), emptyList(), emptyList())
        // Dashes, bullets, emoji and spaces at the edges stay as they are.
        val lead = line.takeWhile { !it.isLetterOrDigit() && it != '{' && it != '*' && it != '_' && it != '~' }
        val afterLead = line.substring(lead.length)
        val trail = afterLead.takeLastWhile { it.isWhitespace() || isSymbol(it) }
        val core = afterLead.substring(0, afterLead.length - trail.length)

        val sentences = mutableListOf<Sentence>()
        val chunks = mutableListOf<Chunk>()
        var last = 0
        // Formatted words: translated on their own, then wrapped in their marks again.
        val runs = WaFormat.runs(core).sortedBy { it.start }
        // A label like "*Venue:*" at the start of a line (or a formatted ending) is translated on
        // its own and kept in place; inside a sentence it travels as a token.
        val head = runs.firstOrNull()?.takeIf { it.start == 1 }
        val tail = runs.lastOrNull()?.takeIf { it.end == core.length - 1 && it != head }
        var lineLead = lead
        var lineTrail = trail
        val pieces = mutableListOf<Any>()
        for (run in runs) {
            if (run.start - 1 < last) continue
            chunks += maskWords(core.substring(last, run.start - 1), to, names)
            val inner = Sentence(maskWords(core.substring(run.start, run.end), to, names), inner = true)
            sentences += inner
            val mark = run.style.mark
            val slot = Chunk.Slot { "$mark${(inner.result ?: inner.direct()).trim()}$mark" }
            when (run) {
                head -> pieces += slot
                tail -> pieces += slot
                else -> chunks += slot
            }
            last = run.end + 1
        }
        chunks += maskWords(core.substring(last), to, names)
        val headSlot = if (head != null) pieces.first() as Chunk.Slot else null
        val tailSlot = if (tail != null) pieces.last() as Chunk.Slot else null

        // Split into sentences at ". ", "! ", "? ".
        val outer = mutableListOf<Sentence>()
        val gaps = mutableListOf<String>()
        var current = mutableListOf<Chunk>()
        for (c in chunks) {
            if (c !is Chunk.Words) { current += c; continue }
            var rest = c.text
            while (true) {
                val m = SENTENCE_END.findAll(rest).firstOrNull { m ->
                    val before = rest.substring(0, m.range.first).trimEnd('.', ' ').substringAfterLast(' ').lowercase()
                    before !in ABBREVIATIONS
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
        return Line(line, lineLead, lineTrail, sentences, outer, gaps, headSlot, tailSlot)
    }

    /** Splits text into words and slots for its {tags} and kept names. */
    private fun maskWords(text: String, to: Lang, names: Map<String, String>): List<Chunk> {
        if (text.isEmpty()) return emptyList()
        val keep = mutableListOf<Pair<IntRange, () -> String>>()
        TAG.findAll(text).forEach { m -> val v = m.value; keep += m.range to { v } }
        for ((name, written) in names.entries.sortedByDescending { it.key.length }) {
            Regex("(?<![A-Za-z])" + Regex.escape(name) + "(?![A-Za-z])").findAll(text).forEach { m ->
                if (keep.none { it.first.first <= m.range.last && m.range.first <= it.first.last }) {
                    keep += m.range to { written }
                }
            }
        }
        val out = mutableListOf<Chunk>()
        var last = 0
        for ((range, value) in keep.sortedBy { it.first.first }) {
            if (range.first > last) out += Chunk.Words(text.substring(last, range.first))
            out += Chunk.Slot(value)
            last = range.last + 1
        }
        if (last < text.length) out += Chunk.Words(text.substring(last))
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

    private suspend fun resolve(sentences: List<Sentence>, tr: TranslateTexts) {
        sentences.filter { !it.needsTranslation }.forEach { it.result = it.direct() }
        var pending = sentences.filter { it.needsTranslation }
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
