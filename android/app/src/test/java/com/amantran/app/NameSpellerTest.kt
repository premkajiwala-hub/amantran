package com.amantran.app

import com.amantran.app.logic.NameMemory
import com.amantran.app.logic.NameSpeller
import com.amantran.app.model.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The order NameSpeller takes spellings in, and the name memory, with a stand-in for the model. */
class NameSpellerTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Spells by a fixed table and records what it was asked. */
    private class FakeModel(val table: Map<String, String>) : NameSpeller.Model {
        val asked = mutableListOf<List<String>>()
        override fun spell(words: List<String>, lang: Lang): Map<String, String> {
            asked += words
            return words.mapNotNull { w -> table[w]?.let { w to it } }.toMap()
        }
    }

    private val gu = mapOf("pratham" to "પ્રથમ", "zahan" to "ઝહાન", "turel" to "તુરેલ", "jignesh" to "જીજ્ઞેશ", "zeel" to "ઝીલ", "dhruv" to "ધ્રુવ")

    private fun memory(file: File? = null) = NameMemory(file, "test-model")

    @Test fun wordsNotInTheListAreSpelledByTheModelAndTheListKeepsItsOwn() {
        val model = FakeModel(gu)
        val s = NameSpeller(memory(), model)
        assertEquals("પ્રથમ પટેલ", s.spell("Pratham Patel", Lang.GU))
        assertEquals("ઝહાન તુરેલ", s.spell("Zahan Turel", Lang.GU))
        // Patel, Shah, Shri, Family come from Amantran's word list; the model isn't asked for them.
        assertEquals("શ્રી જીજ્ઞેશ શાહ & પરિવાર", s.spell("Shri Jignesh Shah & Family", Lang.GU))
        assertTrue(model.asked.flatten().none { it in setOf("patel", "shah", "shri", "family") })
    }

    @Test fun theModelIsAskedOnceForAllNewWordsAndRememberedAfter() {
        val model = FakeModel(gu)
        val mem = memory()
        val s = NameSpeller(mem, model)
        val out = s.spell(listOf("Pratham Patel", "Zahan Turel", "Pratham Shah", "Zeel Patel"), Lang.GU)
        assertEquals("પ્રથમ શાહ", out["Pratham Shah"])
        assertEquals(listOf(listOf("pratham", "zahan", "turel", "zeel")), model.asked)
        s.spell(listOf("Zeel Turel", "Pratham"), Lang.GU)
        assertEquals("one batch only: the rest was remembered", 1, model.asked.size)
        assertEquals("ઝહાન", mem.autoWord(Lang.GU, "Zahan"))
    }

    @Test fun joinedEndingsAreSpelledApart() {
        val model = FakeModel(gu)
        val s = NameSpeller(memory(), model)
        assertEquals("પ્રથમભાઈ પટેલ", s.spell("Prathambhai Patel", Lang.GU))
        assertEquals("ઝીલબેન", s.spell("Zeelben", Lang.GU))
        assertEquals("ભરતભાઈ", s.spell("Bharatbhai", Lang.GU))
        assertEquals(listOf("pratham", "zeel"), model.asked.flatten())
    }

    @Test fun theWordListBeatsTheModel() {
        // Bharat is ભરત (a name), not ભારત (India), whatever the model says.
        val model = FakeModel(mapOf("bharat" to "ભારત", "kajiwala" to "કાજીવાળા"))
        assertEquals("ભરતભાઈ કાજીવાલા", NameSpeller(memory(), model).spell("Bharatbhai Kajiwala", Lang.GU))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun aNameTheModelCantSpellIsNullAndAskedAgainLater() {
        val s = NameSpeller(memory(), FakeModel(emptyMap()))
        assertNull(s.spell("Pratham Patel", Lang.GU))
        assertEquals("શાહ", s.spell("Shah", Lang.GU))
        val broken = NameSpeller(memory()) { _, _ -> error("no model") }
        assertNull(broken.spell("Zahan", Lang.GU))
        assertEquals("પટેલ", broken.spell("Patel", Lang.GU))
    }

    @Test fun initialsAndPunctuationFollowTheRules() {
        val s = NameSpeller(memory(), FakeModel(gu))
        assertEquals(com.amantran.app.logic.Translit.write("R. K.", Lang.GU) + " ધ્રુવ", s.spell("R. K. Dhruv", Lang.GU))
    }

    @Test fun theHostsCorrectionOfAWholeNameWinsInEveryLaterEvent() {
        val file = File(tmp.root, "name_memory.json")
        val first = memory(file)
        first.rememberHost(Lang.GU, "Zahan  Turel", "ઝહાન તુરેલ")
        first.save()
        // A new event, after the app was closed: the same guest gets the host's spelling.
        val later = NameMemory.load(file, "test-model")
        val model = FakeModel(mapOf("zahan" to "જહાન", "turel" to "ટ્યુરેલ"))
        assertEquals("ઝહાન તુરેલ", NameSpeller(later, model).spell("zahan turel", Lang.GU))
        assertTrue(model.asked.isEmpty())
    }

    @Test fun wordsOfACorrectedNameAreUsedInOtherNames() {
        val mem = memory()
        mem.rememberHost(Lang.HI, "Zahan Turel", "ज़हान तुरेल")
        val model = FakeModel(mapOf("zahan" to "जहान", "aarav" to "आरव"))
        val s = NameSpeller(mem, model)
        assertEquals("ज़हान पटेल", s.spell("Zahan Patel", Lang.HI))
        assertEquals("आरव तुरेल", s.spell("Aarav Turel", Lang.HI))
        // A host word beats the word list too.
        mem.rememberHost(Lang.HI, "Patel Pratham", "पटैल प्रथम")
        assertEquals("ज़हान पटैल", s.spell("Zahan Patel", Lang.HI))
    }

    @Test fun aReorderedOrDifferentCorrectionTeachesNoWords() {
        val mem = memory()
        // The host wrote the surname first: the whole name is remembered, its words aren't.
        mem.rememberHost(Lang.GU, "Pratham Patel", "પટેલ પ્રથમ")
        assertEquals("પટેલ પ્રથમ", mem.hostName(Lang.GU, "pratham patel"))
        assertNull(mem.hostWord(Lang.GU, "pratham"))
        assertNull(mem.hostWord(Lang.GU, "patel"))
        // A nickname or a different number of words: only the whole name.
        mem.rememberHost(Lang.GU, "Jignesh Shah", "જીગો")
        assertNull(mem.hostWord(Lang.GU, "jignesh"))
        mem.rememberHost(Lang.GU, "Dhruv Mehta", "ધ્રુવ મહેતા")
        assertEquals("ધ્રુવ", mem.hostWord(Lang.GU, "dhruv"))
        assertEquals("મહેતા", mem.hostWord(Lang.GU, "mehta"))
        // Letters of the other script don't count as a Gujarati spelling.
        mem.rememberHost(Lang.GU, "Zeel Shah", "ज़ील शाह")
        assertNull(mem.hostWord(Lang.GU, "zeel"))
    }

    @Test fun takingBackACorrectionForgetsItAndItsWords() {
        val mem = memory()
        mem.rememberHost(Lang.GU, "Zahan Turel", "ઝહાન તુરેલ")
        mem.rememberHost(Lang.GU, "Zahan Shah", "ઝહાન શાહ")
        mem.forgetHost(Lang.GU, "Zahan Turel", "ઝહાન તુરેલ")
        assertNull(mem.hostName(Lang.GU, "Zahan Turel"))
        assertNull(mem.hostWord(Lang.GU, "turel"))
        assertNull(mem.hostWord(Lang.GU, "zahan"))
        // The other corrected name is still remembered whole.
        assertEquals("ઝહાન શાહ", mem.hostName(Lang.GU, "zahan shah"))
        // A later, different correction of a word isn't undone by forgetting an older one.
        mem.rememberHost(Lang.GU, "Dhruv Patel", "ધ્રુવ પટેલ")
        mem.rememberHost(Lang.GU, "Dhruv Shah", "ધૃવ શાહ")
        mem.forgetHost(Lang.GU, "Dhruv Patel", "ધ્રુવ પટેલ")
        assertEquals("ધૃવ", mem.hostWord(Lang.GU, "dhruv"))
    }

    @Test fun theMemoryFileSurvivesAndAnotherModelsAnswersAreDropped() {
        val file = File(tmp.root, "name_memory.json")
        val a = NameMemory(file, "model-1")
        a.putAuto(Lang.HI, mapOf("zeel" to "ज़ील"))
        a.rememberHost(Lang.HI, "Dhruv Shah", "ध्रुव शाह")
        a.save()
        val same = NameMemory.load(file, "model-1")
        assertEquals("ज़ील", same.autoWord(Lang.HI, "zeel"))
        val newer = NameMemory.load(file, "model-2")
        assertNull(newer.autoWord(Lang.HI, "zeel"))
        assertEquals("ध्रुव शाह", newer.hostName(Lang.HI, "Dhruv Shah"))
        assertEquals("ध्रुव", newer.hostWord(Lang.HI, "dhruv"))
        // Gujarati and Hindi are kept apart.
        assertNull(newer.hostName(Lang.GU, "Dhruv Shah"))
    }

    @Test fun aDamagedFileStartsEmptyAndIsReplaced() {
        val file = File(tmp.root, "name_memory.json")
        file.writeText("{not json")
        val m = NameMemory.load(file, "m")
        assertNull(m.hostName(Lang.GU, "x"))
        m.rememberHost(Lang.GU, "Zeel", "ઝીલ")
        m.save()
        assertEquals("ઝીલ", NameMemory.load(file, "m").hostName(Lang.GU, "zeel"))
        assertFalse(File(tmp.root, "name_memory.json.tmp").exists())
    }
}
