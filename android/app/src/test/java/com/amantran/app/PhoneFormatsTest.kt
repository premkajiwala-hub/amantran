package com.amantran.app

import com.amantran.app.logic.Phone
import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.SendQueue
import com.amantran.app.model.GuestSource
import com.amantran.app.model.NumberStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How numbers saved in many different ways come out, and which ones WhatsApp is never asked to open. */
class PhoneFormatsTest {
    private val raj = "+919825012345"

    @Test
    fun indianNumbersWrittenAnyWayGiveTheSameNumber() {
        listOf(
            "+91 98250 12345", "919825012345", "09825012345", "9825012345", "0091 98250 12345",
            "+91-98250-12345", "(+91) 98250 12345", "+91 (982) 501-2345", "+91 0 98250 12345", "+91 (0) 98250 12345",
            "98250/12345", "Mob: +91 98250 12345",
        ).forEach { assertEquals(it, raj, Phone.check(it).e164) }
    }

    @Test
    fun hiddenCharactersAndOtherScriptsAreCleanedUp() {
        listOf(
            "98250 12345", "+91 98250 12345", "‪+91 98250 12345‬", "‎+91 98250 12345",
            "98250​12345", "+91 98250 12345", "98250‒12345", "98250–12345", "＋91 98250 12345",
            "९८२५० १२३४५", "૯૮૨૫૦ ૧૨૩૪૫", "+९१ ९८२५० १२३४५",
        ).forEach { assertEquals(Phone.check(it).status.name + " " + it, raj, Phone.check(it).e164) }
    }

    @Test
    fun extensionsAreDropped() {
        assertEquals(raj, Phone.check("+91 98250 12345 ext 12").e164)
        assertEquals(raj, Phone.check("9825012345 x12").e164)
        assertEquals(raj, Phone.check("98250 12345 #4").e164)
    }

    @Test
    fun americanStyleNumbersAreNotGivenPlus91() {
        listOf("(617) 555-1234", "(646) 555-0123", "(604) 555-0199", "(617)555-1234").forEach {
            val c = Phone.check(it)
            assertEquals(it, NumberStatus.NEEDS_CC, c.status)
            assertNull(it, c.e164)
        }
        assertEquals("+16175551234", Phone.check("+1 (617) 555-1234").e164)
        assertEquals(NumberStatus.US, Phone.check("+1 (617) 555-1234").status)
    }

    @Test
    fun brokenNumbersAreNeverSent() {
        listOf("+91 91 98250 12345", "91919825012345", "+91 +91 98250 12345", "982501234567", "982501234", "98250 12345 / 98790 54321", "1800 123 4567", "9.82501E+09", "")
            .forEach { assertNull(it, Phone.check(it).e164) }
    }

    @Test
    fun landlinesAreHeldBackUnlessWhatsAppListsThem() {
        val p = ProjectLogic.newProject()
        val shop = ProjectLogic.makeGuest("Shop", "0261 222 3344", null, GuestSource.FILE, p)
        assertEquals(NumberStatus.LANDLINE, shop.numberStatus)
        assertTrue(ProjectLogic.ISSUE_LANDLINE in ProjectLogic.guestIssues(shop, listOf(shop)))
        assertTrue(ProjectLogic.ISSUE_LANDLINE in ProjectLogic.BLOCKING)
        val onWa = shop.copy(onWhatsApp = true)
        assertFalse(ProjectLogic.guestIssues(onWa, listOf(onWa)).any { it in ProjectLogic.BLOCKING })
    }

    @Test
    fun guestsNotOnWhatsAppAreLeftOutOfSending() {
        val p0 = ProjectLogic.newProject()
        val a = ProjectLogic.makeGuest("A", "98250 11111", true, GuestSource.CONTACTS, p0)
        val b = ProjectLogic.makeGuest("B", "98250 22222", false, GuestSource.CONTACTS, p0)
        val c = ProjectLogic.makeGuest("C", "98250 33333", null, GuestSource.FILE, p0)
        val p = p0.copy(guests = listOf(a, b, c))
        assertEquals(listOf(a.id, c.id), SendQueue.route(p).map { it.id })
        assertTrue(ProjectLogic.ISSUE_NOT_ON_WHATSAPP in ProjectLogic.BLOCKING)
    }

    @Test
    fun pastedListsKeepNumbersWithHiddenCharactersAndOtherScripts() {
        val rows = com.amantran.app.logic.Import.pastedList(
            "Raj 98250 12345\nPriya ‪+91 98250 12345‬\nAmit ૯૮૨૫૦ ૧૨૩૪૫\nNeha - ९८२५०-१२३४५\nRavi, 98250–12345\nUS Uncle (617) 555-1234\n",
        )
        assertEquals(listOf("Raj", "Priya", "Amit", "Neha", "Ravi", "US Uncle"), rows.map { it.name })
        rows.dropLast(1).forEach { assertEquals(it.name, raj, Phone.check(it.phone).e164) }
        assertEquals(NumberStatus.NEEDS_CC, Phone.check(rows.last().phone).status)
    }

    @Test
    fun pastedListsKeepNumbersBeforeThePhoneNumberApart() {
        val rows = com.amantran.app.logic.Import.pastedList(
            listOf(
                "1. 98250 12345 Raj",
                "2) Priya 98250 12345",
                "3 Amit 98250-12345",
                "Guest 005 ૯૮૨૫૦ ૧૨૩૪૫",
                "Meena B-302 098250 12345",
                "Room 12 919825012345",
                "Ravi\t98250 12345",
                "4\t98250 12345\tNeha",
                "Office 9825012345 x12",
                "Shop 022 2345 6789",
                "Uncle 1 617 555 1234",
            ).joinToString("\n"),
        )
        assertEquals(
            listOf("Raj", "Priya", "Amit", "Guest 005", "Meena B-302", "Room 12", "Ravi", "Neha", "Office", "Shop", "Uncle"),
            rows.map { it.name },
        )
        rows.take(9).forEach { assertEquals(it.name, raj, Phone.check(it.phone).e164) }
        assertEquals(NumberStatus.LANDLINE, Phone.check(rows[9].phone).status)
        // An American number missing its +: never cut down to a +91 guess.
        assertEquals(NumberStatus.NEEDS_CC, Phone.check(rows[10].phone).status)
    }

    @Test
    fun digitsAndLastTen() {
        assertEquals("919825012345", Phone.digits("919825012345@s.whatsapp.net"))
        assertEquals("919825012345", Phone.digits("+91 98250 12345"))
        assertEquals("9825012345", Phone.last10("+91 98250 12345"))
        assertEquals("9825012345", Phone.last10("098250 12345"))
        assertEquals("", Phone.digits(null))
    }
}
