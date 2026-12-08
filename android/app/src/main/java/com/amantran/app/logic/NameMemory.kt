package com.amantran.app.logic

import com.amantran.app.model.Lang
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * How guests' names are spelled in Gujarati and Hindi, kept on the phone across events (a small
 * file, never sent anywhere). For each language:
 *
 * - names: the host's own spelling of a whole name ("zahan turel" → "ઝહાન તુરેલ"), from a
 *   correction they made. Used for that name in every later event.
 * - words: the host's spelling of each word of a corrected name, when the corrected name has the
 *   same number of words and each sounds like its English word ("zahan" → "ઝહાન"). Used for that
 *   word in other names too.
 * - auto: IndicXlit's spelling of a word, so each word is worked out once. Dropped when the model
 *   changes ([model]).
 *
 * The host's spellings always win over IndicXlit's. Safe to use from several threads.
 */
class NameMemory(private val file: File?, private val model: String) {
    private class Book {
        val names = mutableMapOf<String, String>()
        val words = mutableMapOf<String, String>()
        val auto = mutableMapOf<String, String>()
    }

    private val books = mapOf(Lang.GU to Book(), Lang.HI to Book())
    private var dirty = false

    companion object {
        private val SPACES = Regex("\\s+")
        private val LATIN_WORD = Regex("^[A-Za-z]+$")

        /** The memory in [file] (empty when there's none yet or it can't be read). */
        fun load(file: File, model: String): NameMemory = NameMemory(file, model).also { m ->
            try {
                if (file.exists()) m.read(JSONObject(file.readText(Charsets.UTF_8)))
            } catch (_: Exception) {
                // A damaged file starts over; the next save replaces it.
            }
        }

        /** The key a name is remembered under: lower case, single spaces. */
        fun key(name: String): String = name.trim().lowercase().replace(SPACES, " ")

        private fun script(lang: Lang): CharRange = if (lang == Lang.GU) '઀'..'૿' else 'ऀ'..'ॿ'

        /**
         * Whether [native] (in [lang]'s letters) sounds like the English [word]: the same consonants
         * in the same order, give or take one in three, ignoring vowels and pairs like ज/झ or त/ट
         * that English letters don't tell apart. Keeps a reordered correction ("Patel Ramesh") from
         * teaching the wrong word.
         */
        fun soundsLike(word: String, native: String, lang: Lang): Boolean {
            val a = skeleton(Translit.toScript(word, lang))
            val b = skeleton(native)
            if (a.isEmpty() || b.isEmpty()) return a == b
            return distance(a, b) * 3 <= maxOf(a.length, b.length)
        }

        private fun skeleton(s: String): String = buildString {
            for (c0 in s) {
                val c = if (c0 in '઀'..'૿') (c0.code - 0x180).toChar() else c0
                if (c !in 'क'..'ह') continue
                append(
                    when (c) {
                        'ख' -> 'क'; 'घ' -> 'ग'; 'छ' -> 'च'; 'झ' -> 'ज'
                        'ट', 'ठ', 'त', 'थ' -> 'त'; 'ड', 'ढ', 'द', 'ध' -> 'द'; 'ण' -> 'न'
                        'फ' -> 'प'; 'भ', 'व' -> 'ब'; 'श', 'ष' -> 'स'; 'ळ' -> 'ल'
                        else -> c
                    },
                )
            }
        }

        private fun distance(a: String, b: String): Int {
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
    }

    private fun book(lang: Lang): Book? = books[lang]

    /** The host's spelling of the whole [name] in [lang], if they corrected it before. */
    @Synchronized fun hostName(lang: Lang, name: String): String? = book(lang)?.names?.get(key(name))

    /** The host's spelling of [word] in [lang], from a name they corrected. */
    @Synchronized fun hostWord(lang: Lang, word: String): String? = book(lang)?.words?.get(word.lowercase())

    /** IndicXlit's remembered spelling of [word] in [lang]. */
    @Synchronized fun autoWord(lang: Lang, word: String): String? = book(lang)?.auto?.get(word.lowercase())

    /** Remembers IndicXlit's spellings of words (English word → spelling). */
    @Synchronized fun putAuto(lang: Lang, spelled: Map<String, String>) {
        val b = book(lang) ?: return
        for ((w, s) in spelled) {
            if (s.isBlank()) continue
            if (b.auto.put(w.lowercase(), s) != s) dirty = true
        }
    }

    /**
     * The host corrected the guest called [name] (English letters) to [spelling] in [lang]: used
     * for that name from now on, and for its words in other names (see [soundsLike]).
     */
    @Synchronized fun rememberHost(lang: Lang, name: String, spelling: String) {
        val b = book(lang) ?: return
        val clean = spelling.trim().replace(SPACES, " ")
        if (clean.isEmpty() || key(name).isEmpty()) return
        if (b.names.put(key(name), clean) != clean) dirty = true
        pairs(lang, name, clean).forEach { (w, s) -> if (b.words.put(w, s) != s) dirty = true }
    }

    /**
     * The host took back their spelling [spelling] of [name] in [lang]: Amantran spells it again.
     * Words learnt from it are dropped too, unless a later correction changed them.
     */
    @Synchronized fun forgetHost(lang: Lang, name: String, spelling: String) {
        val b = book(lang) ?: return
        val clean = spelling.trim().replace(SPACES, " ")
        if (b.names[key(name)] == clean && b.names.remove(key(name)) != null) dirty = true
        pairs(lang, name, clean).forEach { (w, s) -> if (b.words[w] == s) { b.words.remove(w); dirty = true } }
    }

    /** Each English word of [name] with its word in [spelling], when they line up and sound alike. */
    private fun pairs(lang: Lang, name: String, spelling: String): List<Pair<String, String>> {
        val en = name.trim().split(SPACES)
        val native = spelling.split(SPACES)
        if (en.size != native.size) return emptyList()
        val letters = script(lang)
        return en.zip(native).filter { (w, s) ->
            LATIN_WORD.matches(w) && s.any { it in letters } && s.none { it in 'A'..'Z' || it in 'a'..'z' } && soundsLike(w, s, lang)
        }.map { (w, s) -> w.lowercase() to s }
    }

    /** Writes the memory to its file if anything changed. */
    fun save() {
        val f = file ?: return
        val json = synchronized(this) {
            if (!dirty) return
            dirty = false
            write().toString()
        }
        try {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json, Charsets.UTF_8)
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
            synchronized(this) { dirty = true }
        }
    }

    private fun write(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("model", model)
        for ((lang, b) in books) {
            put(lang.code, JSONObject().apply {
                put("names", JSONObject(b.names.toMap()))
                put("words", JSONObject(b.words.toMap()))
                put("auto", JSONObject(b.auto.toMap()))
            })
        }
    }

    private fun read(o: JSONObject) {
        val sameModel = o.optString("model") == model
        for ((lang, b) in books) {
            val l = o.optJSONObject(lang.code) ?: continue
            fun into(name: String, map: MutableMap<String, String>) {
                val m = l.optJSONObject(name) ?: return
                m.keys().forEach { k -> m.optString(k).takeIf { it.isNotBlank() }?.let { map[k] = it } }
            }
            into("names", b.names)
            into("words", b.words)
            if (sameModel) into("auto", b.auto)
        }
        // Answers of an older model are worked out again; keep the file in step.
        if (!sameModel) dirty = true
    }
}
