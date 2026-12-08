package com.amantran.app

import com.amantran.app.logic.MessageTranslator
import com.amantran.app.logic.Messages
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.logic.Translit
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.LangMessage
import com.amantran.app.model.MessageOrigin
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.Project
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * Guards message translation and name insertion against accidental change. The expected outputs
 * in src/test/resources/golden/ were written by the code as it was before guest names were spelled
 * by IndicXlit (Amantran 0.11.0); they must stay exactly the same, character for character.
 *
 * - personalised.txt: every ready-made and corpus message, filled in for several guests in
 *   English, Hindi and Gujarati (names the host typed, names in Hindi or Gujarati letters, names
 *   from the word list), with the name on their card.
 * - translations.txt: every corpus and ready-made message translated into the other two
 *   languages by MessageTranslator, with a fixed stand-in for the phone's translator.
 *
 * After a deliberate change, rewrite them with GOLDEN_UPDATE=1 and read the diff.
 */
class TranslationGoldenTest {
    private val corpus = JSONObject(File("../../scripts/translation_corpus.json").readText())

    private fun guest(name: String, lang: Lang, native: Map<Lang, String> = emptyMap()) = Guest(
        id = "$name/$lang",
        source = GuestSource.MANUAL,
        contactName = name,
        name = name,
        nativeNames = native,
        phone = "98765 43210",
        e164 = "+919876543210",
        numberStatus = NumberStatus.VALID,
        onWhatsApp = true,
        language = lang,
    )

    /** Guests whose names don't depend on how unknown names are spelled automatically. */
    private val guests = listOf(
        guest("Pratham Patel", Lang.GU, mapOf(Lang.GU to "પ્રથમ પટેલ", Lang.HI to "प्रथम पटेल")),
        guest("Zahan Turel", Lang.GU, mapOf(Lang.GU to "ઝહાન તુરેલ")),
        guest("Zahan Turel", Lang.HI, mapOf(Lang.HI to "ज़हान तुरेल")),
        guest("Ramesh Patel", Lang.GU),
        guest("Rameshbhai Shah", Lang.HI),
        guest("Shri Bharat Joshi & Family", Lang.GU),
        guest("હેતલ શાહ", Lang.GU),
        guest("हेतल शाह", Lang.GU),
        guest("જીજ્ઞેશ મહેતા", Lang.HI),
        guest("Priya Sharma", Lang.EN),
        guest("John Smith", Lang.EN),
        guest("પ્રથમ પટેલ", Lang.EN),
    )

    private val values = mapOf(
        "date" to "2026-12-20", "venue" to "Shree Party Plot, Surat", "time" to "7:30 PM",
        "host" to "Kajiwala Family", "rsvp" to "98765 43210",
    )

    private fun templates(): List<Pair<String, Pair<Lang, String>>> {
        val list = mutableListOf<Pair<String, Pair<Lang, String>>>()
        Lang.entries.forEach { l ->
            list += "ready-made ${l.code}" to (l to Templates.DEFAULTS.getValue(l))
            list += "simple ${l.code}" to (l to Templates.SIMPLE.getValue(l))
        }
        val messages = corpus.getJSONArray("messages")
        for (i in 0 until messages.length()) {
            val m = messages.getJSONObject(i)
            list += m.getString("id") to (Lang.of(m.getString("lang")) to m.getString("text"))
        }
        return list
    }

    private fun personalised(): String = buildString {
        for ((id, lt) in templates()) {
            val (lang, body) = lt
            val keys = Templates.tagsIn(body).filter { it != "name" }
            val project: Project = ProjectLogic.newProject().copy(
                guests = guests,
                tagValues = keys.associateWith { values[it] ?: "$it value" },
                message = ProjectLogic.newProject().message.copy(texts = Lang.entries.associateWith { LangMessage(body, MessageOrigin.EDITED) }),
            )
            for (g in guests.filter { it.language == lang } + guests.filter { it.language != lang }.map { it.copy(language = lang) }.distinctBy { it.name }) {
                append("=== $id | ${g.name} | ${lang.code}\n")
                append("card: ").append(ProjectLogic.nameIn(g, lang)).append('\n')
                append(ProjectLogic.messageFor(project, g)).append("\n\n")
            }
        }
    }

    private fun shift(s: String, to: Lang): String = buildString {
        for (c in s) append(
            when {
                to == Lang.GU && c in 'ँ'..'ॿ' && c != '़' && c != '।' && c != '॥' -> (c.code + 0x180).toChar()
                to == Lang.HI && c in 'ઁ'..'૿' -> (c.code - 0x180).toChar()
                else -> c
            },
        )
    }

    /** A fixed stand-in for the phone's translator: same input, same output, every time. */
    private fun stand(text: String, from: Lang, to: Lang): String = when (to) {
        Lang.EN -> Regex("[\\u0900-\\u097F\\u0A80-\\u0AFF]+").replace(text) { m -> "w" + (m.value.hashCode() and 0xffff).toString(16) }
        else -> Translit.toScript(shift(text, to), to)
    }

    private fun translations(): String = buildString {
        val known = (0 until corpus.getJSONArray("names").length()).flatMap { corpus.getJSONArray("names").getString(it).lowercase().split(" ") }.toSet()
        for ((id, lt) in templates()) {
            val (from, body) = lt
            for (to in Lang.entries.filter { it != from }) {
                val out = Messages.readyMadeIn(body, to) ?: try {
                    runBlocking { MessageTranslator.translate(body, from, to, known) { texts -> texts.map { stand(it, from, to) } } }
                } catch (e: com.amantran.app.logic.TranslationCheckFailed) {
                    // The stand-in loses formatting the real translator keeps; the safeguard catching it is recorded too.
                    "(not translated: ${e.message})"
                }
                append("=== $id | ${from.code} > ${to.code}\n").append(out).append("\n\n")
            }
        }
    }

    private fun check(file: String, actual: String) {
        val f = File("src/test/resources/golden/$file")
        if (System.getenv("GOLDEN_UPDATE") == "1") {
            f.parentFile.mkdirs()
            f.writeText(actual)
        }
        val expected = f.readText()
        val e = expected.split("\n=== ")
        val a = actual.split("\n=== ")
        // The first block that differs, so a failure is easy to read.
        e.zip(a).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> assertEquals("first block that changed", x, y) }
        assertEquals(expected, actual)
    }

    @Test fun personalisedMessagesAreUnchanged() = check("personalised.txt", personalised())

    @Test fun translatedMessagesAreUnchanged() = check("translations.txt", translations())

    @Test fun everyTagIsFilledInAndNoGuestGetsAnotherGuestsName() {
        val text = personalised()
        for (block in text.split("\n=== ").filter { it.isNotBlank() }) {
            val body = block.substringAfter('\n').substringAfter('\n')
            assertFalse(block, Templates.TOKEN.containsMatchIn(body))
        }
        // Each guest's message carries their own name only.
        val project = ProjectLogic.newProject().copy(guests = guests, tagValues = values)
        val names = guests.map { ProjectLogic.nameIn(it, it.language) }
        for (g in guests) {
            val m = ProjectLogic.messageFor(project, g)
            val own = ProjectLogic.nameIn(g, g.language)
            assert(m.contains(own)) { "$own not in $m" }
            names.filter { it != own && !own.contains(it) }.forEach { other -> assertFalse("$other in ${g.name}'s message", m.contains(other)) }
        }
    }
}
