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
import com.amantran.app.model.CardInfo
import com.amantran.app.model.EventFunction
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.NameFlag
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.SlotKind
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

    @Test fun findsUnknownPlaceholders() {
        assertEquals(listOf("nmae"), Templates.unknownPlaceholders("Dear {nmae}, {name}"))
    }

    @Test fun defaultsUseKnownPlaceholdersOnly() {
        Templates.DEFAULTS.values.forEach { assertTrue(Templates.unknownPlaceholders(it).isEmpty()) }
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
        coupleNames = "રીટા & પાર્થ",
        coupleNamesEnglish = "Rita & Parth",
        hostLine = "Shah family",
        functions = listOf(
            EventFunction(id = "w", name = "Wedding", date = "2026-12-21", venue = "Shubh Banquet", address = "Surat"),
            EventFunction(id = "m", name = "Mehendi", date = "2026-12-20"),
        ),
    )

    @Test fun makeGuestCleansNameAndNumber() {
        val g = ProjectLogic.makeGuest("Rajesh Kumar Patel College", "98765 43210", true, GuestSource.CONTACTS, project)
        assertEquals("Rajesh Patel", g.name)
        assertEquals("+919876543210", g.e164)
        assertEquals(setOf("w", "m"), g.functionIds)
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

    @Test fun messageUsesEarliestInvitedFunction() {
        val g = ProjectLogic.makeGuest("Raj Shah", "9876543210", true, GuestSource.MANUAL, project).copy(functionIds = setOf("w"))
        val vars = ProjectLogic.messageVars(project, g)
        assertEquals("Rita & Parth", vars["couple"])
        assertEquals("Wedding", vars["functions"])
        assertEquals("21 December 2026", vars["date"])
        assertEquals("Shubh Banquet, Surat", vars["venue"])
        val all = ProjectLogic.messageVars(project, g.copy(functionIds = setOf("w", "m")))
        assertEquals("20 December 2026", all["date"])
        val gu = ProjectLogic.messageVars(project.copy(message = project.message.copy(language = Lang.GU)), g)
        assertEquals("રીટા & પાર્થ", gu["couple"])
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
            slots = listOf(TextSlot.defaultName(), TextSlot("extra-1", SlotKind.EXTRA, "Persons", 0.5f, 0.4f, 0.3f, 0.03f, 0xFF000000.toInt(), defaultValue = "Family")),
            functions = listOf(EventFunction(name = "Wedding", date = null, dateText = "Magshar sud 5")),
            guests = listOf(g.copy(extras = mapOf("extra-1" to "2"))),
        )
        val back = ProjectJson.fromJson(ProjectJson.toJson(p))
        assertEquals(p, back)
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
        assertEquals("સહપરિવાર", out.extraSlots.single().defaultValue)
        assertEquals(Lang.GU, out.message.language)
    }
}
