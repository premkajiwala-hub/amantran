package com.amantran.app

import com.amantran.app.data.ProjectJson
import com.amantran.app.logic.MessageVersions
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.model.Lang
import com.amantran.app.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageVersionsTest {
    private val oldEnglish = "Dear {name}, please join us for our daughter's wedding on {date}."
    private val oldHindi = "प्रिय {name}, कृपया {date} पर हमारी बेटी की शादी के लिए हमसे जुड़ें।"
    private val oldGujarati = "પ્રિય {name}, કૃપા કરીને {date} ના રોજ અમારી પુત્રીના લગ્ન માટે અમારી સાથે જોડાઓ."
    private val newHindi = "नमस्ते {name}, रविवार शाम गृह प्रवेश पूजा रखी गई है।"

    /** An English message translated to Hindi and Gujarati, with the Hindi showing. */
    private fun showingHindi(): Project {
        val p = ProjectLogic.editMessage(ProjectLogic.newProject(), oldEnglish)
        return p.copy(
            message = p.message.copy(
                language = Lang.HI, body = oldHindi,
                translations = mapOf(Lang.HI to oldHindi, Lang.GU to oldGujarati),
                generated = mapOf(Lang.HI to oldHindi, Lang.GU to oldGujarati),
            ),
        )
    }

    private fun write(p: Project, text: String) = ProjectLogic.editMessage(p, text)

    @Test fun aNewMessagePastedOverATranslationIsNew() {
        val p = write(showingHindi(), newHindi)
        assertEquals(MessageVersions.Change.NEW_MESSAGE, MessageVersions.change(p.message))
        val m = MessageVersions.asNewMessage(p.message)
        assertEquals(newHindi, m.original)
        assertNull(MessageVersions.stored(m, Lang.EN))
        assertNull(MessageVersions.stored(m, Lang.GU))
    }

    @Test fun aNewMessageUnderTheSameGreetingIsNeverShownAsTheOldOne() {
        // Everything after "प्रिय {name}," is deleted and rewritten, letter by letter.
        var p = showingHindi()
        val greeting = "प्रिय {name}, "
        for (n in oldHindi.length downTo greeting.length) p = write(p, oldHindi.take(n))
        val text = greeting + "रविवार शाम गृह प्रवेश पूजा रखी गई है, आप ज़रूर आइए।"
        for (n in greeting.length..text.length) p = write(p, text.take(n))
        assertEquals(MessageVersions.Change.NEW_MESSAGE, MessageVersions.change(p.message))
    }

    @Test fun aNewMessageInAnotherLanguageIsNew() {
        val english = "Hello {name}, our shop opens on Sunday evening."
        val p = write(showingHindi(), english)
        assertEquals(english, p.message.original)
        assertEquals(Lang.EN, p.message.language)
        assertNull(ProjectLogic.storedVersion(p, Lang.GU))
    }

    @Test fun correctingATranslationKeepsTheOriginal() {
        val fixed = oldHindi.replace("पर हमारी", "को हमारी").replace("हमसे जुड़ें", "पधारें")
        val p = write(showingHindi(), fixed)
        assertEquals(MessageVersions.Change.CORRECTION, MessageVersions.change(p.message))
        assertEquals(oldEnglish, ProjectLogic.storedVersion(p, Lang.EN)!!.message.body)
        assertEquals(oldGujarati, ProjectLogic.storedVersion(p, Lang.GU)!!.message.body)
        assertEquals(fixed, ProjectLogic.storedVersion(p, Lang.HI)!!.message.body)
        // Adding a link or deleting a sentence isn't a new message either.
        val link = write(showingHindi(), "$oldHindi https://maps.google.com/some-very-long-place-name-in-english")
        assertEquals(Lang.HI, link.message.language)
        assertEquals(oldEnglish, link.message.original)
    }

    @Test fun aHalfRewrittenTranslationIsAskedAbout() {
        val half = "प्रिय {name}, कृपया {date} पर हमारी दुकान के उद्घाटन के लिए परिवार सहित आइए।"
        val p = write(showingHindi(), half)
        assertEquals(MessageVersions.Change.UNCLEAR, MessageVersions.change(p.message))
        val kept = MessageVersions.asCorrection(p.message)
        assertEquals(oldEnglish, kept.original)
        assertEquals(MessageVersions.Change.NONE, MessageVersions.change(kept))
    }

    @Test fun anEmptiedTranslationStillGoesBackToTheOriginal() {
        val p = write(showingHindi(), "")
        assertEquals(oldEnglish, ProjectLogic.storedVersion(p, Lang.EN)!!.message.body)
        // Hindi itself has to be translated again.
        assertNull(ProjectLogic.storedVersion(p, Lang.HI))
    }

    @Test fun editingTheOriginalDropsItsTranslations() {
        val p = write(ProjectLogic.storedVersion(showingHindi(), Lang.EN)!!, "$oldEnglish Thank you.")
        assertNull(ProjectLogic.storedVersion(p, Lang.HI))
        assertNull(ProjectLogic.storedVersion(p, Lang.GU))
    }

    @Test fun listsSavedByVersion080AreAskedAboutOnce() {
        val p = showingHindi().let { it.copy(message = it.message.copy(generated = emptyMap())) }
        assertEquals(MessageVersions.Change.UNCLEAR, MessageVersions.change(p.message))
        val saved = ProjectJson.fromJson(ProjectJson.toJson(showingHindi()))
        assertEquals(showingHindi().message, saved.message)
    }

    @Test fun aNewMessageTypedOverATranslationReplacesTheOldOne() {
        // The host empties the box and writes something new, still in Hindi.
        var p = ProjectLogic.editMessage(showingHindi(), "")
        for (n in 1..newHindi.length) p = ProjectLogic.editMessage(p, newHindi.take(n))
        assertEquals(newHindi, p.message.original)
        assertEquals(Lang.HI, p.message.originalLanguage)
        // No other language may still show the old message.
        assertNull(ProjectLogic.storedVersion(p, Lang.EN))
        assertNull(ProjectLogic.storedVersion(p, Lang.GU))
        assertEquals(newHindi, ProjectLogic.storedVersion(p, Lang.HI)!!.message.body)
    }

    @Test fun tappingALanguageNeedsNoQuestion() {
        val hiReady = com.amantran.app.model.MessageSettings(Lang.HI, com.amantran.app.logic.Templates.DEFAULTS.getValue(Lang.HI))
        // A ready-made message becomes that language's ready-made one, with no translating.
        assertEquals(com.amantran.app.logic.Templates.DEFAULTS.getValue(Lang.EN),
            (MessageVersions.switchTo(hiReady, Lang.EN) as MessageVersions.Switch.Show).message.body)
        val simple = com.amantran.app.model.MessageSettings(Lang.GU, com.amantran.app.logic.Templates.SIMPLE.getValue(Lang.GU), edited = true)
        assertEquals(com.amantran.app.logic.Templates.SIMPLE.getValue(Lang.HI),
            (MessageVersions.switchTo(simple, Lang.HI) as MessageVersions.Switch.Show).message.body)
        // An empty box just changes language.
        val empty = MessageVersions.switchTo(MessageVersions.own("", Lang.HI), Lang.GU) as MessageVersions.Switch.Show
        assertEquals("" to Lang.GU, empty.message.body to empty.message.language)
        // The host's own message is translated, or shown as stored.
        val own = ProjectLogic.editMessage(ProjectLogic.newProject(), oldEnglish).message
        assertEquals(MessageVersions.Switch.Translate, MessageVersions.switchTo(own, Lang.HI))
        assertEquals(oldEnglish, (MessageVersions.switchTo(showingHindi().message, Lang.EN) as MessageVersions.Switch.Show).message.body)
    }

    @Test fun clearingAlsoForgetsTheOriginal() {
        // What Clear leaves: an empty message that is its own original, in the same language.
        val cleared = MessageVersions.own("", showingHindi().message.language)
        val switched = MessageVersions.switchTo(cleared, Lang.EN) as MessageVersions.Switch.Show
        assertEquals("", switched.message.body)
        // Writing after clearing makes a new original; nothing of the old message comes back.
        val written = MessageVersions.edit(switched.message, newHindi)
        assertEquals(newHindi, written.original)
        assertNull(MessageVersions.stored(written, Lang.GU))
    }
}
