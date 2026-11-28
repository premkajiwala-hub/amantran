package com.amantran.app.model

import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

enum class Lang(val code: String, val english: String, val native: String) {
    EN("en", "English", "English"),
    HI("hi", "Hindi", "हिन्दी"),
    GU("gu", "Gujarati", "ગુજરાતી");

    val label: String get() = if (this == EN) english else "$english ($native)"

    companion object {
        fun of(code: String?): Lang = entries.firstOrNull { it.code == code } ?: EN
    }
}

enum class NumberStatus(val label: String) {
    VALID("Valid"),
    ASSUMED_CC("+91 added"),
    NEEDS_CC("Needs country code"),
    INVALID("Invalid"),
    LANDLINE("Landline"),
    US("US number");

    /** Statuses that can be sent to. */
    val sendable: Boolean get() = this == VALID || this == ASSUMED_CC || this == LANDLINE || this == US
}

enum class SendStatus { PENDING, SENT, SKIPPED, NOT_ON_WHATSAPP }

/** Why a contact's name was changed or needs a look before it goes on a card. */
enum class NameFlag(val label: String) {
    EMPTY("No name"),
    QUALIFIER("Had extra words (College, Office…)"),
    INITIALS("Initials only"),
    RELATIONSHIP("Relationship word (Masi, Uncle…)"),
    BUSINESS("Looks like a business"),
    EMOJI_DIGITS("Had emoji or numbers"),
    SINGLE_WORD("First name only"),
    NATIVE_SCRIPT("Written in Hindi or Gujarati script"),
}

enum class GuestSource { CONTACTS, MANUAL, FILE }

/**
 * NAME = the guest's name; PERSONS = how many are invited, from the guest's group (e.g. "Whole
 * family", "2"); EXTRA = any other text, the same for everyone unless changed for one guest.
 */
enum class SlotKind { NAME, EXTRA, PERSONS }

enum class TextAlign { LEFT, CENTER, RIGHT }

enum class Step(val title: String, val short: String) {
    CARD("Your card", "Card"),
    GUESTS("Guests", "Guests"),
    NAMES("Check names", "Names"),
    FUNCTIONS("Functions & groups", "Functions"),
    MESSAGE("Message", "Message"),
    SEND("Send", "Send");

    val next: Step? get() = entries.getOrNull(ordinal + 1)
    val previous: Step? get() = entries.getOrNull(ordinal - 1)
}

/**
 * A place on the card where Amantran writes something for each guest. Positions are fractions
 * of the card, so the same placement works whatever the card's pixel size:
 * [x], [y] = centre of the text as a fraction of the card's width / height,
 * [width] = widest the text may be, and [size] = largest text size, both as fractions of the
 * card's width. Long names shrink to fit [width], and may wrap onto two lines.
 */
data class TextSlot(
    val id: String,
    val kind: SlotKind,
    val label: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val size: Float,
    val color: Int,
    val align: TextAlign = TextAlign.CENTER,
    /** Font key per script, so an English name and a Gujarati name can each use a fitting font. */
    val fonts: Map<Lang, String> = DEFAULT_FONTS,
    val maxLines: Int = 2,
    /** What the slot says unless the guest's group or the guest says otherwise, e.g. "& Family". */
    val defaultValue: String = "",
) {
    companion object {
        val DEFAULT_FONTS = mapOf(Lang.EN to "playfair", Lang.HI to "tiro-deva", Lang.GU to "noto-serif-gu")
        const val DEFAULT_COLOR: Int = 0xFF7A1626.toInt()

        /** A name line across the top third of the card, for the host to drag into place. */
        fun defaultName(color: Int = DEFAULT_COLOR) = TextSlot(
            id = "name",
            kind = SlotKind.NAME,
            label = "Guest name",
            x = 0.5f,
            y = 0.28f,
            width = 0.76f,
            size = 0.05f,
            color = color,
        )
    }
}

data class EventFunction(
    val id: String = newId(),
    val name: String,
    /** YYYY-MM-DD when the full date is known. */
    val date: String? = null,
    /** The date as written on the card, used when it isn't a full date. */
    val dateText: String = "",
    /** HH:MM (24-hour) or empty. */
    val time: String = "",
    val venue: String = "",
    val address: String = "",
)

data class CardInfo(
    /** Pixel size of the saved card image. */
    val width: Int,
    val height: Int,
    /** The file the host picked, for display. */
    val fileName: String,
    /** Bumped each time a new card is saved, so cached pictures are refreshed. */
    val revision: Long,
)

data class Guest(
    val id: String = newId(),
    val source: GuestSource,
    /** The name as saved in the phone's contacts. */
    val contactName: String,
    /** The name written on the card and in the message. */
    val name: String,
    /** The English-letters name kept when names are converted to Gujarati or Hindi, for undo. */
    val latinName: String? = null,
    /** The name written in Gujarati or Hindi letters, used in messages in that language. */
    val nativeNames: Map<Lang, String> = emptyMap(),
    val phone: String,
    val e164: String?,
    val numberStatus: NumberStatus,
    /** From WhatsApp's entries in the phone's contacts; null when unknown. */
    val onWhatsApp: Boolean?,
    val flags: List<NameFlag> = emptyList(),
    val reviewed: Boolean = false,
    /** The guest's group, which decides their functions and how many are invited. */
    val groupId: String? = null,
    /** Functions chosen for this guest alone; null follows their group (or all functions). */
    val functionIds: Set<String>? = null,
    /** "How many are invited" for this guest alone; null follows their group. */
    val persons: String? = null,
    /** Text changed on this guest's card only, by slot id. Never changes the template. */
    val cardOverrides: Map<String, String> = emptyMap(),
    /** Text boxes moved or resized on this guest's card only, by slot id. */
    val slotTweaks: Map<String, SlotTweak> = emptyMap(),
    /** Extra text boxes added to this guest's card only, e.g. a short personal line. */
    val extraSlots: List<TextSlot> = emptyList(),
    /** This guest's message, edited for them alone; null uses the message template. */
    val messageOverride: String? = null,
    val sendStatus: SendStatus = SendStatus.PENDING,
    val sentAt: Long? = null,
) {
    val editedForThisGuest: Boolean get() = cardOverrides.isNotEmpty() || slotTweaks.isNotEmpty() || extraSlots.isNotEmpty() || messageOverride != null
}

/** Where a text box sits on one guest's card when moved for them alone; fractions, as in [TextSlot]. */
data class SlotTweak(val x: Float, val y: Float, val width: Float, val size: Float)

/** Guests invited the same way: to the same functions, with the same number of people. */
data class Group(
    val id: String = newId(),
    val name: String,
    /** How many are invited, as it should read on the card or in the message: "Whole family", "2". */
    val persons: String = "",
    val functionIds: Set<String> = emptySet(),
)

data class MessageSettings(
    val language: Lang = Lang.EN,
    val body: String,
    val edited: Boolean = false,
)

data class Project(
    val step: Step = Step.CARD,
    val card: CardInfo? = null,
    /** True once the host has placed the name on the card (or accepted where the AI put it). */
    val namePlaced: Boolean = false,
    val slots: List<TextSlot> = emptyList(),
    val cardLanguage: Lang = Lang.EN,
    val functions: List<EventFunction> = emptyList(),
    val groups: List<Group> = emptyList(),
    val guests: List<Guest> = emptyList(),
    /** Values the host gave for the message's {tags}, e.g. "couple" -> "Rita & Parth". */
    val tagValues: Map<String, String> = emptyMap(),
    val message: MessageSettings,
    val whatsappPackage: String = WHATSAPP,
) {
    val nameSlot: TextSlot? get() = slots.firstOrNull { it.kind == SlotKind.NAME }
    /** Slots other than the name: per-guest text and "persons invited". */
    val extraSlots: List<TextSlot> get() = slots.filter { it.kind != SlotKind.NAME }

    fun group(id: String?): Group? = id?.let { g -> groups.firstOrNull { it.id == g } }

    companion object {
        const val WHATSAPP = "com.whatsapp"
        const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    }
}
