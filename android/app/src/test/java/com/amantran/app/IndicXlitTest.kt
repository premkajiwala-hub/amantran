package com.amantran.app

import com.amantran.app.logic.NameMemory
import com.amantran.app.logic.NameSpeller
import com.amantran.app.logic.Translit
import com.amantran.app.model.Lang
import com.amantran.app.platform.IndicXlit
import org.json.JSONObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.text.Normalizer

/**
 * The app's IndicXlit (the ONNX files in assets, searched in Kotlin) against AI4Bharat's own engine
 * (official.json, written by tools/indicxlit/compare_official.py): the same four spellings in the
 * same order for every test word, in Gujarati and Hindi.
 */
class IndicXlitTest {
    companion object {
        private lateinit var model: IndicXlit
        private lateinit var official: JSONObject

        @BeforeClass @JvmStatic fun load() {
            model = IndicXlit.fromFiles(File("src/main/assets/indicxlit"))
            official = JSONObject(File("src/test/resources/indicxlit/official.json").readText(Charsets.UTF_8))
        }

        @AfterClass @JvmStatic fun close() = model.close()

        /** The official engine adds a zero-width non-joiner after a final virama; the app doesn't. */
        fun same(s: String): String = Normalizer.normalize(s.replace("‌", "").replace("‍", ""), Normalizer.Form.NFC)
    }

    @Test fun everyWordGetsTheOfficialEnginesFourSpellingsInOrder() {
        val wrong = mutableListOf<String>()
        var count = 0
        for (lang in listOf(Lang.GU, Lang.HI)) {
            val words = official.getJSONObject("words").getJSONObject(lang.code)
            for (word in words.keys()) {
                val want = words.getJSONArray(word).let { a -> List(a.length()) { same(a.getString(it)) } }
                val got = model.candidates(word, lang).map(::same)
                if (got != want) wrong += "${lang.code} $word: $got, official $want"
                count++
            }
        }
        assertTrue("checked only $count words", count >= 480)
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun fullNamesGetTheOfficialEnginesSpelling() {
        val wrong = mutableListOf<String>()
        for (lang in listOf(Lang.GU, Lang.HI)) {
            val names = official.getJSONObject("full").getJSONObject(lang.code)
            for (name in names.keys()) {
                val got = name.split(" ").joinToString(" ") { model.spell(it, lang) ?: "?" }
                if (same(got) != same(names.getString(name))) wrong += "${lang.code} $name: $got, official ${names.getString(name)}"
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    private fun speller() = NameSpeller(NameMemory(null, IndicXlit.VERSION)) { words, lang -> words.mapNotNull { w -> model.spell(w, lang)?.let { w to it } }.toMap() }

    @Test fun theHostsExampleNames() {
        val s = speller()
        val gu = s.spell(listOf("Pratham Patel", "Zahan Turel", "Jignesh", "Dhruv", "Zeel"), Lang.GU)
        assertEquals("પ્રથમ પટેલ", gu["Pratham Patel"])
        assertEquals("ઝહાન તુરેલ", gu["Zahan Turel"])
        assertEquals("જિજ્ઞેશ", gu["Jignesh"])
        assertEquals("ધ્રુવ", gu["Dhruv"])
        assertEquals("ઝીલ", gu["Zeel"])
        val hi = s.spell(listOf("Pratham Patel", "Zahan Turel", "Jignesh", "Dhruv", "Zeel"), Lang.HI).mapValues { same(it.value!!) }
        assertEquals(same("प्रथम पटेल"), hi["Pratham Patel"])
        assertEquals(same("ज़हान तुरेल"), hi["Zahan Turel"])
        assertEquals("जिग्नेश", hi["Jignesh"])
        assertEquals("ध्रुव", hi["Dhruv"])
        assertEquals(same("ज़ील"), hi["Zeel"])
    }

    /** Reference spellings (reference.tsv): English word → accepted spellings, per language. */
    private fun reference(): Map<Lang, Map<String, Set<String>>> {
        val rows = File("src/test/resources/indicxlit/reference.tsv").readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("\t") }
        return mapOf(
            Lang.GU to rows.associate { it[1].lowercase() to it[2].split("|").map(::same).toSet() },
            Lang.HI to rows.associate { it[1].lowercase() to it[3].split("|").map(::same).toSet() },
        )
    }

    /**
     * How often names come out right, against reference spellings for 248 names and 95 full names
     * (Stage 1 measured 87% / 91% for single names, 68% / 79% for full names in Gujarati / Hindi;
     * the spelling rules alone got 63% / 65%). Fails if a change makes names worse.
     */
    @Test fun namesAreSpelledRightAtLeastAsOftenAsMeasured() {
        val ref = reference()
        val full = File("src/test/resources/indicxlit/fullnames.txt").readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        val floors = mapOf(Lang.GU to (0.86 to 0.67), Lang.HI to (0.90 to 0.78))
        for (lang in listOf(Lang.GU, Lang.HI)) {
            val words = ref.getValue(lang)
            val s = speller()
            val spelled = s.spell(words.keys, lang)
            val single = words.count { (w, ok) -> spelled[w]?.let(::same) in ok }.toDouble() / words.size
            val rules = words.count { (w, ok) -> same(Translit.write(w, lang)) in ok }.toDouble() / words.size
            val names = full.filter { n -> n.lowercase().split(" ").all { it in words } }
            val fullSpelled = s.spell(names, lang)
            val whole = names.count { n ->
                val got = fullSpelled[n]?.split(" ") ?: return@count false
                val want = n.lowercase().split(" ")
                got.size == want.size && got.indices.all { same(got[it]) in words.getValue(want[it]) }
            }.toDouble() / names.size
            println("${lang.code}: single names ${"%.1f".format(single * 100)}% (rules ${"%.1f".format(rules * 100)}%), full names ${"%.1f".format(whole * 100)}% of ${names.size}")
            assertTrue("${lang.code} single names ${single}", single >= floors.getValue(lang).first)
            assertTrue("${lang.code} full names $whole", whole >= floors.getValue(lang).second)
            assertTrue(names.size >= 90)
        }
    }
}
