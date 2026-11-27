package com.amantran.app.logic

import com.amantran.app.model.EventFunction
import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.MessageSettings
import com.amantran.app.model.Project
import com.amantran.app.model.SlotKind
import com.amantran.app.model.TextSlot
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object ProjectLogic {
    fun newProject(): Project = Project(message = MessageSettings(Lang.EN, Templates.DEFAULTS.getValue(Lang.EN)))

    /** What "number of persons" blanks say by default, in the card's language. */
    val COUNT_DEFAULTS = mapOf(Lang.EN to "Family", Lang.HI to "सपरिवार", Lang.GU to "સહપરિવાર")

    fun makeGuest(contactName: String, phone: String, onWhatsApp: Boolean?, source: GuestSource, project: Project): Guest {
        val check = Phone.check(phone)
        val (name, flags) = Names.cleanName(contactName)
        return Guest(
            source = source,
            contactName = contactName.trim(),
            name = name,
            phone = check.display ?: phone.trim(),
            e164 = check.e164,
            numberStatus = check.status,
            onWhatsApp = onWhatsApp,
            flags = flags,
            // Clean names are fine as they are; odd names and people not on WhatsApp get a look first.
            reviewed = flags.isEmpty() && onWhatsApp != false,
            functionIds = project.functions.map { it.id }.toSet(),
            extras = project.extraSlots.associate { it.id to it.defaultValue },
        )
    }

    /** Applies a new phone number typed by the host. */
    fun withPhone(guest: Guest, phone: String): Guest {
        val check = Phone.check(phone)
        return guest.copy(phone = check.display ?: phone.trim(), e164 = check.e164, numberStatus = check.status)
    }

    const val ISSUE_NO_NAME = "No name"
    const val ISSUE_NUMBER = "Number needs fixing"
    const val ISSUE_SAME_NUMBER = "Same number twice"
    const val ISSUE_SAME_NAME = "Same name, different number"
    const val ISSUE_NOT_ON_WHATSAPP = "Not on WhatsApp"

    /** Issues that stop a card from being sent until they're fixed. */
    val BLOCKING = setOf(ISSUE_NO_NAME, ISSUE_NUMBER, ISSUE_SAME_NUMBER)

    /** Problems that stop a guest from getting their card, or that the host should look at. */
    fun guestIssues(guest: Guest, all: List<Guest>): List<String> {
        val issues = mutableListOf<String>()
        if (guest.name.isBlank()) issues += ISSUE_NO_NAME
        if (guest.e164 == null) issues += ISSUE_NUMBER
        if (guest.e164 != null && all.any { it.id != guest.id && it.e164 == guest.e164 }) issues += ISSUE_SAME_NUMBER
        val key = guest.name.trim().lowercase()
        if (key.isNotEmpty() && all.any { it.id != guest.id && it.name.trim().lowercase() == key && it.e164 != guest.e164 }) {
            issues += ISSUE_SAME_NAME
        }
        if (guest.onWhatsApp == false) issues += ISSUE_NOT_ON_WHATSAPP
        return issues
    }

    fun locale(lang: Lang): Locale = when (lang) {
        Lang.EN -> Locale.Builder().setLanguage("en").setRegion("IN").build()
        Lang.HI -> Locale.Builder().setLanguage("hi").setRegion("IN").build()
        Lang.GU -> Locale.Builder().setLanguage("gu").setRegion("IN").build()
    }

    /** "20 December 2026" in the message's language. */
    fun formatDate(isoDate: String, lang: Lang, withWeekday: Boolean = false): String = try {
        val date = LocalDate.parse(isoDate)
        val pattern = if (withWeekday) "EEEE, d MMMM yyyy" else "d MMMM yyyy"
        date.format(DateTimeFormatter.ofPattern(pattern, locale(lang)))
    } catch (_: Exception) {
        isoDate
    }

    fun formatTime(time: String, lang: Lang): String = try {
        LocalTime.parse(time).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale(lang)))
    } catch (_: Exception) {
        time
    }

    fun functionWhen(f: EventFunction, lang: Lang = Lang.EN): String {
        val date = f.date?.let { formatDate(it, lang, withWeekday = true) } ?: f.dateText
        val time = if (f.time.isNotEmpty()) formatTime(f.time, lang) else ""
        return listOf(date, time).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    /** Earliest first; functions without a full date go last, in card order. */
    private fun byDate(list: List<EventFunction>) = list.sortedBy { it.date ?: "9999" }

    fun messageVars(project: Project, guest: Guest): Map<String, String> {
        val lang = project.message.language
        val invited = project.functions.filter { it.id in guest.functionIds }
        val first = byDate(invited).firstOrNull() ?: byDate(project.functions).firstOrNull()
        val couple = if (lang == Lang.EN) {
            project.coupleNamesEnglish.ifBlank { project.coupleNames }
        } else {
            project.coupleNames.ifBlank { project.coupleNamesEnglish }
        }
        val date = when {
            first == null -> ""
            first.date != null -> formatDate(first.date, lang)
            else -> first.dateText
        }
        return mapOf(
            "name" to guest.name,
            "couple" to couple,
            "functions" to invited.joinToString(", ") { it.name },
            "date" to date,
            "venue" to (first?.let { listOf(it.venue, it.address).filter { s -> s.isNotBlank() }.joinToString(", ") } ?: ""),
            "host" to project.hostLine,
        )
    }

    fun messageFor(project: Project, guest: Guest): String =
        Templates.render(project.message.body, messageVars(project, guest))

    /** The text written in each of the card's slots for one guest. */
    fun slotText(slot: TextSlot, guest: Guest?, sampleName: String): String = when (slot.kind) {
        SlotKind.NAME -> guest?.name ?: sampleName
        SlotKind.EXTRA -> guest?.extras?.get(slot.id) ?: slot.defaultValue
    }

    /** The longest name in the list, so the host can check that long names still fit. */
    fun longestName(project: Project): String? = project.guests.maxByOrNull { it.name.length }?.name

    private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val HH_MM = Regex("^\\d{2}:\\d{2}$")

    fun cleanDate(value: String?): String? = value?.trim()?.takeIf { ISO_DATE.matches(it) }
    fun cleanTime(value: String?): String = value?.trim()?.takeIf { HH_MM.matches(it) } ?: ""
}
