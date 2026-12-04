package com.amantran.app

import com.amantran.app.logic.MessageTranslator
import com.amantran.app.logic.TranslationCheckFailed
import com.amantran.app.logic.Translit
import com.amantran.app.logic.WaFormat
import com.amantran.app.model.Lang
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MessageTranslatorTest {
    /** A stand-in translator: writes the words in Hindi letters and leaves numbers alone. */
    private val hindi: suspend (List<String>) -> List<String> = { texts -> texts.map { Translit.toScript(it, Lang.HI) } }

    private fun hi(text: String, tr: suspend (List<String>) -> List<String> = hindi) =
        runBlocking { MessageTranslator.translate(text, Lang.EN, Lang.HI, emptySet(), tr = tr) }

    @Test fun tagsLineBreaksAndFormattingSurvive() {
        val out = hi("Dear {name},\n\nThis card was made by *Amantran* today. See you on {date}.\n\n— Team 🙏")
        val lines = out.split("\n")
        assertEquals(5, lines.size)
        assertTrue(lines[0].contains("{name}"))
        assertTrue(lines[2].contains("{date}"))
        assertEquals(1, WaFormat.runs(lines[2]).size)
        assertTrue(lines[4].startsWith("— ") && lines[4].endsWith("🙏"))
        assertTrue(lines[2].replace("{date}", "").none { it in 'a'..'z' })
    }

    @Test fun aBoldLabelKeepsItsSpace() {
        val out = hi("*Venue:* {venue}\n*Dress code:* {dress_code}")
        val lines = out.split("\n")
        assertTrue(lines[0].endsWith(":* {venue}"))
        assertTrue(lines[1].endsWith(":* {dress_code}"))
        assertEquals(1, WaFormat.runs(lines[0]).size)
    }

    @Test fun aDoubledTokenIsRetriedNotShown() {
        // This translator writes the first number twice, as the phone's sometimes does.
        var calls = 0
        val doubling: suspend (List<String>) -> List<String> = { texts ->
            calls++
            texts.map { t ->
                val n = Regex("[0-9]{3,}").find(t)?.value
                Translit.toScript(if (n != null && calls == 1) t.replace(n, "$n $n") else t, Lang.HI)
            }
        }
        val out = hi("The wedding is on {date} at {venue}.", doubling)
        assertEquals(1, Regex("\\{date\\}").findAll(out).count())
        assertEquals(1, Regex("\\{venue\\}").findAll(out).count())
        assertTrue(calls > 1)
    }

    @Test fun aLostNumberIsRetried() {
        // This translator drops the time the first time round.
        var calls = 0
        val dropping: suspend (List<String>) -> List<String> = { texts ->
            calls++
            texts.map { t -> Translit.toScript(if (calls == 1) t.replace(" 7 ", " ") else t, Lang.HI) }
        }
        val out = hi("Please come on {date}, gate 7 is open.", dropping)
        assertTrue(out.contains("7"))
        assertTrue(calls > 1)
    }

    @Test fun anEmptyTranslationIsRefused() {
        val empty: suspend (List<String>) -> List<String> = { texts -> texts.map { "" } }
        try {
            hi("Dear {name},\nWe invite you.", empty)
            fail("should have been refused")
        } catch (_: TranslationCheckFailed) {
        }
    }

    @Test fun untranslatedTextIsRefused() {
        val same: suspend (List<String>) -> List<String> = { it }
        try {
            hi("We invite you and your family to the wedding.", same)
            fail("should have been refused")
        } catch (_: TranslationCheckFailed) {
        }
    }

    @Test fun namesAreCapitalisedWordsInMidSentence() {
        assertEquals(listOf("Rita & Parth", "Amantran"), MessageTranslator.candidates("Please join Rita & Parth, sent by Amantran at 7 PM.", emptySet()))
        assertTrue(MessageTranslator.candidates("Dear friends, the Wedding Team invites you.", emptySet()).isEmpty())
        assertTrue(MessageTranslator.soundsAlike("पार्थ", "पार्थ"))
        assertTrue(MessageTranslator.soundsAlike("रीता", "रीटा"))
        assertFalse(MessageTranslator.soundsAlike("भगवान गणेश", "लोर्द गनेशा"))
    }
}
