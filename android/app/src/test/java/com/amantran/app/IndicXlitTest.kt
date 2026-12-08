package com.amantran.app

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

    @Test fun theHostsExampleNames() {
        assertEquals("પ્રથમ", model.spell("Pratham", Lang.GU))
        assertEquals("પટેલ", model.spell("Patel", Lang.GU))
        assertEquals("ઝહાન", model.spell("Zahan", Lang.GU))
        assertEquals("ज़हान", model.spell("Zahan", Lang.HI))
        assertEquals("प्रथम", model.spell("Pratham", Lang.HI))
    }
}
