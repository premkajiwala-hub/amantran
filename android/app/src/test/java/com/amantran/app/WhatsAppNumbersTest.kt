package com.amantran.app

import com.amantran.app.logic.ProjectLogic
import com.amantran.app.logic.SendQueue
import com.amantran.app.logic.WhatsAppNumbers
import com.amantran.app.model.GuestSource
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.SendStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guests matched to the numbers WhatsApp itself lists in the phone's contacts. */
class WhatsAppNumbersTest {
    private val p0 = ProjectLogic.newProject()
    private fun guest(name: String, phone: String, onWa: Boolean? = null, source: GuestSource = GuestSource.FILE) =
        ProjectLogic.makeGuest(name, phone, onWa, source, p0)

    private val index = WhatsAppNumbers.Index(
        WhatsAppNumbers.fromJids(
            listOf(
                "919825011111@s.whatsapp.net",
                "16175551234@s.whatsapp.net",
                "447911123456@s.whatsapp.net",
                "919825044444@s.whatsapp.net",
                "120363012345678901@g.us", // a group, not a person
                "123456789012345@lid", // not a phone number
            ),
        ),
    )

    @Test
    fun onlyPhoneNumberIdsAreUsed() {
        assertEquals(setOf("919825011111", "16175551234", "447911123456", "919825044444"), index.all)
    }

    @Test
    fun exactNumberIsMarkedOnWhatsApp() {
        val g = guest("Raj", "98250 11111")
        assertEquals("919825011111", WhatsAppNumbers.match(g, index))
        val (p, changes) = WhatsAppNumbers.apply(p0.copy(guests = listOf(g)), index)
        assertTrue(changes.isEmpty())
        assertEquals(true, p.guests[0].onWhatsApp)
        assertEquals("+919825011111", p.guests[0].e164)
    }

    @Test
    fun guessedPlus91IsReplacedByWhatsAppsNumber() {
        // Saved without +1, so +91 was guessed; WhatsApp lists the US number.
        val g = guest("US Uncle", "617 555 1234")
        assertEquals(NumberStatus.ASSUMED_CC, g.numberStatus)
        val (p, changes) = WhatsAppNumbers.apply(p0.copy(guests = listOf(g)), index)
        assertEquals(listOf(WhatsAppNumbers.Change(g.id, "+916175551234", "+16175551234")), changes)
        assertEquals("+16175551234", p.guests[0].e164)
        assertEquals(NumberStatus.US, p.guests[0].numberStatus)
        assertEquals(true, p.guests[0].onWhatsApp)
    }

    @Test
    fun numbersMissingTheirCountryCodeAreFilledIn() {
        val us = guest("US Aunt", "(617) 555-1234")
        assertNull(us.e164)
        assertEquals("16175551234", WhatsAppNumbers.match(us, index))
        // 07911 123456 looks like an Ahmedabad landline, but WhatsApp lists the UK mobile.
        val uk = guest("UK Cousin", "07911 123456")
        assertEquals(NumberStatus.LANDLINE, uk.numberStatus)
        val (p, _) = WhatsAppNumbers.apply(p0.copy(guests = listOf(us, uk)), index)
        assertEquals(listOf("+16175551234", "+447911123456"), p.guests.map { it.e164 })
        assertEquals(2, SendQueue.route(p).size)
    }

    @Test
    fun aCountryCodeTheHostWroteIsNeverChanged() {
        val g = guest("Explicit", "+44 98250 11111") // not a real UK mobile, so not valid
        val dubai = guest("Dubai", "+971 50 982 5011")
        assertNull(WhatsAppNumbers.match(g, index))
        assertNull(WhatsAppNumbers.match(dubai, index))
    }

    @Test
    fun staleNotOnWhatsAppIsCleared() {
        val g = guest("Saved late", "98250 44444", onWa = false, source = GuestSource.CONTACTS)
        assertTrue(ProjectLogic.ISSUE_NOT_ON_WHATSAPP in ProjectLogic.guestIssues(g, listOf(g)))
        val (p, _) = WhatsAppNumbers.apply(p0.copy(guests = listOf(g)), index)
        assertEquals(true, p.guests[0].onWhatsApp)
        assertEquals(1, SendQueue.route(p).size)
    }

    @Test
    fun unknownAndSentGuestsAreLeftAlone() {
        val stranger = guest("Stranger", "98250 99999")
        val sent = guest("Sent", "617 555 1234").copy(sendStatus = SendStatus.SENT)
        val (p, changes) = WhatsAppNumbers.apply(p0.copy(guests = listOf(stranger, sent)), index)
        assertTrue(changes.isEmpty())
        assertNull(p.guests[0].onWhatsApp)
        assertEquals("+916175551234", p.guests[1].e164)
    }

    @Test
    fun nothingListedChangesNothing() {
        val g = guest("Raj", "98250 11111")
        val p = p0.copy(guests = listOf(g))
        assertEquals(p, WhatsAppNumbers.apply(p, WhatsAppNumbers.Index(emptyList())).first)
    }
}
