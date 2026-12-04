package com.amantran.app

import com.amantran.app.logic.MessageTranslator
import com.amantran.app.logic.Templates
import com.amantran.app.logic.Translit
import com.amantran.app.model.Lang
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How invitation language (greetings, honorifics, sign-offs, invocations, times, dates, the
 * ready-made messages) is translated. A stand-in replaces the phone's translator; like the real
 * one it turns "जी" into "g", "on <number>" into "<number> पर" and leaves words it doesn't know.
 */
class InvitationTranslationTest {
    private val asked = mutableListOf<String>()

    private fun shift(s: String, to: Lang): String = buildString {
        for (c in s) append(
            when {
                to == Lang.GU && c in 'ँ'..'ॿ' && c != '़' && c != '।' && c != '॥' -> (c.code + 0x180).toChar()
                to == Lang.HI && c in 'ઁ'..'૿' -> (c.code - 0x180).toChar()
                else -> c
            },
        )
    }

    /** Word by word into the target's letters, with the phone translator's known slips. */
    private fun stand(text: String, from: Lang, to: Lang): String {
        var t = text
        if (from == Lang.HI && to == Lang.EN) t = t.replace("जी", "g")
        if (from == Lang.EN && to != Lang.EN) t = Regex("\\bon ([0-9]+)").replace(t) { it.groupValues[1] + if (to == Lang.HI) " पर" else " પર" }
        return when (to) {
            Lang.EN -> Regex("[\\u0900-\\u097F\\u0A80-\\u0AFF]+").replace(t) { m ->
                if (m.value in setOf("सप्रेम", "शुभाकांक्षी", "दर्शनाभिलाषी")) m.value else "word"
            }
            else -> Translit.toScript(shift(t, to), to)
        }
    }

    private fun tr(from: Lang, to: Lang, text: String): String = runBlocking {
        MessageTranslator.translate(text, from, to, emptySet()) { texts -> asked += texts; texts.map { stand(it, from, to) } }
    }

    private fun noIndic(s: String) = !Regex("[\\u0900-\\u0963\\u0966-\\u097F\\u0A80-\\u0AFF]").containsMatchIn(s)

    @Test fun anHonorificAfterTheNameStaysWithIt() {
        assertEquals("Namaste {name} ji,", tr(Lang.HI, Lang.EN, "नमस्ते {name} जी,"))
        assertEquals("Respected {name} ji,", tr(Lang.HI, Lang.EN, "आदरणीय {name} जी,"))
        assertEquals("नमस्ते {name} जी,", tr(Lang.GU, Lang.HI, "નમસ્તે {name} જી,"))
        // Written joined to the name, as in Gujarati.
        assertTrue(tr(Lang.GU, Lang.EN, "{name}ભાઈ, આપને આમંત્રણ છે.").startsWith("{name}bhai, "))
        assertTrue(tr(Lang.GU, Lang.HI, "{name} બેન, જરૂર આવજો.").startsWith("{name} बेन, "))
        assertFalse(asked.any { it.contains("जी") || it.contains("ભાઈ") || it.contains("બેન") })
    }

    @Test fun titlesBeforeTheNameAreWrittenTheUsualWay() {
        assertEquals("श्रीमती {name},", tr(Lang.EN, Lang.HI, "Smt. {name},"))
        assertEquals("આદરણીય {name} માસી,", tr(Lang.EN, Lang.GU, "Respected {name} Masi,"))
        assertEquals("डॉ. {name} साहब,", tr(Lang.EN, Lang.HI, "Dr. {name} Saheb,"))
        assertEquals("Shri {name},", tr(Lang.GU, Lang.EN, "શ્રી {name},"))
    }

    @Test fun signOffsUseWhatPeopleWrite() {
        assertEquals("With love,", tr(Lang.HI, Lang.EN, "सप्रेम,"))
        assertEquals("સપ્રેમ,", tr(Lang.HI, Lang.GU, "सप्रेम,"))
        assertEquals("With best wishes,", tr(Lang.HI, Lang.EN, "शुभाकांक्षी,"))
        assertEquals("सादर,", tr(Lang.EN, Lang.HI, "Warm regards,"))
        assertEquals("From", tr(Lang.GU, Lang.EN, "લિ."))
        assertEquals("Looking forward to seeing you,", tr(Lang.HI, Lang.EN, "दर्शनाभिलाषी,"))
    }

    @Test fun familySignaturesKeepTheFamilyName() {
        assertEquals("The entire Sharma family ❤️", tr(Lang.HI, Lang.EN, "समस्त शर्मा परिवार ❤️"))
        assertEquals("સમસ્ત શર્મા પરિવાર ❤️", tr(Lang.HI, Lang.GU, "समस्त शर्मा परिवार ❤️"))
        assertEquals("शाह परिवार", tr(Lang.EN, Lang.HI, "The Shah Family"))
        assertEquals("દેસાઈ પરિવાર", tr(Lang.EN, Lang.GU, "Desai Family"))
        assertEquals("The whole family", tr(Lang.HI, Lang.EN, "समस्त परिवार"))
    }

    @Test fun invocationsAreKeptNotTranslated() {
        assertEquals("॥ શ્રી ગણેશાય નમઃ ॥", tr(Lang.HI, Lang.GU, "॥ श्री गणेशाय नमः ॥"))
        val en = tr(Lang.HI, Lang.EN, "॥ श्री गणेशाय नमः ॥")
        assertTrue(en, en.contains("Shri Ganesh") && en.contains("Namah") && noIndic(en))
    }

    @Test fun timesKeepTheirPartOfTheDay() {
        assertTrue(tr(Lang.HI, Lang.EN, "समय: शाम 6 बजे").contains("6 PM"))
        assertTrue(tr(Lang.EN, Lang.HI, "Dinner at 7:30 PM.").contains("शाम 7:30 बजे"))
        assertTrue(tr(Lang.GU, Lang.EN, "ઉજવણી સાંજે 7 વાગ્યે છે.").contains("7 PM"))
        assertTrue(tr(Lang.EN, Lang.GU, "Puja at 11 AM.").contains("સવારે 11 વાગ્યે"))
    }

    @Test fun aDateTakesTheRightWordForOn() {
        assertTrue(tr(Lang.EN, Lang.HI, "Please come on {date}.").contains("{date} को"))
        assertTrue(tr(Lang.EN, Lang.GU, "Please come on {date}.").contains("{date} ના રોજ"))
    }

    @Test fun shortTitlesWithAFullStopDontEndASentence() {
        asked.clear()
        val en = tr(Lang.GU, Lang.EN, "અમારા સુપુત્ર ચિ. પાર્થના શુભ લગ્ન નિર્ધાર્યા છે.")
        assertTrue(en, en.contains("Chi. Parth"))
        assertTrue(asked.none { it.trim().endsWith("ચિ.") })
    }

    @Test fun readyMadeMessagesUseTheirOwnTranslations() {
        for (set in listOf(Templates.DEFAULTS, Templates.SIMPLE)) {
            for (from in Lang.entries) for (to in Lang.entries) {
                if (from != to) assertEquals("$from → $to", set.getValue(to), tr(from, to, set.getValue(from)))
            }
        }
    }

    @Test fun respectfulVerbsAreMadePlainForTheTranslator() {
        asked.clear()
        tr(Lang.GU, Lang.EN, "આપ સહપરિવાર પધારશો.")
        tr(Lang.HI, Lang.EN, "आप सपरिवार पधारकर आशीर्वाद दें।")
        assertTrue(asked.toString(), asked.none { it.contains("પધાર") || it.contains("સહપરિવાર") || it.contains("पधार") || it.contains("सपरिवार") })
    }

    @Test fun nothingIsLeftInTheOldScript() {
        val gu = tr(Lang.HI, Lang.GU, "प्रिय {name}, आप सादर आमंत्रित हैं।")
        assertFalse(gu, Regex("[\\u0900-\\u0963\\u0966-\\u097F]").containsMatchIn(gu))
        val en = tr(Lang.HI, Lang.EN, "सप्रेम,\nसमस्त जैन परिवार")
        assertTrue(en, noIndic(en))
    }
}
