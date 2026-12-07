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

/** FAILED = WhatsApp couldn't open the guest's chat (for example the number isn't on WhatsApp). */
enum class SendStatus { PENDING, SENT, SKIPPED, NOT_ON_WHATSAPP, FAILED }

/** Why a contact's name was changed or needs a look before it goes on a card. */
enum class NameFlag {
    EMPTY, QUALIFIER, INITIALS, RELATIONSHIP, BUSINESS, EMOJI_DIGITS, SINGLE_WORD, NATIVE_SCRIPT;

    val label: String
        get() = when (this) {
            EMPTY -> t("No name", "नाम नहीं", "નામ નથી")
            QUALIFIER -> t("Had extra words (College, Office…)", "फ़ालतू शब्द थे (College, Office…)", "વધારાના શબ્દ હતા (College, Office…)")
            INITIALS -> t("Initials only", "सिर्फ़ आद्याक्षर", "ફક્ત અક્ષરો")
            RELATIONSHIP -> t("Relationship word (Masi, Uncle…)", "रिश्ते का शब्द (मासी, अंकल…)", "સંબંધનો શબ્દ (માસી, અંકલ…)")
            BUSINESS -> t("Looks like a business", "दुकान/कारोबार जैसा लगता है", "દુકાન/ધંધા જેવું લાગે છે")
            EMOJI_DIGITS -> t("Had emoji or numbers", "इमोजी या अंक थे", "ઇમોજી કે આંકડા હતા")
            SINGLE_WORD -> t("First name only", "सिर्फ़ पहला नाम", "ફક્ત પહેલું નામ")
            NATIVE_SCRIPT -> t("Written in Hindi or Gujarati script", "हिन्दी या गुजराती लिपि में लिखा", "હિન્દી કે ગુજરાતી લિપિમાં લખેલું")
        }
}

enum class GuestSource { CONTACTS, MANUAL, FILE }

/** NAME = the guest's name; EXTRA = any other text, the same for everyone unless changed for one guest. */
enum class SlotKind { NAME, EXTRA }

enum class TextAlign { LEFT, CENTER, RIGHT }

enum class Step(val title: String, val short: String) {
    CARD("Your card", "Card"),
    GUESTS("Guests", "Guests"),
    NAMES("Check names", "Names"),
    LANGUAGES("Guest languages", "Languages"),
    MESSAGE("Message", "Message"),
    REVIEW("Final check", "Review"),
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
    /** What the slot says unless it is changed for one guest, e.g. "& Family". */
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

/** A function read from the card by the AI; its date and place fill the message's tags. */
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
    /** The name as the phone's translator spells it in Gujarati or Hindi, when that's the same name. */
    val spelledNames: Map<Lang, String> = emptyMap(),
    val phone: String,
    val e164: String?,
    val numberStatus: NumberStatus,
    /** The language this guest gets: the message in it, and their name in its letters on the card. */
    val language: Lang = Lang.EN,
    /** From WhatsApp's entries in the phone's contacts; null when unknown. */
    val onWhatsApp: Boolean?,
    val flags: List<NameFlag> = emptyList(),
    val reviewed: Boolean = false,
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

/** How a language's message came to be. */
enum class MessageOrigin {
    /** Amantran's ready-made message, unchanged. */
    READY_MADE,
    /** Translated by Amantran from another language's message. */
    AUTO,
    /** Written, pasted or changed by the host. Amantran never replaces it on its own. */
    EDITED,
}

/** The message for one language. */
data class LangMessage(
    val body: String,
    val origin: MessageOrigin = MessageOrigin.EDITED,
    /** For [MessageOrigin.AUTO]: the language it was translated from... */
    val from: Lang? = null,
    /** ...and that language's message as it was then, to tell when it has changed since. */
    val fromText: String? = null,
)

/**
 * The message sent with every card: one per language, each kept as written. Every guest gets
 * the message in their own language.
 */
data class MessageSettings(
    /** The language whose message is showing on the Message step. */
    val language: Lang = Lang.EN,
    val texts: Map<Lang, LangMessage> = emptyMap(),
) {
    fun of(lang: Lang): LangMessage = texts[lang] ?: LangMessage("")

    /** The message showing on the Message step. */
    val body: String get() = of(language).body
}

data class Project(
    val step: Step = Step.CARD,
    val card: CardInfo? = null,
    /** True once the host has placed the name on the card (or accepted where the AI put it). */
    val namePlaced: Boolean = false,
    val slots: List<TextSlot> = emptyList(),
    val cardLanguage: Lang = Lang.EN,
    val guests: List<Guest> = emptyList(),
    /** Values the host gave for the message's {tags}, e.g. "couple" -> "Rita & Parth", as typed. */
    val tagValues: Map<String, String> = emptyMap(),
    /** Those values translated into each language, made from what the host typed. */
    val tagTranslations: Map<Lang, Map<String, String>> = emptyMap(),
    val message: MessageSettings,
    val whatsappPackage: String = WHATSAPP,
    /**
     * The guest whose WhatsApp chat was opened and who isn't confirmed as sent yet. Saved, so if
     * Amantran is closed meanwhile it still asks "Did it send?" when it opens again.
     */
    val awaitingConfirm: String? = null,
) {
    val nameSlot: TextSlot? get() = slots.firstOrNull { it.kind == SlotKind.NAME }
    /** Slots other than the name: text that's the same for every guest. */
    val extraSlots: List<TextSlot> get() = slots.filter { it.kind != SlotKind.NAME }

    companion object {
        const val WHATSAPP = "com.whatsapp"
        const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    }
}
