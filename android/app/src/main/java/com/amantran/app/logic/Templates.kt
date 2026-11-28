package com.amantran.app.logic

import com.amantran.app.model.Lang

/**
 * A {tag} in the message. [auto] tags are filled for each guest by the app; the others need a
 * value from the host, typed once and used for everyone.
 */
data class Placeholder(
    val key: String,
    val label: String,
    val description: String,
    val example: String,
    val auto: Boolean,
    /** Auto tags that fall back to a typed value when the app has nothing to fill in. */
    val fallbackValue: Boolean = false,
)

/** The message that goes with each guest's card, with {tags} filled per guest. */
object Templates {
    val PLACEHOLDERS = listOf(
        Placeholder("name", "Guest's name", "Each guest's own name, as written on the Names step. Filled in for you.", "Bharatbhai Kajiwala", auto = true),
        Placeholder("couple", "Couple", "The bride's and groom's names. Type them once; every message uses them.", "Rita & Parth", auto = false),
        Placeholder("functions", "Their functions", "Only the functions this guest is invited to, from the Functions & groups step. Filled in for you.", "Mehendi, Wedding", auto = true),
        Placeholder("date", "Date", "The date of the first function this guest is invited to. If you haven't added functions, type the date here.", "21 December 2026", auto = true, fallbackValue = true),
        Placeholder("venue", "Venue", "The place of the guest's first function. If you haven't added functions, type the place here.", "Shubh Banquet, Surat", auto = true, fallbackValue = true),
        Placeholder("persons", "Persons invited", "How many people of this guest's family are invited, from their group (e.g. \"whole family\" or \"2\"). Filled in for you.", "2", auto = true),
        Placeholder("host", "Invited by", "Who is inviting, as you'd sign the message. Type it once.", "Shah family", auto = false),
    )

    fun placeholder(key: String): Placeholder? = PLACEHOLDERS.firstOrNull { it.key == key }

    /** Ready-made messages in each language. Editable in the app. */
    val DEFAULTS: Map<Lang, String> = mapOf(
        Lang.EN to listOf(
            "Dear {name},",
            "",
            "With the blessings of our elders, we warmly invite you and your family to the wedding of {couple}, starting {date}.",
            "",
            "Your invitation card is attached. We would love to have you with us. 🙏",
            "— {host}",
        ).joinToString("\n"),
        Lang.HI to listOf(
            "प्रिय {name},",
            "",
            "बड़ों के आशीर्वाद से, {couple} के शुभ विवाह में {date} से आप सपरिवार सादर आमंत्रित हैं।",
            "",
            "निमंत्रण पत्र साथ में भेज रहे हैं। आपकी उपस्थिति हमारे लिए सौभाग्य होगी। 🙏",
            "— {host}",
        ).joinToString("\n"),
        Lang.GU to listOf(
            "પ્રિય {name},",
            "",
            "વડીલોના આશીર્વાદ સાથે, {couple} ના શુભ લગ્ન પ્રસંગે {date} થી આપને સહપરિવાર પધારવા અમારું હાર્દિક આમંત્રણ છે.",
            "",
            "આમંત્રણ પત્રિકા સાથે મોકલી છે. આપની હાજરી અમારા માટે આનંદની વાત હશે. 🙏",
            "— {host}",
        ).joinToString("\n"),
    )

    /** Short messages that only need the guest's name. */
    val SIMPLE: Map<Lang, String> = mapOf(
        Lang.EN to "Dear {name},\n\nWe warmly invite you and your family to join us for our special occasion. 🙏",
        Lang.HI to "प्रिय {name},\n\nहमारे शुभ अवसर पर आप सपरिवार सादर आमंत्रित हैं। 🙏",
        Lang.GU to "પ્રિય {name},\n\nઅમારા શુભ પ્રસંગે આપને સહપરિવાર પધારવા હાર્દિક આમંત્રણ છે. 🙏",
    )

    /** A sample guest name for previews before any guests are added. */
    val SAMPLE_NAME: Map<Lang, String> = mapOf(Lang.EN to "Bharat Bhai", Lang.HI to "भरत भाई", Lang.GU to "ભરતભાઈ")

    val TOKEN = Regex("\\{([a-z_][a-z0-9_]*)\\}")
    private val HAS_WORD = Regex("[\\p{L}\\p{N}]")

    /** Turns a label like "Mehendi time" into a tag key: "mehendi_time". */
    fun keyFor(label: String): String =
        label.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').let {
            if (it.isEmpty()) "detail" else if (it[0].isDigit()) "t_$it" else it
        }

    /** Every {tag} used in a message, in order, without repeats. */
    fun tagsIn(template: String): List<String> = TOKEN.findAll(template).map { it.groupValues[1] }.distinct().toList()

    /**
     * Fills a template's {tags}. Tags without a value are dropped, lines left with no words (for
     * example "— " when there's no host) are removed, and runs of blank lines are collapsed.
     */
    fun render(template: String, vars: Map<String, String>): String {
        val filled = TOKEN.replace(template) { m -> vars[m.groupValues[1]] ?: "" }
        val lines = filled.split("\n").filter { line ->
            val t = line.trim()
            t.isEmpty() || HAS_WORD.containsMatchIn(t)
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }
}
