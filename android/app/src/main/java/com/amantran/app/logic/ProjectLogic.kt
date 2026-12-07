package com.amantran.app.logic

import com.amantran.app.model.Guest
import com.amantran.app.model.GuestSource
import com.amantran.app.model.Lang
import com.amantran.app.model.MessageOrigin
import com.amantran.app.model.Project
import com.amantran.app.model.SlotKind
import com.amantran.app.model.TextSlot
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object ProjectLogic {
    fun newProject(): Project = Project(message = Messages.initial())

    /**
     * The language a new guest starts in: Gujarati or Hindi when their name is written in that
     * script, else English. The host can move them on the Languages step.
     */
    fun startingLanguage(contactName: String): Lang = MessageTranslate.languageOf(contactName, Lang.EN)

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
            language = startingLanguage(contactName),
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
    const val ISSUE_LANDLINE = "Landline"

    /** An issue or name flag in the app's language, for display. */
    fun issueLabel(key: String): String = when (key) {
        ISSUE_NO_NAME -> com.amantran.app.model.t("No name", "नाम नहीं", "નામ નથી")
        ISSUE_NUMBER -> com.amantran.app.model.t("Number needs fixing", "नंबर ठीक करना है", "નંબર સુધારવો પડશે")
        ISSUE_SAME_NUMBER -> com.amantran.app.model.t("Same number twice", "एक ही नंबर दो बार", "એક જ નંબર બે વાર")
        ISSUE_SAME_NAME -> com.amantran.app.model.t("Same name, different number", "एक ही नाम, अलग नंबर", "એક જ નામ, અલગ નંબર")
        ISSUE_NOT_ON_WHATSAPP -> com.amantran.app.model.t("Not on WhatsApp", "WhatsApp पर नहीं", "WhatsApp પર નથી")
        ISSUE_LANDLINE -> com.amantran.app.model.t("Landline, not on WhatsApp", "लैंडलाइन, WhatsApp पर नहीं", "લેન્ડલાઇન, WhatsApp પર નથી")
        else -> com.amantran.app.model.NameFlag.entries.firstOrNull { it.name == key }?.label ?: key
    }

    /**
     * Issues that stop a card from being sent until they're fixed. WhatsApp can't open a chat with
     * a number that isn't on WhatsApp (it shows its contact search instead), so those wait too.
     */
    val BLOCKING = setOf(ISSUE_NO_NAME, ISSUE_NUMBER, ISSUE_SAME_NUMBER, ISSUE_NOT_ON_WHATSAPP, ISSUE_LANDLINE)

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
        // A landline is only sent to when WhatsApp itself lists it (a business on WhatsApp Business).
        else if (guest.e164 != null && guest.numberStatus == com.amantran.app.model.NumberStatus.LANDLINE && guest.onWhatsApp != true) issues += ISSUE_LANDLINE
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
     * typed for them, else how the phone's translator spells it (when that's the same name, not a
     * translation of it), else their name spelled in those letters by sound. Never translated.
     */
    fun nameIn(guest: Guest, lang: Lang): String =
        guest.nativeNames[lang]?.takeIf { it.isNotBlank() }
            ?: when {
                lang == Lang.EN -> autoName(guest, lang)
                // Already written in Hindi or Gujarati letters: kept as written (or shifted across
                // the two scripts), never sent through the translator.
                !inEnglishLetters(guest.name) -> autoName(guest, lang)
                else -> guest.spelledNames[lang]?.takeIf { it.isNotBlank() }?.let { mergeSpelling(guest.name, it, lang) } ?: autoName(guest, lang)
            }

    /** True for a name written in English letters (the translator may spell those). */
    fun inEnglishLetters(name: String): Boolean = MessageTranslate.languageOf(name, Lang.EN) == Lang.EN

    /**
     * The guest's name written in [lang]'s letters by the spelling rules alone. In English it's
     * the name as written, or spelled in English letters when it's written in Hindi or Gujarati.
     */
    fun autoName(guest: Guest, lang: Lang): String =
        if (lang == Lang.EN && MessageTranslate.languageOf(guest.name, Lang.EN) == Lang.EN) guest.name
        else Translit.write(guest.name, lang)

    /**
     * The translator's [spelling] of [name] with each word the spelling dictionary knows written
     * the dictionary's way: the translator writes "Bharat" as "ભારત" (the country), not "ભરત".
     */
    fun mergeSpelling(name: String, spelling: String, lang: Lang): String {
        val words = name.trim().split(SPACES)
        val spelled = spelling.trim().split(SPACES)
        if (words.size != spelled.size) return spelling.trim()
        return words.indices.joinToString(" ") { i -> if (Translit.knows(words[i])) Translit.toScript(words[i], lang) else spelled[i] }
    }

    private val SPACES = Regex("\\s+")

    /**
     * Whether the translator's [spelling] of [name] in [lang] is the same name written in those
     * letters ("Aakash" → "आकाश") rather than a translation ("Harsh" → "सख्त") or left as it was.
     * Words in the spelling dictionary keep the dictionary's spelling.
     */
    fun goodSpelling(name: String, spelling: String, lang: Lang): Boolean {
        if (spelling.isBlank() || MessageTranslate.languageOf(spelling, Lang.EN) != lang) return false
        val ours = Translit.toScript(name, lang)
        if (name.split(Regex("\\s+")).all { Translit.knows(it) }) return false
        return name.split(Regex("\\s+")).size == spelling.trim().split(Regex("\\s+")).size && MessageTranslator.soundsAlike(spelling, ours)
    }

    /** The tag values for a message in [lang]: what the host typed, or its translation. */
    fun tagValuesIn(project: Project, lang: Lang): Map<String, String> {
        val translated = project.tagTranslations[lang].orEmpty()
        return project.tagValues.mapValues { (k, v) ->
            if (v.isBlank() || MessageTranslate.languageOf(v, lang) == lang) v else translated[k] ?: v
        }
    }

    /** The host typed or pasted [text] into [lang]'s message box (see [Messages]). */
    fun editMessage(project: Project, lang: Lang, text: String): Project =
        project.copy(message = Messages.edit(project.message, lang, text))

    /** The languages guests are in, in language order. */
    fun languagesInUse(project: Project): List<Lang> = Lang.entries.filter { l -> project.guests.any { it.language == l } }

    /** How many guests get each language. */
    fun languageCounts(project: Project): Map<Lang, Int> = Lang.entries.associateWith { l -> project.guests.count { it.language == l } }

    /** Languages that have guests but no message, so their guests would get an empty caption. */
    fun languagesWithoutMessage(project: Project): List<Lang> =
        languagesInUse(project).filter { project.message.of(it).body.isBlank() }

    /**
     * The languages whose messages are checked for tags: those with guests, and any message the
     * host wrote themselves (an unused ready-made message doesn't matter).
     */
    fun checkedLanguages(project: Project): List<Lang> = Lang.entries.filter { l ->
        val m = project.message.of(l)
        m.body.isNotBlank() && (l in languagesInUse(project) || m.origin != MessageOrigin.READY_MADE)
    }

    /** Tag problems in the messages that matter (see [Messages.tagIssues]). */
    fun tagIssues(project: Project): List<Messages.TagIssue> =
        Messages.tagIssues(project.message, checkedLanguages(project), project.tagValues.keys)

    fun messageVars(project: Project, guest: Guest, lang: Lang = guest.language): Map<String, String> {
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

    /** The message for [guest]'s language with their name and the host's details filled in. */
    fun templateMessageFor(project: Project, guest: Guest): String =
        Templates.render(project.message.of(guest.language).body, messageVars(project, guest))

    /** A preview guest in [lang] for before any guests are added. */
    fun sampleGuest(project: Project, lang: Lang = project.message.language): Guest = Guest(
        id = "sample",
        source = GuestSource.MANUAL,
        contactName = "",
        name = Templates.SAMPLE_NAME.getValue(Lang.EN),
        nativeNames = mapOf(Lang.HI to Templates.SAMPLE_NAME.getValue(Lang.HI), Lang.GU to Templates.SAMPLE_NAME.getValue(Lang.GU)),
        phone = "",
        e164 = null,
        numberStatus = com.amantran.app.model.NumberStatus.INVALID,
        onWhatsApp = null,
        language = lang,
    )

    /** The guest to preview [lang]'s message with: the first guest in that language, else a sample. */
    fun previewGuest(project: Project, lang: Lang): Guest =
        project.guests.firstOrNull { it.language == lang } ?: sampleGuest(project, lang)

    /**
     * Tags in the messages guests will get (and messages the host wrote) that would come out
     * empty for everyone, so the host can fill them in.
     */
    fun tagsMissingValues(project: Project, langs: Collection<Lang> = checkedLanguages(project)): List<String> =
        langs.flatMap { Templates.tagsIn(project.message.of(it).body) }.distinct()
            .filter { key -> key != "name" && project.tagValues[key].orEmpty().isBlank() }

    /**
     * The text written in one of the card's slots for one guest (or the sample, for previews).
     * The guest's name is written in their language's letters.
     */
    fun slotText(project: Project, slot: TextSlot, guest: Guest?, sampleName: String): String =
        guest?.cardOverrides?.get(slot.id) ?: when (slot.kind) {
            SlotKind.NAME -> guest?.let { nameIn(it, it.language) } ?: sampleName
            SlotKind.EXTRA -> slot.defaultValue
        }

    /** The card's text boxes for one guest: the template's, moved or resized where the host did so for them. */
    fun slotsFor(project: Project, guest: Guest?): List<TextSlot> =
        project.slots.map { s ->
            guest?.slotTweaks?.get(s.id)?.let { t -> s.copy(x = t.x, y = t.y, width = t.width, size = t.size) } ?: s
        } + (guest?.extraSlots ?: emptyList())

    /** The card's text for one guest from the template alone, ignoring edits made for them. */
    fun templateSlotText(project: Project, slot: TextSlot, guest: Guest): String =
        slotText(project, slot, guest.copy(cardOverrides = emptyMap()), nameIn(guest, guest.language))

    /** The longest name in the list, as it goes on the card, so the host can check that long names still fit. */
    fun longestName(project: Project): String? =
        project.guests.map { nameIn(it, it.language) }.maxByOrNull { it.length }

    private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val HH_MM = Regex("^\\d{2}:\\d{2}$")

    fun cleanDate(value: String?): String? = value?.trim()?.takeIf { ISO_DATE.matches(it) }
    fun cleanTime(value: String?): String = value?.trim()?.takeIf { HH_MM.matches(it) } ?: ""
}
