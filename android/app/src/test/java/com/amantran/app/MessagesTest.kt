package com.amantran.app

import com.amantran.app.data.ProjectJson
import com.amantran.app.logic.Messages
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.SendQueue
import com.amantran.app.logic.Templates
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.MessageOrigin
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.Project
import com.amantran.app.model.SendStatus
import com.amantran.app.model.TextSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
    private val start = Messages.initial()

    @Test fun aNewListHasTheReadyMadeMessageInEveryLanguage() {
        Lang.entries.forEach { l ->
            assertEquals(Templates.DEFAULTS.getValue(l), start.of(l).body)
            assertEquals(MessageOrigin.READY_MADE, start.of(l).origin)
        }
        // Nothing the host wrote yet, so there's nothing to translate from.
        assertTrue(Messages.sources(start, Lang.HI).isEmpty())
        assertFalse(Messages.hasOwn(start))
    }

    @Test fun typingMakesAMessageTheHostsOwn() {
        val m = Messages.edit(start, Lang.EN, "Dear {name}, come!")
        assertEquals(MessageOrigin.EDITED, m.of(Lang.EN).origin)
        assertEquals(MessageOrigin.READY_MADE, m.of(Lang.HI).origin)
        // The same text again changes nothing.
        assertTrue(Messages.edit(m, Lang.EN, "Dear {name}, come!") === m)
        assertEquals(listOf(Lang.EN), Messages.sources(m, Lang.GU))
        assertTrue(Messages.sources(m, Lang.EN).isEmpty())
    }

    @Test fun aTranslationGoesOutOfDateWhenItsSourceChanges() {
        var m = Messages.edit(start, Lang.EN, "Dear {name}, come!")
        m = Messages.withTranslation(m, Lang.HI, Lang.EN, "Dear {name}, come!", "प्रिय {name}, आइए!")
        assertEquals(MessageOrigin.AUTO, m.of(Lang.HI).origin)
        assertFalse(Messages.isStale(m, Lang.HI))
        // A translation is never offered as a source: translations come from what the host wrote.
        assertEquals(listOf(Lang.EN), Messages.sources(m, Lang.GU))

        m = Messages.edit(m, Lang.EN, "Dear {name}, please come!")
        assertTrue(Messages.isStale(m, Lang.HI))
        assertEquals(listOf(Lang.HI), Messages.staleLanguages(m))
        // Kept as it is: it becomes the host's own and is never refreshed.
        val kept = Messages.keep(m, Lang.HI)
        assertEquals(MessageOrigin.EDITED, kept.of(Lang.HI).origin)
        assertFalse(Messages.isStale(kept, Lang.HI))
        assertEquals("प्रिय {name}, आइए!", kept.of(Lang.HI).body)
        // Editing a translation also makes it the host's own.
        val fixed = Messages.edit(m, Lang.HI, "प्रिय {name}, ज़रूर आइए!")
        assertEquals(MessageOrigin.EDITED, fixed.of(Lang.HI).origin)
        assertTrue(Messages.staleLanguages(fixed).isEmpty())
    }

    @Test fun aClearedMessageStaysEmpty() {
        val m = Messages.clear(start, Lang.GU)
        assertEquals("", m.of(Lang.GU).body)
        assertEquals(MessageOrigin.EDITED, m.of(Lang.GU).origin)
        // An empty message isn't offered to translate from.
        assertTrue(Messages.sources(m, Lang.EN).isEmpty())
        assertEquals(MessageOrigin.READY_MADE, Messages.reset(m, Lang.GU).of(Lang.GU).origin)
    }

    @Test fun readyMadeMessagesHaveTheirOwnVersionInEachLanguage() {
        assertEquals(Templates.DEFAULTS.getValue(Lang.GU), Messages.readyMadeIn(Templates.DEFAULTS.getValue(Lang.EN), Lang.GU))
        assertEquals(Templates.SIMPLE.getValue(Lang.HI), Messages.readyMadeIn(Templates.SIMPLE.getValue(Lang.GU), Lang.HI))
        assertNull(Messages.readyMadeIn("Dear {name}", Lang.HI))
    }

    @Test fun findsBrokenTags() {
        assertEquals(listOf("{Name}"), Messages.brokenTags("Dear {Name}, come"))
        assertEquals(listOf("{ name }"), Messages.brokenTags("Dear { name }"))
        assertEquals(listOf("{नाम}"), Messages.brokenTags("प्रिय {नाम}"))
        assertEquals(listOf("{}"), Messages.brokenTags("Dear {}"))
        assertEquals(listOf("{name"), Messages.brokenTags("Dear {name, come"))
        assertEquals(listOf("date}"), Messages.brokenTags("on date} at"))
        assertTrue(Messages.brokenTags("Dear {name}, on {date} at {venue}").isEmpty())
    }

    @Test fun findsTagsMissingInOneLanguage() {
        var m = Messages.edit(start, Lang.EN, "Dear {name}, at {venue} on {date}")
        m = Messages.edit(m, Lang.HI, "प्रिय {name}, {date} को")
        m = Messages.edit(m, Lang.GU, "પ્રિય {Name}, {venu} પર")
        val issues = Messages.tagIssues(m, Lang.entries, known = setOf("venue"))
        val hi = issues.filter { it.lang == Lang.HI }
        assertEquals(listOf(Messages.TagIssue(Lang.HI, Messages.TagProblem.MISSING, "venue", Lang.EN)), hi)
        val gu = issues.filter { it.lang == Lang.GU }.map { it.problem to it.tag }
        assertTrue(gu.contains(Messages.TagProblem.BROKEN to "{Name}"))
        assertTrue(gu.contains(Messages.TagProblem.UNKNOWN to "venu"))
        assertTrue(gu.contains(Messages.TagProblem.MISSING to "date"))
        assertTrue(issues.none { it.lang == Lang.EN && it.problem != Messages.TagProblem.MISSING })
        // Gujarati's misspelled {venu} is reported in Gujarati only, not as missing elsewhere.
        assertTrue(issues.none { it.tag == "venu" && it.problem == Messages.TagProblem.MISSING })
    }

    @Test fun onlyMessagesThatMatterAreChecked() {
        val p = ProjectLogic.newProject()
        val raj = guest("Raj Shah").copy(language = Lang.HI)
        val withGuest = p.copy(guests = listOf(raj))
        // Ready-made English and Gujarati messages nobody gets aren't checked; Hindi is.
        assertEquals(listOf(Lang.HI), ProjectLogic.checkedLanguages(withGuest))
        // A message the host wrote is checked even before anyone gets it.
        val wrote = ProjectLogic.editMessage(withGuest, Lang.GU, "પ્રિય {name}")
        assertEquals(listOf(Lang.HI, Lang.GU), ProjectLogic.checkedLanguages(wrote))
        // A language with guests but no message is reported.
        val cleared = withGuest.copy(message = Messages.clear(withGuest.message, Lang.HI))
        assertEquals(listOf(Lang.HI), ProjectLogic.languagesWithoutMessage(cleared))
        assertTrue(ProjectLogic.languagesWithoutMessage(withGuest).isEmpty())
        assertEquals(mapOf(Lang.EN to 0, Lang.HI to 1, Lang.GU to 0), ProjectLogic.languageCounts(withGuest))
    }

    @Test fun everySaveRoundTripsAndOldSavesMoveOver() {
        var m = Messages.edit(start, Lang.EN, "Dear {name}, come!")
        m = Messages.withTranslation(m, Lang.GU, Lang.EN, "Dear {name}, come!", "પ્રિય {name}, આવજો!")
        m = Messages.clear(m, Lang.HI)
        val p = ProjectLogic.newProject().copy(message = m.copy(language = Lang.GU), guests = listOf(guest("Raj Shah").copy(id = "r", language = Lang.GU)), awaitingConfirm = "r")
        val back = ProjectJson.fromJson(ProjectJson.toJson(p))
        assertEquals(p.message, back.message)
        assertEquals(Lang.GU, back.guests.single().language)
        assertEquals("r", back.awaitingConfirm)
        // The guest waiting for "Did it send?" is forgotten once they're removed.
        assertNull(ProjectJson.fromJson(ProjectJson.toJson(p.copy(guests = emptyList()))).awaitingConfirm)

        // Saved by 0.9: one message with an English original, a Gujarati translation as the
        // translator gave it and a Hindi translation the host changed.
        val old = """
            {"version":3,"step":"SEND","message":{"language":"gu","body":"પ્રિય {name}, આવજો!","edited":true,
              "original":"Dear {name}, come!","originalLanguage":"en",
              "translations":{"gu":"પ્રિય {name}, આવજો!","hi":"प्रिय {name}, ज़रूर आइए!"},
              "generated":{"gu":"પ્રિય {name}, આવજો!","hi":"प्रिय {name}, आइए!"}},
             "guests":[{"id":"a","contactName":"Raj","name":"Raj","phone":"98765 43210","e164":"+919876543210","numberStatus":"VALID","sendStatus":"SENT"}]}
        """.trimIndent()
        val moved = ProjectJson.fromJson(old)
        assertEquals(MessageOrigin.EDITED, moved.message.of(Lang.EN).origin)
        assertEquals("Dear {name}, come!", moved.message.of(Lang.EN).body)
        assertEquals(MessageOrigin.AUTO, moved.message.of(Lang.GU).origin)
        assertFalse(Messages.isStale(moved.message, Lang.GU))
        assertEquals(MessageOrigin.EDITED, moved.message.of(Lang.HI).origin)
        assertEquals("प्रिय {name}, ज़रूर आइए!", moved.message.of(Lang.HI).body)
        // Guests saved before they had languages get the language the message was in.
        assertEquals(Lang.GU, moved.guests.single().language)
        assertEquals(SendStatus.SENT, moved.guests.single().sendStatus)
    }

    @Test fun namesAreWrittenInTheGuestsLanguage() {
        val p = ProjectLogic.newProject().copy(slots = listOf(TextSlot.defaultName()))
        val prem = guest("Prem Kajiwala")
        assertEquals("Prem Kajiwala", ProjectLogic.nameIn(prem, Lang.EN))
        assertEquals("પ્રેમ કાજીવાલા", ProjectLogic.nameIn(prem, Lang.GU))
        // A name saved in Gujarati letters is shifted into Hindi letters, and spelled in English.
        val gu = guest("પ્રેમ").copy(name = "પ્રેમ")
        assertEquals("प्रेम", ProjectLogic.nameIn(gu, Lang.HI))
        assertTrue(ProjectLogic.nameIn(gu, Lang.EN).all { it.code < 0x0900 })
        // The host's spelling wins, on the card and in the message alike.
        val fixed = prem.copy(language = Lang.GU, nativeNames = mapOf(Lang.GU to "પ્રેમ કાજીવાળા"))
        val withFixed = p.copy(guests = listOf(fixed))
        assertEquals("પ્રેમ કાજીવાળા", ProjectLogic.slotText(withFixed, withFixed.slots.single(), fixed, "x"))
        assertTrue(ProjectLogic.messageFor(withFixed, fixed).contains("પ્રેમ કાજીવાળા"))
        // A translator spelling that's the same name is used until the host writes their own.
        val spelled = prem.copy(spelledNames = mapOf(Lang.HI to "प्रेम काजीवाला"))
        assertEquals("प्रेम काजीवाला", ProjectLogic.nameIn(spelled, Lang.HI))
        assertEquals("प्रेम", ProjectLogic.nameIn(spelled.copy(nativeNames = mapOf(Lang.HI to "प्रेम")), Lang.HI))
        // A name already in Gujarati letters is kept as written, whatever the translator said.
        val written = guest("પ્રેમ કાજીવાલા").copy(spelledNames = mapOf(Lang.GU to "પ્રમુખા કેજીવાલા"))
        assertEquals("પ્રેમ કાજીવાલા", ProjectLogic.nameIn(written, Lang.GU))
        // Words the spelling dictionary knows keep its spelling: Bharat is ભરત, not ભારત (India).
        assertEquals("ભરતભાઈ કાજીવાલા", ProjectLogic.mergeSpelling("Bharatbhai Kajiwala", "ભારતભાઈ કાજીવાલા", Lang.GU))
        assertEquals("आकाश वर्मा", ProjectLogic.mergeSpelling("Aakash Verma", "आकाश वर्मा", Lang.HI))
    }

    private fun guest(name: String, id: String = name) = Guest(
        id = id,
        source = GuestSource.MANUAL,
        contactName = name,
        name = name,
        phone = "98765 43210",
        e164 = "+91987654321${id.length % 10}",
        numberStatus = NumberStatus.VALID,
        onWhatsApp = true,
    )
}

class SendQueueTest {
    private fun g(id: String, status: SendStatus = SendStatus.PENDING, phone: Int = id.hashCode()) = Guest(
        id = id,
        source = GuestSource.MANUAL,
        contactName = id,
        name = id,
        phone = "98765 ${(10000 + Math.floorMod(phone, 89999))}",
        e164 = "+9198765${(10000 + Math.floorMod(phone, 89999))}",
        numberStatus = NumberStatus.VALID,
        onWhatsApp = true,
        sendStatus = status,
    )

    private fun project(vararg guests: Guest) = ProjectLogic.newProject().copy(guests = guests.toList())

    @Test fun sentGuestsLeaveTheListButSkippedOnesStay() {
        val p = project(g("A", SendStatus.SENT), g("B"), g("C", SendStatus.SKIPPED), g("D"))
        assertEquals(listOf("B", "C", "D"), SendQueue.open(p, null).map { it.id })
        // Next and Previous move only between guests not sent yet.
        assertEquals("C", SendQueue.neighbour(p, "B", 1)?.id)
        assertEquals("D", SendQueue.neighbour(p, "C", 1)?.id)
        assertNull(SendQueue.neighbour(p, "B", -1))
        assertNull(SendQueue.neighbour(p, "D", 1))
        assertEquals(3, SendQueue.remaining(p))
        assertEquals(4, SendQueue.total(p))
        assertEquals("B", SendQueue.nextToSend(p)?.id)
    }

    @Test fun theGuestJustSentStillKnowsWhereItIs() {
        // B was just sent from the panel: B's neighbours are still found.
        val p = project(g("A"), g("B", SendStatus.SENT), g("C"))
        assertEquals("C", SendQueue.neighbour(p, "B", 1)?.id)
        assertEquals("A", SendQueue.neighbour(p, "B", -1)?.id)
        assertEquals("C", SendQueue.nextWaiting(p, "B")?.id)
        // After the last one in the list, it goes back to the first one still waiting.
        assertEquals("A", SendQueue.nextWaiting(p.copy(guests = listOf(g("A"), g("C", SendStatus.SENT))), "C")?.id)
    }

    @Test fun guestsWhoCantBeSentToDontCount() {
        val noNumber = g("X").copy(phone = "12", e164 = null, numberStatus = NumberStatus.INVALID)
        val p = project(g("A", SendStatus.SENT), noNumber)
        assertEquals(1, SendQueue.total(p))
        assertEquals(0, SendQueue.remaining(p))
        assertTrue(SendQueue.allSent(p))
        assertNull(SendQueue.nextToSend(p))
        assertFalse(SendQueue.allSent(project(g("A", SendStatus.SENT), g("B", SendStatus.SKIPPED))))
        assertFalse(SendQueue.allSent(project()))
    }

    @Test fun sentStatusIsSaved() {
        val p = project(g("A", SendStatus.SENT).copy(sentAt = 1234L), g("B", SendStatus.SKIPPED), g("C"))
        val back: Project = ProjectJson.fromJson(ProjectJson.toJson(p))
        assertEquals(listOf(SendStatus.SENT, SendStatus.SKIPPED, SendStatus.PENDING), back.guests.map { it.sendStatus })
        assertEquals(1234L, back.guests.first().sentAt)
    }
}
