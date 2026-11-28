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

    /** An issue or name flag in the app's language, for display. */
    fun issueLabel(key: String): String = when (key) {
        ISSUE_NO_NAME -> com.amantran.app.model.t("No name", "नाम नहीं", "નામ નથી")
        ISSUE_NUMBER -> com.amantran.app.model.t("Number needs fixing", "नंबर ठीक करना है", "નંબર સુધારવો પડશે")
        ISSUE_SAME_NUMBER -> com.amantran.app.model.t("Same number twice", "एक ही नंबर दो बार", "એક જ નંબર બે વાર")
        ISSUE_SAME_NAME -> com.amantran.app.model.t("Same name, different number", "एक ही नाम, अलग नंबर", "એક જ નામ, અલગ નંબર")
        ISSUE_NOT_ON_WHATSAPP -> com.amantran.app.model.t("Not on WhatsApp", "WhatsApp पर नहीं", "WhatsApp પર નથી")
        else -> com.amantran.app.model.NameFlag.entries.firstOrNull { it.name == key }?.label ?: key
    }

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

    /** The functions a guest is invited to: chosen for them, else their group's, else all. */
    fun functionsFor(project: Project, guest: Guest): List<EventFunction> {
        val ids = guest.functionIds ?: project.group(guest.groupId)?.functionIds ?: return project.functions
        return project.functions.filter { it.id in ids }
    }

    /** How many are invited, e.g. "Whole family" or "2": set for the guest, else their group's. */
    fun personsFor(project: Project, guest: Guest): String? =
        guest.persons ?: project.group(guest.groupId)?.persons?.takeIf { it.isNotBlank() }

    /** The guest's name for a message in [lang]: in Gujarati or Hindi letters when the host has them. */
    fun nameIn(guest: Guest, lang: Lang): String =
        if (lang == Lang.EN) guest.name else guest.nativeNames[lang]?.takeIf { it.isNotBlank() } ?: guest.name

    /** Guests whose name would appear in English letters in a message in [lang]. */
    fun namesMissingScript(project: Project, lang: Lang = project.message.language): List<Guest> =
        if (lang == Lang.EN) emptyList()
        else project.guests.filter { MessageTranslate.needsScript(nameIn(it, lang), lang) }

    fun messageVars(project: Project, guest: Guest): Map<String, String> {
        val lang = project.message.language
        val invited = functionsFor(project, guest)
        val first = byDate(invited).firstOrNull()
        val date = when {
            first == null -> ""
            first.date != null -> formatDate(first.date, lang)
            else -> first.dateText
        }
        val venue = first?.let { listOf(it.venue, it.address).filter { s -> s.isNotBlank() }.joinToString(", ") }.orEmpty()
        val values = project.tagValues
        return values + mapOf(
            "name" to nameIn(guest, lang),
            "functions" to invited.joinToString(", ") { it.name },
            // From the guest's first function; the typed value is for lists without functions.
            "date" to date.ifBlank { values["date"].orEmpty() },
            "venue" to venue.ifBlank { values["venue"].orEmpty() },
            "persons" to (personsFor(project, guest) ?: values["persons"].orEmpty()),
        )
    }

    /** The guest's message: edited for them alone, or the template filled in for them. */
    fun messageFor(project: Project, guest: Guest): String =
        guest.messageOverride ?: templateMessageFor(project, guest)

    fun templateMessageFor(project: Project, guest: Guest): String =
        Templates.render(project.message.body, messageVars(project, guest))

    /** A preview guest for before any guests are added. */
    fun sampleGuest(project: Project): Guest = Guest(
        id = "sample",
        source = GuestSource.MANUAL,
        contactName = "",
        name = Templates.SAMPLE_NAME.getValue(project.message.language),
        phone = "",
        e164 = null,
        numberStatus = com.amantran.app.model.NumberStatus.INVALID,
        onWhatsApp = null,
    )

    /**
     * Tags in the message that would come out empty for everyone, so the host can fill them in.
     * Auto tags like {functions} are only listed when there's nothing to fill them from.
     */
    fun tagsMissingValues(project: Project, template: String = project.message.body): List<String> =
        Templates.tagsIn(template).filter { key ->
            val typed = project.tagValues[key].orEmpty().isNotBlank()
            when (key) {
                "name" -> false
                "functions" -> project.functions.isEmpty()
                "date" -> !typed && project.functions.none { it.date != null || it.dateText.isNotBlank() }
                "venue" -> !typed && project.functions.none { it.venue.isNotBlank() || it.address.isNotBlank() }
                "persons" -> !typed && project.groups.none { it.persons.isNotBlank() } && project.guests.none { it.persons != null }
                else -> !typed
            }
        }

    /** The text written in one of the card's slots for one guest (or the sample, for previews). */
    fun slotText(project: Project, slot: TextSlot, guest: Guest?, sampleName: String): String =
        guest?.cardOverrides?.get(slot.id) ?: when (slot.kind) {
            SlotKind.NAME -> guest?.name ?: sampleName
            SlotKind.PERSONS -> guest?.let { personsFor(project, it) } ?: slot.defaultValue
            SlotKind.EXTRA -> slot.defaultValue
        }

    /** The card's text boxes for one guest: the template's, moved or resized where the host did so for them. */
    fun slotsFor(project: Project, guest: Guest?): List<TextSlot> =
        project.slots.map { s ->
            guest?.slotTweaks?.get(s.id)?.let { t -> s.copy(x = t.x, y = t.y, width = t.width, size = t.size) } ?: s
        } + (guest?.extraSlots ?: emptyList())

    /** The card's text for one guest from the template alone, ignoring edits made for them. */
    fun templateSlotText(project: Project, slot: TextSlot, guest: Guest): String =
        slotText(project, slot, guest.copy(cardOverrides = emptyMap()), guest.name)

    /** The longest name in the list, so the host can check that long names still fit. */
    fun longestName(project: Project): String? = project.guests.maxByOrNull { it.name.length }?.name

    private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val HH_MM = Regex("^\\d{2}:\\d{2}$")

    fun cleanDate(value: String?): String? = value?.trim()?.takeIf { ISO_DATE.matches(it) }
    fun cleanTime(value: String?): String = value?.trim()?.takeIf { HH_MM.matches(it) } ?: ""
}
