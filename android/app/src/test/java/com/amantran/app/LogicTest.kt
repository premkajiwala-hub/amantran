package com.amantran.app

import com.amantran.app.data.CardReading
import com.amantran.app.data.Blank
import com.amantran.app.data.ProjectJson
import com.amantran.app.data.ServerApi
import com.amantran.app.logic.Fit
import com.amantran.app.logic.Import
import com.amantran.app.logic.NameChips
import com.amantran.app.logic.Names
import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.Templates
import com.amantran.app.logic.Translit
import com.amantran.app.logic.WaFormat
import com.amantran.app.logic.MessageTranslate
import com.amantran.app.model.CardInfo
import com.amantran.app.model.EventFunction
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.NameFlag
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.SlotKind
import com.amantran.app.model.SlotTweak
import com.amantran.app.model.Step
import com.amantran.app.model.TextSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneTest {
    @Test fun indianMobileWithoutCodeGetsPlus91() {
        val c = Phone.check("98765 43210")
        assertEquals(NumberStatus.ASSUMED_CC, c.status)
        assertEquals("+919876543210", c.e164)
    }

    @Test fun trunkZeroAndCountryCodeForms() {
        assertEquals("+919876543210", Phone.check("098765-43210").e164)
        assertEquals(NumberStatus.VALID, Phone.check("919876543210").status)
        assertEquals(NumberStatus.VALID, Phone.check("+91 98765 43210").status)
        assertEquals("+919876543210", Phone.check("0091 98765 43210").e164)
    }

    @Test fun foreignAndLandlineNumbers() {
        assertEquals(NumberStatus.VALID, Phone.check("+971 50 123 4567").status)
        assertEquals(NumberStatus.US, Phone.check("+1 650 253 0000").status)
        assertEquals(NumberStatus.LANDLINE, Phone.check("0261 222 3344").status)
    }

    @Test fun unusableNumbers() {
        assertEquals(NumberStatus.INVALID, Phone.check("").status)
        assertEquals(NumberStatus.INVALID, Phone.check("abc").status)
        assertEquals(NumberStatus.NEEDS_CC, Phone.check("44 20 7946 0958 1").status)
        assertNull(Phone.check("12345").e164)
    }
}

class NamesTest {
    private fun line(raw: String) = Names.formalLine(Names.parse(raw))

    @Test fun removesQualifiersAndMiddleName() {
        assertEquals("Rajesh Patel", line("Rajesh Kumar Patel"))
        val p = Names.parse("Raj Shah (Office)")
        assertEquals("Raj Shah", Names.formalLine(p))
        assertTrue(NameFlag.QUALIFIER in p.flags)
        assertEquals("Amit Mehta", line("amit mehta college"))
    }

    @Test fun keepsTitlesHonorificsAndFamily() {
        assertEquals("Shri Rameshbhai Patel & Family", line("shri ramesh bhai patel and family"))
        assertEquals("Dr. Neha Shah", line("Dr.Neha Shah"))
        val p = Names.parse("Rajeshbhai Patel")
        assertEquals("Rajesh", p.firstName)
        assertEquals("bhai", p.honorific)
    }

    @Test fun benAsFirstName() {
        assertEquals("Ben Shah", line("Ben Shah"))
    }

    @Test fun flagsOddNames() {
        assertTrue(NameFlag.RELATIONSHIP in Names.parse("Masi").flags)
        assertTrue(NameFlag.BUSINESS in Names.parse("Ramesh Plumber").flags)
        assertTrue(NameFlag.EMOJI_DIGITS in Names.parse("Priya 😊 2").flags)
        assertTrue(NameFlag.SINGLE_WORD in Names.parse("Priya").flags)
        assertTrue(NameFlag.NATIVE_SCRIPT in Names.parse("રમેશ પટેલ").flags)
        assertTrue(NameFlag.EMPTY in Names.parse("   ").flags)
        val initials = Names.parse("RK")
        assertTrue(NameFlag.INITIALS in initials.flags)
        assertEquals("RK", initials.firstName)
    }

    @Test fun titleCaseOnlyWhenAllOneCase() {
        assertEquals("Rajesh Patel", line("RAJESH PATEL"))
        assertEquals("McDonald Shah", line("McDonald Shah"))
    }
}

class NameChipsTest {
    @Test fun titles() {
        assertEquals("Shri Rajesh Patel", NameChips.toggleTitle("Rajesh Patel", "Shri"))
        assertEquals("Rajesh Patel", NameChips.toggleTitle("Shri Rajesh Patel", "Shri"))
        assertEquals("Smt. Neha Shah", NameChips.toggleTitle("Shri Neha Shah", "Smt."))
    }

    @Test fun honorifics() {
        assertEquals("Shri Rajeshbhai Patel", NameChips.toggleHonorific("Shri Rajesh Patel", "bhai"))
        assertEquals("Shri Rajesh Patel", NameChips.toggleHonorific("Shri Rajeshbhai Patel", "bhai"))
        assertEquals("Nehaben Shah", NameChips.toggleHonorific("Nehabhai Shah", "ben"))
    }

    @Test fun family() {
        assertEquals("Rajesh Patel & Family", NameChips.toggleFamily("Rajesh Patel"))
        assertEquals("Rajesh Patel", NameChips.toggleFamily("Rajesh Patel and family"))
    }
}

class TemplatesTest {
    @Test fun fillsAndDropsEmptyLines() {
        val out = Templates.render("Dear {name},\n\n\n\nSee you {date}.\n— {host}", mapOf("name" to "Raj", "date" to "soon", "host" to ""))
        assertEquals("Dear Raj,\n\nSee you soon.", out)
    }

    @Test fun listsTagsAndMakesKeys() {
        assertEquals(listOf("name", "dress_code"), Templates.tagsIn("Dear {name}, wear {dress_code}. {name}"))
        assertEquals("dress_code", Templates.keyFor("Dress code!"))
        assertEquals("Dear Raj, wear Traditional.", Templates.render("Dear {name}, wear {dress_code}.", mapOf("name" to "Raj", "dress_code" to "Traditional")))
    }

    @Test fun defaultsUseKnownTagsOnly() {
        (Templates.DEFAULTS.values + Templates.SIMPLE.values).forEach { t ->
            assertTrue(Templates.tagsIn(t).all { Templates.placeholder(it) != null })
        }
    }
}

class FitTest {
    // Every character is half as wide as the text size.
    private val measure: (String, Float) -> Float = { text, size -> text.length * size * 0.5f }

    @Test fun shortNameKeepsChosenSize() {
        val r = Fit.fit("Raj Shah", 400f, 40f, 2, measure)
        assertEquals(listOf("Raj Shah"), r.lines)
        assertEquals(40f, r.size, 0.01f)
        assertFalse(r.overflow)
    }

    @Test fun longerNameShrinksToWidth() {
        val r = Fit.fit("Shri Rajeshbhai Patel", 400f, 40f, 2, measure)
        assertEquals(1, r.lines.size)
        assertTrue(measure(r.lines[0], r.size) <= 400f)
        assertTrue(r.size < 40f)
    }

    @Test fun veryLongNameWrapsOntoTwoLines() {
        val r = Fit.fit("Shri Rameshbhai Jayantilal Patel & Family", 300f, 40f, 2, measure)
        assertEquals(2, r.lines.size)
        r.lines.forEach { assertTrue(measure(it, r.size) <= 300f) }
    }

    @Test fun oneLineSlotsNeverWrap() {
        val r = Fit.fit("Shri Rameshbhai Jayantilal Patel & Family", 300f, 40f, 1, measure)
        assertEquals(1, r.lines.size)
        assertTrue(measure(r.lines[0], r.size) <= 300f)
    }
}

class ProjectLogicTest {
    private val project = ProjectLogic.newProject().copy(
        tagValues = mapOf("couple" to "Rita & Parth", "host" to "Shah family", "date" to "2026-12-21", "venue" to "Shubh Banquet, Surat"),
    )

    @Test fun makeGuestCleansNameAndNumber() {
        val g = ProjectLogic.makeGuest("Rajesh Kumar Patel College", "98765 43210", true, GuestSource.CONTACTS, project)
        assertEquals("Rajesh Patel", g.name)
        assertEquals("+919876543210", g.e164)
        assertFalse(g.reviewed)
    }

    @Test fun issuesForDuplicatesAndBadNumbers() {
        val a = ProjectLogic.makeGuest("Raj Shah", "9876543210", true, GuestSource.MANUAL, project)
        val b = ProjectLogic.makeGuest("Raj Shah", "9876543211", true, GuestSource.MANUAL, project)
        val c = ProjectLogic.makeGuest("Priya Shah", "9876543210", null, GuestSource.MANUAL, project)
        val d = ProjectLogic.makeGuest("Nobody", "123", false, GuestSource.MANUAL, project)
        val all = listOf(a, b, c, d)
        assertTrue(ProjectLogic.ISSUE_SAME_NAME in ProjectLogic.guestIssues(a, all))
        assertTrue(ProjectLogic.ISSUE_SAME_NUMBER in ProjectLogic.guestIssues(c, all))
        val dIssues = ProjectLogic.guestIssues(d, all)
        assertTrue(ProjectLogic.ISSUE_NUMBER in dIssues)
        assertTrue(ProjectLogic.ISSUE_NOT_ON_WHATSAPP in dIssues)
    }

    @Test fun messageFillsNameDateAndOwnTags() {
        val g = ProjectLogic.makeGuest("Raj Shah", "9876543210", true, GuestSource.MANUAL, project)
        val vars = ProjectLogic.messageVars(project, g)
        assertEquals("Raj Shah", vars["name"])
        assertEquals("Rita & Parth", vars["couple"])
        assertEquals("21 December 2026", vars["date"])
        assertEquals("Shubh Banquet, Surat", vars["venue"])
        assertEquals("Shah family", vars["host"])
        // A tag used twice is filled both times; a tag without a value is listed as missing.
        assertEquals("Raj Shah and Raj Shah", Templates.render("{name} and {name}", vars))
        assertEquals(listOf("dress_code"), ProjectLogic.tagsMissingValues(project, "Dear {name}, {date}, {dress_code}"))
    }

    @Test fun editsForOneGuestLeaveTheTemplateAlone() {
        val g = ProjectLogic.makeGuest("Raj Shah", "9876543210", true, GuestSource.MANUAL, project)
        val edited = g.copy(messageOverride = "Hi Raj!", cardOverrides = mapOf("name" to "Rajubhai"))
        assertEquals("Hi Raj!", ProjectLogic.messageFor(project, edited))
        assertTrue(ProjectLogic.templateMessageFor(project, edited).startsWith("Dear Raj Shah,"))
        val name = TextSlot.defaultName()
        assertEquals("Rajubhai", ProjectLogic.slotText(project, name, edited, "x"))
        assertEquals("Raj Shah", ProjectLogic.templateSlotText(project, name, edited))
        assertTrue(edited.editedForThisGuest)

        // Moving the name on one guest's card leaves the template where it was.
        val withName = project.copy(slots = listOf(name))
        val moved = g.copy(slotTweaks = mapOf("name" to SlotTweak(0.4f, 0.6f, 0.5f, 0.03f)))
        assertTrue(moved.editedForThisGuest)
        assertEquals(0.6f, ProjectLogic.slotsFor(withName, moved).single().y, 0.0001f)
        assertEquals(name.y, ProjectLogic.slotsFor(withName, g).single().y, 0.0001f)
        assertEquals(name.y, withName.slots.single().y, 0.0001f)

        // Text added to one guest's card is drawn on theirs only.
        val own = TextSlot("own-1", SlotKind.EXTRA, "Text 1", 0.5f, 0.7f, 0.6f, 0.03f, 0, defaultValue = "With love")
        val withText = g.copy(extraSlots = listOf(own))
        assertTrue(withText.editedForThisGuest)
        assertEquals(listOf("name", "own-1"), ProjectLogic.slotsFor(withName, withText).map { it.id })
        assertEquals("With love", ProjectLogic.slotText(withName, own, withText, "x"))
        assertEquals(listOf("name"), ProjectLogic.slotsFor(withName, g).map { it.id })
    }

    @Test fun findsTagsWithoutValues() {
        val p = ProjectLogic.newProject()
        val missing = ProjectLogic.tagsMissingValues(p, "Dear {name}, {couple} on {date}. {dress}")
        assertEquals(listOf("couple", "date", "dress"), missing)
        val filled = p.copy(tagValues = mapOf("couple" to "R & P", "date" to "21 Dec", "dress" to "Red"))
        assertTrue(ProjectLogic.tagsMissingValues(filled, "Dear {name}, {couple} on {date}. {dress}").isEmpty())
    }
}

class ImportTest {
    @Test fun pastedListInEitherOrder() {
        val rows = Import.pastedList("Raj Shah, 98765 43210\n+91 91234 56789 - Priya Mehta\nNo number")
        assertEquals("Raj Shah", rows[0].name)
        assertEquals("98765 43210", rows[0].phone)
        assertEquals("Priya Mehta", rows[1].name)
        assertEquals("+91 91234 56789", rows[1].phone)
        assertEquals("", rows[2].phone)
    }

    @Test fun vcardPrefersMobile() {
        val vcf = "BEGIN:VCARD\nVERSION:2.1\nN:Shah;Raj;;;\nTEL;HOME:0261 222 3344\nTEL;CELL:98765 43210\nEND:VCARD\n" +
            "BEGIN:VCARD\nFN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=E0=AA=B0=E0=AA=AE=E0=AB=87=E0=AA=B6\nTEL:9123456789\nEND:VCARD"
        val rows = Import.vcard(vcf)
        assertEquals(2, rows.size)
        assertEquals("Raj Shah", rows[0].name)
        assertEquals("98765 43210", rows[0].phone)
        assertEquals("રમેશ", rows[1].name)
    }

    @Test fun csvWithHeaders() {
        val csv = "First Name,Last Name,Phone 1 - Value\nRaj,Shah,98765 43210 ::: 91234 56789\n\"Mehta, Priya\",,9123456789"
        val rows = Import.csv(csv)
        assertEquals("Raj Shah", rows[0].name)
        assertEquals("98765 43210", rows[0].phone)
        assertEquals("Mehta, Priya", rows[1].name)
    }
}

class StorageTest {
    @Test fun projectSurvivesRoundTrip() {
        val base = ProjectLogic.newProject()
        val g = ProjectLogic.makeGuest("Raj Shah", "9876543210", null, GuestSource.CONTACTS, base)
        val p = base.copy(
            card = CardInfo(1500, 2100, "card.jpg", 3),
            namePlaced = true,
            slots = listOf(TextSlot.defaultName(), TextSlot("extra-1", SlotKind.EXTRA, "Note", 0.5f, 0.4f, 0.3f, 0.03f, 0xFF000000.toInt(), defaultValue = "Family")),
            tagValues = mapOf("couple" to "Rita & Parth", "dress_code" to "Red"),
            guests = listOf(
                g.copy(cardOverrides = mapOf("extra-1" to "3"), messageOverride = "*Hi*", slotTweaks = mapOf("name" to SlotTweak(0.4f, 0.6f, 0.5f, 0.03f)),
                    extraSlots = listOf(TextSlot("own-1", SlotKind.EXTRA, "Text 1", 0.5f, 0.7f, 0.6f, 0.03f, 0, defaultValue = "With love"))),
                g.copy(id = "2"),
            ),
        )
        val back = ProjectJson.fromJson(ProjectJson.toJson(p))
        assertEquals(p, back)
    }

    @Test fun upgradesProjectsFromVersion2() {
        val v2 = """{"version":2,"step":"SEND","coupleNames":"x","coupleNamesEnglish":"Rita & Parth","hostLine":"Shah family",
            "functions":[{"id":"w","name":"Wedding"}],"slots":[{"id":"e","kind":"EXTRA","defaultValue":"Family"}],
            "guests":[{"id":"a","name":"Raj","functionIds":["w"],"extras":{"e":"Family"}},{"id":"b","name":"Neha","functionIds":[],"extras":{"e":"2"}}],
            "message":{"language":"en","body":"Dear {name}"}}"""
        val p = ProjectJson.fromJson(v2)
        assertEquals("Rita & Parth", p.tagValues["couple"])
        assertEquals("Shah family", p.tagValues["host"])
        assertTrue(p.guests[0].cardOverrides.isEmpty())
        assertEquals(mapOf("e" to "2"), p.guests[1].cardOverrides)
    }

    @Test fun oldFunctionsAndGroupsBecomeTagValues() {
        val old = """{"version":4,"step":"FUNCTIONS",
            "functions":[{"id":"r","name":"Reception","date":"2026-12-22"},{"id":"w","name":"Wedding","date":"2026-12-21","venue":"Shubh Banquet","address":"Surat"}],
            "groups":[{"id":"g","name":"Friends","persons":"2","functionIds":["w"]}],
            "slots":[{"id":"name","kind":"NAME"},{"id":"p","kind":"PERSONS","defaultValue":"Family"}],
            "guests":[{"id":"a","name":"Raj","groupId":"g","functionIds":["w"],"persons":"4"}],
            "message":{"language":"en","body":"Dear {name}"}}"""
        val p = ProjectJson.fromJson(old)
        assertEquals(Step.MESSAGE, p.step)
        assertEquals("2026-12-21", p.tagValues["date"])
        assertEquals("Shubh Banquet, Surat", p.tagValues["venue"])
        assertEquals(listOf(SlotKind.NAME), p.slots.map { it.kind })
        assertEquals("Raj", p.guests.single().name)
    }
}

class ReadingTest {
    @Test fun aiBlanksBecomeSlotsAsFractions() {
        val p = ProjectLogic.newProject().copy(card = CardInfo(1000, 2000, "c.jpg", 1))
        val reading = CardReading(
            isInvitation = true, language = Lang.GU, coupleNames = "રીટા & પાર્થ", coupleNamesEnglish = "Rita & Parth", hostLine = "",
            functions = listOf(EventFunction(name = "લગ્ન", date = "2026-12-21")),
            blanks = listOf(
                Blank("name", "Guest name", 100f, 400f, 800f, 100f, ServerApi.parseColor("#7a1626")),
                Blank("guest_count", "Persons", 400f, 600f, 200f, 50f, null),
            ),
            nameBlankFound = true, sentWidth = 1000, sentHeight = 2000,
        )
        val out = ServerApi.applyReading(p, reading)
        val name = out.nameSlot!!
        assertEquals(0.5f, name.x, 0.001f)
        assertEquals(0.225f, name.y, 0.001f)
        assertEquals(0.8f, name.width, 0.001f)
        assertEquals(0.08f, name.size, 0.001f)
        // "Number of persons" blanks stay as printed; only the name is written per guest.
        assertTrue(out.extraSlots.isEmpty())
        assertEquals("2026-12-21", out.tagValues["date"])
        assertEquals(Lang.GU, out.message.language)
        assertEquals("રીટા & પાર્થ", out.tagValues["couple"])
    }
}

class WaFormatTest {
    @Test fun findsWhatsAppStyles() {
        val text = "Dear *Raj*, see _you_ ~soon~."
        val runs = WaFormat.runs(text)
        assertEquals(listOf(WaFormat.Style.BOLD, WaFormat.Style.ITALIC, WaFormat.Style.STRIKE), runs.map { it.style })
        assertEquals("Raj", text.substring(runs[0].start, runs[0].end))
        assertEquals("Dear Raj, see you soon.", WaFormat.plain(text))
        assertTrue(WaFormat.runs("2*3*4 and a * b *").isEmpty())
    }

    @Test fun toggleWrapsOnlyTheSelectionWithoutEdgeSpaces() {
        val e = WaFormat.toggle("Dear Raj Shah,", 4, 9, WaFormat.Style.BOLD)!!
        assertEquals("Dear *Raj* Shah,", e.text)
        val back = WaFormat.toggle(e.text, e.selStart, e.selEnd, WaFormat.Style.BOLD)!!
        assertEquals("Dear Raj Shah,", back.text)
        assertNull(WaFormat.toggle("Dear", 2, 2, WaFormat.Style.ITALIC))
    }

    @Test fun eachLineIsMarkedOnItsOwn() {
        assertEquals("_one_\n_two_", WaFormat.toggle("one\ntwo", 0, 7, WaFormat.Style.ITALIC)!!.text)
    }
}

class MessageLanguageTest {
    @Test fun namesFollowTheMessageLanguage() {
        val p = ProjectLogic.newProject()
        val g = ProjectLogic.makeGuest("Bharat Bhai Kajiwala", "9876543210", true, GuestSource.MANUAL, p)
        val gu = p.copy(message = p.message.copy(language = Lang.GU), guests = listOf(g))
        // Without a typed spelling, the name is spelled by sound in the message's letters.
        assertEquals("ભરતભાઈ કાજીવાલા", ProjectLogic.messageVars(gu, g)["name"])
        val written = g.copy(nativeNames = mapOf(Lang.GU to "ભરતભાઈ કાજીવાળા"))
        val gu2 = gu.copy(guests = listOf(written))
        assertEquals("ભરતભાઈ કાજીવાળા", ProjectLogic.messageVars(gu2, written)["name"])
        assertEquals("Bharatbhai Kajiwala", ProjectLogic.messageVars(p.copy(guests = listOf(written)), written)["name"])
        assertEquals(Lang.GU, MessageTranslate.scriptOf("પ્રિય {name}"))
        assertEquals(Lang.HI, MessageTranslate.scriptOf("प्रिय"))
        val back = ProjectJson.fromJson(ProjectJson.toJson(gu2))
        assertEquals(written.nativeNames, back.guests.single().nativeNames)
    }

    @Test
    fun namesAreSpelledBySoundNotTranslated() {
        assertEquals("दाद", Translit.toScript("Dad", Lang.HI))
        assertEquals("राज शाह", Translit.toScript("Raj Shah", Lang.HI))
        assertEquals("પ્રેમ કાજીવાલા", Translit.toScript("Prem Kajiwala", Lang.GU))
        assertEquals("नेहा", Translit.toScript("Neha", Lang.HI))
        assertEquals("संजय", Translit.toScript("Sanjay", Lang.HI))
        assertEquals("श्याम", Translit.toScript("Shyam", Lang.HI))
        assertEquals("पार्थ", Translit.toScript("Parth", Lang.HI))
        assertEquals("ભરતભાઈ", Translit.toScript("Bharatbhai", Lang.GU))
        assertEquals("રીટા & પાર્થ", Translit.toScript("Rita & Parth", Lang.GU))
        assertEquals("Dad", Translit.toScript("Dad", Lang.EN))
        assertEquals("ભાઈ", Translit.toScript("ભાઈ", Lang.GU))
    }

    @Test
    fun typedValuesThatAreNamesAreSpelledNotTranslated() {
        assertTrue(MessageTranslate.looksLikeNames("Rita & Parth"))
        assertTrue(MessageTranslate.looksLikeNames("Shubh Banquet, Surat"))
        assertFalse(MessageTranslate.looksLikeNames("Traditional"))
        assertFalse(MessageTranslate.looksLikeNames("wear something traditional"))
        assertEquals(Lang.HI, MessageTranslate.languageOf("प्रिय {name}, WhatsApp पर मिलते हैं", Lang.EN))
        assertEquals(Lang.EN, MessageTranslate.languageOf("Dear {name}, see you at शुभ Banquet", Lang.HI))
        assertEquals(Lang.GU, MessageTranslate.languageOf("{name}", Lang.GU))
    }

    @Test
    fun theOriginalMessageIsKeptExactly() {
        val hindi = "प्रिय {name},\n\nहमारे बेटे के विवाह में आप सादर आमंत्रित हैं।"
        var p = ProjectLogic.editMessage(ProjectLogic.newProject(), hindi)
        // Pasting a Hindi message makes it the original, in Hindi.
        assertEquals(Lang.HI, p.message.language)
        assertEquals(Lang.HI, p.message.originalLanguage)
        assertEquals(hindi, p.message.original)
        // Translations are stored per language (here: as the app does after translating).
        p = p.copy(message = p.message.copy(language = Lang.EN, body = "Dear {name}, ...", translations = mapOf(Lang.EN to "Dear {name}, ...")))
        p = p.copy(message = p.message.copy(language = Lang.GU, body = "પ્રિય {name}, ...", translations = p.message.translations + (Lang.GU to "પ્રિય {name}, ...")))
        // Back to Hindi: the original, character for character, with no translating.
        val back = ProjectLogic.storedVersion(p, Lang.HI)!!
        assertEquals(hindi, back.message.body)
        assertEquals("Dear {name}, ...", ProjectLogic.storedVersion(p, Lang.EN)!!.message.body)
        // Correcting the English translation changes only the English version.
        val fixed = ProjectLogic.editMessage(ProjectLogic.storedVersion(p, Lang.EN)!!, "Dear {name}, welcome!")
        assertEquals(hindi, fixed.message.original)
        assertEquals("Dear {name}, welcome!", fixed.message.translations[Lang.EN])
        assertEquals(hindi, ProjectLogic.storedVersion(fixed, Lang.HI)!!.message.body)
        // Editing the Hindi original makes a new original; old translations no longer match it.
        val edited = ProjectLogic.editMessage(back, hindi + " 🙏")
        assertEquals(hindi + " 🙏", edited.message.original)
        assertTrue(edited.message.translations.isEmpty())
        assertNull(ProjectLogic.storedVersion(edited, Lang.EN))
        // Everything survives saving.
        val saved = ProjectJson.fromJson(ProjectJson.toJson(fixed))
        assertEquals(fixed.message, saved.message)
    }

    @Test
    fun tagValuesFollowTheLanguage() {
        val p = ProjectLogic.newProject().copy(
            tagValues = mapOf("venue" to "Shubh Banquet, Surat", "dress" to "Traditional"),
            tagTranslations = mapOf(Lang.HI to mapOf("venue" to "शुभ बैंक्वेट, सूरत", "dress" to "पारंपरिक")),
        )
        assertEquals("पारंपरिक", ProjectLogic.tagValuesIn(p, Lang.HI)["dress"])
        assertEquals("Traditional", ProjectLogic.tagValuesIn(p, Lang.EN)["dress"])
        // No Gujarati translation yet: the typed value is used.
        assertEquals("Traditional", ProjectLogic.tagValuesIn(p, Lang.GU)["dress"])
        val saved = ProjectJson.fromJson(ProjectJson.toJson(p))
        assertEquals(p.tagTranslations, saved.tagTranslations)
    }

    @Test
    fun aPickedDateIsWrittenInTheMessageLanguage() {
        val p = ProjectLogic.newProject().copy(tagValues = mapOf("date" to "2026-12-21"))
        val g = ProjectLogic.sampleGuest(p)
        assertEquals("21 December 2026", ProjectLogic.messageVars(p, g)["date"])
        val gu = p.copy(message = p.message.copy(language = Lang.GU))
        assertTrue(ProjectLogic.messageVars(gu, g)["date"]!!.contains("ડિસેમ્બર"))
    }
}

