package com.amantran.app.logic

/** Quick edits for a guest's name on the card: titles, bhai/ben and "& Family". */
object NameChips {
    val TITLES = listOf("Shri", "Smt.", "Shrimati", "Dr.", "Mr.", "Mrs.", "Ms.", "Kum.")
    private val FAMILY = Regex("\\s*(&|and)\\s+family$", RegexOption.IGNORE_CASE)
    private val HONORIFICS = listOf("bhai", "ben")

    private fun squash(s: String) = s.replace(Regex("\\s+"), " ").trim()

    fun hasTitle(name: String, title: String): Boolean =
        squash(name).lowercase().startsWith(title.lowercase() + " ")

    /** Adds or removes a title like "Shri"; adding one replaces any other title. */
    fun toggleTitle(name: String, title: String): String {
        val n = squash(name)
        if (hasTitle(n, title)) return squash(n.substring(title.length))
        val withoutOther = TITLES.fold(n) { acc, t -> if (hasTitle(acc, t)) squash(acc.substring(t.length)) else acc }
        return squash("$title $withoutOther")
    }

    private fun firstNameIndex(words: List<String>): Int =
        words.indexOfFirst { w -> TITLES.none { it.equals(w, ignoreCase = true) } }

    fun hasHonorific(name: String, honorific: String): Boolean {
        val words = squash(name).split(" ")
        val i = firstNameIndex(words)
        return i >= 0 && words[i].lowercase().endsWith(honorific) && words[i].length > honorific.length + 1
    }

    /** Adds or removes "bhai"/"ben" on the first name: "Rajesh" <-> "Rajeshbhai". */
    fun toggleHonorific(name: String, honorific: String): String {
        val words = squash(name).split(" ").toMutableList()
        val i = firstNameIndex(words)
        if (i < 0 || words[i].isEmpty()) return name
        val w = words[i]
        if (hasHonorific(name, honorific)) {
            words[i] = w.substring(0, w.length - honorific.length)
        } else {
            val base = HONORIFICS.fold(w) { acc, h ->
                if (acc.lowercase().endsWith(h) && acc.length > h.length + 1) acc.substring(0, acc.length - h.length) else acc
            }
            words[i] = base + honorific
        }
        return squash(words.joinToString(" "))
    }

    fun hasFamily(name: String): Boolean = FAMILY.containsMatchIn(squash(name))

    fun toggleFamily(name: String): String {
        val n = squash(name)
        return if (hasFamily(n)) squash(FAMILY.replace(n, "")) else "$n & Family"
    }
}
