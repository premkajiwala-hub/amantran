package com.amantran.app.logic

import com.amantran.app.model.Lang

data class Placeholder(val key: String, val label: String, val example: String)

/** The message that goes with each guest's card, with {placeholders} filled per guest. */
object Templates {
    val PLACEHOLDERS = listOf(
        Placeholder("name", "Guest's name", "Rajeshbhai Patel"),
        Placeholder("couple", "Couple", "Rita & Parth"),
        Placeholder("functions", "Their functions", "Mehendi, Wedding"),
        Placeholder("date", "First date", "20 December 2026"),
        Placeholder("venue", "Venue", "Shubh Banquet, Surat"),
        Placeholder("host", "Invited by", "Shah family"),
    )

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

    private val TOKEN = Regex("\\{([a-z_]+)\\}")
    private val HAS_WORD = Regex("[\\p{L}\\p{N}]")

    /**
     * Fills a template's {placeholders}. Lines left with no words (for example "— " when there's
     * no host line) are removed, and runs of blank lines are collapsed.
     */
    fun render(template: String, vars: Map<String, String>): String {
        val filled = TOKEN.replace(template) { m -> vars[m.groupValues[1]] ?: m.value }
        val lines = filled.split("\n").filter { line ->
            val t = line.trim()
            t.isEmpty() || HAS_WORD.containsMatchIn(t)
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun unknownPlaceholders(template: String): List<String> {
        val known = PLACEHOLDERS.map { it.key }.toSet()
        return TOKEN.findAll(template).map { it.groupValues[1] }.filter { it !in known }.distinct().toList()
    }
}
