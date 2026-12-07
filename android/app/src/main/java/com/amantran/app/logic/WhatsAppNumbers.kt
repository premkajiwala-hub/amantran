package com.amantran.app.logic

import com.amantran.app.model.Guest
import com.amantran.app.model.NumberStatus
import com.amantran.app.model.Project

/**
 * Matches guests to the numbers WhatsApp itself lists in the phone's contacts (its own chat ids,
 * e.g. 919825012345@s.whatsapp.net). When WhatsApp lists a guest's number, that exact number is
 * used to open their chat, so a country code guessed wrongly (or missing) is put right, and the
 * guest is marked as on WhatsApp.
 */
object WhatsAppNumbers {
    /** The digits of WhatsApp's phone-number chat ids, e.g. "919825012345". Other ids are ignored. */
    fun fromJids(jids: Collection<String>): Set<String> = jids.mapNotNull { jid ->
        val at = jid.indexOf('@')
        if (at <= 0 || !jid.endsWith("@s.whatsapp.net")) null
        else Phone.digits(jid.substring(0, at)).takeIf { it.length in 8..15 }
    }.toSet()

    class Index(numbers: Collection<String>) {
        val all: Set<String> = numbers.toSet()
        private val byLast10: Map<String, List<String>> = all.groupBy { Phone.last10(it) }
        fun candidates(last10: String): List<String> = byLast10[last10].orEmpty()
    }

    /**
     * The number WhatsApp uses for this guest, as digits, or null when WhatsApp doesn't list them.
     * A number the host wrote with its own country code is only matched exactly; one whose country
     * code was guessed or is missing also matches WhatsApp's number with the same last ten digits.
     */
    fun match(guest: Guest, index: Index): String? {
        val own = Phone.digits(guest.e164)
        if (own.isNotEmpty() && own in index.all) return own
        val guessed = guest.e164 == null || guest.numberStatus == NumberStatus.ASSUMED_CC || guest.numberStatus == NumberStatus.LANDLINE
        if (!guessed) return null
        val key = Phone.last10(guest.e164 ?: guest.phone)
        if (key.length < 10) return null
        return index.candidates(key).singleOrNull()
    }

    data class Change(val guestId: String, val before: String?, val after: String)

    /** The project with WhatsApp's numbers applied, and what changed. Sent guests are left alone. */
    fun apply(p: Project, index: Index): Pair<Project, List<Change>> {
        if (index.all.isEmpty()) return p to emptyList()
        val changes = mutableListOf<Change>()
        val guests = p.guests.map { g ->
            if (g.sendStatus == com.amantran.app.model.SendStatus.SENT) return@map g
            val digits = match(g, index) ?: return@map g
            if (digits == Phone.digits(g.e164)) {
                if (g.onWhatsApp == true) g else g.copy(onWhatsApp = true)
            } else {
                val check = Phone.check("+$digits")
                if (check.e164 == null) return@map g
                changes += Change(g.id, g.e164, check.e164)
                g.copy(phone = check.display ?: "+$digits", e164 = check.e164, numberStatus = check.status, onWhatsApp = true)
            }
        }
        return p.copy(guests = guests) to changes
    }
}
