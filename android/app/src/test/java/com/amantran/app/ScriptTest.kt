package com.amantran.app

import com.amantran.app.logic.InvitationPhrases
import com.amantran.app.logic.Translit
import com.amantran.app.model.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptTest {
    @Test fun hindiAndGujaratiNamesInEnglishLetters() {
        mapOf(
            "शर्मा" to "Sharma", "पार्थ" to "Parth", "જૈન" to "Jain", "मेहता" to "Mehta", "देसाई" to "Desai",
            "गुप्ता" to "Gupta", "कमल" to "Kamal", "नयन" to "Nayan", "राकेश" to "Rakesh", "श्री" to "Shri",
            "नमः" to "Namah", "રીટા" to "Rita", "जोशी" to "Joshi",
        ).forEach { (from, to) -> assertEquals(from, to, Translit.toLatin(from)) }
    }

    @Test fun hindiAndGujaratiLettersSwap() {
        assertEquals("શ્રી ગણેશાય નમઃ", Translit.shift("श्री गणेशाय नमः", Lang.GU))
        assertEquals("श्री गणेशाय नमः", Translit.shift("શ્રી ગણેશાય નમઃ", Lang.HI))
        assertEquals("આવો.", Translit.shift("आवो।", Lang.GU))
        assertEquals("॥ શ્રી ॥", Translit.shift("॥ श्री ॥", Lang.GU))
    }

    @Test fun timesAreFoundInAllThreeLanguages() {
        fun one(s: String) = InvitationPhrases.times(s).single()
        assertEquals("शाम 7:30 बजे", one("Dinner at 7:30 PM.").write(Lang.HI))
        assertEquals("6 PM", one("शाम 6 बजे").write(Lang.EN))
        assertEquals("9:30 AM", one("⏰ સવારે 9:30").write(Lang.EN))
        assertEquals("12 PM", one("બપોરે 12 વાગ્યે").write(Lang.EN))
        assertEquals("સવારે 11 વાગ્યે", one("at 11 am").write(Lang.GU))
        assertEquals("रात 9 बजे", one("9 p.m.").write(Lang.HI))
    }

    @Test fun hinglishIsRecognised() {
        assertTrue(InvitationPhrases.isHinglish("Dear {name} ji, aap sabko hamari beti ki shaadi mein zaroor aana hai on {date}."))
        assertFalse(InvitationPhrases.isHinglish("Dear {name} ji, please join us on {date}. Bring the kids!"))
    }

    @Test fun familySignOffs() {
        assertEquals("The Shah Family", InvitationPhrases.family("Shah Family", Lang.EN))
        assertEquals("The entire Jain family", InvitationPhrases.family("समस्त जैन परिवार", Lang.EN))
        assertEquals(null, InvitationPhrases.family("Our family", Lang.HI))
        assertEquals(null, InvitationPhrases.family("We invite your family", Lang.HI))
    }

    @Test fun theTranslatorsSpellingOfANameIsUsedOnlyWhenItIsTheSameName() {
        assertTrue(com.amantran.app.logic.ProjectLogic.goodSpelling("Kunvar", "कुंवर", Lang.HI))
        // A translation, not the name.
        assertFalse(com.amantran.app.logic.ProjectLogic.goodSpelling("Komal", "नरम", Lang.HI))
        // Left as it was.
        assertFalse(com.amantran.app.logic.ProjectLogic.goodSpelling("Zeel", "Zeel", Lang.HI))
        // Names in the dictionary keep its spelling.
        assertFalse(com.amantran.app.logic.ProjectLogic.goodSpelling("Harsh", "सख्त", Lang.HI))
    }
}
