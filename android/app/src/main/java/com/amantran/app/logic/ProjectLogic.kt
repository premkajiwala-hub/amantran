package com.amantran.app.logic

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

    /**
     * The guest's name for a message in [lang]. In Gujarati or Hindi it's the spelling the host
     * typed for them, else their name spelled in those letters by sound (never translated).
     */
    fun nameIn(guest: Guest, lang: Lang): String =
        if (lang == Lang.EN) guest.name
        else guest.nativeNames[lang]?.takeIf { it.isNotBlank() } ?: Translit.toScript(guest.name, lang)

    /** The tag values for a message in [lang]: what the host typed, or its translation. */
    fun tagValuesIn(project: Project, lang: Lang): Map<String, String> {
        val translated = project.tagTranslations[lang].orEmpty()
        return project.tagValues.mapValues { (k, v) ->
            if (v.isBlank() || MessageTranslate.languageOf(v, lang) == lang) v else translated[k] ?: v
        }
    }

    /**
     * The host typed or pasted [text] into the message box. Typing in the original's language,
     * or writing in another language altogether, makes it the new original (older translations
     * no longer match it and are dropped). Correcting a translation changes only that translation.
     */
    fun editMessage(project: Project, text: String): Project {
        val m = project.message
        val lang = MessageTranslate.languageOf(text, m.language)
        val correctingTranslation = m.edited && m.original != null && m.language != m.originalLanguage && lang == m.language
        val message = if (correctingTranslation) {
            m.copy(body = text, translations = m.translations + (m.language to text))
        } else {
            MessageSettings(language = lang, body = text, edited = true, original = text, originalLanguage = lang)
        }
        return project.copy(message = message)
    }

    /**
     * Shows the message in [lang] if it needs no translating: the original in its own language,
     * or a translation made before. Null when it has to be translated first.
     */
    fun storedVersion(project: Project, lang: Lang): Project? {
        val m = project.message
        val original = m.original ?: return null
        val text = if (lang == m.originalLanguage) original else m.translations[lang] ?: return null
        return project.copy(message = m.copy(language = lang, body = text))
    }

    /** A ready-made message in [lang], replacing the host's own. */
    fun readyMade(project: Project, lang: Lang, simple: Boolean = false): Project =
        project.copy(message = MessageSettings(lang, (if (simple) Templates.SIMPLE else Templates.DEFAULTS).getValue(lang)))

    fun messageVars(project: Project, guest: Guest): Map<String, String> {
        val lang = project.message.language
        val values = tagValuesIn(project, lang)
        return values + mapOf(
            "name" to nameIn(guest, lang),
            // A date picked from the calendar is written in the message's language.
            "date" to values["date"].orEmpty().let { v -> cleanDate(v)?.let { formatDate(it, lang) } ?: v },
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

    /** Tags in the message that would come out empty for everyone, so the host can fill them in. */
    fun tagsMissingValues(project: Project, template: String = project.message.body): List<String> =
        Templates.tagsIn(template).filter { key -> key != "name" && project.tagValues[key].orEmpty().isBlank() }

    /** The text written in one of the card's slots for one guest (or the sample, for previews). */
    fun slotText(project: Project, slot: TextSlot, guest: Guest?, sampleName: String): String =
        guest?.cardOverrides?.get(slot.id) ?: when (slot.kind) {
            SlotKind.NAME -> guest?.name ?: sampleName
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
